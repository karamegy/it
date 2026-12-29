package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * مركز التحكم الفوري في ميزات وأقسام التطبيق وحالة المرافق (يتحكم فيه الأدمن بالكامل مع حفظ محلي وسحابي).
 */
public final class ShabramantFeatureControls {

    public static final String PREFS = "shabramant_admin_feature_controls";
    public static final String FLAG_PRIVATE_CHAT = "enable_private_chat";
    public static final String FLAG_FLASH_DEALS = "enable_flash_deals";
    public static final String FLAG_COUPONS = "enable_coupons";
    public static final String FLAG_LIVE_UTILITIES = "enable_live_utilities";
    public static final String FLAG_TRANSPORT_GUIDE = "enable_transport_guide";
    public static final String FLAG_ARTISAN_DISPATCH = "enable_artisan_dispatch";
    public static final String FLAG_ON_DUTY_CARD = "enable_on_duty_card";
    public static final String FLAG_NEARBY_ALERTS = "enable_nearby_alerts";
    public static final String FLAG_USED_MARKET = "enable_used_market";
    public static final String FLAG_CLINIC_QUEUE = "enable_clinic_queue";
    public static final String FLAG_LOCAL_JOBS = "enable_local_jobs";
    public static final String FLAG_CHARITY_BANK = "enable_charity_bank";
    public static final String FLAG_LOST_FOUND_MAP = "enable_lost_found_map";
    public static final String FLAG_UNIFIED_DELIVERY = "enable_unified_delivery";
    public static final String FLAG_EDU_HUB = "enable_edu_hub";
    public static final String FLAG_CARPOOL_RIDES = "enable_carpool_rides";
    public static final String FLAG_PUBLIC_GROUP = "enable_public_group";
    public static final String FLAG_KARAM_AI = "enable_karam_ai";
    public static final String FLAG_VERIFIED_ONLY_PUBLISH = "require_verified_publish";

    public static final String UTIL_ELECTRICITY = "util_electricity";
    public static final String UTIL_WATER = "util_water";
    public static final String UTIL_GAS = "util_gas";
    public static final String UTIL_ROADS = "util_roads";
    public static final String UTIL_NOTE = "util_note";

    public static final String BROADCAST_ENABLED = "broadcast_enabled";
    public static final String BROADCAST_TITLE = "broadcast_title";
    public static final String BROADCAST_BODY = "broadcast_body";
    public static final String BROADCAST_STYLE = "broadcast_style"; // emerald | amber | crimson | royal

    public static final String[][] FEATURE_TOGGLES = {
            {FLAG_VERIFIED_ONLY_PUBLISH, "قصر النشر على الأشخاص الموثّقين فقط ✓", "منع أي عضو غير موثّق من النشر أو التعليق أو رفع الصور في التطبيق"},
            {FLAG_KARAM_AI, "كرم AI الشامل (فيديوهات • بحث • صور وفيديو AI) ✦", "تطبيق كرم AI الكامل لأهالي شبرامنت: فيديوهات يوتيوب، بحث حي، توليد صور وفيديو، ومعلومات شاملة"},
            {FLAG_PRIVATE_CHAT, "الشات الخاص بين المشتري والبائع", "تفعيل أو إيقاف المحادثات الخاصة داخل البروفايل"},
            {FLAG_PUBLIC_GROUP, "الجروب العام وحالات أهالي شبرامنت", "منشورات وصور وحالات ومشاركة المنتجات في الجروب العام"},
            {FLAG_FLASH_DEALS, "ستوري عروض اليوم (24 ساعة)", "شريط العروض السريعة في واجهة التطبيق"},
            {FLAG_COUPONS, "كوبونات الخصم الرقمية (QR)", "عرض وإنشاء كوبونات الخصم للمحلات"},
            {FLAG_LIVE_UTILITIES, "مؤشر حالة المرافق الحي", "شريط الكهرباء والمياه والغاز والطرق"},
            {FLAG_TRANSPORT_GUIDE, "دليل المواصلات والتسعيرة", "عرض خطوط الميكروباص والأجرة الرسمية"},
            {FLAG_ARTISAN_DISPATCH, "نداء أقرب صنايعي متاح", "إتاحة طلب فني أو صنايعي فوري"},
            {FLAG_ON_DUTY_CARD, "بطاقة النوبتجية والمتاح الآن", "إبراز الصيدليات والعيادات المفتوحة حالياً"},
            {FLAG_NEARBY_ALERTS, "التنبيهات الجغرافية القريبة", "تنبيه المستخدم بالبلاغات القريبة من موقعه"},
            {FLAG_USED_MARKET, "سوق جيران شبرامنت للمستعمل والمقايضة", "بيع وتبديل المستعمل بالصور والشات الخاص"},
            {FLAG_CLINIC_QUEUE, "حجز دور العيادات والمعامل أونلاين", "نظام رقم الكشف الفوري وإدارة طابور العيادات"},
            {FLAG_LOCAL_JOBS, "بوابة التوظيف وفرص العمل المحلية", "إعلانات الوظائف والتقديم الفوري داخل شبرامنت"},
            {FLAG_CHARITY_BANK, "بنك الخير والتكافل والتبرع بالدم", "دليل متبرعي فصائل الدم وركن التكافل بإشراف الإدارة"},
            {FLAG_LOST_FOUND_MAP, "دليل المفقودات والموجودات بالصورة والخريطة", "نشر المفقودات بالصورة وإحداثيات الموقع GPS"},
            {FLAG_UNIFIED_DELIVERY, "مجمع الطلبات والتوصيل الموحّد (كابتن شبرامنت)", "سلة طلبات متعددة المحلات ومتابعة الكباتن"},
            {FLAG_EDU_HUB, "ركن الطلاب والسناتر والمذكرات التعليمية", "جداول المدرسين والسناتر والمذكرات المجانية"},
            {FLAG_CARPOOL_RIDES, "المشاوير التشاركية (الهرم / أكتوبر / الجيزة)", "مشاركة المقاعد الفاضية للمشاوير اليومية"}
    };

