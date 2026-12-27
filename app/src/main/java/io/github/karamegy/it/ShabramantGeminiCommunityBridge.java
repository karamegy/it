package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * جسر الذكاء الاصطناعي لربط Gemini بجميع أقسام المجتمع الخدمي الـ 8 والجروب العام:
 * - يقوم بمزامنة وتخزين ملخص حي من الـ 8 أقسام + الجروب العام في الخلفية عند تشغيل التطبيق
 * - يبحث ذكياً بالعامية المصرية (مع توحيد الهمزات والتاء المربوطة) داخل كل محتويات الأقسام الـ 8
 * - يحقن السياق المطابق لـ Gemini ويُظهر بطاقات تفاعلية مباشرة في نتائج البحث + رد صوتي ذكي
 */
public final class ShabramantGeminiCommunityBridge {

    public interface MatchCallbacks {
        void onOpenModule(@NonNull String moduleKey);
        void onCallPhone(@NonNull String phone);
        void onOpenPrivateChat(@NonNull String roomKey, @NonNull String ownerUid, @NonNull String title);
    }

    public static final class CommunityMatch {
        public final String moduleKey;
        public final String moduleLabel;
        public final String accentHex;
        public final String id;
        public final String title;
        public final String subtitle;
        public final String badge;
        public final String phone;
        public final String ownerUid;
        public final int score;

        CommunityMatch(String moduleKey, String moduleLabel, String accentHex, String id,
                       String title, String subtitle, String badge, String phone, String ownerUid, int score) {
            this.moduleKey = moduleKey;
            this.moduleLabel = moduleLabel;
            this.accentHex = accentHex;
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.badge = badge;
            this.phone = phone;
            this.ownerUid = ownerUid;
            this.score = score;
        }
    }

    public static final class SearchBundle {
        public final List<CommunityMatch> matches;
        public final String contextSummaryForGemini;
        public final String syntheticReplyAr;

        SearchBundle(List<CommunityMatch> matches, String contextSummaryForGemini, String syntheticReplyAr) {
            this.matches = matches;
            this.contextSummaryForGemini = contextSummaryForGemini;
            this.syntheticReplyAr = syntheticReplyAr;
        }

        public boolean hasMatches() {
            return matches != null && !matches.isEmpty();
        }
    }

