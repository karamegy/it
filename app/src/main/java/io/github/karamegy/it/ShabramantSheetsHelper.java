package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.text.InputFilter;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.ImageViewCompat;

import com.bumptech.glide.Glide;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.karamegy.it.ShabramantModelsAndUtils.ProductEntry;
import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;
import io.github.karamegy.it.databinding.BottomSheetBusinessProfileBinding;
import io.github.karamegy.it.databinding.BottomSheetReportDetailsBinding;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ShabramantSheetsHelper {

    private static final String COMMUNITY_PREFS = "shabramant_community_prefs";

    public interface HostCallbacks {
        String getCategoryLabel(String key);
        String getAppName();
        boolean isFavorite(String serviceId);
        void onToggleFavorite(ServiceItem item);
        boolean isNearestSortEnabled();
        float distanceMetersFromUser(LatLng target);
        Location getReferenceLocation();
        boolean canEditBusiness(ServiceItem item);
        boolean isAdmin();
        void onEditBusiness(ServiceItem item);
        default void onManageBusinessProducts(ServiceItem item) { onEditBusiness(item); }
        default ShabramantDynamicHelper.SectionItem getActiveAdForBusiness(ServiceItem item) { return null; }
        void onAdminEditReport(@NonNull ShabramantDynamicHelper.SectionItem report);
        void onFocusMapLocation(@NonNull LatLng target, float zoom, float tilt, float bearing);
        default void onShowInAppRoute(@NonNull LatLng target, @NonNull String label, @NonNull Runnable openExternalMaps) { openExternalMaps.run(); }
        default void onReportBusinessAbuse(@NonNull ServiceItem item) {}
        default void onReportItemAbuse(@NonNull ShabramantDynamicHelper.SectionItem report) {}
        default boolean isSignedInWithGoogle() { return false; }
        default void onRequireGoogleSignIn(@NonNull Runnable afterLogin) {}
        default void onPositiveEngagementEvent() {}
        default void onStartPrivateChat(@NonNull ServiceItem item) {}
        default boolean hasCouponForBusiness(@NonNull ServiceItem item) { return false; }
        default void onOpenBusinessCoupon(@NonNull ServiceItem item) {}
        default void onTrackBusinessMetric(@NonNull String serviceId, @NonNull String metric) {}
        default void onShareToPublicGroup(@NonNull ServiceItem item, ProductEntry product, String resolvedImgUrl) {}
    }

    private final AppCompatActivity activity;
    private final HostCallbacks callbacks;

    public ShabramantSheetsHelper(@NonNull AppCompatActivity activity, @NonNull HostCallbacks callbacks) {
        this.activity = activity;
        this.callbacks = callbacks;
    }

    // ==================== بطاقة النشاط التجاري في القائمة ====================

    public void addAnimatedServiceCard(LinearLayout parentContainer, ServiceItem item, long delayMs) {
        if (activity.isFinishing() || activity.isDestroyed() || parentContainer == null || item == null) return;

        final String resolvedThemeKey = ShabramantCardThemes.resolveTheme(activity, item.id, item.cardTheme);
        final ShabramantCardThemes.ThemeSpec vipTheme = ShabramantCardThemes.getTheme(resolvedThemeKey);
        final boolean isVip = vipTheme.isCustom();

        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(lp);
        card.setRadius(dp(isVip ? 20 : 18));
        card.setCardElevation(dp(isVip ? 5 : 1));
        if (isVip) {
            card.setCardBackgroundColor(Color.TRANSPARENT);
            card.setStrokeWidth(dp(2));
            card.setStrokeColor(vipTheme.strokeColor);
        } else {
            ShabramantModelsAndUtils.applyCardTheme(activity, card);
        }

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(14), dp(isVip ? 13 : 12), dp(14), dp(13));
        if (isVip) {
            container.setBackground(ShabramantCardThemes.createScenicBackdrop(activity, vipTheme.key, 20f));

            // شريط VIP العلوي المتألق فوق الخلفية الطبيعية/المستقبلية
            LinearLayout vipHeader = new LinearLayout(activity);
            vipHeader.setOrientation(LinearLayout.HORIZONTAL);
            vipHeader.setGravity(Gravity.CENTER_VERTICAL);
            vipHeader.setPadding(0, 0, 0, dp(8));
            vipHeader.addView(ShabramantCardThemes.createGlassBadge(
                    activity, vipTheme.badgeLabel,
                    Color.parseColor("#88040B14"), Color.WHITE, vipTheme.strokeColor));
            TextView tvVipGlow = new TextView(activity);
            tvVipGlow.setText("✨ حساب مميز");
            tvVipGlow.setTextSize(10.5f);
            tvVipGlow.setTypeface(null, Typeface.BOLD);
            tvVipGlow.setTextColor(vipTheme.accentColor);
            tvVipGlow.setGravity(Gravity.END);
            tvVipGlow.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            vipHeader.addView(tvVipGlow);
            container.addView(vipHeader);
        }

        // صف العنوان + الشعار + زر المفضلة
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        if (!item.logoUrl.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
            MaterialCardView logoWrap = new MaterialCardView(activity);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(46), dp(46));
            logoLp.setMarginEnd(dp(10));
            logoWrap.setLayoutParams(logoLp);
            logoWrap.setRadius(dp(14));
            logoWrap.setCardElevation(dp(isVip ? 2 : 0));
            if (isVip) {
                logoWrap.setStrokeWidth(dp(2));
                logoWrap.setStrokeColor(vipTheme.strokeColor);
            }

            ImageView ivLogo = new ImageView(activity);
            ivLogo.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            ivLogo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            logoWrap.addView(ivLogo);
            Glide.with(activity).load(item.logoUrl).into(ivLogo);
            logoWrap.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                    activity, item.name, callbacks.getCategoryLabel(item.category),
                    isVip ? vipTheme.badgeLabel : (item.verified ? "نشاط موثّق ✓" : null),
                    item.logoUrl, false, null, null));
            topRow.addView(logoWrap);
        }

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvName = new TextView(activity);
        tvName.setText(item.name);
        tvName.setTextSize(isVip ? 16.5f : 15.5f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(isVip ? Color.WHITE : ShabramantModelsAndUtils.primaryTextColor(activity));
        titleCol.addView(tvName);

        // صف الشارات (موثق / مفتوح / مغلق / توصيل)
        HorizontalScrollView badgesScroll = new HorizontalScrollView(activity);
        badgesScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout badgesRow = new LinearLayout(activity);
        badgesRow.setOrientation(LinearLayout.HORIZONTAL);
        badgesRow.setPadding(0, dp(4), 0, 0);
        if (item.verified) {
            badgesRow.addView(isVip
                    ? ShabramantCardThemes.createGlassBadge(activity, "موثق ✓", Color.parseColor("#88065F46"), Color.parseColor("#D1FAE5"), Color.parseColor("#34D399"))
                    : ShabramantModelsAndUtils.createBadgeView(activity, "موثق ✓", "#DCFCE7", "#166534"));
        }
        if (item.isOpen != null) {
            if (isVip) {
                badgesRow.addView(item.isOpen
                        ? ShabramantCardThemes.createGlassBadge(activity, "● مفتوح الآن", Color.parseColor("#770F6E56"), Color.parseColor("#ECFDF5"), Color.parseColor("#34D399"))
                        : ShabramantCardThemes.createGlassBadge(activity, "○ مغلق حالياً", Color.parseColor("#777F1D1D"), Color.parseColor("#FEE2E2"), Color.parseColor("#F87171")));
            } else {
                badgesRow.addView(item.isOpen
                        ? ShabramantModelsAndUtils.createBadgeView(activity, "● مفتوح الآن", "#E1F5EE", "#0F6E56")
                        : ShabramantModelsAndUtils.createBadgeView(activity, "○ مغلق حالياً", "#FEE2E2", "#991B1B"));
            }
        }
        if (item.delivery) {
            badgesRow.addView(isVip
                    ? ShabramantCardThemes.createGlassBadge(activity, "توصيل متاح", Color.parseColor("#771E3A8A"), Color.parseColor("#DBEAFE"), Color.parseColor("#60A5FA"))
                    : ShabramantModelsAndUtils.createBadgeView(activity, "توصيل متاح", "#DBEAFE", "#1E40AF"));
        }
        if (badgesRow.getChildCount() > 0) {
            badgesScroll.addView(badgesRow);
            titleCol.addView(badgesScroll);
        }
        topRow.addView(titleCol);

        boolean isFav = callbacks.isFavorite(item.id);
        MaterialButton btnFav = new MaterialButton(activity, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnFav.setText(isFav ? "★" : "☆");
        if (isVip) {
            btnFav.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#55040B14")));
            btnFav.setStrokeColor(ColorStateList.valueOf(isFav ? Color.parseColor("#FBBF24") : Color.parseColor("#66FFFFFF")));
            btnFav.setTextColor(isFav ? Color.parseColor("#FBBF24") : Color.WHITE);
        } else {
            btnFav.setTextColor(isFav
                    ? (ShabramantModelsAndUtils.isNightMode(activity) ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706"))
                    : ShabramantModelsAndUtils.secondaryTextColor(activity));
        }
        btnFav.setMinWidth(dp(40));
        btnFav.setMinimumWidth(dp(40));
        btnFav.setPadding(0, 0, 0, 0);
        btnFav.setOnClickListener(v -> callbacks.onToggleFavorite(item));
        topRow.addView(btnFav);

        container.addView(topRow);

        // البيانات الوصفية المختصرة
        StringBuilder meta = new StringBuilder();
        meta.append(callbacks.getCategoryLabel(item.category));
        if (item.rating > 0) {
            meta.append(" • ★ ").append(String.format(Locale.US, "%.1f", item.rating));
        }
        if (callbacks.isNearestSortEnabled() && item.position != null) {
            float meters = callbacks.distanceMetersFromUser(item.position);
            if (meters < Float.MAX_VALUE) {
                meta.append(" • ").append(ShabramantModelsAndUtils.formatDistance(meters));
            }
        }
        if (!item.workingHours.isEmpty()) {
            meta.append("\nالمواعيد: ").append(item.workingHours);
        }
        if (!item.address.trim().isEmpty()) {
            meta.append("\n").append(item.address);
        }

        TextView tvMeta = new TextView(activity);
        tvMeta.setPadding(0, dp(6), 0, 0);
        tvMeta.setText(meta.toString());
        tvMeta.setTextSize(12.5f);
        tvMeta.setTextColor(isVip ? Color.parseColor("#E2E8F0") : ShabramantModelsAndUtils.secondaryTextColor(activity));
        container.addView(tvMeta);

        // معاينة أول منتجين/أسعار
        if (!item.products.isEmpty()) {
            StringBuilder pPreview = new StringBuilder("أبرز المنتجات: ");
            int limit = Math.min(2, item.products.size());
            for (int i = 0; i < limit; i++) {
                if (i > 0) pPreview.append(" | ");
                pPreview.append(item.products.get(i).toDisplayLine());
            }
            if (item.products.size() > 2) {
                pPreview.append(" ... (+").append(item.products.size() - 2).append(")");
            }
            TextView tvProducts = new TextView(activity);
            tvProducts.setPadding(0, dp(4), 0, 0);
            tvProducts.setText(pPreview.toString());
            tvProducts.setTextSize(12f);
            tvProducts.setTypeface(null, isVip ? Typeface.BOLD : Typeface.NORMAL);
            tvProducts.setTextColor(isVip ? vipTheme.accentColor : ShabramantModelsAndUtils.accentGreenTextColor(activity));
            tvProducts.setMaxLines(2);
            tvProducts.setEllipsize(TextUtils.TruncateAt.END);
            container.addView(tvProducts);
        }

        // صف الأزرار القابل للتمرير أفقياً لمنع القص على الشاشات الصغيرة
        HorizontalScrollView actionsScroll = new HorizontalScrollView(activity);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actionsRow = new LinearLayout(activity);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setPadding(0, dp(9), 0, 0);

        if (!item.phone.trim().isEmpty()) {
            MaterialButton btnCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#E1F5EE", "#0F6E56");
            btnCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, item.phone));
            actionsRow.addView(btnCall);
        }

        String waNumber = !item.whatsapp.trim().isEmpty() ? item.whatsapp : item.phone;
        if (!waNumber.trim().isEmpty()) {
            MaterialButton btnWa = ShabramantModelsAndUtils.createActionButton(activity, "واتساب", "#DCFCE7", "#166534");
            btnWa.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, waNumber, item.name, callbacks.getAppName()));
            actionsRow.addView(btnWa);
        }

        if (item.position != null || !item.mapsUrl.isEmpty()) {
            MaterialButton btnDir = ShabramantModelsAndUtils.createActionButton(activity, "الاتجاهات", "#0F6E56", "#FFFFFF");
            btnDir.setOnClickListener(v -> { if (item.position != null) callbacks.onShowInAppRoute(item.position, item.name, () -> ShabramantModelsAndUtils.openDirections(activity, item)); else ShabramantModelsAndUtils.openDirections(activity, item); });
            actionsRow.addView(btnDir);
        }

        MaterialButton btnDetails = ShabramantModelsAndUtils.createActionButton(activity, "البروفايل",
                isVip ? "#F59E0B" : "#D3E3FD", isVip ? "#111827" : "#041E49");
        btnDetails.setOnClickListener(v -> showBusinessProfileDialog(item));
        actionsRow.addView(btnDetails);

        actionsScroll.addView(actionsRow);
        container.addView(actionsScroll);

        card.addView(container);
        card.setOnClickListener(v -> showBusinessProfileDialog(item));

        card.setAlpha(0f);
        card.setTranslationY(dp(16));
        parentContainer.addView(card);
        card.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(Math.min(delayMs, 300L))
                .setDuration(260)
                .setInterpolator(new OvershootInterpolator(0.7f))
                .start();
    }

    // ==================== نافذة بروفايل النشاط التجاري المتكامل (BottomSheet) ====================

    public void showBusinessProfileDialog(ServiceItem item) {
        showBusinessProfileDialog(item, null);
    }

    public void showBusinessProfileDialog(ServiceItem item, ShabramantDynamicHelper.SectionItem passedAd) {
        if (activity.isFinishing() || activity.isDestroyed() || item == null) return;
        final ShabramantDynamicHelper.SectionItem activeAd = passedAd != null
                ? passedAd
                : ("sponsored_ad".equals(item.source) ? null : callbacks.getActiveAdForBusiness(item));
        final ShabramantCardThemes.ThemeSpec vipTheme = ShabramantCardThemes.getTheme(
                ShabramantCardThemes.resolveTheme(activity, item.id, item.cardTheme));

        BottomSheetDialog sheetDialog = new BottomSheetDialog(activity);
        BottomSheetBusinessProfileBinding sb = BottomSheetBusinessProfileBinding.inflate(activity.getLayoutInflater());
        sheetDialog.setContentView(sb.getRoot());

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        int sheetBgFallback = night ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF");
        int sheetBg = ShabramantModelsAndUtils.resolveThemeColor(activity,
                com.google.android.material.R.attr.colorSurfaceContainerLow, sheetBgFallback);
        GradientDrawable topRounded = new GradientDrawable();
        topRounded.setColor(sheetBg);
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        sb.bsRoot.setBackground(topRounded);

        int handleColor = night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1");
        sb.bsHandle.setBackground(ShabramantModelsAndUtils.createPillBackground(
                activity, String.format(Locale.US, "#%06X", 0xFFFFFF & handleColor)));

        ViewCompat.setOnApplyWindowInsetsListener(sb.bsRoot, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            sb.bsScrollContent.setPadding(dp(18), dp(4), dp(18), sysBars.bottom + dp(20));
            return insets;
        });

        sheetDialog.setOnShowListener(d -> {
            View bottomSheet = sheetDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        // صورة الغلاف (قابلة للفتح بملء الشاشة والتكبير) أو بانوراما الثيم VIP
        if (!item.coverUrl.isEmpty()) {
            sb.cardProfileCover.setVisibility(View.VISIBLE);
            if (vipTheme.isCustom()) {
                sb.cardProfileCover.setStrokeWidth(dp(2));
                sb.cardProfileCover.setStrokeColor(vipTheme.strokeColor);
            }
            Glide.with(activity).load(item.coverUrl).centerCrop().into(sb.ivProfileCover);
            sb.ivProfileCover.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                    activity, item.name, callbacks.getCategoryLabel(item.category),
                    vipTheme.isCustom() ? vipTheme.badgeLabel : (item.verified ? "نشاط موثّق ✓" : null),
                    item.coverUrl, false, null, null));
        } else if (vipTheme.isCustom()) {
            sb.cardProfileCover.setVisibility(View.VISIBLE);
            sb.cardProfileCover.setStrokeWidth(dp(2));
            sb.cardProfileCover.setStrokeColor(vipTheme.strokeColor);
            sb.ivProfileCover.setImageDrawable(ShabramantCardThemes.createScenicBackdrop(activity, vipTheme.key, 16f));
        }

        // الشعار أو الحرف الافتراضي
        if (vipTheme.isCustom()) {
            sb.cardProfileLogo.setStrokeWidth(dp(2));
            sb.cardProfileLogo.setStrokeColor(vipTheme.strokeColor);
        }
        if (!item.logoUrl.isEmpty()) {
            sb.tvProfileLogoFallback.setVisibility(View.GONE);
            sb.ivProfileLogo.setVisibility(View.VISIBLE);
            Glide.with(activity).load(item.logoUrl).centerCrop().into(sb.ivProfileLogo);
            sb.ivProfileLogo.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                    activity, item.name, "شعار النشاط • " + callbacks.getCategoryLabel(item.category),
                    vipTheme.isCustom() ? vipTheme.badgeLabel : (item.verified ? "نشاط موثّق ✓" : null),
                    item.logoUrl, false, null, null));
        } else {
            String initial = item.name.isEmpty() ? "ش" : item.name.substring(0, 1);
            sb.tvProfileLogoFallback.setText(initial);
            sb.tvProfileLogoFallback.setVisibility(View.VISIBLE);
            sb.ivProfileLogo.setVisibility(View.GONE);
        }

        // العنوان والقسم والتقييم
        sb.tvProfileName.setText(item.name);
        sb.tvProfileName.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        sb.tvProfileCategory.setText(callbacks.getCategoryLabel(item.category));
        sb.tvProfileCategory.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
        if (item.rating > 0) {
            sb.tvProfileRating.setText("★ " + String.format(Locale.US, "%.1f", item.rating));
            sb.tvProfileRating.setTextColor(night ? Color.parseColor("#FBBF24") : Color.parseColor("#B45309"));
            sb.tvProfileRating.setVisibility(View.VISIBLE);
        }

        // زر المفضلة داخل البروفايل
        updateProfileFavButton(sb.btnProfileFav, callbacks.isFavorite(item.id));
        sb.btnProfileFav.setOnClickListener(v -> {
            callbacks.onToggleFavorite(item);
            updateProfileFavButton(sb.btnProfileFav, callbacks.isFavorite(item.id));
        });

        // الشارات
        if (vipTheme.isCustom()) {
            sb.llProfileBadges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity, vipTheme.badgeLabel, vipTheme.chipBgHex, vipTheme.chipTextHex));
        }
        if (item.verified) sb.llProfileBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موثق ✓", "#DCFCE7", "#166534"));
        if ("pending".equals(item.status)) sb.llProfileBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "قيد المراجعة", "#FEF3C7", "#92400E"));
        if ("rejected".equals(item.status)) sb.llProfileBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مرفوض", "#FEE2E2", "#991B1B"));
        if ("suspended".equals(item.status)) sb.llProfileBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موقوف مؤقتاً", "#FEE2E2", "#991B1B"));
        if (item.isOpen != null) {
            sb.llProfileBadges.addView(item.isOpen
                    ? ShabramantModelsAndUtils.createBadgeView(activity, "● مفتوح الآن", "#E1F5EE", "#0F6E56")
                    : ShabramantModelsAndUtils.createBadgeView(activity, "○ مغلق حالياً", "#FEE2E2", "#991B1B"));
        }
        if (item.delivery) sb.llProfileBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "توصيل متاح", "#DBEAFE", "#1E40AF"));
        if (activeAd != null) sb.llProfileBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "عرض ممول ★", "#FEF3C7", "#92400E"));
        sb.scrollProfileBadges.setVisibility(sb.llProfileBadges.getChildCount() > 0 ? View.VISIBLE : View.GONE);

        // تتبع مشاهدة البروفايل لإحصائيات صاحب النشاط
        if (!TextUtils.isEmpty(item.id) && !"sponsored_ad".equals(item.source)) {
            callbacks.onTrackBusinessMetric(item.id, "views");
        }

        // أزرار الإجراءات السريعة
        if (!item.phone.trim().isEmpty()) {
            sb.btnProfileCall.setVisibility(View.VISIBLE);
            sb.btnProfileCall.setOnClickListener(v -> {
                if (!TextUtils.isEmpty(item.id)) callbacks.onTrackBusinessMetric(item.id, "calls");
                ShabramantModelsAndUtils.dialNumber(activity, item.phone);
            });
        } else {
            sb.btnProfileCall.setVisibility(View.GONE);
        }

        String waNum = !item.whatsapp.trim().isEmpty() ? item.whatsapp : item.phone;
        if (!waNum.trim().isEmpty()) {
            sb.btnProfileWhatsapp.setVisibility(View.VISIBLE);
            sb.btnProfileWhatsapp.setOnClickListener(v -> {
                if (!TextUtils.isEmpty(item.id)) callbacks.onTrackBusinessMetric(item.id, "whatsapp");
                ShabramantModelsAndUtils.openWhatsApp(activity, waNum, item.name, callbacks.getAppName());
            });
        } else {
            sb.btnProfileWhatsapp.setVisibility(View.GONE);
        }

        if (item.position != null || !item.mapsUrl.isEmpty()) {
            sb.btnProfileDirections.setVisibility(View.VISIBLE);
            sb.btnProfileDirections.setOnClickListener(v -> {
                if (!TextUtils.isEmpty(item.id)) callbacks.onTrackBusinessMetric(item.id, "routes");
                if (item.position != null) {
                    sheetDialog.dismiss();
                    callbacks.onShowInAppRoute(item.position, item.name, () -> ShabramantModelsAndUtils.openDirections(activity, item));
                } else {
                    ShabramantModelsAndUtils.openDirections(activity, item);
                }
            });
        } else {
            sb.btnProfileDirections.setVisibility(View.GONE);
        }

        boolean showChat = ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PRIVATE_CHAT)
                && !TextUtils.isEmpty(item.id);
        sb.btnProfileChat.setVisibility(showChat ? View.VISIBLE : View.GONE);
        sb.btnProfileChat.setOnClickListener(v -> {
            sheetDialog.dismiss();
            callbacks.onStartPrivateChat(item);
        });

        if (callbacks.hasCouponForBusiness(item)) {
            sb.btnProfileCoupon.setVisibility(View.VISIBLE);
            sb.btnProfileCoupon.setOnClickListener(v -> callbacks.onOpenBusinessCoupon(item));
        } else {
            sb.btnProfileCoupon.setVisibility(View.GONE);
        }

        sb.btnProfileShare.setOnClickListener(v -> ShabramantModelsAndUtils.shareBusiness(
                activity, item, callbacks.getCategoryLabel(item.category), callbacks.getAppName()));
        sb.btnProfileReport.setOnClickListener(v -> callbacks.onReportBusinessAbuse(item));

        // سبب الرفض أو الإيقاف
        if (!item.rejectionReason.isEmpty() && ("rejected".equals(item.status) || "suspended".equals(item.status))) {
            sb.cardProfileStatusNote.setVisibility(View.VISIBLE);
            sb.cardProfileStatusNote.setCardBackgroundColor(
                    Color.parseColor(night ? "#3A1B1D" : "#FEE2E2"));
            sb.tvProfileStatusNoteTitle.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
            sb.tvProfileStatusNote.setText(item.rejectionReason);
            sb.tvProfileStatusNote.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        }

        // بطاقة الإعلان والعرض النشط داخل بروفايل النشاط
        if (activeAd != null && !"sponsored_ad".equals(item.source)) {
            MaterialCardView adCard = new MaterialCardView(activity);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            aLp.topMargin = dp(12);
            adCard.setLayoutParams(aLp);
            adCard.setRadius(dp(16));
            adCard.setCardElevation(0f);
            adCard.setCardBackgroundColor(Color.parseColor(night ? "#261E0F" : "#FFFBEB"));
            adCard.setStrokeWidth(dp(1));
            adCard.setStrokeColor(Color.parseColor(night ? "#F59E0B" : "#D97706"));

            LinearLayout adInner = new LinearLayout(activity);
            adInner.setOrientation(LinearLayout.VERTICAL);
            adInner.setPadding(dp(14), dp(12), dp(14), dp(12));

            LinearLayout adTop = new LinearLayout(activity);
            adTop.setOrientation(LinearLayout.HORIZONTAL);
            adTop.setGravity(Gravity.CENTER_VERTICAL);
            adTop.addView(ShabramantModelsAndUtils.createBadgeView(activity, "إعلان وعرض نشط ★", "#FEF3C7", "#92400E"));
            if (!activeAd.formattedPrice().isEmpty()) {
                adTop.addView(ShabramantModelsAndUtils.createBadgeView(activity, activeAd.formattedPrice(), "#E1F5EE", "#0F6E56"));
            }
            adInner.addView(adTop);

            if (!activeAd.imageUrl.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                MaterialCardView imgWrap = new MaterialCardView(activity);
                LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(140));
                imgLp.topMargin = dp(8);
                imgWrap.setLayoutParams(imgLp);
                imgWrap.setRadius(dp(12));
                imgWrap.setCardElevation(0f);
                ImageView ivAd = new ImageView(activity);
                ivAd.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                ivAd.setScaleType(ImageView.ScaleType.CENTER_CROP);
                imgWrap.addView(ivAd);
                Glide.with(activity).load(activeAd.imageUrl).centerCrop().into(ivAd);
                adInner.addView(imgWrap);
            }

            TextView tvAdTitle = new TextView(activity);
            tvAdTitle.setPadding(0, dp(8), 0, 0);
            tvAdTitle.setText(activeAd.bestHeading());
            tvAdTitle.setTextSize(15.5f);
            tvAdTitle.setTypeface(null, Typeface.BOLD);
            tvAdTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            adInner.addView(tvAdTitle);

            String adBody = activeAd.bestContent();
            if (!adBody.isEmpty()) {
                TextView tvAdBody = new TextView(activity);
                tvAdBody.setPadding(0, dp(4), 0, 0);
                tvAdBody.setText(adBody);
                tvAdBody.setTextSize(13.5f);
                tvAdBody.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                adInner.addView(tvAdBody);
            }

            if (!activeAd.expiresAt.isEmpty()) {
                String expStr = activeAd.expiresAt.length() >= 10 ? activeAd.expiresAt.substring(0, 10) : activeAd.expiresAt;
                TextView tvExp = new TextView(activity);
                tvExp.setPadding(0, dp(4), 0, 0);
                tvExp.setText("ساري حتى: " + expStr);
                tvExp.setTextSize(11.5f);
                tvExp.setTextColor(ShabramantModelsAndUtils.warningTextColor(activity));
                adInner.addView(tvExp);
            }

            String adWa = !activeAd.whatsapp.isEmpty() ? activeAd.whatsapp
                    : (!activeAd.phone.isEmpty() ? activeAd.phone : waNum);
            if (!adWa.trim().isEmpty()) {
                String offerText = item.name + " - عرض: " + activeAd.bestHeading()
                        + (activeAd.formattedPrice().isEmpty() ? "" : " (" + activeAd.formattedPrice() + ")");
                MaterialButton btnClaim = ShabramantModelsAndUtils.createActionButton(
                        activity, "اطلب هذا العرض عبر واتساب", "#D97706", "#FFFFFF");
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
                cLp.topMargin = dp(10);
                btnClaim.setLayoutParams(cLp);
                btnClaim.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(
                        activity, adWa, offerText, callbacks.getAppName()));
                adInner.addView(btnClaim);
            }

            adCard.addView(adInner);
            int infoIdx = sb.bsScrollContent.indexOfChild(sb.cardProfileInfo);
            if (infoIdx >= 0) sb.bsScrollContent.addView(adCard, infoIdx);
            else sb.bsScrollContent.addView(adCard);
        }

        // بطاقة المعلومات والتواصل
        ShabramantModelsAndUtils.applyCardTheme(activity, sb.cardProfileInfo);
        sb.tvProfileInfoTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        int dividerColor = night ? Color.parseColor("#2B3440") : Color.parseColor("#EEF2F6");

        if (!item.description.isEmpty()) {
            addProfileInfoRow(sb.llProfileInfoRows, "عن النشاط", item.description, dividerColor, null);
        }
        if (!item.workingHours.isEmpty()) {
            addProfileInfoRow(sb.llProfileInfoRows, "مواعيد العمل", item.workingHours, dividerColor, null);
        }
        if (!item.address.isEmpty()) {
            String addrText = item.address;
            Location refLoc = callbacks.getReferenceLocation();
            if (refLoc != null && item.position != null) {
                float[] res = new float[1];
                Location.distanceBetween(
                        refLoc.getLatitude(), refLoc.getLongitude(),
                        item.position.latitude, item.position.longitude, res);
                addrText += " (" + ShabramantModelsAndUtils.formatDistance(res[0]) + ")";
            }
            addProfileInfoRow(sb.llProfileInfoRows, "العنوان (اضغط للنسخ)", addrText, dividerColor,
                    () -> ShabramantModelsAndUtils.copyToClipboard(activity, "العنوان", item.address));
        }
        if (!item.phone.isEmpty()) {
            addProfileInfoRow(sb.llProfileInfoRows, "رقم الهاتف (اضغط للنسخ)", item.phone, dividerColor,
                    () -> ShabramantModelsAndUtils.copyToClipboard(activity, "رقم الهاتف", item.phone));
        }
        if (!item.whatsapp.isEmpty() && !item.whatsapp.equals(item.phone)) {
            addProfileInfoRow(sb.llProfileInfoRows, "واتساب (اضغط للنسخ)", item.whatsapp, dividerColor,
                    () -> ShabramantModelsAndUtils.copyToClipboard(activity, "رقم الواتساب", item.whatsapp));
        }
        sb.cardProfileInfo.setVisibility(sb.llProfileInfoRows.getChildCount() > 0 ? View.VISIBLE : View.GONE);

        // بطاقة المنتجات والأسعار (مع صور المنتجات ومعاينة مكبّرة)
        boolean canManageProds = callbacks.canEditBusiness(item);
        if (!item.products.isEmpty() || canManageProds) {
            ShabramantModelsAndUtils.applyCardTheme(activity, sb.cardProfileProducts);
            sb.tvProfileProductsTitle.setText("المنتجات والأسعار (" + item.products.size() + ")");
            sb.tvProfileProductsTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            Map<String, String> localImgMap = ShabramantModelsAndUtils.readLocalProductImages(activity, item.id);
            renderBusinessProfileProducts(item, sb, localImgMap, waNum, dividerColor, canManageProds, sheetDialog);
            if (!item.products.isEmpty() && !TextUtils.isEmpty(item.id)) {
                ShabramantModelsAndUtils.fetchProductImagesFromCloud(activity, item.id, cloudMap -> {
                    if (activity.isFinishing() || activity.isDestroyed() || !sheetDialog.isShowing()) return;
                    renderBusinessProfileProducts(item, sb, cloudMap, waNum, dividerColor, canManageProds, sheetDialog);
                });
            }
            sb.cardProfileProducts.setVisibility(View.VISIBLE);
        }

        // بطاقة تقييمات أهالي شبرامنت
        if (!"sponsored_ad".equals(item.source) && !TextUtils.isEmpty(item.id)) {
            ShabramantModelsAndUtils.applyCardTheme(activity, sb.cardProfileReviews);
            sb.tvProfileReviewsTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            sb.cardProfileReviews.setVisibility(View.VISIBLE);
            sb.btnProfileAddReview.setOnClickListener(v -> {
                if (!callbacks.isSignedInWithGoogle()) {
                    callbacks.onRequireGoogleSignIn(() -> showAddReviewDialog(item, sb));
                } else {
                    showAddReviewDialog(item, sb);
                }
            });
            loadAndRenderBusinessReviews(item, sb);
        } else {
            sb.cardProfileReviews.setVisibility(View.GONE);
        }

        // أزرار أسفل البروفايل
        if (item.position != null) {
            sb.btnProfileMap.setVisibility(View.VISIBLE);
            sb.btnProfileMap.setOnClickListener(v -> {
                sheetDialog.dismiss();
                callbacks.onFocusMapLocation(item.position, 17f, 52f, 25f);
            });
        } else {
            sb.btnProfileMap.setVisibility(View.GONE);
        }

        if (callbacks.canEditBusiness(item)) {
            sb.btnProfileEdit.setVisibility(View.VISIBLE);
            sb.btnProfileEdit.setOnClickListener(v -> {
                sheetDialog.dismiss();
                callbacks.onEditBusiness(item);
            });
        } else {
            sb.btnProfileEdit.setVisibility(View.GONE);
        }

        sb.btnProfileClose.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        sb.btnProfileClose.setStrokeColor(ColorStateList.valueOf(
                night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1")));
        sb.btnProfileClose.setOnClickListener(v -> sheetDialog.dismiss());

        sheetDialog.show();
    }

    private void updateProfileFavButton(MaterialButton btn, boolean isFav) {
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        btn.setText(isFav ? "★" : "☆");
        btn.setTextColor(isFav
                ? (night ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706"))
                : ShabramantModelsAndUtils.secondaryTextColor(activity));
        btn.setStrokeColor(ColorStateList.valueOf(
                night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1")));
    }

    private void addProfileInfoRow(LinearLayout parent, String label, String value,
                                   int dividerColor, Runnable onTap) {
        if (parent.getChildCount() > 0) {
            View div = new View(activity);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
            dLp.setMargins(0, dp(8), 0, dp(8));
            div.setLayoutParams(dLp);
            div.setBackgroundColor(dividerColor);
            parent.addView(div);
        }

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);

        TextView tvLabel = new TextView(activity);
        tvLabel.setText(label);
        tvLabel.setTextSize(11.5f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
        row.addView(tvLabel);

        TextView tvVal = new TextView(activity);
        tvVal.setPadding(0, dp(2), 0, 0);
        tvVal.setText(value);
        tvVal.setTextSize(14f);
        tvVal.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvVal.setTextIsSelectable(onTap == null);
        row.addView(tvVal);

        if (onTap != null) {
            row.setClickable(true);
            row.setFocusable(true);
            TypedValue outVal = new TypedValue();
            if (activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outVal, true)) {
                row.setBackgroundResource(outVal.resourceId);
            }
            row.setOnClickListener(v -> onTap.run());
        }
        parent.addView(row);
    }

    private void renderBusinessProfileProducts(ServiceItem item,
                                               BottomSheetBusinessProfileBinding sb,
                                               Map<String, String> productImgMap,
                                               String waNum,
                                               int dividerColor,
                                               boolean canManageProds,
                                               BottomSheetDialog sheetDialog) {
        sb.llProfileProductsList.removeAllViews();
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        if (item.products.isEmpty()) {
            TextView tvNoP = new TextView(activity);
            tvNoP.setText("لم تتم إضافة منتجات أو أسعار بعد — أضف منتجاتك وصورها لتظهر هنا وفي بحث Gemini.");
            tvNoP.setTextSize(12.5f);
            tvNoP.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            sb.llProfileProductsList.addView(tvNoP);
        }
        for (int i = 0; i < item.products.size(); i++) {
            ProductEntry p = item.products.get(i);
            if (i > 0) {
                View div = new View(activity);
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
                dLp.setMargins(0, dp(7), 0, dp(7));
                div.setLayoutParams(dLp);
                div.setBackgroundColor(dividerColor);
                sb.llProfileProductsList.addView(div);
            }
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(3), 0, dp(3));

            String imgUrl = ShabramantModelsAndUtils.resolveProductImageUrl(p, productImgMap);
            if (!imgUrl.isEmpty()) {
                MaterialCardView thumbCard = new MaterialCardView(activity);
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(52), dp(52));
                tLp.setMarginEnd(dp(10));
                thumbCard.setLayoutParams(tLp);
                thumbCard.setRadius(dp(10));
                thumbCard.setCardElevation(0f);
                thumbCard.setStrokeWidth(dp(1));
                thumbCard.setStrokeColor(night ? Color.parseColor("#334155") : Color.parseColor("#CBD5E1"));

                ImageView ivThumb = new ImageView(activity);
                ivThumb.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Glide.with(activity).load(imgUrl).centerCrop().into(ivThumb);
                thumbCard.addView(ivThumb);
                thumbCard.setOnClickListener(v -> showProductPhotoPreviewDialog(p, imgUrl, item, waNum));
                row.addView(thumbCard);
            }

            LinearLayout nameCol = new LinearLayout(activity);
            nameCol.setOrientation(LinearLayout.VERTICAL);
            nameCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvPName = new TextView(activity);
            tvPName.setText(p.name);
            tvPName.setTextSize(14f);
            tvPName.setTypeface(null, !imgUrl.isEmpty() ? Typeface.BOLD : Typeface.NORMAL);
            tvPName.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            nameCol.addView(tvPName);

            if (!imgUrl.isEmpty()) {
                TextView tvZoomHint = new TextView(activity);
                tvZoomHint.setText("اضغط لعرض الصورة مكبّرة");
                tvZoomHint.setTextSize(10.5f);
                tvZoomHint.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                nameCol.addView(tvZoomHint);
                nameCol.setOnClickListener(v -> showProductPhotoPreviewDialog(p, imgUrl, item, waNum));
            }
            row.addView(nameCol);

            String priceTag = p.formattedPriceTag();
            if (!priceTag.isEmpty()) {
                TextView tvPPrice = new TextView(activity);
                tvPPrice.setText(priceTag);
                tvPPrice.setTextSize(12.5f);
                tvPPrice.setTypeface(null, Typeface.BOLD);
                tvPPrice.setTextColor(Color.parseColor("#0F6E56"));
                tvPPrice.setPadding(dp(10), dp(3), dp(10), dp(3));
                tvPPrice.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#E1F5EE"));
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                pLp.setMarginStart(dp(8));
                tvPPrice.setLayoutParams(pLp);
                row.addView(tvPPrice);
            }
            if (!waNum.trim().isEmpty()) {
                TextView tvOrd = new TextView(activity);
                tvOrd.setText("اطلب");
                tvOrd.setTextSize(11.5f);
                tvOrd.setTypeface(null, Typeface.BOLD);
                tvOrd.setTextColor(Color.parseColor("#166534"));
                tvOrd.setPadding(dp(9), dp(3), dp(9), dp(3));
                tvOrd.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#DCFCE7"));
                LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                oLp.setMarginStart(dp(6));
                tvOrd.setLayoutParams(oLp);
                tvOrd.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(
                        activity, waNum, item.name + " (" + p.toDisplayLine() + ")", callbacks.getAppName()));
                row.addView(tvOrd);
            }
            if (ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PUBLIC_GROUP)) {
                TextView tvGrp = new TextView(activity);
                tvGrp.setText("للجروب");
                tvGrp.setTextSize(11f);
                tvGrp.setTypeface(null, Typeface.BOLD);
                tvGrp.setTextColor(Color.parseColor("#0F766E"));
                tvGrp.setPadding(dp(8), dp(3), dp(8), dp(3));
                tvGrp.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#CCFBF1"));
                LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                gLp.setMarginStart(dp(5));
                tvGrp.setLayoutParams(gLp);
                tvGrp.setOnClickListener(v -> {
                    sheetDialog.dismiss();
                    callbacks.onShareToPublicGroup(item, p, imgUrl);
                });
                row.addView(tvGrp);
            }
            sb.llProfileProductsList.addView(row);
        }
        if (canManageProds) {
            MaterialButton btnMgr = ShabramantModelsAndUtils.createActionButton(
                    activity, "+ إدارة المنتجات والصور والأسعار", "#0F6E56", "#FFFFFF");
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
            mLp.topMargin = dp(10);
            btnMgr.setLayoutParams(mLp);
            btnMgr.setOnClickListener(v -> {
                sheetDialog.dismiss();
                callbacks.onManageBusinessProducts(item);
            });
            sb.llProfileProductsList.addView(btnMgr);
        }
    }

    private void showProductPhotoPreviewDialog(ProductEntry p, String imgUrl, ServiceItem item, String waNum) {
        if (activity.isFinishing() || activity.isDestroyed() || imgUrl == null || imgUrl.trim().isEmpty()) return;
        String priceTag = p.formattedPriceTag();
        String badge = priceTag.isEmpty() ? item.name : ("السعر: " + priceTag);

        List<ShabramantLuxuryMediaUi.ActionSpec> actions = new ArrayList<>();
        if (!waNum.trim().isEmpty()) {
            actions.add(new ShabramantLuxuryMediaUi.ActionSpec(
                    "اطلب عبر واتساب 💬", "#059669", "#FFFFFF", false,
                    () -> ShabramantModelsAndUtils.openWhatsApp(
                            activity, waNum, item.name + " (" + p.toDisplayLine() + ")", callbacks.getAppName())));
        }
        if (ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PUBLIC_GROUP)) {
            actions.add(new ShabramantLuxuryMediaUi.ActionSpec(
                    "مشاركة بالجروب 📢", "#333B82F6", "#BFDBFE", true,
                    () -> callbacks.onShareToPublicGroup(item, p, imgUrl)));
        }
        ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                activity,
                p.name,
                item.name,
                badge,
                imgUrl,
                false,
                null,
                actions);
    }

    // ==================== نافذة تفاصيل البلاغ (BottomSheet) ====================

    public void showReportDetailBottomSheet(@NonNull ShabramantDynamicHelper.SectionItem report) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        BottomSheetDialog sheetDialog = new BottomSheetDialog(activity);
        BottomSheetReportDetailsBinding rb = BottomSheetReportDetailsBinding.inflate(activity.getLayoutInflater());
        sheetDialog.setContentView(rb.getRoot());

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        int sheetBgFallback = night ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF");
        int sheetBg = ShabramantModelsAndUtils.resolveThemeColor(activity,
                com.google.android.material.R.attr.colorSurfaceContainerLow, sheetBgFallback);
        GradientDrawable topRounded = new GradientDrawable();
        topRounded.setColor(sheetBg);
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        rb.bsReportRoot.setBackground(topRounded);

        int handleColor = night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1");
        rb.bsReportHandle.setBackground(ShabramantModelsAndUtils.createPillBackground(
                activity, String.format(Locale.US, "#%06X", 0xFFFFFF & handleColor)));

        ViewCompat.setOnApplyWindowInsetsListener(rb.bsReportRoot, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            rb.bsReportScrollContent.setPadding(dp(18), dp(4), dp(18), sysBars.bottom + dp(20));
            return insets;
        });

        sheetDialog.setOnShowListener(d -> {
            View bottomSheet = sheetDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        if (!report.imageUrl.isEmpty()) {
            rb.cardReportCover.setVisibility(View.VISIBLE);
            Glide.with(activity).load(report.imageUrl).centerCrop().into(rb.ivReportCover);
            rb.ivReportCover.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                    activity, report.bestHeading(), report.bestLocation(),
                    "بلاغ مواطن", report.imageUrl, false, null, null));
        }

        String st = report.status.toLowerCase(Locale.ROOT);
        String pillBgHex = "in_progress".equals(st) ? (night ? "#1E3A5F" : "#DBEAFE")
                : ("resolved".equals(st) ? (night ? "#0F4C3C" : "#DCFCE7")
                : (night ? "#3B2A10" : "#FEF3C7"));
        String pillTextHex = "in_progress".equals(st) ? (night ? "#93C5FD" : "#1E40AF")
                : ("resolved".equals(st) ? (night ? "#6EE7B7" : "#166534")
                : (night ? "#FCD34D" : "#92400E"));
        int iconRes = "resolved".equals(st) ? R.drawable.ic_report_resolved
                : ("in_progress".equals(st) ? R.drawable.ic_report_progress
                : R.drawable.ic_report_alert);

        rb.cardReportDetailIconBg.setCardBackgroundColor(Color.parseColor(pillBgHex));
        rb.ivReportDetailIcon.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(rb.ivReportDetailIcon, ColorStateList.valueOf(Color.parseColor(pillTextHex)));

        rb.tvReportDetailTitle.setText(report.bestHeading());
        rb.tvReportDetailTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));

        String dateStr = ShabramantDynamicHelper.formatReportFriendlyDate(
                !report.updatedAt.isEmpty() ? report.updatedAt : report.createdAt);
        StringBuilder meta = new StringBuilder();
        if (!report.type.isEmpty()) meta.append(report.type);
        if (!report.bestLocation().isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(report.bestLocation());
        }
        if (!dateStr.isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(dateStr);
        }
        rb.tvReportDetailMeta.setText(meta.length() > 0 ? meta.toString() : "شبرامنت");
        rb.tvReportDetailMeta.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));

        rb.llReportDetailBadges.addView(ShabramantModelsAndUtils.createBadgeView(
                activity, ShabramantDynamicHelper.reportStatusLabelAr(report.status), pillBgHex, pillTextHex));
        if (report.pinned) {
            rb.llReportDetailBadges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity, "عاجل ومثبّت", night ? "#3B1D1E" : "#FEE2E2", night ? "#FCA5A5" : "#991B1B"));
        }
        if (!report.type.isEmpty()) {
            rb.llReportDetailBadges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity, report.type, night ? "#242B35" : "#F1F5F9", night ? "#E6EAF0" : "#334155"));
        }
        if (report.hasLocation()) {
            rb.llReportDetailBadges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity, "على الخريطة", night ? "#1E3A5F" : "#DBEAFE", night ? "#93C5FD" : "#1E40AF"));
        }

        bindReportConfirmButton(rb.btnReportConfirm, report);
        rb.btnReportFlagAbuse.setOnClickListener(v -> callbacks.onReportItemAbuse(report));

        if (report.hasLocation()) {
            rb.btnReportDirections.setVisibility(View.VISIBLE);
            rb.btnReportDirections.setOnClickListener(v -> { sheetDialog.dismiss(); callbacks.onShowInAppRoute(new LatLng(report.lat, report.lng), "بلاغ: " + report.bestHeading(), () -> ShabramantModelsAndUtils.openReportDirections(activity, report)); });
        }
        if (!report.phone.isEmpty()) {
            rb.btnReportCall.setVisibility(View.VISIBLE);
            rb.btnReportCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, report.phone));
        }
        String wa = !report.whatsapp.isEmpty() ? report.whatsapp : report.phone;
        if (!wa.isEmpty()) {
            rb.btnReportWhatsapp.setVisibility(View.VISIBLE);
            rb.btnReportWhatsapp.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(
                    activity, wa, "بلاغ: " + report.bestHeading(), callbacks.getAppName()));
        }
        rb.btnReportShare.setOnClickListener(v -> ShabramantModelsAndUtils.shareReport(
                activity, report, callbacks.getAppName()));

        if (!report.adminNote.isEmpty()) {
            rb.cardReportAdminNote.setVisibility(View.VISIBLE);
            rb.cardReportAdminNote.setCardBackgroundColor(
                    Color.parseColor(night ? "#0F4C3C" : "#E1F5EE"));
            rb.tvReportAdminNoteTitle.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
            rb.tvReportAdminNote.setText(report.adminNote);
            rb.tvReportAdminNote.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        }

        ShabramantModelsAndUtils.applyCardTheme(activity, rb.cardReportInfo);
        rb.tvReportInfoTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        int dividerColor = night ? Color.parseColor("#2B3440") : Color.parseColor("#EEF2F6");

        String content = report.bestContent();
        if (!content.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "تفاصيل البلاغ", content, dividerColor, null);
        }
        if (!report.type.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "تصنيف البلاغ", report.type, dividerColor, null);
        }
        String loc = report.bestLocation();
        if (!loc.isEmpty()) {
            String locText = loc;
            Location refLoc = callbacks.getReferenceLocation();
            if (refLoc != null && report.hasLocation()) {
                float[] res = new float[1];
                Location.distanceBetween(refLoc.getLatitude(), refLoc.getLongitude(),
                        report.lat, report.lng, res);
                locText += " (" + ShabramantModelsAndUtils.formatDistance(res[0]) + ")";
            }
            addProfileInfoRow(rb.llReportInfoRows, "الموقع (اضغط للنسخ)", locText, dividerColor,
                    () -> ShabramantModelsAndUtils.copyToClipboard(activity, "موقع البلاغ", loc));
        }
        if (!report.phone.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "هاتف المتابعة (اضغط للنسخ)", report.phone, dividerColor,
                    () -> ShabramantModelsAndUtils.copyToClipboard(activity, "رقم الهاتف", report.phone));
        }
        if (!dateStr.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "آخر تحديث", dateStr, dividerColor, null);
        }
        rb.cardReportInfo.setVisibility(rb.llReportInfoRows.getChildCount() > 0 ? View.VISIBLE : View.GONE);

        if (report.hasLocation()) {
            rb.btnReportShowMap.setVisibility(View.VISIBLE);
            rb.btnReportShowMap.setOnClickListener(v -> {
                sheetDialog.dismiss();
                callbacks.onFocusMapLocation(new LatLng(report.lat, report.lng), 17f, 52f, 20f);
            });
        }
        if (callbacks.isAdmin()) {
            rb.btnReportAdminEdit.setVisibility(View.VISIBLE);
            rb.btnReportAdminEdit.setOnClickListener(v -> {
                sheetDialog.dismiss();
                callbacks.onAdminEditReport(report);
            });
        }

        rb.btnReportClose.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        rb.btnReportClose.setStrokeColor(ColorStateList.valueOf(
                night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1")));
        rb.btnReportClose.setOnClickListener(v -> sheetDialog.dismiss());

        sheetDialog.show();
    }

    // ==================== تقييمات أهالي شبرامنت (Firestore + حفظ محلي مرن) ====================

    private static final class CommunityReview {
        final String uid;
        final String authorName;
        final int rating;
        final String comment;
        final long updatedAtMs;

        CommunityReview(String uid, String authorName, int rating, String comment, long updatedAtMs) {
            this.uid = uid == null ? "" : uid;
            this.authorName = TextUtils.isEmpty(authorName) ? "مستخدم شبرامنت لايف" : authorName;
            this.rating = Math.max(1, Math.min(5, rating));
            this.comment = comment == null ? "" : comment.trim();
            this.updatedAtMs = updatedAtMs;
        }
    }

    private SharedPreferences communityPrefs() {
        return activity.getSharedPreferences(COMMUNITY_PREFS, Context.MODE_PRIVATE);
    }

    private void loadAndRenderBusinessReviews(@NonNull ServiceItem item,
                                              @NonNull BottomSheetBusinessProfileBinding sb) {
        List<CommunityReview> localReviews = readLocalReviews(item.id);
        renderReviewsList(item, sb, localReviews);

        try {
            FirebaseFirestore.getInstance()
                    .collection("services")
                    .document(item.id)
                    .collection("reviews")
                    .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                    .limit(15)
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        List<CommunityReview> merged = new ArrayList<>();
                        Map<String, Boolean> seenUids = new HashMap<>();
                        if (snap != null) {
                            for (DocumentSnapshot doc : snap.getDocuments()) {
                                String uid = doc.getId();
                                String name = doc.getString("authorName");
                                Long stars = doc.getLong("rating");
                                String comment = doc.getString("comment");
                                Long ts = doc.getLong("updatedAtMs");
                                if (stars != null && stars >= 1 && stars <= 5) {
                                    merged.add(new CommunityReview(uid, name, stars.intValue(), comment, ts != null ? ts : 0L));
                                    seenUids.put(uid, true);
                                }
                            }
                        }
                        for (CommunityReview lr : localReviews) {
                            if (!seenUids.containsKey(lr.uid)) {
                                merged.add(lr);
                            }
                        }
                        renderReviewsList(item, sb, merged);
                    })
                    .addOnFailureListener(e -> {
                        // فشل صامت في حال عدم تفعيل قواعد تقييمات Firestore أو انقطاع الإنترنت
                    });
        } catch (Throwable ignored) {
        }
    }

    private void renderReviewsList(@NonNull ServiceItem item,
                                   @NonNull BottomSheetBusinessProfileBinding sb,
                                   @NonNull List<CommunityReview> reviews) {
        sb.llProfileReviewsList.removeAllViews();
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        int dividerColor = night ? Color.parseColor("#2B3440") : Color.parseColor("#EEF2F6");

        if (reviews.isEmpty()) {
            sb.tvProfileReviewsTitle.setText("تقييمات أهالي شبرامنت");
            TextView tvEmpty = new TextView(activity);
            tvEmpty.setText("كن أول من يقيّم هذا النشاط ويساعد أهالي شبرامنت.");
            tvEmpty.setTextSize(12.5f);
            tvEmpty.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            sb.llProfileReviewsList.addView(tvEmpty);
            return;
        }

        double sum = 0;
        for (CommunityReview r : reviews) sum += r.rating;
        double avg = sum / reviews.size();
        sb.tvProfileReviewsTitle.setText(String.format(Locale.US,
                "تقييمات أهالي شبرامنت (★ %.1f • %d)", avg, reviews.size()));
        sb.tvProfileRating.setText(String.format(Locale.US, "★ %.1f (%d)", avg, reviews.size()));
        sb.tvProfileRating.setTextColor(night ? Color.parseColor("#FBBF24") : Color.parseColor("#B45309"));
        sb.tvProfileRating.setVisibility(View.VISIBLE);

        int shown = Math.min(5, reviews.size());
        for (int i = 0; i < shown; i++) {
            CommunityReview rev = reviews.get(i);
            if (i > 0) {
                View div = new View(activity);
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
                dLp.setMargins(0, dp(7), 0, dp(7));
                div.setLayoutParams(dLp);
                div.setBackgroundColor(dividerColor);
                sb.llProfileReviewsList.addView(div);
            }

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.VERTICAL);

            LinearLayout header = new LinearLayout(activity);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvAuthor = new TextView(activity);
            tvAuthor.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvAuthor.setText(rev.authorName);
            tvAuthor.setTextSize(13f);
            tvAuthor.setTypeface(null, Typeface.BOLD);
            tvAuthor.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            header.addView(tvAuthor);

            StringBuilder starsText = new StringBuilder();
            for (int s = 1; s <= 5; s++) starsText.append(s <= rev.rating ? "★" : "☆");
            TextView tvStars = new TextView(activity);
            tvStars.setText(starsText.toString());
            tvStars.setTextSize(12.5f);
            tvStars.setTextColor(night ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706"));
            header.addView(tvStars);

            FirebaseUser curU = FirebaseAuth.getInstance().getCurrentUser();
            boolean canDelRev = callbacks.isAdmin()
                    || (curU != null && !curU.isAnonymous() && curU.getUid().equals(rev.uid));
            if (canDelRev) {
                TextView tvDelRev = new TextView(activity);
                tvDelRev.setText("حذف");
                tvDelRev.setTextSize(10.5f);
                tvDelRev.setTypeface(null, Typeface.BOLD);
                tvDelRev.setTextColor(Color.parseColor("#991B1B"));
                tvDelRev.setPadding(dp(7), dp(2), dp(7), dp(2));
                tvDelRev.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#FEE2E2"));
                LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                dlLp.setMarginStart(dp(6));
                tvDelRev.setLayoutParams(dlLp);
                tvDelRev.setOnClickListener(v -> confirmDeleteReview(item.id, rev, () -> loadAndRenderBusinessReviews(item, sb)));
                header.addView(tvDelRev);
            }
            row.addView(header);

            if (!rev.comment.isEmpty()) {
                TextView tvComment = new TextView(activity);
                tvComment.setPadding(0, dp(3), 0, 0);
                tvComment.setText(rev.comment);
                tvComment.setTextSize(12.5f);
                tvComment.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                row.addView(tvComment);
            }
            sb.llProfileReviewsList.addView(row);
        }
    }

    private void confirmDeleteReview(@NonNull String serviceId, @NonNull CommunityReview rev, @NonNull Runnable onDeleted) {
        new AlertDialog.Builder(activity)
                .setTitle("حذف التقييم")
                .setMessage("هل تريد حذف تقييم «" + rev.authorName + "» نهائياً؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف نهائي", (d, w) -> {
                    // حذف من الكاش المحلي
                    List<CommunityReview> kept = new ArrayList<>();
                    for (CommunityReview r : readLocalReviews(serviceId)) {
                        if (!r.uid.equals(rev.uid)) kept.add(r);
                    }
                    JSONArray arr = new JSONArray();
                    for (CommunityReview r : kept) {
                        try {
                            JSONObject o = new JSONObject();
                            o.put("uid", r.uid); o.put("authorName", r.authorName);
                            o.put("rating", r.rating); o.put("comment", r.comment);
                            o.put("updatedAtMs", r.updatedAtMs);
                            arr.put(o);
                        } catch (Exception ignored) {}
                    }
                    communityPrefs().edit().putString("reviews_" + serviceId, arr.toString()).apply();
                    // حذف من Firestore مع انتظار الاكتمال قبل تحديث القائمة
                    try {
                        FirebaseFirestore.getInstance()
                                .collection("services")
                                .document(serviceId)
                                .collection("reviews")
                                .document(rev.uid)
                                .delete()
                                .addOnCompleteListener(t -> {
                                    if (activity.isFinishing() || activity.isDestroyed()) return;
                                    if (t.isSuccessful()) {
                                        Toast.makeText(activity, "تم حذف التقييم نهائياً ✓", Toast.LENGTH_SHORT).show();
                                        onDeleted.run();
                                    } else {
                                        Toast.makeText(activity, "تعذر حذف التقييم من الخادم، حاول مجدداً", Toast.LENGTH_SHORT).show();
                                    }
                                });
                    } catch (Throwable ignored) {
                        Toast.makeText(activity, "تم حذف التقييم نهائياً ✓", Toast.LENGTH_SHORT).show();
                        onDeleted.run();
                    }
                })
                .show();
    }

    /** نافذة إدارة ومراجعة تقييمات وتعليقات الأنشطة التجارية للأدمن (مع الحذف الفوري) */
    public void showAdminReviewsModerationDialog(@NonNull List<ServiceItem> allServices) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (allServices.isEmpty()) {
            Toast.makeText(activity, "لا توجد أنشطة محمّلة حالياً", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[allServices.size()];
        for (int i = 0; i < allServices.size(); i++) {
            names[i] = allServices.get(i).name;
        }
        new AlertDialog.Builder(activity)
                .setTitle("اختر نشاطاً لمراجعة أو حذف تقييماته")
                .setItems(names, (d, which) -> {
                    if (which >= 0 && which < allServices.size()) {
                        showBusinessProfileDialog(allServices.get(which));
                    }
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void showAddReviewDialog(@NonNull ServiceItem item,
                                     @NonNull BottomSheetBusinessProfileBinding sb) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> openAddReviewDialogVerified(item, sb));
    }

    private void openAddReviewDialogVerified(@NonNull ServiceItem item,
                                             @NonNull BottomSheetBusinessProfileBinding sb) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.isAnonymous()) return;

        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(14), dp(20), dp(8));

        TextView tvPrompt = new TextView(activity);
        tvPrompt.setText("اختر تقييمك بالنجوم:");
        tvPrompt.setTextSize(13.5f);
        tvPrompt.setTypeface(null, Typeface.BOLD);
        tvPrompt.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        form.addView(tvPrompt);

        final int[] selectedStars = {5};
        LinearLayout starsRow = new LinearLayout(activity);
        starsRow.setOrientation(LinearLayout.HORIZONTAL);
        starsRow.setGravity(Gravity.CENTER_HORIZONTAL);
        starsRow.setPadding(0, dp(10), 0, dp(10));

        final TextView[] starViews = new TextView[5];
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        int activeColor = night ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706");
        int inactiveColor = ShabramantModelsAndUtils.secondaryTextColor(activity);

        Runnable refreshStars = () -> {
            for (int i = 0; i < 5; i++) {
                boolean active = (i + 1) <= selectedStars[0];
                starViews[i].setText(active ? "★" : "☆");
                starViews[i].setTextColor(active ? activeColor : inactiveColor);
            }
        };

        for (int i = 0; i < 5; i++) {
            final int starNum = i + 1;
            TextView tvS = new TextView(activity);
            tvS.setText("★");
            tvS.setTextSize(30f);
            tvS.setPadding(dp(6), dp(2), dp(6), dp(2));
            tvS.setOnClickListener(v -> {
                selectedStars[0] = starNum;
                refreshStars.run();
            });
            starViews[i] = tvS;
            starsRow.addView(tvS);
        }
        refreshStars.run();
        form.addView(starsRow);

        EditText etComment = new EditText(activity);
        etComment.setHint("اكتب تجربتك باختصار (اختياري)");
        etComment.setMinLines(2);
        etComment.setMaxLines(4);
        etComment.setFilters(new InputFilter[]{new InputFilter.LengthFilter(240)});
        form.addView(etComment);

        new AlertDialog.Builder(activity)
                .setTitle("تقييم " + item.name)
                .setView(form)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ التقييم", (d, w) -> {
                    String comment = etComment.getText().toString().trim();
                    String author = !TextUtils.isEmpty(user.getDisplayName())
                            ? user.getDisplayName()
                            : "مستخدم شبرامنت لايف";
                    long now = System.currentTimeMillis();
                    CommunityReview rev = new CommunityReview(user.getUid(), author, selectedStars[0], comment, now);
                    saveLocalReview(item.id, rev);
                    loadAndRenderBusinessReviews(item, sb);

                    Map<String, Object> doc = new HashMap<>();
                    doc.put("uid", rev.uid);
                    doc.put("authorName", rev.authorName);
                    doc.put("rating", rev.rating);
                    doc.put("comment", rev.comment);
                    doc.put("updatedAtMs", rev.updatedAtMs);

                    try {
                        FirebaseFirestore.getInstance()
                                .collection("services")
                                .document(item.id)
                                .collection("reviews")
                                .document(user.getUid())
                                .set(doc)
                                .addOnSuccessListener(unused -> {
                                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                                        Toast.makeText(activity, "تم نشر تقييمك بنجاح ★", Toast.LENGTH_SHORT).show();
                                        loadAndRenderBusinessReviews(item, sb);
                                        callbacks.onPositiveEngagementEvent();
                                    }
                                })
                                .addOnFailureListener(err -> {
                                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                                        Toast.makeText(activity, "تم حفظ تقييمك على جهازك ★", Toast.LENGTH_SHORT).show();
                                    }
                                });
                    } catch (Throwable ignored) {
                        Toast.makeText(activity, "تم حفظ تقييمك على جهازك ★", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private List<CommunityReview> readLocalReviews(@NonNull String serviceId) {
        List<CommunityReview> out = new ArrayList<>();
        String raw = communityPrefs().getString("reviews_" + serviceId, "");
        if (raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new CommunityReview(
                        o.optString("uid", ""),
                        o.optString("authorName", ""),
                        o.optInt("rating", 5),
                        o.optString("comment", ""),
                        o.optLong("updatedAtMs", 0L)));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void saveLocalReview(@NonNull String serviceId, @NonNull CommunityReview review) {
        List<CommunityReview> existing = readLocalReviews(serviceId);
        List<CommunityReview> updated = new ArrayList<>();
        updated.add(review);
        for (CommunityReview r : existing) {
            if (!r.uid.equals(review.uid)) updated.add(r);
        }
        JSONArray arr = new JSONArray();
        for (CommunityReview r : updated) {
            try {
                JSONObject o = new JSONObject();
                o.put("uid", r.uid);
                o.put("authorName", r.authorName);
                o.put("rating", r.rating);
                o.put("comment", r.comment);
                o.put("updatedAtMs", r.updatedAtMs);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        communityPrefs().edit().putString("reviews_" + serviceId, arr.toString()).apply();
    }

    // ==================== تأكيد البلاغات المجتمعي («عندي نفس المشكلة +1») ====================

    private void bindReportConfirmButton(@NonNull MaterialButton btn,
                                         @NonNull ShabramantDynamicHelper.SectionItem report) {
        if (TextUtils.isEmpty(report.id)) {
            btn.setVisibility(View.GONE);
            return;
        }
        String localKey = "confirm_report_" + report.id;
        final boolean[] confirmed = {communityPrefs().getBoolean(localKey, false)};
        final int[] count = {confirmed[0] ? 1 : 0};

        applyConfirmButtonStyle(btn, confirmed[0], count[0]);

        try {
            FirebaseFirestore.getInstance()
                    .collection("report_confirmations")
                    .whereEqualTo("reportId", report.id)
                    .limit(100)
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (activity.isFinishing() || activity.isDestroyed() || snap == null) return;
                        int remoteCount = snap.size();
                        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
                        boolean userHasRemote = false;
                        if (u != null && !u.isAnonymous()) {
                            String expectedId = report.id + "_" + u.getUid();
                            for (DocumentSnapshot d : snap.getDocuments()) {
                                if (expectedId.equals(d.getId())) {
                                    userHasRemote = true;
                                    break;
                                }
                            }
                        }
                        if (userHasRemote) {
                            confirmed[0] = true;
                            communityPrefs().edit().putBoolean(localKey, true).apply();
                        }
                        count[0] = Math.max(remoteCount, confirmed[0] ? 1 : 0);
                        applyConfirmButtonStyle(btn, confirmed[0], count[0]);
                    })
                    .addOnFailureListener(e -> {
                        // استمرار بالعدّاد المحلي دون أخطاء
                    });
        } catch (Throwable ignored) {
        }

        btn.setOnClickListener(v -> {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null || user.isAnonymous()) {
                callbacks.onRequireGoogleSignIn(() -> btn.performClick());
                return;
            }
            boolean nextState = !confirmed[0];
            confirmed[0] = nextState;
            count[0] = Math.max(0, count[0] + (nextState ? 1 : -1));
            communityPrefs().edit().putBoolean(localKey, nextState).apply();
            applyConfirmButtonStyle(btn, confirmed[0], count[0]);

            String docId = report.id + "_" + user.getUid();
            try {
                if (nextState) {
                    Map<String, Object> data = new HashMap<>();
                    data.put("reportId", report.id);
                    data.put("uid", user.getUid());
                    data.put("createdAtMs", System.currentTimeMillis());
                    FirebaseFirestore.getInstance()
                            .collection("report_confirmations")
                            .document(docId)
                            .set(data)
                            .addOnSuccessListener(unused -> {
                                if (!activity.isFinishing() && !activity.isDestroyed()) {
                                    Toast.makeText(activity, "تم تأكيد وجود نفس المشكلة لرفع أولويتها ✓", Toast.LENGTH_SHORT).show();
                                    callbacks.onPositiveEngagementEvent();
                                }
                            });
                } else {
                    FirebaseFirestore.getInstance()
                            .collection("report_confirmations")
                            .document(docId)
                            .delete();
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private void applyConfirmButtonStyle(@NonNull MaterialButton btn, boolean confirmed, int count) {
        if (confirmed) {
            btn.setText(count > 0 ? "أكّدت المشكلة ✓ (" + count + ")" : "أكّدت المشكلة ✓");
            btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
            btn.setTextColor(Color.parseColor("#166534"));
            btn.setIconTint(ColorStateList.valueOf(Color.parseColor("#166534")));
        } else {
            btn.setText(count > 0 ? "عندي نفس المشكلة (" + count + ")" : "عندي نفس المشكلة (+1)");
            btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FEF3C7")));
            btn.setTextColor(Color.parseColor("#92400E"));
            btn.setIconTint(ColorStateList.valueOf(Color.parseColor("#92400E")));
        }
    }

    private int dp(int value) {
        return ShabramantModelsAndUtils.dp(activity, value);
    }
}
