package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.gms.maps.model.LatLng;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.karamegy.it.ShabramantModelsAndUtils.ProductEntry;
import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * مركز خدمات المدينة الذكي لشبرامنت لايف:
 * 1) مؤشر حالة المرافق الحي (كهرباء / مياه / غاز / طرق) + تحكم الأدمن اليدوي.
 * 2) دليل المواصلات وخطوط الميكروباص والتسعيرة الرسمية + تعديل الأدمن المباشر.
 * 3) نداء «أقرب صنايعي متاح الآن» + عرض الصنايعية الموثقين.
 * 4) التنبيه الجغرافي الذكي للبلاغات القريبة (<= 600 متر).
 * 5) كاش الدليل الكامل للعمل 100% بدون إنترنت (Full Offline-First).
 * 6) محرك الأوامر الصوتية التنفيذية بالعامية المصرية (Voice-to-Action).
 */
public final class ShabramantCityHubHelper {

    public interface Callbacks {
        String getAppName();
        boolean isAdmin();
        Location getUserLocation();
        List<ServiceItem> getAllLoadedServices();
        void onOpenReportDetails(@NonNull ShabramantDynamicHelper.SectionItem report);
        void onOpenAllReports();
        void onStartInAppRoute(@NonNull LatLng dest, @NonNull String label, @NonNull Runnable externalMaps);
        void onOpenBusinessProfile(@NonNull ServiceItem item);
        void onStartPrivateChat(@NonNull ServiceItem item);
        void onOpenMyChats();
        void onOpenCoupons();
        void onOpenCategory(@NonNull String categoryKey);
        void onSpeakText(@NonNull String arabicText);
        void onUiRefreshRequested();
        default void onOpenCommunityModule(@NonNull String moduleKey) {}
    }

    public static final String SECTION_TRANSPORT = "transport_routes";
    public static final String SECTION_ARTISAN_REQUESTS = "artisan_requests";
    private static final String OFFLINE_PREFS = "shabramant_offline_directory_cache";
    private static final String UTIL_BAR_TAG = "shabramant_live_utilities_bar";
    private static final String NEARBY_ALERT_TAG = "shabramant_nearby_geo_alert";

    private static final String[][] DEFAULT_TRANSPORT_LINES = {
            {"شبرامنت ⇄ الجيزة / ميدان الجيزة", "ميكروباص", "10 - 12 جنيه", "موقف شبرامنت الرئيسي (ترعة المريوطية)", "5:30 ص – 12:00 ص", "29.9472", "31.1975"},
            {"شبرامنت ⇄ المنيب / الدائري", "ميكروباص", "8 - 10 جنيه", "كوبري شبرامنت الرئيسي", "5:30 ص – 1:00 ص", "29.9465", "31.1968"},
            {"شبرامنت ⇄ الهرم / المريوطية", "ميكروباص", "9 - 11 جنيه", "طريق المريوطية شبرامنت", "6:00 ص – 12:00 ص", "29.9488", "31.1981"},
            {"شبرامنت ⇄ أبو النمرس", "ميكروباص / تمناية", "5 - 7 جنيه", "موقف أبو النمرس بشبرامنت", "6:00 ص – 11:30 م", "29.9455", "31.1990"},
            {"شبرامنت ⇄ سقارة / البدرشين", "ميكروباص", "8 - 10 جنيه", "طريق سقارة السياحي", "6:00 ص – 11:00 م", "29.9420", "31.1960"},
            {"توصيلة داخلية (شوارع شبرامنت)", "توك توك", "10 - 20 جنيه", "حسب المسافة داخل البلد", "24 ساعة", "29.9465", "31.1968"}
    };

    private final AppCompatActivity activity;
    private final ShabramantDynamicHelper dynamicHelper;
    private final Callbacks callbacks;
    private final SharedPreferences offlinePrefs;
    private final List<ShabramantDynamicHelper.SectionItem> remoteTransportRoutes = new ArrayList<>();

    public ShabramantCityHubHelper(@NonNull AppCompatActivity activity,
                                   @NonNull ShabramantDynamicHelper dynamicHelper,
                                   @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.dynamicHelper = dynamicHelper;
        this.callbacks = callbacks;
        this.offlinePrefs = activity.getSharedPreferences(OFFLINE_PREFS, Context.MODE_PRIVATE);
    }

    // ==================== 1) مؤشر حالة المرافق الحي + تحكم الأدمن اليدوي ====================

