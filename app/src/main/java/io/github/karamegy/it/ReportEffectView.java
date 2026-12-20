package io.github.karamegy.it;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * خلفية موجات متوهجة خفيفة ومخصصة لكارت البلاغات (بدون صور أو مكتبات خارجية).
 * تغيّر ألوانها وحركتها تلقائياً حسب نوع البلاغ وحالته.
 */
public class ReportEffectView extends View {

    public static final int THEME_DEFAULT = 0;
    public static final int THEME_WATER = 1;
    public static final int THEME_ELECTRICITY = 2;
    public static final int THEME_TRAFFIC = 3;
    public static final int THEME_EMERGENCY = 4;
    public static final int THEME_IN_PROGRESS = 5;
    public static final int THEME_RESOLVED = 6;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backWavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frontWavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crestPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path backWavePath = new Path();
    private final Path frontWavePath = new Path();
    private final Path crestPath = new Path();

    private ValueAnimator animator;
    private float animProgress = 0f;
    private boolean manuallyPaused = false;

    private int currentTheme = THEME_DEFAULT;
    private boolean nightMode = false;
    private int lastW = 0;
    private int lastH = 0;
    private float density = 1f;

    // ألوان الثيم النشط
    private int colAmbientTop;
    private int colAmbientBottom;
    private int colGlow;
    private int colBackStart;
    private int colBackEnd;
    private int colFrontStart;
    private int colFrontEnd;
    private int colCrest;
    private int colParticle;

    public ReportEffectView(Context context) {
        super(context);
        init(context);
    }

    public ReportEffectView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public ReportEffectView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        nightMode = isNightMode(context);

        crestPaint.setStyle(Paint.Style.STROKE);
        crestPaint.setStrokeCap(Paint.Cap.ROUND);
        crestPaint.setStrokeWidth(1.8f * density);

