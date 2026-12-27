package io.github.karamegy.it;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class NotificationHelper {

    public static final String BACKEND_URL = "https://dry-voice-98ef.haretg.workers.dev/api/assistant";
    public static final String ADMIN_EMAIL = "haretg@gmail.com";
    public static final String ADMIN_UID = "deJCEEu5FjY82yS2lMLIc6h3jVy1";

    public static final String PREFS_NAME = "shabramant_live_prefs";
    public static final String CHANNEL_GENERAL = "shabramant_general";
    public static final String CHANNEL_ADMIN = "shabramant_admin_alerts";

    public static final String TOPIC_ALL = "shabramant_all";
    public static final String TOPIC_ADMIN = "shabramant_admin";
    public static final String TOPIC_UTILITIES = "shabramant_topic_utilities";
    public static final String TOPIC_BLOOD = "shabramant_topic_blood";
    public static final String TOPIC_MARKET = "shabramant_topic_market";
    public static final String TOPIC_OFFERS = "shabramant_topic_offers";

    public static final String[][] INTEREST_TOPICS = {
            {TOPIC_UTILITIES, "أعطال المياه والكهرباء والمرافق", "تنبيهات الانقطاعات والأعطال العاجلة في شبرامنت"},
            {TOPIC_BLOOD, "نداءات التبرع بالدم العاجلة", "إشعارات الحالات الإنسانية وطلبات فصائل الدم"},
            {TOPIC_MARKET, "بورصة وأسعار اليوم", "تحديثات أسعار الأعلاف والحبوب والسلع اليومية"},
            {TOPIC_OFFERS, "عروض وإعلانات محلات شبرامنت", "العروض المميزة والخصومات الجديدة بالقرية"}
    };

    public static final String ACTION_NOTIF_UPDATED = "io.github.karamegy.it.NOTIF_UPDATED";

    public static final String EXTRA_NOTIF_ID = "notif_id";
    public static final String EXTRA_NOTIF_TYPE = "notif_type";
    public static final String EXTRA_NOTIF_SCREEN = "notif_screen";
    public static final String EXTRA_SERVICE_ID = "service_id";
    public static final String EXTRA_CATEGORY = "category";
    public static final String EXTRA_TITLE = "notif_title";
    public static final String EXTRA_BODY = "notif_body";

    private static final String KEY_FCM_TOKEN = "fcm_token";
    private static final String KEY_LAST_SYNCED_SIG = "fcm_last_synced_sig";
    private static final String KEY_IS_ADMIN_CACHED = "fcm_is_admin_cached";
    private static final String KEY_NOTIF_HISTORY = "notif_history_json";
    private static final String KEY_UNREAD_COUNT = "notif_unread_count";
    private static final String KEY_TOPIC_PREF_PREFIX = "notif_topic_enabled_";

    private static final int MAX_HISTORY_ITEMS = 30;
    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    private NotificationHelper() {
    }

    public static void createChannels(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        Context appCtx = context.getApplicationContext();
        NotificationManager manager =
                (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        NotificationChannel general = new NotificationChannel(
                CHANNEL_GENERAL,
                "تنبيهات وأخبار شبرامنت",
                NotificationManager.IMPORTANCE_HIGH
        );
        general.setDescription("التنبيهات العاجلة وتحديثات الأسعار وحالة الأنشطة التجارية في شبرامنت.");
        general.enableVibration(true);
        general.setShowBadge(true);
        manager.createNotificationChannel(general);

        NotificationChannel admin = new NotificationChannel(
                CHANNEL_ADMIN,
                "تنبيهات الإدارة والتوثيق",
                NotificationManager.IMPORTANCE_HIGH
        );
        admin.setDescription("إشعارات الطلبات الجديدة المعلقة للمراجعة وبلاغات المواطنين للمشرف.");
        admin.enableVibration(true);
        admin.enableLights(true);
        admin.setLightColor(Color.parseColor("#0F6E56"));
        admin.setShowBadge(true);
        manager.createNotificationChannel(admin);
    }

    public static boolean canPostNotifications(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    public static boolean isLocalAdmin(@Nullable FirebaseUser user) {
        if (user == null || user.isAnonymous()) return false;
        String email = user.getEmail();
        boolean emailMatch = email != null
                && user.isEmailVerified()
                && ADMIN_EMAIL.equalsIgnoreCase(email.trim());
        boolean uidMatch = !ADMIN_UID.trim().isEmpty()
                && ADMIN_UID.trim().equals(user.getUid());
        return emailMatch || uidMatch;
    }

    public static void setAdminCached(@NonNull Context context, boolean isAdmin) {
        prefs(context).edit().putBoolean(KEY_IS_ADMIN_CACHED, isAdmin).apply();
    }

    public static boolean isAdminCachedOrLocal(@NonNull Context context, @Nullable FirebaseUser user) {
        if (user == null || user.isAnonymous()) return false;
        return isLocalAdmin(user) || prefs(context).getBoolean(KEY_IS_ADMIN_CACHED, false);
    }

    public static void saveFcmToken(@NonNull Context context, @Nullable String token) {
        if (token == null || token.trim().isEmpty()) return;
        prefs(context).edit().putString(KEY_FCM_TOKEN, token.trim()).apply();
    }

    @NonNull
    public static String getSavedFcmToken(@NonNull Context context) {
        String t = prefs(context).getString(KEY_FCM_TOKEN, "");
        return t == null ? "" : t.trim();
    }

    public static boolean isInterestTopicEnabled(@NonNull Context context, @NonNull String topic) {
        return prefs(context).getBoolean(KEY_TOPIC_PREF_PREFIX + topic, true);
    }

    public static void setInterestTopicEnabled(@NonNull Context context, @NonNull String topic, boolean enabled) {
        Context appCtx = context.getApplicationContext();
        prefs(appCtx).edit().putBoolean(KEY_TOPIC_PREF_PREFIX + topic, enabled).apply();
        try {
            FirebaseMessaging fm = FirebaseMessaging.getInstance();
            if (enabled) {
                fm.subscribeToTopic(topic);
            } else {
                fm.unsubscribeFromTopic(topic);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void syncInterestTopics(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        try {
            FirebaseMessaging fm = FirebaseMessaging.getInstance();
            for (String[] def : INTEREST_TOPICS) {
                if (isInterestTopicEnabled(appCtx, def[0])) {
                    fm.subscribeToTopic(def[0]);
                } else {
                    fm.unsubscribeFromTopic(def[0]);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void syncTopics(@NonNull Context context, boolean isAdmin) {
        setAdminCached(context, isAdmin);
        try {
            FirebaseMessaging fm = FirebaseMessaging.getInstance();
            fm.subscribeToTopic(TOPIC_ALL);
            if (isAdmin) {
                fm.subscribeToTopic(TOPIC_ADMIN);
            } else {
                fm.unsubscribeFromTopic(TOPIC_ADMIN);
            }
        } catch (Throwable ignored) {
        }
        syncInterestTopics(context);
    }

    public static void fetchAndRegisterCurrentToken(
            @NonNull Context context,
            @Nullable OkHttpClient httpClient,
            @NonNull String backendUrl,
            @Nullable FirebaseAuth auth,
            boolean isAdmin,
            boolean force
    ) {
        Context appCtx = context.getApplicationContext();
        syncTopics(appCtx, isAdmin);
        try {
            FirebaseMessaging.getInstance().getToken()
                    .addOnSuccessListener(token -> {
                        if (token == null || token.trim().isEmpty()) return;
                        saveFcmToken(appCtx, token);
                        registerTokenWithBackend(appCtx, httpClient, backendUrl, auth, token, isAdmin, force);
                    });
        } catch (Throwable ignored) {
        }
    }

    public static void registerTokenWithBackend(
            @NonNull Context context,
            @Nullable OkHttpClient httpClient,
            @NonNull String backendUrl,
            @Nullable FirebaseAuth auth,
            @Nullable String token,
            boolean isAdmin,
            boolean force
    ) {
        String cleanToken = token == null ? "" : token.trim();
        if (cleanToken.isEmpty() || backendUrl.trim().isEmpty()) return;

        Context appCtx = context.getApplicationContext();
        FirebaseUser user = auth != null ? auth.getCurrentUser() : null;
        String uid = user != null ? user.getUid() : "guest";
        String sig = cleanToken + "|" + uid + "|" + (isAdmin ? "1" : "0");

        if (!force && sig.equals(prefs(appCtx).getString(KEY_LAST_SYNCED_SIG, ""))) {
            return;
        }

        if (user != null) {
            user.getIdToken(false)
                    .addOnSuccessListener(res -> postTokenPayload(
                            appCtx, httpClient, backendUrl, cleanToken, uid, isAdmin, res.getToken(), sig))
                    .addOnFailureListener(e -> postTokenPayload(
                            appCtx, httpClient, backendUrl, cleanToken, uid, isAdmin, null, sig));
        } else {
            postTokenPayload(appCtx, httpClient, backendUrl, cleanToken, uid, isAdmin, null, sig);
        }
    }

    private static void postTokenPayload(
            @NonNull Context appCtx,
            @Nullable OkHttpClient httpClient,
            @NonNull String backendUrl,
            @NonNull String token,
            @NonNull String uid,
            boolean isAdmin,
            @Nullable String idToken,
            @NonNull String sig
    ) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "register_device");
            payload.put("fcm_token", token);
            payload.put("platform", "android");
            payload.put("is_admin", isAdmin);
            payload.put("uid", uid);
        } catch (JSONException e) {
            return;
        }

        OkHttpClient client = httpClient != null ? httpClient : new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build();

        Request.Builder rb = new Request.Builder()
                .url(backendUrl)
                .post(RequestBody.create(payload.toString(), JSON_MEDIA));
        if (idToken != null && !idToken.trim().isEmpty()) {
            rb.addHeader("Authorization", "Bearer " + idToken.trim());
        }

        client.newCall(rb.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                // تجاهل صامت حتى لا يزعج المستخدم عند ضعف الشبكة
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (ResponseBody ignored = response.body()) {
                    if (response.isSuccessful()) {
                        prefs(appCtx).edit().putString(KEY_LAST_SYNCED_SIG, sig).apply();
                    }
                }
            }
        });
    }

    public static void saveIncomingNotification(
            @NonNull Context context,
            @NonNull String notifId,
            @NonNull String title,
            @NonNull String body,
            @NonNull String type,
            @NonNull String screen,
            @NonNull String serviceId,
            @NonNull String category,
            boolean isAdminAlert
    ) {
        Context appCtx = context.getApplicationContext();
        SharedPreferences sp = prefs(appCtx);
        JSONArray existing = getSavedNotifications(appCtx);
        JSONArray updated = new JSONArray();

        String cleanId = notifId.trim().isEmpty() ? String.valueOf(System.currentTimeMillis()) : notifId.trim();
        boolean duplicate = false;

        try {
            for (int i = 0; i < existing.length(); i++) {
                JSONObject o = existing.optJSONObject(i);
                if (o != null && cleanId.equals(o.optString("id", ""))) {
                    duplicate = true;
                    break;
                }
            }

            JSONObject entry = new JSONObject();
            entry.put("id", cleanId);
            entry.put("title", title);
            entry.put("body", body);
            entry.put("type", type);
            entry.put("screen", screen);
            entry.put("service_id", serviceId);
            entry.put("category", category);
            entry.put("is_admin", isAdminAlert);
            entry.put("ts", System.currentTimeMillis());
            entry.put("read", false);
            updated.put(entry);

            for (int i = 0; i < existing.length() && updated.length() < MAX_HISTORY_ITEMS; i++) {
                JSONObject o = existing.optJSONObject(i);
                if (o == null) continue;
                if (cleanId.equals(o.optString("id", ""))) continue;
                updated.put(o);
            }

            int unread = sp.getInt(KEY_UNREAD_COUNT, 0);
            if (!duplicate) {
                unread = Math.min(99, unread + 1);
            }

            sp.edit()
                    .putString(KEY_NOTIF_HISTORY, updated.toString())
                    .putInt(KEY_UNREAD_COUNT, unread)
                    .apply();
        } catch (JSONException ignored) {
        }

        Intent updateIntent = new Intent(ACTION_NOTIF_UPDATED);
        updateIntent.setPackage(appCtx.getPackageName());
        appCtx.sendBroadcast(updateIntent);
    }

    @NonNull
    public static JSONArray getSavedNotifications(@NonNull Context context) {
        String raw = prefs(context).getString(KEY_NOTIF_HISTORY, "[]");
        if (raw == null || raw.trim().isEmpty()) return new JSONArray();
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    public static int getUnreadCount(@NonNull Context context) {
        return Math.max(0, prefs(context).getInt(KEY_UNREAD_COUNT, 0));
    }

    public static void markAllRead(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        SharedPreferences sp = prefs(appCtx);
        JSONArray existing = getSavedNotifications(appCtx);
        try {
            for (int i = 0; i < existing.length(); i++) {
                JSONObject o = existing.optJSONObject(i);
                if (o != null) o.put("read", true);
            }
        } catch (JSONException ignored) {
        }
        sp.edit()
                .putString(KEY_NOTIF_HISTORY, existing.toString())
                .putInt(KEY_UNREAD_COUNT, 0)
                .apply();

        Intent updateIntent = new Intent(ACTION_NOTIF_UPDATED);
        updateIntent.setPackage(appCtx.getPackageName());
        appCtx.sendBroadcast(updateIntent);
    }

    public static void clearHistory(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        prefs(appCtx).edit()
                .putString(KEY_NOTIF_HISTORY, "[]")
                .putInt(KEY_UNREAD_COUNT, 0)
                .apply();
        Intent updateIntent = new Intent(ACTION_NOTIF_UPDATED);
        updateIntent.setPackage(appCtx.getPackageName());
        appCtx.sendBroadcast(updateIntent);
    }

    public static void showNotification(
            @NonNull Context context,
            @NonNull String channelId,
            @NonNull String title,
            @NonNull String body,
            @NonNull String type,
            @NonNull String screen,
            @NonNull String serviceId,
            @NonNull String category,
            @NonNull String notifId
    ) {
        Context appCtx = context.getApplicationContext();
        createChannels(appCtx);
        if (!canPostNotifications(appCtx)) return;

        String targetChannel = CHANNEL_ADMIN.equals(channelId) ? CHANNEL_ADMIN : CHANNEL_GENERAL;
        String safeTitle = title.trim().isEmpty() ? "شبرامنت لايف" : title.trim();
        String safeBody = body.trim();
        String safeNotifId = notifId.trim().isEmpty() ? String.valueOf(System.currentTimeMillis()) : notifId.trim();
        int notifyIntId = (safeNotifId.hashCode() & 0x7fffffff);
        if (notifyIntId == 0) notifyIntId = 1001;

        Intent openIntent = new Intent(appCtx, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        openIntent.putExtra(EXTRA_NOTIF_ID, safeNotifId);
        openIntent.putExtra(EXTRA_NOTIF_TYPE, type);
        openIntent.putExtra(EXTRA_NOTIF_SCREEN, screen);
        openIntent.putExtra(EXTRA_SERVICE_ID, serviceId);
        openIntent.putExtra(EXTRA_CATEGORY, category);
        openIntent.putExtra(EXTRA_TITLE, safeTitle);
        openIntent.putExtra(EXTRA_BODY, safeBody);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                appCtx,
                notifyIntId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(appCtx, targetChannel)
                .setSmallIcon(R.drawable.ic_notif_shabramant)
                .setColor(Color.parseColor("#0F6E56"))
                .setContentTitle(safeTitle)
                .setContentText(safeBody)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(safeBody))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setNumber(Math.max(1, getUnreadCount(appCtx)))
                .setContentIntent(pendingIntent);

        try {
            NotificationManagerCompat.from(appCtx).notify(notifyIntId, builder.build());
        } catch (SecurityException ignored) {
        }
    }

    @NonNull
    public static String formatTime(long timestampMs) {
        if (timestampMs <= 0L) return "";
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM hh:mm a", Locale.US);
        sdf.setTimeZone(TimeZone.getDefault());
        return sdf.format(new Date(timestampMs));
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
