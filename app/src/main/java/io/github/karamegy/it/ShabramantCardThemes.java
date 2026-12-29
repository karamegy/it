package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * محرك ثيمات ومظاهر كروت الأنشطة التجارية VIP في شبرامنت لايف.
 * يتيح للإدارة ترقية كروت الأنشطة الممولة والمشتركة بمناظر طبيعية ومستقبلية مرسومة بـ Canvas
 * بدقة متناهية بدون زيادة حجم التطبيق.
 */
public final class ShabramantCardThemes {

    public static final String THEME_STANDARD = "standard";
    public static final String THEME_NILE_NATURE = "nile_nature";
    public static final String THEME_GOLDEN_SUNSET = "golden_sunset";
    public static final String THEME_AURORA_CYBER = "aurora_cyber";
    public static final String THEME_OCEAN_BREEZE = "ocean_breeze";
    public static final String THEME_EMERALD_ROYAL = "emerald_royal";
    public static final String THEME_ROYAL_OBSIDIAN = "royal_obsidian";
    public static final String THEME_ROSE_GARDEN = "rose_garden";

    private static final String PREFS_NAME = "shabramant_vip_card_themes";
    private static final long OPTIMISTIC_TTL_MS = 45_000L;

    public interface OnThemeSelectedListener {
        void onThemeSelected(@NonNull ThemeSpec selected);
    }

    public static final class ThemeSpec {
        public final String key;
        public final String titleAr;
        public final String subtitleAr;
        public final String badgeLabel;
        public final int strokeColor;
        public final int accentColor;
        public final String chipBgHex;
        public final String chipTextHex;

        public ThemeSpec(String key, String titleAr, String subtitleAr, String badgeLabel,
                         int strokeColor, int accentColor, String chipBgHex, String chipTextHex) {
            this.key = key;
            this.titleAr = titleAr;
            this.subtitleAr = subtitleAr;
            this.badgeLabel = badgeLabel;
            this.strokeColor = strokeColor;
            this.accentColor = accentColor;
            this.chipBgHex = chipBgHex;
            this.chipTextHex = chipTextHex;
        }

        public boolean isCustom() {
            return !THEME_STANDARD.equals(key);
        }
    }

    private static final Map<String, ThemeSpec> REGISTRY = new LinkedHashMap<>();
    private static final List<ThemeSpec> ORDERED_LIST = new ArrayList<>();

    static {
        register(new ThemeSpec(
                THEME_STANDARD,
                "كلاسيكي قياسي",
                "المظهر الافتراضي الأنيق للنشاط التجاري",
                "كارت قياسي",
                Color.parseColor("#CBD5E1"),
                Color.parseColor("#0F6E56"),
                "#E5E7EB",
                "#1F2937"
        ));
        register(new ThemeSpec(
                THEME_NILE_NATURE,
                "طبيعة النيل والأشجار 🌿",
                "تلال خضراء ومجرى النيل وشمس مشرقة دافئة",
                "🌿 شريك طبيعي VIP",
                Color.parseColor("#34D399"),
                Color.parseColor("#A7F3D0"),
                "#065F46",
                "#D1FAE5"
        ));
        register(new ThemeSpec(
                THEME_GOLDEN_SUNSET,
                "غروب الأهرامات الذهبي 🌅",
                "سماء الغروب الدافئة وأهرامات الجيزة والكثبان الذهبية",
                "🌅 إعلان ممول ذهبي",
                Color.parseColor("#FBBF24"),
                Color.parseColor("#FDE68A"),
                "#92400E",
                "#FEF3C7"
        ));
        register(new ThemeSpec(
                THEME_AURORA_CYBER,
                "المستقبل النيون 🌌",
                "شفق قطبي مضيء وشبكة تقنية مستقبلية فائقة التطور",
                "⚡ باقة مستقبلية VIP",
                Color.parseColor("#22D3EE"),
                Color.parseColor("#67E8F9"),
                "#0E7490",
                "#CFFAFE"
        ));
        register(new ThemeSpec(
                THEME_OCEAN_BREEZE,
                "موج البحر والمحيط 🌊",
                "أمواج فيروزية متدرجة وإشراقة قمرية هادئة",
                "🌊 باقة بحرية VIP",
                Color.parseColor("#38BDF8"),
                Color.parseColor("#BAE6FD"),
                "#075985",
                "#E0F2FE"
        ));
        register(new ThemeSpec(
                THEME_EMERALD_ROYAL,
                "الزمرد الملكي 💎",
                "خلفية زمردية عميقة بنقوش هندسية وإضاءة ملكية",
                "💎 شريك زمردي VIP",
                Color.parseColor("#10B981"),
                Color.parseColor("#6EE7B7"),
                "#047857",
                "#ECFDF5"
        ));
        register(new ThemeSpec(
                THEME_ROYAL_OBSIDIAN,
                "الأسود والذهب الفاخر 👑",
                "تصميم بلاتيني فاخر بإضاءة ذهبية 24 قيراط للشركاء",
                "👑 شريك بلاتيني VIP",
                Color.parseColor("#F59E0B"),
                Color.parseColor("#FCD34D"),
                "#78350F",
                "#FEF3C7"
        ));
        register(new ThemeSpec(
                THEME_ROSE_GARDEN,
                "حديقة الورد المخملية 🌸",
                "تدرجات وردية وبنفسجية ناعمة وبتلات مضيئة أنيقة",
                "🌸 باقة راقية VIP",
                Color.parseColor("#F472B6"),
                Color.parseColor("#FBCFE8"),
                "#9D174D",
                "#FCE7F3"
        ));
    }

