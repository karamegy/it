package io.github.karamegy.it;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;

/**
 * شاشة إطلاق سينمائية عالمية للوجو تطبيق «شبرامنت لايف» (60/120fps Hardware-Accelerated):
 * - خلفية ليلية زمردية متدرجة مع موجات هالة ضوئية نابضة خلف الشعار
 * - ظهور ثلاثي الأبعاد ناعم للوجو داخل ميدالية ذهبية مضيئة + لمعة ضوئية مائلة (Cinematic Sheen)
 * - ظهور متدرّج أنيق لاسم التطبيق والشعار مع إمكانية التخطي باللمس وتلاشي حريري مباشر إلى الخريطة
 * - لا تغيّر بنية activity_main.xml أو MotionLayout نهائياً وتسمح بتحميل الخريطة والبيانات بالتوازي
 */
public final class ShabramantCinematicSplash {

    private ShabramantCinematicSplash() {}

    public static void showIfNeeded(@NonNull AppCompatActivity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        if (decor == null) return;

        final FrameLayout overlay = new FrameLayout(activity);
        overlay.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        overlay.setClickable(true);
        overlay.setFocusable(true);
        overlay.setElevation(dp(activity, 32));

        // 1) خلفية سينمائية عميقة + هالة ضوئية متحركة
        CinematicBackdropView backdrop = new CinematicBackdropView(activity);
        overlay.addView(backdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 2) المحتوى المركزي (الميدالية + اللوجو + النص + شريط اللمعة)
        LinearLayout centerCol = new LinearLayout(activity);
        centerCol.setOrientation(LinearLayout.VERTICAL);
        centerCol.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams colLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colLp.gravity = Gravity.CENTER;
        centerCol.setPadding(dp(activity, 28), 0, dp(activity, 28), dp(activity, 24));
        overlay.addView(centerCol, colLp);

        // حاوية الميدالية مع حلقة التوهج الخارجية
        FrameLayout medallionStage = new FrameLayout(activity);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(dp(activity, 176), dp(activity, 176));
        stLp.gravity = Gravity.CENTER_HORIZONTAL;
        medallionStage.setLayoutParams(stLp);

        View outerHalo = new View(activity);
        GradientDrawable haloBg = new GradientDrawable();
        haloBg.setShape(GradientDrawable.OVAL);
        haloBg.setColor(Color.parseColor("#2610B981"));
        haloBg.setStroke(dp(activity, 2), Color.parseColor("#66FBBF24"));
        outerHalo.setBackground(haloBg);
        outerHalo.setAlpha(0f);
        outerHalo.setScaleX(0.55f);
        outerHalo.setScaleY(0.55f);
        FrameLayout.LayoutParams ohLp = new FrameLayout.LayoutParams(dp(activity, 162), dp(activity, 162));
        ohLp.gravity = Gravity.CENTER;
        medallionStage.addView(outerHalo, ohLp);

        MaterialCardView logoCard = new MaterialCardView(activity);
        FrameLayout.LayoutParams lcLp = new FrameLayout.LayoutParams(dp(activity, 128), dp(activity, 128));
        lcLp.gravity = Gravity.CENTER;
        logoCard.setLayoutParams(lcLp);
        logoCard.setRadius(dp(activity, 64));
        logoCard.setCardElevation(dp(activity, 14));
        logoCard.setCardBackgroundColor(Color.parseColor("#0B2A21"));
        logoCard.setStrokeWidth(dp(activity, 3));
        logoCard.setStrokeColor(Color.parseColor("#FBBF24"));
        logoCard.setAlpha(0f);
        logoCard.setScaleX(0.45f);
        logoCard.setScaleY(0.45f);
        logoCard.setRotation(-10f);

        FrameLayout logoInner = new FrameLayout(activity);
        ImageView ivLogo = new ImageView(activity);
        ivLogo.setImageResource(R.drawable.logo);
        ivLogo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logoInner.addView(ivLogo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // شريط اللمعة السينمائية المائل فوق اللوجو
        View sheenBar = new View(activity);
        GradientDrawable sheenBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x00FFFFFF, 0x88FFFFFF, 0x00FFFFFF});
        sheenBar.setBackground(sheenBg);
        sheenBar.setRotation(25f);
        sheenBar.setTranslationX(-dp(activity, 160));
        logoInner.addView(sheenBar, new FrameLayout.LayoutParams(dp(activity, 54), dp(activity, 190)));

        logoCard.addView(logoInner);
        medallionStage.addView(logoCard);
        centerCol.addView(medallionStage);

