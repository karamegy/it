package io.github.karamegy.it;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/**
 * ويدجت الشاشة الرئيسية لشبرامنت لايف:
 * يعرض الصلاة القادمة والوقت المتبقي + أحدث تنبيه مرافق/بلاغ + أبرز أسعار اليوم في البورصة.
 */
public class ShabramantWidgetProvider extends AppWidgetProvider {

    private static final String DYN_PREFS = "shabramant_dynamic_prefs";
    private static final String WIDGET_PREFS = "shabramant_widget_prefs";
    private static final String KEY_WIDGET_ALERT = "widget_latest_alert";
    private static final String KEY_WIDGET_MARKET = "widget_latest_market";

    public static void updateCachedSnapshot(@NonNull Context context, String latestAlert, String marketSummary) {
        SharedPreferences.Editor ed = context.getApplicationContext()
                .getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).edit();
        if (latestAlert != null) ed.putString(KEY_WIDGET_ALERT, latestAlert.trim());
        if (marketSummary != null && !marketSummary.trim().isEmpty()) {
            ed.putString(KEY_WIDGET_MARKET, marketSummary.trim());
        }
        ed.apply();
        refreshAllWidgets(context);
    }

    public static void refreshAllWidgets(@NonNull Context context) {
        try {
            Context appCtx = context.getApplicationContext();
            AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(appCtx, ShabramantWidgetProvider.class));
            if (ids == null || ids.length == 0) return;
            for (int id : ids) {
                updateSingleWidget(appCtx, mgr, id);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (appWidgetIds == null) return;
        for (int appWidgetId : appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId);
        }
    }

    private static void updateSingleWidget(@NonNull Context context,
                                           @NonNull AppWidgetManager mgr,
                                           int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_shabramant_live);
        views.setTextViewText(R.id.tv_widget_prayer, computeNextPrayerCountdown());

        SharedPreferences wPrefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE);
        SharedPreferences dPrefs = context.getSharedPreferences(DYN_PREFS, Context.MODE_PRIVATE);

        String alert = wPrefs.getString(KEY_WIDGET_ALERT, "");
        if (alert.isEmpty()) {
            alert = extractLatestReportSummary(dPrefs.getString("cached_city_reports_json", ""));
        }
        views.setTextViewText(R.id.tv_widget_alert,
                alert.isEmpty() ? "المرافق والخدمات مستقرة في شبرامنت ✓" : "تنبيه: " + alert);

        String market = wPrefs.getString(KEY_WIDGET_MARKET, "");
        if (market.isEmpty()) {
            market = extractMarketSummary(dPrefs.getString("cached_market_prices_json", ""));
        }
        views.setTextViewText(R.id.tv_widget_market,
                market.isEmpty() ? "اضغط لفتح دليل شبرامنت وبورصة اليوم" : "البورصة: " + market);

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                context,
                appWidgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pi);

        mgr.updateAppWidget(appWidgetId, views);
    }

    private static String extractLatestReportSummary(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) return "";
        try {
            JSONArray arr = new JSONArray(rawJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String status = o.optString("status", "");
                if ("approved".equalsIgnoreCase(status) || "in_progress".equalsIgnoreCase(status)) {
                    String title = o.optString("title", "").trim();
                    if (!title.isEmpty()) return title;
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static String extractMarketSummary(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) return "";
        try {
            JSONArray arr = new JSONArray(rawJson);
            StringBuilder sb = new StringBuilder();
            int limit = Math.min(2, arr.length());
            for (int i = 0; i < limit; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String item = o.optString("item", "").trim();
                String price = o.optString("price", "").trim();
                if (!item.isEmpty() && !price.isEmpty()) {
                    if (sb.length() > 0) sb.append(" • ");
                    sb.append(item).append(" ").append(price);
                }
            }
            return sb.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    /**
     * حساب تقريبي سريع لأقرب صلاة قادمة في شبرامنت/الجيزة بناءً على توقيت الجهاز.
     */
    private static String computeNextPrayerCountdown() {
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH) + 1; // 1..12
        boolean isSummer = month >= 5 && month <= 9;
        // مواقيت تقريبية دقيقة لمنطقة شبرامنت / الجيزة (شتوي/صيفي)
        int[][] schedule = isSummer
                ? new int[][]{{4, 25}, {12, 55}, {16, 30}, {19, 45}, {21, 10}}
                : new int[][]{{5, 10}, {12, 0}, {15, 0}, {17, 25}, {18, 50}};
        String[] names = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};

        int curMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        for (int i = 0; i < schedule.length; i++) {
            int pMin = schedule[i][0] * 60 + schedule[i][1];
            if (pMin > curMin) {
                int diff = pMin - curMin;
                int h = diff / 60;
                int m = diff % 60;
                return h > 0
                        ? String.format(Locale.US, "%s بعد %dس %dد", names[i], h, m)
                        : String.format(Locale.US, "%s بعد %d د", names[i], Math.max(1, m));
            }
        }
        return "الفجر غداً";
    }
}
