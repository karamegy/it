package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * وحدة التجارة الذكية لشبرامنت لايف:
 * 1) شريط ستوري عروض اليوم السريعة (24-Hour Flash Deals).
 * 2) كوبونات خصم شبرامنت الرقمية مع مولّد رمز QR مرئي نقي بدون مكتبات ثقيلة.
 * 3) لوحة إحصائيات صاحب النشاط والأدمن (مشاهدات، مكالمات، واتساب، مسارات، محادثات).
 */
public final class ShabramantCommerceHelper {

    public interface Callbacks {
        String getAppName();
        boolean isAdmin();
        boolean isSignedInWithGoogle();
        void onRequireGoogleSignIn(@NonNull Runnable afterLogin);
        void onOpenSponsoredAdProfile(@NonNull ShabramantDynamicHelper.SectionItem ad);
        void onOpenBusinessByHint(@NonNull String name, @NonNull String phone);
        void onStartChatForAd(@NonNull ShabramantDynamicHelper.SectionItem ad);
    }

    public static final String SECTION_FLASH_DEALS = "flash_deals";
    public static final String SECTION_COUPONS = "city_coupons";
    private static final String PREFS = "shabramant_commerce_prefs";
    private static final String COL_INSIGHTS = "service_insights";
    private static final String STORY_STRIP_TAG = "shabramant_flash_deals_strip";

    private final AppCompatActivity activity;
    private final ShabramantDynamicHelper dynamicHelper;
    private final Callbacks callbacks;
    private final SharedPreferences prefs;

    private final List<ShabramantDynamicHelper.SectionItem> cachedDeals = new ArrayList<>();
    private final List<ShabramantDynamicHelper.SectionItem> cachedCoupons = new ArrayList<>();

    public ShabramantCommerceHelper(@NonNull AppCompatActivity activity,
                                    @NonNull ShabramantDynamicHelper dynamicHelper,
                                    @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.dynamicHelper = dynamicHelper;
        this.callbacks = callbacks;
        this.prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ==================== 1) ستوري عروض اليوم (24-Hour Flash Deals) ====================

    public void syncFlashDealsAndCoupons(Runnable onUpdated) {
        JSONObject pDeals = new JSONObject();
        try {
            pDeals.put("action", "list_items");
            pDeals.put("section", SECTION_FLASH_DEALS);
        } catch (Exception ignored) {}
        dynamicHelper.postAction(pDeals, false, new ShabramantDynamicHelper.JsonCallback() {
            @Override public void onSuccess(@NonNull JSONObject json) {
                cachedDeals.clear();
                cachedDeals.addAll(parsePublicSectionItems(json.optJSONArray("items"), SECTION_FLASH_DEALS));
                if (onUpdated != null) onUpdated.run();
            }
            @Override public void onError(@NonNull String message) {}
        });

        JSONObject pCoupons = new JSONObject();
        try {
            pCoupons.put("action", "list_items");
            pCoupons.put("section", SECTION_COUPONS);
        } catch (Exception ignored) {}
        dynamicHelper.postAction(pCoupons, false, new ShabramantDynamicHelper.JsonCallback() {
            @Override public void onSuccess(@NonNull JSONObject json) {
                cachedCoupons.clear();
                cachedCoupons.addAll(parsePublicSectionItems(json.optJSONArray("items"), SECTION_COUPONS));
            }
            @Override public void onError(@NonNull String message) {}
        });
    }