    private ShabramantCardThemes() {}

    private static void register(ThemeSpec spec) {
        REGISTRY.put(spec.key, spec);
        ORDERED_LIST.add(spec);
    }

    @NonNull
    public static List<ThemeSpec> allThemes() {
        return Collections.unmodifiableList(ORDERED_LIST);
    }

    @NonNull
    public static String normalizeKey(@Nullable String raw) {
        if (raw == null) return THEME_STANDARD;
        String k = raw.trim().toLowerCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return REGISTRY.containsKey(k) ? k : THEME_STANDARD;
    }

    @NonNull
    public static ThemeSpec getTheme(@Nullable String raw) {
        ThemeSpec spec = REGISTRY.get(normalizeKey(raw));
        return spec != null ? spec : ORDERED_LIST.get(0);
    }

    /**
     * يحفظ ترقية الكارت مؤقتاً لثوانٍ معدودة لتحديث الواجهة فوراً حتى يكتمل مزامنة السيرفر.
     */
    public static void saveOptimisticOverride(@NonNull Context ctx, @Nullable String serviceId, @Nullable String themeKey) {
        if (TextUtils.isEmpty(serviceId)) return;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String val = normalizeKey(themeKey) + "|" + System.currentTimeMillis();
        sp.edit().putString("t_" + serviceId, val).apply();
    }

    public static void clearOptimisticOverride(@NonNull Context ctx, @Nullable String serviceId) {
        if (TextUtils.isEmpty(serviceId)) return;
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove("t_" + serviceId).apply();
    }

    @NonNull
    public static String resolveTheme(@NonNull Context ctx, @Nullable String serviceId, @Nullable String serverTheme) {
        String normalizedServer = normalizeKey(serverTheme);
        if (!TextUtils.isEmpty(serviceId)) {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String cached = sp.getString("t_" + serviceId, null);
            if (!TextUtils.isEmpty(cached)) {
                int bar = cached.indexOf('|');
                if (bar > 0) {
                    String cachedKey = normalizeKey(cached.substring(0, bar));
                    long ts = 0L;
                    try {
                        ts = Long.parseLong(cached.substring(bar + 1));
                    } catch (NumberFormatException ignored) {}
                    if (System.currentTimeMillis() - ts <= OPTIMISTIC_TTL_MS) {
                        return cachedKey;
                    } else {
                        sp.edit().remove("t_" + serviceId).apply();
                    }
                }
            }
        }
        return normalizedServer;
    }

    @NonNull
    public static Drawable createScenicBackdrop(@NonNull Context ctx, @Nullable String themeKey, float cornerRadiusDp) {
        float density = ctx.getResources().getDisplayMetrics().density;
        return new ScenicThemeDrawable(normalizeKey(themeKey), cornerRadiusDp * density, density);
    }