    private static final String COLLECTION = "app_feature_flags";
    private static final String DOC_ID = "shabramant_controls";

    private ShabramantFeatureControls() {}

    private static SharedPreferences prefs(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(@NonNull Context ctx, @NonNull String flagKey) {
        return prefs(ctx).getBoolean(flagKey, true);
    }

    public static String getUtilityOverride(@NonNull Context ctx, @NonNull String utilKey) {
        return prefs(ctx).getString(utilKey, "auto");
    }

    public static String getUtilityNote(@NonNull Context ctx) {
        return prefs(ctx).getString(UTIL_NOTE, "");
    }

    public static boolean isBroadcastEnabled(@NonNull Context ctx) {
        return prefs(ctx).getBoolean(BROADCAST_ENABLED, false)
                && !getBroadcastBody(ctx).isEmpty();
    }

    public static String getBroadcastTitle(@NonNull Context ctx) {
        return prefs(ctx).getString(BROADCAST_TITLE, "تنويه هام من إدارة شبرامنت لايف");
    }

    public static String getBroadcastBody(@NonNull Context ctx) {
        return prefs(ctx).getString(BROADCAST_BODY, "").trim();
    }

    public static String getBroadcastStyle(@NonNull Context ctx) {
        return prefs(ctx).getString(BROADCAST_STYLE, "emerald");
    }

    public static void setBroadcastBanner(@NonNull Context ctx,
                                          boolean enabled,
                                          @NonNull String title,
                                          @NonNull String body,
                                          @NonNull String style,
                                          Runnable onSynced) {
        prefs(ctx).edit()
                .putBoolean(BROADCAST_ENABLED, enabled)
                .putString(BROADCAST_TITLE, title.trim())
                .putString(BROADCAST_BODY, body.trim())
                .putString(BROADCAST_STYLE, style)
                .apply();
        syncToCloud(ctx, onSynced);
    }

    public static void setAllFlags(@NonNull Context ctx, boolean enabled, Runnable onSynced) {
        SharedPreferences.Editor ed = prefs(ctx).edit();
        for (String[] item : FEATURE_TOGGLES) {
            if (FLAG_VERIFIED_ONLY_PUBLISH.equals(item[0])) continue;
            ed.putBoolean(item[0], enabled);
        }
        ed.apply();
        syncToCloud(ctx, onSynced);
    }

    public static void setFlag(@NonNull Context ctx, @NonNull String flagKey, boolean enabled, Runnable onSynced) {
        prefs(ctx).edit().putBoolean(flagKey, enabled).apply();
        syncToCloud(ctx, onSynced);
    }

    public static void setUtilityStatus(@NonNull Context ctx,
                                        @NonNull String electricity,
                                        @NonNull String water,
                                        @NonNull String gas,
                                        @NonNull String roads,
                                        @NonNull String note,
                                        Runnable onSynced) {
        prefs(ctx).edit()
                .putString(UTIL_ELECTRICITY, electricity)
                .putString(UTIL_WATER, water)
                .putString(UTIL_GAS, gas)
                .putString(UTIL_ROADS, roads)
                .putString(UTIL_NOTE, note.trim())
                .apply();
        syncToCloud(ctx, onSynced);
    }

    public static void fetchFromCloud(@NonNull Context ctx, Runnable onUpdated) {
        try {
            FirebaseFirestore.getInstance()
                    .collection(COLLECTION)
                    .document(DOC_ID)
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (doc != null && doc.exists()) {
                            SharedPreferences.Editor ed = prefs(ctx).edit();
                            for (String[] item : FEATURE_TOGGLES) {
                                Boolean b = doc.getBoolean(item[0]);
                                if (b != null) ed.putBoolean(item[0], b);
                            }
                            putStrIfPresent(ed, UTIL_ELECTRICITY, doc.getString(UTIL_ELECTRICITY));
                            putStrIfPresent(ed, UTIL_WATER, doc.getString(UTIL_WATER));
                            putStrIfPresent(ed, UTIL_GAS, doc.getString(UTIL_GAS));
                            putStrIfPresent(ed, UTIL_ROADS, doc.getString(UTIL_ROADS));
                            String note = doc.getString(UTIL_NOTE);
                            if (note != null) ed.putString(UTIL_NOTE, note);
                            Boolean bOn = doc.getBoolean(BROADCAST_ENABLED);
                            if (bOn != null) ed.putBoolean(BROADCAST_ENABLED, bOn);
                            String bTitle = doc.getString(BROADCAST_TITLE);
                            if (bTitle != null) ed.putString(BROADCAST_TITLE, bTitle);
                            String bBody = doc.getString(BROADCAST_BODY);
                            if (bBody != null) ed.putString(BROADCAST_BODY, bBody);
                            putStrIfPresent(ed, BROADCAST_STYLE, doc.getString(BROADCAST_STYLE));
                            ed.apply();
                            if (onUpdated != null) onUpdated.run();
                        }
                    })
                    .addOnFailureListener(e -> {
                        // استمرار بالإعدادات المحلية المحفوظة دون أي أخطاء
                    });
        } catch (Throwable ignored) {
        }
    }

    private static void syncToCloud(@NonNull Context ctx, Runnable onSynced) {
        try {
            SharedPreferences p = prefs(ctx);
            Map<String, Object> data = new HashMap<>();
            for (String[] item : FEATURE_TOGGLES) {
                data.put(item[0], p.getBoolean(item[0], true));
            }
            data.put(UTIL_ELECTRICITY, p.getString(UTIL_ELECTRICITY, "auto"));
            data.put(UTIL_WATER, p.getString(UTIL_WATER, "auto"));
            data.put(UTIL_GAS, p.getString(UTIL_GAS, "auto"));
            data.put(UTIL_ROADS, p.getString(UTIL_ROADS, "auto"));
            data.put(UTIL_NOTE, p.getString(UTIL_NOTE, ""));
            data.put(BROADCAST_ENABLED, p.getBoolean(BROADCAST_ENABLED, false));
            data.put(BROADCAST_TITLE, p.getString(BROADCAST_TITLE, ""));
            data.put(BROADCAST_BODY, p.getString(BROADCAST_BODY, ""));
            data.put(BROADCAST_STYLE, p.getString(BROADCAST_STYLE, "emerald"));
            data.put("updatedAtMs", System.currentTimeMillis());

            FirebaseFirestore.getInstance()
                    .collection(COLLECTION)
                    .document(DOC_ID)
                    .set(data)
                    .addOnSuccessListener(u -> {
                        if (onSynced != null) onSynced.run();
                    })
                    .addOnFailureListener(e -> {
                        if (onSynced != null) onSynced.run();
                    });
        } catch (Throwable ignored) {
            if (onSynced != null) onSynced.run();
        }
    }

    private static void putStrIfPresent(SharedPreferences.Editor ed, String key, String val) {
        if (val != null && !val.trim().isEmpty()) {
            ed.putString(key, val.trim());
        }
    }
}
