package io.github.karamegy.it;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.NestedScrollView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import io.github.karamegy.it.ShabramantModelsAndUtils.BackendCallback;

/**
 * نواة المجتمع الخدمي المتكامل لشبرامنت لايف (الوحدات 1 إلى 4 + الشريط التفاعلي ولوحة الإطلاق):
 * 1) سوق جيران شبرامنت للمستعمل والمقايضة الموثّق (بالصور + الشات الخاص + موافقة الأدمن)
 * 2) حجز دور العيادات والمعامل أونلاين (رقم كشف فوري حي + إدارة الطابور للعيادة/الأدمن)
 * 3) بوابة التوظيف وفرص العمل المحلية (تقديم فوري بالملف المختصر + شات/واتساب)
 * 4) بنك الخير والتكافل والتبرع بالدم حسب الفصيلة (اشتراك إشعارات الفصيلة + تكافل بإشراف الإدارة)
 */
public final class ShabramantCommunityCoreHelper {

    public interface Callbacks {
        boolean isSignedInWithGoogle();
        boolean isAdmin();
        String getAppName();
        void onRequireGoogleSignIn(@NonNull Runnable afterLogin);
        void onOpenPrivateChat(@NonNull String roomKey, @NonNull String targetUid, @NonNull String title);
        void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken, @NonNull BackendCallback callback);
        void onRequestPhotoPick();
        void onOpenBloodUrgentDialog();
        void onOpenLostFoundModule();
        void onOpenUnifiedDeliveryModule();
        void onOpenEduHubModule();
        void onOpenCarpoolModule();
        void onOpenAdminModeration();
        default void onOpenPublicGroupModule() {}
        default void onOpenKaramAiModule() {}
    }

    static final String CACHE_PREFS = "shabramant_community_ecosystem_cache";
    static final String COL_USED_MARKET = "community_used_market";
    static final String COL_CLINIC_QUEUES = "community_clinic_queues";
    static final String COL_LOCAL_JOBS = "community_local_jobs";
    static final String COL_CHARITY_BANK = "community_charity_bank";
    static final String COL_LOST_FOUND = "community_lost_found";
    static final String COL_DELIVERY_ORDERS = "community_delivery_orders";
    static final String COL_EDU_HUB = "community_edu_hub";
    static final String COL_CARPOOL_RIDES = "community_carpool_rides";

    private static final String[] MARKET_CATS = {
            "الكل", "أثاث ومنزل", "موبايلات وإلكترونيات", "أجهزة كهربائية", "سيارات ودراجات", "عقارات", "مقايضة مجانية"
    };
    private static final String[] MARKET_CONDITIONS = {
            "جديد", "كسر زيرو", "مستعمل بحالة ممتازة", "مستعمل"
    };
    private static final String[] CLINIC_SPECIALTIES = {
            "باطنة", "أطفال", "أسنان", "نساء وتوليد", "عظام", "تحاليل وأشعة", "عيون", "جلدية", "أنف وأذن", "أخرى"
    };
    private static final String[] JOB_CATS = {
            "الكل", "محلات وكاشير", "دليفري وسائقين", "صنايعية وورش", "عيادات وتمريض", "إداري وتعليم", "عمل من المنزل"
    };
    private static final String[] BLOOD_TYPES = {
            "الكل", "O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-"
    };
    private static final String[] CHARITY_CATS = {
            "أجهزة وأثاث مجاني", "أدوية غير مستعملة", "ملابس ومستلزمات مدارس", "حالة تكافل (بإشراف الإدارة)"
    };

    private final AppCompatActivity activity;
    private final Callbacks callbacks;
    private final SharedPreferences prefs;

    // حالة رفع صورة سوق المستعمل
    private boolean waitingForMarketPhoto = false;
    private EditText pendingPhotoUrlInput;
    private ImageView pendingPhotoPreview;
    private TextView pendingPhotoStatus;
    private MaterialButton pendingPhotoPickBtn;
    private AlertDialog activeUploadDialog;
    private int activeUploads = 0;

    public ShabramantCommunityCoreHelper(@NonNull AppCompatActivity activity, @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.callbacks = callbacks;
        this.prefs = activity.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
    }

    public boolean handlePickedImage(@NonNull Uri uri) {
        if (!waitingForMarketPhoto) return false;
        waitingForMarketPhoto = false;
        if (pendingPhotoUrlInput == null || pendingPhotoPreview == null) {
            toast("افتح نافذة الإعلان مرة أخرى لاختيار الصورة");
            return true;
        }
        uploadCommunityPhoto(activity, callbacks::onSendBackendRequest, uri,
                pendingPhotoUrlInput, pendingPhotoPreview, pendingPhotoStatus,
                pendingPhotoPickBtn, activeUploadDialog, delta -> activeUploads = Math.max(0, activeUploads + delta));
        return true;
    }

    public void clearPendingPhotoPick() {
        waitingForMarketPhoto = false;
    }

    // ==================== 0) شريط المجتمع الخدمي بالواجهة الرئيسية + لوحة الـ 8 خدمات ====================

    private static final class ModuleTile {
        final String flag;
        final String shortLabel;
        final String fullTitle;
        final String subtitle;
        final int iconRes;
        final String accentHex;
        final Runnable onClick;

        ModuleTile(String flag, String shortLabel, String fullTitle, String subtitle,
                   int iconRes, String accentHex, Runnable onClick) {
            this.flag = flag;
            this.shortLabel = shortLabel;
            this.fullTitle = fullTitle;
            this.subtitle = subtitle;
            this.iconRes = iconRes;
            this.accentHex = accentHex;
            this.onClick = onClick;
        }
    }

    private List<ModuleTile> buildEnabledModules() {
        List<ModuleTile> all = Arrays.asList(
                new ModuleTile(ShabramantFeatureControls.FLAG_PUBLIC_GROUP, "الجروب العام",
                        "الجروب العام والحالات", "تواصل عام، حالات 24س، ومشاركة المنتجات",
                        R.drawable.ic_public_group, "#0D9488", callbacks::onOpenPublicGroupModule),
                new ModuleTile(ShabramantFeatureControls.FLAG_KARAM_AI, "كرم AI ✦",
                        "كرم AI الشامل", "فيديوهات، بحث حي، صور وفيديو AI وكل المعلومات",
                        R.drawable.ic_karam_ai, "#6D28D9", callbacks::onOpenKaramAiModule),
                new ModuleTile(ShabramantFeatureControls.FLAG_USED_MARKET, "سوق الجيران",
                        "سوق المستعمل والمقايضة", "بيع وتبديل بالصور والشات الخاص",
                        R.drawable.ic_market_swap, "#0F6E56", this::showUsedMarketSheet),
                new ModuleTile(ShabramantFeatureControls.FLAG_CLINIC_QUEUE, "دور العيادات",
                        "حجز دور العيادات والمعامل", "رقم كشف فوري ومتابعة الطابور",
                        R.drawable.ic_clinic_queue, "#0284C7", this::showClinicQueueSheet),
                new ModuleTile(ShabramantFeatureControls.FLAG_LOCAL_JOBS, "وظائف البلد",
                        "بوابة التوظيف والعمل", "فرص عمل محلية وتقديم فوري",
                        R.drawable.ic_local_jobs, "#7C3AED", this::showLocalJobsSheet),
                new ModuleTile(ShabramantFeatureControls.FLAG_CHARITY_BANK, "بنك الخير",
                        "بنك الخير والتبرع بالدم", "فصائل الدم وتكافل بإشراف الإدارة",
                        R.drawable.ic_charity_blood, "#DC2626", this::showCharityBankSheet),
                new ModuleTile(ShabramantFeatureControls.FLAG_LOST_FOUND_MAP, "المفقودات",
                        "المفقودات بالصورة والخريطة", "بلاغات مصوّرة بإحداثيات GPS",
                        R.drawable.ic_lost_found, "#D97706", callbacks::onOpenLostFoundModule),
                new ModuleTile(ShabramantFeatureControls.FLAG_UNIFIED_DELIVERY, "كابتن دليفري",
                        "مجمع الطلبات والتوصيل", "سلة موحّدة من عدة محلات وكباتن",
                        R.drawable.ic_unified_delivery, "#059669", callbacks::onOpenUnifiedDeliveryModule),
                new ModuleTile(ShabramantFeatureControls.FLAG_EDU_HUB, "الطلاب والسناتر",
                        "شبرامنت التعليمي", "جداول السناتر والمدرسين والمذكرات",
                        R.drawable.ic_edu_school, "#2563EB", callbacks::onOpenEduHubModule),
                new ModuleTile(ShabramantFeatureControls.FLAG_CARPOOL_RIDES, "مشاوير تشاركية",
                        "رايح الهرم أو أكتوبر؟", "مشاركة المقاعد الفاضية يومياً",
                        R.drawable.ic_carpool_ride, "#4F46E5", callbacks::onOpenCarpoolModule)
        );
        boolean admin = callbacks.isAdmin();
        List<ModuleTile> enabled = new ArrayList<>();
        for (ModuleTile m : all) {
            if (admin || ShabramantFeatureControls.isEnabled(activity, m.flag)) {
                enabled.add(m);
            }
        }
        return enabled;
    }

    public void renderCommunityEcosystemStrip(@NonNull LinearLayout container) {
        if (!isAlive()) return;
        List<ModuleTile> modules = buildEnabledModules();
        if (modules.isEmpty()) return;

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(cLp);
        card.setRadius(dp(18));
        card.setCardElevation(dp(1));
        ShabramantModelsAndUtils.applyCardTheme(activity, card);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(12), dp(10), dp(12), dp(10));

        LinearLayout hdr = new LinearLayout(activity);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(0, 0, 0, dp(8));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("مجتمع شبرامنت الخدمي المتكامل");
        tvTitle.setTextSize(13.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(tvTitle);

        TextView tvAll = new TextView(activity);
        tvAll.setText("كل الخدمات (" + modules.size() + ") ▾");
        tvAll.setTextSize(11.5f);
        tvAll.setTypeface(null, Typeface.BOLD);
        tvAll.setTextColor(night ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F6E56"));
        tvAll.setPadding(dp(10), dp(4), dp(10), dp(4));
        tvAll.setBackground(ShabramantModelsAndUtils.createPillBackground(
                activity, night ? "#14352B" : "#E1F5EE"));
        tvAll.setOnClickListener(v -> showCommunityEcosystemLauncherSheet());
        hdr.addView(tvAll);
        inner.addView(hdr);

        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(row);

        for (ModuleTile m : modules) {
            LinearLayout tile = new LinearLayout(activity);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(74), LinearLayout.LayoutParams.WRAP_CONTENT);
            tLp.setMarginEnd(dp(8));
            tile.setLayoutParams(tLp);
            tile.setPadding(dp(2), dp(2), dp(2), dp(2));

            MaterialCardView iconBox = new MaterialCardView(activity);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(48), dp(48));
            iLp.bottomMargin = dp(5);
            iconBox.setLayoutParams(iLp);
            iconBox.setRadius(dp(14));
            iconBox.setCardElevation(dp(1));
            iconBox.setCardBackgroundColor(Color.parseColor(m.accentHex));

            ImageView iv = new ImageView(activity);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(24), dp(24));
            ivLp.gravity = Gravity.CENTER;
            iv.setLayoutParams(ivLp);
            iv.setImageResource(m.iconRes);
            ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(Color.WHITE));
            iconBox.addView(iv);
            tile.addView(iconBox);

            TextView tvLbl = new TextView(activity);
            tvLbl.setText(m.shortLabel);
            tvLbl.setTextSize(11f);
            tvLbl.setTypeface(null, Typeface.BOLD);
            tvLbl.setGravity(Gravity.CENTER);
            tvLbl.setMaxLines(2);
            tvLbl.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            tile.addView(tvLbl);

            tile.setOnClickListener(v -> m.onClick.run());
            row.addView(tile);
        }

        inner.addView(hsv);
        card.addView(inner);
        container.addView(card, 0);
    }

    public void showCommunityEcosystemLauncherSheet() {
        if (!isAlive()) return;
        List<ModuleTile> modules = buildEnabledModules();
        if (modules.isEmpty()) {
            toast("أقسام المجتمع الخدمي موقوفة مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = createCommunitySheet(activity,
                "مجتمع شبرامنت الخدمي المتكامل",
                "8 خدمات مجتمعية متكاملة لأهالي شبرامنت بإشراف ورقابة الإدارة",
                R.drawable.ic_compass_home, "#0F6E56");

        if (callbacks.isAdmin()) {
            MaterialButton btnMod = ShabramantModelsAndUtils.createActionButton(
                    activity, "مركز مراجعة واعتماد منشورات المجتمع ★", "#1E40AF", "#FFFFFF");
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
            mLp.bottomMargin = dp(12);
            btnMod.setLayoutParams(mLp);
            btnMod.setOnClickListener(v -> {
                h.dialog.dismiss();
                callbacks.onOpenAdminModeration();
            });
            h.body.addView(btnMod);
        }

        for (int i = 0; i < modules.size(); i += 2) {
            LinearLayout pair = new LinearLayout(activity);
            pair.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pLp.bottomMargin = dp(10);
            pair.setLayoutParams(pLp);

            pair.addView(buildLauncherGridCard(modules.get(i), h.dialog, true));
            if (i + 1 < modules.size()) {
                pair.addView(buildLauncherGridCard(modules.get(i + 1), h.dialog, false));
            } else {
                View spacer = new View(activity);
                spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                pair.addView(spacer);
            }
            h.body.addView(pair);
        }

        h.dialog.show();
    }

    private View buildLauncherGridCard(ModuleTile m, BottomSheetDialog parentSheet, boolean addEndMargin) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (addEndMargin) lp.setMarginEnd(dp(8));
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(dp(1));
        ShabramantModelsAndUtils.applyCardTheme(activity, card);

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(12), dp(12), dp(12));

        MaterialCardView iconBg = new MaterialCardView(activity);
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        ibLp.bottomMargin = dp(8);
        iconBg.setLayoutParams(ibLp);
        iconBg.setRadius(dp(12));
        iconBg.setCardElevation(0f);
        iconBg.setCardBackgroundColor(Color.parseColor(m.accentHex));

        ImageView iv = new ImageView(activity);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        ivLp.gravity = Gravity.CENTER;
        iv.setLayoutParams(ivLp);
        iv.setImageResource(m.iconRes);
        ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(Color.WHITE));
        iconBg.addView(iv);
        col.addView(iconBg);

        TextView tvT = new TextView(activity);
        tvT.setText(m.fullTitle);
        tvT.setTextSize(13.5f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        col.addView(tvT);

        TextView tvS = new TextView(activity);
        tvS.setText(m.subtitle);
        tvS.setTextSize(11.5f);
        tvS.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvS.setPadding(0, dp(3), 0, 0);
        col.addView(tvS);

        card.addView(col);
        card.setOnClickListener(v -> {
            parentSheet.dismiss();
            m.onClick.run();
        });
        return card;
    }

    // ==================== 1) سوق جيران شبرامنت للمستعمل والمقايضة ====================

    public void showUsedMarketSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_USED_MARKET)
                && !callbacks.isAdmin()) {
            toast("سوق المستعمل والمقايضة موقوف مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = createCommunitySheet(activity,
                "سوق جيران شبرامنت للمستعمل والمقايضة",
                "بيع أو بدّل أغراضك مع جيرانك في شبرامنت بالصور والشات الخاص الموثّق",
                R.drawable.ic_market_swap, "#0F6E56");

        MaterialButton btnAdd = ShabramantModelsAndUtils.createActionButton(
                activity, "+ أضف إعلان مستعمل أو مقايضة (مع صورة)", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        addLp.bottomMargin = dp(10);
        btnAdd.setLayoutParams(addLp);
        h.body.addView(btnAdd);

        final String[] selectedCat = {"الكل"};
        final List<JSONObject> items = new ArrayList<>(loadCachedCollection(prefs, COL_USED_MARKET));
        LinearLayout filterHost = new LinearLayout(activity);
        filterHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(filterHost);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            buildFilterChipsRow(activity, filterHost, MARKET_CATS, selectedCat[0], chosen -> {
                selectedCat[0] = chosen;
                render[0].run();
            });
            listHost.removeAllViews();
            String myUid = currentUid();
            boolean isAdmin = callbacks.isAdmin();
            int shown = 0;
            for (JSONObject o : items) {
                String status = o.optString("status", "approved");
                boolean isMine = !myUid.isEmpty() && myUid.equals(o.optString("ownerUid"));
                if (!isAdmin && !isMine && !"approved".equals(status) && !"sold".equals(status)) continue;
                String cat = o.optString("category", "أثاث ومنزل");
                if (!"الكل".equals(selectedCat[0]) && !selectedCat[0].equals(cat)) continue;
                shown++;
                listHost.addView(buildUsedMarketCard(o, isMine, isAdmin, () -> {
                    saveCachedCollection(prefs, COL_USED_MARKET, items);
                    render[0].run();
                }, () -> {
                    items.remove(o);
                    saveCachedCollection(prefs, COL_USED_MARKET, items);
                    render[0].run();
                }));
            }
            if (shown == 0) {
                addEmptyState(activity, listHost,
                        "لا توجد إعلانات في هذا القسم حالياً — كن أول من يعرض منتجاً للبيع أو المقايضة مع جيرانك!");
            }
        };

        btnAdd.setOnClickListener(v -> requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> showAddMarketListingDialog(items, render[0])));

        render[0].run();
        h.dialog.show();
        fetchCollectionFromCloud(prefs, COL_USED_MARKET, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            items.clear();
            items.addAll(fresh);
            render[0].run();
        });
    }

    private View buildUsedMarketCard(JSONObject o, boolean isMine, boolean isAdmin,
                                     Runnable onChanged, Runnable onRemoved) {
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        MaterialCardView card = createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(root);

        String id = o.optString("id");
        String title = o.optString("title");
        String price = o.optString("price");
        String cat = o.optString("category");
        String cond = o.optString("condition");
        String area = o.optString("area");
        String desc = o.optString("description");
        String phone = o.optString("phone");
        String photoUrl = o.optString("photoUrl");
        String ownerUid = o.optString("ownerUid");
        String ownerName = o.optString("ownerName", "جار موثّق من شبرامنت");
        String status = o.optString("status", "approved");
        long ts = o.optLong("createdAtMs", System.currentTimeMillis());

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        if (!photoUrl.isEmpty()) {
            MaterialCardView thumbCard = new MaterialCardView(activity);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(74), dp(74));
            tLp.setMarginEnd(dp(10));
            thumbCard.setLayoutParams(tLp);
            thumbCard.setRadius(dp(12));
            thumbCard.setCardElevation(0f);
            ImageView iv = new ImageView(activity);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(activity).load(photoUrl).centerCrop().into(iv);
            thumbCard.addView(iv);
            thumbCard.setOnClickListener(v -> showFullPhotoDialog(activity, title,
                    price.isEmpty() ? "للمقايضة / للتبديل" : price + " جنيه", photoUrl,
                    isAdmin || isMine, () -> {
                        putSafe(o, "photoUrl", "");
                        upsertDocInCloud(COL_USED_MARKET, id, o);
                        toast("تم حذف صورة الإعلان بنجاح ✓");
                        onChanged.run();
                    }));
            top.addView(thumbCard);
        }

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        info.addView(tvTitle);

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setPadding(0, dp(4), 0, dp(4));
        if ("sold".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "تم البيع / التبديل ✓", "#DCFCE7", "#166534"));
        } else if ("pending".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "قيد مراجعة الإدارة", "#FEF3C7", "#92400E"));
        } else if (price.isEmpty() || "مقايضة مجانية".equals(cat)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مقايضة / تبديل", "#EDE9FE", "#5B21B6"));
        } else {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, price + " جنيه", "#E1F5EE", "#0F6E56"));
        }
        if (!cond.isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, cond,
                    night ? "#263244" : "#F1F5F9", night ? "#E2E8F0" : "#334155"));
        }
        info.addView(badges);

        TextView tvMeta = new TextView(activity);
        tvMeta.setText("بائع موثّق: " + ownerName
                + (area.isEmpty() ? "" : " • " + area)
                + " • " + formatRelativeTimeAr(ts));
        tvMeta.setTextSize(11.5f);
        tvMeta.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        info.addView(tvMeta);

        top.addView(info);
        root.addView(top);

        if (!desc.isEmpty()) {
            TextView tvD = new TextView(activity);
            tvD.setText(desc);
            tvD.setTextSize(12.5f);
            tvD.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            tvD.setPadding(0, dp(6), 0, dp(4));
            root.addView(tvD);
        }

        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(6), 0, 0);
        actScroll.addView(actions);

        if (!"sold".equals(status)) {
            MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "شات خاص", "#1E40AF", "#FFFFFF");
            bChat.setOnClickListener(v -> callbacks.onOpenPrivateChat("market_" + id, ownerUid, "سوق: " + title));
            actions.addView(bChat);

            if (!phone.isEmpty()) {
                MaterialButton bWa = ShabramantModelsAndUtils.createActionButton(activity, "واتساب", "#166534", "#FFFFFF");
                bWa.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, phone, "إعلان المستعمل: " + title, callbacks.getAppName()));
                actions.addView(bWa);

                MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#0F6E56", "#FFFFFF");
                bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
                actions.addView(bCall);
            }
        }
        if (isAdmin && "pending".equals(status)) {
            MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ونشر ✓", "#059669", "#FFFFFF");
            bApp.setOnClickListener(v -> {
                putSafe(o, "status", "approved");
                upsertDocInCloud(COL_USED_MARKET, id, o);
                toast("تم اعتماد الإعلان ونشره ✓");
                onChanged.run();
            });
            actions.addView(bApp);
        }
        if ((isMine || isAdmin) && !"sold".equals(status)) {
            MaterialButton bSold = ShabramantModelsAndUtils.createActionButton(activity, "تم البيع ✓", "#D97706", "#FFFFFF");
            bSold.setOnClickListener(v -> {
                putSafe(o, "status", "sold");
                upsertDocInCloud(COL_USED_MARKET, id, o);
                toast("تم تحديث الحالة إلى: تم البيع ✓");
                onChanged.run();
            });
            actions.addView(bSold);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                deleteDocFromCloud(COL_USED_MARKET, id);
                toast("تم حذف الإعلان");
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private void showAddMarketListingDialog(List<JSONObject> items, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        // بطاقة اختيار صورة من المعرض
        PhotoPickerBlock pb = createPhotoPickerBlock(activity, () -> {
            waitingForMarketPhoto = true;
            callbacks.onRequestPhotoPick();
        });
        pendingPhotoUrlInput = pb.etUrl;
        pendingPhotoPreview = pb.ivPreview;
        pendingPhotoStatus = pb.tvStatus;
        pendingPhotoPickBtn = pb.btnPick;
        f.addView(pb.card);

        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "اسم الغرض * (مثال: ثلاجة توشيبا 14 قدم)");
        Spinner spCat = createSpinner(activity, Arrays.copyOfRange(MARKET_CATS, 1, MARKET_CATS.length));
        Spinner spCond = createSpinner(activity, MARKET_CONDITIONS);
        EditText etPrice = ShabramantModelsAndUtils.createInput(activity, "السعر بالجنيه (اتركه فارغاً للمقايضة)");
        etPrice.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText etArea = ShabramantModelsAndUtils.createInput(activity, "المنطقة داخل شبرامنت (مثال: شارع المدرسة)");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف أو واتساب للتواصل *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etDesc = ShabramantModelsAndUtils.createInput(activity, "وصف مختصر للحالة أو شروط المقايضة");

        f.addView(etTitle);
        f.addView(createFieldLabel(activity, "القسم:"));
        f.addView(spCat);
        f.addView(createFieldLabel(activity, "الحالة:"));
        f.addView(spCond);
        f.addView(etPrice);
        f.addView(etArea);
        f.addView(etPhone);
        f.addView(etDesc);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("إعلان جديد في سوق جيران شبرامنت")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نشر الإعلان ✓", null)
                .create();
        activeUploadDialog = dlg;
        dlg.setOnDismissListener(di -> {
            if (activeUploadDialog == dlg) {
                activeUploadDialog = null;
                waitingForMarketPhoto = false;
                pendingPhotoUrlInput = null;
                pendingPhotoPreview = null;
                pendingPhotoStatus = null;
                pendingPhotoPickBtn = null;
            }
        });
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeUploads > 0) {
                toast("انتظر اكتمال رفع الصورة أولاً...");
                return;
            }
            String title = etTitle.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            if (title.isEmpty()) { etTitle.setError("اكتب اسم الغرض"); return; }
            if (phone.isEmpty()) { etPhone.setError("أدخل رقم للتواصل"); return; }

            String id = "mkt_" + UUID.randomUUID().toString().substring(0, 10);
            JSONObject obj = new JSONObject();
            putSafe(obj, "id", id);
            putSafe(obj, "title", title);
            putSafe(obj, "category", String.valueOf(spCat.getSelectedItem()));
            putSafe(obj, "condition", String.valueOf(spCond.getSelectedItem()));
            putSafe(obj, "price", etPrice.getText().toString().trim());
            putSafe(obj, "area", etArea.getText().toString().trim());
            putSafe(obj, "phone", phone);
            putSafe(obj, "description", etDesc.getText().toString().trim());
            putSafe(obj, "photoUrl", pb.etUrl.getText().toString().trim());
            putSafe(obj, "ownerUid", currentUid());
            putSafe(obj, "ownerName", currentUserName());
            putSafe(obj, "status", callbacks.isAdmin() ? "approved" : "pending");
            putSafe(obj, "createdAtMs", System.currentTimeMillis());

            items.add(0, obj);
            saveCachedCollection(prefs, COL_USED_MARKET, items);
            upsertDocInCloud(COL_USED_MARKET, id, obj);
            dlg.dismiss();
            toast(callbacks.isAdmin()
                    ? "تم نشر الإعلان فوراً في سوق الجيران ✓"
                    : "تم إرسال إعلانك للمراجعة وسيظهر فور اعتماد الإدارة ✓");
            onAdded.run();
        });
    }

    // ==================== 2) حجز دور العيادات والمعامل أونلاين ====================

    public void showClinicQueueSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_CLINIC_QUEUE)
                && !callbacks.isAdmin()) {
            toast("نظام حجز دور العيادات موقوف مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = createCommunitySheet(activity,
                "حجز دور العيادات والمعامل أونلاين",
                "احجز رقم كشفك من البيت وتابع الرقم الحالي بالكشف لحظة بلحظة",
                R.drawable.ic_clinic_queue, "#0284C7");

        MaterialButton btnRegister = ShabramantModelsAndUtils.createActionButton(
                activity, "+ تسجيل عيادة أو معمل في نظام الدور الحي", "#0284C7", "#FFFFFF");
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        rLp.bottomMargin = dp(10);
        btnRegister.setLayoutParams(rLp);
        h.body.addView(btnRegister);

        final List<JSONObject> clinics = new ArrayList<>(loadCachedCollection(prefs, COL_CLINIC_QUEUES));
        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            listHost.removeAllViews();
            String myUid = currentUid();
            boolean isAdmin = callbacks.isAdmin();
            int shown = 0;
            for (JSONObject c : clinics) {
                String status = c.optString("status", "approved");
                boolean isOwner = !myUid.isEmpty() && myUid.equals(c.optString("ownerUid"));
                if (!isAdmin && !isOwner && !"approved".equals(status)) continue;
                shown++;
                listHost.addView(buildClinicQueueCard(c, myUid, isOwner, isAdmin, () -> {
                    saveCachedCollection(prefs, COL_CLINIC_QUEUES, clinics);
                    render[0].run();
                }, () -> {
                    clinics.remove(c);
                    saveCachedCollection(prefs, COL_CLINIC_QUEUES, clinics);
                    render[0].run();
                }));
            }
            if (shown == 0) {
                addEmptyState(activity, listHost,
                        "لا توجد عيادات مسجّلة في نظام الدور بعد — لو أنت طبيب أو صاحب معمل في شبرامنت سجّل عيادتك الآن مجاناً!");
            }
        };

        btnRegister.setOnClickListener(v -> requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> showRegisterClinicDialog(clinics, render[0])));

        render[0].run();
        h.dialog.show();
        fetchCollectionFromCloud(prefs, COL_CLINIC_QUEUES, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            clinics.clear();
            clinics.addAll(fresh);
            render[0].run();
        });
    }

    private View buildClinicQueueCard(JSONObject c, String myUid, boolean isOwner, boolean isAdmin,
                                      Runnable onChanged, Runnable onRemoved) {
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        MaterialCardView card = createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(root);

        String id = c.optString("id");
        String name = c.optString("title");
        String spec = c.optString("specialty", "عيادة");
        String addr = c.optString("address");
        String phone = c.optString("phone");
        String hours = c.optString("hours");
        String fee = c.optString("fee");
        boolean bookingOpen = c.optBoolean("bookingOpen", true);
        int currentNum = c.optInt("currentNumber", 0);
        int lastTicket = c.optInt("lastTicket", 0);
        int avgMin = Math.max(5, c.optInt("avgMinutes", 10));
        String status = c.optString("status", "approved");

        LinearLayout hdr = new LinearLayout(activity);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvName = new TextView(activity);
        tvName.setText(name);
        tvName.setTextSize(15.5f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvName.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(tvName);

        hdr.addView(ShabramantModelsAndUtils.createBadgeView(activity,
                bookingOpen ? "الحجز مفتوح ●" : "الحجز مغلق",
                bookingOpen ? "#DCFCE7" : "#FEE2E2",
                bookingOpen ? "#166534" : "#991B1B"));
        root.addView(hdr);

        TextView tvSub = new TextView(activity);
        tvSub.setText(spec
                + (addr.isEmpty() ? "" : " • " + addr)
                + (hours.isEmpty() ? "" : "\nالمواعيد: " + hours)
                + (fee.isEmpty() ? "" : " • الكشف: " + fee + " ج"));
        tvSub.setTextSize(12f);
        tvSub.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvSub.setPadding(0, dp(3), 0, dp(8));
        root.addView(tvSub);

        if ("pending".equals(status)) {
            root.addView(ShabramantModelsAndUtils.createBadgeView(activity, "قيد اعتماد الإدارة", "#FEF3C7", "#92400E"));
        }

        // شريط عداد الدور الحي
        LinearLayout counterRow = new LinearLayout(activity);
        counterRow.setOrientation(LinearLayout.HORIZONTAL);
        counterRow.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable ctrBg = new GradientDrawable();
        ctrBg.setColor(night ? Color.parseColor("#112131") : Color.parseColor("#EFF6FF"));
        ctrBg.setCornerRadius(dp(12));
        counterRow.setBackground(ctrBg);

        int waitingAhead = Math.max(0, lastTicket - currentNum);
        addCounterCol(activity, counterRow, "الدور الحالي بالكشف", "#" + currentNum, "#0284C7");
        addCounterCol(activity, counterRow, "إجمالي الحاجزين", String.valueOf(lastTicket), "#0F6E56");
        addCounterCol(activity, counterRow, "الانتظار المتوقع", "~" + (waitingAhead * avgMin) + " د", "#7C3AED");
        root.addView(counterRow);

        // فحص تذكرة المستخدم الحالي
        int myTicket = findMyTicketNumber(c, myUid);
        if (myTicket > 0) {
            int ahead = Math.max(0, myTicket - currentNum - 1);
            TextView tvMine = new TextView(activity);
            String ticketMsg = myTicket <= currentNum
                    ? "تذكرتك اليوم رقم #" + myTicket + " — حان دورك الآن أو تم الكشف ✓"
                    : "تذكرتك المحجوزة اليوم: رقم #" + myTicket + " • متبقي قبلك " + ahead + " حالة (~" + (ahead * avgMin) + " دقيقة)";
            tvMine.setText(ticketMsg);
            tvMine.setTextSize(12.5f);
            tvMine.setTypeface(null, Typeface.BOLD);
            tvMine.setTextColor(Color.parseColor("#065F46"));
            tvMine.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams tmLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tmLp.topMargin = dp(8);
            tvMine.setLayoutParams(tmLp);
            tvMine.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#D1FAE5"));
            root.addView(tvMine);
        }

        // أزرار المريض
        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actScroll.addView(actions);

        if (myTicket <= 0 && bookingOpen) {
            MaterialButton bBook = ShabramantModelsAndUtils.createActionButton(activity, "احجز دورك الآن ✓", "#0284C7", "#FFFFFF");
            bBook.setOnClickListener(v -> {
                if (!callbacks.isSignedInWithGoogle()) {
                    callbacks.onRequireGoogleSignIn(() -> promptBookClinicTicket(c, onChanged));
                } else {
                    promptBookClinicTicket(c, onChanged);
                }
            });
            actions.addView(bBook);
        } else if (myTicket > 0 && myTicket > currentNum) {
            MaterialButton bCancel = ShabramantModelsAndUtils.createActionButton(activity, "إلغاء دوري", "#FEE2E2", "#991B1B");
            bCancel.setOnClickListener(v -> {
                removeMyTicket(c, myUid);
                upsertDocInCloud(COL_CLINIC_QUEUES, id, c);
                toast("تم إلغاء حجزك من الطابور");
                onChanged.run();
            });
            actions.addView(bCancel);
        }

        if (!phone.isEmpty()) {
            MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال بالعيادة", "#0F6E56", "#FFFFFF");
            bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
            actions.addView(bCall);
        }

        // أزرار الطبيب / صاحب العيادة / الأدمن لإدارة الدور لحظياً
        if (isOwner || isAdmin) {
            MaterialButton bNext = ShabramantModelsAndUtils.createActionButton(activity, "+ التالي بالكشف", "#7C3AED", "#FFFFFF");
            bNext.setOnClickListener(v -> {
                int next = Math.min(lastTicket, currentNum + 1);
                if (next == currentNum && lastTicket == 0) {
                    next = currentNum + 1;
                }
                putSafe(c, "currentNumber", next);
                upsertDocInCloud(COL_CLINIC_QUEUES, id, c);
                toast("الدور الحالي بالكشف الآن: #" + next);
                onChanged.run();
            });
            actions.addView(bNext);

            MaterialButton bToggle = ShabramantModelsAndUtils.createActionButton(
                    activity, bookingOpen ? "إغلاق الحجز" : "فتح الحجز", "#D97706", "#FFFFFF");
            bToggle.setOnClickListener(v -> {
                putSafe(c, "bookingOpen", !bookingOpen);
                upsertDocInCloud(COL_CLINIC_QUEUES, id, c);
                onChanged.run();
            });
            actions.addView(bToggle);

            MaterialButton bReset = ShabramantModelsAndUtils.createActionButton(activity, "تصفير اليوم", "#475569", "#FFFFFF");
            bReset.setOnClickListener(v -> {
                putSafe(c, "currentNumber", 0);
                putSafe(c, "lastTicket", 0);
                putSafe(c, "bookings", new JSONArray());
                upsertDocInCloud(COL_CLINIC_QUEUES, id, c);
                toast("تم تصفير عداد العيادة لبداية يوم جديد ✓");
                onChanged.run();
            });
            actions.addView(bReset);
        }
        if (isAdmin && "pending".equals(status)) {
            MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ✓", "#059669", "#FFFFFF");
            bApp.setOnClickListener(v -> {
                putSafe(c, "status", "approved");
                upsertDocInCloud(COL_CLINIC_QUEUES, id, c);
                onChanged.run();
            });
            actions.addView(bApp);
        }
        if (isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                deleteDocFromCloud(COL_CLINIC_QUEUES, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private void promptBookClinicTicket(JSONObject c, Runnable onChanged) {
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(6));

        EditText etPatient = ShabramantModelsAndUtils.createInput(activity, "اسم المريض *");
        etPatient.setText(currentUserName());
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف لتأكيد الدور");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        f.addView(etPatient);
        f.addView(etPhone);

        new AlertDialog.Builder(activity)
                .setTitle("حجز دور في: " + c.optString("title"))
                .setView(f)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تأكيد وحجز الرقم ✓", (d, w) -> {
                    String pName = etPatient.getText().toString().trim();
                    if (pName.isEmpty()) pName = currentUserName();
                    int newTicket = c.optInt("lastTicket", 0) + 1;
                    JSONArray bookings = c.optJSONArray("bookings");
                    if (bookings == null) bookings = new JSONArray();
                    JSONObject b = new JSONObject();
                    putSafe(b, "uid", currentUid());
                    putSafe(b, "name", pName);
                    putSafe(b, "phone", etPhone.getText().toString().trim());
                    putSafe(b, "ticket", newTicket);
                    putSafe(b, "bookedAtMs", System.currentTimeMillis());
                    bookings.put(b);
                    putSafe(c, "lastTicket", newTicket);
                    putSafe(c, "bookings", bookings);
                    upsertDocInCloud(COL_CLINIC_QUEUES, c.optString("id"), c);
                    toast("تم حجز دورك بنجاح! رقم تذكرتك اليوم: #" + newTicket);
                    onChanged.run();
                })
                .show();
    }

    private int findMyTicketNumber(JSONObject c, String myUid) {
        if (myUid.isEmpty()) return 0;
        JSONArray arr = c.optJSONArray("bookings");
        if (arr == null) return 0;
        for (int i = arr.length() - 1; i >= 0; i--) {
            JSONObject b = arr.optJSONObject(i);
            if (b != null && myUid.equals(b.optString("uid"))) {
                return b.optInt("ticket", 0);
            }
        }
        return 0;
    }

    private void removeMyTicket(JSONObject c, String myUid) {
        JSONArray arr = c.optJSONArray("bookings");
        if (arr == null) return;
        JSONArray kept = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject b = arr.optJSONObject(i);
            if (b != null && !myUid.equals(b.optString("uid"))) {
                kept.put(b);
            }
        }
        putSafe(c, "bookings", kept);
    }

    private void showRegisterClinicDialog(List<JSONObject> clinics, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "اسم العيادة / الدكتور / المعمل *");
        Spinner spSpec = createSpinner(activity, CLINIC_SPECIALTIES);
        EditText etAddr = ShabramantModelsAndUtils.createInput(activity, "العنوان داخل شبرامنت *");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الحجز والاستعلام *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etHours = ShabramantModelsAndUtils.createInput(activity, "مواعيد العمل (مثال: يومياً 5م - 10م)");
        EditText etFee = ShabramantModelsAndUtils.createInput(activity, "سعر الكشف بالجنيه (اختياري)");
        etFee.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText etAvg = ShabramantModelsAndUtils.createInput(activity, "متوسط وقت الكشف بالدقائق (افتراضي 10)");
        etAvg.setInputType(InputType.TYPE_CLASS_NUMBER);

        f.addView(etName);
        f.addView(createFieldLabel(activity, "التخصص:"));
        f.addView(spSpec);
        f.addView(etAddr);
        f.addView(etPhone);
        f.addView(etHours);
        f.addView(etFee);
        f.addView(etAvg);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("تسجيل عيادة / معمل في نظام الدور الحي")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تسجيل العيادة ✓", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String addr = etAddr.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            if (name.isEmpty()) { etName.setError("اكتب اسم العيادة أو المعمل"); return; }
            if (addr.isEmpty()) { etAddr.setError("اكتب العنوان"); return; }
            if (phone.isEmpty()) { etPhone.setError("أدخل رقم الهاتف"); return; }
            int avg = 10;
            try {
                String aStr = etAvg.getText().toString().trim();
                if (!aStr.isEmpty()) avg = Math.max(3, Math.min(60, Integer.parseInt(aStr)));
            } catch (Exception ignored) {}

            String id = "cln_" + UUID.randomUUID().toString().substring(0, 10);
            JSONObject obj = new JSONObject();
            putSafe(obj, "id", id);
            putSafe(obj, "title", name);
            putSafe(obj, "specialty", String.valueOf(spSpec.getSelectedItem()));
            putSafe(obj, "address", addr);
            putSafe(obj, "phone", phone);
            putSafe(obj, "hours", etHours.getText().toString().trim());
            putSafe(obj, "fee", etFee.getText().toString().trim());
            putSafe(obj, "avgMinutes", avg);
            putSafe(obj, "bookingOpen", true);
            putSafe(obj, "currentNumber", 0);
            putSafe(obj, "lastTicket", 0);
            putSafe(obj, "bookings", new JSONArray());
            putSafe(obj, "ownerUid", currentUid());
            putSafe(obj, "ownerName", currentUserName());
            putSafe(obj, "status", callbacks.isAdmin() ? "approved" : "pending");
            putSafe(obj, "createdAtMs", System.currentTimeMillis());

            clinics.add(0, obj);
            saveCachedCollection(prefs, COL_CLINIC_QUEUES, clinics);
            upsertDocInCloud(COL_CLINIC_QUEUES, id, obj);
            dlg.dismiss();
            toast(callbacks.isAdmin()
                    ? "تم تفعيل العيادة في نظام الدور فوراً ✓"
                    : "تم إرسال طلب تسجيل العيادة للمراجعة والاعتماد ✓");
            onAdded.run();
        });
    }

    // ==================== 3) بوابة التوظيف وفرص العمل المحلية ====================

    public void showLocalJobsSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_LOCAL_JOBS)
                && !callbacks.isAdmin()) {
            toast("بوابة التوظيف موقوفة مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = createCommunitySheet(activity,
                "بوابة التوظيف وفرص العمل بشبرامنت",
                "وظائف محلية حقيقية داخل شبرامنت وما حولها — قدّم بنقرة واحدة",
                R.drawable.ic_local_jobs, "#7C3AED");

        MaterialButton btnPost = ShabramantModelsAndUtils.createActionButton(
                activity, "+ أعلن عن وظيفة متاحة في نشاطك", "#7C3AED", "#FFFFFF");
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        pLp.bottomMargin = dp(10);
        btnPost.setLayoutParams(pLp);
        h.body.addView(btnPost);

        final String[] selectedCat = {"الكل"};
        final List<JSONObject> jobs = new ArrayList<>(loadCachedCollection(prefs, COL_LOCAL_JOBS));
        LinearLayout filterHost = new LinearLayout(activity);
        filterHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(filterHost);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            buildFilterChipsRow(activity, filterHost, JOB_CATS, selectedCat[0], chosen -> {
                selectedCat[0] = chosen;
                render[0].run();
            });
            listHost.removeAllViews();
            String myUid = currentUid();
            boolean isAdmin = callbacks.isAdmin();
            int shown = 0;
            for (JSONObject j : jobs) {
                String status = j.optString("status", "approved");
                boolean isMine = !myUid.isEmpty() && myUid.equals(j.optString("ownerUid"));
                if (!isAdmin && !isMine && !"approved".equals(status)) continue;
                String cat = j.optString("category", "محلات وكاشير");
                if (!"الكل".equals(selectedCat[0]) && !selectedCat[0].equals(cat)) continue;
                shown++;
                listHost.addView(buildJobCard(j, isMine, isAdmin, () -> {
                    saveCachedCollection(prefs, COL_LOCAL_JOBS, jobs);
                    render[0].run();
                }, () -> {
                    jobs.remove(j);
                    saveCachedCollection(prefs, COL_LOCAL_JOBS, jobs);
                    render[0].run();
                }));
            }
            if (shown == 0) {
                addEmptyState(activity, listHost,
                        "لا توجد وظائف مفتوحة في هذا التخصص حالياً — أصحاب المحلات والمصانع يمكنهم نشر وظائفهم مجاناً!");
            }
        };

        btnPost.setOnClickListener(v -> requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> showPostJobDialog(jobs, render[0])));

        render[0].run();
        h.dialog.show();
        fetchCollectionFromCloud(prefs, COL_LOCAL_JOBS, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            jobs.clear();
            jobs.addAll(fresh);
            render[0].run();
        });
    }

    private View buildJobCard(JSONObject j, boolean isMine, boolean isAdmin,
                              Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(root);

        String id = j.optString("id");
        String title = j.optString("title");
        String employer = j.optString("employer");
        String salary = j.optString("salary");
        String shift = j.optString("shift", "دوام كامل");
        String area = j.optString("area");
        String reqs = j.optString("requirements");
        String phone = j.optString("phone");
        String ownerUid = j.optString("ownerUid");
        String status = j.optString("status", "approved");
        int applicants = j.optInt("applicantsCount", 0);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        root.addView(tvTitle);

        TextView tvEmp = new TextView(activity);
        tvEmp.setText(employer + (area.isEmpty() ? "" : " • " + area));
        tvEmp.setTextSize(12.5f);
        tvEmp.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvEmp.setPadding(0, dp(2), 0, dp(6));
        root.addView(tvEmp);

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        if (!salary.isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, salary, "#E1F5EE", "#0F6E56"));
        }
        badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, shift, "#EDE9FE", "#5B21B6"));
        if (applicants > 0) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, applicants + " متقدم", "#DBEAFE", "#1D4ED8"));
        }
        if ("pending".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "قيد المراجعة", "#FEF3C7", "#92400E"));
        } else if ("closed".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مغلقة", "#FEE2E2", "#991B1B"));
        }
        root.addView(badges);

        if (!reqs.isEmpty()) {
            TextView tvReq = new TextView(activity);
            tvReq.setText(reqs);
            tvReq.setTextSize(12.5f);
            tvReq.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            tvReq.setPadding(0, dp(6), 0, dp(4));
            root.addView(tvReq);
        }

        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actScroll.addView(actions);

        if (!"closed".equals(status)) {
            MaterialButton bApply = ShabramantModelsAndUtils.createActionButton(activity, "تقديم فوري ✓", "#7C3AED", "#FFFFFF");
            bApply.setOnClickListener(v -> showQuickApplyJobDialog(j, onChanged));
            actions.addView(bApply);

            if (!phone.isEmpty()) {
                MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#0F6E56", "#FFFFFF");
                bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
                actions.addView(bCall);
            }
            if (!ownerUid.isEmpty()) {
                MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "شات خاص", "#1E40AF", "#FFFFFF");
                bChat.setOnClickListener(v -> callbacks.onOpenPrivateChat("job_" + id, ownerUid, "وظيفة: " + title));
                actions.addView(bChat);
            }
        }
        if (isAdmin && "pending".equals(status)) {
            MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ونشر ✓", "#059669", "#FFFFFF");
            bApp.setOnClickListener(v -> {
                putSafe(j, "status", "approved");
                upsertDocInCloud(COL_LOCAL_JOBS, id, j);
                onChanged.run();
            });
            actions.addView(bApp);
        }
        if ((isMine || isAdmin) && !"closed".equals(status)) {
            MaterialButton bClose = ShabramantModelsAndUtils.createActionButton(activity, "إغلاق الوظيفة", "#D97706", "#FFFFFF");
            bClose.setOnClickListener(v -> {
                putSafe(j, "status", "closed");
                upsertDocInCloud(COL_LOCAL_JOBS, id, j);
                onChanged.run();
            });
            actions.addView(bClose);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                deleteDocFromCloud(COL_LOCAL_JOBS, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private void showQuickApplyJobDialog(JSONObject job, Runnable onApplied) {
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(6));

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "الاسم الكامل *");
        etName.setText(currentUserName());
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم هاتفك / واتساب *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etExp = ShabramantModelsAndUtils.createInput(activity, "السن والخبرة المختصرة (مثال: 24 سنة - خبرة سنتين)");
        f.addView(etName);
        f.addView(etPhone);
        f.addView(etExp);

        new AlertDialog.Builder(activity)
                .setTitle("تقديم فوري: " + job.optString("title"))
                .setView(f)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال الطلب عبر واتساب ✓", (d, w) -> {
                    String n = etName.getText().toString().trim();
                    String p = etPhone.getText().toString().trim();
                    if (n.isEmpty() || p.isEmpty()) {
                        toast("أدخل الاسم ورقم الهاتف للتقديم");
                        return;
                    }
                    putSafe(job, "applicantsCount", job.optInt("applicantsCount", 0) + 1);
                    upsertDocInCloud(COL_LOCAL_JOBS, job.optString("id"), job);
                    onApplied.run();
                    String msg = "طلب توظيف لوظيفة (" + job.optString("title") + ")\n"
                            + "الاسم: " + n + "\nالهاتف: " + p
                            + (etExp.getText().toString().trim().isEmpty() ? "" : "\nالخبرة: " + etExp.getText().toString().trim());
                    String phone = job.optString("phone");
                    if (!phone.isEmpty()) {
                        ShabramantModelsAndUtils.openWhatsApp(activity, phone, msg, callbacks.getAppName());
                    } else {
                        callbacks.onOpenPrivateChat("job_" + job.optString("id"), job.optString("ownerUid"), "تقديم: " + job.optString("title"));
                    }
                })
                .show();
    }

    private void showPostJobDialog(List<JSONObject> jobs, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "المسمى الوظيفي * (مثال: كاشير شيفت مسائي)");
        EditText etEmp = ShabramantModelsAndUtils.createInput(activity, "اسم المحل / الشركة / العيادة *");
        Spinner spCat = createSpinner(activity, Arrays.copyOfRange(JOB_CATS, 1, JOB_CATS.length));
        Spinner spShift = createSpinner(activity, new String[]{"دوام كامل", "دوام جزئي", "شيفتات", "باليومية / عمولة"});
        EditText etSalary = ShabramantModelsAndUtils.createInput(activity, "الراتب المتوقع (مثال: 5000 جنيه أو حسب الخبرة)");
        EditText etArea = ShabramantModelsAndUtils.createInput(activity, "مكان العمل في شبرامنت");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف / واتساب لاستقبال الطلبات *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etReqs = ShabramantModelsAndUtils.createInput(activity, "الشروط ومواعيد العمل");

        f.addView(etTitle);
        f.addView(etEmp);
        f.addView(createFieldLabel(activity, "مجال الوظيفة:"));
        f.addView(spCat);
        f.addView(createFieldLabel(activity, "نوع الدوام:"));
        f.addView(spShift);
        f.addView(etSalary);
        f.addView(etArea);
        f.addView(etPhone);
        f.addView(etReqs);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("إعلان وظيفة جديدة في شبرامنت")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نشر الوظيفة ✓", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            String emp = etEmp.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            if (title.isEmpty()) { etTitle.setError("اكتب المسمى الوظيفي"); return; }
            if (emp.isEmpty()) { etEmp.setError("اكتب اسم الجهة"); return; }
            if (phone.isEmpty()) { etPhone.setError("أدخل رقم للتواصل"); return; }

            String id = "job_" + UUID.randomUUID().toString().substring(0, 10);
            JSONObject obj = new JSONObject();
            putSafe(obj, "id", id);
            putSafe(obj, "title", title);
            putSafe(obj, "employer", emp);
            putSafe(obj, "category", String.valueOf(spCat.getSelectedItem()));
            putSafe(obj, "shift", String.valueOf(spShift.getSelectedItem()));
            putSafe(obj, "salary", etSalary.getText().toString().trim());
            putSafe(obj, "area", etArea.getText().toString().trim());
            putSafe(obj, "phone", phone);
            putSafe(obj, "requirements", etReqs.getText().toString().trim());
            putSafe(obj, "applicantsCount", 0);
            putSafe(obj, "ownerUid", currentUid());
            putSafe(obj, "ownerName", currentUserName());
            putSafe(obj, "status", callbacks.isAdmin() ? "approved" : "pending");
            putSafe(obj, "createdAtMs", System.currentTimeMillis());

            jobs.add(0, obj);
            saveCachedCollection(prefs, COL_LOCAL_JOBS, jobs);
            upsertDocInCloud(COL_LOCAL_JOBS, id, obj);
            dlg.dismiss();
            toast(callbacks.isAdmin() ? "تم نشر الوظيفة فوراً ✓" : "تم إرسال إعلان الوظيفة للمراجعة ✓");
            onAdded.run();
        });
    }

    // ==================== 4) بنك الخير والتكافل ومتبرعو الدم حسب الفصيلة ====================

    public void showCharityBankSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_CHARITY_BANK)
                && !callbacks.isAdmin()) {
            toast("بنك الخير والتكافل موقوف مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = createCommunitySheet(activity,
                "بنك الخير والتكافل والتبرع بالدم",
                "دليل متبرعي الدم حسب الفصيلة + ركن التكافل والصدقة الجارية بإشراف الإدارة",
                R.drawable.ic_charity_blood, "#DC2626");

        final String[] activeTab = {"blood"}; // blood | takaful
        final String[] selectedBlood = {"الكل"};
        final List<JSONObject> entries = new ArrayList<>(loadCachedCollection(prefs, COL_CHARITY_BANK));

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = dp(10);
        tabRow.setLayoutParams(tLp);

        MaterialButton tabBlood = ShabramantModelsAndUtils.createActionButton(activity, "متبرعو الدم حسب الفصيلة", "#DC2626", "#FFFFFF");
        tabBlood.setLayoutParams(new LinearLayout.LayoutParams(0, dp(40), 1f));
        MaterialButton tabTakaful = ShabramantModelsAndUtils.createActionButton(activity, "ركن التكافل والصدقة", "#E2E8F0", "#1E293B");
        LinearLayout.LayoutParams ttLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        ttLp.setMarginStart(dp(8));
        tabTakaful.setLayoutParams(ttLp);
        tabRow.addView(tabBlood);
        tabRow.addView(tabTakaful);
        h.body.addView(tabRow);

        LinearLayout contentHost = new LinearLayout(activity);
        contentHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(contentHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            boolean isBlood = "blood".equals(activeTab[0]);
            tabBlood.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(isBlood ? "#DC2626" : "#E2E8F0")));
            tabBlood.setTextColor(Color.parseColor(isBlood ? "#FFFFFF" : "#1E293B"));
            tabTakaful.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(!isBlood ? "#0F6E56" : "#E2E8F0")));
            tabTakaful.setTextColor(Color.parseColor(!isBlood ? "#FFFFFF" : "#1E293B"));

            contentHost.removeAllViews();
            String myUid = currentUid();
            boolean isAdmin = callbacks.isAdmin();

            if (isBlood) {
                LinearLayout btnRow = new LinearLayout(activity);
                btnRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                brLp.bottomMargin = dp(10);
                btnRow.setLayoutParams(brLp);

                MaterialButton bReg = ShabramantModelsAndUtils.createActionButton(activity, "+ سجّل كمتبرع بالدم", "#0F6E56", "#FFFFFF");
                bReg.setLayoutParams(new LinearLayout.LayoutParams(0, dp(40), 1f));
                bReg.setOnClickListener(v -> requireVerifiedToPublish(
                        activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                        callbacks::onRequireGoogleSignIn,
                        () -> showRegisterBloodDonorDialog(entries, render[0])));

                MaterialButton bUrg = ShabramantModelsAndUtils.createActionButton(activity, "نداء دم عاجل!", "#DC2626", "#FFFFFF");
                LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
                uLp.setMarginStart(dp(8));
                bUrg.setLayoutParams(uLp);
                bUrg.setOnClickListener(v -> {
                    h.dialog.dismiss();
                    callbacks.onOpenBloodUrgentDialog();
                });

                btnRow.addView(bReg);
                btnRow.addView(bUrg);
                contentHost.addView(btnRow);

                LinearLayout bloodFilterHost = new LinearLayout(activity);
                bloodFilterHost.setOrientation(LinearLayout.VERTICAL);
                contentHost.addView(bloodFilterHost);
                buildFilterChipsRow(activity, bloodFilterHost, BLOOD_TYPES, selectedBlood[0], chosen -> {
                    selectedBlood[0] = chosen;
                    render[0].run();
                });

                int shown = 0;
                for (JSONObject o : entries) {
                    if (!"blood_donor".equals(o.optString("entryType"))) continue;
                    String status = o.optString("status", "approved");
                    boolean isMine = !myUid.isEmpty() && myUid.equals(o.optString("ownerUid"));
                    if (!isAdmin && !isMine && !"approved".equals(status)) continue;
                    String bt = o.optString("bloodType");
                    if (!"الكل".equals(selectedBlood[0]) && !selectedBlood[0].equals(bt)) continue;
                    shown++;
                    contentHost.addView(buildBloodDonorCard(o, isMine, isAdmin, () -> {
                        saveCachedCollection(prefs, COL_CHARITY_BANK, entries);
                        render[0].run();
                    }, () -> {
                        entries.remove(o);
                        saveCachedCollection(prefs, COL_CHARITY_BANK, entries);
                        render[0].run();
                    }));
                }
                if (shown == 0) {
                    addEmptyState(activity, contentHost,
                            "لا يوجد متبرعون مسجلون لهذه الفصيلة بعد — سجّل فصيلتك الآن ليصلك تنبيه عاجل عند احتياج أي جار لك في شبرامنت!");
                }
            } else {
                TextView tvNote = new TextView(activity);
                tvNote.setText("جميع حالات التكافل والصدقة تخضع لمراجعة وإشراف الإدارة 100% حفاظاً على كرامة وخصوصية الأسر.");
                tvNote.setTextSize(12f);
                tvNote.setTextColor(Color.parseColor("#065F46"));
                tvNote.setPadding(dp(10), dp(8), dp(10), dp(8));
                tvNote.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#D1FAE5"));
                LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                nLp.bottomMargin = dp(10);
                tvNote.setLayoutParams(nLp);
                contentHost.addView(tvNote);

                MaterialButton bAdd = ShabramantModelsAndUtils.createActionButton(
                        activity, "+ تبرع بغرض مجاني أو أضف مبادرة خير", "#0F6E56", "#FFFFFF");
                LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
                aLp.bottomMargin = dp(10);
                bAdd.setLayoutParams(aLp);
                bAdd.setOnClickListener(v -> requireVerifiedToPublish(
                        activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                        callbacks::onRequireGoogleSignIn,
                        () -> showAddCharityDialog(entries, render[0])));
                contentHost.addView(bAdd);

                int shown = 0;
                for (JSONObject o : entries) {
                    if ("blood_donor".equals(o.optString("entryType"))) continue;
                    String status = o.optString("status", "pending");
                    boolean isMine = !myUid.isEmpty() && myUid.equals(o.optString("ownerUid"));
                    if (!isAdmin && !isMine && !"approved".equals(status)) continue;
                    shown++;
                    contentHost.addView(buildCharityItemCard(o, isMine, isAdmin, () -> {
                        saveCachedCollection(prefs, COL_CHARITY_BANK, entries);
                        render[0].run();
                    }, () -> {
                        entries.remove(o);
                        saveCachedCollection(prefs, COL_CHARITY_BANK, entries);
                        render[0].run();
                    }));
                }
                if (shown == 0) {
                    addEmptyState(activity, contentHost,
                            "لا توجد مبادرات أو تبرعات منشورة حالياً — تبرّع بجهاز أو دواء غير مستعمل أو ملابس مدرسية لوجه الله.");
                }
            }
        };

        tabBlood.setOnClickListener(v -> { activeTab[0] = "blood"; render[0].run(); });
        tabTakaful.setOnClickListener(v -> { activeTab[0] = "takaful"; render[0].run(); });

        render[0].run();
        h.dialog.show();
        fetchCollectionFromCloud(prefs, COL_CHARITY_BANK, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            entries.clear();
            entries.addAll(fresh);
            render[0].run();
        });
    }

    private View buildBloodDonorCard(JSONObject o, boolean isMine, boolean isAdmin,
                                     Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = createItemCard(activity);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(row);

        String id = o.optString("id");
        String bt = o.optString("bloodType", "O+");
        String name = o.optString("title", "متبرع كريم");
        String area = o.optString("area");
        String phone = o.optString("phone");

        TextView tvBt = new TextView(activity);
        tvBt.setText(bt);
        tvBt.setTextSize(17f);
        tvBt.setTypeface(null, Typeface.BOLD);
        tvBt.setTextColor(Color.WHITE);
        tvBt.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(50), dp(50));
        bLp.setMarginEnd(dp(10));
        tvBt.setLayoutParams(bLp);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#DC2626"));
        bg.setCornerRadius(dp(14));
        tvBt.setBackground(bg);
        row.addView(tvBt);

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvN = new TextView(activity);
        tvN.setText(name);
        tvN.setTextSize(14.5f);
        tvN.setTypeface(null, Typeface.BOLD);
        tvN.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        col.addView(tvN);

        TextView tvA = new TextView(activity);
        tvA.setText((area.isEmpty() ? "شبرامنت" : area) + " • متاح للتبرع العاجل ✓");
        tvA.setTextSize(12f);
        tvA.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        col.addView(tvA);
        row.addView(col);

        if (!phone.isEmpty()) {
            MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#DC2626", "#FFFFFF");
            bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
            row.addView(bCall);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                deleteDocFromCloud(COL_CHARITY_BANK, id);
                onRemoved.run();
            });
            row.addView(bDel);
        }
        return card;
    }

    private View buildCharityItemCard(JSONObject o, boolean isMine, boolean isAdmin,
                                      Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(root);

        String id = o.optString("id");
        String title = o.optString("title");
        String cat = o.optString("category");
        String desc = o.optString("description");
        String area = o.optString("area");
        String phone = o.optString("phone");
        String ownerUid = o.optString("ownerUid");
        String status = o.optString("status", "pending");

        TextView tvT = new TextView(activity);
        tvT.setText(title);
        tvT.setTextSize(15f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        root.addView(tvT);

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setPadding(0, dp(4), 0, dp(4));
        if (!cat.isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, cat, "#E1F5EE", "#0F6E56"));
        }
        if ("pending".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "بانتظار اعتماد الإدارة", "#FEF3C7", "#92400E"));
        } else if ("closed".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "تم التسليم بحمد الله ✓", "#DCFCE7", "#166534"));
        }
        root.addView(badges);

        if (!desc.isEmpty()) {
            TextView tvD = new TextView(activity);
            tvD.setText(desc + (area.isEmpty() ? "" : "\nالمنطقة: " + area));
            tvD.setTextSize(12.5f);
            tvD.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            root.addView(tvD);
        }

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);

        if (!"closed".equals(status)) {
            MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "تواصل خاص", "#0F6E56", "#FFFFFF");
            bChat.setOnClickListener(v -> callbacks.onOpenPrivateChat("charity_" + id, ownerUid, "خير: " + title));
            actions.addView(bChat);
            if (!phone.isEmpty()) {
                MaterialButton bWa = ShabramantModelsAndUtils.createActionButton(activity, "واتساب", "#166534", "#FFFFFF");
                bWa.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, phone, "بخصوص مبادرة الخير: " + title, callbacks.getAppName()));
                actions.addView(bWa);
            }
        }
        if (isAdmin && "pending".equals(status)) {
            MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ✓", "#059669", "#FFFFFF");
            bApp.setOnClickListener(v -> {
                putSafe(o, "status", "approved");
                upsertDocInCloud(COL_CHARITY_BANK, id, o);
                onChanged.run();
            });
            actions.addView(bApp);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                deleteDocFromCloud(COL_CHARITY_BANK, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }
        root.addView(actions);
        return card;
    }

    private void showRegisterBloodDonorDialog(List<JSONObject> entries, Runnable onAdded) {
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(6));

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "الاسم *");
        etName.setText(currentUserName());
        Spinner spBlood = createSpinner(activity, Arrays.copyOfRange(BLOOD_TYPES, 1, BLOOD_TYPES.length));
        EditText etArea = ShabramantModelsAndUtils.createInput(activity, "المنطقة داخل شبرامنت");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف للطوارئ *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);

        f.addView(etName);
        f.addView(createFieldLabel(activity, "فصيلة دمك:"));
        f.addView(spBlood);
        f.addView(etArea);
        f.addView(etPhone);

        new AlertDialog.Builder(activity)
                .setTitle("التسجيل كمتبرع بالدم في شبرامنت")
                .setView(f)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تسجيل وتفعيل تنبيه الفصيلة ✓", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (name.isEmpty() || phone.isEmpty()) {
                        toast("أدخل الاسم ورقم الهاتف");
                        return;
                    }
                    String bt = String.valueOf(spBlood.getSelectedItem());
                    String id = "bld_" + UUID.randomUUID().toString().substring(0, 10);
                    JSONObject obj = new JSONObject();
                    putSafe(obj, "id", id);
                    putSafe(obj, "entryType", "blood_donor");
                    putSafe(obj, "title", name);
                    putSafe(obj, "bloodType", bt);
                    putSafe(obj, "area", etArea.getText().toString().trim());
                    putSafe(obj, "phone", phone);
                    putSafe(obj, "ownerUid", currentUid());
                    putSafe(obj, "ownerName", name);
                    putSafe(obj, "status", "approved");
                    putSafe(obj, "createdAtMs", System.currentTimeMillis());

                    entries.add(0, obj);
                    saveCachedCollection(prefs, COL_CHARITY_BANK, entries);
                    upsertDocInCloud(COL_CHARITY_BANK, id, obj);
                    // اشتراك تلقائي في قناة إشعارات فصيلة الدم
                    try {
                        String topic = "blood_type_" + bt.toLowerCase(Locale.US)
                                .replace("+", "_pos").replace("-", "_neg");
                        FirebaseMessaging.getInstance().subscribeToTopic(topic);
                    } catch (Throwable ignored) {}
                    toast("جزاك الله خيراً! تم تسجيلك كمتبرع لفصيلة " + bt + " ✓");
                    onAdded.run();
                })
                .show();
    }

    private void showAddCharityDialog(List<JSONObject> entries, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        Spinner spCat = createSpinner(activity, CHARITY_CATS);
        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "عنوان التبرع أو المبادرة * (مثال: كرسي متحرك مجاني)");
        EditText etDesc = ShabramantModelsAndUtils.createInput(activity, "التفاصيل (للتبرعات أو التواصل السري مع الإدارة)");
        EditText etArea = ShabramantModelsAndUtils.createInput(activity, "المنطقة داخل شبرامنت");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم التواصل (اختياري — يمكن التواصل عبر الشات)");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);

        f.addView(createFieldLabel(activity, "نوع المبادرة:"));
        f.addView(spCat);
        f.addView(etTitle);
        f.addView(etDesc);
        f.addView(etArea);
        f.addView(etPhone);

        new AlertDialog.Builder(activity)
                .setTitle("إضافة مبادرة في بنك الخير")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال للإدارة ✓", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    if (title.isEmpty()) { toast("اكتب عنوان المبادرة"); return; }
                    String id = "chr_" + UUID.randomUUID().toString().substring(0, 10);
                    JSONObject obj = new JSONObject();
                    putSafe(obj, "id", id);
                    putSafe(obj, "entryType", "takaful");
                    putSafe(obj, "category", String.valueOf(spCat.getSelectedItem()));
                    putSafe(obj, "title", title);
                    putSafe(obj, "description", etDesc.getText().toString().trim());
                    putSafe(obj, "area", etArea.getText().toString().trim());
                    putSafe(obj, "phone", etPhone.getText().toString().trim());
                    putSafe(obj, "ownerUid", currentUid());
                    putSafe(obj, "ownerName", currentUserName());
                    putSafe(obj, "status", callbacks.isAdmin() ? "approved" : "pending");
                    putSafe(obj, "createdAtMs", System.currentTimeMillis());

                    entries.add(0, obj);
                    saveCachedCollection(prefs, COL_CHARITY_BANK, entries);
                    upsertDocInCloud(COL_CHARITY_BANK, id, obj);
                    toast(callbacks.isAdmin()
                            ? "تم نشر المبادرة في بنك الخير ✓"
                            : "جزاك الله خيراً! تم الإرسال للمراجعة حفاظاً على سرية وخصوصية المستفيدين ✓");
                    onAdded.run();
                })
                .show();
    }

    // ==================== أدوات مشتركة قابلة لإعادة الاستخدام بين وحدات المجتمع الـ 8 ====================

    interface CollectionCallback {
        void onLoaded(@NonNull List<JSONObject> items);
    }

    interface BackendSender {
        void send(@NonNull JSONObject payload, boolean requireToken, @NonNull BackendCallback callback);
    }

    interface IntDeltaCb {
        void onDelta(int delta);
    }

    static final class SheetHolder {
        final BottomSheetDialog dialog;
        final LinearLayout body;

        SheetHolder(BottomSheetDialog dialog, LinearLayout body) {
            this.dialog = dialog;
            this.body = body;
        }
    }

    static final class PhotoPickerBlock {
        final MaterialCardView card;
        final ImageView ivPreview;
        final EditText etUrl;
        final TextView tvStatus;
        final MaterialButton btnPick;

        PhotoPickerBlock(MaterialCardView card, ImageView ivPreview, EditText etUrl,
                         TextView tvStatus, MaterialButton btnPick) {
            this.card = card;
            this.ivPreview = ivPreview;
            this.etUrl = etUrl;
            this.tvStatus = tvStatus;
            this.btnPick = btnPick;
        }
    }

    static SheetHolder createCommunitySheet(@NonNull AppCompatActivity act,
                                            @NonNull String title,
                                            @NonNull String subtitle,
                                            int iconRes,
                                            @NonNull String accentHex) {
        BottomSheetDialog sheet = new BottomSheetDialog(act);
        boolean night = ShabramantModelsAndUtils.isNightMode(act);
        int bgColor = night ? Color.parseColor("#141922") : Color.parseColor("#FFFFFF");

        LinearLayout outer = new LinearLayout(act);
        outer.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable topBg = new GradientDrawable();
        topBg.setColor(bgColor);
        float r = dp(act, 22);
        topBg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        outer.setBackground(topBg);

        // مقبض السحب
        View handle = new View(act);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(act, 40), dp(act, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.topMargin = dp(act, 10);
        hLp.bottomMargin = dp(act, 8);
        handle.setLayoutParams(hLp);
        GradientDrawable hBg = new GradientDrawable();
        hBg.setColor(night ? Color.parseColor("#334155") : Color.parseColor("#CBD5E1"));
        hBg.setCornerRadius(dp(act, 4));
        handle.setBackground(hBg);
        outer.addView(handle);

        // الرأس
        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(act, 16), dp(act, 4), dp(act, 16), dp(act, 10));

        MaterialCardView iconBox = new MaterialCardView(act);
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(act, 42), dp(act, 42));
        ibLp.setMarginEnd(dp(act, 12));
        iconBox.setLayoutParams(ibLp);
        iconBox.setRadius(dp(act, 12));
        iconBox.setCardElevation(0f);
        iconBox.setCardBackgroundColor(Color.parseColor(accentHex));
        ImageView iv = new ImageView(act);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(act, 22), dp(act, 22));
        ivLp.gravity = Gravity.CENTER;
        iv.setLayoutParams(ivLp);
        iv.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(Color.WHITE));
        iconBox.addView(iv);
        header.addView(iconBox);

        LinearLayout titleCol = new LinearLayout(act);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvT = new TextView(act);
        tvT.setText(title);
        tvT.setTextSize(16.5f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(act));
        titleCol.addView(tvT);

        TextView tvS = new TextView(act);
        tvS.setText(subtitle);
        tvS.setTextSize(12f);
        tvS.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(act));
        titleCol.addView(tvS);
        header.addView(titleCol);

        TextView tvClose = new TextView(act);
        tvClose.setText("✕");
        tvClose.setTextSize(16f);
        tvClose.setTypeface(null, Typeface.BOLD);
        tvClose.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(act));
        tvClose.setPadding(dp(act, 10), dp(act, 6), dp(act, 6), dp(act, 6));
        tvClose.setOnClickListener(v -> sheet.dismiss());
        header.addView(tvClose);
        outer.addView(header);

        NestedScrollView scroll = new NestedScrollView(act);
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(act, 16), dp(act, 4), dp(act, 16), dp(act, 22));
        scroll.addView(body);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        ViewCompat.setOnApplyWindowInsetsListener(outer, (v, insets) -> {
            Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            body.setPadding(dp(act, 16), dp(act, 4), dp(act, 16), dp(act, 22) + nav.bottom);
            return insets;
        });

        sheet.setContentView(outer);
        sheet.setOnShowListener(d -> {
            View bottom = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottom != null) {
                bottom.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> beh = BottomSheetBehavior.from(bottom);
                beh.setState(BottomSheetBehavior.STATE_EXPANDED);
                beh.setSkipCollapsed(true);
            }
        });
        return new SheetHolder(sheet, body);
    }

    static PhotoPickerBlock createPhotoPickerBlock(@NonNull AppCompatActivity act, @NonNull Runnable onPickClick) {
        boolean night = ShabramantModelsAndUtils.isNightMode(act);
        MaterialCardView card = new MaterialCardView(act);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(act, 10);
        card.setLayoutParams(cLp);
        card.setRadius(dp(act, 14));
        card.setCardElevation(0f);
        ShabramantModelsAndUtils.applyCardTheme(act, card);

        LinearLayout inner = new LinearLayout(act);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(act, 10), dp(act, 10), dp(act, 10), dp(act, 8));
        card.addView(inner);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        inner.addView(row);

        MaterialCardView pvCard = new MaterialCardView(act);
        LinearLayout.LayoutParams pvLp = new LinearLayout.LayoutParams(dp(act, 68), dp(act, 68));
        pvLp.setMarginEnd(dp(act, 10));
        pvCard.setLayoutParams(pvLp);
        pvCard.setRadius(dp(act, 12));
        pvCard.setCardElevation(0f);
        pvCard.setCardBackgroundColor(night ? Color.parseColor("#252E3C") : Color.parseColor("#F1F5F9"));

        ImageView ivPreview = new ImageView(act);
        ivPreview.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        ivPreview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        ivPreview.setImageResource(R.drawable.ic_add_photo);
        ivPreview.setColorFilter(ShabramantModelsAndUtils.secondaryTextColor(act));
        pvCard.addView(ivPreview);
        row.addView(pvCard);

        MaterialButton btnPick = ShabramantModelsAndUtils.createActionButton(
                act, "اختر صورة من المعرض", "#0F6E56", "#FFFFFF");
        btnPick.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 40), 1f));
        btnPick.setIconResource(R.drawable.ic_add_photo);
        btnPick.setIconTint(ColorStateList.valueOf(Color.WHITE));
        btnPick.setIconSize(dp(act, 16));
        btnPick.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        btnPick.setOnClickListener(v -> onPickClick.run());
        row.addView(btnPick);

        TextView tvStatus = new TextView(act);
        tvStatus.setText("أضف صورة واضحة من المعرض (اختياري) أو الصق رابط صورة مباشر.");
        tvStatus.setTextSize(11.5f);
        tvStatus.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(act));
        tvStatus.setPadding(0, dp(act, 6), 0, dp(act, 4));
        inner.addView(tvStatus);

        EditText etUrl = ShabramantModelsAndUtils.createInput(act, "رابط الصورة (يُملأ تلقائياً عند الرفع)");
        etUrl.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        etUrl.setTextSize(12f);
        etUrl.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String u = s == null ? "" : s.toString().trim();
                if ((u.startsWith("http://") || u.startsWith("https://"))
                        && !act.isFinishing() && !act.isDestroyed()) {
                    ivPreview.clearColorFilter();
                    ivPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    Glide.with(act).load(u).centerCrop().into(ivPreview);
                }
            }
        });
        inner.addView(etUrl);

        return new PhotoPickerBlock(card, ivPreview, etUrl, tvStatus, btnPick);
    }

    static void uploadCommunityPhoto(@NonNull AppCompatActivity act,
                                     @NonNull BackendSender sender,
                                     @NonNull Uri uri,
                                     @NonNull EditText targetInput,
                                     @NonNull ImageView targetPreview,
                                     TextView targetStatus,
                                     MaterialButton pickBtn,
                                     AlertDialog hostDialog,
                                     @NonNull IntDeltaCb deltaCb) {
        deltaCb.onDelta(1);
        if (pickBtn != null) pickBtn.setEnabled(false);
        if (hostDialog != null && hostDialog.isShowing() && hostDialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            hostDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        }
        if (targetStatus != null) {
            targetStatus.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(act));
            targetStatus.setText("جاري ضغط ورفع الصورة...");
        }
        targetPreview.clearColorFilter();
        targetPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Glide.with(act).load(uri).centerCrop().into(targetPreview);

        new Thread(() -> {
            String base64 = compressUriToBase64(act, uri, 900, 80);
            act.runOnUiThread(() -> {
                if (act.isFinishing() || act.isDestroyed()) {
                    deltaCb.onDelta(-1);
                    return;
                }
                if (base64 == null || base64.isEmpty()) {
                    finishCommunityUpload(pickBtn, hostDialog, deltaCb);
                    if (targetStatus != null) {
                        targetStatus.setTextColor(ShabramantModelsAndUtils.dangerTextColor(act));
                        targetStatus.setText("تعذر ضغط الصورة المختارة");
                    }
                    return;
                }
                JSONObject payload = new JSONObject();
                try {
                    payload.put("action", "upload_image");
                    payload.put("image_type", "cover");
                    payload.put("mime_type", "image/jpeg");
                    payload.put("image_base64", base64);
                } catch (JSONException e) {
                    finishCommunityUpload(pickBtn, hostDialog, deltaCb);
                    return;
                }
                sender.send(payload, true, new BackendCallback() {
                    @Override
                    public void onSuccess(JSONObject json) {
                        finishCommunityUpload(pickBtn, hostDialog, deltaCb);
                        String url = ShabramantModelsAndUtils.firstNonEmpty(
                                ShabramantModelsAndUtils.optCleanString(json, "url"),
                                ShabramantModelsAndUtils.optCleanString(json, "image_url"),
                                ShabramantModelsAndUtils.optCleanString(json, "imageUrl"));
                        if (!url.isEmpty()) {
                            targetInput.setText(url);
                            if (targetStatus != null) {
                                targetStatus.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(act));
                                targetStatus.setText("تم رفع الصورة بنجاح ✓");
                            }
                        } else if (targetStatus != null) {
                            targetStatus.setTextColor(ShabramantModelsAndUtils.dangerTextColor(act));
                            targetStatus.setText("تعذر الحصول على رابط الصورة");
                        }
                    }

                    @Override
                    public void onError(String message) {
                        finishCommunityUpload(pickBtn, hostDialog, deltaCb);
                        if (targetStatus != null) {
                            targetStatus.setTextColor(ShabramantModelsAndUtils.dangerTextColor(act));
                            targetStatus.setText("فشل رفع الصورة: " + message);
                        }
                    }
                });
            });
        }).start();
    }

    private static void finishCommunityUpload(MaterialButton pickBtn, AlertDialog dlg, IntDeltaCb deltaCb) {
        deltaCb.onDelta(-1);
        if (pickBtn != null) pickBtn.setEnabled(true);
        if (dlg != null && dlg.isShowing() && dlg.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
        }
    }

    private static String compressUriToBase64(Context ctx, Uri uri, int maxDim, int quality) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int inSample = 1;
            while ((bounds.outWidth / inSample) > maxDim * 2 || (bounds.outHeight / inSample) > maxDim * 2) {
                inSample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = inSample;
            Bitmap orig;
            try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                orig = BitmapFactory.decodeStream(in, null, opts);
            }
            if (orig == null) return null;
            int w = orig.getWidth();
            int h = orig.getHeight();
            Bitmap scaled = orig;
            if (w > maxDim || h > maxDim) {
                float ratio = Math.min((float) maxDim / w, (float) maxDim / h);
                scaled = Bitmap.createScaledBitmap(orig, Math.max(1, Math.round(w * ratio)),
                        Math.max(1, Math.round(h * ratio)), true);
                if (scaled != orig) orig.recycle();
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, bos);
            scaled.recycle();
            return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final java.util.Map<String, java.util.Set<String>> VERIFIED_OWNERS_BY_CAT =
            Collections.synchronizedMap(new java.util.HashMap<>());

    public static void updateVerifiedBusinessOwners(@NonNull List<ShabramantModelsAndUtils.ServiceItem> services) {
        java.util.Map<String, java.util.Set<String>> byCat = new java.util.HashMap<>();
        for (ShabramantModelsAndUtils.ServiceItem s : services) {
            if (s == null) continue;
            String cat = TextUtils.isEmpty(s.category) ? "_all" : s.category;
            java.util.Set<String> set = byCat.get(cat);
            if (set == null) {
                set = new java.util.HashSet<>();
                byCat.put(cat, set);
            }
            if (s.verified && "approved".equals(s.status) && !TextUtils.isEmpty(s.ownerUid)) {
                set.add(s.ownerUid);
            }
        }
        synchronized (VERIFIED_OWNERS_BY_CAT) {
            for (java.util.Map.Entry<String, java.util.Set<String>> entry : byCat.entrySet()) {
                VERIFIED_OWNERS_BY_CAT.put(entry.getKey(), entry.getValue());
            }
        }
    }

    public static boolean isVerifiedBusinessOwnerUid(String uid) {
        if (TextUtils.isEmpty(uid)) return false;
        synchronized (VERIFIED_OWNERS_BY_CAT) {
            for (java.util.Set<String> set : VERIFIED_OWNERS_BY_CAT.values()) {
                if (set != null && set.contains(uid)) return true;
            }
        }
        return false;
    }

    /**
     * بوابة التوثيق الإلزامية قبل نشر أي محتوى أو تعليق أو صورة أو إعلان في التطبيق.
     * - المدير والمشرفون مسموح لهم دائماً.
     * - الحسابات المجمّدة إدارياً ممنوعة دائماً.
     * - عند تفعيل قصر النشر على الموثّقين: يُسمح فقط لمن يملك شارة التوثيق (verifiedMember) من الأدمن أو نشاط تجاري موثّق.
     */
    public static void requireVerifiedToPublish(
            @NonNull AppCompatActivity act,
            boolean isSignedInWithGoogle,
            boolean isAdmin,
            @NonNull java.util.function.Consumer<Runnable> requireGoogleSignIn,
            @NonNull Runnable onAllowed) {
        if (act.isFinishing() || act.isDestroyed()) return;
        String uid = currentUid();
        if (!isSignedInWithGoogle || TextUtils.isEmpty(uid)) {
            requireGoogleSignIn.accept(() -> requireVerifiedToPublish(act, true, isAdmin, requireGoogleSignIn, onAllowed));
            return;
        }
        if (isAdmin) {
            onAllowed.run();
            return;
        }
        SharedPreferences cachePrefs = act.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
        Runnable evaluateCached = () -> {
            if (act.isFinishing() || act.isDestroyed()) return;
            JSONObject cached = readCachedUserProfile(cachePrefs, uid);
            evaluateVerificationAndProceed(act, cachePrefs, uid, cached, onAllowed);
        };

        try {
            FirebaseFirestore.getInstance()
                    .collection(ShabramantSocialProfileHelper.COL_USER_PROFILES)
                    .document(uid)
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (act.isFinishing() || act.isDestroyed()) return;
                        JSONObject prof = readCachedUserProfile(cachePrefs, uid);
                        if (doc != null && doc.exists() && doc.getData() != null) {
                            prof = mapToJson(doc.getData());
                            cachePrefs.edit().putString("profile_" + uid, prof.toString()).apply();
                        }
                        evaluateVerificationAndProceed(act, cachePrefs, uid, prof, onAllowed);
                    })
                    .addOnFailureListener(e -> evaluateCached.run());
        } catch (Throwable t) {
            evaluateCached.run();
        }
    }

    private static JSONObject readCachedUserProfile(@NonNull SharedPreferences prefs, @NonNull String uid) {
        String raw = prefs.getString("profile_" + uid, "");
        if (!raw.isEmpty()) {
            try { return new JSONObject(raw); } catch (Exception ignored) {}
        }
        return new JSONObject();
    }

    private static void evaluateVerificationAndProceed(
            @NonNull AppCompatActivity act,
            @NonNull SharedPreferences cachePrefs,
            @NonNull String uid,
            @NonNull JSONObject prof,
            @NonNull Runnable onAllowed) {
        if (prof.optBoolean("blocked", false)) {
            Toast.makeText(act, "حسابك مجمّد مؤقتاً من الإدارة ولا يمكنك النشر حالياً.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!ShabramantFeatureControls.isEnabled(act, ShabramantFeatureControls.FLAG_VERIFIED_ONLY_PUBLISH)) {
            onAllowed.run();
            return;
        }
        boolean isVerified = prof.optBoolean("verifiedMember", false) || isVerifiedBusinessOwnerUid(uid);
        if (isVerified) {
            onAllowed.run();
            return;
        }
        showVerificationRequiredDialog(act, cachePrefs, uid, prof);
    }

    public static void showVerificationRequiredDialog(
            @NonNull AppCompatActivity act,
            @NonNull SharedPreferences cachePrefs,
            @NonNull String uid,
            @NonNull JSONObject existingProf) {
        if (act.isFinishing() || act.isDestroyed()) return;
        boolean alreadyRequested = existingProf.optBoolean("verificationRequested", false);
        String msg = alreadyRequested
                ? "تم إرسال طلب توثيق حسابك بنجاح وهو قيد المراجعة حالياً من قِبل المدير العام ⏳.\n\nبمجرد اعتماد التوثيق، ستتمكن من النشر والتعليق ورفع الصور في الجروب العام وكل أقسام شبرامنت لايف."
                : "للحفاظ على أمان وموثوقية مجتمع شبرامنت لايف، يُسمح بالنشر أو التعليق أو رفع الصور للأشخاص الموثّقين فقط ✓.\n\nاضغط «طلب توثيق حسابي» لإرسال بياناتك للمدير العام لتفعيل شارة التوثيق لحسابك فوراً.";

        AlertDialog.Builder b = new AlertDialog.Builder(act)
                .setTitle("النشر متاح للأشخاص الموثّقين فقط 🛡️")
                .setMessage(msg)
                .setNegativeButton("حسناً", null);
        if (!alreadyRequested) {
            b.setPositiveButton("طلب توثيق حسابي ✓", (d, w) -> showRequestVerificationForm(act, cachePrefs, uid, existingProf));
        } else {
            b.setNeutralButton("تحديث بيانات الطلب", (d, w) -> showRequestVerificationForm(act, cachePrefs, uid, existingProf));
        }
        b.show();
    }

    public static void showRequestVerificationForm(
            @NonNull AppCompatActivity act,
            @NonNull SharedPreferences cachePrefs,
            @NonNull String uid,
            @NonNull JSONObject existingProf) {
        if (act.isFinishing() || act.isDestroyed() || TextUtils.isEmpty(uid)) return;
        ScrollView sv = new ScrollView(act);
        LinearLayout form = new LinearLayout(act);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(act, 20), dp(act, 12), dp(act, 20), dp(act, 8));
        sv.addView(form);

        FirebaseUser fu = FirebaseAuth.getInstance().getCurrentUser();
        String defName = existingProf.optString("displayName");
        if (defName.isEmpty() && fu != null && !TextUtils.isEmpty(fu.getDisplayName())) {
            defName = fu.getDisplayName().trim();
        }
        EditText etName = ShabramantModelsAndUtils.createInput(act, "الاسم الحقيقي الثلاثي *");
        etName.setText(defName);

        EditText etPhone = ShabramantModelsAndUtils.createInput(act, "رقم هاتف / واتساب للتأكيد *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        etPhone.setText(existingProf.optString("verificationPhone", existingProf.optString("phone")));

        EditText etArea = ShabramantModelsAndUtils.createInput(act, "المنطقة داخل شبرامنت (مثال: طريق المريوطية)");
        etArea.setText(existingProf.optString("neighborhood"));

        EditText etNote = ShabramantModelsAndUtils.createInput(act, "المهنة أو ملاحظة تعريفية للمدير العام");
        etNote.setText(existingProf.optString("verificationNote", existingProf.optString("profession")));

        form.addView(etName);
        form.addView(etPhone);
        form.addView(etArea);
        form.addView(etNote);

        AlertDialog dlg = new AlertDialog.Builder(act)
                .setTitle("طلب توثيق الحساب ✓")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال الطلب للإدارة ✓", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            if (name.isEmpty()) { etName.setError("اكتب اسمك الحقيقي"); return; }
            if (phone.length() < 8) { etPhone.setError("أدخل رقم هاتف صحيح"); return; }

            JSONObject updated = existingProf;
            putSafe(updated, "uid", uid);
            putSafe(updated, "displayName", name);
            putSafe(updated, "phone", phone);
            putSafe(updated, "verificationPhone", phone);
            putSafe(updated, "neighborhood", etArea.getText().toString().trim());
            putSafe(updated, "verificationNote", etNote.getText().toString().trim());
            if (updated.optString("profession").isEmpty()) {
                putSafe(updated, "profession", etNote.getText().toString().trim());
            }
            if (fu != null && !TextUtils.isEmpty(fu.getEmail())) {
                putSafe(updated, "email", fu.getEmail());
            }
            if (fu != null && fu.getPhotoUrl() != null && updated.optString("photoUrl").isEmpty()) {
                putSafe(updated, "photoUrl", fu.getPhotoUrl().toString());
            }
            putSafe(updated, "verificationRequested", true);
            putSafe(updated, "verificationRequestedAtMs", System.currentTimeMillis());
            putSafe(updated, "updatedAtMs", System.currentTimeMillis());

            cachePrefs.edit().putString("profile_" + uid, updated.toString()).apply();
            upsertDocInCloud(ShabramantSocialProfileHelper.COL_USER_PROFILES, uid, updated);
            dlg.dismiss();
            Toast.makeText(act, "تم إرسال طلب توثيق حسابك للمدير العام بنجاح ✓", Toast.LENGTH_LONG).show();
        });
    }

    static void showFullPhotoDialog(@NonNull AppCompatActivity act, String title, String subtitle, String url) {
        showFullPhotoDialog(act, title, subtitle, url, false, null);
    }

    static void showFullPhotoDialog(@NonNull AppCompatActivity act, String title, String subtitle, String url,
                                    boolean canDeletePhoto, Runnable onDeletePhoto) {
        if (act.isFinishing() || act.isDestroyed() || TextUtils.isEmpty(url)) return;
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(act, 14), dp(act, 14), dp(act, 14), dp(act, 10));

        ImageView iv = new ImageView(act);
        iv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(dp(act, 360));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Glide.with(act).load(url).into(iv);
        root.addView(iv);

        if (!TextUtils.isEmpty(title)) {
            TextView tvT = new TextView(act);
            tvT.setText(title);
            tvT.setTextSize(16f);
            tvT.setTypeface(null, Typeface.BOLD);
            tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(act));
            tvT.setPadding(0, dp(act, 10), 0, dp(act, 2));
            root.addView(tvT);
        }
        if (!TextUtils.isEmpty(subtitle)) {
            TextView tvS = new TextView(act);
            tvS.setText(subtitle);
            tvS.setTextSize(13f);
            tvS.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(act));
            root.addView(tvS);
        }
        AlertDialog.Builder bld = new AlertDialog.Builder(act)
                .setView(root)
                .setPositiveButton("إغلاق", null);
        if (canDeletePhoto && onDeletePhoto != null) {
            bld.setNegativeButton("حذف الصورة 🗑️", (d, w) -> new AlertDialog.Builder(act)
                    .setTitle("تأكيد حذف الصورة")
                    .setMessage("هل تريد حذف هذه الصورة نهائياً؟")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("حذف نهائي", (d2, w2) -> onDeletePhoto.run())
                    .show());
        }
        bld.show();
    }

    static void buildFilterChipsRow(@NonNull AppCompatActivity act,
                                    @NonNull LinearLayout host,
                                    @NonNull String[] labels,
                                    @NonNull String active,
                                    @NonNull java.util.function.Consumer<String> onSelect) {
        host.removeAllViews();
        boolean night = ShabramantModelsAndUtils.isNightMode(act);
        HorizontalScrollView hsv = new HorizontalScrollView(act);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(act, 10));
        hsv.addView(row);

        for (String lbl : labels) {
            boolean sel = lbl.equals(active);
            TextView chip = new TextView(act);
            chip.setText(lbl);
            chip.setTextSize(12f);
            chip.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
            chip.setTextColor(sel ? Color.WHITE
                    : (night ? Color.parseColor("#CBD5E1") : Color.parseColor("#334155")));
            chip.setPadding(dp(act, 12), dp(act, 6), dp(act, 12), dp(act, 6));
            chip.setBackground(ShabramantModelsAndUtils.createPillBackground(act,
                    sel ? "#0F6E56" : (night ? "#252F3F" : "#F1F5F9")));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(act, 6));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> onSelect.accept(lbl));
            row.addView(chip);
        }
        host.addView(hsv);
    }

    static MaterialCardView createItemCard(@NonNull Context ctx) {
        MaterialCardView card = new MaterialCardView(ctx);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 10);
        card.setLayoutParams(lp);
        card.setRadius(dp(ctx, 16));
        card.setCardElevation(dp(ctx, 1));
        ShabramantModelsAndUtils.applyCardTheme(ctx, card);
        return card;
    }

    static void addEmptyState(@NonNull Context ctx, @NonNull LinearLayout host, @NonNull String message) {
        TextView tv = new TextView(ctx);
        tv.setText(message);
        tv.setTextSize(13f);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(ctx));
        tv.setPadding(dp(ctx, 12), dp(ctx, 24), dp(ctx, 12), dp(ctx, 24));
        host.addView(tv);
    }

    static void addCounterCol(Context ctx, LinearLayout row, String label, String value, String colorHex) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvV = new TextView(ctx);
        tvV.setText(value);
        tvV.setTextSize(17f);
        tvV.setTypeface(null, Typeface.BOLD);
        tvV.setTextColor(Color.parseColor(colorHex));
        col.addView(tvV);
        TextView tvL = new TextView(ctx);
        tvL.setText(label);
        tvL.setTextSize(10.5f);
        tvL.setGravity(Gravity.CENTER);
        tvL.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(ctx));
        col.addView(tvL);
        row.addView(col);
    }

    static Spinner createSpinner(@NonNull Context ctx, @NonNull String[] items) {
        Spinner sp = new Spinner(ctx);
        ArrayAdapter<String> ad = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, items);
        sp.setAdapter(ad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 8);
        sp.setLayoutParams(lp);
        return sp;
    }

    static TextView createFieldLabel(@NonNull Context ctx, @NonNull String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(ctx));
        tv.setPadding(0, dp(ctx, 4), 0, dp(ctx, 2));
        return tv;
    }

    static List<JSONObject> loadCachedCollection(@NonNull SharedPreferences prefs, @NonNull String col) {
        List<JSONObject> out = new ArrayList<>();
        String raw = prefs.getString("col_" + col, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(o);
            }
        } catch (Exception ignored) {}
        return out;
    }

    static void saveCachedCollection(@NonNull SharedPreferences prefs, @NonNull String col,
                                     @NonNull List<JSONObject> items) {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < Math.min(items.size(), 100); i++) {
            arr.put(items.get(i));
        }
        prefs.edit().putString("col_" + col, arr.toString()).apply();
    }

    static void fetchCollectionFromCloud(@NonNull SharedPreferences prefs,
                                         @NonNull String col,
                                         @NonNull CollectionCallback cb) {
        try {
            FirebaseFirestore.getInstance()
                    .collection(col)
                    .orderBy("createdAtMs", Query.Direction.DESCENDING)
                    .limit(80)
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (snap == null) return;
                        List<JSONObject> loaded = new ArrayList<>();
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            Map<String, Object> data = d.getData();
                            if (data == null) continue;
                            JSONObject o = mapToJson(data);
                            if (o.optString("id").isEmpty()) putSafe(o, "id", d.getId());
                            loaded.add(o);
                        }
                        if (!loaded.isEmpty() || !snap.getMetadata().isFromCache()) {
                            saveCachedCollection(prefs, col, loaded);
                            cb.onLoaded(loaded);
                        }
                    })
                    .addOnFailureListener(e -> {
                        // استمرار بالبيانات المحفوظة محلياً
                    });
        } catch (Throwable ignored) {}
    }

    static void upsertDocInCloud(@NonNull String col, @NonNull String docId, @NonNull JSONObject obj) {
        if (TextUtils.isEmpty(docId)) return;
        try {
            FirebaseFirestore.getInstance()
                    .collection(col)
                    .document(docId)
                    .set(jsonToMap(obj), com.google.firebase.firestore.SetOptions.merge());
        } catch (Throwable ignored) {}
    }

    static void deleteDocFromCloud(@NonNull String col, @NonNull String docId) {
        if (TextUtils.isEmpty(docId)) return;
        try {
            FirebaseFirestore.getInstance()
                    .collection(col)
                    .document(docId)
                    .delete();
        } catch (Throwable ignored) {}
    }

    static JSONObject mapToJson(Map<?, ?> map) {
        JSONObject obj = new JSONObject();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            String k = e.getKey() == null ? "" : String.valueOf(e.getKey());
            if (k.isEmpty()) continue;
            Object v = e.getValue();
            try {
                if (v == null) obj.put(k, JSONObject.NULL);
                else if (v instanceof Map) obj.put(k, mapToJson((Map<?, ?>) v));
                else if (v instanceof List) obj.put(k, listToJsonArray((List<?>) v));
                else obj.put(k, v);
            } catch (JSONException ignored) {}
        }
        return obj;
    }

    private static JSONArray listToJsonArray(List<?> list) {
        JSONArray arr = new JSONArray();
        for (Object v : list) {
            if (v instanceof Map) arr.put(mapToJson((Map<?, ?>) v));
            else if (v instanceof List) arr.put(listToJsonArray((List<?>) v));
            else arr.put(v);
        }
        return arr;
    }

    static Map<String, Object> jsonToMap(JSONObject obj) {
        Map<String, Object> out = new HashMap<>();
        JSONArray names = obj.names();
        if (names == null) return out;
        for (int i = 0; i < names.length(); i++) {
            String k = names.optString(i);
            Object v = obj.opt(k);
            if (v == null || v == JSONObject.NULL) continue;
            if (v instanceof JSONObject) out.put(k, jsonToMap((JSONObject) v));
            else if (v instanceof JSONArray) out.put(k, jsonArrayToList((JSONArray) v));
            else out.put(k, v);
        }
        return out;
    }

    private static List<Object> jsonArrayToList(JSONArray arr) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            Object v = arr.opt(i);
            if (v instanceof JSONObject) out.add(jsonToMap((JSONObject) v));
            else if (v instanceof JSONArray) out.add(jsonArrayToList((JSONArray) v));
            else if (v != null && v != JSONObject.NULL) out.add(v);
        }
        return out;
    }

    static void openExternalLink(@NonNull Context ctx, @NonNull String rawUrl) {
        String u = rawUrl.trim();
        if (u.isEmpty()) return;
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
        try {
            ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(ctx, "لا يوجد متصفح لفتح الرابط", Toast.LENGTH_SHORT).show();
        }
    }

    static String formatRelativeTimeAr(long tsMs) {
        long diffMin = Math.max(0L, (System.currentTimeMillis() - tsMs) / 60000L);
        if (diffMin < 2) return "الآن";
        if (diffMin < 60) return "منذ " + diffMin + " د";
        long hours = diffMin / 60;
        if (hours < 24) return "منذ " + hours + " س";
        return "منذ " + (hours / 24) + " يوم";
    }

    static String currentUid() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return (u != null && !u.isAnonymous()) ? u.getUid() : "";
    }

    static String currentUserName() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null && !TextUtils.isEmpty(u.getDisplayName())) return u.getDisplayName().trim();
        return "عضو من شبرامنت";
    }

    static void putSafe(JSONObject obj, String key, Object val) {
        try { obj.put(key, val); } catch (JSONException ignored) {}
    }

    static int dp(Context ctx, int val) {
        return ShabramantModelsAndUtils.dp(ctx, val);
    }

    private int dp(int val) {
        return ShabramantModelsAndUtils.dp(activity, val);
    }

    private boolean isAlive() {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    private void toast(String msg) {
        if (isAlive()) Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }
}
