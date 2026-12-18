package io.github.karamegy.it;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.lang.ref.WeakReference;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ملف توأم مستقل لـ MainActivity.java لإدارة:
 * 1) بث لحظي (ثانية بثانية) من Firestore للأنشطة المعتمدة + الأسعار العامة + التنبيهات + نداءات الدم.
 * 2) قراءة وحفظ نفس كاش SharedPreferences الخاص بـ SyncWorker.java للعمل الفوري أوفلاين.
 * 3) نافذة "بورصة وأسعار اليوم" وتحديث ملخص بطاقة نبض المدينة دون تعارض مع التنبيه العاجل.
 * 4) تغذية طلب Gemini بحزمة live_context لحظية + إجابات محلية احتياطية سريعة عند انقطاع الشبكة.
 */
public final class MarketBoardHelper {

    // نفس مفاتيح SyncWorker.java كنصوص ثابتة لضمان التوافق حتى لو لم يُحدّث SyncWorker بعد
    private static final String PREFS_NAME = "shabramant_live_prefs";
    private static final String KEY_LAST_SYNC_MS = "last_sync_ms";
    private static final String KEY_MARKET_SUMMARY = "market_board_summary";
    private static final String KEY_MARKET_COUNT = "market_board_count";
    private static final String KEY_MARKET_BIZ_COUNT = "market_board_biz_count";
    private static final String KEY_MARKET_ITEMS_JSON = "market_board_items_json";
    private static final String KEY_LIVE_ALERT = "market_board_live_alert";
    private static final String KEY_LIVE_BLOOD_JSON = "market_board_live_blood_json";

    private static final int MAX_CACHED_BIZ_PRICES = 500;
    private static final int MAX_CONTEXT_MATCHED_PRODUCTS = 25;
    private static final int MAX_CONTEXT_MATCHED_BUSINESSES = 12;

    private static final Pattern NUMBER_PATTERN =
            Pattern.compile("(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:[.,]\\d+)?)");
    private static final Pattern THOUSANDS_COMMA_PATTERN =
            Pattern.compile("^\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?$");

    private static final Map<String, String> CATEGORY_LABELS = new HashMap<>();
    private static final Set<String> STOP_WORDS = new HashSet<>();

    static {
        CATEGORY_LABELS.put("pharmacies", "صيدليات ونوبتجية");
        CATEGORY_LABELS.put("clinics", "أطباء وعيادات ومستشفيات");
        CATEGORY_LABELS.put("labs", "معامل تحاليل وأشعة");
        CATEGORY_LABELS.put("vet", "بيطري وثروة حيوانية");
        CATEGORY_LABELS.put("transport", "مواصلات ومواقف ونقل");
        CATEGORY_LABELS.put("market", "السوق والأعلاف والحبوب");
        CATEGORY_LABELS.put("grocery", "سوبرماركت ومخابز وخضار");
        CATEGORY_LABELS.put("food", "مطاعم ومشويات وحلويات");
        CATEGORY_LABELS.put("crafts", "صنايعية وصيانة منزلية");
        CATEGORY_LABELS.put("cars", "سيارات وميكانيكا وقطع غيار");
        CATEGORY_LABELS.put("utilities", "غاز ومياه وكهرباء وإنترنت");
        CATEGORY_LABELS.put("emergency", "طوارئ وشرطة وإسعاف");
        CATEGORY_LABELS.put("gov", "جهات حكومية وبريد وتموين");
        CATEGORY_LABELS.put("education", "مدارس وحضانات ومكتبات");
        CATEGORY_LABELS.put("banks_atm", "بنوك وATM ومدفوعات");
        CATEGORY_LABELS.put("real_estate", "عقارات وإيجارات ومواد بناء");
        CATEGORY_LABELS.put("jobs_used", "وظائف وسوق المستعمل");
        CATEGORY_LABELS.put("mosques_charity", "مساجد وخير ومناسبات");
        CATEGORY_LABELS.put("news_lost", "أخبار ومفقودات ووفيات");

        Collections.addAll(STOP_WORDS,
                "في", "من", "على", "علي", "عن", "الي", "الى", "هو", "هي",
                "عايز", "محتاج", "فين", "مين", "كام", "بكام", "كم", "هل",
                "ايه", "لو", "سمحت", "ممكن", "هات", "قولي", "اعرف", "عند",
                "شبرامنت", "النهارده", "اليوم", "دلوقتي", "سعر", "اسعار", "ثمن");
    }

    private static final class GeneralPrice {
        final String item;
        final String price;
        final String unit;
        final String note;
        @Nullable final Double priceNum;
        final String normalizedHay;

        GeneralPrice(String item, String price, String unit, String note) {
            this.item = item;
            this.price = price;
            this.unit = unit;
            this.note = note;
            this.priceNum = parsePriceNumber(price);
            this.normalizedHay = normalizeArabic(item + " " + price + " " + unit + " " + note);
        }
    }

    private static final class BusinessRecord {
        final String id;
        final String ownerUid;
        final String name;
        final String category;
        final String phone;
        final String whatsapp;
        final String address;
        final String description;
        final String hours;
        final boolean delivery;
        final boolean verified;
        @Nullable final Boolean isOpen;
        @Nullable final Double lat;
        @Nullable final Double lng;
        final double rating;
        final String logoUrl;
        final String coverUrl;
        final String mapsUrl;
        final List<String[]> products;
        final String normalizedHay;