    private static final String[][] ALL_SOURCES = {
            {ShabramantCommunityCoreHelper.COL_USED_MARKET, "used_market", "سوق المستعمل", "#0F6E56"},
            {ShabramantCommunityCoreHelper.COL_CLINIC_QUEUES, "clinic_queue", "دور العيادات", "#0284C7"},
            {ShabramantCommunityCoreHelper.COL_LOCAL_JOBS, "local_jobs", "وظائف البلد", "#7C3AED"},
            {ShabramantCommunityCoreHelper.COL_CHARITY_BANK, "charity_bank", "بنك الخير والدم", "#DC2626"},
            {ShabramantCommunityCoreHelper.COL_LOST_FOUND, "lost_found", "المفقودات", "#D97706"},
            {ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, "unified_delivery", "كابتن دليفري", "#059669"},
            {ShabramantCommunityCoreHelper.COL_EDU_HUB, "edu_hub", "الطلاب والسناتر", "#2563EB"},
            {ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, "carpool_rides", "المشاوير التشاركية", "#4F46E5"},
            {"community_public_group", "public_group", "الجروب العام", "#0D9488"}
    };

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "في", "فى", "من", "الي", "الى", "على", "علي", "عن", "هل", "هو", "هي", "ما", "ايه",
            "عايز", "عاوز", "محتاج", "محتاجه", "فين", "بكام", "لو", "سمحت", "ممكن", "حد", "عنده",
            "عندك", "تطبيق", "شبرامنت", "البلد", "دلوقتي", "النهارده", "اليوم", "جديد", "قريب"
    ));

    private ShabramantGeminiCommunityBridge() {}

    /** مزامنة صامتة في الخلفية لجميع الأقسام الـ 8 والجروب العام ليكون لدى Gemini أحدث البيانات دائماً */
    public static void prefetchAllCollectionsAsync(@NonNull Context ctx) {
        SharedPreferences prefs = ctx.getApplicationContext()
                .getSharedPreferences(ShabramantCommunityCoreHelper.CACHE_PREFS, Context.MODE_PRIVATE);
        for (String[] src : ALL_SOURCES) {
            ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, src[0], items -> {
                // يتم التحديث تلقائياً في الكاش المحلي بواسطة fetchCollectionFromCloud
            });
        }
    }

    /** البحث الذكي في الـ 8 أقسام والجروب العام بالعامية المصرية لبناء سياق Gemini وبطاقات النتائج */
    @NonNull
    public static SearchBundle searchCommunityEcosystem(@NonNull Context ctx, @NonNull String rawQuery) {
        String normQuery = normalizeArabic(rawQuery);
        if (normQuery.length() < 2) {
            return new SearchBundle(Collections.emptyList(), "", "");
        }

        List<String> tokens = tokenize(normQuery);
        Set<String> intentModules = detectModuleIntents(normQuery);

        SharedPreferences prefs = ctx.getApplicationContext()
                .getSharedPreferences(ShabramantCommunityCoreHelper.CACHE_PREFS, Context.MODE_PRIVATE);

        List<CommunityMatch> matches = new ArrayList<>();
        for (String[] src : ALL_SOURCES) {
            String col = src[0];
            String modKey = src[1];
            String modLabel = src[2];
            String accent = src[3];
            boolean moduleBoost = intentModules.contains(modKey);

            List<JSONObject> items = ShabramantCommunityCoreHelper.loadCachedCollection(prefs, col);
            for (JSONObject o : items) {
                String status = o.optString("status", "approved");
                if ("rejected".equals(status) || "pending".equals(status)) continue;

                String searchable = buildSearchableBlob(o, modKey);
                String normBlob = normalizeArabic(searchable);
                int score = 0;
                if (normBlob.contains(normQuery)) score += 12;
                int tokenHits = 0;
                for (String t : tokens) {
                    if (t.length() >= 2 && normBlob.contains(t)) {
                        score += (t.length() >= 4 ? 5 : 3);
                        tokenHits++;
                    }
                }
                if (moduleBoost) {
                    score += (tokenHits > 0 ? 6 : 3);
                }
                if (score >= 3 && (tokenHits > 0 || moduleBoost)) {
                    matches.add(toMatch(o, modKey, modLabel, accent, score));
                }
            }
        }

        Collections.sort(matches, (a, b) -> Integer.compare(b.score, a.score));
        if (matches.size() > 8) {
            matches = new ArrayList<>(matches.subList(0, 8));
        }

        if (matches.isEmpty()) {
            // حتى لو لم توجد عناصر منشورة بعد، إذا سأل عن أحد الأقسام الثمانية نُشير له بالقسم مباشرة
            if (!intentModules.isEmpty()) {
                String firstMod = intentModules.iterator().next();
                String[] meta = findMeta(firstMod);
                if (meta != null) {
                    CommunityMatch guideCard = new CommunityMatch(
                            meta[1], meta[2], meta[3], "open_" + meta[1],
                            "قسم " + meta[2] + " متاح الآن داخل التطبيق",
                            "لا توجد عناصر مطابقة منشورة حالياً — افتح القسم لتصفح الكل أو إضافة أول منشور",
                            "افتح القسم", "", "", 5);
                    List<CommunityMatch> single = Collections.singletonList(guideCard);
                    String synth = "قسم «" + meta[2] + "» موجود ومتاح الآن في شبرامنت لايف، يمكنك فتحه مباشرة من البطاقة بالأسفل.";
                    return new SearchBundle(single, "الأقسام المتاحة في التطبيق تشمل: " + meta[2], synth);
                }
            }
            return new SearchBundle(Collections.emptyList(), "", "");
        }

        StringBuilder ctxSb = new StringBuilder("بيانات حية من أقسام مجتمع شبرامنت داخل التطبيق: ");
        StringBuilder replySb = new StringBuilder("لقيتلك في أقسام مجتمع شبرامنت " + matches.size() + " نتيجة مطابقة:\n");
        for (int i = 0; i < Math.min(matches.size(), 4); i++) {
            CommunityMatch m = matches.get(i);
            ctxSb.append("[").append(m.moduleLabel).append(": ").append(m.title);
            if (!m.badge.isEmpty()) ctxSb.append(" (").append(m.badge).append(")");
            if (!m.subtitle.isEmpty()) ctxSb.append(" - ").append(m.subtitle);
            ctxSb.append("] ");

            replySb.append("• ").append(m.moduleLabel).append(": ").append(m.title);
            if (!m.badge.isEmpty()) replySb.append(" (").append(m.badge).append(")");
            replySb.append("\n");
        }
        return new SearchBundle(matches, ctxSb.toString().trim(), replySb.toString().trim());
    }

    /** عرض بطاقات نتائج Gemini من الأقسام الـ 8 والجروب العام مباشرة في نتائج الصفحة الرئيسية */
    public static void renderGeminiCommunityMatches(@NonNull AppCompatActivity act,
                                                    @NonNull LinearLayout container,
                                                    @NonNull List<CommunityMatch> matches,
                                                    @NonNull MatchCallbacks cb) {
        if (matches.isEmpty() || act.isFinishing() || act.isDestroyed()) return;

        MaterialCardView outer = new MaterialCardView(act);
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        oLp.bottomMargin = ShabramantModelsAndUtils.dp(act, 10);
        outer.setLayoutParams(oLp);
        outer.setRadius(ShabramantModelsAndUtils.dp(act, 18));
        outer.setCardElevation(ShabramantModelsAndUtils.dp(act, 1));
        ShabramantModelsAndUtils.applyCardTheme(act, outer);

        LinearLayout inner = new LinearLayout(act);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(ShabramantModelsAndUtils.dp(act, 12), ShabramantModelsAndUtils.dp(act, 10),
                ShabramantModelsAndUtils.dp(act, 12), ShabramantModelsAndUtils.dp(act, 10));

        TextView tvHead = new TextView(act);
        tvHead.setText("✦ نتائج Gemini من أقسام المجتمع الـ 8 والجروب العام (" + matches.size() + ")");
        tvHead.setTextSize(13.5f);
        tvHead.setTypeface(null, Typeface.BOLD);
        tvHead.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(act));
        tvHead.setPadding(0, 0, 0, ShabramantModelsAndUtils.dp(act, 8));
        inner.addView(tvHead);

        for (CommunityMatch m : matches) {
            MaterialCardView rowCard = new MaterialCardView(act);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = ShabramantModelsAndUtils.dp(act, 8);
            rowCard.setLayoutParams(rLp);
            rowCard.setRadius(ShabramantModelsAndUtils.dp(act, 14));
            rowCard.setCardElevation(0f);
            ShabramantModelsAndUtils.applyCardTheme(act, rowCard);

            LinearLayout box = new LinearLayout(act);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(ShabramantModelsAndUtils.dp(act, 10), ShabramantModelsAndUtils.dp(act, 8),
                    ShabramantModelsAndUtils.dp(act, 10), ShabramantModelsAndUtils.dp(act, 8));

            LinearLayout top = new LinearLayout(act);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(ShabramantModelsAndUtils.createBadgeView(act, m.moduleLabel, m.accentHex, "#FFFFFF"));
            if (!m.badge.isEmpty()) {
                top.addView(ShabramantModelsAndUtils.createBadgeView(act, m.badge, "#E1F5EE", "#0F6E56"));
            }
            box.addView(top);

            TextView tvT = new TextView(act);
            tvT.setText(m.title);
            tvT.setTextSize(14f);
            tvT.setTypeface(null, Typeface.BOLD);
            tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(act));
            tvT.setPadding(0, ShabramantModelsAndUtils.dp(act, 4), 0, 0);
            box.addView(tvT);

            if (!m.subtitle.isEmpty()) {
                TextView tvS = new TextView(act);
                tvS.setText(m.subtitle);
                tvS.setTextSize(12f);
                tvS.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(act));
                tvS.setPadding(0, ShabramantModelsAndUtils.dp(act, 2), 0, ShabramantModelsAndUtils.dp(act, 6));
                box.addView(tvS);
            }

            LinearLayout acts = new LinearLayout(act);
            acts.setOrientation(LinearLayout.HORIZONTAL);
            MaterialButton bOpen = ShabramantModelsAndUtils.createActionButton(act, "افتح " + m.moduleLabel, m.accentHex, "#FFFFFF");
            bOpen.setOnClickListener(v -> cb.onOpenModule(m.moduleKey));
            acts.addView(bOpen);

            if (!m.phone.isEmpty()) {
                MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(act, "اتصال", "#0F6E56", "#FFFFFF");
                bCall.setOnClickListener(v -> cb.onCallPhone(m.phone));
                acts.addView(bCall);
            }
            if (!m.ownerUid.isEmpty() && !m.id.startsWith("open_")) {
                MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(act, "شات خاص", "#1E40AF", "#FFFFFF");
                bChat.setOnClickListener(v -> cb.onOpenPrivateChat(m.moduleKey + "_" + m.id, m.ownerUid, m.title));
                acts.addView(bChat);
            }
            box.addView(acts);

            rowCard.addView(box);
            inner.addView(rowCard);
        }

        outer.addView(inner);
        container.addView(outer, 0);
    }

    private static CommunityMatch toMatch(JSONObject o, String modKey, String modLabel, String accent, int score) {
        String id = o.optString("id");
        String title = o.optString("title");
        if (title.isEmpty()) title = o.optString("text", modLabel);
        if (title.length() > 75) title = title.substring(0, 72) + "...";
        String phone = o.optString("phone");
        String ownerUid = o.optString("ownerUid");
        String badge = "";
        String sub = "";

        switch (modKey) {
            case "used_market":
                String price = o.optString("price");
                badge = price.isEmpty() ? "مقايضة" : price + " جنيه";
                sub = joinNonEmpty(" • ", o.optString("category"), o.optString("condition"), o.optString("area"));
                break;
            case "clinic_queue":
                badge = "الدور الحالي #" + o.optInt("currentNumber", 0) + " / " + o.optInt("lastTicket", 0);
                sub = joinNonEmpty(" • ", o.optString("specialty"), o.optString("address"), o.optString("hours"));
                break;
            case "local_jobs":
                badge = o.optString("salary").isEmpty() ? o.optString("shift") : o.optString("salary");
                sub = joinNonEmpty(" • ", o.optString("employer"), o.optString("category"), o.optString("area"));
                break;
            case "charity_bank":
                if ("blood_donor".equals(o.optString("entryType"))) {
                    badge = "فصيلة " + o.optString("bloodType");
                    sub = joinNonEmpty(" • ", "متبرع بالدم", o.optString("area"));
                } else {
                    badge = o.optString("category", "تكافل وخير");
                    sub = joinNonEmpty(" • ", o.optString("description"), o.optString("area"));
                }
                break;
            case "lost_found":
                badge = "closed".equals(o.optString("status")) ? "تم التسليم ✓" : o.optString("kind", "مفقود");
                sub = joinNonEmpty(" • ", o.optString("category"), o.optString("place"));
                break;
            case "unified_delivery":
                if ("rider_profile".equals(o.optString("entryType"))) {
                    badge = "كابتن " + o.optString("vehicle");
                    sub = o.optString("area");
                } else {
                    badge = "توصيل " + o.optString("deliveryFee", "20") + " ج";
                    sub = joinNonEmpty(" • ", o.optString("address"), o.optString("stops"));
                }
                break;
            case "edu_hub":
                badge = o.optString("stage");
                sub = joinNonEmpty(" • ", o.optString("subject"), o.optString("schedule"), o.optString("place"));
                break;
            case "carpool_rides":
                badge = "متاح " + o.optInt("availableSeats", 0) + " مقاعد";
                sub = joinNonEmpty(" • ", o.optString("departureTime"), o.optString("pickupPoint"), o.optString("carInfo"));
                break;
            default:
                badge = o.optString("topic", "الجروب العام");
                String sharedProd = o.optString("sharedProductName");
                sub = !sharedProd.isEmpty()
                        ? ("منتج مشارك: " + sharedProd + " • " + o.optString("sharedBizName"))
                        : o.optString("ownerName");
                break;
        }
        return new CommunityMatch(modKey, modLabel, accent, id, title, sub, badge, phone, ownerUid, score);
    }

    private static String buildSearchableBlob(JSONObject o, String modKey) {
        return o.optString("title") + " " + o.optString("text") + " "
                + o.optString("description") + " " + o.optString("category") + " "
                + o.optString("specialty") + " " + o.optString("employer") + " "
                + o.optString("bloodType") + " " + o.optString("place") + " "
                + o.optString("area") + " " + o.optString("address") + " "
                + o.optString("stops") + " " + o.optString("vehicle") + " "
                + o.optString("stage") + " " + o.optString("subject") + " "
                + o.optString("destination") + " " + o.optString("pickupPoint") + " "
                + o.optString("sharedProductName") + " " + o.optString("sharedBizName") + " "
                + o.optString("topic") + " " + modKey;
    }

    private static Set<String> detectModuleIntents(String q) {
        Set<String> out = new HashSet<>();
        if (containsAny(q, "مستعمل", "مقايض", "للبيع", "ثلاج", "غسال", "موبايل مستعمل", "اثاث", "عفش", "شقه للايجار", "سوق الجيران")) {
            out.add("used_market");
        }
        if (containsAny(q, "حجز دور", "رقم دور", "رقم كشف", "طابور", "عياد", "دكتور", "كشف", "معمل")) {
            out.add("clinic_queue");
        }
        if (containsAny(q, "وظيف", "وظايف", "شغل", "توظيف", "كاشير", "مطلوب للعمل", "راتب", "مرتب")) {
            out.add("local_jobs");
        }
        if (containsAny(q, "فصيل", "تبرع", "دم", "بنك الخير", "تكافل", "صدق", "o+", "a+", "b+", "ab+", "o-", "a-", "b-")) {
            out.add("charity_bank");
        }
        if (containsAny(q, "مفقود", "ضاع", "ضايع", "لقيت", "بطاقه ضايع", "مفاتيح", "موجودات")) {
            out.add("lost_found");
        }
        if (containsAny(q, "كابتن", "دليفري", "توصيل طلب", "سله طلب", "موتوسيكل توصيل")) {
            out.add("unified_delivery");
        }
        if (containsAny(q, "سنتر", "سناتر", "درس", "دروس", "مدرس", "مذكر", "ثانوي", "اعدادي", "ابتدائي", "امتحان")) {
            out.add("edu_hub");
        }
        if (containsAny(q, "مشوار", "مشاوير", "كاربول", "مقعد", "رايح الهرم", "رايح اكتوبر", "رايح الجيزه", "رايح الرمايه", "عربيه رايحه")) {
            out.add("carpool_rides");
        }
        if (containsAny(q, "جروب", "منشور", "بوست", "حالات", "ستوري الجيران", "منتدي", "كلام الناس")) {
            out.add("public_group");
        }
        return out;
    }

    private static String[] findMeta(String modKey) {
        for (String[] s : ALL_SOURCES) {
            if (s[1].equals(modKey)) return s;
        }
        return null;
    }

    private static boolean containsAny(String text, String... terms) {
        for (String t : terms) {
            if (text.contains(normalizeArabic(t))) return true;
        }
        return false;
    }

    private static List<String> tokenize(String norm) {
        String[] parts = norm.split("[^\\p{L}\\p{N}+\\-]+");
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            if (p.length() >= 2 && !STOP_WORDS.contains(p)) out.add(p);
        }
        return out;
    }

    private static String normalizeArabic(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[\\u064B-\\u065F\\u0670]", "")
                .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
                .replace('ة', 'ه').replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي')
                .trim();
    }

    private static String joinNonEmpty(String sep, String... vals) {
        StringBuilder sb = new StringBuilder();
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(v.trim());
            }
        }
        return sb.toString();
    }
}