    /**
     * شارة زجاجية أنيقة تناسب الخلفيات المصوّرة الداكنة بوضوح عالٍ.
     */
    @NonNull
    public static TextView createGlassBadge(@NonNull Context ctx, @NonNull String text,
                                            int fillColor, int textColor, int strokeColor) {
        float d = ctx.getResources().getDisplayMetrics().density;
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(textColor);
        tv.setPadding(Math.round(9 * d), Math.round(3.5f * d), Math.round(9 * d), Math.round(3.5f * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fillColor);
        bg.setCornerRadius(14 * d);
        bg.setStroke(Math.round(1 * d), strokeColor);
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Math.round(6 * d));
        tv.setLayoutParams(lp);
        return tv;
    }

    /**
     * نافذة BottomSheet تنفيذية فاخرة تتيح للإدارة معاينة الـ 8 مظاهر بشكل حي وتطبيقها على النشاط بضغطة واحدة.
     */
    public static void showAdminThemePickerDialog(@NonNull AppCompatActivity act,
                                                  @NonNull String bizName,
                                                  @Nullable String categoryLabel,
                                                  @Nullable String currentThemeKey,
                                                  @NonNull OnThemeSelectedListener listener) {
        if (act.isFinishing() || act.isDestroyed()) return;
        final String activeKey = normalizeKey(currentThemeKey);
        final boolean night = ShabramantModelsAndUtils.isNightMode(act);
        final float d = act.getResources().getDisplayMetrics().density;

        BottomSheetDialog sheet = new BottomSheetDialog(act);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        int sheetBg = night ? Color.parseColor("#0F172A") : Color.parseColor("#F8FAFC");
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setColor(sheetBg);
        float topR = 26f * d;
        rootBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        root.setBackground(rootBg);

        // مقبض السحب
        View handle = new View(act);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(4 * d));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.setMargins(0, Math.round(10 * d), 0, Math.round(8 * d));
        handle.setLayoutParams(hLp);
        GradientDrawable hBg = new GradientDrawable();
        hBg.setColor(night ? Color.parseColor("#334155") : Color.parseColor("#CBD5E1"));
        hBg.setCornerRadius(4 * d);
        handle.setBackground(hBg);
        root.addView(handle);

        // ترويسة تنفيذية فاخرة متدرجة
        LinearLayout hero = new LinearLayout(act);
        hero.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        heroLp.setMargins(Math.round(14 * d), 0, Math.round(14 * d), Math.round(10 * d));
        hero.setLayoutParams(heroLp);
        hero.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#064E3B"), Color.parseColor("#0F766E"), Color.parseColor("#1E3A5F")});
        heroBg.setCornerRadius(20 * d);
        hero.setBackground(heroBg);

        TextView tvEyebrow = new TextView(act);
        tvEyebrow.setText("👑 ترقية وهدايا الإدارة للأنشطة الممولة");
        tvEyebrow.setTextSize(11.5f);
        tvEyebrow.setTypeface(null, Typeface.BOLD);
        tvEyebrow.setTextColor(Color.parseColor("#FDE68A"));
        hero.addView(tvEyebrow);

