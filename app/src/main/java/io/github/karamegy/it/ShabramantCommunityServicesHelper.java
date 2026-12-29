package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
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

import com.bumptech.glide.Glide;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import io.github.karamegy.it.ShabramantCommunityCoreHelper.PhotoPickerBlock;
import io.github.karamegy.it.ShabramantCommunityCoreHelper.SheetHolder;
import io.github.karamegy.it.ShabramantModelsAndUtils.BackendCallback;

/**
 * استكمال وحدات المجتمع الخدمي المتكامل لشبرامنت لايف (الوحدات 5 إلى 8 + مركز مراجعة الأدمن الموحّد):
 * 5) دليل المفقودات والموجودات الذكي (بالصورة والموقع GPS على الخريطة وإغلاق تلقائي عند التسليم)
 * 6) مجمع الطلبات والتوصيل الموحّد (كابتن شبرامنت — سلة متعددة المحلات + تتبع 4 مراحل + كباتن معتمدون)
 * 7) ركن الطلاب والسناتر والمذكرات (شبرامنت التعليمي — جداول + روابط مذكرات مجانية + شات ولي الأمر)
 * 8) المشاوير التشاركية (رايح الهرم / الرماية / أكتوبر / الجامعة؟ — عداد مقاعد حي + حجز فوري)
 * + مركز مراجعة واعتماد وتعديل وحذف منشورات المجتمع للأدمن (جميع الـ 10 أقسام معاً)
 */
public final class ShabramantCommunityServicesHelper {