    public void renderLiveUtilitiesStrip(@NonNull LinearLayout container,
                                         @NonNull List<ShabramantDynamicHelper.SectionItem> approvedReports) {
        if (!isAlive()) return;
        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            if (UTIL_BAR_TAG.equals(container.getChildAt(i).getTag())) {
                container.removeViewAt(i);
            }
        }
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_LIVE_UTILITIES)) {
            return;
        }

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        MaterialCardView card = new MaterialCardView(activity);
        card.setTag(UTIL_BAR_TAG);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(0f);
        ShabramantModelsAndUtils.applyCardTheme(activity, card);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(12), dp(10), dp(12), dp(10));

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView tvTitle = makeText("حالة مرافق شبرامنت الآن", 12.5f, true, primaryText());
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(tvTitle);

        if (callbacks.isAdmin()) {
            TextView tvEdit = ShabramantModelsAndUtils.createBadgeView(activity, "تعديل الحالة ★", "#0F766E", "#FFFFFF");
            tvEdit.setOnClickListener(v -> showAdminUtilitiesOverrideDialog());
            header.addView(tvEdit);
        }
        inner.addView(header);

        HorizontalScrollView hs = new HorizontalScrollView(activity);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(7), 0, dp(2));

        String[][] defs = {
                {ShabramantFeatureControls.UTIL_ELECTRICITY, "⚡ كهرباء", "كهرب"},
                {ShabramantFeatureControls.UTIL_WATER, "💧 مياه", "مياه|ميه|صرف"},
                {ShabramantFeatureControls.UTIL_GAS, "🔥 غاز", "غاز"},
                {ShabramantFeatureControls.UTIL_ROADS, "🛣️ الطرق", "طريق|زحم|مرور|حفر"}
        };
        for (String[] def : defs) {
            String state = resolveUtilityState(def[0], def[2], approvedReports);
            String label = def[1] + ": " + utilityLabelAr(state);
            String bgHex = "outage".equals(state) ? (night ? "#3B1D1E" : "#FEE2E2")
                    : ("alert".equals(state) ? (night ? "#3B2A10" : "#FEF3C7")
                    : (night ? "#0D2B24" : "#DCFCE7"));
            String fgHex = "outage".equals(state) ? (night ? "#FCA5A5" : "#991B1B")
                    : ("alert".equals(state) ? (night ? "#FCD34D" : "#92400E")
                    : (night ? "#6EE7B7" : "#166534"));
            TextView pill = ShabramantModelsAndUtils.createBadgeView(activity, label, bgHex, fgHex);
            pill.setOnClickListener(v -> {
                if (callbacks.isAdmin()) showAdminUtilitiesOverrideDialog();
                else callbacks.onOpenAllReports();
            });
            row.addView(pill);
        }
        hs.addView(row);
        inner.addView(hs);

        String note = ShabramantFeatureControls.getUtilityNote(activity);
        if (!note.isEmpty()) {
            TextView tvNote = makeText("ملاحظة الإدارة: " + note, 11.5f, false,
                    ShabramantModelsAndUtils.accentGreenTextColor(activity));
            tvNote.setPadding(0, dp(5), 0, 0);
            inner.addView(tvNote);
        }

        card.addView(inner);
        container.addView(card, 0);
    }

    private String resolveUtilityState(@NonNull String key, @NonNull String keywordsRegex,
                                       @NonNull List<ShabramantDynamicHelper.SectionItem> reports) {
        String manual = ShabramantFeatureControls.getUtilityOverride(activity, key);
        if (!"auto".equals(manual)) return manual;
        String[] kws = keywordsRegex.split("\\|");
        for (ShabramantDynamicHelper.SectionItem r : reports) {
            if ("resolved".equalsIgnoreCase(r.status)) continue;
            String hay = (r.type + " " + r.bestHeading() + " " + r.bestContent()).toLowerCase(Locale.ROOT);
            for (String kw : kws) {
                if (hay.contains(kw)) {
                    return r.pinned ? "outage" : "alert";
                }
            }
        }
        return "ok";
    }

    private String utilityLabelAr(String state) {
        if ("outage".equals(state)) return "عطل";
        if ("alert".equals(state)) return "بلاغ";
        return "مستقر ✓";
    }

    public void showAdminUtilitiesOverrideDialog() {
        if (!isAlive() || !callbacks.isAdmin()) return;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(form);

        String[] optKeys = {"auto", "ok", "alert", "outage"};
        String[] optLabels = {"تلقائي من البلاغات", "مستقر ✓", "تنبيه / صيانة", "عطل / انقطاع"};

        Spinner spElec = addUtilSpinner(form, "⚡ حالة الكهرباء:", optKeys, optLabels,
                ShabramantFeatureControls.getUtilityOverride(activity, ShabramantFeatureControls.UTIL_ELECTRICITY));
        Spinner spWater = addUtilSpinner(form, "💧 حالة المياه والصرف:", optKeys, optLabels,
                ShabramantFeatureControls.getUtilityOverride(activity, ShabramantFeatureControls.UTIL_WATER));
        Spinner spGas = addUtilSpinner(form, "🔥 حالة الغاز:", optKeys, optLabels,
                ShabramantFeatureControls.getUtilityOverride(activity, ShabramantFeatureControls.UTIL_GAS));
        Spinner spRoads = addUtilSpinner(form, "🛣️ حالة الطرق والمرور:", optKeys, optLabels,
                ShabramantFeatureControls.getUtilityOverride(activity, ShabramantFeatureControls.UTIL_ROADS));

        EditText etNote = new EditText(activity);
        etNote.setHint("ملاحظة فورية تظهر أسفل شريط المرافق (اختياري)");
        etNote.setText(ShabramantFeatureControls.getUtilityNote(activity));
        form.addView(etNote);

        new AlertDialog.Builder(activity)
                .setTitle("التحكم في حالة مرافق شبرامنت ★")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ وتحديث", (d, w) -> {
                    ShabramantFeatureControls.setUtilityStatus(
                            activity,
                            optKeys[spElec.getSelectedItemPosition()],
                            optKeys[spWater.getSelectedItemPosition()],
                            optKeys[spGas.getSelectedItemPosition()],
                            optKeys[spRoads.getSelectedItemPosition()],
                            etNote.getText().toString().trim(),
                            () -> {
                                if (isAlive()) {
                                    toast("تم تحديث حالة المرافق بنجاح ✓");
                                    callbacks.onUiRefreshRequested();
                                }
                            });
                })
                .show();
    }

    private Spinner addUtilSpinner(LinearLayout parent, String title, String[] keys, String[] labels, String current) {
        TextView tv = makeText(title, 12.5f, true, primaryText());
        tv.setPadding(0, dp(6), 0, dp(2));
        parent.addView(tv);
        Spinner sp = new Spinner(activity);
        sp.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, labels));
        int idx = 0;
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(current)) { idx = i; break; }
        sp.setSelection(idx);
        parent.addView(sp);
        return sp;
    }

    // ==================== 2) دليل المواصلات وخطوط الميكروباص بالتسعيرة الرسمية ====================

    public void syncTransportRoutes() {
        JSONObject pl = new JSONObject();
        try {
            pl.put("action", "list_items");
            pl.put("section", SECTION_TRANSPORT);
        } catch (Exception ignored) {}
        dynamicHelper.postAction(pl, false, new ShabramantDynamicHelper.JsonCallback() {
            @Override public void onSuccess(@NonNull JSONObject json) {
                remoteTransportRoutes.clear();
                JSONArray arr = json.optJSONArray("items");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null || !o.optBoolean("active", true)) continue;
                        remoteTransportRoutes.add(new ShabramantDynamicHelper.SectionItem(
                                o.optString("id", "tr_" + i), SECTION_TRANSPORT,
                                o.optString("title", ""), o.optString("message", ""),
                                o.optString("body", ""), o.optString("details", ""),
                                o.optString("category", "transport"), o.optString("type", "ميكروباص"),
                                "", o.optString("location", ""), o.optString("address", ""),
                                o.optString("phone", ""), o.optString("whatsapp", ""),
                                o.optString("price", ""), o.optString("unit", ""),
                                "", "", o.optString("status", "approved"), true,
                                o.optBoolean("pinned", false), o.optInt("sortOrder", 10),
                                "", "", "", ""));
                    }
                }
            }
            @Override public void onError(@NonNull String message) {}
        });
    }

    public void showTransportGuideSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_TRANSPORT_GUIDE)
                && !callbacks.isAdmin()) {
            toast("دليل المواصلات متوقف مؤقتاً من الإدارة");
            return;
        }
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(18));

        BottomSheetDialog[] ref = new BottomSheetDialog[1];

        // خطوط مضافة/محدّثة من الإدارة أولاً
        for (ShabramantDynamicHelper.SectionItem r : remoteTransportRoutes) {
            box.addView(buildTransportCard(
                    r.bestHeading(),
                    r.type.isEmpty() ? "مواصلات" : r.type,
                    r.formattedPrice().isEmpty() ? "حسب المسافة" : r.formattedPrice(),
                    r.bestLocation().isEmpty() ? "موقف شبرامنت الرئيسي" : r.bestLocation(),
                    r.bestContent(),
                    r.hasLocation() ? new LatLng(r.lat, r.lng) : ShabramantModelsAndUtils.SHABRAMANT_CENTER,
                    ref));
        }

        // الخطوط الأساسية الثابتة لدليل شبرامنت
        for (String[] line : DEFAULT_TRANSPORT_LINES) {
            double lat = Double.parseDouble(line[5]);
            double lng = Double.parseDouble(line[6]);
            box.addView(buildTransportCard(
                    line[0], line[1], line[2], line[3], "مواعيد التشغيل: " + line[4],
                    new LatLng(lat, lng), ref));
        }

        ref[0] = showSheet(
                "دليل مواصلات شبرامنت والتسعيرة 🚐",
                "أقرب مواقف الميكروباص والتسعيرة الرسمية وخطوط السير",
                box,
                callbacks.isAdmin() ? "+ إدارة الخطوط والأجرة ★" : "عرض قسم النقل والدليفري",
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    if (callbacks.isAdmin()) dynamicHelper.openAdminSection(SECTION_TRANSPORT, "خطوط المواصلات والتسعيرة");
                    else callbacks.onOpenCategory("transport");
                });
    }

    private View buildTransportCard(String routeTitle, String vehicleType, String fare,
                                    String standLocation, String notes, LatLng standPos,
                                    BottomSheetDialog[] sheetRef) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(dp(1));
        ShabramantModelsAndUtils.applyCardTheme(activity, card);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(ShabramantModelsAndUtils.createBadgeView(activity, vehicleType, "#DBEAFE", "#1E40AF"));
        top.addView(ShabramantModelsAndUtils.createBadgeView(activity, "الأجرة: " + fare, "#E1F5EE", "#0F6E56"));
        inner.addView(top);

        TextView tvTitle = makeText(routeTitle, 15f, true, primaryText());
        tvTitle.setPadding(0, dp(6), 0, dp(2));
        inner.addView(tvTitle);
        inner.addView(makeText("الموقف: " + standLocation, 12.5f, false, secondaryText()));
        if (!TextUtils.isEmpty(notes)) {
            inner.addView(makeText(notes, 11.5f, false, ShabramantModelsAndUtils.accentGreenTextColor(activity)));
        }

        MaterialButton bRoute = ShabramantModelsAndUtils.createActionButton(activity, "توجيه للموقف على الخريطة", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        rLp.topMargin = dp(8);
        bRoute.setLayoutParams(rLp);
        bRoute.setOnClickListener(v -> {
            if (sheetRef[0] != null) sheetRef[0].dismiss();
            callbacks.onStartInAppRoute(standPos, routeTitle, () -> {
                try {
                    android.content.Intent mapIntent = new android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + standPos.latitude + "," + standPos.longitude));
                    activity.startActivity(mapIntent);
                } catch (Throwable ignored) {
                }
            });
        });
        inner.addView(bRoute);

        card.addView(inner);
        return card;
    }

    // ==================== 3) نداء «أقرب صنايعي متاح الآن» ====================

    public void showArtisanDispatchSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_ARTISAN_DISPATCH)
                && !callbacks.isAdmin()) {
            toast("خدمة نداء الصنايعي متوقفة مؤقتاً من الإدارة");
            return;
        }

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(18));

        String[] crafts = {"سباك", "كهربائي منازل", "فني تكييف وثلاجات", "نجار", "نقاش ودهانات", "ألوميتال وحداد", "فني غسالات وسخانات", "صيانة عامة"};
        box.addView(makeText("اختر التخصص المطلوب:", 13f, true, primaryText()));
        Spinner spCraft = new Spinner(activity);
        spCraft.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, crafts));
        box.addView(spCraft);

        EditText etStreet = new EditText(activity);
        etStreet.setHint("الشارع أو المنطقة في شبرامنت *");
        EditText etIssue = new EditText(activity);
        etIssue.setHint("وصف المشكلة باختصار (مثال: تسريب مياه بالمطبخ) *");
        etIssue.setMinLines(2);
        EditText etPhone = new EditText(activity);
        etPhone.setHint("رقم هاتفك للتواصل الفوري *");
        etPhone.setInputType(android.text.InputType.TYPE_CLASS_PHONE);

        box.addView(etStreet);
        box.addView(etIssue);
        box.addView(etPhone);

        BottomSheetDialog[] ref = new BottomSheetDialog[1];

        // عرض الصنايعية الموثقين المتاحين حالياً من الدليل فوراً
        List<ServiceItem> artisans = new ArrayList<>();
        for (ServiceItem s : callbacks.getAllLoadedServices()) {
            if ("crafts".equalsIgnoreCase(s.category) || "utilities".equalsIgnoreCase(s.category)) {
                artisans.add(s);
            }
        }
        if (!artisans.isEmpty()) {
            TextView tvReady = makeText("صنايعية موثقون متاحون للتواصل الفوري (" + artisans.size() + "):", 13.5f, true,
                    ShabramantModelsAndUtils.accentGreenTextColor(activity));
            tvReady.setPadding(0, dp(12), 0, dp(6));
            box.addView(tvReady);

            int lim = Math.min(5, artisans.size());
            for (int i = 0; i < lim; i++) {
                ServiceItem art = artisans.get(i);
                MaterialCardView c = new MaterialCardView(activity);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                cLp.bottomMargin = dp(8);
                c.setLayoutParams(cLp);
                c.setRadius(dp(14));
                c.setCardElevation(0f);
                ShabramantModelsAndUtils.applyCardTheme(activity, c);

                LinearLayout in = new LinearLayout(activity);
                in.setOrientation(LinearLayout.VERTICAL);
                in.setPadding(dp(12), dp(10), dp(12), dp(10));
                in.addView(makeText(art.name + (art.verified ? " ✓" : ""), 14f, true, primaryText()));
                if (!art.address.isEmpty()) in.addView(makeText(art.address, 12f, false, secondaryText()));

                HorizontalScrollView hs = new HorizontalScrollView(activity);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout act = new LinearLayout(activity);
                act.setOrientation(LinearLayout.HORIZONTAL);
                act.setPadding(0, dp(6), 0, 0);
                if (!art.phone.isEmpty()) {
                    MaterialButton bc = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#0F6E56", "#FFFFFF");
                    bc.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, art.phone));
                    act.addView(bc);
                }
                String wa = !art.whatsapp.isEmpty() ? art.whatsapp : art.phone;
                if (!wa.isEmpty()) {
                    MaterialButton bw = ShabramantModelsAndUtils.createActionButton(activity, "واتساب", "#DCFCE7", "#166534");
                    bw.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, wa, "طلب صنايعي: " + crafts[spCraft.getSelectedItemPosition()], callbacks.getAppName()));
                    act.addView(bw);
                }
                MaterialButton bch = ShabramantModelsAndUtils.createActionButton(activity, "محادثة خاصة", "#DBEAFE", "#1E40AF");
                bch.setOnClickListener(v -> {
                    if (ref[0] != null) ref[0].dismiss();
                    callbacks.onStartPrivateChat(art);
                });
                act.addView(bch);
                hs.addView(act);
                in.addView(hs);
                c.addView(in);
                box.addView(c);
            }
        }

        ref[0] = showSheet(
                "نداء أقرب صنايعي متاح الآن 🔧",
                "أرسل طلبك الفوري أو تواصل مباشرة مع الصنايعية الموثّقين",
                box,
                "إرسال طلب صنايعي الآن",
                () -> {
                    String street = etStreet.getText().toString().trim();
                    String issue = etIssue.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (street.isEmpty() || issue.isEmpty() || phone.isEmpty()) {
                        toast("أكمل الشارع والوصف ورقم الهاتف أولاً");
                        return;
                    }
                    String craft = crafts[Math.max(0, spCraft.getSelectedItemPosition())];
                    ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                            activity,
                            com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null
                                    && !com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().isAnonymous(),
                            callbacks.isAdmin(),
                            afterLogin -> {
                                toast("يرجى تسجيل الدخول بحساب Google أولاً لإرسال طلب صنايعي");
                            },
                            () -> {
                                JSONObject pl = new JSONObject();
                                try {
                                    pl.put("action", "submit_item");
                                    pl.put("section", "city_reports");
                                    pl.put("type", "طلب صنايعي: " + craft);
                                    pl.put("title", "مطلوب " + craft + " في " + street);
                                    pl.put("details", issue + "\nالشارع: " + street);
                                    pl.put("body", issue);
                                    pl.put("location", street);
                                    pl.put("phone", phone);
                                } catch (Exception ignored) {}
                                dynamicHelper.postAction(pl, true, new ShabramantDynamicHelper.JsonCallback() {
                                    @Override public void onSuccess(@NonNull JSONObject json) {
                                        if (ref[0] != null) ref[0].dismiss();
                                        toast("تم إرسال طلب الـ " + craft + " بنجاح! سيتواصل معك أقرب فني ✓");
                                        callbacks.onOpenCategory("crafts");
                                    }
                                    @Override public void onError(@NonNull String message) {
                                        toast("تعذر إرسال الطلب: " + message);
                                    }
                                });
                            });
                });
    }

    // ==================== 4) التنبيه الجغرافي الذكي (Nearby Approved Report <= 600m) ====================

    public void renderNearbyReportAlertIfClose(@NonNull LinearLayout container,
                                               @NonNull List<ShabramantDynamicHelper.SectionItem> approvedReports) {
        if (!isAlive()) return;
        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            if (NEARBY_ALERT_TAG.equals(container.getChildAt(i).getTag())) {
                container.removeViewAt(i);
            }
        }
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_NEARBY_ALERTS)) {
            return;
        }
        Location userLoc = callbacks.getUserLocation();
        if (userLoc == null || approvedReports.isEmpty()) return;

        ShabramantDynamicHelper.SectionItem nearest = null;
        float bestDist = 600f;
        float[] res = new float[1];
        for (ShabramantDynamicHelper.SectionItem rep : approvedReports) {
            if (!rep.hasLocation() || "resolved".equalsIgnoreCase(rep.status)) continue;
            Location.distanceBetween(userLoc.getLatitude(), userLoc.getLongitude(), rep.lat, rep.lng, res);
            if (res[0] <= bestDist) {
                bestDist = res[0];
                nearest = rep;
            }
        }
        if (nearest == null) return;

        final ShabramantDynamicHelper.SectionItem targetRep = nearest;
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        MaterialCardView card = new MaterialCardView(activity);
        card.setTag(NEARBY_ALERT_TAG);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(Color.parseColor(night ? "#3B1D1E" : "#FEF2F2"));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(Color.parseColor("#DC2626"));
        card.setOnClickListener(v -> callbacks.onOpenReportDetails(targetRep));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(12), dp(10), dp(12), dp(10));
        inner.addView(makeText("📍 تنبيه قريب من موقعك (" + ShabramantModelsAndUtils.formatDistance(bestDist) + ")",
                12.5f, true, Color.parseColor(night ? "#FCA5A5" : "#991B1B")));
        inner.addView(makeText(targetRep.bestHeading() + " — اضغط للتفاصيل والتحذير",
                12f, false, primaryText()));
        card.addView(inner);
        container.addView(card, 0);
    }

    // ==================== 5) الوضع الكامل بدون إنترنت (Offline-First Directory Cache) ====================

    public void cacheServicesForCategory(@NonNull String categoryKey, @NonNull List<ServiceItem> items) {
        if (items.isEmpty()) return;
        JSONArray arr = new JSONArray();
        for (ServiceItem it : items) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("ownerUid", it.ownerUid);
                o.put("name", it.name);
                o.put("category", it.category);
                o.put("phone", it.phone);
                o.put("whatsapp", it.whatsapp);
                o.put("address", it.address);
                o.put("description", it.description);
                o.put("workingHours", it.workingHours);
                o.put("delivery", it.delivery);
                if (it.isOpen != null) o.put("isOpen", it.isOpen);
                o.put("verified", it.verified);
                o.put("status", it.status);
                o.put("logoUrl", it.logoUrl);
                o.put("coverUrl", it.coverUrl);
                o.put("rating", it.rating);
                o.put("mapsUrl", it.mapsUrl);
                if (it.position != null) {
                    o.put("lat", it.position.latitude);
                    o.put("lng", it.position.longitude);
                }
                JSONArray pArr = new JSONArray();
                for (ProductEntry p : it.products) {
                    JSONObject po = new JSONObject();
                    po.put("name", p.name);
                    po.put("price", p.price);
                    po.put("unit", p.unit);
                    if (!p.imageUrl.isEmpty()) po.put("imageUrl", p.imageUrl);
                    pArr.put(po);
                }
                o.put("products", pArr);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        offlinePrefs.edit()
                .putString("cat_" + categoryKey, arr.toString())
                .putLong("cat_ms_" + categoryKey, System.currentTimeMillis())
                .apply();
    }

    public List<ServiceItem> loadCachedServicesForCategory(@NonNull String categoryKey) {
        List<ServiceItem> out = new ArrayList<>();
        String raw = offlinePrefs.getString("cat_" + categoryKey, "");
        if (raw.isEmpty() && !"all".equals(categoryKey)) {
            // محاولة التصفية من كاش "all" الكلي
            String allRaw = offlinePrefs.getString("cat_all", "");
            if (!allRaw.isEmpty()) {
                for (ServiceItem it : deserializeServices(allRaw)) {
                    if (categoryKey.equalsIgnoreCase(it.category)) out.add(it);
                }
                return out;
            }
        }
        return deserializeServices(raw);
    }

    private List<ServiceItem> deserializeServices(String raw) {
        List<ServiceItem> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                List<ProductEntry> prods = new ArrayList<>();
                JSONArray pArr = o.optJSONArray("products");
                if (pArr != null) {
                    for (int j = 0; j < pArr.length(); j++) {
                        JSONObject po = pArr.optJSONObject(j);
                        if (po != null) {
                            prods.add(new ProductEntry(
                                    po.optString("name"),
                                    po.optString("price"),
                                    po.optString("unit"),
                                    po.optString("imageUrl")));
                        }
                    }
                }
                LatLng pos = (o.has("lat") && o.has("lng")) ? new LatLng(o.optDouble("lat"), o.optDouble("lng")) : null;
                Boolean isOpen = o.has("isOpen") ? o.optBoolean("isOpen") : null;
                out.add(new ServiceItem(
                        o.optString("id"), o.optString("ownerUid"), o.optString("name"),
                        o.optString("category"), o.optString("phone"), o.optString("whatsapp"),
                        o.optString("address"), o.optString("description"), o.optString("workingHours"),
                        prods, o.optBoolean("delivery", false), isOpen, o.optBoolean("verified", false),
                        o.optString("status", "approved"), "", o.optString("logoUrl"), o.optString("coverUrl"),
                        pos, "offline_cache", o.optDouble("rating", 0.0), o.optString("mapsUrl")));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ==================== 6) محرك الأوامر الصوتية التنفيذية بالعامية المصرية (Voice-to-Action) ====================

    public boolean tryHandleVoiceActionCommand(@NonNull String spokenText) {
        String q = spokenText.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return false;

        // 1) اختصارات فورية للأقسام الجديدة
        if (q.contains("مواصلات") || q.contains("أجرة") || q.contains("اجرة") || q.contains("ميكروباص") || q.contains("الموقف")) {
            callbacks.onSpeakText("حاضر، بفتحلك دليل مواصلات شبرامنت والتسعيرة الرسمية.");
            showTransportGuideSheet();
            return true;
        }
        if ((q.contains("عايز") || q.contains("محتاج") || q.contains("هات") || q.contains("ابعت"))
                && (q.contains("سباك") || q.contains("كهربائي") || q.contains("صنايعي") || q.contains("نجار") || q.contains("تكييف"))) {
            callbacks.onSpeakText("حاضر، بفتحلك نداء أقرب صنايعي متاح في شبرامنت الآن.");
            showArtisanDispatchSheet();
            return true;
        }
        if (q.contains("كوبون") || q.contains("خصم") || q.contains("عروض")) {
            callbacks.onSpeakText("تفضل كوبونات الخصم الحصرية في شبرامنت.");
            callbacks.onOpenCoupons();
            return true;
        }
        if (q.contains("رسائلي") || q.contains("محادثاتي") || q.contains("الشات")) {
            callbacks.onSpeakText("بفتحلك صندوق المحادثات الخاصة الآن.");
            callbacks.onOpenMyChats();
            return true;
        }
        boolean explicitOpen = q.startsWith("افتح") || q.startsWith("وريني") || q.startsWith("ادخل")
                || q.startsWith("شغل") || q.split("\\s+").length <= 2;
        if (explicitOpen) {
            if (q.contains("الجروب") || q.contains("المنتدى") || q.contains("حالات الجيران")) {
                callbacks.onSpeakText("بفتحلك الجروب العام وحالات أهالي شبرامنت.");
                callbacks.onOpenCommunityModule("public_group");
                return true;
            }
            if (q.contains("بروفايلي") || q.contains("هويتي") || q.contains("ملفي الشخصي")) {
                callbacks.onSpeakText("بفتحلك بروفايلك الشخصي المتكامل.");
                callbacks.onOpenCommunityModule("rich_profile");
                return true;
            }
            if (q.contains("مستعمل") || q.contains("مقايضة") || q.contains("سوق الجيران")) {
                callbacks.onSpeakText("بفتحلك سوق جيران شبرامنت للمستعمل والمقايضة.");
                callbacks.onOpenCommunityModule("used_market");
                return true;
            }
            if (q.contains("احجز عياد") || q.contains("رقم دور") || q.contains("حجز دور") || q.contains("طابور العياد")) {
                callbacks.onSpeakText("بفتحلك نظام حجز دور العيادات والمعامل أونلاين.");
                callbacks.onOpenCommunityModule("clinic_queue");
                return true;
            }
            if (q.contains("وظائف") || q.contains("بوابة التوظيف")) {
                callbacks.onSpeakText("بفتحلك بوابة وظائف وفرص عمل شبرامنت الآن.");
                callbacks.onOpenCommunityModule("local_jobs");
                return true;
            }
            if (q.contains("بنك الخير") || q.contains("التكافل")) {
                callbacks.onSpeakText("بفتحلك بنك الخير ومتبرعي الدم في شبرامنت.");
                callbacks.onOpenCommunityModule("charity_bank");
                return true;
            }
            if (q.contains("المفقودات") || q.contains("موجودات")) {
                callbacks.onSpeakText("بفتحلك دليل المفقودات والموجودات بالصورة والخريطة.");
                callbacks.onOpenCommunityModule("lost_found");
                return true;
            }
            if (q.contains("كابتن دليفري") || q.contains("دليفري موحد")) {
                callbacks.onSpeakText("بفتحلك مجمع الطلبات وكباتن التوصيل بشبرامنت.");
                callbacks.onOpenCommunityModule("unified_delivery");
                return true;
            }
            if (q.contains("السناتر") || q.contains("الطلاب") || q.contains("التعليمي")) {
                callbacks.onSpeakText("بفتحلك ركن الطلاب والسناتر والمذكرات المجانية.");
                callbacks.onOpenCommunityModule("edu_hub");
                return true;
            }
            if (q.contains("المشاوير") || q.contains("كاربول")) {
                callbacks.onSpeakText("بفتحلك المشاوير التشاركية من شبرامنت الآن.");
                callbacks.onOpenCommunityModule("carpool_rides");
                return true;
            }
        }

        // 2) أمر توجيه مباشر لـ «أقرب صيدلية / عيادة / مطعم / سوبرماركت...» مع فلاتر مفتوح/توصيل
        boolean wantsNav = q.contains("وديني") || q.contains("ودينى") || q.contains("خدني")
                || q.contains("افتحلي الطريق") || q.contains("ارسم المسار") || q.contains("اتجاهات");
        if (!wantsNav) return false;

        String targetCat = "";
        if (q.contains("صيدلي")) targetCat = "pharmacies";
        else if (q.contains("عياد") || q.contains("دكتور") || q.contains("مستشف")) targetCat = "clinics";
        else if (q.contains("مطعم") || q.contains("مشويات") || q.contains("أكل") || q.contains("اكل")) targetCat = "food";
        else if (q.contains("سوبر") || q.contains("مخبز") || q.contains("فرن")) targetCat = "grocery";
        else if (q.contains("معمل") || q.contains("تحاليل")) targetCat = "labs";
        else if (q.contains("بيطري")) targetCat = "vet";
        else if (q.contains("بنك") || q.contains("atm") || q.contains("صراف")) targetCat = "banks_atm";

        boolean mustBeOpen = q.contains("مفتوح") || q.contains("شغال") || q.contains("نوبتج") || q.contains("دلوقتي");
        boolean mustDeliver = q.contains("توصيل") || q.contains("دليفري");

        List<ServiceItem> pool = new ArrayList<>(callbacks.getAllLoadedServices());
        if (pool.isEmpty() && !targetCat.isEmpty()) {
            pool.addAll(loadCachedServicesForCategory(targetCat));
        }
        if (pool.isEmpty()) {
            pool.addAll(loadCachedServicesForCategory("all"));
        }

        List<ServiceItem> matches = new ArrayList<>();
        for (ServiceItem it : pool) {
            if (it.position == null) continue;
            if (!targetCat.isEmpty() && !targetCat.equalsIgnoreCase(it.category)) continue;
            if (mustBeOpen && Boolean.FALSE.equals(it.isOpen)) continue;
            if (mustDeliver && !it.delivery) continue;
            matches.add(it);
        }
        if (matches.isEmpty()) return false;

        Location refLoc = callbacks.getUserLocation();
        LatLng origin = refLoc != null
                ? new LatLng(refLoc.getLatitude(), refLoc.getLongitude())
                : ShabramantModelsAndUtils.SHABRAMANT_CENTER;
        Collections.sort(matches, (a, b) -> {
            float[] ra = new float[1];
            float[] rb = new float[1];
            Location.distanceBetween(origin.latitude, origin.longitude, a.position.latitude, a.position.longitude, ra);
            Location.distanceBetween(origin.latitude, origin.longitude, b.position.latitude, b.position.longitude, rb);
            return Float.compare(ra[0], rb[0]);
        });

        ServiceItem best = matches.get(0);
        callbacks.onSpeakText("تمام، لقيتلك " + best.name + " وجاري رسم المسار ليه فوراً.");
        callbacks.onStartInAppRoute(best.position, best.name, () -> ShabramantModelsAndUtils.openDirections(activity, best));
        return true;
    }

    // ==================== أدوات مساعدة ====================

    private BottomSheetDialog showSheet(@NonNull String title, @NonNull String subtitle,
                                        @NonNull View body, String primaryLabel, Runnable primaryAction) {
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(night ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF"));
        float topR = dp(24);
        bg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        root.setBackground(bg);

        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.setMargins(0, dp(10), 0, dp(8));
        handle.setLayoutParams(hLp);
        handle.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, night ? "#3B4554" : "#CBD5E1"));
        root.addView(handle);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(2), dp(18), dp(8));
        header.addView(makeText(title, 17f, true, primaryText()));
        header.addView(makeText(subtitle, 12f, false, secondaryText()));
        root.addView(header);

        NestedScrollView scroll = new NestedScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(body);
        int maxH = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.62f);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxH));

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(dp(18), dp(10), dp(18), dp(16));
        if (!TextUtils.isEmpty(primaryLabel) && primaryAction != null) {
            MaterialButton bP = ShabramantModelsAndUtils.createActionButton(activity, primaryLabel, "#0F6E56", "#FFFFFF");
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            pLp.setMarginEnd(dp(8));
            bP.setLayoutParams(pLp);
            bP.setOnClickListener(v -> primaryAction.run());
            footer.addView(bP);
        }
        MaterialButton bC = new MaterialButton(activity, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        bC.setText("إغلاق");
        bC.setTextColor(primaryText());
        bC.setStrokeColor(ColorStateList.valueOf(Color.parseColor(night ? "#3B4554" : "#CBD5E1")));
        bC.setCornerRadius(dp(12));
        bC.setLayoutParams(new LinearLayout.LayoutParams(
                TextUtils.isEmpty(primaryLabel) ? LinearLayout.LayoutParams.MATCH_PARENT : LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(42)));
        bC.setOnClickListener(v -> sheet.dismiss());
        footer.addView(bC);
        root.addView(footer);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            footer.setPadding(dp(18), dp(10), dp(18), sys.bottom + dp(16));
            return insets;
        });

        sheet.setContentView(root);
        sheet.setOnShowListener(d -> {
            View bs = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) {
                bs.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bs);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });
        sheet.show();
        return sheet;
    }

    private boolean isAlive() { return !activity.isFinishing() && !activity.isDestroyed(); }
    private int dp(int v) { return ShabramantModelsAndUtils.dp(activity, v); }
    private int primaryText() { return ShabramantModelsAndUtils.primaryTextColor(activity); }
    private int secondaryText() { return ShabramantModelsAndUtils.secondaryTextColor(activity); }
    private void toast(String msg) { Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show(); }

    private TextView makeText(String txt, float sp, boolean bold, int color) {
        TextView tv = new TextView(activity);
        tv.setText(txt);
        tv.setTextSize(sp);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(color);
        return tv;
    }
}
