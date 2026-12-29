package io.github.karamegy.it;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * ملف مساعد مستقل يربط MainActivity.java بالكامل بقدرات السيرفر (index_3.js - dynamic-expandable-v2)
 * بدون تضخيم ملف MainActivity.java أو تغيير تصميم XML.
 *
 * يشمل:
 *  - جلب وكاش إعدادات التطبيق الديناميكية (get_app_config) والأقسام والإعلان وأرقام الطوارئ.
 *  - دمج أرقام الطوارئ الأساسية (123، 122، 180، 121، 125) مع أرقام السيرفر (مثل الغاز).
 *  - جلب تنبيهات المدينة (city_alerts) مع فحص active وexpiresAt وstatus وpinned ودمجها مع announcement.
 *  - بورصة الأسعار (list_market_prices) مع فلتر الأقسام والترتيب والوحدة والملاحظات والصور.
 *  - نداءات التبرع بالدم (blood_requests) مع الفلترة وأزرار الاتصال والواتساب وإتاحة الإرسال عند فتحه.
 *  - إرسال بلاغات المواطنين (submit_item -> city_reports) بالمصادقة الآمنة والتحديث التلقائي للتوكن عند 401.
 *  - عرض بطاقات market_prices وsection_items الراجعة من رد Gemini داخل الحاوية الحالية.
 *  - تصفح والمشاركة في أي أقسام مخصصة جديدة (customSections / sections_data).
 *  - لوحة إدارة ديناميكية كاملة (الإعدادات، الطوارئ، الأقسام، البورصة، التنبيهات، الدم، البلاغات، الأقسام المخصصة، حذف نشاط).
 */
public class ShabramantDynamicHelper {

    public interface LocationCaptureCallback {
        void onLocationCaptured(@NonNull Location location);
    }

    public interface HostCallbacks {
        default void onConfigUpdated(@NonNull AppConfig config) {}
        default void onAdminFlagChanged(boolean isAdmin) {}
        default void onCategoryPicked(@NonNull String categoryKey) {}
        default void onRequestGoogleSignIn(@NonNull Runnable afterLogin) {}
        default void onAlertBannerChanged(boolean visible, @NonNull String text) {}
        default void onApprovedReportsUpdated(@NonNull List<SectionItem> reports) {}
        default void onOpenReportDetails(@NonNull SectionItem report) {}
        default void onRequestLocationCapture(@NonNull LocationCaptureCallback callback) {}
        default void onHighlightsChanged(@NonNull String summary, @NonNull String updatedLabel) {}
        default void onGasEmergencyChanged(@NonNull String gasNumber) {}
        default Location getCurrentLocation() { return null; }
        default boolean isLocalAdmin() { return false; }
        default boolean hasAdminPermission(@NonNull String perm) { return isLocalAdmin(); }
        default void onAdminSessionUpdated(boolean isAdmin, boolean isSuperAdmin, @NonNull String role, @NonNull JSONObject permissions) {}
        default void onRequestImagePick() {}
        default void onSponsoredAdsUpdated(@NonNull List<SectionItem> ads) {}
        default void onOpenAdBusinessByHint(@NonNull String name, @NonNull String phone) {}
        default void onOpenSponsoredAd(@NonNull SectionItem ad) { onOpenAdBusinessByHint(ad.bestHeading(), ad.phone); }
    }

    public interface JsonCallback {
        void onSuccess(@NonNull JSONObject json);
        void onError(@NonNull String message);
    }

    public static final class CategoryEntry {
        public final String key;
        public final String label;
        public final String icon;
        public final boolean active;
        public final int sortOrder;
        public final List<String> keywords;
        public final String description;
        public final boolean publicRead;
        public final boolean allowUserSubmit;
        public final boolean allowAnonSubmit;
        public final boolean autoApprove;

        CategoryEntry(String key, String label, String icon, boolean active, int sortOrder,
                      List<String> keywords, String description, boolean publicRead,
                      boolean allowUserSubmit, boolean allowAnonSubmit, boolean autoApprove) {
            this.key = safeStr(key);
            this.label = safeStr(label);
            this.icon = safeStr(icon);
            this.active = active;
            this.sortOrder = sortOrder;
            this.keywords = keywords == null ? new ArrayList<>() : keywords;
            this.description = safeStr(description);
            this.publicRead = publicRead;
            this.allowUserSubmit = allowUserSubmit;
            this.allowAnonSubmit = allowAnonSubmit;
            this.autoApprove = autoApprove;
        }
    }

    public static final class EmergencyEntry {
        public final String label;
        public final String number;

        EmergencyEntry(String label, String number) {
            this.label = safeStr(label);
            this.number = safeStr(number);
        }
    }

    public static final class AppConfig {
        public String appName = "شبرامنت لايف";
        public String cityName = "شبرامنت، أبو النمرس، الجيزة";
        public int version = 1;
        public String aiModel = "";
        public String assistantSystemHint = "";
        public String announcement = "";
        public boolean strictCategories = false;
        public int servicesQueryLimit = 300;
        public int cacheTtlMs = 60000;
        public final List<CategoryEntry> serviceCategories = new ArrayList<>();
        public final List<CategoryEntry> marketCategories = new ArrayList<>();
        public final List<CategoryEntry> customSections = new ArrayList<>();
        public final List<EmergencyEntry> emergencyNumbers = new ArrayList<>();
        public final List<String> extraStopWords = new ArrayList<>();
        public final List<String> extraPriceKeywords = new ArrayList<>();
        public String updatedAt = "";
    }

    public static final class MarketPriceItem {
        public final String id;
        public final String item;
        public final String price;
        public final Double priceValue;
        public final String unit;
        public final String category;
        public final String notes;
        public final String imageUrl;
        public final int sortOrder;
        public final boolean active;
        public final String updatedAt;

        MarketPriceItem(String id, String item, String price, Double priceValue, String unit,
                        String category, String notes, String imageUrl, int sortOrder,
                        boolean active, String updatedAt) {
            this.id = safeStr(id);
            this.item = safeStr(item);
            this.price = safeStr(price);
            this.priceValue = priceValue;
            this.unit = safeStr(unit);
            this.category = safeStr(category).isEmpty() ? "general" : safeStr(category);
            this.notes = safeStr(notes);
            this.imageUrl = safeStr(imageUrl);
            this.sortOrder = sortOrder;
            this.active = active;
            this.updatedAt = safeStr(updatedAt);
        }

        public String formattedPrice() {
            if (price.isEmpty()) return unit.isEmpty() ? "-" : unit;
            if (!unit.isEmpty() && !price.toLowerCase(Locale.ROOT).contains(unit.toLowerCase(Locale.ROOT))) {
                return price + " " + unit;
            }
            return price;
        }
    }

    public static final class SectionItem {
        public final String id;
        public final String section;
        public final String title;
        public final String message;
        public final String body;
        public final String details;
        public final String category;
        public final String type;
        public final String bloodType;
        public final String location;
        public final String address;
        public final String phone;
        public final String whatsapp;
        public final String price;
        public final String unit;
        public final String imageUrl;
        public final String linkUrl;
        public final String status;
        public final boolean active;
        public final boolean pinned;
        public final int sortOrder;
        public final String expiresAt;
        public final String adminNote;
        public final String createdAt;
        public final String updatedAt;
        public final Double lat;
        public final Double lng;

        SectionItem(String id, String section, String title, String message, String body,
                    String details, String category, String type, String bloodType,
                    String location, String address, String phone, String whatsapp,
                    String price, String unit, String imageUrl, String linkUrl,
                    String status, boolean active, boolean pinned, int sortOrder,
                    String expiresAt, String adminNote, String createdAt, String updatedAt) {
            this(id, section, title, message, body, details, category, type, bloodType,
                    location, address, phone, whatsapp, price, unit, imageUrl, linkUrl,
                    status, active, pinned, sortOrder, expiresAt, adminNote, createdAt, updatedAt,
                    null, null);
        }

        SectionItem(String id, String section, String title, String message, String body,
                    String details, String category, String type, String bloodType,
                    String location, String address, String phone, String whatsapp,
                    String price, String unit, String imageUrl, String linkUrl,
                    String status, boolean active, boolean pinned, int sortOrder,
                    String expiresAt, String adminNote, String createdAt, String updatedAt,
                    Double lat, Double lng) {
            this.id = safeStr(id);
            this.section = safeStr(section);
            this.title = safeStr(title);
            this.message = safeStr(message);
            this.body = safeStr(body);
            this.details = safeStr(details);
            this.category = safeStr(category).isEmpty() ? "general" : safeStr(category);
            this.type = safeStr(type);
            this.bloodType = safeStr(bloodType);
            this.location = safeStr(location);
            this.address = safeStr(address);
            this.phone = safeStr(phone);
            this.whatsapp = safeStr(whatsapp);
            this.price = safeStr(price);
            this.unit = safeStr(unit);
            this.imageUrl = safeStr(imageUrl);
            this.linkUrl = safeStr(linkUrl);
            this.status = safeStr(status).isEmpty() ? "approved" : safeStr(status);
            this.active = active;
            this.pinned = pinned;
            this.sortOrder = sortOrder;
            this.expiresAt = safeStr(expiresAt);
            this.adminNote = safeStr(adminNote);
            this.createdAt = safeStr(createdAt);
            this.updatedAt = safeStr(updatedAt);
            this.lat = lat;
            this.lng = lng;
        }

        public boolean hasLocation() {
            return lat != null && lng != null
                    && isFiniteCompat(lat) && isFiniteCompat(lng)
                    && Math.abs(lat) <= 90.0 && Math.abs(lng) <= 180.0
                    && !(Math.abs(lat) < 0.0001 && Math.abs(lng) < 0.0001);
        }

        public String bestHeading() {
            if (!title.isEmpty()) return title;
            if (!message.isEmpty()) return message;
            if (!bloodType.isEmpty()) return "فصيلة " + bloodType;
            if (!type.isEmpty()) return type;
            return "عنصر";
        }

        public String bestContent() {
            if (!details.isEmpty()) return details;
            if (!body.isEmpty()) return body;
            if (!message.isEmpty() && !message.equals(bestHeading())) return message;
            return "";
        }

        public String bestLocation() {
            return !address.isEmpty() ? address : location;
        }

        public String formattedPrice() {
            if (price.isEmpty()) return "";
            if (!unit.isEmpty() && !price.toLowerCase(Locale.ROOT).contains(unit.toLowerCase(Locale.ROOT))) {
                return price + " " + unit;
            }
            return price;
        }
    }

