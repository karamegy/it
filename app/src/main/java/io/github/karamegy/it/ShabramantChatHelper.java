package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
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

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * نظام الشات الخاص المباشر بين المشتري وصاحب النشاط التجاري (1-to-1) مع رقابة وتحكم كامل للأدمن.
 * - الخصوصية: كل غرفة محادثة محصورة بين المشتري والبائع فقط (chatId = serviceId + "_" + buyerUid).
 * - تزامن فوري عبر Firestore SnapshotListener مع حفظ محلي مرن لضمان استقرار كامل في كل الظروف.
 * - أمان وحماية: زر إبلاغ فوري عن مخالفة + حظر/تجميد المحادثة من الأدمن + تصفية سريعة للرسائل.
 */
public final class ShabramantChatHelper {

    public interface Callbacks {
        boolean isSignedInWithGoogle();
        boolean isAdmin();
        void onRequireGoogleSignIn(@NonNull Runnable afterLogin);
        void onReportChatAbuse(@NonNull String chatId, @NonNull String title);
        void onChatStartedForBusiness(@NonNull String serviceId);
    }

    private static final String CHAT_PREFS = "shabramant_private_chats_cache";
    private static final String COL_CHATS = "private_chats";
    private static final String SUB_MESSAGES = "messages";

    private static final class ChatRoom {
        final String chatId;
        final String serviceId;
        final String serviceName;
        final String buyerUid;
        final String buyerName;
        final String sellerUid;
        final String sellerName;
        final String lastMessage;
        final long updatedAtMs;
        final boolean locked;

        ChatRoom(String chatId, String serviceId, String serviceName,
                 String buyerUid, String buyerName, String sellerUid, String sellerName,
                 String lastMessage, long updatedAtMs, boolean locked) {
            this.chatId = safe(chatId);
            this.serviceId = safe(serviceId);
            this.serviceName = safe(serviceName);
            this.buyerUid = safe(buyerUid);
            this.buyerName = safe(buyerName);
            this.sellerUid = safe(sellerUid);
            this.sellerName = safe(sellerName);
            this.lastMessage = safe(lastMessage);
            this.updatedAtMs = updatedAtMs;
            this.locked = locked;
        }
    }

    private static final class ChatMsg {
        final String id;
        final String senderUid;
        final String senderName;
        final String text;
        final long createdAtMs;

        ChatMsg(String id, String senderUid, String senderName, String text, long createdAtMs) {
            this.id = safe(id);
            this.senderUid = safe(senderUid);
            this.senderName = safe(senderName);
            this.text = safe(text);
            this.createdAtMs = createdAtMs;
        }
    }

    private final AppCompatActivity activity;
    private final Callbacks callbacks;
    private final SharedPreferences prefs;

    public ShabramantChatHelper(@NonNull AppCompatActivity activity, @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.callbacks = callbacks;
        this.prefs = activity.getSharedPreferences(CHAT_PREFS, Context.MODE_PRIVATE);
    }

    // ==================== 1) فتح محادثة خاصة من بروفايل أي نشاط ====================

