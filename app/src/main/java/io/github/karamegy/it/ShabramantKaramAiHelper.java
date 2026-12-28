package io.github.karamegy.it;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * القسم العاشر المتكامل: مساعد كرم AI الذكي (Karam AI) داخل تطبيق شبرامنت لايف.
 * مصمم ليكون مرجعاً متكاملاً للطلاب وأصحاب الأنشطة التجارية مع دعم:
 * - 4 أوضاع متخصصة (الطلاب، أصحاب الأنشطة، البرمجة، المحادثة العامة)
 * - تحليل الصور المرفقة (صفحات الكتب، الواجبات، منتجات المحلات)
 * - استوديو الصور والستوري بورد بالذكاء الاصطناعي عبر karam-media Worker
 * - نطق الردود صوتياً (TTS) + نسخ ومشاركة فورية + سجل محادثة محلي محفوظ
 */
public final class ShabramantKaramAiHelper {

    public interface Callbacks {
        boolean isAdmin();
        void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken,
                                  @NonNull ShabramantModelsAndUtils.BackendCallback callback);
        void onRequestPhotoPick();
        void onSpeakText(@NonNull String text);
        void onStopSpeaking();
    }

    private static final String PREFS = "shabramant_karam_ai_v1";
    private static final String KEY_HISTORY_PREFIX = "history_";
    private static final String KEY_TTS_ENABLED = "tts_enabled";
    private static final String KARAM_MEDIA_WORKER_URL = "https://karam-media.eelkady188.workers.dev/";
    private static final String KARAM_GAS_FALLBACK_URL =
            "https://script.google.com/macros/s/AKfycbyqy1lsQ98qXetXpyHldTGrFOEMoADgwwH17SDvwS0B1JxuACZK6z0DBlJ3UiwQM8wj/exec";
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");
    private static final MediaType TEXT_MEDIA = MediaType.parse("text/plain; charset=utf-8");

    private final AppCompatActivity activity;
    private final Callbacks callbacks;
    private final SharedPreferences prefs;
    private final OkHttpClient mediaClient;

    private String currentMode = "student";
    private boolean waitingForPhoto = false;
    private String pendingImageBase64 = "";
    private String pendingImageMime = "image/jpeg";
    @Nullable private TextView tvPendingAttachment;
    @Nullable private LinearLayout messagesContainer;
    @Nullable private ScrollView messagesScroll;
    @Nullable private BottomSheetDialog activeSheet;
    private boolean isSending = false;

    public ShabramantKaramAiHelper(@NonNull AppCompatActivity activity, @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.callbacks = callbacks;
        this.prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.mediaClient = new OkHttpClient.Builder()
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    public boolean isWaitingForPhoto() {
        return waitingForPhoto;
    }

    public void handlePickedPhotoUri(@NonNull Uri uri) {
        waitingForPhoto = false;
        new Thread(() -> {
            try (InputStream is = activity.getContentResolver().openInputStream(uri)) {
                if (is == null) return;
                Bitmap raw = BitmapFactory.decodeStream(is);
                if (raw == null) return;
                int maxSide = 900;
                int w = raw.getWidth();
                int h = raw.getHeight();
                Bitmap scaled = raw;
                if (w > maxSide || h > maxSide) {
                    float ratio = Math.min((float) maxSide / w, (float) maxSide / h);
                    scaled = Bitmap.createScaledBitmap(raw, Math.max(1, Math.round(w * ratio)),
                            Math.max(1, Math.round(h * ratio)), true);
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out);
                byte[] bytes = out.toByteArray();
                pendingImageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                pendingImageMime = "image/jpeg";
                activity.runOnUiThread(() -> {
                    if (tvPendingAttachment != null) {
                        tvPendingAttachment.setVisibility(View.VISIBLE);
                        tvPendingAttachment.setText("📎 صورة مرفقة جاهزة للتحليل (" + (bytes.length / 1024) + " KB) — اضغط للإزالة ✕");
                    }
                    toast("تم إرفاق الصورة لكرم AI ✓ اكتب سؤالك عنها الآن");
                });
            } catch (Throwable t) {
                activity.runOnUiThread(() -> toast("تعذر قراءة الصورة المختارة"));
            }
        }).start();
    }

    public void showKaramAiSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_KARAM_AI)
                && !callbacks.isAdmin()) {
            toast("قسم كرم AI متوقف مؤقتاً من الإدارة");
            return;
        }

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        activeSheet = sheet;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(night ? Color.parseColor("#0B1120") : Color.parseColor("#F8FAFC"));

        // 1) الهيدر الملكي لكرم AI
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(12));
        GradientDrawable hdrBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#4C1D95"), Color.parseColor("#6D28D9"), Color.parseColor("#2563EB")});
        header.setBackground(hdrBg);

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("✦ كرم AI — المساعد الذكي الشامل");
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(tvTitle);

        boolean[] ttsOn = {prefs.getBoolean(KEY_TTS_ENABLED, false)};
        TextView btnTts = makeHeaderPill(ttsOn[0] ? "🔊 صوت: مفعّل" : "🔇 صوت: صامت");
        btnTts.setOnClickListener(v -> {
            ttsOn[0] = !ttsOn[0];
            prefs.edit().putBoolean(KEY_TTS_ENABLED, ttsOn[0]).apply();
            btnTts.setText(ttsOn[0] ? "🔊 صوت: مفعّل" : "🔇 صوت: صامت");
            if (!ttsOn[0]) callbacks.onStopSpeaking();
        });
        topRow.addView(btnTts);

        TextView btnClear = makeHeaderPill("مسح ↺");
        LinearLayout.LayoutParams clrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clrLp.setMarginStart(dp(6));
        btnClear.setLayoutParams(clrLp);
        topRow.addView(btnClear);

        header.addView(topRow);

        TextView tvSub = new TextView(activity);
        tvSub.setText("مرجع ذكي للطلاب (شرح، تلخيص، حل مسائل) وأصحاب الأنشطة (إعلانات، تسويق، صور AI)");
        tvSub.setTextColor(Color.parseColor("#E0E7FF"));
        tvSub.setTextSize(11.5f);
        tvSub.setPadding(0, dp(4), 0, dp(8));
        header.addView(tvSub);

        // 2) شريط الأوضاع الـ 4
        HorizontalScrollView modeScroll = new HorizontalScrollView(activity);
        modeScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout modeRow = new LinearLayout(activity);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeScroll.addView(modeRow);
        header.addView(modeScroll);
        root.addView(header);

        // 3) شريط أدوات استوديو الوسائط السريعة + الاقتراحات
        HorizontalScrollView quickScroll = new HorizontalScrollView(activity);
        quickScroll.setHorizontalScrollBarEnabled(false);
        quickScroll.setPadding(dp(12), dp(8), dp(12), dp(4));
        LinearLayout quickRow = new LinearLayout(activity);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickScroll.addView(quickRow);
        root.addView(quickScroll);

        // 4) منطقة المحادثة
        ScrollView msgScroll = new ScrollView(activity);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360));
        msgScroll.setLayoutParams(scLp);
        LinearLayout msgBox = new LinearLayout(activity);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(12), dp(8), dp(12), dp(12));
        msgScroll.addView(msgBox);
        root.addView(msgScroll);

        this.messagesContainer = msgBox;
        this.messagesScroll = msgScroll;

        // 5) شريط المرفق
        TextView tvAttach = new TextView(activity);
        tvAttach.setVisibility(View.GONE);
        tvAttach.setTextSize(11.5f);
        tvAttach.setTextColor(Color.WHITE);
        tvAttach.setBackgroundColor(Color.parseColor("#6D28D9"));
        tvAttach.setPadding(dp(12), dp(6), dp(12), dp(6));
        tvAttach.setOnClickListener(v -> {
            pendingImageBase64 = "";
            tvAttach.setVisibility(View.GONE);
        });
        this.tvPendingAttachment = tvAttach;
        root.addView(tvAttach);

        // 6) شريط الإدخال السفلي
        LinearLayout inputBar = new LinearLayout(activity);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        inputBar.setPadding(dp(10), dp(8), dp(10), dp(12));
        inputBar.setBackgroundColor(night ? Color.parseColor("#111827") : Color.WHITE);

        MaterialButton btnPhoto = ShabramantModelsAndUtils.createActionButton(
                activity, "📷", night ? "#1F2937" : "#EDE9FE", night ? "#DDD6FE" : "#5B21B6");
        LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        phLp.setMarginEnd(dp(6));
        btnPhoto.setLayoutParams(phLp);
        btnPhoto.setPadding(0, 0, 0, 0);
        btnPhoto.setOnClickListener(v -> {
            waitingForPhoto = true;
            callbacks.onRequestPhotoPick();
        });
        inputBar.addView(btnPhoto);

        EditText etPrompt = ShabramantModelsAndUtils.createInput(activity, "اسأل كرم AI أو اطلب تصميم صورة...");
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etLp.setMarginEnd(dp(6));
        etPrompt.setLayoutParams(etLp);
        etPrompt.setMaxLines(4);
        inputBar.addView(etPrompt);

        MaterialButton btnSend = ShabramantModelsAndUtils.createActionButton(
                activity, "إرسال ✦", "#6D28D9", "#FFFFFF");
        btnSend.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
        inputBar.addView(btnSend);
        root.addView(inputBar);

        final Runnable[] refreshModesAndQuick = new Runnable[1];
        refreshModesAndQuick[0] = () -> {
            modeRow.removeAllViews();
            String[][] modes = {
                    {"student", "🎓 وضع الطلاب"},
                    {"business", "🏪 أصحاب الأنشطة"},
                    {"code", "💻 برمجة وتقنية"},
                    {"general", "✨ عام"}
            };
            for (String[] m : modes) {
                boolean sel = m[0].equals(currentMode);
                TextView chip = new TextView(activity);
                chip.setText(m[1]);
                chip.setTextSize(12f);
                chip.setTypeface(null, Typeface.BOLD);
                chip.setPadding(dp(12), dp(6), dp(12), dp(6));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(18));
                bg.setColor(sel ? Color.WHITE : Color.parseColor("#33FFFFFF"));
                chip.setBackground(bg);
                chip.setTextColor(sel ? Color.parseColor("#4C1D95") : Color.WHITE);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd(dp(8));
                chip.setLayoutParams(lp);
                chip.setOnClickListener(v -> {
                    currentMode = m[0];
                    refreshModesAndQuick[0].run();
                    renderMessages();
                });
                modeRow.addView(chip);
            }

            quickRow.removeAllViews();
            addQuickPill(quickRow, "🎨 توليد صورة AI", "#7C3AED", () -> showGenerateMediaDialog("image"));
            addQuickPill(quickRow, "🎬 ستوري بورد AI", "#0284C7", () -> showGenerateMediaDialog("storyboard"));
            if ("student".equals(currentMode)) {
                addQuickPill(quickRow, "📝 لخّص لي درس", "#0F766E", () -> {
                    etPrompt.setText("لخّص لي هذا الدرس في نقاط واضحة مع أمثلة سهلة: ");
                    etPrompt.setSelection(etPrompt.getText().length());
                });
                addQuickPill(quickRow, "❓ اختبار 5 أسئلة", "#059669", () -> {
                    etPrompt.setText("اعمل لي اختبار مراجعة من 5 أسئلة اختيار من متعدد بالإجابات عن: ");
                    etPrompt.setSelection(etPrompt.getText().length());
                });
            } else if ("business".equals(currentMode)) {
                addQuickPill(quickRow, "📣 اكتب إعلان لمحلي", "#EA580C", () -> {
                    etPrompt.setText("اكتب لي بوست إعلاني جذاب لأهالي شبرامنت عن نشاطي: ");
                    etPrompt.setSelection(etPrompt.getText().length());
                });
                addQuickPill(quickRow, "💡 أفكار عروض ومبيعات", "#D97706", () -> {
                    etPrompt.setText("اقترح لي 5 أفكار عروض وخصومات عملية لزيادة المبيعات لنشاط: ");
                    etPrompt.setSelection(etPrompt.getText().length());
                });
            } else if ("code".equals(currentMode)) {
                addQuickPill(quickRow, "🛠️ أصلح كود", "#1E40AF", () -> {
                    etPrompt.setText("راجع هذا الكود واكتشف الأخطاء مع الحل الصحيح: ");
                    etPrompt.setSelection(etPrompt.getText().length());
                });
            } else {
                addQuickPill(quickRow, "✨ اسأل كرم AI", "#4F46E5", () -> {
                    etPrompt.setText("ساعدني في: ");
                    etPrompt.setSelection(etPrompt.getText().length());
                });
            }
        };

        btnClear.setOnClickListener(v -> {
            saveHistory(currentMode, new ArrayList<>());
            renderMessages();
            toast("تم بدء محادثة جديدة ✓");
        });

        btnSend.setOnClickListener(v -> {
            if (isSending) return;
            String q = etPrompt.getText().toString().trim();
            if (q.isEmpty() && pendingImageBase64.isEmpty()) return;
            if (q.isEmpty()) q = "اشرح وحلّل هذه الصورة بالتفصيل.";
            etPrompt.setText("");
            String imgB64 = pendingImageBase64;
            String imgMime = pendingImageMime;
            pendingImageBase64 = "";
            if (tvPendingAttachment != null) tvPendingAttachment.setVisibility(View.GONE);
            sendChatMessage(q, imgB64, imgMime, ttsOn[0]);
        });

        refreshModesAndQuick[0].run();
        renderMessages();

        sheet.setContentView(root);
        sheet.setOnShowListener(d -> {
            View bs = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) {
                BottomSheetBehavior<View> beh = BottomSheetBehavior.from(bs);
                beh.setState(BottomSheetBehavior.STATE_EXPANDED);
                beh.setSkipCollapsed(true);
            }
        });
        sheet.setOnDismissListener(d -> {
            callbacks.onStopSpeaking();
            activeSheet = null;
        });
        sheet.show();
    }

    private void showGenerateMediaDialog(@NonNull String action) {
        boolean isStory = "storyboard".equals(action);
        EditText et = ShabramantModelsAndUtils.createInput(activity,
                isStory ? "اكتب فكرة الفيديو أو الإعلان (مثال: إعلان لمطعم مشويات في شبرامنت)"
                        : "صف الصورة المطلوبة (مثال: بوستر عرض خصم 30% لمحل موبايلات بأسلوب حديث)");
        et.setMinLines(3);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(8));
        box.addView(et);

        new AlertDialog.Builder(activity)
                .setTitle(isStory ? "🎬 استوديو ستوري بورد كرم AI" : "🎨 توليد صورة بالذكاء الاصطناعي (كرم AI)")
                .setView(box)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("توليد الآن ✦", (d, w) -> {
                    String p = et.getText().toString().trim();
                    if (p.isEmpty()) {
                        toast("اكتب وصفاً أولاً");
                        return;
                    }
                    runKaramMediaGeneration(action, p);
                })
                .show();
    }

    private void runKaramMediaGeneration(@NonNull String action, @NonNull String prompt) {
        if (isSending) return;
        isSending = true;
        boolean isStory = "storyboard".equals(action);
        appendMessage(currentMode, "user", (isStory ? "🎬 طلب ستوري بورد: " : "🎨 طلب صورة AI: ") + prompt, "");
        appendTempStatus(isStory ? "جاري تصميم مشاهد الستوري بورد عبر كرم AI..." : "جاري توليد الصورة بالذكاء الاصطناعي عبر محرك كرم...");

        new Thread(() -> {
            try {
                JSONObject reqJson = new JSONObject();
                reqJson.put("action", action);
                reqJson.put("prompt", prompt);
                if (!isStory) {
                    reqJson.put("width", 768);
                    reqJson.put("height", 768);
                } else {
                    reqJson.put("title", prompt);
                }
                Request req = new Request.Builder()
                        .url(KARAM_MEDIA_WORKER_URL)
                        .post(RequestBody.create(reqJson.toString(), TEXT_MEDIA))
                        .build();
                try (Response resp = mediaClient.newCall(req).execute()) {
                    String raw = resp.body() != null ? resp.body().string() : "";
                    JSONObject res = new JSONObject(raw);
                    if (!resp.isSuccessful() || !res.optBoolean("ok", false)) {
                        String err = res.optString("error", "تعذر توليد الوسائط حالياً");
                        activity.runOnUiThread(() -> {
                            isSending = false;
                            appendMessage(currentMode, "model", "تعذر التوليد حالياً: " + err, "");
                        });
                        return;
                    }
                    if (isStory) {
                        JSONArray scenes = res.optJSONArray("scenes");
                        StringBuilder sb = new StringBuilder("🎬 تم تجهيز ستوري بورد ذكي:\n\n");
                        String firstImg = "";
                        if (scenes != null) {
                            for (int i = 0; i < scenes.length(); i++) {
                                JSONObject sc = scenes.optJSONObject(i);
                                if (sc == null) continue;
                                sb.append("• المشهد ").append(sc.optInt("sceneNumber", i + 1))
                                        .append(": ").append(sc.optString("narration")).append("\n");
                                if (firstImg.isEmpty()) {
                                    firstImg = sc.optString("imageDataUrl");
                                }
                            }
                        }
                        final String textOut = sb.toString().trim();
                        final String imgOut = firstImg;
                        activity.runOnUiThread(() -> {
                            isSending = false;
                            appendMessage(currentMode, "model", textOut, imgOut);
                        });
                    } else {
                        String dataUrl = res.optString("dataUrl");
                        if (dataUrl.isEmpty()) {
                            String b64 = res.optString("imageBase64");
                            String mime = res.optString("mimeType", "image/png");
                            if (!b64.isEmpty()) dataUrl = "data:" + mime + ";base64," + b64;
                            else dataUrl = res.optString("imageUrl");
                        }
                        String provider = res.optString("provider", "Karam Media AI");
                        final String finalImg = dataUrl;
                        activity.runOnUiThread(() -> {
                            isSending = false;
                            appendMessage(currentMode, "model",
                                    "✨ تم توليد الصورة بنجاح عبر (" + provider + ")", finalImg);
                        });
                    }
                }
            } catch (Throwable t) {
                activity.runOnUiThread(() -> {
                    isSending = false;
                    appendMessage(currentMode, "model", "حدث خطأ أثناء الاتصال بمحرك صور كرم AI، حاول مرة أخرى.", "");
                });
            }
        }).start();
    }

    private void sendChatMessage(@NonNull String userText, @NonNull String imgB64,
                                 @NonNull String imgMime, boolean speakReply) {
        isSending = true;
        String displayUser = imgB64.isEmpty() ? userText : ("📷 [صورة مرفقة]\n" + userText);
        appendMessage(currentMode, "user", displayUser, "");
        appendTempStatus("كرم AI يكتب الإجابة الآن...");

        List<JSONObject> hist = loadHistory(currentMode);
        JSONArray histArr = new JSONArray();
        int start = Math.max(0, hist.size() - 8);
        for (int i = start; i < hist.size(); i++) {
            JSONObject h = hist.get(i);
            try {
                JSONObject item = new JSONObject();
                item.put("role", h.optString("role", "user"));
                item.put("text", h.optString("text", ""));
                histArr.put(item);
            } catch (Exception ignored) {}
        }

        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "karam_ai_chat");
            payload.put("mode", currentMode);
            payload.put("prompt", userText);
            payload.put("system_instruction", buildSystemPrompt(currentMode));
            payload.put("history", histArr);
            if (!imgB64.isEmpty()) {
                payload.put("imageBase64", imgB64);
                payload.put("imageMime", imgMime);
            }
        } catch (Exception ignored) {}

        callbacks.onSendBackendRequest(payload, false, new ShabramantModelsAndUtils.BackendCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                String reply = json.optString("reply", json.optString("answer", "")).trim();
                if (!reply.isEmpty() && json.optBoolean("ok", true)) {
                    finishChatSuccess(reply, speakReply);
                } else {
                    callKaramGasFallback(userText, imgB64, imgMime, hist, speakReply);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                callKaramGasFallback(userText, imgB64, imgMime, hist, speakReply);
            }
        });
    }

    private void callKaramGasFallback(@NonNull String userText, @NonNull String imgB64,
                                      @NonNull String imgMime, @NonNull List<JSONObject> hist,
                                      boolean speakReply) {
        new Thread(() -> {
            try {
                JSONArray contents = new JSONArray();
                int start = Math.max(0, hist.size() - 6);
                for (int i = start; i < hist.size(); i++) {
                    JSONObject h = hist.get(i);
                    String txt = h.optString("text").trim();
                    if (txt.isEmpty()) continue;
                    JSONObject c = new JSONObject();
                    c.put("role", "model".equals(h.optString("role")) ? "model" : "user");
                    JSONArray parts = new JSONArray();
                    parts.put(new JSONObject().put("text", txt));
                    c.put("parts", parts);
                    contents.put(c);
                }

                JSONObject lastMsg = new JSONObject();
                lastMsg.put("role", "user");
                JSONArray lastParts = new JSONArray();
                lastParts.put(new JSONObject().put("text", userText));
                if (!imgB64.isEmpty()) {
                    JSONObject inline = new JSONObject();
                    inline.put("mimeType", imgMime);
                    inline.put("data", imgB64);
                    lastParts.put(new JSONObject().put("inlineData", inline));
                }
                lastMsg.put("parts", lastParts);
                contents.put(lastMsg);

                JSONObject body = new JSONObject();
                body.put("model", "gemini-3.5-flash-lite");
                body.put("systemInstruction", buildSystemPrompt(currentMode));
                body.put("contents", contents);

                Request req = new Request.Builder()
                        .url(KARAM_GAS_FALLBACK_URL)
                        .post(RequestBody.create(body.toString(), TEXT_MEDIA))
                        .build();

                try (Response resp = mediaClient.newCall(req).execute()) {
                    String raw = resp.body() != null ? resp.body().string() : "";
                    JSONObject res = new JSONObject(raw);
                    String reply = extractGeminiText(res);
                    if (reply.isEmpty()) reply = res.optString("reply", "").trim();
                    if (reply.isEmpty()) {
                        activity.runOnUiThread(() -> {
                            isSending = false;
                            appendMessage(currentMode, "model", "تعذر الحصول على رد الآن، تأكد من الاتصال بالإنترنت وحاول مجدداً.", "");
                        });
                    } else {
                        final String finalReply = reply;
                        activity.runOnUiThread(() -> finishChatSuccess(finalReply, speakReply));
                    }
                }
            } catch (Throwable t) {
                activity.runOnUiThread(() -> {
                    isSending = false;
                    appendMessage(currentMode, "model", "تعذر الاتصال بمحرك كرم AI حالياً، حاول مرة أخرى بعد لحظات.", "");
                });
            }
        }).start();
    }

    private void finishChatSuccess(@NonNull String reply, boolean speakReply) {
        isSending = false;
        appendMessage(currentMode, "model", reply, "");
        if (speakReply) {
            callbacks.onSpeakText(reply);
        }
    }

    private String extractGeminiText(@NonNull JSONObject res) {
        try {
            JSONArray cands = res.optJSONArray("candidates");
            if (cands == null || cands.length() == 0) return "";
            JSONObject content = cands.optJSONObject(0).optJSONObject("content");
            if (content == null) return "";
            JSONArray parts = content.optJSONArray("parts");
            if (parts == null) return "";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                String t = parts.optJSONObject(i).optString("text");
                if (!t.isEmpty()) sb.append(t);
            }
            return sb.toString().trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private String buildSystemPrompt(@NonNull String mode) {
        String base = "أنت كرم AI (Karam AI)، المساعد الذكي المتكامل داخل تطبيق شبرامنت لايف. " +
                "أجب بلغة عربية واضحة ومنظمة ومباشرة دون إطالة مملة. ";
        if ("student".equals(mode)) {
            return base + "أنت في وضع الطلاب: اشرح الدروس ببساطة وخطوة بخطوة، وقدّم ملخصات وأمثلة عملية وأسئلة مراجعة تساعد طلاب المدارس والجامعات.";
        }
        if ("business".equals(mode)) {
            return base + "أنت في وضع أصحاب الأنشطة التجارية: ساعد أصحاب المحلات والعيادات والخدمات في شبرامنت بكتابة إعلانات جذابة، أفكار عروض، تسعير، وردود احترافية على العملاء.";
        }
        if ("code".equals(mode)) {
            return base + "أنت في وضع البرمجة والتقنية: اكتب أكواداً دقيقة ومشروحة بوضوح وساعد في اكتشاف الأخطاء وحلها.";
        }
        return base + "ساعد المستخدم في أي سؤال عام أو محلي بدقة ولطف.";
    }

    private void appendTempStatus(@NonNull String statusText) {
        if (messagesContainer == null || !isAlive()) return;
        TextView tv = new TextView(activity);
        tv.setTag("temp_status");
        tv.setText("⏳ " + statusText);
        tv.setTextSize(12f);
        tv.setTextColor(Color.parseColor("#7C3AED"));
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        messagesContainer.addView(tv);
        scrollToBottom();
    }

    private void appendMessage(@NonNull String mode, @NonNull String role,
                               @NonNull String text, @NonNull String imageData) {
        List<JSONObject> list = loadHistory(mode);
        JSONObject item = new JSONObject();
        try {
            item.put("role", role);
            item.put("text", text);
            if (!imageData.isEmpty() && imageData.length() < 600_000) {
                item.put("imageData", imageData);
            }
            item.put("ts", System.currentTimeMillis());
        } catch (Exception ignored) {}
        list.add(item);
        while (list.size() > 30) list.remove(0);
        saveHistory(mode, list);
        if (mode.equals(currentMode)) {
            renderMessages();
            if (!imageData.isEmpty() && imageData.length() >= 600_000) {
                // عرض الصورة الكبيرة فورياً حتى لو لم تُخزّن في SharedPreferences
                renderImageBubble(imageData);
            }
        }
    }

    private void renderMessages() {
        if (messagesContainer == null || !isAlive()) return;
        messagesContainer.removeAllViews();
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        List<JSONObject> list = loadHistory(currentMode);

        if (list.isEmpty()) {
            MaterialCardView welcome = new MaterialCardView(activity);
            welcome.setRadius(dp(16));
            welcome.setCardElevation(dp(1));
            ShabramantModelsAndUtils.applyCardTheme(activity, welcome);
            TextView tv = new TextView(activity);
            String msg = "student".equals(currentMode)
                    ? "🎓 أهلاً بك في كرم AI للطلاب!\nاسأل عن أي درس، ارفع صورة صفحة من كتابك لشرحها، أو اطلب اختبار مراجعة سريع."
                    : ("business".equals(currentMode)
                    ? "🏪 أهلاً بك في كرم AI لأصحاب الأنشطة!\nاكتب اسم نشاطك لإنشاء إعلان احترافي، خطة عروض، أو توليد بوستر بالذكاء الاصطناعي."
                    : "✦ أهلاً بك في كرم AI الذكي!\nاسأل أي سؤال أو جرّب توليد الصور والستوري بورد من الأزرار بالأعلى.");
            tv.setText(msg);
            tv.setTextSize(13f);
            tv.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            tv.setPadding(dp(14), dp(14), dp(14), dp(14));
            welcome.addView(tv);
            messagesContainer.addView(welcome);
            return;
        }

        for (JSONObject m : list) {
            boolean isUser = "user".equals(m.optString("role"));
            String text = m.optString("text");
            String imgData = m.optString("imageData");

            LinearLayout wrap = new LinearLayout(activity);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(isUser ? Gravity.END : Gravity.START);
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wLp.bottomMargin = dp(8);
            wrap.setLayoutParams(wLp);

            LinearLayout bubble = new LinearLayout(activity);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(dp(12), dp(9), dp(12), dp(9));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            if (isUser) {
                bg.setColor(Color.parseColor("#6D28D9"));
            } else {
                bg.setColor(night ? Color.parseColor("#1E293B") : Color.WHITE);
                bg.setStroke(dp(1), night ? Color.parseColor("#334155") : Color.parseColor("#E2E8F0"));
            }
            bubble.setBackground(bg);

            TextView tvBody = new TextView(activity);
            tvBody.setText(text);
            tvBody.setTextSize(13.5f);
            tvBody.setTextColor(isUser ? Color.WHITE : ShabramantModelsAndUtils.primaryTextColor(activity));
            tvBody.setTextIsSelectable(true);
            bubble.addView(tvBody);

            if (!imgData.isEmpty()) {
                ImageView iv = buildGeneratedImageView(imgData);
                if (iv != null) bubble.addView(iv);
            }

            if (!isUser && !text.isEmpty()) {
                LinearLayout actRow = new LinearLayout(activity);
                actRow.setOrientation(LinearLayout.HORIZONTAL);
                actRow.setPadding(0, dp(6), 0, 0);

                TextView bCopy = makeMiniAction("نسخ 📋", night);
                bCopy.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Karam AI", text));
                    toast("تم النسخ ✓");
                });
                actRow.addView(bCopy);

                TextView bShare = makeMiniAction("مشاركة 📤", night);
                bShare.setOnClickListener(v -> {
                    Intent sh = new Intent(Intent.ACTION_SEND);
                    sh.setType("text/plain");
                    sh.putExtra(Intent.EXTRA_TEXT, text + "\n\n— عبر كرم AI في تطبيق شبرامنت لايف");
                    activity.startActivity(Intent.createChooser(sh, "مشاركة إجابة كرم AI"));
                });
                actRow.addView(bShare);

                TextView bSpeak = makeMiniAction("استماع 🔊", night);
                bSpeak.setOnClickListener(v -> callbacks.onSpeakText(text));
                actRow.addView(bSpeak);

                bubble.addView(actRow);
            }

            wrap.addView(bubble);
            messagesContainer.addView(wrap);
        }
        scrollToBottom();
    }

    private void renderImageBubble(@NonNull String imgData) {
        if (messagesContainer == null || !isAlive()) return;
        ImageView iv = buildGeneratedImageView(imgData);
        if (iv != null) {
            messagesContainer.addView(iv);
            scrollToBottom();
        }
    }

    @Nullable
    private ImageView buildGeneratedImageView(@NonNull String imgData) {
        try {
            ImageView iv = new ImageView(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(240), dp(240));
            lp.topMargin = dp(8);
            iv.setLayoutParams(lp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (imgData.startsWith("data:")) {
                int comma = imgData.indexOf(',');
                if (comma > 0) {
                    byte[] decoded = Base64.decode(imgData.substring(comma + 1), Base64.DEFAULT);
                    Bitmap bmp = BitmapFactory.decodeByteArray(decoded, 0, decoded.length);
                    if (bmp != null) iv.setImageBitmap(bmp);
                }
            } else {
                Glide.with(activity).load(imgData).centerCrop().into(iv);
            }
            return iv;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void addQuickPill(@NonNull LinearLayout row, @NonNull String label,
                              @NonNull String bgHex, @NonNull Runnable onClick) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextSize(11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(Color.WHITE);
        tv.setPadding(dp(11), dp(6), dp(11), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(Color.parseColor(bgHex));
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8));
        tv.setLayoutParams(lp);
        tv.setOnClickListener(v -> onClick.run());
        row.addView(tv);
    }

    private TextView makeHeaderPill(@NonNull String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(Color.WHITE);
        tv.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(Color.parseColor("#33FFFFFF"));
        tv.setBackground(bg);
        return tv;
    }

    private TextView makeMiniAction(@NonNull String text, boolean night) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(night ? Color.parseColor("#C4B5FD") : Color.parseColor("#5B21B6"));
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        return tv;
    }

    private List<JSONObject> loadHistory(@NonNull String mode) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_HISTORY_PREFIX + mode, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(o);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private void saveHistory(@NonNull String mode, @NonNull List<JSONObject> list) {
        JSONArray arr = new JSONArray();
        for (JSONObject o : list) arr.put(o);
        prefs.edit().putString(KEY_HISTORY_PREFIX + mode, arr.toString()).apply();
    }

    private void scrollToBottom() {
        if (messagesScroll != null) {
            messagesScroll.post(() -> messagesScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private boolean isAlive() {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    private void toast(@NonNull String msg) {
        if (isAlive()) Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