        BusinessRecord(String id, String ownerUid, String name, String category,
                       String phone, String whatsapp, String address, String description,
                       String hours, boolean delivery, boolean verified, @Nullable Boolean isOpen,
                       @Nullable Double lat, @Nullable Double lng, double rating,
                       String logoUrl, String coverUrl, String mapsUrl, List<String[]> products) {
            this.id = id;
            this.ownerUid = ownerUid;
            this.name = name;
            this.category = category;
            this.phone = phone;
            this.whatsapp = whatsapp;
            this.address = address;
            this.description = description;
            this.hours = hours;
            this.delivery = delivery;
            this.verified = verified;
            this.isOpen = isOpen;
            this.lat = lat;
            this.lng = lng;
            this.rating = rating;
            this.logoUrl = logoUrl;
            this.coverUrl = coverUrl;
            this.mapsUrl = mapsUrl;
            this.products = products;

            StringBuilder hay = new StringBuilder();
            hay.append(name).append(' ')
               .append(getCategoryLabel(category)).append(' ')
               .append(address).append(' ')
               .append(description).append(' ')
               .append(phone);
            for (String[] p : products) {
                hay.append(' ').append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]);
            }
            this.normalizedHay = normalizeArabic(hay.toString());
        }
    }

    private static final class BusinessPrice {
        final String productName;
        final String price;
        final String unit;
        @Nullable final Double priceNum;
        final String bizId;
        final String bizName;
        final String category;
        final String phone;
        final String whatsapp;
        final String address;
        final String hours;
        final boolean verified;
        @Nullable final Boolean isOpen;
        @Nullable final Double lat;
        @Nullable final Double lng;
        final String mapsUrl;
        final String normalizedHay;

        BusinessPrice(String productName, String price, String unit,
                      String bizId, String bizName, String category,
                      String phone, String whatsapp, String address, String hours,
                      boolean verified, @Nullable Boolean isOpen,
                      @Nullable Double lat, @Nullable Double lng, String mapsUrl) {
            this.productName = productName;
            this.price = price;
            this.unit = unit;
            this.priceNum = parsePriceNumber(price);
            this.bizId = bizId;
            this.bizName = bizName;
            this.category = category;
            this.phone = phone;
            this.whatsapp = whatsapp;
            this.address = address;
            this.hours = hours;
            this.verified = verified;
            this.isOpen = isOpen;
            this.lat = lat;
            this.lng = lng;
            this.mapsUrl = mapsUrl;
            this.normalizedHay = normalizeArabic(
                    productName + " " + price + " " + unit + " " + bizName + " "
                            + getCategoryLabel(category) + " " + address);
        }
    }

    private static final class BloodRequestItem {
        final String bloodType;
        final String location;
        final String phone;

        BloodRequestItem(String bloodType, String location, String phone) {
            this.bloodType = bloodType;
            this.location = location;
            this.phone = phone;
        }
    }

    private interface RefreshDoneCallback {
        void onDone();
    }

    // ==================== النسخة النشطة المرتبطة بدورة حياة الشاشة ====================

    private static MarketBoardHelper active;

    private final Context appContext;
    private final SharedPreferences prefs;
    private final FirebaseFirestore db;

    private WeakReference<Activity> activityRef;
    private WeakReference<Lifecycle> lifecycleRef;
    private LifecycleEventObserver lifecycleObserver;
    private WeakReference<TextView> summaryViewRef = new WeakReference<>(null);
    private WeakReference<TextView> updatedViewRef = new WeakReference<>(null);

    private ListenerRegistration servicesReg;
    private ListenerRegistration marketReg;
    private ListenerRegistration alertsReg;
    private ListenerRegistration bloodReg;
    private boolean listenersRunning = false;
    private boolean liveServicesConnected = false;

    private List<GeneralPrice> generalPrices = new ArrayList<>();
    private List<BusinessRecord> allBusinesses = new ArrayList<>();
    private List<BusinessPrice> businessPrices = new ArrayList<>();
    private List<BloodRequestItem> bloodRequests = new ArrayList<>();
    private String cityAlertText = "";
    private int uniquePriceBizCount = 0;
    private long lastUpdatedMs = 0L;

    private WeakReference<AlertDialog> openDialogRef = new WeakReference<>(null);
    private WeakReference<Runnable> openDialogRefreshRef = new WeakReference<>(null);

    private MarketBoardHelper(@NonNull Activity activity, @NonNull FirebaseFirestore db) {
        this.appContext = activity.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.db = db;
        this.activityRef = new WeakReference<>(activity);
        loadCacheFromPrefs();
    }

    // ==================== الواجهة العامة (الربط بسطور قليلة من MainActivity) ====================

    /**
     * يفعّل القراءة الفورية من الكاش + البث اللحظي (ثانية بثانية) مع ربط تلقائي بدورة حياة الشاشة.
     * استدعِها مرة واحدة داخل initialLoadData() في MainActivity.java.
     */
    public static void attachLive(@NonNull AppCompatActivity activity,
                                  @NonNull FirebaseFirestore db,
                                  @Nullable TextView summaryView,
                                  @Nullable TextView updatedView) {
        if (active != null && active.getActivity() != activity) {
            active.detachInternal();
            active = null;
        }
        if (active == null) {
            active = new MarketBoardHelper(activity, db);
        }
        active.updateRefs(activity, summaryView, updatedView);
        active.applySummaryViews(false);
        active.bindLifecycle(activity.getLifecycle());

        if (activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
            active.startListeners();
        }
    }

    /**
     * توافق مع النسخ السابقة: يُحدّث الملخص فوراً ويجلب البيانات من السيرفر.
     */
    public static void loadSummary(@NonNull Activity activity,
                                   @NonNull FirebaseFirestore db,
                                   @Nullable TextView summaryView,
                                   @Nullable TextView updatedView) {
        if (activity instanceof AppCompatActivity) {
            attachLive((AppCompatActivity) activity, db, summaryView, updatedView);
            return;
        }
        MarketBoardHelper helper = ensureHelper(activity, db, summaryView, updatedView);
        helper.applySummaryViews(false);
        helper.forceRefreshFromServer(null);
    }

    /**
     * يفتح نافذة "بورصة وأسعار اليوم" فوراً من البيانات اللحظية/الكاش مع تحديث تلقائي لحظي أثناء فتحها.
     */
    public static void showDialog(@NonNull Activity activity,
                                  @NonNull FirebaseFirestore db,
                                  @Nullable TextView summaryView,
                                  @Nullable TextView updatedView) {
        MarketBoardHelper helper = ensureHelper(activity, db, summaryView, updatedView);
        if (helper.totalPriceCount() > 0) {
            helper.applySummaryViews(false);
            helper.renderBoardDialog(activity);
            if (!helper.liveServicesConnected) {
                helper.forceRefreshFromServer(null);
            }
            return;
        }

        Toast.makeText(activity, "جاري فحص أحدث أسعار شبرامنت...", Toast.LENGTH_SHORT).show();
        helper.forceRefreshFromServer(() -> {
            if (!isAlive(activity)) return;
            helper.applySummaryViews(true);
            helper.renderBoardDialog(activity);
        });
    }

    /**
     * يرفق حزمة live_context اللحظية (ثانية بثانية) داخل طلب Gemini/Cloudflare Worker
     * بدون تعديل أو كسر أي حقل أساسي في الطلب.
     */
    public static void enrichAssistantPayload(@NonNull JSONObject payload, @NonNull String query) {
        if (active == null) return;
        try {
            payload.put("live_context", active.buildLiveContextJson(query));
        } catch (JSONException ignored) {
        }
    }

    /**
     * يولّد إجابة محلية دقيقة وفورية من آخر بث لحظي (تُستخدم كبديل ذكي عند تعذّر الوصول للخادم).
     * ترجع null إذا كان السؤال عاماً ولا يتعلق بالأسعار أو الأنشطة أو التنبيهات أو التبرع بالدم.
     */
    @Nullable
    public static String buildLocalAnswer(@NonNull String query) {
        if (active == null) return null;
        return active.answerLocally(query);
    }

    /**
     * يُرجع الأنشطة المعتمدة المطابقة للاستعلام بنفس صيغة JSON المستخدمة في MainActivity.parsePlacesArray().
     */
    @NonNull
    public static JSONArray getMatchingPlacesJson(@Nullable String query) {
        if (active == null) return new JSONArray();
        return active.buildMatchingPlacesArray(query == null ? "" : query);
    }

    /**
     * إيقاف يدوي اختياري (يتم تلقائياً عبر LifecycleEventObserver عند استخدام attachLive).
     */
    public static void detach() {
        if (active != null) {
            active.detachInternal();
            active = null;
        }
    }

    private static MarketBoardHelper ensureHelper(@NonNull Activity activity,
                                                  @NonNull FirebaseFirestore db,
                                                  @Nullable TextView summaryView,
                                                  @Nullable TextView updatedView) {
        if (active == null || active.getActivity() != activity) {
            if (active != null) active.detachInternal();
            active = new MarketBoardHelper(activity, db);
            if (activity instanceof AppCompatActivity) {
                active.bindLifecycle(((AppCompatActivity) activity).getLifecycle());
                if (((AppCompatActivity) activity).getLifecycle()
                        .getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                    active.startListeners();
                }
            }
        }
        active.updateRefs(activity, summaryView, updatedView);
        return active;
    }

    private void updateRefs(@NonNull Activity activity,
                            @Nullable TextView summaryView,
                            @Nullable TextView updatedView) {
        this.activityRef = new WeakReference<>(activity);
        if (summaryView != null) this.summaryViewRef = new WeakReference<>(summaryView);
        if (updatedView != null) this.updatedViewRef = new WeakReference<>(updatedView);
    }

    private void bindLifecycle(@NonNull Lifecycle lifecycle) {
        Lifecycle old = lifecycleRef != null ? lifecycleRef.get() : null;
        if (old == lifecycle && lifecycleObserver != null) return;
        if (old != null && lifecycleObserver != null) {
            old.removeObserver(lifecycleObserver);
        }
        lifecycleRef = new WeakReference<>(lifecycle);
        lifecycleObserver = (source, event) -> {
            if (event == Lifecycle.Event.ON_START) {
                startListeners();
            } else if (event == Lifecycle.Event.ON_STOP) {
                stopListeners();
            } else if (event == Lifecycle.Event.ON_DESTROY) {
                detachInternal();
                if (active == this) active = null;
            }
        };
        lifecycle.addObserver(lifecycleObserver);
    }

    // ==================== البث اللحظي ثانية بثانية ====================

    private void startListeners() {
        if (listenersRunning) return;
        listenersRunning = true;

        servicesReg = db.collection("services")
                .whereEqualTo("status", "approved")
                .limit(300)
                .addSnapshotListener((snap, err) -> {
                    if (err != null || snap == null) return;
                    boolean fromCache = snap.getMetadata().isFromCache();
                    processServicesSnapshot(snap, !fromCache);
                });

        marketReg = db.collection("market_prices")
                .limit(50)
                .addSnapshotListener((snap, err) -> {
                    if (err != null || snap == null) return;
                    boolean fromCache = snap.getMetadata().isFromCache();
                    processMarketSnapshot(snap, !fromCache);
                });

        alertsReg = db.collection("city_alerts")
                .limit(5)
                .addSnapshotListener((snap, err) -> {
                    if (err != null || snap == null) return;
                    processAlertsSnapshot(snap);
                });

        bloodReg = db.collection("blood_requests")
                .limit(20)
                .addSnapshotListener((snap, err) -> {
                    if (err != null || snap == null) return;
                    processBloodSnapshot(snap);
                });
    }

    private void stopListeners() {
        listenersRunning = false;
        if (servicesReg != null) {
            servicesReg.remove();
            servicesReg = null;
        }
        if (marketReg != null) {
            marketReg.remove();
            marketReg = null;
        }
        if (alertsReg != null) {
            alertsReg.remove();
            alertsReg = null;
        }
        if (bloodReg != null) {
            bloodReg.remove();
            bloodReg = null;
        }
    }

    private void detachInternal() {
        stopListeners();
        Lifecycle lc = lifecycleRef != null ? lifecycleRef.get() : null;
        if (lc != null && lifecycleObserver != null) {
            lc.removeObserver(lifecycleObserver);
        }
        lifecycleObserver = null;
        lifecycleRef = null;
        AlertDialog dlg = openDialogRef.get();
        if (dlg != null && dlg.isShowing()) {
            try {
                dlg.dismiss();
            } catch (Exception ignored) {
            }
        }
        openDialogRef.clear();
        openDialogRefreshRef.clear();
    }

    private void forceRefreshFromServer(@Nullable RefreshDoneCallback callback) {
        Task<QuerySnapshot> servicesTask = db.collection("services")
                .whereEqualTo("status", "approved")
                .limit(300)
                .get(Source.SERVER);
        Task<QuerySnapshot> marketTask = db.collection("market_prices")
                .limit(50)
                .get(Source.SERVER);
        Task<QuerySnapshot> alertsTask = db.collection("city_alerts")
                .limit(5)
                .get(Source.SERVER);
        Task<QuerySnapshot> bloodTask = db.collection("blood_requests")
                .limit(20)
                .get(Source.SERVER);

        Tasks.whenAllComplete(servicesTask, marketTask, alertsTask, bloodTask)
                .addOnCompleteListener(all -> {
                    if (servicesTask.isSuccessful() && servicesTask.getResult() != null) {
                        processServicesSnapshot(servicesTask.getResult(), true);
                    }
                    if (marketTask.isSuccessful() && marketTask.getResult() != null) {
                        processMarketSnapshot(marketTask.getResult(), true);
                    }
                    if (alertsTask.isSuccessful() && alertsTask.getResult() != null) {
                        processAlertsSnapshot(alertsTask.getResult());
                    }
                    if (bloodTask.isSuccessful() && bloodTask.getResult() != null) {
                        processBloodSnapshot(bloodTask.getResult());
                    }
                    if (callback != null) callback.onDone();
                });
    }

    // ==================== معالجة البيانات وتحديث الكاش ====================

    private void processServicesSnapshot(@NonNull QuerySnapshot snap, boolean fromServer) {
        List<BusinessRecord> newBusinesses = new ArrayList<>();
        List<BusinessPrice> newPrices = new ArrayList<>();
        Set<String> uniqueIds = new HashSet<>();

        for (QueryDocumentSnapshot doc : snap) {
            String bizName = cleanStr(doc.get("name"));
            if (bizName.isEmpty()) continue;

            String bizId = doc.getId();
            String ownerUid = firstNonEmpty(cleanStr(doc.get("ownerUid")), cleanStr(doc.get("uid")));
            String category = cleanStr(doc.get("category"));
            String phone = cleanStr(doc.get("phone"));
            String whatsapp = firstNonEmpty(cleanStr(doc.get("whatsapp")), cleanStr(doc.get("whatsApp")));
            String address = cleanStr(doc.get("address"));
            String description = cleanStr(doc.get("description"));
            String hours = firstNonEmpty(
                    cleanStr(doc.get("hours")),
                    cleanStr(doc.get("workingHours")),
                    cleanStr(doc.get("working_hours")));
            boolean delivery = Boolean.TRUE.equals(getBooleanSafe(doc, "hasDelivery"))
                    || Boolean.TRUE.equals(getBooleanSafe(doc, "delivery"));
            boolean verified = Boolean.TRUE.equals(getBooleanSafe(doc, "verified"));
            Boolean isOpen = getBooleanSafe(doc, "isOpen");
            Double lat = getDoubleSafe(doc, "lat");
            Double lng = getDoubleSafe(doc, "lng");
            Double ratingObj = getDoubleSafe(doc, "rating");
            double rating = ratingObj != null ? ratingObj : 0.0;
            String logoUrl = firstNonEmpty(cleanStr(doc.get("logoUrl")), cleanStr(doc.get("logo_url")));
            String coverUrl = firstNonEmpty(cleanStr(doc.get("coverUrl")), cleanStr(doc.get("cover_url")));
            String mapsUrl = firstNonEmpty(cleanStr(doc.get("mapsUrl")), cleanStr(doc.get("maps_url")));
            List<String[]> products = parseProducts(doc.get("products"));

            newBusinesses.add(new BusinessRecord(
                    bizId, ownerUid, bizName, category, phone, whatsapp, address,
                    description, hours, delivery, verified, isOpen, lat, lng, rating,
                    logoUrl, coverUrl, mapsUrl, products));

            if (!products.isEmpty()) {
                uniqueIds.add(bizId);
                for (String[] p : products) {
                    newPrices.add(new BusinessPrice(
                            p[0], p[1], p[2],
                            bizId, bizName, category, phone, whatsapp,
                            address, hours, verified, isOpen, lat, lng, mapsUrl));
                }
            }
        }

        Collections.sort(newPrices, (a, b) -> {
            if (a.verified != b.verified) return a.verified ? -1 : 1;
            boolean aOpen = Boolean.TRUE.equals(a.isOpen);
            boolean bOpen = Boolean.TRUE.equals(b.isOpen);
            if (aOpen != bOpen) return aOpen ? -1 : 1;
            int cmp = a.productName.compareTo(b.productName);
            return cmp != 0 ? cmp : a.bizName.compareTo(b.bizName);
        });

        this.allBusinesses = newBusinesses;
        this.businessPrices = newPrices;
        this.uniquePriceBizCount = uniqueIds.size();
        if (fromServer) {
            this.liveServicesConnected = true;
            this.lastUpdatedMs = System.currentTimeMillis();
        }
        saveCacheToPrefs(fromServer);
        notifyUiChanged();
    }

    private void processMarketSnapshot(@NonNull QuerySnapshot snap, boolean fromServer) {
        List<GeneralPrice> newGeneral = new ArrayList<>();
        for (QueryDocumentSnapshot doc : snap) {
            String item = firstNonEmpty(
                    cleanStr(doc.get("item")),
                    cleanStr(doc.get("name")),
                    cleanStr(doc.get("title")));
            if (item.isEmpty()) continue;
            String price = formatPrice(doc.get("price"));
            String unit = cleanStr(doc.get("unit"));
            String note = cleanStr(doc.get("note"));
            newGeneral.add(new GeneralPrice(item, price, unit, note));
        }

        this.generalPrices = newGeneral;
        if (fromServer) {
            this.lastUpdatedMs = System.currentTimeMillis();
        }
        saveCacheToPrefs(fromServer);
        notifyUiChanged();
    }

    private void processAlertsSnapshot(@NonNull QuerySnapshot snap) {
        String alert = "";
        for (QueryDocumentSnapshot doc : snap) {
            String msg = firstNonEmpty(cleanStr(doc.get("message")), cleanStr(doc.get("title")));
            if (!msg.isEmpty()) {
                alert = msg;
                break;
            }
        }
        this.cityAlertText = alert;
        prefs.edit().putString(KEY_LIVE_ALERT, alert).apply();
        notifyUiChanged();
    }

    private void processBloodSnapshot(@NonNull QuerySnapshot snap) {
        List<BloodRequestItem> newBlood = new ArrayList<>();
        JSONArray arr = new JSONArray();
        for (QueryDocumentSnapshot doc : snap) {
            String type = firstNonEmpty(cleanStr(doc.get("bloodType")), "غير محددة");
            String loc = firstNonEmpty(cleanStr(doc.get("location")), "شبرامنت");
            String phone = cleanStr(doc.get("phone"));
            newBlood.add(new BloodRequestItem(type, loc, phone));
            try {
                JSONObject o = new JSONObject();
                o.put("bloodType", type);
                o.put("location", loc);
                o.put("phone", phone);
                arr.put(o);
            } catch (JSONException ignored) {
            }
        }
        this.bloodRequests = newBlood;
        prefs.edit().putString(KEY_LIVE_BLOOD_JSON, arr.toString()).apply();
    }

    private void loadCacheFromPrefs() {
        this.lastUpdatedMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L);
        this.cityAlertText = prefs.getString(KEY_LIVE_ALERT, "");

        String rawBlood = prefs.getString(KEY_LIVE_BLOOD_JSON, "");
        if (!TextUtils.isEmpty(rawBlood)) {
            try {
                JSONArray bArr = new JSONArray(rawBlood);
                List<BloodRequestItem> restoredBlood = new ArrayList<>();
                for (int i = 0; i < bArr.length(); i++) {
                    JSONObject o = bArr.optJSONObject(i);
                    if (o == null) continue;
                    restoredBlood.add(new BloodRequestItem(
                            o.optString("bloodType", "غير محددة"),
                            o.optString("location", "شبرامنت"),
                            o.optString("phone", "")));
                }
                this.bloodRequests = restoredBlood;
            } catch (JSONException ignored) {
            }
        }

        String rawJson = prefs.getString(KEY_MARKET_ITEMS_JSON, "");
        if (TextUtils.isEmpty(rawJson)) return;
        try {
            JSONObject root = new JSONObject(rawJson);
            if (lastUpdatedMs == 0L) {
                lastUpdatedMs = root.optLong("updatedAt", 0L);
            }

            JSONArray genArr = root.optJSONArray("general");
            if (genArr != null) {
                List<GeneralPrice> restoredGen = new ArrayList<>();
                for (int i = 0; i < genArr.length(); i++) {
                    JSONObject g = genArr.optJSONObject(i);
                    if (g == null) continue;
                    String item = cleanStr(g.opt("item"));
                    if (item.isEmpty()) continue;
                    restoredGen.add(new GeneralPrice(
                            item,
                            cleanStr(g.opt("price")),
                            cleanStr(g.opt("unit")),
                            cleanStr(g.opt("note"))));
                }
                this.generalPrices = restoredGen;
            }

            JSONArray bizArr = root.optJSONArray("business");
            if (bizArr != null) {
                List<BusinessPrice> restoredBiz = new ArrayList<>();
                Set<String> ids = new HashSet<>();
                for (int i = 0; i < bizArr.length(); i++) {
                    JSONObject b = bizArr.optJSONObject(i);
                    if (b == null) continue;
                    String pName = cleanStr(b.opt("productName"));
                    String bName = cleanStr(b.opt("bizName"));
                    if (pName.isEmpty() || bName.isEmpty()) continue;
                    String bizId = cleanStr(b.opt("bizId"));
                    if (!bizId.isEmpty()) ids.add(bizId);
                    Boolean isOpen = b.has("isOpen") && !b.isNull("isOpen")
                            ? b.optBoolean("isOpen") : null;
                    Double lat = b.has("lat") && !b.isNull("lat") ? b.optDouble("lat") : null;
                    Double lng = b.has("lng") && !b.isNull("lng") ? b.optDouble("lng") : null;
                    restoredBiz.add(new BusinessPrice(
                            pName,
                            cleanStr(b.opt("price")),
                            cleanStr(b.opt("unit")),
                            bizId,
                            bName,
                            cleanStr(b.opt("category")),
                            cleanStr(b.opt("phone")),
                            cleanStr(b.opt("whatsapp")),
                            cleanStr(b.opt("address")),
                            cleanStr(b.opt("hours")),
                            b.optBoolean("verified", false),
                            isOpen,
                            isFinite(lat) ? lat : null,
                            isFinite(lng) ? lng : null,
                            cleanStr(b.opt("mapsUrl"))));
                }
                this.businessPrices = restoredBiz;
                this.uniquePriceBizCount = ids.size();
            }
        } catch (JSONException ignored) {
        }
    }

    private void saveCacheToPrefs(boolean updateSyncClock) {
        JSONArray genArr = new JSONArray();
        for (GeneralPrice g : generalPrices) {
            try {
                JSONObject o = new JSONObject();
                o.put("item", g.item);
                o.put("price", g.price);
                o.put("unit", g.unit);
                o.put("note", g.note);
                genArr.put(o);
            } catch (JSONException ignored) {
            }
        }

        JSONArray bizArr = new JSONArray();
        int limit = Math.min(businessPrices.size(), MAX_CACHED_BIZ_PRICES);
        for (int i = 0; i < limit; i++) {
            BusinessPrice b = businessPrices.get(i);
            try {
                JSONObject o = new JSONObject();
                o.put("productName", b.productName);
                o.put("price", b.price);
                o.put("unit", b.unit);
                o.put("bizId", b.bizId);
                o.put("bizName", b.bizName);
                o.put("category", b.category);
                o.put("phone", b.phone);
                o.put("whatsapp", b.whatsapp);
                o.put("address", b.address);
                o.put("hours", b.hours);
                o.put("verified", b.verified);
                if (b.isOpen != null) o.put("isOpen", b.isOpen);
                if (b.lat != null) o.put("lat", b.lat);
                if (b.lng != null) o.put("lng", b.lng);
                o.put("mapsUrl", b.mapsUrl);
                bizArr.put(o);
            } catch (JSONException ignored) {
            }
        }

        int total = totalPriceCount();
        String summary = buildPricesSummary();
        long nowMs = updateSyncClock ? System.currentTimeMillis() : lastUpdatedMs;

        SharedPreferences.Editor editor = prefs.edit();
        if (updateSyncClock) {
            editor.putLong(KEY_LAST_SYNC_MS, nowMs);
        }
        editor.putString(KEY_MARKET_SUMMARY, summary);
        editor.putInt(KEY_MARKET_COUNT, total);
        editor.putInt(KEY_MARKET_BIZ_COUNT, uniquePriceBizCount);

        try {
            JSONObject root = new JSONObject();
            root.put("updatedAt", nowMs);
            root.put("totalCount", total);
            root.put("bizCount", uniquePriceBizCount);
            root.put("summary", summary);
            root.put("general", genArr);
            root.put("business", bizArr);
            editor.putString(KEY_MARKET_ITEMS_JSON, root.toString());
        } catch (JSONException ignored) {
        }
        editor.apply();
    }

    private void notifyUiChanged() {
        applySummaryViews(false);
        Runnable refresher = openDialogRefreshRef.get();
        if (refresher != null && isAlive(getActivity())) {
            refresher.run();
        }
    }

    // ==================== الملخص الحي لبطاقة نبض المدينة ====================

    private int totalPriceCount() {
        return generalPrices.size() + businessPrices.size();
    }

    private String buildPricesSummary() {
        int total = totalPriceCount();
        if (total == 0) {
            return "لا توجد أسعار مسجلة بعد — يمكن لأصحاب الأنشطة إضافة أسعارهم من بروفايلاتهم.";
        }

        List<String> parts = new ArrayList<>();
        int maxGen = Math.min(2, generalPrices.size());
        for (int i = 0; i < maxGen; i++) {
            GeneralPrice g = generalPrices.get(i);
            parts.add(g.item + ": " + buildPriceLabel(g.price, g.unit));
        }

        int remaining = Math.max(2, 4 - parts.size());
        int addedBiz = 0;
        for (BusinessPrice b : businessPrices) {
            if (addedBiz >= remaining) break;
            if (b.price.isEmpty() && b.unit.isEmpty()) continue;
            parts.add(b.productName + ": " + buildPriceLabel(b.price, b.unit) + " (" + b.bizName + ")");
            addedBiz++;
        }

        if (parts.isEmpty() && !businessPrices.isEmpty()) {
            int lim = Math.min(3, businessPrices.size());
            for (int i = 0; i < lim; i++) {
                BusinessPrice b = businessPrices.get(i);
                parts.add(b.productName + " (" + b.bizName + ")");
            }
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(" | ");
            sb.append(parts.get(i));
        }
        int hidden = total - parts.size();
        if (hidden > 0) {
            sb.append(" • (+").append(hidden).append(")");
        }
        return sb.toString();
    }

    private void applySummaryViews(boolean fromManualRefresh) {
        if (!isAlive(getActivity())) return;
        TextView summaryView = summaryViewRef.get();
        TextView updatedView = updatedViewRef.get();

        int total = totalPriceCount();
        String pricesSummary = buildPricesSummary();

        if (summaryView != null) {
            if (!cityAlertText.isEmpty() && total > 0) {
                summaryView.setText("تنبيه: " + cityAlertText + " | " + pricesSummary);
            } else if (!cityAlertText.isEmpty()) {
                summaryView.setText("تنبيه: " + cityAlertText);
            } else {
                summaryView.setText(pricesSummary);
            }
        }

        if (updatedView != null) {
            if (total == 0 && cityAlertText.isEmpty()) {
                updatedView.setText("بانتظار الأسعار");
            } else {
                String prefix = liveServicesConnected ? "مباشر" : (fromManualRefresh ? "محدّث الآن" : "محفوظ");
                String clock = lastUpdatedMs > 0L ? " " + formatCairoClock(lastUpdatedMs) : "";
                updatedView.setText(total > 0 ? (prefix + clock + " • " + total + " سعر") : (prefix + clock));
            }
        }
    }

    // ==================== تغذية Gemini بالسياق اللحظي (ثانية بثانية) ====================

    private JSONObject buildLiveContextJson(@NonNull String query) {
        JSONObject ctx = new JSONObject();
        try {
            long now = System.currentTimeMillis();
            List<String> tokens = tokenizeArabic(query);

            int openNowCount = 0;
            int verifiedCount = 0;
            for (BusinessRecord b : allBusinesses) {
                if (Boolean.TRUE.equals(b.isOpen)) openNowCount++;
                if (b.verified) verifiedCount++;
            }

            ctx.put("timestamp_ms", now);
            ctx.put("cairo_time", formatCairoDateTime(now));
            ctx.put("data_freshness", liveServicesConnected ? "realtime_firestore" : "cached_offline");
            ctx.put("summary", buildPricesSummary());

            JSONObject counts = new JSONObject();
            counts.put("approved_businesses", allBusinesses.size());
            counts.put("verified_businesses", verifiedCount);
            counts.put("open_now", openNowCount);
            counts.put("business_prices", businessPrices.size());
            counts.put("general_prices", generalPrices.size());
            counts.put("blood_requests", bloodRequests.size());
            ctx.put("counts", counts);

            if (!cityAlertText.isEmpty()) {
                ctx.put("city_alert", cityAlertText);
            }

            JSONArray genArr = new JSONArray();
            for (GeneralPrice g : generalPrices) {
                JSONObject o = new JSONObject();
                o.put("item", g.item);
                o.put("price", g.price);
                o.put("unit", g.unit);
                if (!g.note.isEmpty()) o.put("note", g.note);
                genArr.put(o);
            }
            ctx.put("general_prices", genArr);

            // اختيار المنتجات والأسعار الأقرب لسؤال المستخدم (أو الأحدث/الموثّق لو السؤال عام)
            List<BusinessPrice> topProducts = rankBusinessPrices(tokens, MAX_CONTEXT_MATCHED_PRODUCTS);
            JSONArray prodArr = new JSONArray();
            for (BusinessPrice p : topProducts) {
                JSONObject o = new JSONObject();
                o.put("product", p.productName);
                o.put("price", p.price);
                o.put("unit", p.unit);
                o.put("biz_name", p.bizName);
                o.put("category", p.category);
                o.put("category_ar", getCategoryLabel(p.category));
                o.put("verified", p.verified);
                if (p.isOpen != null) o.put("isOpen", p.isOpen);
                if (!p.phone.isEmpty()) o.put("phone", p.phone);
                if (!p.address.isEmpty()) o.put("address", p.address);
                prodArr.put(o);
            }
            ctx.put("matched_products", prodArr);

            // اختيار الأنشطة المعتمدة الأقرب لسؤال المستخدم
            List<BusinessRecord> topBiz = rankBusinesses(tokens, MAX_CONTEXT_MATCHED_BUSINESSES);
            JSONArray bizArr = new JSONArray();
            for (BusinessRecord b : topBiz) {
                JSONObject o = new JSONObject();
                o.put("id", b.id);
                o.put("name", b.name);
                o.put("category_ar", getCategoryLabel(b.category));
                o.put("phone", b.phone);
                o.put("whatsapp", b.whatsapp);
                o.put("address", b.address);
                o.put("hours", b.hours);
                o.put("verified", b.verified);
                o.put("delivery", b.delivery);
                if (b.isOpen != null) o.put("isOpen", b.isOpen);
                if (b.lat != null && b.lng != null) {
                    o.put("lat", b.lat);
                    o.put("lng", b.lng);
                }
                bizArr.put(o);
            }
            ctx.put("matched_businesses", bizArr);

            JSONArray bloodArr = new JSONArray();
            int bloodLim = Math.min(10, bloodRequests.size());
            for (int i = 0; i < bloodLim; i++) {
                BloodRequestItem br = bloodRequests.get(i);
                JSONObject o = new JSONObject();
                o.put("bloodType", br.bloodType);
                o.put("location", br.location);
                o.put("phone", br.phone);
                bloodArr.put(o);
            }
            ctx.put("blood_requests", bloodArr);

            ctx.put("live_snapshot_text", buildCompactPromptDigest(topProducts, topBiz, now));
        } catch (JSONException ignored) {
        }
        return ctx;
    }

    private String buildCompactPromptDigest(@NonNull List<BusinessPrice> topProducts,
                                            @NonNull List<BusinessRecord> topBiz,
                                            long nowMs) {
        StringBuilder sb = new StringBuilder();
        sb.append("بيانات شبرامنت لايف اللحظية (").append(formatCairoDateTime(nowMs)).append("):\n");
        if (!cityAlertText.isEmpty()) {
            sb.append("تنبيه عاجل: ").append(cityAlertText).append("\n");
        }
        if (!generalPrices.isEmpty()) {
            sb.append("أسعار البورصة العامة:\n");
            int lim = Math.min(12, generalPrices.size());
            for (int i = 0; i < lim; i++) {
                GeneralPrice g = generalPrices.get(i);
                sb.append("- ").append(g.item).append(": ").append(buildPriceLabel(g.price, g.unit)).append("\n");
            }
        }
        if (!topProducts.isEmpty()) {
            sb.append("أسعار منتجات المحلات المعتمدة:\n");
            int lim = Math.min(15, topProducts.size());
            for (int i = 0; i < lim; i++) {
                BusinessPrice p = topProducts.get(i);
                sb.append("- ").append(p.productName).append(": ").append(buildPriceLabel(p.price, p.unit))
                  .append(" | عند: ").append(p.bizName)
                  .append(p.verified ? " (موثق)" : "");
                if (p.isOpen != null) sb.append(p.isOpen ? " [مفتوح]" : " [مغلق]");
                if (!p.phone.isEmpty()) sb.append(" ت: ").append(p.phone);
                sb.append("\n");
            }
        }
        if (!topBiz.isEmpty()) {
            sb.append("أنشطة مطابقة:\n");
            int lim = Math.min(8, topBiz.size());
            for (int i = 0; i < lim; i++) {
                BusinessRecord b = topBiz.get(i);
                sb.append("- ").append(b.name).append(" (").append(getCategoryLabel(b.category)).append(")");
                if (!b.phone.isEmpty()) sb.append(" ت: ").append(b.phone);
                if (!b.address.isEmpty()) sb.append(" - ").append(b.address);
                sb.append("\n");
            }
        }
        if (!bloodRequests.isEmpty()) {
            sb.append("نداءات دم عاجلة: ").append(bloodRequests.size()).append("\n");
        }
        String out = sb.toString().trim();
        return out.length() > 3500 ? out.substring(0, 3500) : out;
    }

    @NonNull
    private JSONArray buildMatchingPlacesArray(@NonNull String query) {
        List<String> tokens = tokenizeArabic(query);
        List<BusinessRecord> ranked = rankBusinesses(tokens, 10);
        JSONArray arr = new JSONArray();
        for (BusinessRecord b : ranked) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", b.id);
                o.put("ownerUid", b.ownerUid);
                o.put("name", b.name);
                o.put("category", b.category);
                o.put("phone", b.phone);
                o.put("whatsapp", b.whatsapp);
                o.put("address", b.address);
                o.put("description", b.description);
                o.put("hours", b.hours);
                o.put("hasDelivery", b.delivery);
                o.put("verified", b.verified);
                o.put("status", "approved");
                o.put("logoUrl", b.logoUrl);
                o.put("coverUrl", b.coverUrl);
                o.put("mapsUrl", b.mapsUrl);
                o.put("rating", b.rating);
                o.put("source", "firestore");
                if (b.isOpen != null) o.put("isOpen", b.isOpen);
                if (b.lat != null && b.lng != null) {
                    o.put("lat", b.lat);
                    o.put("lng", b.lng);
                }
                JSONArray pArr = new JSONArray();
                for (String[] p : b.products) {
                    JSONObject pObj = new JSONObject();
                    pObj.put("name", p[0]);
                    pObj.put("price", p[1]);
                    pObj.put("unit", p[2]);
                    pArr.put(pObj);
                }
                o.put("products", pArr);
                arr.put(o);
            } catch (JSONException ignored) {
            }
        }
        return arr;
    }

    @Nullable
    private String answerLocally(@NonNull String query) {
        String normQ = normalizeArabic(query);
        if (normQ.isEmpty()) return null;
        List<String> tokens = tokenizeArabic(query);

        // 1) سؤال عن التنبيهات العاجلة
        if ((normQ.contains("تنبيه") || normQ.contains("انقطاع") || normQ.contains("عاجل"))
                && !cityAlertText.isEmpty()) {
            return "آخر تنبيه في شبرامنت: " + cityAlertText;
        }

        // 2) سؤال عن نداءات التبرع بالدم
        if (normQ.contains("دم") || normQ.contains("فصيل") || normQ.contains("تبرع")) {
            if (bloodRequests.isEmpty()) {
                return "لا توجد نداءات تبرع بالدم عاجلة مسجلة حالياً.";
            }
            StringBuilder sb = new StringBuilder("نداءات التبرع بالدم الحالية:\n");
            int lim = Math.min(4, bloodRequests.size());
            for (int i = 0; i < lim; i++) {
                BloodRequestItem br = bloodRequests.get(i);
                sb.append("• فصيلة ").append(br.bloodType).append(" — ").append(br.location);
                if (!br.phone.isEmpty()) sb.append(" (").append(br.phone).append(")");
                sb.append("\n");
            }
            return sb.toString().trim();
        }

        // 3) سؤال عن الأسعار أو منتج بعينه
        boolean asksPrice = normQ.contains("سعر") || normQ.contains("اسعار")
                || normQ.contains("بكام") || normQ.contains("كم")
                || normQ.contains("بورص") || normQ.contains("ارخص")
                || normQ.contains("ثمن") || normQ.contains("منتج");

        List<GeneralPrice> matchedGen = new ArrayList<>();
        List<BusinessPrice> matchedBiz = new ArrayList<>();

        for (GeneralPrice g : generalPrices) {
            if (tokens.isEmpty() || scoreMatch(g.normalizedHay, tokens) > 0) {
                matchedGen.add(g);
            }
        }
        for (BusinessPrice b : businessPrices) {
            if (tokens.isEmpty() || scoreMatch(b.normalizedHay, tokens) > 0) {
                matchedBiz.add(b);
            }
        }

        if (asksPrice || (!tokens.isEmpty() && (!matchedGen.isEmpty() || !matchedBiz.isEmpty()))) {
            if (normQ.contains("ارخص") && matchedBiz.size() > 1) {
                Collections.sort(matchedBiz, (a, b) -> {
                    boolean aHas = a.priceNum != null;
                    boolean bHas = b.priceNum != null;
                    if (aHas != bHas) return aHas ? -1 : 1;
                    if (aHas) return Double.compare(a.priceNum, b.priceNum);
                    return a.productName.compareTo(b.productName);
                });
            }

            if (matchedGen.isEmpty() && matchedBiz.isEmpty()) {
                return asksPrice
                        ? "مفيش سعر مطابق مسجل دلوقتي في الدليل — جرّب تفتح «بورصة وأسعار اليوم»."
                        : null;
            }

            StringBuilder sb = new StringBuilder();
            if (!matchedGen.isEmpty()) {
                sb.append("الأسعار العامة:\n");
                int lim = Math.min(3, matchedGen.size());
                for (int i = 0; i < lim; i++) {
                    GeneralPrice g = matchedGen.get(i);
                    sb.append("• ").append(g.item).append(": ").append(buildPriceLabel(g.price, g.unit)).append("\n");
                }
            }
            if (!matchedBiz.isEmpty()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("أسعار المحلات المعتمدة:\n");
                int lim = Math.min(4, matchedBiz.size());
                for (int i = 0; i < lim; i++) {
                    BusinessPrice b = matchedBiz.get(i);
                    sb.append("• ").append(b.productName).append(": ").append(buildPriceLabel(b.price, b.unit))
                      .append(" — ").append(b.bizName).append(b.verified ? " ✓" : "");
                    if (!b.phone.isEmpty()) sb.append(" (").append(b.phone).append(")");
                    sb.append("\n");
                }
            }
            if (lastUpdatedMs > 0L) {
                sb.append("(آخر تحديث: ").append(formatCairoClock(lastUpdatedMs)).append(")");
            }
            return sb.toString().trim();
        }

        // 4) سؤال عن رقم أو عنوان أو حالة محل معين
        if (!tokens.isEmpty() && !allBusinesses.isEmpty()) {
            List<BusinessRecord> bizHits = rankBusinesses(tokens, 3);
            if (!bizHits.isEmpty() && scoreMatch(bizHits.get(0).normalizedHay, tokens) > 0) {
                BusinessRecord b = bizHits.get(0);
                StringBuilder sb = new StringBuilder(b.name);
                if (b.verified) sb.append(" (موثق ✓)");
                if (!b.phone.isEmpty()) sb.append("\nالهاتف: ").append(b.phone);
                if (!b.address.isEmpty()) sb.append("\nالعنوان: ").append(b.address);
                if (b.isOpen != null) sb.append("\nالحالة: ").append(b.isOpen ? "مفتوح الآن" : "مغلق حالياً");
                return sb.toString();
            }
        }

        return null;
    }

    private List<BusinessPrice> rankBusinessPrices(@NonNull List<String> tokens, int maxCount) {
        List<BusinessPrice> pool = new ArrayList<>();
        Map<BusinessPrice, Integer> scores = new HashMap<>();

        for (BusinessPrice b : businessPrices) {
            int s = tokens.isEmpty() ? 1 : scoreMatch(b.normalizedHay, tokens);
            if (s > 0 || tokens.isEmpty()) {
                pool.add(b);
                scores.put(b, s);
            }
        }
        // لو مفيش تطابق نصي مباشر نرجّع أحدث/أهم الأسعار الموثقة عشان النموذج يشوف الدليل
        if (pool.isEmpty() && !businessPrices.isEmpty()) {
            pool.addAll(businessPrices);
            for (BusinessPrice b : pool) scores.put(b, 0);
        }

        Collections.sort(pool, (a, b) -> {
            int sa = scores.get(a) != null ? scores.get(a) : 0;
            int sb = scores.get(b) != null ? scores.get(b) : 0;
            if (sa != sb) return Integer.compare(sb, sa);
            if (a.verified != b.verified) return a.verified ? -1 : 1;
            boolean aOpen = Boolean.TRUE.equals(a.isOpen);
            boolean bOpen = Boolean.TRUE.equals(b.isOpen);
            if (aOpen != bOpen) return aOpen ? -1 : 1;
            return a.productName.compareTo(b.productName);
        });

        return pool.size() > maxCount ? new ArrayList<>(pool.subList(0, maxCount)) : pool;
    }

    private List<BusinessRecord> rankBusinesses(@NonNull List<String> tokens, int maxCount) {
        List<BusinessRecord> pool = new ArrayList<>();
        Map<BusinessRecord, Integer> scores = new HashMap<>();

        for (BusinessRecord b : allBusinesses) {
            int s = tokens.isEmpty() ? 1 : scoreMatch(b.normalizedHay, tokens);
            if (s > 0 || tokens.isEmpty()) {
                pool.add(b);
                scores.put(b, s);
            }
        }
        if (pool.isEmpty() && !allBusinesses.isEmpty()) {
            pool.addAll(allBusinesses);
            for (BusinessRecord b : pool) scores.put(b, 0);
        }

        Collections.sort(pool, (a, b) -> {
            int sa = scores.get(a) != null ? scores.get(a) : 0;
            int sb = scores.get(b) != null ? scores.get(b) : 0;
            if (sa != sb) return Integer.compare(sb, sa);
            if (a.verified != b.verified) return a.verified ? -1 : 1;
            boolean aOpen = Boolean.TRUE.equals(a.isOpen);
            boolean bOpen = Boolean.TRUE.equals(b.isOpen);
            if (aOpen != bOpen) return aOpen ? -1 : 1;
            return a.name.compareTo(b.name);
        });

        return pool.size() > maxCount ? new ArrayList<>(pool.subList(0, maxCount)) : pool;
    }

    // ==================== واجهة نافذة "بورصة وأسعار اليوم" ====================

    private void renderBoardDialog(@NonNull Activity activity) {
        if (!isAlive(activity)) return;

        AlertDialog prev = openDialogRef.get();
        if (prev != null && prev.isShowing()) {
            try {
                prev.dismiss();
            } catch (Exception ignored) {
            }
        }

        if (totalPriceCount() == 0) {
            AlertDialog emptyDlg = new AlertDialog.Builder(activity)
                    .setTitle("بورصة وأسعار اليوم")
                    .setMessage("لا توجد أسعار مسجلة اليوم بعد.\nيمكن لأصحاب الأنشطة إضافة منتجاتهم وأسعارهم من «نشاطي التجاري وبروفايلي» لتظهر هنا تلقائياً.")
                    .setPositiveButton("تحديث", (d, w) -> showDialog(activity, db, summaryViewRef.get(), updatedViewRef.get()))
                    .setNegativeButton("حسناً", null)
                    .create();
            emptyDlg.setOnDismissListener(d -> {
                openDialogRef.clear();
                openDialogRefreshRef.clear();
            });
            openDialogRef = new WeakReference<>(emptyDlg);
            emptyDlg.show();
            return;
        }

        boolean dark = isDarkMode(activity);
        int textPrimary = resolveThemeColor(activity, android.R.attr.textColorPrimary, dark ? Color.WHITE : Color.BLACK);
        int textSecondary = resolveThemeColor(activity, android.R.attr.textColorSecondary, Color.GRAY);
        int accentText = Color.parseColor(dark ? "#34D399" : "#0F6E56");

        ScrollView scroll = new ScrollView(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 8));
        scroll.addView(root);

        TextView tvOverview = new TextView(activity);
        tvOverview.setTextSize(12.5f);
        tvOverview.setTextColor(accentText);
        tvOverview.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        tvOverview.setBackground(createPillBg(activity, dark ? "#123029" : "#E1F5EE", 12));
        LinearLayout.LayoutParams ovLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ovLp.setMargins(0, 0, 0, dp(activity, 10));
        tvOverview.setLayoutParams(ovLp);
        root.addView(tvOverview);

        EditText etSearch = new EditText(activity);
        etSearch.setHint("ابحث عن منتج أو سلعة أو اسم محل...");
        etSearch.setSingleLine(true);
        etSearch.setTextSize(13.5f);
        etSearch.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        searchLp.setMargins(0, 0, 0, dp(activity, 8));
        etSearch.setLayoutParams(searchLp);
        root.addView(etSearch);

        final int[] activeFilter = {0};
        final String[] searchQuery = {""};
        final MaterialButton[] filterButtons = new MaterialButton[3];

        HorizontalScrollView filterScroll = new HorizontalScrollView(activity);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setPadding(0, 0, 0, dp(activity, 10));
        filterScroll.addView(filterRow);
        root.addView(filterScroll);

        LinearLayout listContainer = new LinearLayout(activity);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        AlertDialog[] holder = new AlertDialog[1];

        Runnable renderList = () -> {
            if (!isAlive(activity)) return;

            int total = totalPriceCount();
            StringBuilder ov = new StringBuilder();
            ov.append(liveServicesConnected ? "● بث مباشر لحظي" : "● آخر نسخة محفوظة");
            if (lastUpdatedMs > 0L) ov.append(" • ").append(formatCairoClock(lastUpdatedMs));
            ov.append("\n");
            if (!businessPrices.isEmpty()) {
                ov.append(businessPrices.size()).append(" سعر من ")
                  .append(uniquePriceBizCount)
                  .append(uniquePriceBizCount == 1 ? " نشاط معتمد" : " أنشطة معتمدة");
            }
            if (!generalPrices.isEmpty()) {
                if (!businessPrices.isEmpty()) ov.append(" • ");
                ov.append(generalPrices.size()).append(" سعر استرشادي عام");
            }
            ov.append("\nاضغط على أي سعر محل للتواصل أو عرض الاتجاهات");
            tvOverview.setText(ov.toString());

            if (holder[0] != null) {
                holder[0].setTitle("بورصة وأسعار اليوم (" + total + ")");
            }

            String[] filterTitles = {
                    "الكل (" + total + ")",
                    "أسعار المحلات (" + businessPrices.size() + ")",
                    "البورصة العامة (" + generalPrices.size() + ")"
            };
            for (int i = 0; i < 3; i++) {
                filterButtons[i].setText(filterTitles[i]);
                boolean activeTab = activeFilter[0] == i;
                filterButtons[i].setBackgroundTintList(ColorStateList.valueOf(
                        Color.parseColor(activeTab ? "#0F6E56" : (dark ? "#2A323D" : "#E5E7EB"))));
                filterButtons[i].setTextColor(
                        activeTab ? Color.WHITE : (dark ? Color.parseColor("#E5E7EB") : Color.parseColor("#1F2937")));
            }

            listContainer.removeAllViews();
            List<String> tokens = tokenizeArabic(searchQuery[0]);
            String rawNorm = normalizeArabic(searchQuery[0]);
            int shown = 0;

            if (activeFilter[0] == 0 || activeFilter[0] == 2) {
                for (GeneralPrice g : generalPrices) {
                    if (!rawNorm.isEmpty() && !g.normalizedHay.contains(rawNorm)
                            && (tokens.isEmpty() || scoreMatch(g.normalizedHay, tokens) == 0)) {
                        continue;
                    }
                    listContainer.addView(createGeneralPriceCard(activity, g, textPrimary, textSecondary));
                    shown++;
                }
            }

            if (activeFilter[0] == 0 || activeFilter[0] == 1) {
                for (BusinessPrice b : businessPrices) {
                    if (!rawNorm.isEmpty() && !b.normalizedHay.contains(rawNorm)
                            && (tokens.isEmpty() || scoreMatch(b.normalizedHay, tokens) == 0)) {
                        continue;
                    }
                    listContainer.addView(createBusinessPriceCard(activity, b, textPrimary, textSecondary));
                    shown++;
                }
            }

            if (shown == 0) {
                TextView tvEmpty = new TextView(activity);
                tvEmpty.setText("لا توجد أسعار مطابقة للبحث أو الفلتر الحالي.");
                tvEmpty.setTextSize(13.5f);
                tvEmpty.setTextColor(textSecondary);
                tvEmpty.setPadding(dp(activity, 4), dp(14), dp(activity, 4), dp(14));
                tvEmpty.setGravity(Gravity.CENTER);
                listContainer.addView(tvEmpty);
            }
        };

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            MaterialButton btn = createChipButton(activity, "");
            btn.setOnClickListener(v -> {
                activeFilter[0] = idx;
                renderList.run();
            });
            filterButtons[i] = btn;
            filterRow.addView(btn);
        }

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int after) {}

            @Override
            public void afterTextChanged(Editable s) {
                searchQuery[0] = s == null ? "" : s.toString().trim();
                renderList.run();
            }
        });

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("بورصة وأسعار اليوم (" + totalPriceCount() + ")")
                .setView(scroll)
                .setPositiveButton("تحديث الآن", (d, w) -> {
                    Toast.makeText(activity, "جاري تحديث الأسعار من الخادم...", Toast.LENGTH_SHORT).show();
                    forceRefreshFromServer(() -> {
                        if (isAlive(activity)) renderBoardDialog(activity);
                    });
                })
                .setNegativeButton("إغلاق", null)
                .create();

        holder[0] = dialog;
        renderList.run();

        dialog.setOnDismissListener(d -> {
            openDialogRef.clear();
            openDialogRefreshRef.clear();
        });
        openDialogRef = new WeakReference<>(dialog);
        openDialogRefreshRef = new WeakReference<>(renderList);
        dialog.show();
    }

    private MaterialCardView createGeneralPriceCard(@NonNull Activity activity,
                                                    @NonNull GeneralPrice g,
                                                    int textPrimary,
                                                    int textSecondary) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(activity, 8));
        card.setLayoutParams(lp);
        card.setRadius(dp(activity, 14));
        card.setCardElevation(dp(activity, 1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvItem = new TextView(activity);
        tvItem.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvItem.setText(g.item);
        tvItem.setTextSize(14.5f);
        tvItem.setTypeface(null, Typeface.BOLD);
        tvItem.setTextColor(textPrimary);
        topRow.addView(tvItem);

        TextView tvPrice = createBadge(activity, buildPriceLabel(g.price, g.unit), "#DBEAFE", "#1E40AF");
        LinearLayout.LayoutParams pLp = (LinearLayout.LayoutParams) tvPrice.getLayoutParams();
        pLp.setMarginStart(dp(activity, 8));
        tvPrice.setLayoutParams(pLp);
        topRow.addView(tvPrice);
        inner.addView(topRow);

        String sub = g.note.isEmpty() ? "سعر استرشادي عام" : "سعر استرشادي عام • " + g.note;
        TextView tvSub = new TextView(activity);
        tvSub.setPadding(0, dp(activity, 4), 0, 0);
        tvSub.setText(sub);
        tvSub.setTextSize(12f);
        tvSub.setTextColor(textSecondary);
        inner.addView(tvSub);

        card.addView(inner);
        return card;
    }

    private MaterialCardView createBusinessPriceCard(@NonNull Activity activity,
                                                     @NonNull BusinessPrice b,
                                                     int textPrimary,
                                                     int textSecondary) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(activity, 8));
        card.setLayoutParams(lp);
        card.setRadius(dp(activity, 14));
        card.setCardElevation(dp(activity, 1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvProd = new TextView(activity);
        tvProd.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvProd.setText(b.productName);
        tvProd.setTextSize(14.5f);
        tvProd.setTypeface(null, Typeface.BOLD);
        tvProd.setTextColor(textPrimary);
        tvProd.setMaxLines(2);
        tvProd.setEllipsize(TextUtils.TruncateAt.END);
        topRow.addView(tvProd);

        TextView tvPrice = createBadge(activity, buildPriceLabel(b.price, b.unit), "#DCFCE7", "#166534");
        LinearLayout.LayoutParams pLp = (LinearLayout.LayoutParams) tvPrice.getLayoutParams();
        pLp.setMarginStart(dp(activity, 8));
        tvPrice.setLayoutParams(pLp);
        topRow.addView(tvPrice);
        inner.addView(topRow);

        StringBuilder meta = new StringBuilder(b.bizName);
        if (b.verified) meta.append(" ✓");
        String catLabel = getCategoryLabel(b.category);
        if (!catLabel.isEmpty()) meta.append(" • ").append(catLabel);
        if (b.isOpen != null) meta.append(b.isOpen ? " • مفتوح الآن" : " • مغلق");

        TextView tvMeta = new TextView(activity);
        tvMeta.setPadding(0, dp(activity, 4), 0, 0);
        tvMeta.setText(meta.toString());
        tvMeta.setTextSize(12f);
        tvMeta.setTextColor(textSecondary);
        inner.addView(tvMeta);

        card.addView(inner);
        card.setOnClickListener(v -> showBusinessContactDialog(activity, b));
        return card;
    }

    private void showBusinessContactDialog(@NonNull Activity activity, @NonNull BusinessPrice b) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 10));
        scroll.addView(body);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(b.productName);
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        body.addView(tvTitle);

        TextView tvPriceBadge = createBadge(activity, buildPriceLabel(b.price, b.unit), "#DCFCE7", "#166534");
        LinearLayout.LayoutParams pLp = (LinearLayout.LayoutParams) tvPriceBadge.getLayoutParams();
        pLp.setMargins(0, dp(activity, 6), 0, dp(activity, 8));
        tvPriceBadge.setLayoutParams(pLp);
        body.addView(tvPriceBadge);

        addLine(activity, body, "النشاط", b.bizName + (b.verified ? "  ✓ (موثق)" : ""));
        if (!b.category.isEmpty()) addLine(activity, body, "القسم", getCategoryLabel(b.category));
        if (!b.hours.isEmpty()) addLine(activity, body, "مواعيد العمل", b.hours);
        if (!b.address.isEmpty()) addLine(activity, body, "العنوان", b.address);
        if (!b.phone.isEmpty()) addLine(activity, body, "الهاتف", b.phone);

        HorizontalScrollView hs = new HorizontalScrollView(activity);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout actRow = new LinearLayout(activity);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setPadding(0, dp(activity, 12), 0, 0);

        if (!b.phone.isEmpty()) {
            MaterialButton bCall = createActionBtn(activity, "اتصال", "#E1F5EE", "#0F6E56");
            bCall.setOnClickListener(v -> dialNumber(activity, b.phone));
            actRow.addView(bCall);
        }

        String wa = !b.whatsapp.isEmpty() ? b.whatsapp : b.phone;
        if (!wa.isEmpty()) {
            MaterialButton bWa = createActionBtn(activity, "واتساب", "#DCFCE7", "#166534");
            bWa.setOnClickListener(v -> openWhatsApp(activity, wa, b.bizName, b.productName));
            actRow.addView(bWa);
        }

        if ((b.lat != null && b.lng != null) || !b.mapsUrl.isEmpty()) {
            MaterialButton bDir = createActionBtn(activity, "الاتجاهات", "#0F6E56", "#FFFFFF");
            bDir.setOnClickListener(v -> openDirections(activity, b.lat, b.lng, b.mapsUrl));
            actRow.addView(bDir);
        }

        if (actRow.getChildCount() > 0) {
            hs.addView(actRow);
            body.addView(hs);
        }

        new AlertDialog.Builder(activity)
                .setView(scroll)
                .setNegativeButton("إغلاق", null)
                .show();
    }

    // ==================== أدوات تحليل اللغة العربية والبيانات ====================

    private static String normalizeArabic(@Nullable String input) {
        if (input == null) return "";
        String s = input.replaceAll("[\\u064B-\\u065F\\u0670\\u0640]", "");
        s = normalizeDigits(s)
                .replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ٱ', 'ا')
                .replace('ى', 'ي')
                .replace('ة', 'ه')
                .replace('ؤ', 'و')
                .replace('ئ', 'ي')
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
        return s;
    }

    private static List<String> tokenizeArabic(@Nullable String query) {
        String norm = normalizeArabic(query);
        List<String> tokens = new ArrayList<>();
        if (norm.isEmpty()) return tokens;

        String[] rawParts = norm.split("[^\\p{L}\\p{N}]+");
        Set<String> unique = new HashSet<>();
        for (String part : rawParts) {
            if (part.length() < 2) continue;
            if (STOP_WORDS.contains(part)) continue;
            if (unique.add(part)) tokens.add(part);
            if (part.startsWith("ال") && part.length() > 3) {
                String stem = part.substring(2);
                if (!STOP_WORDS.contains(stem) && unique.add(stem)) {
                    tokens.add(stem);
                }
            }
        }
        return tokens;
    }

    private static int scoreMatch(@NonNull String hay, @NonNull List<String> tokens) {
        int score = 0;
        for (String t : tokens) {
            if (hay.contains(t)) {
                score += (t.length() >= 4 ? 3 : 2);
            }
        }
        return score;
    }

    private static List<String[]> parseProducts(@Nullable Object raw) {
        List<String[]> list = new ArrayList<>();
        if (raw == null) return list;

        if (raw instanceof List) {
            List<?> rawList = (List<?>) raw;
            for (Object entry : rawList) {
                if (entry instanceof Map) {
                    Map<?, ?> map = (Map<?, ?>) entry;
                    if (Boolean.FALSE.equals(map.get("available"))) continue;
                    Object n = map.containsKey("name") ? map.get("name")
                            : (map.containsKey("title") ? map.get("title") : map.get("item"));
                    String pName = cleanStr(n);
                    if (pName.isEmpty()) continue;
                    String pPrice = formatPrice(map.get("price"));
                    String pUnit = cleanStr(map.get("unit"));
                    list.add(new String[]{pName, pPrice, pUnit});
                } else if (entry != null) {
                    addProductLine(list, String.valueOf(entry));
                }
            }
        } else if (raw instanceof String) {
            String[] lines = ((String) raw).split("\\r?\\n");
            for (String line : lines) {
                addProductLine(list, line);
            }
        }
        return list;
    }

    private static void addProductLine(List<String[]> list, String line) {
        if (line == null) return;
        String trimmed = line.trim();
        if (trimmed.isEmpty()) return;
        int idx = trimmed.indexOf('-');
        if (idx == -1) idx = trimmed.indexOf(':');
        if (idx > 0 && idx < trimmed.length() - 1) {
            list.add(new String[]{trimmed.substring(0, idx).trim(), trimmed.substring(idx + 1).trim(), ""});
        } else {
            list.add(new String[]{trimmed, "", ""});
        }
    }

    private static String buildPriceLabel(String price, String unit) {
        StringBuilder sb = new StringBuilder();
        if (price != null && !price.trim().isEmpty()) sb.append(price.trim());
        if (unit != null && !unit.trim().isEmpty()) {
            if (sb.length() > 0) sb.append(" ");
            sb.append(unit.trim());
        }
        return sb.length() == 0 ? "السعر عند الاستفسار" : sb.toString();
    }

    private static String formatPrice(@Nullable Object p) {
        if (p == null) return "";
        if (p instanceof Number) {
            double d = ((Number) p).doubleValue();
            if (!isFinite(d)) return "";
            if (Math.floor(d) == d && Math.abs(d) < 1e15) {
                return String.valueOf((long) d);
            }
            return String.format(Locale.US, "%.2f", d)
                    .replaceAll("0+$", "")
                    .replaceAll("\\.$", "");
        }
        String s = String.valueOf(p).trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    @Nullable
    private static Double parsePriceNumber(@Nullable String priceText) {
        if (priceText == null || priceText.trim().isEmpty()) return null;
        String norm = normalizeDigits(priceText);
        Matcher m = NUMBER_PATTERN.matcher(norm);
        if (!m.find()) return null;
        String num = m.group(1);
        if (num == null) return null;
        if (THOUSANDS_COMMA_PATTERN.matcher(num).matches()) {
            num = num.replace(",", "");
        } else {
            num = num.replace(",", ".");
        }
        try {
            double v = Double.parseDouble(num);
            return (isFinite(v) && v >= 0) ? v : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String normalizeDigits(@Nullable String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') {
                sb.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                sb.append((char) ('0' + (c - '\u06F0')));
            } else if (c == '\u066B') {
                sb.append('.');
            } else if (c == '\u066C') {
                sb.append(',');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    @Nullable
    private static Boolean getBooleanSafe(QueryDocumentSnapshot doc, String field) {
        Object raw = doc.get(field);
        if (raw instanceof Boolean) return (Boolean) raw;
        if (raw instanceof String) {
            String s = ((String) raw).trim();
            if ("true".equalsIgnoreCase(s)) return Boolean.TRUE;
            if ("false".equalsIgnoreCase(s)) return Boolean.FALSE;
        }
        return null;
    }

    @Nullable
    private static Double getDoubleSafe(QueryDocumentSnapshot doc, String field) {
        Object raw = doc.get(field);
        if (raw instanceof Number) {
            double v = ((Number) raw).doubleValue();
            return isFinite(v) ? v : null;
        }
        if (raw instanceof String) {
            try {
                double v = Double.parseDouble(((String) raw).trim());
                return isFinite(v) ? v : null;
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private static boolean isFinite(@Nullable Double v) {
        return v != null && !Double.isNaN(v) && !Double.isInfinite(v);
    }

    private static String getCategoryLabel(String key) {
        if (key == null || key.trim().isEmpty()) return "";
        String label = CATEGORY_LABELS.get(key.trim());
        return label != null ? label : key;
    }

    private static String cleanStr(@Nullable Object obj) {
        if (obj == null) return "";
        String s = String.valueOf(obj).trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private static String formatCairoClock(long ms) {
        SimpleDateFormat sdf = new SimpleDateFormat("h:mm a", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("Africa/Cairo"));
        return sdf.format(new Date(ms));
    }

    private static String formatCairoDateTime(long ms) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd h:mm a", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("Africa/Cairo"));
        return sdf.format(new Date(ms));
    }

    // ==================== أدوات الاتصال والواجهة ====================

    private static void dialNumber(Activity activity, String phone) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.trim())));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "لا يوجد تطبيق اتصال على هذا الجهاز", Toast.LENGTH_SHORT).show();
        }
    }

    private static void openWhatsApp(Activity activity, String rawPhone, String bizName, String productName) {
        String digits = rawPhone.replaceAll("[^0-9]", "");
        if (digits.startsWith("00")) digits = digits.substring(2);
        if (digits.startsWith("0") && digits.length() == 11) {
            digits = "2" + digits;
        } else if (digits.startsWith("1") && digits.length() == 10) {
            digits = "20" + digits;
        }
        if (digits.isEmpty()) {
            Toast.makeText(activity, "رقم واتساب غير صالح", Toast.LENGTH_SHORT).show();
            return;
        }
        String msg = "السلام عليكم، بخصوص سعر (" + productName + ") عند " + bizName + " (من تطبيق شبرامنت لايف)";
        String encoded;
        try {
            encoded = URLEncoder.encode(msg, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            encoded = "";
        }
        String url = "https://wa.me/" + digits + (encoded.isEmpty() ? "" : "?text=" + encoded);
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "تعذر فتح واتساب على هذا الجهاز", Toast.LENGTH_SHORT).show();
        }
    }

    private static void openDirections(Activity activity,
                                       @Nullable Double lat, @Nullable Double lng, String mapsUrl) {
        try {
            if (lat != null && lng != null) {
                Uri navUri = Uri.parse("google.navigation:q=" + lat + "," + lng);
                Intent mapIntent = new Intent(Intent.ACTION_VIEW, navUri);
                mapIntent.setPackage("com.google.android.apps.maps");
                if (mapIntent.resolveActivity(activity.getPackageManager()) != null) {
                    activity.startActivity(mapIntent);
                } else {
                    activity.startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + lat + "," + lng)));
                }
            } else if (!mapsUrl.isEmpty()) {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)));
            }
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "لا يوجد تطبيق خرائط أو متصفح", Toast.LENGTH_SHORT).show();
        }
    }

    private static void addLine(Activity activity, LinearLayout parent, String label, String value) {
        TextView tvL = new TextView(activity);
        tvL.setPadding(0, dp(activity, 6), 0, dp(activity, 1));
        tvL.setText(label);
        tvL.setTextSize(12f);
        tvL.setTypeface(null, Typeface.BOLD);
        tvL.setTextColor(Color.parseColor("#0F6E56"));
        parent.addView(tvL);

        TextView tvV = new TextView(activity);
        tvV.setText(value);
        tvV.setTextSize(14f);
        tvV.setTextIsSelectable(true);
        parent.addView(tvV);
    }

    private static MaterialButton createChipButton(Activity activity, String text) {
        MaterialButton btn = new MaterialButton(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(activity, 36));
        lp.setMarginEnd(dp(activity, 6));
        btn.setLayoutParams(lp);
        btn.setText(text);
        btn.setTextSize(12f);
        btn.setCornerRadius(dp(activity, 12));
        btn.setElevation(0f);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setPadding(dp(activity, 12), 0, dp(activity, 12), 0);
        return btn;
    }

    private static MaterialButton createActionBtn(Activity activity, String text, String bgHex, String textHex) {
        MaterialButton btn = createChipButton(activity, text);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(bgHex)));
        return btn;
    }

    private static TextView createBadge(Activity activity, String text, String bgHex, String textHex) {
        TextView tv = new TextView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tv.setLayoutParams(lp);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(Color.parseColor(textHex));
        tv.setPadding(dp(activity, 8), dp(activity, 3), dp(activity, 8), dp(activity, 3));
        tv.setBackground(createPillBg(activity, bgHex, 10));
        return tv;
    }

    private static GradientDrawable createPillBg(Activity activity, String colorHex, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(colorHex));
        gd.setCornerRadius(dp(activity, radiusDp));
        return gd;
    }

    private static boolean isDarkMode(Activity activity) {
        int mode = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int resolveThemeColor(Activity activity, int attrResId, int fallback) {
        TypedValue tv = new TypedValue();
        if (activity.getTheme().resolveAttribute(attrResId, tv, true)) {
            return tv.data;
        }
        return fallback;
    }

    @Nullable
    private Activity getActivity() {
        return activityRef != null ? activityRef.get() : null;
    }

    private static boolean isAlive(@Nullable Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