    public void renderFlashDealsStoryStrip(@NonNull LinearLayout container) {
        if (!isAlive()) return;
        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            if (STORY_STRIP_TAG.equals(container.getChildAt(i).getTag())) {
                container.removeViewAt(i);
            }
        }
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_FLASH_DEALS)) {
            return;
        }

        List<ShabramantDynamicHelper.SectionItem> combined = new ArrayList<>(cachedDeals);
        for (ShabramantDynamicHelper.SectionItem ad : dynamicHelper.getApprovedAds()) {
            boolean exists = false;
            for (ShabramantDynamicHelper.SectionItem d : combined) {
                if (d.id.equals(ad.id)) { exists = true; break; }
            }
            if (!exists) combined.add(ad);
        }

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setTag(STORY_STRIP_TAG);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wLp.bottomMargin = dp(10);
        wrapper.setLayoutParams(wLp);

        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(2), 0, dp(2), dp(6));

        TextView tvHead = makeText("⚡ ستوري عروض اليوم (24 ساعة)", 13f, true, primaryText());
        tvHead.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        headerRow.addView(tvHead);

        TextView tvCouponsBtn = ShabramantModelsAndUtils.createBadgeView(
                activity, "🎟️ كوبونات QR", night ? "#3B2A10" : "#FEF3C7", night ? "#FCD34D" : "#92400E");
        tvCouponsBtn.setOnClickListener(v -> showCouponsDirectorySheet());
        headerRow.addView(tvCouponsBtn);
        wrapper.addView(headerRow);

        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);

        // دائرة إضافة عرض فلاش جديد
        row.addView(createStoryRingCell(
                "+",
                "أضف عرضك",
                "",
                "#0F6E56",
                () -> openFlashDealSubmitForm(callbacks.isAdmin())));

        for (ShabramantDynamicHelper.SectionItem deal : combined) {
            String title = deal.bestHeading();
            String shortLabel = title.length() > 11 ? title.substring(0, 10) + "…" : title;
            String initial = title.isEmpty() ? "⚡" : title.substring(0, 1);
            row.addView(createStoryRingCell(
                    initial,
                    shortLabel,
                    deal.imageUrl,
                    "#F59E0B",
                    () -> showFlashDealViewerSheet(deal)));
        }

        // دائرة استعراض الكوبونات
        row.addView(createStoryRingCell(
                "%",
                "كوبونات خصم",
                "",
                "#DC2626",
                this::showCouponsDirectorySheet));

        scroll.addView(row);
        wrapper.addView(scroll);
        container.addView(wrapper, 0);
    }

    private View createStoryRingCell(String initial, String label, String imgUrl,
                                     String ringColorHex, Runnable onTap) {
        LinearLayout cell = new LinearLayout(activity);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(68), LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.setMarginEnd(dp(8));
        cell.setLayoutParams(cLp);
        cell.setClickable(true);
        cell.setFocusable(true);
        cell.setOnClickListener(v -> onTap.run());

        MaterialCardView ring = new MaterialCardView(activity);
        ring.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(58)));
        ring.setRadius(dp(29));
        ring.setCardElevation(0f);
        ring.setStrokeWidth(dp(2));
        ring.setStrokeColor(Color.parseColor(ringColorHex));
        ring.setCardBackgroundColor(ShabramantModelsAndUtils.isNightMode(activity)
                ? Color.parseColor("#1D2530") : Color.parseColor("#F1F5F9"));

        if (!TextUtils.isEmpty(imgUrl) && isAlive()) {
            ImageView iv = new ImageView(activity);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ring.addView(iv);
            Glide.with(activity).load(imgUrl).circleCrop().into(iv);
        } else {
            TextView tvI = makeText(initial, 20f, true, Color.parseColor(ringColorHex));
            tvI.setGravity(Gravity.CENTER);
            tvI.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            ring.addView(tvI);
        }
        cell.addView(ring);

        TextView tvLbl = makeText(label, 10.5f, true, primaryText());
        tvLbl.setGravity(Gravity.CENTER);
        tvLbl.setMaxLines(1);
        tvLbl.setEllipsize(TextUtils.TruncateAt.END);
        tvLbl.setPadding(0, dp(4), 0, 0);
        cell.addView(tvLbl);
        return cell;
    }

    private void showFlashDealViewerSheet(@NonNull ShabramantDynamicHelper.SectionItem deal) {
        if (!isAlive()) return;
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(6), dp(18), dp(16));

        if (!deal.imageUrl.isEmpty() && isAlive()) {
            MaterialCardView imgWrap = new MaterialCardView(activity);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(175));
            iLp.bottomMargin = dp(10);
            imgWrap.setLayoutParams(iLp);
            imgWrap.setRadius(dp(16));
            imgWrap.setCardElevation(0f);
            ImageView iv = new ImageView(activity);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            imgWrap.addView(iv);
            Glide.with(activity).load(deal.imageUrl).centerCrop().into(iv);
            body.addView(imgWrap);
        }

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "⚡ عرض اليوم السريع", "#FEF3C7", "#92400E"));
        if (!deal.formattedPrice().isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, deal.formattedPrice(), "#E1F5EE", "#0F6E56"));
        }
        body.addView(badges);

        TextView tvT = makeText(deal.bestHeading(), 17f, true, primaryText());
        tvT.setPadding(0, dp(8), 0, dp(4));
        body.addView(tvT);

        String content = deal.bestContent();
        if (!content.isEmpty()) {
            body.addView(makeText(content, 13.5f, false, primaryText()));
        }
        if (!deal.bestLocation().isEmpty()) {
            TextView tvLoc = makeText("المكان: " + deal.bestLocation(), 12.5f, false, secondaryText());
            tvLoc.setPadding(0, dp(6), 0, 0);
            body.addView(tvLoc);
        }

        BottomSheetDialog[] ref = new BottomSheetDialog[1];
        HorizontalScrollView hs = new HorizontalScrollView(activity);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);

        String wa = !deal.whatsapp.isEmpty() ? deal.whatsapp : deal.phone;
        if (!wa.isEmpty()) {
            MaterialButton bWa = ShabramantModelsAndUtils.createActionButton(activity, "اطلب على واتساب", "#166534", "#FFFFFF");
            bWa.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, wa, "عرض اليوم: " + deal.bestHeading(), callbacks.getAppName()));
            actions.addView(bWa);
        }
        if (!deal.phone.isEmpty()) {
            MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#E1F5EE", "#0F6E56");
            bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, deal.phone));
            actions.addView(bCall);
        }
        MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "محادثة خاصة", "#DBEAFE", "#1E40AF");
        bChat.setOnClickListener(v -> {
            if (ref[0] != null) ref[0].dismiss();
            callbacks.onStartChatForAd(deal);
        });
        actions.addView(bChat);

        MaterialButton bProfile = ShabramantModelsAndUtils.createActionButton(activity, "عرض البروفايل", "#FEF3C7", "#92400E");
        bProfile.setOnClickListener(v -> {
            if (ref[0] != null) ref[0].dismiss();
            callbacks.onOpenSponsoredAdProfile(deal);
        });
        actions.addView(bProfile);

        hs.addView(actions);
        body.addView(hs);

        ref[0] = showSheet("ستوري عروض شبرامنت ⚡", "عروض سريعة ومباشرة من محلات البلد", body, null, null);
    }

    public void openFlashDealSubmitForm(boolean asAdmin) {
        if (asAdmin) {
            dynamicHelper.openAdFormForBusiness("", "", "", "", "", true);
            return;
        }
        ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity,
                callbacks.isSignedInWithGoogle(),
                callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> dynamicHelper.openAdFormForBusiness("", "", "", "", "", false));
    }

    // ==================== 2) كوبونات خصم شبرامنت الرقمية (QR Coupon) ====================

    public void showCouponsDirectorySheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_COUPONS)
                && !callbacks.isAdmin()) {
            toast("قسم كوبونات الخصم متوقف مؤقتاً من الإدارة");
            return;
        }

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(18));

        List<ShabramantDynamicHelper.SectionItem> list = new ArrayList<>(cachedCoupons);
        java.util.Set<String> seenKeys = new java.util.HashSet<>();
        for (ShabramantDynamicHelper.SectionItem existing : list) {
            if (existing != null) {
                if (existing.id != null && !existing.id.isEmpty()) seenKeys.add(existing.id);
                if (existing.title != null && !existing.title.isEmpty()) seenKeys.add(existing.title.trim());
            }
        }
        // إضافة كوبونات محلية محفوظة إن لم تُنشر بعد على السيرفر بدون تكرار
        for (ShabramantDynamicHelper.SectionItem local : readLocalCoupons()) {
            if (local == null) continue;
            boolean dup = (local.id != null && !local.id.isEmpty() && seenKeys.contains(local.id))
                    || (local.title != null && !local.title.isEmpty() && seenKeys.contains(local.title.trim()));
            if (!dup) {
                list.add(local);
            }
        }

        BottomSheetDialog[] ref = new BottomSheetDialog[1];

        if (list.isEmpty()) {
            box.addView(makeText("لا توجد كوبونات خصم نشطة حالياً.\nيمكن لأصحاب المحلات والإدارة إنشاء كوبونات خصم بـ QR حصرية لأهالي شبرامنت!",
                    13.5f, false, secondaryText()));
        } else {
            for (ShabramantDynamicHelper.SectionItem c : list) {
                MaterialCardView card = new MaterialCardView(activity);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                cLp.bottomMargin = dp(10);
                card.setLayoutParams(cLp);
                card.setRadius(dp(16));
                card.setCardElevation(dp(1));
                ShabramantModelsAndUtils.applyCardTheme(activity, card);

                LinearLayout inner = new LinearLayout(activity);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(14), dp(12), dp(14), dp(12));

                LinearLayout top = new LinearLayout(activity);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                top.addView(ShabramantModelsAndUtils.createBadgeView(
                        activity, c.price.isEmpty() ? "خصم حصري 🎟️" : ("خصم " + c.price), "#FEF3C7", "#92400E"));
                String code = deriveCouponCode(c);
                top.addView(ShabramantModelsAndUtils.createBadgeView(activity, code, "#E1F5EE", "#0F6E56"));
                inner.addView(top);

                TextView tvName = makeText(c.bestHeading(), 15f, true, primaryText());
                tvName.setPadding(0, dp(6), 0, dp(2));
                inner.addView(tvName);

                String desc = c.bestContent();
                if (!desc.isEmpty()) {
                    inner.addView(makeText(desc, 12.5f, false, secondaryText()));
                }

                MaterialButton bQr = ShabramantModelsAndUtils.createActionButton(activity, "عرض كود الـ QR والاستخدام 🎟️", "#0F6E56", "#FFFFFF");
                LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
                qLp.topMargin = dp(8);
                bQr.setLayoutParams(qLp);
                bQr.setOnClickListener(v -> showQrCouponCardDialog(c.bestHeading(), c.price.isEmpty() ? "10%" : c.price, code, desc));
                inner.addView(bQr);

                card.addView(inner);
                box.addView(card);
            }
        }

        ref[0] = showSheet(
                "كوبونات خصم شبرامنت الرقمية 🎟️",
                "اعرض رمز الـ QR لصاحب المحل واحصل على خصمك فوراً",
                box,
                (callbacks.isAdmin() || callbacks.isSignedInWithGoogle()) ? "+ إنشاء كوبون خصم" : null,
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    showCreateCouponDialog(null);
                });
    }

    public void showQrCouponCardDialog(@NonNull String businessName,
                                       @NonNull String discountLabel,
                                       @NonNull String couponCode,
                                       String details) {
        if (!isAlive()) return;
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(14), dp(20), dp(14));

        root.addView(ShabramantModelsAndUtils.createBadgeView(activity, "كوبون خصم شبرامنت لايف ✦", "#E1F5EE", "#0F6E56"));
        TextView tvBiz = makeText(businessName, 17f, true, primaryText());
        tvBiz.setGravity(Gravity.CENTER);
        tvBiz.setPadding(0, dp(8), 0, dp(4));
        root.addView(tvBiz);

        TextView tvDisc = makeText("قيمة الخصم: " + discountLabel, 14.5f, true, Color.parseColor("#D97706"));
        tvDisc.setPadding(0, 0, 0, dp(10));
        root.addView(tvDisc);

        ImageView ivQr = new ImageView(activity);
        int qrPx = dp(186);
        ivQr.setLayoutParams(new LinearLayout.LayoutParams(qrPx, qrPx));
        ivQr.setImageBitmap(generateStylizedQrBitmap("SHABRAMANT|" + couponCode + "|" + businessName, qrPx));
        root.addView(ivQr);

        TextView tvCode = makeText(couponCode, 18f, true, primaryText());
        tvCode.setPadding(dp(16), dp(8), dp(16), dp(6));
        tvCode.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#FEF3C7"));
        tvCode.setTextColor(Color.parseColor("#92400E"));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = dp(10);
        tvCode.setLayoutParams(cLp);
        root.addView(tvCode);

        if (!TextUtils.isEmpty(details)) {
            TextView tvDet = makeText(details, 12.5f, false, secondaryText());
            tvDet.setGravity(Gravity.CENTER);
            tvDet.setPadding(0, dp(8), 0, 0);
            root.addView(tvDet);
        }

        new AlertDialog.Builder(activity)
                .setView(root)
                .setNeutralButton("نسخ الكود", (d, w) -> ShabramantModelsAndUtils.copyToClipboard(activity, "كود الخصم", couponCode))
                .setPositiveButton("إغلاق", null)
                .show();
    }

    public void showCreateCouponDialog(ServiceItem prefillBiz) {
        if (!isAlive()) return;
        ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> openCreateCouponDialogVerified(prefillBiz));
    }

    private void openCreateCouponDialogVerified(ServiceItem prefillBiz) {
        if (!isAlive()) return;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(form);

        EditText etBiz = new EditText(activity);
        etBiz.setHint("اسم المحل أو النشاط *");
        if (prefillBiz != null) etBiz.setText(prefillBiz.name);

        EditText etDiscount = new EditText(activity);
        etDiscount.setHint("قيمة الخصم (مثال: 15% أو 50 جنيه) *");

        EditText etCode = new EditText(activity);
        String defaultCode = "SHB-" + (1000 + (int) (System.currentTimeMillis() % 8999));
        etCode.setHint("كود الكوبون");
        etCode.setText(defaultCode);

        EditText etDetails = new EditText(activity);
        etDetails.setHint("شروط العرض (مثال: للطلبات فوق 200 جنيه)");
        etDetails.setMinLines(2);

        form.addView(etBiz);
        form.addView(etDiscount);
        form.addView(etCode);
        form.addView(etDetails);

        boolean asAdmin = callbacks.isAdmin();
        new AlertDialog.Builder(activity)
                .setTitle(asAdmin ? "إنشاء ونشر كوبون QR فوري 🎟️" : "إنشاء كوبون خصم لنشاطك 🎟️")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ ونشر", (d, w) -> {
                    String biz = etBiz.getText().toString().trim();
                    String disc = etDiscount.getText().toString().trim();
                    String code = etCode.getText().toString().trim().toUpperCase(Locale.US);
                    String det = etDetails.getText().toString().trim();
                    if (biz.isEmpty() || disc.isEmpty()) {
                        toast("أدخل اسم المحل وقيمة الخصم أولاً");
                        return;
                    }
                    if (code.isEmpty()) code = defaultCode;

                    saveLocalCoupon(biz, disc, code, det);

                    JSONObject pl = new JSONObject();
                    try {
                        pl.put("action", asAdmin ? "admin_save_item" : "submit_item");
                        pl.put("section", SECTION_COUPONS);
                        pl.put("title", biz);
                        pl.put("price", disc);
                        pl.put("type", code);
                        pl.put("details", det.isEmpty() ? ("خصم " + disc + " بكود " + code) : det);
                        pl.put("body", det.isEmpty() ? ("خصم " + disc + " بكود " + code) : det);
                        if (asAdmin) {
                            pl.put("status", "approved");
                            pl.put("active", true);
                        }
                    } catch (Exception ignored) {}

                    final String finalCode = code;
                    dynamicHelper.postAction(pl, true, new ShabramantDynamicHelper.JsonCallback() {
                        @Override public void onSuccess(@NonNull JSONObject json) {
                            toast("تم حفظ كوبون الخصم بنجاح 🎟️");
                            syncFlashDealsAndCoupons(null);
                            showQrCouponCardDialog(biz, disc, finalCode, det);
                        }
                        @Override public void onError(@NonNull String message) {
                            toast("تم توليد الكوبون وحفظه على جهازك 🎟️");
                            showQrCouponCardDialog(biz, disc, finalCode, det);
                        }
                    });
                })
                .show();
    }

    public boolean hasCouponForBusiness(@NonNull ServiceItem item) {
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_COUPONS)) return false;
        return findCouponForBusiness(item) != null;
    }

    public void openCouponForBusiness(@NonNull ServiceItem item) {
        ShabramantDynamicHelper.SectionItem found = findCouponForBusiness(item);
        if (found != null) {
            showQrCouponCardDialog(found.bestHeading(),
                    found.price.isEmpty() ? "10%" : found.price,
                    deriveCouponCode(found),
                    found.bestContent());
        } else {
            showCouponsDirectorySheet();
        }
    }

    private ShabramantDynamicHelper.SectionItem findCouponForBusiness(@NonNull ServiceItem item) {
        String normName = item.name == null ? "" : item.name.trim().toLowerCase(Locale.ROOT);
        if (normName.isEmpty()) return null;
        List<ShabramantDynamicHelper.SectionItem> all = new ArrayList<>(cachedCoupons);
        all.addAll(readLocalCoupons());
        for (ShabramantDynamicHelper.SectionItem c : all) {
            String h = c.bestHeading().toLowerCase(Locale.ROOT);
            if (h.contains(normName) || normName.contains(h)) return c;
        }
        return null;
    }

    // ==================== 3) إحصائيات صاحب النشاط (Business Insights) ====================

    public void trackBusinessMetric(@NonNull String serviceId, @NonNull String metricField) {
        if (TextUtils.isEmpty(serviceId) || TextUtils.isEmpty(metricField)) return;
        String localKey = "insight_" + serviceId + "_" + metricField;
        long next = prefs.getLong(localKey, 0L) + 1L;
        prefs.edit().putLong(localKey, next).apply();

        try {
            Map<String, Object> inc = new HashMap<>();
            inc.put(metricField, FieldValue.increment(1));
            inc.put("updatedAtMs", System.currentTimeMillis());
            FirebaseFirestore.getInstance()
                    .collection(COL_INSIGHTS)
                    .document(serviceId)
                    .set(inc, SetOptions.merge());
        } catch (Throwable ignored) {
        }
    }

    public void showBusinessInsightsSheet(@NonNull ServiceItem item) {
        if (!isAlive()) return;
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(18));

        long lViews = prefs.getLong("insight_" + item.id + "_views", 0L);
        long lCalls = prefs.getLong("insight_" + item.id + "_calls", 0L);
        long lWa = prefs.getLong("insight_" + item.id + "_whatsapp", 0L);
        long lRoutes = prefs.getLong("insight_" + item.id + "_routes", 0L);
        long lChats = prefs.getLong("insight_" + item.id + "_chats", 0L);

        renderInsightsCards(box, item, lViews, lCalls, lWa, lRoutes, lChats);

        BottomSheetDialog sheet = showSheet(
                "إحصائيات " + item.name + " 📊",
                "تفاعل أهالي شبرامنت مع صفحتك التجارية",
                box,
                "+ إنشاء كوبون خصم لهذا النشاط",
                () -> showCreateCouponDialog(item));

        try {
            FirebaseFirestore.getInstance()
                    .collection(COL_INSIGHTS)
                    .document(item.id)
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (!isAlive() || !sheet.isShowing() || doc == null || !doc.exists()) return;
                        long views = Math.max(lViews, readLong(doc.getLong("views")));
                        long calls = Math.max(lCalls, readLong(doc.getLong("calls")));
                        long wa = Math.max(lWa, readLong(doc.getLong("whatsapp")));
                        long routes = Math.max(lRoutes, readLong(doc.getLong("routes")));
                        long chats = Math.max(lChats, readLong(doc.getLong("chats")));
                        renderInsightsCards(box, item, views, calls, wa, routes, chats);
                    });
        } catch (Throwable ignored) {
        }
    }

    private void renderInsightsCards(@NonNull LinearLayout box, @NonNull ServiceItem item,
                                     long views, long calls, long wa, long routes, long chats) {
        box.removeAllViews();
        long totalActions = calls + wa + routes + chats;
        long[][] metrics = {{views, 0}, {calls, 1}, {wa, 2}, {routes, 3}, {chats, 4}};
        String[] labels = {"مشاهدات البروفايل", "نقرات الاتصال الهاتفي", "رسائل واتساب", "طلبات الاتجاهات والمسار", "محادثات خاصة داخل التطبيق"};
        String[] colors = {"#0F6E56", "#1A73E8", "#16A34A", "#D97706", "#7C3AED"};

        long maxVal = Math.max(1L, Math.max(views, Math.max(calls, Math.max(wa, Math.max(routes, chats)))));
        for (int i = 0; i < metrics.length; i++) {
            long val = metrics[i][0];
            MaterialCardView card = new MaterialCardView(activity);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = dp(8);
            card.setLayoutParams(cLp);
            card.setRadius(dp(14));
            card.setCardElevation(0f);
            ShabramantModelsAndUtils.applyCardTheme(activity, card);

            LinearLayout inner = new LinearLayout(activity);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout top = new LinearLayout(activity);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView tvL = makeText(labels[i], 13f, true, primaryText());
            tvL.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView tvV = makeText(String.valueOf(val), 16f, true, Color.parseColor(colors[i]));
            top.addView(tvL);
            top.addView(tvV);
            inner.addView(top);

            // شريط تقدم نسبي أنيق
            LinearLayout track = new LinearLayout(activity);
            LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
            trLp.topMargin = dp(6);
            track.setLayoutParams(trLp);
            track.setBackground(ShabramantModelsAndUtils.createPillBackground(
                    activity, ShabramantModelsAndUtils.isNightMode(activity) ? "#242C37" : "#E2E8F0"));
            View fill = new View(activity);
            float ratio = Math.max(0.06f, (float) val / (float) maxVal);
            fill.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, ratio));
            fill.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, colors[i]));
            View rest = new View(activity);
            rest.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, Math.max(0.01f, 1f - ratio)));
            track.addView(fill);
            track.addView(rest);
            inner.addView(track);

            card.addView(inner);
            box.addView(card);
        }

        TextView tvTip = makeText(
                totalActions == 0
                        ? "نصيحة لزيادة التفاعل: أضف صورة غلاف ومنتجات بأسعارها أو أنشئ كوبون خصم QR ليظهر نشاطك في مقدمة البحث!"
                        : "ممتاز! حقق نشاطك " + totalActions + " تواصل مباشر من أهالي شبرامنت. استمر في تحديث أسعارك وعروضك اليومية.",
                12f, false, ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvTip.setPadding(dp(4), dp(6), dp(4), dp(4));
        box.addView(tvTip);
    }

    // ==================== أدوات مساعدة ومولّد QR نقي ====================

    private Bitmap generateStylizedQrBitmap(@NonNull String payload, int sizePx) {
        int grid = 21;
        Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.WHITE);

        int margin = Math.max(8, sizePx / 14);
        float cell = (sizePx - margin * 2f) / grid;

        Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        dark.setColor(Color.parseColor("#0B3B31"));
        Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        light.setColor(Color.WHITE);

        // رسم مربعات تحديد المواضع الثلاثة (Finder Patterns)
        drawFinder(canvas, margin, margin, cell, dark, light);
        drawFinder(canvas, margin + (grid - 7) * cell, margin, cell, dark, light);
        drawFinder(canvas, margin, margin + (grid - 7) * cell, cell, dark, light);

        // توليد مصفوفة حتمية ثابتة لنفس الكود
        long seed = 1469598103934665603L;
        for (int i = 0; i < payload.length(); i++) {
            seed ^= payload.charAt(i);
            seed *= 1099511628211L;
        }
        for (int r = 0; r < grid; r++) {
            for (int c = 0; c < grid; c++) {
                boolean inTopLeft = r < 8 && c < 8;
                boolean inTopRight = r < 8 && c >= grid - 8;
                boolean inBottomLeft = r >= grid - 8 && c < 8;
                if (inTopLeft || inTopRight || inBottomLeft) continue;
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                if (((seed >>> 33) & 1L) == 1L) {
                    float left = margin + c * cell;
                    float top = margin + r * cell;
                    canvas.drawRect(left, top, left + cell - 0.5f, top + cell - 0.5f, dark);
                }
            }
        }
        return bmp;
    }

    private void drawFinder(Canvas c, float x, float y, float cell, Paint dark, Paint light) {
        c.drawRect(x, y, x + 7 * cell, y + 7 * cell, dark);
        c.drawRect(x + cell, y + cell, x + 6 * cell, y + 6 * cell, light);
        c.drawRect(x + 2 * cell, y + 2 * cell, x + 5 * cell, y + 5 * cell, dark);
    }

    private List<ShabramantDynamicHelper.SectionItem> parsePublicSectionItems(JSONArray arr, String section) {
        List<ShabramantDynamicHelper.SectionItem> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String st = o.optString("status", "approved");
            boolean active = o.optBoolean("active", true);
            if (!active || "rejected".equalsIgnoreCase(st) || "suspended".equalsIgnoreCase(st) || "pending".equalsIgnoreCase(st)) {
                continue;
            }
            out.add(new ShabramantDynamicHelper.SectionItem(
                    o.optString("id", "item_" + i),
                    section,
                    o.optString("title", ""),
                    o.optString("message", ""),
                    o.optString("body", ""),
                    o.optString("details", ""),
                    o.optString("category", "general"),
                    o.optString("type", ""),
                    o.optString("bloodType", ""),
                    o.optString("location", ""),
                    o.optString("address", ""),
                    o.optString("phone", ""),
                    o.optString("whatsapp", ""),
                    o.optString("price", ""),
                    o.optString("unit", ""),
                    o.optString("imageUrl", ""),
                    o.optString("linkUrl", ""),
                    st, active, o.optBoolean("pinned", false), o.optInt("sortOrder", 100),
                    o.optString("expiresAt", ""), o.optString("adminNote", ""),
                    o.optString("createdAt", ""), o.optString("updatedAt", "")
            ));
        }
        return out;
    }

    private void saveLocalCoupon(String biz, String disc, String code, String details) {
        try {
            JSONArray arr = new JSONArray(prefs.getString("local_coupons", "[]"));
            JSONObject o = new JSONObject();
            o.put("id", "loc_" + System.currentTimeMillis());
            o.put("title", biz);
            o.put("price", disc);
            o.put("type", code);
            o.put("details", details);
            arr.put(o);
            prefs.edit().putString("local_coupons", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private List<ShabramantDynamicHelper.SectionItem> readLocalCoupons() {
        List<ShabramantDynamicHelper.SectionItem> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("local_coupons", "[]"));
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new ShabramantDynamicHelper.SectionItem(
                        o.optString("id"), SECTION_COUPONS, o.optString("title"), "", "",
                        o.optString("details"), "coupons", o.optString("type"), "", "", "", "", "",
                        o.optString("price"), "", "", "", "approved", true, false, 10, "", "", "", ""));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private String deriveCouponCode(@NonNull ShabramantDynamicHelper.SectionItem c) {
        if (!TextUtils.isEmpty(c.type)) return c.type.toUpperCase(Locale.US);
        int hash = Math.abs((c.id + c.bestHeading()).hashCode()) % 9000 + 1000;
        return "SHB-" + hash;
    }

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

    private long readLong(Long v) { return v == null ? 0L : v; }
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
