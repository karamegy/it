package io.github.karamegy.it;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.maps.android.clustering.Cluster;
import com.google.maps.android.clustering.ClusterItem;
import com.google.maps.android.clustering.ClusterManager;
import com.google.maps.android.clustering.view.DefaultClusterRenderer;
import com.google.maps.android.collections.MarkerManager;

import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * مدير تجميع دبابيس الخريطة (Marker Clustering) وتوليد دبابيس ملوّنة مخصّصة لكل قسم
 * مع الحفاظ على دبابيس بلاغات المواطنين المعتمدة وخطوط الملاحة الحية دون تعارض.
 */
public final class ShabramantMapClusterHelper {

    public interface Callbacks {
        void onBusinessMarkerInfoClicked(@NonNull ServiceItem item);
        void onReportMarkerInfoClicked(@NonNull ShabramantDynamicHelper.SectionItem report);
    }

    public static final class ServiceClusterItem implements ClusterItem {
        public final ServiceItem item;
        private final String snippet;

        public ServiceClusterItem(@NonNull ServiceItem item) {
            this.item = item;
            String statusText = item.isOpen == null
                    ? (item.verified ? "نشاط موثق ✓" : "دليل شبرامنت")
                    : (item.isOpen ? "مفتوح الآن" : "مغلق حالياً");
            if (item.verified && item.isOpen != null) {
                statusText = "موثق ✓ • " + statusText;
            }
            this.snippet = statusText + " • اضغط للتفاصيل";
        }

        @NonNull
        @Override
        public LatLng getPosition() {
            return item.position;
        }

        @Nullable
        @Override
        public String getTitle() {
            return item.name;
        }

        @Nullable
        @Override
        public String getSnippet() {
            return snippet;
        }

        @Nullable
        @Override
        public Float getZIndex() {
            return item.verified ? 2f : 1f;
        }
    }

    private final Context context;
    private final GoogleMap googleMap;
    private final ClusterManager<ServiceClusterItem> clusterManager;
    private final MarkerManager.Collection reportsCollection;
    private final Map<String, BitmapDescriptor> pinCache = new HashMap<>();

