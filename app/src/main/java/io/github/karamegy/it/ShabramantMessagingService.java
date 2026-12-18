package io.github.karamegy.it;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Locale;
import java.util.Map;

public class ShabramantMessagingService extends FirebaseMessagingService {

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        NotificationHelper.saveFcmToken(this, token);

        FirebaseAuth auth = null;
        FirebaseUser currentUser = null;
        try {
            auth = FirebaseAuth.getInstance();
            currentUser = auth.getCurrentUser();
        } catch (Throwable ignored) {
        }

        boolean isAdmin = NotificationHelper.isAdminCachedOrLocal(this, currentUser);
        NotificationHelper.syncTopics(this, isAdmin);
        NotificationHelper.registerTokenWithBackend(
                this,
                null,
                NotificationHelper.BACKEND_URL,
                auth,
                token,
                isAdmin,
                true
        );
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);
        NotificationHelper.createChannels(this);

        Map<String, String> data = remoteMessage.getData();
        RemoteMessage.Notification notif = remoteMessage.getNotification();

        String title = firstNonEmpty(
                data.get("title"),
                data.get("notif_title"),
                notif != null ? notif.getTitle() : null
        );
        String body = firstNonEmpty(
                data.get("body"),
                data.get("message"),
                data.get("notif_body"),
                notif != null ? notif.getBody() : null
        );

        if (title.isEmpty() && body.isEmpty()) {
            return;
        }
        if (title.isEmpty()) {
            title = "شبرامنت لايف";
        }

        String type = firstNonEmpty(data.get("notif_type"), data.get("type"), "general")
                .toLowerCase(Locale.ROOT);
        String screen = firstNonEmpty(
                data.get("notif_screen"),
                data.get("screen"),
                inferScreenFromType(type)
        ).toLowerCase(Locale.ROOT);
        String rawChannel = firstNonEmpty(data.get("channel_id"), data.get("channel"));
        String serviceId = firstNonEmpty(data.get("service_id"), data.get("serviceId"));
        String category = firstNonEmpty(data.get("category"));
        String notifId = firstNonEmpty(
                data.get("notif_id"),
                data.get("id"),
                remoteMessage.getMessageId(),
                String.valueOf(System.currentTimeMillis())
        );

        boolean isAdminAlert = NotificationHelper.CHANNEL_ADMIN.equalsIgnoreCase(rawChannel)
                || "admin".equalsIgnoreCase(rawChannel)
                || screen.startsWith("admin")
                || type.startsWith("admin")
                || "new_business".equals(type)
                || "pending_review".equals(type)
                || "citizen_report".equals(type)
                || "report".equals(type);

        if (isAdminAlert) {
            FirebaseUser currentUser = null;
            try {
                currentUser = FirebaseAuth.getInstance().getCurrentUser();
            } catch (Throwable ignored) {
            }
            if (!NotificationHelper.isAdminCachedOrLocal(this, currentUser)) {
                // منع عرض إشعارات الإدارة على أجهزة غير المشرف
                return;
            }
        }

        String channelId = isAdminAlert
                ? NotificationHelper.CHANNEL_ADMIN
                : NotificationHelper.CHANNEL_GENERAL;

        NotificationHelper.saveIncomingNotification(
                this,
                notifId,
                title,
                body,
                type,
                screen,
                serviceId,
                category,
                isAdminAlert
        );

        NotificationHelper.showNotification(
                this,
                channelId,
                title,
                body,
                type,
                screen,
                serviceId,
                category,
                notifId
        );
    }

    @NonNull
    private String inferScreenFromType(@NonNull String type) {
        if (type.startsWith("admin") || "new_business".equals(type) || "pending_review".equals(type)) {
            return "admin_pending";
        }
        if ("citizen_report".equals(type) || "report".equals(type)) {
            return "admin_pending";
        }
        if (type.startsWith("business") || "approved".equals(type) || "rejected".equals(type) || "verified".equals(type)) {
            return "my_business";
        }
        if ("city_alert".equals(type) || "alert".equals(type)) {
            return "alerts";
        }
        if ("market_price".equals(type) || "price".equals(type)) {
            return "market_prices";
        }
        if ("blood_request".equals(type) || "blood".equals(type)) {
            return "blood_requests";
        }
        return "home";
    }

    @NonNull
    private String firstNonEmpty(@Nullable String... values) {
        if (values == null) return "";
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }
}
