package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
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
import com.google.firebase.firestore.FirebaseFirestore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import io.github.karamegy.it.ShabramantCommunityCoreHelper.PhotoPickerBlock;
import io.github.karamegy.it.ShabramantCommunityCoreHelper.SheetHolder;
import io.github.karamegy.it.ShabramantModelsAndUtils.BackendCallback;
import io.github.karamegy.it.ShabramantModelsAndUtils.ProductEntry;
import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;

/**
 * الجروب العام لأهالي شبرامنت + الحالات اليومية (24 ساعة) + مشاركة المنتجات من الأنشطة التجارية + البروفايل الشخصي المتكامل:
 * 1) جروب عام للتواصل والمناقشات ورفع الصور والتعليقات والإعجابات وتثبيت الأدمن
 * 2) شريط حالات أهالي شبرامنت (صور من المعرض أو حالات نصية بتدرجات عالمية تنتهي تلقائياً بعد 24 ساعة)
 * 3) مشاركة أي منتج من أي نشاط تجاري داخل الجروب العام بصورته وسعره ورابط المحل وطلب واتساب/شات
 * 4) بروفايل شخصي متكامل يعبر عن هوية العضو (غلاف مخصص، نبذة، مهنة، منطقة، فصيلة دم، أنشطته، منشوراته، ومشاركاته في الـ 8 أقسام)
 */
public final class ShabramantSocialProfileHelper {

