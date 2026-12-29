package io.github.karamegy.it;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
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

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.ImageViewCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.firestore.FirebaseFirestore;

import io.github.karamegy.it.ShabramantModelsAndUtils.BackendCallback;
import io.github.karamegy.it.ShabramantModelsAndUtils.ProductEntry;
import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;
import io.github.karamegy.it.databinding.BottomSheetAdminDashboardBinding;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ShabramantOwnerAdminHelper {

    public interface HostCallbacks {
        boolean isSignedInWithGoogle();
        boolean isAdmin();
        boolean isSuperAdmin();
        boolean hasAdminPermission(@NonNull String perm);
        void requireGoogleSignIn(Runnable onAuthorized);
        String getCategoryLabel(String key);
        Location getLastKnownLocation();
        boolean hasLocationPermission();
        void requestLocationPermission(Runnable onGranted);
        void launchImagePicker();
        void sendBackendRequest(JSONObject payload, boolean requireToken, BackendCallback callback);
        void captureAdminFlag(JSONObject json);
        void onAccountUiRefreshNeeded();
        void onReloadServices();
        void onReloadReports();
        void onShowBusinessProfile(ServiceItem item);
        default void onOpenMyChats(String filterServiceId) {}
        default void onOpenBusinessInsights(@NonNull ServiceItem item) {}
        default void onCreateBusinessCoupon(@NonNull ServiceItem item) {}
        default void onOpenAdminChatsModeration() {}
        default void onOpenAdminUtilitiesControl() {}
        default void onOpenAdminCommunityModeration() {}
        default void onOpenAdminReviewsModeration() {}
        default void onOpenUserPublicProfile(@NonNull String uid, @NonNull String name, @NonNull String photoUrl) {}
        default void onStartPrivateChatWithUser(@NonNull String uid, @NonNull String name) {}
        default void onFeatureControlChanged() {}
    }

    private static final class StaffMember {
        final String id;
        final String name;
        final String email;
        final String uid;
        final String role;
        final boolean active;
        final String notes;
        final Map<String, Boolean> permissions;

        StaffMember(String id, String name, String email, String uid, String role,
                    boolean active, String notes, Map<String, Boolean> permissions) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.uid = uid;
            this.role = role;
            this.active = active;
            this.notes = notes;
            this.permissions = permissions;
        }
    }

    private static final class RegisteredUser {
        final String uid;
        final String displayName;
        final String email;
        final String photoUrl;
        final String lastSeenAt;
        final boolean isAdmin;
        final boolean isSuperAdmin;
        final boolean isMainSuperAdmin;
        final String adminDocId;

        RegisteredUser(String uid, String displayName, String email, String photoUrl,
                       String lastSeenAt, boolean isAdmin, boolean isSuperAdmin,
                       boolean isMainSuperAdmin, String adminDocId) {
            this.uid = uid;
            this.displayName = displayName;
            this.email = email;
            this.photoUrl = photoUrl;
            this.lastSeenAt = lastSeenAt;
            this.isAdmin = isAdmin;
            this.isSuperAdmin = isSuperAdmin;
            this.isMainSuperAdmin = isMainSuperAdmin;
            this.adminDocId = adminDocId;
        }
    }

    private static final String[][] PERM_DEFS = {
            {"businesses", "الأنشطة التجارية", "مراجعة واعتماد وتوثيق الأنشطة التجارية"},
            {"reports", "البلاغات", "مراجعة ونشر وتعديل بلاغات المواطنين"},
            {"market", "البورصة", "إدارة بورصة وأسعار اليوم"},
            {"alerts", "التنبيهات", "إدارة تنبيهات المدينة العاجلة"},
            {"blood", "التبرع بالدم", "إدارة نداءات التبرع بالدم"},
            {"sections", "أقسام المجتمع", "إدارة عناصر أقسام المجتمع المخصصة"},
            {"config", "الإعدادات", "تعديل إعدادات التطبيق وGemini والأقسام"},
            {"delete", "الحذف النهائي", "الحذف النهائي للأنشطة التجارية"}
    };

    private final AppCompatActivity activity;
    private final ShabramantDynamicHelper dynamicHelper;
    private final HostCallbacks callbacks;

    private final List<ServiceItem> myBusinesses = new ArrayList<>();

    private String pendingImageUploadType = "logo";
    private EditText pendingLogoUrlInput;
    private EditText pendingCoverUrlInput;
    private EditText pendingProductUrlInput;
    private ImageView pendingLogoPreview;
    private ImageView pendingCoverPreview;
    private ImageView pendingProductPreview;
    private TextView pendingLogoStatus;
    private TextView pendingCoverStatus;
    private TextView pendingProductStatus;
    private MaterialButton pendingPickLogoBtn;
    private MaterialButton pendingPickCoverBtn;
    private MaterialButton pendingPickProductBtn;
    private String pendingLogoSavedUrl = "";
    private String pendingCoverSavedUrl = "";
    private String pendingProductSavedUrl = "";
    private AlertDialog activeBusinessFormDialog;
    private AlertDialog activeSingleProductDialog;
    private int activeImageUploads = 0;

    // حالة لوحة الإدارة الاحترافية (BottomSheet)
    private BottomSheetDialog adminDashboardDialog;
    private BottomSheetAdminDashboardBinding adminBinding;
    private String activeAdminTab = "businesses";
    private String activeBizFilter = "pending";
    private String adminBizSearch = "";
    private final List<ServiceItem> cachedAdminBusinesses = new ArrayList<>();
    private final Map<String, String> cachedReviewedByMap = new LinkedHashMap<>();
    private final List<JSONObject> cachedAdminReports = new ArrayList<>();
    private final List<StaffMember> cachedStaffList = new ArrayList<>();
    private final List<RegisteredUser> cachedUsersList = new ArrayList<>();
    private final Map<String, JSONObject> cachedUserProfilesMap = new LinkedHashMap<>();
    private String adminUserSearch = "";
    private String adminReportSearch = "";
    private JSONObject lastStatsJson;

    public ShabramantOwnerAdminHelper(@NonNull AppCompatActivity activity,
                                      @NonNull ShabramantDynamicHelper dynamicHelper,
                                      @NonNull HostCallbacks callbacks) {
        this.activity = activity;
        this.dynamicHelper = dynamicHelper;
        this.callbacks = callbacks;
    }

    public List<ServiceItem> getMyBusinesses() {
        return myBusinesses;
    }

    public void clearMyBusinesses() {
        myBusinesses.clear();
    }

    public void onImagePicked(Uri uri) {
        if (uri == null) return;
        EditText targetInput;
        ImageView targetPreview;
        TextView targetStatus;
        MaterialButton pickBtn;
        String fallbackUrl;
        if ("product".equals(pendingImageUploadType)) {
            targetInput = pendingProductUrlInput;
            targetPreview = pendingProductPreview;
            targetStatus = pendingProductStatus;
            pickBtn = pendingPickProductBtn;
            fallbackUrl = pendingProductSavedUrl;
        } else if ("logo".equals(pendingImageUploadType)) {
            targetInput = pendingLogoUrlInput;
            targetPreview = pendingLogoPreview;
            targetStatus = pendingLogoStatus;
            pickBtn = pendingPickLogoBtn;
            fallbackUrl = pendingLogoSavedUrl;
        } else {
            targetInput = pendingCoverUrlInput;
            targetPreview = pendingCoverPreview;
            targetStatus = pendingCoverStatus;
            pickBtn = pendingPickCoverBtn;
            fallbackUrl = pendingCoverSavedUrl;
        }
        if (targetInput == null || targetPreview == null) {
            toast("تم إعادة تحميل الشاشة — افتح التعديل واختر الصورة مرة أخرى");
            return;
        }
        uploadSelectedImage(uri, pendingImageUploadType, targetInput, targetPreview,
                targetStatus, pickBtn, fallbackUrl);
    }

    // ==================== نشاطي التجاري وبروفايلي (عبر السيرفر get_my_businesses) ====================

    public void loadMyBusinesses(boolean openDialogAfter) {
        if (!callbacks.isSignedInWithGoogle()) return;
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "get_my_businesses");
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                myBusinesses.clear();
                myBusinesses.addAll(ShabramantModelsAndUtils.parsePlacesArray(json.optJSONArray("businesses")));
                callbacks.onAccountUiRefreshNeeded();
                if (openDialogAfter) {
                    renderMyBusinessDialog();
                }
            }

            @Override
            public void onError(String message) {
                if (openDialogAfter) {
                    toast(message.isEmpty() ? "تعذر جلب بيانات نشاطك حالياً" : message);
                }
            }
        });
    }

    public void showMyBusinessDialog() {
        toast("جاري تحميل بيانات نشاطك...");
        loadMyBusinesses(true);
    }

    private String getOwnerEditLockMessage(ServiceItem biz) {
        if ("pending".equals(biz.status)) {
            return "نشاطك قيد المراجعة حالياً من الإدارة. بعد التوثيق هيتفتحلك التحكم الكامل في المنتجات والأسعار وحالة الفتح.";
        }
        if ("rejected".equals(biz.status)) {
            String why = biz.rejectionReason.isEmpty() ? "" : " السبب: " + biz.rejectionReason;
            return "تم رفض طلب النشاط." + why + " عدّل البيانات وأعد الإرسال للمراجعة.";
        }
        if ("suspended".equals(biz.status)) {
            return "تم إيقاف هذا النشاط مؤقتاً من الإدارة.";
        }
        if ("approved".equals(biz.status) && !biz.verified) {
            return "النشاط ظاهر في الدليل لكنه غير موثّق حالياً، ولا يمكن تعديله إلا بعد حصوله على التوثيق من الإدارة.";
        }
        return "";
    }

    private void renderMyBusinessDialog() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(night ? Color.parseColor("#11161D") : Color.parseColor("#F8FAFC"));
        float r = dp(24); bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(bg);

        View handle = new View(activity);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL; hlp.topMargin = dp(10); hlp.bottomMargin = dp(8);
        handle.setLayoutParams(hlp);
        handle.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, night ? "#3B4554" : "#CBD5E1"));
        handle.setOnClickListener(v -> sheet.dismiss());
        root.addView(handle);

        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(6), dp(16), dp(24));
        scroll.addView(box);
        root.addView(scroll);

        // بطاقة هوية المستخدم والإحصائيات
        com.google.firebase.auth.FirebaseUser user = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        String uName = (user != null && user.getDisplayName() != null && !user.getDisplayName().trim().isEmpty()) ? user.getDisplayName().trim() : "مستخدم شبرامنت لايف";
        String uEmail = (user != null && user.getEmail() != null) ? user.getEmail().trim() : "";
        String uPhoto = (user != null && user.getPhotoUrl() != null) ? user.getPhotoUrl().toString() : "";
        int totalProducts = 0; boolean hasVerified = false;
        for (ServiceItem b : myBusinesses) { totalProducts += b.products.size(); if (b.verified) hasVerified = true; }

        MaterialCardView userCard = new MaterialCardView(activity);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        uLp.bottomMargin = dp(12); userCard.setLayoutParams(uLp); userCard.setRadius(dp(18)); userCard.setCardElevation(dp(1));
        ShabramantModelsAndUtils.applyCardTheme(activity, userCard);
        LinearLayout uInner = new LinearLayout(activity); uInner.setOrientation(LinearLayout.VERTICAL); uInner.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout uTop = new LinearLayout(activity); uTop.setOrientation(LinearLayout.HORIZONTAL); uTop.setGravity(Gravity.CENTER_VERTICAL);
        MaterialCardView avWrap = new MaterialCardView(activity);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(54), dp(54)); avLp.setMarginEnd(dp(12));
        avWrap.setLayoutParams(avLp); avWrap.setRadius(dp(27)); avWrap.setCardElevation(0f);
        avWrap.setCardBackgroundColor(Color.parseColor("#0F6E56"));
        if (!uPhoto.isEmpty()) {
            ImageView iv = new ImageView(activity); iv.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP); avWrap.addView(iv);
            Glide.with(activity).load(uPhoto).circleCrop().into(iv);
        } else {
            TextView tvI = new TextView(activity); tvI.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            tvI.setGravity(Gravity.CENTER); tvI.setText(uName.substring(0, 1).toUpperCase(Locale.ROOT));
            tvI.setTextColor(Color.WHITE); tvI.setTextSize(20f); tvI.setTypeface(null, Typeface.BOLD); avWrap.addView(tvI);
        }
        uTop.addView(avWrap);

        LinearLayout uCol = new LinearLayout(activity); uCol.setOrientation(LinearLayout.VERTICAL);
        uCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvUN = new TextView(activity); tvUN.setText(uName); tvUN.setTextSize(16.5f); tvUN.setTypeface(null, Typeface.BOLD);
        tvUN.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity)); uCol.addView(tvUN);
        if (!uEmail.isEmpty()) {
            TextView tvUE = new TextView(activity); tvUE.setText(uEmail); tvUE.setTextSize(12f);
            tvUE.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity)); uCol.addView(tvUE);
        }
        LinearLayout uBadges = new LinearLayout(activity); uBadges.setOrientation(LinearLayout.HORIZONTAL); uBadges.setPadding(0, dp(5), 0, 0);
        if (callbacks.isAdmin()) uBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, callbacks.isSuperAdmin() ? "المدير العام ★" : "مشرف ✓", "#0F766E", "#FFFFFF"));
        else if (hasVerified) uBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "تاجر موثق ✓", "#DCFCE7", "#166534"));
        else uBadges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "بروفايل مستخدم", "#E1F5EE", "#0F6E56"));
        uCol.addView(uBadges);
        uTop.addView(uCol); uInner.addView(uTop);

        // شريط إحصائيات البروفايل (أنشطتي / منتجاتي / التوثيق)
        LinearLayout statsRow = new LinearLayout(activity); statsRow.setOrientation(LinearLayout.HORIZONTAL); statsRow.setPadding(0, dp(12), 0, dp(10));
        String[][] kpis = {{String.valueOf(myBusinesses.size()), "أنشطتي"}, {String.valueOf(totalProducts), "منتجاتي وأسعاري"}, {hasVerified ? "موثق ✓" : (myBusinesses.isEmpty() ? "جاهز" : "نشط"), "حالة الملف"}};
        for (int i = 0; i < kpis.length; i++) {
            LinearLayout cell = new LinearLayout(activity); cell.setOrientation(LinearLayout.VERTICAL); cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(6), dp(8), dp(6), dp(8));
            cell.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, night ? "#1C222B" : "#F1F5F9"));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) clp.setMarginEnd(dp(6)); cell.setLayoutParams(clp);
            TextView tvV = new TextView(activity); tvV.setText(kpis[i][0]); tvV.setTextSize(15f); tvV.setTypeface(null, Typeface.BOLD);
            tvV.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity)); cell.addView(tvV);
            TextView tvL = new TextView(activity); tvL.setText(kpis[i][1]); tvL.setTextSize(11f);
            tvL.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity)); cell.addView(tvL);
            statsRow.addView(cell);
        }
        uInner.addView(statsRow);

        HorizontalScrollView qScroll = new HorizontalScrollView(activity); qScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout qRow = new LinearLayout(activity); qRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton bNewBiz = ShabramantModelsAndUtils.createActionButton(activity, "+ إضافة نشاط / متجر", "#0F6E56", "#FFFFFF");
        bNewBiz.setOnClickListener(v -> { sheet.dismiss(); showBusinessFormDialog(null); }); qRow.addView(bNewBiz);
        MaterialButton bMyChats = ShabramantModelsAndUtils.createActionButton(activity, "رسائل العملاء 💬", "#DBEAFE", "#1E40AF");
        bMyChats.setOnClickListener(v -> { sheet.dismiss(); callbacks.onOpenMyChats(""); }); qRow.addView(bMyChats);
        MaterialButton bNewAd = ShabramantModelsAndUtils.createActionButton(activity, "أعلن عن نشاطك ★", "#FEF3C7", "#92400E");
        bNewAd.setOnClickListener(v -> {
            sheet.dismiss();
            ServiceItem first = myBusinesses.isEmpty() ? null : myBusinesses.get(0);
            dynamicHelper.openAdFormForBusiness(first != null ? first.name : uName, first != null ? first.phone : "", first != null ? first.whatsapp : "", first != null ? first.address : "", first != null ? first.coverUrl : "", false);
        }); qRow.addView(bNewAd);
        if (callbacks.isAdmin()) {
            MaterialButton bAdm = ShabramantModelsAndUtils.createActionButton(activity, "لوحة الإدارة والتحكم ★", "#0F766E", "#FFFFFF");
            bAdm.setOnClickListener(v -> { sheet.dismiss(); showAdminPanelDialog("pending"); }); qRow.addView(bAdm);
        }
        qScroll.addView(qRow); uInner.addView(qScroll);
        userCard.addView(uInner); box.addView(userCard);

        final boolean isBizAdmin = callbacks.hasAdminPermission("businesses");
        if (myBusinesses.isEmpty()) {
            MaterialCardView emptyCard = new MaterialCardView(activity);
            emptyCard.setRadius(dp(16)); emptyCard.setCardElevation(dp(1)); ShabramantModelsAndUtils.applyCardTheme(activity, emptyCard);
            LinearLayout eIn = new LinearLayout(activity); eIn.setOrientation(LinearLayout.VERTICAL); eIn.setPadding(dp(16), dp(16), dp(16), dp(16));
            TextView tvEt = new TextView(activity); tvEt.setText("اعرض منتجاتك وأسعارك في شبرامنت"); tvEt.setTextSize(15f); tvEt.setTypeface(null, Typeface.BOLD);
            tvEt.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity)); eIn.addView(tvEt);
            TextView tvEb = new TextView(activity); tvEb.setPadding(0, dp(6), 0, dp(12));
            tvEb.setText("أنشئ صفحتك التجارية أو الحرفية الآن لتظهر منتجاتك وأسعارك لكل سكان شبرامنت وفي نتائج البحث الصوتي لـ Gemini.");
            tvEb.setTextSize(13f); tvEb.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity)); eIn.addView(tvEb);
            MaterialButton bStart = ShabramantModelsAndUtils.createActionButton(activity, "إنشاء متجري وإضافة منتجاتي +", "#D97706", "#FFFFFF");
            bStart.setOnClickListener(v -> { sheet.dismiss(); showBusinessFormDialog(null); }); eIn.addView(bStart);
            emptyCard.addView(eIn); box.addView(emptyCard);
        } else {
            TextView tvSec = new TextView(activity); tvSec.setText("أنشطتي ومتاجري (" + myBusinesses.size() + ")");
            tvSec.setTextSize(14f); tvSec.setTypeface(null, Typeface.BOLD); tvSec.setPadding(dp(4), dp(2), dp(4), dp(8));
            tvSec.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity)); box.addView(tvSec);

            for (ServiceItem biz : myBusinesses) {
                MaterialCardView card = new MaterialCardView(activity);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(12); card.setLayoutParams(lp); card.setRadius(dp(16)); card.setCardElevation(dp(1));
                ShabramantModelsAndUtils.applyCardTheme(activity, card);
                LinearLayout inner = new LinearLayout(activity); inner.setOrientation(LinearLayout.VERTICAL); inner.setPadding(dp(14), dp(12), dp(14), dp(12));

                TextView tvName = new TextView(activity); tvName.setText(biz.name + " • " + callbacks.getCategoryLabel(biz.category));
                tvName.setTextSize(15f); tvName.setTypeface(null, Typeface.BOLD); tvName.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                inner.addView(tvName);

                LinearLayout badges = new LinearLayout(activity); badges.setOrientation(LinearLayout.HORIZONTAL); badges.setPadding(0, dp(6), 0, dp(4));
                if (biz.verified) badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موثق ✓", "#DCFCE7", "#166534"));
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, ShabramantModelsAndUtils.statusLabelAr(biz.status), "approved".equals(biz.status) ? "#E1F5EE" : ("pending".equals(biz.status) ? "#FEF3C7" : "#FEE2E2"), "approved".equals(biz.status) ? "#0F6E56" : ("pending".equals(biz.status) ? "#92400E" : "#991B1B")));
                if (biz.isOpen != null) badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, biz.isOpen ? "مفتوح" : "مغلق", biz.isOpen ? "#E1F5EE" : "#FEE2E2", biz.isOpen ? "#0F6E56" : "#991B1B"));
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, biz.products.size() + " منتج", "#D3E3FD", "#041E49"));
                inner.addView(badges);

                if (!biz.products.isEmpty()) {
                    StringBuilder pr = new StringBuilder();
                    for (int i = 0; i < Math.min(3, biz.products.size()); i++) {
                        if (i > 0) pr.append("\n");
                        pr.append("• ").append(biz.products.get(i).toDisplayLine());
                    }
                    if (biz.products.size() > 3) pr.append("\n... (+").append(biz.products.size() - 3).append(" منتجات أخرى)");
                    TextView tvPr = new TextView(activity); tvPr.setText(pr.toString()); tvPr.setTextSize(12.5f);
                    tvPr.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity)); tvPr.setPadding(0, dp(4), 0, dp(4));
                    inner.addView(tvPr);
                }

                boolean canToggle = isBizAdmin || ("approved".equals(biz.status) && biz.verified);
                boolean canEdit = isBizAdmin || ("approved".equals(biz.status) && biz.verified) || "rejected".equals(biz.status);
                String lockMsg = isBizAdmin ? "" : getOwnerEditLockMessage(biz);
                if (!lockMsg.isEmpty()) {
                    TextView tvLock = new TextView(activity); tvLock.setText(lockMsg); tvLock.setTextSize(12f);
                    tvLock.setTextColor("rejected".equals(biz.status) || "suspended".equals(biz.status) ? ShabramantModelsAndUtils.dangerTextColor(activity) : ShabramantModelsAndUtils.warningTextColor(activity));
                    tvLock.setPadding(0, dp(2), 0, dp(4)); inner.addView(tvLock);
                }

                HorizontalScrollView hs = new HorizontalScrollView(activity); hs.setHorizontalScrollBarEnabled(false);
                LinearLayout actions = new LinearLayout(activity); actions.setOrientation(LinearLayout.HORIZONTAL); actions.setPadding(0, dp(8), 0, 0);

                MaterialButton btnProds = ShabramantModelsAndUtils.createActionButton(activity, "المنتجات والأسعار (" + biz.products.size() + ")", "#0F6E56", "#FFFFFF");
                btnProds.setOnClickListener(v -> { sheet.dismiss(); showProductsManagerDialog(biz); }); actions.addView(btnProds);

                MaterialButton btnInsights = ShabramantModelsAndUtils.createActionButton(activity, "الإحصائيات 📊", "#EDE9FE", "#5B21B6");
                btnInsights.setOnClickListener(v -> callbacks.onOpenBusinessInsights(biz)); actions.addView(btnInsights);

                MaterialButton btnBizChat = ShabramantModelsAndUtils.createActionButton(activity, "رسائل النشاط 💬", "#DBEAFE", "#1E40AF");
                btnBizChat.setOnClickListener(v -> { sheet.dismiss(); callbacks.onOpenMyChats(biz.id); }); actions.addView(btnBizChat);

                MaterialButton btnCoupon = ShabramantModelsAndUtils.createActionButton(activity, "كوبون QR 🎟️", "#FEF3C7", "#92400E");
                btnCoupon.setOnClickListener(v -> callbacks.onCreateBusinessCoupon(biz)); actions.addView(btnCoupon);

                if (canEdit) {
                    MaterialButton btnEdit = ShabramantModelsAndUtils.createActionButton(activity, "rejected".equals(biz.status) ? "تعديل وإعادة إرسال" : "تعديل البيانات", "#D3E3FD", "#041E49");
                    btnEdit.setOnClickListener(v -> { sheet.dismiss(); showBusinessFormDialog(biz); }); actions.addView(btnEdit);
                }
                if (canToggle) {
                    boolean nextOpen = !Boolean.TRUE.equals(biz.isOpen);
                    MaterialButton btnTog = ShabramantModelsAndUtils.createActionButton(activity, nextOpen ? "جعله مفتوح" : "جعله مغلق", nextOpen ? "#DCFCE7" : "#FEE2E2", nextOpen ? "#166534" : "#991B1B");
                    btnTog.setOnClickListener(v -> toggleBusinessOpen(biz, nextOpen, sheet)); actions.addView(btnTog);
                }
                MaterialButton btnPrev = ShabramantModelsAndUtils.createActionButton(activity, "معاينة", "#E1F5EE", "#0F6E56");
                btnPrev.setOnClickListener(v -> callbacks.onShowBusinessProfile(biz)); actions.addView(btnPrev);

                MaterialButton btnPromote = ShabramantModelsAndUtils.createActionButton(activity, "إعلان ممول ★", "#FEF3C7", "#92400E");
                btnPromote.setOnClickListener(v -> { sheet.dismiss(); dynamicHelper.openAdFormForBusiness(biz.name, biz.phone, biz.whatsapp, biz.address, biz.coverUrl, false); });
                actions.addView(btnPromote);

                hs.addView(actions); inner.addView(hs); card.addView(inner); box.addView(card);
            }
        }

        MaterialButton btnClose = new MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnClose.setText("إغلاق البروفايل");
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        cLp.topMargin = dp(8); btnClose.setLayoutParams(cLp);
        btnClose.setOnClickListener(v -> sheet.dismiss());
        box.addView(btnClose);

        sheet.setContentView(root);
        sheet.setCanceledOnTouchOutside(true);
        sheet.setOnShowListener(d -> {
            View bs = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) {
                bs.setBackgroundColor(Color.TRANSPARENT);
                bs.getLayoutParams().height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.88f);
                bs.requestLayout();
                BottomSheetBehavior<View> beh = BottomSheetBehavior.from(bs);
                beh.setState(BottomSheetBehavior.STATE_EXPANDED);
                beh.setSkipCollapsed(true);
                beh.setDraggable(false);
            }
        });
        sheet.show();
    }

    public void showProductsManagerDialog(ServiceItem biz) {
        if (biz == null || activity.isFinishing() || activity.isDestroyed()) return;
        boolean isBizAdmin = callbacks.hasAdminPermission("businesses");
        boolean canEdit = isBizAdmin || ("approved".equals(biz.status) && biz.verified) || "rejected".equals(biz.status);
        final Map<String, String> localImgMap = ShabramantModelsAndUtils.readLocalProductImages(activity, biz.id);
        final List<ProductEntry> items = new ArrayList<>();
        for (ProductEntry rawP : biz.products) {
            String resolved = ShabramantModelsAndUtils.resolveProductImageUrl(rawP, localImgMap);
            items.add(new ProductEntry(rawP.name, rawP.price, rawP.unit, resolved));
        }
        final Set<String> clearedPhotoKeys = new HashSet<>();

        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16), dp(10), dp(16), dp(10));
        scroll.addView(box);

        TextView tvSub = new TextView(activity);
        tvSub.setText("أضف منتجاتك وأسعارك وصورها بشكل منظم لتظهر في بروفايلك العام ونتائج البحث الصوتي لـ Gemini.");
        tvSub.setTextSize(12.5f); tvSub.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvSub.setPadding(0, 0, 0, dp(10)); box.addView(tvSub);

        if (!canEdit) {
            TextView tvL = new TextView(activity); tvL.setText(getOwnerEditLockMessage(biz));
            tvL.setTextSize(12.5f); tvL.setTextColor(ShabramantModelsAndUtils.warningTextColor(activity));
            tvL.setPadding(0, 0, 0, dp(10)); box.addView(tvL);
        }

        LinearLayout listBox = new LinearLayout(activity); listBox.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] renderList = new Runnable[1];
        renderList[0] = () -> {
            listBox.removeAllViews();
            if (items.isEmpty()) {
                TextView em = new TextView(activity); em.setText("لا توجد منتجات مسجلة حالياً — اضغط «+ إضافة منتج / سعر جديد».");
                em.setTextSize(13f); em.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                em.setGravity(Gravity.CENTER); em.setPadding(0, dp(18), 0, dp(18)); listBox.addView(em);
                return;
            }
            for (int i = 0; i < items.size(); i++) {
                final int idx = i; ProductEntry p = items.get(i);
                MaterialCardView c = new MaterialCardView(activity);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(8); c.setLayoutParams(lp); c.setRadius(dp(12)); c.setCardElevation(dp(1));
                ShabramantModelsAndUtils.applyCardTheme(activity, c);
                LinearLayout row = new LinearLayout(activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));

                if (!p.imageUrl.isEmpty()) {
                    MaterialCardView thumbCard = new MaterialCardView(activity);
                    LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(48), dp(48));
                    tLp.setMarginEnd(dp(10));
                    thumbCard.setLayoutParams(tLp);
                    thumbCard.setRadius(dp(10));
                    thumbCard.setCardElevation(0f);
                    thumbCard.setStrokeWidth(dp(1));
                    thumbCard.setStrokeColor(ShabramantModelsAndUtils.isNightMode(activity)
                            ? Color.parseColor("#334155") : Color.parseColor("#CBD5E1"));
                    ImageView ivThumb = new ImageView(activity);
                    ivThumb.setLayoutParams(new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                    ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    Glide.with(activity).load(p.imageUrl).centerCrop().into(ivThumb);
                    thumbCard.addView(ivThumb);
                    row.addView(thumbCard);
                }

                LinearLayout col = new LinearLayout(activity); col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView tn = new TextView(activity); tn.setText(p.name); tn.setTextSize(14f); tn.setTypeface(null, Typeface.BOLD);
                tn.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity)); col.addView(tn);
                String pt = p.formattedPriceTag();
                if (!pt.isEmpty()) {
                    TextView tp = new TextView(activity); tp.setText(pt); tp.setTextSize(12.5f); tp.setTypeface(null, Typeface.BOLD);
                    tp.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity)); col.addView(tp);
                }
                row.addView(col);
                if (canEdit) {
                    MaterialButton be = ShabramantModelsAndUtils.createActionButton(activity, "تعديل", "#D3E3FD", "#041E49");
                    be.setOnClickListener(v -> showSingleProductDialog(p, updated -> {
                        String key = ShabramantModelsAndUtils.normalizeProductKey(updated.name);
                        if (updated.imageUrl.isEmpty()) clearedPhotoKeys.add(key);
                        else clearedPhotoKeys.remove(key);
                        items.set(idx, updated);
                        renderList[0].run();
                    }));
                    row.addView(be);
                    MaterialButton bd = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
                    bd.setOnClickListener(v -> { items.remove(idx); renderList[0].run(); }); row.addView(bd);
                }
                c.addView(row); listBox.addView(c);
            }
        };

        if (canEdit) {
            MaterialButton bAdd = ShabramantModelsAndUtils.createActionButton(activity, "+ إضافة منتج / سعر / صورة جديدة", "#0F6E56", "#FFFFFF");
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
            alp.bottomMargin = dp(10); bAdd.setLayoutParams(alp);
            bAdd.setOnClickListener(v -> showSingleProductDialog(null, added -> {
                String key = ShabramantModelsAndUtils.normalizeProductKey(added.name);
                if (added.imageUrl.isEmpty()) clearedPhotoKeys.add(key);
                else clearedPhotoKeys.remove(key);
                items.add(added);
                renderList[0].run();
            }));
            box.addView(bAdd);
        }
        box.addView(listBox);
        renderList[0].run();

        AlertDialog.Builder bld = new AlertDialog.Builder(activity)
                .setTitle("منتجات وأسعار: " + biz.name)
                .setView(scroll).setNegativeButton("إغلاق", null);
        if (canEdit) bld.setPositiveButton("حفظ ونشر المنتجات ✓", null);
        AlertDialog dlg = bld.create(); dlg.show();
        if (canEdit && dlg.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> saveBusinessProducts(biz, items, dlg, isBizAdmin));
        }
        if (!biz.id.isEmpty()) {
            ShabramantModelsAndUtils.fetchProductImagesFromCloud(activity, biz.id, cloudMap -> {
                if (activity.isFinishing() || activity.isDestroyed() || !dlg.isShowing()) return;
                boolean changed = false;
                for (int i = 0; i < items.size(); i++) {
                    ProductEntry cur = items.get(i);
                    String k = ShabramantModelsAndUtils.normalizeProductKey(cur.name);
                    if (cur.imageUrl.isEmpty() && !clearedPhotoKeys.contains(k)) {
                        String cloudUrl = cloudMap.get(k);
                        if (cloudUrl != null && !cloudUrl.trim().isEmpty()) {
                            items.set(i, new ProductEntry(cur.name, cur.price, cur.unit, cloudUrl.trim()));
                            changed = true;
                        }
                    }
                }
                if (changed) renderList[0].run();
            });
        }
    }

    private interface ProductPickedCb { void onPicked(ProductEntry entry); }

    private void showSingleProductDialog(ProductEntry existing, ProductPickedCb cb) {
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(12), dp(20), dp(6));
        sv.addView(f);

        // بطاقة صورة المنتج (معرض الهاتف + رابط مباشر اختياري)
        MaterialCardView photoCard = new MaterialCardView(activity);
        LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pcLp.bottomMargin = dp(12);
        photoCard.setLayoutParams(pcLp);
        photoCard.setRadius(dp(14));
        photoCard.setCardElevation(0f);
        ShabramantModelsAndUtils.applyCardTheme(activity, photoCard);

        LinearLayout photoInner = new LinearLayout(activity);
        photoInner.setOrientation(LinearLayout.VERTICAL);
        photoInner.setPadding(dp(12), dp(10), dp(12), dp(10));
        photoCard.addView(photoInner);

        TextView tvPhotoLabel = new TextView(activity);
        tvPhotoLabel.setText("صورة المنتج (اختياري)");
        tvPhotoLabel.setTextSize(13f);
        tvPhotoLabel.setTypeface(null, Typeface.BOLD);
        tvPhotoLabel.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvPhotoLabel.setPadding(0, 0, 0, dp(8));
        photoInner.addView(tvPhotoLabel);

        LinearLayout photoRow = new LinearLayout(activity);
        photoRow.setOrientation(LinearLayout.HORIZONTAL);
        photoRow.setGravity(Gravity.CENTER_VERTICAL);
        photoInner.addView(photoRow);

        MaterialCardView previewCard = new MaterialCardView(activity);
        LinearLayout.LayoutParams pvLp = new LinearLayout.LayoutParams(dp(74), dp(74));
        pvLp.setMarginEnd(dp(12));
        previewCard.setLayoutParams(pvLp);
        previewCard.setRadius(dp(12));
        previewCard.setCardElevation(0f);
        previewCard.setCardBackgroundColor(night ? Color.parseColor("#252E3C") : Color.parseColor("#F1F5F9"));
        previewCard.setStrokeWidth(dp(1));
        previewCard.setStrokeColor(night ? Color.parseColor("#3B4657") : Color.parseColor("#CBD5E1"));

        ImageView ivPreview = new ImageView(activity);
        ivPreview.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        ivPreview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        ivPreview.setImageResource(R.drawable.ic_add_photo);
        ivPreview.setColorFilter(ShabramantModelsAndUtils.secondaryTextColor(activity));
        previewCard.addView(ivPreview);
        photoRow.addView(previewCard);

        LinearLayout btnCol = new LinearLayout(activity);
        btnCol.setOrientation(LinearLayout.VERTICAL);
        btnCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        MaterialButton btnPick = ShabramantModelsAndUtils.createActionButton(
                activity, "اختر صورة من المعرض", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        pickLp.bottomMargin = dp(6);
        btnPick.setLayoutParams(pickLp);
        btnPick.setIconResource(R.drawable.ic_add_photo);
        btnPick.setIconTint(ColorStateList.valueOf(Color.WHITE));
        btnPick.setIconSize(dp(16));
        btnPick.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        btnCol.addView(btnPick);

        MaterialButton btnClear = ShabramantModelsAndUtils.createActionButton(
                activity, "إزالة الصورة", "#FEE2E2", "#991B1B");
        LinearLayout.LayoutParams clrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        btnClear.setLayoutParams(clrLp);
        btnCol.addView(btnClear);

        photoRow.addView(btnCol);

        TextView tvPhotoStatus = new TextView(activity);
        tvPhotoStatus.setText("تُضغط الصورة وتُرفع تلقائياً لتظهر في قائمة منتجات نشاطك.");
        tvPhotoStatus.setTextSize(11.5f);
        tvPhotoStatus.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvPhotoStatus.setPadding(0, dp(8), 0, dp(6));
        photoInner.addView(tvPhotoStatus);

        EditText etImgUrl = ShabramantModelsAndUtils.createInput(activity, "أو الصق رابط صورة مباشر https://... (اختياري)");
        etImgUrl.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        etImgUrl.setTextSize(12.5f);
        photoInner.addView(etImgUrl);

        f.addView(photoCard);

        EditText etN = ShabramantModelsAndUtils.createInput(activity, "اسم المنتج أو الخدمة * (مثال: علف تسمين 21%)");
        EditText etP = ShabramantModelsAndUtils.createInput(activity, "السعر (مثال: 580)");
        etP.setInputType(InputType.TYPE_CLASS_TEXT);
        EditText etU = ShabramantModelsAndUtils.createInput(activity, "الوحدة (مثال: جنيه / شكارة أو جنيه)");

        Runnable refreshPreviewFromInput = () -> {
            String u = etImgUrl.getText().toString().trim();
            btnClear.setVisibility(u.isEmpty() ? View.GONE : View.VISIBLE);
            if (!u.isEmpty() && (u.startsWith("http://") || u.startsWith("https://"))) {
                ivPreview.clearColorFilter();
                ivPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Glide.with(activity).load(u).centerCrop().into(ivPreview);
            } else {
                Glide.with(activity).clear(ivPreview);
                ivPreview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                ivPreview.setImageResource(R.drawable.ic_add_photo);
                ivPreview.setColorFilter(ShabramantModelsAndUtils.secondaryTextColor(activity));
            }
        };

        if (existing != null) {
            etN.setText(existing.name);
            etP.setText(existing.price);
            etU.setText(existing.unit);
            etImgUrl.setText(existing.imageUrl);
        }
        refreshPreviewFromInput.run();

        etImgUrl.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                refreshPreviewFromInput.run();
            }
        });

        btnPick.setOnClickListener(v -> {
            pendingImageUploadType = "product";
            pendingProductUrlInput = etImgUrl;
            pendingProductPreview = ivPreview;
            pendingProductStatus = tvPhotoStatus;
            pendingPickProductBtn = btnPick;
            pendingProductSavedUrl = etImgUrl.getText().toString().trim();
            ivPreview.clearColorFilter();
            ivPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            callbacks.launchImagePicker();
        });

        btnClear.setOnClickListener(v -> {
            pendingProductSavedUrl = "";
            etImgUrl.setText("");
            tvPhotoStatus.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            tvPhotoStatus.setText("تمت إزالة الصورة — اضغط تأكيد ثم حفظ لنشر التعديل.");
            refreshPreviewFromInput.run();
        });

        f.addView(etN); f.addView(etP); f.addView(etU);
        AlertDialog d = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? "إضافة منتج جديد" : "تعديل المنتج")
                .setView(sv).setNegativeButton("إلغاء", null).setPositiveButton("تأكيد", null).create();
        activeSingleProductDialog = d;
        d.setOnDismissListener(di -> {
            if (activeSingleProductDialog == d) {
                activeSingleProductDialog = null;
                pendingProductUrlInput = null;
                pendingProductPreview = null;
                pendingProductStatus = null;
                pendingPickProductBtn = null;
            }
        });
        d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeImageUploads > 0) {
                toast("انتظر اكتمال رفع صورة المنتج أولاً...");
                return;
            }
            String n = etN.getText().toString().trim();
            if (n.isEmpty()) { etN.setError("اكتب اسم المنتج"); return; }
            String pr = etP.getText().toString().trim();
            String un = etU.getText().toString().trim();
            if (!pr.isEmpty() && un.isEmpty()) un = "جنيه";
            String imgUrl = etImgUrl.getText().toString().trim();
            if (!imgUrl.isEmpty() && !imgUrl.startsWith("http://") && !imgUrl.startsWith("https://")) {
                etImgUrl.setError("أدخل رابط صورة صحيح يبدأ بـ https:// أو اختر من المعرض");
                return;
            }
            d.dismiss();
            cb.onPicked(new ProductEntry(n, pr, un, imgUrl));
        });
    }

    private void saveBusinessProducts(ServiceItem biz, List<ProductEntry> items, AlertDialog dlg, boolean isBizAdmin) {
        JSONArray productsArr = new JSONArray();
        JSONObject payload = new JSONObject();
        try {
            for (ProductEntry p : items) {
                JSONArray one = dynamicHelper.parseProductsInputSafe(p.toDisplayLine());
                JSONObject pObj;
                if (one.length() > 0) {
                    pObj = one.getJSONObject(0);
                } else {
                    pObj = new JSONObject();
                    pObj.put("name", p.name);
                    pObj.put("price", p.price.isEmpty() ? JSONObject.NULL : p.price);
                    pObj.put("unit", p.unit);
                    pObj.put("available", true);
                }
                if (!p.imageUrl.isEmpty()) {
                    pObj.put("imageUrl", p.imageUrl);
                    pObj.put("image_url", p.imageUrl);
                }
                productsArr.put(pObj);
            }
            boolean isResub = "rejected".equals(biz.status) && !isBizAdmin;
            payload.put("action", isResub ? "resubmit_business" : "update_my_business");
            payload.put("service_id", biz.id); payload.put("name", biz.name); payload.put("category", biz.category);
            payload.put("phone", biz.phone); payload.put("whatsapp", biz.whatsapp); payload.put("address", biz.address);
            payload.put("description", biz.description); payload.put("hours", biz.workingHours);
            payload.put("products", productsArr);
            payload.put("hasDelivery", biz.delivery); payload.put("isOpen", biz.isOpen != null ? biz.isOpen : true);
            payload.put("logoUrl", biz.logoUrl); payload.put("coverUrl", biz.coverUrl);
            if (biz.position != null) { payload.put("lat", biz.position.latitude); payload.put("lng", biz.position.longitude); }
        } catch (JSONException e) { toast("تعذر تجهيز قائمة المنتجات"); return; }
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                ShabramantModelsAndUtils.syncProductImagesToCloud(activity, biz.id, items);
                dlg.dismiss();
                toast("تم حفظ وتحديث المنتجات والصور والأسعار بنجاح ✓");
                loadMyBusinesses(false); callbacks.onReloadServices(); refreshAdminDashboardIfOpen();
            }
            @Override public void onError(String message) { dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true); toast(message); }
        });
    }

    private void toggleBusinessOpen(ServiceItem biz, boolean newOpenState, android.app.Dialog parentDialog) {
        if (!callbacks.hasAdminPermission("businesses")
                && !("approved".equals(biz.status) && biz.verified)) {
            toast(getOwnerEditLockMessage(biz));
            return;
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "toggle_open");
            payload.put("service_id", biz.id);
            payload.put("isOpen", newOpenState);
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                toast(newOpenState ? "تم تحديث الحالة إلى: مفتوح الآن" : "تم تحديث الحالة إلى: مغلق");
                if (parentDialog != null) parentDialog.dismiss();
                loadMyBusinesses(true);
                callbacks.onReloadServices();
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    // ==================== نموذج إضافة / تعديل نشاط تجاري ====================

    public void showBusinessFormDialog(ServiceItem existing) {
        if (!callbacks.isSignedInWithGoogle()) {
            callbacks.requireGoogleSignIn(() -> showBusinessFormDialog(existing));
            return;
        }

        boolean isBizAdmin = callbacks.hasAdminPermission("businesses");
        if (existing != null && !isBizAdmin) {
            boolean isRejected = "rejected".equals(existing.status);
            boolean isApprovedVerified = "approved".equals(existing.status) && existing.verified;
            if (!isRejected && !isApprovedVerified) {
                toast(getOwnerEditLockMessage(existing));
                return;
            }
        }

        final boolean isResubmit = existing != null
                && "rejected".equals(existing.status)
                && !isBizAdmin;

        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(form);

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "اسم المحل / العيادة / الحرفة *");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف للتواصل *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etWhatsapp = ShabramantModelsAndUtils.createInput(activity, "رقم واتساب (اختياري — يُستخدم الهاتف لو فارغ)");
        etWhatsapp.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etAddress = ShabramantModelsAndUtils.createInput(activity, "العنوان بالتفصيل في شبرامنت *");
        EditText etDescription = ShabramantModelsAndUtils.createInput(activity, "وصف النشاط والخدمات المميزة");
        etDescription.setMinLines(2);
        EditText etHours = ShabramantModelsAndUtils.createInput(activity, "مواعيد العمل (مثال: يومياً 9 ص – 11 م أو 24 ساعة)");
        EditText etProducts = ShabramantModelsAndUtils.createInput(activity, "المنتجات والأسعار (مثال بكل سطر: علف تسمين - 1500 جنيه)");
        etProducts.setMinLines(3);
        etProducts.setGravity(Gravity.TOP | Gravity.START);
        etProducts.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText etLogoUrl = ShabramantModelsAndUtils.createInput(activity, "رابط صورة الشعار (اختياري https://...)");
        EditText etCoverUrl = ShabramantModelsAndUtils.createInput(activity, "رابط صورة الغلاف (اختياري https://...)");

        CheckBox cbDelivery = new CheckBox(activity);
        cbDelivery.setText("يوجد خدمة توصيل (دليفري)");
        CheckBox cbOpen = new CheckBox(activity);
        cbOpen.setText("مفتوح الآن");
        cbOpen.setChecked(existing == null || !Boolean.FALSE.equals(existing.isOpen));

        String preserveCategory = existing != null ? existing.category : null;
        String[] bizKeys = dynamicHelper.getBusinessCategoryKeys(preserveCategory);
        String[] bizLabels = dynamicHelper.getBusinessCategoryLabels(preserveCategory);

        Spinner spCategory = new Spinner(activity);
        spCategory.setAdapter(new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_dropdown_item, bizLabels));

        final boolean[] hasCoords = {false};
        final double[] chosenLat = {ShabramantModelsAndUtils.SHABRAMANT_CENTER.latitude};
        final double[] chosenLng = {ShabramantModelsAndUtils.SHABRAMANT_CENTER.longitude};

        Location lastLoc = callbacks.getLastKnownLocation();
        if (existing != null && existing.position != null) {
            hasCoords[0] = true;
            chosenLat[0] = existing.position.latitude;
            chosenLng[0] = existing.position.longitude;
        } else if (existing == null && lastLoc != null) {
            hasCoords[0] = true;
            chosenLat[0] = lastLoc.getLatitude();
            chosenLng[0] = lastLoc.getLongitude();
        }

        TextView tvGps = new TextView(activity);
        tvGps.setTextSize(12f);
        tvGps.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvGps.setPadding(0, dp(4), 0, dp(4));
        tvGps.setText(hasCoords[0]
                ? String.format(Locale.US, "الإحداثيات الملتقطة: %.5f, %.5f", chosenLat[0], chosenLng[0])
                : "لم يتم تحديد موقع GPS بعد (اختياري، يظهر المحل على الخريطة)");

        MaterialButton btnGrabGps = ShabramantModelsAndUtils.createActionButton(activity, "تحديث موقعي الحالي (GPS)", "#D3E3FD", "#041E49");
        btnGrabGps.setOnClickListener(v -> {
            if (!callbacks.hasLocationPermission()) {
                callbacks.requestLocationPermission(() -> {
                    Location loc = callbacks.getLastKnownLocation();
                    if (loc != null) {
                        hasCoords[0] = true;
                        chosenLat[0] = loc.getLatitude();
                        chosenLng[0] = loc.getLongitude();
                        tvGps.setText(String.format(Locale.US,
                                "الإحداثيات الملتقطة: %.5f, %.5f", chosenLat[0], chosenLng[0]));
                    } else {
                        toast("شغّل GPS وحاول مجدداً");
                    }
                });
                return;
            }
            Location loc = callbacks.getLastKnownLocation();
            if (loc != null) {
                hasCoords[0] = true;
                chosenLat[0] = loc.getLatitude();
                chosenLng[0] = loc.getLongitude();
                tvGps.setText(String.format(Locale.US,
                        "الإحداثيات الملتقطة: %.5f, %.5f", chosenLat[0], chosenLng[0]));
                toast("تم التقاط موقعك الحالي");
            } else {
                toast("تعذر قراءة الموقع — تأكد من تشغيل GPS");
            }
        });

        if (existing != null) {
            etName.setText(existing.name);
            etPhone.setText(existing.phone);
            etWhatsapp.setText(existing.whatsapp);
            etAddress.setText(existing.address);
            etDescription.setText(existing.description);
            etHours.setText(existing.workingHours);
            etLogoUrl.setText(existing.logoUrl);
            etCoverUrl.setText(existing.coverUrl);
            cbDelivery.setChecked(existing.delivery);
            StringBuilder pLines = new StringBuilder();
            for (ProductEntry p : existing.products) {
                if (pLines.length() > 0) pLines.append("\n");
                pLines.append(p.toDisplayLine());
            }
            etProducts.setText(pLines.toString());
            spCategory.setSelection(dynamicHelper.findCategoryIndex(bizKeys, existing.category));
        }

        form.addView(etName);
        form.addView(spCategory);
        form.addView(etPhone);
        form.addView(etWhatsapp);
        form.addView(etAddress);
        form.addView(etDescription);
        form.addView(etHours);
        form.addView(etProducts);

        etLogoUrl.setVisibility(View.GONE);
        etCoverUrl.setVisibility(View.GONE);
        pendingLogoSavedUrl = existing != null ? existing.logoUrl : "";
        pendingCoverSavedUrl = existing != null ? existing.coverUrl : "";

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);

        TextView tvLogoLabel = new TextView(activity);
        tvLogoLabel.setText("شعار النشاط");
        tvLogoLabel.setTextSize(12.5f);
        tvLogoLabel.setTypeface(null, Typeface.BOLD);
        tvLogoLabel.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvLogoLabel.setPadding(0, dp(6), 0, dp(4));

        LinearLayout logoRow = new LinearLayout(activity);
        logoRow.setOrientation(LinearLayout.HORIZONTAL);
        logoRow.setGravity(Gravity.CENTER_VERTICAL);
        logoRow.setPadding(0, 0, 0, dp(4));

        ImageView ivLogoPreview = new ImageView(activity);
        LinearLayout.LayoutParams lpLogoImg = new LinearLayout.LayoutParams(dp(56), dp(56));
        lpLogoImg.setMarginEnd(dp(10));
        ivLogoPreview.setLayoutParams(lpLogoImg);
        ivLogoPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ivLogoPreview.setBackgroundColor(night ? Color.parseColor("#2A313D") : Color.parseColor("#E5E7EB"));
        if (!pendingLogoSavedUrl.isEmpty()) {
            Glide.with(activity).load(pendingLogoSavedUrl).centerCrop().into(ivLogoPreview);
        }

        TextView tvLogoStatus = new TextView(activity);
        tvLogoStatus.setTextSize(11.5f);
        tvLogoStatus.setTextColor(pendingLogoSavedUrl.isEmpty()
                ? ShabramantModelsAndUtils.secondaryTextColor(activity)
                : ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvLogoStatus.setText(pendingLogoSavedUrl.isEmpty() ? "لم يتم رفع شعار بعد" : "الشعار الحالي محفوظ ✓");
        tvLogoStatus.setPadding(0, 0, 0, dp(6));

        MaterialButton btnPickLogo = ShabramantModelsAndUtils.createActionButton(activity, "اختر شعار من المعرض", "#0F6E56", "#FFFFFF");
        btnPickLogo.setOnClickListener(v -> {
            pendingImageUploadType = "logo";
            pendingLogoUrlInput = etLogoUrl;
            pendingLogoPreview = ivLogoPreview;
            pendingLogoStatus = tvLogoStatus;
            pendingPickLogoBtn = btnPickLogo;
            callbacks.launchImagePicker();
        });
        logoRow.addView(ivLogoPreview);
        logoRow.addView(btnPickLogo);

        TextView tvCoverLabel = new TextView(activity);
        tvCoverLabel.setText("صورة الغلاف");
        tvCoverLabel.setTextSize(12.5f);
        tvCoverLabel.setTypeface(null, Typeface.BOLD);
        tvCoverLabel.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvCoverLabel.setPadding(0, dp(6), 0, dp(4));

        LinearLayout coverRow = new LinearLayout(activity);
        coverRow.setOrientation(LinearLayout.HORIZONTAL);
        coverRow.setGravity(Gravity.CENTER_VERTICAL);
        coverRow.setPadding(0, 0, 0, dp(4));

        ImageView ivCoverPreview = new ImageView(activity);
        LinearLayout.LayoutParams lpCoverImg = new LinearLayout.LayoutParams(dp(84), dp(52));
        lpCoverImg.setMarginEnd(dp(10));
        ivCoverPreview.setLayoutParams(lpCoverImg);
        ivCoverPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ivCoverPreview.setBackgroundColor(night ? Color.parseColor("#2A313D") : Color.parseColor("#E5E7EB"));
        if (!pendingCoverSavedUrl.isEmpty()) {
            Glide.with(activity).load(pendingCoverSavedUrl).centerCrop().into(ivCoverPreview);
        }

        TextView tvCoverStatus = new TextView(activity);
        tvCoverStatus.setTextSize(11.5f);
        tvCoverStatus.setTextColor(pendingCoverSavedUrl.isEmpty()
                ? ShabramantModelsAndUtils.secondaryTextColor(activity)
                : ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvCoverStatus.setText(pendingCoverSavedUrl.isEmpty() ? "لم يتم رفع غلاف بعد" : "صورة الغلاف الحالية محفوظة ✓");
        tvCoverStatus.setPadding(0, 0, 0, dp(6));

        MaterialButton btnPickCover = ShabramantModelsAndUtils.createActionButton(activity, "اختر غلاف من المعرض", "#0F6E56", "#FFFFFF");
        btnPickCover.setOnClickListener(v -> {
            pendingImageUploadType = "cover";
            pendingCoverUrlInput = etCoverUrl;
            pendingCoverPreview = ivCoverPreview;
            pendingCoverStatus = tvCoverStatus;
            pendingPickCoverBtn = btnPickCover;
            callbacks.launchImagePicker();
        });
        coverRow.addView(ivCoverPreview);
        coverRow.addView(btnPickCover);

        TextView tvToggleUrls = new TextView(activity);
        tvToggleUrls.setText("لديك رابط صورة مباشر؟ اضغط هنا (اختياري)");
        tvToggleUrls.setTextSize(11.5f);
        tvToggleUrls.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvToggleUrls.setPadding(0, dp(4), 0, dp(8));
        tvToggleUrls.setOnClickListener(v -> {
            boolean show = etLogoUrl.getVisibility() != View.VISIBLE;
            etLogoUrl.setVisibility(show ? View.VISIBLE : View.GONE);
            etCoverUrl.setVisibility(show ? View.VISIBLE : View.GONE);
            tvToggleUrls.setText(show ? "إخفاء حقول الروابط" : "لديك رابط صورة مباشر؟ اضغط هنا (اختياري)");
        });

        form.addView(tvLogoLabel);
        form.addView(logoRow);
        form.addView(tvLogoStatus);
        form.addView(tvCoverLabel);
        form.addView(coverRow);
        form.addView(tvCoverStatus);
        form.addView(tvToggleUrls);
        form.addView(etLogoUrl);
        form.addView(etCoverUrl);
        form.addView(cbDelivery);
        form.addView(cbOpen);
        form.addView(tvGps);
        form.addView(btnGrabGps);

        String positiveText = existing == null
                ? "إرسال للمراجعة"
                : (isResubmit ? "إعادة إرسال للمراجعة" : "حفظ التعديلات");

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? "تسجيل نشاط تجاري جديد" : "تعديل بيانات نشاطي")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton(positiveText, null)
                .create();

        activeImageUploads = 0;
        activeBusinessFormDialog = dialog;
        dialog.setOnDismissListener(d -> {
            activeBusinessFormDialog = null;
            activeImageUploads = 0;
        });

        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeImageUploads > 0) {
                toast("انتظر اكتمال رفع الصورة أولاً");
                return;
            }
            String name = etName.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            String address = etAddress.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("اكتب اسم النشاط");
                etName.requestFocus();
                return;
            }
            if (phone.isEmpty()) {
                etPhone.setError("اكتب رقم الهاتف");
                etPhone.requestFocus();
                return;
            }
            if (address.isEmpty()) {
                etAddress.setError("اكتب العنوان في شبرامنت");
                etAddress.requestFocus();
                return;
            }

            String logoUrl = etLogoUrl.getText().toString().trim();
            String coverUrl = etCoverUrl.getText().toString().trim();
            if (logoUrl.toLowerCase(Locale.ROOT).startsWith("http://")
                    || coverUrl.toLowerCase(Locale.ROOT).startsWith("http://")) {
                toast("تنبيه: السيرفر يقبل روابط صور https:// فقط وسيحذف رابط http://");
            }

            JSONArray productsArr = dynamicHelper.parseProductsInputSafe(etProducts.getText().toString());
            int catIndex = Math.max(0, Math.min(spCategory.getSelectedItemPosition(), bizKeys.length - 1));
            JSONObject payload = new JSONObject();
            try {
                String actionName = existing == null
                        ? "submit_business"
                        : (isResubmit ? "resubmit_business" : "update_my_business");
                payload.put("action", actionName);
                if (existing != null) {
                    payload.put("service_id", existing.id);
                }
                payload.put("name", name);
                payload.put("category", bizKeys[catIndex]);
                payload.put("phone", phone);
                payload.put("whatsapp", etWhatsapp.getText().toString().trim());
                payload.put("address", address);
                payload.put("description", etDescription.getText().toString().trim());
                payload.put("hours", etHours.getText().toString().trim());
                payload.put("products", productsArr);
                payload.put("hasDelivery", cbDelivery.isChecked());
                payload.put("isOpen", cbOpen.isChecked());
                payload.put("logoUrl", logoUrl);
                payload.put("coverUrl", coverUrl);
                if (hasCoords[0]) {
                    payload.put("lat", chosenLat[0]);
                    payload.put("lng", chosenLng[0]);
                }
            } catch (JSONException e) {
                toast("تعذر تجهيز البيانات");
                return;
            }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            callbacks.sendBackendRequest(payload, true, new BackendCallback() {
                @Override
                public void onSuccess(JSONObject json) {
                    callbacks.captureAdminFlag(json);
                    dialog.dismiss();
                    toast(json.optString("reply_ar",
                            existing == null
                                    ? "تم إرسال نشاطك بنجاح وسيُراجع قريباً"
                                    : "تم حفظ تعديلات نشاطك بنجاح"));
                    loadMyBusinesses(false);
                    callbacks.onReloadServices();
                    refreshAdminDashboardIfOpen();
                }

                @Override
                public void onError(String message) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    // ==================== لوحة التحكم الاحترافية (BottomSheet كامل الشاشة) ====================

    public void showAdminPanelDialog(String statusFilter) {
        if (!callbacks.isAdmin()) {
            toast("غير مصرح بالدخول للوحة الإدارة");
            return;
        }
        if (activity.isFinishing() || activity.isDestroyed()) return;

        activeBizFilter = (statusFilter == null || statusFilter.trim().isEmpty()) ? "pending" : statusFilter.trim();
        adminBizSearch = "";
        adminReportSearch = "";
        adminUserSearch = "";
        activeAdminTab = resolveInitialAdminTab();

        if (adminDashboardDialog != null && adminDashboardDialog.isShowing()) {
            adminDashboardDialog.dismiss();
        }

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        BottomSheetAdminDashboardBinding ab = BottomSheetAdminDashboardBinding.inflate(activity.getLayoutInflater());
        dialog.setContentView(ab.getRoot());
        adminDashboardDialog = dialog;
        adminBinding = ab;

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        int sheetBgFallback = night ? Color.parseColor("#11161D") : Color.parseColor("#F8FAFC");
        int sheetBg = ShabramantModelsAndUtils.resolveThemeColor(activity,
                com.google.android.material.R.attr.colorSurfaceContainerLow, sheetBgFallback);
        GradientDrawable topRounded = new GradientDrawable();
        topRounded.setColor(sheetBg);
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        ab.bsAdminRoot.setBackground(topRounded);

        int handleColor = night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1");
        ab.bsAdminHandle.setBackground(ShabramantModelsAndUtils.createPillBackground(
                activity, String.format(Locale.US, "#%06X", 0xFFFFFF & handleColor)));
        ab.bsAdminHandle.setOnClickListener(v -> dialog.dismiss());

        ViewCompat.setOnApplyWindowInsetsListener(ab.bsAdminRoot, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            ab.llAdminContentContainer.setPadding(dp(14), dp(12), dp(14), sysBars.bottom + dp(24));
            return insets;
        });

        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnShowListener(d -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                int screenH = activity.getResources().getDisplayMetrics().heightPixels;
                bottomSheet.getLayoutParams().height = (int) (screenH * 0.92f);
                bottomSheet.requestLayout();
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                behavior.setDraggable(false);
            }
        });

        dialog.setOnDismissListener(d -> {
            if (adminDashboardDialog == dialog) {
                adminDashboardDialog = null;
                adminBinding = null;
            }
        });

        // تلوين الترويسة التنفيذية الفاخرة (تدرج زمردي ليلي + إطار ذهبي خفيف)
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#041A14"), Color.parseColor("#0A3629"), Color.parseColor("#0F4C3A")});
        heroBg.setCornerRadius(dp(18));
        heroBg.setStroke(dp(1), Color.parseColor("#66FBBF24"));
        ab.llAdminHeroHeader.setBackground(heroBg);

        ab.tvAdminTitle.setTextColor(Color.WHITE);
        ab.tvAdminSubtitle.setTextColor(Color.parseColor("#D1FAE5"));
        if (callbacks.isSuperAdmin()) {
            ab.tvAdminRoleBadge.setText("المدير العام ★");
            ab.tvAdminRoleBadge.setTextColor(Color.parseColor("#041A14"));
            ab.tvAdminRoleBadge.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#FBBF24"));
            ab.tvAdminSubtitle.setText("صلاحية تنفيذية شاملة لكل أقسام وميزات شبرامنت لايف");
        } else {
            ab.tvAdminRoleBadge.setText("مشرف ✓");
            ab.tvAdminRoleBadge.setTextColor(Color.WHITE);
            ab.tvAdminRoleBadge.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#2563EB"));
            ab.tvAdminSubtitle.setText("لوحة الإشراف والتحكم حسب صلاحيات حسابك");
        }

        int outlineColor = night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1");
        ab.btnAdminRefresh.setTextColor(Color.parseColor("#FDE68A"));
        ab.btnAdminRefresh.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#55FDE68A")));
        ab.btnAdminClose.setTextColor(Color.WHITE);
        ab.btnAdminClose.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#55FFFFFF")));
        ab.vAdminDivider.setBackgroundColor(night ? Color.parseColor("#242C37") : Color.parseColor("#E2E8F0"));

        // تلوين شريط البحث
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(night ? Color.parseColor("#1C222B") : Color.parseColor("#FFFFFF"));
        searchBg.setCornerRadius(dp(14));
        searchBg.setStroke(dp(1), outlineColor);
        ab.etAdminSearch.setBackground(searchBg);
        ab.etAdminSearch.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        ab.etAdminSearch.setHintTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));

        // تلوين بطاقات الـ KPI الأربع
        styleStatCard(ab.cardStatPendingBiz, ab.tvStatPendingBiz, ab.tvStatPendingBizLbl,
                night ? "#2C2210" : "#FEF3C7", night ? "#FBBF24" : "#B45309");
        styleStatCard(ab.cardStatPendingReports, ab.tvStatPendingReports, ab.tvStatPendingReportsLbl,
                night ? "#2E1719" : "#FEE2E2", night ? "#F87171" : "#B91C1C");
        styleStatCard(ab.cardStatApprovedBiz, ab.tvStatApprovedBiz, ab.tvStatApprovedBizLbl,
                night ? "#102C26" : "#E1F5EE", night ? "#6EE7B7" : "#0F6E56");
        styleStatCard(ab.cardStatVerifiedBiz, ab.tvStatVerifiedBiz, ab.tvStatVerifiedBizLbl,
                night ? "#12291B" : "#DCFCE7", night ? "#4ADE80" : "#166534");

        ab.cardStatPendingBiz.setOnClickListener(v -> {
            if (callbacks.hasAdminPermission("businesses")) {
                activeAdminTab = "businesses";
                activeBizFilter = "pending";
                renderAdminTabsAndControls();
                loadAdminBusinessesTab();
            }
        });
        ab.cardStatPendingReports.setOnClickListener(v -> {
            if (callbacks.hasAdminPermission("reports")) {
                activeAdminTab = "reports";
                renderAdminTabsAndControls();
                loadAdminReportsTab();
            }
        });
        ab.cardStatApprovedBiz.setOnClickListener(v -> {
            if (callbacks.hasAdminPermission("businesses")) {
                activeAdminTab = "businesses";
                activeBizFilter = "approved";
                renderAdminTabsAndControls();
                loadAdminBusinessesTab();
            }
        });
        ab.cardStatVerifiedBiz.setOnClickListener(v -> {
            if (callbacks.hasAdminPermission("businesses")) {
                activeAdminTab = "businesses";
                activeBizFilter = "approved";
                renderAdminTabsAndControls();
                loadAdminBusinessesTab();
            }
        });

        ab.etAdminSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String txt = s == null ? "" : s.toString().trim();
                if ("businesses".equals(activeAdminTab)) {
                    adminBizSearch = txt;
                    renderFilteredAdminBusinesses();
                } else if ("reports".equals(activeAdminTab)) {
                    adminReportSearch = txt;
                    renderAdminReportsTab();
                } else if ("users".equals(activeAdminTab)) {
                    adminUserSearch = txt;
                    renderFilteredAdminUsers();
                }
            }
        });

        ab.btnAdminClose.setOnClickListener(v -> dialog.dismiss());
        ab.btnAdminRefresh.setOnClickListener(v -> {
            toast("جاري التحديث...");
            loadAdminDashboardStats();
            loadActiveAdminTab();
        });

        renderAdminTabsAndControls();
        dialog.show();

        loadAdminDashboardStats();
        loadActiveAdminTab();
    }

    private void refreshAdminDashboardIfOpen() {
        if (adminDashboardDialog != null && adminDashboardDialog.isShowing() && adminBinding != null) {
            loadAdminDashboardStats();
            loadActiveAdminTab();
        }
    }

    private String resolveInitialAdminTab() {
        if (callbacks.isAdmin()) return "master";
        if (callbacks.hasAdminPermission("businesses")) return "businesses";
        if (callbacks.hasAdminPermission("reports")) return "reports";
        if (callbacks.hasAdminPermission("market") || callbacks.hasAdminPermission("alerts")
                || callbacks.hasAdminPermission("blood") || callbacks.hasAdminPermission("sections")) {
            return "city";
        }
        if (callbacks.hasAdminPermission("config")) return "config";
        if (callbacks.isSuperAdmin()) return "staff";
        return "businesses";
    }

    private void styleStatCard(MaterialCardView card, TextView tvVal, TextView tvLbl,
                               String bgHex, String accentHex) {
        card.setCardBackgroundColor(Color.parseColor(bgHex));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(Color.parseColor(accentHex));
        tvVal.setTextColor(Color.parseColor(accentHex));
        tvLbl.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
    }

    private void loadAdminDashboardStats() {
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_dashboard_stats");
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                JSONObject stats = json.optJSONObject("stats");
                if (stats != null && adminBinding != null) {
                    lastStatsJson = stats;
                    adminBinding.tvStatPendingBiz.setText(String.valueOf(stats.optInt("pendingBusinesses", 0)));
                    adminBinding.tvStatPendingReports.setText(String.valueOf(stats.optInt("pendingReports", 0)));
                    adminBinding.tvStatApprovedBiz.setText(String.valueOf(stats.optInt("approvedBusinesses", 0)));
                    adminBinding.tvStatVerifiedBiz.setText(String.valueOf(stats.optInt("verifiedBusinesses", 0)));
                    if ("city".equals(activeAdminTab)) {
                        renderAdminCityHubTab();
                    }
                }
            }

            @Override
            public void onError(String message) {
                // تجاهل صامت لو لم يُحدّث السيرفر بعد
            }
        });
    }

    private void renderAdminTabsAndControls() {
        if (adminBinding == null) return;
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);

        adminBinding.llAdminTabs.removeAllViews();
        List<String[]> tabs = new ArrayList<>();
        if (callbacks.isAdmin()) tabs.add(new String[]{"master", "مركز القيادة ★"});
        if (callbacks.hasAdminPermission("businesses")) tabs.add(new String[]{"businesses", "الأنشطة"});
        if (callbacks.hasAdminPermission("reports")) tabs.add(new String[]{"reports", "البلاغات"});
        if (callbacks.hasAdminPermission("market") || callbacks.hasAdminPermission("alerts")
                || callbacks.hasAdminPermission("blood") || callbacks.hasAdminPermission("sections")) {
            tabs.add(new String[]{"city", "البورصة والتنبيهات"});
        }
        if (callbacks.hasAdminPermission("config")) tabs.add(new String[]{"config", "الإعدادات والأقسام"});
        if (callbacks.isSuperAdmin()) {
            tabs.add(new String[]{"users", "المستخدمين"});
            tabs.add(new String[]{"staff", "المشرفين ★"});
        }

        for (String[] t : tabs) {
            boolean active = t[0].equals(activeAdminTab);
            String bg = active ? "#0F6E56" : (night ? "#1C222B" : "#E5E7EB");
            String fg = active ? "#FFFFFF" : (night ? "#E6EAF0" : "#1F2937");
            MaterialButton btn = ShabramantModelsAndUtils.createActionButton(activity, t[1], bg, fg);
            btn.setOnClickListener(v -> {
                if (!t[0].equals(activeAdminTab)) {
                    activeAdminTab = t[0];
                    renderAdminTabsAndControls();
                    loadActiveAdminTab();
                }
            });
            adminBinding.llAdminTabs.addView(btn);
        }

        boolean showBizControls = "businesses".equals(activeAdminTab);
        boolean showReportSearch = "reports".equals(activeAdminTab);
        boolean showUserSearch = "users".equals(activeAdminTab);
        adminBinding.llAdminBizControls.setVisibility((showBizControls || showReportSearch || showUserSearch) ? View.VISIBLE : View.GONE);
        View filterParent = (View) adminBinding.llAdminStatusFilters.getParent();
        if (filterParent != null) {
            filterParent.setVisibility(showBizControls ? View.VISIBLE : View.GONE);
        }
        if (showBizControls) {
            adminBinding.etAdminSearch.setHint("ابحث بالاسم أو الهاتف أو العنوان...");
            if (!adminBizSearch.equals(adminBinding.etAdminSearch.getText().toString())) {
                adminBinding.etAdminSearch.setText(adminBizSearch);
            }
            adminBinding.llAdminStatusFilters.removeAllViews();
            String[] filters = {"pending", "approved", "rejected", "suspended", "all"};
            for (String f : filters) {
                boolean active = f.equals(activeBizFilter);
                String bg = active ? "#0F766E" : (night ? "#1C222B" : "#FFFFFF");
                String fg = active ? "#FFFFFF" : (night ? "#CBD5E1" : "#374151");
                MaterialButton b = ShabramantModelsAndUtils.createActionButton(
                        activity, ShabramantModelsAndUtils.statusLabelAr(f), bg, fg);
                b.setOnClickListener(v -> {
                    activeBizFilter = f;
                    renderAdminTabsAndControls();
                    loadAdminBusinessesTab();
                });
                adminBinding.llAdminStatusFilters.addView(b);
            }
        } else if (showReportSearch) {
            adminBinding.etAdminSearch.setHint("ابحث في عنوان أو تفاصيل أو موقع البلاغ...");
            if (!adminReportSearch.equals(adminBinding.etAdminSearch.getText().toString())) {
                adminBinding.etAdminSearch.setText(adminReportSearch);
            }
        } else if (showUserSearch) {
            adminBinding.etAdminSearch.setHint("ابحث باسم المستخدم أو بريد جوجل...");
            if (!adminUserSearch.equals(adminBinding.etAdminSearch.getText().toString())) {
                adminBinding.etAdminSearch.setText(adminUserSearch);
            }
        }
    }

    private void loadActiveAdminTab() {
        if (adminBinding == null) return;
        adminBinding.scrollAdminContent.scrollTo(0, 0);
        switch (activeAdminTab) {
            case "master":
                renderAdminMasterControlTab();
                break;
            case "businesses":
                loadAdminBusinessesTab();
                break;
            case "reports":
                loadAdminReportsTab();
                break;
            case "city":
                renderAdminCityHubTab();
                break;
            case "config":
                renderAdminConfigHubTab();
                break;
            case "users":
                loadAdminUsersTab();
                break;
            case "staff":
                loadAdminStaffTab();
                break;
            default:
                loadAdminBusinessesTab();
                break;
        }
    }

    // ---------- تبويب 0: مركز القيادة التنفيذي الشامل للأدمن (تصميم عالمي + تحكم 100%) ----------

    private static final class ExecTile {
        final String title;
        final String subtitle;
        final int iconRes;
        final String accentHex;
        final Runnable action;

        ExecTile(String title, String subtitle, int iconRes, String accentHex, Runnable action) {
            this.title = title;
            this.subtitle = subtitle;
            this.iconRes = iconRes;
            this.accentHex = accentHex;
            this.action = action;
        }
    }

    private void renderAdminMasterControlTab() {
        if (adminBinding == null) return;
        LinearLayout container = adminBinding.llAdminContentContainer;
        container.removeAllViews();
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);

        // 1) بطاقة شريط البث والإعلان الفوري لكل المستخدمين
        boolean bLive = ShabramantFeatureControls.isBroadcastEnabled(activity);
        MaterialCardView bcCard = new MaterialCardView(activity);
        LinearLayout.LayoutParams bcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bcLp.bottomMargin = dp(12);
        bcCard.setLayoutParams(bcLp);
        bcCard.setRadius(dp(16));
        bcCard.setCardElevation(dp(1));
        bcCard.setCardBackgroundColor(Color.parseColor(bLive
                ? (night ? "#132922" : "#ECFDF5")
                : (night ? "#1C222B" : "#FFFFFF")));
        bcCard.setStrokeWidth(dp(1));
        bcCard.setStrokeColor(Color.parseColor(bLive ? "#10B981" : (night ? "#323B47" : "#E5E7EB")));

        LinearLayout bcIn = new LinearLayout(activity);
        bcIn.setOrientation(LinearLayout.VERTICAL);
        bcIn.setPadding(dp(14), dp(12), dp(14), dp(12));
        bcCard.addView(bcIn);

        LinearLayout bcHdr = new LinearLayout(activity);
        bcHdr.setOrientation(LinearLayout.HORIZONTAL);
        bcHdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView tvBcT = new TextView(activity);
        tvBcT.setText("شريط البث والإعلان العاجل لكل المستخدمين");
        tvBcT.setTextSize(14f);
        tvBcT.setTypeface(null, Typeface.BOLD);
        tvBcT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvBcT.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bcHdr.addView(tvBcT);
        bcHdr.addView(ShabramantModelsAndUtils.createBadgeView(activity,
                bLive ? "نشط الآن ●" : "غير مفعّل",
                bLive ? "#DCFCE7" : "#F1F5F9",
                bLive ? "#166534" : "#475569"));
        bcIn.addView(bcHdr);

        TextView tvBcSub = new TextView(activity);
        tvBcSub.setText(bLive
                ? (ShabramantFeatureControls.getBroadcastTitle(activity) + ": " + ShabramantFeatureControls.getBroadcastBody(activity))
                : "ابث رسالة أو تنويهاً فورياً يظهر أعلى التطبيق لجميع أهالي شبرامنت لحظياً.");
        tvBcSub.setTextSize(12f);
        tvBcSub.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvBcSub.setPadding(0, dp(4), 0, dp(10));
        bcIn.addView(tvBcSub);

        LinearLayout bcBtns = new LinearLayout(activity);
        bcBtns.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton bEditBc = ShabramantModelsAndUtils.createActionButton(
                activity, bLive ? "تعديل البث ✏️" : "+ بث إعلان للجميع", "#0F6E56", "#FFFFFF");
        bEditBc.setOnClickListener(v -> showGlobalBroadcastEditorDialog());
        bcBtns.addView(bEditBc);
        if (bLive) {
            MaterialButton bStopBc = ShabramantModelsAndUtils.createActionButton(activity, "إيقاف وحذف البث", "#FEE2E2", "#991B1B");
            bStopBc.setOnClickListener(v -> ShabramantFeatureControls.setBroadcastBanner(
                    activity, false, "", "", "emerald", () -> {
                        toast("تم إيقاف شريط البث الفوري ✓");
                        callbacks.onFeatureControlChanged();
                        renderAdminMasterControlTab();
                    }));
            bcBtns.addView(bStopBc);
        }
        bcIn.addView(bcBtns);
        container.addView(bcCard);

        // 2) شبكة التحكم التنفيذي العالمية (12 وحدة بعمودين مع أيقونات Material 3)
        TextView tvGridHdr = new TextView(activity);
        tvGridHdr.setText("إدارة وتعديل وحذف كافة أقسام التطبيق (12 مركز تحكم)");
        tvGridHdr.setTextSize(14f);
        tvGridHdr.setTypeface(null, Typeface.BOLD);
        tvGridHdr.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvGridHdr.setPadding(dp(4), dp(2), dp(4), dp(8));
        container.addView(tvGridHdr);

        ExecTile[] tiles = {
                new ExecTile("المجتمع والجروب (10 أقسام)", "تعديل • اعتماد • تثبيت • حذف",
                        R.drawable.ic_public_group, "#0F6E56", () -> callbacks.onOpenAdminCommunityModeration()),
                new ExecTile("مراقبة الشات الخاص", "فحص • تجميد • حذف المحادثات",
                        R.drawable.ic_chat_private, "#1E40AF", () -> callbacks.onOpenAdminChatsModeration()),
                new ExecTile("حالة المرافق الحي", "كهرباء • مياه • غاز • طرق",
                        R.drawable.ic_report_alert, "#0D9488", () -> callbacks.onOpenAdminUtilitiesControl()),
                new ExecTile("الإعلانات وستوري اليوم", "إضافة • تعديل • حذف العروض",
                        R.drawable.ic_flash_deal, "#EA580C", () -> dynamicHelper.openAdminSponsoredAds()),
                new ExecTile("كوبونات الخصم QR", "إنشاء • تعديل • حذف الكوبونات",
                        R.drawable.ic_coupon_qr, "#7C3AED", () -> dynamicHelper.openAdminSection(ShabramantCommerceHelper.SECTION_COUPONS, "كوبونات الخصم QR")),
                new ExecTile("المواصلات والتسعيرة", "تعديل الخطوط والأجرة الرسمية",
                        R.drawable.ic_transport_bus, "#0369A1", () -> dynamicHelper.openAdminSection(ShabramantCityHubHelper.SECTION_TRANSPORT, "خطوط المواصلات والتسعيرة")),
                new ExecTile("بورصة وأسعار اليوم", "تحديث وحذف أسعار السلع",
                        R.drawable.ic_insights, "#059669", () -> dynamicHelper.openAdminMarketPrices()),
                new ExecTile("تقييمات وتعليقات المحلات", "مراجعة وحذف أي تقييم مخالف",
                        R.drawable.ic_star_rate, "#CA8A04", () -> callbacks.onOpenAdminReviewsModeration()),
                new ExecTile("الطوارئ والتنبيهات والدم", "إدارة شاملة للطوارئ والبلاغات",
                        R.drawable.ic_call, "#DC2626", this::showQuickEmergencyAndAlertsChooser),
                new ExecTile("إعدادات التطبيق و Gemini", "الموديل • الأقسام • الفئات",
                        R.drawable.ic_admin_control, "#475569", () -> {
                    if (!callbacks.hasAdminPermission("config")) {
                        toast("هذه الصلاحية مخصصة للمدير العام أو مشرف الإعدادات فقط.");
                        return;
                    }
                    activeAdminTab = "config";
                    renderAdminTabsAndControls();
                    renderAdminConfigHubTab();
                }),
                new ExecTile("+ إضافة نشاط تجاري", "تسجيل نشاط معتمد مباشرة",
                        R.drawable.ic_add_business, "#0F766E", () -> showBusinessFormDialog(null)),
                new ExecTile("شريط البث الفوري", "إرسال إعلان أعلى التطبيق",
                        R.drawable.ic_notifications, "#D97706", this::showGlobalBroadcastEditorDialog)
        };

        for (int i = 0; i < tiles.length; i += 2) {
            LinearLayout pair = new LinearLayout(activity);
            pair.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pLp.bottomMargin = dp(8);
            pair.setLayoutParams(pLp);

            pair.addView(buildExecTileCard(tiles[i], true));
            if (i + 1 < tiles.length) {
                pair.addView(buildExecTileCard(tiles[i + 1], false));
            }
            container.addView(pair);
        }

        // 3) مفاتيح تشغيل وإيقاف الميزات فوريّاً (17 مفتاحاً حياً)
        int activeFlags = 0;
        for (String[] feat : ShabramantFeatureControls.FEATURE_TOGGLES) {
            if (ShabramantFeatureControls.isEnabled(activity, feat[0])) activeFlags++;
        }
        LinearLayout swHdr = new LinearLayout(activity);
        swHdr.setOrientation(LinearLayout.HORIZONTAL);
        swHdr.setGravity(Gravity.CENTER_VERTICAL);
        swHdr.setPadding(dp(4), dp(8), dp(4), dp(8));

        TextView tvSwHead = new TextView(activity);
        tvSwHead.setText("مفاتيح تشغيل الميزات الحيّة (" + activeFlags + "/" + ShabramantFeatureControls.FEATURE_TOGGLES.length + ")");
        tvSwHead.setTextSize(14f);
        tvSwHead.setTypeface(null, Typeface.BOLD);
        tvSwHead.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvSwHead.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        swHdr.addView(tvSwHead);

        MaterialButton bEnableAll = ShabramantModelsAndUtils.createActionButton(activity, "تفعيل الكل ✓", "#E1F5EE", "#0F6E56");
        bEnableAll.setOnClickListener(v -> ShabramantFeatureControls.setAllFlags(activity, true, () -> {
            toast("تم تفعيل جميع ميزات التطبيق بنجاح ✓");
            callbacks.onFeatureControlChanged();
            renderAdminMasterControlTab();
        }));
        swHdr.addView(bEnableAll);
        container.addView(swHdr);

        for (String[] feat : ShabramantFeatureControls.FEATURE_TOGGLES) {
            final String key = feat[0];
            final String title = feat[1];
            final String desc = feat[2];

            MaterialCardView fCard = new MaterialCardView(activity);
            LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            fLp.bottomMargin = dp(8);
            fCard.setLayoutParams(fLp);
            fCard.setRadius(dp(14));
            fCard.setCardElevation(0f);
            ShabramantModelsAndUtils.applyCardTheme(activity, fCard);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout col = new LinearLayout(activity);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvT = new TextView(activity);
            tvT.setText(title);
            tvT.setTextSize(13.5f);
            tvT.setTypeface(null, Typeface.BOLD);
            tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            col.addView(tvT);

            TextView tvD = new TextView(activity);
            tvD.setText(desc);
            tvD.setTextSize(11.5f);
            tvD.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            col.addView(tvD);

            SwitchMaterial sw = new SwitchMaterial(activity);
            sw.setChecked(ShabramantFeatureControls.isEnabled(activity, key));
            sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
                ShabramantFeatureControls.setFlag(activity, key, isChecked, () -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        toast((isChecked ? "تم تفعيل: " : "تم إيقاف: ") + title);
                        callbacks.onFeatureControlChanged();
                    }
                });
            });

            row.addView(col);
            row.addView(sw);
            fCard.addView(row);
            container.addView(fCard);
        }
    }

    private View buildExecTileCard(ExecTile t, boolean addEndMargin) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (addEndMargin) lp.setMarginEnd(dp(8));
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(dp(1));
        ShabramantModelsAndUtils.applyCardTheme(activity, card);

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(11), dp(12), dp(11));

        MaterialCardView iconBox = new MaterialCardView(activity);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        iLp.bottomMargin = dp(7);
        iconBox.setLayoutParams(iLp);
        iconBox.setRadius(dp(11));
        iconBox.setCardElevation(0f);
        iconBox.setCardBackgroundColor(Color.parseColor(t.accentHex));

        ImageView iv = new ImageView(activity);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        ivLp.gravity = Gravity.CENTER;
        iv.setLayoutParams(ivLp);
        iv.setImageResource(t.iconRes);
        ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(Color.WHITE));
        iconBox.addView(iv);
        col.addView(iconBox);

        TextView tvT = new TextView(activity);
        tvT.setText(t.title);
        tvT.setTextSize(13f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        col.addView(tvT);

        TextView tvS = new TextView(activity);
        tvS.setText(t.subtitle);
        tvS.setTextSize(11f);
        tvS.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvS.setPadding(0, dp(2), 0, 0);
        col.addView(tvS);

        card.addView(col);
        card.setOnClickListener(v -> t.action.run());
        return card;
    }

    private void showGlobalBroadcastEditorDialog() {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        CheckBox cbEnabled = new CheckBox(activity);
        cbEnabled.setText("تفعيل وإظهار الشريط لجميع المستخدمين الآن");
        cbEnabled.setChecked(ShabramantFeatureControls.isBroadcastEnabled(activity)
                || ShabramantFeatureControls.getBroadcastBody(activity).isEmpty());

        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "عنوان التنويه (مثال: عاجل لأهالي شبرامنت)");
        etTitle.setText(ShabramantFeatureControls.getBroadcastTitle(activity));

        EditText etBody = ShabramantModelsAndUtils.createInput(activity, "نص الرسالة * (تظهر أعلى الشاشة الرئيسية للجميع)");
        etBody.setMinLines(3);
        etBody.setText(ShabramantFeatureControls.getBroadcastBody(activity));

        String[] styleLabels = {"زمردي فاخر (تنويه عام)", "ذهبي (خبر مهم)", "أحمر عاجل (تحذير طارئ)", "أزرق ملكي (تحديث رسمي)"};
        String[] styleKeys = {"emerald", "amber", "crimson", "royal"};
        Spinner spStyle = new Spinner(activity);
        spStyle.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, styleLabels));
        String curStyle = ShabramantFeatureControls.getBroadcastStyle(activity);
        for (int i = 0; i < styleKeys.length; i++) {
            if (styleKeys[i].equals(curStyle)) { spStyle.setSelection(i); break; }
        }

        f.addView(cbEnabled);
        f.addView(etTitle);
        f.addView(etBody);
        f.addView(spStyle);

        new AlertDialog.Builder(activity)
                .setTitle("إدارة شريط البث الفوري للجميع")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ وبث الآن ✓", (d, w) -> {
                    boolean en = cbEnabled.isChecked();
                    String body = etBody.getText().toString().trim();
                    if (en && body.isEmpty()) {
                        toast("اكتب نص الرسالة أولاً");
                        return;
                    }
                    String title = etTitle.getText().toString().trim();
                    if (title.isEmpty()) title = "تنويه هام من إدارة شبرامنت لايف";
                    String style = styleKeys[Math.max(0, Math.min(spStyle.getSelectedItemPosition(), styleKeys.length - 1))];
                    ShabramantFeatureControls.setBroadcastBanner(activity, en, title, body, style, () -> {
                        toast(en ? "تم بث التنويه لجميع مستخدمي التطبيق ✓" : "تم إيقاف شريط البث ✓");
                        callbacks.onFeatureControlChanged();
                        renderAdminMasterControlTab();
                    });
                })
                .show();
    }

    private void showQuickEmergencyAndAlertsChooser() {
        String[] labels = {
                "تنبيهات المدينة العاجلة (تعديل / حذف)",
                "نداءات التبرع بالدم (تعديل / حذف)",
                "أرقام الطوارئ الرسمية (تعديل / حذف)",
                "أنواع البلاغات المتاحة (تعديل / حذف)",
                "إدارة بلاغات المواطنين والصنايعية"
        };
        new AlertDialog.Builder(activity)
                .setTitle("إدارة الطوارئ والتنبيهات والدم")
                .setItems(labels, (d, which) -> {
                    if (which == 0) dynamicHelper.openAdminSection("city_alerts", "تنبيهات المدينة");
                    else if (which == 1) dynamicHelper.openAdminSection("blood_requests", "نداءات التبرع بالدم");
                    else if (which == 2) dynamicHelper.openAdminEmergencyNumbers();
                    else if (which == 3) dynamicHelper.openAdminReportTypes();
                    else dynamicHelper.openAdminSection("city_reports", "البلاغات وطلبات الصنايعية");
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void showTabLoading(String text) {
        if (adminBinding == null) return;
        adminBinding.llAdminContentContainer.removeAllViews();
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(13.5f);
        tv.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), dp(28), dp(12), dp(28));
        adminBinding.llAdminContentContainer.addView(tv);
    }

    // ---------- تبويب 1: الأنشطة التجارية ----------

    private void loadAdminBusinessesTab() {
        showTabLoading("جاري تحميل قائمة «" + ShabramantModelsAndUtils.statusLabelAr(activeBizFilter) + "»...");
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_list_businesses");
            payload.put("filter_status", activeBizFilter);
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                cachedAdminBusinesses.clear();
                cachedReviewedByMap.clear();
                JSONArray arr = json.optJSONArray("businesses");
                cachedAdminBusinesses.addAll(ShabramantModelsAndUtils.parsePlacesArray(arr));
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String id = ShabramantModelsAndUtils.optCleanString(o, "id");
                        String revBy = ShabramantModelsAndUtils.firstNonEmpty(
                                ShabramantModelsAndUtils.optCleanString(o, "reviewedByName"),
                                ShabramantModelsAndUtils.optCleanString(o, "reviewedByEmail"));
                        if (!id.isEmpty() && !revBy.isEmpty()) {
                            cachedReviewedByMap.put(id, revBy);
                        }
                    }
                }
                if ("businesses".equals(activeAdminTab)) {
                    renderFilteredAdminBusinesses();
                }
            }

            @Override
            public void onError(String message) {
                if ("businesses".equals(activeAdminTab)) {
                    showTabLoading(message.isEmpty() ? "تعذر قراءة قائمة الأنشطة" : message);
                }
            }
        });
    }

    private void renderFilteredAdminBusinesses() {
        if (adminBinding == null) return;
        LinearLayout box = adminBinding.llAdminContentContainer;
        box.removeAllViews();

        String q = adminBizSearch.toLowerCase(Locale.ROOT);
        List<ServiceItem> filtered = new ArrayList<>();
        int verifiedCount = 0;
        int vipCount = 0;
        for (ServiceItem item : cachedAdminBusinesses) {
            if (!q.isEmpty()) {
                String hay = (item.name + " " + item.phone + " " + item.address + " "
                        + callbacks.getCategoryLabel(item.category)).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            if (item.verified) verifiedCount++;
            if (ShabramantCardThemes.getTheme(ShabramantCardThemes.resolveTheme(activity, item.id, item.cardTheme)).isCustom()) {
                vipCount++;
            }
            filtered.add(item);
        }

        if (filtered.isEmpty()) {
            showTabLoading(q.isEmpty()
                    ? "لا توجد أنشطة في قائمة «" + ShabramantModelsAndUtils.statusLabelAr(activeBizFilter) + "» حالياً."
                    : "لا توجد نتائج مطابقة للبحث «" + adminBizSearch + "».");
            return;
        }

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);

        // شريط ملخص تنفيذي سريع
        LinearLayout kpiBar = new LinearLayout(activity);
        kpiBar.setOrientation(LinearLayout.HORIZONTAL);
        kpiBar.setGravity(Gravity.CENTER_VERTICAL);
        kpiBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable kpiBg = new GradientDrawable();
        kpiBg.setColor(Color.parseColor(night ? "#151D2B" : "#F1F5F9"));
        kpiBg.setCornerRadius(dp(14));
        kpiBg.setStroke(dp(1), Color.parseColor(night ? "#263244" : "#E2E8F0"));
        kpiBar.setBackground(kpiBg);
        LinearLayout.LayoutParams kpiLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        kpiLp.setMargins(0, 0, 0, dp(10));
        kpiBar.setLayoutParams(kpiLp);

        TextView tvKpi = new TextView(activity);
        tvKpi.setText("النتائج: " + filtered.size()
                + "  •  موثّق ✓: " + verifiedCount
                + "  •  كروت VIP 👑: " + vipCount);
        tvKpi.setTextSize(12f);
        tvKpi.setTypeface(null, Typeface.BOLD);
        tvKpi.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        kpiBar.addView(tvKpi);
        box.addView(kpiBar);

        boolean canDelete = callbacks.isSuperAdmin() || callbacks.hasAdminPermission("delete");
        for (ServiceItem item : filtered) {
            final String resolvedThemeKey = ShabramantCardThemes.resolveTheme(activity, item.id, item.cardTheme);
            final ShabramantCardThemes.ThemeSpec vipTheme = ShabramantCardThemes.getTheme(resolvedThemeKey);
            final boolean isVip = vipTheme.isCustom();

            MaterialCardView card = new MaterialCardView(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(12));
            card.setLayoutParams(lp);
            card.setRadius(dp(20));
            card.setCardElevation(dp(isVip ? 3 : 1));
            ShabramantModelsAndUtils.applyCardTheme(activity, card);
            if (isVip) {
                card.setStrokeWidth(dp(2));
                card.setStrokeColor(vipTheme.strokeColor);
            } else if ("pending".equals(item.status)) {
                card.setStrokeWidth(dp(1));
                card.setStrokeColor(Color.parseColor("#F59E0B"));
            }

            LinearLayout inner = new LinearLayout(activity);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(14), dp(12), dp(14), dp(12));

            // شريط معاينة مصغّر لمظهر VIP عند تفعيله على النشاط
            if (isVip) {
                LinearLayout vipStrip = new LinearLayout(activity);
                vipStrip.setOrientation(LinearLayout.HORIZONTAL);
                vipStrip.setGravity(Gravity.CENTER_VERTICAL);
                vipStrip.setPadding(dp(10), dp(7), dp(10), dp(7));
                vipStrip.setBackground(ShabramantCardThemes.createScenicBackdrop(activity, vipTheme.key, 12f));
                LinearLayout.LayoutParams vsLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                vsLp.setMargins(0, 0, 0, dp(10));
                vipStrip.setLayoutParams(vsLp);

                TextView tvVipTag = new TextView(activity);
                tvVipTag.setText(vipTheme.badgeLabel + " • " + vipTheme.titleAr);
                tvVipTag.setTextSize(11.5f);
                tvVipTag.setTypeface(null, Typeface.BOLD);
                tvVipTag.setTextColor(Color.WHITE);
                tvVipTag.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                vipStrip.addView(tvVipTag);

                TextView tvChangeVip = new TextView(activity);
                tvChangeVip.setText("تغيير 🎨");
                tvChangeVip.setTextSize(11f);
                tvChangeVip.setTypeface(null, Typeface.BOLD);
                tvChangeVip.setTextColor(vipTheme.accentColor);
                vipStrip.addView(tvChangeVip);

                vipStrip.setOnClickListener(v -> ShabramantCardThemes.showAdminThemePickerDialog(
                        activity, item.name, callbacks.getCategoryLabel(item.category), resolvedThemeKey,
                        picked -> sendAdminThemeUpdate(item, picked)));
                inner.addView(vipStrip);
            }

            // صف الهوية التنفيذي: الشعار + الاسم + الشارات
            LinearLayout headRow = new LinearLayout(activity);
            headRow.setOrientation(LinearLayout.HORIZONTAL);
            headRow.setGravity(Gravity.CENTER_VERTICAL);

            MaterialCardView logoWrap = new MaterialCardView(activity);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(48), dp(48));
            logoLp.setMarginEnd(dp(11));
            logoWrap.setLayoutParams(logoLp);
            logoWrap.setRadius(dp(14));
            logoWrap.setCardElevation(0f);
            logoWrap.setCardBackgroundColor(Color.parseColor(night ? "#1E293B" : "#E1F5EE"));
            if (isVip) {
                logoWrap.setStrokeWidth(dp(2));
                logoWrap.setStrokeColor(vipTheme.strokeColor);
            }
            if (!item.logoUrl.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                ImageView ivLogo = new ImageView(activity);
                ivLogo.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                ivLogo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                logoWrap.addView(ivLogo);
                Glide.with(activity).load(item.logoUrl).centerCrop().into(ivLogo);
                logoWrap.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                        activity, item.name, callbacks.getCategoryLabel(item.category),
                        isVip ? vipTheme.badgeLabel : ShabramantModelsAndUtils.statusLabelAr(item.status),
                        item.logoUrl, false, null, null));
            } else {
                TextView tvInit = new TextView(activity);
                tvInit.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                tvInit.setGravity(Gravity.CENTER);
                tvInit.setText(item.name.isEmpty() ? "ش" : item.name.substring(0, 1));
                tvInit.setTypeface(null, Typeface.BOLD);
                tvInit.setTextSize(18f);
                tvInit.setTextColor(Color.parseColor(night ? "#6EE7B7" : "#0F6E56"));
                logoWrap.addView(tvInit);
            }
            headRow.addView(logoWrap);

            LinearLayout titleBox = new LinearLayout(activity);
            titleBox.setOrientation(LinearLayout.VERTICAL);
            titleBox.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvTitle = new TextView(activity);
            tvTitle.setText(item.name);
            tvTitle.setTypeface(null, Typeface.BOLD);
            tvTitle.setTextSize(15.5f);
            tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            titleBox.addView(tvTitle);

            HorizontalScrollView badgesScroll = new HorizontalScrollView(activity);
            badgesScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout badges = new LinearLayout(activity);
            badges.setOrientation(LinearLayout.HORIZONTAL);
            badges.setPadding(0, dp(4), 0, 0);
            if ("approved".equals(item.status)) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "معتمد", "#E1F5EE", "#0F6E56"));
            } else if ("pending".equals(item.status)) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "قيد المراجعة", "#FEF3C7", "#92400E"));
            } else if ("rejected".equals(item.status)) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مرفوض", "#FEE2E2", "#991B1B"));
            } else {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موقوف", "#FEE2E2", "#991B1B"));
            }
            if (item.verified) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موثق ✓", "#DCFCE7", "#166534"));
            }
            badges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity, callbacks.getCategoryLabel(item.category), "#D3E3FD", "#041E49"));
            if (!item.products.isEmpty()) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(
                        activity, item.products.size() + " منتج", "#EDE9FE", "#5B21B6"));
            }
            badgesScroll.addView(badges);
            titleBox.addView(badgesScroll);
            headRow.addView(titleBox);
            inner.addView(headRow);

            StringBuilder info = new StringBuilder();
            if (!item.phone.isEmpty()) info.append("📞 ").append(item.phone);
            if (!item.address.isEmpty()) {
                if (info.length() > 0) info.append("  •  ");
                info.append("📍 ").append(item.address);
            }
            String reviewedBy = cachedReviewedByMap.get(item.id);
            if (reviewedBy != null && !reviewedBy.isEmpty()) {
                if (info.length() > 0) info.append("\n");
                info.append("آخر مراجعة: ").append(reviewedBy);
            }
            if (info.length() > 0) {
                TextView tvInfo = new TextView(activity);
                tvInfo.setPadding(0, dp(7), 0, 0);
                tvInfo.setText(info.toString());
                tvInfo.setTextSize(12.2f);
                tvInfo.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                inner.addView(tvInfo);
            }

            if (!item.rejectionReason.isEmpty() && !"approved".equals(item.status)) {
                TextView tvReason = new TextView(activity);
                tvReason.setPadding(0, dp(3), 0, 0);
                tvReason.setText("السبب: " + item.rejectionReason);
                tvReason.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
                tvReason.setTextSize(12f);
                inner.addView(tvReason);
            }

            HorizontalScrollView hs = new HorizontalScrollView(activity);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(10), 0, 0);

            // زر ترقية وتخصيص مظهر الكارت VIP (مناظر طبيعية / مستقبلية / ملكية)
            MaterialButton bTheme = ShabramantModelsAndUtils.createActionButton(
                    activity,
                    isVip ? "🎨 ثيم VIP" : "🎨 ترقية VIP",
                    isVip ? "#7C3AED" : "#F59E0B",
                    isVip ? "#FFFFFF" : "#111827");
            bTheme.setOnClickListener(v -> ShabramantCardThemes.showAdminThemePickerDialog(
                    activity, item.name, callbacks.getCategoryLabel(item.category), resolvedThemeKey,
                    picked -> sendAdminThemeUpdate(item, picked)));
            row.addView(bTheme);

            if (!"approved".equals(item.status)) {
                MaterialButton bApprove = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ونشر", "#E1F5EE", "#0F6E56");
                bApprove.setOnClickListener(v -> sendAdminReview(
                        item.id, "approve", "", true, "تم اعتماد النشاط ونشره في الدليل بنجاح."));
                row.addView(bApprove);

                MaterialButton bApproveVerify = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد + توثيق ✓", "#DCFCE7", "#166534");
                bApproveVerify.setOnClickListener(v -> sendAdminReview(
                        item.id, "approve_verify", "", true, "تم اعتماد النشاط ومنحه شارة التوثيق بنجاح ✓"));
                row.addView(bApproveVerify);
            } else {
                boolean grantVerify = !item.verified;
                MaterialButton bToggleVerify = ShabramantModelsAndUtils.createActionButton(
                        activity,
                        grantVerify ? "منح التوثيق ✓" : "إلغاء التوثيق",
                        grantVerify ? "#DCFCE7" : "#FEF3C7",
                        grantVerify ? "#166534" : "#92400E");
                bToggleVerify.setOnClickListener(v -> sendAdminReview(
                        item.id,
                        grantVerify ? "approve_verify" : "unverify",
                        "",
                        true,
                        grantVerify ? "تم منح شارة التوثيق ✓" : "تم إزالة شارة التوثيق"));
                row.addView(bToggleVerify);

                MaterialButton bSuspend = ShabramantModelsAndUtils.createActionButton(activity, "إيقاف مؤقت", "#FEE2E2", "#991B1B");
                bSuspend.setOnClickListener(v -> sendAdminReview(
                        item.id, "suspend", "تم الإيقاف بواسطة المشرف", false, null));
                row.addView(bSuspend);
            }

            if (!"rejected".equals(item.status)) {
                MaterialButton bReject = ShabramantModelsAndUtils.createActionButton(activity, "رفض", "#FEE2E2", "#991B1B");
                bReject.setOnClickListener(v -> promptRejectionReason(item));
                row.addView(bReject);
            }

            MaterialButton bEdit = ShabramantModelsAndUtils.createActionButton(activity, "تعديل ✏️", "#E5E7EB", "#1F2937");
            bEdit.setOnClickListener(v -> showBusinessFormDialog(item));
            row.addView(bEdit);

            MaterialButton bProds = ShabramantModelsAndUtils.createActionButton(activity, "المنتجات والصور", "#EDE9FE", "#5B21B6");
            bProds.setOnClickListener(v -> showProductsManagerDialog(item));
            row.addView(bProds);

            MaterialButton bInsights = ShabramantModelsAndUtils.createActionButton(activity, "إحصائيات", "#E0F2FE", "#0369A1");
            bInsights.setOnClickListener(v -> callbacks.onOpenBusinessInsights(item));
            row.addView(bInsights);

            MaterialButton bCoupon = ShabramantModelsAndUtils.createActionButton(activity, "كوبون QR", "#FCE7F3", "#9D174D");
            bCoupon.setOnClickListener(v -> callbacks.onCreateBusinessCoupon(item));
            row.addView(bCoupon);

            MaterialButton bView = ShabramantModelsAndUtils.createActionButton(activity, "معاينة", "#D3E3FD", "#041E49");
            bView.setOnClickListener(v -> callbacks.onShowBusinessProfile(item));
            row.addView(bView);

            MaterialButton bAd = ShabramantModelsAndUtils.createActionButton(activity, "إعلان ★", "#FEF3C7", "#92400E");
            bAd.setOnClickListener(v -> dynamicHelper.openAdFormForBusiness(item.name, item.phone, item.whatsapp, item.address, item.coverUrl, true));
            row.addView(bAd);

            if (canDelete) {
                MaterialButton bDelete = ShabramantModelsAndUtils.createActionButton(activity, "حذف 🗑️", "#FEE2E2", "#7F1D1D");
                bDelete.setOnClickListener(v -> dynamicHelper.confirmDeleteBusiness(
                        item.id,
                        item.name,
                        () -> {
                            callbacks.onReloadServices();
                            loadAdminDashboardStats();
                            loadAdminBusinessesTab();
                        }));
                row.addView(bDelete);
            }

            hs.addView(row);
            inner.addView(hs);
            card.addView(inner);
            box.addView(card);
        }
    }

    private void sendAdminThemeUpdate(@NonNull ServiceItem item, @NonNull ShabramantCardThemes.ThemeSpec theme) {
        ShabramantCardThemes.saveOptimisticOverride(activity, item.id, theme.key);
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_review_business");
            payload.put("service_id", item.id);
            payload.put("decision", "set_theme");
            payload.put("card_theme", theme.key);
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                String msg = json.optString("reply_ar",
                        theme.isCustom()
                                ? "تم ترقية كارت «" + item.name + "» إلى: " + theme.titleAr
                                : "تم إعادة كارت «" + item.name + "» للمظهر القياسي");
                toast(msg);
                callbacks.onReloadServices();
                loadAdminDashboardStats();
                loadAdminBusinessesTab();
            }

            @Override
            public void onError(String message) {
                ShabramantCardThemes.clearOptimisticOverride(activity, item.id);
                toast(message.isEmpty() ? "تعذر حفظ مظهر الكارت VIP" : message);
            }
        });
    }

    private void promptRejectionReason(ServiceItem item) {
        EditText etReason = ShabramantModelsAndUtils.createInput(activity, "سبب الرفض (سيظهر لصاحب النشاط)");
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
        wrap.addView(etReason);

        new AlertDialog.Builder(activity)
                .setTitle("رفض: " + item.name)
                .setView(wrap)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تأكيد الرفض", (d, w) -> {
                    String reason = etReason.getText().toString().trim();
                    sendAdminReview(
                            item.id,
                            "reject",
                            reason.isEmpty() ? "يرجى استكمال البيانات وإعادة الإرسال" : reason,
                            false,
                            null);
                })
                .show();
    }

    private void sendAdminReview(String serviceId, String decision, String reason,
                                 boolean keepVisible, String successMsg) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_review_business");
            payload.put("service_id", serviceId);
            payload.put("decision", decision);
            if ("unverify".equals(decision)) {
                payload.put("keep_visible", keepVisible);
            }
            if (reason != null && !reason.isEmpty()) {
                payload.put("reason", reason);
            }
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                String msg = (successMsg != null && !successMsg.isEmpty())
                        ? successMsg
                        : json.optString("reply_ar", "تم تنفيذ قرار الإدارة");
                toast(msg);
                callbacks.onReloadServices();
                loadAdminDashboardStats();
                loadAdminBusinessesTab();
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    // ---------- تبويب 2: البلاغات مباشرة داخل اللوحة ----------

    private void loadAdminReportsTab() {
        showTabLoading("جاري تحميل بلاغات المواطنين...");
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_list_items");
            payload.put("section", "city_reports");
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                cachedAdminReports.clear();
                JSONArray arr = json.optJSONArray("items");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o != null) cachedAdminReports.add(o);
                    }
                }
                if ("reports".equals(activeAdminTab)) {
                    renderAdminReportsTab();
                }
            }

            @Override
            public void onError(String message) {
                if ("reports".equals(activeAdminTab)) {
                    showTabLoading(message.isEmpty() ? "تعذر تحميل البلاغات" : message);
                }
            }
        });
    }

    private void renderAdminReportsTab() {
        if (adminBinding == null) return;
        LinearLayout box = adminBinding.llAdminContentContainer;
        box.removeAllViews();

        MaterialButton btnAddRep = ShabramantModelsAndUtils.createActionButton(
                activity, "+ إضافة بلاغ أو تنويه ميداني جديد", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        addLp.setMargins(0, 0, 0, dp(12));
        btnAddRep.setLayoutParams(addLp);
        btnAddRep.setOnClickListener(v -> dynamicHelper.openAdminSectionItemForm("city_reports", "بلاغات المواطنين", null));
        box.addView(btnAddRep);

        if (callbacks.hasAdminPermission("config") || callbacks.hasAdminPermission("reports")) {
            MaterialButton btnRepTypes = ShabramantModelsAndUtils.createActionButton(
                    activity, "إدارة أنواع وتصنيفات البلاغات (مياه، كهرباء...)", "#DBEAFE", "#1E40AF");
            LinearLayout.LayoutParams rtLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
            rtLp.setMargins(0, 0, 0, dp(12));
            btnRepTypes.setLayoutParams(rtLp);
            btnRepTypes.setOnClickListener(v -> dynamicHelper.openAdminReportTypes());
            box.addView(btnRepTypes);
        }

        if (cachedAdminReports.isEmpty()) {
            TextView tv = new TextView(activity);
            tv.setText("لا توجد بلاغات مسجلة حالياً.");
            tv.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, dp(24), 0, dp(24));
            box.addView(tv);
            return;
        }

        String q = adminReportSearch == null ? "" : adminReportSearch.toLowerCase(Locale.ROOT);
        List<JSONObject> filteredReports = new ArrayList<>();
        for (JSONObject r : cachedAdminReports) {
            if (!q.isEmpty()) {
                String hay = (ShabramantModelsAndUtils.optCleanString(r, "title") + " "
                        + ShabramantModelsAndUtils.optCleanString(r, "type") + " "
                        + ShabramantModelsAndUtils.optCleanString(r, "details") + " "
                        + ShabramantModelsAndUtils.optCleanString(r, "body") + " "
                        + ShabramantModelsAndUtils.optCleanString(r, "location") + " "
                        + ShabramantModelsAndUtils.optCleanString(r, "status") + " "
                        + ShabramantModelsAndUtils.optCleanString(r, "adminNote")).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            filteredReports.add(r);
        }

        TextView tvSummary = new TextView(activity);
        tvSummary.setText("إجمالي البلاغات المعروضة: " + filteredReports.size() + " من أصل " + cachedAdminReports.size());
        tvSummary.setTextSize(12f);
        tvSummary.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvSummary.setPadding(dp(4), 0, dp(4), dp(8));
        box.addView(tvSummary);

        if (filteredReports.isEmpty()) {
            TextView tv = new TextView(activity);
            tv.setText("لا توجد بلاغات مطابقة للبحث «" + adminReportSearch + "».");
            tv.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, dp(24), 0, dp(24));
            box.addView(tv);
            return;
        }

        boolean nightRep = ShabramantModelsAndUtils.isNightMode(activity);
        for (JSONObject r : filteredReports) {
            String id = ShabramantModelsAndUtils.optCleanString(r, "id");
            String title = ShabramantModelsAndUtils.firstNonEmpty(
                    ShabramantModelsAndUtils.optCleanString(r, "title"),
                    ShabramantModelsAndUtils.optCleanString(r, "type"), "بلاغ مواطن");
            String type = ShabramantModelsAndUtils.optCleanString(r, "type");
            String details = ShabramantModelsAndUtils.firstNonEmpty(
                    ShabramantModelsAndUtils.optCleanString(r, "details"),
                    ShabramantModelsAndUtils.optCleanString(r, "body"));
            String loc = ShabramantModelsAndUtils.firstNonEmpty(
                    ShabramantModelsAndUtils.optCleanString(r, "location"),
                    ShabramantModelsAndUtils.optCleanString(r, "address"));
            String imgUrl = ShabramantModelsAndUtils.firstNonEmpty(
                    ShabramantModelsAndUtils.optCleanString(r, "imageUrl"),
                    ShabramantModelsAndUtils.optCleanString(r, "image_url"));
            String status = ShabramantModelsAndUtils.firstNonEmpty(
                    ShabramantModelsAndUtils.optCleanString(r, "status"), "open");
            String adminNote = ShabramantModelsAndUtils.optCleanString(r, "adminNote");
            boolean active = r.optBoolean("active", true);
            boolean pinned = r.optBoolean("pinned", false);

            String stLow = status.toLowerCase(Locale.ROOT);
            String stBg = "resolved".equals(stLow) ? "#DCFCE7"
                    : ("in_progress".equals(stLow) ? "#DBEAFE"
                    : ("approved".equals(stLow) ? "#E1F5EE" : "#FEF3C7"));
            String stFg = "resolved".equals(stLow) ? "#166534"
                    : ("in_progress".equals(stLow) ? "#1E40AF"
                    : ("approved".equals(stLow) ? "#0F6E56" : "#92400E"));

            MaterialCardView card = new MaterialCardView(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(12));
            card.setLayoutParams(lp);
            card.setRadius(dp(20));
            card.setCardElevation(dp(1));
            ShabramantModelsAndUtils.applyCardTheme(activity, card);
            if (pinned) {
                card.setStrokeWidth(dp(2));
                card.setStrokeColor(Color.parseColor("#EF4444"));
            } else if ("open".equals(stLow) || "pending".equals(stLow)) {
                card.setStrokeWidth(dp(1));
                card.setStrokeColor(Color.parseColor("#F59E0B"));
            }

            LinearLayout inner = new LinearLayout(activity);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(14), dp(12), dp(14), dp(12));

            LinearLayout headRow = new LinearLayout(activity);
            headRow.setOrientation(LinearLayout.HORIZONTAL);
            headRow.setGravity(Gravity.CENTER_VERTICAL);

            if (!imgUrl.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                MaterialCardView thumbCard = new MaterialCardView(activity);
                LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(dp(56), dp(56));
                thLp.setMarginEnd(dp(11));
                thumbCard.setLayoutParams(thLp);
                thumbCard.setRadius(dp(14));
                thumbCard.setCardElevation(0f);
                thumbCard.setCardBackgroundColor(Color.parseColor(nightRep ? "#1E293B" : "#F1F5F9"));
                ImageView ivThumb = new ImageView(activity);
                ivThumb.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumbCard.addView(ivThumb);
                Glide.with(activity).load(imgUrl).centerCrop().into(ivThumb);
                thumbCard.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                        activity, title, loc.isEmpty() ? details : loc,
                        ShabramantDynamicHelper.reportStatusLabelAr(status), imgUrl, false, null, null));
                headRow.addView(thumbCard);
            }

            LinearLayout headCol = new LinearLayout(activity);
            headCol.setOrientation(LinearLayout.VERTICAL);
            headCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            HorizontalScrollView bSc = new HorizontalScrollView(activity);
            bSc.setHorizontalScrollBarEnabled(false);
            LinearLayout badges = new LinearLayout(activity);
            badges.setOrientation(LinearLayout.HORIZONTAL);
            badges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity, ShabramantDynamicHelper.reportStatusLabelAr(status), stBg, stFg));
            if (!type.isEmpty()) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, type, "#E5E7EB", "#1F2937"));
            }
            if (pinned) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "عاجل 🔴", "#FEE2E2", "#991B1B"));
            }
            if (!active) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مخفي", "#F1F5F9", "#475569"));
            }
            bSc.addView(badges);
            headCol.addView(bSc);

            TextView tvTitle = new TextView(activity);
            tvTitle.setPadding(0, dp(5), 0, 0);
            tvTitle.setText(title);
            tvTitle.setTypeface(null, Typeface.BOLD);
            tvTitle.setTextSize(15f);
            tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            headCol.addView(tvTitle);

            headRow.addView(headCol);
            inner.addView(headRow);

            if (!details.isEmpty()) {
                TextView tvBody = new TextView(activity);
                tvBody.setPadding(0, dp(6), 0, 0);
                tvBody.setText(details);
                tvBody.setTextSize(12.5f);
                tvBody.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                inner.addView(tvBody);
            }
            if (!loc.isEmpty()) {
                TextView tvLoc = new TextView(activity);
                tvLoc.setPadding(0, dp(3), 0, 0);
                tvLoc.setText("📍 " + loc);
                tvLoc.setTextSize(12f);
                tvLoc.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                inner.addView(tvLoc);
            }
            if (!adminNote.isEmpty()) {
                TextView tvNote = new TextView(activity);
                tvNote.setPadding(0, dp(3), 0, 0);
                tvNote.setText("💬 رد الإدارة: " + adminNote);
                tvNote.setTextSize(12f);
                tvNote.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
                inner.addView(tvNote);
            }

            HorizontalScrollView hs = new HorizontalScrollView(activity);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(10), 0, 0);

            if (!"approved".equals(stLow) || !active) {
                MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "موافقة ونشر ✓", "#DCFCE7", "#166534");
                bApp.setOnClickListener(v -> quickPatchReport(id, "approved", true));
                row.addView(bApp);
            }
            if (!"in_progress".equals(stLow) && !"resolved".equals(stLow)) {
                MaterialButton bProg = ShabramantModelsAndUtils.createActionButton(activity, "قيد المتابعة", "#DBEAFE", "#1E40AF");
                bProg.setOnClickListener(v -> quickPatchReport(id, "in_progress", true));
                row.addView(bProg);
            }
            if (!"resolved".equals(stLow)) {
                MaterialButton bRes = ShabramantModelsAndUtils.createActionButton(activity, "تم الحل ✓", "#E1F5EE", "#0F6E56");
                bRes.setOnClickListener(v -> quickPatchReport(id, "resolved", true));
                row.addView(bRes);
            }
            if (active) {
                MaterialButton bHide = ShabramantModelsAndUtils.createActionButton(activity, "إخفاء", "#FEF3C7", "#92400E");
                bHide.setOnClickListener(v -> quickPatchReport(id, "closed", false));
                row.addView(bHide);
            }
            MaterialButton bFull = ShabramantModelsAndUtils.createActionButton(activity, "تعديل كامل ✏️", "#D3E3FD", "#041E49");
            bFull.setOnClickListener(v -> showInlineEditReportDialog(r));
            row.addView(bFull);

            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف 🗑️", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> confirmDeleteReportInline(id, title));
            row.addView(bDel);

            hs.addView(row);
            inner.addView(hs);
            card.addView(inner);
            box.addView(card);
        }
    }

    private void showInlineEditReportDialog(@NonNull JSONObject r) {
        String id = ShabramantModelsAndUtils.optCleanString(r, "id");
        if (id.isEmpty()) {
            toast("تعذر تحديد معرّف البلاغ");
            return;
        }
        ScrollView sv = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        sv.addView(form);

        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "عنوان البلاغ *");
        etTitle.setText(ShabramantModelsAndUtils.firstNonEmpty(
                ShabramantModelsAndUtils.optCleanString(r, "title"),
                ShabramantModelsAndUtils.optCleanString(r, "type")));

        EditText etType = ShabramantModelsAndUtils.createInput(activity, "تصنيف البلاغ (مياه، كهرباء، طرق...)");
        etType.setText(ShabramantModelsAndUtils.optCleanString(r, "type"));

        EditText etDetails = ShabramantModelsAndUtils.createInput(activity, "تفاصيل البلاغ");
        etDetails.setMinLines(3);
        etDetails.setGravity(Gravity.TOP | Gravity.START);
        etDetails.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etDetails.setText(ShabramantModelsAndUtils.firstNonEmpty(
                ShabramantModelsAndUtils.optCleanString(r, "details"),
                ShabramantModelsAndUtils.optCleanString(r, "body")));

        EditText etLoc = ShabramantModelsAndUtils.createInput(activity, "الموقع / العنوان داخل شبرامنت");
        etLoc.setText(ShabramantModelsAndUtils.firstNonEmpty(
                ShabramantModelsAndUtils.optCleanString(r, "location"),
                ShabramantModelsAndUtils.optCleanString(r, "address")));

        EditText etNote = ShabramantModelsAndUtils.createInput(activity, "رد الإدارة الرسمي (يظهر للمواطنين)");
        etNote.setMinLines(2);
        etNote.setText(ShabramantModelsAndUtils.optCleanString(r, "adminNote"));

        String[] statusCodes = {"open", "approved", "in_progress", "resolved", "closed"};
        String[] statusLabels = {"جديد / قيد المراجعة", "معتمد ومنشور ✓", "قيد المتابعة الميدانية", "تم الحل ✓", "مغلق / مخفي"};
        Spinner spStatus = new Spinner(activity);
        spStatus.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, statusLabels));
        String curStatus = ShabramantModelsAndUtils.optCleanString(r, "status").toLowerCase(Locale.ROOT);
        for (int i = 0; i < statusCodes.length; i++) {
            if (statusCodes[i].equals(curStatus)) { spStatus.setSelection(i); break; }
        }

        CheckBox cbActive = new CheckBox(activity);
        cbActive.setText("إظهار البلاغ للجميع في التطبيق");
        cbActive.setChecked(r.optBoolean("active", true));

        CheckBox cbPinned = new CheckBox(activity);
        cbPinned.setText("تمييز كـ «عاجل ومثبت»");
        cbPinned.setChecked(r.optBoolean("pinned", false));

        form.addView(etTitle);
        form.addView(etType);
        form.addView(etDetails);
        form.addView(etLoc);
        form.addView(etNote);
        form.addView(spStatus);
        form.addView(cbActive);
        form.addView(cbPinned);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("تعديل البلاغ مباشرة ✏️")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ التعديلات ✓", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String t = etTitle.getText().toString().trim();
            String d = etDetails.getText().toString().trim();
            if (t.isEmpty() && d.isEmpty()) {
                toast("أدخل عنوان أو تفاصيل البلاغ");
                return;
            }
            JSONObject payload = new JSONObject();
            try {
                payload.put("action", "admin_save_item");
                payload.put("section", "city_reports");
                payload.put("item_id", id);
                payload.put("title", t.isEmpty() ? "بلاغ مواطن" : t);
                payload.put("type", etType.getText().toString().trim());
                payload.put("details", d);
                payload.put("body", d);
                payload.put("location", etLoc.getText().toString().trim());
                payload.put("adminNote", etNote.getText().toString().trim());
                payload.put("status", statusCodes[Math.max(0, Math.min(spStatus.getSelectedItemPosition(), statusCodes.length - 1))]);
                payload.put("active", cbActive.isChecked());
                payload.put("pinned", cbPinned.isChecked());
            } catch (JSONException e) {
                return;
            }
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            callbacks.sendBackendRequest(payload, true, new BackendCallback() {
                @Override
                public void onSuccess(JSONObject json) {
                    callbacks.captureAdminFlag(json);
                    dlg.dismiss();
                    toast("تم حفظ تعديلات البلاغ بنجاح ✓");
                    callbacks.onReloadReports();
                    loadAdminDashboardStats();
                    loadAdminReportsTab();
                }

                @Override
                public void onError(String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    private void quickPatchReport(String reportId, String newStatus, boolean newActive) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_save_item");
            payload.put("section", "city_reports");
            payload.put("item_id", reportId);
            payload.put("status", newStatus);
            payload.put("active", newActive);
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                toast("تم تحديث حالة البلاغ إلى: " + ShabramantDynamicHelper.reportStatusLabelAr(newStatus));
                callbacks.onReloadReports();
                loadAdminDashboardStats();
                loadAdminReportsTab();
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    private void confirmDeleteReportInline(String reportId, String title) {
        new AlertDialog.Builder(activity)
                .setTitle("حذف البلاغ")
                .setMessage("هل تريد حذف بلاغ «" + title + "» نهائياً؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (d, w) -> {
                    JSONObject payload = new JSONObject();
                    try {
                        payload.put("action", "admin_delete_item");
                        payload.put("section", "city_reports");
                        payload.put("item_id", reportId);
                    } catch (JSONException e) {
                        return;
                    }
                    callbacks.sendBackendRequest(payload, true, new BackendCallback() {
                        @Override
                        public void onSuccess(JSONObject json) {
                            toast("تم حذف البلاغ");
                            callbacks.onReloadReports();
                            loadAdminDashboardStats();
                            loadAdminReportsTab();
                        }

                        @Override
                        public void onError(String message) {
                            toast(message);
                        }
                    });
                })
                .show();
    }

    // ---------- تبويب 3: البورصة والتنبيهات ونداءات الدم ----------

    private void renderAdminCityHubTab() {
        if (adminBinding == null) return;
        LinearLayout box = adminBinding.llAdminContentContainer;
        box.removeAllViews();

        int mpCount = lastStatsJson != null ? lastStatsJson.optInt("marketPricesCount", -1) : -1;
        int alCount = lastStatsJson != null ? lastStatsJson.optInt("activeAlertsCount", -1) : -1;
        int blCount = lastStatsJson != null ? lastStatsJson.optInt("bloodRequestsCount", -1) : -1;

        box.addView(createAdminHubCard("المساحة الإعلانية وإعلانات الأنشطة ★", "نشر إعلانات ممولة بالصورة، مراجعة طلبات الإعلان، وتحديد تاريخ الانتهاء", "إدارة الإعلانات", "#FEF3C7", "#92400E", () -> dynamicHelper.openAdminSponsoredAds()));
        if (callbacks.hasAdminPermission("market")) {
            box.addView(createAdminHubCard(
                    "بورصة وأسعار اليوم" + (mpCount >= 0 ? " (" + mpCount + ")" : ""),
                    "إضافة وتحديث أسعار الأعلاف والحبوب والسلع اليومية في شبرامنت",
                    "إدارة البورصة", "#E1F5EE", "#0F6E56",
                    () -> dynamicHelper.openAdminMarketPrices()));
        }
        if (callbacks.hasAdminPermission("alerts")) {
            box.addView(createAdminHubCard(
                    "تنبيهات المدينة العاجلة" + (alCount >= 0 ? " (" + alCount + ")" : ""),
                    "نشر وتثبيت التنبيهات العاجلة فوق الخريطة وتحديد تاريخ انتهائها",
                    "إدارة التنبيهات", "#FEF3C7", "#92400E",
                    () -> dynamicHelper.openAdminSection("city_alerts", "تنبيهات المدينة")));
        }
        if (callbacks.hasAdminPermission("blood")) {
            box.addView(createAdminHubCard(
                    "نداءات التبرع بالدم" + (blCount >= 0 ? " (" + blCount + ")" : ""),
                    "متابعة ونشر نداءات التبرع بالدم العاجلة وتحديث حالتها",
                    "إدارة النداءات", "#FEE2E2", "#991B1B",
                    () -> dynamicHelper.openAdminSection("blood_requests", "نداءات التبرع بالدم")));
        }
        if (callbacks.hasAdminPermission("sections")) {
            box.addView(createAdminHubCard(
                    "عناصر أقسام المجتمع المخصصة",
                    "إدارة المشاركات داخل أي قسم مجتمعي إضافي تم إنشاؤه من الإعدادات",
                    "اختيار قسم", "#D3E3FD", "#041E49",
                    () -> dynamicHelper.openAdminCustomSectionsChooser()));
        }
    }

    // ---------- تبويب 4: الإعدادات والأقسام (يتطلب صلاحية config) ----------

    private void renderAdminConfigHubTab() {
        if (adminBinding == null) return;
        LinearLayout box = adminBinding.llAdminContentContainer;
        box.removeAllViews();

        box.addView(createAdminHubCard(
                "إعدادات التطبيق وموديل Gemini والإعلان",
                "تعديل اسم التطبيق، موديل الذكاء الاصطناعي، الشريط الإعلاني، وحدود الكاش",
                "فتح الإعدادات", "#0F6E56", "#FFFFFF",
                () -> dynamicHelper.openAdminSettings()));

        box.addView(createAdminHubCard(
                "أرقام الطوارئ الديناميكية",
                "إضافة أو تعديل أرقام الطوارئ الإضافية (مثل طوارئ الغاز والصيانة)",
                "إدارة الطوارئ", "#FEE2E2", "#991B1B",
                () -> dynamicHelper.openAdminEmergencyNumbers()));

        box.addView(createAdminHubCard(
                "أقسام دليل الخدمات (Services)",
                "إضافة قسم جديد أو تعديل التسميات والترتيب وإخفاء/إظهار الأقسام",
                "أقسام الخدمات", "#D3E3FD", "#041E49",
                () -> dynamicHelper.openAdminCategories("services")));

        box.addView(createAdminHubCard(
                "تصنيفات بورصة الأسعار (Market)",
                "إدارة تصنيفات البورصة مثل الأعلاف والحبوب والدواجن ومواد البناء",
                "أقسام البورصة", "#E1F5EE", "#0F6E56",
                () -> dynamicHelper.openAdminCategories("market")));

        box.addView(createAdminHubCard(
                "أنواع وتصنيفات البلاغات (مياه، كهرباء...)",
                "إضافة أو تعديل أو إخفاء أنواع بلاغات المواطنين التي تظهر في نموذج البلاغ ولوحة الإدارة",
                "أنواع البلاغات", "#DBEAFE", "#1E40AF",
                () -> dynamicHelper.openAdminReportTypes()));

        box.addView(createAdminHubCard(
                "أقسام المجتمع والمشاركات (Custom Sections)",
                "إنشاء أقسام تفاعلية جديدة والتحكم في صلاحية الإضافة والموافقة التلقائية",
                "أقسام المجتمع", "#FEF3C7", "#92400E",
                () -> dynamicHelper.openAdminCategories("sections")));
    }

    private MaterialCardView createAdminHubCard(String title, String subtitle, String btnText,
                                                String btnBgHex, String btnTextHex, Runnable onClick) {
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(lp);
        card.setRadius(dp(20));
        card.setCardElevation(dp(1));
        ShabramantModelsAndUtils.applyCardTheme(activity, card);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(13), dp(14), dp(13));

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        // أيقونة تنفيذية ملونة حسب طبيعة البطاقة
        String iconGlyph = "⚙️";
        if (title.contains("إعلان")) iconGlyph = "📢";
        else if (title.contains("بورصة") || title.contains("أسعار")) iconGlyph = "📈";
        else if (title.contains("تنبيه")) iconGlyph = "🚨";
        else if (title.contains("دم")) iconGlyph = "🩸";
        else if (title.contains("طوارئ")) iconGlyph = "☎️";
        else if (title.contains("بلاغ")) iconGlyph = "🛠️";
        else if (title.contains("خدم")) iconGlyph = "🏪";
        else if (title.contains("مجتمع")) iconGlyph = "👥";

        TextView tvIcon = new TextView(activity);
        tvIcon.setText(iconGlyph);
        tvIcon.setTextSize(19f);
        tvIcon.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        icLp.setMarginEnd(dp(12));
        tvIcon.setLayoutParams(icLp);
        GradientDrawable icBg = new GradientDrawable();
        int tintColor = Color.parseColor(btnBgHex);
        icBg.setColor(night ? Color.parseColor("#1E293B") : tintColor);
        icBg.setCornerRadius(dp(14));
        icBg.setStroke(dp(1), Color.parseColor(night ? "#334155" : "#18000000"));
        tvIcon.setBackground(icBg);
        topRow.addView(tvIcon);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setPadding(0, dp(3), 0, 0);
        tvSub.setText(subtitle);
        tvSub.setTextSize(12.2f);
        tvSub.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        textCol.addView(tvSub);

        topRow.addView(textCol);

        TextView tvArrow = new TextView(activity);
        tvArrow.setText("❮");
        tvArrow.setTextSize(16f);
        tvArrow.setTypeface(null, Typeface.BOLD);
        tvArrow.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvArrow.setPadding(dp(6), 0, 0, 0);
        topRow.addView(tvArrow);

        inner.addView(topRow);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(10), 0, 0);
        MaterialButton btn = ShabramantModelsAndUtils.createActionButton(activity, btnText + " ❮", btnBgHex, btnTextHex);
        btn.setOnClickListener(v -> onClick.run());
        btnRow.addView(btn);
        inner.addView(btnRow);

        card.addView(inner);
        card.setOnClickListener(v -> onClick.run());
        return card;
    }

    // ---------- تبويب 5: إدارة المشرفين وتعيين الصلاحيات (للمدير العام فقط) ----------

    private void loadAdminStaffTab() {
        if (!callbacks.isSuperAdmin()) {
            showTabLoading("هذه الشاشة متاحة للمدير العام فقط.");
            return;
        }
        showTabLoading("جاري تحميل قائمة المشرفين...");
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_list_staff");
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                cachedStaffList.clear();
                JSONArray arr = json.optJSONArray("staff");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String id = ShabramantModelsAndUtils.optCleanString(o, "id");
                        if (id.isEmpty()) continue;
                        Map<String, Boolean> perms = new LinkedHashMap<>();
                        JSONObject pObj = o.optJSONObject("permissions");
                        for (String[] def : PERM_DEFS) {
                            perms.put(def[0], pObj != null && pObj.optBoolean(def[0], false));
                        }
                        cachedStaffList.add(new StaffMember(
                                id,
                                ShabramantModelsAndUtils.firstNonEmpty(ShabramantModelsAndUtils.optCleanString(o, "name"), id),
                                ShabramantModelsAndUtils.optCleanString(o, "email"),
                                ShabramantModelsAndUtils.optCleanString(o, "uid"),
                                ShabramantModelsAndUtils.firstNonEmpty(ShabramantModelsAndUtils.optCleanString(o, "role"), "moderator"),
                                o.optBoolean("active", true),
                                ShabramantModelsAndUtils.optCleanString(o, "notes"),
                                perms));
                    }
                }
                if ("staff".equals(activeAdminTab)) {
                    renderAdminStaffTab();
                }
            }

            @Override
            public void onError(String message) {
                if ("staff".equals(activeAdminTab)) {
                    showTabLoading(message.isEmpty() ? "تعذر تحميل قائمة المشرفين — تأكد من تحديث index.js وfirestore.rules" : message);
                }
            }
        });
    }

    private void renderAdminStaffTab() {
        if (adminBinding == null) return;
        LinearLayout box = adminBinding.llAdminContentContainer;
        box.removeAllViews();

        MaterialButton btnAddStaff = ShabramantModelsAndUtils.createActionButton(
                activity, "+ تعيين مشرف جديد (بدون تحديث التطبيق)", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        addLp.setMargins(0, 0, 0, dp(10));
        btnAddStaff.setLayoutParams(addLp);
        btnAddStaff.setOnClickListener(v -> showStaffFormDialog(null));
        box.addView(btnAddStaff);

        MaterialButton btnBrowseUsers = ShabramantModelsAndUtils.createActionButton(
                activity, "اختيار مشرف من قائمة المسجلين بجوجل", "#D3E3FD", "#041E49");
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        brLp.setMargins(0, 0, 0, dp(10));
        btnBrowseUsers.setLayoutParams(brLp);
        btnBrowseUsers.setOnClickListener(v -> {
            activeAdminTab = "users";
            renderAdminTabsAndControls();
            loadAdminUsersTab();
        });
        box.addView(btnBrowseUsers);

        TextView tvHint = new TextView(activity);
        tvHint.setText("أضف أي مشرف عبر بريد جوجل الخاص به (أو UID)، وحدد بدقة الصلاحيات المسموحة له. فور تسجيل دخوله بجوجل في التطبيق ستظهر له لوحة الإدارة تلقائياً.");
        tvHint.setTextSize(12f);
        tvHint.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvHint.setPadding(dp(4), 0, dp(4), dp(12));
        box.addView(tvHint);

        if (cachedStaffList.isEmpty()) {
            TextView tvEmpty = new TextView(activity);
            tvEmpty.setText("لا يوجد مشرفون إضافيون حالياً.\nاضغط «تعيين مشرف جديد» لإضافة أول مشرف معك.");
            tvEmpty.setTextSize(13.5f);
            tvEmpty.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            tvEmpty.setGravity(Gravity.CENTER);
            tvEmpty.setPadding(0, dp(20), 0, dp(20));
            box.addView(tvEmpty);
            return;
        }

        for (StaffMember m : cachedStaffList) {
            MaterialCardView card = new MaterialCardView(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(10));
            card.setLayoutParams(lp);
            card.setRadius(dp(16));
            card.setCardElevation(dp(1));
            ShabramantModelsAndUtils.applyCardTheme(activity, card);

            LinearLayout inner = new LinearLayout(activity);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(14), dp(12), dp(14), dp(12));

            LinearLayout badges = new LinearLayout(activity);
            badges.setOrientation(LinearLayout.HORIZONTAL);
            boolean isSuper = "super_admin".equals(m.role);
            badges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity,
                    isSuper ? "مدير عام ★" : "مشرف",
                    isSuper ? "#E1F5EE" : "#D3E3FD",
                    isSuper ? "#0F6E56" : "#041E49"));
            badges.addView(ShabramantModelsAndUtils.createBadgeView(
                    activity,
                    m.active ? "نشط" : "موقوف",
                    m.active ? "#DCFCE7" : "#FEE2E2",
                    m.active ? "#166534" : "#991B1B"));
            inner.addView(badges);

            TextView tvName = new TextView(activity);
            tvName.setPadding(0, dp(6), 0, 0);
            tvName.setText(m.name);
            tvName.setTypeface(null, Typeface.BOLD);
            tvName.setTextSize(15f);
            tvName.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            inner.addView(tvName);

            String contact = !m.email.isEmpty() ? m.email : m.id;
            if (!m.uid.isEmpty() && !m.uid.equals(contact)) {
                contact += " • UID: " + m.uid;
            }
            TextView tvContact = new TextView(activity);
            tvContact.setPadding(0, dp(2), 0, 0);
            tvContact.setText(contact);
            tvContact.setTextSize(12f);
            tvContact.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            inner.addView(tvContact);

            if (!m.notes.isEmpty()) {
                TextView tvNotes = new TextView(activity);
                tvNotes.setPadding(0, dp(2), 0, 0);
                tvNotes.setText("ملاحظة: " + m.notes);
                tvNotes.setTextSize(12f);
                tvNotes.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                inner.addView(tvNotes);
            }

            // شارات الصلاحيات المفعّلة
            HorizontalScrollView pScroll = new HorizontalScrollView(activity);
            pScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout pRow = new LinearLayout(activity);
            pRow.setOrientation(LinearLayout.HORIZONTAL);
            pRow.setPadding(0, dp(6), 0, 0);
            if (isSuper) {
                pRow.addView(ShabramantModelsAndUtils.createBadgeView(activity, "كافة الصلاحيات", "#DCFCE7", "#166534"));
            } else {
                for (String[] def : PERM_DEFS) {
                    if (Boolean.TRUE.equals(m.permissions.get(def[0]))) {
                        pRow.addView(ShabramantModelsAndUtils.createBadgeView(activity, def[1], "#E5E7EB", "#1F2937"));
                    }
                }
            }
            if (pRow.getChildCount() > 0) {
                pScroll.addView(pRow);
                inner.addView(pScroll);
            }

            HorizontalScrollView hs = new HorizontalScrollView(activity);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout actRow = new LinearLayout(activity);
            actRow.setOrientation(LinearLayout.HORIZONTAL);
            actRow.setPadding(0, dp(10), 0, 0);

            MaterialButton bEdit = ShabramantModelsAndUtils.createActionButton(activity, "تعديل الصلاحيات", "#D3E3FD", "#041E49");
            bEdit.setOnClickListener(v -> showStaffFormDialog(m));
            actRow.addView(bEdit);

            MaterialButton bToggle = ShabramantModelsAndUtils.createActionButton(
                    activity,
                    m.active ? "إيقاف مؤقت" : "إعادة التفعيل",
                    m.active ? "#FEF3C7" : "#DCFCE7",
                    m.active ? "#92400E" : "#166534");
            bToggle.setOnClickListener(v -> toggleStaffActive(m, !m.active));
            actRow.addView(bToggle);

            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "سحب الصلاحية", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> confirmDeleteStaff(m));
            actRow.addView(bDel);

            hs.addView(actRow);
            inner.addView(hs);
            card.addView(inner);
            box.addView(card);
        }
    }

    // ---------- تبويب 4.5: المستخدمون المسجلون بجوجل + ترقية لمشرف بضغطة زر ----------

    private void loadAdminUsersTab() {
        if (!callbacks.isSuperAdmin()) {
            showTabLoading("هذه القائمة متاحة للمدير العام فقط.");
            return;
        }
        showTabLoading("جاري تحميل المستخدمين المسجلين بجوجل...");
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_list_users");
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                cachedUsersList.clear();
                JSONArray arr = json.optJSONArray("users");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String uid = ShabramantModelsAndUtils.optCleanString(o, "uid");
                        if (uid.isEmpty()) continue;
                        cachedUsersList.add(new RegisteredUser(
                                uid,
                                ShabramantModelsAndUtils.firstNonEmpty(
                                        ShabramantModelsAndUtils.optCleanString(o, "displayName"),
                                        ShabramantModelsAndUtils.optCleanString(o, "email"),
                                        uid),
                                ShabramantModelsAndUtils.optCleanString(o, "email"),
                                ShabramantModelsAndUtils.optCleanString(o, "photoUrl"),
                                ShabramantModelsAndUtils.optCleanString(o, "lastSeenAt"),
                                o.optBoolean("isAdmin", false),
                                o.optBoolean("isSuperAdmin", false),
                                o.optBoolean("isMainSuperAdmin", false),
                                ShabramantModelsAndUtils.optCleanString(o, "adminDocId")));
                    }
                }
                if ("users".equals(activeAdminTab)) {
                    renderFilteredAdminUsers();
                }
                loadUserProfilesVerificationOverlay();
            }

            @Override
            public void onError(String message) {
                if ("users".equals(activeAdminTab)) {
                    showTabLoading(message.isEmpty()
                            ? "تعذر تحميل المستخدمين — تأكد من نشر index_v6.js وfirestore_rules_v6.txt"
                            : message);
                }
            }
        });
    }

    private void loadUserProfilesVerificationOverlay() {
        try {
            FirebaseFirestore.getInstance()
                    .collection(ShabramantSocialProfileHelper.COL_USER_PROFILES)
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (activity.isFinishing() || activity.isDestroyed() || snap == null) return;
                        cachedUserProfilesMap.clear();
                        for (com.google.firebase.firestore.DocumentSnapshot d : snap.getDocuments()) {
                            Map<String, Object> data = d.getData();
                            if (data != null) {
                                cachedUserProfilesMap.put(d.getId(), ShabramantCommunityCoreHelper.mapToJson(data));
                            }
                        }
                        if ("users".equals(activeAdminTab) && adminDashboardDialog != null && adminDashboardDialog.isShowing()) {
                            renderFilteredAdminUsers();
                        }
                    });
        } catch (Throwable ignored) {}
    }

    private void toggleUserVerified(@NonNull RegisteredUser u, boolean nextVerified) {
        JSONObject base = cachedUserProfilesMap.get(u.uid);
        JSONObject updated = new JSONObject();
        if (base != null) {
            try { updated = new JSONObject(base.toString()); } catch (Exception ignored) {}
        }
        ShabramantCommunityCoreHelper.putSafe(updated, "uid", u.uid);
        if (updated.optString("displayName").isEmpty()) {
            ShabramantCommunityCoreHelper.putSafe(updated, "displayName", u.displayName);
        }
        if (updated.optString("photoUrl").isEmpty() && !u.photoUrl.isEmpty()) {
            ShabramantCommunityCoreHelper.putSafe(updated, "photoUrl", u.photoUrl);
        }
        ShabramantCommunityCoreHelper.putSafe(updated, "verifiedMember", nextVerified);
        if (nextVerified) {
            ShabramantCommunityCoreHelper.putSafe(updated, "verificationRequested", false);
        }
        ShabramantCommunityCoreHelper.putSafe(updated, "updatedAtMs", System.currentTimeMillis());

        cachedUserProfilesMap.put(u.uid, updated);
        ShabramantCommunityCoreHelper.upsertDocInCloud(
                ShabramantSocialProfileHelper.COL_USER_PROFILES, u.uid, updated);
        toast(nextVerified ? ("تم توثيق حساب «" + u.displayName + "» بنجاح ✓") : ("تم إلغاء توثيق «" + u.displayName + "»"));
        renderFilteredAdminUsers();
    }

    private void renderFilteredAdminUsers() {
        if (adminBinding == null) return;
        LinearLayout box = adminBinding.llAdminContentContainer;
        box.removeAllViews();

        String q = adminUserSearch.toLowerCase(Locale.ROOT);
        int verifiedCount = 0;
        int reqCount = 0;
        List<RegisteredUser> filtered = new ArrayList<>();
        for (RegisteredUser u : cachedUsersList) {
            JSONObject prof = cachedUserProfilesMap.get(u.uid);
            boolean isVer = u.isAdmin || (prof != null && prof.optBoolean("verifiedMember", false))
                    || ShabramantCommunityCoreHelper.isVerifiedBusinessOwnerUid(u.uid);
            boolean hasReq = !isVer && prof != null && prof.optBoolean("verificationRequested", false);
            if (isVer) verifiedCount++;
            if (hasReq) reqCount++;
            if (!q.isEmpty()) {
                String hay = (u.displayName + " " + u.email + " " + u.uid
                        + (prof != null ? (" " + prof.optString("verificationPhone") + " " + prof.optString("neighborhood")) : ""))
                        .toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            filtered.add(u);
        }

        // ترتيب طلبات التوثيق الجديدة في الأعلى ليراها المدير العام فوراً
        java.util.Collections.sort(filtered, (a, b) -> {
            JSONObject pa = cachedUserProfilesMap.get(a.uid);
            JSONObject pb = cachedUserProfilesMap.get(b.uid);
            boolean ra = !a.isAdmin && pa != null && pa.optBoolean("verificationRequested", false) && !pa.optBoolean("verifiedMember", false);
            boolean rb = !b.isAdmin && pb != null && pb.optBoolean("verificationRequested", false) && !pb.optBoolean("verifiedMember", false);
            if (ra != rb) return ra ? -1 : 1;
            return 0;
        });

        TextView tvSummary = new TextView(activity);
        tvSummary.setText("المسجلون: " + cachedUsersList.size()
                + " • الموثّقون: " + verifiedCount
                + (reqCount > 0 ? (" • 🔔 طلبات توثيق جديدة: " + reqCount) : " • لا توجد طلبات توثيق معلقة"));
        tvSummary.setTextSize(12f);
        tvSummary.setTypeface(null, reqCount > 0 ? Typeface.BOLD : Typeface.NORMAL);
        tvSummary.setTextColor(reqCount > 0 ? Color.parseColor("#B45309") : ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvSummary.setPadding(dp(4), 0, dp(4), dp(10));
        box.addView(tvSummary);

        if (filtered.isEmpty()) {
            TextView tvEmpty = new TextView(activity);
            tvEmpty.setText(q.isEmpty()
                    ? "لا يوجد مستخدمون مسجلون بجوجل بعد — سيظهر كل مستخدم هنا فور تسجيل دخوله بجوجل."
                    : "لا توجد نتائج مطابقة للبحث «" + adminUserSearch + "».");
            tvEmpty.setTextSize(13.5f);
            tvEmpty.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            tvEmpty.setGravity(Gravity.CENTER);
            tvEmpty.setPadding(dp(12), dp(24), dp(12), dp(24));
            box.addView(tvEmpty);
            return;
        }

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        for (RegisteredUser u : filtered) {
            JSONObject prof = cachedUserProfilesMap.get(u.uid);
            boolean isMemberVerified = prof != null && prof.optBoolean("verifiedMember", false);
            boolean isVerAny = u.isAdmin || isMemberVerified
                    || ShabramantCommunityCoreHelper.isVerifiedBusinessOwnerUid(u.uid);
            boolean hasVerReq = !isVerAny && prof != null && prof.optBoolean("verificationRequested", false);
            boolean isBlocked = prof != null && prof.optBoolean("blocked", false);

            MaterialCardView card = new MaterialCardView(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(12));
            card.setLayoutParams(lp);
            card.setRadius(dp(20));
            card.setCardElevation(dp(1));
            ShabramantModelsAndUtils.applyCardTheme(activity, card);
            if (hasVerReq) {
                card.setStrokeWidth(dp(2));
                card.setStrokeColor(Color.parseColor("#F59E0B"));
            } else if (isBlocked) {
                card.setStrokeWidth(dp(1));
                card.setStrokeColor(Color.parseColor("#EF4444"));
            } else if (u.isSuperAdmin) {
                card.setStrokeWidth(dp(1));
                card.setStrokeColor(Color.parseColor("#10B981"));
            }

            LinearLayout inner = new LinearLayout(activity);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(14), dp(13), dp(14), dp(13));

            // صف الصورة + الاسم والإيميل + الشارة
            LinearLayout topRow = new LinearLayout(activity);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            MaterialCardView avatarWrap = new MaterialCardView(activity);
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(46), dp(46));
            avLp.setMarginEnd(dp(11));
            avatarWrap.setLayoutParams(avLp);
            avatarWrap.setRadius(dp(23));
            avatarWrap.setCardElevation(0f);
            avatarWrap.setCardBackgroundColor(Color.parseColor(night ? "#1E3A5F" : "#D3E3FD"));
            if (isVerAny) {
                avatarWrap.setStrokeWidth(dp(2));
                avatarWrap.setStrokeColor(Color.parseColor(u.isSuperAdmin ? "#10B981" : "#3B82F6"));
            }

            if (!u.photoUrl.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                ImageView iv = new ImageView(activity);
                iv.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                avatarWrap.addView(iv);
                Glide.with(activity).load(u.photoUrl).circleCrop().into(iv);
                avatarWrap.setOnClickListener(v -> ShabramantLuxuryMediaUi.showCinematicPhotoViewer(
                        activity, u.displayName, u.email,
                        u.isSuperAdmin ? "مدير عام ★" : (isVerAny ? "حساب موثّق ✓" : null),
                        u.photoUrl, false, null, null));
            } else {
                TextView tvInit = new TextView(activity);
                tvInit.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                tvInit.setGravity(Gravity.CENTER);
                String initial = u.displayName.isEmpty() ? "U" : u.displayName.substring(0, 1).toUpperCase(Locale.ROOT);
                tvInit.setText(initial);
                tvInit.setTypeface(null, Typeface.BOLD);
                tvInit.setTextSize(17f);
                tvInit.setTextColor(Color.parseColor(night ? "#8AB4F8" : "#1A73E8"));
                avatarWrap.addView(tvInit);
            }
            topRow.addView(avatarWrap);

            LinearLayout infoCol = new LinearLayout(activity);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvName = new TextView(activity);
            tvName.setText(u.displayName);
            tvName.setTypeface(null, Typeface.BOLD);
            tvName.setTextSize(15f);
            tvName.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            infoCol.addView(tvName);

            if (!u.email.isEmpty()) {
                TextView tvEmail = new TextView(activity);
                tvEmail.setText(u.email);
                tvEmail.setTextSize(12f);
                tvEmail.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                infoCol.addView(tvEmail);
            }

            if (hasVerReq && prof != null) {
                String vPhone = prof.optString("verificationPhone");
                String vNote = prof.optString("verificationNote");
                TextView tvReqInfo = new TextView(activity);
                tvReqInfo.setText("بيانات طلب التوثيق: " + vPhone + (vNote.isEmpty() ? "" : " • " + vNote));
                tvReqInfo.setTextSize(11.5f);
                tvReqInfo.setTypeface(null, Typeface.BOLD);
                tvReqInfo.setTextColor(Color.parseColor("#B45309"));
                tvReqInfo.setPadding(0, dp(2), 0, 0);
                infoCol.addView(tvReqInfo);
            }

            String lastSeen = ShabramantDynamicHelper.formatReportFriendlyDate(u.lastSeenAt);
            if (!lastSeen.isEmpty()) {
                TextView tvSeen = new TextView(activity);
                tvSeen.setText("آخر ظهور: " + lastSeen);
                tvSeen.setTextSize(11f);
                tvSeen.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                infoCol.addView(tvSeen);
            }
            topRow.addView(infoCol);
            inner.addView(topRow);

            // شارة الحالة
            HorizontalScrollView bScroll = new HorizontalScrollView(activity);
            bScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout badges = new LinearLayout(activity);
            badges.setOrientation(LinearLayout.HORIZONTAL);
            badges.setPadding(0, dp(8), 0, 0);
            bScroll.addView(badges);
            if (u.isSuperAdmin) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مدير عام ★", "#E1F5EE", "#0F6E56"));
            } else if (u.isAdmin) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مشرف نشط ✓", "#DCFCE7", "#166534"));
            } else if (isVerAny) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "حساب موثّق ✓", "#DBEAFE", "#1D4ED8"));
            } else if (hasVerReq) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "طلب توثيق جديد 🔔", "#FEF3C7", "#92400E"));
            } else {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "غير موثّق للنشر", "#E5E7EB", "#1F2937"));
            }
            if (isBlocked) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مجمّد إدارياً", "#FEE2E2", "#991B1B"));
            }
            inner.addView(bScroll);

            // أزرار التحكم
            HorizontalScrollView hs = new HorizontalScrollView(activity);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout actRow = new LinearLayout(activity);
            actRow.setOrientation(LinearLayout.HORIZONTAL);
            actRow.setPadding(0, dp(8), 0, 0);

            if (!u.isAdmin) {
                boolean nextVer = !isMemberVerified;
                MaterialButton bVer = ShabramantModelsAndUtils.createActionButton(
                        activity,
                        nextVer ? "توثيق العضو ✓" : "إلغاء التوثيق",
                        nextVer ? "#1D4ED8" : "#FEE2E2",
                        nextVer ? "#FFFFFF" : "#991B1B");
                bVer.setOnClickListener(v -> toggleUserVerified(u, nextVer));
                actRow.addView(bVer);
            }

            if (!u.isMainSuperAdmin) {
                if (!u.isAdmin) {
                    MaterialButton bPromote = ShabramantModelsAndUtils.createActionButton(
                            activity, "ترقية لمشرف ★", "#0F6E56", "#FFFFFF");
                    bPromote.setOnClickListener(v -> showStaffFormDialog(null, u));
                    actRow.addView(bPromote);
                } else {
                    MaterialButton bManage = ShabramantModelsAndUtils.createActionButton(
                            activity, "إدارة صلاحياته", "#D3E3FD", "#041E49");
                    bManage.setOnClickListener(v -> {
                        activeAdminTab = "staff";
                        renderAdminTabsAndControls();
                        loadAdminStaffTab();
                    });
                    actRow.addView(bManage);
                }
            }

            MaterialButton bProf = ShabramantModelsAndUtils.createActionButton(
                    activity, "البروفايل 🪪", "#E1F5EE", "#0F6E56");
            bProf.setOnClickListener(v -> callbacks.onOpenUserPublicProfile(u.uid, u.displayName, u.photoUrl));
            actRow.addView(bProf);

            MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(
                    activity, "شات خاص 💬", "#EDE9FE", "#5B21B6");
            bChat.setOnClickListener(v -> callbacks.onStartPrivateChatWithUser(u.uid, u.displayName));
            actRow.addView(bChat);

            if (!u.isMainSuperAdmin) {
                MaterialButton bEditUser = ShabramantModelsAndUtils.createActionButton(
                        activity, "تعديل / تجميد ✏️", "#FEF3C7", "#92400E");
                bEditUser.setOnClickListener(v -> showAdminEditUserProfileDialog(u));
                actRow.addView(bEditUser);
            }

            MaterialButton bCopyUid = ShabramantModelsAndUtils.createActionButton(
                    activity, "نسخ UID", "#E5E7EB", "#1F2937");
            bCopyUid.setOnClickListener(v -> ShabramantModelsAndUtils.copyToClipboard(activity, "UID", u.uid));
            actRow.addView(bCopyUid);

            hs.addView(actRow);
            inner.addView(hs);
            card.addView(inner);
            box.addView(card);
        }
    }

    private void showAdminEditUserProfileDialog(@NonNull RegisteredUser u) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        sv.addView(form);

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "الاسم الظاهر *");
        etName.setText(u.displayName);
        EditText etProf = ShabramantModelsAndUtils.createInput(activity, "المهنة / الهوية");
        EditText etArea = ShabramantModelsAndUtils.createInput(activity, "المنطقة داخل شبرامنت");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف (اختياري)");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etBio = ShabramantModelsAndUtils.createInput(activity, "نبذة المستخدم");
        etBio.setMinLines(2);
        EditText etAdminNote = ShabramantModelsAndUtils.createInput(activity, "ملاحظة إدارية داخلية");

        CheckBox cbVerified = new CheckBox(activity);
        cbVerified.setText("حساب موثّق ✓ (يُسمح له بالنشر والتعليق ورفع الصور)");
        cbVerified.setTextColor(Color.parseColor("#1D4ED8"));

        CheckBox cbBlocked = new CheckBox(activity);
        cbBlocked.setText("تجميد حساب المستخدم إدارياً (تقييد مؤقت)");
        cbBlocked.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));

        form.addView(etName);
        form.addView(etProf);
        form.addView(etArea);
        form.addView(etPhone);
        form.addView(etBio);
        form.addView(etAdminNote);
        form.addView(cbVerified);
        form.addView(cbBlocked);

        final JSONObject[] baseProfile = {new JSONObject()};
        JSONObject preCached = cachedUserProfilesMap.get(u.uid);
        if (preCached != null) {
            baseProfile[0] = preCached;
            if (!preCached.optString("displayName").isEmpty()) etName.setText(preCached.optString("displayName"));
            etProf.setText(preCached.optString("profession"));
            etArea.setText(preCached.optString("neighborhood"));
            etPhone.setText(preCached.optString("phone"));
            etBio.setText(preCached.optString("bio"));
            etAdminNote.setText(preCached.optString("adminNote"));
            cbVerified.setChecked(preCached.optBoolean("verifiedMember", false));
            cbBlocked.setChecked(preCached.optBoolean("blocked", false));
        }

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("إدارة ملف المستخدم: " + u.displayName)
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ التعديلات ✓", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) name = u.displayName;
                    JSONObject updated = new JSONObject();
                    ShabramantCommunityCoreHelper.putSafe(updated, "uid", u.uid);
                    ShabramantCommunityCoreHelper.putSafe(updated, "displayName", name);
                    String email = ShabramantModelsAndUtils.firstNonEmpty(baseProfile[0].optString("email"), u.email);
                    if (!email.isEmpty()) ShabramantCommunityCoreHelper.putSafe(updated, "email", email);
                    ShabramantCommunityCoreHelper.putSafe(updated, "profession", etProf.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(updated, "neighborhood", etArea.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(updated, "phone", etPhone.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(updated, "bio", etBio.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(updated, "adminNote", etAdminNote.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(updated, "verifiedMember", cbVerified.isChecked());
                    ShabramantCommunityCoreHelper.putSafe(updated, "verificationRequested",
                            cbVerified.isChecked() ? false : baseProfile[0].optBoolean("verificationRequested", false));
                    if (!baseProfile[0].optString("verificationPhone").isEmpty()) {
                        ShabramantCommunityCoreHelper.putSafe(updated, "verificationPhone", baseProfile[0].optString("verificationPhone"));
                    }
                    if (!baseProfile[0].optString("verificationNote").isEmpty()) {
                        ShabramantCommunityCoreHelper.putSafe(updated, "verificationNote", baseProfile[0].optString("verificationNote"));
                    }
                    if (baseProfile[0].optLong("verificationRequestedAtMs", 0L) > 0L) {
                        ShabramantCommunityCoreHelper.putSafe(updated, "verificationRequestedAtMs", baseProfile[0].optLong("verificationRequestedAtMs", 0L));
                    }
                    ShabramantCommunityCoreHelper.putSafe(updated, "blocked", cbBlocked.isChecked());
                    ShabramantCommunityCoreHelper.putSafe(updated, "bloodType",
                            baseProfile[0].optString("bloodType", "غير محدد"));
                    ShabramantCommunityCoreHelper.putSafe(updated, "coverIdx",
                            baseProfile[0].optInt("coverIdx", 0));
                    ShabramantCommunityCoreHelper.putSafe(updated, "coverPhotoUrl",
                            baseProfile[0].optString("coverPhotoUrl"));
                    ShabramantCommunityCoreHelper.putSafe(updated, "photoUrl",
                            ShabramantModelsAndUtils.firstNonEmpty(baseProfile[0].optString("photoUrl"), u.photoUrl));
                    ShabramantCommunityCoreHelper.putSafe(updated, "updatedAtMs", System.currentTimeMillis());

                    cachedUserProfilesMap.put(u.uid, updated);
                    ShabramantCommunityCoreHelper.upsertDocInCloud(
                            ShabramantSocialProfileHelper.COL_USER_PROFILES, u.uid, updated);
                    toast(cbBlocked.isChecked()
                            ? "تم تحديث الملف وتجميد الحساب بنجاح ✓"
                            : (cbVerified.isChecked() ? "تم حفظ الملف وتوثيق الحساب بنجاح ✓" : "تم حفظ تعديلات ملف المستخدم بنجاح ✓"));
                    renderFilteredAdminUsers();
                })
                .create();
        dlg.show();

        try {
            FirebaseFirestore.getInstance()
                    .collection(ShabramantSocialProfileHelper.COL_USER_PROFILES)
                    .document(u.uid)
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (activity.isFinishing() || activity.isDestroyed() || !dlg.isShowing()
                                || doc == null || !doc.exists()) return;
                        Map<String, Object> data = doc.getData();
                        if (data == null) return;
                        JSONObject loaded = ShabramantCommunityCoreHelper.mapToJson(data);
                        baseProfile[0] = loaded;
                        String dn = loaded.optString("displayName");
                        if (!dn.isEmpty()) etName.setText(dn);
                        etProf.setText(loaded.optString("profession"));
                        etArea.setText(loaded.optString("neighborhood"));
                        etPhone.setText(loaded.optString("phone"));
                        etBio.setText(loaded.optString("bio"));
                        etAdminNote.setText(loaded.optString("adminNote"));
                        cbVerified.setChecked(loaded.optBoolean("verifiedMember", false));
                        cbBlocked.setChecked(loaded.optBoolean("blocked", false));
                    });
        } catch (Throwable ignored) {}
    }

    private void showStaffFormDialog(StaffMember existing) {
        showStaffFormDialog(existing, null);
    }

    private void showStaffFormDialog(StaffMember existing, RegisteredUser prefillUser) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(form);

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "اسم المشرف * (مثال: أحمد علي)");
        EditText etEmail = ShabramantModelsAndUtils.createInput(activity, "بريد جوجل للمشرف * (مثال: ahmed@gmail.com)");
        etEmail.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText etUid = ShabramantModelsAndUtils.createInput(activity, "معرّف Firebase UID (اختياري)");
        EditText etNotes = ShabramantModelsAndUtils.createInput(activity, "ملاحظة (مثال: مسؤول بلاغات المنطقة)");

        CheckBox cbActive = new CheckBox(activity);
        cbActive.setText("حساب المشرف نشط");
        cbActive.setChecked(existing == null || existing.active);

        CheckBox cbSuper = new CheckBox(activity);
        cbSuper.setText("ترقية لدور مدير عام (كافة الصلاحيات)");
        cbSuper.setChecked(existing != null && "super_admin".equals(existing.role));

        TextView tvPermsTitle = new TextView(activity);
        tvPermsTitle.setText("الصلاحيات الممنوحة:");
        tvPermsTitle.setTextSize(13.5f);
        tvPermsTitle.setTypeface(null, Typeface.BOLD);
        tvPermsTitle.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvPermsTitle.setPadding(0, dp(8), 0, dp(4));

        Map<String, CheckBox> permBoxes = new LinkedHashMap<>();
        for (String[] def : PERM_DEFS) {
            CheckBox cb = new CheckBox(activity);
            cb.setText(def[2]);
            boolean defaultChecked = existing != null
                    ? Boolean.TRUE.equals(existing.permissions.get(def[0]))
                    : ("businesses".equals(def[0]) || "reports".equals(def[0])
                    || "market".equals(def[0]) || "alerts".equals(def[0]) || "blood".equals(def[0]));
            cb.setChecked(defaultChecked);
            permBoxes.put(def[0], cb);
        }

        if (existing != null) {
            etName.setText(existing.name);
            etEmail.setText(existing.email);
            etUid.setText(existing.uid);
            etNotes.setText(existing.notes);
            if (!existing.email.isEmpty()) etEmail.setEnabled(false);
        } else if (prefillUser != null) {
            etName.setText(prefillUser.displayName);
            etEmail.setText(prefillUser.email);
            etUid.setText(prefillUser.uid);
        }

        cbSuper.setOnCheckedChangeListener((buttonView, isChecked) -> {
            for (CheckBox cb : permBoxes.values()) {
                if (isChecked) cb.setChecked(true);
                cb.setEnabled(!isChecked);
            }
        });
        if (cbSuper.isChecked()) {
            for (CheckBox cb : permBoxes.values()) {
                cb.setChecked(true);
                cb.setEnabled(false);
            }
        }

        form.addView(etName);
        form.addView(etEmail);
        form.addView(etUid);
        form.addView(etNotes);
        form.addView(cbActive);
        form.addView(cbSuper);
        form.addView(tvPermsTitle);
        for (CheckBox cb : permBoxes.values()) {
            form.addView(cb);
        }

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? "تعيين مشرف جديد" : "تعديل صلاحيات المشرف")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String email = etEmail.getText().toString().trim().toLowerCase(Locale.ROOT);
            String uid = etUid.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("اكتب اسم المشرف");
                etName.requestFocus();
                return;
            }
            if (existing == null && email.isEmpty() && uid.isEmpty()) {
                etEmail.setError("أدخل بريد جوجل أو معرّف UID");
                etEmail.requestFocus();
                return;
            }

            JSONObject permsObj = new JSONObject();
            JSONObject payload = new JSONObject();
            try {
                for (Map.Entry<String, CheckBox> entry : permBoxes.entrySet()) {
                    permsObj.put(entry.getKey(), cbSuper.isChecked() || entry.getValue().isChecked());
                }
                payload.put("action", "admin_save_staff");
                if (existing != null) payload.put("admin_id", existing.id);
                payload.put("name", name);
                payload.put("email", email);
                payload.put("uid", uid);
                payload.put("role", cbSuper.isChecked() ? "super_admin" : "moderator");
                payload.put("active", cbActive.isChecked());
                payload.put("notes", etNotes.getText().toString().trim());
                payload.put("permissions", permsObj);
            } catch (JSONException e) {
                toast("تعذر تجهيز البيانات");
                return;
            }

            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            callbacks.sendBackendRequest(payload, true, new BackendCallback() {
                @Override
                public void onSuccess(JSONObject json) {
                    dlg.dismiss();
                    toast(json.optString("reply_ar", "تم حفظ بيانات المشرف بنجاح ✓"));
                    loadAdminDashboardStats();
                    if ("users".equals(activeAdminTab)) {
                        loadAdminUsersTab();
                    } else {
                        loadAdminStaffTab();
                    }
                }

                @Override
                public void onError(String message) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    private void toggleStaffActive(StaffMember m, boolean nextActive) {
        JSONObject permsObj = new JSONObject();
        JSONObject payload = new JSONObject();
        try {
            for (String[] def : PERM_DEFS) {
                permsObj.put(def[0], Boolean.TRUE.equals(m.permissions.get(def[0])));
            }
            payload.put("action", "admin_save_staff");
            payload.put("admin_id", m.id);
            payload.put("name", m.name);
            payload.put("email", m.email);
            payload.put("uid", m.uid);
            payload.put("role", m.role);
            payload.put("active", nextActive);
            payload.put("notes", m.notes);
            payload.put("permissions", permsObj);
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                toast(nextActive ? "تم إعادة تفعيل المشرف ✓" : "تم إيقاف صلاحية المشرف مؤقتاً");
                loadAdminDashboardStats();
                loadAdminStaffTab();
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    private void confirmDeleteStaff(StaffMember m) {
        new AlertDialog.Builder(activity)
                .setTitle("سحب الصلاحية نهائياً")
                .setMessage("هل تريد إزالة المشرف «" + m.name + "» وسحب كافة صلاحياته فوراً؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("سحب وحذف", (d, w) -> {
                    JSONObject payload = new JSONObject();
                    try {
                        payload.put("action", "admin_delete_staff");
                        payload.put("admin_id", m.id);
                    } catch (JSONException e) {
                        return;
                    }
                    callbacks.sendBackendRequest(payload, true, new BackendCallback() {
                        @Override
                        public void onSuccess(JSONObject json) {
                            toast(json.optString("reply_ar", "تم سحب الصلاحية بنجاح"));
                            loadAdminDashboardStats();
                            loadAdminStaffTab();
                        }

                        @Override
                        public void onError(String message) {
                            toast(message);
                        }
                    });
                })
                .show();
    }

    // ==================== رفع وضغط الصور من المعرض (الشعار والغلاف) ====================

    private void uploadSelectedImage(Uri uri, String imageType, EditText targetInput,
                                     ImageView targetPreview, TextView targetStatus,
                                     MaterialButton pickBtn, String fallbackUrl) {
        activeImageUploads++;
        setDialogSaveEnabled(false);
        if (pickBtn != null) pickBtn.setEnabled(false);
        if (targetStatus != null) {
            targetStatus.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            targetStatus.setText("جاري ضغط ورفع الصورة للسيرفر...");
        }
        if (targetPreview != null && !activity.isFinishing() && !activity.isDestroyed()) {
            Glide.with(activity).load(uri).centerCrop().into(targetPreview);
        }

        new Thread(() -> {
            int maxDim = "logo".equals(imageType) ? 512 : ("product".equals(imageType) ? 900 : 1280);
            String base64 = compressImageToBase64(uri, maxDim, 80);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    activeImageUploads = 0;
                    return;
                }
                if (base64 == null || base64.isEmpty()) {
                    finishUploadUi(pickBtn);
                    restorePreview(targetPreview, fallbackUrl);
                    if (targetStatus != null) {
                        targetStatus.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
                        targetStatus.setText("فشل: تعذر قراءة أو ضغط الصورة المختارة");
                    }
                    return;
                }

                JSONObject payload = new JSONObject();
                try {
                    payload.put("action", "upload_image");
                    payload.put("image_type", "logo".equals(imageType) ? "logo" : "cover");
                    payload.put("mime_type", "image/jpeg");
                    payload.put("image_base64", base64);
                } catch (JSONException e) {
                    finishUploadUi(pickBtn);
                    restorePreview(targetPreview, fallbackUrl);
                    if (targetStatus != null) {
                        targetStatus.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
                        targetStatus.setText("فشل: تعذر تجهيز بيانات الصورة");
                    }
                    return;
                }

                callbacks.sendBackendRequest(payload, true, new BackendCallback() {
                    @Override
                    public void onSuccess(JSONObject json) {
                        finishUploadUi(pickBtn);
                        String uploadedUrl = ShabramantModelsAndUtils.firstNonEmpty(
                                ShabramantModelsAndUtils.optCleanString(json, "url"),
                                ShabramantModelsAndUtils.optCleanString(json, "image_url"),
                                ShabramantModelsAndUtils.optCleanString(json, "imageUrl"));
                        if (uploadedUrl.isEmpty()) {
                            restorePreview(targetPreview, fallbackUrl);
                            String serverReply = ShabramantModelsAndUtils.optCleanString(json, "reply_ar");
                            if (targetStatus != null) {
                                targetStatus.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
                                targetStatus.setText(serverReply.isEmpty()
                                        ? "السيرفر رد لكن لم يعد رابط الصورة (راجع تفعيل upload_image و ?test=diag)"
                                        : "فشل الرفع: " + serverReply);
                            }
                            return;
                        }
                        if (targetInput != null) {
                            targetInput.setText(uploadedUrl);
                        }
                        if ("product".equals(imageType)) {
                            pendingProductSavedUrl = uploadedUrl;
                        } else if ("logo".equals(imageType)) {
                            pendingLogoSavedUrl = uploadedUrl;
                        } else {
                            pendingCoverSavedUrl = uploadedUrl;
                        }
                        if (targetPreview != null && !activity.isFinishing() && !activity.isDestroyed()) {
                            targetPreview.clearColorFilter();
                            targetPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            Glide.with(activity).load(uploadedUrl).centerCrop().into(targetPreview);
                        }
                        if (targetStatus != null) {
                            targetStatus.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
                            targetStatus.setText("product".equals(imageType)
                                    ? "تم رفع صورة المنتج بنجاح ✓ — اضغط تأكيد ثم حفظ"
                                    : "تم رفع الصورة بنجاح ✓ — اضغط حفظ التعديلات");
                        }
                    }

                    @Override
                    public void onError(String message) {
                        finishUploadUi(pickBtn);
                        restorePreview(targetPreview, fallbackUrl);
                        if (targetStatus != null) {
                            targetStatus.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
                            targetStatus.setText("فشل الرفع: " + (message.isEmpty()
                                    ? "تأكد من تفعيل upload_image وإضافة Cloudinary/ImgBB"
                                    : message));
                        }
                    }
                });
            });
        }).start();
    }

    private void finishUploadUi(MaterialButton pickBtn) {
        activeImageUploads = Math.max(0, activeImageUploads - 1);
        if (pickBtn != null) pickBtn.setEnabled(true);
        setDialogSaveEnabled(activeImageUploads == 0);
    }

    private void setDialogSaveEnabled(boolean enabled) {
        if (activeBusinessFormDialog != null && activeBusinessFormDialog.isShowing()) {
            View posBtn = activeBusinessFormDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (posBtn != null) posBtn.setEnabled(enabled);
        }
        if (activeSingleProductDialog != null && activeSingleProductDialog.isShowing()) {
            View posBtn = activeSingleProductDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (posBtn != null) posBtn.setEnabled(enabled);
        }
    }

    private void restorePreview(ImageView preview, String fallbackUrl) {
        if (preview == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (fallbackUrl != null && !fallbackUrl.trim().isEmpty()) {
            preview.clearColorFilter();
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(activity).load(fallbackUrl.trim()).centerCrop().into(preview);
        } else {
            Glide.with(activity).clear(preview);
            if (preview == pendingProductPreview) {
                preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                preview.setImageResource(R.drawable.ic_add_photo);
                preview.setColorFilter(ShabramantModelsAndUtils.secondaryTextColor(activity));
            } else {
                preview.setImageDrawable(null);
            }
        }
    }

    private String compressImageToBase64(Uri uri, int maxDim, int quality) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int inSample = 1;
            while ((bounds.outWidth / inSample) > maxDim * 2
                    || (bounds.outHeight / inSample) > maxDim * 2) {
                inSample *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = inSample;
            Bitmap orig;
            try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                orig = BitmapFactory.decodeStream(in, null, decodeOpts);
            }
            if (orig == null) return null;

            int w = orig.getWidth();
            int h = orig.getHeight();
            Bitmap scaled = orig;
            if (w > maxDim || h > maxDim) {
                float ratio = Math.min((float) maxDim / w, (float) maxDim / h);
                int nw = Math.max(1, Math.round(w * ratio));
                int nh = Math.max(1, Math.round(h * ratio));
                scaled = Bitmap.createScaledBitmap(orig, nw, nh, true);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out);
            byte[] bytes = out.toByteArray();
            if (scaled != orig) scaled.recycle();
            orig.recycle();
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Throwable e) {
            return null;
        }
    }

    private void toast(String msg) {
        ShabramantModelsAndUtils.toast(activity, msg);
    }

    private int dp(int value) {
        return ShabramantModelsAndUtils.dp(activity, value);
    }
}
