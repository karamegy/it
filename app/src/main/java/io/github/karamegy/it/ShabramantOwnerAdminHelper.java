package io.github.karamegy.it;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.net.Uri;
import android.text.InputType;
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

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import io.github.karamegy.it.ShabramantModelsAndUtils.BackendCallback;
import io.github.karamegy.it.ShabramantModelsAndUtils.ProductEntry;
import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ShabramantOwnerAdminHelper {

    public interface HostCallbacks {
        boolean isSignedInWithGoogle();
        boolean isAdmin();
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
        void onShowBusinessProfile(ServiceItem item);
    }

    private final AppCompatActivity activity;
    private final ShabramantDynamicHelper dynamicHelper;
    private final HostCallbacks callbacks;

    private final List<ServiceItem> myBusinesses = new ArrayList<>();

    private String pendingImageUploadType = "logo";
    private EditText pendingLogoUrlInput;
    private EditText pendingCoverUrlInput;
    private ImageView pendingLogoPreview;
    private ImageView pendingCoverPreview;
    private TextView pendingLogoStatus;
    private TextView pendingCoverStatus;
    private MaterialButton pendingPickLogoBtn;
    private MaterialButton pendingPickCoverBtn;
    private String pendingLogoSavedUrl = "";
    private String pendingCoverSavedUrl = "";
    private AlertDialog activeBusinessFormDialog;
    private int activeImageUploads = 0;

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
        boolean isLogo = "logo".equals(pendingImageUploadType);
        EditText targetInput = isLogo ? pendingLogoUrlInput : pendingCoverUrlInput;
        ImageView targetPreview = isLogo ? pendingLogoPreview : pendingCoverPreview;
        TextView targetStatus = isLogo ? pendingLogoStatus : pendingCoverStatus;
        MaterialButton pickBtn = isLogo ? pendingPickLogoBtn : pendingPickCoverBtn;
        String fallbackUrl = isLogo ? pendingLogoSavedUrl : pendingCoverSavedUrl;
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

        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(8));
        scroll.addView(box);

        AlertDialog[] holder = new AlertDialog[1];
        final boolean isAdmin = callbacks.isAdmin();

        if (myBusinesses.isEmpty()) {
            TextView tvEmpty = new TextView(activity);
            tvEmpty.setText("لم تقم بتسجيل أي نشاط تجاري بعد بحسابك.\nسجّل محلك أو عيادتك الآن مع المنتجات والأسعار والمواعيد وموقعك.");
            tvEmpty.setTextSize(14f);
            tvEmpty.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            tvEmpty.setPadding(0, dp(6), 0, dp(14));
            box.addView(tvEmpty);
        } else {
            for (ServiceItem biz : myBusinesses) {
                MaterialCardView card = new MaterialCardView(activity);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, dp(12));
                card.setLayoutParams(lp);
                card.setRadius(dp(14));
                card.setCardElevation(dp(1));
                ShabramantModelsAndUtils.applyCardTheme(activity, card);

                LinearLayout inner = new LinearLayout(activity);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(12), dp(12), dp(12), dp(12));

                TextView tvName = new TextView(activity);
                tvName.setText(biz.name + " • " + callbacks.getCategoryLabel(biz.category));
                tvName.setTextSize(15f);
                tvName.setTypeface(null, Typeface.BOLD);
                tvName.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                inner.addView(tvName);

                LinearLayout badges = new LinearLayout(activity);
                badges.setOrientation(LinearLayout.HORIZONTAL);
                badges.setPadding(0, dp(6), 0, dp(4));
                if (biz.verified) {
                    badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موثق ✓", "#DCFCE7", "#166534"));
                }
                if ("approved".equals(biz.status)) {
                    badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "معتمد ومنشور", "#E1F5EE", "#0F6E56"));
                } else if ("pending".equals(biz.status)) {
                    badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "قيد المراجعة", "#FEF3C7", "#92400E"));
                } else if ("rejected".equals(biz.status)) {
                    badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مرفوض", "#FEE2E2", "#991B1B"));
                } else {
                    badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موقوف مؤقتاً", "#FEE2E2", "#991B1B"));
                }
                if (biz.isOpen != null) {
                    badges.addView(biz.isOpen
                            ? ShabramantModelsAndUtils.createBadgeView(activity, "مفتوح", "#E1F5EE", "#0F6E56")
                            : ShabramantModelsAndUtils.createBadgeView(activity, "مغلق", "#FEE2E2", "#991B1B"));
                }
                inner.addView(badges);

                boolean canToggle = isAdmin || ("approved".equals(biz.status) && biz.verified);
                boolean canEdit = isAdmin
                        || ("approved".equals(biz.status) && biz.verified)
                        || "rejected".equals(biz.status);
                String lockMsg = isAdmin ? "" : getOwnerEditLockMessage(biz);

                if (!biz.rejectionReason.isEmpty()
                        && !"approved".equals(biz.status)
                        && !"rejected".equals(biz.status)) {
                    TextView tvReason = new TextView(activity);
                    tvReason.setText("ملاحظة الإدارة: " + biz.rejectionReason);
                    tvReason.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
                    tvReason.setTextSize(12.5f);
                    inner.addView(tvReason);
                }

                if (!lockMsg.isEmpty()) {
                    TextView tvLock = new TextView(activity);
                    tvLock.setText(lockMsg);
                    tvLock.setTextColor("rejected".equals(biz.status) || "suspended".equals(biz.status)
                            ? ShabramantModelsAndUtils.dangerTextColor(activity)
                            : ShabramantModelsAndUtils.warningTextColor(activity));
                    tvLock.setTextSize(12f);
                    tvLock.setPadding(0, dp(2), 0, dp(2));
                    inner.addView(tvLock);
                }

                HorizontalScrollView hs = new HorizontalScrollView(activity);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout actions = new LinearLayout(activity);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                actions.setPadding(0, dp(8), 0, 0);

                boolean nextOpen = !Boolean.TRUE.equals(biz.isOpen);
                MaterialButton btnToggle;
                if (canToggle) {
                    btnToggle = ShabramantModelsAndUtils.createActionButton(
                            activity,
                            nextOpen ? "جعله مفتوح الآن" : "جعله مغلق مؤقتاً",
                            nextOpen ? "#DCFCE7" : "#FEE2E2",
                            nextOpen ? "#166534" : "#991B1B");
                    btnToggle.setOnClickListener(v -> toggleBusinessOpen(biz, nextOpen, holder[0]));
                } else {
                    btnToggle = ShabramantModelsAndUtils.createActionButton(activity, "مفتوح/مغلق (مقفول)", "#E5E7EB", "#6B7280");
                    btnToggle.setEnabled(false);
                    btnToggle.setAlpha(0.8f);
                }
                actions.addView(btnToggle);

                MaterialButton btnEdit;
                if (canEdit) {
                    String editLabel = "rejected".equals(biz.status) ? "تعديل وإعادة إرسال" : "تعديل البيانات";
                    btnEdit = ShabramantModelsAndUtils.createActionButton(activity, editLabel, "#D3E3FD", "#041E49");
                    btnEdit.setOnClickListener(v -> {
                        if (holder[0] != null) holder[0].dismiss();
                        showBusinessFormDialog(biz);
                    });
                } else {
                    btnEdit = ShabramantModelsAndUtils.createActionButton(activity, "تعديل (مقفول)", "#E5E7EB", "#6B7280");
                    btnEdit.setEnabled(false);
                    btnEdit.setAlpha(0.8f);
                }
                actions.addView(btnEdit);

                MaterialButton btnPreview = ShabramantModelsAndUtils.createActionButton(activity, "معاينة", "#E1F5EE", "#0F6E56");
                btnPreview.setOnClickListener(v -> callbacks.onShowBusinessProfile(biz));
                actions.addView(btnPreview);

                hs.addView(actions);
                inner.addView(hs);
                card.addView(inner);
                box.addView(card);
            }
        }

        holder[0] = new AlertDialog.Builder(activity)
                .setTitle("نشاطي التجاري وبروفايلي")
                .setView(scroll)
                .setNegativeButton("إغلاق", null)
                .setPositiveButton("تسجيل نشاط جديد", (d, w) -> showBusinessFormDialog(null))
                .create();
        holder[0].show();
    }

    private void toggleBusinessOpen(ServiceItem biz, boolean newOpenState, AlertDialog parentDialog) {
        if (!callbacks.isAdmin()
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

        if (existing != null && !callbacks.isAdmin()) {
            boolean isRejected = "rejected".equals(existing.status);
            boolean isApprovedVerified = "approved".equals(existing.status) && existing.verified;
            if (!isRejected && !isApprovedVerified) {
                toast(getOwnerEditLockMessage(existing));
                return;
            }
        }

        final boolean isResubmit = existing != null
                && "rejected".equals(existing.status)
                && !callbacks.isAdmin();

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

        // تعبئة البيانات في حالة التعديل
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

        // إخفاء حقول الرابط افتراضياً (الرفع من المعرض يملأها تلقائياً)
        etLogoUrl.setVisibility(View.GONE);
        etCoverUrl.setVisibility(View.GONE);
        pendingLogoSavedUrl = existing != null ? existing.logoUrl : "";
        pendingCoverSavedUrl = existing != null ? existing.coverUrl : "";

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);

        // قسم رفع ومعاينة الشعار (Logo)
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

        // قسم رفع ومعاينة الغلاف (Cover)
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

        // زر اختياري فقط لو احتجت لصق رابط جاهز بدل الرفع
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
                }

                @Override
                public void onError(String message) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    // ==================== لوحة الإدارة والتوثيق + مركز الإدارة الديناميكية ====================

    public void showAdminPanelDialog(String statusFilter) {
        if (!callbacks.isAdmin()) {
            toast("غير مصرح بالدخول للوحة الإدارة");
            return;
        }
        toast("جاري جلب قائمة (" + ShabramantModelsAndUtils.statusLabelAr(statusFilter) + ")...");
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_list_businesses");
            payload.put("filter_status", statusFilter);
        } catch (JSONException e) {
            return;
        }
        callbacks.sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                callbacks.captureAdminFlag(json);
                List<ServiceItem> items = ShabramantModelsAndUtils.parsePlacesArray(json.optJSONArray("businesses"));
                renderAdminListDialog(statusFilter, items);
            }

            @Override
            public void onError(String message) {
                toast(message.isEmpty() ? "تعذر قراءة طلبات الإدارة" : message);
            }
        });
    }

    private void renderAdminListDialog(String currentFilter, List<ServiceItem> items) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(8));
        scroll.addView(box);

        AlertDialog[] holder = new AlertDialog[1];

        // زر فتح مركز الإدارة الديناميكية الكامل
        MaterialButton btnDynamicHub = ShabramantModelsAndUtils.createActionButton(
                activity,
                "مركز الإدارة الديناميكية (الأقسام • البورصة • التنبيهات • الإعدادات)",
                "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams hubLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        hubLp.setMargins(0, 0, 0, dp(10));
        btnDynamicHub.setLayoutParams(hubLp);
        btnDynamicHub.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            dynamicHelper.showDynamicAdminHubDialog();
        });
        box.addView(btnDynamicHub);

        // أزرار تبديل الفلتر الإداري
        HorizontalScrollView fScroll = new HorizontalScrollView(activity);
        fScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout fRow = new LinearLayout(activity);
        fRow.setOrientation(LinearLayout.HORIZONTAL);
        fRow.setPadding(0, 0, 0, dp(10));
        String[] filters = {"pending", "approved", "rejected", "suspended", "all"};
        for (String f : filters) {
            boolean active = f.equals(currentFilter);
            MaterialButton b = ShabramantModelsAndUtils.createActionButton(
                    activity,
                    ShabramantModelsAndUtils.statusLabelAr(f),
                    active ? "#0F766E" : "#E5E7EB",
                    active ? "#FFFFFF" : "#1F2937");
            b.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                showAdminPanelDialog(f);
            });
            fRow.addView(b);
        }
        fScroll.addView(fRow);
        box.addView(fScroll);

        if (items.isEmpty()) {
            TextView tvEmpty = new TextView(activity);
            tvEmpty.setText("لا توجد أنشطة في قائمة «" + ShabramantModelsAndUtils.statusLabelAr(currentFilter) + "» حالياً.");
            tvEmpty.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            tvEmpty.setPadding(0, dp(12), 0, dp(12));
            box.addView(tvEmpty);
        } else {
            for (ServiceItem item : items) {
                MaterialCardView card = new MaterialCardView(activity);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, dp(10));
                card.setLayoutParams(lp);
                card.setRadius(dp(14));
                card.setCardElevation(dp(1));
                ShabramantModelsAndUtils.applyCardTheme(activity, card);

                LinearLayout inner = new LinearLayout(activity);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(12), dp(10), dp(12), dp(10));

                TextView tvTitle = new TextView(activity);
                tvTitle.setText(item.name + (item.verified ? "  ✓" : ""));
                tvTitle.setTypeface(null, Typeface.BOLD);
                tvTitle.setTextSize(15f);
                tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                inner.addView(tvTitle);

                TextView tvInfo = new TextView(activity);
                String statusSuffix = "all".equals(currentFilter)
                        ? " • " + ShabramantModelsAndUtils.statusLabelAr(item.status) : "";
                tvInfo.setText(callbacks.getCategoryLabel(item.category)
                        + statusSuffix
                        + (item.phone.isEmpty() ? "" : " • " + item.phone)
                        + (item.address.isEmpty() ? "" : "\n" + item.address));
                tvInfo.setTextSize(12.5f);
                tvInfo.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                inner.addView(tvInfo);

                if (!item.rejectionReason.isEmpty() && !"approved".equals(item.status)) {
                    TextView tvReason = new TextView(activity);
                    tvReason.setText("السبب: " + item.rejectionReason);
                    tvReason.setTextColor(ShabramantModelsAndUtils.dangerTextColor(activity));
                    tvReason.setTextSize(12f);
                    inner.addView(tvReason);
                }

                HorizontalScrollView hs = new HorizontalScrollView(activity);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(8), 0, 0);

                if (!"approved".equals(item.status)) {
                    MaterialButton bApprove = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ونشر", "#E1F5EE", "#0F6E56");
                    bApprove.setOnClickListener(v -> sendAdminReview(
                            item.id, "approve", "", true,
                            "تم اعتماد النشاط ونشره في الدليل بنجاح.",
                            currentFilter, holder[0]));
                    row.addView(bApprove);

                    MaterialButton bApproveVerify = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد + توثيق ✓", "#DCFCE7", "#166534");
                    bApproveVerify.setOnClickListener(v -> sendAdminReview(
                            item.id, "approve_verify", "", true,
                            "تم اعتماد النشاط ومنحه شارة التوثيق بنجاح ✓",
                            currentFilter, holder[0]));
                    row.addView(bApproveVerify);
                } else {
                    boolean grantVerify = !item.verified;
                    MaterialButton bToggleVerify = ShabramantModelsAndUtils.createActionButton(
                            activity,
                            grantVerify ? "منح شارة التوثيق ✓" : "إلغاء التوثيق",
                            grantVerify ? "#DCFCE7" : "#FEF3C7",
                            grantVerify ? "#166534" : "#92400E");
                    bToggleVerify.setOnClickListener(v -> sendAdminReview(
                            item.id,
                            grantVerify ? "approve_verify" : "unverify",
                            "",
                            true,
                            grantVerify ? "تم منح شارة التوثيق ✓" : "تم إزالة شارة التوثيق",
                            currentFilter,
                            holder[0]));
                    row.addView(bToggleVerify);

                    MaterialButton bSuspend = ShabramantModelsAndUtils.createActionButton(activity, "إيقاف مؤقت", "#FEE2E2", "#991B1B");
                    bSuspend.setOnClickListener(v -> sendAdminReview(
                            item.id, "suspend", "تم الإيقاف بواسطة المشرف",
                            false, null, currentFilter, holder[0]));
                    row.addView(bSuspend);
                }

                if (!"rejected".equals(item.status)) {
                    MaterialButton bReject = ShabramantModelsAndUtils.createActionButton(activity, "رفض", "#FEE2E2", "#991B1B");
                    bReject.setOnClickListener(v -> promptRejectionReason(item, currentFilter, holder[0]));
                    row.addView(bReject);
                }

                MaterialButton bEdit = ShabramantModelsAndUtils.createActionButton(activity, "تعديل", "#E5E7EB", "#1F2937");
                bEdit.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showBusinessFormDialog(item);
                });
                row.addView(bEdit);

                MaterialButton bView = ShabramantModelsAndUtils.createActionButton(activity, "معاينة", "#D3E3FD", "#041E49");
                bView.setOnClickListener(v -> callbacks.onShowBusinessProfile(item));
                row.addView(bView);

                MaterialButton bDelete = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#7F1D1D");
                bDelete.setOnClickListener(v -> dynamicHelper.confirmDeleteBusiness(
                        item.id,
                        item.name,
                        () -> {
                            if (holder[0] != null) holder[0].dismiss();
                            callbacks.onReloadServices();
                            showAdminPanelDialog(currentFilter);
                        }));
                row.addView(bDelete);

                hs.addView(row);
                inner.addView(hs);
                card.addView(inner);
                box.addView(card);
            }
        }

        holder[0] = new AlertDialog.Builder(activity)
                .setTitle("لوحة الإدارة والتوثيق (" + items.size() + ")")
                .setView(scroll)
                .setNegativeButton("إغلاق", null)
                .setPositiveButton("تحديث", (d, w) -> showAdminPanelDialog(currentFilter))
                .create();
        holder[0].show();
    }

    private void promptRejectionReason(ServiceItem item, String currentFilter, AlertDialog parentDialog) {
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
                            null,
                            currentFilter,
                            parentDialog);
                })
                .show();
    }

    private void sendAdminReview(String serviceId, String decision, String reason,
                                 boolean keepVisible, String successMsg,
                                 String currentFilter, AlertDialog parentDialog) {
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
                if (parentDialog != null) parentDialog.dismiss();
                callbacks.onReloadServices();
                showAdminPanelDialog(currentFilter);
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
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
            int maxDim = "logo".equals(imageType) ? 512 : 1280;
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
                    payload.put("image_type", imageType);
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
                        if ("logo".equals(imageType)) {
                            pendingLogoSavedUrl = uploadedUrl;
                        } else {
                            pendingCoverSavedUrl = uploadedUrl;
                        }
                        if (targetPreview != null && !activity.isFinishing() && !activity.isDestroyed()) {
                            Glide.with(activity).load(uploadedUrl).centerCrop().into(targetPreview);
                        }
                        if (targetStatus != null) {
                            targetStatus.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
                            targetStatus.setText("تم رفع الصورة بنجاح ✓ — اضغط حفظ التعديلات");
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
    }

    private void restorePreview(ImageView preview, String fallbackUrl) {
        if (preview == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (fallbackUrl != null && !fallbackUrl.trim().isEmpty()) {
            Glide.with(activity).load(fallbackUrl.trim()).centerCrop().into(preview);
        } else {
            Glide.with(activity).clear(preview);
            preview.setImageDrawable(null);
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
