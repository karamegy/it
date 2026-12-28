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
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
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
 * مرجع متكامل للطلاب وأصحاب الأنشطة التجارية:
 * - 4 أوضاع متخصصة (الطلاب، أصحاب الأنشطة، البرمجة، المحادثة العامة)
 * - تحليل الصور المرفقة بضغط آمن (inSampleSize) لمنع استهلاك الذاكرة
 * - استوديو الصور والستوري بورد بالذكاء الاصطناعي عبر karam-media Worker مع تخزين محلي خفيف للملفات
 * - نطق الردود صوتياً (TTS) + نسخ ومشاركة فورية + دعم كامل لـ Edge-to-Edge ولوحة المفاتيح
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

    static final String PREFS = "shabramant_karam_ai_v1";
    private static final String KEY_HISTORY_PREFIX = "history_";
    private static final String KEY_TTS_ENABLED = "tts_enabled";
    private static final String MEDIA_CACHE_DIR = "karam_ai_media";
    private static final String KARAM_MEDIA_WORKER_URL = "https://karam-media.eelkady188.workers.dev/";
    private static final String KARAM_GAS_FALLBACK_URL =
            "https://script.google.com/macros/s/AKfycbyqy1lsQ98qXetXpyHldTGrFOEMoADgwwH17SDvwS0B1JxuACZK6z0DBlJ3UiwQM8wj/exec";
    private static final MediaType TEXT_MEDIA = MediaType.parse("text/plain; charset=utf-8");

    private final AppCompatActivity activity;
    private final Callbacks callbacks;
    private final SharedPreferences prefs;
    private final OkHttpClient mediaClient;

    private String currentMode = "student";
    private volatile boolean waitingForPhoto = false;
    private volatile String pendingImageBase64 = "";
    private volatile String pendingImageMime = "image/jpeg";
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

    public void clearPendingPhotoPick() {
        waitingForPhoto = false;
    }

    public void cleanupOnDestroy() {
        waitingForPhoto = false;
        pendingImageBase64 = "";
        try {
            mediaClient.dispatcher().cancelAll();
        } catch (Throwable ignored) {}
        if (activeSheet != null) {
            try {
                if (activeSheet.isShowing()) activeSheet.dismiss();
            } catch (Throwable ignored) {}
            activeSheet = null;
        }
        messagesContainer = null;
        messagesScroll = null;
        tvPendingAttachment = null;
    }

    public static void clearAllLocalData(@NonNull Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        try {
            File dir = new File(ctx.getCacheDir(), MEDIA_CACHE_DIR);
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    public void handlePickedPhotoUri(@NonNull Uri uri) {
        waitingForPhoto = false;
        new Thread(() -> {
            Bitmap raw = null;
            Bitmap scaled = null;
            try {
                // قراءة الأبعاد أولاً لحساب inSampleSize ومنع OOM مع صور الكاميرا عالية الدقة
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream is1 = activity.getContentResolver().openInputStream(uri)) {
                    if (is1 == null) return;
                    BitmapFactory.decodeStream(is1, null, bounds);
                }
                int maxSide = 900;
                int inSample = 1;
                if (bounds.outWidth > maxSide || bounds.outHeight > maxSide) {
                    int halfW = bounds.outWidth / 2;
                    int halfH = bounds.outHeight / 2;
                    while ((halfW / inSample) >= maxSide && (halfH / inSample) >= maxSide) {
                        inSample *= 2;
                    }
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = Math.max(1, inSample);
                try (InputStream is2 = activity.getContentResolver().openInputStream(uri)) {
                    if (is2 == null) return;
                    raw = BitmapFactory.decodeStream(is2, null, opts);
                }
                if (raw == null) return;

                int w = raw.getWidth();
                int h = raw.getHeight();
                if (w > maxSide || h > maxSide) {
                    float ratio = Math.min((float) maxSide / w, (float) maxSide / h);
                    scaled = Bitmap.createScaledBitmap(raw, Math.max(1, Math.round(w * ratio)),
                            Math.max(1, Math.round(h * ratio)), true);
                } else {
                    scaled = raw;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out);
                byte[] bytes = out.toByteArray();
                String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                int kb = Math.max(1, bytes.length / 1024);

                activity.runOnUiThread(() -> {
                    if (!isAlive()) return;
                    pendingImageBase64 = b64;
                    pendingImageMime = "image/jpeg";
                    if (tvPendingAttachment != null) {
                        tvPendingAttachment.setVisibility(View.VISIBLE);
                        tvPendingAttachment.setText("📎 صورة مرفقة جاهزة للتحليل (" + kb + " KB) — اضغط للإزالة ✕");
                    }
                    toast("تم إرفاق الصورة لكرم AI ✓ اكتب سؤالك عنها الآن");
                });
            } catch (Throwable t) {
                activity.runOnUiThread(() -> {
                    if (isAlive()) toast("تعذر قراءة الصورة المختارة");
                });
            } finally {
                if (scaled != null && scaled != raw && !scaled.isRecycled()) {
                    scaled.recycle();
                }
                if (raw != null && !raw.isRecycled()) {
                    raw.recycle();
                }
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
        if (activeSheet != null) {
            try {
                if (activeSheet.isShowing()) activeSheet.dismiss();
            } catch (Throwable ignored) {}
            activeSheet = null;
        }

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        activeSheet = sheet;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(night ? Color.parseColor("#0B1120") : Color.parseColor("#F8FAFC"));

        // دعم Edge-to-Edge وحماية شريط الكتابة من التداخل مع شريط التنقل أو لوحة المفاتيح (targetSdk 36)
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(0, 0, 0, sys.bottom);
            return insets;
        });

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

        // 4) منطقة المحادثة (ارتفاع مرن متجاوب مع الشاشة ولوحة المفاتيح)
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int chatH = Math.max(dp(240), Math.min(dp(380), (int) (screenH * 0.44f)));
        ScrollView msgScroll = new ScrollView(activity);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, chatH);
        msgScroll.setLayoutParams(scLp);
        LinearLayout msgBox = new LinearLayout(activity);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(12), dp(8), dp(12), dp(12));
        msgScroll.addView(msgBox);
        root.addView(msgScroll);

        this.messagesContainer = msgBox;
        this.messagesScroll = msgScroll;

        // 5) شريط المرفق (يُزامَن مع أي صورة مرفقة مسبقاً)
        TextView tvAttach = new TextView(activity);
        tvAttach.setTextSize(11.5f);
        tvAttach.setTextColor(Color.WHITE);
        tvAttach.setBackgroundColor(Color.parseColor("#6D28D9"));
        tvAttach.setPadding(dp(12), dp(6), dp(12), dp(6));
        if (!pendingImageBase64.isEmpty()) {
            tvAttach.setVisibility(View.VISIBLE);
            tvAttach.setText("📎 صورة مرفقة جاهزة للتحليل — اضغط للإزالة ✕");
        } else {
            tvAttach.setVisibility(View.GONE);
        }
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
            if (isSending) {
                toast("كرم AI يعمل على طلبك الحالي، انتظر لحظة...");
                return;
            }
            String q = etPrompt.getText().toString().trim();
            if (q.isEmpty() && pendingImageBase64.isEmpty()) return;
            if (q.isEmpty()) q = "اشرح وحلّل هذه الصورة بالتفصيل.";
            etPrompt.setText("");
            String imgB64 = pendingImageBase64;
            String imgMime = pendingImageMime;
            pendingImageBase64 = "";
            if (tvPendingAttachment != null) tvPendingAttachment.setVisibility(View.GONE);
            sendChatMessage(currentMode, q, imgB64, imgMime, ttsOn[0]);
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
            waitingForPhoto = false;
            pendingImageBase64 = "";
            callbacks.onStopSpeaking();
            if (activeSheet == sheet) {
                activeSheet = null;
                messagesContainer = null;
                messagesScroll = null;
                tvPendingAttachment = null;
            }
        });
        sheet.show();
    }

    private void showGenerateMediaDialog(@NonNull String action) {
        if (isSending) {
            toast("انتظر اكتمال الطلب الحالي أولاً...");
            return;
        }
        boolean isStory = "storyboard".equals(action);
        EditText et = ShabramantModelsAndUtils.createInput(activity,
                isStory ? "اكتب فكرة الفيديو أو الإعلان (مثال: إعلان لمطعم مشويات في شبرامنت)"
                        : "صف الصورة المطلوبة (مثال: بوستر عرض خصم 30% لمحل موبايلات بأسلوب حديث)");
        et.setMinLines(3);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(8));
        box.addView(et);

        final String targetMode = currentMode;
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
                    runKaramMediaGeneration(targetMode, action, p);
                })
                .show();
    }

    private void runKaramMediaGeneration(@NonNull String targetMode, @NonNull String action, @NonNull String prompt) {
        if (isSending) {
            toast("كرم AI يعمل على طلب آخر، انتظر لحظة...");
            return;
        }
        isSending = true;
        boolean isStory = "storyboard".equals(action);
        appendMessage(targetMode, "user", (isStory ? "🎬 طلب ستوري بورد: " : "🎨 طلب صورة AI: ") + prompt, "");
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
                        String err = extractWorkerError(res, "تعذر توليد الوسائط حالياً");
                        activity.runOnUiThread(() -> {
                            isSending = false;
                            appendMessage(targetMode, "model", "تعذر التوليد حالياً: " + err, "");
                        });
                        return;
                    }
                    if (isStory) {
                        JSONArray scenes = res.optJSONArray("scenes");
                        StringBuilder sb = new StringBuilder("🎬 تم تجهيز ستوري بورد ذكي:\n\n");
                        String firstImgSource = "";
                        if (scenes != null) {
                            for (int i = 0; i < scenes.length(); i++) {
                                JSONObject sc = scenes.optJSONObject(i);
                                if (sc == null) continue;
                                sb.append("• المشهد ").append(sc.optInt("sceneNumber", i + 1))
                                        .append(": ").append(sc.optString("narration")).append("\n");
                                if (firstImgSource.isEmpty()) {
                                    firstImgSource = sc.optString("imageDataUrl");
                                }
                            }
                        }
                        final String savedPath = persistImageSourceToCache(firstImgSource);
                        final String textOut = sb.toString().trim();
                        activity.runOnUiThread(() -> {
                            isSending = false;
                            appendMessage(targetMode, "model", textOut, savedPath);
                        });
                    } else {
                        String imgSource = res.optString("dataUrl");
                        if (imgSource.isEmpty()) {
                            String b64 = res.optString("imageBase64");
                            String mime = res.optString("mimeType", "image/png");
                            if (!b64.isEmpty()) imgSource = "data:" + mime + ";base64," + b64;
                            else imgSource = res.optString("imageUrl");
                        }
                        final String savedPath = persistImageSourceToCache(imgSource);
                        String provider = res.optString("provider", "Karam Media AI");
                        activity.runOnUiThread(() -> {
                            isSending = false;
                            appendMessage(targetMode, "model",
                                    "✨ تم توليد الصورة بنجاح عبر (" + provider + ")", savedPath);
                        });
                    }
                }
            } catch (Throwable t) {
                activity.runOnUiThread(() -> {
                    isSending = false;
                    appendMessage(targetMode, "model", "حدث خطأ أثناء الاتصال بمحرك صور كرم AI، حاول مرة أخرى.", "");
                });
            }
        }).start();
    }

    private String extractWorkerError(@NonNull JSONObject res, @NonNull String fallback) {
        JSONObject errObj = res.optJSONObject("error");
        if (errObj != null) {
            String msg = errObj.optString("message").trim();
            if (!msg.isEmpty()) return msg;
        }
        String errStr = res.optString("error").trim();
        if (!errStr.isEmpty() && !errStr.startsWith("{")) return errStr;
        String msg = res.optString("message").trim();
        return msg.isEmpty() ? fallback : msg;
    }

    /**
     * يحفظ الصورة المولّدة كملف داخل مجلد cache (بدلاً من تخزين Base64 ضخم داخل SharedPreferences)
     * أو يرجع رابط https مباشرة لتحميله عبر Glide بدون حظر الخيط الرئيسي.
     */
    @NonNull
    private String persistImageSourceToCache(@NonNull String imgSource) {
        if (imgSource.isEmpty()) return "";
        if (imgSource.startsWith("https://") || imgSource.startsWith("http://")) {
            return imgSource;
        }
        if (!imgSource.startsWith("data:")) return "";
        try {
            int comma = imgSource.indexOf(',');
            if (comma <= 0) return "";
            byte[] decoded = Base64.decode(imgSource.substring(comma + 1), Base64.DEFAULT);
            if (decoded == null || decoded.length == 0) return "";
            File dir = new File(activity.getCacheDir(), MEDIA_CACHE_DIR);
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            pruneCacheDir(dir, 20);
            File outFile = new File(dir, "ai_" + System.currentTimeMillis() + ".jpg");
            Bitmap bmp = BitmapFactory.decodeByteArray(decoded, 0, decoded.length);
            if (bmp != null) {
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos);
                } finally {
                    if (!bmp.isRecycled()) bmp.recycle();
                }
                return outFile.getAbsolutePath();
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private void pruneCacheDir(@NonNull File dir, int maxFiles) {
        try {
            File[] files = dir.listFiles();
            if (files == null || files.length <= maxFiles) return;
            java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (int i = 0; i < files.length - maxFiles; i++) {
                //noinspection ResultOfMethodCallIgnored
                files[i].delete();
            }
        } catch (Throwable ignored) {}
    }

    private void sendChatMessage(@NonNull String targetMode, @NonNull String userText,
                                 @NonNull String imgB64, @NonNull String imgMime, boolean speakReply) {
        isSending = true;
        // قراءة السجل السابق قبل إضافة الرسالة الجديدة لتفادي إرسال دور user مكرر لـ Gemini
        final List<JSONObject> prevHistory = loadHistory(targetMode);

        String displayUser = imgB64.isEmpty() ? userText : ("📷 [صورة مرفقة]\n" + userText);
        appendMessage(targetMode, "user", displayUser, "");
        appendTempStatus("كرم AI يكتب الإجابة الآن...");

        JSONArray histArr = new JSONArray();
        int start = Math.max(0, prevHistory.size() - 6);
        for (int i = start; i < prevHistory.size(); i++) {
            JSONObject h = prevHistory.get(i);
            String t = h.optString("text", "").trim();
            if (t.isEmpty()) continue;
            try {
                JSONObject item = new JSONObject();
                item.put("role", "model".equals(h.optString("role")) ? "model" : "user");
                item.put("text", t);
                histArr.put(item);
            } catch (Exception ignored) {}
        }

        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "karam_ai_chat");
            payload.put("mode", targetMode);
            payload.put("prompt", userText);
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
                    finishChatSuccess(targetMode, reply, speakReply);
                } else {
                    callKaramGasFallback(targetMode, userText, imgB64, imgMime, prevHistory, speakReply);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                callKaramGasFallback(targetMode, userText, imgB64, imgMime, prevHistory, speakReply);
            }
        });
    }

    private void callKaramGasFallback(@NonNull String targetMode, @NonNull String userText,
                                      @NonNull String imgB64, @NonNull String imgMime,
                                      @NonNull List<JSONObject> prevHistory, boolean speakReply) {
        new Thread(() -> {
            try {
                JSONArray contents = new JSONArray();
                String lastRole = "";
                int start = Math.max(0, prevHistory.size() - 6);
                for (int i = start; i < prevHistory.size(); i++) {
                    JSONObject h = prevHistory.get(i);
                    String txt = h.optString("text").trim();
                    if (txt.isEmpty()) continue;
                    String role = "model".equals(h.optString("role")) ? "model" : "user";
                    if (role.equals(lastRole)) continue; // منع تكرار نفس الدور متتالياً
                    JSONObject c = new JSONObject();
                    c.put("role", role);
                    JSONArray parts = new JSONArray();
                    parts.put(new JSONObject().put("text", txt));
                    c.put("parts", parts);
                    contents.put(c);
                    lastRole = role;
                }
                // لو انتهى السجل بدور user، أضف رد model مختصر للحفاظ على تناوب الأدوار
                if ("user".equals(lastRole)) {
                    JSONObject filler = new JSONObject();
                    filler.put("role", "model");
                    filler.put("parts", new JSONArray().put(new JSONObject().put("text", "حسناً.")));
                    contents.put(filler);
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
                body.put("systemInstruction", buildSystemPrompt(targetMode));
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
                            appendMessage(targetMode, "model", "تعذر الحصول على رد الآن، تأكد من الاتصال بالإنترنت وحاول مجدداً.", "");
                        });
                    } else {
                        final String finalReply = reply;
                        activity.runOnUiThread(() -> finishChatSuccess(targetMode, finalReply, speakReply));
                    }
                }
            } catch (Throwable t) {
                activity.runOnUiThread(() -> {
                    isSending = false;
                    appendMessage(targetMode, "model", "تعذر الاتصال بمحرك كرم AI حالياً، حاول مرة أخرى بعد لحظات.", "");
                });
            }
        }).start();
    }

    private void finishChatSuccess(@NonNull String targetMode, @NonNull String reply, boolean speakReply) {
        isSending = false;
        appendMessage(targetMode, "model", reply, "");
        if (speakReply && isAlive() && activeSheet != null && activeSheet.isShowing()
                && targetMode.equals(currentMode)) {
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
                JSONObject p = parts.optJSONObject(i);
                if (p == null || p.optBoolean("thought", false)) continue;
                String t = p.optString("text");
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
                               @NonNull String text, @NonNull String imageRef) {
        List<JSONObject> list = loadHistory(mode);
        JSONObject item = new JSONObject();
        try {
            item.put("role", role);
            item.put("text", text);
            if (!imageRef.isEmpty() && !imageRef.startsWith("data:")) {
                item.put("imageRef", imageRef);
            }
            item.put("ts", System.currentTimeMillis());
        } catch (Exception ignored) {}
        list.add(item);
        while (list.size() > 30) list.remove(0);
        saveHistory(mode, list);
        if (mode.equals(currentMode)) {
            renderMessages();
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
            String imgRef = m.optString("imageRef");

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

            if (!imgRef.isEmpty()) {
                ImageView iv = buildGeneratedImageView(imgRef);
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

    @Nullable
    private ImageView buildGeneratedImageView(@NonNull String imgRef) {
        if (!isAlive() || imgRef.isEmpty()) return null;
        try {
            ImageView iv = new ImageView(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(240), dp(240));
            lp.topMargin = dp(8);
            iv.setLayoutParams(lp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (imgRef.startsWith("https://") || imgRef.startsWith("http://")) {
                Glide.with(activity).load(imgRef).centerCrop().into(iv);
            } else {
                File f = new File(imgRef);
                if (!f.exists()) return null;
                Glide.with(activity).load(f).centerCrop().into(iv);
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
            messagesScroll.post(() -> {
                if (messagesScroll != null) messagesScroll.fullScroll(View.FOCUS_DOWN);
            });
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
