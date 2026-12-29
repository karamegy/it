package io.github.karamegy.it;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

/**
 * منظومة الواجهات السينمائية الفاخرة لشبرامنت لايف:
 * 1) عارض الصور السينمائي بملء الشاشة مع التكبير باللمس (Pinch-to-Zoom & Double-Tap) وشريط زجاجي عائم.
 * 2) بطاقات الحالات الطولية العصرية (Modern Tall Story Cards) بأسلوب التطبيقات العالمية.
 * 3) عارض الحالات الغامر بملء الشاشة مع شريط تقدم متحرك وتدرجات ضوئية وشريط تفاعل زجاجي عائم.
 */
public final class ShabramantLuxuryMediaUi {

    public static final class ActionSpec {
        public final String label;
        public final String bgHex;
        public final String textHex;
        public final boolean dismissOnClick;
        public final Runnable onClick;

        public ActionSpec(@NonNull String label, @NonNull String bgHex, @NonNull String textHex,
                          boolean dismissOnClick, @NonNull Runnable onClick) {
            this.label = label;
            this.bgHex = bgHex;
            this.textHex = textHex;
            this.dismissOnClick = dismissOnClick;
            this.onClick = onClick;
        }
    }

    private ShabramantLuxuryMediaUi() {}

    // ==================== 1) عارض الصور السينمائي بملء الشاشة (Pinch & Double-Tap Zoom) ====================