    public interface Callbacks {
        boolean isSignedInWithGoogle();
        boolean isAdmin();
        boolean isSuperAdmin();
        String getAppName();
        List<ServiceItem> getMyBusinesses();
        List<ServiceItem> getAllLoadedServices();
        void onRequireGoogleSignIn(@NonNull Runnable afterLogin);
        void onOpenPrivateChat(@NonNull String roomKey, @NonNull String targetUid, @NonNull String title);
        void onOpenBusinessProfile(@NonNull ServiceItem item);
        void onOpenManageMyBusinesses();
        void onOpenManageBusinessProducts(@NonNull ServiceItem item);
        void onOpenAddBusinessForm();
        void onOpenMyChatsInbox();
        void onOpenAdminDashboard();
        void onOpenCommunityModule(@NonNull String moduleKey);
        void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken, @NonNull BackendCallback callback);
        void onRequestPhotoPick();
    }

    public static final String COL_PUBLIC_GROUP = "community_public_group";
    public static final String COL_GROUP_STORIES = "community_group_stories";
    public static final String COL_USER_PROFILES = "user_profiles";

    private static final String[] GROUP_TOPICS = {
            "الكل", "منشورات عامة", "منتجات وعروض المحلات", "أسئلة الجيران", "صور شبرامنت"
    };
    private static final String[] STORY_THEME_NAMES = {
            "زمردي فاخر", "أزرق سماوي", "بنفسجي ملكي", "ذهبي غروب", "أحمر قرمزي"
    };
    private static final String[][] STORY_THEMES = {
            {"#064E3B", "#10B981"},
            {"#0C4A6E", "#0284C7"},
            {"#4C1D95", "#8B5CF6"},
            {"#78350F", "#F59E0B"},
            {"#7F1D1D", "#EF4444"}
    };
    private static final String[] BLOOD_OPTIONS = {
            "غير محدد", "O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-"
    };
    // {key, emoji, labelAr, lightBg, lightFg, darkBg, darkFg}
    private static final String[][] REACTION_DEFS = {
            {"like",  "👍", "أعجبني",  "#EFF6FF", "#1D4ED8", "#1E293B", "#93C5FD"},
            {"love",  "❤️", "أحببته",  "#FFF1F2", "#BE123C", "#2A1F24", "#FDA4AF"},
            {"haha",  "😂", "أضحكني",  "#FEF3C7", "#B45309", "#2D2414", "#FCD34D"},
            {"wow",   "😮", "أدهشني",  "#F3E8FF", "#7C3AED", "#241C33", "#C4B5FD"},
            {"angry", "😡", "أغضبني",  "#FEE2E2", "#B91C1C", "#301A1A", "#FCA5A5"}
    };
    private static final String[][] EIGHT_COLLECTIONS = {
            {ShabramantCommunityCoreHelper.COL_USED_MARKET, "used_market", "سوق المستعمل"},
            {ShabramantCommunityCoreHelper.COL_CLINIC_QUEUES, "clinic_queue", "دور العيادات"},
            {ShabramantCommunityCoreHelper.COL_LOCAL_JOBS, "local_jobs", "وظائف البلد"},
            {ShabramantCommunityCoreHelper.COL_CHARITY_BANK, "charity_bank", "بنك الخير والدم"},
            {ShabramantCommunityCoreHelper.COL_LOST_FOUND, "lost_found", "المفقودات"},
            {ShabramantCommunityCoreHelper.COL_DELIVERY_ORDERS, "unified_delivery", "كابتن دليفري"},
            {ShabramantCommunityCoreHelper.COL_EDU_HUB, "edu_hub", "الطلاب والسناتر"},
            {ShabramantCommunityCoreHelper.COL_CARPOOL_RIDES, "carpool_rides", "المشاوير"}
    };

    private final AppCompatActivity activity;
    private final Callbacks callbacks;
    private final SharedPreferences prefs;

    private boolean waitingForSocialPhoto = false;
    private EditText pendingPhotoUrlInput;
    private ImageView pendingPhotoPreview;
    private TextView pendingPhotoStatus;
    private MaterialButton pendingPhotoPickBtn;
    private AlertDialog activeUploadDialog;
    private int activeUploads = 0;

    public ShabramantSocialProfileHelper(@NonNull AppCompatActivity activity, @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.callbacks = callbacks;
        this.prefs = activity.getSharedPreferences(ShabramantCommunityCoreHelper.CACHE_PREFS, Context.MODE_PRIVATE);
    }

    public boolean handlePickedImage(@NonNull Uri uri) {
        if (!waitingForSocialPhoto) return false;
        waitingForSocialPhoto = false;
        if (pendingPhotoUrlInput == null || pendingPhotoPreview == null) {
            toast("افتح نافذة النشر مرة أخرى لاختيار الصورة");
            return true;
        }
        ShabramantCommunityCoreHelper.uploadCommunityPhoto(activity, callbacks::onSendBackendRequest, uri,
                pendingPhotoUrlInput, pendingPhotoPreview, pendingPhotoStatus,
                pendingPhotoPickBtn, activeUploadDialog, delta -> activeUploads = Math.max(0, activeUploads + delta));
        return true;
    }

    public void clearPendingPhotoPick() {
        waitingForSocialPhoto = false;
    }

    // ==================== 1) الجروب العام لأهالي شبرامنت + شريط الحالات (24 ساعة) ====================

    public void showPublicGroupSheet() {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PUBLIC_GROUP)
                && !callbacks.isAdmin()) {
            toast("الجروب العام موقوف مؤقتاً من الإدارة");
            return;
        }
        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(activity,
                "الجروب العام لأهالي شبرامنت",
                "تواصل عام، حالات 24 ساعة، صور، ومشاركة منتجات المحلات والأنشطة",
                R.drawable.ic_public_group, "#0D9488");

        final String[] selectedTopic = {"الكل"};
        final List<JSONObject> stories = new ArrayList<>(
                ShabramantCommunityCoreHelper.loadCachedCollection(prefs, COL_GROUP_STORIES));
        final List<JSONObject> posts = new ArrayList<>(
                ShabramantCommunityCoreHelper.loadCachedCollection(prefs, COL_PUBLIC_GROUP));

        // 1) شريط حالات الجيران (24 ساعة)
        TextView tvStoryHdr = new TextView(activity);
        tvStoryHdr.setText("حالات أهالي شبرامنت اليوم (24 ساعة)");
        tvStoryHdr.setTextSize(13f);
        tvStoryHdr.setTypeface(null, Typeface.BOLD);
        tvStoryHdr.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvStoryHdr.setPadding(0, 0, 0, dp(6));
        h.body.addView(tvStoryHdr);

        LinearLayout storiesHost = new LinearLayout(activity);
        storiesHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(storiesHost);

        // 2) شريط النشر السريع
        MaterialButton btnCompose = ShabramantModelsAndUtils.createActionButton(
                activity, "+ اكتب منشوراً أو شارك صورة / منتج في الجروب العام", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        cLp.topMargin = dp(6);
        cLp.bottomMargin = dp(10);
        btnCompose.setLayoutParams(cLp);
        h.body.addView(btnCompose);

        // 3) فلاتر التصنيف + المنشورات
        LinearLayout filterHost = new LinearLayout(activity);
        filterHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(filterHost);

        LinearLayout feedHost = new LinearLayout(activity);
        feedHost.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(feedHost);

        final Runnable[] renderAll = new Runnable[1];
        renderAll[0] = () -> {
            renderStoriesStrip(storiesHost, stories, renderAll[0]);
            ShabramantCommunityCoreHelper.buildFilterChipsRow(activity, filterHost, GROUP_TOPICS, selectedTopic[0], chosen -> {
                selectedTopic[0] = chosen;
                renderAll[0].run();
            });
            feedHost.removeAllViews();

            // ترتيب المنشورات المثبّتة أولاً ثم الأحدث
            List<JSONObject> sorted = new ArrayList<>(posts);
            Collections.sort(sorted, (a, b) -> {
                boolean pa = a.optBoolean("pinned", false);
                boolean pb = b.optBoolean("pinned", false);
                if (pa != pb) return pa ? -1 : 1;
                return Long.compare(b.optLong("createdAtMs", 0L), a.optLong("createdAtMs", 0L));
            });

            String myUid = ShabramantCommunityCoreHelper.currentUid();
            boolean isAdmin = callbacks.isAdmin();
            int shown = 0;
            for (JSONObject p : sorted) {
                String st = p.optString("status", "approved");
                if ("rejected".equals(st) && !isAdmin) continue;
                String topic = p.optString("topic", "منشورات عامة");
                if (!"الكل".equals(selectedTopic[0]) && !selectedTopic[0].equals(topic)) continue;
                shown++;
                feedHost.addView(buildGroupPostCard(p, myUid, isAdmin, h.dialog, () -> {
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, COL_PUBLIC_GROUP, posts);
                    renderAll[0].run();
                }, () -> {
                    posts.remove(p);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, COL_PUBLIC_GROUP, posts);
                    renderAll[0].run();
                }));
            }
            if (shown == 0) {
                ShabramantCommunityCoreHelper.addEmptyState(activity, feedHost,
                        "مرحباً بك في الجروب العام لأهالي شبرامنت! كن أول من يشارك صورة أو سؤالاً أو منتجاً من نشاطك التجاري.");
            }
        };

        btnCompose.setOnClickListener(v -> ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> showCreateGroupPostDialog(posts, renderAll[0])));

        renderAll[0].run();
        h.dialog.show();

        ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, COL_GROUP_STORIES, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            stories.clear();
            stories.addAll(fresh);
            renderAll[0].run();
        });
        ShabramantCommunityCoreHelper.fetchCollectionFromCloud(prefs, COL_PUBLIC_GROUP, fresh -> {
            if (!isAlive() || !h.dialog.isShowing()) return;
            posts.clear();
            posts.addAll(fresh);
            renderAll[0].run();
        });
    }

    private void renderStoriesStrip(LinearLayout host, List<JSONObject> stories, Runnable onUpdated) {
        host.removeAllViews();
        long now = System.currentTimeMillis();
        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(10));
        hsv.addView(row);

        // بطاقة + أضف حالتك العصرية
        row.addView(ShabramantLuxuryMediaUi.createAddStoryCard(
                activity, "أضف حالتك", "تختفي خلال 24س",
                () -> ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                        activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                        callbacks::onRequireGoogleSignIn,
                        () -> showCreateStoryDialog(stories, onUpdated))));

        for (JSONObject st : stories) {
            long exp = st.optLong("expiresAtMs", st.optLong("createdAtMs", now) + 86400000L);
            if (exp < now) continue;

            String photo = st.optString("photoUrl");
            int themeIdx = Math.max(0, Math.min(st.optInt("themeIdx", 0), STORY_THEMES.length - 1));
            String ownerName = st.optString("ownerName", "جار");
            long ts = st.optLong("createdAtMs", now);
            String badge = photo.isEmpty()
                    ? st.optString("caption", "حالة")
                    : ShabramantCommunityCoreHelper.formatRelativeTimeAr(ts);

            row.addView(ShabramantLuxuryMediaUi.createLuxuryStoryCard(
                    activity,
                    ownerName,
                    badge,
                    photo,
                    STORY_THEMES[themeIdx][0],
                    STORY_THEMES[themeIdx][1],
                    "#10B981",
                    () -> showStoryViewerDialog(st, () -> {
                        stories.remove(st);
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, COL_GROUP_STORIES, stories);
                        onUpdated.run();
                    }, () -> {
                        ShabramantCommunityCoreHelper.saveCachedCollection(prefs, COL_GROUP_STORIES, stories);
                        onUpdated.run();
                    })));
        }
        host.addView(hsv);
    }

    private void showStoryViewerDialog(JSONObject st, Runnable onDeleted, Runnable onModified) {
        String id = st.optString("id");
        String ownerUid = st.optString("ownerUid");
        String ownerName = st.optString("ownerName", "عضو شبرامنت");
        String caption = st.optString("caption");
        String photo = st.optString("photoUrl");
        int themeIdx = Math.max(0, Math.min(st.optInt("themeIdx", 0), STORY_THEMES.length - 1));
        long ts = st.optLong("createdAtMs", System.currentTimeMillis());
        boolean canDelete = callbacks.isAdmin() || (!ownerUid.isEmpty() && ownerUid.equals(ShabramantCommunityCoreHelper.currentUid()));

        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout acts = new LinearLayout(activity);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setPadding(0, dp(4), 0, 0);
        actScroll.addView(acts);

        MaterialButton bLike = ShabramantModelsAndUtils.createActionButton(activity, "👍 تفاعل", "#33F43F5E", "#FDA4AF");
        Runnable syncStoryBtn = () -> applyReactionButtonStyle(bLike, st, ShabramantCommunityCoreHelper.currentUid(), true);
        syncStoryBtn.run();
        bLike.setOnClickListener(v -> openReactionPickerGuarded(COL_GROUP_STORIES, id, st, () -> {
            syncStoryBtn.run();
            if (onModified != null) onModified.run();
        }));
        acts.addView(bLike);

        final android.app.Dialog[] dlgRef = new android.app.Dialog[1];

        if (!ownerUid.isEmpty() && !ownerUid.equals(ShabramantCommunityCoreHelper.currentUid())) {
            MaterialButton bReply = ShabramantModelsAndUtils.createActionButton(activity, "رد خاص 💬", "#0F766E", "#FFFFFF");
            bReply.setOnClickListener(v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                callbacks.onOpenPrivateChat("story_" + id, ownerUid, "حالة: " + ownerName);
            });
            acts.addView(bReply);
        }
        if (canDelete && !photo.isEmpty()) {
            MaterialButton bDelImg = ShabramantModelsAndUtils.createActionButton(activity, "حذف الصورة 🗑️", "#44F59E0B", "#FDE68A");
            bDelImg.setOnClickListener(v -> new AlertDialog.Builder(activity)
                    .setTitle("حذف صورة الحالة")
                    .setMessage("هل تريد حذف صورة هذه الحالة نهائياً؟")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("حذف الصورة", (d2, w2) -> {
                        if (dlgRef[0] != null) dlgRef[0].dismiss();
                        if (caption.isEmpty()) {
                            ShabramantCommunityCoreHelper.deleteDocFromCloud(COL_GROUP_STORIES, id);
                            toast("تم حذف صورة الحالة ✓");
                            onDeleted.run();
                        } else {
                            ShabramantCommunityCoreHelper.putSafe(st, "photoUrl", "");
                            ShabramantCommunityCoreHelper.upsertDocInCloud(COL_GROUP_STORIES, id, st);
                            toast("تم حذف الصورة مع الإبقاء على نص الحالة ✓");
                            onModified.run();
                        }
                    })
                    .show());
            acts.addView(bDelImg);
        }
        if (canDelete) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف الحالة 🗑️", "#55EF4444", "#FECACA");
            bDel.setOnClickListener(v -> new AlertDialog.Builder(activity)
                    .setTitle("حذف الحالة")
                    .setMessage("هل تريد حذف هذه الحالة نهائياً؟")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("حذف نهائي", (d2, w2) -> {
                        ShabramantCommunityCoreHelper.deleteDocFromCloud(COL_GROUP_STORIES, id);
                        if (dlgRef[0] != null) dlgRef[0].dismiss();
                        toast("تم حذف الحالة ✓");
                        onDeleted.run();
                    })
                    .show());
            acts.addView(bDel);
        }

        dlgRef[0] = ShabramantLuxuryMediaUi.showImmersiveStoryViewer(
                activity,
                ownerName,
                ShabramantCommunityCoreHelper.formatRelativeTimeAr(ts) + " • حالات أهالي شبرامنت",
                "✨ حالة 24 ساعة",
                caption,
                photo,
                STORY_THEMES[themeIdx][0],
                STORY_THEMES[themeIdx][1],
                actScroll);
    }

    private void showCreateStoryDialog(List<JSONObject> stories, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        PhotoPickerBlock pb = ShabramantCommunityCoreHelper.createPhotoPickerBlock(activity, () -> {
            waitingForSocialPhoto = true;
            callbacks.onRequestPhotoPick();
        });
        pendingPhotoUrlInput = pb.etUrl;
        pendingPhotoPreview = pb.ivPreview;
        pendingPhotoStatus = pb.tvStatus;
        pendingPhotoPickBtn = pb.btnPick;
        f.addView(pb.card);

        EditText etCaption = ShabramantModelsAndUtils.createInput(activity, "اكتب نص الحالة أو تعليق الصورة *");
        etCaption.setMinLines(2);
        Spinner spTheme = ShabramantCommunityCoreHelper.createSpinner(activity, STORY_THEME_NAMES);

        f.addView(etCaption);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "لون خلفية الحالة النصية:"));
        f.addView(spTheme);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("نشر حالة جديدة (تظهر لمدة 24 ساعة)")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نشر الحالة ✓", null)
                .create();
        activeUploadDialog = dlg;
        dlg.setOnDismissListener(di -> {
            if (activeUploadDialog == dlg) {
                activeUploadDialog = null;
                waitingForSocialPhoto = false;
                pendingPhotoUrlInput = null;
                pendingPhotoPreview = null;
                pendingPhotoStatus = null;
                pendingPhotoPickBtn = null;
            }
        });
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeUploads > 0) {
                toast("انتظر اكتمال رفع صورة الحالة أولاً...");
                return;
            }
            String cap = etCaption.getText().toString().trim();
            String photo = pb.etUrl.getText().toString().trim();
            if (cap.isEmpty() && photo.isEmpty()) {
                etCaption.setError("اكتب نصاً أو اختر صورة للحالة");
                return;
            }
            long now = System.currentTimeMillis();
            String id = "sty_" + UUID.randomUUID().toString().substring(0, 10);
            JSONObject obj = new JSONObject();
            ShabramantCommunityCoreHelper.putSafe(obj, "id", id);
            ShabramantCommunityCoreHelper.putSafe(obj, "caption", cap);
            ShabramantCommunityCoreHelper.putSafe(obj, "photoUrl", photo);
            ShabramantCommunityCoreHelper.putSafe(obj, "themeIdx", spTheme.getSelectedItemPosition());
            ShabramantCommunityCoreHelper.putSafe(obj, "likesCount", 0);
            ShabramantCommunityCoreHelper.putSafe(obj, "ownerUid", ShabramantCommunityCoreHelper.currentUid());
            ShabramantCommunityCoreHelper.putSafe(obj, "ownerName", resolveDisplayNameForSelf());
            ShabramantCommunityCoreHelper.putSafe(obj, "createdAtMs", now);
            ShabramantCommunityCoreHelper.putSafe(obj, "expiresAtMs", now + 86400000L);

            stories.add(0, obj);
            ShabramantCommunityCoreHelper.saveCachedCollection(prefs, COL_GROUP_STORIES, stories);
            ShabramantCommunityCoreHelper.upsertDocInCloud(COL_GROUP_STORIES, id, obj);
            dlg.dismiss();
            toast("تم نشر حالتك في الجروب العام لمدة 24 ساعة ✓");
            onAdded.run();
        });
    }

    private View buildGroupPostCard(JSONObject p, String myUid, boolean isAdmin,
                                    BottomSheetDialog parentSheet, Runnable onChanged, Runnable onRemoved) {
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        MaterialCardView card = ShabramantCommunityCoreHelper.createItemCard(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(10));
        card.addView(root);

        String id = p.optString("id");
        String ownerUid = p.optString("ownerUid");
        String ownerName = p.optString("ownerName", "عضو شبرامنت");
        String ownerPhoto = p.optString("ownerPhoto");
        String ownerRole = p.optString("ownerRole");
        String topic = p.optString("topic", "منشورات عامة");
        String text = p.optString("text");
        String photoUrl = p.optString("photoUrl");
        boolean pinned = p.optBoolean("pinned", false);
        long ts = p.optLong("createdAtMs", System.currentTimeMillis());
        int likes = p.optInt("likesCount", 0);
        JSONArray comments = p.optJSONArray("comments");
        int commentCount = comments == null ? 0 : comments.length();
        boolean isMine = !myUid.isEmpty() && myUid.equals(ownerUid);

        // رأس المنشور (قابل للضغط لعرض بروفايل العضو)
        LinearLayout hdr = new LinearLayout(activity);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setOnClickListener(v -> showRichUserProfileSheet(ownerUid, ownerName, ownerPhoto));

        MaterialCardView av = new MaterialCardView(activity);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        avLp.setMarginEnd(dp(10));
        av.setLayoutParams(avLp);
        av.setRadius(dp(20));
        av.setCardElevation(0f);
        av.setCardBackgroundColor(Color.parseColor("#0F6E56"));
        if (!ownerPhoto.isEmpty()) {
            ImageView ivAv = new ImageView(activity);
            ivAv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            ivAv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(activity).load(ownerPhoto).circleCrop().into(ivAv);
            av.addView(ivAv);
        } else {
            TextView tvIn = new TextView(activity);
            tvIn.setText(ownerName.isEmpty() ? "ش" : ownerName.substring(0, 1));
            tvIn.setTextColor(Color.WHITE);
            tvIn.setTextSize(15f);
            tvIn.setTypeface(null, Typeface.BOLD);
            tvIn.setGravity(Gravity.CENTER);
            av.addView(tvIn);
        }
        hdr.addView(av);

        LinearLayout nameCol = new LinearLayout(activity);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvN = new TextView(activity);
        tvN.setText(ownerName + (ownerRole.isEmpty() ? "" : " • " + ownerRole));
        tvN.setTextSize(14f);
        tvN.setTypeface(null, Typeface.BOLD);
        tvN.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        nameCol.addView(tvN);

        TextView tvTime = new TextView(activity);
        tvTime.setText(topic + " • " + ShabramantCommunityCoreHelper.formatRelativeTimeAr(ts));
        tvTime.setTextSize(11.5f);
        tvTime.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        nameCol.addView(tvTime);
        hdr.addView(nameCol);

        if (pinned) {
            hdr.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مثبّت 📌", "#FEF3C7", "#92400E"));
        }
        root.addView(hdr);

        if (!text.isEmpty()) {
            TextView tvText = new TextView(activity);
            tvText.setText(text);
            tvText.setTextSize(14f);
            tvText.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            tvText.setPadding(0, dp(8), 0, dp(6));
            root.addView(tvText);
        }

        if (!photoUrl.isEmpty()) {
            Runnable deletePostPhoto = () -> {
                ShabramantCommunityCoreHelper.putSafe(p, "photoUrl", "");
                ShabramantCommunityCoreHelper.upsertDocInCloud(COL_PUBLIC_GROUP, id, p);
                toast("تم حذف صورة المنشور بنجاح ✓");
                onChanged.run();
            };
            MaterialCardView imgCard = new MaterialCardView(activity);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            iLp.bottomMargin = dp(8);
            imgCard.setLayoutParams(iLp);
            imgCard.setRadius(dp(14));
            imgCard.setCardElevation(0f);

            FrameLayout imgFrame = new FrameLayout(activity);
            ImageView iv = new ImageView(activity);
            iv.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, dp(210)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(activity).load(photoUrl).centerCrop().into(iv);
            iv.setOnClickListener(v -> ShabramantCommunityCoreHelper.showFullPhotoDialog(
                    activity, ownerName, text, photoUrl, isAdmin || isMine, deletePostPhoto));
            imgFrame.addView(iv);

            if (isAdmin || isMine) {
                TextView tvDelPhoto = new TextView(activity);
                tvDelPhoto.setText("حذف الصورة 🗑️");
                tvDelPhoto.setTextSize(11f);
                tvDelPhoto.setTypeface(null, Typeface.BOLD);
                tvDelPhoto.setTextColor(Color.WHITE);
                tvDelPhoto.setPadding(dp(10), dp(4), dp(10), dp(4));
                tvDelPhoto.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#CC991B1B"));
                FrameLayout.LayoutParams dLp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
                dLp.gravity = Gravity.TOP | Gravity.END;
                dLp.setMargins(dp(8), dp(8), dp(8), dp(8));
                tvDelPhoto.setLayoutParams(dLp);
                tvDelPhoto.setOnClickListener(v -> new AlertDialog.Builder(activity)
                        .setTitle("حذف صورة المنشور")
                        .setMessage("هل تريد حذف الصورة فقط مع الإبقاء على نص المنشور؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف الصورة", (d, w) -> deletePostPhoto.run())
                        .show());
                imgFrame.addView(tvDelPhoto);
            }

            imgCard.addView(imgFrame);
            root.addView(imgCard);
        }

        // بطاقة المنتج المشارك من النشاط التجاري (إن وُجدت)
        String sharedProdName = p.optString("sharedProductName");
        String sharedBizId = p.optString("sharedBizId");
        String sharedBizName = p.optString("sharedBizName");
        String sharedPrice = p.optString("sharedProductPrice");
        String sharedProdImg = p.optString("sharedProductImage");
        String sharedPhone = p.optString("sharedBizPhone");

        if (!sharedProdName.isEmpty() || !sharedBizName.isEmpty()) {
            Runnable deleteSharedImg = () -> {
                ShabramantCommunityCoreHelper.putSafe(p, "sharedProductImage", "");
                ShabramantCommunityCoreHelper.upsertDocInCloud(COL_PUBLIC_GROUP, id, p);
                toast("تم حذف صورة المنتج من المنشور ✓");
                onChanged.run();
            };
            MaterialCardView prodBox = new MaterialCardView(activity);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pLp.bottomMargin = dp(8);
            prodBox.setLayoutParams(pLp);
            prodBox.setRadius(dp(14));
            prodBox.setCardElevation(0f);
            prodBox.setCardBackgroundColor(night ? Color.parseColor("#132520") : Color.parseColor("#ECFDF5"));
            prodBox.setStrokeWidth(dp(1));
            prodBox.setStrokeColor(Color.parseColor("#10B981"));

            LinearLayout pIn = new LinearLayout(activity);
            pIn.setOrientation(LinearLayout.VERTICAL);
            pIn.setPadding(dp(10), dp(10), dp(10), dp(10));
            prodBox.addView(pIn);

            LinearLayout pRow = new LinearLayout(activity);
            pRow.setOrientation(LinearLayout.HORIZONTAL);
            pRow.setGravity(Gravity.CENTER_VERTICAL);
            if (!sharedProdImg.isEmpty()) {
                MaterialCardView ptc = new MaterialCardView(activity);
                LinearLayout.LayoutParams ptLp = new LinearLayout.LayoutParams(dp(54), dp(54));
                ptLp.setMarginEnd(dp(10));
                ptc.setLayoutParams(ptLp);
                ptc.setRadius(dp(10));
                ptc.setCardElevation(0f);
                ImageView ivP = new ImageView(activity);
                ivP.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                ivP.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Glide.with(activity).load(sharedProdImg).centerCrop().into(ivP);
                ptc.addView(ivP);
                ptc.setOnClickListener(v -> ShabramantCommunityCoreHelper.showFullPhotoDialog(
                        activity, sharedProdName, sharedPrice, sharedProdImg, isAdmin || isMine, deleteSharedImg));
                pRow.addView(ptc);
            }
            LinearLayout pCol = new LinearLayout(activity);
            pCol.setOrientation(LinearLayout.VERTICAL);
            pCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView tvPT = new TextView(activity);
            tvPT.setText(!sharedProdName.isEmpty() ? ("منتج: " + sharedProdName) : ("نشاط تجاري: " + sharedBizName));
            tvPT.setTextSize(14f);
            tvPT.setTypeface(null, Typeface.BOLD);
            tvPT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            pCol.addView(tvPT);

            TextView tvPB = new TextView(activity);
            tvPB.setText(sharedBizName + (sharedPrice.isEmpty() ? "" : " • السعر: " + sharedPrice));
            tvPB.setTextSize(12f);
            tvPB.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
            pCol.addView(tvPB);
            pRow.addView(pCol);
            pIn.addView(pRow);

            HorizontalScrollView pActScroll = new HorizontalScrollView(activity);
            pActScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout pActs = new LinearLayout(activity);
            pActs.setOrientation(LinearLayout.HORIZONTAL);
            pActs.setPadding(0, dp(8), 0, 0);
            pActScroll.addView(pActs);

            ServiceItem matchedBiz = findLoadedBusiness(sharedBizId, sharedBizName);
            if (matchedBiz != null) {
                MaterialButton bOpenBiz = ShabramantModelsAndUtils.createActionButton(activity, "افتح بروفايل المحل", "#0F6E56", "#FFFFFF");
                bOpenBiz.setOnClickListener(v -> {
                    parentSheet.dismiss();
                    callbacks.onOpenBusinessProfile(matchedBiz);
                });
                pActs.addView(bOpenBiz);
            }
            if (!sharedPhone.isEmpty()) {
                MaterialButton bWa = ShabramantModelsAndUtils.createActionButton(activity, "اطلب واتساب", "#166534", "#FFFFFF");
                bWa.setOnClickListener(v -> ShabramantModelsAndUtils.openWhatsApp(activity, sharedPhone,
                        sharedBizName + (sharedProdName.isEmpty() ? "" : " (" + sharedProdName + ")"), callbacks.getAppName()));
                pActs.addView(bWa);
            }
            if (!ownerUid.isEmpty() && !ownerUid.equals(myUid)) {
                MaterialButton bCh = ShabramantModelsAndUtils.createActionButton(activity, "شات البائع", "#1E40AF", "#FFFFFF");
                bCh.setOnClickListener(v -> callbacks.onOpenPrivateChat("grp_prod_" + id, ownerUid,
                        sharedBizName.isEmpty() ? sharedProdName : sharedBizName));
                pActs.addView(bCh);
            }
            if (isAdmin && !sharedProdImg.isEmpty()) {
                MaterialButton bDelPImg = ShabramantModelsAndUtils.createActionButton(activity, "حذف الصورة 🗑️", "#FEE2E2", "#991B1B");
                bDelPImg.setOnClickListener(v -> new AlertDialog.Builder(activity)
                        .setTitle("حذف صورة المنتج")
                        .setMessage("هل تريد حذف صورة المنتج من هذا المنشور؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف الصورة", (d, w) -> deleteSharedImg.run())
                        .show());
                pActs.addView(bDelPImg);
            }
            pIn.addView(pActScroll);
            root.addView(prodBox);
        }

        // ملخص التفاعلات (إن وُجدت)
        View summaryStrip = buildReactionSummaryRow(p, night);
        if (summaryStrip != null) {
            summaryStrip.setOnClickListener(v -> openReactionPickerGuarded(COL_PUBLIC_GROUP, id, p, onChanged));
            root.addView(summaryStrip);
        }

        // شريط التفاعل (5 تفاعلات بنقرة واحدة / تعليقات / تثبيت / حذف)
        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(4), 0, 0);
        actScroll.addView(actions);

        MaterialButton bLike = ShabramantModelsAndUtils.createActionButton(activity, "👍 تفاعل",
                night ? "#1E293B" : "#F1F5F9", night ? "#E2E8F0" : "#334155");
        applyReactionButtonStyle(bLike, p, myUid, night);
        bLike.setOnClickListener(v -> openReactionPickerGuarded(COL_PUBLIC_GROUP, id, p, onChanged));
        actions.addView(bLike);

        MaterialButton bCmt = ShabramantModelsAndUtils.createActionButton(activity, "💬 تعليقات (" + commentCount + ")",
                night ? "#1E293B" : "#EFF6FF", night ? "#93C5FD" : "#1D4ED8");
        bCmt.setOnClickListener(v -> showPostCommentsDialog(p, onChanged));
        actions.addView(bCmt);

        if (isAdmin) {
            MaterialButton bPin = ShabramantModelsAndUtils.createActionButton(
                    activity, pinned ? "إلغاء التثبيت" : "تثبيت 📌", "#FEF3C7", "#92400E");
            bPin.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.putSafe(p, "pinned", !pinned);
                ShabramantCommunityCoreHelper.upsertDocInCloud(COL_PUBLIC_GROUP, id, p);
                toast(!pinned ? "تم تثبيت المنشور في أعلى الجروب ✓" : "تم إلغاء التثبيت");
                onChanged.run();
            });
            actions.addView(bPin);
        }
        if (isMine || isAdmin) {
            MaterialButton bDel = ShabramantModelsAndUtils.createActionButton(activity, "حذف", "#FEE2E2", "#991B1B");
            bDel.setOnClickListener(v -> {
                ShabramantCommunityCoreHelper.deleteDocFromCloud(COL_PUBLIC_GROUP, id);
                toast("تم حذف المنشور");
                onRemoved.run();
            });
            actions.addView(bDel);
        }

        root.addView(actScroll);
        return card;
    }

    private String[] findReactionDef(String key) {
        if (key == null) return null;
        for (String[] def : REACTION_DEFS) {
            if (def[0].equals(key)) return def;
        }
        return null;
    }

    private int resolveTotalReactionsCount(@NonNull JSONObject doc) {
        JSONObject rMap = doc.optJSONObject("reactions");
        if (rMap != null && rMap.length() > 0) return rMap.length();
        return Math.max(0, doc.optInt("likesCount", 0));
    }

    private String resolveMyReactionKey(@NonNull JSONObject doc, String myUid) {
        if (TextUtils.isEmpty(myUid)) return "";
        JSONObject rMap = doc.optJSONObject("reactions");
        return rMap == null ? "" : rMap.optString(myUid, "");
    }

    private void applyReactionButtonStyle(@NonNull MaterialButton btn, @NonNull JSONObject doc,
                                          String myUid, boolean night) {
        int total = resolveTotalReactionsCount(doc);
        String myKey = resolveMyReactionKey(doc, myUid);
        String[] def = findReactionDef(myKey);
        if (def != null) {
            btn.setText(def[1] + " " + def[2] + (total > 0 ? " (" + total + ")" : ""));
            btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(night ? def[5] : def[3])));
            btn.setTextColor(Color.parseColor(night ? def[6] : def[4]));
        } else {
            btn.setText("👍 تفاعل" + (total > 0 ? " (" + total + ")" : ""));
            btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(night ? "#1E293B" : "#F1F5F9")));
            btn.setTextColor(Color.parseColor(night ? "#E2E8F0" : "#334155"));
        }
    }

    private View buildReactionSummaryRow(@NonNull JSONObject doc, boolean night) {
        int total = resolveTotalReactionsCount(doc);
        if (total <= 0) return null;

        int[] counts = new int[REACTION_DEFS.length];
        JSONObject rMap = doc.optJSONObject("reactions");
        boolean hasBreakdown = false;
        if (rMap != null && rMap.length() > 0) {
            JSONArray names = rMap.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String val = rMap.optString(names.optString(i), "");
                    for (int j = 0; j < REACTION_DEFS.length; j++) {
                        if (REACTION_DEFS[j][0].equals(val)) {
                            counts[j]++;
                            hasBreakdown = true;
                            break;
                        }
                    }
                }
            }
        }

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(2), dp(2), dp(6));

        if (hasBreakdown) {
            for (int j = 0; j < REACTION_DEFS.length; j++) {
                if (counts[j] <= 0) continue;
                TextView pill = new TextView(activity);
                pill.setText(REACTION_DEFS[j][1] + " " + counts[j]);
                pill.setTextSize(11.5f);
                pill.setTypeface(null, Typeface.BOLD);
                pill.setTextColor(Color.parseColor(night ? REACTION_DEFS[j][6] : REACTION_DEFS[j][4]));
                pill.setPadding(dp(8), dp(2), dp(8), dp(2));
                pill.setBackground(ShabramantModelsAndUtils.createPillBackground(
                        activity, night ? REACTION_DEFS[j][5] : REACTION_DEFS[j][3]));
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                pLp.setMarginEnd(dp(5));
                pill.setLayoutParams(pLp);
                row.addView(pill);
            }
        } else {
            TextView tvLegacy = new TextView(activity);
            tvLegacy.setText("❤️ " + total + " تفاعل");
            tvLegacy.setTextSize(11.5f);
            tvLegacy.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
            row.addView(tvLegacy);
        }
        return row;
    }

    private void openReactionPickerGuarded(@NonNull String collection, @NonNull String docId,
                                           @NonNull JSONObject doc, @NonNull Runnable onUpdated) {
        if (!callbacks.isSignedInWithGoogle() || TextUtils.isEmpty(ShabramantCommunityCoreHelper.currentUid())) {
            callbacks.onRequireGoogleSignIn(() -> showReactionPickerDialog(collection, docId, doc, onUpdated));
            return;
        }
        showReactionPickerDialog(collection, docId, doc, onUpdated);
    }

    private void showReactionPickerDialog(@NonNull String collection, @NonNull String docId,
                                          @NonNull JSONObject doc, @NonNull Runnable onUpdated) {
        if (!isAlive()) return;
        String uid = ShabramantCommunityCoreHelper.currentUid();
        if (TextUtils.isEmpty(uid)) return;

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        String currentKey = resolveMyReactionKey(doc, uid);

        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(14), dp(12), dp(14));
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView tvHdr = new TextView(activity);
        tvHdr.setText(currentKey.isEmpty()
                ? "اختر تفاعلك (نقرة واحدة لكل شخص)"
                : "تفاعلك الحالي محدد — اضغط لتغييره أو إلغائه");
        tvHdr.setTextSize(12.5f);
        tvHdr.setTypeface(null, Typeface.BOLD);
        tvHdr.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvHdr.setPadding(0, 0, 0, dp(10));
        wrap.addView(tvHdr);

        LinearLayout emojiRow = new LinearLayout(activity);
        emojiRow.setOrientation(LinearLayout.HORIZONTAL);
        emojiRow.setGravity(Gravity.CENTER);
        emojiRow.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        wrap.addView(emojiRow);

        MaterialCardView pillCard = new MaterialCardView(activity);
        pillCard.setRadius(dp(24));
        pillCard.setCardElevation(dp(8));
        pillCard.setCardBackgroundColor(Color.parseColor(night ? "#1C2430" : "#FFFFFF"));
        pillCard.setStrokeWidth(dp(1));
        pillCard.setStrokeColor(Color.parseColor(night ? "#334155" : "#E2E8F0"));
        pillCard.addView(wrap);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setView(pillCard)
                .create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }

        for (String[] def : REACTION_DEFS) {
            final String rKey = def[0];
            final String rEmoji = def[1];
            final String rLabel = def[2];
            boolean selected = rKey.equals(currentKey);

            LinearLayout itemCol = new LinearLayout(activity);
            itemCol.setOrientation(LinearLayout.VERTICAL);
            itemCol.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            iLp.setMargins(dp(3), dp(2), dp(3), dp(2));
            itemCol.setLayoutParams(iLp);
            itemCol.setPadding(dp(4), dp(8), dp(4), dp(8));

            GradientDrawable itemBg = new GradientDrawable();
            itemBg.setCornerRadius(dp(16));
            if (selected) {
                itemBg.setColor(Color.parseColor(night ? def[5] : def[3]));
                itemBg.setStroke(dp(2), Color.parseColor(night ? def[6] : def[4]));
            } else {
                itemBg.setColor(Color.TRANSPARENT);
            }
            itemCol.setBackground(itemBg);

            TextView tvEmoji = new TextView(activity);
            tvEmoji.setText(rEmoji);
            tvEmoji.setTextSize(26f);
            tvEmoji.setGravity(Gravity.CENTER);
            itemCol.addView(tvEmoji);

            TextView tvLbl = new TextView(activity);
            tvLbl.setText(rLabel);
            tvLbl.setTextSize(10.5f);
            tvLbl.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            tvLbl.setTextColor(selected
                    ? Color.parseColor(night ? def[6] : def[4])
                    : ShabramantModelsAndUtils.secondaryTextColor(activity));
            tvLbl.setGravity(Gravity.CENTER);
            tvLbl.setPadding(0, dp(3), 0, 0);
            itemCol.addView(tvLbl);

            itemCol.setOnClickListener(v -> {
                JSONObject rMap = doc.optJSONObject("reactions");
                if (rMap == null) rMap = new JSONObject();
                boolean removed = rKey.equals(rMap.optString(uid, ""));
                if (removed) {
                    rMap.remove(uid);
                } else {
                    ShabramantCommunityCoreHelper.putSafe(rMap, uid, rKey);
                }
                ShabramantCommunityCoreHelper.putSafe(doc, "reactions", rMap);
                ShabramantCommunityCoreHelper.putSafe(doc, "likesCount", rMap.length());
                ShabramantCommunityCoreHelper.upsertDocInCloud(collection, docId, doc);
                dlg.dismiss();
                toast(removed ? "تم إلغاء تفاعلك" : ("تم تسجيل تفاعلك: " + rEmoji + " " + rLabel));
                onUpdated.run();
            });
            emojiRow.addView(itemCol);
        }

        dlg.show();
    }

    private void showPostCommentsDialog(JSONObject p, Runnable onUpdated) {
        if (!isAlive()) return;
        final boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        final int sheetBg = night ? Color.parseColor("#141922") : Color.parseColor("#FFFFFF");
        final int dividerColor = night ? Color.parseColor("#232B3A") : Color.parseColor("#E2E8F0");
        final int bubbleBg = night ? Color.parseColor("#1C2330") : Color.parseColor("#F4F6FA");
        final int bubbleStroke = night ? Color.parseColor("#2A3548") : Color.parseColor("#E2E8F0");
        final int composerBarBg = night ? Color.parseColor("#10151E") : Color.parseColor("#F8FAFC");
        final int inputBg = night ? Color.parseColor("#1C2330") : Color.parseColor("#FFFFFF");
        final int inputStroke = night ? Color.parseColor("#2D3A4F") : Color.parseColor("#CBD5E1");
        final int avatarCircleBg = night ? Color.parseColor("#134E4A") : Color.parseColor("#CCFBF1");
        final int avatarLetterColor = night ? Color.parseColor("#5EEAD4") : Color.parseColor("#0F766E");
        final int delBgColor = night ? Color.parseColor("#3F1D24") : Color.parseColor("#FEE2E2");
        final int delTextColor = night ? Color.parseColor("#FCA5A5") : Color.parseColor("#B91C1C");

        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        if (sheet.getWindow() != null) {
            sheet.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        final int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        final boolean[] imeOpen = {false};
        final int[] currentExtraBot = {0};

        LinearLayout outer = new LinearLayout(activity) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int parentMax = MeasureSpec.getSize(heightMeasureSpec);
                int mode = MeasureSpec.getMode(heightMeasureSpec);
                int defaultSheetH = (int) (screenH * 0.72f);
                int targetH;
                if (imeOpen[0]) {
                    targetH = (mode != MeasureSpec.UNSPECIFIED && parentMax > 0) ? parentMax : defaultSheetH;
                } else {
                    int desired = defaultSheetH + currentExtraBot[0];
                    targetH = (mode != MeasureSpec.UNSPECIFIED && parentMax > 0)
                            ? Math.min(desired, parentMax)
                            : desired;
                }
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(Math.max(dp(260), targetH), MeasureSpec.EXACTLY));
            }
        };
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.setFocusable(true);
        outer.setFocusableInTouchMode(true);
        GradientDrawable topBg = new GradientDrawable();
        topBg.setColor(sheetBg);
        float radius = dp(22);
        topBg.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        outer.setBackground(topBg);

        // مقبض السحب العلوي
        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.topMargin = dp(10);
        hLp.bottomMargin = dp(8);
        handle.setLayoutParams(hLp);
        GradientDrawable hBg = new GradientDrawable();
        hBg.setColor(night ? Color.parseColor("#334155") : Color.parseColor("#CBD5E1"));
        hBg.setCornerRadius(dp(4));
        handle.setBackground(hBg);
        outer.addView(handle);

        // رأس القائمة المطابق لتصميم قوائم شبرامنت لايف
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(4), dp(16), dp(12));

        MaterialCardView iconBox = new MaterialCardView(activity);
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        ibLp.setMarginEnd(dp(12));
        iconBox.setLayoutParams(ibLp);
        iconBox.setRadius(dp(12));
        iconBox.setCardElevation(0f);
        iconBox.setCardBackgroundColor(Color.parseColor("#0D9488"));
        ImageView ivIcon = new ImageView(activity);
        ivIcon.setLayoutParams(new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        ivIcon.setImageResource(R.drawable.ic_public_group);
        ImageViewCompat.setImageTintList(ivIcon, ColorStateList.valueOf(Color.WHITE));
        iconBox.addView(ivIcon);
        header.addView(iconBox);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        String ownerName = p.optString("ownerName", "جار شبرامنت").trim();
        if (ownerName.isEmpty()) ownerName = "جار شبرامنت";
        TextView tvTitle = new TextView(activity);
        tvTitle.setText("التعليقات على منشور " + ownerName);
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        tvTitle.setMaxLines(1);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        tvTitle.setGravity(Gravity.START);
        tvTitle.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        titleCol.addView(tvTitle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tvSub = new TextView(activity);
        tvSub.setTextSize(12f);
        tvSub.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvSub.setGravity(Gravity.START);
        tvSub.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        titleCol.addView(tvSub, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        header.addView(titleCol);

        TextView tvClose = new TextView(activity);
        tvClose.setText("✕");
        tvClose.setTextSize(16f);
        tvClose.setTypeface(null, Typeface.BOLD);
        tvClose.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        tvClose.setPadding(dp(12), dp(6), dp(8), dp(6));
        tvClose.setOnClickListener(v -> sheet.dismiss());
        header.addView(tvClose);
        outer.addView(header);

        // خط فاصل أنيق تحت الهيدر
        View topDiv = new View(activity);
        topDiv.setBackgroundColor(dividerColor);
        outer.addView(topDiv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        // حاوية قائمة التعليقات تأخذ المساحة المتبقية بـ weight=1 لضمان بقاء شريط الكتابة ظاهراً دائماً
        NestedScrollView scroll = new NestedScrollView(activity);
        scroll.setFillViewport(true);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(14), dp(12), dp(14), dp(12));
        scroll.addView(listBox, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        final boolean isAdmin = callbacks.isAdmin();
        final String myUid = ShabramantCommunityCoreHelper.currentUid();

        final Runnable[] renderComments = new Runnable[1];
        renderComments[0] = () -> {
            listBox.removeAllViews();
            JSONArray arr = p.optJSONArray("comments");
            int cnt = arr == null ? 0 : arr.length();
            if (cnt == 0) {
                tvSub.setText("لا توجد تعليقات بعد • كن أول من يعلّق");
            } else if (cnt == 1) {
                tvSub.setText("تعليق واحد • الجروب العام لأهالي شبرامنت");
            } else if (cnt == 2) {
                tvSub.setText("تعليقان • الجروب العام لأهالي شبرامنت");
            } else {
                tvSub.setText(cnt + " تعليقات • الجروب العام لأهالي شبرامنت");
            }

            if (arr == null || arr.length() == 0) {
                LinearLayout emptyBox = new LinearLayout(activity);
                emptyBox.setOrientation(LinearLayout.VERTICAL);
                emptyBox.setGravity(Gravity.CENTER);
                emptyBox.setPadding(dp(16), dp(30), dp(16), dp(30));

                TextView tvEmoji = new TextView(activity);
                tvEmoji.setText("💬");
                tvEmoji.setTextSize(24f);
                tvEmoji.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams emLp = new LinearLayout.LayoutParams(dp(56), dp(56));
                emLp.bottomMargin = dp(10);
                tvEmoji.setLayoutParams(emLp);
                GradientDrawable emBg = new GradientDrawable();
                emBg.setShape(GradientDrawable.OVAL);
                emBg.setColor(night ? Color.parseColor("#1E293B") : Color.parseColor("#F0FDFA"));
                tvEmoji.setBackground(emBg);
                emptyBox.addView(tvEmoji);

                TextView tvEmptyTitle = new TextView(activity);
                tvEmptyTitle.setText("لا توجد تعليقات بعد");
                tvEmptyTitle.setTextSize(15f);
                tvEmptyTitle.setTypeface(null, Typeface.BOLD);
                tvEmptyTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                tvEmptyTitle.setGravity(Gravity.CENTER);
                emptyBox.addView(tvEmptyTitle);

                TextView tvEmptySub = new TextView(activity);
                tvEmptySub.setText("شارك رأيك واكتب أول تعليق على هذا المنشور");
                tvEmptySub.setTextSize(12.5f);
                tvEmptySub.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                tvEmptySub.setGravity(Gravity.CENTER);
                tvEmptySub.setPadding(0, dp(4), 0, 0);
                emptyBox.addView(tvEmptySub);

                listBox.addView(emptyBox);
                return;
            }

            for (int i = 0; i < arr.length(); i++) {
                final int idx = i;
                JSONObject c = arr.optJSONObject(i);
                if (c == null) continue;
                String cUid = c.optString("uid");
                boolean canDelCmt = isAdmin || (!myUid.isEmpty() && myUid.equals(cUid));
                String cAuthor = c.optString("authorName", "جار شبرامنت").trim();
                if (cAuthor.isEmpty()) cAuthor = "جار شبرامنت";
                String initial = new String(Character.toChars(cAuthor.codePointAt(0)));

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.TOP);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(10);
                row.setLayoutParams(rLp);

                // صورة حرف دائرية لصاحب التعليق
                TextView tvAvatar = new TextView(activity);
                tvAvatar.setText(initial);
                tvAvatar.setTextSize(14f);
                tvAvatar.setTypeface(null, Typeface.BOLD);
                tvAvatar.setTextColor(avatarLetterColor);
                tvAvatar.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(34), dp(34));
                avLp.setMarginEnd(dp(10));
                avLp.topMargin = dp(2);
                tvAvatar.setLayoutParams(avLp);
                GradientDrawable avBg = new GradientDrawable();
                avBg.setShape(GradientDrawable.OVAL);
                avBg.setColor(avatarCircleBg);
                tvAvatar.setBackground(avBg);
                row.addView(tvAvatar);

                // فقاعة التعليق العصرية
                LinearLayout bubble = new LinearLayout(activity);
                bubble.setOrientation(LinearLayout.VERTICAL);
                bubble.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                bubble.setPadding(dp(12), dp(9), dp(12), dp(10));
                GradientDrawable bBg = new GradientDrawable();
                bBg.setColor(bubbleBg);
                bBg.setCornerRadius(dp(16));
                bBg.setStroke(Math.max(1, dp(1)), bubbleStroke);
                bubble.setBackground(bBg);

                LinearLayout topRow = new LinearLayout(activity);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);

                LinearLayout metaWrap = new LinearLayout(activity);
                metaWrap.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                mLp.setMarginEnd(dp(8));
                metaWrap.setLayoutParams(mLp);

                TextView tn = new TextView(activity);
                tn.setText(cAuthor);
                tn.setTextSize(13f);
                tn.setTypeface(null, Typeface.BOLD);
                tn.setMaxLines(1);
                tn.setEllipsize(TextUtils.TruncateAt.END);
                tn.setGravity(Gravity.START);
                tn.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                tn.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
                metaWrap.addView(tn, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

                TextView tTime = new TextView(activity);
                tTime.setText(ShabramantCommunityCoreHelper.formatRelativeTimeAr(c.optLong("atMs", System.currentTimeMillis())));
                tTime.setTextSize(10.5f);
                tTime.setGravity(Gravity.START);
                tTime.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                tTime.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                metaWrap.addView(tTime, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                topRow.addView(metaWrap);

                if (canDelCmt) {
                    TextView tvDel = new TextView(activity);
                    tvDel.setText("حذف 🗑️");
                    tvDel.setTextSize(11f);
                    tvDel.setTypeface(null, Typeface.BOLD);
                    tvDel.setTextColor(delTextColor);
                    tvDel.setPadding(dp(9), dp(3), dp(9), dp(3));
                    GradientDrawable delBg = new GradientDrawable();
                    delBg.setColor(delBgColor);
                    delBg.setCornerRadius(dp(12));
                    tvDel.setBackground(delBg);
                    tvDel.setOnClickListener(v -> new AlertDialog.Builder(activity)
                            .setTitle("حذف التعليق")
                            .setMessage("هل تريد حذف هذا التعليق نهائياً؟")
                            .setNegativeButton("إلغاء", null)
                            .setPositiveButton("حذف نهائي", (d2, w2) -> {
                                JSONArray curArr = p.optJSONArray("comments");
                                JSONArray rebuilt = new JSONArray();
                                if (curArr != null) {
                                    for (int k = 0; k < curArr.length(); k++) {
                                        if (k != idx) rebuilt.put(curArr.opt(k));
                                    }
                                }
                                ShabramantCommunityCoreHelper.putSafe(p, "comments", rebuilt);
                                ShabramantCommunityCoreHelper.upsertDocInCloud(COL_PUBLIC_GROUP, p.optString("id"), p);
                                toast("تم حذف التعليق بنجاح ✓");
                                renderComments[0].run();
                                onUpdated.run();
                            })
                            .show());
                    topRow.addView(tvDel);
                }
                bubble.addView(topRow);

                TextView tt = new TextView(activity);
                tt.setText(c.optString("text"));
                tt.setTextSize(14f);
                tt.setLineSpacing(0f, 1.2f);
                tt.setGravity(Gravity.START);
                tt.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                tt.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                tt.setPadding(0, dp(6), 0, 0);
                bubble.addView(tt, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

                row.addView(bubble);
                listBox.addView(row);
            }
        };
        renderComments[0].run();

        // خط فاصل فوق شريط كتابة التعليق السفلي
        View botDiv = new View(activity);
        botDiv.setBackgroundColor(dividerColor);
        outer.addView(botDiv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        // شريط كتابة وإرسال التعليق المثبت بالأسفل بحشو ثابت لا ينضغط أبداً مع لوحة المفاتيح
        LinearLayout composerWrap = new LinearLayout(activity);
        composerWrap.setOrientation(LinearLayout.HORIZONTAL);
        composerWrap.setGravity(Gravity.CENTER_VERTICAL);
        composerWrap.setBackgroundColor(composerBarBg);
        composerWrap.setPadding(dp(12), dp(10), dp(12), dp(10));

        EditText etCmt = new EditText(activity);
        etCmt.setHint("اكتب تعليقك هنا...");
        etCmt.setHintTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
        etCmt.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
        etCmt.setTextSize(14f);
        etCmt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etCmt.setMaxLines(4);
        etCmt.setMinHeight(dp(44));
        etCmt.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        etCmt.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        etCmt.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(inputBg);
        inBg.setCornerRadius(dp(22));
        inBg.setStroke(Math.max(1, dp(1)), inputStroke);
        etCmt.setBackground(inBg);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        etCmt.setLayoutParams(etLp);
        composerWrap.addView(etCmt);

        MaterialButton btnSend = ShabramantModelsAndUtils.createActionButton(activity, "إرسال", "#0D9488", "#FFFFFF");
        btnSend.setCornerRadius(dp(22));
        btnSend.setTextSize(13f);
        btnSend.setTypeface(null, Typeface.BOLD);
        btnSend.setPadding(dp(18), 0, dp(18), 0);
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44));
        sendLp.setMarginStart(dp(8));
        btnSend.setLayoutParams(sendLp);
        btnSend.setOnClickListener(v -> {
            String txt = etCmt.getText().toString().trim();
            if (txt.isEmpty()) {
                toast("اكتب تعليقاً أولاً");
                return;
            }
            ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                    activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                    callbacks::onRequireGoogleSignIn,
                    () -> {
                        JSONArray arr = p.optJSONArray("comments");
                        if (arr == null) arr = new JSONArray();
                        JSONObject c = new JSONObject();
                        ShabramantCommunityCoreHelper.putSafe(c, "uid", ShabramantCommunityCoreHelper.currentUid());
                        ShabramantCommunityCoreHelper.putSafe(c, "authorName", resolveDisplayNameForSelf());
                        ShabramantCommunityCoreHelper.putSafe(c, "text", txt);
                        ShabramantCommunityCoreHelper.putSafe(c, "atMs", System.currentTimeMillis());
                        arr.put(c);
                        ShabramantCommunityCoreHelper.putSafe(p, "comments", arr);
                        ShabramantCommunityCoreHelper.upsertDocInCloud(COL_PUBLIC_GROUP, p.optString("id"), p);
                        etCmt.setText("");
                        renderComments[0].run();
                        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
                        onUpdated.run();
                    });
        });
        composerWrap.addView(btnSend);
        outer.addView(composerWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // فاصل سفلي منفصل يعوّض فقط الجزء غير المحسوب من شريط التنقل أو الكيبورد (بدون تكرار إزاحة)
        View bottomSpacer = new View(activity);
        bottomSpacer.setBackgroundColor(composerBarBg);
        outer.addView(bottomSpacer, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0));

        final WindowInsetsCompat[] lastInsets = {null};
        final Runnable syncBottomSpacer = () -> {
            WindowInsetsCompat ins = lastInsets[0];
            int navBot = ins != null ? ins.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom : 0;
            int imeBot = ins != null ? ins.getInsets(WindowInsetsCompat.Type.ime()).bottom : 0;
            boolean isIme = imeBot > 0;
            int targetInset = Math.max(navBot, imeBot);

            int alreadyAccounted = 0;
            View actDecor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
            View coordV = sheet.findViewById(com.google.android.material.R.id.coordinator);
            if (actDecor != null && coordV != null && actDecor.getHeight() > 0 && coordV.getHeight() > 0) {
                int[] actLoc = new int[2];
                int[] coordLoc = new int[2];
                actDecor.getLocationOnScreen(actLoc);
                coordV.getLocationOnScreen(coordLoc);
                int screenBottom = actLoc[1] + actDecor.getHeight();
                int coordContentBottom = coordLoc[1] + coordV.getHeight() - coordV.getPaddingBottom();
                View bsV = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                if (bsV != null) coordContentBottom -= bsV.getPaddingBottom();
                alreadyAccounted = Math.max(0, screenBottom - coordContentBottom);
            } else {
                // قبل اكتمال القياس الأول، نتركه صفراً حتى لا نضغط الشريط
                alreadyAccounted = targetInset;
            }

            int extraBot = Math.max(0, targetInset - alreadyAccounted);
            boolean changed = (imeOpen[0] != isIme) || (currentExtraBot[0] != extraBot);
            imeOpen[0] = isIme;
            currentExtraBot[0] = extraBot;
            LinearLayout.LayoutParams spLp = (LinearLayout.LayoutParams) bottomSpacer.getLayoutParams();
            if (spLp.height != extraBot) {
                spLp.height = extraBot;
                bottomSpacer.setLayoutParams(spLp);
            }
            if (changed) {
                outer.requestLayout();
            }
        };

        ViewCompat.setOnApplyWindowInsetsListener(outer, (v, insets) -> {
            lastInsets[0] = insets;
            syncBottomSpacer.run();
            outer.post(syncBottomSpacer);
            return insets;
        });

        final View.OnLayoutChangeListener coordLayoutListener =
                (v, l, t, r, b, ol, ot, or2, ob) -> {
                    if ((b - t) != (ob - ot) || b != ob) {
                        outer.post(syncBottomSpacer);
                    }
                };

        sheet.setContentView(outer);
        sheet.setOnShowListener(d -> {
            View coordV = sheet.findViewById(com.google.android.material.R.id.coordinator);
            if (coordV != null) {
                coordV.addOnLayoutChangeListener(coordLayoutListener);
            }
            View bottom = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottom != null) {
                bottom.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> beh = BottomSheetBehavior.from(bottom);
                beh.setState(BottomSheetBehavior.STATE_EXPANDED);
                beh.setSkipCollapsed(true);
                beh.setDraggable(false);
            }
            outer.requestFocus();
            outer.post(syncBottomSpacer);
        });
        sheet.setOnDismissListener(d -> {
            View coordV = sheet.findViewById(com.google.android.material.R.id.coordinator);
            if (coordV != null) {
                coordV.removeOnLayoutChangeListener(coordLayoutListener);
            }
        });
        sheet.show();
    }

    private void showCreateGroupPostDialog(List<JSONObject> posts, Runnable onAdded) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        PhotoPickerBlock pb = ShabramantCommunityCoreHelper.createPhotoPickerBlock(activity, () -> {
            waitingForSocialPhoto = true;
            callbacks.onRequestPhotoPick();
        });
        pendingPhotoUrlInput = pb.etUrl;
        pendingPhotoPreview = pb.ivPreview;
        pendingPhotoStatus = pb.tvStatus;
        pendingPhotoPickBtn = pb.btnPick;
        f.addView(pb.card);

        String[] topics = {"منشورات عامة", "منتجات وعروض المحلات", "أسئلة الجيران", "صور شبرامنت"};
        Spinner spTopic = ShabramantCommunityCoreHelper.createSpinner(activity, topics);
        EditText etText = ShabramantModelsAndUtils.createInput(activity, "بم تفكر؟ شارك سؤالك أو عرضك مع أهالي شبرامنت *");
        etText.setMinLines(3);

        // إرفاق اختياري لمنتج من أنشطة المستخدم التجارية
        List<ServiceItem> myBiz = callbacks.getMyBusinesses();
        final List<String> prodLabels = new ArrayList<>();
        final List<ServiceItem> prodBizRefs = new ArrayList<>();
        final List<ProductEntry> prodEntryRefs = new ArrayList<>();
        prodLabels.add("بدون إرفاق منتج تجاري");
        prodBizRefs.add(null);
        prodEntryRefs.add(null);
        if (myBiz != null) {
            for (ServiceItem b : myBiz) {
                Map<String, String> imgMap = ShabramantModelsAndUtils.readLocalProductImages(activity, b.id);
                if (b.products.isEmpty()) {
                    prodLabels.add("نشاطي: " + b.name);
                    prodBizRefs.add(b);
                    prodEntryRefs.add(null);
                } else {
                    for (ProductEntry pe : b.products) {
                        String rImg = ShabramantModelsAndUtils.resolveProductImageUrl(pe, imgMap);
                        prodLabels.add(b.name + " — " + pe.toDisplayLine());
                        prodBizRefs.add(b);
                        prodEntryRefs.add(new ProductEntry(pe.name, pe.price, pe.unit, rImg));
                    }
                }
            }
        }
        Spinner spProd = ShabramantCommunityCoreHelper.createSpinner(activity, prodLabels.toArray(new String[0]));

        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "التصنيف:"));
        f.addView(spTopic);
        f.addView(etText);
        if (prodLabels.size() > 1) {
            f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "إرفاق منتج من نشاطك التجاري (اختياري):"));
            f.addView(spProd);
        }

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("منشور جديد في الجروب العام")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نشر الآن ✓", null)
                .create();
        activeUploadDialog = dlg;
        dlg.setOnDismissListener(di -> {
            if (activeUploadDialog == dlg) {
                activeUploadDialog = null;
                waitingForSocialPhoto = false;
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
            String txt = etText.getText().toString().trim();
            String photo = pb.etUrl.getText().toString().trim();
            int pIdx = prodLabels.size() > 1 ? spProd.getSelectedItemPosition() : 0;
            ServiceItem chosenBiz = (pIdx > 0 && pIdx < prodBizRefs.size()) ? prodBizRefs.get(pIdx) : null;
            ProductEntry chosenProd = (pIdx > 0 && pIdx < prodEntryRefs.size()) ? prodEntryRefs.get(pIdx) : null;
            if (txt.isEmpty() && photo.isEmpty() && chosenBiz == null) {
                etText.setError("اكتب منشوراً أو أضف صورة أو اختر منتجاً");
                return;
            }

            JSONObject obj = buildGroupPostObject(
                    chosenBiz != null ? "منتجات وعروض المحلات" : String.valueOf(spTopic.getSelectedItem()),
                    txt, photo, chosenBiz, chosenProd,
                    chosenProd != null ? chosenProd.imageUrl : "");
            posts.add(0, obj);
            ShabramantCommunityCoreHelper.saveCachedCollection(prefs, COL_PUBLIC_GROUP, posts);
            ShabramantCommunityCoreHelper.upsertDocInCloud(COL_PUBLIC_GROUP, obj.optString("id"), obj);
            dlg.dismiss();
            toast("تم نشر منشورك في الجروب العام بنجاح ✓");
            onAdded.run();
        });
    }

    /** مشاركة منتج أو نشاط تجاري بنقرة واحدة مباشرة من بروفايل النشاط إلى الجروب العام */
    public void showShareBusinessOrProductToGroup(@NonNull ServiceItem biz, ProductEntry product, String resolvedImgUrl) {
        if (!isAlive()) return;
        ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                activity, callbacks.isSignedInWithGoogle(), callbacks.isAdmin(),
                callbacks::onRequireGoogleSignIn,
                () -> openShareBusinessOrProductDialog(biz, product, resolvedImgUrl));
    }

    private void openShareBusinessOrProductDialog(@NonNull ServiceItem biz, ProductEntry product, String resolvedImgUrl) {
        if (!isAlive()) return;
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(6));

        String previewTitle = product != null
                ? ("مشاركة المنتج: " + product.name + " (" + product.formattedPriceTag() + ")\nمن نشاط: " + biz.name)
                : ("مشاركة النشاط التجاري: " + biz.name);
        TextView tvInfo = new TextView(activity);
        tvInfo.setText(previewTitle);
        tvInfo.setTextSize(13f);
        tvInfo.setTypeface(null, Typeface.BOLD);
        tvInfo.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
        tvInfo.setPadding(0, 0, 0, dp(8));
        f.addView(tvInfo);

        EditText etComment = ShabramantModelsAndUtils.createInput(activity, "أضف تعليقاً أو عرضاً لأهالي شبرامنت (اختياري)");
        etComment.setText(product != null
                ? ("متوفر الآن لدى " + biz.name + ": " + product.toDisplayLine() + " — اطلب مباشرة من التطبيق!")
                : ("أنصحكم بزيارة " + biz.name + (biz.address.isEmpty() ? "" : " في " + biz.address)));
        f.addView(etComment);

        new AlertDialog.Builder(activity)
                .setTitle("مشاركة في الجروب العام 📢")
                .setView(f)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("انشر في الجروب العام ✓", (d, w) -> {
                    String img = !TextUtils.isEmpty(resolvedImgUrl) ? resolvedImgUrl
                            : (product != null && !product.imageUrl.isEmpty() ? product.imageUrl : biz.logoUrl);
                    JSONObject post = buildGroupPostObject(
                            "منتجات وعروض المحلات",
                            etComment.getText().toString().trim(),
                            "",
                            biz,
                            product,
                            img == null ? "" : img);
                    List<JSONObject> posts = new ArrayList<>(
                            ShabramantCommunityCoreHelper.loadCachedCollection(prefs, COL_PUBLIC_GROUP));
                    posts.add(0, post);
                    ShabramantCommunityCoreHelper.saveCachedCollection(prefs, COL_PUBLIC_GROUP, posts);
                    ShabramantCommunityCoreHelper.upsertDocInCloud(COL_PUBLIC_GROUP, post.optString("id"), post);
                    toast("تمت المشاركة بنجاح في الجروب العام لأهالي شبرامنت ✓");
                    showPublicGroupSheet();
                })
                .show();
    }

    private JSONObject buildGroupPostObject(String topic, String text, String photoUrl,
                                            ServiceItem biz, ProductEntry product, String prodImgUrl) {
        String id = "grp_" + UUID.randomUUID().toString().substring(0, 10);
        JSONObject obj = new JSONObject();
        ShabramantCommunityCoreHelper.putSafe(obj, "id", id);
        ShabramantCommunityCoreHelper.putSafe(obj, "topic", topic);
        ShabramantCommunityCoreHelper.putSafe(obj, "title", text.isEmpty()
                ? (product != null ? product.name : (biz != null ? biz.name : "منشور جديد")) : text);
        ShabramantCommunityCoreHelper.putSafe(obj, "text", text);
        ShabramantCommunityCoreHelper.putSafe(obj, "photoUrl", photoUrl == null ? "" : photoUrl);
        if (biz != null) {
            ShabramantCommunityCoreHelper.putSafe(obj, "sharedBizId", biz.id);
            ShabramantCommunityCoreHelper.putSafe(obj, "sharedBizName", biz.name);
            ShabramantCommunityCoreHelper.putSafe(obj, "sharedBizPhone", !biz.whatsapp.isEmpty() ? biz.whatsapp : biz.phone);
        }
        if (product != null) {
            ShabramantCommunityCoreHelper.putSafe(obj, "sharedProductName", product.name);
            ShabramantCommunityCoreHelper.putSafe(obj, "sharedProductPrice", product.formattedPriceTag());
            ShabramantCommunityCoreHelper.putSafe(obj, "sharedProductImage", prodImgUrl == null ? "" : prodImgUrl);
        }
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        String uPhoto = (u != null && u.getPhotoUrl() != null) ? u.getPhotoUrl().toString() : "";
        String role = callbacks.isAdmin() ? "الإدارة ★" : (callbacks.getMyBusinesses() != null && !callbacks.getMyBusinesses().isEmpty() ? "صاحب نشاط ✓" : "");
        ShabramantCommunityCoreHelper.putSafe(obj, "ownerUid", ShabramantCommunityCoreHelper.currentUid());
        ShabramantCommunityCoreHelper.putSafe(obj, "ownerName", resolveDisplayNameForSelf());
        ShabramantCommunityCoreHelper.putSafe(obj, "ownerPhoto", uPhoto);
        ShabramantCommunityCoreHelper.putSafe(obj, "ownerRole", role);
        ShabramantCommunityCoreHelper.putSafe(obj, "likesCount", 0);
        ShabramantCommunityCoreHelper.putSafe(obj, "comments", new JSONArray());
        ShabramantCommunityCoreHelper.putSafe(obj, "pinned", false);
        ShabramantCommunityCoreHelper.putSafe(obj, "status", "approved");
        ShabramantCommunityCoreHelper.putSafe(obj, "createdAtMs", System.currentTimeMillis());
        return obj;
    }

    // ==================== 2) البروفايل الشخصي المتكامل (الهوية + الأنشطة + المنشورات + الـ 8 أقسام) ====================

    public void showRichUserProfileSheet(String targetUid, String fallbackName, String fallbackPhoto) {
        if (!isAlive()) return;
        String myUid = ShabramantCommunityCoreHelper.currentUid();
        boolean isSelf = TextUtils.isEmpty(targetUid) || (!myUid.isEmpty() && myUid.equals(targetUid));
        if (isSelf && !callbacks.isSignedInWithGoogle()) {
            callbacks.onRequireGoogleSignIn(() -> showRichUserProfileSheet("", "", ""));
            return;
        }
        final String resolvedUid = isSelf ? myUid : targetUid;
        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        String defaultName = isSelf
                ? ((me != null && !TextUtils.isEmpty(me.getDisplayName())) ? me.getDisplayName().trim() : "عضو شبرامنت")
                : (TextUtils.isEmpty(fallbackName) ? "عضو شبرامنت" : fallbackName);
        String defaultPhoto = isSelf
                ? ((me != null && me.getPhotoUrl() != null) ? me.getPhotoUrl().toString() : "")
                : (fallbackPhoto == null ? "" : fallbackPhoto);

        SheetHolder h = ShabramantCommunityCoreHelper.createCommunitySheet(activity,
                isSelf ? "بروفايلي الشخصي المتكامل" : ("بروفايل: " + defaultName),
                isSelf ? "هويتك الرقمية، أنشطتك التجارية، منشوراتك، ومشاركاتك في شبرامنت" : "الملف المجتمعي الموثّق داخل شبرامنت لايف",
                R.drawable.ic_profile_identity, "#0F6E56");

        final JSONObject[] profileDoc = {loadLocalProfile(resolvedUid, defaultName, defaultPhoto)};
        final String[] activeTab = {"identity"}; // identity | posts | activities

        LinearLayout profileRoot = new LinearLayout(activity);
        profileRoot.setOrientation(LinearLayout.VERTICAL);
        h.body.addView(profileRoot);

        final Runnable[] renderProfile = new Runnable[1];
        renderProfile[0] = () -> {
            profileRoot.removeAllViews();
            JSONObject prof = profileDoc[0];
            String rawDisplayName = prof.optString("displayName", defaultName);
            final String displayName = rawDisplayName.isEmpty() ? defaultName : rawDisplayName;
            String bio = prof.optString("bio");
            String profession = prof.optString("profession");
            String neighborhood = prof.optString("neighborhood");
            String bloodType = prof.optString("bloodType");
            String phone = prof.optString("phone");
            int coverIdx = Math.max(0, Math.min(prof.optInt("coverIdx", 0), STORY_THEMES.length - 1));
            final String coverPhotoUrl = prof.optString("coverPhotoUrl");
            String avatar = prof.optString("photoUrl", defaultPhoto);

            List<ServiceItem> myBiz = isSelf && callbacks.getMyBusinesses() != null
                    ? callbacks.getMyBusinesses() : Collections.emptyList();
            int totalProds = 0;
            for (ServiceItem b : myBiz) totalProds += b.products.size();
            List<JSONObject> userGroupPosts = collectUserPosts(COL_PUBLIC_GROUP, resolvedUid);
            List<JSONObject> userStories = collectUserPosts(COL_GROUP_STORIES, resolvedUid);
            List<ActivityItem> userActivities = collectUserEightModulesActivities(resolvedUid);

            // 1) بطاقة الهوية والغلاف
            MaterialCardView hero = new MaterialCardView(activity);
            LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hLp.bottomMargin = dp(12);
            hero.setLayoutParams(hLp);
            hero.setRadius(dp(20));
            hero.setCardElevation(dp(2));
            ShabramantModelsAndUtils.applyCardTheme(activity, hero);

            LinearLayout heroCol = new LinearLayout(activity);
            heroCol.setOrientation(LinearLayout.VERTICAL);
            hero.addView(heroCol);

            // غلاف علوي (صورة مرفوعة أو تدرّج لوني)
            FrameLayout coverBox = new FrameLayout(activity);
            coverBox.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(coverPhotoUrl.isEmpty() ? 92 : 134)));
            GradientDrawable coverGd = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Color.parseColor(STORY_THEMES[coverIdx][0]), Color.parseColor(STORY_THEMES[coverIdx][1])});
            coverBox.setBackground(coverGd);

            if (!coverPhotoUrl.isEmpty()) {
                Runnable deleteCoverAction = () -> {
                    ShabramantCommunityCoreHelper.putSafe(prof, "coverPhotoUrl", "");
                    ShabramantCommunityCoreHelper.putSafe(prof, "updatedAtMs", System.currentTimeMillis());
                    saveLocalProfile(resolvedUid, prof);
                    if (!TextUtils.isEmpty(resolvedUid)) {
                        ShabramantCommunityCoreHelper.upsertDocInCloud(COL_USER_PROFILES, resolvedUid, prof);
                    }
                    toast("تم حذف صورة غلاف البروفايل ✓");
                    renderProfile[0].run();
                };
                ImageView ivCover = new ImageView(activity);
                ivCover.setLayoutParams(new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                ivCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Glide.with(activity).load(coverPhotoUrl).centerCrop().into(ivCover);
                ivCover.setOnClickListener(v -> ShabramantCommunityCoreHelper.showFullPhotoDialog(
                        activity, displayName, "صورة غلاف البروفايل", coverPhotoUrl,
                        callbacks.isAdmin() || isSelf, deleteCoverAction));
                coverBox.addView(ivCover);

                View scrim = new View(activity);
                scrim.setLayoutParams(new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                GradientDrawable scrimGd = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Color.parseColor("#24000000"), Color.parseColor("#55000000")});
                scrim.setBackground(scrimGd);
                scrim.setClickable(false);
                coverBox.addView(scrim);

                if (callbacks.isAdmin() && !isSelf) {
                    TextView tvDelCover = new TextView(activity);
                    tvDelCover.setText("حذف الغلاف 🗑️");
                    tvDelCover.setTextSize(11f);
                    tvDelCover.setTypeface(null, Typeface.BOLD);
                    tvDelCover.setTextColor(Color.WHITE);
                    tvDelCover.setPadding(dp(10), dp(5), dp(10), dp(5));
                    tvDelCover.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#CC991B1B"));
                    FrameLayout.LayoutParams dLp = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
                    dLp.gravity = Gravity.TOP | Gravity.END;
                    dLp.setMargins(dp(10), dp(10), dp(10), dp(10));
                    tvDelCover.setLayoutParams(dLp);
                    tvDelCover.setOnClickListener(v -> new AlertDialog.Builder(activity)
                            .setTitle("حذف صورة الغلاف")
                            .setMessage("هل تريد حذف صورة غلاف هذا المستخدم نهائياً؟")
                            .setNegativeButton("إلغاء", null)
                            .setPositiveButton("حذف الغلاف", (d, w) -> deleteCoverAction.run())
                            .show());
                    coverBox.addView(tvDelCover);
                }
            }

            if (isSelf) {
                TextView tvEdit = new TextView(activity);
                tvEdit.setText("تعديل هويتي والغلاف ✏️");
                tvEdit.setTextSize(11.5f);
                tvEdit.setTypeface(null, Typeface.BOLD);
                tvEdit.setTextColor(Color.WHITE);
                tvEdit.setPadding(dp(12), dp(5), dp(12), dp(5));
                tvEdit.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, "#55000000"));
                FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
                eLp.gravity = Gravity.TOP | Gravity.END;
                eLp.setMargins(dp(10), dp(10), dp(10), dp(10));
                tvEdit.setLayoutParams(eLp);
                tvEdit.setOnClickListener(v -> showEditIdentityDialog(resolvedUid, prof, updated -> {
                    profileDoc[0] = updated;
                    renderProfile[0].run();
                }));
                coverBox.addView(tvEdit);
            }
            heroCol.addView(coverBox);

            LinearLayout idBody = new LinearLayout(activity);
            idBody.setOrientation(LinearLayout.VERTICAL);
            idBody.setPadding(dp(14), dp(10), dp(14), dp(14));
            heroCol.addView(idBody);

            LinearLayout avRow = new LinearLayout(activity);
            avRow.setOrientation(LinearLayout.HORIZONTAL);
            avRow.setGravity(Gravity.CENTER_VERTICAL);

            MaterialCardView avCard = new MaterialCardView(activity);
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(64), dp(64));
            avLp.setMarginEnd(dp(12));
            avCard.setLayoutParams(avLp);
            avCard.setRadius(dp(32));
            avCard.setCardElevation(dp(2));
            avCard.setStrokeWidth(dp(2));
            avCard.setStrokeColor(Color.parseColor("#10B981"));
            avCard.setCardBackgroundColor(Color.parseColor("#0F6E56"));
            if (!avatar.isEmpty()) {
                ImageView iv = new ImageView(activity);
                iv.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Glide.with(activity).load(avatar).circleCrop().into(iv);
                avCard.addView(iv);
            } else {
                TextView tvI = new TextView(activity);
                tvI.setText(displayName.substring(0, 1).toUpperCase(Locale.ROOT));
                tvI.setTextSize(22f);
                tvI.setTypeface(null, Typeface.BOLD);
                tvI.setTextColor(Color.WHITE);
                tvI.setGravity(Gravity.CENTER);
                avCard.addView(tvI);
            }
            avRow.addView(avCard);

            LinearLayout nameCol = new LinearLayout(activity);
            nameCol.setOrientation(LinearLayout.VERTICAL);
            nameCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView tvNm = new TextView(activity);
            tvNm.setText(displayName);
            tvNm.setTextSize(17.5f);
            tvNm.setTypeface(null, Typeface.BOLD);
            tvNm.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
            nameCol.addView(tvNm);

            if (!profession.isEmpty() || !neighborhood.isEmpty()) {
                TextView tvProf = new TextView(activity);
                tvProf.setText((profession.isEmpty() ? "" : profession)
                        + (!profession.isEmpty() && !neighborhood.isEmpty() ? " • " : "")
                        + (neighborhood.isEmpty() ? "" : neighborhood));
                tvProf.setTextSize(12.5f);
                tvProf.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(activity));
                nameCol.addView(tvProf);
            }

            boolean memberVerified = prof.optBoolean("verifiedMember", false)
                    || ShabramantCommunityCoreHelper.isVerifiedBusinessOwnerUid(resolvedUid);
            boolean verificationReq = prof.optBoolean("verificationRequested", false);

            LinearLayout badges = new LinearLayout(activity);
            badges.setOrientation(LinearLayout.HORIZONTAL);
            badges.setPadding(0, dp(5), 0, 0);
            if (isSelf && callbacks.isAdmin()) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity,
                        callbacks.isSuperAdmin() ? "المدير العام ★" : "مشرف ✓", "#0F766E", "#FFFFFF"));
            } else if (memberVerified) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "حساب موثّق ✓", "#DBEAFE", "#1D4ED8"));
            } else if (verificationReq) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "طلب توثيق قيد المراجعة ⏳", "#FEF3C7", "#92400E"));
            } else {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "غير موثّق للنشر", "#F1F5F9", "#475569"));
            }
            if (!bloodType.isEmpty() && !"غير محدد".equals(bloodType)) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "فصيلة " + bloodType, "#FEE2E2", "#991B1B"));
            }
            if (profileDoc[0].optBoolean("blocked", false)) {
                badges.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مجمّد إدارياً", "#FEE2E2", "#7F1D1D"));
            }
            nameCol.addView(badges);
            avRow.addView(nameCol);
            idBody.addView(avRow);

            if (!bio.isEmpty()) {
                TextView tvBio = new TextView(activity);
                tvBio.setText(bio);
                tvBio.setTextSize(13f);
                tvBio.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                tvBio.setPadding(0, dp(10), 0, dp(4));
                idBody.addView(tvBio);
            } else if (isSelf) {
                TextView tvBioHint = new TextView(activity);
                tvBioHint.setText("أضف نبذة عنك ومهنتك ومنطقتك في شبرامنت لتكتمل هويتك الرقمية.");
                tvBioHint.setTextSize(12f);
                tvBioHint.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                tvBioHint.setPadding(0, dp(8), 0, dp(4));
                idBody.addView(tvBioHint);
            }

            // 4 إحصائيات حية
            LinearLayout kpiRow = new LinearLayout(activity);
            kpiRow.setOrientation(LinearLayout.HORIZONTAL);
            kpiRow.setPadding(0, dp(10), 0, dp(4));
            ShabramantCommunityCoreHelper.addCounterCol(activity, kpiRow, "أنشطتي", String.valueOf(myBiz.size()), "#0F6E56");
            ShabramantCommunityCoreHelper.addCounterCol(activity, kpiRow, "منتجاتي", String.valueOf(totalProds), "#0284C7");
            ShabramantCommunityCoreHelper.addCounterCol(activity, kpiRow, "منشوراتي", String.valueOf(userGroupPosts.size()), "#7C3AED");
            ShabramantCommunityCoreHelper.addCounterCol(activity, kpiRow, "بالـ 8 أقسام", String.valueOf(userActivities.size()), "#D97706");
            idBody.addView(kpiRow);

            // أزرار سريعة أسفل بطاقة الهوية
            HorizontalScrollView qScroll = new HorizontalScrollView(activity);
            qScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout qRow = new LinearLayout(activity);
            qRow.setOrientation(LinearLayout.HORIZONTAL);
            qRow.setPadding(0, dp(10), 0, 0);
            qScroll.addView(qRow);

            if (isSelf) {
                if (!callbacks.isAdmin() && !memberVerified && !TextUtils.isEmpty(resolvedUid)) {
                    MaterialButton bReqVer = ShabramantModelsAndUtils.createActionButton(
                            activity,
                            verificationReq ? "طلب التوثيق قيد المراجعة ⏳" : "طلب توثيق حسابي ✓",
                            verificationReq ? "#FEF3C7" : "#1D4ED8",
                            verificationReq ? "#92400E" : "#FFFFFF");
                    bReqVer.setOnClickListener(v -> ShabramantCommunityCoreHelper.showRequestVerificationForm(
                            activity, prefs, resolvedUid, profileDoc[0]));
                    qRow.addView(bReqVer);
                }

                MaterialButton bGroup = ShabramantModelsAndUtils.createActionButton(activity, "الجروب العام", "#0D9488", "#FFFFFF");
                bGroup.setOnClickListener(v -> { h.dialog.dismiss(); showPublicGroupSheet(); });
                qRow.addView(bGroup);

                MaterialButton bBizMgr = ShabramantModelsAndUtils.createActionButton(activity, "إدارة أنشطتي ومنتجاتي", "#0F6E56", "#FFFFFF");
                bBizMgr.setOnClickListener(v -> { h.dialog.dismiss(); callbacks.onOpenManageMyBusinesses(); });
                qRow.addView(bBizMgr);

                MaterialButton bChats = ShabramantModelsAndUtils.createActionButton(activity, "محادثاتي 💬", "#1E40AF", "#FFFFFF");
                bChats.setOnClickListener(v -> { h.dialog.dismiss(); callbacks.onOpenMyChatsInbox(); });
                qRow.addView(bChats);

                if (callbacks.isAdmin()) {
                    MaterialButton bAdm = ShabramantModelsAndUtils.createActionButton(activity, "لوحة الإدارة ★", "#7C3AED", "#FFFFFF");
                    bAdm.setOnClickListener(v -> { h.dialog.dismiss(); callbacks.onOpenAdminDashboard(); });
                    qRow.addView(bAdm);
                }
            } else {
                MaterialButton bChat = ShabramantModelsAndUtils.createActionButton(activity, "بدء محادثة خاصة 💬", "#1E40AF", "#FFFFFF");
                bChat.setOnClickListener(v -> {
                    h.dialog.dismiss();
                    callbacks.onOpenPrivateChat("usr_" + resolvedUid, resolvedUid, displayName);
                });
                qRow.addView(bChat);
                if (!phone.isEmpty()) {
                    MaterialButton bCall = ShabramantModelsAndUtils.createActionButton(activity, "اتصال", "#0F6E56", "#FFFFFF");
                    bCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(activity, phone));
                    qRow.addView(bCall);
                }
                if (callbacks.isAdmin() && !TextUtils.isEmpty(resolvedUid)) {
                    boolean nextVerify = !prof.optBoolean("verifiedMember", false);
                    MaterialButton bAdmVer = ShabramantModelsAndUtils.createActionButton(
                            activity,
                            nextVerify ? "توثيق العضو ✓" : "إلغاء التوثيق",
                            nextVerify ? "#1D4ED8" : "#FEE2E2",
                            nextVerify ? "#FFFFFF" : "#991B1B");
                    bAdmVer.setOnClickListener(v -> {
                        ShabramantCommunityCoreHelper.putSafe(prof, "uid", resolvedUid);
                        if (prof.optString("displayName").isEmpty()) {
                            ShabramantCommunityCoreHelper.putSafe(prof, "displayName", displayName);
                        }
                        ShabramantCommunityCoreHelper.putSafe(prof, "verifiedMember", nextVerify);
                        if (nextVerify) ShabramantCommunityCoreHelper.putSafe(prof, "verificationRequested", false);
                        ShabramantCommunityCoreHelper.putSafe(prof, "updatedAtMs", System.currentTimeMillis());
                        saveLocalProfile(resolvedUid, prof);
                        ShabramantCommunityCoreHelper.upsertDocInCloud(COL_USER_PROFILES, resolvedUid, prof);
                        toast(nextVerify ? "تم توثيق حساب العضو بنجاح ✓" : "تم إلغاء توثيق العضو");
                        renderProfile[0].run();
                    });
                    qRow.addView(bAdmVer);

                    MaterialButton bAdmEdit = ShabramantModelsAndUtils.createActionButton(activity, "تعديل إداري ✏️", "#FEF3C7", "#92400E");
                    bAdmEdit.setOnClickListener(v -> showEditIdentityDialog(resolvedUid, profileDoc[0], updated -> {
                        profileDoc[0] = updated;
                        renderProfile[0].run();
                    }));
                    qRow.addView(bAdmEdit);
                }
            }
            idBody.addView(qScroll);
            profileRoot.addView(hero);

            // 2) تبويبات البروفايل الـ 3
            LinearLayout tabs = new LinearLayout(activity);
            tabs.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tbLp.bottomMargin = dp(10);
            tabs.setLayoutParams(tbLp);

            String[][] tabDefs = {
                    {"identity", "الأنشطة والهوية"},
                    {"posts", "منشوراتي (" + (userGroupPosts.size() + userStories.size()) + ")"},
                    {"activities", "الـ 8 أقسام (" + userActivities.size() + ")"}
            };
            for (int i = 0; i < tabDefs.length; i++) {
                final String tKey = tabDefs[i][0];
                boolean sel = tKey.equals(activeTab[0]);
                MaterialButton tb = ShabramantModelsAndUtils.createActionButton(activity, tabDefs[i][1],
                        sel ? "#0F6E56" : "#E2E8F0", sel ? "#FFFFFF" : "#1E293B");
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
                if (i < tabDefs.length - 1) lp.setMarginEnd(dp(6));
                tb.setLayoutParams(lp);
                tb.setOnClickListener(v -> { activeTab[0] = tKey; renderProfile[0].run(); });
                tabs.addView(tb);
            }
            profileRoot.addView(tabs);

            // 3) محتوى التبويب المختار
            if ("identity".equals(activeTab[0])) {
                if (isSelf) {
                    if (myBiz.isEmpty()) {
                        MaterialCardView emptyBiz = ShabramantCommunityCoreHelper.createItemCard(activity);
                        LinearLayout ec = new LinearLayout(activity);
                        ec.setOrientation(LinearLayout.VERTICAL);
                        ec.setPadding(dp(14), dp(14), dp(14), dp(14));
                        TextView tvE = new TextView(activity);
                        tvE.setText("هل لديك محل أو عيادة أو حرفة في شبرامنت؟ سجّل نشاطك التجاري الآن ليرتبط ببروفايلك وتشارك منتجاتك في الجروب العام!");
                        tvE.setTextSize(13f);
                        tvE.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                        tvE.setPadding(0, 0, 0, dp(10));
                        ec.addView(tvE);
                        MaterialButton bAddB = ShabramantModelsAndUtils.createActionButton(activity, "+ تسجيل نشاطي التجاري مجاناً", "#0F6E56", "#FFFFFF");
                        bAddB.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)));
                        bAddB.setOnClickListener(v -> { h.dialog.dismiss(); callbacks.onOpenAddBusinessForm(); });
                        ec.addView(bAddB);
                        emptyBiz.addView(ec);
                        profileRoot.addView(emptyBiz);
                    } else {
                        for (ServiceItem b : myBiz) {
                            MaterialCardView bc = ShabramantCommunityCoreHelper.createItemCard(activity);
                            LinearLayout col = new LinearLayout(activity);
                            col.setOrientation(LinearLayout.VERTICAL);
                            col.setPadding(dp(12), dp(10), dp(12), dp(10));

                            TextView bt = new TextView(activity);
                            bt.setText(b.name + (b.verified ? " ✓" : ""));
                            bt.setTextSize(15f);
                            bt.setTypeface(null, Typeface.BOLD);
                            bt.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                            col.addView(bt);

                            TextView bs = new TextView(activity);
                            bs.setText("المنتجات المسجلة: " + b.products.size()
                                    + (b.address.isEmpty() ? "" : " • " + b.address));
                            bs.setTextSize(12f);
                            bs.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                            bs.setPadding(0, dp(2), 0, dp(8));
                            col.addView(bs);

                            HorizontalScrollView hs = new HorizontalScrollView(activity);
                            hs.setHorizontalScrollBarEnabled(false);
                            LinearLayout br = new LinearLayout(activity);
                            br.setOrientation(LinearLayout.HORIZONTAL);
                            hs.addView(br);

                            MaterialButton bOpen = ShabramantModelsAndUtils.createActionButton(activity, "البروفايل", "#0F6E56", "#FFFFFF");
                            bOpen.setOnClickListener(v -> { h.dialog.dismiss(); callbacks.onOpenBusinessProfile(b); });
                            br.addView(bOpen);

                            MaterialButton bProd = ShabramantModelsAndUtils.createActionButton(activity, "المنتجات والصور", "#0284C7", "#FFFFFF");
                            bProd.setOnClickListener(v -> { h.dialog.dismiss(); callbacks.onOpenManageBusinessProducts(b); });
                            br.addView(bProd);

                            MaterialButton bShare = ShabramantModelsAndUtils.createActionButton(activity, "شارك بالجروب 📢", "#D97706", "#FFFFFF");
                            bShare.setOnClickListener(v -> showShareBusinessOrProductToGroup(b, null, b.logoUrl));
                            br.addView(bShare);

                            col.addView(hs);
                            bc.addView(col);
                            profileRoot.addView(bc);
                        }
                    }
                } else {
                    ShabramantCommunityCoreHelper.addEmptyState(activity, profileRoot,
                            "يمكنك تصفح منشورات «" + displayName + "» ومشاركاته في أقسام شبرامنت من التبويبات بالأعلى أو مراسلته خاصاً.");
                }
            } else if ("posts".equals(activeTab[0])) {
                if (userGroupPosts.isEmpty()) {
                    ShabramantCommunityCoreHelper.addEmptyState(activity, profileRoot,
                            "لا توجد منشورات في الجروب العام بعد — افتح الجروب العام وشارك أول منشور أو منتج!");
                } else {
                    for (JSONObject up : userGroupPosts) {
                        MaterialCardView pc = ShabramantCommunityCoreHelper.createItemCard(activity);
                        LinearLayout col = new LinearLayout(activity);
                        col.setOrientation(LinearLayout.VERTICAL);
                        col.setPadding(dp(12), dp(10), dp(12), dp(10));
                        TextView tvT = new TextView(activity);
                        tvT.setText(up.optString("text", up.optString("title")));
                        tvT.setTextSize(13.5f);
                        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                        col.addView(tvT);
                        TextView tvM = new TextView(activity);
                        tvM.setText(up.optString("topic") + " • ❤️ " + up.optInt("likesCount", 0)
                                + " • " + ShabramantCommunityCoreHelper.formatRelativeTimeAr(up.optLong("createdAtMs", 0)));
                        tvM.setTextSize(11.5f);
                        tvM.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                        tvM.setPadding(0, dp(4), 0, 0);
                        col.addView(tvM);
                        pc.addView(col);
                        pc.setOnClickListener(v -> { h.dialog.dismiss(); showPublicGroupSheet(); });
                        profileRoot.addView(pc);
                    }
                }
            } else {
                if (userActivities.isEmpty()) {
                    ShabramantCommunityCoreHelper.addEmptyState(activity, profileRoot,
                            "لم تُسجَّل مشاركات في الأقسام الـ 8 بعد (سوق المستعمل، العيادات، الوظائف، بنك الخير، المفقودات، الدليفري، التعليمي، المشاوير).");
                } else {
                    for (ActivityItem ai : userActivities) {
                        MaterialCardView ac = ShabramantCommunityCoreHelper.createItemCard(activity);
                        LinearLayout col = new LinearLayout(activity);
                        col.setOrientation(LinearLayout.VERTICAL);
                        col.setPadding(dp(12), dp(10), dp(12), dp(10));
                        col.addView(ShabramantModelsAndUtils.createBadgeView(activity, ai.moduleLabel, "#E1F5EE", "#0F6E56"));
                        TextView tvT = new TextView(activity);
                        tvT.setText(ai.title);
                        tvT.setTextSize(14f);
                        tvT.setTypeface(null, Typeface.BOLD);
                        tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(activity));
                        tvT.setPadding(0, dp(4), 0, dp(2));
                        col.addView(tvT);
                        TextView tvS = new TextView(activity);
                        tvS.setText("الحالة: " + ai.status + " • " + ShabramantCommunityCoreHelper.formatRelativeTimeAr(ai.createdAtMs));
                        tvS.setTextSize(11.5f);
                        tvS.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(activity));
                        col.addView(tvS);
                        ac.addView(col);
                        ac.setOnClickListener(v -> {
                            h.dialog.dismiss();
                            callbacks.onOpenCommunityModule(ai.moduleKey);
                        });
                        profileRoot.addView(ac);
                    }
                }
            }
        };

        renderProfile[0].run();
        h.dialog.show();

        // جلب النسخة السحابية الأحدث من بروفايل الهوية
        if (!TextUtils.isEmpty(resolvedUid)) {
            try {
                FirebaseFirestore.getInstance()
                        .collection(COL_USER_PROFILES)
                        .document(resolvedUid)
                        .get()
                        .addOnSuccessListener(doc -> {
                            if (!isAlive() || !h.dialog.isShowing() || doc == null || !doc.exists()) return;
                            Map<String, Object> data = doc.getData();
                            if (data != null) {
                                JSONObject cloudProf = ShabramantCommunityCoreHelper.mapToJson(data);
                                saveLocalProfile(resolvedUid, cloudProf);
                                profileDoc[0] = cloudProf;
                                renderProfile[0].run();
                            }
                        });
            } catch (Throwable ignored) {}
        }
    }

    private void showEditIdentityDialog(String uid, JSONObject existing, java.util.function.Consumer<JSONObject> onSaved) {
        ScrollView sv = new ScrollView(activity);
        LinearLayout f = new LinearLayout(activity);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(f);

        // رفع صورة غلاف البروفايل من المعرض
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "صورة غلاف البروفايل (اختياري — من المعرض):"));
        PhotoPickerBlock pbCover = ShabramantCommunityCoreHelper.createPhotoPickerBlock(activity, () ->
                ShabramantCommunityCoreHelper.requireVerifiedToPublish(
                        activity,
                        callbacks.isSignedInWithGoogle(),
                        callbacks.isAdmin(),
                        callbacks::onRequireGoogleSignIn,
                        () -> {
                            waitingForSocialPhoto = true;
                            callbacks.onRequestPhotoPick();
                        }));
        pbCover.btnPick.setText("اختر صورة غلاف من المعرض 📷");
        pendingPhotoUrlInput = pbCover.etUrl;
        pendingPhotoPreview = pbCover.ivPreview;
        pendingPhotoStatus = pbCover.tvStatus;
        pendingPhotoPickBtn = pbCover.btnPick;

        String existingCover = existing.optString("coverPhotoUrl");
        if (!existingCover.isEmpty()) {
            pbCover.etUrl.setText(existingCover);
            pbCover.ivPreview.clearColorFilter();
            pbCover.ivPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(activity).load(existingCover).centerCrop().into(pbCover.ivPreview);
            pbCover.tvStatus.setText("صورة الغلاف الحالية جاهزة ✓ (يمكنك تغييرها أو إزالتها)");
        }
        f.addView(pbCover.card);

        if (!existingCover.isEmpty()) {
            MaterialButton btnRemoveCover = ShabramantModelsAndUtils.createActionButton(
                    activity, "إزالة صورة الغلاف (العودة للون المتدرج)", "#FEE2E2", "#991B1B");
            LinearLayout.LayoutParams rmLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
            rmLp.bottomMargin = dp(10);
            btnRemoveCover.setLayoutParams(rmLp);
            btnRemoveCover.setOnClickListener(v -> {
                pbCover.etUrl.setText("");
                pbCover.ivPreview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                pbCover.ivPreview.setImageResource(R.drawable.ic_add_photo);
                pbCover.ivPreview.setColorFilter(ShabramantModelsAndUtils.secondaryTextColor(activity));
                pbCover.tvStatus.setText("تمت إزالة صورة الغلاف — اضغط حفظ للتأكيد");
                btnRemoveCover.setVisibility(View.GONE);
            });
            f.addView(btnRemoveCover);
        }

        EditText etName = ShabramantModelsAndUtils.createInput(activity, "الاسم الظاهر في شبرامنت لايف *");
        etName.setText(existing.optString("displayName"));
        EditText etProf = ShabramantModelsAndUtils.createInput(activity, "المهنة / الهوية (مثال: صاحب متجر، مهندس، طبيب، طالب)");
        etProf.setText(existing.optString("profession"));
        EditText etArea = ShabramantModelsAndUtils.createInput(activity, "المنطقة داخل شبرامنت (مثال: طريق المريوطية)");
        etArea.setText(existing.optString("neighborhood"));
        EditText etBio = ShabramantModelsAndUtils.createInput(activity, "نبذة شخصية تعبّر عنك وعن خدماتك");
        etBio.setMinLines(2);
        etBio.setText(existing.optString("bio"));
        EditText etPhone = ShabramantModelsAndUtils.createInput(activity, "رقم تواصل اختياري يظهر في البروفايل");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        etPhone.setText(existing.optString("phone"));

        Spinner spBlood = ShabramantCommunityCoreHelper.createSpinner(activity, BLOOD_OPTIONS);
        String curBlood = existing.optString("bloodType", "غير محدد");
        for (int i = 0; i < BLOOD_OPTIONS.length; i++) {
            if (BLOOD_OPTIONS[i].equals(curBlood)) { spBlood.setSelection(i); break; }
        }
        Spinner spCover = ShabramantCommunityCoreHelper.createSpinner(activity, STORY_THEME_NAMES);
        spCover.setSelection(Math.max(0, Math.min(existing.optInt("coverIdx", 0), STORY_THEME_NAMES.length - 1)));

        f.addView(etName);
        f.addView(etProf);
        f.addView(etArea);
        f.addView(etBio);
        f.addView(etPhone);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "فصيلة الدم (للطوارئ والتكافل):"));
        f.addView(spBlood);
        f.addView(ShabramantCommunityCoreHelper.createFieldLabel(activity, "لون غلاف بديل (عند عدم اختيار صورة غلاف):"));
        f.addView(spCover);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("تخصيص هويتي وصورة الغلاف")
                .setView(sv)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ البروفايل ✓", null)
                .create();
        activeUploadDialog = dlg;
        dlg.setOnDismissListener(di -> {
            if (activeUploadDialog == dlg) {
                activeUploadDialog = null;
                waitingForSocialPhoto = false;
                pendingPhotoUrlInput = null;
                pendingPhotoPreview = null;
                pendingPhotoStatus = null;
                pendingPhotoPickBtn = null;
            }
        });
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeUploads > 0) {
                toast("انتظر اكتمال رفع صورة الغلاف أولاً...");
                return;
            }
            String n = etName.getText().toString().trim();
            if (n.isEmpty()) {
                etName.setError("اكتب اسمك الظاهر");
                return;
            }
            JSONObject updated = new JSONObject();
            ShabramantCommunityCoreHelper.putSafe(updated, "uid", uid);
            ShabramantCommunityCoreHelper.putSafe(updated, "displayName", n);
            ShabramantCommunityCoreHelper.putSafe(updated, "profession", etProf.getText().toString().trim());
            ShabramantCommunityCoreHelper.putSafe(updated, "neighborhood", etArea.getText().toString().trim());
            ShabramantCommunityCoreHelper.putSafe(updated, "bio", etBio.getText().toString().trim());
            ShabramantCommunityCoreHelper.putSafe(updated, "phone", etPhone.getText().toString().trim());
            ShabramantCommunityCoreHelper.putSafe(updated, "bloodType", String.valueOf(spBlood.getSelectedItem()));
            ShabramantCommunityCoreHelper.putSafe(updated, "coverIdx", spCover.getSelectedItemPosition());
            ShabramantCommunityCoreHelper.putSafe(updated, "coverPhotoUrl", pbCover.etUrl.getText().toString().trim());
            ShabramantCommunityCoreHelper.putSafe(updated, "photoUrl", existing.optString("photoUrl"));
            if (existing.has("blocked")) {
                ShabramantCommunityCoreHelper.putSafe(updated, "blocked", existing.optBoolean("blocked", false));
            }
            if (existing.has("verifiedMember")) {
                ShabramantCommunityCoreHelper.putSafe(updated, "verifiedMember", existing.optBoolean("verifiedMember", false));
            }
            if (existing.has("verificationRequested")) {
                ShabramantCommunityCoreHelper.putSafe(updated, "verificationRequested", existing.optBoolean("verificationRequested", false));
            }
            if (!existing.optString("verificationPhone").isEmpty()) {
                ShabramantCommunityCoreHelper.putSafe(updated, "verificationPhone", existing.optString("verificationPhone"));
            }
            if (!existing.optString("verificationNote").isEmpty()) {
                ShabramantCommunityCoreHelper.putSafe(updated, "verificationNote", existing.optString("verificationNote"));
            }
            if (existing.optLong("verificationRequestedAtMs", 0L) > 0L) {
                ShabramantCommunityCoreHelper.putSafe(updated, "verificationRequestedAtMs", existing.optLong("verificationRequestedAtMs", 0L));
            }
            if (!existing.optString("adminNote").isEmpty()) {
                ShabramantCommunityCoreHelper.putSafe(updated, "adminNote", existing.optString("adminNote"));
            }
            ShabramantCommunityCoreHelper.putSafe(updated, "updatedAtMs", System.currentTimeMillis());

            saveLocalProfile(uid, updated);
            ShabramantCommunityCoreHelper.upsertDocInCloud(COL_USER_PROFILES, uid, updated);
            dlg.dismiss();
            toast("تم تحديث هويتك وصورة الغلاف بنجاح ✓");
            onSaved.accept(updated);
        });
    }

    private static final class ActivityItem {
        final String moduleKey;
        final String moduleLabel;
        final String title;
        final String status;
        final long createdAtMs;

        ActivityItem(String moduleKey, String moduleLabel, String title, String status, long createdAtMs) {
            this.moduleKey = moduleKey;
            this.moduleLabel = moduleLabel;
            this.title = title;
            this.status = status;
            this.createdAtMs = createdAtMs;
        }
    }

    private List<JSONObject> collectUserPosts(String col, String uid) {
        List<JSONObject> out = new ArrayList<>();
        if (TextUtils.isEmpty(uid)) return out;
        for (JSONObject o : ShabramantCommunityCoreHelper.loadCachedCollection(prefs, col)) {
            if (uid.equals(o.optString("ownerUid"))) out.add(o);
        }
        return out;
    }

    private List<ActivityItem> collectUserEightModulesActivities(String uid) {
        List<ActivityItem> out = new ArrayList<>();
        if (TextUtils.isEmpty(uid)) return out;
        for (String[] def : EIGHT_COLLECTIONS) {
            for (JSONObject o : ShabramantCommunityCoreHelper.loadCachedCollection(prefs, def[0])) {
                if (uid.equals(o.optString("ownerUid"))) {
                    out.add(new ActivityItem(def[1], def[2],
                            o.optString("title", def[2]),
                            o.optString("status", "approved"),
                            o.optLong("createdAtMs", 0L)));
                }
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.createdAtMs, a.createdAtMs));
        return out;
    }

    private ServiceItem findLoadedBusiness(String bizId, String bizName) {
        List<ServiceItem> all = callbacks.getAllLoadedServices();
        if (all == null) return null;
        for (ServiceItem it : all) {
            if (!TextUtils.isEmpty(bizId) && bizId.equals(it.id)) return it;
            if (!TextUtils.isEmpty(bizName) && bizName.equalsIgnoreCase(it.name)) return it;
        }
        return null;
    }

    private JSONObject loadLocalProfile(String uid, String fallbackName, String fallbackPhoto) {
        if (!TextUtils.isEmpty(uid)) {
            String raw = prefs.getString("profile_" + uid, "");
            if (!raw.isEmpty()) {
                try { return new JSONObject(raw); } catch (Exception ignored) {}
            }
        }
        JSONObject def = new JSONObject();
        ShabramantCommunityCoreHelper.putSafe(def, "displayName", fallbackName);
        ShabramantCommunityCoreHelper.putSafe(def, "photoUrl", fallbackPhoto);
        return def;
    }

    private void saveLocalProfile(String uid, JSONObject obj) {
        if (!TextUtils.isEmpty(uid)) {
            prefs.edit().putString("profile_" + uid, obj.toString()).apply();
        }
    }

    private String resolveDisplayNameForSelf() {
        String uid = ShabramantCommunityCoreHelper.currentUid();
        JSONObject p = loadLocalProfile(uid, ShabramantCommunityCoreHelper.currentUserName(), "");
        String custom = p.optString("displayName");
        return custom.isEmpty() ? ShabramantCommunityCoreHelper.currentUserName() : custom;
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