        // اسم التطبيق
        TextView tvTitle = new TextView(activity);
        tvTitle.setText("شبرامنت لايف ✦");
        tvTitle.setTextSize(28f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setShadowLayer(12f, 0f, 3f, Color.parseColor("#66000000"));
        tvTitle.setAlpha(0f);
        tvTitle.setTranslationY(dp(activity, 24));
        LinearLayout.LayoutParams ttLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ttLp.topMargin = dp(activity, 18);
        ttLp.gravity = Gravity.CENTER_HORIZONTAL;
        centerCol.addView(tvTitle, ttLp);

        // خط فاصل ذهبي زمردي متمدد من المنتصف
        View accentLine = new View(activity);
        GradientDrawable lineBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor("#0010B981"), Color.parseColor("#FBBF24"), Color.parseColor("#0010B981")});
        lineBg.setCornerRadius(dp(activity, 3));
        accentLine.setBackground(lineBg);
        accentLine.setScaleX(0f);
        LinearLayout.LayoutParams alLp = new LinearLayout.LayoutParams(dp(activity, 150), dp(activity, 3));
        alLp.topMargin = dp(activity, 10);
        alLp.gravity = Gravity.CENTER_HORIZONTAL;
        centerCol.addView(accentLine, alLp);

        // الشعار التعريفي
        TextView tvSub = new TextView(activity);
        tvSub.setText("دليلك الذكي • مجتمعك الخدمي المتكامل");
        tvSub.setTextSize(14f);
        tvSub.setTextColor(Color.parseColor("#D1FAE5"));
        tvSub.setGravity(Gravity.CENTER);
        tvSub.setAlpha(0f);
        tvSub.setTranslationY(dp(activity, 16));
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsLp.topMargin = dp(activity, 10);
        tsLp.gravity = Gravity.CENTER_HORIZONTAL;
        centerCol.addView(tvSub, tsLp);

        // شارة سفلية أنيقة
        TextView tvFooter = new TextView(activity);
        tvFooter.setText("مدعوم بذكاء Gemini ✦ شبرامنت والجيزة");
        tvFooter.setTextSize(12f);
        tvFooter.setTypeface(null, Typeface.BOLD);
        tvFooter.setTextColor(Color.parseColor("#FDE68A"));
        tvFooter.setPadding(dp(activity, 16), dp(activity, 7), dp(activity, 16), dp(activity, 7));
        GradientDrawable fBg = new GradientDrawable();
        fBg.setColor(Color.parseColor("#24FFFFFF"));
        fBg.setCornerRadius(dp(activity, 20));
        fBg.setStroke(dp(activity, 1), Color.parseColor("#44FBBF24"));
        tvFooter.setBackground(fBg);
        tvFooter.setAlpha(0f);
        FrameLayout.LayoutParams fLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        fLp.bottomMargin = dp(activity, 44);
        overlay.addView(tvFooter, fLp);

        decor.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 3) تسلسل الحركات السينمائية
        ValueAnimator bgPulse = ValueAnimator.ofFloat(0f, 1f);
        bgPulse.setDuration(1900);
        bgPulse.setInterpolator(new AccelerateDecelerateInterpolator());
        bgPulse.addUpdateListener(a -> backdrop.setProgress((float) a.getAnimatedValue()));
        bgPulse.start();

        AnimatorSet logoEnter = new AnimatorSet();
        logoEnter.playTogether(
                ObjectAnimator.ofFloat(logoCard, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(logoCard, View.SCALE_X, 0.45f, 1f),
                ObjectAnimator.ofFloat(logoCard, View.SCALE_Y, 0.45f, 1f),
                ObjectAnimator.ofFloat(logoCard, View.ROTATION, -10f, 0f)
        );
        logoEnter.setDuration(720);
        logoEnter.setInterpolator(new OvershootInterpolator(1.35f));

        AnimatorSet haloAnim = new AnimatorSet();
        haloAnim.playTogether(
                ObjectAnimator.ofFloat(outerHalo, View.ALPHA, 0f, 0.9f, 0.4f),
                ObjectAnimator.ofFloat(outerHalo, View.SCALE_X, 0.55f, 1.18f),
                ObjectAnimator.ofFloat(outerHalo, View.SCALE_Y, 0.55f, 1.18f)
        );
        haloAnim.setStartDelay(140);
        haloAnim.setDuration(1050);
        haloAnim.setInterpolator(new DecelerateInterpolator());

        ObjectAnimator sheenAnim = ObjectAnimator.ofFloat(
                sheenBar, View.TRANSLATION_X, -dp(activity, 160), dp(activity, 175));
        sheenAnim.setStartDelay(540);
        sheenAnim.setDuration(680);
        sheenAnim.setInterpolator(new AccelerateDecelerateInterpolator());

        AnimatorSet titleAnim = new AnimatorSet();
        titleAnim.playTogether(
                ObjectAnimator.ofFloat(tvTitle, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(tvTitle, View.TRANSLATION_Y, dp(activity, 24), 0f)
        );
        titleAnim.setStartDelay(360);
        titleAnim.setDuration(520);
        titleAnim.setInterpolator(new DecelerateInterpolator());

        ObjectAnimator lineAnim = ObjectAnimator.ofFloat(accentLine, View.SCALE_X, 0f, 1f);
        lineAnim.setStartDelay(560);
        lineAnim.setDuration(460);
        lineAnim.setInterpolator(new DecelerateInterpolator());

        AnimatorSet subAnim = new AnimatorSet();
        subAnim.playTogether(
                ObjectAnimator.ofFloat(tvSub, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(tvSub, View.TRANSLATION_Y, dp(activity, 16), 0f),
                ObjectAnimator.ofFloat(tvFooter, View.ALPHA, 0f, 1f)
        );
        subAnim.setStartDelay(650);
        subAnim.setDuration(500);
        subAnim.setInterpolator(new DecelerateInterpolator());

        AnimatorSet master = new AnimatorSet();
        master.playTogether(logoEnter, haloAnim, sheenAnim, titleAnim, lineAnim, subAnim);
        master.start();

        final boolean[] dismissed = {false};
        final Handler handler = new Handler(Looper.getMainLooper());
        final Runnable dismissAction = () -> {
            if (dismissed[0]) return;
            dismissed[0] = true;
            handler.removeCallbacksAndMessages(null);
            if (overlay.getParent() == null) return;
            AnimatorSet exit = new AnimatorSet();
            exit.playTogether(
                    ObjectAnimator.ofFloat(overlay, View.ALPHA, overlay.getAlpha(), 0f),
                    ObjectAnimator.ofFloat(logoCard, View.SCALE_X, logoCard.getScaleX(), 1.12f),
                    ObjectAnimator.ofFloat(logoCard, View.SCALE_Y, logoCard.getScaleY(), 1.12f)
            );
            exit.setDuration(380);
            exit.setInterpolator(new DecelerateInterpolator());
            exit.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (overlay.getParent() instanceof ViewGroup) {
                        ((ViewGroup) overlay.getParent()).removeView(overlay);
                    }
                }
            });
            exit.start();
        };

        overlay.setOnClickListener(v -> dismissAction.run());
        handler.postDelayed(dismissAction, 1850L);
    }

    private static final class CinematicBackdropView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress = 0f;

        CinematicBackdropView(Context ctx) {
            super(ctx);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(ctx, 1));
            starPaint.setStyle(Paint.Style.FILL);
        }

        void setProgress(float p) {
            this.progress = p;
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f;
            float cy = h * 0.44f;

            bgPaint.setShader(new LinearGradient(
                    0f, 0f, w, h,
                    new int[]{Color.parseColor("#041913"), Color.parseColor("#083327"), Color.parseColor("#0B1320")},
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, bgPaint);

            float maxR = Math.max(w, h) * 0.48f;
            float auraR = maxR * (0.45f + 0.35f * progress);
            glowPaint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, auraR),
                    new int[]{Color.parseColor("#4D10B981"), Color.parseColor("#1EFBBF24"), Color.TRANSPARENT},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, auraR, glowPaint);

            // حلقات موجة ضوئية سينمائية متسعة
            for (int i = 0; i < 3; i++) {
                float phase = (progress + i * 0.33f) % 1f;
                float rr = dp(getContext(), 74) + phase * dp(getContext(), 145);
                int alpha = Math.max(0, Math.min(110, Math.round((1f - phase) * 110f)));
                ringPaint.setColor(Color.argb(alpha, 251, 191, 36));
                canvas.drawCircle(cx, cy, rr, ringPaint);
            }

            // نجوم ولمعات خفيفة في الخلفية
            float[][] stars = {
                    {0.18f, 0.20f, 2.2f}, {0.82f, 0.24f, 2.6f}, {0.14f, 0.68f, 2.0f},
                    {0.86f, 0.62f, 2.4f}, {0.30f, 0.14f, 1.8f}, {0.72f, 0.78f, 2.1f}
            };
            for (int i = 0; i < stars.length; i++) {
                float twinkle = 0.35f + 0.65f * Math.abs((float) Math.sin((progress * Math.PI * 2.0) + i));
                starPaint.setColor(Color.argb(Math.round(twinkle * 185f), 253, 230, 138));
                canvas.drawCircle(w * stars[i][0], h * stars[i][1], dp(getContext(), 1) * stars[i][2], starPaint);
            }
        }
    }

    private static int dp(Context ctx, int val) {
        return ShabramantModelsAndUtils.dp(ctx, val);
    }
}