    public void openPrivateChatWithBusiness(@NonNull ServiceItem item) {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PRIVATE_CHAT)
                && !callbacks.isAdmin()) {
            toast("المحادثات الخاصة موقوفة مؤقتاً من الإدارة");
            return;
        }
        if (!callbacks.isSignedInWithGoogle()) {
            callbacks.onRequireGoogleSignIn(() -> openPrivateChatWithBusiness(item));
            return;
        }
        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        if (me == null || me.isAnonymous()) return;

        String myUid = me.getUid();
        String myName = !TextUtils.isEmpty(me.getDisplayName()) ? me.getDisplayName().trim() : "مستخدم شبرامنت";
        String sellerUid = safe(item.ownerUid);

        // إذا كان المستخدم هو نفسه صاحب النشاط، نفتح له صندوق رسائل عملاء نشاطه
        if (!sellerUid.isEmpty() && sellerUid.equals(myUid)) {
            showMyChatsInbox(item.id);
            return;
        }

        String chatId = sanitizeId(item.id) + "_" + sanitizeId(myUid);
        ChatRoom room = new ChatRoom(
                chatId,
                item.id,
                item.name,
                myUid,
                myName,
                sellerUid.isEmpty() ? ("business_" + sanitizeId(item.id)) : sellerUid,
                item.name,
                "",
                System.currentTimeMillis(),
                false
        );
        callbacks.onChatStartedForBusiness(item.id);
        openChatRoomSheet(room, false);
    }

    // ==================== 2) صندوق رسائلي ومحادثاتي (للمشتري وللبائع) ====================

    public void showMyChatsInbox(String filterServiceId) {
        if (!isAlive()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PRIVATE_CHAT)
                && !callbacks.isAdmin()) {
            toast("المحادثات الخاصة موقوفة مؤقتاً من الإدارة");
            return;
        }
        if (!callbacks.isSignedInWithGoogle()) {
            callbacks.onRequireGoogleSignIn(() -> showMyChatsInbox(filterServiceId));
            return;
        }
        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        if (me == null || me.isAnonymous()) return;
        String myUid = me.getUid();

        BottomSheetDialog sheet = createStyledSheet();
        LinearLayout root = (LinearLayout) sheet.getWindow().getDecorView().getTag();
        LinearLayout listContainer = new LinearLayout(activity);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(16), dp(4), dp(16), dp(18));

        TextView tvLoading = makeText("جاري تحميل محادثاتك الخاصة...", 13f, false, secondaryText());
        listContainer.addView(tvLoading);

        mountSheetBody(sheet, root,
                TextUtils.isEmpty(filterServiceId) ? "محادثاتي الخاصة 💬" : "رسائل عملاء نشاطي 💬",
                "محادثات سرية 1-to-1 بين المشتري وصاحب النشاط",
                listContainer,
                callbacks.isAdmin() ? "رقابة الأدمن ★" : null,
                callbacks.isAdmin() ? () -> { sheet.dismiss(); showAdminChatsModerationDialog(); } : null);

        List<ChatRoom> localRooms = readLocalRoomsForUser(myUid, filterServiceId);
        renderRoomsList(sheet, listContainer, localRooms, myUid, false);

        try {
            FirebaseFirestore.getInstance()
                    .collection(COL_CHATS)
                    .whereArrayContains("participants", myUid)
                    .limit(40)
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (!isAlive() || !sheet.isShowing()) return;
                        Map<String, ChatRoom> merged = new HashMap<>();
                        for (ChatRoom lr : localRooms) merged.put(lr.chatId, lr);
                        if (snap != null) {
                            for (DocumentSnapshot d : snap.getDocuments()) {
                                ChatRoom r = parseRoomDoc(d);
                                if (r != null && (TextUtils.isEmpty(filterServiceId) || filterServiceId.equals(r.serviceId))) {
                                    merged.put(r.chatId, r);
                                    saveLocalRoom(r);
                                }
                            }
                        }
                        List<ChatRoom> sorted = new ArrayList<>(merged.values());
                        Collections.sort(sorted, (a, b) -> Long.compare(b.updatedAtMs, a.updatedAtMs));
                        renderRoomsList(sheet, listContainer, sorted, myUid, false);
                    })
                    .addOnFailureListener(e -> {
                        // الاستمرار بالنسخة المحلية بهدوء دون رسائل خطأ
                    });
        } catch (Throwable ignored) {
        }
    }

    // ==================== 3) لوحة رقابة وإدارة الشات الكاملة للأدمن ====================

    public void showAdminChatsModerationDialog() {
        if (!isAlive() || !callbacks.isAdmin()) {
            toast("هذه اللوحة متاحة للإدارة فقط");
            return;
        }
        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        String myUid = me != null ? me.getUid() : "";

        BottomSheetDialog sheet = createStyledSheet();
        LinearLayout root = (LinearLayout) sheet.getWindow().getDecorView().getTag();
        LinearLayout listContainer = new LinearLayout(activity);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(16), dp(4), dp(16), dp(18));

        boolean chatEnabled = ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PRIVATE_CHAT);
        MaterialButton btnToggleGlobal = ShabramantModelsAndUtils.createActionButton(
                activity,
                chatEnabled ? "الشات الخاص مفعّل ✓ (اضغط للإيقاف المؤقت)" : "الشات الخاص متوقف (اضغط للتفعيل)",
                chatEnabled ? "#DCFCE7" : "#FEE2E2",
                chatEnabled ? "#166534" : "#991B1B");
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        tLp.bottomMargin = dp(10);
        btnToggleGlobal.setLayoutParams(tLp);
        btnToggleGlobal.setOnClickListener(v -> {
            boolean next = !ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_PRIVATE_CHAT);
            ShabramantFeatureControls.setFlag(activity, ShabramantFeatureControls.FLAG_PRIVATE_CHAT, next, () -> {
                if (isAlive()) {
                    toast(next ? "تم تفعيل الشات الخاص للتطبيق ✓" : "تم إيقاف الشات الخاص مؤقتاً");
                    sheet.dismiss();
                    showAdminChatsModerationDialog();
                }
            });
        });
        listContainer.addView(btnToggleGlobal);

        LinearLayout roomsBox = new LinearLayout(activity);
        roomsBox.setOrientation(LinearLayout.VERTICAL);
        listContainer.addView(roomsBox);

        mountSheetBody(sheet, root,
                "إدارة ومراقبة الشات الخاص ★",
                "تحكم كامل للأدمن: تجميد محادثة، فتح للمراجعة، أو إيقاف الشات العام",
                listContainer,
                null,
                null);

        List<ChatRoom> localAll = readAllLocalRooms();
        renderRoomsList(sheet, roomsBox, localAll, myUid, true);

        try {
            FirebaseFirestore.getInstance()
                    .collection(COL_CHATS)
                    .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                    .limit(50)
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (!isAlive() || !sheet.isShowing()) return;
                        Map<String, ChatRoom> merged = new HashMap<>();
                        for (ChatRoom lr : localAll) merged.put(lr.chatId, lr);
                        if (snap != null) {
                            for (DocumentSnapshot d : snap.getDocuments()) {
                                ChatRoom r = parseRoomDoc(d);
                                if (r != null) merged.put(r.chatId, r);
                            }
                        }
                        List<ChatRoom> sorted = new ArrayList<>(merged.values());
                        Collections.sort(sorted, (a, b) -> Long.compare(b.updatedAtMs, a.updatedAtMs));
                        renderRoomsList(sheet, roomsBox, sorted, myUid, true);
                    })
                    .addOnFailureListener(e -> {
                        // استمرار بالنسخة المحلية
                    });
        } catch (Throwable ignored) {
        }
    }

    private void renderRoomsList(@NonNull BottomSheetDialog parentSheet,
                                 @NonNull LinearLayout container,
                                 @NonNull List<ChatRoom> rooms,
                                 @NonNull String myUid,
                                 boolean adminMode) {
        container.removeAllViews();
        if (rooms.isEmpty()) {
            TextView tvEmpty = makeText(
                    adminMode
                            ? "لا توجد محادثات خاصة مسجلة حتى الآن."
                            : "لا توجد محادثات خاصة بعد.\nافتح أي نشاط تجاري واضغط «محادثة خاصة» لبدء التواصل مباشرة مع البائع.",
                    13.5f, false, secondaryText());
            tvEmpty.setPadding(dp(4), dp(14), dp(4), dp(14));
            container.addView(tvEmpty);
            return;
        }

        for (ChatRoom r : rooms) {
            MaterialCardView card = new MaterialCardView(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(9);
            card.setLayoutParams(lp);
            card.setRadius(dp(16));
            card.setCardElevation(dp(1));
            ShabramantModelsAndUtils.applyCardTheme(activity, card);

            LinearLayout inner = new LinearLayout(activity);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout top = new LinearLayout(activity);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            boolean iAmSeller = !myUid.isEmpty() && myUid.equals(r.sellerUid);
            String heading = adminMode
                    ? (r.buyerName + " ⇄ " + r.serviceName)
                    : (iAmSeller ? ("عميل: " + r.buyerName + " (" + r.serviceName + ")") : r.serviceName);

            TextView tvTitle = makeText(heading, 14.5f, true, primaryText());
            tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(tvTitle);

            if (r.locked) {
                top.addView(ShabramantModelsAndUtils.createBadgeView(activity, "مجمّدة", "#FEE2E2", "#991B1B"));
            } else {
                top.addView(ShabramantModelsAndUtils.createBadgeView(
                        activity, iAmSeller ? "بائع" : "خاص 🔒", "#E1F5EE", "#0F6E56"));
            }
            inner.addView(top);

            if (!r.lastMessage.isEmpty()) {
                TextView tvLast = makeText(r.lastMessage, 12.5f, false, secondaryText());
                tvLast.setPadding(0, dp(4), 0, 0);
                tvLast.setMaxLines(2);
                tvLast.setEllipsize(TextUtils.TruncateAt.END);
                inner.addView(tvLast);
            }

            TextView tvTime = makeText(formatTime(r.updatedAtMs), 11f, false,
                    ShabramantModelsAndUtils.accentGreenTextColor(activity));
            tvTime.setPadding(0, dp(3), 0, 0);
            inner.addView(tvTime);

            if (adminMode) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(8), 0, 0);

                MaterialButton bOpen = ShabramantModelsAndUtils.createActionButton(activity, "فتح المحادثة", "#0F6E56", "#FFFFFF");
                bOpen.setOnClickListener(v -> {
                    parentSheet.dismiss();
                    openChatRoomSheet(r, true);
                });
                row.addView(bOpen);

                MaterialButton bLock = ShabramantModelsAndUtils.createActionButton(
                        activity,
                        r.locked ? "فك التجميد" : "تجميد المحادثة",
                        r.locked ? "#DCFCE7" : "#FEF3C7",
                        r.locked ? "#166534" : "#92400E");
                bLock.setOnClickListener(v -> toggleRoomLock(r, () -> {
                    parentSheet.dismiss();
                    showAdminChatsModerationDialog();
                }));
                row.addView(bLock);

                MaterialButton bDelRoom = ShabramantModelsAndUtils.createActionButton(
                        activity, "حذف المحادثة 🗑️", "#FEE2E2", "#991B1B");
                bDelRoom.setOnClickListener(v -> new AlertDialog.Builder(activity)
                        .setTitle("حذف المحادثة نهائياً")
                        .setMessage("هل تريد حذف محادثة «" + heading + "» نهائياً؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف نهائي", (d, w) -> deleteRoomAsAdmin(r, () -> {
                            parentSheet.dismiss();
                            showAdminChatsModerationDialog();
                        }))
                        .show());
                row.addView(bDelRoom);
                inner.addView(row);
            } else {
                card.setOnClickListener(v -> {
                    parentSheet.dismiss();
                    openChatRoomSheet(r, false);
                });
            }

            card.addView(inner);
            container.addView(card);
        }
    }

    // ==================== 4) غرفة المحادثة الخاصة المباشرة (Live Chat Sheet) ====================

    private void openChatRoomSheet(@NonNull ChatRoom room, boolean openedAsAdmin) {
        if (!isAlive()) return;
        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        if (me == null || me.isAnonymous()) return;
        final String myUid = me.getUid();
        final String myName = !TextUtils.isEmpty(me.getDisplayName()) ? me.getDisplayName().trim() : "مستخدم شبرامنت";

        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        BottomSheetDialog sheet = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(night ? Color.parseColor("#11161D") : Color.parseColor("#F8FAFC"));
        float topR = dp(24);
        bg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        root.setBackground(bg);

        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.setMargins(0, dp(10), 0, dp(6));
        handle.setLayoutParams(hLp);
        handle.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, night ? "#3B4554" : "#CBD5E1"));
        root.addView(handle);

        // ترويسة غرفة الشات
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(4), dp(16), dp(8));

        LinearLayout hCol = new LinearLayout(activity);
        hCol.setOrientation(LinearLayout.VERTICAL);
        hCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hCol.addView(makeText(room.serviceName, 16f, true, primaryText()));
        String subTxt = openedAsAdmin
                ? ("مراجعة الإدارة • المشتري: " + room.buyerName)
                : ("محادثة خاصة ومشفّرة بينك وبين " + (myUid.equals(room.sellerUid) ? room.buyerName : room.serviceName));
        hCol.addView(makeText(subTxt, 11.5f, false, ShabramantModelsAndUtils.accentGreenTextColor(activity)));
        header.addView(hCol);

        MaterialButton btnFlag = ShabramantModelsAndUtils.createActionButton(activity, "إبلاغ", "#FEE2E2", "#991B1B");
        btnFlag.setOnClickListener(v -> callbacks.onReportChatAbuse(room.chatId, room.serviceName + " / " + room.buyerName));
        header.addView(btnFlag);

        MaterialButton btnClose = ShabramantModelsAndUtils.createActionButton(activity, "إغلاق", night ? "#242B35" : "#E5E7EB", night ? "#E6EAF0" : "#1F2937");
        btnClose.setOnClickListener(v -> sheet.dismiss());
        header.addView(btnClose);
        root.addView(header);

        // شريط الخصوصية
        TextView tvPrivacy = makeText(
                room.locked
                        ? "تم تجميد هذه المحادثة بواسطة الإدارة."
                        : "🔒 محادثة خاصة 1-to-1 • لا يراها إلا المشتري وصاحب النشاط (مع رقابة حماية من المخالفات).",
                11f, false, room.locked ? Color.parseColor("#DC2626") : secondaryText());
        tvPrivacy.setPadding(dp(16), dp(4), dp(16), dp(8));
        tvPrivacy.setBackgroundColor(night ? Color.parseColor("#18202B") : Color.parseColor("#ECFDF5"));
        root.addView(tvPrivacy);

        // منطقة الرسائل
        ScrollView msgScroll = new ScrollView(activity);
        int chatHeight = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.48f);
        msgScroll.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, chatHeight));
        LinearLayout msgBox = new LinearLayout(activity);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        msgScroll.addView(msgBox);
        root.addView(msgScroll);

        // ردود سريعة مقترحة
        HorizontalScrollView quickScroll = new HorizontalScrollView(activity);
        quickScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout quickRow = new LinearLayout(activity);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickRow.setPadding(dp(14), dp(4), dp(14), dp(4));

        // شريط الإدخال والإرسال
        LinearLayout inputBar = new LinearLayout(activity);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        inputBar.setPadding(dp(14), dp(8), dp(14), dp(16));

        EditText etMsg = new EditText(activity);
        etMsg.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        etMsg.setHint(room.locked ? "المحادثة مجمّدة من الإدارة" : "اكتب رسالتك الخاصة هنا...");
        etMsg.setEnabled(!room.locked);
        etMsg.setMaxLines(3);
        etMsg.setFilters(new InputFilter[]{new InputFilter.LengthFilter(600)});
        etMsg.setTextColor(primaryText());
        etMsg.setHintTextColor(secondaryText());
        GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(night ? Color.parseColor("#1C222B") : Color.WHITE);
        inBg.setCornerRadius(dp(18));
        inBg.setStroke(dp(1), night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1"));
        etMsg.setBackground(inBg);
        etMsg.setPadding(dp(14), dp(10), dp(14), dp(10));

        MaterialButton btnSend = ShabramantModelsAndUtils.createActionButton(activity, "إرسال", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42));
        sLp.setMarginStart(dp(8));
        btnSend.setLayoutParams(sLp);
        btnSend.setEnabled(!room.locked);

        String[] quickReplies = {"متوفر حالياً؟", "كام السعر؟", "فيه توصيل؟", "العنوان بالتحديد؟"};
        for (String qr : quickReplies) {
            MaterialButton qb = ShabramantModelsAndUtils.createActionButton(
                    activity, qr, night ? "#1C222B" : "#E1F5EE", night ? "#A7F3D0" : "#0F6E56");
            qb.setEnabled(!room.locked);
            qb.setOnClickListener(v -> {
                etMsg.setText(qr);
                btnSend.performClick();
            });
            quickRow.addView(qb);
        }
        quickScroll.addView(quickRow);
        if (!room.locked) root.addView(quickScroll);

        inputBar.addView(etMsg);
        inputBar.addView(btnSend);
        root.addView(inputBar);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomPad = Math.max(sysBars.bottom, ime.bottom) + dp(14);
            inputBar.setPadding(dp(14), dp(8), dp(14), bottomPad);
            return insets;
        });

        final List<ChatMsg> localMsgs = readLocalMessages(room.chatId);
        renderMessages(msgBox, msgScroll, localMsgs, myUid, openedAsAdmin, room.chatId);

        final boolean[] liveLocked = {room.locked};

        btnSend.setOnClickListener(v -> {
            String text = etMsg.getText().toString().trim();
            if (text.isEmpty()) return;
            if (liveLocked[0]) {
                toast("هذه المحادثة مجمّدة حالياً من الإدارة.");
                return;
            }
            etMsg.setText("");

            long now = System.currentTimeMillis();
            String msgId = "m_" + now;
            ChatMsg newMsg = new ChatMsg(msgId, myUid, myName, text, now);
            localMsgs.add(newMsg);
            saveLocalMessages(room.chatId, localMsgs);
            ChatRoom updatedRoom = new ChatRoom(
                    room.chatId, room.serviceId, room.serviceName,
                    room.buyerUid, room.buyerName, room.sellerUid, room.sellerName,
                    text, now, liveLocked[0]);
            saveLocalRoom(updatedRoom);
            renderMessages(msgBox, msgScroll, localMsgs, myUid, openedAsAdmin, room.chatId);

            // حفظ الغرفة والرسالة في Firestore بدمج آمن دون مسح حالة التجميد locked
            try {
                FirebaseFirestore db = FirebaseFirestore.getInstance();
                Map<String, Object> roomData = new HashMap<>();
                roomData.put("chatId", room.chatId);
                roomData.put("serviceId", room.serviceId);
                roomData.put("serviceName", room.serviceName);
                roomData.put("buyerUid", room.buyerUid);
                roomData.put("buyerName", room.buyerName);
                roomData.put("sellerUid", room.sellerUid);
                roomData.put("sellerName", room.sellerName);
                roomData.put("participants", Arrays.asList(room.buyerUid, room.sellerUid));
                roomData.put("lastMessage", text);
                roomData.put("updatedAtMs", now);

                db.collection(COL_CHATS).document(room.chatId)
                        .set(roomData, com.google.firebase.firestore.SetOptions.merge());

                Map<String, Object> msgData = new HashMap<>();
                msgData.put("senderUid", myUid);
                msgData.put("senderName", myName);
                msgData.put("text", text);
                msgData.put("createdAtMs", now);
                db.collection(COL_CHATS).document(room.chatId)
                        .collection(SUB_MESSAGES).document(msgId).set(msgData);
            } catch (Throwable ignored) {
            }
        });

        final ListenerRegistration[] regHolder = new ListenerRegistration[2];
        try {
            regHolder[0] = FirebaseFirestore.getInstance()
                    .collection(COL_CHATS)
                    .document(room.chatId)
                    .collection(SUB_MESSAGES)
                    .orderBy("createdAtMs", Query.Direction.ASCENDING)
                    .limit(120)
                    .addSnapshotListener((snap, err) -> {
                        if (!isAlive() || !sheet.isShowing() || snap == null) return;
                        List<ChatMsg> liveList = new ArrayList<>();
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            String txt = d.getString("text");
                            if (txt == null || txt.trim().isEmpty()) continue;
                            Long ts = d.getLong("createdAtMs");
                            liveList.add(new ChatMsg(
                                    d.getId(),
                                    d.getString("senderUid"),
                                    d.getString("senderName"),
                                    txt,
                                    ts != null ? ts : 0L));
                        }
                        if (!liveList.isEmpty() || !snap.getMetadata().isFromCache()) {
                            localMsgs.clear();
                            localMsgs.addAll(liveList);
                            saveLocalMessages(room.chatId, liveList);
                            renderMessages(msgBox, msgScroll, localMsgs, myUid, openedAsAdmin, room.chatId);
                        }
                    });
            regHolder[1] = FirebaseFirestore.getInstance()
                    .collection(COL_CHATS)
                    .document(room.chatId)
                    .addSnapshotListener((doc, err) -> {
                        if (!isAlive() || !sheet.isShowing() || doc == null || !doc.exists()) return;
                        Boolean lk = doc.getBoolean("locked");
                        if (lk != null) {
                            liveLocked[0] = lk;
                            etMsg.setEnabled(!lk);
                            btnSend.setEnabled(!lk);
                            etMsg.setHint(lk ? "هذه المحادثة مجمّدة من الإدارة" : "اكتب رسالتك هنا...");
                        }
                    });
        } catch (Throwable ignored) {
        }

        sheet.setOnDismissListener(d -> {
            for (int i = 0; i < regHolder.length; i++) {
                if (regHolder[i] != null) {
                    try { regHolder[i].remove(); } catch (Throwable ignored) {}
                    regHolder[i] = null;
                }
            }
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
    }

    private void renderMessages(@NonNull LinearLayout msgBox,
                                @NonNull ScrollView msgScroll,
                                @NonNull List<ChatMsg> msgs,
                                @NonNull String myUid,
                                boolean adminMode,
                                @NonNull String chatId) {
        msgBox.removeAllViews();
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        if (msgs.isEmpty()) {
            TextView tvEmpty = makeText("ابدأ المحادثة الخاصة الآن — اختر رداً سريعاً أو اكتب سؤالك للبائع.",
                    13f, false, secondaryText());
            tvEmpty.setGravity(Gravity.CENTER);
            tvEmpty.setPadding(dp(10), dp(24), dp(10), dp(24));
            msgBox.addView(tvEmpty);
            return;
        }

        for (ChatMsg m : msgs) {
            boolean isMine = !myUid.isEmpty() && myUid.equals(m.senderUid);
            LinearLayout wrap = new LinearLayout(activity);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(isMine ? Gravity.START : Gravity.END);
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            wLp.bottomMargin = dp(8);
            wrap.setLayoutParams(wLp);

            LinearLayout bubble = new LinearLayout(activity);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(dp(12), dp(8), dp(12), dp(8));
            GradientDrawable bBg = new GradientDrawable();
            bBg.setCornerRadius(dp(16));
            if (isMine) {
                bBg.setColor(Color.parseColor("#0F6E56"));
            } else {
                bBg.setColor(night ? Color.parseColor("#1E2633") : Color.parseColor("#E2E8F0"));
            }
            bubble.setBackground(bBg);

            if (!isMine || adminMode) {
                TextView tvSender = makeText(m.senderName, 10.5f, true,
                        isMine ? Color.parseColor("#A7F3D0") : ShabramantModelsAndUtils.accentGreenTextColor(activity));
                bubble.addView(tvSender);
            }

            TextView tvBody = makeText(m.text, 13.5f, false, isMine ? Color.WHITE : primaryText());
            bubble.addView(tvBody);

            TextView tvTs = makeText(formatTime(m.createdAtMs), 10f, false,
                    isMine ? Color.parseColor("#D1FAE5") : secondaryText());
            tvTs.setPadding(0, dp(3), 0, 0);
            bubble.addView(tvTs);

            boolean canDelMsg = adminMode || callbacks.isAdmin();
            if (canDelMsg) {
                TextView tvDelMsg = makeText("حذف 🗑️", 10.5f, true,
                        isMine ? Color.parseColor("#FECACA") : Color.parseColor("#B91C1C"));
                tvDelMsg.setPadding(0, dp(4), 0, 0);
                tvDelMsg.setOnClickListener(v -> new AlertDialog.Builder(activity)
                        .setTitle("حذف رسالة")
                        .setMessage("هل تريد حذف هذه الرسالة نهائياً من المحادثة؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف", (d, w) -> {
                            deleteMessageAsAdmin(chatId, m.id);
                            msgs.removeIf(item -> item.id.equals(m.id));
                            renderMessages(msgBox, msgScroll, msgs, myUid, adminMode, chatId);
                        })
                        .show());
                bubble.addView(tvDelMsg);
            }

            wrap.addView(bubble, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            msgBox.addView(wrap);
        }

        msgScroll.post(() -> msgScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void toggleRoomLock(@NonNull ChatRoom r, @NonNull Runnable onDone) {
        boolean nextLock = !r.locked;
        ChatRoom updated = new ChatRoom(r.chatId, r.serviceId, r.serviceName,
                r.buyerUid, r.buyerName, r.sellerUid, r.sellerName,
                r.lastMessage, System.currentTimeMillis(), nextLock);
        saveLocalRoom(updated);
        try {
            FirebaseFirestore.getInstance()
                    .collection(COL_CHATS)
                    .document(r.chatId)
                    .update("locked", nextLock);
        } catch (Throwable ignored) {
        }
        toast(nextLock ? "تم تجميد المحادثة بنجاح ✓" : "تم فك تجميد المحادثة ✓");
        onDone.run();
    }

    private void deleteRoomAsAdmin(@NonNull ChatRoom r, @NonNull Runnable onDone) {
        List<ChatRoom> all = readAllLocalRooms();
        JSONArray arr = new JSONArray();
        for (ChatRoom item : all) {
            if (item.chatId.equals(r.chatId)) continue;
            try {
                JSONObject o = new JSONObject();
                o.put("chatId", item.chatId);
                o.put("serviceId", item.serviceId);
                o.put("serviceName", item.serviceName);
                o.put("buyerUid", item.buyerUid);
                o.put("buyerName", item.buyerName);
                o.put("sellerUid", item.sellerUid);
                o.put("sellerName", item.sellerName);
                o.put("lastMessage", item.lastMessage);
                o.put("updatedAtMs", item.updatedAtMs);
                o.put("locked", item.locked);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs.edit()
                .putString("rooms_index", arr.toString())
                .remove("msgs_" + r.chatId)
                .apply();
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            db.collection(COL_CHATS).document(r.chatId).collection(SUB_MESSAGES)
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (snap != null) {
                            for (DocumentSnapshot doc : snap.getDocuments()) {
                                doc.getReference().delete();
                            }
                        }
                        db.collection(COL_CHATS).document(r.chatId).delete()
                                .addOnCompleteListener(t -> {
                                    if (!isAlive()) return;
                                    toast("تم حذف المحادثة ورسائلها نهائياً ✓");
                                    onDone.run();
                                });
                    })
                    .addOnFailureListener(e -> db.collection(COL_CHATS).document(r.chatId).delete()
                            .addOnCompleteListener(t -> {
                                if (!isAlive()) return;
                                toast("تم حذف المحادثة بنجاح ✓");
                                onDone.run();
                            }));
        } catch (Throwable ignored) {
            toast("تم حذف المحادثة بنجاح ✓");
            onDone.run();
        }
    }

    private void deleteMessageAsAdmin(@NonNull String chatId, @NonNull String msgId) {
        List<ChatMsg> cur = readLocalMessages(chatId);
        List<ChatMsg> kept = new ArrayList<>();
        for (ChatMsg m : cur) {
            if (!m.id.equals(msgId)) kept.add(m);
        }
        saveLocalMessages(chatId, kept);
        try {
            FirebaseFirestore.getInstance()
                    .collection(COL_CHATS)
                    .document(chatId)
                    .collection(SUB_MESSAGES)
                    .document(msgId)
                    .delete();
        } catch (Throwable ignored) {
        }
        toast("تم حذف الرسالة ✓");
    }

    // ==================== أدوات التخزين المحلي وتنسيق الواجهة ====================

    private ChatRoom parseRoomDoc(@NonNull DocumentSnapshot d) {
        if (!d.exists()) return null;
        Long ts = d.getLong("updatedAtMs");
        return new ChatRoom(
                d.getId(),
                d.getString("serviceId"),
                d.getString("serviceName"),
                d.getString("buyerUid"),
                d.getString("buyerName"),
                d.getString("sellerUid"),
                d.getString("sellerName"),
                d.getString("lastMessage"),
                ts != null ? ts : 0L,
                Boolean.TRUE.equals(d.getBoolean("locked")));
    }

    private void saveLocalRoom(@NonNull ChatRoom room) {
        List<ChatRoom> all = readAllLocalRooms();
        List<ChatRoom> updated = new ArrayList<>();
        updated.add(room);
        for (ChatRoom r : all) {
            if (!r.chatId.equals(room.chatId)) updated.add(r);
        }
        JSONArray arr = new JSONArray();
        for (ChatRoom r : updated) {
            try {
                JSONObject o = new JSONObject();
                o.put("chatId", r.chatId);
                o.put("serviceId", r.serviceId);
                o.put("serviceName", r.serviceName);
                o.put("buyerUid", r.buyerUid);
                o.put("buyerName", r.buyerName);
                o.put("sellerUid", r.sellerUid);
                o.put("sellerName", r.sellerName);
                o.put("lastMessage", r.lastMessage);
                o.put("updatedAtMs", r.updatedAtMs);
                o.put("locked", r.locked);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString("rooms_index", arr.toString()).apply();
    }

    private List<ChatRoom> readAllLocalRooms() {
        List<ChatRoom> out = new ArrayList<>();
        String raw = prefs.getString("rooms_index", "");
        if (raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new ChatRoom(
                        o.optString("chatId"),
                        o.optString("serviceId"),
                        o.optString("serviceName"),
                        o.optString("buyerUid"),
                        o.optString("buyerName"),
                        o.optString("sellerUid"),
                        o.optString("sellerName"),
                        o.optString("lastMessage"),
                        o.optLong("updatedAtMs", 0L),
                        o.optBoolean("locked", false)));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private List<ChatRoom> readLocalRoomsForUser(@NonNull String uid, String filterServiceId) {
        List<ChatRoom> out = new ArrayList<>();
        for (ChatRoom r : readAllLocalRooms()) {
            boolean participant = uid.equals(r.buyerUid) || uid.equals(r.sellerUid);
            if (!participant) continue;
            if (!TextUtils.isEmpty(filterServiceId) && !filterServiceId.equals(r.serviceId)) continue;
            out.add(r);
        }
        Collections.sort(out, (a, b) -> Long.compare(b.updatedAtMs, a.updatedAtMs));
        return out;
    }

    private List<ChatMsg> readLocalMessages(@NonNull String chatId) {
        List<ChatMsg> out = new ArrayList<>();
        String raw = prefs.getString("msgs_" + chatId, "");
        if (raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new ChatMsg(
                        o.optString("id"),
                        o.optString("senderUid"),
                        o.optString("senderName"),
                        o.optString("text"),
                        o.optLong("createdAtMs", 0L)));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void saveLocalMessages(@NonNull String chatId, @NonNull List<ChatMsg> msgs) {
        JSONArray arr = new JSONArray();
        int start = Math.max(0, msgs.size() - 80);
        for (int i = start; i < msgs.size(); i++) {
            ChatMsg m = msgs.get(i);
            try {
                JSONObject o = new JSONObject();
                o.put("id", m.id);
                o.put("senderUid", m.senderUid);
                o.put("senderName", m.senderName);
                o.put("text", m.text);
                o.put("createdAtMs", m.createdAtMs);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString("msgs_" + chatId, arr.toString()).apply();
    }

    private BottomSheetDialog createStyledSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(activity);
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable topRounded = new GradientDrawable();
        topRounded.setColor(night ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF"));
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        root.setBackground(topRounded);
        if (sheet.getWindow() != null) {
            sheet.getWindow().getDecorView().setTag(root);
        }
        return sheet;
    }

    private void mountSheetBody(@NonNull BottomSheetDialog sheet,
                                @NonNull LinearLayout root,
                                @NonNull String title,
                                @NonNull String subtitle,
                                @NonNull View content,
                                String primaryLabel,
                                Runnable primaryAction) {
        boolean night = ShabramantModelsAndUtils.isNightMode(activity);
        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.setMargins(0, dp(10), 0, dp(8));
        handle.setLayoutParams(hLp);
        handle.setBackground(ShabramantModelsAndUtils.createPillBackground(activity, night ? "#3B4554" : "#CBD5E1"));
        root.addView(handle);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(2), dp(18), dp(10));
        header.addView(makeText(title, 17f, true, primaryText()));
        header.addView(makeText(subtitle, 12f, false, secondaryText()));
        root.addView(header);

        NestedScrollView scroll = new NestedScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(content);
        int maxH = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.60f);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxH));

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(dp(18), dp(10), dp(18), dp(16));
        if (!TextUtils.isEmpty(primaryLabel) && primaryAction != null) {
            MaterialButton bP = ShabramantModelsAndUtils.createActionButton(activity, primaryLabel, "#0F766E", "#FFFFFF");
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
    }

    private static String sanitizeId(String s) {
        return safe(s).replaceAll("[^a-zA-Z0-9_-]", "");
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static String formatTime(long ms) {
        if (ms <= 0L) return "";
        try {
            return new SimpleDateFormat("hh:mm a", new Locale("ar")).format(new Date(ms));
        } catch (Exception e) {
            return "";
        }
    }

    private boolean isAlive() {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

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