        particlePaint.setStyle(Paint.Style.FILL);
        applyThemeColors(currentTheme);
    }

    /**
     * يحدد الثيم المناسب تلقائياً من نوع البلاغ وعنوانه وحالته.
     */
    public static int resolveThemeFromReport(@Nullable String type,
                                             @Nullable String title,
                                             @Nullable String status) {
        String st = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if ("resolved".equals(st)) {
            return THEME_RESOLVED;
        }

        String combined = ((type == null ? "" : type) + " " + (title == null ? "" : title))
                .toLowerCase(Locale.ROOT);

        if (containsAny(combined, "مياه", "مية", "ميه", "ماسور", "مواسير", "صرف", "مجاري", "بلاعة", "water")) {
            return THEME_WATER;
        }
        if (containsAny(combined, "كهرب", "نور", "محول", "كابل", "عمود", "أسلاك", "اسلاك", "electric", "power")) {
            return THEME_ELECTRICITY;
        }
        if (containsAny(combined, "حريق", "غاز", "طوارئ", "انفجار", "حادث", "إسعاف", "اسعاف", "خطر", "fire", "gas", "emergency")) {
            return THEME_EMERGENCY;
        }
        if (containsAny(combined, "طريق", "طرق", "مرور", "زحم", "حفر", "كوبري", "مطبات", "traffic", "road")) {
            return THEME_TRAFFIC;
        }
        if ("in_progress".equals(st)) {
            return THEME_IN_PROGRESS;
        }
        return THEME_DEFAULT;
    }

    /**
     * يعيد لون الإطار المتوهج المتناسق مع الكارت (MaterialCardView.setStrokeColor).
     */
    public static int getCardStrokeColor(int theme, boolean night) {
        switch (theme) {
            case THEME_WATER:
                return Color.parseColor(night ? "#38BDF8" : "#0284C7");
            case THEME_ELECTRICITY:
                return Color.parseColor(night ? "#FACC15" : "#D97706");
            case THEME_EMERGENCY:
                return Color.parseColor(night ? "#F87171" : "#DC2626");
            case THEME_TRAFFIC:
                return Color.parseColor(night ? "#FB923C" : "#EA580C");
            case THEME_IN_PROGRESS:
                return Color.parseColor(night ? "#60A5FA" : "#2563EB");
            case THEME_RESOLVED:
                return Color.parseColor(night ? "#34D399" : "#0F6E56");
            default:
                return Color.parseColor(night ? "#FBBF24" : "#D97706");
        }
    }

    public void setReportTheme(int theme) {
        boolean nowNight = isNightMode(getContext());
        if (this.currentTheme == theme && this.nightMode == nowNight) {
            return;
        }
        this.currentTheme = theme;
        this.nightMode = nowNight;
        applyThemeColors(theme);
        if (lastW > 0 && lastH > 0) {
            rebuildShaders(lastW, lastH);
        }
        invalidate();
    }

    public void applyReport(@Nullable String type, @Nullable String title, @Nullable String status) {
        setReportTheme(resolveThemeFromReport(type, title, status));
    }

    public void pauseEffect() {
        manuallyPaused = true;
        stopAnimator();
    }

    public void resumeEffect() {
        manuallyPaused = false;
        if (isAttachedToWindow() && getVisibility() == VISIBLE) {
            startAnimator();
        }
    }

    private void applyThemeColors(int theme) {
        if (nightMode) {
            switch (theme) {
                case THEME_WATER:
                    colAmbientTop = Color.parseColor("#00142838");
                    colAmbientBottom = Color.parseColor("#660EA5E9");
                    colGlow = Color.parseColor("#5538BDF8");
                    colBackStart = Color.parseColor("#550284C7");
                    colBackEnd = Color.parseColor("#8806B6D4");
                    colFrontStart = Color.parseColor("#990EA5E9");
                    colFrontEnd = Color.parseColor("#BB22D3EE");
                    colCrest = Color.parseColor("#CCBAE6FD");
                    colParticle = Color.parseColor("#B8E0F2FE");
                    break;
                case THEME_ELECTRICITY:
                    colAmbientTop = Color.parseColor("#001F1A0B");
                    colAmbientBottom = Color.parseColor("#55EAB308");
                    colGlow = Color.parseColor("#4DFACC15");
                    colBackStart = Color.parseColor("#4D2563EB");
                    colBackEnd = Color.parseColor("#77CA8A04");
                    colFrontStart = Color.parseColor("#77EAB308");
                    colFrontEnd = Color.parseColor("#99F59E0B");
                    colCrest = Color.parseColor("#CCFEF08A");
                    colParticle = Color.parseColor("#CCFEF9C3");
                    break;
                case THEME_EMERGENCY:
                    colAmbientTop = Color.parseColor("#002B1114");
                    colAmbientBottom = Color.parseColor("#66DC2626");
                    colGlow = Color.parseColor("#55F87171");
                    colBackStart = Color.parseColor("#55991B1B");
                    colBackEnd = Color.parseColor("#77EA580C");
                    colFrontStart = Color.parseColor("#88DC2626");
                    colFrontEnd = Color.parseColor("#AAFB7185");
                    colCrest = Color.parseColor("#CCFECACA");
                    colParticle = Color.parseColor("#BBFED7AA");
                    break;
                case THEME_TRAFFIC:
                    colAmbientTop = Color.parseColor("#002A1809");
                    colAmbientBottom = Color.parseColor("#55EA580C");
                    colGlow = Color.parseColor("#4DFB923C");
                    colBackStart = Color.parseColor("#4D9A3412");
                    colBackEnd = Color.parseColor("#77D97706");
                    colFrontStart = Color.parseColor("#80EA580C");
                    colFrontEnd = Color.parseColor("#99F59E0B");
                    colCrest = Color.parseColor("#CCFED7AA");
                    colParticle = Color.parseColor("#BBFDE68A");
                    break;
                case THEME_IN_PROGRESS:
                    colAmbientTop = Color.parseColor("#0011223A");
                    colAmbientBottom = Color.parseColor("#552563EB");
                    colGlow = Color.parseColor("#4D60A5FA");
                    colBackStart = Color.parseColor("#4D1D4ED8");
                    colBackEnd = Color.parseColor("#770284C7");
                    colFrontStart = Color.parseColor("#803B82F6");
                    colFrontEnd = Color.parseColor("#9938BDF8");
                    colCrest = Color.parseColor("#CCBFDBFE");
                    colParticle = Color.parseColor("#BBDBEAFE");
                    break;
                case THEME_RESOLVED:
                    colAmbientTop = Color.parseColor("#000D2B22");
                    colAmbientBottom = Color.parseColor("#550F6E56");
                    colGlow = Color.parseColor("#4D34D399");
                    colBackStart = Color.parseColor("#4D065F46");
                    colBackEnd = Color.parseColor("#770D9488");
                    colFrontStart = Color.parseColor("#8010B981");
                    colFrontEnd = Color.parseColor("#9934D399");
                    colCrest = Color.parseColor("#CCA7F3D0");
                    colParticle = Color.parseColor("#BBD1FAE5");
                    break;
                default:
                    colAmbientTop = Color.parseColor("#00261D0D");
                    colAmbientBottom = Color.parseColor("#50D97706");
                    colGlow = Color.parseColor("#44FBBF24");
                    colBackStart = Color.parseColor("#44B45309");
                    colBackEnd = Color.parseColor("#66D97706");
                    colFrontStart = Color.parseColor("#77D97706");
                    colFrontEnd = Color.parseColor("#88FBBF24");
                    colCrest = Color.parseColor("#BBFDE68A");
                    colParticle = Color.parseColor("#AAFDF3C7");
                    break;
            }
        } else {
            // ألوان ناعمة ومتوازنة للوضع النهاري حتى يظل النص واضحاً تماماً
            switch (theme) {
                case THEME_WATER:
                    colAmbientTop = Color.parseColor("#00E0F2FE");
                    colAmbientBottom = Color.parseColor("#4438BDF8");
                    colGlow = Color.parseColor("#380EA5E9");
                    colBackStart = Color.parseColor("#380284C7");
                    colBackEnd = Color.parseColor("#5506B6D4");
                    colFrontStart = Color.parseColor("#550EA5E9");
                    colFrontEnd = Color.parseColor("#6622D3EE");
                    colCrest = Color.parseColor("#990284C7");
                    colParticle = Color.parseColor("#880EA5E9");
                    break;
                case THEME_ELECTRICITY:
                    colAmbientTop = Color.parseColor("#00FEF9C3");
                    colAmbientBottom = Color.parseColor("#3DF59E0B");
                    colGlow = Color.parseColor("#33EAB308");
                    colBackStart = Color.parseColor("#302563EB");
                    colBackEnd = Color.parseColor("#44D97706");
                    colFrontStart = Color.parseColor("#4DF59E0B");
                    colFrontEnd = Color.parseColor("#55FBBF24");
                    colCrest = Color.parseColor("#88B45309");
                    colParticle = Color.parseColor("#88D97706");
                    break;
                case THEME_EMERGENCY:
                    colAmbientTop = Color.parseColor("#00FEE2E2");
                    colAmbientBottom = Color.parseColor("#3DEF4444");
                    colGlow = Color.parseColor("#33DC2626");
                    colBackStart = Color.parseColor("#33B91C1C");
                    colBackEnd = Color.parseColor("#44EA580C");
                    colFrontStart = Color.parseColor("#4DEF4444");
                    colFrontEnd = Color.parseColor("#55F97316");
                    colCrest = Color.parseColor("#88DC2626");
                    colParticle = Color.parseColor("#88EA580C");
                    break;
                case THEME_TRAFFIC:
                    colAmbientTop = Color.parseColor("#00FFEDD5");
                    colAmbientBottom = Color.parseColor("#3DF97316");
                    colGlow = Color.parseColor("#33EA580C");
                    colBackStart = Color.parseColor("#33C2410C");
                    colBackEnd = Color.parseColor("#44F59E0B");
                    colFrontStart = Color.parseColor("#4DF97316");
                    colFrontEnd = Color.parseColor("#55FBBF24");
                    colCrest = Color.parseColor("#88EA580C");
                    colParticle = Color.parseColor("#88D97706");
                    break;
                case THEME_IN_PROGRESS:
                    colAmbientTop = Color.parseColor("#00DBEAFE");
                    colAmbientBottom = Color.parseColor("#3D3B82F6");
                    colGlow = Color.parseColor("#332563EB");
                    colBackStart = Color.parseColor("#331D4ED8");
                    colBackEnd = Color.parseColor("#440284C7");
                    colFrontStart = Color.parseColor("#4D3B82F6");
                    colFrontEnd = Color.parseColor("#5538BDF8");
                    colCrest = Color.parseColor("#882563EB");
                    colParticle = Color.parseColor("#883B82F6");
                    break;
                case THEME_RESOLVED:
                    colAmbientTop = Color.parseColor("#00D1FAE5");
                    colAmbientBottom = Color.parseColor("#3D10B981");
                    colGlow = Color.parseColor("#330F6E56");
                    colBackStart = Color.parseColor("#33047857");
                    colBackEnd = Color.parseColor("#440D9488");
                    colFrontStart = Color.parseColor("#4D10B981");
                    colFrontEnd = Color.parseColor("#5534D399");
                    colCrest = Color.parseColor("#880F6E56");
                    colParticle = Color.parseColor("#8810B981");
                    break;
                default:
                    colAmbientTop = Color.parseColor("#00FEF3C7");
                    colAmbientBottom = Color.parseColor("#38F59E0B");
                    colGlow = Color.parseColor("#30D97706");
                    colBackStart = Color.parseColor("#30B45309");
                    colBackEnd = Color.parseColor("#40F59E0B");
                    colFrontStart = Color.parseColor("#44F59E0B");
                    colFrontEnd = Color.parseColor("#50FBBF24");
                    colCrest = Color.parseColor("#80D97706");
                    colParticle = Color.parseColor("#77D97706");
                    break;
            }
        }
        crestPaint.setColor(colCrest);
        particlePaint.setColor(colParticle);
    }

    private void rebuildShaders(int w, int h) {
        bgPaint.setShader(new LinearGradient(
                0f, h * 0.25f, 0f, h,
                colAmbientTop, colAmbientBottom, Shader.TileMode.CLAMP));

        float glowRadius = Math.max(w * 0.45f, h * 1.1f);
        glowPaint.setShader(new RadialGradient(
                w * 0.84f, h * 0.65f, glowRadius,
                colGlow, Color.TRANSPARENT, Shader.TileMode.CLAMP));

        backWavePaint.setShader(new LinearGradient(
                0f, h * 0.50f, w, h,
                colBackStart, colBackEnd, Shader.TileMode.CLAMP));

        frontWavePaint.setShader(new LinearGradient(
                0f, h * 0.58f, w, h,
                colFrontStart, colFrontEnd, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec)
                : getSuggestedMinimumWidth();
        // يرجع 0 إذا لم يحدد الأب ارتفاعاً دقيقاً (EXACTLY) حتى لا يمدد الكارت أبداً فوق الخريطة
        int h = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec)
                : 0;
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        lastW = w;
        lastH = h;
        if (w > 0 && h > 0) {
            rebuildShaders(w, h);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // 1) تدرج جوي خفيف أسفل الكارت + وهج جانبي خلف الأيقونة
        canvas.drawRect(0f, 0f, w, h, bgPaint);
        canvas.drawRect(0f, 0f, w, h, glowPaint);

        double phase1 = animProgress * Math.PI * 2.0;
        double phase2 = -animProgress * Math.PI * 2.0 + 1.3;

        float baseBackY = h * 0.64f;
        float ampBack = Math.max(4f * density, h * 0.10f);
        float baseFrontY = h * 0.75f;
        float ampFront = Math.max(5f * density, h * 0.12f);

        // 2) الموجة الخلفية الهادئة
        buildWavePaths(backWavePath, null, w, h, baseBackY, ampBack, 1.55, phase2);
        canvas.drawPath(backWavePath, backWavePaint);

        // 3) الموجة الأمامية + خط القمة المتوهج
        buildWavePaths(frontWavePath, crestPath, w, h, baseFrontY, ampFront, 2.05, phase1);
        canvas.drawPath(frontWavePath, frontWavePaint);
        canvas.drawPath(crestPath, crestPaint);

        // 4) رذاذ / نقاط ضوء خفيفة تتحرك فوق الموجة
        drawFloatingParticles(canvas, w, h, baseFrontY, ampFront, phase1);
    }

    private void buildWavePaths(Path fillPath, @Nullable Path strokePath,
                                int w, int h, float baseY, float amp,
                                double cycles, double phase) {
        fillPath.reset();
        if (strokePath != null) strokePath.reset();

        int step = Math.max(8, w / 36);
        float firstY = computeWaveY(0, w, baseY, amp, cycles, phase);
        fillPath.moveTo(0f, h);
        fillPath.lineTo(0f, firstY);
        if (strokePath != null) {
            strokePath.moveTo(0f, firstY);
        }

        for (int x = step; x <= w; x += step) {
            float y = computeWaveY(x, w, baseY, amp, cycles, phase);
            fillPath.lineTo(x, y);
            if (strokePath != null) {
                strokePath.lineTo(x, y);
            }
        }
        float endY = computeWaveY(w, w, baseY, amp, cycles, phase);
        fillPath.lineTo(w, endY);
        if (strokePath != null) {
            strokePath.lineTo(w, endY);
        }

        fillPath.lineTo(w, h);
        fillPath.close();
    }

    private float computeWaveY(float x, int w, float baseY, float amp, double cycles, double phase) {
        double nx = x / (double) w;
        // ارتفاع أكبر قليلاً عند طرف الأيقونة (اليمين في العربية) لمحاكاة اندفاع الموجة
        float edgeLift = (float) (Math.pow(nx, 2.2) * amp * 1.15f);
        double primary = Math.sin(nx * Math.PI * 2.0 * cycles + phase);
        double secondary = Math.sin(nx * Math.PI * 2.0 * (cycles * 1.8) - phase * 0.7) * 0.35;
        return baseY - edgeLift + (float) ((primary + secondary) * amp * 0.65);
    }

    private void drawFloatingParticles(Canvas canvas, int w, int h,
                                       float baseY, float amp, double phase) {
        final float[] xFractions = {0.14f, 0.31f, 0.49f, 0.68f, 0.83f, 0.92f};
        final float[] radiiDp = {2.1f, 1.5f, 2.4f, 1.8f, 2.6f, 1.6f};
        for (int i = 0; i < xFractions.length; i++) {
            float px = w * xFractions[i] + (float) Math.sin(phase + i * 1.4) * (4f * density);
            float waveY = computeWaveY(px, w, baseY, amp, 2.05, phase);
            float floatOffset = (float) ((Math.sin(phase * 1.2 + i * 2.1) + 1.0) * 0.5) * (10f * density) + (3f * density);
            float py = Math.max(6f * density, Math.min(h - 4f * density, waveY - floatOffset));
            int alpha = (int) (110 + 110 * ((Math.cos(phase + i * 1.7) + 1.0) * 0.5));
            particlePaint.setAlpha(Math.min(220, Math.max(60, alpha)));
            canvas.drawCircle(px, py, radiiDp[i] * density, particlePaint);
        }
    }

    private void startAnimator() {
        if (manuallyPaused) return;
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(4200L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                animProgress = (float) a.getAnimatedValue();
                invalidate();
            });
        }
        if (!animator.isStarted()) {
            animator.start();
        } else if (animator.isPaused()) {
            animator.resume();
        }
    }

    private void stopAnimator() {
        if (animator != null && animator.isRunning()) {
            animator.pause();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getVisibility() == VISIBLE && !manuallyPaused) {
            startAnimator();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && !manuallyPaused && isAttachedToWindow()) {
            startAnimator();
        } else {
            stopAnimator();
        }
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private static boolean isNightMode(Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}