    private static final String PREFS_NAME = "shabramant_dynamic_prefs";
    private static final String KEY_CONFIG_JSON = "cached_app_config_json";
    private static final String KEY_CONFIG_SAVED_MS = "cached_app_config_ms";
    private static final String KEY_REPORTS_JSON = "cached_city_reports_json";
    private static final String KEY_MARKET_PRICES_JSON = "cached_market_prices_json";
    private static final String KEY_MARKET_PRICES_MS = "cached_market_prices_ms";
    private static final String SECTION_ADS = "sponsored_ads";
    private static final String KEY_ADS_JSON = "cached_sponsored_ads_json";
    private static final String AD_BANNER_TAG = "dyn_sponsored_ad_banner";
    private static final String SECTION_REPORT_TYPES = "report_types";
    private static final String KEY_REPORT_TYPES_JSON = "cached_report_types_json";
    private static final String[] DEFAULT_REPORT_TYPES = {
            "انقطاع مياه", "انقطاع كهرباء", "صرف صحي", "مشكلة طريق",
            "قمامة ونظافة", "إنارة شوارع", "أخرى"
    };
    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,47}$");
    private static final Pattern MODEL_PATTERN = Pattern.compile("^gemini-[a-z0-9.-]{2,60}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE_ONLY_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Pattern PRICE_PATTERN = Pattern.compile("^(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:[.,]\\d+)?)\\s*(.*)$");
    private static final Pattern THOUSANDS_PATTERN = Pattern.compile("^\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?$");
    private static final Pattern RANGE_REST_PATTERN = Pattern.compile("^(?:[-–—]|إلى|الى|الي)\\s*\\d");

    private static final String[] LEGACY_SECTION_KEYS = {"city_alerts", "blood_requests", "city_reports", SECTION_REPORT_TYPES};
    private static final String[] EXTRA_CARD_TAGS = {"dyn_extra_market_card", "dyn_extra_sections_card"};

    private static final String[][] CORE_EMERGENCY = {
            {"إسعاف", "123"},
            {"نجدة", "122"},
            {"مطافئ", "180"},
            {"كهرباء", "121"},
            {"مياه", "125"}
    };

    private final AppCompatActivity activity;
    private final String backendUrl;
    private final FirebaseAuth auth;
    private final OkHttpClient httpClient;
    private final HostCallbacks callbacks;
    private final SharedPreferences prefs;

    private AppConfig currentConfig = buildDefaultConfig();
    private final Map<String, String> serviceCategoryLabels = new LinkedHashMap<>();
    private final Map<String, String> marketCategoryLabels = new LinkedHashMap<>();

    private String latestUrgentAlertText = "";
    private boolean latestAlertLoaded = false;
    private boolean isAdminFromServer = false;
    private final List<SectionItem> cachedApprovedReports = new ArrayList<>();
    private final List<SectionItem> cachedReportTypeItems = new ArrayList<>();
    private final List<SectionItem> cachedApprovedAds = new ArrayList<>();
    public List<SectionItem> getApprovedAds() { return new ArrayList<>(cachedApprovedAds); }
    private int currentAdBannerIdx = 0;
    private final android.os.Handler adRotateHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable adRotateRunnable;
    private LinearLayout lastAdBannerContainer;
    private boolean lastAdBannerIsAdmin = false;
    private boolean adRotationPaused = false;

    public void stopAdAutoRotate() {
        adRotationPaused = true;
        if (adRotateRunnable != null) { adRotateHandler.removeCallbacks(adRotateRunnable); adRotateRunnable = null; }
    }

    public void resumeAdAutoRotate() {
        adRotationPaused = false;
        if (lastAdBannerContainer != null && cachedApprovedAds.size() > 1) scheduleNextAdRotation();
    }

    private void scheduleNextAdRotation() {
        if (adRotateRunnable != null) { adRotateHandler.removeCallbacks(adRotateRunnable); adRotateRunnable = null; }
        if (adRotationPaused || cachedApprovedAds.size() <= 1 || lastAdBannerContainer == null) return;
        adRotateRunnable = () -> {
            adRotateRunnable = null;
            if (!isAlive() || adRotationPaused || lastAdBannerContainer == null || !lastAdBannerContainer.isAttachedToWindow() || cachedApprovedAds.size() <= 1) return;
            View banner = null;
            for (int i = 0; i < lastAdBannerContainer.getChildCount(); i++) {
                View ch = lastAdBannerContainer.getChildAt(i);
                if (AD_BANNER_TAG.equals(ch.getTag())) { banner = ch; break; }
            }
            if (banner == null) return;
            if (banner.isShown() && banner.getGlobalVisibleRect(new android.graphics.Rect())) {
                currentAdBannerIdx = (currentAdBannerIdx + 1) % cachedApprovedAds.size();
                renderSponsoredAdBanner(lastAdBannerContainer, lastAdBannerIsAdmin);
            } else {
                scheduleNextAdRotation();
            }
        };
        adRotateHandler.postDelayed(adRotateRunnable, 5000L);
    }

    public void loadCachedAdsAndApply() {
        String raw = prefs.getString(KEY_ADS_JSON, "");
        if (raw.isEmpty()) return;
        try { applyApprovedAds(parseSectionItemsArray(new JSONArray(raw), SECTION_ADS)); } catch (JSONException ignored) {}
    }

    public void loadSponsoredAds() {
        JSONObject pl = new JSONObject();
        putSafe(pl, "action", "list_items"); putSafe(pl, "section", SECTION_ADS);
        postAction(pl, false, new JsonCallback() {
            @Override public void onSuccess(@NonNull JSONObject j) {
                JSONArray arr = j.optJSONArray("items");
                prefs.edit().putString(KEY_ADS_JSON, arr != null ? arr.toString() : "[]").apply();
                applyApprovedAds(parseSectionItemsArray(arr, SECTION_ADS));
            }
            @Override public void onError(@NonNull String m) {}
        });
    }

    private void applyApprovedAds(@NonNull List<SectionItem> raw) {
        List<SectionItem> valid = new ArrayList<>();
        for (SectionItem s : raw) { if (isPubliclyVisibleItem(s, true)) valid.add(s); }
        Collections.sort(valid, (a, b) -> {
            if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
            if (a.sortOrder != b.sortOrder) return Integer.compare(a.sortOrder, b.sortOrder);
            return b.updatedAt.compareTo(a.updatedAt);
        });
        cachedApprovedAds.clear(); cachedApprovedAds.addAll(valid);
        if (currentAdBannerIdx >= cachedApprovedAds.size()) currentAdBannerIdx = 0;
        callbacks.onSponsoredAdsUpdated(new ArrayList<>(cachedApprovedAds));
    }

    private void ensureAdsSectionRegistered(@NonNull Runnable onReady) {
        if (findCustomSection(SECTION_ADS) != null) { onReady.run(); return; }
        JSONObject pl = new JSONObject();
        putSafe(pl, "action", "admin_save_category"); putSafe(pl, "target", "sections");
        putSafe(pl, "key", SECTION_ADS); putSafe(pl, "label", "إعلانات وعروض شبرامنت");
        putSafe(pl, "sortOrder", 5); putSafe(pl, "active", true);
        putSafe(pl, "description", "المساحة الإعلانية المميزة للأنشطة والعروض");
        putSafe(pl, "publicRead", true); putSafe(pl, "allowUserSubmit", true);
        putSafe(pl, "allowAnonSubmit", false); putSafe(pl, "autoApprove", false);
        postAction(pl, true, new JsonCallback() {
            @Override public void onSuccess(@NonNull JSONObject j) { refreshAppConfig(false); onReady.run(); }
            @Override public void onError(@NonNull String m) { onReady.run(); }
        });
    }

    public void openAdminSponsoredAds() {
        ensureAdsSectionRegistered(() -> showAdminSectionItemsDialog(SECTION_ADS, "المساحة الإعلانية"));
    }

    public void openAdFormForBusiness(String bizName, String phone, String whatsapp, String address, String coverUrl, boolean asAdmin) {
        Runnable open = () -> showSponsoredAdFormDialog(bizName, phone, whatsapp, address, coverUrl, asAdmin);
        if (asAdmin) {
            ensureAdsSectionRegistered(open);
            return;
        }
        ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity,
                isSignedInWithGoogle(),
                callbacks.isLocalAdmin(),
                callbacks::onRequestGoogleSignIn,
                open);
    }

    private void showSponsoredAdFormDialog(String bizName, String phone, String whatsapp, String address, String coverUrl, boolean asAdmin) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);
        EditText etTitle = makeInput("اسم النشاط أو عنوان الإعلان *");
        EditText etBody = makeInput("تفاصيل العرض الإعلاني *"); etBody.setMinLines(3);
        EditText etPrice = makeInput("السعر أو الخصم (مثال: خصم 20% أو 150 جنيه)");
        EditText etLoc = makeInput("العنوان في شبرامنت");
        EditText etPhone = makeInput("رقم الهاتف / واتساب للتواصل *"); etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etExp = asAdmin ? makeInput("تاريخ انتهاء الإعلان (مثال: 2026-12-31)") : null;
        CheckBox cbPin = asAdmin ? new CheckBox(activity) : null;
        if (cbPin != null) { cbPin.setText("تثبيت في مقدمة الإعلانات"); cbPin.setChecked(true); }
        EditText etImg = makeInput("رابط صورة الإعلان https://");
        etTitle.setText(safeStr(bizName)); etLoc.setText(safeStr(address));
        etPhone.setText(!safeStr(phone).isEmpty() ? safeStr(phone) : safeStr(whatsapp));
        etImg.setText(safeStr(coverUrl));
        final AlertDialog[] dlgRef = new AlertDialog[1];
        form.addView(etTitle); form.addView(etBody); form.addView(etPrice); form.addView(etLoc); form.addView(etPhone);
        if (etExp != null) form.addView(etExp);
        if (cbPin != null) form.addView(cbPin);
        attachImageUploadPicker(form, etImg, dlgRef, safeStr(coverUrl));
        if (!asAdmin) form.addView(makeText("يُعرض الإعلان في واجهة التطبيق فور مراجعته وتفعيله من الإدارة.", 11.5f, false, secondaryTextColor()));

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(asAdmin ? "نشر إعلان ممول بالواجهة ★" : "طلب إعلان لنشاطك في شبرامنت ★")
                .setView(scroll).setNegativeButton("إلغاء", null)
                .setPositiveButton(asAdmin ? "نشر الإعلان الآن" : "إرسال طلب الإعلان", null).create();
        dlgRef[0] = dlg; dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeDynamicUploads > 0) { toast("انتظر اكتمال رفع صورة الإعلان أولاً"); return; }
            String t = etTitle.getText().toString().trim(), b = etBody.getText().toString().trim(), p = etPhone.getText().toString().trim();
            if (t.isEmpty()) { etTitle.setError("اكتب عنوان الإعلان أو اسم النشاط"); return; }
            if (b.isEmpty()) { etBody.setError("اكتب تفاصيل العرض الإعلاني"); return; }
            JSONObject pl = new JSONObject();
            putSafe(pl, "action", asAdmin ? "admin_save_item" : "submit_item");
            putSafe(pl, "section", SECTION_ADS);
            putSafe(pl, "title", t); putSafe(pl, "body", b); putSafe(pl, "details", b);
            putSafe(pl, "location", etLoc.getText().toString().trim());
            putSafe(pl, "phone", p); putSafe(pl, "whatsapp", !safeStr(whatsapp).isEmpty() ? safeStr(whatsapp) : p);
            String pr = etPrice.getText().toString().trim(); if (!pr.isEmpty()) putSafe(pl, "price", pr);
            String im = etImg.getText().toString().trim(); if (!im.isEmpty()) putSafe(pl, "imageUrl", im);
            if (asAdmin) {
                putSafe(pl, "status", "approved"); putSafe(pl, "active", true);
                putSafe(pl, "pinned", cbPin != null && cbPin.isChecked()); putSafe(pl, "sortOrder", 10);
                String exp = etExp == null ? "" : normalizeExpiresAt(etExp.getText().toString().trim());
                putSafe(pl, "expiresAt", exp.isEmpty() ? JSONObject.NULL : exp);
            }
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(pl, true, new JsonCallback() {
                @Override public void onSuccess(@NonNull JSONObject j) {
                    dlg.dismiss();
                    toast(asAdmin ? "تم نشر الإعلان في المساحة الإعلانية ✓" : "تم إرسال طلب الإعلان وسيتم مراجعته وتفعيله قريباً ✓");
                    if (asAdmin) loadSponsoredAds();
                }
                @Override public void onError(@NonNull String msg) {
                    if (!asAdmin) {
                        putSafe(pl, "section", "city_reports"); putSafe(pl, "type", "طلب إعلان نشاط");
                        postAction(pl, true, new JsonCallback() {
                            @Override public void onSuccess(@NonNull JSONObject j2) { dlg.dismiss(); toast("تم إرسال طلب الإعلان للإدارة بنجاح ✓"); }
                            @Override public void onError(@NonNull String m2) { dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true); toast(m2); }
                        });
                    } else { dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true); toast(msg); }
                }
            });
        });
    }

    public void renderSponsoredAdBanner(@NonNull LinearLayout container, boolean isAdminUser) {
        if (adRotateRunnable != null) { adRotateHandler.removeCallbacks(adRotateRunnable); adRotateRunnable = null; }
        lastAdBannerContainer = container;
        lastAdBannerIsAdmin = isAdminUser;
        boolean hadBanner = false;
        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            if (AD_BANNER_TAG.equals(container.getChildAt(i).getTag())) { container.removeViewAt(i); hadBanner = true; }
        }
        MaterialCardView card = createCard(10);
        card.setTag(AD_BANNER_TAG);
        card.setStrokeColor(Color.parseColor(isNightMode() ? "#F59E0B" : "#D97706"));
        card.setStrokeWidth(dp(1));
        LinearLayout inner = paddedVerticalLayout(12, 10);

        if (cachedApprovedAds.isEmpty()) {
            LinearLayout top = new LinearLayout(activity); top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(createBadge("مساحة إعلانية ★", "#FEF3C7", "#92400E"));
            TextView tvT = makeText("أعلن عن نشاطك أو عروضك هنا", 13.5f, true, primaryTextColor());
            tvT.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(tvT); inner.addView(top);
            inner.addView(makeText("اظهر في مقدمة شبرامنت لايف أمام جميع السكان مع صورة العرض والتواصل المباشر.", 12f, false, secondaryTextColor()));
            HorizontalScrollView hs = new HorizontalScrollView(activity); hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setPadding(0, dp(8), 0, 0);
            MaterialButton bAdv = actionBtn("أعلن عن نشاطك +", "#D97706", "#FFFFFF");
            bAdv.setOnClickListener(v -> openAdFormForBusiness("", "", "", "", "", isAdminUser));
            row.addView(bAdv);
            if (isAdminUser) {
                MaterialButton bAdm = actionBtn("إدارة الإعلانات", "#0F6E56", "#FFFFFF");
                bAdm.setOnClickListener(v -> openAdminSponsoredAds());
                row.addView(bAdm);
            }
            hs.addView(row); inner.addView(hs);
            card.addView(inner); container.addView(card, 0);
            return;
        }

        if (currentAdBannerIdx < 0 || currentAdBannerIdx >= cachedApprovedAds.size()) currentAdBannerIdx = 0;
        SectionItem ad = cachedApprovedAds.get(currentAdBannerIdx);

        if (!ad.imageUrl.isEmpty() && isAlive()) {
            ImageView iv = new ImageView(activity);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(125));
            ilp.bottomMargin = dp(8); iv.setLayoutParams(ilp); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(activity).load(ad.imageUrl).centerCrop().into(iv);
            inner.addView(iv);
        }

        LinearLayout top = new LinearLayout(activity); top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(createBadge("إعلان ممول ★", "#FEF3C7", "#92400E"));
        if (!ad.formattedPrice().isEmpty()) top.addView(createBadge(ad.formattedPrice(), "#E1F5EE", "#0F6E56"));
        View sp = new View(activity); sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f)); top.addView(sp);
        if (cachedApprovedAds.size() > 1) {
            TextView cnt = createBadge((currentAdBannerIdx + 1) + " / " + cachedApprovedAds.size() + " ›", isNightMode() ? "#242B35" : "#E5E7EB", isNightMode() ? "#E6EAF0" : "#1F2937");
            cnt.setOnClickListener(v -> { currentAdBannerIdx = (currentAdBannerIdx + 1) % cachedApprovedAds.size(); renderSponsoredAdBanner(container, isAdminUser); });
            top.addView(cnt);
        }
        inner.addView(top);

        TextView tvH = makeText(ad.bestHeading(), 15f, true, primaryTextColor()); tvH.setPadding(0, dp(5), 0, 0); inner.addView(tvH);
        String body = ad.bestContent();
        if (!body.isEmpty()) { TextView tvB = makeText(body, 12.5f, false, secondaryTextColor()); tvB.setMaxLines(2); tvB.setEllipsize(TextUtils.TruncateAt.END); inner.addView(tvB); }
        if (!ad.bestLocation().isEmpty()) inner.addView(makeText(ad.bestLocation(), 11.5f, false, accentGreenTextColor()));

        HorizontalScrollView hs = new HorizontalScrollView(activity); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setPadding(0, dp(8), 0, 0);
        if (!ad.phone.isEmpty()) { MaterialButton bc = actionBtn("اتصال", "#E1F5EE", "#0F6E56"); bc.setOnClickListener(v -> dialNumber(ad.phone)); row.addView(bc); }
        String wa = !ad.whatsapp.isEmpty() ? ad.whatsapp : ad.phone;
        if (!wa.isEmpty()) { MaterialButton bw = actionBtn("واتساب", "#DCFCE7", "#166534"); bw.setOnClickListener(v -> openWhatsApp(wa, ad.bestHeading())); row.addView(bw); }
        MaterialButton bp = actionBtn("عرض النشاط", "#D3E3FD", "#041E49");
        bp.setOnClickListener(v -> callbacks.onOpenSponsoredAd(ad)); row.addView(bp);
        MaterialButton ba = actionBtn("أعلن هنا +", "#FEF3C7", "#92400E");
        ba.setOnClickListener(v -> openAdFormForBusiness("", "", "", "", "", isAdminUser)); row.addView(ba);
        if (isAdminUser) { MaterialButton bm = actionBtn("إدارة", "#0F6E56", "#FFFFFF"); bm.setOnClickListener(v -> openAdminSponsoredAds()); row.addView(bm); }
        hs.addView(row); inner.addView(hs);
        card.addView(inner); container.addView(card, 0);
        if (hadBanner) { card.setAlpha(0.35f); card.animate().alpha(1f).setDuration(260L).start(); }
        if (cachedApprovedAds.size() > 1 && !adRotationPaused) scheduleNextAdRotation();
    }
    private EditText pendingDynImgInput;
    private ImageView pendingDynImgPreview;
    private TextView pendingDynImgStatus;
    private MaterialButton pendingDynPickBtn;
    private AlertDialog[] pendingDynDlgHolder;
    private String pendingDynFallbackUrl = "";
    private int activeDynamicUploads = 0;

    public void clearPendingImagePick() { pendingDynImgInput = null; pendingDynImgPreview = null; }

    public boolean handlePickedImage(Uri uri) {
        if (uri == null || pendingDynImgInput == null) return false;
        final EditText targetIn = pendingDynImgInput;
        final ImageView targetIv = pendingDynImgPreview;
        final TextView targetSt = pendingDynImgStatus;
        final MaterialButton pickBtn = pendingDynPickBtn;
        final AlertDialog[] dlgH = pendingDynDlgHolder;
        final String fbUrl = pendingDynFallbackUrl;
        clearPendingImagePick();
        activeDynamicUploads++;
        if (pickBtn != null) pickBtn.setEnabled(false);
        if (dlgH != null && dlgH[0] != null && dlgH[0].getButton(AlertDialog.BUTTON_POSITIVE) != null) dlgH[0].getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        if (targetSt != null) { targetSt.setTextColor(secondaryTextColor()); targetSt.setText("جاري ضغط ورفع الصورة..."); }
        if (targetIv != null && isAlive()) { targetIv.setVisibility(View.VISIBLE); Glide.with(activity).load(uri).centerCrop().into(targetIv); }
        new Thread(() -> {
            String b64 = compressDynImageToBase64(uri, 1280, 80);
            activity.runOnUiThread(() -> {
                if (!isAlive()) { activeDynamicUploads = 0; return; }
                Runnable doneUi = () -> {
                    activeDynamicUploads = Math.max(0, activeDynamicUploads - 1);
                    if (pickBtn != null) pickBtn.setEnabled(true);
                    if (activeDynamicUploads == 0 && dlgH != null && dlgH[0] != null && dlgH[0].getButton(AlertDialog.BUTTON_POSITIVE) != null) dlgH[0].getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                };
                if (b64 == null || b64.isEmpty()) {
                    doneUi.run();
                    if (targetSt != null) { targetSt.setTextColor(Color.parseColor("#DC2626")); targetSt.setText("تعذر قراءة أو ضغط الصورة المختارة"); }
                    return;
                }
                JSONObject pl = new JSONObject();
                putSafe(pl, "action", "upload_image"); putSafe(pl, "image_type", "cover");
                putSafe(pl, "mime_type", "image/jpeg"); putSafe(pl, "image_base64", b64);
                postAction(pl, true, new JsonCallback() {
                    @Override public void onSuccess(@NonNull JSONObject j) {
                        doneUi.run();
                        String u = firstNonEmpty(optCleanString(j, "url"), optCleanString(j, "image_url"), optCleanString(j, "imageUrl"));
                        if (u.isEmpty()) {
                            if (targetSt != null) { targetSt.setTextColor(Color.parseColor("#DC2626")); targetSt.setText("لم يُعد السيرفر رابط الصورة"); }
                            return;
                        }
                        targetIn.setText(u);
                        if (targetIv != null && isAlive()) Glide.with(activity).load(u).centerCrop().into(targetIv);
                        if (targetSt != null) { targetSt.setTextColor(accentGreenTextColor()); targetSt.setText("تم رفع الصورة بنجاح ✓"); }
                    }
                    @Override public void onError(@NonNull String msg) {
                        doneUi.run();
                        if (targetIv != null && isAlive() && !fbUrl.isEmpty()) Glide.with(activity).load(fbUrl).centerCrop().into(targetIv);
                        if (targetSt != null) { targetSt.setTextColor(Color.parseColor("#DC2626")); targetSt.setText("فشل الرفع: " + msg); }
                    }
                });
            });
        }).start();
        return true;
    }

    private void attachImageUploadPicker(LinearLayout form, EditText etImage, AlertDialog[] dlgHolder, String initialUrl) {
        String saved = safeStr(initialUrl);
        etImage.setVisibility(View.GONE);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        ImageView iv = new ImageView(activity);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(72), dp(54));
        ivLp.setMarginEnd(dp(10)); iv.setLayoutParams(ivLp);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(isNightMode() ? Color.parseColor("#2A313D") : Color.parseColor("#E5E7EB"));
        if (!saved.isEmpty() && isAlive()) Glide.with(activity).load(saved).centerCrop().into(iv);
        TextView tvSt = makeText(saved.isEmpty() ? "إرفاق صورة من المعرض (اختياري)" : "الصورة الحالية محفوظة ✓", 11.5f, false, saved.isEmpty() ? secondaryTextColor() : accentGreenTextColor());
        MaterialButton btn = actionBtn("اختر صورة من المعرض", "#0F6E56", "#FFFFFF");
        btn.setOnClickListener(v -> {
            pendingDynImgInput = etImage; pendingDynImgPreview = iv; pendingDynImgStatus = tvSt;
            pendingDynPickBtn = btn; pendingDynDlgHolder = dlgHolder; pendingDynFallbackUrl = etImage.getText().toString().trim();
            callbacks.onRequestImagePick();
        });
        row.addView(iv); row.addView(btn);
        TextView tvToggle = makeText("إدخال رابط مباشر (اختياري)", 11f, false, secondaryTextColor());
        tvToggle.setPadding(0, dp(2), 0, dp(6));
        tvToggle.setOnClickListener(v -> {
            boolean show = etImage.getVisibility() != View.VISIBLE;
            etImage.setVisibility(show ? View.VISIBLE : View.GONE);
            tvToggle.setText(show ? "إخفاء خانة الرابط" : "إدخال رابط مباشر (اختياري)");
        });
        form.addView(row); form.addView(tvSt); form.addView(tvToggle); form.addView(etImage);
    }

    private String compressDynImageToBase64(Uri uri, int maxDim, int quality) {
        try {
            android.graphics.BitmapFactory.Options b = new android.graphics.BitmapFactory.Options();
            b.inJustDecodeBounds = true;
            try (java.io.InputStream in = activity.getContentResolver().openInputStream(uri)) { if (in == null) return null; android.graphics.BitmapFactory.decodeStream(in, null, b); }
            if (b.outWidth <= 0 || b.outHeight <= 0) return null;
            int s = 1; while ((b.outWidth / s) > maxDim * 2 || (b.outHeight / s) > maxDim * 2) s *= 2;
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = s;
            android.graphics.Bitmap orig;
            try (java.io.InputStream in = activity.getContentResolver().openInputStream(uri)) { if (in == null) return null; orig = android.graphics.BitmapFactory.decodeStream(in, null, o); }
            if (orig == null) return null;
            int w = orig.getWidth(), h = orig.getHeight();
            android.graphics.Bitmap sc = orig;
            if (w > maxDim || h > maxDim) { float r = Math.min((float) maxDim / w, (float) maxDim / h); sc = android.graphics.Bitmap.createScaledBitmap(orig, Math.max(1, Math.round(w * r)), Math.max(1, Math.round(h * r)), true); }
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            sc.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out);
            if (sc != orig) sc.recycle(); orig.recycle();
            return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (Throwable e) { return null; }
    }

    public ShabramantDynamicHelper(@NonNull AppCompatActivity activity,
                                   @NonNull String backendUrl,
                                   @NonNull FirebaseAuth auth,
                                   @NonNull OkHttpClient httpClient,
                                   @NonNull HostCallbacks callbacks) {
        this.activity = activity;
        this.backendUrl = backendUrl;
        this.auth = auth;
        this.httpClient = httpClient;
        this.callbacks = callbacks;
        this.prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        rebuildLabelMaps();
    }

    // ==================== 1) الإعدادات الديناميكية (get_app_config) ====================

    public AppConfig getConfig() {
        return currentConfig;
    }

    public void resetAdminState() {
        isAdminFromServer = false;
    }

    public void loadCachedConfigAndApply() {
        String raw = prefs.getString(KEY_CONFIG_JSON, "");
        if (!raw.isEmpty()) {
            try {
                currentConfig = parseConfigObject(new JSONObject(raw));
                rebuildLabelMaps();
            } catch (JSONException ignored) {
                currentConfig = buildDefaultConfig();
                rebuildLabelMaps();
            }
        }
        applyConfigToHost();
    }

    public void refreshAppConfig(boolean showToastOnDone) {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "get_app_config");
        postAction(payload, false, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                JSONObject cfgObj = json.optJSONObject("config");
                if (cfgObj != null) {
                    currentConfig = parseConfigObject(cfgObj);
                    rebuildLabelMaps();
                    prefs.edit()
                            .putString(KEY_CONFIG_JSON, cfgObj.toString())
                            .putLong(KEY_CONFIG_SAVED_MS, System.currentTimeMillis())
                            .apply();
                    applyConfigToHost();
                    loadReportTypes();
                    if (showToastOnDone) toast("تم تحديث إعدادات وأقسام التطبيق");
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (showToastOnDone) toast("تعذر تحديث الإعدادات: " + message);
            }
        });
    }

    private void applyConfigToHost() {
        callbacks.onConfigUpdated(currentConfig);
        callbacks.onGasEmergencyChanged(findGasEmergencyNumber());
        applyAlertBannerState(false);
    }

    private void rebuildLabelMaps() {
        serviceCategoryLabels.clear();
        for (CategoryEntry c : currentConfig.serviceCategories) {
            if (c.active) serviceCategoryLabels.put(c.key, c.label);
        }
        if (!serviceCategoryLabels.containsKey("all")) {
            serviceCategoryLabels.put("all", "الكل");
        }
        marketCategoryLabels.clear();
        for (CategoryEntry c : currentConfig.marketCategories) {
            if (c.active) marketCategoryLabels.put(c.key, c.label);
        }
    }

    public String getServiceCategoryLabel(@NonNull String key) {
        String clean = safeStr(key);
        if (clean.isEmpty()) return "خدمات شبرامنت";
        String label = serviceCategoryLabels.get(clean);
        return label != null && !label.isEmpty() ? label : clean;
    }

    public String getMarketCategoryLabel(@NonNull String key) {
        String clean = safeStr(key);
        if (clean.isEmpty() || "general".equals(clean)) return "عام";
        String label = marketCategoryLabels.get(clean);
        return label != null && !label.isEmpty() ? label : clean;
    }

    public String[] getAllServiceCategoryKeys() {
        List<String> keys = new ArrayList<>();
        for (CategoryEntry c : currentConfig.serviceCategories) {
            if (c.active) keys.add(c.key);
        }
        if (keys.isEmpty()) keys.add("all");
        return keys.toArray(new String[0]);
    }

    public String[] getAllServiceCategoryLabels() {
        List<String> labels = new ArrayList<>();
        for (CategoryEntry c : currentConfig.serviceCategories) {
            if (c.active) labels.add(c.label);
        }
        if (labels.isEmpty()) labels.add("الكل");
        return labels.toArray(new String[0]);
    }

    public String[] getBusinessCategoryKeys() {
        return getBusinessCategoryKeys(null);
    }

    public String[] getBusinessCategoryKeys(String preserveKey) {
        List<String> keys = new ArrayList<>();
        for (CategoryEntry c : currentConfig.serviceCategories) {
            if (c.active && !"all".equals(c.key)) keys.add(c.key);
        }
        String cleanPreserve = safeStr(preserveKey);
        if (!cleanPreserve.isEmpty() && !keys.contains(cleanPreserve)) {
            keys.add(cleanPreserve);
        }
        if (keys.isEmpty()) keys.add("all");
        return keys.toArray(new String[0]);
    }

    public String[] getBusinessCategoryLabels(String preserveKey) {
        String[] keys = getBusinessCategoryKeys(preserveKey);
        String[] labels = new String[keys.length];
        for (int i = 0; i < keys.length; i++) {
            String k = keys[i];
            if ("all".equals(k)) {
                labels[i] = "عام (غير مصنف)";
            } else {
                String lbl = getServiceCategoryLabel(k);
                labels[i] = lbl.equals(k) ? k + " (قسم سابق)" : lbl;
            }
        }
        return labels;
    }

    public int findCategoryIndex(String[] keys, String targetKey) {
        String clean = safeStr(targetKey);
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(clean)) return i;
        }
        return 0;
    }

    /**
     * يحل خطأ البحث الذكي: إذا لم يطابق السؤال فئة مختلفة أو كانت الفئة الحالية هي الافتراضية،
     * يرسل "all" للسيرفر ليعتمد على inferCategory في index_3.js بدلاً من تفضيل الصيدليات خطأً.
     */
    public String resolveAssistantCategoryHint(String query, String selectedCategory) {
        return "all";
    }

    // ==================== 2) الطوارئ المدمجة (الأساسية + السيرفر) ====================

    public List<EmergencyEntry> getMergedEmergencyNumbers() {
        Map<String, EmergencyEntry> merged = new LinkedHashMap<>();
        for (String[] row : CORE_EMERGENCY) {
            merged.put(row[1], new EmergencyEntry(row[0], row[1]));
        }
        for (EmergencyEntry srv : currentConfig.emergencyNumbers) {
            String cleanNum = srv.number.replaceAll("[^0-9+#*]", "");
            if (!cleanNum.isEmpty()) {
                merged.put(cleanNum, new EmergencyEntry(srv.label, cleanNum));
            }
        }
        return new ArrayList<>(merged.values());
    }

    public String findGasEmergencyNumber() {
        for (EmergencyEntry e : currentConfig.emergencyNumbers) {
            String lower = e.label.toLowerCase(Locale.ROOT);
            if (lower.contains("غاز") || lower.contains("gas")) {
                return e.number;
            }
        }
        return "";
    }

    public void showEmergencyDialog() {
        List<EmergencyEntry> entries = getMergedEmergencyNumbers();
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            labels[i] = entries.get(i).label + " " + entries.get(i).number;
        }
        new AlertDialog.Builder(activity)
                .setTitle("أرقام الطوارئ الفورية")
                .setItems(labels, (d, which) -> dialNumber(entries.get(which).number))
                .setNegativeButton("إغلاق", null)
                .show();
    }

    // ==================== 3) تنبيهات المدينة (city_alerts + announcement) ====================

    public void loadCityAlerts(boolean showFeedbackIfEmpty) {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "list_items");
        putSafe(payload, "section", "city_alerts");

        postAction(payload, false, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                List<SectionItem> all = parseSectionItemsArray(json.optJSONArray("items"), "city_alerts");
                List<SectionItem> valid = new ArrayList<>();
                for (SectionItem s : all) {
                    if (isPubliclyVisibleItem(s, true)) valid.add(s);
                }
                latestAlertLoaded = true;
                if (!valid.isEmpty()) {
                    SectionItem top = valid.get(0);
                    String txt = !top.message.isEmpty() ? top.message
                            : (!top.title.isEmpty() ? top.title : top.body);
                    latestUrgentAlertText = txt;
                } else {
                    latestUrgentAlertText = "";
                }
                applyAlertBannerState(showFeedbackIfEmpty);
                if (showFeedbackIfEmpty && valid.size() > 1) {
                    showAlertsListDialog(valid);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (showFeedbackIfEmpty) {
                    callbacks.onAlertBannerChanged(true, "تعذر جلب التنبيهات حالياً — تحقق من الإنترنت.");
                }
            }
        });
    }

    private void applyAlertBannerState(boolean showFeedbackIfEmpty) {
        String textToShow = !latestUrgentAlertText.isEmpty()
                ? latestUrgentAlertText
                : safeStr(currentConfig.announcement);
        if (!textToShow.isEmpty()) {
            callbacks.onAlertBannerChanged(true, textToShow);
            callbacks.onHighlightsChanged(textToShow, "محدّث");
        } else if (showFeedbackIfEmpty && latestAlertLoaded) {
            callbacks.onAlertBannerChanged(true, "لا توجد تنبيهات عاجلة حالياً.");
        } else if (latestAlertLoaded) {
            callbacks.onAlertBannerChanged(false, "");
        }
    }

    private void showAlertsListDialog(@NonNull List<SectionItem> alerts) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = paddedVerticalLayout(18, 12);
        scroll.addView(box);

        for (SectionItem a : alerts) {
            MaterialCardView card = createCard(10);
            LinearLayout inner = paddedVerticalLayout(12, 10);
            if (a.pinned) {
                inner.addView(createBadge("عاجل ومثبّت", "#FEE2E2", "#991B1B"));
            }
            TextView tvTitle = makeText(!a.message.isEmpty() ? a.message : a.bestHeading(), 14.5f, true, primaryTextColor());
            tvTitle.setPadding(0, dp(4), 0, 0);
            inner.addView(tvTitle);
            if (!a.body.isEmpty() && !a.body.equals(a.message)) {
                inner.addView(makeText(a.body, 13f, false, secondaryTextColor()));
            }
            if (!a.updatedAt.isEmpty()) {
                inner.addView(makeText("آخر تحديث: " + formatFriendlyDate(a.updatedAt), 11.5f, false, secondaryTextColor()));
            }
            card.addView(inner);
            box.addView(card);
        }

        new AlertDialog.Builder(activity)
                .setTitle("تنبيهات شبرامنت (" + alerts.size() + ")")
                .setView(scroll)
                .setPositiveButton("إغلاق", null)
                .show();
    }

    // ==================== 3.5) البلاغات المعتمدة فوق الخريطة وعلى الدبابيس (city_reports) ====================

    public void loadCachedReportsAndApply() {
        loadCachedReportTypesAndApply();
        String raw = prefs.getString(KEY_REPORTS_JSON, "");
        if (raw.isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(raw);
            applyApprovedReportsFromRaw(parseSectionItemsArray(arr, "city_reports"));
        } catch (JSONException ignored) {
        }
    }

    public List<SectionItem> getApprovedReports() {
        return new ArrayList<>(cachedApprovedReports);
    }

    public void loadCachedReportTypesAndApply() {
        String raw = prefs.getString(KEY_REPORT_TYPES_JSON, "");
        if (raw.isEmpty()) return;
        try {
            applyReportTypeItems(parseSectionItemsArray(new JSONArray(raw), SECTION_REPORT_TYPES));
        } catch (JSONException ignored) {
        }
    }

    public void loadReportTypes() {
        JSONObject pl = new JSONObject();
        putSafe(pl, "action", "list_items");
        putSafe(pl, "section", SECTION_REPORT_TYPES);
        postAction(pl, false, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject j) {
                JSONArray arr = j.optJSONArray("items");
                prefs.edit().putString(KEY_REPORT_TYPES_JSON, arr != null ? arr.toString() : "[]").apply();
                applyReportTypeItems(parseSectionItemsArray(arr, SECTION_REPORT_TYPES));
            }

            @Override
            public void onError(@NonNull String m) {
            }
        });
    }

    private void applyReportTypeItems(@NonNull List<SectionItem> raw) {
        cachedReportTypeItems.clear();
        for (SectionItem item : raw) {
            if (isPubliclyVisibleItem(item, true) && !safeStr(item.title).isEmpty()) {
                cachedReportTypeItems.add(item);
            }
        }
    }

    public String[] getReportTypes(String preserveType) {
        Map<String, Integer> orderMap = new LinkedHashMap<>();
        for (int i = 0; i < DEFAULT_REPORT_TYPES.length; i++) {
            String def = DEFAULT_REPORT_TYPES[i];
            int ord = "أخرى".equals(def) ? 999 : ((i + 1) * 10);
            orderMap.put(def, ord);
        }

        Set<String> hiddenTitles = new LinkedHashSet<>();
        for (SectionItem item : cachedReportTypeItems) {
            String lbl = safeStr(item.title);
            if (lbl.isEmpty()) continue;
            if ("hidden".equalsIgnoreCase(safeStr(item.type))) {
                hiddenTitles.add(lbl);
            } else {
                hiddenTitles.remove(lbl);
                orderMap.put(lbl, item.sortOrder);
            }
        }

        for (String h : hiddenTitles) {
            orderMap.remove(h);
        }

        List<Map.Entry<String, Integer>> entries = new ArrayList<>(orderMap.entrySet());
        Collections.sort(entries, (a, b) -> Integer.compare(a.getValue(), b.getValue()));

        List<String> result = new ArrayList<>();
        for (Map.Entry<String, Integer> e : entries) {
            result.add(e.getKey());
        }

        String cleanPreserve = safeStr(preserveType);
        if (!cleanPreserve.isEmpty() && !result.contains(cleanPreserve)) {
            int otherIdx = result.indexOf("أخرى");
            if (otherIdx >= 0) result.add(otherIdx, cleanPreserve);
            else result.add(cleanPreserve);
        }
        if (result.isEmpty()) {
            result.add("أخرى");
        }
        return result.toArray(new String[0]);
    }

    private void ensureReportTypesSectionRegistered(@NonNull Runnable onReady) {
        if (findCustomSection(SECTION_REPORT_TYPES) != null) {
            onReady.run();
            return;
        }
        JSONObject pl = new JSONObject();
        putSafe(pl, "action", "admin_save_category");
        putSafe(pl, "target", "sections");
        putSafe(pl, "key", SECTION_REPORT_TYPES);
        putSafe(pl, "label", "أنواع وتصنيفات البلاغات");
        putSafe(pl, "sortOrder", 35);
        putSafe(pl, "active", true);
        putSafe(pl, "description", "التحكم في أنواع بلاغات المواطنين (مياه، كهرباء، طرق...)");
        putSafe(pl, "publicRead", true);
        putSafe(pl, "allowUserSubmit", false);
        putSafe(pl, "allowAnonSubmit", false);
        putSafe(pl, "autoApprove", true);
        postAction(pl, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject j) {
                refreshAppConfig(false);
                onReady.run();
            }

            @Override
            public void onError(@NonNull String m) {
                onReady.run();
            }
        });
    }

    public void openAdminReportTypes() {
        if (!hasPermission("config") && !hasPermission("reports")) {
            toast("صلاحية إدارة أنواع البلاغات غير مفعّلة لحسابك");
            return;
        }
        ensureReportTypesSectionRegistered(this::showAdminReportTypesDialog);
    }

    private void showAdminReportTypesDialog() {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_list_items");
        putSafe(payload, "section", SECTION_REPORT_TYPES);
        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                JSONArray arr = json.optJSONArray("items");
                List<SectionItem> items = parseSectionItemsArray(arr, SECTION_REPORT_TYPES);
                prefs.edit().putString(KEY_REPORT_TYPES_JSON, arr != null ? arr.toString() : "[]").apply();
                applyReportTypeItems(items);
                renderAdminReportTypesDialog(items);
            }

            @Override
            public void onError(@NonNull String message) {
                renderAdminReportTypesDialog(new ArrayList<>(cachedReportTypeItems));
            }
        });
    }

    private void renderAdminReportTypesDialog(@NonNull List<SectionItem> serverItems) {
        LinearLayout box = paddedVerticalLayout(14, 10);
        boolean night = isNightMode();
        final BottomSheetDialog[] holder = new BottomSheetDialog[1];

        MaterialCardView infoCard = createCard(10);
        infoCard.setRadius(dp(16));
        LinearLayout infoIn = paddedVerticalLayout(12, 10);
        infoIn.addView(makeText("🛠️ أضف أنواع بلاغات جديدة (انقطاع غاز، إنترنت، كسر ماسورة...) أو عدّل الترتيب والظهور فوراً للمواطنين والإدارة.",
                12f, false, secondaryTextColor()));
        infoCard.addView(infoIn);
        box.addView(infoCard);

        Map<String, SectionItem> serverByTitle = new LinkedHashMap<>();
        List<SectionItem> sortedServer = new ArrayList<>(serverItems);
        Collections.sort(sortedServer, (a, b) -> Integer.compare(a.sortOrder, b.sortOrder));
        for (SectionItem it : sortedServer) {
            String t = safeStr(it.title);
            if (!t.isEmpty()) serverByTitle.put(t, it);
        }

        if (!sortedServer.isEmpty()) {
            TextView tvCustomHdr = makeText("الأنواع المضافة / المعدّلة (" + sortedServer.size() + ")",
                    13.5f, true, accentGreenTextColor());
            tvCustomHdr.setPadding(dp(4), dp(8), dp(4), dp(6));
            box.addView(tvCustomHdr);

            for (SectionItem item : sortedServer) {
                boolean isHidden = "hidden".equalsIgnoreCase(safeStr(item.type)) || !item.active;
                MaterialCardView card = createCard(8);
                card.setRadius(dp(18));
                LinearLayout inner = paddedVerticalLayout(13, 10);

                LinearLayout top = new LinearLayout(activity);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView tvName = makeText(item.bestHeading(), 14.5f, true, primaryTextColor());
                tvName.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                top.addView(tvName);
                top.addView(createBadge(isHidden ? "مخفي" : "ظاهر ✓",
                        isHidden ? "#FEE2E2" : "#DCFCE7",
                        isHidden ? "#991B1B" : "#166534"));
                top.addView(createBadge("#" + item.sortOrder,
                        night ? "#1E293B" : "#F1F5F9", night ? "#CBD5E1" : "#475569"));
                inner.addView(top);

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(8), 0, 0);

                MaterialButton bEdit = actionBtn("تعديل ✏️", "#D3E3FD", "#041E49");
                bEdit.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showAdminReportTypeFormDialog(item, null);
                });
                row.addView(bEdit);

                MaterialButton bToggle = actionBtn(isHidden ? "إظهار" : "إخفاء",
                        isHidden ? "#DCFCE7" : "#FEF3C7",
                        isHidden ? "#166534" : "#92400E");
                bToggle.setOnClickListener(v -> quickSaveReportType(item.id, item.bestHeading(),
                        item.sortOrder, isHidden, holder[0]));
                row.addView(bToggle);

                MaterialButton bDel = actionBtn("حذف 🗑️", "#FEE2E2", "#991B1B");
                bDel.setOnClickListener(v -> deleteReportTypeItem(item.id, item.bestHeading(), holder[0]));
                row.addView(bDel);

                inner.addView(row);
                card.addView(inner);
                box.addView(card);
            }
        }

        List<String> uncustomizedDefaults = new ArrayList<>();
        for (String def : DEFAULT_REPORT_TYPES) {
            if (!serverByTitle.containsKey(def)) {
                uncustomizedDefaults.add(def);
            }
        }
        if (!uncustomizedDefaults.isEmpty()) {
            TextView tvDefHdr = makeText("الأنواع الافتراضية الأساسية (" + uncustomizedDefaults.size() + ")",
                    13.5f, true, primaryTextColor());
            tvDefHdr.setPadding(dp(4), dp(10), dp(4), dp(6));
            box.addView(tvDefHdr);

            for (int i = 0; i < DEFAULT_REPORT_TYPES.length; i++) {
                String def = DEFAULT_REPORT_TYPES[i];
                if (serverByTitle.containsKey(def)) continue;
                int defOrder = "أخرى".equals(def) ? 999 : ((i + 1) * 10);

                MaterialCardView card = createCard(8);
                card.setRadius(dp(18));
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), dp(10), dp(14), dp(10));

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                col.addView(makeText(def, 14.5f, true, primaryTextColor()));
                col.addView(makeText("افتراضي • ترتيب: #" + defOrder, 11.5f, false, secondaryTextColor()));
                row.addView(col);

                MaterialButton bHide = actionBtn("إخفاء", "#FEF3C7", "#92400E");
                bHide.setOnClickListener(v -> quickSaveReportType("", def, defOrder, false, holder[0]));
                row.addView(bHide);

                card.addView(row);
                box.addView(card);
            }
        }

        holder[0] = showModernBottomSheet(
                "🛠️ إدارة أنواع وتصنيفات البلاغات",
                "مخصّص: " + sortedServer.size() + " • افتراضي: " + uncustomizedDefaults.size(),
                box,
                "+ إضافة نوع جديد",
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showAdminReportTypeFormDialog(null, null);
                },
                (sheet, srl) -> {
                    srl.setRefreshing(false);
                    sheet.dismiss();
                    showAdminReportTypesDialog();
                });
    }

    private void showAdminReportTypeFormDialog(SectionItem existing, String presetTitle) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        EditText etTitle = makeInput("اسم نوع البلاغ * (مثال: انقطاع غاز أو كسر ماسورة)");
        EditText etOrder = makeInput("ترتيب الظهور (مثال: 15 أو 70 قبل أخرى)");
        etOrder.setInputType(InputType.TYPE_CLASS_NUMBER);

        CheckBox cbVisible = new CheckBox(activity);
        cbVisible.setText("ظاهر للمواطنين وفي لوحة الإدارة");

        if (existing != null) {
            etTitle.setText(existing.bestHeading());
            etOrder.setText(String.valueOf(existing.sortOrder));
            boolean isHidden = "hidden".equalsIgnoreCase(safeStr(existing.type)) || !existing.active;
            cbVisible.setChecked(!isHidden);
        } else {
            if (presetTitle != null) etTitle.setText(presetTitle);
            etOrder.setText("70");
            cbVisible.setChecked(true);
        }

        form.addView(etTitle);
        form.addView(etOrder);
        form.addView(cbVisible);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? "إضافة نوع بلاغ جديد" : "تعديل نوع البلاغ")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String lbl = etTitle.getText().toString().trim();
            if (lbl.isEmpty()) {
                etTitle.setError("اكتب اسم نوع البلاغ");
                return;
            }
            int order = parseIntSafe(etOrder.getText().toString(), 70);
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            quickSaveReportType(existing != null ? existing.id : "", lbl, order, cbVisible.isChecked(), dlg);
        });
    }

    private void quickSaveReportType(String itemId, String title, int sortOrder, boolean visible, DialogInterface parent) {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_save_item");
        putSafe(payload, "section", SECTION_REPORT_TYPES);
        if (itemId != null && !itemId.isEmpty()) putSafe(payload, "item_id", itemId);
        putSafe(payload, "title", title);
        putSafe(payload, "type", visible ? "custom" : "hidden");
        putSafe(payload, "sortOrder", sortOrder);
        putSafe(payload, "status", "approved");
        putSafe(payload, "active", true);

        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                if (parent != null) parent.dismiss();
                toast(visible ? "تم حفظ نوع البلاغ ✓" : "تم إخفاء نوع البلاغ ✓");
                loadReportTypes();
                showAdminReportTypesDialog();
            }

            @Override
            public void onError(@NonNull String message) {
                if (parent instanceof AlertDialog && ((AlertDialog) parent).getButton(AlertDialog.BUTTON_POSITIVE) != null) {
                    ((AlertDialog) parent).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                }
                toast(message);
            }
        });
    }

    private void deleteReportTypeItem(String id, String title, DialogInterface parent) {
        new AlertDialog.Builder(activity)
                .setTitle("حذف: " + title)
                .setMessage("هل تريد حذف هذا التصنيف؟ (إذا كان من الأنواع الافتراضية فسيعود لحالته الافتراضية)")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (d, w) -> {
                    JSONObject payload = new JSONObject();
                    putSafe(payload, "action", "admin_delete_item");
                    putSafe(payload, "section", SECTION_REPORT_TYPES);
                    putSafe(payload, "item_id", id);
                    postAction(payload, true, new JsonCallback() {
                        @Override
                        public void onSuccess(@NonNull JSONObject json) {
                            if (parent != null) parent.dismiss();
                            toast("تم الحذف ✓");
                            loadReportTypes();
                            showAdminReportTypesDialog();
                        }

                        @Override
                        public void onError(@NonNull String message) {
                            toast(message);
                        }
                    });
                })
                .show();
    }

    public void loadCityReports(boolean showDialogAfter) {
        loadReportTypes();
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "list_items");
        putSafe(payload, "section", "city_reports");

        postAction(payload, false, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                JSONArray arr = json.optJSONArray("items");
                prefs.edit().putString(KEY_REPORTS_JSON, arr != null ? arr.toString() : "[]").apply();
                List<SectionItem> raw = parseSectionItemsArray(arr, "city_reports");
                applyApprovedReportsFromRaw(raw);
                if (showDialogAfter) {
                    showApprovedReportsListDialog("all");
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (showDialogAfter) {
                    if (!cachedApprovedReports.isEmpty()) {
                        showApprovedReportsListDialog("all");
                    } else {
                        showSimpleDialog("بلاغات المواطنين المعتمدة",
                                "تعذر جلب البلاغات المعتمدة حالياً.\nتأكد من الإنترنت ومن تفعيل قراءة قسم city_reports العامة (publicRead) في لوحة الإدارة أو الخادم.\n\n" + message);
                    }
                }
            }
        });
    }

    private void applyApprovedReportsFromRaw(@NonNull List<SectionItem> raw) {
        List<SectionItem> valid = new ArrayList<>();
        for (SectionItem item : raw) {
            if (isPubliclyVisibleReport(item)) {
                valid.add(item);
            }
        }
        Collections.sort(valid, (a, b) -> {
            if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
            int rankA = reportStatusPriority(a.status);
            int rankB = reportStatusPriority(b.status);
            if (rankA != rankB) return Integer.compare(rankA, rankB);
            if (a.sortOrder != b.sortOrder) return Integer.compare(a.sortOrder, b.sortOrder);
            String ta = !a.updatedAt.isEmpty() ? a.updatedAt : a.createdAt;
            String tb = !b.updatedAt.isEmpty() ? b.updatedAt : b.createdAt;
            return tb.compareTo(ta);
        });
        cachedApprovedReports.clear();
        cachedApprovedReports.addAll(valid);
        callbacks.onApprovedReportsUpdated(new ArrayList<>(cachedApprovedReports));
    }

    private boolean isPubliclyVisibleReport(SectionItem item) {
        if (!item.active) return false;
        if (isExpiredIso(item.expiresAt)) return false;
        String st = safeStr(item.status).toLowerCase(Locale.ROOT);
        return "approved".equals(st) || "in_progress".equals(st) || "resolved".equals(st);
    }

    private int reportStatusPriority(String status) {
        String st = safeStr(status).toLowerCase(Locale.ROOT);
        if ("in_progress".equals(st)) return 0;
        if ("approved".equals(st)) return 1;
        if ("resolved".equals(st)) return 2;
        return 3;
    }

    public static String reportStatusLabelAr(String status) {
        String st = safeStr(status).toLowerCase(Locale.ROOT);
        switch (st) {
            case "approved": return "بلاغ معتمد";
            case "in_progress": return "قيد المتابعة";
            case "resolved": return "تم الحل ✓";
            case "pending": return "قيد المراجعة";
            case "open": return "مفتوح (بانتظار الموافقة)";
            case "rejected": return "مرفوض";
            case "suspended": return "موقوف";
            case "closed": return "مغلق / مخفي";
            default: return st.isEmpty() ? "غير محدد" : st;
        }
    }

    public static String formatReportFriendlyDate(String iso) {
        return formatFriendlyDate(iso);
    }

    public void showApprovedReportsListDialog(@NonNull String filterStatus) {
        if (!isAlive()) return;
        LinearLayout root = paddedVerticalLayout(16, 8);
        BottomSheetDialog[] holder = new BottomSheetDialog[1];

        HorizontalScrollView filterScroll = new HorizontalScrollView(activity);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setPadding(0, 0, 0, dp(10));

        String[][] filters = {
                {"all", "الكل"},
                {"approved", "معتمد"},
                {"in_progress", "قيد المتابعة"},
                {"resolved", "تم الحل"}
        };
        for (String[] f : filters) {
            MaterialButton b = makeChipBtn(f[1], f[0].equals(filterStatus));
            b.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                showApprovedReportsListDialog(f[0]);
            });
            filterRow.addView(b);
        }
        filterScroll.addView(filterRow);
        root.addView(filterScroll);

        List<SectionItem> filtered = new ArrayList<>();
        for (SectionItem r : cachedApprovedReports) {
            if ("all".equals(filterStatus) || r.status.equalsIgnoreCase(filterStatus)) {
                filtered.add(r);
            }
        }

        if (filtered.isEmpty()) {
            root.addView(makeText("لا توجد بلاغات معتمدة في هذا التصنيف حالياً.", 14f, false, secondaryTextColor()));
        } else {
            for (SectionItem r : filtered) {
                MaterialCardView card = createCard(10);
                card.setClickable(true);
                card.setFocusable(true);
                card.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    callbacks.onOpenReportDetails(r);
                });

                LinearLayout rowOuter = new LinearLayout(activity);
                rowOuter.setOrientation(LinearLayout.HORIZONTAL);

                String accentHex = reportAccentHex(r.status);
                View stripe = new View(activity);
                stripe.setLayoutParams(new LinearLayout.LayoutParams(dp(4), LinearLayout.LayoutParams.MATCH_PARENT));
                stripe.setBackgroundColor(Color.parseColor(accentHex));
                rowOuter.addView(stripe);

                LinearLayout inner = paddedVerticalLayout(12, 10);
                inner.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                LinearLayout badges = new LinearLayout(activity);
                badges.setOrientation(LinearLayout.HORIZONTAL);
                badges.addView(createBadge(reportStatusLabelAr(r.status), reportPillBgHex(r.status), reportPillTextHex(r.status)));
                if (r.pinned) {
                    badges.addView(createBadge("عاجل ومثبّت", isNightMode() ? "#3B1D1E" : "#FEE2E2", isNightMode() ? "#FCA5A5" : "#991B1B"));
                }
                if (r.hasLocation()) {
                    badges.addView(createBadge("على الخريطة", isNightMode() ? "#1E3A5F" : "#DBEAFE", isNightMode() ? "#93C5FD" : "#1E40AF"));
                }
                inner.addView(badges);

                TextView tvT = makeText(r.bestHeading(), 14.5f, true, primaryTextColor());
                tvT.setPadding(0, dp(5), 0, 0);
                inner.addView(tvT);

                String body = r.bestContent();
                if (!body.isEmpty()) {
                    TextView tvB = makeText(body, 12.5f, false, secondaryTextColor());
                    tvB.setMaxLines(2);
                    tvB.setEllipsize(TextUtils.TruncateAt.END);
                    inner.addView(tvB);
                }

                String loc = r.bestLocation();
                String dateStr = formatFriendlyDate(!r.updatedAt.isEmpty() ? r.updatedAt : r.createdAt);
                String metaLine = (loc.isEmpty() ? "شبرامنت" : loc) + (dateStr.isEmpty() ? "" : " • " + dateStr);
                TextView tvMeta = makeText(metaLine, 11.5f, false, secondaryTextColor());
                tvMeta.setPadding(0, dp(3), 0, 0);
                inner.addView(tvMeta);

                if (!r.adminNote.isEmpty()) {
                    TextView tvNote = makeText("رد الإدارة: " + r.adminNote, 12f, true, accentGreenTextColor());
                    tvNote.setPadding(0, dp(3), 0, 0);
                    inner.addView(tvNote);
                }

                rowOuter.addView(inner);
                card.addView(rowOuter);
                root.addView(card);
            }
        }

        holder[0] = showModernBottomSheet(
                "بلاغات المواطنين المعتمدة (" + filtered.size() + ")",
                "اسحب للأسفل لتحديث البلاغات • اضغط على أي بلاغ للتفاصيل والتأكيد (+1)",
                root,
                "بلّغ عن مشكلة",
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showCitizenReportDialog("بلاغ مواطن");
                },
                (sheet, srl) -> {
                    loadCityReports(false);
                    srl.postDelayed(() -> {
                        if (!isAlive()) return;
                        srl.setRefreshing(false);
                        if (sheet.isShowing()) sheet.dismiss();
                        showApprovedReportsListDialog(filterStatus);
                    }, 900L);
                }
        );
    }

    public void openAdminEditReport(@NonNull SectionItem report) {
        if (!hasPermission("reports")) {
            toast("صلاحية تعديل البلاغات غير مفعّلة لحسابك");
            return;
        }
        showAdminSectionItemForm("city_reports", "بلاغات المواطنين", report);
    }

    private String reportAccentHex(String status) {
        String st = safeStr(status).toLowerCase(Locale.ROOT);
        if ("in_progress".equals(st)) return isNightMode() ? "#8AB4F8" : "#1A73E8";
        if ("resolved".equals(st)) return isNightMode() ? "#6EE7B7" : "#0F6E56";
        return isNightMode() ? "#FBBF24" : "#D97706";
    }

    private String reportPillBgHex(String status) {
        String st = safeStr(status).toLowerCase(Locale.ROOT);
        if ("in_progress".equals(st)) return isNightMode() ? "#1E3A5F" : "#DBEAFE";
        if ("resolved".equals(st)) return isNightMode() ? "#0F4C3C" : "#DCFCE7";
        return isNightMode() ? "#3B2A10" : "#FEF3C7";
    }

    private String reportPillTextHex(String status) {
        String st = safeStr(status).toLowerCase(Locale.ROOT);
        if ("in_progress".equals(st)) return isNightMode() ? "#93C5FD" : "#1E40AF";
        if ("resolved".equals(st)) return isNightMode() ? "#6EE7B7" : "#166534";
        return isNightMode() ? "#FCD34D" : "#92400E";
    }

    // ==================== 4) بورصة وأسعار اليوم (list_market_prices + كاش أوفلاين) ====================

    public void showMarketPricesDialog() {
        showMarketPricesDialog("all");
    }

    public void showMarketPricesDialog(@NonNull String categoryFilter) {
        toast("جاري تحديث بورصة الأسعار...");
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "list_market_prices");
        putSafe(payload, "category", categoryFilter);

        postAction(payload, false, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                JSONArray rawPrices = json.optJSONArray("prices");
                List<MarketPriceItem> items = parseMarketPricesArray(rawPrices);
                if ("all".equals(categoryFilter) && rawPrices != null) {
                    prefs.edit()
                            .putString(KEY_MARKET_PRICES_JSON, rawPrices.toString())
                            .putLong(KEY_MARKET_PRICES_MS, System.currentTimeMillis())
                            .apply();
                }
                if ("all".equals(categoryFilter) && !items.isEmpty()) {
                    StringBuilder summary = new StringBuilder();
                    int limit = Math.min(3, items.size());
                    for (int i = 0; i < limit; i++) {
                        if (i > 0) summary.append(" | ");
                        summary.append(items.get(i).item).append(": ").append(items.get(i).formattedPrice());
                    }
                    callbacks.onHighlightsChanged(summary.toString(), "محدّث الآن");
                }
                renderMarketPricesDialog(categoryFilter, items, false);
            }

            @Override
            public void onError(@NonNull String message) {
                List<MarketPriceItem> cached = readCachedMarketPrices(categoryFilter);
                if (!cached.isEmpty()) {
                    toast("تم عرض آخر أسعار محفوظة على جهازك (بدون إنترنت)");
                    renderMarketPricesDialog(categoryFilter, cached, true);
                } else {
                    showSimpleDialog("بورصة وأسعار اليوم", "تعذر جلب الأسعار الآن: " + message);
                }
            }
        });
    }

    private List<MarketPriceItem> readCachedMarketPrices(@NonNull String categoryFilter) {
        String raw = prefs.getString(KEY_MARKET_PRICES_JSON, "");
        if (raw.isEmpty()) return new ArrayList<>();
        try {
            List<MarketPriceItem> all = parseMarketPricesArray(new JSONArray(raw));
            if ("all".equals(categoryFilter)) return all;
            List<MarketPriceItem> filtered = new ArrayList<>();
            for (MarketPriceItem mp : all) {
                if (categoryFilter.equalsIgnoreCase(mp.category)) filtered.add(mp);
            }
            return filtered;
        } catch (JSONException ignored) {
            return new ArrayList<>();
        }
    }

    private void renderMarketPricesDialog(@NonNull String activeCat,
                                          @NonNull List<MarketPriceItem> items,
                                          boolean isOfflineCache) {
        if (!isAlive()) return;
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        LinearLayout root = paddedVerticalLayout(14, 6);
        BottomSheetDialog[] holder = new BottomSheetDialog[1];

        // 1) بطاقة الهيدر التنفيذية الفاخرة للبورصة (Emerald-Gold Hero Card)
        MaterialCardView hero = new MaterialCardView(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(12);
        hero.setLayoutParams(hLp);
        hero.setRadius(dp(22));
        hero.setCardElevation(dp(3));
        hero.setStrokeWidth(dp(1));
        hero.setStrokeColor(Color.parseColor("#55FBBF24"));

        LinearLayout heroIn = new LinearLayout(activity);
        heroIn.setOrientation(LinearLayout.VERTICAL);
        heroIn.setPadding(dp(16), dp(14), dp(16), dp(14));
        heroIn.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#064E3B"), Color.parseColor("#0F766E"), Color.parseColor("#047857")}));

        LinearLayout heroTop = new LinearLayout(activity);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvLive = ShabramantLuxuryMediaUi.makeGlassPill(
                activity,
                isOfflineCache ? "● نسخة محفوظة أوفلاين" : "● مباشر — بورصة شبرامنت",
                isOfflineCache ? "#44F59E0B" : "#3310B981",
                isOfflineCache ? Color.parseColor("#FDE68A") : Color.parseColor("#A7F3D0"));
        heroTop.addView(tvLive);

        View spacer = new View(activity);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        heroTop.addView(spacer);

        TextView tvCount = ShabramantLuxuryMediaUi.makeGlassPill(
                activity, items.size() + " سلعة", "#2EFFFFFF", Color.WHITE);
        heroTop.addView(tvCount);
        heroIn.addView(heroTop);

        TextView tvHeroTitle = makeText("مؤشر أسعار السوق اليوم 📊", 17.5f, true, Color.WHITE);
        tvHeroTitle.setPadding(0, dp(10), 0, dp(2));
        heroIn.addView(tvHeroTitle);

        TextView tvHeroSub = makeText("أسعار السلع والأعلاف والدواجن ومواد البناء المحدّثة يومياً لأهالي شبرامنت",
                11.5f, false, Color.parseColor("#D1FAE5"));
        heroIn.addView(tvHeroSub);

        // مربع بحث فوري داخل البورصة بدون إعادة تحميل
        EditText etSearch = new EditText(activity);
        etSearch.setHint("🔍 ابحث عن سلعة... (دواجن، علف، أسمنت، أرز)");
        etSearch.setHintTextColor(Color.parseColor("#A7F3D0"));
        etSearch.setTextColor(Color.WHITE);
        etSearch.setTextSize(13f);
        etSearch.setSingleLine(true);
        etSearch.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setCornerRadius(dp(14));
        searchBg.setColor(Color.parseColor("#26FFFFFF"));
        searchBg.setStroke(dp(1), Color.parseColor("#44FFFFFF"));
        etSearch.setBackground(searchBg);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(10);
        etSearch.setLayoutParams(sLp);
        heroIn.addView(etSearch);

        hero.addView(heroIn);
        root.addView(hero);

        // 2) شريط تصنيفات البورصة بأسلوب Pills انسيابي حديث
        HorizontalScrollView catScroll = new HorizontalScrollView(activity);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout catRow = new LinearLayout(activity);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        catRow.setPadding(0, dp(2), 0, dp(12));

        catRow.addView(makeLuxuryPriceCatPill("الكل", "all".equals(activeCat), night, () -> {
            if (holder[0] != null) holder[0].dismiss();
            showMarketPricesDialog("all");
        }));

        for (CategoryEntry mc : currentConfig.marketCategories) {
            if (!mc.active) continue;
            catRow.addView(makeLuxuryPriceCatPill(mc.label, mc.key.equals(activeCat), night, () -> {
                if (holder[0] != null) holder[0].dismiss();
                showMarketPricesDialog(mc.key);
            }));
        }
        catScroll.addView(catRow);
        root.addView(catScroll);

        // 3) حاوية بطاقات الأسعار القابلة للتصفية الفورية بالبحث
        LinearLayout cardsHost = new LinearLayout(activity);
        cardsHost.setOrientation(LinearLayout.VERTICAL);
        root.addView(cardsHost);

        Runnable renderFilteredCards = () -> {
            cardsHost.removeAllViews();
            String q = etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
            List<MarketPriceItem> shown = new ArrayList<>();
            for (MarketPriceItem mp : items) {
                if (q.isEmpty()
                        || mp.item.toLowerCase(Locale.ROOT).contains(q)
                        || mp.notes.toLowerCase(Locale.ROOT).contains(q)
                        || getMarketCategoryLabel(mp.category).toLowerCase(Locale.ROOT).contains(q)) {
                    shown.add(mp);
                }
            }

            if (shown.isEmpty()) {
                MaterialCardView emptyCard = createCard(8);
                LinearLayout emIn = paddedVerticalLayout(18, 22);
                emIn.setGravity(Gravity.CENTER);
                emIn.addView(makeText("📊", 28f, true, primaryTextColor()));
                TextView tvEm = makeText(q.isEmpty()
                        ? "لا توجد أسعار مسجلة في هذا التصنيف حالياً."
                        : "لا توجد سلعة مطابقة لبحثك «" + q + "»", 13.5f, false, secondaryTextColor());
                tvEm.setGravity(Gravity.CENTER);
                tvEm.setPadding(0, dp(6), 0, 0);
                emIn.addView(tvEm);
                emptyCard.addView(emIn);
                cardsHost.addView(emptyCard);
                return;
            }

            for (MarketPriceItem mp : shown) {
                MaterialCardView card = new MaterialCardView(activity);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                cLp.bottomMargin = dp(10);
                card.setLayoutParams(cLp);
                card.setRadius(dp(20));
                card.setCardElevation(dp(1));
                card.setCardBackgroundColor(night ? Color.parseColor("#161F2E") : Color.WHITE);
                card.setStrokeWidth(dp(1));
                card.setStrokeColor(night ? Color.parseColor("#253349") : Color.parseColor("#E2ECE8"));

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(12), dp(12), dp(12));

                // صورة مصغّرة فخمة (تفتح بالعارض السينمائي عند النقر) أو أيقونة تصنيف ملونة
                if (!mp.imageUrl.isEmpty() && isAlive()) {
                    MaterialCardView thumbWrap = new MaterialCardView(activity);
                    LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(54), dp(54));
                    ivLp.setMarginEnd(dp(12));
                    thumbWrap.setLayoutParams(ivLp);
                    thumbWrap.setRadius(dp(15));
                    thumbWrap.setCardElevation(0f);
                    thumbWrap.setStrokeWidth(dp(1));
                    thumbWrap.setStrokeColor(Color.parseColor("#3310B981"));
                    ImageView iv = new ImageView(activity);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    Glide.with(activity).load(mp.imageUrl).centerCrop().into(iv);
                    thumbWrap.addView(iv);
                    thumbWrap.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                            activity, mp.item,
                            mp.formattedPrice() + (mp.notes.isEmpty() ? "" : " • " + mp.notes),
                            getMarketCategoryLabel(mp.category), mp.imageUrl, false, null, null));
                    row.addView(thumbWrap);
                } else {
                    TextView iconBadge = new TextView(activity);
                    String initial = mp.item.isEmpty() ? "₺" : mp.item.substring(0, 1);
                    iconBadge.setText(initial);
                    iconBadge.setTextSize(18f);
                    iconBadge.setTypeface(null, Typeface.BOLD);
                    iconBadge.setTextColor(night ? Color.parseColor("#6EE7B7") : Color.parseColor("#065F46"));
                    iconBadge.setGravity(Gravity.CENTER);
                    GradientDrawable ibBg = new GradientDrawable(
                            GradientDrawable.Orientation.TL_BR,
                            night
                                    ? new int[]{Color.parseColor("#0D3B2E"), Color.parseColor("#134E4A")}
                                    : new int[]{Color.parseColor("#D1FAE5"), Color.parseColor("#ECFDF5")});
                    ibBg.setCornerRadius(dp(15));
                    iconBadge.setBackground(ibBg);
                    LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(50), dp(50));
                    ibLp.setMarginEnd(dp(12));
                    iconBadge.setLayoutParams(ibLp);
                    row.addView(iconBadge);
                }

                // تفاصيل السلعة والتصنيف والملاحظات
                LinearLayout textCol = new LinearLayout(activity);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                textCol.setPadding(0, 0, dp(8), 0);

                TextView tvName = makeText(mp.item, 15f, true, primaryTextColor());
                textCol.addView(tvName);

                String meta = getMarketCategoryLabel(mp.category)
                        + (mp.updatedAt.isEmpty() ? "" : " • " + formatFriendlyDate(mp.updatedAt));
                TextView tvMeta = makeText(meta, 11f, false, secondaryTextColor());
                tvMeta.setPadding(0, dp(2), 0, 0);
                textCol.addView(tvMeta);

                if (!mp.notes.isEmpty()) {
                    TextView tvNote = makeText("✦ " + mp.notes, 11.5f, false,
                            night ? Color.parseColor("#5EEAD4") : Color.parseColor("#0F766E"));
                    tvNote.setPadding(0, dp(3), 0, 0);
                    textCol.addView(tvNote);
                }
                row.addView(textCol);

                // شارة السعر الفاخرة (Emerald Fintech Price Pill)
                LinearLayout pricePill = new LinearLayout(activity);
                pricePill.setOrientation(LinearLayout.VERTICAL);
                pricePill.setGravity(Gravity.CENTER);
                pricePill.setPadding(dp(12), dp(8), dp(12), dp(8));
                GradientDrawable pBg = new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        night
                                ? new int[]{Color.parseColor("#064E3B"), Color.parseColor("#0F766E")}
                                : new int[]{Color.parseColor("#ECFDF5"), Color.parseColor("#D1FAE5")});
                pBg.setCornerRadius(dp(16));
                pBg.setStroke(dp(1), night ? Color.parseColor("#34D399") : Color.parseColor("#6EE7B7"));
                pricePill.setBackground(pBg);

                String rawNum = mp.price.isEmpty() ? "-" : mp.price;
                TextView tvPriceNum = makeText(rawNum, 15.5f, true,
                        night ? Color.WHITE : Color.parseColor("#065F46"));
                tvPriceNum.setGravity(Gravity.CENTER);
                pricePill.addView(tvPriceNum);

                if (!mp.unit.isEmpty()) {
                    TextView tvUnit = makeText(mp.unit, 10f, true,
                            night ? Color.parseColor("#A7F3D0") : Color.parseColor("#047857"));
                    tvUnit.setGravity(Gravity.CENTER);
                    pricePill.addView(tvUnit);
                }
                row.addView(pricePill);

                // النقر على بطاقة السعر لمشاركته فوراً
                card.setOnClickListener(v -> {
                    android.content.Intent sh = new android.content.Intent(android.content.Intent.ACTION_SEND);
                    sh.setType("text/plain");
                    sh.putExtra(android.content.Intent.EXTRA_TEXT,
                            "📊 بورصة شبرامنت لايف اليوم:\n• " + mp.item + ": " + mp.formattedPrice()
                                    + (mp.notes.isEmpty() ? "" : "\n(" + mp.notes + ")"));
                    activity.startActivity(android.content.Intent.createChooser(sh, "مشاركة السعر"));
                });

                card.addView(row);
                cardsHost.addView(card);
            }
        };

        etSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderFilteredCards.run();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        renderFilteredCards.run();

        holder[0] = showModernBottomSheet(
                "بورصة وأسعار اليوم 📊",
                isOfflineCache ? "آخر أسعار محفوظة محلياً • اسحب للتحديث" : "تحديث حي لأسعار شبرامنت • اضغط على أي سعر لمشاركته",
                root,
                "تحديث الأسعار ↻",
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showMarketPricesDialog(activeCat);
                },
                (sheet, srl) -> {
                    srl.setRefreshing(false);
                    if (sheet.isShowing()) sheet.dismiss();
                    showMarketPricesDialog(activeCat);
                }
        );
    }

    private View makeLuxuryPriceCatPill(@NonNull String label, boolean selected, boolean night, @NonNull Runnable onClick) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextSize(12.5f);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setTextColor(selected ? Color.WHITE
                : (night ? Color.parseColor("#CBD5E1") : Color.parseColor("#334155")));
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        if (selected) {
            bg.setColor(Color.parseColor("#0F766E"));
        } else {
            bg.setColor(night ? Color.parseColor("#1E293B") : Color.parseColor("#F1F5F9"));
            bg.setStroke(dp(1), night ? Color.parseColor("#334155") : Color.parseColor("#E2E8F0"));
        }
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8));
        tv.setLayoutParams(lp);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    // ==================== 5) نداءات التبرع بالدم (list_items -> blood_requests) ====================

    public void showBloodRequestsDialog() {
        toast("جاري فحص نداءات التبرع بالدم...");
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "list_items");
        putSafe(payload, "section", "blood_requests");

        postAction(payload, false, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                List<SectionItem> raw = parseSectionItemsArray(json.optJSONArray("items"), "blood_requests");
                List<SectionItem> visible = new ArrayList<>();
                for (SectionItem s : raw) {
                    if (isPubliclyVisibleItem(s, true)) visible.add(s);
                }
                renderBloodRequestsDialog(visible);
            }

            @Override
            public void onError(@NonNull String message) {
                showSimpleDialog("نداءات التبرع بالدم", "تعذر جلب النداءات حالياً: " + message);
            }
        });
    }

    private void renderBloodRequestsDialog(@NonNull List<SectionItem> items) {
        if (!isAlive()) return;
        LinearLayout box = paddedVerticalLayout(16, 8);
        BottomSheetDialog[] holder = new BottomSheetDialog[1];

        CategoryEntry secCfg = findCustomSection("blood_requests");
        boolean allowSubmit = secCfg != null && secCfg.active && secCfg.allowUserSubmit;

        if (items.isEmpty()) {
            box.addView(makeText("لا توجد نداءات تبرع بالدم عاجلة حالياً.", 14f, false, secondaryTextColor()));
        } else {
            for (SectionItem req : items) {
                MaterialCardView card = createCard(10);
                LinearLayout inner = paddedVerticalLayout(12, 10);

                LinearLayout badges = new LinearLayout(activity);
                badges.setOrientation(LinearLayout.HORIZONTAL);
                badges.addView(createBadge("فصيلة " + (req.bloodType.isEmpty() ? "غير محددة" : req.bloodType), "#FEE2E2", "#991B1B"));
                if (req.pinned) badges.addView(createBadge("عاجل", "#FEF3C7", "#92400E"));
                inner.addView(badges);

                if (!req.title.isEmpty()) {
                    TextView tvT = makeText(req.title, 14.5f, true, primaryTextColor());
                    tvT.setPadding(0, dp(4), 0, 0);
                    inner.addView(tvT);
                }
                String loc = req.bestLocation();
                inner.addView(makeText("المكان: " + (loc.isEmpty() ? "شبرامنت" : loc), 13f, false, secondaryTextColor()));
                String content = req.bestContent();
                if (!content.isEmpty()) inner.addView(makeText(content, 13f, false, primaryTextColor()));

                HorizontalScrollView hs = new HorizontalScrollView(activity);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout actions = new LinearLayout(activity);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                actions.setPadding(0, dp(8), 0, 0);

                if (!req.phone.isEmpty()) {
                    MaterialButton bCall = actionBtn("اتصال", "#E1F5EE", "#0F6E56");
                    bCall.setOnClickListener(v -> dialNumber(req.phone));
                    actions.addView(bCall);
                }
                String wa = !req.whatsapp.isEmpty() ? req.whatsapp : req.phone;
                if (!wa.isEmpty()) {
                    MaterialButton bWa = actionBtn("واتساب", "#DCFCE7", "#166534");
                    bWa.setOnClickListener(v -> openWhatsApp(wa, "نداء تبرع بالدم فصيلة " + req.bloodType));
                    actions.addView(bWa);
                }
                MaterialButton bFlag = actionBtn("إبلاغ", "#FEE2E2", "#991B1B");
                bFlag.setOnClickListener(v -> showAbuseReportDialog("نداء تبرع بالدم", req.id, req.bestHeading()));
                actions.addView(bFlag);

                hs.addView(actions);
                inner.addView(hs);

                card.addView(inner);
                box.addView(card);
            }
        }

        holder[0] = showModernBottomSheet(
                "نداءات التبرع بالدم (" + items.size() + ")",
                "شارك في إنقاذ حياة • اسحب للأسفل للتحديث",
                box,
                allowSubmit && secCfg != null ? "إرسال نداء جديد" : null,
                allowSubmit && secCfg != null ? () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showSubmitSectionItemDialog(secCfg);
                } : null,
                (sheet, srl) -> {
                    srl.setRefreshing(false);
                    if (sheet.isShowing()) sheet.dismiss();
                    showBloodRequestsDialog();
                }
        );
    }

    // ==================== 6) بلاغات المواطنين (submit_item -> city_reports) ====================

    public void showCitizenReportDialog(@NonNull String title) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        boolean signedIn = !ShabramantCommunityCoreHelper.currentUid().isEmpty();
        ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, signedIn, callbacks.isLocalAdmin(),
                callbacks::onRequestGoogleSignIn,
                () -> openCitizenReportDialogVerified(title));
    }

    private void openCitizenReportDialogVerified(@NonNull String title) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        String[] reportTypes = getReportTypes(null);
        TextView tvTypeLbl = makeText("نوع البلاغ / القسم *", 12f, true, accentGreenTextColor());
        tvTypeLbl.setPadding(0, 0, 0, dp(2));
        Spinner spType = new Spinner(activity);
        spType.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, reportTypes));

        EditText etTitle = makeInput("عنوان مختصر للبلاغ (اختياري)");
        EditText etDetails = makeInput("اكتب تفاصيل المشكلة ومكانها بالتفصيل *");
        etDetails.setMinLines(3);
        etDetails.setGravity(Gravity.TOP | Gravity.START);
        EditText etLocation = makeInput("الشارع أو أقرب علامة مميزة (اختياري)");
        EditText etPhone = makeInput("رقم هاتف للمتابعة (اختياري)");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);

        final Location[] capturedLoc = {callbacks.getCurrentLocation()};
        TextView tvGpsStatus = makeText(
                capturedLoc[0] != null
                        ? String.format(Locale.US, "تم إرفاق موقع الخريطة: %.5f, %.5f", capturedLoc[0].getLatitude(), capturedLoc[0].getLongitude())
                        : "لم يتم التقاط موقع GPS بعد (اختياري لإظهار دبوس على الخريطة)",
                11.5f,
                false,
                capturedLoc[0] != null ? accentGreenTextColor() : secondaryTextColor()
        );
        tvGpsStatus.setPadding(0, dp(4), 0, dp(4));

        MaterialButton btnCaptureGps = actionBtn("تحديد موقع المشكلة (GPS)",
                isNightMode() ? "#1E3A5F" : "#DBEAFE",
                isNightMode() ? "#93C5FD" : "#1E40AF");
        LinearLayout.LayoutParams gpsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        gpsLp.setMargins(0, dp(2), 0, dp(8));
        btnCaptureGps.setLayoutParams(gpsLp);
        btnCaptureGps.setOnClickListener(v -> callbacks.onRequestLocationCapture(loc -> {
            capturedLoc[0] = loc;
            tvGpsStatus.setText(String.format(Locale.US, "تم التقاط موقع المشكلة: %.5f, %.5f", loc.getLatitude(), loc.getLongitude()));
            tvGpsStatus.setTextColor(accentGreenTextColor());
        }));

        TextView note = makeText("يظهر البلاغ للمستخدمين فوق الخريطة وعلى الدبابيس فور اعتماده من الإدارة.", 11.5f, false, secondaryTextColor());
        note.setPadding(0, dp(2), 0, dp(4));

        form.addView(tvTypeLbl);
        form.addView(spType);
        form.addView(etTitle);
        form.addView(etDetails);
        form.addView(etLocation);
        form.addView(tvGpsStatus);
        form.addView(btnCaptureGps);
        EditText etReportImg = makeInput("رابط صورة https:// (اختياري)");
        final AlertDialog[] dlgRef = new AlertDialog[1];
        form.addView(etPhone);
        attachImageUploadPicker(form, etReportImg, dlgRef, "");
        form.addView(note);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال البلاغ", null)
                .create();
        dlgRef[0] = dlg;
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeDynamicUploads > 0) { toast("انتظر اكتمال رفع الصورة أولاً"); return; }
            String details = etDetails.getText().toString().trim();
            if (details.isEmpty()) {
                etDetails.setError("اكتب تفاصيل البلاغ أولاً");
                etDetails.requestFocus();
                return;
            }
            String type = reportTypes[Math.max(0, spType.getSelectedItemPosition())];
            String customTitle = etTitle.getText().toString().trim();
            String finalTitle = customTitle.isEmpty() ? type : customTitle;

            JSONObject payload = new JSONObject();
            putSafe(payload, "action", "submit_item");
            putSafe(payload, "section", "city_reports");
            putSafe(payload, "type", type);
            putSafe(payload, "title", finalTitle);
            putSafe(payload, "details", details);
            putSafe(payload, "body", details);
            String locText = etLocation.getText().toString().trim();
            String phoneText = etPhone.getText().toString().trim();
            if (!locText.isEmpty()) putSafe(payload, "location", locText);
            if (!phoneText.isEmpty()) putSafe(payload, "phone", phoneText);
            String rImg = etReportImg.getText().toString().trim();
            if (!rImg.isEmpty()) putSafe(payload, "imageUrl", rImg);
            if (capturedLoc[0] != null) {
                putSafe(payload, "lat", capturedLoc[0].getLatitude());
                putSafe(payload, "lng", capturedLoc[0].getLongitude());
            }

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(payload, true, new JsonCallback() {
                @Override
                public void onSuccess(@NonNull JSONObject json) {
                    dlg.dismiss();
                    String reply = optCleanString(json, "reply_ar");
                    toast(reply.isEmpty() ? "تم استلام بلاغك وسيظهر على الخريطة بعد مراجعة الإدارة ✓" : reply);
                    CategoryEntry secCfg = findCustomSection("city_reports");
                    if (secCfg != null && secCfg.autoApprove) {
                        loadCityReports(false);
                    }
                }

                @Override
                public void onError(@NonNull String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    // ==================== 7) الأقسام الديناميكية + المجتمع (customSections) ====================

    public void showAllSectionsDialog() {
        String[] keys = getAllServiceCategoryKeys();
        String[] labels = getAllServiceCategoryLabels();

        List<CategoryEntry> extraSections = getPublicCustomSections(false);
        String[] displayLabels = new String[labels.length + (extraSections.isEmpty() ? 0 : 1)];
        System.arraycopy(labels, 0, displayLabels, 0, labels.length);
        if (!extraSections.isEmpty()) {
            displayLabels[labels.length] = "أقسام المجتمع والمشاركات (" + extraSections.size() + ")";
        }

        new AlertDialog.Builder(activity)
                .setTitle("أقسام " + currentConfig.cityName + " (" + labels.length + " قسماً)")
                .setItems(displayLabels, (d, which) -> {
                    if (which < keys.length) {
                        callbacks.onCategoryPicked(keys[which]);
                    } else {
                        showCustomSectionsDirectoryDialog();
                    }
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    public List<CategoryEntry> getPublicCustomSections(boolean includeLegacy) {
        List<CategoryEntry> out = new ArrayList<>();
        Set<String> legacy = new LinkedHashSet<>(Arrays.asList(LEGACY_SECTION_KEYS));
        for (CategoryEntry c : currentConfig.customSections) {
            if (!c.active || !c.publicRead) continue;
            if (!includeLegacy && legacy.contains(c.key)) continue;
            out.add(c);
        }
        return out;
    }

    public void showCustomSectionsDirectoryDialog() {
        List<CategoryEntry> list = getPublicCustomSections(false);
        if (list.isEmpty()) {
            showSimpleDialog("أقسام المجتمع", "لا توجد أقسام مجتمعية إضافية حالياً.\nيمكن للمشرف إضافة أقسام جديدة من لوحة الإدارة الديناميكية.");
            return;
        }
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            CategoryEntry c = list.get(i);
            labels[i] = c.label + (c.description.isEmpty() ? "" : "\n" + c.description);
        }
        new AlertDialog.Builder(activity)
                .setTitle("أقسام المجتمع والمشاركات")
                .setItems(labels, (d, which) -> showCustomSectionItemsDialog(list.get(which)))
                .setNegativeButton("إغلاق", null)
                .show();
    }

    public void showCustomSectionItemsDialog(@NonNull CategoryEntry section) {
        toast("جاري تحميل " + section.label + "...");
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "list_items");
        putSafe(payload, "section", section.key);

        postAction(payload, false, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                List<SectionItem> items = parseSectionItemsArray(json.optJSONArray("items"), section.key);
                renderCustomSectionItemsDialog(section, items);
            }

            @Override
            public void onError(@NonNull String message) {
                showSimpleDialog(section.label, "تعذر تحميل العناصر: " + message);
            }
        });
    }

    private void renderCustomSectionItemsDialog(@NonNull CategoryEntry section, @NonNull List<SectionItem> items) {
        if (!isAlive()) return;
        LinearLayout box = paddedVerticalLayout(16, 8);
        BottomSheetDialog[] holder = new BottomSheetDialog[1];

        if (!section.description.isEmpty()) {
            box.addView(makeText(section.description, 12.5f, false, secondaryTextColor()));
        }

        if (items.isEmpty()) {
            box.addView(makeText("لا توجد مشاركات منشورة في هذا القسم بعد.", 14f, false, secondaryTextColor()));
        } else {
            for (SectionItem item : items) {
                MaterialCardView card = createCard(10);
                LinearLayout inner = paddedVerticalLayout(12, 10);

                if (!item.imageUrl.isEmpty() && isAlive()) {
                    ImageView iv = new ImageView(activity);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, dp(130));
                    lp.setMargins(0, 0, 0, dp(8));
                    iv.setLayoutParams(lp);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    Glide.with(activity).load(item.imageUrl).into(iv);
                    inner.addView(iv);
                }

                if (item.pinned) inner.addView(createBadge("مثبّت", "#FEF3C7", "#92400E"));
                inner.addView(makeText(item.bestHeading(), 15f, true, primaryTextColor()));
                String content = item.bestContent();
                if (!content.isEmpty()) inner.addView(makeText(content, 13f, false, primaryTextColor()));
                if (!item.formattedPrice().isEmpty()) {
                    inner.addView(makeText("السعر: " + item.formattedPrice(), 13f, true, Color.parseColor("#0F6E56")));
                }
                if (!item.bestLocation().isEmpty()) {
                    inner.addView(makeText("المكان: " + item.bestLocation(), 12.5f, false, secondaryTextColor()));
                }

                HorizontalScrollView hs = new HorizontalScrollView(activity);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout act = new LinearLayout(activity);
                act.setOrientation(LinearLayout.HORIZONTAL);
                act.setPadding(0, dp(8), 0, 0);
                if (!item.phone.isEmpty()) {
                    MaterialButton bCall = actionBtn("اتصال", "#E1F5EE", "#0F6E56");
                    bCall.setOnClickListener(v -> dialNumber(item.phone));
                    act.addView(bCall);
                }
                String wa = !item.whatsapp.isEmpty() ? item.whatsapp : item.phone;
                if (!wa.isEmpty()) {
                    MaterialButton bWa = actionBtn("واتساب", "#DCFCE7", "#166534");
                    bWa.setOnClickListener(v -> openWhatsApp(wa, item.bestHeading()));
                    act.addView(bWa);
                }
                if (!item.linkUrl.isEmpty()) {
                    MaterialButton bLink = actionBtn("فتح الرابط", "#D3E3FD", "#041E49");
                    bLink.setOnClickListener(v -> openExternalUrl(item.linkUrl));
                    act.addView(bLink);
                }
                MaterialButton bFlag = actionBtn("إبلاغ", "#FEE2E2", "#991B1B");
                bFlag.setOnClickListener(v -> showAbuseReportDialog("مشاركة في " + section.label, item.id, item.bestHeading()));
                act.addView(bFlag);

                hs.addView(act);
                inner.addView(hs);

                card.addView(inner);
                box.addView(card);
            }
        }

        holder[0] = showModernBottomSheet(
                section.label + " (" + items.size() + ")",
                "اسحب للأسفل للتحديث",
                box,
                section.allowUserSubmit ? "إضافة مشاركة" : null,
                section.allowUserSubmit ? () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showSubmitSectionItemDialog(section);
                } : null,
                (sheet, srl) -> {
                    srl.setRefreshing(false);
                    if (sheet.isShowing()) sheet.dismiss();
                    showCustomSectionItemsDialog(section);
                }
        );
    }

    // ==================== نافذة الإبلاغ عن محتوى مخالف (UGC Compliance) وتذكرة حذف الحساب ====================

    public void showAbuseReportDialog(@NonNull String targetType,
                                      @NonNull String targetId,
                                      @NonNull String targetName) {
        if (!isAlive()) return;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        form.addView(makeText("العنصر المُبلَّغ عنه: " + safeStr(targetName), 13.5f, true, primaryTextColor()));
        form.addView(makeText("النوع: " + safeStr(targetType), 12f, false, secondaryTextColor()));

        String[] reasons = {
                "بيانات خاطئة أو غير دقيقة",
                "رقم هاتف خطأ أو نشاط مغلق نهائياً",
                "محتوى غير لائق أو مسيء",
                "إعلان مكرر أو مزعج",
                "مخالفة أخرى"
        };
        TextView tvLbl = makeText("سبب الإبلاغ *", 12f, true, accentGreenTextColor());
        tvLbl.setPadding(0, dp(8), 0, dp(2));
        Spinner spReason = new Spinner(activity);
        spReason.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, reasons));

        EditText etNotes = makeInput("تفاصيل إضافية تساعد الإدارة في المراجعة (اختياري)");
        etNotes.setMinLines(2);
        etNotes.setGravity(Gravity.TOP | Gravity.START);

        form.addView(tvLbl);
        form.addView(spReason);
        form.addView(etNotes);
        form.addView(makeText("تُرسل الملاحظة مباشرة لفريق إدارة شبرامنت لايف لمراجعتها واتخاذ الإجراء المناسب.", 11.5f, false, secondaryTextColor()));

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("إبلاغ عن مخالفة")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال البلاغ", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String reason = reasons[Math.max(0, spReason.getSelectedItemPosition())];
            String notes = etNotes.getText().toString().trim();
            String details = "النوع: " + safeStr(targetType)
                    + "\nالاسم: " + safeStr(targetName)
                    + (safeStr(targetId).isEmpty() ? "" : "\nالمعرف: " + safeStr(targetId))
                    + "\nالسبب: " + reason
                    + (notes.isEmpty() ? "" : "\nتفاصيل إضافية: " + notes);

            JSONObject payload = new JSONObject();
            putSafe(payload, "action", "submit_item");
            putSafe(payload, "section", "city_reports");
            putSafe(payload, "type", "بلاغ مخالفة محتوى");
            putSafe(payload, "title", "إبلاغ عن مخالفة: " + safeStr(targetName));
            putSafe(payload, "details", details);
            putSafe(payload, "body", details);

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(payload, true, new JsonCallback() {
                @Override
                public void onSuccess(@NonNull JSONObject json) {
                    dlg.dismiss();
                    toast("تم استلام بلاغك عن المخالفة وسيتم مراجعته فوراً من الإدارة ✓");
                }

                @Override
                public void onError(@NonNull String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast("تعذر إرسال البلاغ الآن: " + message);
                }
            });
        });
    }

    public void submitAccountDeletionTicket(@NonNull String email,
                                            @NonNull String uid,
                                            @NonNull String displayName,
                                            @NonNull Runnable onComplete) {
        JSONObject payload = new JSONObject();
        String details = "طلب المستخدم حذف حسابه وبياناته المرتبطة من داخل تطبيق شبرامنت لايف.\n"
                + "الاسم: " + safeStr(displayName) + "\n"
                + "البريد: " + safeStr(email) + "\n"
                + "UID: " + safeStr(uid);
        putSafe(payload, "action", "submit_item");
        putSafe(payload, "section", "city_reports");
        putSafe(payload, "type", "طلب حذف حساب وبيانات");
        putSafe(payload, "title", "طلب حذف حساب: " + (safeStr(email).isEmpty() ? safeStr(uid) : safeStr(email)));
        putSafe(payload, "details", details);
        putSafe(payload, "body", details);

        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                onComplete.run();
            }

            @Override
            public void onError(@NonNull String message) {
                onComplete.run();
            }
        });
    }

    private interface SheetRefreshCallback {
        void onRefresh(@NonNull BottomSheetDialog sheet, @NonNull SwipeRefreshLayout srl);
    }

    private BottomSheetDialog showModernBottomSheet(@NonNull String title,
                                                    String subtitle,
                                                    @NonNull View bodyContent,
                                                    String primaryLabel,
                                                    Runnable primaryAction,
                                                    SheetRefreshCallback refreshCallback) {
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        boolean night = isNightMode();

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        int sheetBgFallback = night ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF");
        int sheetBg = ShabramantModelsAndUtils.resolveThemeColor(activity,
                com.google.android.material.R.attr.colorSurfaceContainerLow, sheetBgFallback);
        GradientDrawable topRounded = new GradientDrawable();
        topRounded.setColor(sheetBg);
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        root.setBackground(topRounded);

        root.setFocusableInTouchMode(true);
        root.requestFocus();

        // مقبض السحب / الإغلاق السريع
        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.setMargins(0, dp(10), 0, dp(8));
        handle.setLayoutParams(hLp);
        handle.setBackground(pillBg(night ? "#3B4554" : "#CBD5E1"));
        handle.setOnClickListener(v -> sheet.dismiss());
        root.addView(handle);

        // ترويسة اللوحة
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(2), dp(18), dp(10));
        header.addView(makeText(title, 17f, true, primaryTextColor()));
        if (!safeStr(subtitle).isEmpty()) {
            TextView tvSub = makeText(subtitle, 12f, false, secondaryTextColor());
            tvSub.setPadding(0, dp(2), 0, 0);
            header.addView(tvSub);
        }
        root.addView(header);

        // جسم اللوحة القابل للتمرير بسلاسة للأعلى وللأسفل مع السحب للتحديث فقط عند أعلى القائمة
        NestedScrollView nestedScroll = new NestedScrollView(activity);
        nestedScroll.setFillViewport(true);
        nestedScroll.setSmoothScrollingEnabled(true);
        nestedScroll.addView(bodyContent, new NestedScrollView.LayoutParams(
                NestedScrollView.LayoutParams.MATCH_PARENT, NestedScrollView.LayoutParams.WRAP_CONTENT));

        int maxBodyH = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.70f);
        if (refreshCallback != null) {
            SwipeRefreshLayout srl = new SwipeRefreshLayout(activity);
            srl.setColorSchemeColors(Color.parseColor("#0F6E56"), Color.parseColor("#1A73E8"));
            srl.addView(nestedScroll, new SwipeRefreshLayout.LayoutParams(
                    SwipeRefreshLayout.LayoutParams.MATCH_PARENT, SwipeRefreshLayout.LayoutParams.MATCH_PARENT));
            // منع تفعيل السحب للتحديث قبل وصول التمرير لأعلى القائمة تماماً
            srl.setOnChildScrollUpCallback((parent, child) -> nestedScroll.canScrollVertically(-1));
            srl.setOnRefreshListener(() -> refreshCallback.onRefresh(sheet, srl));
            root.addView(srl, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, maxBodyH));
        } else {
            root.addView(nestedScroll, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, maxBodyH));
        }

        // شريط الأزرار السفلي
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(dp(18), dp(10), dp(18), dp(16));
        footer.setGravity(Gravity.CENTER_VERTICAL);

        if (!safeStr(primaryLabel).isEmpty() && primaryAction != null) {
            MaterialButton btnPrimary = actionBtn(primaryLabel, "#0F6E56", "#FFFFFF");
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            pLp.setMarginEnd(dp(8));
            btnPrimary.setLayoutParams(pLp);
            btnPrimary.setOnClickListener(v -> primaryAction.run());
            footer.addView(btnPrimary);
        }

        MaterialButton btnClose = new MaterialButton(activity, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnClose.setText("إغلاق");
        btnClose.setTextColor(primaryTextColor());
        btnClose.setStrokeColor(ColorStateList.valueOf(Color.parseColor(night ? "#3B4554" : "#CBD5E1")));
        btnClose.setCornerRadius(dp(12));
        btnClose.setInsetTop(0);
        btnClose.setInsetBottom(0);
        btnClose.setLayoutParams(new LinearLayout.LayoutParams(
                safeStr(primaryLabel).isEmpty() ? LinearLayout.LayoutParams.MATCH_PARENT : LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(42)));
        btnClose.setOnClickListener(v -> sheet.dismiss());
        footer.addView(btnClose);
        root.addView(footer);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            footer.setPadding(dp(18), dp(10), dp(18), sysBars.bottom + dp(16));
            return insets;
        });

        sheet.setContentView(root);
        sheet.setCanceledOnTouchOutside(true);
        sheet.setOnShowListener(d -> {
            View bs = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) {
                bs.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bs);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                // منع BottomSheetBehavior من خطف حركة التمرير للأعلى أثناء تصفح القوائم الطويلة
                behavior.setDraggable(false);
            }
        });
        sheet.show();
        return sheet;
    }

    private void showSubmitSectionItemDialog(@NonNull CategoryEntry section) {
        if (section.allowAnonSubmit
                && !ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_VERIFIED_ONLY_PUBLISH)) {
            showSubmitSectionItemDialogInternal(section);
            return;
        }
        ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity,
                isSignedInWithGoogle(),
                callbacks.isLocalAdmin(),
                callbacks::onRequestGoogleSignIn,
                () -> showSubmitSectionItemDialogInternal(section));
    }

    private void showSubmitSectionItemDialogInternal(@NonNull CategoryEntry section) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        boolean isBlood = "blood_requests".equals(section.key);
        EditText etTitle = makeInput(isBlood ? "عنوان النداء (اختياري)" : "عنوان المشاركة *");
        EditText etBlood = isBlood ? makeInput("فصيلة الدم * (مثال: O+ أو A-)") : null;
        EditText etBody = makeInput("التفاصيل *");
        etBody.setMinLines(3);
        EditText etLoc = makeInput("العنوان أو المستشفى (اختياري)");
        EditText etPhone = makeInput("رقم التواصل (اختياري)");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etPrice = !isBlood ? makeInput("السعر إن وجد (اختياري)") : null;
        EditText etImage = !isBlood ? makeInput("رابط صورة https:// (اختياري)") : null;

        if (etBlood != null) form.addView(etBlood);
        form.addView(etTitle);
        form.addView(etBody);
        form.addView(etLoc);
        form.addView(etPhone);
        if (etPrice != null) form.addView(etPrice);
        final AlertDialog[] dlgRef = new AlertDialog[1];
        if (etImage != null) attachImageUploadPicker(form, etImage, dlgRef, "");

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("إضافة في: " + section.label)
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال", null)
                .create();
        dlgRef[0] = dlg;
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeDynamicUploads > 0) { toast("انتظر اكتمال رفع الصورة أولاً"); return; }
            String t = etTitle.getText().toString().trim();
            String b = etBody.getText().toString().trim();
            String blood = etBlood == null ? "" : etBlood.getText().toString().trim();
            if (isBlood && blood.isEmpty()) {
                etBlood.setError("أدخل فصيلة الدم");
                return;
            }
            if (t.isEmpty() && b.isEmpty() && blood.isEmpty()) {
                etBody.setError("اكتب المحتوى أولاً");
                return;
            }
            String img = etImage == null ? "" : etImage.getText().toString().trim();
            warnIfHttpUrl(img);

            JSONObject payload = new JSONObject();
            putSafe(payload, "action", "submit_item");
            putSafe(payload, "section", section.key);
            if (!t.isEmpty()) putSafe(payload, "title", t);
            if (!blood.isEmpty()) putSafe(payload, "bloodType", blood);
            if (!b.isEmpty()) {
                putSafe(payload, "body", b);
                putSafe(payload, "details", b);
            }
            String loc = etLoc.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            if (!loc.isEmpty()) putSafe(payload, "location", loc);
            if (!phone.isEmpty()) putSafe(payload, "phone", phone);
            if (etPrice != null && !etPrice.getText().toString().trim().isEmpty()) {
                putSafe(payload, "price", etPrice.getText().toString().trim());
            }
            if (!img.isEmpty()) putSafe(payload, "imageUrl", img);

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(payload, true, new JsonCallback() {
                @Override
                public void onSuccess(@NonNull JSONObject json) {
                    dlg.dismiss();
                    toast(optCleanString(json, "reply_ar").isEmpty() ? "تم إرسال مشاركتك بنجاح" : optCleanString(json, "reply_ar"));
                    if (section.autoApprove) showCustomSectionItemsDialog(section);
                }

                @Override
                public void onError(@NonNull String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    // ==================== 8) عرض market_prices وsection_items من رد Gemini ====================

    /**
     * يُستدعى داخل onSuccess في sendQueryToAssistant بعد تطبيق الأماكن.
     * يعرض بطاقات أسعار البورصة وعناصر الأقسام الراجعة من السيرفر داخل llServicesContainer بدون تعديل XML.
     */
    public void handleAssistantResponseExtras(@NonNull JSONObject json, @NonNull LinearLayout container) {
        removePreviousExtraCards(container);

        JSONArray mpArr = json.optJSONArray("market_prices");
        JSONArray secArr = json.optJSONArray("section_items");
        List<MarketPriceItem> prices = parseMarketPricesArray(mpArr);
        List<SectionItem> secItems = parseSectionItemsArray(secArr, "");

        if (!prices.isEmpty()) {
            StringBuilder summary = new StringBuilder();
            int limit = Math.min(3, prices.size());
            for (int i = 0; i < limit; i++) {
                if (i > 0) summary.append(" | ");
                summary.append(prices.get(i).item).append(": ").append(prices.get(i).formattedPrice());
            }
            callbacks.onHighlightsChanged(summary.toString(), "من بحث Gemini");

            boolean night = ShabramantModelsAndUtils.isNightMode(activity);
            MaterialCardView card = new MaterialCardView(activity);
            LinearLayout.LayoutParams mcLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            mcLp.bottomMargin = dp(12);
            card.setLayoutParams(mcLp);
            card.setRadius(dp(20));
            card.setCardElevation(dp(2));
            card.setCardBackgroundColor(night ? Color.parseColor("#111B27") : Color.WHITE);
            card.setStrokeWidth(dp(1));
            card.setStrokeColor(Color.parseColor("#4D0F766E"));
            card.setTag(EXTRA_CARD_TAGS[0]);

            LinearLayout inner = paddedVerticalLayout(14, 12);
            inner.addView(createBadge("📊 بورصة الأسعار المطابقة", "#D1FAE5", "#065F46"));

            for (MarketPriceItem mp : prices) {
                LinearLayout pRow = new LinearLayout(activity);
                pRow.setOrientation(LinearLayout.HORIZONTAL);
                pRow.setGravity(Gravity.CENTER_VERTICAL);
                pRow.setPadding(0, dp(8), 0, dp(4));

                LinearLayout left = new LinearLayout(activity);
                left.setOrientation(LinearLayout.VERTICAL);
                left.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                left.addView(makeText(mp.item, 14f, true, primaryTextColor()));
                if (!mp.notes.isEmpty()) {
                    left.addView(makeText(mp.notes, 11.5f, false, secondaryTextColor()));
                }
                pRow.addView(left);

                TextView tvP = makeText(mp.formattedPrice(), 13f, true,
                        night ? Color.parseColor("#A7F3D0") : Color.parseColor("#065F46"));
                tvP.setPadding(dp(10), dp(5), dp(10), dp(5));
                tvP.setBackground(pillBg(night ? "#064E3B" : "#ECFDF5"));
                pRow.addView(tvP);
                inner.addView(pRow);
            }
            MaterialButton bMore = actionBtn("📊 فتح بورصة الأسعار كاملة", "#0F766E", "#FFFFFF");
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
            bLp.setMargins(0, dp(10), 0, 0);
            bMore.setLayoutParams(bLp);
            bMore.setOnClickListener(v -> showMarketPricesDialog());
            inner.addView(bMore);

            card.addView(inner);
            container.addView(card, 0);
        }

        if (!secItems.isEmpty()) {
            MaterialCardView card = createCard(10);
            card.setTag(EXTRA_CARD_TAGS[1]);
            LinearLayout inner = paddedVerticalLayout(12, 10);
            inner.addView(createBadge("نتائج من أقسام التطبيق", "#FEF3C7", "#92400E"));

            for (SectionItem s : secItems) {
                String heading = s.bestHeading();
                if (!s.price.isEmpty()) heading += " — " + s.formattedPrice();
                TextView tvH = makeText("• " + heading, 13.5f, true, primaryTextColor());
                tvH.setPadding(0, dp(4), 0, 0);
                inner.addView(tvH);
                if (!s.body.isEmpty()) {
                    inner.addView(makeText(s.body, 12.5f, false, secondaryTextColor()));
                }
                if (!s.address.isEmpty()) {
                    inner.addView(makeText(s.address, 12f, false, secondaryTextColor()));
                }
                if (!s.phone.isEmpty()) {
                    MaterialButton bCall = actionBtn("اتصال: " + s.phone, "#E1F5EE", "#0F6E56");
                    LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
                    cLp.setMargins(0, dp(4), 0, dp(2));
                    bCall.setLayoutParams(cLp);
                    bCall.setOnClickListener(v -> dialNumber(s.phone));
                    inner.addView(bCall);
                }
            }

            card.addView(inner);
            int insertPos = prices.isEmpty() ? 0 : Math.min(1, container.getChildCount());
            container.addView(card, insertPos);
        }
    }

    public void removePreviousExtraCards(@NonNull LinearLayout container) {
        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            Object tag = container.getChildAt(i).getTag();
            if (EXTRA_CARD_TAGS[0].equals(tag) || EXTRA_CARD_TAGS[1].equals(tag)) {
                container.removeViewAt(i);
            }
        }
    }

    // ==================== 9) مساعد آمن لتحليل المنتجات وحذف النشاط ====================

    /**
     * يحلل نص المنتجات مع الحفاظ على الشرطات داخل اسم المنتج (مثل: زيت 5W-30 - 500 جنيه).
     */
    public JSONArray parseProductsInputSafe(String rawText) {
        JSONArray arr = new JSONArray();
        if (rawText == null || rawText.trim().isEmpty()) return arr;
        String[] lines = rawText.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String pName = trimmed;
            String rawPrice = "";
            int idx = trimmed.lastIndexOf(" - ");
            if (idx == -1) idx = trimmed.lastIndexOf(':');
            if (idx == -1) idx = trimmed.lastIndexOf('-');
            if (idx > 0 && idx < trimmed.length() - 1) {
                int sepLen = trimmed.startsWith(" - ", idx) ? 3 : 1;
                pName = trimmed.substring(0, idx).trim();
                rawPrice = trimmed.substring(idx + sepLen).trim();
            }
            if (pName.isEmpty()) continue;

            Object priceVal = JSONObject.NULL;
            String unit = "";
            if (!rawPrice.isEmpty()) {
                String norm = normalizeDigits(rawPrice);
                Matcher m = PRICE_PATTERN.matcher(norm);
                if (m.matches() && !RANGE_REST_PATTERN.matcher(safeStr(m.group(2))).find()) {
                    String numStr = m.group(1);
                    numStr = THOUSANDS_PATTERN.matcher(numStr).matches()
                            ? numStr.replace(",", "") : numStr.replace(",", ".");
                    try {
                        double d = Double.parseDouble(numStr);
                        if (isFiniteCompat(d) && d >= 0) {
                            double r = Math.round(d * 100.0) / 100.0;
                            priceVal = (Math.floor(r) == r && Math.abs(r) < 1e15) ? (Object) ((long) r) : r;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                    unit = safeStr(m.group(2));
                } else {
                    unit = rawPrice;
                }
            }
            JSONObject obj = new JSONObject();
            putSafe(obj, "name", pName);
            putSafe(obj, "price", priceVal);
            putSafe(obj, "unit", unit);
            putSafe(obj, "available", true);
            arr.put(obj);
        }
        return arr;
    }

    public void confirmDeleteBusiness(@NonNull String serviceId, @NonNull String bizName, @NonNull Runnable onDeleted) {
        if (!hasPermission("delete")) {
            toast("صلاحية الحذف النهائي غير مفعّلة لحسابك — تواصل مع المدير العام");
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("حذف نهائي: " + bizName)
                .setMessage("هل أنت متأكد من حذف هذا النشاط نهائياً من قاعدة البيانات؟ لا يمكن التراجع.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف نهائي", (d, w) -> {
                    JSONObject payload = new JSONObject();
                    putSafe(payload, "action", "admin_delete_business");
                    putSafe(payload, "service_id", serviceId);
                    postAction(payload, true, new JsonCallback() {
                        @Override
                        public void onSuccess(@NonNull JSONObject json) {
                            toast(optCleanString(json, "reply_ar").isEmpty() ? "تم حذف النشاط" : optCleanString(json, "reply_ar"));
                            onDeleted.run();
                        }

                        @Override
                        public void onError(@NonNull String message) {
                            toast(message);
                        }
                    });
                })
                .show();
    }

    // ==================== 10) مركز الإدارة الديناميكية (للأدمن فقط) ====================

    public void openAdminSettings() {
        if (!hasPermission("config")) {
            toast("صلاحية تعديل إعدادات التطبيق غير مفعّلة لحسابك");
            return;
        }
        fetchAdminConfigAndEdit(false);
    }

    public void openAdminEmergencyNumbers() {
        if (!hasPermission("config")) {
            toast("صلاحية تعديل أرقام الطوارئ غير مفعّلة لحسابك");
            return;
        }
        fetchAdminConfigAndEdit(true);
    }

    public void openAdminCategories(@NonNull String target) {
        if (!hasPermission("config")) {
            toast("صلاحية تعديل الأقسام غير مفعّلة لحسابك");
            return;
        }
        fetchAdminConfigAndManageCategories(target);
    }

    public void openAdminMarketPrices() {
        if (!hasPermission("market")) {
            toast("صلاحية إدارة بورصة الأسعار غير مفعّلة لحسابك");
            return;
        }
        showAdminMarketPricesDialog();
    }

    public void openAdminSection(@NonNull String section, @NonNull String sectionLabel) {
        if (!hasPermission(requiredPermForSection(section))) {
            toast("ليست لديك صلاحية إدارة هذا القسم");
            return;
        }
        showAdminSectionItemsDialog(section, sectionLabel);
    }

    public void openAdminCustomSectionsChooser() {
        if (!hasPermission("sections")) {
            toast("صلاحية إدارة الأقسام المخصصة غير مفعّلة لحسابك");
            return;
        }
        chooseCustomSectionForAdmin();
    }

    public void openAdminSectionItemForm(@NonNull String section, @NonNull String sectionLabel, SectionItem existing) {
        if (!hasPermission(requiredPermForSection(section))) {
            toast("ليست لديك صلاحية تعديل هذا القسم");
            return;
        }
        showAdminSectionItemForm(section, sectionLabel, existing);
    }

    public void showDynamicAdminHubDialog() {
        if (!hasAdminAccess()) {
            toast("هذه اللوحة متاحة لمشرف الدليل فقط");
            return;
        }
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (hasPermission("config")) {
            labels.add("إعدادات التطبيق والذكاء الاصطناعي والإعلان");
            actions.add(() -> fetchAdminConfigAndEdit(false));
            labels.add("إدارة أرقام الطوارئ الديناميكية");
            actions.add(() -> fetchAdminConfigAndEdit(true));
            labels.add("إدارة أقسام الخدمات (Services)");
            actions.add(() -> fetchAdminConfigAndManageCategories("services"));
            labels.add("إدارة أقسام البورصة (Market)");
            actions.add(() -> fetchAdminConfigAndManageCategories("market"));
            labels.add("إدارة أقسام المجتمع (Custom Sections)");
            actions.add(() -> fetchAdminConfigAndManageCategories("sections"));
        }
        if (hasPermission("market")) {
            labels.add("إدارة أصناف بورصة الأسعار");
            actions.add(this::showAdminMarketPricesDialog);
        }
        if (hasPermission("alerts")) {
            labels.add("إدارة تنبيهات المدينة (city_alerts)");
            actions.add(() -> showAdminSectionItemsDialog("city_alerts", "تنبيهات المدينة"));
        }
        if (hasPermission("blood")) {
            labels.add("إدارة نداءات التبرع بالدم (blood_requests)");
            actions.add(() -> showAdminSectionItemsDialog("blood_requests", "نداءات التبرع بالدم"));
        }
        if (hasPermission("reports")) {
            labels.add("مراجعة بلاغات المواطنين (city_reports)");
            actions.add(() -> showAdminSectionItemsDialog("city_reports", "بلاغات المواطنين"));
        }
        if (hasPermission("config") || hasPermission("reports")) {
            labels.add("إدارة أنواع وتصنيفات البلاغات (مياه، كهرباء...)");
            actions.add(this::openAdminReportTypes);
        }
        if (hasPermission("sections")) {
            labels.add("إدارة عناصر قسم مخصص آخر");
            actions.add(this::chooseCustomSectionForAdmin);
        }
        if (labels.isEmpty()) {
            toast("لا توجد صلاحيات مفعّلة في هذا المركز لحسابك حالياً");
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("مركز الإدارة الديناميكية")
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void fetchAdminConfigAndEdit(boolean emergencyMode) {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_get_config");
        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                JSONObject cObj = json.optJSONObject("config");
                if (cObj != null) {
                    currentConfig = parseConfigObject(cObj);
                    rebuildLabelMaps();
                }
                if (emergencyMode) showAdminEmergencyNumbersDialog();
                else showAdminSettingsFormDialog();
            }

            @Override
            public void onError(@NonNull String message) {
                toast(message);
            }
        });
    }

    private void showAdminSettingsFormDialog() {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        EditText etAppName = makeInput("اسم التطبيق");
        etAppName.setText(currentConfig.appName);
        EditText etCity = makeInput("اسم المدينة / المنطقة");
        etCity.setText(currentConfig.cityName);
        EditText etModel = makeInput("موديل Gemini (مثال: gemini-3.5-flash-lite)");
        etModel.setText(currentConfig.aiModel);
        EditText etHint = makeInput("توجيه إضافي لمساعد Gemini");
        etHint.setMinLines(2);
        etHint.setText(currentConfig.assistantSystemHint);
        EditText etAnn = makeInput("إعلان / شريط علوي ثابت (اتركه فارغاً للإخفاء)");
        etAnn.setMinLines(2);
        etAnn.setText(currentConfig.announcement);
        EditText etLimit = makeInput("حد الأنشطة (50 - 1000)");
        etLimit.setInputType(InputType.TYPE_CLASS_NUMBER);
        etLimit.setText(String.valueOf(currentConfig.servicesQueryLimit));
        EditText etTtl = makeInput("مدة الكاش بالملي ثانية (15000 - 300000)");
        etTtl.setInputType(InputType.TYPE_CLASS_NUMBER);
        etTtl.setText(String.valueOf(currentConfig.cacheTtlMs));
        EditText etStopWords = makeInput("كلمات توقف إضافية (مفصولة بفاصلة)");
        etStopWords.setText(TextUtils.join("، ", currentConfig.extraStopWords));
        EditText etPriceKw = makeInput("كلمات دالة على الأسعار (مفصولة بفاصلة)");
        etPriceKw.setText(TextUtils.join("، ", currentConfig.extraPriceKeywords));
        CheckBox cbStrict = new CheckBox(activity);
        cbStrict.setText("تفعيل strictCategories (قبول الأقسام المعرفة فقط)");
        cbStrict.setChecked(currentConfig.strictCategories);

        form.addView(etAppName);
        form.addView(etCity);
        form.addView(etModel);
        form.addView(etHint);
        form.addView(etAnn);
        form.addView(etLimit);
        form.addView(etTtl);
        form.addView(etStopWords);
        form.addView(etPriceKw);
        form.addView(cbStrict);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("إعدادات التطبيق والذكاء الاصطناعي")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String model = etModel.getText().toString().trim().replaceFirst("^models/", "");
            if (!model.isEmpty() && !MODEL_PATTERN.matcher(model).matches()) {
                etModel.setError("صيغة اسم الموديل غير صالحة (يجب أن تبدأ بـ gemini-)");
                return;
            }
            JSONObject payload = new JSONObject();
            putSafe(payload, "action", "admin_save_config");
            putSafe(payload, "appName", etAppName.getText().toString().trim());
            putSafe(payload, "cityName", etCity.getText().toString().trim());
            putSafe(payload, "aiModel", model);
            putSafe(payload, "assistantSystemHint", etHint.getText().toString().trim());
            putSafe(payload, "announcement", etAnn.getText().toString().trim());
            putSafe(payload, "strictCategories", cbStrict.isChecked());
            putSafe(payload, "servicesQueryLimit", parseIntSafe(etLimit.getText().toString(), 300));
            putSafe(payload, "cacheTtlMs", parseIntSafe(etTtl.getText().toString(), 60000));
            putSafe(payload, "extraStopWords", splitCsvToJson(etStopWords.getText().toString()));
            putSafe(payload, "extraPriceKeywords", splitCsvToJson(etPriceKw.getText().toString()));

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(payload, true, new JsonCallback() {
                @Override
                public void onSuccess(@NonNull JSONObject json) {
                    dlg.dismiss();
                    JSONObject saved = json.optJSONObject("config");
                    if (saved != null) {
                        currentConfig = parseConfigObject(saved);
                        rebuildLabelMaps();
                        prefs.edit().putString(KEY_CONFIG_JSON, saved.toString()).apply();
                        applyConfigToHost();
                    }
                    toast(optCleanString(json, "reply_ar").isEmpty() ? "تم حفظ الإعدادات" : optCleanString(json, "reply_ar"));
                }

                @Override
                public void onError(@NonNull String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    private void showAdminEmergencyNumbersDialog() {
        LinearLayout box = paddedVerticalLayout(16, 10);
        boolean night = isNightMode();

        // بطاقة توضيحية علوية
        MaterialCardView infoCard = createCard(10);
        infoCard.setRadius(dp(16));
        LinearLayout infoIn = paddedVerticalLayout(12, 10);
        infoIn.addView(makeText("☎️ أرقام الطوارئ الأساسية (123، 122، 180، 121، 125) ثابتة وتظهر تلقائياً دائماً.", 12.5f, true, primaryTextColor()));
        infoIn.addView(makeText("أضف هنا أرقاماً إضافية مخصصة لشبرامنت مثل طوارئ الغاز أو الصيانة المحلية:", 12f, false, secondaryTextColor()));
        infoCard.addView(infoIn);
        box.addView(infoCard);

        final BottomSheetDialog[] holder = new BottomSheetDialog[1];
        List<EmergencyEntry> list = new ArrayList<>(currentConfig.emergencyNumbers);
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            EmergencyEntry e = list.get(i);
            MaterialCardView card = createCard(8);
            card.setRadius(dp(18));
            card.setStrokeWidth(dp(1));
            card.setStrokeColor(Color.parseColor(night ? "#4C1D1D" : "#FECACA"));
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(10), dp(14), dp(10));

            LinearLayout infoCol = new LinearLayout(activity);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            infoCol.addView(makeText("🚨 " + e.label, 14.5f, true, primaryTextColor()));
            TextView tvNum = makeText(e.number, 13f, true, Color.parseColor(night ? "#FCA5A5" : "#B91C1C"));
            tvNum.setPadding(0, dp(2), 0, 0);
            infoCol.addView(tvNum);
            row.addView(infoCol);

            MaterialButton bDel = actionBtn("حذف 🗑️", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                List<EmergencyEntry> next = new ArrayList<>(list);
                next.remove(idx);
                saveEmergencyNumbers(next, holder[0]);
            });
            row.addView(bDel);
            card.addView(row);
            box.addView(card);
        }

        // بطاقة إضافة رقم جديد
        MaterialCardView addCard = createCard(10);
        addCard.setRadius(dp(18));
        LinearLayout addIn = paddedVerticalLayout(14, 12);
        addIn.addView(makeText("➕ إضافة رقم طوارئ جديد", 13.5f, true, accentGreenTextColor()));
        EditText etLabel = makeInput("الاسم (مثال: طوارئ الغاز)");
        EditText etNumber = makeInput("الرقم (مثال: 129)");
        etNumber.setInputType(InputType.TYPE_CLASS_PHONE);
        addIn.addView(etLabel);
        addIn.addView(etNumber);
        addCard.addView(addIn);
        box.addView(addCard);

        holder[0] = showModernBottomSheet(
                "☎️ إدارة أرقام الطوارئ الإضافية",
                "الأرقام المضافة: " + list.size() + " • تحديث فوري لكل المستخدمين",
                box,
                "+ إضافة وحفظ",
                () -> {
                    String lbl = etLabel.getText().toString().trim();
                    String num = etNumber.getText().toString().replaceAll("[^0-9+#*]", "");
                    if (lbl.isEmpty() || num.isEmpty()) {
                        toast("أدخل الاسم والرقم أولاً");
                        return;
                    }
                    List<EmergencyEntry> next = new ArrayList<>(list);
                    next.add(new EmergencyEntry(lbl, num));
                    saveEmergencyNumbers(next, holder[0]);
                },
                null);
    }

    private void saveEmergencyNumbers(List<EmergencyEntry> list, DialogInterface parent) {
        JSONArray arr = new JSONArray();
        for (EmergencyEntry e : list) {
            JSONObject o = new JSONObject();
            putSafe(o, "label", e.label);
            putSafe(o, "number", e.number);
            arr.put(o);
        }
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_save_config");
        putSafe(payload, "emergencyNumbers", arr);
        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                if (parent != null) parent.dismiss();
                JSONObject saved = json.optJSONObject("config");
                if (saved != null) {
                    currentConfig = parseConfigObject(saved);
                    prefs.edit().putString(KEY_CONFIG_JSON, saved.toString()).apply();
                    applyConfigToHost();
                }
                toast("تم تحديث أرقام الطوارئ");
                showAdminEmergencyNumbersDialog();
            }

            @Override
            public void onError(@NonNull String message) {
                toast(message);
            }
        });
    }

    private void fetchAdminConfigAndManageCategories(String target) {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_get_config");
        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                JSONObject cObj = json.optJSONObject("config");
                if (cObj != null) {
                    currentConfig = parseConfigObject(cObj);
                    rebuildLabelMaps();
                }
                showAdminCategoriesDialog(target);
            }

            @Override
            public void onError(@NonNull String message) {
                toast(message);
            }
        });
    }

    private void showAdminCategoriesDialog(String target) {
        List<CategoryEntry> list = "market".equals(target) ? currentConfig.marketCategories
                : ("sections".equals(target) ? currentConfig.customSections : currentConfig.serviceCategories);

        LinearLayout box = paddedVerticalLayout(16, 10);
        boolean night = isNightMode();
        final BottomSheetDialog[] holder = new BottomSheetDialog[1];

        for (CategoryEntry c : list) {
            MaterialCardView card = createCard(10);
            card.setRadius(dp(18));
            LinearLayout inner = paddedVerticalLayout(14, 12);

            LinearLayout topRow = new LinearLayout(activity);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvOrder = new TextView(activity);
            tvOrder.setText("#" + c.sortOrder);
            tvOrder.setTextSize(12f);
            tvOrder.setTypeface(null, Typeface.BOLD);
            tvOrder.setGravity(Gravity.CENTER);
            tvOrder.setTextColor(Color.parseColor(night ? "#6EE7B7" : "#0F6E56"));
            LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            oLp.setMarginEnd(dp(10));
            tvOrder.setLayoutParams(oLp);
            GradientDrawable oBg = new GradientDrawable();
            oBg.setColor(Color.parseColor(night ? "#132E27" : "#E1F5EE"));
            oBg.setCornerRadius(dp(12));
            tvOrder.setBackground(oBg);
            topRow.addView(tvOrder);

            LinearLayout infoCol = new LinearLayout(activity);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            infoCol.addView(makeText(c.label, 15f, true, primaryTextColor()));

            LinearLayout pills = new LinearLayout(activity);
            pills.setOrientation(LinearLayout.HORIZONTAL);
            pills.setPadding(0, dp(4), 0, 0);
            pills.addView(createBadge(c.active ? "مفعّل ✓" : "مخفي",
                    c.active ? "#DCFCE7" : "#FEE2E2", c.active ? "#166534" : "#991B1B"));
            pills.addView(createBadge(c.key, night ? "#1E293B" : "#F1F5F9", night ? "#CBD5E1" : "#334155"));
            infoCol.addView(pills);
            topRow.addView(infoCol);
            inner.addView(topRow);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(10), 0, 0);
            MaterialButton bEdit = actionBtn("تعديل ✏️", "#D3E3FD", "#041E49");
            bEdit.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                showCategoryFormDialog(target, c);
            });
            row.addView(bEdit);

            if (!("services".equals(target) && "all".equals(c.key))) {
                MaterialButton bDel = actionBtn("حذف 🗑️", "#FEE2E2", "#991B1B");
                bDel.setOnClickListener(v -> deleteCategory(target, c.key, holder[0]));
                row.addView(bDel);
            }
            inner.addView(row);
            card.addView(inner);
            box.addView(card);
        }

        String title = "market".equals(target) ? "📊 أقسام البورصة"
                : ("sections".equals(target) ? "🧩 أقسام المجتمع" : "🗂️ أقسام الخدمات");
        holder[0] = showModernBottomSheet(
                title + " (" + list.size() + ")",
                "إدارة الترتيب والظهور والتسميات مباشرة دون تحديث التطبيق",
                box,
                "+ إضافة قسم",
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showCategoryFormDialog(target, null);
                },
                (sheet, srl) -> {
                    srl.setRefreshing(false);
                    sheet.dismiss();
                    fetchAdminConfigAndManageCategories(target);
                });
    }

    private void showCategoryFormDialog(String target, CategoryEntry existing) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        EditText etKey = makeInput("المعرّف الإنجليزي key * (مثال: toys_shop)");
        EditText etLabel = makeInput("الاسم بالعربية *");
        EditText etOrder = makeInput("ترتيب الظهور (رقم مثل 10 أو 200)");
        etOrder.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText etKeywords = !"sections".equals(target) ? makeInput("كلمات البحث (مفصولة بفاصلة)") : null;
        EditText etDesc = "sections".equals(target) ? makeInput("وصف القسم") : null;

        CheckBox cbActive = new CheckBox(activity);
        cbActive.setText("مفعّل وظاهر");
        cbActive.setChecked(existing == null || existing.active);

        CheckBox cbPublic = "sections".equals(target) ? new CheckBox(activity) : null;
        CheckBox cbUserSubmit = "sections".equals(target) ? new CheckBox(activity) : null;
        CheckBox cbAnonSubmit = "sections".equals(target) ? new CheckBox(activity) : null;
        CheckBox cbAutoApprove = "sections".equals(target) ? new CheckBox(activity) : null;

        if (cbPublic != null) {
            cbPublic.setText("قراءة عامة للجميع");
            cbPublic.setChecked(existing == null || existing.publicRead);
            cbUserSubmit.setText("السماح بإضافة مشاركات من المستخدمين");
            cbUserSubmit.setChecked(existing != null && existing.allowUserSubmit);
            cbAnonSubmit.setText("السماح بالمشاركة بدون حساب جوجل (مجهول)");
            cbAnonSubmit.setChecked(existing != null && existing.allowAnonSubmit);
            cbAutoApprove.setText("اعتماد تلقائي بدون مراجعة");
            cbAutoApprove.setChecked(existing != null && existing.autoApprove);
        }

        if (existing != null) {
            etKey.setText(existing.key);
            etKey.setEnabled(false);
            etLabel.setText(existing.label);
            etOrder.setText(String.valueOf(existing.sortOrder));
            if (etKeywords != null) etKeywords.setText(TextUtils.join("، ", existing.keywords));
            if (etDesc != null) etDesc.setText(existing.description);
        } else {
            etOrder.setText("200");
        }

        form.addView(etKey);
        form.addView(etLabel);
        form.addView(etOrder);
        if (etKeywords != null) form.addView(etKeywords);
        if (etDesc != null) form.addView(etDesc);
        form.addView(cbActive);
        if (cbPublic != null) {
            form.addView(cbPublic);
            form.addView(cbUserSubmit);
            form.addView(cbAnonSubmit);
            form.addView(cbAutoApprove);
        }

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? "إضافة قسم جديد" : "تعديل قسم")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String key = etKey.getText().toString().trim().toLowerCase(Locale.ROOT);
            String label = etLabel.getText().toString().trim();
            if (!SLUG_PATTERN.matcher(key).matches()) {
                etKey.setError("حروف إنجليزية صغيرة/أرقام/_/- (2 إلى 48 حرف)");
                return;
            }
            if (label.isEmpty()) {
                etLabel.setError("اكتب الاسم العربي");
                return;
            }
            JSONObject payload = new JSONObject();
            putSafe(payload, "action", "admin_save_category");
            putSafe(payload, "target", target);
            putSafe(payload, "key", key);
            putSafe(payload, "label", label);
            putSafe(payload, "sortOrder", parseIntSafe(etOrder.getText().toString(), 200));
            putSafe(payload, "active", cbActive.isChecked());
            if (etKeywords != null) putSafe(payload, "keywords", splitCsvToJson(etKeywords.getText().toString()));
            if (etDesc != null) putSafe(payload, "description", etDesc.getText().toString().trim());
            if (cbPublic != null) {
                putSafe(payload, "publicRead", cbPublic.isChecked());
                putSafe(payload, "allowUserSubmit", cbUserSubmit.isChecked());
                putSafe(payload, "allowAnonSubmit", cbAnonSubmit.isChecked());
                putSafe(payload, "autoApprove", cbAutoApprove.isChecked());
            }

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(payload, true, new JsonCallback() {
                @Override
                public void onSuccess(@NonNull JSONObject json) {
                    dlg.dismiss();
                    toast(optCleanString(json, "reply_ar").isEmpty() ? "تم حفظ القسم" : optCleanString(json, "reply_ar"));
                    refreshAppConfig(false);
                    fetchAdminConfigAndManageCategories(target);
                }

                @Override
                public void onError(@NonNull String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    private void deleteCategory(String target, String key, DialogInterface parent) {
        new AlertDialog.Builder(activity)
                .setTitle("حذف القسم: " + key)
                .setMessage("هل تريد حذف هذا القسم من الإعدادات؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (d, w) -> {
                    JSONObject payload = new JSONObject();
                    putSafe(payload, "action", "admin_delete_category");
                    putSafe(payload, "target", target);
                    putSafe(payload, "key", key);
                    postAction(payload, true, new JsonCallback() {
                        @Override
                        public void onSuccess(@NonNull JSONObject json) {
                            if (parent != null) parent.dismiss();
                            toast("تم حذف القسم");
                            refreshAppConfig(false);
                            fetchAdminConfigAndManageCategories(target);
                        }

                        @Override
                        public void onError(@NonNull String message) {
                            toast(message);
                        }
                    });
                })
                .show();
    }

    private void showAdminMarketPricesDialog() {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_list_market_prices");
        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                List<MarketPriceItem> items = parseMarketPricesArray(json.optJSONArray("prices"));
                renderAdminMarketPricesDialog(items);
            }

            @Override
            public void onError(@NonNull String message) {
                toast(message);
            }
        });
    }

    private void renderAdminMarketPricesDialog(@NonNull List<MarketPriceItem> items) {
        LinearLayout rootBox = paddedVerticalLayout(14, 10);
        boolean night = isNightMode();
        final BottomSheetDialog[] holder = new BottomSheetDialog[1];

        int activeCount = 0;
        for (MarketPriceItem m : items) {
            if (m.active) activeCount++;
        }

        // ترويسة تنفيذية لبورصة الإدارة
        LinearLayout hero = new LinearLayout(activity);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(16), dp(13), dp(16), dp(13));
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#064E3B"), Color.parseColor("#0F766E")});
        heroBg.setCornerRadius(dp(18));
        hero.setBackground(heroBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.setMargins(0, 0, 0, dp(10));
        hero.setLayoutParams(hLp);
        hero.addView(makeText("📈 لوحة إدارة بورصة الأسعار", 14.5f, true, Color.WHITE));
        TextView tvKpi = makeText("إجمالي الأصناف: " + items.size()
                + "  •  ظاهر: " + activeCount
                + "  •  مخفي: " + Math.max(0, items.size() - activeCount),
                12f, false, Color.parseColor("#D1FAE5"));
        tvKpi.setPadding(0, dp(3), 0, 0);
        hero.addView(tvKpi);
        rootBox.addView(hero);

        // بحث فوري داخل أصناف الإدارة
        EditText etSearch = makeInput("🔍 ابحث باسم الصنف أو التصنيف أو السعر...");
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.setMargins(0, 0, 0, dp(10));
        etSearch.setLayoutParams(sLp);
        rootBox.addView(etSearch);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        rootBox.addView(listBox);

        Runnable renderList = () -> {
            listBox.removeAllViews();
            String q = etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
            List<MarketPriceItem> filtered = new ArrayList<>();
            for (MarketPriceItem mp : items) {
                if (!q.isEmpty()) {
                    String hay = (mp.item + " " + mp.price + " " + mp.unit + " "
                            + getMarketCategoryLabel(mp.category) + " " + mp.notes).toLowerCase(Locale.ROOT);
                    if (!hay.contains(q)) continue;
                }
                filtered.add(mp);
            }
            if (filtered.isEmpty()) {
                TextView tvEmpty = makeText(
                        items.isEmpty() ? "لا توجد أصناف في البورصة حالياً." : "لا توجد نتائج مطابقة للبحث.",
                        13.5f, false, secondaryTextColor());
                tvEmpty.setGravity(Gravity.CENTER);
                tvEmpty.setPadding(dp(12), dp(24), dp(12), dp(24));
                listBox.addView(tvEmpty);
                return;
            }
            for (MarketPriceItem mp : filtered) {
                MaterialCardView card = createCard(10);
                card.setRadius(dp(18));
                if (!mp.active) {
                    card.setStrokeWidth(dp(1));
                    card.setStrokeColor(Color.parseColor("#EF4444"));
                }
                LinearLayout inner = paddedVerticalLayout(13, 11);

                LinearLayout topRow = new LinearLayout(activity);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);

                if (!mp.imageUrl.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                    MaterialCardView thumb = new MaterialCardView(activity);
                    LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(dp(48), dp(48));
                    thLp.setMarginEnd(dp(10));
                    thumb.setLayoutParams(thLp);
                    thumb.setRadius(dp(13));
                    thumb.setCardElevation(0f);
                    ImageView iv = new ImageView(activity);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    thumb.addView(iv);
                    Glide.with(activity).load(mp.imageUrl).centerCrop().into(iv);
                    thumb.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                            activity, mp.item, mp.formattedPrice(),
                            getMarketCategoryLabel(mp.category), mp.imageUrl, false, null, null));
                    topRow.addView(thumb);
                }

                LinearLayout infoCol = new LinearLayout(activity);
                infoCol.setOrientation(LinearLayout.VERTICAL);
                infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                infoCol.addView(makeText(mp.item, 15f, true, primaryTextColor()));

                HorizontalScrollView bSc = new HorizontalScrollView(activity);
                bSc.setHorizontalScrollBarEnabled(false);
                LinearLayout badges = new LinearLayout(activity);
                badges.setOrientation(LinearLayout.HORIZONTAL);
                badges.setPadding(0, dp(4), 0, 0);
                badges.addView(createBadge(getMarketCategoryLabel(mp.category),
                        night ? "#1E293B" : "#E0F2FE", night ? "#93C5FD" : "#0369A1"));
                badges.addView(createBadge(mp.active ? "ظاهر ✓" : "مخفي",
                        mp.active ? "#DCFCE7" : "#FEE2E2", mp.active ? "#166534" : "#991B1B"));
                badges.addView(createBadge("#" + mp.sortOrder,
                        night ? "#242B35" : "#F1F5F9", night ? "#CBD5E1" : "#475569"));
                bSc.addView(badges);
                infoCol.addView(bSc);
                topRow.addView(infoCol);

                // شارة السعر البارزة
                TextView tvPrice = makeText(mp.formattedPrice(), 13f, true, Color.WHITE);
                tvPrice.setPadding(dp(10), dp(6), dp(10), dp(6));
                GradientDrawable pBg = new GradientDrawable();
                pBg.setColor(Color.parseColor("#0F6E56"));
                pBg.setCornerRadius(dp(12));
                tvPrice.setBackground(pBg);
                topRow.addView(tvPrice);
                inner.addView(topRow);

                if (!mp.notes.isEmpty()) {
                    TextView tvNote = makeText("📝 " + mp.notes, 12f, false, accentGreenTextColor());
                    tvNote.setPadding(0, dp(6), 0, 0);
                    inner.addView(tvNote);
                }

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(9), 0, 0);
                MaterialButton bEdit = actionBtn("تعديل ✏️", "#D3E3FD", "#041E49");
                bEdit.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showAdminMarketFormDialog(mp);
                });
                row.addView(bEdit);

                MaterialButton bDel = actionBtn("حذف 🗑️", "#FEE2E2", "#991B1B");
                bDel.setOnClickListener(v -> deleteMarketPrice(mp.id, holder[0]));
                row.addView(bDel);

                inner.addView(row);
                card.addView(inner);
                listBox.addView(card);
            }
        };

        renderList.run();
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { renderList.run(); }
        });

        holder[0] = showModernBottomSheet(
                "📊 إدارة بورصة الأسعار (" + items.size() + ")",
                "اسحب للأسفل للتحديث الفوري أو ابحث لتعديل أي سعر في ثوانٍ",
                rootBox,
                "+ إضافة صنف جديد",
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showAdminMarketFormDialog(null);
                },
                (sheet, srl) -> {
                    srl.setRefreshing(false);
                    sheet.dismiss();
                    showAdminMarketPricesDialog();
                });
    }

    private void showAdminMarketFormDialog(MarketPriceItem existing) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        EditText etItem = makeInput("اسم الصنف *");
        EditText etPrice = makeInput("السعر * (مثال: 1500 أو 100 - 120)");
        EditText etUnit = makeInput("الوحدة (مثال: جنيه/شكارة)");
        EditText etNotes = makeInput("ملاحظات (اختياري)");
        EditText etImage = makeInput("رابط صورة https:// (اختياري)");
        EditText etOrder = makeInput("الترتيب (مثال: 10)");
        etOrder.setInputType(InputType.TYPE_CLASS_NUMBER);

        List<CategoryEntry> cats = currentConfig.marketCategories;
        String[] catKeys = new String[Math.max(1, cats.size())];
        String[] catLabels = new String[catKeys.length];
        if (cats.isEmpty()) {
            catKeys[0] = "general";
            catLabels[0] = "عام";
        } else {
            for (int i = 0; i < cats.size(); i++) {
                catKeys[i] = cats.get(i).key;
                catLabels[i] = cats.get(i).label;
            }
        }
        Spinner spCat = new Spinner(activity);
        spCat.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, catLabels));

        CheckBox cbActive = new CheckBox(activity);
        cbActive.setText("نشط وظاهر في البورصة");
        cbActive.setChecked(existing == null || existing.active);

        if (existing != null) {
            etItem.setText(existing.item);
            etPrice.setText(existing.price);
            etUnit.setText(existing.unit);
            etNotes.setText(existing.notes);
            etImage.setText(existing.imageUrl);
            etOrder.setText(String.valueOf(existing.sortOrder));
            spCat.setSelection(findCategoryIndex(catKeys, existing.category));
        } else {
            etOrder.setText("100");
        }

        form.addView(etItem);
        form.addView(etPrice);
        form.addView(etUnit);
        form.addView(spCat);
        form.addView(etNotes);
        final AlertDialog[] dlgRef = new AlertDialog[1];
        attachImageUploadPicker(form, etImage, dlgRef, existing != null ? existing.imageUrl : "");
        form.addView(etOrder);
        form.addView(cbActive);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? "إضافة صنف للبورصة" : "تعديل صنف البورصة")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", null)
                .create();
        dlgRef[0] = dlg;
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeDynamicUploads > 0) { toast("انتظر اكتمال رفع الصورة أولاً"); return; }
            String itemName = etItem.getText().toString().trim();
            if (itemName.isEmpty()) {
                etItem.setError("اسم الصنف مطلوب");
                return;
            }
            String img = etImage.getText().toString().trim();
            warnIfHttpUrl(img);

            JSONObject payload = new JSONObject();
            putSafe(payload, "action", "admin_save_market_price");
            if (existing != null && !existing.id.isEmpty()) putSafe(payload, "price_id", existing.id);
            putSafe(payload, "item", itemName);
            putSafe(payload, "price", etPrice.getText().toString().trim());
            putSafe(payload, "unit", etUnit.getText().toString().trim());
            putSafe(payload, "category", catKeys[Math.max(0, spCat.getSelectedItemPosition())]);
            putSafe(payload, "notes", etNotes.getText().toString().trim());
            putSafe(payload, "imageUrl", img);
            putSafe(payload, "sortOrder", parseIntSafe(etOrder.getText().toString(), 100));
            putSafe(payload, "active", cbActive.isChecked());

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(payload, true, new JsonCallback() {
                @Override
                public void onSuccess(@NonNull JSONObject json) {
                    dlg.dismiss();
                    toast("تم حفظ الصنف");
                    showAdminMarketPricesDialog();
                }

                @Override
                public void onError(@NonNull String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    private void deleteMarketPrice(String id, DialogInterface parent) {
        new AlertDialog.Builder(activity)
                .setTitle("حذف الصنف")
                .setMessage("هل تريد حذف هذا الصنف من بورصة الأسعار؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (d, w) -> {
                    JSONObject payload = new JSONObject();
                    putSafe(payload, "action", "admin_delete_market_price");
                    putSafe(payload, "price_id", id);
                    postAction(payload, true, new JsonCallback() {
                        @Override
                        public void onSuccess(@NonNull JSONObject json) {
                            if (parent != null) parent.dismiss();
                            toast("تم حذف الصنف");
                            showAdminMarketPricesDialog();
                        }

                        @Override
                        public void onError(@NonNull String message) {
                            toast(message);
                        }
                    });
                })
                .show();
    }

    private void chooseCustomSectionForAdmin() {
        List<CategoryEntry> list = currentConfig.customSections;
        List<CategoryEntry> extra = new ArrayList<>();
        Set<String> legacy = new LinkedHashSet<>(Arrays.asList(LEGACY_SECTION_KEYS));
        for (CategoryEntry c : list) {
            if (!legacy.contains(c.key)) extra.add(c);
        }
        if (extra.isEmpty()) {
            toast("أضف قسماً مخصصاً جديداً أولاً من (إدارة أقسام المجتمع)");
            return;
        }
        String[] labels = new String[extra.size()];
        for (int i = 0; i < extra.size(); i++) labels[i] = extra.get(i).label + " (" + extra.get(i).key + ")";
        new AlertDialog.Builder(activity)
                .setTitle("اختر القسم للإدارة")
                .setItems(labels, (d, which) -> showAdminSectionItemsDialog(extra.get(which).key, extra.get(which).label))
                .show();
    }

    private void showAdminSectionItemsDialog(String section, String sectionLabel) {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_list_items");
        putSafe(payload, "section", section);
        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                List<SectionItem> items = parseSectionItemsArray(json.optJSONArray("items"), section);
                renderAdminSectionItemsDialog(section, sectionLabel, items);
            }

            @Override
            public void onError(@NonNull String message) {
                toast(message);
            }
        });
    }

    private void renderAdminSectionItemsDialog(String section, String sectionLabel, @NonNull List<SectionItem> items) {
        LinearLayout rootBox = paddedVerticalLayout(14, 10);
        boolean night = isNightMode();
        final BottomSheetDialog[] holder = new BottomSheetDialog[1];
        boolean isReportsSection = "city_reports".equals(section);
        boolean isAdsSection = SECTION_ADS.equals(section);

        int activeCount = 0;
        int pinnedCount = 0;
        for (SectionItem it : items) {
            if (it.active) activeCount++;
            if (it.pinned) pinnedCount++;
        }

        // ترويسة تنفيذية للقسم
        LinearLayout hero = new LinearLayout(activity);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(16), dp(13), dp(16), dp(13));
        int[] heroColors = isAdsSection
                ? new int[]{Color.parseColor("#78350F"), Color.parseColor("#B45309")}
                : ("blood_requests".equals(section)
                ? new int[]{Color.parseColor("#7F1D1D"), Color.parseColor("#B91C1C")}
                : new int[]{Color.parseColor("#0F172A"), Color.parseColor("#0F6E56")});
        GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, heroColors);
        heroBg.setCornerRadius(dp(18));
        hero.setBackground(heroBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.setMargins(0, 0, 0, dp(10));
        hero.setLayoutParams(hLp);
        hero.addView(makeText("🗂️ إدارة قسم: " + sectionLabel, 14.5f, true, Color.WHITE));
        TextView tvKpi = makeText("الإجمالي: " + items.size()
                + "  •  مفعّل ✓: " + activeCount
                + (pinnedCount > 0 ? ("  •  مثبّت 📌: " + pinnedCount) : ""),
                12f, false, Color.parseColor("#E2E8F0"));
        tvKpi.setPadding(0, dp(3), 0, 0);
        hero.addView(tvKpi);
        rootBox.addView(hero);

        // بحث فوري داخل عناصر القسم
        EditText etSearch = makeInput("🔍 ابحث بالعنوان أو المكان أو التفاصيل...");
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.setMargins(0, 0, 0, dp(10));
        etSearch.setLayoutParams(sLp);
        rootBox.addView(etSearch);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        rootBox.addView(listBox);

        Runnable renderList = () -> {
            listBox.removeAllViews();
            String q = etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
            List<SectionItem> filtered = new ArrayList<>();
            for (SectionItem item : items) {
                if (!q.isEmpty()) {
                    String hay = (item.bestHeading() + " " + item.bestContent() + " "
                            + item.bestLocation() + " " + item.type + " " + item.status).toLowerCase(Locale.ROOT);
                    if (!hay.contains(q)) continue;
                }
                filtered.add(item);
            }
            if (filtered.isEmpty()) {
                TextView tvEmpty = makeText(
                        items.isEmpty()
                                ? "لا توجد عناصر مسجلة في «" + sectionLabel + "»."
                                : "لا توجد نتائج مطابقة للبحث.",
                        13.5f, false, secondaryTextColor());
                tvEmpty.setGravity(Gravity.CENTER);
                tvEmpty.setPadding(dp(12), dp(24), dp(12), dp(24));
                listBox.addView(tvEmpty);
                return;
            }
            for (SectionItem item : filtered) {
                MaterialCardView card = createCard(10);
                card.setRadius(dp(18));
                if (item.pinned) {
                    card.setStrokeWidth(dp(2));
                    card.setStrokeColor(Color.parseColor("#F59E0B"));
                } else if (!item.active) {
                    card.setStrokeWidth(dp(1));
                    card.setStrokeColor(Color.parseColor("#EF4444"));
                }
                LinearLayout inner = paddedVerticalLayout(13, 11);

                LinearLayout headRow = new LinearLayout(activity);
                headRow.setOrientation(LinearLayout.HORIZONTAL);
                headRow.setGravity(Gravity.CENTER_VERTICAL);

                if (!item.imageUrl.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                    MaterialCardView thumb = new MaterialCardView(activity);
                    LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(dp(56), dp(56));
                    thLp.setMarginEnd(dp(11));
                    thumb.setLayoutParams(thLp);
                    thumb.setRadius(dp(14));
                    thumb.setCardElevation(0f);
                    ImageView iv = new ImageView(activity);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    thumb.addView(iv);
                    Glide.with(activity).load(item.imageUrl).centerCrop().into(iv);
                    thumb.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                            activity, item.bestHeading(),
                            item.bestLocation().isEmpty() ? sectionLabel : item.bestLocation(),
                            item.pinned ? "مثبّت ★" : (item.active ? "مفعّل ✓" : "مخفي"),
                            item.imageUrl, false, null, null));
                    headRow.addView(thumb);
                }

                LinearLayout headCol = new LinearLayout(activity);
                headCol.setOrientation(LinearLayout.VERTICAL);
                headCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                HorizontalScrollView bSc = new HorizontalScrollView(activity);
                bSc.setHorizontalScrollBarEnabled(false);
                LinearLayout badges = new LinearLayout(activity);
                badges.setOrientation(LinearLayout.HORIZONTAL);
                if (isReportsSection) {
                    boolean pubVis = isPubliclyVisibleReport(item);
                    badges.addView(createBadge(reportStatusLabelAr(item.status),
                            pubVis ? reportPillBgHex(item.status) : (night ? "#3B1D1E" : "#FEE2E2"),
                            pubVis ? reportPillTextHex(item.status) : (night ? "#FCA5A5" : "#991B1B")));
                    if (!item.type.isEmpty()) {
                        badges.addView(createBadge(item.type, night ? "#242B35" : "#F1F5F9", night ? "#E6EAF0" : "#334155"));
                    }
                    if (item.hasLocation()) {
                        badges.addView(createBadge("GPS ✓", night ? "#1E3A5F" : "#DBEAFE", night ? "#93C5FD" : "#1E40AF"));
                    }
                } else {
                    badges.addView(createBadge(item.active ? "مفعّل ✓" : "مخفي",
                            item.active ? "#DCFCE7" : "#FEE2E2", item.active ? "#166534" : "#991B1B"));
                    if (!safeStr(item.status).isEmpty()) {
                        badges.addView(createBadge(item.status, night ? "#1E293B" : "#E0F2FE", night ? "#93C5FD" : "#0369A1"));
                    }
                }
                if (item.pinned) {
                    badges.addView(createBadge("مثبّت 📌", "#FEF3C7", "#92400E"));
                }
                bSc.addView(badges);
                headCol.addView(bSc);

                TextView tvHead = makeText(item.bestHeading(), 14.8f, true, primaryTextColor());
                tvHead.setPadding(0, dp(4), 0, 0);
                headCol.addView(tvHead);

                headRow.addView(headCol);
                inner.addView(headRow);

                if (!item.expiresAt.isEmpty()) {
                    TextView tvExp = makeText("⏳ ينتهي: " + item.expiresAt, 11.5f, false, secondaryTextColor());
                    tvExp.setPadding(0, dp(5), 0, 0);
                    inner.addView(tvExp);
                }
                if (!item.bestLocation().isEmpty()) {
                    TextView tvLoc = makeText("📍 " + item.bestLocation(), 12f, false, secondaryTextColor());
                    tvLoc.setPadding(0, dp(3), 0, 0);
                    inner.addView(tvLoc);
                }
                String content = item.bestContent();
                if (!content.isEmpty()) {
                    TextView tvBody = makeText(content, 12.5f, false, primaryTextColor());
                    tvBody.setPadding(0, dp(4), 0, 0);
                    inner.addView(tvBody);
                }
                if (!item.adminNote.isEmpty()) {
                    TextView tvNote = makeText("💬 ملاحظة إدارية: " + item.adminNote, 12f, false, accentGreenTextColor());
                    tvNote.setPadding(0, dp(3), 0, 0);
                    inner.addView(tvNote);
                }

                HorizontalScrollView hs = new HorizontalScrollView(activity);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(9), 0, 0);

                if (isReportsSection) {
                    String st = safeStr(item.status).toLowerCase(Locale.ROOT);
                    if (!"approved".equals(st) || !item.active) {
                        MaterialButton bApprove = actionBtn("موافقة ونشر ✓", "#DCFCE7", "#166534");
                        bApprove.setOnClickListener(v -> quickUpdateReportStatus(item, "approved", true, holder[0]));
                        row.addView(bApprove);
                    }
                    if (!"in_progress".equals(st) && !"resolved".equals(st)) {
                        MaterialButton bProg = actionBtn("قيد المتابعة", "#DBEAFE", "#1E40AF");
                        bProg.setOnClickListener(v -> quickUpdateReportStatus(item, "in_progress", true, holder[0]));
                        row.addView(bProg);
                    }
                    if (!"resolved".equals(st)) {
                        MaterialButton bRes = actionBtn("تم الحل ✓", "#E1F5EE", "#0F6E56");
                        bRes.setOnClickListener(v -> quickUpdateReportStatus(item, "resolved", true, holder[0]));
                        row.addView(bRes);
                    }
                    if (item.active) {
                        MaterialButton bHide = actionBtn("إخفاء", "#FEF3C7", "#92400E");
                        bHide.setOnClickListener(v -> quickUpdateReportStatus(item, "closed", false, holder[0]));
                        row.addView(bHide);
                    }
                }

                if (isAdsSection && (!"approved".equalsIgnoreCase(item.status) || !item.active)) {
                    MaterialButton bPub = actionBtn("اعتماد ونشر ✓", "#DCFCE7", "#166534");
                    bPub.setOnClickListener(v -> quickApproveSponsoredAd(item, holder[0]));
                    row.addView(bPub);
                }
                MaterialButton bEdit = actionBtn("تعديل ✏️", "#D3E3FD", "#041E49");
                bEdit.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showAdminSectionItemForm(section, sectionLabel, item);
                });
                row.addView(bEdit);

                MaterialButton bDel = actionBtn("حذف 🗑️", "#FEE2E2", "#991B1B");
                bDel.setOnClickListener(v -> deleteSectionItem(section, sectionLabel, item.id, holder[0]));
                row.addView(bDel);
                hs.addView(row);
                inner.addView(hs);
                card.addView(inner);
                listBox.addView(card);
            }
        };

        renderList.run();
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { renderList.run(); }
        });

        holder[0] = showModernBottomSheet(
                "إدارة: " + sectionLabel + " (" + items.size() + ")",
                "اسحب للأسفل للتحديث الفوري أو ابحث وتابع العناصر مباشرة",
                rootBox,
                "+ إضافة عنصر",
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showAdminSectionItemForm(section, sectionLabel, null);
                },
                (sheet, srl) -> {
                    srl.setRefreshing(false);
                    sheet.dismiss();
                    showAdminSectionItemsDialog(section, sectionLabel);
                });
    }

    private void quickApproveSponsoredAd(SectionItem item, DialogInterface parent) {
        JSONObject pl = new JSONObject();
        putSafe(pl, "action", "admin_save_item"); putSafe(pl, "section", SECTION_ADS);
        if (!item.id.isEmpty()) putSafe(pl, "item_id", item.id);
        putSafe(pl, "title", item.title); putSafe(pl, "body", item.bestContent()); putSafe(pl, "details", item.bestContent());
        putSafe(pl, "location", item.bestLocation()); putSafe(pl, "phone", item.phone);
        if (!item.whatsapp.isEmpty()) putSafe(pl, "whatsapp", item.whatsapp);
        if (!item.price.isEmpty()) putSafe(pl, "price", item.price);
        if (!item.imageUrl.isEmpty()) putSafe(pl, "imageUrl", item.imageUrl);
        putSafe(pl, "sortOrder", item.sortOrder); putSafe(pl, "status", "approved");
        putSafe(pl, "active", true); putSafe(pl, "pinned", true);
        postAction(pl, true, new JsonCallback() {
            @Override public void onSuccess(@NonNull JSONObject j) {
                if (parent != null) parent.dismiss();
                toast("تم اعتماد ونشر الإعلان في الواجهة ✓");
                loadSponsoredAds();
                showAdminSectionItemsDialog(SECTION_ADS, "المساحة الإعلانية");
            }
            @Override public void onError(@NonNull String m) { toast(m); }
        });
    }

    private void quickUpdateReportStatus(SectionItem item, String newStatus, boolean newActive, DialogInterface parent) {
        JSONObject payload = new JSONObject();
        putSafe(payload, "action", "admin_save_item");
        putSafe(payload, "section", "city_reports");
        if (!item.id.isEmpty()) putSafe(payload, "item_id", item.id);
        putSafe(payload, "title", item.title);
        if (!item.type.isEmpty()) putSafe(payload, "type", item.type);
        String content = item.bestContent();
        putSafe(payload, "details", content);
        putSafe(payload, "body", content);
        putSafe(payload, "location", item.bestLocation());
        putSafe(payload, "phone", item.phone);
        if (!item.whatsapp.isEmpty()) putSafe(payload, "whatsapp", item.whatsapp);
        if (!item.imageUrl.isEmpty()) putSafe(payload, "imageUrl", item.imageUrl);
        if (item.hasLocation()) {
            putSafe(payload, "lat", item.lat);
            putSafe(payload, "lng", item.lng);
        }
        String exp = normalizeExpiresAt(item.expiresAt);
        putSafe(payload, "expiresAt", exp.isEmpty() ? JSONObject.NULL : exp);
        putSafe(payload, "sortOrder", item.sortOrder);
        putSafe(payload, "status", newStatus);
        putSafe(payload, "adminNote", item.adminNote);
        putSafe(payload, "active", newActive);
        putSafe(payload, "pinned", item.pinned);

        postAction(payload, true, new JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                if (parent != null) parent.dismiss();
                toast("تم تحديث حالة البلاغ إلى: " + reportStatusLabelAr(newStatus));
                loadCityReports(false);
                showAdminSectionItemsDialog("city_reports", "بلاغات المواطنين");
            }

            @Override
            public void onError(@NonNull String message) {
                toast(message);
            }
        });
    }

    private void showAdminSectionItemForm(String section, String sectionLabel, SectionItem existing) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = paddedVerticalLayout(20, 12);
        scroll.addView(form);

        boolean isAlert = "city_alerts".equals(section);
        boolean isBlood = "blood_requests".equals(section);
        boolean isReport = "city_reports".equals(section);

        String[] reportTypes = isReport ? getReportTypes(existing != null ? existing.type : null) : new String[0];
        Spinner spReportType = isReport ? new Spinner(activity) : null;
        if (spReportType != null) {
            spReportType.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, reportTypes));
        }

        EditText etTitle = makeInput(isAlert ? "رسالة التنبيه العاجل *" : (isReport ? "عنوان مختصر للبلاغ (أو يُستخدم النوع)" : "العنوان"));
        EditText etBlood = isBlood ? makeInput("فصيلة الدم * (مثل O+)") : null;
        EditText etBody = makeInput("التفاصيل / المحتوى");
        etBody.setMinLines(2);
        EditText etLoc = makeInput("المكان / المستشفى / العنوان");
        EditText etPhone = makeInput("رقم الهاتف");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etExpires = makeInput("تاريخ الانتهاء (مثال: 2026-12-31 أو فارغ)");
        EditText etOrder = makeInput("الترتيب (100 افتراضي)");
        etOrder.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText etImage = (!isAlert && !isBlood) ? makeInput("رابط صورة https:// (اختياري)") : null;
        EditText etNote = makeInput("ملاحظة إدارية");

        String[] statuses = isReport
                ? new String[]{"approved", "in_progress", "resolved", "pending", "open", "rejected", "closed"}
                : new String[]{"approved", "pending", "rejected", "suspended"};
        String[] statusDisplay = new String[statuses.length];
        for (int i = 0; i < statuses.length; i++) {
            statusDisplay[i] = isReport ? reportStatusLabelAr(statuses[i]) : statuses[i];
        }
        Spinner spStatus = new Spinner(activity);
        spStatus.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, statusDisplay));

        EditText etLat = isReport ? makeInput("خط العرض lat (اختياري للدبوس على الخريطة)") : null;
        EditText etLng = isReport ? makeInput("خط الطول lng (اختياري للدبوس على الخريطة)") : null;
        if (etLat != null) {
            etLat.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
            etLng.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        }

        CheckBox cbActive = new CheckBox(activity);
        cbActive.setText("مفعّل");
        cbActive.setChecked(existing == null || existing.active);
        CheckBox cbPinned = new CheckBox(activity);
        cbPinned.setText("مثبّت / عاجل في الأعلى");
        cbPinned.setChecked(existing != null && existing.pinned);

        if (existing != null) {
            if (spReportType != null && !existing.type.isEmpty()) {
                spReportType.setSelection(findCategoryIndex(reportTypes, existing.type));
            }
            etTitle.setText(isAlert ? (!existing.message.isEmpty() ? existing.message : existing.title) : existing.title);
            if (etBlood != null) etBlood.setText(existing.bloodType);
            etBody.setText(existing.bestContent());
            etLoc.setText(existing.bestLocation());
            etPhone.setText(existing.phone);
            etExpires.setText(existing.expiresAt);
            etOrder.setText(String.valueOf(existing.sortOrder));
            if (etImage != null) etImage.setText(existing.imageUrl);
            etNote.setText(existing.adminNote);
            spStatus.setSelection(findCategoryIndex(statuses, existing.status));
            if (etLat != null && existing.hasLocation()) {
                etLat.setText(String.format(Locale.US, "%.6f", existing.lat));
                etLng.setText(String.format(Locale.US, "%.6f", existing.lng));
            }
        } else {
            etOrder.setText("100");
        }

        if (spReportType != null) {
            TextView tvRepTypeLbl = makeText("نوع البلاغ / القسم *", 12f, true, accentGreenTextColor());
            tvRepTypeLbl.setPadding(0, 0, 0, dp(2));
            form.addView(tvRepTypeLbl);
            form.addView(spReportType);
        }
        if (etBlood != null) form.addView(etBlood);
        form.addView(etTitle);
        form.addView(etBody);
        form.addView(etLoc);
        if (etLat != null) {
            form.addView(etLat);
            form.addView(etLng);
            MaterialButton btnUseMyLoc = actionBtn("استخدام موقعي الحالي للإحداثيات",
                    isNightMode() ? "#1E3A5F" : "#DBEAFE",
                    isNightMode() ? "#93C5FD" : "#1E40AF");
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
            lLp.setMargins(0, 0, 0, dp(8));
            btnUseMyLoc.setLayoutParams(lLp);
            btnUseMyLoc.setOnClickListener(v -> callbacks.onRequestLocationCapture(loc -> {
                etLat.setText(String.format(Locale.US, "%.6f", loc.getLatitude()));
                etLng.setText(String.format(Locale.US, "%.6f", loc.getLongitude()));
            }));
            form.addView(btnUseMyLoc);
        }
        form.addView(etPhone);
        final AlertDialog[] dlgRef = new AlertDialog[1];
        if (etImage != null) attachImageUploadPicker(form, etImage, dlgRef, existing != null ? existing.imageUrl : "");
        form.addView(etExpires);
        form.addView(etOrder);
        form.addView(spStatus);
        form.addView(etNote);
        form.addView(cbActive);
        form.addView(cbPinned);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle((existing == null ? "إضافة في: " : "تعديل في: ") + sectionLabel)
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", null)
                .create();
        dlgRef[0] = dlg;
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeDynamicUploads > 0) { toast("انتظر اكتمال رفع الصورة أولاً"); return; }
            String selectedRepType = (spReportType != null && reportTypes.length > 0)
                    ? reportTypes[Math.max(0, Math.min(spReportType.getSelectedItemPosition(), reportTypes.length - 1))]
                    : "";
            String title = etTitle.getText().toString().trim();
            String body = etBody.getText().toString().trim();
            String blood = etBlood == null ? "" : etBlood.getText().toString().trim();
            if (isReport && title.isEmpty() && !selectedRepType.isEmpty()) {
                title = selectedRepType;
            }
            if (title.isEmpty() && body.isEmpty() && blood.isEmpty()) {
                toast("أدخل العنوان أو المحتوى أولاً");
                return;
            }
            String img = etImage == null ? "" : etImage.getText().toString().trim();
            warnIfHttpUrl(img);
            String exp = normalizeExpiresAt(etExpires.getText().toString().trim());

            JSONObject payload = new JSONObject();
            putSafe(payload, "action", "admin_save_item");
            putSafe(payload, "section", section);
            if (existing != null && !existing.id.isEmpty()) putSafe(payload, "item_id", existing.id);
            if (isAlert) {
                putSafe(payload, "message", title);
                putSafe(payload, "title", title);
            } else {
                putSafe(payload, "title", title);
            }
            if (etBlood != null) putSafe(payload, "bloodType", blood);
            putSafe(payload, isReport ? "details" : "body", body);
            if (isReport) putSafe(payload, "body", body);
            putSafe(payload, "location", etLoc.getText().toString().trim());
            putSafe(payload, "phone", etPhone.getText().toString().trim());
            if (isReport && !selectedRepType.isEmpty()) {
                putSafe(payload, "type", selectedRepType);
            } else if (existing != null && !existing.type.isEmpty()) {
                putSafe(payload, "type", existing.type);
            }
            if (existing != null) {
                if (!existing.whatsapp.isEmpty()) putSafe(payload, "whatsapp", existing.whatsapp);
                if (!existing.price.isEmpty()) putSafe(payload, "price", existing.price);
            }
            if (etLat != null && etLng != null) {
                String rawLat = etLat.getText().toString().trim();
                String rawLng = etLng.getText().toString().trim();
                if (rawLat.isEmpty() && rawLng.isEmpty()) {
                    if (existing != null && existing.hasLocation()) {
                        putSafe(payload, "lat", JSONObject.NULL);
                        putSafe(payload, "lng", JSONObject.NULL);
                    }
                } else {
                    Double pLat = parseDoubleSafe(rawLat);
                    Double pLng = parseDoubleSafe(rawLng);
                    if (pLat != null && pLng != null && Math.abs(pLat) <= 90.0 && Math.abs(pLng) <= 180.0
                            && !(Math.abs(pLat) < 0.0001 && Math.abs(pLng) < 0.0001)) {
                        putSafe(payload, "lat", pLat);
                        putSafe(payload, "lng", pLng);
                    }
                }
            }
            if (etImage != null) putSafe(payload, "imageUrl", img);
            putSafe(payload, "expiresAt", exp.isEmpty() ? JSONObject.NULL : exp);
            putSafe(payload, "sortOrder", parseIntSafe(etOrder.getText().toString(), 100));
            putSafe(payload, "status", statuses[Math.max(0, spStatus.getSelectedItemPosition())]);
            putSafe(payload, "adminNote", etNote.getText().toString().trim());
            putSafe(payload, "active", cbActive.isChecked());
            putSafe(payload, "pinned", cbPinned.isChecked());

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            postAction(payload, true, new JsonCallback() {
                @Override
                public void onSuccess(@NonNull JSONObject json) {
                    dlg.dismiss();
                    toast("تم الحفظ بنجاح");
                    if (isAlert) loadCityAlerts(false);
                    if (isReport) loadCityReports(false);
                    if (SECTION_ADS.equals(section)) loadSponsoredAds();
                    showAdminSectionItemsDialog(section, sectionLabel);
                }

                @Override
                public void onError(@NonNull String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    private void deleteSectionItem(String section, String sectionLabel, String id, DialogInterface parent) {
        new AlertDialog.Builder(activity)
                .setTitle("حذف العنصر")
                .setMessage("هل تريد حذف هذا العنصر نهائياً؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (d, w) -> {
                    JSONObject payload = new JSONObject();
                    putSafe(payload, "action", "admin_delete_item");
                    putSafe(payload, "section", section);
                    putSafe(payload, "item_id", id);
                    postAction(payload, true, new JsonCallback() {
                        @Override
                        public void onSuccess(@NonNull JSONObject json) {
                            if (parent != null) parent.dismiss();
                            toast("تم الحذف");
                            if ("city_alerts".equals(section)) loadCityAlerts(false);
                            if ("city_reports".equals(section)) loadCityReports(false);
                            if (SECTION_ADS.equals(section)) loadSponsoredAds();
                            showAdminSectionItemsDialog(section, sectionLabel);
                        }

                        @Override
                        public void onError(@NonNull String message) {
                            toast(message);
                        }
                    });
                })
                .show();
    }

    // ==================== الشبكة + تجديد التوكن التلقائي عند 401 ====================

    public void postAction(@NonNull JSONObject payload, boolean requireToken, @NonNull JsonCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user != null) {
            user.getIdToken(false)
                    .addOnSuccessListener(res -> executePost(payload, res.getToken(), requireToken, true, callback))
                    .addOnFailureListener(e -> {
                        if (!requireToken) {
                            executePost(payload, null, false, false, callback);
                        } else {
                            user.getIdToken(true)
                                    .addOnSuccessListener(fresh -> executePost(payload, fresh.getToken(), true, false, callback))
                                    .addOnFailureListener(err -> {
                                        if (isAlive()) callback.onError("تعذر التحقق من الجلسة — أعد المحاولة.");
                                    });
                        }
                    });
            return;
        }
        if (!requireToken) {
            executePost(payload, null, false, false, callback);
            return;
        }
        auth.signInAnonymously()
                .addOnSuccessListener(res -> {
                    FirebaseUser anon = res.getUser();
                    if (anon != null) {
                        anon.getIdToken(false)
                                .addOnSuccessListener(tok -> executePost(payload, tok.getToken(), true, true, callback))
                                .addOnFailureListener(err -> { if (isAlive()) callback.onError("تعذر تجهيز جلسة المصادقة"); });
                    } else {
                        if (isAlive()) callback.onError("تعذر تسجيل الجلسة");
                    }
                })
                .addOnFailureListener(e -> { if (isAlive()) callback.onError("تعذر المصادقة — تأكد من الإنترنت وتفعيل Anonymous Auth"); });
    }

    private void executePost(JSONObject payload, String token, boolean requireToken,
                             boolean allowRefreshOn401, JsonCallback callback) {
        Request.Builder rb = new Request.Builder()
                .url(backendUrl)
                .post(RequestBody.create(payload.toString(), JSON_MEDIA));
        if (token != null && !token.isEmpty()) {
            rb.addHeader("Authorization", "Bearer " + token);
        }
        httpClient.newCall(rb.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                activity.runOnUiThread(() -> {
                    if (isAlive()) callback.onError("تعذر الاتصال بالخادم — تحقق من الإنترنت.");
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                final int code = response.code();
                final boolean ok = response.isSuccessful();
                final String body;
                try (ResponseBody respBody = response.body()) {
                    body = respBody != null ? respBody.string() : "{}";
                }
                if (code == 401 && allowRefreshOn401 && auth.getCurrentUser() != null) {
                    auth.getCurrentUser().getIdToken(true)
                            .addOnSuccessListener(fresh -> executePost(payload, fresh.getToken(), requireToken, false, callback))
                            .addOnFailureListener(err -> activity.runOnUiThread(() -> {
                                if (isAlive()) callback.onError("انتهت صلاحية الجلسة، أعد المحاولة.");
                            }));
                    return;
                }
                activity.runOnUiThread(() -> {
                    if (!isAlive()) return;
                    try {
                        JSONObject json = new JSONObject(body);
                        captureAdminFlag(json);
                        if (!ok || (json.has("ok") && !json.optBoolean("ok", true))) {
                            String err = optCleanString(json, "reply_ar");
                            if (err.isEmpty()) err = optCleanString(json, "error");
                            if (err.isEmpty()) err = "خطأ من الخادم (" + code + ")";
                            callback.onError(err);
                            return;
                        }
                        callback.onSuccess(json);
                    } catch (JSONException e) {
                        callback.onError("تعذر قراءة رد الخادم.");
                    }
                });
            }
        });
    }

    private void captureAdminFlag(JSONObject json) {
        if (json == null) return;
        JSONObject profile = json.optJSONObject("profile");
        Boolean flag = null;
        if (json.has("isAdmin") || json.has("is_admin")) {
            flag = json.optBoolean("isAdmin", json.optBoolean("is_admin", false));
        } else if (profile != null && (profile.has("isAdmin") || profile.has("is_admin"))) {
            flag = profile.optBoolean("isAdmin", profile.optBoolean("is_admin", false));
        }
        if (flag != null) {
            if (flag != isAdminFromServer) {
                isAdminFromServer = flag;
                callbacks.onAdminFlagChanged(flag);
            }
            boolean isSuper = json.optBoolean("isSuperAdmin",
                    profile != null && profile.optBoolean("isSuperAdmin", false));
            String role = firstNonEmpty(optCleanString(json, "role"),
                    profile != null ? optCleanString(profile, "role") : "");
            JSONObject perms = json.optJSONObject("permissions");
            if (perms == null && profile != null) perms = profile.optJSONObject("permissions");
            if (perms != null || !role.isEmpty() || json.has("isSuperAdmin")) {
                callbacks.onAdminSessionUpdated(flag, isSuper, role, perms != null ? perms : new JSONObject());
            }
        }
    }

    private boolean hasPermission(@NonNull String perm) {
        return callbacks.isLocalAdmin() || callbacks.hasAdminPermission(perm);
    }

    private String requiredPermForSection(String section) {
        if ("city_reports".equals(section) || SECTION_REPORT_TYPES.equals(section)) return "reports";
        if ("city_alerts".equals(section)) return "alerts";
        if ("blood_requests".equals(section)) return "blood";
        return "sections";
    }

    // ==================== تحليل JSON والافتراضيات ====================

    private AppConfig buildDefaultConfig() {
        AppConfig c = new AppConfig();
        String[][] svc = {
                {"all", "الكل"}, {"pharmacies", "صيدليات ونوبتجية"}, {"clinics", "أطباء وعيادات ومستشفيات"},
                {"labs", "معامل تحاليل وأشعة"}, {"vet", "بيطري وثروة حيوانية"}, {"transport", "مواصلات ومواقف ونقل"},
                {"market", "السوق والأعلاف والحبوب"}, {"grocery", "سوبرماركت ومخابز وخضار"}, {"food", "مطاعم ومشويات وحلويات"},
                {"crafts", "صنايعية وصيانة منزلية"}, {"cars", "سيارات وميكانيكا وقطع غيار"}, {"utilities", "غاز ومياه وكهرباء وإنترنت"},
                {"emergency", "طوارئ وشرطة وإسعاف"}, {"gov", "جهات حكومية وبريد وتموين"}, {"education", "مدارس وحضانات ومكتبات"},
                {"banks_atm", "بنوك وATM ومدفوعات"}, {"real_estate", "عقارات وإيجارات ومواد بناء"}, {"jobs_used", "وظائف وسوق المستعمل"},
                {"mosques_charity", "مساجد وخير ومناسبات"}, {"news_lost", "أخبار ومفقودات ووفيات"}
        };
        for (int i = 0; i < svc.length; i++) {
            c.serviceCategories.add(new CategoryEntry(svc[i][0], svc[i][1], "", true, i * 10, new ArrayList<>(), "", true, false, false, false));
        }
        String[][] mkt = {
                {"feeds", "أعلاف"}, {"grain", "حبوب وغلال"}, {"grocery", "بقالة وتموين"},
                {"poultry", "دواجن وبيض"}, {"meat", "لحوم"}, {"veggies", "خضار وفاكهة"},
                {"fuel", "وقود وغاز"}, {"construction", "مواد بناء"}, {"general", "عام"}
        };
        for (int i = 0; i < mkt.length; i++) {
            c.marketCategories.add(new CategoryEntry(mkt[i][0], mkt[i][1], "", true, i * 10, new ArrayList<>(), "", true, false, false, false));
        }
        c.customSections.add(new CategoryEntry("city_alerts", "تنبيهات المدينة", "", true, 10, new ArrayList<>(), "التنبيهات العاجلة لشبرامنت", true, false, false, false));
        c.customSections.add(new CategoryEntry("blood_requests", "نداءات التبرع بالدم", "", true, 20, new ArrayList<>(), "طلبات الدم العاجلة", true, false, false, false));
        c.customSections.add(new CategoryEntry("city_reports", "بلاغات المواطنين", "", true, 30, new ArrayList<>(), "شكاوى وبلاغات الأهالي", true, true, true, false));
        return c;
    }

    private AppConfig parseConfigObject(JSONObject o) {
        AppConfig def = buildDefaultConfig();
        AppConfig c = new AppConfig();
        c.appName = firstNonEmpty(optCleanString(o, "appName"), def.appName);
        c.cityName = firstNonEmpty(optCleanString(o, "cityName"), def.cityName);
        c.version = o.optInt("version", 1);
        c.aiModel = optCleanString(o, "aiModel");
        c.assistantSystemHint = optCleanString(o, "assistantSystemHint");
        c.announcement = optCleanString(o, "announcement");
        c.strictCategories = o.optBoolean("strictCategories", false);
        c.servicesQueryLimit = o.optInt("servicesQueryLimit", 300);
        c.cacheTtlMs = o.optInt("cacheTtlMs", 60000);
        c.updatedAt = optCleanString(o, "updatedAt");

        JSONArray sc = o.optJSONArray("serviceCategories");
        if (sc != null && sc.length() > 0) parseCategoryArray(sc, c.serviceCategories);
        else c.serviceCategories.addAll(def.serviceCategories);

        JSONArray mc = o.optJSONArray("marketCategories");
        if (mc != null && mc.length() > 0) parseCategoryArray(mc, c.marketCategories);
        else c.marketCategories.addAll(def.marketCategories);

        JSONArray cs = o.optJSONArray("customSections");
        if (cs != null) parseCategoryArray(cs, c.customSections);
        else c.customSections.addAll(def.customSections);

        JSONArray em = o.optJSONArray("emergencyNumbers");
        if (em != null) {
            for (int i = 0; i < em.length(); i++) {
                JSONObject eo = em.optJSONObject(i);
                if (eo == null) continue;
                String lbl = optCleanString(eo, "label");
                String num = optCleanString(eo, "number");
                if (!lbl.isEmpty() && !num.isEmpty()) c.emergencyNumbers.add(new EmergencyEntry(lbl, num));
            }
        }
        parseStringArray(o.optJSONArray("extraStopWords"), c.extraStopWords);
        parseStringArray(o.optJSONArray("extraPriceKeywords"), c.extraPriceKeywords);
        return c;
    }

    private void parseCategoryArray(JSONArray arr, List<CategoryEntry> out) {
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String key = optCleanString(o, "key");
            String label = optCleanString(o, "label");
            if (key.isEmpty() || label.isEmpty()) continue;
            List<String> kws = new ArrayList<>();
            parseStringArray(o.optJSONArray("keywords"), kws);
            out.add(new CategoryEntry(
                    key, label, optCleanString(o, "icon"),
                    o.optBoolean("active", true), o.optInt("sortOrder", i * 10), kws,
                    optCleanString(o, "description"), o.optBoolean("publicRead", true),
                    o.optBoolean("allowUserSubmit", false), o.optBoolean("allowAnonSubmit", false),
                    o.optBoolean("autoApprove", false)
            ));
        }
        Collections.sort(out, (a, b) -> Integer.compare(a.sortOrder, b.sortOrder));
    }

    private List<MarketPriceItem> parseMarketPricesArray(JSONArray arr) {
        List<MarketPriceItem> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String item = firstNonEmpty(optCleanString(o, "item"), optCleanString(o, "name"));
            if (item.isEmpty()) continue;
            String price = optCleanString(o, "price");
            Double pVal = null;
            if (!o.isNull("priceValue")) {
                double d = o.optDouble("priceValue", Double.NaN);
                if (isFiniteCompat(d)) pVal = d;
            } else if (!o.isNull("price_egp")) {
                double d = o.optDouble("price_egp", Double.NaN);
                if (isFiniteCompat(d)) pVal = d;
            }
            if (price.isEmpty() && pVal != null) {
                price = formatCleanNumber(pVal);
            }
            out.add(new MarketPriceItem(
                    optCleanString(o, "id"), item, price, pVal,
                    optCleanString(o, "unit"), optCleanString(o, "category"),
                    optCleanString(o, "notes"), optCleanString(o, "imageUrl"),
                    o.optInt("sortOrder", 100), o.optBoolean("active", true),
                    optCleanString(o, "updatedAt")
            ));
        }
        return out;
    }

    private List<SectionItem> parseSectionItemsArray(JSONArray arr, String fallbackSection) {
        List<SectionItem> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            out.add(new SectionItem(
                    optCleanString(o, "id"),
                    firstNonEmpty(optCleanString(o, "section"), fallbackSection),
                    optCleanString(o, "title"), optCleanString(o, "message"),
                    optCleanString(o, "body"), optCleanString(o, "details"),
                    optCleanString(o, "category"), optCleanString(o, "type"),
                    optCleanString(o, "bloodType"), optCleanString(o, "location"),
                    optCleanString(o, "address"), optCleanString(o, "phone"),
                    optCleanString(o, "whatsapp"), optCleanString(o, "price"),
                    optCleanString(o, "unit"), optCleanString(o, "imageUrl"),
                    optCleanString(o, "linkUrl"), optCleanString(o, "status"),
                    o.optBoolean("active", true), o.optBoolean("pinned", false),
                    o.optInt("sortOrder", 100), optCleanString(o, "expiresAt"),
                    optCleanString(o, "adminNote"), optCleanString(o, "createdAt"),
                    optCleanString(o, "updatedAt"),
                    parseCoordSafe(o, "lat"),
                    parseCoordSafe(o, "lng")
            ));
        }
        return out;
    }

    private boolean isPubliclyVisibleItem(SectionItem item, boolean requireApprovedStatus) {
        if (!item.active) return false;
        if (isExpiredIso(item.expiresAt)) return false;
        if (requireApprovedStatus && !"approved".equalsIgnoreCase(item.status)) return false;
        return true;
    }

    private boolean isExpiredIso(String iso) {
        String s = safeStr(iso);
        if (s.isEmpty()) return false;
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd"};
        for (String p : patterns) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(p, Locale.US);
                sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = sdf.parse(s);
                if (d != null) {
                    long expiryMs = "yyyy-MM-dd".equals(p) ? d.getTime() + 86399999L : d.getTime();
                    return expiryMs < System.currentTimeMillis();
                }
            } catch (ParseException ignored) {
            }
        }
        return false;
    }

    private String normalizeExpiresAt(String raw) {
        if (raw.isEmpty()) return "";
        if (DATE_ONLY_PATTERN.matcher(raw).matches()) {
            return raw + "T23:59:59Z";
        }
        return raw;
    }

    private CategoryEntry findCustomSection(String key) {
        for (CategoryEntry c : currentConfig.customSections) {
            if (c.key.equals(key)) return c;
        }
        return null;
    }

    // ==================== أدوات مساعدة للواجهة والنظام ====================

    private boolean hasAdminAccess() {
        return isAdminFromServer || callbacks.isLocalAdmin();
    }

    private boolean isSignedInWithGoogle() {
        FirebaseUser u = auth.getCurrentUser();
        return u != null && !u.isAnonymous();
    }

    private boolean isAlive() {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    private void warnIfHttpUrl(String url) {
        if (!url.isEmpty() && url.toLowerCase(Locale.ROOT).startsWith("http://")) {
            toast("تنبيه: السيرفر يقبل روابط https:// فقط وسيحذف رابط http://");
        }
    }

    private void dialNumber(String phone) {
        String clean = safeStr(phone);
        if (clean.isEmpty()) return;
        try {
            activity.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + clean)));
        } catch (ActivityNotFoundException e) {
            toast("لا يوجد تطبيق اتصال على الجهاز");
        }
    }

    private void openWhatsApp(String rawPhone, String title) {
        String digits = rawPhone.replaceAll("[^0-9]", "");
        if (digits.startsWith("00")) digits = digits.substring(2);
        if (digits.startsWith("0") && digits.length() == 11) digits = "2" + digits;
        else if (digits.startsWith("1") && digits.length() == 10) digits = "20" + digits;
        if (digits.isEmpty()) {
            toast("رقم واتساب غير صالح");
            return;
        }
        String text = "السلام عليكم، بخصوص " + title + " (من تطبيق " + currentConfig.appName + ")";
        String encoded = "";
        try {
            encoded = URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException ignored) {
        }
        String url = "https://wa.me/" + digits + (encoded.isEmpty() ? "" : "?text=" + encoded);
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("تعذر فتح واتساب");
        }
    }

    private void openExternalUrl(String url) {
        if (!url.toLowerCase(Locale.ROOT).startsWith("https://")) {
            toast("الرابط غير آمن أو غير صالح");
            return;
        }
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("تعذر فتح الرابط");
        }
    }

    private LinearLayout paddedVerticalLayout(int hDp, int vDp) {
        LinearLayout ll = new LinearLayout(activity);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(hDp), dp(vDp), dp(hDp), dp(vDp));
        return ll;
    }

    private MaterialCardView createCard(int bottomMarginDp) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(bottomMarginDp));
        card.setLayoutParams(lp);
        card.setRadius(dp(14));
        card.setCardElevation(dp(1));
        int bgFallback = isNightMode() ? Color.parseColor("#1C222B") : Color.parseColor("#FFFFFF");
        int strokeFallback = isNightMode() ? Color.parseColor("#323B47") : Color.parseColor("#E5E7EB");
        card.setCardBackgroundColor(resolveAttrColor(com.google.android.material.R.attr.colorSurfaceContainer, bgFallback));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(resolveAttrColor(com.google.android.material.R.attr.colorOutlineVariant, strokeFallback));
        return card;
    }

    private TextView makeText(String text, float sp, boolean bold, int color) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(sp);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(color);
        return tv;
    }

    private TextView createBadge(String text, String bgHex, String textHex) {
        TextView badge = new TextView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(6));
        badge.setLayoutParams(lp);
        badge.setText(text);
        badge.setTextSize(11f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(Color.parseColor(textHex));
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        badge.setBackground(pillBg(bgHex));
        return badge;
    }

    private GradientDrawable pillBg(String hex) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(hex));
        gd.setCornerRadius(dp(12));
        return gd;
    }

    private MaterialButton actionBtn(String text, String bgHex, String textHex) {
        MaterialButton btn = new MaterialButton(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMarginEnd(dp(8));
        btn.setLayoutParams(lp);
        btn.setText(text);
        btn.setTextSize(12f);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(bgHex)));
        btn.setCornerRadius(dp(12));
        btn.setElevation(0f);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setPadding(dp(12), 0, dp(12), 0);
        return btn;
    }

    private MaterialButton makeChipBtn(String text, boolean active) {
        if (active) {
            return actionBtn(text, "#0F6E56", "#FFFFFF");
        }
        return actionBtn(text,
                isNightMode() ? "#242B35" : "#E5E7EB",
                isNightMode() ? "#E6EAF0" : "#1F2937");
    }

    private EditText makeInput(String hint) {
        EditText et = new EditText(activity);
        et.setHint(hint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        et.setLayoutParams(lp);
        return et;
    }

    private boolean isNightMode() {
        int mode = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private int primaryTextColor() {
        int fallback = isNightMode() ? Color.parseColor("#E6EAF0") : Color.parseColor("#111827");
        return resolveAttrColor(com.google.android.material.R.attr.colorOnSurface, fallback);
    }

    private int secondaryTextColor() {
        int fallback = isNightMode() ? Color.parseColor("#B0BAC5") : Color.parseColor("#4B5563");
        return resolveAttrColor(com.google.android.material.R.attr.colorOnSurfaceVariant, fallback);
    }

    private int accentGreenTextColor() {
        return isNightMode() ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F6E56");
    }

    private int resolveAttrColor(int attrRes, int fallback) {
        TypedValue tv = new TypedValue();
        if (!activity.getTheme().resolveAttribute(attrRes, tv, true)) {
            return fallback;
        }
        if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return tv.data;
        }
        if (tv.resourceId != 0) {
            try {
                return ContextCompat.getColor(activity, tv.resourceId);
            } catch (Exception ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private void showSimpleDialog(String title, String message) {
        if (!isAlive()) return;
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("حسناً", null)
                .show();
    }

    private void toast(String msg) {
        if (isAlive()) Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static String safeStr(String s) {
        return s == null ? "" : s.trim();
    }

    private static String optCleanString(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) return "";
        String s = obj.optString(key, "").trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    private static String firstNonEmpty(String... vals) {
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private static void parseStringArray(JSONArray arr, List<String> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "").trim();
            if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) out.add(s);
        }
    }

    private static JSONArray splitCsvToJson(String raw) {
        JSONArray arr = new JSONArray();
        if (raw == null || raw.trim().isEmpty()) return arr;
        String[] parts = raw.split("[,،\\n]+");
        for (String p : parts) {
            String clean = p.trim();
            if (!clean.isEmpty()) arr.put(clean);
        }
        return arr;
    }

    private static Double parseDoubleSafe(String s) {
        String clean = normalizeDigits(s).replace(",", "");
        if (clean.isEmpty()) return null;
        try {
            double d = Double.parseDouble(clean);
            return isFiniteCompat(d) ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double parseCoordSafe(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) return null;
        Object raw = obj.opt(key);
        if (raw instanceof Number) {
            double d = ((Number) raw).doubleValue();
            return isFiniteCompat(d) ? d : null;
        }
        if (raw instanceof String) {
            return parseDoubleSafe((String) raw);
        }
        return null;
    }

    private static int parseIntSafe(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static void putSafe(JSONObject obj, String key, Object val) {
        try {
            obj.put(key, val);
        } catch (JSONException ignored) {
        }
    }

    private static boolean isFiniteCompat(double d) {
        return !Double.isNaN(d) && !Double.isInfinite(d);
    }

    private static String formatCleanNumber(double d) {
        if (Math.floor(d) == d && Math.abs(d) < 1e15) {
            return String.valueOf((long) d);
        }
        return String.format(Locale.US, "%.2f", d).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static String normalizeDigits(String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') sb.append((char) ('0' + (c - '\u0660')));
            else if (c >= '\u06F0' && c <= '\u06F9') sb.append((char) ('0' + (c - '\u06F0')));
            else if (c == '\u066B') sb.append('.');
            else if (c == '\u066C') sb.append(',');
            else sb.append(c);
        }
        return sb.toString().trim();
    }

    private static String formatFriendlyDate(String iso) {
        String s = safeStr(iso);
        if (s.isEmpty()) return "";
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'"};
        for (String p : patterns) {
            try {
                SimpleDateFormat in = new SimpleDateFormat(p, Locale.US);
                in.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = in.parse(s);
                if (d != null) {
                    return new SimpleDateFormat("d/M h:mm a", Locale.US).format(d);
                }
            } catch (ParseException ignored) {
            }
        }
        return s.length() > 16 ? s.substring(0, 16) : s;
    }
}
