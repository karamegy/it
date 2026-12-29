package io.github.karamegy.it;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.gms.maps.model.LatLng;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public final class ShabramantModelsAndUtils {

    public static final LatLng SHABRAMANT_CENTER = new LatLng(29.945, 31.186);
    public static final String KEY_FAVORITES = "favorite_service_ids";
    public static final String KEY_FAVORITE_PLACES_JSON = "favorite_places_json";
    private static final String PRODUCT_IMAGES_PREFS = "shabramant_product_images_cache";
    private static final String COL_PRODUCT_IMAGES = "service_product_images";

    private ShabramantModelsAndUtils() {
    }

    public static final class ProductEntry {
        public final String name;
        public final String price;
        public final String unit;
        public final String imageUrl;

        public ProductEntry(String name, String price, String unit) {
            this(name, price, unit, "");
        }

        public ProductEntry(String name, String price, String unit, String imageUrl) {
            this.name = name == null ? "" : name.trim();
            this.price = price == null ? "" : price.trim();
            this.unit = unit == null ? "" : unit.trim();
            this.imageUrl = imageUrl == null ? "" : imageUrl.trim();
        }

        public String formattedPriceTag() {
            StringBuilder rhs = new StringBuilder();
            if (!price.isEmpty()) rhs.append(price);
            if (!unit.isEmpty()) {
                if (rhs.length() > 0) rhs.append(" ");
                rhs.append(unit);
            }
            return rhs.toString();
        }

        public String toDisplayLine() {
            String rhs = formattedPriceTag();
            if (rhs.isEmpty()) return name;
            return name + " - " + rhs;
        }
    }

    public static final class ServiceItem {
        public final String id;
        public final String ownerUid;
        public final String name;
        public final String category;
        public final String phone;
        public final String whatsapp;
        public final String address;
        public final String description;
        public final String workingHours;
        public final List<ProductEntry> products;
        public final boolean delivery;
        public final Boolean isOpen;
        public final boolean verified;
        public final String status;
        public final String rejectionReason;
        public final String logoUrl;
        public final String coverUrl;
        public final LatLng position;
        public final String source;
        public final double rating;
        public final String mapsUrl;
        public final String cardTheme;

        public ServiceItem(String id, String ownerUid, String name, String category,
                           String phone, String whatsapp, String address, String description,
                           String workingHours, List<ProductEntry> products, boolean delivery,
                           Boolean isOpen, boolean verified, String status, String rejectionReason,
                           String logoUrl, String coverUrl, LatLng position, String source,
                           double rating, String mapsUrl) {
            this(id, ownerUid, name, category, phone, whatsapp, address, description,
                    workingHours, products, delivery, isOpen, verified, status, rejectionReason,
                    logoUrl, coverUrl, position, source, rating, mapsUrl, ShabramantCardThemes.THEME_STANDARD);
        }

        public ServiceItem(String id, String ownerUid, String name, String category,
                           String phone, String whatsapp, String address, String description,
                           String workingHours, List<ProductEntry> products, boolean delivery,
                           Boolean isOpen, boolean verified, String status, String rejectionReason,
                           String logoUrl, String coverUrl, LatLng position, String source,
                           double rating, String mapsUrl, String cardTheme) {
            this.id = id == null ? "" : id;
            this.ownerUid = ownerUid == null ? "" : ownerUid;
            this.name = name == null ? "" : name;
            this.category = category == null ? "" : category;
            this.phone = phone == null ? "" : phone;
            this.whatsapp = whatsapp == null ? "" : whatsapp;
            this.address = address == null ? "" : address;
            this.description = description == null ? "" : description;
            this.workingHours = workingHours == null ? "" : workingHours;
            this.products = products == null ? new ArrayList<>() : products;
            this.delivery = delivery;
            this.isOpen = isOpen;
            this.verified = verified;
            this.status = status == null || status.isEmpty() ? "approved" : status;
            this.rejectionReason = rejectionReason == null ? "" : rejectionReason;
            this.logoUrl = logoUrl == null ? "" : logoUrl;
            this.coverUrl = coverUrl == null ? "" : coverUrl;
            this.position = position;
            this.source = source == null ? "firestore" : source;
            this.rating = rating;
            this.mapsUrl = mapsUrl == null ? "" : mapsUrl;
            this.cardTheme = ShabramantCardThemes.normalizeKey(cardTheme);
        }
    }

    public interface BackendCallback {
        void onSuccess(JSONObject json);
        void onError(String message);
    }

    // ==================== تحليل بيانات Firestore والسيرفر ====================

    public static ServiceItem parseBusinessDoc(QueryDocumentSnapshot doc, String defaultStatus) {
        String name = doc.getString("name");
        if (name == null || name.trim().isEmpty()) return null;

        String ownerUid = firstNonEmpty(doc.getString("ownerUid"), doc.getString("uid"));
        String cat = doc.getString("category");
        String phone = doc.getString("phone");
        String whatsapp = firstNonEmpty(doc.getString("whatsapp"), doc.getString("whatsApp"));
        String address = doc.getString("address");
        String description = doc.getString("description");
        String workingHours = firstNonEmpty(
                doc.getString("hours"), doc.getString("workingHours"), doc.getString("working_hours"));
        List<ProductEntry> products = parseProductsObject(doc.get("products"));
        boolean delivery = Boolean.TRUE.equals(doc.getBoolean("hasDelivery"))
                || Boolean.TRUE.equals(doc.getBoolean("delivery"));
        Boolean isOpen = doc.getBoolean("isOpen");
        boolean verified = Boolean.TRUE.equals(doc.getBoolean("verified"));
        String status = firstNonEmpty(doc.getString("status"), defaultStatus);
        String rejectionReason = firstNonEmpty(
                doc.getString("rejectReason"),
                doc.getString("rejectionReason"),
                doc.getString("rejection_reason"),
                doc.getString("reason"));
        String logoUrl = firstNonEmpty(doc.getString("logoUrl"), doc.getString("logo_url"));
        String coverUrl = firstNonEmpty(doc.getString("coverUrl"), doc.getString("cover_url"));
        Double lat = getDoubleSafe(doc, "lat");
        Double lng = getDoubleSafe(doc, "lng");
        LatLng pos = (lat != null && lng != null && isFiniteCompat(lat) && isFiniteCompat(lng))
                ? new LatLng(lat, lng) : null;
        Double ratingObj = getDoubleSafe(doc, "rating");
        double rating = (ratingObj != null && isFiniteCompat(ratingObj)) ? ratingObj : 0.0;
        String mapsUrl = firstNonEmpty(doc.getString("mapsUrl"), doc.getString("maps_url"));
        String extraTheme = "";
        Object extraRaw = doc.get("extra");
        if (extraRaw instanceof Map) {
            Object t = ((Map<?, ?>) extraRaw).get("cardTheme");
            if (t == null) t = ((Map<?, ?>) extraRaw).get("card_theme");
            if (t != null) extraTheme = String.valueOf(t);
        }
        String cardTheme = ShabramantCardThemes.normalizeKey(firstNonEmpty(
                doc.getString("cardTheme"), doc.getString("card_theme"), extraTheme));

        return new ServiceItem(
                doc.getId(), ownerUid, name.trim(), cat, phone, whatsapp, address,
                description, workingHours, products, delivery, isOpen, verified,
                status, rejectionReason, logoUrl, coverUrl, pos, "firestore", rating, mapsUrl, cardTheme);
    }

    public static List<ServiceItem> parsePlacesArray(JSONArray arr) {
        List<ServiceItem> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            String name = optCleanString(obj, "name");
            if (name.isEmpty()) continue;

            String id = firstNonEmpty(optCleanString(obj, "id"), "dir_" + name.hashCode());
            String ownerUid = firstNonEmpty(optCleanString(obj, "ownerUid"), optCleanString(obj, "uid"));
            String category = optCleanString(obj, "category");
            String phone = optCleanString(obj, "phone");
            String whatsapp = firstNonEmpty(optCleanString(obj, "whatsapp"), optCleanString(obj, "whatsApp"));
            String address = optCleanString(obj, "address");
            String description = optCleanString(obj, "description");
            String workingHours = firstNonEmpty(
                    optCleanString(obj, "hours"),
                    optCleanString(obj, "workingHours"),
                    optCleanString(obj, "working_hours"));
            List<ProductEntry> products = parseProductsObject(obj.opt("products"));
            boolean delivery = obj.optBoolean("hasDelivery", obj.optBoolean("delivery", false));
            boolean verified = obj.optBoolean("verified", false);
            String status = firstNonEmpty(optCleanString(obj, "status"), "approved");
            String rejectionReason = firstNonEmpty(
                    optCleanString(obj, "rejectReason"),
                    optCleanString(obj, "rejectionReason"),
                    optCleanString(obj, "rejection_reason"),
                    optCleanString(obj, "reason"));
            String logoUrl = firstNonEmpty(optCleanString(obj, "logoUrl"), optCleanString(obj, "logo_url"));
            String coverUrl = firstNonEmpty(optCleanString(obj, "coverUrl"), optCleanString(obj, "cover_url"));
            String source = firstNonEmpty(optCleanString(obj, "source"), "firestore");
            String mapsUrl = firstNonEmpty(optCleanString(obj, "mapsUrl"), optCleanString(obj, "maps_url"));
            JSONObject extraObj = obj.optJSONObject("extra");
            String extraTheme = extraObj != null
                    ? firstNonEmpty(optCleanString(extraObj, "cardTheme"), optCleanString(extraObj, "card_theme"))
                    : "";
            String cardTheme = ShabramantCardThemes.normalizeKey(firstNonEmpty(
                    optCleanString(obj, "cardTheme"), optCleanString(obj, "card_theme"), extraTheme));
            Boolean isOpen = obj.isNull("isOpen") ? null : obj.optBoolean("isOpen");
            double rating = obj.optDouble("rating", 0.0);
            if (!isFiniteCompat(rating)) rating = 0.0;

            LatLng pos = null;
            if (!obj.isNull("lat") && !obj.isNull("lng")) {
                double lat = obj.optDouble("lat");
                double lng = obj.optDouble("lng");
                if (isFiniteCompat(lat) && isFiniteCompat(lng)) {
                    pos = new LatLng(lat, lng);
                }
            }

            out.add(new ServiceItem(id, ownerUid, name, category, phone, whatsapp, address,
                    description, workingHours, products, delivery, isOpen, verified, status,
                    rejectionReason, logoUrl, coverUrl, pos, source, rating, mapsUrl, cardTheme));
        }
        return out;
    }

    public static List<ProductEntry> parseProductsObject(Object raw) {
        List<ProductEntry> list = new ArrayList<>();
        if (raw == null || raw == JSONObject.NULL) return list;

        if (raw instanceof JSONArray) {
            JSONArray arr = (JSONArray) raw;
            for (int i = 0; i < arr.length(); i++) {
                Object entry = arr.opt(i);
                if (entry instanceof JSONObject) {
                    JSONObject o = (JSONObject) entry;
                    String pName = firstNonEmpty(optCleanString(o, "name"), optCleanString(o, "title"));
                    String pPrice = o.isNull("price") ? "" : formatPriceValue(o.opt("price"));
                    String pUnit = optCleanString(o, "unit");
                    String pImg = firstNonEmpty(
                            optCleanString(o, "imageUrl"),
                            optCleanString(o, "image_url"),
                            optCleanString(o, "image"));
                    if (!pName.isEmpty()) list.add(new ProductEntry(pName, pPrice, pUnit, pImg));
                } else if (entry instanceof String) {
                    addProductLine(list, (String) entry);
                }
            }
        } else if (raw instanceof List) {
            List<?> rawList = (List<?>) raw;
            for (Object entry : rawList) {
                if (entry instanceof Map) {
                    Map<?, ?> map = (Map<?, ?>) entry;
                    Object n = map.containsKey("name") ? map.get("name") : map.get("title");
                    Object p = map.get("price");
                    Object u = map.get("unit");
                    Object imgObj = map.containsKey("imageUrl") ? map.get("imageUrl")
                            : (map.containsKey("image_url") ? map.get("image_url") : map.get("image"));
                    String pName = n == null ? "" : String.valueOf(n).trim();
                    String pPrice = formatPriceValue(p);
                    String pUnit = u == null ? "" : String.valueOf(u).trim();
                    String pImg = imgObj == null ? "" : String.valueOf(imgObj).trim();
                    if ("null".equalsIgnoreCase(pImg)) pImg = "";
                    if (!pName.isEmpty()) list.add(new ProductEntry(pName, pPrice, pUnit, pImg));
                } else if (entry != null) {
                    addProductLine(list, String.valueOf(entry));
                }
            }
        } else if (raw instanceof String) {
            String[] lines = ((String) raw).split("\\r?\\n");
            for (String line : lines) {
                addProductLine(list, line);
            }
        }
        return list;
    }

    public interface ProductImageMapCallback {
        void onLoaded(@NonNull Map<String, String> imageMap);
    }

    public static String normalizeProductKey(String productName) {
        return productName == null ? "" : productName.trim().toLowerCase(Locale.ROOT);
    }

    public static void saveProductImagesLocally(@NonNull Context ctx,
                                                @NonNull String serviceId,
                                                @NonNull List<ProductEntry> items) {
        if (serviceId.trim().isEmpty()) return;
        JSONObject obj = new JSONObject();
        for (ProductEntry p : items) {
            String k = normalizeProductKey(p.name);
            if (!k.isEmpty() && !p.imageUrl.isEmpty()) {
                try { obj.put(k, p.imageUrl); } catch (JSONException ignored) {}
            }
        }
        ctx.getApplicationContext()
                .getSharedPreferences(PRODUCT_IMAGES_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString("svc_" + serviceId.trim(), obj.toString())
                .apply();
    }

    public static Map<String, String> readLocalProductImages(@NonNull Context ctx, @NonNull String serviceId) {
        Map<String, String> map = new HashMap<>();
        if (serviceId.trim().isEmpty()) return map;
        String raw = ctx.getApplicationContext()
                .getSharedPreferences(PRODUCT_IMAGES_PREFS, Context.MODE_PRIVATE)
                .getString("svc_" + serviceId.trim(), "");
        if (raw.isEmpty()) return map;
        try {
            JSONObject obj = new JSONObject(raw);
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.optString(i, "");
                    String v = obj.optString(k, "").trim();
                    if (!k.isEmpty() && !v.isEmpty()) map.put(k, v);
                }
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    public static String resolveProductImageUrl(@NonNull ProductEntry p, Map<String, String> fallbackMap) {
        if (p != null && !p.imageUrl.isEmpty()) return p.imageUrl;
        if (p == null || fallbackMap == null || fallbackMap.isEmpty()) return "";
        String url = fallbackMap.get(normalizeProductKey(p.name));
        return url == null ? "" : url.trim();
    }

    public static void syncProductImagesToCloud(@NonNull Context ctx,
                                                @NonNull String serviceId,
                                                @NonNull List<ProductEntry> items) {
        if (serviceId.trim().isEmpty()) return;
        saveProductImagesLocally(ctx, serviceId, items);
        Map<String, String> imgMap = new HashMap<>();
        for (ProductEntry p : items) {
            String k = normalizeProductKey(p.name);
            if (!k.isEmpty() && !p.imageUrl.isEmpty()) {
                imgMap.put(k, p.imageUrl);
            }
        }
        try {
            Map<String, Object> doc = new HashMap<>();
            doc.put("images", imgMap);
            doc.put("updatedAtMs", System.currentTimeMillis());
            FirebaseFirestore.getInstance()
                    .collection(COL_PRODUCT_IMAGES)
                    .document(serviceId.trim())
                    .set(doc);
        } catch (Throwable ignored) {
        }
    }

    public static void fetchProductImagesFromCloud(@NonNull Context ctx,
                                                   @NonNull String serviceId,
                                                   @NonNull ProductImageMapCallback cb) {
        if (serviceId.trim().isEmpty()) return;
        try {
            FirebaseFirestore.getInstance()
                    .collection(COL_PRODUCT_IMAGES)
                    .document(serviceId.trim())
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (doc == null || !doc.exists()) return;
                        Object raw = doc.get("images");
                        if (!(raw instanceof Map)) return;
                        Map<?, ?> rawMap = (Map<?, ?>) raw;
                        Map<String, String> parsed = new HashMap<>();
                        JSONObject localJson = new JSONObject();
                        for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                            String k = entry.getKey() == null ? "" : String.valueOf(entry.getKey()).trim();
                            String v = entry.getValue() == null ? "" : String.valueOf(entry.getValue()).trim();
                            if (!k.isEmpty() && !v.isEmpty()) {
                                parsed.put(k, v);
                                try { localJson.put(k, v); } catch (JSONException ignored) {}
                            }
                        }
                        ctx.getApplicationContext()
                                .getSharedPreferences(PRODUCT_IMAGES_PREFS, Context.MODE_PRIVATE)
                                .edit()
                                .putString("svc_" + serviceId.trim(), localJson.toString())
                                .apply();
                        cb.onLoaded(parsed);
                    })
                    .addOnFailureListener(e -> {
                        // استمرار صامت بالصور المحلية والمباشرة
                    });
        } catch (Throwable ignored) {
        }
    }

    public static String formatPriceValue(Object p) {
        if (p == null || p == JSONObject.NULL) return "";
        if (p instanceof Number) {
            double d = ((Number) p).doubleValue();
            if (!isFiniteCompat(d)) return "";
            if (Math.floor(d) == d && Math.abs(d) < 1e15) {
                return String.valueOf((long) d);
            }
            return String.format(Locale.US, "%.2f", d)
                    .replaceAll("0+$", "")
                    .replaceAll("\\.$", "");
        }
        String s = String.valueOf(p).trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    public static void addProductLine(List<ProductEntry> list, String line) {
        if (line == null) return;
        String trimmed = line.trim();
        if (trimmed.isEmpty()) return;
        int idx = trimmed.lastIndexOf(" - ");
        if (idx == -1) idx = trimmed.lastIndexOf(':');
        if (idx == -1) idx = trimmed.lastIndexOf('-');
        if (idx > 0 && idx < trimmed.length() - 1) {
            int sepLen = trimmed.startsWith(" - ", idx) ? 3 : 1;
            list.add(new ProductEntry(trimmed.substring(0, idx), trimmed.substring(idx + sepLen), ""));
        } else {
            list.add(new ProductEntry(trimmed, "", ""));
        }
    }

    // ==================== المفضلة المحفوظة أوفلاين ====================

    public static void loadSavedFavorites(SharedPreferences prefs,
                                          Set<String> favoriteIds,
                                          Map<String, ServiceItem> savedFavoriteItems) {
        favoriteIds.clear();
        favoriteIds.addAll(prefs.getStringSet(KEY_FAVORITES, Collections.emptySet()));
        savedFavoriteItems.clear();
        String rawJson = prefs.getString(KEY_FAVORITE_PLACES_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(rawJson);
            for (ServiceItem item : parsePlacesArray(arr)) {
                savedFavoriteItems.put(item.id, item);
                favoriteIds.add(item.id);
            }
        } catch (JSONException ignored) {
        }
    }

    public static void persistFavorites(SharedPreferences prefs,
                                        Set<String> favoriteIds,
                                        Map<String, ServiceItem> savedFavoriteItems) {
        JSONArray arr = new JSONArray();
        for (ServiceItem item : savedFavoriteItems.values()) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", item.id);
                obj.put("ownerUid", item.ownerUid);
                obj.put("name", item.name);
                obj.put("category", item.category);
                obj.put("phone", item.phone);
                obj.put("whatsapp", item.whatsapp);
                obj.put("address", item.address);
                obj.put("description", item.description);
                obj.put("hours", item.workingHours);
                obj.put("hasDelivery", item.delivery);
                obj.put("verified", item.verified);
                obj.put("status", item.status);
                obj.put("rejectReason", item.rejectionReason);
                obj.put("logoUrl", item.logoUrl);
                obj.put("coverUrl", item.coverUrl);
                obj.put("source", item.source);
                obj.put("rating", item.rating);
                obj.put("mapsUrl", item.mapsUrl);
                JSONArray pArr = new JSONArray();
                for (ProductEntry p : item.products) {
                    JSONObject pObj = new JSONObject();
                    pObj.put("name", p.name);
                    pObj.put("price", p.price);
                    pObj.put("unit", p.unit);
                    if (!p.imageUrl.isEmpty()) pObj.put("imageUrl", p.imageUrl);
                    pArr.put(pObj);
                }
                obj.put("products", pArr);
                if (item.isOpen != null) obj.put("isOpen", item.isOpen);
                if (item.position != null) {
                    obj.put("lat", item.position.latitude);
                    obj.put("lng", item.position.longitude);
                }
                arr.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit()
                .putStringSet(KEY_FAVORITES, new HashSet<>(favoriteIds))
                .putString(KEY_FAVORITE_PLACES_JSON, arr.toString())
                .apply();
    }

    // ==================== الاتصال والواتساب والمشاركة والاتجاهات ====================

    public static void dialNumber(Context context, String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            toast(context, "رقم الاتصال غير متاح حالياً");
            return;
        }
        try {
            context.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.trim())));
        } catch (ActivityNotFoundException e) {
            toast(context, "لا يوجد تطبيق اتصال على هذا الجهاز");
        }
    }

    public static void openWhatsApp(Context context, String rawPhone, String bizName, String appName) {
        String digits = normalizeEgyptianPhoneForWhatsApp(rawPhone);
        if (digits.isEmpty()) {
            toast(context, "لا يوجد رقم واتساب صالح لهذا النشاط");
            return;
        }
        String safeAppName = (appName == null || appName.trim().isEmpty()) ? "شبرامنت لايف" : appName.trim();
        String text = "السلام عليكم، بخصوص " + bizName + " (من تطبيق " + safeAppName + ")";
        String encoded;
        try {
            encoded = URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            encoded = "";
        }
        String url = "https://wa.me/" + digits + (encoded.isEmpty() ? "" : "?text=" + encoded);
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast(context, "تعذر فتح واتساب على هذا الجهاز");
        }
    }

    public static void shareBusiness(Context context, ServiceItem item, String categoryLabel, String appName) {
        String safeAppName = (appName == null || appName.trim().isEmpty()) ? "شبرامنت لايف" : appName.trim();
        StringBuilder sb = new StringBuilder();
        sb.append(item.name).append(" (").append(categoryLabel).append(")\n");
        if (!item.address.isEmpty()) sb.append("العنوان: ").append(item.address).append("\n");
        if (!item.workingHours.isEmpty()) sb.append("المواعيد: ").append(item.workingHours).append("\n");
        if (!item.phone.isEmpty()) sb.append("الهاتف: ").append(item.phone).append("\n");
        if (item.position != null) {
            sb.append("الموقع: https://maps.google.com/?q=")
                    .append(item.position.latitude).append(",").append(item.position.longitude).append("\n");
        } else if (!item.mapsUrl.isEmpty()) {
            sb.append("الموقع: ").append(item.mapsUrl).append("\n");
        }
        if (!item.id.isEmpty() && !item.id.startsWith("dir_") && !item.id.startsWith("ad_")) {
            try {
                String deepLink = "https://karamegy.github.io/it/share.html?id="
                        + URLEncoder.encode(item.id, "UTF-8")
                        + "&name=" + URLEncoder.encode(item.name, "UTF-8");
                sb.append("افتح داخل التطبيق: ").append(deepLink).append("\n");
            } catch (UnsupportedEncodingException ignored) {
            }
        }
        sb.append("\nعبر تطبيق ").append(safeAppName);

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, sb.toString().trim());
        try {
            context.startActivity(Intent.createChooser(sendIntent, "مشاركة " + item.name));
        } catch (ActivityNotFoundException e) {
            toast(context, "تعذر فتح قائمة المشاركة");
        }
    }

    public static void shareReport(Context context, @NonNull ShabramantDynamicHelper.SectionItem report, String appName) {
        String safeAppName = (appName == null || appName.trim().isEmpty()) ? "شبرامنت لايف" : appName.trim();
        StringBuilder sb = new StringBuilder();
        sb.append(report.bestHeading())
                .append(" (").append(ShabramantDynamicHelper.reportStatusLabelAr(report.status)).append(")\n");
        if (!report.type.isEmpty()) sb.append("النوع: ").append(report.type).append("\n");
        if (!report.bestContent().isEmpty()) sb.append(report.bestContent()).append("\n");
        if (!report.bestLocation().isEmpty()) sb.append("الموقع: ").append(report.bestLocation()).append("\n");
        if (report.hasLocation()) {
            sb.append("الخريطة: https://maps.google.com/?q=")
                    .append(report.lat).append(",").append(report.lng).append("\n");
        }
        if (!report.id.isEmpty()) {
            try {
                String deepLink = "https://karamegy.github.io/it/share.html?report="
                        + URLEncoder.encode(report.id, "UTF-8")
                        + "&name=" + URLEncoder.encode(report.bestHeading(), "UTF-8");
                sb.append("التفاصيل داخل التطبيق: ").append(deepLink).append("\n");
            } catch (UnsupportedEncodingException ignored) {
            }
        }
        sb.append("\nعبر تطبيق ").append(safeAppName);

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, sb.toString().trim());
        try {
            context.startActivity(Intent.createChooser(sendIntent, "مشاركة البلاغ"));
        } catch (ActivityNotFoundException e) {
            toast(context, "تعذر فتح قائمة المشاركة");
        }
    }

    public static void openDirections(Context context, ServiceItem item) {
        try {
            if (item.position != null) {
                Uri navUri = Uri.parse("google.navigation:q=" + item.position.latitude + "," + item.position.longitude);
                Intent mapIntent = new Intent(Intent.ACTION_VIEW, navUri);
                mapIntent.setPackage("com.google.android.apps.maps");
                if (mapIntent.resolveActivity(context.getPackageManager()) != null) {
                    context.startActivity(mapIntent);
                } else {
                    context.startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/maps/dir/?api=1&destination="
                                    + item.position.latitude + "," + item.position.longitude)));
                }
            } else if (!item.mapsUrl.isEmpty()) {
                context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(item.mapsUrl)));
            }
        } catch (ActivityNotFoundException e) {
            toast(context, "لا يوجد تطبيق خرائط أو متصفح لفتح الاتجاهات");
        }
    }

    public static void openReportDirections(Context context, @NonNull ShabramantDynamicHelper.SectionItem report) {
        if (!report.hasLocation()) return;
        try {
            Uri navUri = Uri.parse("google.navigation:q=" + report.lat + "," + report.lng);
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, navUri);
            mapIntent.setPackage("com.google.android.apps.maps");
            if (mapIntent.resolveActivity(context.getPackageManager()) != null) {
                context.startActivity(mapIntent);
            } else {
                context.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/dir/?api=1&destination="
                                + report.lat + "," + report.lng)));
            }
        } catch (ActivityNotFoundException e) {
            toast(context, "لا يوجد تطبيق خرائط أو متصفح لفتح الاتجاهات");
        }
    }

    public static void copyToClipboard(Context context, String label, String text) {
        if (text == null || text.trim().isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text.trim()));
            toast(context, "تم نسخ " + label);
        }
    }

    public static String normalizeEgyptianPhoneForWhatsApp(String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return "";
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.startsWith("0") && digits.length() == 11) {
            digits = "2" + digits;
        } else if (digits.startsWith("1") && digits.length() == 10) {
            digits = "20" + digits;
        }
        return digits;
    }

    // ==================== مواقيت الصلاة (حساب محلي بدون إنترنت) ====================

    public static void showPrayerTimesDialog(Context context) {
        Calendar cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        double lat = SHABRAMANT_CENTER.latitude;
        double lng = SHABRAMANT_CENTER.longitude;
        double tz = TimeZone.getDefault().getOffset(cal.getTimeInMillis()) / 3600000.0;

        int y = year, m = month;
        if (m <= 2) {
            y -= 1;
            m += 12;
        }
        int a = y / 100;
        int b = 2 - a + (a / 4);
        double jd = Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + day + b - 1524.5;
        double d = jd - 2451545.0;

        double g = fixAngle(357.529 + 0.98560028 * d);
        double q = fixAngle(280.459 + 0.98564736 * d);
        double l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2 * g));
        double e = 23.439 - 0.00000036 * d;

        double ra = Math.toDegrees(Math.atan2(cosDeg(e) * sinDeg(l), cosDeg(l))) / 15.0;
        ra = fixHour(ra);
        double eqT = q / 15.0 - ra;
        while (eqT > 12) eqT -= 24;
        while (eqT < -12) eqT += 24;

        double decl = Math.toDegrees(Math.asin(sinDeg(e) * sinDeg(l)));
        double dhuhr = 12.0 + tz - (lng / 15.0) - eqT;

        double fajr = dhuhr - hourAngle(lat, decl, -19.5);
        double sunrise = dhuhr - hourAngle(lat, decl, -0.833);
        double asrAlt = Math.toDegrees(Math.atan(1.0 / (1.0 + Math.tan(Math.toRadians(Math.abs(lat - decl))))));
        double asr = dhuhr + hourAngle(lat, decl, asrAlt);
        double maghrib = dhuhr + hourAngle(lat, decl, -0.833);
        double isha = dhuhr + hourAngle(lat, decl, -17.5);

        String message = "الفجر: " + formatHour(fajr)
                + "\nالشروق: " + formatHour(sunrise)
                + "\nالظهر: " + formatHour(dhuhr)
                + "\nالعصر: " + formatHour(asr)
                + "\nالمغرب: " + formatHour(maghrib)
                + "\nالعشاء: " + formatHour(isha)
                + "\n\n(مواقيت تقديرية حسب إحداثيات شبرامنت)";
        showSimpleDialog(context, "مواقيت الصلاة اليوم", message);
    }

    private static double hourAngle(double lat, double decl, double sunAlt) {
        double cosHa = (sinDeg(sunAlt) - sinDeg(lat) * sinDeg(decl)) / (cosDeg(lat) * cosDeg(decl));
        cosHa = Math.max(-1.0, Math.min(1.0, cosHa));
        return Math.toDegrees(Math.acos(cosHa)) / 15.0;
    }

    private static double sinDeg(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double cosDeg(double deg) { return Math.cos(Math.toRadians(deg)); }
    private static double fixAngle(double a) { return a - 360.0 * Math.floor(a / 360.0); }
    private static double fixHour(double h) { return h - 24.0 * Math.floor(h / 24.0); }

    private static String formatHour(double hours) {
        double normalized = fixHour(hours + 0.5 / 60.0);
        int h24 = (int) normalized;
        int min = (int) ((normalized - h24) * 60.0);
        if (min >= 60) {
            min = 0;
            h24 = (h24 + 1) % 24;
        }
        String period = h24 >= 12 ? "م" : "ص";
        int h12 = h24 % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.US, "%d:%02d %s", h12, min, period);
    }

    // ==================== أدوات النصوص والألوان والواجهة ====================

    public static String statusLabelAr(String status) {
        if ("pending".equals(status)) return "قيد المراجعة";
        if ("approved".equals(status)) return "المعتمدة";
        if ("rejected".equals(status)) return "المرفوضة";
        if ("suspended".equals(status)) return "الموقوفة";
        if ("all".equals(status)) return "الكل";
        return status;
    }

    public static String formatDistance(float meters) {
        return meters < 1000
                ? Math.round(meters) + " م"
                : String.format(Locale.US, "%.1f كم", meters / 1000f);
    }

    public static Double getDoubleSafe(QueryDocumentSnapshot doc, String field) {
        Object raw = doc.get(field);
        if (raw instanceof Number) {
            double v = ((Number) raw).doubleValue();
            return isFiniteCompat(v) ? v : null;
        }
        if (raw instanceof String) {
            try {
                double v = Double.parseDouble(((String) raw).trim());
                return isFiniteCompat(v) ? v : null;
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    public static String optCleanString(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) return "";
        String s = obj.optString(key, "").trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    public static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    public static String safeMsg(Exception e) {
        return e == null || e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
    }

    public static boolean isFiniteCompat(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    public static String formatSyncTime(long ms) {
        if (ms <= 0L) return "";
        Calendar syncCal = Calendar.getInstance();
        syncCal.setTimeInMillis(ms);
        Calendar nowCal = Calendar.getInstance();
        boolean sameDay = syncCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
                && syncCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR);
        SimpleDateFormat fmt = new SimpleDateFormat(sameDay ? "h:mm a" : "d/M h:mm a", Locale.US);
        return fmt.format(new Date(ms));
    }

    public static boolean isNightMode(Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int primaryTextColor(Context context) {
        int fallback = isNightMode(context) ? Color.parseColor("#E6EAF0") : Color.parseColor("#111827");
        return resolveThemeColor(context, com.google.android.material.R.attr.colorOnSurface, fallback);
    }

    public static int secondaryTextColor(Context context) {
        int fallback = isNightMode(context) ? Color.parseColor("#B0BAC5") : Color.parseColor("#4B5563");
        return resolveThemeColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, fallback);
    }

    public static int accentGreenTextColor(Context context) {
        return isNightMode(context) ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F6E56");
    }

    public static int dangerTextColor(Context context) {
        return isNightMode(context) ? Color.parseColor("#FCA5A5") : Color.parseColor("#991B1B");
    }

    public static int warningTextColor(Context context) {
        return isNightMode(context) ? Color.parseColor("#FCD34D") : Color.parseColor("#92400E");
    }

    public static void applyCardTheme(Context context, MaterialCardView card) {
        int bgFallback = isNightMode(context) ? Color.parseColor("#1C222B") : Color.parseColor("#FFFFFF");
        int strokeFallback = isNightMode(context) ? Color.parseColor("#323B47") : Color.parseColor("#E5E7EB");
        card.setCardBackgroundColor(resolveThemeColor(context,
                com.google.android.material.R.attr.colorSurfaceContainer, bgFallback));
        card.setStrokeWidth(dp(context, 1));
        card.setStrokeColor(resolveThemeColor(context,
                com.google.android.material.R.attr.colorOutlineVariant, strokeFallback));
    }

    public static int resolveThemeColor(Context context, int attrResId, int fallbackColor) {
        TypedValue tv = new TypedValue();
        if (!context.getTheme().resolveAttribute(attrResId, tv, true)) {
            return fallbackColor;
        }
        if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return tv.data;
        }
        if (tv.resourceId != 0) {
            try {
                return ContextCompat.getColor(context, tv.resourceId);
            } catch (Exception ignored) {
                return fallbackColor;
            }
        }
        return fallbackColor;
    }

    public static MaterialButton createActionButton(Context context, String text, String bgHex, String textHex) {
        MaterialButton btn = new MaterialButton(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(context, 38));
        lp.setMarginEnd(dp(context, 8));
        btn.setLayoutParams(lp);
        btn.setText(text);
        btn.setTextSize(12f);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(bgHex)));
        btn.setCornerRadius(dp(context, 12));
        btn.setElevation(0f);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        return btn;
    }

    public static TextView createBadgeView(Context context, String text, String bgHex, String textHex) {
        TextView badge = new TextView(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(context, 6));
        badge.setLayoutParams(lp);
        badge.setText(text);
        badge.setTextSize(11f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(Color.parseColor(textHex));
        badge.setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2));
        badge.setBackground(createPillBackground(context, bgHex));
        return badge;
    }

    public static GradientDrawable createPillBackground(Context context, String colorHex) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(colorHex));
        gd.setCornerRadius(dp(context, 12));
        return gd;
    }

    public static EditText createInput(Context context, String hint) {
        EditText et = new EditText(context);
        et.setHint(hint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(context, 8));
        et.setLayoutParams(lp);
        return et;
    }

    public static void hideKeyboard(Context context, View v) {
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    public static void showSimpleDialog(Context context, String title, String message) {
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("حسناً", null)
                .show();
    }

    public static void toast(Context context, String msg) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