        TextView tvTitle = new TextView(act);
        tvTitle.setText("تخصيص مظهر كارت: " + bizName);
        tvTitle.setTextSize(16.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setPadding(0, Math.round(4 * d), 0, 0);
        hero.addView(tvTitle);

        TextView tvSub = new TextView(act);
        tvSub.setText("اختر التصميم المناسب وسيظهر فوراً في قائمة البحث وبروفايل النشاط لجميع مستخدمي شبرامنت لايف");
        tvSub.setTextSize(12f);
        tvSub.setTextColor(Color.parseColor("#D1FAE5"));
        tvSub.setPadding(0, Math.round(3 * d), 0, 0);
        hero.addView(tvSub);
        root.addView(hero);

        // قائمة المعاينات الحية
        NestedScrollView scroll = new NestedScrollView(act);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.62f);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxH));
        LinearLayout listBox = new LinearLayout(act);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(Math.round(14 * d), Math.round(2 * d), Math.round(14 * d), Math.round(12 * d));
        scroll.addView(listBox);

        String safeCat = TextUtils.isEmpty(categoryLabel) ? "نشاط تجاري معتمد" : categoryLabel;
        for (ThemeSpec spec : ORDERED_LIST) {
            boolean isCurrent = spec.key.equals(activeKey);

            MaterialCardView card = new MaterialCardView(act);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cLp.setMargins(0, 0, 0, Math.round(10 * d));
            card.setLayoutParams(cLp);
            card.setRadius(18 * d);
            card.setCardElevation(spec.isCustom() ? 4 * d : 1 * d);
            card.setStrokeWidth(Math.round((isCurrent ? 2.5f : 1.2f) * d));
            card.setStrokeColor(isCurrent ? Color.parseColor("#FBBF24") : spec.strokeColor);

            LinearLayout inner = new LinearLayout(act);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));

            if (spec.isCustom()) {
                card.setCardBackgroundColor(Color.TRANSPARENT);
                inner.setBackground(createScenicBackdrop(act, spec.key, 18f));
            } else {
                card.setCardBackgroundColor(night ? Color.parseColor("#1E293B") : Color.WHITE);
            }

            // الصف العلوي: اسم الثيم + شارة التفعيل
            LinearLayout top = new LinearLayout(act);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvThemeName = new TextView(act);
            tvThemeName.setText(spec.titleAr);
            tvThemeName.setTextSize(15f);
            tvThemeName.setTypeface(null, Typeface.BOLD);
            tvThemeName.setTextColor(spec.isCustom()
                    ? Color.WHITE
                    : ShabramantModelsAndUtils.primaryTextColor(act));
            tvThemeName.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(tvThemeName);

            if (isCurrent) {
                top.addView(createGlassBadge(act, "✓ المظهر الحالي",
                        Color.parseColor("#F59E0B"), Color.parseColor("#111827"), Color.parseColor("#FDE68A")));
            } else if (spec.isCustom()) {
                top.addView(createGlassBadge(act, spec.badgeLabel,
                        Color.parseColor("#66000000"), Color.WHITE, spec.strokeColor));
            }
            inner.addView(top);

            TextView tvDesc = new TextView(act);
            tvDesc.setText(spec.subtitleAr);
            tvDesc.setTextSize(12f);
            tvDesc.setTextColor(spec.isCustom()
                    ? Color.parseColor("#E2E8F0")
                    : ShabramantModelsAndUtils.secondaryTextColor(act));
            tvDesc.setPadding(0, Math.round(3 * d), 0, Math.round(8 * d));
            inner.addView(tvDesc);

            // شريط معاينة مصغّرة لكارت النشاط نفسه
            LinearLayout previewRow = new LinearLayout(act);
            previewRow.setOrientation(LinearLayout.HORIZONTAL);
            previewRow.setGravity(Gravity.CENTER_VERTICAL);
            previewRow.setPadding(Math.round(10 * d), Math.round(7 * d), Math.round(10 * d), Math.round(7 * d));
            GradientDrawable pvBg = new GradientDrawable();
            pvBg.setColor(spec.isCustom()
                    ? Color.parseColor("#4D040B14")
                    : (night ? Color.parseColor("#0F172A") : Color.parseColor("#F1F5F9")));
            pvBg.setCornerRadius(12 * d);
            pvBg.setStroke(Math.round(1 * d), spec.isCustom() ? Color.parseColor("#44FFFFFF") : Color.parseColor("#2264748B"));
            previewRow.setBackground(pvBg);

            TextView tvPvBiz = new TextView(act);
            tvPvBiz.setText(bizName + " • " + safeCat);
            tvPvBiz.setTextSize(12f);
            tvPvBiz.setTypeface(null, Typeface.BOLD);
            tvPvBiz.setTextColor(spec.isCustom() ? spec.accentColor : ShabramantModelsAndUtils.primaryTextColor(act));
            tvPvBiz.setMaxLines(1);
            tvPvBiz.setEllipsize(TextUtils.TruncateAt.END);
            tvPvBiz.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            previewRow.addView(tvPvBiz);

            TextView tvApplyHint = new TextView(act);
            tvApplyHint.setText(isCurrent ? "مفعّل ✓" : "تطبيق ❮");
            tvApplyHint.setTextSize(11.5f);
            tvApplyHint.setTypeface(null, Typeface.BOLD);
            tvApplyHint.setTextColor(spec.isCustom() ? Color.WHITE : Color.parseColor("#0F6E56"));
            tvApplyHint.setPadding(Math.round(8 * d), 0, 0, 0);
            previewRow.addView(tvApplyHint);

            inner.addView(previewRow);
            card.addView(inner);

            card.setOnClickListener(v -> {
                sheet.dismiss();
                listener.onThemeSelected(spec);
            });
            listBox.addView(card);
        }
        root.addView(scroll);

        // زر الإغلاق السفلي
        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(14 * d));
        MaterialButton btnClose = ShabramantModelsAndUtils.createActionButton(
                act, "إغلاق", night ? "#1E293B" : "#E2E8F0", night ? "#E2E8F0" : "#1E293B");
        btnClose.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.round(42 * d)));
        btnClose.setOnClickListener(v -> sheet.dismiss());
        footer.addView(btnClose);
        root.addView(footer);

        sheet.setContentView(root);
        sheet.setCanceledOnTouchOutside(true);
        handle.setOnClickListener(v -> sheet.dismiss());
        sheet.setOnShowListener(dlg -> {
            View bs = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) {
                bs.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bs);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                behavior.setDraggable(false);
            }
        });
        sheet.show();
    }

    /**
     * رسّام خلفيات المناظر الطبيعية والمستقبلية المتقدمة بدقة Vector عالية بدون صور ثقيلة.
     */
    private static final class ScenicThemeDrawable extends Drawable {
        private final String themeKey;
        private final float radiusPx;
        private final float density;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final Path shapePath = new Path();
        private final RectF rectF = new RectF();
        private int alpha = 255;

        ScenicThemeDrawable(String themeKey, float radiusPx, float density) {
            this.themeKey = themeKey;
            this.radiusPx = radiusPx;
            this.density = density;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float w = b.width();
            float h = b.height();
            rectF.set(b);

            int save = canvas.save();
            clipPath.reset();
            clipPath.addRoundRect(rectF, radiusPx, radiusPx, Path.Direction.CW);
            canvas.clipPath(clipPath);

            switch (themeKey) {
                case THEME_NILE_NATURE:
                    drawNileNature(canvas, w, h);
                    break;
                case THEME_GOLDEN_SUNSET:
                    drawGoldenSunset(canvas, w, h);
                    break;
                case THEME_AURORA_CYBER:
                    drawAuroraCyber(canvas, w, h);
                    break;
                case THEME_OCEAN_BREEZE:
                    drawOceanBreeze(canvas, w, h);
                    break;
                case THEME_EMERALD_ROYAL:
                    drawEmeraldRoyal(canvas, w, h);
                    break;
                case THEME_ROYAL_OBSIDIAN:
                    drawRoyalObsidian(canvas, w, h);
                    break;
                case THEME_ROSE_GARDEN:
                    drawRoseGarden(canvas, w, h);
                    break;
                default:
                    drawEmeraldRoyal(canvas, w, h);
                    break;
            }

            // طبقة تظليل ناعمة لضمان وضوح النصوص والأزرار بنسبة 100%
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{Color.parseColor("#5C030912"), Color.parseColor("#7A030912"), Color.parseColor("#AD030912")},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            paint.setAlpha(alpha);
            canvas.drawRect(rectF, paint);

            // لمعة زجاجية خفيفة في الحافة العلوية
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w * 0.7f, h * 0.25f,
                    Color.parseColor("#38FFFFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h * 0.28f, paint);

            canvas.restoreToCount(save);
        }

        private void drawNileNature(Canvas c, float w, float h) {
            // سماء الفجر الخضراء الزمردية
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#042F2E"), Color.parseColor("#0D9488"), Color.parseColor("#065F46")},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // هالة شمس مشرقة دافئة
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new RadialGradient(w * 0.16f, h * 0.24f, Math.max(w, h) * 0.45f,
                    new int[]{Color.parseColor("#D9FEF08A"), Color.parseColor("#5534D399"), Color.TRANSPARENT},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.16f, h * 0.24f, Math.max(w, h) * 0.45f, paint);

            // تلال بعيدة خضراء
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(Color.parseColor("#66064E3B"));
            shapePath.reset();
            shapePath.moveTo(0, h);
            shapePath.lineTo(0, h * 0.62f);
            shapePath.cubicTo(w * 0.25f, h * 0.36f, w * 0.55f, h * 0.76f, w, h * 0.48f);
            shapePath.lineTo(w, h);
            shapePath.close();
            c.drawPath(shapePath, paint);

            // تلة أمامية ومجرى النيل المتلألئ
            paint.setColor(Color.parseColor("#99022C22"));
            shapePath.reset();
            shapePath.moveTo(0, h);
            shapePath.lineTo(0, h * 0.78f);
            shapePath.cubicTo(w * 0.32f, h * 0.58f, w * 0.68f, h * 0.90f, w, h * 0.66f);
            shapePath.lineTo(w, h);
            shapePath.close();
            c.drawPath(shapePath, paint);

            // انعكاس ضوء النهر
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f * density);
            paint.setColor(Color.parseColor("#55A7F3D0"));
            shapePath.reset();
            shapePath.moveTo(w * 0.08f, h * 0.85f);
            shapePath.quadTo(w * 0.42f, h * 0.74f, w * 0.86f, h * 0.88f);
            c.drawPath(shapePath, paint);
        }

        private void drawGoldenSunset(Canvas c, float w, float h) {
            // سماء غروب ذهبية أرجوانية
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#2E1065"), Color.parseColor("#9A3412"), Color.parseColor("#D97706")},
                    new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // قرص الشمس الغاربة
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new RadialGradient(w * 0.22f, h * 0.36f, Math.max(w, h) * 0.46f,
                    new int[]{Color.parseColor("#F5FEF08A"), Color.parseColor("#88F59E0B"), Color.TRANSPARENT},
                    new float[]{0f, 0.38f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.22f, h * 0.36f, Math.max(w, h) * 0.46f, paint);

            // ظلال أهرامات الجيزة على الأفق
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(Color.parseColor("#99451A03"));
            shapePath.reset();
            // الهرم الأكبر
            shapePath.moveTo(w * 0.40f, h);
            shapePath.lineTo(w * 0.62f, h * 0.38f);
            shapePath.lineTo(w * 0.84f, h);
            shapePath.close();
            c.drawPath(shapePath, paint);

            // الهرم الثاني
            paint.setColor(Color.parseColor("#B82B0E02"));
            shapePath.reset();
            shapePath.moveTo(w * 0.14f, h);
            shapePath.lineTo(w * 0.32f, h * 0.52f);
            shapePath.lineTo(w * 0.50f, h);
            shapePath.close();
            c.drawPath(shapePath, paint);

            // كثبان رملية أمامية
            paint.setColor(Color.parseColor("#B01C0A00"));
            shapePath.reset();
            shapePath.moveTo(0, h);
            shapePath.lineTo(0, h * 0.80f);
            shapePath.quadTo(w * 0.5f, h * 0.68f, w, h * 0.84f);
            shapePath.lineTo(w, h);
            shapePath.close();
            c.drawPath(shapePath, paint);
        }

        private void drawAuroraCyber(Canvas c, float w, float h) {
            // فضاء رقمي عميق
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#050816"), Color.parseColor("#1E1B4B"), Color.parseColor("#083344")},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // شفق قطبي سيان + بنفسجي
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new RadialGradient(w * 0.18f, h * 0.18f, w * 0.65f,
                    new int[]{Color.parseColor("#9922D3EE"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.18f, h * 0.18f, w * 0.65f, paint);

            paint.setShader(new RadialGradient(w * 0.85f, h * 0.72f, w * 0.55f,
                    new int[]{Color.parseColor("#88A855F7"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.85f, h * 0.72f, w * 0.55f, paint);

            // شبكة تقنية مستقبلية خفيفة
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * density);
            paint.setColor(Color.parseColor("#3322D3EE"));
            float step = 28f * density;
            for (float x = step; x < w; x += step) {
                c.drawLine(x, h * 0.45f, x + (x - w * 0.5f) * 0.25f, h, paint);
            }
            for (float y = h * 0.55f; y < h; y += 18f * density) {
                c.drawLine(0, y, w, y, paint);
            }

            // نجوم رقمية مضيئة
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(Color.parseColor("#CC67E8F9"));
            float[][] stars = {{0.12f, 0.22f, 2.2f}, {0.34f, 0.14f, 1.6f}, {0.68f, 0.25f, 2.4f}, {0.86f, 0.18f, 1.8f}, {0.52f, 0.34f, 1.5f}};
            for (float[] s : stars) {
                c.drawCircle(w * s[0], h * s[1], s[2] * density, paint);
            }
        }

        private void drawOceanBreeze(Canvas c, float w, float h) {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#0C4A6E"), Color.parseColor("#0284C7"), Color.parseColor("#0F766E")},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // إضاءة قمرية على سطح البحر
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new RadialGradient(w * 0.20f, h * 0.22f, w * 0.5f,
                    new int[]{Color.parseColor("#AAECFEFF"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.20f, h * 0.22f, w * 0.5f, paint);

            // ثلاث طبقات أمواج ناعمة
            int[] waveColors = {Color.parseColor("#4438BDF8"), Color.parseColor("#660369A1"), Color.parseColor("#88082F49")};
            float[] baseYs = {0.58f, 0.72f, 0.84f};
            for (int i = 0; i < 3; i++) {
                paint.reset();
                paint.setAntiAlias(true);
                paint.setColor(waveColors[i]);
                shapePath.reset();
                shapePath.moveTo(0, h);
                shapePath.lineTo(0, h * baseYs[i]);
                shapePath.cubicTo(w * 0.30f, h * (baseYs[i] - 0.14f),
                        w * 0.68f, h * (baseYs[i] + 0.12f),
                        w, h * (baseYs[i] - 0.04f));
                shapePath.lineTo(w, h);
                shapePath.close();
                c.drawPath(shapePath, paint);
            }
        }

        private void drawEmeraldRoyal(Canvas c, float w, float h) {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#022C22"), Color.parseColor("#065F46"), Color.parseColor("#0F766E")},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // بريق زمردي مركزي
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new RadialGradient(w * 0.15f, h * 0.25f, w * 0.65f,
                    new int[]{Color.parseColor("#6634D399"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.15f, h * 0.25f, w * 0.65f, paint);

            // أقواس وخطوط هندسية ذهبية رفيعة
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.2f * density);
            paint.setColor(Color.parseColor("#44FCD34D"));
            c.drawCircle(w * 0.12f, h * 0.18f, 44 * density, paint);
            c.drawCircle(w * 0.12f, h * 0.18f, 68 * density, paint);
            c.drawCircle(w * 0.92f, h * 0.86f, 52 * density, paint);
        }

        private void drawRoyalObsidian(Canvas c, float w, float h) {
            // فخامة الأسود المخملي + ذهب 24 قيراط
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#090D16"), Color.parseColor("#1C1917"), Color.parseColor("#292011")},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // حزمة ضوء ذهبية قطرية
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w * 0.85f, h,
                    new int[]{Color.TRANSPARENT, Color.parseColor("#44F59E0B"), Color.TRANSPARENT},
                    new float[]{0.2f, 0.5f, 0.8f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // هالة ذهبية جانبية
            paint.setShader(new RadialGradient(w * 0.14f, h * 0.24f, w * 0.55f,
                    new int[]{Color.parseColor("#66FBBF24"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.14f, h * 0.24f, w * 0.55f, paint);

            // نقاط بريق ذهبية
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(Color.parseColor("#D9FDE68A"));
            float[][] sparks = {{0.10f, 0.20f, 2.2f}, {0.26f, 0.12f, 1.5f}, {0.78f, 0.28f, 2.0f}, {0.90f, 0.65f, 1.8f}};
            for (float[] sp : sparks) {
                c.drawCircle(w * sp[0], h * sp[1], sp[2] * density, paint);
            }
        }

        private void drawRoseGarden(Canvas c, float w, float h) {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{Color.parseColor("#2E0721"), Color.parseColor("#831843"), Color.parseColor("#4C1D95")},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // بتلات وردية مضيئة ناعمة
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new RadialGradient(w * 0.18f, h * 0.26f, w * 0.52f,
                    new int[]{Color.parseColor("#88F472B6"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.18f, h * 0.26f, w * 0.52f, paint);

            paint.setShader(new RadialGradient(w * 0.84f, h * 0.78f, w * 0.45f,
                    new int[]{Color.parseColor("#66FB7185"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.84f, h * 0.78f, w * 0.45f, paint);

            // منحنيات بتلات رقيقة
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(Color.parseColor("#30FBCFE8"));
            c.drawOval(new RectF(w * 0.04f, h * 0.62f, w * 0.26f, h * 0.82f), paint);
            c.drawOval(new RectF(w * 0.72f, h * 0.10f, w * 0.94f, h * 0.30f), paint);
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