    public ShabramantMapClusterHelper(@NonNull Context context,
                                      @NonNull GoogleMap map,
                                      @NonNull Callbacks callbacks) {
        this.context = context.getApplicationContext();
        this.googleMap = map;
        this.clusterManager = new ClusterManager<>(this.context, map);
        this.clusterManager.setRenderer(new CategoryPinClusterRenderer(this.context, map, clusterManager));

        this.clusterManager.setOnClusterClickListener(cluster -> {
            zoomIntoCluster(cluster);
            return true;
        });

        this.clusterManager.setOnClusterItemInfoWindowClickListener(clusterItem -> {
            if (clusterItem != null && clusterItem.item != null) {
                callbacks.onBusinessMarkerInfoClicked(clusterItem.item);
            }
        });

        this.reportsCollection = clusterManager.getMarkerManager().newCollection();
        this.reportsCollection.setOnInfoWindowClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof ShabramantDynamicHelper.SectionItem) {
                callbacks.onReportMarkerInfoClicked((ShabramantDynamicHelper.SectionItem) tag);
            }
        });

        map.setOnCameraIdleListener(clusterManager);
        map.setOnMarkerClickListener(clusterManager);
        map.setOnInfoWindowClickListener(clusterManager);
    }

    public void updateMarkers(@NonNull List<ServiceItem> services,
                              @NonNull List<ShabramantDynamicHelper.SectionItem> approvedReports) {
        clusterManager.clearItems();
        for (ServiceItem item : services) {
            if (item != null && item.position != null) {
                clusterManager.addItem(new ServiceClusterItem(item));
            }
        }
        clusterManager.cluster();

        reportsCollection.clear();
        for (ShabramantDynamicHelper.SectionItem report : approvedReports) {
            if (report != null && report.hasLocation()) {
                String st = report.status == null ? "" : report.status.toLowerCase(Locale.ROOT);
                String snippet = ShabramantDynamicHelper.reportStatusLabelAr(report.status)
                        + (report.type.isEmpty() ? "" : " • " + report.type)
                        + " • اضغط للتفاصيل";
                Marker rm = reportsCollection.addMarker(new MarkerOptions()
                        .position(new LatLng(report.lat, report.lng))
                        .title("بلاغ: " + report.bestHeading())
                        .snippet(snippet)
                        .icon(getReportPinDescriptor(st))
                        .zIndex(5f));
                if (rm != null) {
                    rm.setTag(report);
                }
            }
        }
    }

    private void zoomIntoCluster(@NonNull Cluster<ServiceClusterItem> cluster) {
        try {
            LatLngBounds.Builder builder = new LatLngBounds.Builder();
            for (ServiceClusterItem ci : cluster.getItems()) {
                builder.include(ci.getPosition());
            }
            int pad = ShabramantModelsAndUtils.dp(context, 64);
            googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), pad), 550, null);
        } catch (Exception e) {
            googleMap.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(
                            cluster.getPosition(),
                            Math.min(18.5f, googleMap.getCameraPosition().zoom + 2f)),
                    450,
                    null);
        }
    }

    private BitmapDescriptor getCategoryPinDescriptor(@NonNull ServiceItem item) {
        String cat = item.category == null ? "" : item.category.trim().toLowerCase(Locale.ROOT);
        boolean closed = Boolean.FALSE.equals(item.isOpen);
        String key = "biz|" + cat + "|" + (item.verified ? "v" : "n") + "|" + (closed ? "c" : "o");
        BitmapDescriptor cached = pinCache.get(key);
        if (cached != null) return cached;

        int fillColor = closed ? Color.parseColor("#64748B") : resolveCategoryColor(cat);
        String glyph = resolveCategoryGlyph(cat);
        BitmapDescriptor created = renderTeardropPin(fillColor, glyph, item.verified);
        pinCache.put(key, created);
        return created;
    }

    private BitmapDescriptor getReportPinDescriptor(@NonNull String status) {
        String key = "rep|" + status;
        BitmapDescriptor cached = pinCache.get(key);
        if (cached != null) return cached;

        int fillColor;
        String glyph;
        if ("resolved".equals(status)) {
            fillColor = Color.parseColor("#0F6E56");
            glyph = "✓";
        } else if ("in_progress".equals(status)) {
            fillColor = Color.parseColor("#1D4ED8");
            glyph = "⏱";
        } else {
            fillColor = Color.parseColor("#DC2626");
            glyph = "!";
        }
        BitmapDescriptor created = renderTeardropPin(fillColor, glyph, false);
        pinCache.put(key, created);
        return created;
    }

    private BitmapDescriptor renderTeardropPin(int fillColor, @NonNull String glyph, boolean verified) {
        float d = context.getResources().getDisplayMetrics().density;
        int w = Math.round(34 * d);
        int h = Math.round(44 * d);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float cx = w / 2f;
        float cy = 15.5f * d;
        float r = 13.5f * d;

        // ظل ناعم أسفل الدبوس
        Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setColor(Color.parseColor("#33000000"));
        c.drawOval(cx - 6f * d, h - 5.5f * d, cx + 6f * d, h - 1.5f * d, shadowPaint);

        // جسم الدبوس (دمعة عصرية)
        Path pinPath = new Path();
        pinPath.addCircle(cx, cy, r, Path.Direction.CW);
        pinPath.moveTo(cx - r * 0.72f, cy + r * 0.62f);
        pinPath.lineTo(cx, h - 3.5f * d);
        pinPath.lineTo(cx + r * 0.72f, cy + r * 0.62f);
        pinPath.close();

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(fillColor);
        c.drawPath(pinPath, fillPaint);

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth((verified ? 2.2f : 1.6f) * d);
        borderPaint.setColor(verified ? Color.parseColor("#FBBF24") : Color.WHITE);
        c.drawCircle(cx, cy, r - 0.8f * d, borderPaint);

        // الدائرة الداخلية البيضاء
        Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerPaint.setColor(Color.WHITE);
        c.drawCircle(cx, cy, 8.6f * d, innerPaint);

        // رمز القسم
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(fillColor);
        textPaint.setTextSize(10.5f * d);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = cy - (fm.ascent + fm.descent) / 2f;
        c.drawText(glyph, cx, textY, textPaint);

        // شارة ذهبية صغيرة للموثّق
        if (verified) {
            Paint badgeBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeBg.setColor(Color.parseColor("#F59E0B"));
            c.drawCircle(cx + 9.5f * d, cy - 9.5f * d, 4.8f * d, badgeBg);
            Paint badgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeStroke.setStyle(Paint.Style.STROKE);
            badgeStroke.setStrokeWidth(1.1f * d);
            badgeStroke.setColor(Color.WHITE);
            c.drawCircle(cx + 9.5f * d, cy - 9.5f * d, 4.8f * d, badgeStroke);
            Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            starPaint.setColor(Color.WHITE);
            starPaint.setTextSize(6.5f * d);
            starPaint.setTypeface(Typeface.DEFAULT_BOLD);
            starPaint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics sfm = starPaint.getFontMetrics();
            c.drawText("✓", cx + 9.5f * d, (cy - 9.5f * d) - (sfm.ascent + sfm.descent) / 2f, starPaint);
        }

        return BitmapDescriptorFactory.fromBitmap(bmp);
    }

    private static int resolveCategoryColor(@NonNull String cat) {
        switch (cat) {
            case "pharmacies": return Color.parseColor("#0F6E56");
            case "clinics":
            case "labs": return Color.parseColor("#1A73E8");
            case "vet": return Color.parseColor("#0D9488");
            case "food": return Color.parseColor("#EA580C");
            case "grocery": return Color.parseColor("#16A34A");
            case "market": return Color.parseColor("#D97706");
            case "transport":
            case "cars": return Color.parseColor("#4F46E5");
            case "emergency": return Color.parseColor("#DC2626");
            case "crafts":
            case "utilities": return Color.parseColor("#7C3AED");
            case "banks_atm": return Color.parseColor("#0369A1");
            case "education": return Color.parseColor("#2563EB");
            case "mosques_charity": return Color.parseColor("#047857");
            case "real_estate": return Color.parseColor("#B45309");
            default: return Color.parseColor("#0F766E");
        }
    }

    private static String resolveCategoryGlyph(@NonNull String cat) {
        switch (cat) {
            case "pharmacies": return "+";
            case "clinics": return "ط";
            case "labs": return "ت";
            case "vet": return "ب";
            case "food": return "م";
            case "grocery": return "س";
            case "market": return "ق";
            case "transport": return "ن";
            case "cars": return "ع";
            case "emergency": return "!";
            case "crafts": return "ص";
            case "utilities": return "خ";
            case "gov": return "ح";
            case "education": return "د";
            case "banks_atm": return "$";
            case "real_estate": return "ر";
            case "jobs_used": return "و";
            case "mosques_charity": return "ج";
            case "news_lost": return "أ";
            default: return "ش";
        }
    }

    private final class CategoryPinClusterRenderer extends DefaultClusterRenderer<ServiceClusterItem> {
        CategoryPinClusterRenderer(Context context, GoogleMap map, ClusterManager<ServiceClusterItem> manager) {
            super(context, map, manager);
            setMinClusterSize(4);
        }

        @Override
        protected void onBeforeClusterItemRendered(@NonNull ServiceClusterItem clusterItem,
                                                   @NonNull MarkerOptions markerOptions) {
            markerOptions
                    .title(clusterItem.getTitle())
                    .snippet(clusterItem.getSnippet())
                    .icon(getCategoryPinDescriptor(clusterItem.item));
            if (clusterItem.getZIndex() != null) {
                markerOptions.zIndex(clusterItem.getZIndex());
            }
        }

        @Override
        protected void onClusterItemUpdated(@NonNull ServiceClusterItem clusterItem,
                                            @NonNull Marker marker) {
            marker.setTitle(clusterItem.getTitle());
            marker.setSnippet(clusterItem.getSnippet());
            marker.setIcon(getCategoryPinDescriptor(clusterItem.item));
        }

        @Override
        public int getColor(int clusterSize) {
            if (clusterSize >= 25) return Color.parseColor("#0F6E56");
            if (clusterSize >= 10) return Color.parseColor("#0D9488");
            return Color.parseColor("#1A73E8");
        }
    }
}