    public interface Callbacks {
        boolean isSignedInWithGoogle();
        boolean isAdmin();
        String getAppName();
        Location getLastKnownLocation();
        void onRequireGoogleSignIn(@NonNull Runnable afterLogin);
        void onOpenPrivateChat(@NonNull String roomKey, @NonNull String targetUid, @NonNull String title);
        void onFocusMapLocation(@NonNull LatLng target, float zoom);
        void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken, @NonNull BackendCallback callback);
        void onRequestPhotoPick();
    }

    private static final String[] LOST_FILTERS = {"الكل", "مفقود", "موجود", "تم التسليم ✓"};
    private static final String[] LOST_CATS = {
            "بطاقة وأوراق رسمية", "موبايل ومفاتيح", "محفظة وذهب", "دراجة أو مركبة", "شخص أو طفل", "أخرى"
    };
    private static final String[] VEHICLE_TYPES = {"موتوسيكل", "تروسيكل", "توكتوك", "دراجة هوائية", "سيارة"};
    private static final String[] EDU_STAGES = {
            "الكل", "ابتدائي", "إعدادي", "ثانوي عام", "أزهري وفني", "مذكرات مجانية"
    };
    private static final String[] CARPOOL_DESTS = {
            "الكل", "الهرم والمريوطية", "الرماية وميدان الجيزة", "6 أكتوبر", "وسط البلد والجامعة", "المعادي والدائري"
    };

    private static final String[][] MODERATION_MODULES = {
            {ShabramantSocialProfileHelper.COL_PUBLIC_GROUP, "الجروب العام"},
            {ShabramantSocialProfileHelper.COL_GROUP_STORIES, "الحالات 24س"},
            {ShabramantCommunityCoreHelper.COL_USED_MARKET, "سوق المستعمل"},
            {ShabramantCommunityCoreHelper.COL_CLINIC_QUEUES, "العيادات"},
            {ShabramantCommunityCoreHelper.COL_LOCAL_JOBS, "الوظائف"},
            {ShabramantCommunityCoreHelper.COL_CHARITY_BANK, "بنك الخير"},
            {ShabramantCommunityCoreHelper.COL_LOST_FOUND, "المفقودات"},
            {ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, "الدليفري"},
            {ShabramantCommunityCoreHelper.COL_EDU_HUB, "التعليمي"},
            {ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, "المشاوير"}
    };

    private final AppCompatActivity activity;
    private final Callbacks callbacks;
    private final SharedPreferences prefs;

    // حالة رفع صورة المفقودات
    private boolean waitingForLostPhoto = false;
    private EditText pendingPhotoUrlInput;
    private ImageView pendingPhotoPreview;
    private TextView pendingPhotoStatus;
    private MaterialButton pendingPhotoPickBtn;
    private AlertDialog activeUploadDialog;
    private int activeUploads = 0;

    public ShabramantCommunityServicesHelper(@NonNull AppCompatActivity activity, @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.callbacks = callbacks;
        this.prefs = activity.getSharedPreferences(ShabramantCommunityCoreHelper.CACHE_PREFS, Context.MODE_PRIVATE);
    }

    public boolean handlePickedImage(@NonNull Uri uri) {
        if (!waitingForLostPhoto) return false;
        waitingForLostPhoto = false;
        if (pendingPhotoUrlInput == null || pendingPhotoPreview == null) {
            toast("افتح نافذة البلاغ مرة أخرى لاختيار الصورة");
            return true;
        }
        ShabramantCommunityCoreHelper.uploadCommunityPhoto(activity, callbacks::onSendBackendRequest, uri,
                pendingPhotoUrlInput, pendingPhotoPreview, pendingPhotoStatus,
                pendingPhotoPickBtn, activeUploadDialog, delta -> activeUploads = Math.max(0, activeUploads + delta));
        return true;
    }

    public void clearPendingPhotoPick() {
        waitingForLostPhoto = false;
    }

    // ==================== 5) دليل المفقودات والموجودات الذكي بالصورة والخريطة ====================

    public void showLostFoundMapSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_LOST_FOUND_MAP)
                && !callbacks.isAdmin()) {
            toast("دليل المفقودات والموجودات موقوف مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(activity,
                "دليل المفقودات والموجودات بالصورة والخريطة",
                "انشر المفقود أو الموجود بصورة وموقعه على خريطة شبرامنت لإعادته لصاحبه سريعاً",
                R.drawable.ic_lost_found, "#D97706");

        MaterialButton btnAdd = ShabramantModelsAndUtils.createActionButton(
                activity, "+ نشر بلاغ مفقود أو موجود (بصورة + GPS)", "#D97706", "#FFFFFF");
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        aLp.bottomMargin = dp(10);
        btnAdd.setLayoutParams(aLp);
        h.body.addView(btnAdd);

        final String[] selectedFilter = {"الكل"};
        final List<JSONObject> items = new ArrayList<>(
                ShabramantCommunityCoreHelper.loadCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_LOST_FOUND));
        LinearLayout filterHost = new LinearLayout(activity);
        filterHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(filterHost);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            ShabramantCommunityCoreHelper.buildFilterChipsRow(activity, filterHost, LOST_FILTERS, selectedFilter[0], chosen -> {
                selectedFilter[0] = chosen;
                render[0].run();
            });
            listHost.removeAllViews();
            String myUid = ShabramantCommunityCoreHelper.currentUid();
            boolean isAdmin = callbacks.isAdmin();
            int shown = 0;
            for (JSONObject o : items) {
                String status = o.optString("status", "approved");
                String kind = o.optString("kind", "مفقود");
                boolean isMine = !myUid.isEmpty() && myUid.equals(o.optString("ownerUid"));
                if (!isAdmin && !isMine && !"approved".equals(status) && !"closed".equals(status)) continue;

                boolean isResolved = "closed".equals(status);
                if ("تم التسليم ✓".equals(selectedFilter[0]) && !isResolved) continue;
                if ("مفقود".equals(selectedFilter[0]) && (isResolved || !"مفقود".equals(kind))) continue;
                if ("موجود".equals(selectedFilter[0]) && (isResolved || !"موجود".equals(kind))) continue;

                shown++;
                listHost.addView(buildLostFoundCard(o, isMine, isAdmin, h.dialog, () -> {
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_LOST_FOUND, items);
                    render[0].run();
                }, () -> {
                    items.remove(o);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_LOST_FOUND, items);
                    render[0].run();
                }));
            }
            if (shown == 0) {
                ShabramantCommunityCoreHelper.addEmptyState(activity, listHost,
                        "لا توجد بلاغات مفقودات أو موجودات في هذا التصنيف حالياً.");
            }
        };

        btnAdd.setOnClickListener(v -> ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> showAddLostFoundDialog(items, render[0])));

        render[0].run();
        h.dialog.show();
        ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, ShabramantCommunityCoreHelper.COL_LOST_FOUND, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            items.clear();
            items.addAll(fresh);
            render[0].run();
        });
    }

    private View buildLostFoundCard(JSONObject o, boolean isMine, boolean isAdmin,
                                    com.google.android.material.bottomsheet.BottomSheetDialog sheet,
                                    Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(root);

        String id = o.optString("id");
        String title = o.optString("title");
        String kind = o.optString("kind", "مفقود");
        String cat = o.optString("category");
        String place = o.optString("place");
        String desc = o.optString("description");
        String phone = o.optString("phone");
        String photoUrl = o.optString("photoUrl");
        String ownerUid = o.optString("ownerUid");
        String status = o.optString("status", "approved");
        boolean hasLoc = o.has("lat") && o.has("lng") && o.optDouble("lat", 0) != 0;
        double lat = o.optDouble("lat", 0);
        double lng = o.optDouble("lng", 0);
        long ts = o.optLong("createdAtMs", System.currentTimeMillis());

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        if (!photoUrl.isEmpty()) {
            MaterialCardView tc = new MaterialCardView(activity);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(72), dp(72));
            tLp.setMarginEnd(dp(10));
            tc.setLayoutParams(tLp);
            tc.setRadius(dp(12));
            tc.setCardElevation(0f);
            ImageView iv = new ImageView(activity);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(activity).load(photoUrl).centerCrop().into(iv);
            tc.addView(iv);
            tc.setOnClickListener(v -> ShabramantCommunityCoreHelper.showFullPhotoDialog(
                    activity, title, place, photoUrl, isAdmin || isMine, () -> {
                        ShabramantCommunityCoreHelper.putSafe(o, "photoUrl", "");
                        ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_LOST_FOUND, id, o);
                        toast("تم حذف صورة البلاغ بنجاح ✓");
                        onChanged.run();
                    }));
            top.addView(tc);
        }

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvT = new TextView(activity);
        tvT.setText(title);
        tvT.setTextSize(15f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        col.addView(tvT);

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setPadding(0, dp(4), 0, dp(4));
        if ("closed".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "تم العثور عليه والتسليم ✓", "#DCFCE7", "#166534"));
        } else if ("مفقود".equals(kind)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مفقود", "#FEE2E2", "#991B1B"));
        } else {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "موجود", "#E1F5EE", "#0F6E56"));
        }
        if (!cat.isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, cat, "#FEF3C7", "#92400E"));
        }
        col.addView(badges);

        TextView tvMeta = new TextView(activity);
        tvMeta.setText((place.isEmpty() ? "شبرامنت" : place) + " • " + ShabramantCommunityCoreHelper.formatRelativeTimeAr(ts));
        tvMeta.setTextSize(11.5f);
        tvMeta.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        col.addView(tvMeta);
        top.addView(col);
        root.addView(top);

        if (!desc.isEmpty()) {
            TextView tvD = new TextView(activity);
            tvD.setText(desc);
            tvD.setTextSize(12.5f);
            tvD.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            tvD.setPadding(0, dp(6), 0, dp(2));
            root.addView(tvD);
        }

        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actScroll.addView(actions);

        if (hasLoc) {
            MaterialButton bMap = ShabramantModelsAndUtils.createActionButton(activity, "الموقع على الخريطة", "#0369A1", "#FFFFFF");
            bMap.setOnClickListener(v -> {
                sheet.dismiss();
                callbacks.onFocusMapLocation(new LatLng(lat, lng), 17f);
            });
            actions.addView(bMap);
        }
        if (!"closed".equals(status)) {
            MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "شات خاص", "#1E40AF", "#FFFFFF");
            bChat.setOnClickListener(v -> callbacks.onOpenPrivateChat("lost_" + id, ownerUid, "مفقودات: " + title));
            actions.addView(bChat);
            if (!phone.isEmpty()) {
                MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#0F6E56", "#FFFFFF");
                bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
                actions.addView(bCall);
            }
        }
        if ((isMine || isAdmin) && !"closed".equals(status)) {
            MaterialButton bFound = ShabramantModelsAndUtils.createActionButton(activity, "تم التسليم ✓", "#059669", "#FFFFFF");
            bFound.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.putSafe(o, "status", "closed");
                ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_LOST_FOUND, id, o);
                toast("الحمد لله! تم إغلاق البلاغ بشارة «تم التسليم ✓»");
                onChanged.run();
            });
            actions.addView(bFound);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.deleteDocFromCloud(ShabramantCommunityCoreHelper.COL_LOST_FOUND, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private void showAddLostFoundDialog(List<JSONObject> items, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        PhotoPickerBlock pb = ShabramantCommunityCoreHelper.createPhotoPickerBlock(activity, () -> {
            waitingForLostPhoto = true;
            callbacks.onRequestPhotoPick();
        });
        pendingPhotoUrlInput = pb.etUrl;
        pendingPhotoPreview = pb.ivPreview;
        pendingPhotoStatus = pb.tvStatus;
        pendingPhotoPickBtn = pb.btnPick;
        f.addView(pb.card);

        Spinner spKind = ShabramantCommunityCoreHelper.createSpinner(activity, new String[]{"مفقود", "موجود"});
        Spinner spCat = ShabramantCommunityCoreHelper.createSpinner(activity, LOST_CATS);
        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "العنوان * (مثال: بطاقة شخصية باسم... أو سلسلة مفاتيح)");
        EditText etPlace = ShabramantModelsAndUtils.createInput(activity, "المكان التقريبي داخل شبرامنت *");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف للتواصل *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etDesc = ShabramantModelsAndUtils.createInput(activity, "علامات مميزة أو تفاصيل إضافية");
        CheckBox cbGps = new CheckBox(activity);
        cbGps.setText("إرفاق موقعي الحالي GPS على الخريطة");
        cbGps.setChecked(callbacks.getLastKnownLocation() != null);

        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "نوع البلاغ:"));
        f.addView(spKind);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "التصنيف:"));
        f.addView(spCat);
        f.addView(etTitle);
        f.addView(etPlace);
        f.addView(etPhone);
        f.addView(etDesc);
        f.addView(cbGps);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("نشر بلاغ مفقود / موجود")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نشر البلاغ ✓", null)
                .create();
        activeUploadDialog = dlg;
        dlg.setOnDismissListener(di -> {
            if (activeUploadDialog == dlg) {
                activeUploadDialog = null;
                waitingForLostPhoto = false;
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
            String place = etPlace.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            if (title.isEmpty()) { etTitle.setError("اكتب عنوان البلاغ"); return; }
            if (place.isEmpty()) { etPlace.setError("اكتب المكان"); return; }
            if (phone.isEmpty()) { etPhone.setError("أدخل رقم الهاتف"); return; }

            String id = "lst_" + UUID.randomUUID().toString().substring(0, 10);
            JSONObject obj = new JSONObject();
            ShabramantCommunityCoreHelper.putSafe(obj, "id", id);
            ShabramantCommunityCoreHelper.putSafe(obj, "kind", String.valueOf(spKind.getSelectedItem()));
            ShabramantCommunityCoreHelper.putSafe(obj, "category", String.valueOf(spCat.getSelectedItem()));
            ShabramantCommunityCoreHelper.putSafe(obj, "title", title);
            ShabramantCommunityCoreHelper.putSafe(obj, "place", place);
            ShabramantCommunityCoreHelper.putSafe(obj, "phone", phone);
            ShabramantCommunityCoreHelper.putSafe(obj, "description", etDesc.getText().toString().trim());
            ShabramantCommunityCoreHelper.putSafe(obj, "photoUrl", pb.etUrl.getText().toString().trim());
            if (cbGps.isChecked()) {
                Location loc = callbacks.getLastKnownLocation();
                if (loc != null) {
                    ShabramantCommunityCoreHelper.putSafe(obj, "lat", loc.getLatitude());
                    ShabramantCommunityCoreHelper.putSafe(obj, "lng", loc.getLongitude());
                }
            }
            ShabramantCommunityCoreHelper.putSafe(obj, "ownerUid", ShabramantCommunityCoreHelper.currentUid());
            ShabramantCommunityCoreHelper.putSafe(obj, "ownerName", ShabramantCommunityCoreHelper.currentUserName());
            ShabramantCommunityCoreHelper.putSafe(obj, "status", "approved");
            ShabramantCommunityCoreHelper.putSafe(obj, "createdAtMs", System.currentTimeMillis());

            items.add(0, obj);
            ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_LOST_FOUND, items);
            ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_LOST_FOUND, id, obj);
            dlg.dismiss();
            toast("تم نشر البلاغ فوراً في دليل المفقودات ✓");
            onAdded.run();
        });
    }

    // ==================== 6) مجمع الطلبات والتوصيل الموحّد (كابتن شبرامنت) ====================

    public void showUnifiedDeliverySheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_UNIFIED_DELIVERY)
                && !callbacks.isAdmin()) {
            toast("مجمع الطلبات والتوصيل الموحّد موقوف مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(activity,
                "مجمع الطلبات والدليفري الموحّد (كابتن شبرامنت)",
                "اطلب من أكثر من محل في سلة واحدة ويتولاها أقرب كابتن توصيل معتمد بالبلد",
                R.drawable.ic_unified_delivery, "#059669");

        final String[] activeTab = {"orders"}; // orders | riders
        final List<JSONObject> records = new ArrayList<>(
                ShabramantCommunityCoreHelper.loadCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS));

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = dp(10);
        tabRow.setLayoutParams(tLp);

        MaterialButton tabOrders = ShabramantModelsAndUtils.createActionButton(activity, "الطلبات وسلة المحلات", "#059669", "#FFFFFF");
        tabOrders.setLayoutParams(new LinearLayout.LayoutParams(0, dp(40), 1f));
        MaterialButton tabRiders = ShabramantModelsAndUtils.createActionButton(activity, "كباتن شبرامنت المعتمدين", "#E2E8F0", "#1E293B");
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        rLp.setMarginStart(dp(8));
        tabRiders.setLayoutParams(rLp);
        tabRow.addView(tabOrders);
        tabRow.addView(tabRiders);
        h.body.addView(tabRow);

        LinearLayout contentHost = new LinearLayout(activity);
        contentHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(contentHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            boolean isOrders = "orders".equals(activeTab[0]);
            tabOrders.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(isOrders ? "#059669" : "#E2E8F0")));
            tabOrders.setTextColor(Color.parseColor(isOrders ? "#FFFFFF" : "#1E293B"));
            tabRiders.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(!isOrders ? "#0F6E56" : "#E2E8F0")));
            tabRiders.setTextColor(Color.parseColor(!isOrders ? "#FFFFFF" : "#1E293B"));

            contentHost.removeAllViews();
            String myUid = ShabramantCommunityCoreHelper.currentUid();
            boolean isAdmin = callbacks.isAdmin();

            if (isOrders) {
                MaterialButton bNew = ShabramantModelsAndUtils.createActionButton(
                        activity, "+ إنشاء طلب توصيل موحّد (متعدد المحلات)", "#059669", "#FFFFFF");
                LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
                nLp.bottomMargin = dp(10);
                bNew.setLayoutParams(nLp);
                bNew.setOnClickListener(v -> ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                        activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                        callbacks::onRequireGoogleSignIn,
                        () -> showNewDeliveryOrderDialog(records, render[0])));
                contentHost.addView(bNew);

                int shown = 0;
                for (JSONObject o : records) {
                    if ("rider_profile".equals(o.optString("entryType"))) continue;
                    shown++;
                    contentHost.addView(buildDeliveryOrderCard(o, myUid, isAdmin, () -> {
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, records);
                        render[0].run();
                    }, () -> {
                        records.remove(o);
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, records);
                        render[0].run();
                    }));
                }
                if (shown == 0) {
                    ShabramantCommunityCoreHelper.addEmptyState(activity, contentHost,
                            "لا توجد طلبات توصيل حالياً — أنشئ سلة طلبات موحّدة (مثلاً: صيدلية + سوبر ماركت + خضار) وسيتولاها أقرب كابتن في شبرامنت!");
                }
            } else {
                MaterialButton bRegRider = ShabramantModelsAndUtils.createActionButton(
                        activity, "+ سجّل ككابتن توصيل معتمد في شبرامنت", "#0F6E56", "#FFFFFF");
                LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
                nLp.bottomMargin = dp(10);
                bRegRider.setLayoutParams(nLp);
                bRegRider.setOnClickListener(v -> ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                        activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                        callbacks::onRequireGoogleSignIn,
                        () -> showRegisterRiderDialog(records, render[0])));
                contentHost.addView(bRegRider);

                int shown = 0;
                for (JSONObject o : records) {
                    if (!"rider_profile".equals(o.optString("entryType"))) continue;
                    String status = o.optString("status", "pending");
                    boolean isMine = !myUid.isEmpty() && myUid.equals(o.optString("ownerUid"));
                    if (!isAdmin && !isMine && !"approved".equals(status)) continue;
                    shown++;
                    contentHost.addView(buildRiderCard(o, isMine, isAdmin, () -> {
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, records);
                        render[0].run();
                    }, () -> {
                        records.remove(o);
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, records);
                        render[0].run();
                    }));
                }
                if (shown == 0) {
                    ShabramantCommunityCoreHelper.addEmptyState(activity, contentHost,
                            "لا يوجد كباتن مسجلون حالياً — لو معاك موتوسيكل أو تروسيكل أو توكتوك في شبرامنت سجّل الآن لاستلام الطلبات!");
                }
            }
        };

        tabOrders.setOnClickListener(v -> { activeTab[0] = "orders"; render[0].run(); });
        tabRiders.setOnClickListener(v -> { activeTab[0] = "riders"; render[0].run(); });

        render[0].run();
        h.dialog.show();
        ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            records.clear();
            records.addAll(fresh);
            render[0].run();
        });
    }

    private View buildDeliveryOrderCard(JSONObject o, String myUid, boolean isAdmin,
                                        Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(root);

        String id = o.optString("id");
        String title = o.optString("title", "طلب توصيل موحّد");
        String stops = o.optString("stops");
        String address = o.optString("address");
        String phone = o.optString("phone");
        String fee = o.optString("deliveryFee", "20");
        String stage = o.optString("deliveryStage", "waiting"); // waiting | preparing | on_the_way | delivered
        String captainUid = o.optString("captainUid");
        String captainName = o.optString("captainName");
        String ownerUid = o.optString("ownerUid");
        boolean isMine = !myUid.isEmpty() && myUid.equals(ownerUid);
        boolean isCaptain = !myUid.isEmpty() && myUid.equals(captainUid);

        TextView tvT = new TextView(activity);
        tvT.setText(title);
        tvT.setTextSize(15f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        root.addView(tvT);

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setPadding(0, dp(4), 0, dp(6));
        String stageLabel;
        String bgHex;
        String fgHex;
        if ("delivered".equals(stage)) {
            stageLabel = "تم التسليم ✓"; bgHex = "#DCFCE7"; fgHex = "#166534";
        } else if ("on_the_way".equals(stage)) {
            stageLabel = "في الطريق إليك ●"; bgHex = "#DBEAFE"; fgHex = "#1D4ED8";
        } else if ("preparing".equals(stage)) {
            stageLabel = "جاري التجهيز والشراء"; bgHex = "#FEF3C7"; fgHex = "#92400E";
        } else {
            stageLabel = "بانتظار كابتن توصيل"; bgHex = "#F1F5F9"; fgHex = "#334155";
        }
        badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, stageLabel, bgHex, fgHex));
        if (!fee.isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "أجر التوصيل: " + fee + " ج", "#E1F5EE", "#0F6E56"));
        }
        root.addView(badges);

        TextView tvBody = new TextView(activity);
        tvBody.setText("المشتريات والمحلات:\n" + stops
                + "\nعنوان التسليم: " + address
                + (captainName.isEmpty() ? "" : "\nالكابتن المستلم للطلب: " + captainName));
        tvBody.setTextSize(12.5f);
        tvBody.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        root.addView(tvBody);

        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actScroll.addView(actions);

        if ("waiting".equals(stage) && !isMine) {
            MaterialButton bTake = ShabramantModelsAndUtils.createActionButton(activity, "قبول وتوصيل الطلب ✓", "#059669", "#FFFFFF");
            bTake.setOnClickListener(v -> {
                if (!callbacks.isSignedInWithGoogle()) {
                    callbacks.onRequireGoogleSignIn(() -> acceptOrder(o, onChanged));
                } else {
                    acceptOrder(o, onChanged);
                }
            });
            actions.addView(bTake);
        } else if ("preparing".equals(stage) && (isCaptain || isAdmin)) {
            MaterialButton bWay = ShabramantModelsAndUtils.createActionButton(activity, "في الطريق الآن", "#2563EB", "#FFFFFF");
            bWay.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.putSafe(o, "deliveryStage", "on_the_way");
                ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, id, o);
                toast("تم التحديث: الكابتن في الطريق الآن ✓");
                onChanged.run();
            });
            actions.addView(bWay);
        } else if ("on_the_way".equals(stage) && (isCaptain || isMine || isAdmin)) {
            MaterialButton bDone = ShabramantModelsAndUtils.createActionButton(activity, "تأكيد التسليم ✓", "#059669", "#FFFFFF");
            bDone.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.putSafe(o, "deliveryStage", "delivered");
                ShabramantCommunityCoreHelper.putSafe(o, "status", "closed");
                ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, id, o);
                toast("تم تسليم الطلب بنجاح ✓");
                onChanged.run();
            });
            actions.addView(bDone);
        }

        if (!"delivered".equals(stage)) {
            String chatTarget = isMine && !captainUid.isEmpty() ? captainUid : ownerUid;
            MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "شات خاص", "#1E40AF", "#FFFFFF");
            bChat.setOnClickListener(v -> callbacks.onOpenPrivateChat("deliv_" + id, chatTarget, "توصيل: " + title));
            actions.addView(bChat);
            if (!phone.isEmpty()) {
                MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#0F6E56", "#FFFFFF");
                bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
                actions.addView(bCall);
            }
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.deleteDocFromCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private void acceptOrder(JSONObject o, Runnable onChanged) {
        ShabramantCommunityCoreHelper.putSafe(o, "deliveryStage", "preparing");
        ShabramantCommunityCoreHelper.putSafe(o, "captainUid", ShabramantCommunityCoreHelper.currentUid());
        ShabramantCommunityCoreHelper.putSafe(o, "captainName", ShabramantCommunityCoreHelper.currentUserName());
        ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, o.optString("id"), o);
        toast("تم استلام الطلب! تواصل مع العميل عبر الشات أو الهاتف لتأكيد المشتريات ✓");
        onChanged.run();
    }

    private View buildRiderCard(JSONObject o, boolean isMine, boolean isAdmin,
                                Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(root);

        String id = o.optString("id");
        String name = o.optString("title");
        String veh = o.optString("vehicle", "موتوسيكل");
        String area = o.optString("area");
        String phone = o.optString("phone");
        String status = o.optString("status", "pending");

        TextView tvN = new TextView(activity);
        tvN.setText("الكابتن: " + name + " (" + veh + ")");
        tvN.setTextSize(15f);
        tvN.setTypeface(null, Typeface.BOLD);
        tvN.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        root.addView(tvN);

        TextView tvA = new TextView(activity);
        tvA.setText((area.isEmpty() ? "جميع أنحاء شبرامنت" : area)
                + ("pending".equals(status) ? " • بانتظار اعتماد الإدارة" : " • كابتن معتمد ✓"));
        tvA.setTextSize(12f);
        tvA.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvA.setPadding(0, dp(3), 0, dp(8));
        root.addView(tvA);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        if (!phone.isEmpty()) {
            MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال مباشر", "#059669", "#FFFFFF");
            bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
            actions.addView(bCall);
            MaterialButton bWa = ShabramantModelsAndUtils.createActionButton(activity, "واتساب", "#166534", "#FFFFFF");
            bWa.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, phone, "طلب توصيل داخل شبرامنت", callbacks.getAppName()));
            actions.addView(bWa);
        }
        if (isAdmin && "pending".equals(status)) {
            MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ✓", "#0F6E56", "#FFFFFF");
            bApp.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.putSafe(o, "status", "approved");
                ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, id, o);
                onChanged.run();
            });
            actions.addView(bApp);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.deleteDocFromCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }
        root.addView(actions);
        return card;
    }

    private void showNewDeliveryOrderDialog(List<JSONObject> records, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "عنوان سريع للطلب * (مثال: طلبات بيت + صيدلية)");
        EditText etStops = ShabramantModelsAndUtils.createInput(activity, "اكتب المحلات والمشتريات (كل محل في سطر) *");
        etStops.setMinLines(3);
        EditText etAddr = ShabramantModelsAndUtils.createInput(activity, "عنوان التسليم بالتفصيل داخل شبرامنت *");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم هاتفك للتأكيد *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etFee = ShabramantModelsAndUtils.createInput(activity, "أجر التوصيل المقترح بالجنيه (مثال: 20)");
        etFee.setInputType(InputType.TYPE_CLASS_NUMBER);

        f.addView(etTitle);
        f.addView(etStops);
        f.addView(etAddr);
        f.addView(etPhone);
        f.addView(etFee);

        new AlertDialog.Builder(activity)
                .setTitle("سلة طلبات موحّدة — كابتن شبرامنت")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال للكباتن الآن ✓", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    String stops = etStops.getText().toString().trim();
                    String addr = etAddr.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (title.isEmpty() || stops.isEmpty() || addr.isEmpty() || phone.isEmpty()) {
                        toast("اكمل جميع الحقول المطلوبة لإرسال الطلب");
                        return;
                    }
                    String id = "ord_" + UUID.randomUUID().toString().substring(0, 10);
                    JSONObject obj = new JSONObject();
                    ShabramantCommunityCoreHelper.putSafe(obj, "id", id);
                    ShabramantCommunityCoreHelper.putSafe(obj, "entryType", "order");
                    ShabramantCommunityCoreHelper.putSafe(obj, "title", title);
                    ShabramantCommunityCoreHelper.putSafe(obj, "stops", stops);
                    ShabramantCommunityCoreHelper.putSafe(obj, "address", addr);
                    ShabramantCommunityCoreHelper.putSafe(obj, "phone", phone);
                    ShabramantCommunityCoreHelper.putSafe(obj, "deliveryFee",
                            etFee.getText().toString().trim().isEmpty() ? "20" : etFee.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "deliveryStage", "waiting");
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerUid", ShabramantCommunityCoreHelper.currentUid());
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerName", ShabramantCommunityCoreHelper.currentUserName());
                    ShabramantCommunityCoreHelper.putSafe(obj, "status", "approved");
                    ShabramantCommunityCoreHelper.putSafe(obj, "createdAtMs", System.currentTimeMillis());

                    records.add(0, obj);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, records);
                    ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, id, obj);
                    toast("تم نشر طلبك الموحّد لكباتن شبرامنت الآن ✓");
                    onAdded.run();
                })
                .show();
    }

    private void showRegisterRiderDialog(List<JSONObject> records, Runnable onAdded) {
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(6));

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "اسم الكابتن *");
        etName.setText(ShabramantCommunityCoreHelper.currentUserName());
        Spinner spVeh = ShabramantCommunityCoreHelper.createSpinner(activity, VEHICLE_TYPES);
        EditText etArea = ShabramantModelsAndUtils.createInput(activity, "نطاق التوصيل (مثال: شبرامنت والمريوطية)");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف / واتساب *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);

        f.addView(etName);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "وسيلة التوصيل:"));
        f.addView(spVeh);
        f.addView(etArea);
        f.addView(etPhone);

        new AlertDialog.Builder(activity)
                .setTitle("تسجيل كابتن توصيل في شبرامنت")
                .setView(f)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تسجيل الكابتن ✓", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (name.isEmpty() || phone.isEmpty()) {
                        toast("أدخل الاسم ورقم الهاتف");
                        return;
                    }
                    String id = "rdr_" + UUID.randomUUID().toString().substring(0, 10);
                    JSONObject obj = new JSONObject();
                    ShabramantCommunityCoreHelper.putSafe(obj, "id", id);
                    ShabramantCommunityCoreHelper.putSafe(obj, "entryType", "rider_profile");
                    ShabramantCommunityCoreHelper.putSafe(obj, "title", name);
                    ShabramantCommunityCoreHelper.putSafe(obj, "vehicle", String.valueOf(spVeh.getSelectedItem()));
                    ShabramantCommunityCoreHelper.putSafe(obj, "area", etArea.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "phone", phone);
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerUid", ShabramantCommunityCoreHelper.currentUid());
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerName", name);
                    ShabramantCommunityCoreHelper.putSafe(obj, "status", callbacks.isAdmin() ? "approved" : "pending");
                    ShabramantCommunityCoreHelper.putSafe(obj, "createdAtMs", System.currentTimeMillis());

                    records.add(0, obj);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, records);
                    ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, id, obj);
                    toast(callbacks.isAdmin() ? "تم اعتماد الكابتن فوراً ✓" : "تم إرسال طلب تسجيلك للاعتماد من الإدارة ✓");
                    onAdded.run();
                })
                .show();
    }

    // ==================== 7) ركن الطلاب والسناتر والمذكرات (شبرامنت التعليمي) ====================

    public void showEduHubSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_EDU_HUB)
                && !callbacks.isAdmin()) {
            toast("ركن الطلاب والسناتر موقوف مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(activity,
                "ركن الطلاب والسناتر والمذكرات (شبرامنت التعليمي)",
                "جداول السناتر والمدرسين، مواعيد المراجعات، ومكتبة مذكرات مجانية لأبناء شبرامنت",
                R.drawable.ic_edu_school, "#2563EB");

        MaterialButton btnAdd = ShabramantModelsAndUtils.createActionButton(
                activity, "+ أضف جدول سنتر / مدرس أو مذكرة مجانية", "#2563EB", "#FFFFFF");
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        aLp.bottomMargin = dp(10);
        btnAdd.setLayoutParams(aLp);
        h.body.addView(btnAdd);

        final String[] selectedStage = {"الكل"};
        final List<JSONObject> items = new ArrayList<>(
                ShabramantCommunityCoreHelper.loadCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_EDU_HUB));
        LinearLayout filterHost = new LinearLayout(activity);
        filterHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(filterHost);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            ShabramantCommunityCoreHelper.buildFilterChipsRow(activity, filterHost, EDU_STAGES, selectedStage[0], chosen -> {
                selectedStage[0] = chosen;
                render[0].run();
            });
            listHost.removeAllViews();
            String myUid = ShabramantCommunityCoreHelper.currentUid();
            boolean isAdmin = callbacks.isAdmin();
            int shown = 0;
            for (JSONObject o : items) {
                String status = o.optString("status", "approved");
                boolean isMine = !myUid.isEmpty() && myUid.equals(o.optString("ownerUid"));
                if (!isAdmin && !isMine && !"approved".equals(status)) continue;
                String stage = o.optString("stage", "ثانوي عام");
                if (!"الكل".equals(selectedStage[0]) && !selectedStage[0].equals(stage)) continue;
                shown++;
                listHost.addView(buildEduCard(o, isMine, isAdmin, () -> {
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_EDU_HUB, items);
                    render[0].run();
                }, () -> {
                    items.remove(o);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_EDU_HUB, items);
                    render[0].run();
                }));
            }
            if (shown == 0) {
                ShabramantCommunityCoreHelper.addEmptyState(activity, listHost,
                        "لا توجد جداول أو مذكرات في هذه المرحلة بعد — المدرسون وأصحاب السناتر يمكنهم إضافة مواعيدهم الآن!");
            }
        };

        btnAdd.setOnClickListener(v -> ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> showAddEduDialog(items, render[0])));

        render[0].run();
        h.dialog.show();
        ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, ShabramantCommunityCoreHelper.COL_EDU_HUB, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            items.clear();
            items.addAll(fresh);
            render[0].run();
        });
    }

    private View buildEduCard(JSONObject o, boolean isMine, boolean isAdmin,
                              Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(root);

        String id = o.optString("id");
        String title = o.optString("title");
        String subject = o.optString("subject");
        String stage = o.optString("stage");
        String schedule = o.optString("schedule");
        String place = o.optString("place");
        String fee = o.optString("fee");
        String notesUrl = o.optString("notesUrl");
        String phone = o.optString("phone");
        String ownerUid = o.optString("ownerUid");
        String status = o.optString("status", "approved");

        TextView tvT = new TextView(activity);
        tvT.setText(title);
        tvT.setTextSize(15f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        root.addView(tvT);

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setPadding(0, dp(4), 0, dp(6));
        if (!stage.isEmpty()) badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, stage, "#DBEAFE", "#1D4ED8"));
        if (!subject.isEmpty()) badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, subject, "#EDE9FE", "#5B21B6"));
        if (!fee.isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, fee, "#E1F5EE", "#0F6E56"));
        } else if (!notesUrl.isEmpty()) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مذكرة مجانية ✓", "#DCFCE7", "#166534"));
        }
        if ("pending".equals(status)) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "قيد المراجعة", "#FEF3C7", "#92400E"));
        }
        root.addView(badges);

        TextView tvBody = new TextView(activity);
        StringBuilder sb = new StringBuilder();
        if (!schedule.isEmpty()) sb.append("المواعيد: ").append(schedule);
        if (!place.isEmpty()) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("المكان / السنتر: ").append(place);
        }
        if (sb.length() > 0) {
            tvBody.setText(sb.toString());
            tvBody.setTextSize(12.5f);
            tvBody.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            root.addView(tvBody);
        }

        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actScroll.addView(actions);

        if (!notesUrl.isEmpty()) {
            MaterialButton bOpen = ShabramantModelsAndUtils.createActionButton(activity, "فتح المذكرة / الرابط", "#2563EB", "#FFFFFF");
            bOpen.setOnClickListener(v -> ShabramantCommunityCoreHelper.openExternalLink(activity, notesUrl));
            actions.addView(bOpen);
        }
        MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "استفسار لولي الأمر", "#1E40AF", "#FFFFFF");
        bChat.setOnClickListener(v -> callbacks.onOpenPrivateChat("edu_" + id, ownerUid, "تعليمي: " + title));
        actions.addView(bChat);
        if (!phone.isEmpty()) {
            MaterialButton bWa = ShabramantModelsAndUtils.createActionButton(activity, "واتساب", "#166534", "#FFFFFF");
            bWa.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, phone, "استفسار بخصوص: " + title, callbacks.getAppName()));
            actions.addView(bWa);
        }
        if (isAdmin && "pending".equals(status)) {
            MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ✓", "#059669", "#FFFFFF");
            bApp.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.putSafe(o, "status", "approved");
                ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_EDU_HUB, id, o);
                onChanged.run();
            });
            actions.addView(bApp);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.deleteDocFromCloud(ShabramantCommunityCoreHelper.COL_EDU_HUB, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private void showAddEduDialog(List<JSONObject> items, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "اسم المدرس أو السنتر أو عنوان المذكرة *");
        Spinner spStage = ShabramantCommunityCoreHelper.createSpinner(activity, Arrays.copyOfRange(EDU_STAGES, 1, EDU_STAGES.length));
        EditText etSubject = ShabramantModelsAndUtils.createInput(activity, "المادة الدراسية (مثال: رياضيات / لغة إنجليزية)");
        EditText etSched = ShabramantModelsAndUtils.createInput(activity, "الأيام والمواعيد (مثال: الأحد والأربعاء 4 عصراً)");
        EditText etPlace = ShabramantModelsAndUtils.createInput(activity, "عنوان السنتر داخل شبرامنت");
        EditText etFee = ShabramantModelsAndUtils.createInput(activity, "قيمة الحصة أو الشهر (اتركه فارغاً للمجاني)");
        EditText etNotes = ShabramantModelsAndUtils.createInput(activity, "رابط مذكرة PDF / Google Drive مجانية (اختياري)");
        etNotes.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف / واتساب للاستفسار");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);

        f.addView(etTitle);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "المرحلة:"));
        f.addView(spStage);
        f.addView(etSubject);
        f.addView(etSched);
        f.addView(etPlace);
        f.addView(etFee);
        f.addView(etNotes);
        f.addView(etPhone);

        new AlertDialog.Builder(activity)
                .setTitle("إضافة في ركن الطلاب والسناتر")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ ونشر ✓", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    if (title.isEmpty()) { toast("اكتب العنوان"); return; }
                    String id = "edu_" + UUID.randomUUID().toString().substring(0, 10);
                    JSONObject obj = new JSONObject();
                    ShabramantCommunityCoreHelper.putSafe(obj, "id", id);
                    ShabramantCommunityCoreHelper.putSafe(obj, "title", title);
                    ShabramantCommunityCoreHelper.putSafe(obj, "stage", String.valueOf(spStage.getSelectedItem()));
                    ShabramantCommunityCoreHelper.putSafe(obj, "subject", etSubject.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "schedule", etSched.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "place", etPlace.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "fee", etFee.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "notesUrl", etNotes.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "phone", etPhone.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerUid", ShabramantCommunityCoreHelper.currentUid());
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerName", ShabramantCommunityCoreHelper.currentUserName());
                    ShabramantCommunityCoreHelper.putSafe(obj, "status", callbacks.isAdmin() ? "approved" : "pending");
                    ShabramantCommunityCoreHelper.putSafe(obj, "createdAtMs", System.currentTimeMillis());

                    items.add(0, obj);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_EDU_HUB, items);
                    ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_EDU_HUB, id, obj);
                    toast(callbacks.isAdmin() ? "تم النشر فوراً في شبرامنت التعليمي ✓" : "تم الإرسال للمراجعة والاعتماد ✓");
                    onAdded.run();
                })
                .show();
    }

    // ==================== 8) المشاوير التشاركية (رايح الهرم / أكتوبر / الجيزة؟) ====================

    public void showCarpoolRidesSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_CARPOOL_RIDES)
                && !callbacks.isAdmin()) {
            toast("المشاوير التشاركية موقوفة مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(activity,
                "المشاوير التشاركية (رايح الهرم / أكتوبر؟)",
                "شارك المقاعد الفاضية بعربيتك مع أهالي شبرامنت صباحاً ومساءً لحل أزمة المواصلات",
                R.drawable.ic_carpool_ride, "#4F46E5");

        MaterialButton btnAdd = ShabramantModelsAndUtils.createActionButton(
                activity, "+ أعلن عن مشوار ومقاعد فاضية", "#4F46E5", "#FFFFFF");
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        aLp.bottomMargin = dp(10);
        btnAdd.setLayoutParams(aLp);
        h.body.addView(btnAdd);

        final String[] selectedDest = {"الكل"};
        final List<JSONObject> trips = new ArrayList<>(
                ShabramantCommunityCoreHelper.loadCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES));
        LinearLayout filterHost = new LinearLayout(activity);
        filterHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(filterHost);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listHost);

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            ShabramantCommunityCoreHelper.buildFilterChipsRow(activity, filterHost, CARPOOL_DESTS, selectedDest[0], chosen -> {
                selectedDest[0] = chosen;
                render[0].run();
            });
            listHost.removeAllViews();
            String myUid = ShabramantCommunityCoreHelper.currentUid();
            boolean isAdmin = callbacks.isAdmin();
            int shown = 0;
            for (JSONObject t : trips) {
                String status = t.optString("status", "approved");
                boolean isMine = !myUid.isEmpty() && myUid.equals(t.optString("ownerUid"));
                if (!isAdmin && !isMine && !"approved".equals(status)) continue;
                String dest = t.optString("destination");
                if (!"الكل".equals(selectedDest[0]) && !selectedDest[0].equals(dest)) continue;
                shown++;
                listHost.addView(buildCarpoolCard(t, myUid, isMine, isAdmin, () -> {
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, trips);
                    render[0].run();
                }, () -> {
                    trips.remove(t);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, trips);
                    render[0].run();
                }));
            }
            if (shown == 0) {
                ShabramantCommunityCoreHelper.addEmptyState(activity, listHost,
                        "لا توجد مشاوير منشورة لهذه الوجهة حالياً — لو طالع بعربيتك من شبرامنت أعلن عن المقاعد الفاضية الآن!");
            }
        };

        btnAdd.setOnClickListener(v -> ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> showAddCarpoolDialog(trips, render[0])));

        render[0].run();
        h.dialog.show();
        ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            trips.clear();
            trips.addAll(fresh);
            render[0].run();
        });
    }

    private View buildCarpoolCard(JSONObject t, String myUid, boolean isMine, boolean isAdmin,
                                  Runnable onChanged, Runnable onRemoved) {
        MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(root);

        String id = t.optString("id");
        String dest = t.optString("destination", "الهرم والمريوطية");
        String depart = t.optString("departureTime");
        String pickup = t.optString("pickupPoint", "مدخل شبرامنت");
        String carInfo = t.optString("carInfo");
        String fee = t.optString("fee");
        String phone = t.optString("phone");
        String ownerUid = t.optString("ownerUid");
        String driverName = t.optString("ownerName", "جار موثّق");
        int totalSeats = Math.max(1, t.optInt("totalSeats", 3));
        int availSeats = Math.max(0, t.optInt("availableSeats", totalSeats));
        String status = t.optString("status", "approved");
        boolean bookedByMe = isPassengerBooked(t, myUid);

        TextView tvRoute = new TextView(activity);
        tvRoute.setText("شبرامنت ⟵ " + dest);
        tvRoute.setTextSize(15.5f);
        tvRoute.setTypeface(null, Typeface.BOLD);
        tvRoute.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        root.addView(tvRoute);

        LinearLayout badges = new LinearLayout(activity);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setPadding(0, dp(4), 0, dp(6));
        if ("closed".equals(status) || availSeats == 0) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "الرحلة مكتملة", "#FEE2E2", "#991B1B"));
        } else {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity,
                    "متاح " + availSeats + " من " + totalSeats + " مقاعد", "#DCFCE7", "#166534"));
        }
        badges.addView(ShabramantModelsAndUtils.createBadgeView(activity,
                fee.isEmpty() || "0".equals(fee) ? "أخوي مجاني ♥" : fee + " ج للفرد",
                "#EDE9FE", "#4F46E5"));
        if (bookedByMe) {
            badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مقعدك محجوز ✓", "#DBEAFE", "#1D4ED8"));
        }
        root.addView(badges);

        TextView tvInfo = new TextView(activity);
        tvInfo.setText("القائد: " + driverName
                + (depart.isEmpty() ? "" : "\nموعد التحرك: " + depart)
                + "\nنقطة التجمع: " + pickup
                + (carInfo.isEmpty() ? "" : "\nالسيارة: " + carInfo));
        tvInfo.setTextSize(12.5f);
        tvInfo.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        root.addView(tvInfo);

        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actScroll.addView(actions);

        if (!isMine && !"closed".equals(status)) {
            if (!bookedByMe && availSeats > 0) {
                MaterialButton bBook = ShabramantModelsAndUtils.createActionButton(activity, "احجز مقعد ✓", "#4F46E5", "#FFFFFF");
                bBook.setOnClickListener(v -> {
                    if (!callbacks.isSignedInWithGoogle()) {
                        callbacks.onRequireGoogleSignIn(() -> bookCarpoolSeat(t, onChanged));
                    } else {
                        bookCarpoolSeat(t, onChanged);
                    }
                });
                actions.addView(bBook);
            } else if (bookedByMe) {
                MaterialButton bUnbook = ShabramantModelsAndUtils.createActionButton(activity, "إلغاء مقعدي", "#FEE2E2", "#991B1B");
                bUnbook.setOnClickListener(v -> {
                    cancelCarpoolSeat(t, myUid);
                    ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, id, t);
                    toast("تم إلغاء حجز مقعدك وإتاحته لجار آخر");
                    onChanged.run();
                });
                actions.addView(bUnbook);
            }
            MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "شات خاص", "#1E40AF", "#FFFFFF");
            bChat.setOnClickListener(v -> callbacks.onOpenPrivateChat("carpool_" + id, ownerUid, "مشوار: " + dest));
            actions.addView(bChat);
            if (!phone.isEmpty()) {
                MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#0F6E56", "#FFFFFF");
                bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
                actions.addView(bCall);
            }
        }
        if ((isMine || isAdmin) && !"closed".equals(status)) {
            MaterialButton bDone = ShabramantModelsAndUtils.createActionButton(activity, "إنهاء الرحلة", "#D97706", "#FFFFFF");
            bDone.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.putSafe(t, "status", "closed");
                ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, id, t);
                onChanged.run();
            });
            actions.addView(bDone);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.deleteDocFromCloud(ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, id);
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private void bookCarpoolSeat(JSONObject t, Runnable onChanged) {
        int avail = t.optInt("availableSeats", 0);
        if (avail <= 0) {
            toast("عذراً، المقاعد اكتملت");
            return;
        }
        JSONArray passengers = t.optJSONArray("passengers");
        if (passengers == null) passengers = new JSONArray();
        JSONObject p = new JSONObject();
        ShabramantCommunityCoreHelper.putSafe(p, "uid", ShabramantCommunityCoreHelper.currentUid());
        ShabramantCommunityCoreHelper.putSafe(p, "name", ShabramantCommunityCoreHelper.currentUserName());
        passengers.put(p);
        ShabramantCommunityCoreHelper.putSafe(t, "passengers", passengers);
        ShabramantCommunityCoreHelper.putSafe(t, "availableSeats", Math.max(0, avail - 1));
        ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, t.optString("id"), t);
        toast("تم حجز مقعدك بنجاح ✓ يمكنك التنسيق مع القائد عبر الشات الخاص");
        onChanged.run();
    }

    private boolean isPassengerBooked(JSONObject t, String myUid) {
        if (myUid.isEmpty()) return false;
        JSONArray arr = t.optJSONArray("passengers");
        if (arr == null) return false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject p = arr.optJSONObject(i);
            if (p != null && myUid.equals(p.optString("uid"))) return true;
        }
        return false;
    }

    private void cancelCarpoolSeat(JSONObject t, String myUid) {
        JSONArray arr = t.optJSONArray("passengers");
        if (arr == null) return;
        JSONArray kept = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject p = arr.optJSONObject(i);
            if (p != null && myUid.equals(p.optString("uid"))) {
                removed = true;
            } else if (p != null) {
                kept.put(p);
            }
        }
        if (removed) {
            ShabramantCommunityCoreHelper.putSafe(t, "passengers", kept);
            int total = t.optInt("totalSeats", 3);
            ShabramantCommunityCoreHelper.putSafe(t, "availableSeats", Math.min(total, t.optInt("availableSeats", 0) + 1));
        }
    }

    private void showAddCarpoolDialog(List<JSONObject> trips, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        Spinner spDest = ShabramantCommunityCoreHelper.createSpinner(activity, Arrays.copyOfRange(CARPOOL_DESTS, 1, CARPOOL_DESTS.length));
        EditText etTime = ShabramantModelsAndUtils.createInput(activity, "موعد التحرك * (مثال: 7:30 صباحاً يومياً)");
        EditText etPickup = ShabramantModelsAndUtils.createInput(activity, "نقطة التجمع في شبرامنت * (مثال: أمام المسجد الكبير)");
        EditText etSeats = ShabramantModelsAndUtils.createInput(activity, "عدد المقاعد المتاحة (افتراضي 3)");
        etSeats.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText etFee = ShabramantModelsAndUtils.createInput(activity, "المساهمة الرمزية بالجنيه (اتركه 0 للمجاني الأخوي)");
        etFee.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText etCar = ShabramantModelsAndUtils.createInput(activity, "نوع ولون السيارة (مثال: نيسان صني فضي)");
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف للتنسيق *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);

        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "الوجهة من شبرامنت:"));
        f.addView(spDest);
        f.addView(etTime);
        f.addView(etPickup);
        f.addView(etSeats);
        f.addView(etFee);
        f.addView(etCar);
        f.addView(etPhone);

        new AlertDialog.Builder(activity)
                .setTitle("إعلان مشوار تشاركي من شبرامنت")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نشر المشوار ✓", (d, w) -> {
                    String time = etTime.getText().toString().trim();
                    String pickup = etPickup.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (time.isEmpty() || pickup.isEmpty() || phone.isEmpty()) {
                        toast("أدخل موعد التحرك ونقطة التجمع ورقم الهاتف");
                        return;
                    }
                    int seats = 3;
                    try {
                        String s = etSeats.getText().toString().trim();
                        if (!s.isEmpty()) seats = Math.max(1, Math.min(12, Integer.parseInt(s)));
                    } catch (Exception ignored) {}

                    String dest = String.valueOf(spDest.getSelectedItem());
                    String id = "crp_" + UUID.randomUUID().toString().substring(0, 10);
                    JSONObject obj = new JSONObject();
                    ShabramantCommunityCoreHelper.putSafe(obj, "id", id);
                    ShabramantCommunityCoreHelper.putSafe(obj, "title", "مشوار شبرامنت ⟵ " + dest);
                    ShabramantCommunityCoreHelper.putSafe(obj, "destination", dest);
                    ShabramantCommunityCoreHelper.putSafe(obj, "departureTime", time);
                    ShabramantCommunityCoreHelper.putSafe(obj, "pickupPoint", pickup);
                    ShabramantCommunityCoreHelper.putSafe(obj, "totalSeats", seats);
                    ShabramantCommunityCoreHelper.putSafe(obj, "availableSeats", seats);
                    ShabramantCommunityCoreHelper.putSafe(obj, "fee", etFee.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "carInfo", etCar.getText().toString().trim());
                    ShabramantCommunityCoreHelper.putSafe(obj, "phone", phone);
                    ShabramantCommunityCoreHelper.putSafe(obj, "passengers", new JSONArray());
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerUid", ShabramantCommunityCoreHelper.currentUid());
                    ShabramantCommunityCoreHelper.putSafe(obj, "ownerName", ShabramantCommunityCoreHelper.currentUserName());
                    ShabramantCommunityCoreHelper.putSafe(obj, "status", "approved");
                    ShabramantCommunityCoreHelper.putSafe(obj, "createdAtMs", System.currentTimeMillis());

                    trips.add(0, obj);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, trips);
                    ShabramantCommunityCoreHelper.upsertDocInCloud(ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, id, obj);
                    toast("تم نشر المشوار التشاركي بنجاح ✓");
                    onAdded.run();
                })
                .show();
    }

    // ==================== مركز مراجعة وتعديل وحذف المجتمع الخدمي للأدمن (الـ 10 أقسام معاً) ====================

    public void showAdminCommunityModerationSheet() {
        if (!isAlive()) return;
        if (!callbacks.isAdmin()) {
            toast("هذه اللوحة متاحة للإدارة فقط");
            return;
        }
        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(activity,
                "مركز التحكم والمراجعة الشامل للمجتمع ★",
                "بحث حي • تعديل كامل • اعتماد • تثبيت • إغلاق • حذف نهائي لجميع الـ 10 أقسام",
                R.drawable.ic_admin_control, "#0F6E56");

        final int[] activeIdx = {0};
        final String[] statusFilter = {"الكل"};
        final String[] searchQuery = {""};
        final List<JSONObject> currentItems = new ArrayList<>();

        String[] moduleLabels = new String[MODERATION_MODULES.length];
        for (int i = 0; i < MODERATION_MODULES.length; i++) moduleLabels[i] = MODERATION_MODULES[i][1];

        LinearLayout modTabsHost = new LinearLayout(activity);
        modTabsHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(modTabsHost);

        EditText etSearch = ShabramantModelsAndUtils.createInput(activity, "ابحث بالعنوان أو النص أو الكاتب أو الهاتف...");
        h.body.addView(etSearch);

        LinearLayout statusFilterHost = new LinearLayout(activity);
        statusFilterHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(statusFilterHost);

        TextView tvCountBar = new TextView(activity);
        tvCountBar.setTextSize(12f);
        tvCountBar.setTypeface(null, Typeface.BOLD);
        tvCountBar.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvCountBar.setPadding(dp(2), 0, dp(2), dp(8));
        h.body.addView(tvCountBar);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listHost);

        final Runnable[] renderList = new Runnable[1];
        final Runnable[] loadSelectedModule = new Runnable[1];

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery[0] = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                if (renderList[0] != null) renderList[0].run();
            }
        });

        renderList[0] = () -> {
            String curCol = MODERATION_MODULES[activeIdx[0]][0];
            boolean isPublicGroup = ShabramantSocialProfileHelper.COL_PUBLIC_GROUP.equals(curCol);
            ShabramantCommunityCoreHelper.buildFilterChipsRow(activity, modTabsHost, moduleLabels, moduleLabels[activeIdx[0]], chosen -> {
                for (int i = 0; i < moduleLabels.length; i++) {
                    if (moduleLabels[i].equals(chosen)) {
                        activeIdx[0] = i;
                        break;
                    }
                }
                loadSelectedModule[0].run();
            });
            ShabramantCommunityCoreHelper.buildFilterChipsRow(activity, statusFilterHost,
                    new String[]{"الكل", "بانتظار الاعتماد", "منشور", "مغلق / مرفوض"}, statusFilter[0], chosen -> {
                        statusFilter[0] = chosen;
                        renderList[0].run();
                    });

            listHost.removeAllViews();
            int shown = 0;
            int pendingCnt = 0;
            for (JSONObject o : currentItems) {
                if ("pending".equals(o.optString("status", "approved"))) pendingCnt++;
            }

            for (JSONObject o : currentItems) {
                String st = o.optString("status", "approved");
                if ("بانتظار الاعتماد".equals(statusFilter[0]) && !"pending".equals(st)) continue;
                if ("منشور".equals(statusFilter[0]) && !"approved".equals(st)) continue;
                if ("مغلق / مرفوض".equals(statusFilter[0]) && !"closed".equals(st) && !"rejected".equals(st)) continue;

                String id = o.optString("id");
                String title = o.optString("title");
                if (title.isEmpty()) title = o.optString("caption");
                if (title.isEmpty()) title = o.optString("text", "عنصر #" + id);
                String body = o.optString("description");
                if (body.isEmpty()) body = o.optString("text");
                if (body.isEmpty()) body = o.optString("caption");
                if (body.isEmpty()) body = o.optString("stops");
                String owner = o.optString("ownerName", "مستخدم");
                String phone = o.optString("phone");

                if (!searchQuery[0].isEmpty()) {
                    String hay = (title + " " + body + " " + owner + " " + phone).toLowerCase(Locale.ROOT);
                    if (!hay.contains(searchQuery[0])) continue;
                }

                shown++;
                MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                card.addView(row);

                boolean pinned = o.optBoolean("pinned", false);
                TextView tvT = new TextView(activity);
                tvT.setText((pinned ? "📌 " : "") + title);
                tvT.setTextSize(14.5f);
                tvT.setTypeface(null, Typeface.BOLD);
                tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                row.addView(tvT);

                if (!body.isEmpty() && !body.equals(title)) {
                    TextView tvB = new TextView(activity);
                    tvB.setText(body.length() > 140 ? body.substring(0, 137) + "..." : body);
                    tvB.setTextSize(12f);
                    tvB.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                    tvB.setPadding(0, dp(3), 0, dp(2));
                    row.addView(tvB);
                }

                TextView tvMeta = new TextView(activity);
                tvMeta.setText("الكاتب: " + owner
                        + (phone.isEmpty() ? "" : " • " + phone)
                        + " • الحالة: " + st
                        + " • " + ShabramantCommunityCoreHelper.formatRelativeTimeAr(o.optLong("createdAtMs", System.currentTimeMillis())));
                tvMeta.setTextSize(11.5f);
                tvMeta.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                tvMeta.setPadding(0, dp(2), 0, dp(8));
                row.addView(tvMeta);

                HorizontalScrollView hs = new HorizontalScrollView(activity);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout acts = new LinearLayout(activity);
                acts.setOrientation(LinearLayout.HORIZONTAL);
                hs.addView(acts);

                MaterialButton bEdit = ShabramantModelsAndUtils.createActionButton(activity, "تعديل كامل ✏️", "#1D4ED8", "#FFFFFF");
                bEdit.setOnClickListener(v -> showAdminEditCommunityItemDialog(curCol, o, () -> {
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                    renderList[0].run();
                }));
                acts.addView(bEdit);

                if (!"approved".equals(st)) {
                    MaterialButton bApp = ShabramantModelsAndUtils.createActionButton(activity, "اعتماد ونشر ✓", "#059669", "#FFFFFF");
                    bApp.setOnClickListener(v -> {
                        ShabramantCommunityCoreHelper.putSafe(o, "status", "approved");
                        ShabramantCommunityCoreHelper.upsertDocInCloud(curCol, id, o);
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                        toast("تم الاعتماد والنشر ✓");
                        renderList[0].run();
                    });
                    acts.addView(bApp);
                }
                String itemPhoto = ShabramantModelsAndUtils.firstNonEmpty(
                        o.optString("photoUrl"), o.optString("sharedProductImage"));
                if (!itemPhoto.isEmpty()) {
                    MaterialButton bDelImg = ShabramantModelsAndUtils.createActionButton(
                            activity, "حذف الصورة فقط 🗑️", "#FFEDD5", "#9A3412");
                    bDelImg.setOnClickListener(v -> new AlertDialog.Builder(activity)
                            .setTitle("حذف الصورة")
                            .setMessage("هل تريد حذف الصورة المرفقة بهذا المنشور نهائياً؟")
                            .setNegativeButton("إلغاء", null)
                            .setPositiveButton("حذف الصورة", (d, w) -> {
                                ShabramantCommunityCoreHelper.putSafe(o, "photoUrl", "");
                                ShabramantCommunityCoreHelper.putSafe(o, "sharedProductImage", "");
                                ShabramantCommunityCoreHelper.upsertDocInCloud(curCol, id, o);
                                ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                                toast("تم حذف الصورة نهائياً ✓");
                                renderList[0].run();
                            })
                            .show());
                    acts.addView(bDelImg);
                }

                if (isPublicGroup) {
                    org.json.JSONArray cArr = o.optJSONArray("comments");
                    int cCnt = cArr == null ? 0 : cArr.length();
                    if (cCnt > 0) {
                        MaterialButton bCmts = ShabramantModelsAndUtils.createActionButton(
                                activity, "التعليقات (" + cCnt + ") 💬", "#EDE9FE", "#5B21B6");
                        bCmts.setOnClickListener(v -> showAdminCommentsModerationDialog(curCol, o, () -> {
                            ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                            renderList[0].run();
                        }));
                        acts.addView(bCmts);
                    }
                    MaterialButton bPin = ShabramantModelsAndUtils.createActionButton(
                            activity, pinned ? "إلغاء التثبيت" : "تثبيت 📌", "#FEF3C7", "#92400E");
                    bPin.setOnClickListener(v -> {
                        ShabramantCommunityCoreHelper.putSafe(o, "pinned", !pinned);
                        ShabramantCommunityCoreHelper.upsertDocInCloud(curCol, id, o);
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                        toast(!pinned ? "تم تثبيت المنشور بالأعلى 📌" : "تم إلغاء التثبيت");
                        renderList[0].run();
                    });
                    acts.addView(bPin);
                }
                if (!"rejected".equals(st)) {
                    MaterialButton bRej = ShabramantModelsAndUtils.createActionButton(activity, "إخفاء / رفض", "#D97706", "#FFFFFF");
                    bRej.setOnClickListener(v -> {
                        ShabramantCommunityCoreHelper.putSafe(o, "status", "rejected");
                        ShabramantCommunityCoreHelper.upsertDocInCloud(curCol, id, o);
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                        toast("تم إخفاء العنصر");
                        renderList[0].run();
                    });
                    acts.addView(bRej);
                }
                if (!"closed".equals(st)) {
                    MaterialButton bCls = ShabramantModelsAndUtils.createActionButton(activity, "إغلاق / مكتمل", "#475569", "#FFFFFF");
                    bCls.setOnClickListener(v -> {
                        ShabramantCommunityCoreHelper.putSafe(o, "status", "closed");
                        ShabramantCommunityCoreHelper.upsertDocInCloud(curCol, id, o);
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                        renderList[0].run();
                    });
                    acts.addView(bCls);
                }
                final String finalTitle = title;
                MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف نهائي 🗑️", "#FEE2E2", "#991B1B");
                bDel.setOnClickListener(v -> new AlertDialog.Builder(activity)
                        .setTitle("تأكيد الحذف النهائي")
                        .setMessage("هل تريد حذف «" + finalTitle + "» نهائياً من السحابة والتطبيق؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف نهائي", (d, w) -> {
                            ShabramantCommunityCoreHelper.deleteDocFromCloud(curCol, id);
                            currentItems.remove(o);
                            ShabramantCommunityCoreHelper.saveCachedCollection(prefs, curCol, currentItems);
                            toast("تم الحذف النهائي ✓");
                            renderList[0].run();
                        })
                        .show());
                acts.addView(bDel);

                row.addView(hs);
                listHost.addView(card);
            }
            tvCountBar.setText("قسم «" + moduleLabels[activeIdx[0]] + "»: المعروض " + shown
                    + " من " + currentItems.size()
                    + (pendingCnt > 0 ? " • بانتظار المراجعة: " + pendingCnt : " • الكل مراجَع ✓"));
            if (shown == 0) {
                ShabramantCommunityCoreHelper.addEmptyState(activity, listHost,
                        "لا توجد منشورات مطابقة في قسم «" + moduleLabels[activeIdx[0]] + "» حالياً.");
            }
        };

        loadSelectedModule[0] = () -> {
            String curCol = MODERATION_MODULES[activeIdx[0]][0];
            currentItems.clear();
            currentItems.addAll(ShabramantCommunityCoreHelper.loadCachedCollection(prefs, curCol));
            renderList[0].run();
            ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, curCol, fresh -> {
                if (!isAlive() || !h.dialog.isShowing()) return;
                if (!curCol.equals(MODERATION_MODULES[activeIdx[0]][0])) return;
                currentItems.clear();
                currentItems.addAll(fresh);
                renderList[0].run();
            });
        };

        loadSelectedModule[0].run();
        h.dialog.show();
    }

    private void showAdminCommentsModerationDialog(@NonNull String col, @NonNull JSONObject post, @NonNull Runnable onChanged) {
        String ownerName = post.optString("ownerName", "عضو").trim();
        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(
                activity,
                "رقابة وحذف التعليقات 🛡️",
                "تعليقات منشور " + (ownerName.isEmpty() ? "عضو" : ownerName),
                R.drawable.ic_public_group,
                "#5B21B6");
        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(listBox);

        final boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        final int delBgColor = night ? Color.parseColor("#3F1D24") : Color.parseColor("#FEE2E2");
        final int delTextColor = night ? Color.parseColor("#FCA5A5") : Color.parseColor("#B91C1C");

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            listBox.removeAllViews();
            org.json.JSONArray arr = post.optJSONArray("comments");
            if (arr == null || arr.length() == 0) {
                ShabramantCommunityCoreHelper.addEmptyState(activity, listBox, "لا توجد تعليقات على هذا المنشور.");
                return;
            }
            for (int i = 0; i < arr.length(); i++) {
                final int idx = i;
                JSONObject c = arr.optJSONObject(i);
                if (c == null) continue;
                MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
                LinearLayout inner = new LinearLayout(activity);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(12), dp(10), dp(12), dp(10));
                card.addView(inner);

                LinearLayout top = new LinearLayout(activity);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView tvA = new TextView(activity);
                tvA.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                tvA.setText(c.optString("authorName", "عضو") + " • "
                        + ShabramantCommunityCoreHelper.formatRelativeTimeAr(c.optLong("atMs", System.currentTimeMillis())));
                tvA.setTextSize(12.5f);
                tvA.setTypeface(null, Typeface.BOLD);
                tvA.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
                top.addView(tvA);

                TextView tvDel = new TextView(activity);
                tvDel.setText("حذف 🗑️");
                tvDel.setTextSize(11f);
                tvDel.setTypeface(null, Typeface.BOLD);
                tvDel.setTextColor(delTextColor);
                tvDel.setPadding(dp(9), dp(3), dp(9), dp(3));
                android.graphics.drawable.GradientDrawable delBg = new android.graphics.drawable.GradientDrawable();
                delBg.setColor(delBgColor);
                delBg.setCornerRadius(dp(12));
                tvDel.setBackground(delBg);
                tvDel.setOnClickListener(v -> new AlertDialog.Builder(activity)
                        .setTitle("حذف التعليق")
                        .setMessage("هل تريد حذف هذا التعليق نهائياً؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف نهائي", (d2, w2) -> {
                            org.json.JSONArray curArr = post.optJSONArray("comments");
                            org.json.JSONArray rebuilt = new org.json.JSONArray();
                            if (curArr != null) {
                                for (int k = 0; k < curArr.length(); k++) {
                                    if (k != idx) rebuilt.put(curArr.opt(k));
                                }
                            }
                            ShabramantCommunityCoreHelper.putSafe(post, "comments", rebuilt);
                            ShabramantCommunityCoreHelper.upsertDocInCloud(col, post.optString("id"), post);
                            toast("تم حذف التعليق ✓");
                            render[0].run();
                            onChanged.run();
                        })
                        .show());
                top.addView(tvDel);
                inner.addView(top);

                TextView tvBody = new TextView(activity);
                tvBody.setText(c.optString("text"));
                tvBody.setTextSize(13.5f);
                tvBody.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                tvBody.setPadding(0, dp(5), 0, 0);
                inner.addView(tvBody);
                listBox.addView(card);
            }
        };
        render[0].run();
        h.dialog.show();
    }

    private void showAdminEditCommunityItemDialog(@NonNull String col, @NonNull JSONObject o, @NonNull Runnable onSaved) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        String titleKey = o.has("title") ? "title" : (o.has("caption") ? "caption" : "title");
        String bodyKey = o.has("text") ? "text" : (o.has("caption") ? "caption"
                : (o.has("stops") ? "stops" : (o.has("requirements") ? "requirements" : "description")));
        String priceKey = o.has("price") ? "price" : (o.has("salary") ? "salary"
                : (o.has("deliveryFee") ? "deliveryFee" : "fee"));
        String locKey = o.has("area") ? "area" : (o.has("place") ? "place"
                : (o.has("address") ? "address" : (o.has("pickupPoint") ? "pickupPoint" : "area")));

        EditText etTitle = ShabramantModelsAndUtils.createInput(activity, "العنوان الرئيسي");
        etTitle.setText(o.optString(titleKey));
        EditText etBody = ShabramantModelsAndUtils.createInput(activity, "النص / التفاصيل / الوصف");
        etBody.setMinLines(3);
        etBody.setText(o.optString(bodyKey));
        EditText etPrice = ShabramantModelsAndUtils.createInput(activity, "السعر / الراتب / الأجر (اختياري)");
        etPrice.setText(o.optString(priceKey));
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم الهاتف / واتساب");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        etPhone.setText(o.optString("phone"));
        EditText etLoc = ShabramantModelsAndUtils.createInput(activity, "المنطقة / العنوان / المكان");
        etLoc.setText(o.optString(locKey));

        String[] statuses = {"approved", "pending", "closed", "rejected"};
        Spinner spStatus = ShabramantCommunityCoreHelper.createSpinner(activity, statuses);
        String curSt = o.optString("status", "approved");
        for (int i = 0; i < statuses.length; i++) {
            if (statuses[i].equals(curSt)) { spStatus.setSelection(i); break; }
        }

        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "العنوان:"));
        f.addView(etTitle);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "التفاصيل:"));
        f.addView(etBody);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "السعر / القيمة:"));
        f.addView(etPrice);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "الهاتف:"));
        f.addView(etPhone);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "المكان / العنوان:"));
        f.addView(etLoc);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "الحالة:"));
        f.addView(spStatus);

        new AlertDialog.Builder(activity)
                .setTitle("تعديل إداري كامل ✏️")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ التعديلات ✓", (d, w) -> {
                    String newTitle = etTitle.getText().toString().trim();
                    String newBody = etBody.getText().toString().trim();
                    if (titleKey.equals(bodyKey)) {
                        String combined = !newBody.isEmpty() ? newBody : newTitle;
                        ShabramantCommunityCoreHelper.putSafe(o, titleKey, combined);
                    } else {
                        if (!newTitle.isEmpty()) ShabramantCommunityCoreHelper.putSafe(o, titleKey, newTitle);
                        ShabramantCommunityCoreHelper.putSafe(o, bodyKey, newBody);
                    }
                    if (ShabramantSocialProfileHelper.COL_PUBLIC_GROUP.equals(col) && !newBody.isEmpty()) {
                        ShabramantCommunityCoreHelper.putSafe(o, "text", newBody);
                    }
                    if (!etPrice.getText().toString().trim().isEmpty() || o.has(priceKey)) {
                        ShabramantCommunityCoreHelper.putSafe(o, priceKey, etPrice.getText().toString().trim());
                    }
                    if (!etPhone.getText().toString().trim().isEmpty() || o.has("phone")) {
                        ShabramantCommunityCoreHelper.putSafe(o, "phone", etPhone.getText().toString().trim());
                    }
                    if (!etLoc.getText().toString().trim().isEmpty() || o.has(locKey)) {
                        ShabramantCommunityCoreHelper.putSafe(o, locKey, etLoc.getText().toString().trim());
                    }
                    ShabramantCommunityCoreHelper.putSafe(o, "status", String.valueOf(spStatus.getSelectedItem()));
                    ShabramantCommunityCoreHelper.upsertDocInCloud(col, o.optString("id"), o);
                    toast("تم حفظ التعديلات الإدارية بنجاح ✓");
                    onSaved.run();
                })
                .show();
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
