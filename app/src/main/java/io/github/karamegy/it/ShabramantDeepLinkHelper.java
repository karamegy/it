package io.github.karamegy.it;

import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * وحدة مستخرجة من MainActivity لمعالجة الروابط العميقة (App Links / Custom Scheme)
 * واستنتاج شاشة الإشعارات بأمان مع دعم معاملي ?id= و ?shop= من share.html.
 */
public final class ShabramantDeepLinkHelper {

    public static final class ParsedLink {
        public final boolean valid;
        public final String serviceId;
        public final String reportId;
        public final String category;

        public ParsedLink(boolean valid, @NonNull String serviceId,
                          @NonNull String reportId, @NonNull String category) {
            this.valid = valid;
            this.serviceId = serviceId;
            this.reportId = reportId;
            this.category = category;
        }
    }

    private ShabramantDeepLinkHelper() {}

    @NonNull
    public static ParsedLink parseDeepLinkUri(@Nullable Uri data) {
        if (data == null) return new ParsedLink(false, "", "", "");
        String scheme = data.getScheme() == null ? "" : data.getScheme().toLowerCase(Locale.ROOT);
        String host = data.getHost() == null ? "" : data.getHost().toLowerCase(Locale.ROOT);
        String path = data.getPath() == null ? "" : data.getPath();

        boolean isWebAppLink = ("https".equals(scheme) || "http".equals(scheme))
                && "karamegy.github.io".equals(host)
                && (path.startsWith("/it/share") || path.startsWith("/it/s"));
        boolean isCustomScheme = "shabramantlive".equals(scheme);
        if (!isWebAppLink && !isCustomScheme) {
            return new ParsedLink(false, "", "", "");
        }

        String serviceId = data.getQueryParameter("id");
        if (serviceId == null || serviceId.trim().isEmpty()) {
            serviceId = data.getQueryParameter("shop");
        }
        String reportId = data.getQueryParameter("report");
        String category = data.getQueryParameter("category");

        serviceId = serviceId == null ? "" : serviceId.trim();
        reportId = reportId == null ? "" : reportId.trim();
        category = category == null ? "" : category.trim();

        if (serviceId.isEmpty() && reportId.isEmpty()) {
            List<String> segs = data.getPathSegments();
            if (isWebAppLink && segs != null && segs.size() >= 3 && "s".equals(segs.get(1))) {
                serviceId = segs.get(2);
            } else if (isCustomScheme && segs != null && !segs.isEmpty()) {
                if ("report".equals(host)) {
                    reportId = segs.get(0);
                } else if ("service".equals(host) || "business".equals(host)) {
                    serviceId = segs.get(0);
                } else if ("category".equals(host)) {
                    category = segs.get(0);
                }
            }
        }
        return new ParsedLink(true, serviceId, reportId, category);
    }

    @NonNull
    public static String inferScreenFromNotificationType(@NonNull String type) {
        if (type.startsWith("admin") || "new_business".equals(type) || "pending_review".equals(type)) {
            return "admin_pending";
        }
        if ("citizen_report".equals(type) || "report".equals(type)) {
            return "admin_reports";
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
        if ("karam_ai".equals(type)) {
            return "karam_ai";
        }
        return "home";
    }

    @NonNull
    public static String readIntentExtra(@NonNull Bundle extras, @NonNull String... keys) {
        for (String key : keys) {
            if (key == null || !extras.containsKey(key)) continue;
            Object raw = extras.get(key);
            if (raw == null) continue;
            String val = String.valueOf(raw).trim();
            if (!val.isEmpty() && !"null".equalsIgnoreCase(val)) {
                return val;
            }
        }
        return "";
    }
}