    public static void showCinematicPhotoViewer(
            @NonNull AppCompatActivity act,
            @Nullable String title,
            @Nullable String subtitle,
            @Nullable String badgeText,
            @NonNull String imageUrl,
            boolean canDeletePhoto,
            @Nullable Runnable onDeletePhoto,
            @Nullable List<ActionSpec> extraActions) {
        if (act.isFinishing() || act.isDestroyed() || TextUtils.isEmpty(imageUrl)) return;

        Dialog dlg = createFullscreenDarkDialog(act);

        FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(Color.parseColor("#060A12"));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // مؤشر تحميل خفيف لحين اكتمال الصورة
        ProgressBar loader = new ProgressBar(act);
        FrameLayout.LayoutParams ldLp = new FrameLayout.LayoutParams(dp(act, 38), dp(act, 38), Gravity.CENTER);
        loader.setLayoutParams(ldLp);
        root.addView(loader);

        // الصورة التفاعلية القابلة للتكبير والتحريك بسلاسة
        ZoomableImageView iv = new ZoomableImageView(act);
        iv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Glide.with(act)
                .load(imageUrl)
                .into(new com.bumptech.glide.request.target.CustomTarget<Drawable>() {
                    @Override
                    public void onResourceReady(@NonNull Drawable resource,
                                                @Nullable com.bumptech.glide.request.transition.Transition<? super Drawable> transition) {
                        loader.setVisibility(View.GONE);
                        iv.setImageDrawable(resource);
                        iv.resetZoom();
                        iv.setAlpha(0f);
                        iv.animate().alpha(1f).setDuration(220).start();
                    }

                    @Override
                    public void onLoadCleared(@Nullable Drawable placeholder) {
                        iv.setImageDrawable(placeholder);
                    }

                    @Override
                    public void onLoadFailed(@Nullable Drawable errorDrawable) {
                        loader.setVisibility(View.GONE);
                    }
                });
        root.addView(iv);

        // الشريط العلوي الزجاجي مع تدرج علوي سينمائي
        LinearLayout topScrim = new LinearLayout(act);
        topScrim.setOrientation(LinearLayout.HORIZONTAL);
        topScrim.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable topGrad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#E6060A12"), Color.parseColor("#66060A12"), Color.TRANSPARENT});
        topScrim.setBackground(topGrad);
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        topScrim.setLayoutParams(topLp);

        TextView btnClose = makeGlassCircleBtn(act, "✕", "#38FFFFFF", Color.WHITE);
        btnClose.setOnClickListener(v -> dlg.dismiss());
        topScrim.addView(btnClose);

        TextView tvZoomHint = new TextView(act);
        tvZoomHint.setText("اسحب أو اضغط مرتين للتكبير");
        tvZoomHint.setTextSize(11.5f);
        tvZoomHint.setTextColor(Color.parseColor("#CBD5E1"));
        tvZoomHint.setGravity(Gravity.CENTER);
        tvZoomHint.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topScrim.addView(tvZoomHint);

        TextView btnShare = makeGlassPill(act, "مشاركة 📤", "#33FFFFFF", Color.WHITE);
        btnShare.setOnClickListener(v -> {
            Intent sh = new Intent(Intent.ACTION_SEND);
            sh.setType("text/plain");
            String body = (!TextUtils.isEmpty(title) ? title + "\n" : "")
                    + (!TextUtils.isEmpty(subtitle) ? subtitle + "\n" : "")
                    + imageUrl + "\n— شبرامنت لايف";
            sh.putExtra(Intent.EXTRA_TEXT, body);
            act.startActivity(Intent.createChooser(sh, "مشاركة الصورة"));
        });
        topScrim.addView(btnShare);

        if (canDeletePhoto && onDeletePhoto != null) {
            TextView btnDel = makeGlassPill(act, "حذف 🗑️", "#55EF4444", Color.parseColor("#FECACA"));
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.setMarginStart(dp(act, 6));
            btnDel.setLayoutParams(dLp);
            btnDel.setOnClickListener(v -> new AlertDialog.Builder(act)
                    .setTitle("تأكيد حذف الصورة")
                    .setMessage("هل تريد حذف هذه الصورة نهائياً؟")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("حذف نهائي", (d2, w2) -> {
                        dlg.dismiss();
                        onDeletePhoto.run();
                    })
                    .show());
            topScrim.addView(btnDel);
        }
        root.addView(topScrim);

        // الشريط السفلي الزجاجي للتفاصيل والأزرار
        boolean hasBottom = !TextUtils.isEmpty(title) || !TextUtils.isEmpty(subtitle)
                || !TextUtils.isEmpty(badgeText) || (extraActions != null && !extraActions.isEmpty());
        LinearLayout bottomScrim = new LinearLayout(act);
        bottomScrim.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable botGrad = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.parseColor("#F0060A12"), Color.parseColor("#99060A12"), Color.TRANSPARENT});
        bottomScrim.setBackground(botGrad);
        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        bottomScrim.setLayoutParams(botLp);

        if (hasBottom) {
            LinearLayout glassCard = new LinearLayout(act);
            glassCard.setOrientation(LinearLayout.VERTICAL);
            glassCard.setPadding(dp(act, 16), dp(act, 14), dp(act, 16), dp(act, 14));
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setCornerRadius(dp(act, 22));
            cardBg.setColor(Color.parseColor("#CC0F172A"));
            cardBg.setStroke(dp(act, 1), Color.parseColor("#4010B981"));
            glassCard.setBackground(cardBg);

            if (!TextUtils.isEmpty(badgeText)) {
                TextView tvBadge = makeGlassPill(act, badgeText, "#2610B981", Color.parseColor("#6EE7B7"));
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bLp.bottomMargin = dp(act, 6);
                tvBadge.setLayoutParams(bLp);
                glassCard.addView(tvBadge);
            }
            if (!TextUtils.isEmpty(title)) {
                TextView tvT = new TextView(act);
                tvT.setText(title);
                tvT.setTextSize(16.5f);
                tvT.setTypeface(null, Typeface.BOLD);
                tvT.setTextColor(Color.WHITE);
                glassCard.addView(tvT);
            }
            if (!TextUtils.isEmpty(subtitle)) {
                TextView tvS = new TextView(act);
                tvS.setText(subtitle);
                tvS.setTextSize(13f);
                tvS.setTextColor(Color.parseColor("#A7F3D0"));
                tvS.setPadding(0, dp(act, 4), 0, 0);
                glassCard.addView(tvS);
            }
            if (extraActions != null && !extraActions.isEmpty()) {
                HorizontalScrollView hs = new HorizontalScrollView(act);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout actRow = new LinearLayout(act);
                actRow.setOrientation(LinearLayout.HORIZONTAL);
                actRow.setPadding(0, dp(act, 12), 0, 0);
                for (ActionSpec spec : extraActions) {
                    MaterialButton btn = ShabramantModelsAndUtils.createActionButton(
                            act, spec.label, spec.bgHex, spec.textHex);
                    btn.setOnClickListener(v -> {
                        if (spec.dismissOnClick) dlg.dismiss();
                        spec.onClick.run();
                    });
                    actRow.addView(btn);
                }
                hs.addView(actRow);
                glassCard.addView(hs);
            }
            bottomScrim.addView(glassCard);
            root.addView(bottomScrim);
        }

        // إخفاء/إظهار الواجهة الزجاجية عند النقر المفرد للاستمتاع بالصورة كاملة
        final boolean[] chromeVisible = {true};
        iv.setOnSingleTapListener(() -> {
            chromeVisible[0] = !chromeVisible[0];
            float targetAlpha = chromeVisible[0] ? 1f : 0f;
            topScrim.animate().alpha(targetAlpha).setDuration(180).start();
            if (hasBottom) bottomScrim.animate().alpha(targetAlpha).setDuration(180).start();
        });

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            topScrim.setPadding(dp(act, 14) + sys.left, sys.top + dp(act, 12), dp(act, 14) + sys.right, dp(act, 16));
            bottomScrim.setPadding(dp(act, 14) + sys.left, dp(act, 16), dp(act, 14) + sys.right, sys.bottom + dp(act, 16));
            return insets;
        });

        dlg.setContentView(root);
        dlg.show();
    }

    // ==================== 2) بطاقات الحالات الطولية العصرية (Tall Story Cards) ====================

    public static View createAddStoryCard(@NonNull AppCompatActivity act,
                                          @NonNull String title,
                                          @NonNull String subtitle,
                                          @NonNull Runnable onClick) {
        MaterialCardView card = new MaterialCardView(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(act, 98), dp(act, 140));
        lp.setMarginEnd(dp(act, 10));
        card.setLayoutParams(lp);
        card.setRadius(dp(act, 20));
        card.setCardElevation(dp(act, 2));
        card.setStrokeWidth(dp(act, 1));
        card.setStrokeColor(Color.parseColor("#66FBBF24"));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> onClick.run());

        LinearLayout inner = new LinearLayout(act);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER);
        inner.setPadding(dp(act, 8), dp(act, 12), dp(act, 8), dp(act, 10));
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#064E3B"), Color.parseColor("#0F766E"), Color.parseColor("#0D9488")});
        inner.setBackground(grad);

        TextView plusCircle = new TextView(act);
        plusCircle.setText("+");
        plusCircle.setTextSize(24f);
        plusCircle.setTypeface(null, Typeface.BOLD);
        plusCircle.setTextColor(Color.parseColor("#064E3B"));
        plusCircle.setGravity(Gravity.CENTER);
        GradientDrawable cBg = new GradientDrawable();
        cBg.setShape(GradientDrawable.OVAL);
        cBg.setColor(Color.parseColor("#FDE68A"));
        plusCircle.setBackground(cBg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(act, 44), dp(act, 44));
        pLp.bottomMargin = dp(act, 10);
        plusCircle.setLayoutParams(pLp);
        inner.addView(plusCircle);

        TextView tvT = new TextView(act);
        tvT.setText(title);
        tvT.setTextSize(12f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(Color.WHITE);
        tvT.setGravity(Gravity.CENTER);
        tvT.setMaxLines(1);
        inner.addView(tvT);

        TextView tvSub = new TextView(act);
        tvSub.setText(subtitle);
        tvSub.setTextSize(9.5f);
        tvSub.setTextColor(Color.parseColor("#A7F3D0"));
        tvSub.setGravity(Gravity.CENTER);
        tvSub.setMaxLines(1);
        tvSub.setPadding(0, dp(act, 2), 0, 0);
        inner.addView(tvSub);

        card.addView(inner);
        return card;
    }

    public static View createLuxuryStoryCard(@NonNull AppCompatActivity act,
                                             @NonNull String title,
                                             @Nullable String badgeText,
                                             @Nullable String imageUrl,
                                             @NonNull String gradStartHex,
                                             @NonNull String gradEndHex,
                                             @NonNull String ringAccentHex,
                                             @NonNull Runnable onClick) {
        MaterialCardView card = new MaterialCardView(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(act, 102), dp(act, 140));
        lp.setMarginEnd(dp(act, 10));
        card.setLayoutParams(lp);
        card.setRadius(dp(act, 20));
        card.setCardElevation(dp(act, 2));
        card.setStrokeWidth(dp(act, 2));
        card.setStrokeColor(Color.parseColor(ringAccentHex));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> onClick.run());

        FrameLayout box = new FrameLayout(act);
        box.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (!TextUtils.isEmpty(imageUrl) && !act.isFinishing() && !act.isDestroyed()) {
            ImageView iv = new ImageView(act);
            iv.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(act).load(imageUrl).centerCrop().into(iv);
            box.addView(iv);
        } else {
            View bg = new View(act);
            bg.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            GradientDrawable gd = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Color.parseColor(gradStartHex), Color.parseColor(gradEndHex)});
            bg.setBackground(gd);
            box.addView(bg);

            // نص معاينة لطيف في الوسط للحالات النصية
            TextView tvCenter = new TextView(act);
            tvCenter.setText(TextUtils.isEmpty(badgeText) ? title : badgeText);
            tvCenter.setTextSize(11.5f);
            tvCenter.setTypeface(null, Typeface.BOLD);
            tvCenter.setTextColor(Color.WHITE);
            tvCenter.setGravity(Gravity.CENTER);
            tvCenter.setMaxLines(3);
            tvCenter.setEllipsize(TextUtils.TruncateAt.END);
            tvCenter.setPadding(dp(act, 8), dp(act, 30), dp(act, 8), dp(act, 28));
            box.addView(tvCenter);
        }

        // تدرج سفلي داكن لإبراز الاسم والشارة بوضوح عالٍ
        View scrim = new View(act);
        scrim.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 70), Gravity.BOTTOM));
        scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.parseColor("#E6060A12"), Color.parseColor("#55060A12"), Color.TRANSPARENT}));
        box.addView(scrim);

        // حلقة أيقونة/حرف علوية مميزة مثل قصص إنستجرام
        String initial = title.isEmpty() ? "✦" : title.substring(0, 1);
        TextView avatarRing = new TextView(act);
        avatarRing.setText(initial);
        avatarRing.setTextSize(12f);
        avatarRing.setTypeface(null, Typeface.BOLD);
        avatarRing.setTextColor(Color.WHITE);
        avatarRing.setGravity(Gravity.CENTER);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setShape(GradientDrawable.OVAL);
        avBg.setColor(Color.parseColor("#CC0F172A"));
        avBg.setStroke(dp(act, 2), Color.parseColor(ringAccentHex));
        avatarRing.setBackground(avBg);
        FrameLayout.LayoutParams avLp = new FrameLayout.LayoutParams(dp(act, 30), dp(act, 30), Gravity.TOP | Gravity.START);
        avLp.setMargins(dp(act, 8), dp(act, 8), dp(act, 8), 0);
        avatarRing.setLayoutParams(avLp);
        box.addView(avatarRing);

        // شارة سريعة في الأسفل + الاسم
        LinearLayout botInfo = new LinearLayout(act);
        botInfo.setOrientation(LinearLayout.VERTICAL);
        botInfo.setPadding(dp(act, 8), 0, dp(act, 8), dp(act, 8));
        FrameLayout.LayoutParams biLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        botInfo.setLayoutParams(biLp);

        if (!TextUtils.isEmpty(badgeText) && !TextUtils.isEmpty(imageUrl)) {
            TextView tvChip = new TextView(act);
            tvChip.setText(badgeText);
            tvChip.setTextSize(9f);
            tvChip.setTypeface(null, Typeface.BOLD);
            tvChip.setTextColor(Color.parseColor("#FEF3C7"));
            tvChip.setMaxLines(1);
            tvChip.setEllipsize(TextUtils.TruncateAt.END);
            botInfo.addView(tvChip);
        }

        TextView tvName = new TextView(act);
        tvName.setText(title);
        tvName.setTextSize(11f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(Color.WHITE);
        tvName.setMaxLines(1);
        tvName.setEllipsize(TextUtils.TruncateAt.END);
        botInfo.addView(tvName);

        box.addView(botInfo);
        card.addView(box);
        return card;
    }

    // ==================== 3) عارض الحالات الغامر بملء الشاشة (Full-Screen Story Viewer) ====================

    public static Dialog showImmersiveStoryViewer(
            @NonNull AppCompatActivity act,
            @NonNull String authorName,
            @NonNull String timeOrMeta,
            @Nullable String badgeText,
            @Nullable String caption,
            @Nullable String imageUrl,
            @NonNull String gradStartHex,
            @NonNull String gradEndHex,
            @Nullable View customActionRowView) {
        if (act.isFinishing() || act.isDestroyed()) return null;

        Dialog dlg = createFullscreenDarkDialog(act);

        FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(Color.parseColor("#060A12"));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 1) خلفية الحالة (صورة بملء الشاشة أو لوحة تدرج سينمائية للنصوص)
        if (!TextUtils.isEmpty(imageUrl)) {
            ImageView iv = new ImageView(act);
            iv.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Glide.with(act).load(imageUrl).into(iv);
            // النقر على الصورة يفتحها بتكبير كامل لو أراد المستخدم فحص التفاصيل
            iv.setOnClickListener(v -> showCinematicPhotoViewer(
                    act, authorName, caption, badgeText, imageUrl, false, null, null));
            root.addView(iv);
        } else {
            LinearLayout textCanvas = new LinearLayout(act);
            textCanvas.setOrientation(LinearLayout.VERTICAL);
            textCanvas.setGravity(Gravity.CENTER);
            textCanvas.setPadding(dp(act, 28), dp(act, 90), dp(act, 28), dp(act, 140));
            textCanvas.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Color.parseColor(gradStartHex), Color.parseColor(gradEndHex), Color.parseColor("#0B1120")});
            textCanvas.setBackground(bg);

            TextView tvBig = new TextView(act);
            tvBig.setText(TextUtils.isEmpty(caption) ? authorName : caption);
            tvBig.setTextSize(24f);
            tvBig.setTypeface(null, Typeface.BOLD);
            tvBig.setTextColor(Color.WHITE);
            tvBig.setGravity(Gravity.CENTER);
            tvBig.setShadowLayer(12f, 0f, 4f, Color.parseColor("#66000000"));
            textCanvas.addView(tvBig);
            root.addView(textCanvas);
        }

        // 2) الهيدر العلوي مع شريط التقدم المتحرك (Instagram Story Bar)
        LinearLayout topWrap = new LinearLayout(act);
        topWrap.setOrientation(LinearLayout.VERTICAL);
        topWrap.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#E6060A12"), Color.parseColor("#66060A12"), Color.TRANSPARENT}));
        topWrap.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // شريط تقدم الحالة المتحرك
        FrameLayout track = new FrameLayout(act);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 3));
        trLp.bottomMargin = dp(act, 12);
        track.setLayoutParams(trLp);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(act, 2));
        trackBg.setColor(Color.parseColor("#44FFFFFF"));
        track.setBackground(trackBg);

        View fill = new View(act);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dp(act, 2));
        fillBg.setColor(Color.parseColor("#10B981"));
        fill.setBackground(fillBg);
        fill.setLayoutParams(new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));
        track.addView(fill);
        topWrap.addView(track);

        // صف بيانات صاحب الحالة + زر الإغلاق
        LinearLayout authorRow = new LinearLayout(act);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);

        String initial = authorName.isEmpty() ? "✦" : authorName.substring(0, 1);
        TextView av = new TextView(act);
        av.setText(initial);
        av.setTextSize(15f);
        av.setTypeface(null, Typeface.BOLD);
        av.setTextColor(Color.WHITE);
        av.setGravity(Gravity.CENTER);
        GradientDrawable avBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor(gradStartHex), Color.parseColor(gradEndHex)});
        avBg.setShape(GradientDrawable.OVAL);
        avBg.setStroke(dp(act, 2), Color.parseColor("#6EE7B7"));
        av.setBackground(avBg);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(act, 40), dp(act, 40));
        avLp.setMarginEnd(dp(act, 10));
        av.setLayoutParams(avLp);
        authorRow.addView(av);

        LinearLayout metaCol = new LinearLayout(act);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        metaCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvName = new TextView(act);
        tvName.setText(authorName);
        tvName.setTextSize(15f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(Color.WHITE);
        metaCol.addView(tvName);

        TextView tvTime = new TextView(act);
        tvTime.setText(timeOrMeta);
        tvTime.setTextSize(11.5f);
        tvTime.setTextColor(Color.parseColor("#A7F3D0"));
        metaCol.addView(tvTime);
        authorRow.addView(metaCol);

        TextView btnClose = makeGlassCircleBtn(act, "✕", "#38FFFFFF", Color.WHITE);
        btnClose.setOnClickListener(v -> dlg.dismiss());
        authorRow.addView(btnClose);
        topWrap.addView(authorRow);
        root.addView(topWrap);

        // 3) البطاقة السفلية الزجاجية (الوصف + شريط التفاعل والأزرار)
        LinearLayout botWrap = new LinearLayout(act);
        botWrap.setOrientation(LinearLayout.VERTICAL);
        botWrap.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.parseColor("#F2060A12"), Color.parseColor("#B3060A12"), Color.TRANSPARENT}));
        botWrap.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        LinearLayout dock = new LinearLayout(act);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setPadding(dp(act, 16), dp(act, 14), dp(act, 16), dp(act, 14));
        GradientDrawable dockBg = new GradientDrawable();
        dockBg.setCornerRadius(dp(act, 24));
        dockBg.setColor(Color.parseColor("#CC0F172A"));
        dockBg.setStroke(dp(act, 1), Color.parseColor("#4010B981"));
        dock.setBackground(dockBg);

        if (!TextUtils.isEmpty(badgeText)) {
            TextView tvBadge = makeGlassPill(act, badgeText, "#33F59E0B", Color.parseColor("#FDE68A"));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.bottomMargin = dp(act, 6);
            tvBadge.setLayoutParams(bLp);
            dock.addView(tvBadge);
        }

        if (!TextUtils.isEmpty(imageUrl) && !TextUtils.isEmpty(caption)) {
            TextView tvCap = new TextView(act);
            tvCap.setText(caption);
            tvCap.setTextSize(14.5f);
            tvCap.setTextColor(Color.WHITE);
            tvCap.setPadding(0, 0, 0, dp(act, 8));
            dock.addView(tvCap);
        }

        if (customActionRowView != null) {
            dock.addView(customActionRowView);
        }
        botWrap.addView(dock);
        root.addView(botWrap);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            topWrap.setPadding(dp(act, 14) + sys.left, sys.top + dp(act, 12), dp(act, 14) + sys.right, dp(act, 18));
            botWrap.setPadding(dp(act, 14) + sys.left, dp(act, 16), dp(act, 14) + sys.right, sys.bottom + dp(act, 16));
            return insets;
        });

        // أنيميشن شريط التقدم (يمتلئ بسلاسة خلال 8 ثوانٍ بدون إغلاق مفاجئ يزعج القارئ)
        final ValueAnimator[] animHolder = new ValueAnimator[1];
        track.post(() -> {
            if (!dlg.isShowing() || act.isFinishing() || act.isDestroyed()) return;
            int fullW = track.getWidth();
            if (fullW <= 0) return;
            ValueAnimator va = ValueAnimator.ofInt(0, fullW);
            va.setDuration(8000L);
            va.setInterpolator(new LinearInterpolator());
            va.addUpdateListener(a -> {
                ViewGroup.LayoutParams flp = fill.getLayoutParams();
                flp.width = (int) a.getAnimatedValue();
                fill.setLayoutParams(flp);
            });
            va.start();
            animHolder[0] = va;
        });

        dlg.setOnDismissListener(d -> {
            if (animHolder[0] != null) {
                animHolder[0].cancel();
                animHolder[0] = null;
            }
        });

        dlg.setContentView(root);
        dlg.show();
        return dlg;
    }

    // ==================== أدوات مساعدة وعارض التكبير التفاعلي ====================

    private static Dialog createFullscreenDarkDialog(@NonNull AppCompatActivity act) {
        Dialog dlg = new Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.parseColor("#060A12")));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
        }
        return dlg;
    }

    private static TextView makeGlassCircleBtn(@NonNull Context ctx, @NonNull String symbol,
                                               @NonNull String bgHex, int textColor) {
        TextView tv = new TextView(ctx);
        tv.setText(symbol);
        tv.setTextSize(16f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor(bgHex));
        tv.setBackground(bg);
        tv.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, 38), dp(ctx, 38)));
        return tv;
    }

    public static TextView makeGlassPill(@NonNull Context ctx, @NonNull String label,
                                         @NonNull String bgHex, int textColor) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(textColor);
        tv.setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(ctx, 18));
        bg.setColor(Color.parseColor(bgHex));
        tv.setBackground(bg);
        return tv;
    }

    private static int dp(@NonNull Context ctx, int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    /**
     * ImageView مدمج وخفيف يدعم Pinch-to-Zoom حتى 4x + Double-Tap للتكبير/الإرجاع + التحريك السلس.
     */
    private static final class ZoomableImageView extends AppCompatImageView {
        private final Matrix drawMatrix = new Matrix();
        private final float[] matrixVals = new float[9];
        private final ScaleGestureDetector scaleDetector;
        private final GestureDetector gestureDetector;
        private final PointF lastTouch = new PointF();
        private float currentScale = 1f;
        private float baseScale = 1f;
        private boolean dragging = false;
        @Nullable private Runnable singleTapListener;

        ZoomableImageView(@NonNull Context context) {
            super(context);
            setScaleType(ScaleType.MATRIX);
            scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    float factor = detector.getScaleFactor();
                    float target = currentScale * factor;
                    if (target < 1f) factor = 1f / currentScale;
                    else if (target > 4f) factor = 4f / currentScale;
                    currentScale = Math.max(1f, Math.min(4f, currentScale * factor));
                    drawMatrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                    constrainTranslation();
                    setImageMatrix(drawMatrix);
                    return true;
                }
            });
            gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    if (currentScale > 1.2f) {
                        animateZoomTo(1f, e.getX(), e.getY());
                    } else {
                        animateZoomTo(2.4f, e.getX(), e.getY());
                    }
                    return true;
                }

                @Override
                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (singleTapListener != null) singleTapListener.run();
                    return true;
                }
            });
        }

        void setOnSingleTapListener(@Nullable Runnable r) {
            this.singleTapListener = r;
        }

        void resetZoom() {
            Drawable d = getDrawable();
            int vw = getWidth();
            int vh = getHeight();
            if (d == null || vw <= 0 || vh <= 0) return;
            int dw = d.getIntrinsicWidth();
            int dh = d.getIntrinsicHeight();
            if (dw <= 0 || dh <= 0) return;
            drawMatrix.reset();
            baseScale = Math.min((float) vw / dw, (float) vh / dh);
            float dx = (vw - dw * baseScale) * 0.5f;
            float dy = (vh - dh * baseScale) * 0.5f;
            drawMatrix.postScale(baseScale, baseScale);
            drawMatrix.postTranslate(dx, dy);
            currentScale = 1f;
            setImageMatrix(drawMatrix);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            resetZoom();
        }

        private void animateZoomTo(float targetScale, float focusX, float focusY) {
            float startScale = currentScale;
            ValueAnimator va = ValueAnimator.ofFloat(startScale, targetScale);
            va.setDuration(220);
            va.setInterpolator(new DecelerateInterpolator());
            va.addUpdateListener(a -> {
                float s = (float) a.getAnimatedValue();
                float delta = s / currentScale;
                currentScale = s;
                if (targetScale <= 1.01f && s <= 1.02f) {
                    resetZoom();
                } else {
                    drawMatrix.postScale(delta, delta, focusX, focusY);
                    constrainTranslation();
                    setImageMatrix(drawMatrix);
                }
            });
            va.start();
        }

        private void constrainTranslation() {
            Drawable d = getDrawable();
            if (d == null) return;
            drawMatrix.getValues(matrixVals);
            float transX = matrixVals[Matrix.MTRANS_X];
            float transY = matrixVals[Matrix.MTRANS_Y];
            float scaleX = matrixVals[Matrix.MSCALE_X];
            float imgW = d.getIntrinsicWidth() * scaleX;
            float imgH = d.getIntrinsicHeight() * scaleX;
            float vw = getWidth();
            float vh = getHeight();

            float fixX = 0f;
            if (imgW <= vw) {
                fixX = (vw - imgW) * 0.5f - transX;
            } else {
                if (transX > 0) fixX = -transX;
                else if (transX + imgW < vw) fixX = vw - (transX + imgW);
            }
            float fixY = 0f;
            if (imgH <= vh) {
                fixY = (vh - imgH) * 0.5f - transY;
            } else {
                if (transY > 0) fixY = -transY;
                else if (transY + imgH < vh) fixY = vh - (transY + imgH);
            }
            drawMatrix.postTranslate(fixX, fixY);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            scaleDetector.onTouchEvent(event);
            gestureDetector.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastTouch.set(event.getX(), event.getY());
                    dragging = true;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (dragging && !scaleDetector.isInProgress() && currentScale > 1.02f) {
                        float dx = event.getX() - lastTouch.x;
                        float dy = event.getY() - lastTouch.y;
                        drawMatrix.postTranslate(dx, dy);
                        constrainTranslation();
                        setImageMatrix(drawMatrix);
                        lastTouch.set(event.getX(), event.getY());
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_POINTER_UP:
                    dragging = false;
                    break;
            }
            return true;
        }
    }
}
