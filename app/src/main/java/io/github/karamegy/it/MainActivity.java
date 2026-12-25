package io.github.karamegy.it;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintSet;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.bumptech.glide.Glide;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MapColorScheme;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.tasks.Task;
import com.google.android.material.chip.Chip;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import io.github.karamegy.it.ShabramantModelsAndUtils.BackendCallback;
import io.github.karamegy.it.ShabramantModelsAndUtils.ProductEntry;
import io.github.karamegy.it.ShabramantModelsAndUtils.ServiceItem;
import io.github.karamegy.it.databinding.ActivityMainBinding;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final String BACKEND_URL = "https://dry-voice-98ef.haretg.workers.dev/api/assistant";
    private static final LatLng SHABRAMANT_CENTER = ShabramantModelsAndUtils.SHABRAMANT_CENTER;

    // بريد ومعرّف المشرف المطابقان لإعدادات السيرفر وقواعد Firestore
    private static final String ADMIN_EMAIL = "haretg@gmail.com";
    private static final String ADMIN_UID = "deJCEEu5FjY82yS2lMLIc6h3jVy1";

    private static final String PREFS_NAME = "shabramant_live_prefs";
    private static final String KEY_LAST_SYNC_MS = "last_sync_ms";

    // مفاتيح وشرائح XML الأساسية فقط (التسميات والظهور والأقسام الإضافية تأتي ديناميكياً من ShabramantDynamicHelper)
    private static final String[] CATEGORY_KEYS = {
            "all", "pharmacies", "clinics", "labs", "vet",
            "transport", "market", "grocery", "food", "crafts",
            "cars", "utilities", "emergency", "gov", "education",
            "banks_atm", "real_estate", "jobs_used", "mosques_charity", "news_lost"
    };

    private static final int[] CATEGORY_CHIP_IDS = {
            R.id.chip_all, R.id.chip_pharmacies, R.id.chip_clinics, R.id.chip_labs,
            R.id.chip_vet, R.id.chip_transport, R.id.chip_market, R.id.chip_grocery,
            R.id.chip_food, R.id.chip_crafts, R.id.chip_cars, R.id.chip_utilities,
            R.id.chip_emergency, R.id.chip_gov, R.id.chip_education, R.id.chip_banks_atm,
            R.id.chip_real_estate, R.id.chip_jobs_used, R.id.chip_mosques_charity, R.id.chip_news_lost
    };

    private ActivityMainBinding binding;
    private GoogleMap googleMap;
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private GoogleSignInClient googleSignInClient;
    private OkHttpClient httpClient;
    private ShabramantDynamicHelper dynamicHelper;
    private ShabramantSheetsHelper sheetsHelper;
    private ShabramantOwnerAdminHelper ownerAdminHelper;
    private SpeechRecognizer speechRecognizer;
    private TextToSpeech tts;
    private SharedPreferences prefs;

    private final Map<Integer, String> chipToCategory = new HashMap<>();
    private final List<ServiceItem> loadedServices = new ArrayList<>();
    private final List<ServiceItem> assistantPlaces = new ArrayList<>();
    private final Map<String, ServiceItem> savedFavoriteItems = new HashMap<>();
    private final List<JSONObject> chatHistory = new ArrayList<>();

    private List<ServiceItem> displayedServices = new ArrayList<>();
    private final Set<String> favoriteIds = new HashSet<>();
    private final List<ShabramantDynamicHelper.SectionItem> approvedReports = new ArrayList<>();
    private int currentReportCardIndex = 0;

    private boolean ttsReady = false;
    private boolean isListening = false;
    private boolean openNowOnly = false;
    private boolean nearestSortEnabled = false;
    private boolean favoritesOnlyMode = false;
    private boolean showingAssistantResults = false;
    private boolean hasLoadedOnce = false;
    private boolean isAdminFromServer = false;
    private boolean isSuperAdminFromServer = false;
    private String adminRoleFromServer = "user";
    private final Map<String, Boolean> adminPermissions = new HashMap<>();
    private boolean suppressChipListener = false;
    private int mapLayerStep = 0;

    // إعدادات التبديل الرسمي المباشر للخريطة (ليل/نهار فلكي + دخول/خروج النفق بثبات تام)
    private static final float OUTDOOR_DAYLIGHT_LUX = 400f;
    private static final float TUNNEL_ENTER_LUX = 10f;
    private static final float TUNNEL_EXIT_LUX = 80f;
    private static final long TUNNEL_ENTER_DELAY_MS = 3500L;
    private static final long TUNNEL_EXIT_DELAY_MS = 1500L;
    private static final long TUNNEL_SWITCH_COOLDOWN_MS = 6000L;
    private static final long TUNNEL_PAUSE_RESET_MS = 60_000L;
    private static final long MAP_RESUME_CONFIRM_DELAY_MS = 500L;
    private static final long MAP_SUN_CHECK_INTERVAL_MS = 60_000L;

    private SensorManager mapSensorManager;
    private Sensor ambientLightSensor;
    private final Handler mapThemeHandler = new Handler(Looper.getMainLooper());
    private boolean hasSeenOutdoorDaylight = false;
    private boolean tunnelDarkActive = false;
    private Boolean pendingTunnelDarkState = null;
    private Boolean lastAppliedMapDarkMode = null;
    private long lastTunnelSwitchElapsedMs = 0L;
    private long lastMapPausedElapsedMs = 0L;
    private Runnable pendingTunnelRunnable;

    private final Runnable mapResumeConfirmRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) return;
            evaluateAndApplyMapTheme(true);
        }
    };

    private final Runnable mapSunCheckRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) return;
            evaluateAndApplyMapTheme(false);
            mapThemeHandler.postDelayed(this, MAP_SUN_CHECK_INTERVAL_MS);
        }
    };

    private final SensorEventListener mapLightSensorListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values == null || event.values.length == 0) return;
            handleAmbientLightLux(event.values[0]);
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };
    private int lastAppliedBottomInset = -1;

    private String currentCategory = "pharmacies";
    private String currentSearchQuery = "";
    private String lastAssistantQuery = "";
    private String gasEmergencyNumber = "";
    private JSONObject lastAssistantExtrasJson;
    private Location userLocation;
    private com.google.android.gms.maps.model.Polyline activeRoutePolyline, activeRouteOutlinePolyline;
    private final List<LatLng> activeRoutePoints = new ArrayList<>();
    private LatLng activeRouteDest;
    private Runnable activeRouteExternalMaps;
    private com.google.android.material.card.MaterialCardView routeBannerCard;
    private TextView tvRouteTitle, tvRouteMeta;
    private String activeRouteLabel = "";
    private com.google.android.material.button.MaterialButton btnRouteLiveNav;
    private com.google.android.gms.location.FusedLocationProviderClient fusedLocationClient;
    private com.google.android.gms.location.LocationCallback liveNavLocationCallback;
    private boolean liveNavActive = false;
    private boolean liveNavCameraFollow = true;
    private boolean liveNavArrivedAnnounced = false;
    private boolean liveNavVoiceEnabled = true;
    private long lastRouteRecalcElapsedMs = 0L;
    private final List<LatLng> liveNavRemainingPoints = new ArrayList<>();
    private final List<RouteStep> activeRouteSteps = new ArrayList<>();
    private int activeRouteStepIndex = 0;
    private android.widget.LinearLayout routeTopRow, navTurnBannerRow;
    private TextView tvNavTurnArrow, tvNavTurnText, tvNavTurnSub;
    private com.google.android.material.button.MaterialButton btnNavVoiceToggle, btnRouteModeToggle;
    private boolean activeRouteShortLocalMode = false;

    private static final class RouteStep {
        final LatLng location;
        final String type;
        final String instructionAr;
        final String arrow;
        int routePointIndex = -1;
        boolean announcedFar = false;
        boolean announcedNear = false;

        RouteStep(LatLng location, String type, String instructionAr, String arrow) {
            this.location = location;
            this.type = type;
            this.instructionAr = instructionAr;
            this.arrow = arrow;
        }
    }
    private Runnable pendingLocationAction;
    private Runnable pendingPostLoginAction;

    private final ActivityResultLauncher<String> audioPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startVoiceListening();
                } else {
                    toast("صلاحية الميكروفون مطلوبة للمساعد الصوتي");
                }
            });

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean fine = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION));
                boolean coarse = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (fine || coarse) {
                    if (pendingLocationAction != null) {
                        Runnable action = pendingLocationAction;
                        pendingLocationAction = null;
                        action.run();
                    }
                } else {
                    pendingLocationAction = null;
                    toast("صلاحية الموقع مطلوبة لتحديد موقعك وترتيب الأقرب");
                }
            });

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    String idToken = account != null ? account.getIdToken() : null;
                    if (idToken == null || idToken.trim().isEmpty()) {
                        pendingPostLoginAction = null;
                        toast("تعذر قراءة رمز Google — فعّل Google Sign-In وحدّث google-services.json");
                        return;
                    }
                    firebaseAuthWithGoogle(idToken);
                } catch (ApiException e) {
                    pendingPostLoginAction = null;
                    int code = e.getStatusCode();
                    if (code == 10) {
                        toast("خطأ إعداد Google Sign-In (10): أضف SHA-1 وSHA-256 في Firebase وحدّث google-services.json");
                    } else if (code == 12501) {
                        toast("تم إلغاء تسجيل الدخول");
                    } else {
                        toast("تعذر تسجيل الدخول بجوجل (رمز " + code + ")");
                    }
                }
            });

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;
                if (dynamicHelper != null && dynamicHelper.handlePickedImage(uri)) {
                    return;
                }
                if (ownerAdminHelper != null) {
                    ownerAdminHelper.onImagePicked(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.drawerLayout, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.headerContainer.setPadding(
                    dp(10), sysBars.top + dp(12), dp(10), dp(8));
            binding.sheetCard.setContentPadding(0, 0, 0, sysBars.bottom);
            View drawerScroll = binding.navigationDrawer.getChildAt(0);
            if (drawerScroll != null) {
                drawerScroll.setPadding(
                        dp(16), sysBars.top + dp(16), dp(16), sysBars.bottom + dp(20));
            }
            if (lastAppliedBottomInset != sysBars.bottom) {
                lastAppliedBottomInset = sysBars.bottom;
                applySheetInsetsToMotionLayout(sysBars.bottom);
            }
            return insets;
        });

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        ShabramantModelsAndUtils.loadSavedFavorites(prefs, favoriteIds, savedFavoriteItems);
        String savedSync = ShabramantModelsAndUtils.formatSyncTime(prefs.getLong(KEY_LAST_SYNC_MS, 0L));
        if (!savedSync.isEmpty()) {
            binding.tvSyncBadge.setText("آخر مزامنة • " + savedSync);
        }

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        httpClient = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build();

        initDynamicHelper();
        initSheetsHelper();
        initOwnerAdminHelper();
        initCategoryMaps();
        initGoogleSignIn();
        initMap();
        ensureRouteBanner();
        initSmartMapThemeController();
        initTts();
        initHeaderButtons();
        initAccountControls();
        initMapControls();
        initFilters();
        initSearch();
        initSuperFeatureChips();
        initHighlightsAndBusinessButtons();
        initEmergencyChips();
        initVoiceButton();
        initBackNavigation();

        initReportCardControls();
        dynamicHelper.loadCachedConfigAndApply();
        dynamicHelper.loadCachedReportsAndApply();
        dynamicHelper.loadCachedAdsAndApply();
        updateAccountUi();
        ensureUidAuth();
    }

    // ==================== تهيئة الملفات المساعدة ====================

    private void initDynamicHelper() {
        dynamicHelper = new ShabramantDynamicHelper(
                this,
                BACKEND_URL,
                auth,
                httpClient,
                new ShabramantDynamicHelper.HostCallbacks() {
                    @Override
                    public void onConfigUpdated(@NonNull ShabramantDynamicHelper.AppConfig config) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        syncCategoryChipsWithConfig(config);
                    }

                    @Override
                    public void onAdminFlagChanged(boolean isAdmin) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (isAdmin != isAdminFromServer) {
                            isAdminFromServer = isAdmin;
                            updateAccountUi();
                        }
                    }

                    @Override
                    public void onCategoryPicked(@NonNull String categoryKey) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        selectCategory(categoryKey);
                    }

                    @Override
                    public void onRequestGoogleSignIn(@NonNull Runnable afterLogin) {
                        if (isFinishing() || isDestroyed()) return;
                        requireGoogleSignIn(afterLogin);
                    }

                    @Override
                    public void onAlertBannerChanged(boolean visible, @NonNull String text) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (visible && !text.trim().isEmpty()) {
                            binding.tvCityAlert.setText(text);
                            binding.cardCityAlert.setVisibility(View.VISIBLE);
                        } else {
                            binding.cardCityAlert.setVisibility(View.GONE);
                        }
                    }

                    @Override
                    public void onHighlightsChanged(@NonNull String summary, @NonNull String updatedLabel) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (!summary.trim().isEmpty()) {
                            binding.tvHighlightsSummary.setText(summary);
                        }
                        if (!updatedLabel.trim().isEmpty()) {
                            binding.tvHighlightsUpdated.setText(updatedLabel);
                        }
                    }

                    @Override
                    public void onApprovedReportsUpdated(@NonNull List<ShabramantDynamicHelper.SectionItem> reports) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        approvedReports.clear();
                        approvedReports.addAll(reports);
                        if (currentReportCardIndex >= approvedReports.size()) {
                            currentReportCardIndex = 0;
                        }
                        updateReportCardUi();
                        renderMarkersOnly(displayedServices);
                    }

                    @Override
                    public void onOpenReportDetails(@NonNull ShabramantDynamicHelper.SectionItem report) {
                        if (isFinishing() || isDestroyed()) return;
                        sheetsHelper.showReportDetailBottomSheet(report);
                    }

                    @Override
                    public void onRequestLocationCapture(@NonNull ShabramantDynamicHelper.LocationCaptureCallback callback) {
                        if (isFinishing() || isDestroyed()) return;
                        Runnable capture = () -> {
                            if (isFinishing() || isDestroyed()) return;
                            Location loc = getLastKnownUserLocation();
                            if (loc != null) {
                                userLocation = loc;
                                callback.onLocationCaptured(loc);
                            } else {
                                toast("تعذر قراءة الموقع الآن — تأكد من تشغيل GPS");
                            }
                        };
                        if (!hasLocationPermission()) {
                            requestLocationPermission(capture);
                            return;
                        }
                        capture.run();
                    }

                    @Override
                    public void onGasEmergencyChanged(@NonNull String gasNumber) {
                        gasEmergencyNumber = gasNumber == null ? "" : gasNumber.trim();
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        updateGasEmergencyChip();
                    }

                    @Override
                    public Location getCurrentLocation() {
                        return userLocation != null ? userLocation : getLastKnownUserLocation();
                    }

                    @Override
                    public boolean isLocalAdmin() {
                        return isLocalAdminUser(auth.getCurrentUser());
                    }

                    @Override
                    public boolean hasAdminPermission(@NonNull String perm) {
                        return MainActivity.this.hasAdminPermission(perm);
                    }

                    @Override
                    public void onAdminSessionUpdated(boolean isAdmin, boolean isSuperAdmin,
                                                      @NonNull String role, @NonNull JSONObject permissions) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        applyAdminSession(isAdmin, isSuperAdmin, role, permissions);
                    }
                    @Override public void onRequestImagePick() { imagePickerLauncher.launch("image/*"); }
                    @Override public void onSponsoredAdsUpdated(@NonNull List<ShabramantDynamicHelper.SectionItem> ads) { if (binding != null && !isFinishing() && !isDestroyed()) applyLocalFiltersAndRender(); }
                    @Override public void onOpenSponsoredAd(@NonNull ShabramantDynamicHelper.SectionItem ad) { openSponsoredAdProfile(ad); }
                });
    }

    private void initSheetsHelper() {
        sheetsHelper = new ShabramantSheetsHelper(this, new ShabramantSheetsHelper.HostCallbacks() {
            @Override
            public String getCategoryLabel(String key) {
                return MainActivity.this.getCategoryLabel(key);
            }

            @Override
            public String getAppName() {
                return (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                        ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
            }

            @Override
            public boolean isFavorite(String serviceId) {
                return favoriteIds.contains(serviceId);
            }

            @Override
            public void onToggleFavorite(ServiceItem item) {
                toggleFavorite(item);
            }

            @Override
            public boolean isNearestSortEnabled() {
                return nearestSortEnabled;
            }

            @Override
            public float distanceMetersFromUser(LatLng target) {
                return MainActivity.this.distanceMetersFromUser(target);
            }

            @Override
            public Location getReferenceLocation() {
                return userLocation != null ? userLocation : getLastKnownUserLocation();
            }

            @Override
            public boolean canEditBusiness(ServiceItem item) {
                if ("sponsored_ad".equals(item.source)) return false;
                FirebaseUser curUser = auth.getCurrentUser();
                boolean isOwner = curUser != null && !curUser.isAnonymous()
                        && !item.ownerUid.isEmpty() && curUser.getUid().equals(item.ownerUid);
                return hasAdminPermission("businesses")
                        || (isOwner && (("approved".equals(item.status) && item.verified)
                        || "rejected".equals(item.status)));
            }

            @Override
            public boolean isAdmin() {
                return hasAdminPermission("reports");
            }

            @Override
            public void onEditBusiness(ServiceItem item) {
                ownerAdminHelper.showBusinessFormDialog(item);
            }
            @Override
            public void onManageBusinessProducts(ServiceItem item) {
                ownerAdminHelper.showProductsManagerDialog(item);
            }
            @Override
            public ShabramantDynamicHelper.SectionItem getActiveAdForBusiness(ServiceItem item) {
                return findActiveAdForBusiness(item);
            }

            @Override
            public void onAdminEditReport(@NonNull ShabramantDynamicHelper.SectionItem report) {
                dynamicHelper.openAdminEditReport(report);
            }

            @Override
            public void onFocusMapLocation(@NonNull LatLng target, float zoom, float tilt, float bearing) {
                binding.motionRoot.transitionToStart();
                flyCameraTo(target, zoom, tilt, bearing);
            }
            @Override
            public void onShowInAppRoute(@NonNull LatLng target, @NonNull String label, @NonNull Runnable openExternalMaps) {
                startInAppRoute(target, label, openExternalMaps);
            }
        });
    }

    private void initOwnerAdminHelper() {
        ownerAdminHelper = new ShabramantOwnerAdminHelper(
                this,
                dynamicHelper,
                new ShabramantOwnerAdminHelper.HostCallbacks() {
                    @Override
                    public boolean isSignedInWithGoogle() {
                        return MainActivity.this.isSignedInWithGoogle();
                    }

                    @Override
                    public boolean isAdmin() {
                        return isAdminUser(auth.getCurrentUser());
                    }

                    @Override
                    public boolean isSuperAdmin() {
                        return isSuperAdminUser(auth.getCurrentUser());
                    }

                    @Override
                    public boolean hasAdminPermission(@NonNull String perm) {
                        return MainActivity.this.hasAdminPermission(perm);
                    }

                    @Override
                    public void requireGoogleSignIn(Runnable onAuthorized) {
                        MainActivity.this.requireGoogleSignIn(onAuthorized);
                    }

                    @Override
                    public String getCategoryLabel(String key) {
                        return MainActivity.this.getCategoryLabel(key);
                    }

                    @Override
                    public Location getLastKnownLocation() {
                        return getLastKnownUserLocation();
                    }

                    @Override
                    public boolean hasLocationPermission() {
                        return MainActivity.this.hasLocationPermission();
                    }

                    @Override
                    public void requestLocationPermission(Runnable onGranted) {
                        MainActivity.this.requestLocationPermission(onGranted);
                    }

                    @Override
                    public void launchImagePicker() {
                        if (dynamicHelper != null) dynamicHelper.clearPendingImagePick();
                        imagePickerLauncher.launch("image/*");
                    }

                    @Override
                    public void sendBackendRequest(JSONObject payload, boolean requireToken, BackendCallback callback) {
                        MainActivity.this.sendBackendRequest(payload, requireToken, callback);
                    }

                    @Override
                    public void captureAdminFlag(JSONObject json) {
                        MainActivity.this.captureAdminFlag(json);
                    }

                    @Override
                    public void onAccountUiRefreshNeeded() {
                        updateAccountUi();
                    }

                    @Override
                    public void onReloadServices() {
                        loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
                    }

                    @Override
                    public void onReloadReports() {
                        if (dynamicHelper != null) dynamicHelper.loadCityReports(false);
                    }

                    @Override
                    public void onShowBusinessProfile(ServiceItem item) {
                        sheetsHelper.showBusinessProfileDialog(item);
                    }
                });
    }

    private void applySheetInsetsToMotionLayout(int bottomInset) {
        int collapsedHeight = dp(236) + bottomInset;
        int mapBottomMargin = dp(246) + bottomInset;

        ConstraintSet startSet = binding.motionRoot.getConstraintSet(R.id.start);
        if (startSet != null) {
            startSet.constrainHeight(R.id.sheet_card, collapsedHeight);
            startSet.setMargin(R.id.map_section_container, ConstraintSet.BOTTOM, mapBottomMargin);
            binding.motionRoot.updateState(R.id.start, startSet);
        }
        ConstraintSet endSet = binding.motionRoot.getConstraintSet(R.id.end);
        if (endSet != null) {
            endSet.setMargin(R.id.map_section_container, ConstraintSet.BOTTOM, mapBottomMargin);
            binding.motionRoot.updateState(R.id.end, endSet);
        }
        binding.motionRoot.requestLayout();
    }

    private void initBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.drawerLayout.closeDrawer(GravityCompat.START);
                } else if (binding.motionRoot.getCurrentState() == R.id.end
                        || binding.motionRoot.getProgress() > 0.1f) {
                    binding.motionRoot.transitionToStart();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });
    }

    private void closeDrawerIfOpen() {
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        }
    }

    private void initCategoryMaps() {
        chipToCategory.clear();
        for (int i = 0; i < CATEGORY_CHIP_IDS.length; i++) {
            chipToCategory.put(CATEGORY_CHIP_IDS[i], CATEGORY_KEYS[i]);
        }
    }

    private String getCategoryLabel(String key) {
        String clean = key == null ? "" : key.trim();
        if (dynamicHelper == null) {
            return clean.isEmpty() ? "خدمات شبرامنت" : clean;
        }
        return dynamicHelper.getServiceCategoryLabel(clean);
    }

    private void syncCategoryChipsWithConfig(@NonNull ShabramantDynamicHelper.AppConfig config) {
        Map<String, ShabramantDynamicHelper.CategoryEntry> configMap = new HashMap<>();
        for (ShabramantDynamicHelper.CategoryEntry entry : config.serviceCategories) {
            configMap.put(entry.key, entry);
        }

        for (int i = 0; i < CATEGORY_CHIP_IDS.length; i++) {
            Chip chip = binding.chipGroupFilters.findViewById(CATEGORY_CHIP_IDS[i]);
            if (chip == null) continue;
            String key = CATEGORY_KEYS[i];
            ShabramantDynamicHelper.CategoryEntry entry = configMap.get(key);
            if (entry != null) {
                chip.setText(entry.label);
                chip.setVisibility(entry.active ? View.VISIBLE : View.GONE);
            } else if ("all".equals(key)) {
                chip.setText("الكل");
                chip.setVisibility(View.VISIBLE);
            } else {
                chip.setVisibility(View.GONE);
            }
        }

        ShabramantDynamicHelper.CategoryEntry curEntry = configMap.get(currentCategory);
        if (!"all".equals(currentCategory) && (curEntry == null || !curEntry.active)) {
            currentCategory = "all";
            if (!favoritesOnlyMode && !showingAssistantResults) {
                suppressChipListener = true;
                binding.chipGroupFilters.check(R.id.chip_all);
                suppressChipListener = false;
                if (hasLoadedOnce) {
                    loadServicesByCategory("all");
                }
            }
        }
    }

    private void selectCategory(String categoryKey) {
        String cleanKey = (categoryKey == null || categoryKey.trim().isEmpty())
                ? "all" : categoryKey.trim();
        favoritesOnlyMode = false;
        showingAssistantResults = false;
        clearAssistantExtras();
        updateFeatureChipStyles();

        int matchingChipId = -1;
        for (Map.Entry<Integer, String> entry : chipToCategory.entrySet()) {
            if (cleanKey.equals(entry.getValue())) {
                matchingChipId = entry.getKey();
                break;
            }
        }

        if (matchingChipId != -1) {
            Chip chip = binding.chipGroupFilters.findViewById(matchingChipId);
            if (chip != null && chip.getVisibility() == View.VISIBLE) {
                boolean alreadyChecked = binding.chipGroupFilters.getCheckedChipId() == matchingChipId;
                currentCategory = cleanKey;
                if (!alreadyChecked) {
                    suppressChipListener = true;
                    binding.chipGroupFilters.check(matchingChipId);
                    suppressChipListener = false;
                }
                loadServicesByCategory(currentCategory);
                closeDrawerIfOpen();
                binding.motionRoot.transitionToEnd();
                return;
            }
        }

        // قسم ديناميكي جديد مضاف من السيرفر (أو شريحة غير ظاهرة في الشريط الثابت)
        suppressChipListener = true;
        binding.chipGroupFilters.clearCheck();
        suppressChipListener = false;
        currentCategory = cleanKey;
        loadServicesByCategory(currentCategory);
        closeDrawerIfOpen();
        binding.motionRoot.transitionToEnd();
    }

    // ==================== المصادقة بحساب جوجل بدون كلمات مرور ====================

    private void initGoogleSignIn() {
        int webClientResId = getResources().getIdentifier(
                "default_web_client_id", "string", getPackageName());
        if (webClientResId == 0) {
            googleSignInClient = null;
            return;
        }
        String webClientId = getString(webClientResId);
        if (webClientId.trim().isEmpty()) {
            googleSignInClient = null;
            return;
        }
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(webClientId)
                .requestEmail()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);
    }

    private void initAccountControls() {
        binding.btnHeaderAccount.setOnClickListener(v -> {
            if (isSignedInWithGoogle()) {
                ownerAdminHelper.showMyBusinessDialog();
            } else {
                startGoogleSignIn(null);
            }
        });

        binding.btnGoogleSignIn.setOnClickListener(v -> startGoogleSignIn(null));

        binding.btnMyBusiness.setOnClickListener(v -> {
            closeDrawerIfOpen();
            requireGoogleSignIn(() -> ownerAdminHelper.showMyBusinessDialog());
        });

        binding.btnAdminPanel.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (isAdminUser(auth.getCurrentUser())) {
                ownerAdminHelper.showAdminPanelDialog("pending");
            } else {
                toast("هذه اللوحة متاحة لمشرف الدليل فقط");
            }
        });

        binding.btnGoogleSignOut.setOnClickListener(v -> signOutGoogle());
    }

    private boolean isSignedInWithGoogle() {
        FirebaseUser user = auth.getCurrentUser();
        return user != null && !user.isAnonymous();
    }

    private boolean isLocalAdminUser(FirebaseUser user) {
        if (user == null || user.isAnonymous()) return false;
        String email = user.getEmail();
        boolean emailMatch = email != null
                && user.isEmailVerified()
                && ADMIN_EMAIL.equalsIgnoreCase(email.trim());
        boolean uidMatch = !ADMIN_UID.trim().isEmpty()
                && ADMIN_UID.trim().equals(user.getUid());
        return emailMatch || uidMatch;
    }

    private boolean isAdminUser(FirebaseUser user) {
        if (user == null || user.isAnonymous()) return false;
        return isAdminFromServer || isLocalAdminUser(user);
    }

    private boolean isSuperAdminUser(FirebaseUser user) {
        if (user == null || user.isAnonymous()) return false;
        return isSuperAdminFromServer || isLocalAdminUser(user);
    }

    private boolean hasAdminPermission(@NonNull String perm) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.isAnonymous()) return false;
        if (isSuperAdminUser(user)) return true;
        return isAdminFromServer && Boolean.TRUE.equals(adminPermissions.get(perm));
    }

    private void resetLocalAdminSessionState() {
        isAdminFromServer = false;
        isSuperAdminFromServer = false;
        adminRoleFromServer = "user";
        adminPermissions.clear();
    }

    private void requireGoogleSignIn(Runnable onAuthorized) {
        if (isSignedInWithGoogle()) {
            onAuthorized.run();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("تسجيل الدخول بحساب جوجل")
                .setMessage("لإضافة نشاطك التجاري أو تعديل منتجاتك وأسعارك وطلب التوثيق، سجّل الدخول بحساب جوجل (بدون كلمات مرور).")
                .setNegativeButton("لاحقاً", null)
                .setPositiveButton("دخول بجوجل", (d, w) -> startGoogleSignIn(onAuthorized))
                .show();
    }

    private void startGoogleSignIn(Runnable afterSuccess) {
        if (googleSignInClient == null) {
            initGoogleSignIn();
        }
        if (googleSignInClient == null) {
            toast("فعّل Google Sign-In في Firebase وحمّل google-services.json جديد أولاً");
            return;
        }
        pendingPostLoginAction = afterSuccess;
        googleSignInLauncher.launch(googleSignInClient.getSignInIntent());
    }

    private void firebaseAuthWithGoogle(String idToken) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        auth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    if (isFinishing() || isDestroyed()) return;
                    resetLocalAdminSessionState();
                    if (dynamicHelper != null) dynamicHelper.resetAdminState();
                    updateAccountUi();
                    syncServerSession();
                    ownerAdminHelper.loadMyBusinesses(false);
                    loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
                    if (dynamicHelper != null) dynamicHelper.loadCityReports(false);
                    toast("تم تسجيل الدخول بنجاح");
                    if (pendingPostLoginAction != null) {
                        Runnable next = pendingPostLoginAction;
                        pendingPostLoginAction = null;
                        next.run();
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    pendingPostLoginAction = null;
                    toast("فشل ربط حساب جوجل بـ Firebase: " + ShabramantModelsAndUtils.safeMsg(e));
                });
    }

    private void signOutGoogle() {
        resetLocalAdminSessionState();
        if (dynamicHelper != null) dynamicHelper.resetAdminState();
        if (ownerAdminHelper != null) ownerAdminHelper.clearMyBusinesses();
        if (googleSignInClient != null) {
            googleSignInClient.signOut();
        }
        auth.signOut();
        updateAccountUi();
        toast("تم تسجيل الخروج");
        auth.signInAnonymously()
                .addOnCompleteListener(task -> {
                    if (isFinishing() || isDestroyed()) return;
                    loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
                });
    }

    private void updateAccountUi() {
        FirebaseUser user = auth.getCurrentUser();
        boolean googleUser = user != null && !user.isAnonymous();

        if (!googleUser) {
            binding.tvAccountName.setText("حساب صاحب النشاط");
            binding.tvAccountEmail.setText("سجّل بجوجل لإضافة نشاطك وتوثيقه");
            binding.tvAccountBadge.setVisibility(View.GONE);
            binding.btnGoogleSignIn.setVisibility(View.VISIBLE);
            binding.llAccountActions.setVisibility(View.GONE);
            binding.btnAdminPanel.setVisibility(View.GONE);
            loadAvatarInto(null, binding.ivHeaderAvatar, binding.tvHeaderAvatarFallback, "G");
            loadAvatarInto(null, binding.ivDrawerAvatar, binding.tvDrawerAvatarFallback, "G");
            return;
        }

        String displayName = user.getDisplayName();
        String email = user.getEmail();
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = "صاحب نشاط في شبرامنت";
        }
        String photoUrl = user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : null;
        String initial = displayName.substring(0, 1).toUpperCase(Locale.ROOT);

        binding.tvAccountName.setText(displayName);
        binding.tvAccountEmail.setText(email == null || email.trim().isEmpty() ? user.getUid() : email);
        binding.btnGoogleSignIn.setVisibility(View.GONE);
        binding.llAccountActions.setVisibility(View.VISIBLE);
        binding.btnAdminPanel.setVisibility(isAdminUser(user) ? View.VISIBLE : View.GONE);

        loadAvatarInto(photoUrl, binding.ivHeaderAvatar, binding.tvHeaderAvatarFallback, initial);
        loadAvatarInto(photoUrl, binding.ivDrawerAvatar, binding.tvDrawerAvatarFallback, initial);

        updateAccountStatusBadge(user);
    }

    private void updateAccountStatusBadge(FirebaseUser user) {
        if (isAdminUser(user)) {
            boolean superAdmin = isSuperAdminUser(user);
            binding.tvAccountBadge.setText(superAdmin ? "المدير العام ✓" : "مشرف الدليل ✓");
            binding.tvAccountBadge.setBackground(ShabramantModelsAndUtils.createPillBackground(
                    this, superAdmin ? "#0F766E" : "#1D4ED8"));
            binding.tvAccountBadge.setVisibility(View.VISIBLE);
            return;
        }
        List<ServiceItem> myList = ownerAdminHelper != null
                ? ownerAdminHelper.getMyBusinesses() : Collections.emptyList();
        if (myList.isEmpty()) {
            binding.tvAccountBadge.setVisibility(View.GONE);
            return;
        }
        ServiceItem primary = myList.get(0);
        if (primary.verified) {
            binding.tvAccountBadge.setText("نشاط موثق ✓");
            binding.tvAccountBadge.setBackground(ShabramantModelsAndUtils.createPillBackground(this, "#166534"));
        } else if ("approved".equals(primary.status)) {
            binding.tvAccountBadge.setText("نشاط معتمد");
            binding.tvAccountBadge.setBackground(ShabramantModelsAndUtils.createPillBackground(this, "#0F6E56"));
        } else if ("pending".equals(primary.status)) {
            binding.tvAccountBadge.setText("قيد المراجعة");
            binding.tvAccountBadge.setBackground(ShabramantModelsAndUtils.createPillBackground(this, "#D97706"));
        } else {
            binding.tvAccountBadge.setText("مرفوض / موقوف");
            binding.tvAccountBadge.setBackground(ShabramantModelsAndUtils.createPillBackground(this, "#DC2626"));
        }
        binding.tvAccountBadge.setVisibility(View.VISIBLE);
    }

    private void loadAvatarInto(String photoUrl, ImageView imageView, TextView fallbackView, String fallbackText) {
        fallbackView.setText(fallbackText);
        if (isFinishing() || isDestroyed()) return;
        if (photoUrl != null && !photoUrl.trim().isEmpty()) {
            fallbackView.setVisibility(View.GONE);
            imageView.setVisibility(View.VISIBLE);
            Glide.with(this)
                    .load(photoUrl.trim())
                    .circleCrop()
                    .into(imageView);
        } else {
            Glide.with(this).clear(imageView);
            imageView.setVisibility(View.GONE);
            fallbackView.setVisibility(View.VISIBLE);
        }
    }

    private void ensureUidAuth() {
        if (auth.getCurrentUser() == null) {
            auth.signInAnonymously()
                    .addOnSuccessListener(res -> {
                        if (isFinishing() || isDestroyed()) return;
                        updateAccountUi();
                        initialLoadData();
                    })
                    .addOnFailureListener(e -> {
                        if (isFinishing() || isDestroyed()) return;
                        String savedSync = ShabramantModelsAndUtils.formatSyncTime(prefs.getLong(KEY_LAST_SYNC_MS, 0L));
                        binding.tvSyncBadge.setText(savedSync.isEmpty()
                                ? "دليل شبرامنت • Gemini"
                                : "آخر مزامنة • " + savedSync);
                        initialLoadData();
                    });
        } else {
            if (isSignedInWithGoogle()) {
                syncServerSession();
                ownerAdminHelper.loadMyBusinesses(false);
            }
            initialLoadData();
        }
    }

    private void initialLoadData() {
        if (hasLoadedOnce) return;
        hasLoadedOnce = true;
        dynamicHelper.refreshAppConfig(false);
        loadServicesByCategory(currentCategory);
        dynamicHelper.loadCityAlerts(false);
        dynamicHelper.loadCityReports(false);
        dynamicHelper.loadSponsoredAds();
    }

    private void syncServerSession() {
        if (!isSignedInWithGoogle()) return;
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "get_session");
        } catch (JSONException e) {
            return;
        }
        sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                captureAdminFlag(json);
            }

            @Override
            public void onError(String message) {
                // تجاهل الخطأ الصامت عند ضعف الاتصال والاعتماد مؤقتاً على التحقق المحلي
            }
        });
    }

    private void captureAdminFlag(JSONObject json) {
        if (json == null) return;
        JSONObject profile = json.optJSONObject("profile");
        Boolean serverAdmin = null;
        if (json.has("isAdmin") || json.has("is_admin")) {
            serverAdmin = json.optBoolean("isAdmin", json.optBoolean("is_admin", false));
        } else if (profile != null && (profile.has("isAdmin") || profile.has("is_admin"))) {
            serverAdmin = profile.optBoolean("isAdmin", profile.optBoolean("is_admin", false));
        }
        if (serverAdmin == null) return;

        boolean serverSuper = json.optBoolean("isSuperAdmin",
                profile != null && profile.optBoolean("isSuperAdmin", false));
        String role = ShabramantModelsAndUtils.firstNonEmpty(
                ShabramantModelsAndUtils.optCleanString(json, "role"),
                profile != null ? ShabramantModelsAndUtils.optCleanString(profile, "role") : "");
        JSONObject perms = json.optJSONObject("permissions");
        if (perms == null && profile != null) {
            perms = profile.optJSONObject("permissions");
        }
        if (perms != null || !role.isEmpty() || json.has("isSuperAdmin") || (profile != null && profile.has("isSuperAdmin"))) {
            applyAdminSession(serverAdmin, serverSuper, role, perms != null ? perms : new JSONObject());
        } else if (serverAdmin != isAdminFromServer) {
            isAdminFromServer = serverAdmin;
            if (!serverAdmin) {
                isSuperAdminFromServer = false;
                adminRoleFromServer = "user";
                adminPermissions.clear();
            }
            updateAccountUi();
        }
    }

    private void applyAdminSession(boolean isAdmin, boolean isSuperAdmin,
                                   @NonNull String role, @NonNull JSONObject permissions) {
        boolean changed = (isAdmin != isAdminFromServer) || (isSuperAdmin != isSuperAdminFromServer);
        isAdminFromServer = isAdmin;
        isSuperAdminFromServer = isSuperAdmin || "super_admin".equals(role);
        String nextRole = !role.isEmpty() ? role : (isSuperAdminFromServer ? "super_admin" : (isAdmin ? "moderator" : "user"));
        if (!nextRole.equals(adminRoleFromServer)) {
            adminRoleFromServer = nextRole;
            changed = true;
        }
        if (!isAdmin) {
            if (!adminPermissions.isEmpty()) {
                adminPermissions.clear();
                changed = true;
            }
        } else if (permissions.length() > 0) {
            adminPermissions.clear();
            String[] keys = {"businesses", "reports", "market", "alerts", "blood", "sections", "config", "delete", "staff"};
            for (String k : keys) {
                if (permissions.has(k)) {
                    adminPermissions.put(k, permissions.optBoolean(k, false));
                }
            }
            changed = true;
        }
        if (changed) {
            updateAccountUi();
        }
    }

    // ==================== الخريطة ====================

    private void initMap() {
        SupportMapFragment mapFragment =
                (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.map_fragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        this.googleMap = map;
        map.getUiSettings().setCompassEnabled(true);
        map.getUiSettings().setRotateGesturesEnabled(true);
        map.getUiSettings().setTiltGesturesEnabled(true);
        map.getUiSettings().setMyLocationButtonEnabled(false);
        map.getUiSettings().setMapToolbarEnabled(true);
        map.setMapStyle(null);
        lastAppliedMapDarkMode = null;
        evaluateAndApplyMapTheme(true);
        map.setOnMapLoadedCallback(() -> evaluateAndApplyMapTheme(true));
        scheduleMapThemeResumeConfirm();

        if (hasLocationPermission()) {
            try {
                map.setMyLocationEnabled(true);
            } catch (SecurityException ignored) {
            }
        }

        map.setOnInfoWindowClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof ShabramantDynamicHelper.SectionItem) {
                sheetsHelper.showReportDetailBottomSheet((ShabramantDynamicHelper.SectionItem) tag);
            } else if (tag instanceof ServiceItem) {
                sheetsHelper.showBusinessProfileDialog((ServiceItem) tag);
            }
        });

        map.setOnCameraMoveStartedListener(reason -> {
            if (liveNavActive && reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) {
                liveNavCameraFollow = false;
            }
        });

        flyCameraTo(SHABRAMANT_CENTER, 14.8f, 45f, 15f);
        if (!displayedServices.isEmpty() || !approvedReports.isEmpty()) {
            renderMarkersOnly(displayedServices);
        }
    }

    private void flyCameraTo(LatLng target, float zoom, float tilt, float bearing) {
        if (googleMap == null) return;
        CameraPosition position = new CameraPosition.Builder()
                .target(target)
                .zoom(zoom)
                .tilt(tilt)
                .bearing(bearing)
                .build();
        googleMap.animateCamera(CameraUpdateFactory.newCameraPosition(position), 1200, null);
    }

    // 1) أزرار الشريط العلوي
    private void initHeaderButtons() {
        binding.btnOpenDrawer.setOnClickListener(v ->
                binding.drawerLayout.openDrawer(GravityCompat.START));

        binding.btnHeaderAdd.setOnClickListener(v ->
                requireGoogleSignIn(() -> ownerAdminHelper.showBusinessFormDialog(null)));

        binding.btnHeaderAlerts.setOnClickListener(v -> {
            boolean show = binding.cardCityAlert.getVisibility() != View.VISIBLE;
            if (show) {
                binding.cardCityAlert.setVisibility(View.VISIBLE);
                binding.tvCityAlert.setText("جاري فحص التنبيهات العاجلة لشبرامنت...");
                dynamicHelper.loadCityAlerts(true);
            } else {
                binding.cardCityAlert.setVisibility(View.GONE);
            }
        });

        binding.cardCityAlert.setOnClickListener(v -> binding.cardCityAlert.setVisibility(View.GONE));
        binding.btnHeaderSos.setOnClickListener(v -> dynamicHelper.showEmergencyDialog());

        binding.tvSyncBadge.setOnClickListener(v -> {
            binding.tvSyncBadge.setText("جاري التحديث...");
            tunnelDarkActive = false;
            evaluateAndApplyMapTheme(true);
            showingAssistantResults = false;
            clearAssistantExtras();
            dynamicHelper.refreshAppConfig(false);
            loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
            dynamicHelper.loadCityAlerts(false);
            dynamicHelper.loadCityReports(false);
            dynamicHelper.loadSponsoredAds();
            if (isSignedInWithGoogle()) {
                syncServerSession();
                ownerAdminHelper.loadMyBusinesses(false);
            }
        });
    }

    // 2) أزرار التحكم بالخريطة
    private void initMapControls() {
        binding.btnMapMyLocation.setOnClickListener(v -> {
            if (googleMap == null) {
                toast("الخريطة لم تكتمل تحميلها بعد — تحقق من الإنترنت ومفتاح Maps API");
                return;
            }
            if (!hasLocationPermission()) {
                requestLocationPermission(this::moveCameraToUserLocation);
                return;
            }
            moveCameraToUserLocation();
        });

        binding.btnMapLayers.setOnClickListener(v -> {
            if (googleMap == null) {
                toast("الخريطة غير جاهزة حالياً");
                return;
            }
            mapLayerStep = (mapLayerStep + 1) % 4;
            switch (mapLayerStep) {
                case 0:
                    googleMap.setMapType(GoogleMap.MAP_TYPE_NORMAL);
                    googleMap.setTrafficEnabled(false);
                    evaluateAndApplyMapTheme(true);
                    toast("عرض الخريطة العادي");
                    break;
                case 1:
                    googleMap.setMapType(GoogleMap.MAP_TYPE_HYBRID);
                    googleMap.setTrafficEnabled(false);
                    toast("عرض القمر الصناعي (هجين)");
                    break;
                case 2:
                    googleMap.setMapType(GoogleMap.MAP_TYPE_TERRAIN);
                    googleMap.setTrafficEnabled(false);
                    toast("عرض التضاريس");
                    break;
                case 3:
                    googleMap.setMapType(GoogleMap.MAP_TYPE_NORMAL);
                    googleMap.setTrafficEnabled(true);
                    evaluateAndApplyMapTheme(true);
                    toast("إظهار حركة المرور والزحمة");
                    break;
            }
        });

        binding.btnMapReset.setOnClickListener(v -> {
            if (googleMap == null) {
                toast("الخريطة غير جاهزة حالياً");
                return;
            }
            if (liveNavActive) {
                liveNavCameraFollow = false;
            }
            binding.motionRoot.transitionToStart();
            flyCameraTo(SHABRAMANT_CENTER, 14.8f, 45f, 15f);
            toast("العودة لمركز شبرامنت");
        });
    }

    private void moveCameraToUserLocation() {
        if (googleMap == null || !hasLocationPermission()) return;
        try {
            googleMap.setMyLocationEnabled(true);
        } catch (SecurityException ignored) {
        }
        Location freshLoc = getLastKnownUserLocation();
        Location loc = freshLoc != null ? freshLoc : userLocation;
        if (loc != null) {
            userLocation = loc;
            binding.motionRoot.transitionToStart();
            if (liveNavActive) {
                liveNavCameraFollow = true;
                updateLiveNavCamera(loc);
                toast("تمت إعادة تثبيت الكاميرا على موقعك");
            } else {
                flyCameraTo(new LatLng(loc.getLatitude(), loc.getLongitude()), 16.5f, 45f, 0f);
                toast("تم التمركز على موقعك الحالي");
            }
        } else {
            toast("تعذر قراءة الموقع الآن — تأكد من تشغيل GPS");
        }
    }

    // 3) فلاتر الأقسام الديناميكية + أقسام المجتمع
    private void initFilters() {
        binding.btnShowAllSections.setOnClickListener(v -> dynamicHelper.showAllSectionsDialog());

        binding.chipGroupFilters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (suppressChipListener || checkedIds.isEmpty()) return;
            String selected = chipToCategory.get(checkedIds.get(0));
            if (selected == null) return;

            currentCategory = selected;
            favoritesOnlyMode = false;
            showingAssistantResults = false;
            clearAssistantExtras();
            updateFeatureChipStyles();
            loadServicesByCategory(currentCategory);
            closeDrawerIfOpen();
        });
    }

    // 4) البحث الفوري + البحث الذكي عبر Gemini
    private void initSearch() {
        binding.etSearchServices.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int after) {}

            @Override
            public void afterTextChanged(Editable s) {
                currentSearchQuery = s == null ? "" : s.toString().trim();
                if (showingAssistantResults && !currentSearchQuery.equals(lastAssistantQuery)) {
                    showingAssistantResults = false;
                    clearAssistantExtras();
                }
                applyLocalFiltersAndRender();
            }
        });

        binding.etSearchServices.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String typed = tv.getText() == null ? "" : tv.getText().toString().trim();
                currentSearchQuery = typed;
                ShabramantModelsAndUtils.hideKeyboard(this, tv);
                if (!typed.isEmpty()) {
                    sendQueryToAssistant(typed);
                } else {
                    applyLocalFiltersAndRender();
                }
                return true;
            }
            return false;
        });
    }

    // 5) شرائح الخدمات السريعة التسع
    private void initSuperFeatureChips() {
        binding.btnFeatOpenNow.setOnClickListener(v -> {
            openNowOnly = !openNowOnly;
            updateFeatureChipStyles();
            applyLocalFiltersAndRender();
            closeDrawerIfOpen();
            toast(openNowOnly ? "تم تفعيل: المفتوح الآن فقط" : "تم عرض الكل");
        });

        binding.btnFeatNearest.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (!nearestSortEnabled) {
                if (!hasLocationPermission()) {
                    requestLocationPermission(this::activateNearestSort);
                    return;
                }
                activateNearestSort();
            } else {
                nearestSortEnabled = false;
                updateFeatureChipStyles();
                applyLocalFiltersAndRender();
                toast("تم إلغاء الترتيب حسب الأقرب");
            }
        });

        binding.btnFeatPrices.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dynamicHelper.showMarketPricesDialog();
        });

        binding.btnFeatPrayer.setOnClickListener(v -> {
            closeDrawerIfOpen();
            ShabramantModelsAndUtils.showPrayerTimesDialog(this);
        });

        binding.btnFeatDelivery.setOnClickListener(v -> {
            selectCategory("transport");
            toast("تم فتح قسم المواصلات والدليفري والنقل");
        });

        binding.btnFeatReport.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dynamicHelper.showCitizenReportDialog("بلاغ مواطن");
        });

        binding.btnFeatLost.setOnClickListener(v -> {
            selectCategory("news_lost");
            toast("تم فتح قسم الأخبار والمفقودات والوفيات");
        });

        binding.btnFeatFavorites.setOnClickListener(v -> {
            favoritesOnlyMode = !favoritesOnlyMode;
            showingAssistantResults = false;
            clearAssistantExtras();
            updateFeatureChipStyles();
            applyLocalFiltersAndRender();
            closeDrawerIfOpen();
            if (favoritesOnlyMode) {
                loadServicesByCategory("all");
                toast("عرض المحفوظات والمفضلة");
            } else {
                loadServicesByCategory(currentCategory);
                toast("العودة للقسم الحالي");
            }
        });

        binding.btnFeatBloodDonate.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dynamicHelper.showBloodRequestsDialog();
        });
        updateFeatureChipStyles();
    }

    private void activateNearestSort() {
        Location loc = getLastKnownUserLocation();
        if (loc == null) {
            toast("تعذر تحديد موقعك الآن — شغّل GPS وحاول مجدداً");
            return;
        }
        userLocation = loc;
        nearestSortEnabled = true;
        updateFeatureChipStyles();
        applyLocalFiltersAndRender();
        toast("تم ترتيب الخدمات من الأقرب لموقعك");
    }

    private void updateFeatureChipStyles() {
        styleToggleChip(binding.btnFeatOpenNow, openNowOnly);
        styleToggleChip(binding.btnFeatNearest, nearestSortEnabled);
        styleToggleChip(binding.btnFeatFavorites, favoritesOnlyMode);
    }

    private void styleToggleChip(Chip chip, boolean active) {
        if (active) {
            chip.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#0F6E56")));
            chip.setTextColor(Color.WHITE);
        } else {
            chip.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#C8F0E2")));
            chip.setTextColor(Color.parseColor("#002117"));
        }
    }

    // 6) بطاقة نبض المدينة وتسجيل نشاط
    private void initHighlightsAndBusinessButtons() {
        binding.btnOpenMarketBoard.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dynamicHelper.showMarketPricesDialog();
        });
        binding.btnSubmitReport.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dynamicHelper.showCitizenReportDialog("بلاغ مواطن");
        });
        binding.btnAddBusiness.setOnClickListener(v -> {
            closeDrawerIfOpen();
            requireGoogleSignIn(() -> ownerAdminHelper.showBusinessFormDialog(null));
        });
    }

    // 7) شرائح الطوارئ الفورية (الأساسية + طوارئ الغاز الديناميكية من السيرفر)
    private void initEmergencyChips() {
        binding.chipEmAmbulance.setOnClickListener(v -> {
            closeDrawerIfOpen();
            ShabramantModelsAndUtils.dialNumber(this, "123");
        });
        binding.chipEmPolice.setOnClickListener(v -> {
            closeDrawerIfOpen();
            ShabramantModelsAndUtils.dialNumber(this, "122");
        });
        binding.chipEmFire.setOnClickListener(v -> {
            closeDrawerIfOpen();
            ShabramantModelsAndUtils.dialNumber(this, "180");
        });
        binding.chipEmElectricity.setOnClickListener(v -> {
            closeDrawerIfOpen();
            ShabramantModelsAndUtils.dialNumber(this, "121");
        });
        binding.chipEmWater.setOnClickListener(v -> {
            closeDrawerIfOpen();
            ShabramantModelsAndUtils.dialNumber(this, "125");
        });
        updateGasEmergencyChip();
        preventDrawerCloseOnHorizontalScroll(binding.hsvSuperFeatures);
        preventDrawerCloseOnHorizontalScroll(binding.cardEmergencyStrip);
    }

    private void preventDrawerCloseOnHorizontalScroll(View view) {
        if (view == null) return;
        view.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN
                    || action == android.view.MotionEvent.ACTION_MOVE) {
                binding.drawerLayout.requestDisallowInterceptTouchEvent(true);
            } else if (action == android.view.MotionEvent.ACTION_UP) {
                binding.drawerLayout.requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                preventDrawerCloseOnHorizontalScroll(vg.getChildAt(i));
            }
        }
    }

    private void updateGasEmergencyChip() {
        if (gasEmergencyNumber.isEmpty()) {
            binding.chipEmGas.setVisibility(View.GONE);
        } else {
            binding.chipEmGas.setVisibility(View.VISIBLE);
            binding.chipEmGas.setOnClickListener(v -> {
                closeDrawerIfOpen();
                ShabramantModelsAndUtils.dialNumber(this, gasEmergencyNumber);
            });
        }
    }

    // ==================== جلب الأنشطة المعتمدة (Firestore + بديل السيرفر browse_category) ====================

    private void loadServicesByCategory(String category) {
        final String targetCategory = (category == null || category.trim().isEmpty()) ? "all" : category.trim();
        binding.tvStatus.setText("جاري تحديث الدليل الموثق...");
        (targetCategory.equals("all")
                ? db.collection("services").whereEqualTo("status", "approved")
                : db.collection("services")
                        .whereEqualTo("status", "approved")
                        .whereEqualTo("category", targetCategory))
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!favoritesOnlyMode && !targetCategory.equals(currentCategory)) return;

                    List<ServiceItem> items = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        ServiceItem item = ShabramantModelsAndUtils.parseBusinessDoc(doc, "approved");
                        if (item != null) items.add(item);
                    }
                    applyLoadedServices(items, true);
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    loadServicesViaBackendFallback(targetCategory);
                });
    }

    private void loadServicesViaBackendFallback(String category) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "browse_category");
            payload.put("category_hint", category);
        } catch (JSONException e) {
            handleServicesLoadError();
            return;
        }
        sendBackendRequest(payload, false, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                captureAdminFlag(json);
                if (!favoritesOnlyMode && !category.equals(currentCategory)) return;
                List<ServiceItem> items = ShabramantModelsAndUtils.parsePlacesArray(json.optJSONArray("places"));
                applyLoadedServices(items, true);
            }

            @Override
            public void onError(String message) {
                handleServicesLoadError();
            }
        });
    }

    private void applyLoadedServices(List<ServiceItem> items, boolean updateSyncTime) {
        loadedServices.clear();
        loadedServices.addAll(items);
        // ترتيب الموثق أولاً ثم المفتوح حالياً
        Collections.sort(loadedServices, (a, b) -> {
            if (a.verified != b.verified) return a.verified ? -1 : 1;
            boolean aOpen = Boolean.TRUE.equals(a.isOpen);
            boolean bOpen = Boolean.TRUE.equals(b.isOpen);
            if (aOpen != bOpen) return aOpen ? -1 : 1;
            return a.name.compareTo(b.name);
        });

        if (updateSyncTime) {
            long nowMs = System.currentTimeMillis();
            prefs.edit().putLong(KEY_LAST_SYNC_MS, nowMs).apply();
            binding.tvSyncBadge.setText("دليل شبرامنت • " + ShabramantModelsAndUtils.formatSyncTime(nowMs));
        }
        applyLocalFiltersAndRender();
    }

    private void handleServicesLoadError() {
        String lastSync = ShabramantModelsAndUtils.formatSyncTime(prefs.getLong(KEY_LAST_SYNC_MS, 0L));
        if (lastSync.isEmpty()) {
            binding.tvSyncBadge.setText("تعذر التحديث");
            binding.tvStatus.setText("تعذر قراءة الدليل — تأكد من الإنترنت وقواعد Firestore");
        } else {
            binding.tvSyncBadge.setText("آخر مزامنة • " + lastSync);
            binding.tvStatus.setText("تعذر التحديث — آخر مزامنة محفوظة: " + lastSync);
        }
        applyLocalFiltersAndRender();
    }

    private void clearAssistantExtras() {
        lastAssistantExtrasJson = null;
        if (dynamicHelper != null && binding != null) {
            dynamicHelper.removePreviousExtraCards(binding.llServicesContainer);
        }
    }

    private void applyLocalFiltersAndRender() {
        List<ServiceItem> sourceList = new ArrayList<>();

        if (favoritesOnlyMode) {
            Map<String, ServiceItem> uniqueFavs = new HashMap<>(savedFavoriteItems);
            for (ServiceItem item : loadedServices) {
                if (favoriteIds.contains(item.id)) {
                    uniqueFavs.put(item.id, item);
                }
            }
            sourceList.addAll(uniqueFavs.values());
        } else if (showingAssistantResults) {
            sourceList.addAll(assistantPlaces);
        } else {
            sourceList.addAll(loadedServices);
        }

        List<ServiceItem> filtered = new ArrayList<>();
        String query = currentSearchQuery.toLowerCase(Locale.ROOT);

        for (ServiceItem item : sourceList) {
            if (openNowOnly && !Boolean.TRUE.equals(item.isOpen)) continue;
            if (!showingAssistantResults && !query.isEmpty()) {
                StringBuilder hay = new StringBuilder();
                hay.append(item.name).append(' ')
                        .append(item.address).append(' ')
                        .append(item.phone).append(' ')
                        .append(item.description).append(' ')
                        .append(getCategoryLabel(item.category));
                for (ProductEntry p : item.products) {
                    hay.append(' ').append(p.name).append(' ').append(p.price).append(' ').append(p.unit);
                }
                if (!hay.toString().toLowerCase(Locale.ROOT).contains(query)) continue;
            }
            filtered.add(item);
        }

        if (nearestSortEnabled && userLocation != null) {
            Collections.sort(filtered, (a, b) -> {
                float da = distanceMetersFromUser(a.position);
                float dbDist = distanceMetersFromUser(b.position);
                return Float.compare(da, dbDist);
            });
        }

        displayedServices = filtered;
        renderMarkersOnly(filtered);
        binding.llServicesContainer.removeAllViews();

        int count = 0;
        for (ServiceItem item : filtered) {
            count++;
            sheetsHelper.addAnimatedServiceCard(binding.llServicesContainer, item, count * 35L);
        }

        if (!favoritesOnlyMode && !showingAssistantResults && dynamicHelper != null) {
            dynamicHelper.renderSponsoredAdBanner(binding.llServicesContainer, isAdminUser(auth.getCurrentUser()));
        }

        // عرض بطاقات بورصة الأسعار ونتائج الأقسام الراجعة من Gemini بعد removeAllViews حتى لا تُحذف
        boolean hasExtrasRendered = false;
        if (showingAssistantResults && !favoritesOnlyMode && lastAssistantExtrasJson != null) {
            dynamicHelper.handleAssistantResponseExtras(
                    lastAssistantExtrasJson, binding.llServicesContainer);
            hasExtrasRendered = true;
        }

        if (count > 0) {
            if (favoritesOnlyMode) {
                binding.tvStatus.setText("المفضلة: " + count + " نشاط");
            } else if (showingAssistantResults) {
                binding.tvStatus.setText(hasExtrasRendered
                        ? "نتائج Gemini من الدليل والأقسام: " + count
                        : "نتائج Gemini من الدليل: " + count);
            } else {
                binding.tvStatus.setText("متاح " + count + " نشاط موثق ومعتمد");
            }
        } else if (hasExtrasRendered) {
            binding.tvStatus.setText("نتائج مطابقة من بورصة الأسعار وأقسام التطبيق");
        } else if (favoritesOnlyMode) {
            binding.tvStatus.setText("لا توجد أماكن محفوظة في المفضلة بعد (اضغط ☆ على أي بطاقة)");
        } else if (!currentSearchQuery.isEmpty()) {
            binding.tvStatus.setText("اضغط زر البحث في الكيبورد أو اسأل بالصوت عبر Gemini");
        } else if (openNowOnly) {
            binding.tvStatus.setText("لا توجد أنشطة مفتوحة الآن في هذا القسم");
        } else {
            binding.tvStatus.setText("لا توجد أنشطة معتمدة بهذا القسم بعد — كن أول من يسجّل نشاطه");
        }
    }

    private void renderMarkersOnly(List<ServiceItem> items) {
        if (googleMap == null) return;
        googleMap.clear();
        for (ServiceItem item : items) {
            if (item.position != null) {
                String statusText = item.isOpen == null
                        ? (item.verified ? "نشاط موثق ✓" : "دليل شبرامنت")
                        : (item.isOpen ? "مفتوح الآن" : "مغلق حالياً");
                if (item.verified && item.isOpen != null) {
                    statusText = "موثق ✓ • " + statusText;
                }
                Marker m = googleMap.addMarker(new MarkerOptions()
                        .position(item.position)
                        .title(item.name)
                        .snippet(statusText + " • اضغط للتفاصيل"));
                if (m != null) m.setTag(item);
            }
        }
        for (ShabramantDynamicHelper.SectionItem report : approvedReports) {
            if (report.hasLocation()) {
                String st = report.status.toLowerCase(Locale.ROOT);
                float hue = "in_progress".equals(st) ? BitmapDescriptorFactory.HUE_AZURE
                        : ("resolved".equals(st) ? BitmapDescriptorFactory.HUE_GREEN
                        : BitmapDescriptorFactory.HUE_ORANGE);
                String snippet = ShabramantDynamicHelper.reportStatusLabelAr(report.status)
                        + (report.type.isEmpty() ? "" : " • " + report.type)
                        + " • اضغط للتفاصيل";
                Marker rm = googleMap.addMarker(new MarkerOptions()
                        .position(new LatLng(report.lat, report.lng))
                        .title("بلاغ: " + report.bestHeading())
                        .snippet(snippet)
                        .icon(BitmapDescriptorFactory.defaultMarker(hue)));
                if (rm != null) rm.setTag(report);
            }
        }
        redrawActiveRoutePolyline();
    }

    private void ensureRouteBanner() {
        if (routeBannerCard != null || binding == null) return;
        android.widget.FrameLayout mapOverlayHost = null;
        for (int i = 0; i < binding.mapCard.getChildCount(); i++) {
            View child = binding.mapCard.getChildAt(i);
            if (child instanceof android.widget.FrameLayout) {
                mapOverlayHost = (android.widget.FrameLayout) child;
                break;
            }
        }
        if (mapOverlayHost == null) {
            mapOverlayHost = binding.mapCard;
        }

        routeBannerCard = new com.google.android.material.card.MaterialCardView(this);
        android.widget.FrameLayout.LayoutParams flp = new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM);
        flp.setMargins(dp(10), 0, dp(10), dp(10));
        routeBannerCard.setLayoutParams(flp);
        routeBannerCard.setRadius(dp(16));
        routeBannerCard.setCardElevation(dp(8));
        routeBannerCard.setElevation(dp(8));
        routeBannerCard.setTranslationZ(dp(8));
        routeBannerCard.setClickable(true);
        routeBannerCard.setFocusable(true);
        routeBannerCard.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ShabramantModelsAndUtils.applyCardTheme(this, routeBannerCard);

        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
        container.setPadding(dp(10), dp(8), dp(10), dp(8));

        // 1) صف التوجيه الحي الأخضر (يحل محل صف المعاينة أثناء التتبع الحي لمنع أي تداخل بصري)
        navTurnBannerRow = new android.widget.LinearLayout(this);
        navTurnBannerRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        navTurnBannerRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        navTurnBannerRow.setPadding(dp(10), dp(7), dp(8), dp(7));
        navTurnBannerRow.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));
        android.graphics.drawable.GradientDrawable turnBg = new android.graphics.drawable.GradientDrawable();
        turnBg.setColor(Color.parseColor("#0F6E56"));
        turnBg.setCornerRadius(dp(12));
        navTurnBannerRow.setBackground(turnBg);

        tvNavTurnArrow = new TextView(this);
        tvNavTurnArrow.setText("⬆️");
        tvNavTurnArrow.setTextSize(19f);
        tvNavTurnArrow.setTextColor(Color.WHITE);
        android.widget.LinearLayout.LayoutParams arrowLp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        arrowLp.setMarginEnd(dp(8));
        tvNavTurnArrow.setLayoutParams(arrowLp);

        android.widget.LinearLayout turnTextCol = new android.widget.LinearLayout(this);
        turnTextCol.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams turnColLp = new android.widget.LinearLayout.LayoutParams(
                0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        turnColLp.setMarginEnd(dp(6));
        turnTextCol.setLayoutParams(turnColLp);

        tvNavTurnText = new TextView(this);
        tvNavTurnText.setText("اتبع المسار الأزرق");
        tvNavTurnText.setTextSize(12.5f);
        tvNavTurnText.setTypeface(null, android.graphics.Typeface.BOLD);
        tvNavTurnText.setTextColor(Color.WHITE);
        tvNavTurnText.setMaxLines(2);
        tvNavTurnText.setEllipsize(android.text.TextUtils.TruncateAt.END);

        tvNavTurnSub = new TextView(this);
        tvNavTurnSub.setText("");
        tvNavTurnSub.setTextSize(11f);
        tvNavTurnSub.setTextColor(Color.parseColor("#D1FAE5"));
        tvNavTurnSub.setMaxLines(1);
        tvNavTurnSub.setEllipsize(android.text.TextUtils.TruncateAt.END);

        turnTextCol.addView(tvNavTurnText);
        turnTextCol.addView(tvNavTurnSub);

        btnNavVoiceToggle = ShabramantModelsAndUtils.createActionButton(this, "🔊", "#14532D", "#FFFFFF");
        btnNavVoiceToggle.setMinimumWidth(dp(32));
        btnNavVoiceToggle.setMinWidth(dp(32));
        btnNavVoiceToggle.setMinimumHeight(0);
        btnNavVoiceToggle.setMinHeight(0);
        btnNavVoiceToggle.setPadding(0, 0, 0, 0);
        btnNavVoiceToggle.setInsetTop(0);
        btnNavVoiceToggle.setInsetBottom(0);
        android.widget.LinearLayout.LayoutParams voiceLp = new android.widget.LinearLayout.LayoutParams(dp(32), dp(32));
        voiceLp.setMarginEnd(dp(6));
        btnNavVoiceToggle.setLayoutParams(voiceLp);
        btnNavVoiceToggle.setOnClickListener(v -> {
            liveNavVoiceEnabled = !liveNavVoiceEnabled;
            if (!liveNavVoiceEnabled && tts != null) {
                tts.stop();
            }
            updateNavVoiceButtonUi();
            toast(liveNavVoiceEnabled ? "تم تفعيل التوجيه الصوتي" : "تم كتم التوجيه الصوتي");
        });

        com.google.android.material.button.MaterialButton btnNavClose =
                ShabramantModelsAndUtils.createActionButton(this, "✕", "#FEE2E2", "#991B1B");
        btnNavClose.setMinimumWidth(dp(32));
        btnNavClose.setMinWidth(dp(32));
        btnNavClose.setMinimumHeight(0);
        btnNavClose.setMinHeight(0);
        btnNavClose.setPadding(0, 0, 0, 0);
        btnNavClose.setInsetTop(0);
        btnNavClose.setInsetBottom(0);
        btnNavClose.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(32), dp(32)));
        btnNavClose.setOnClickListener(v -> clearInAppRoute());

        navTurnBannerRow.addView(tvNavTurnArrow);
        navTurnBannerRow.addView(turnTextCol);
        navTurnBannerRow.addView(btnNavVoiceToggle);
        navTurnBannerRow.addView(btnNavClose);
        navTurnBannerRow.setVisibility(View.GONE);

        // 2) صف المعاينة (يظهر قبل بدء التتبع الحي أو بعد إيقافه)
        routeTopRow = new android.widget.LinearLayout(this);
        routeTopRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        routeTopRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        routeTopRow.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));

        android.widget.LinearLayout info = new android.widget.LinearLayout(this);
        info.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams infoLp = new android.widget.LinearLayout.LayoutParams(
                0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        infoLp.setMarginEnd(dp(8));
        info.setLayoutParams(infoLp);

        tvRouteTitle = new TextView(this);
        tvRouteTitle.setTextSize(13f);
        tvRouteTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvRouteTitle.setMaxLines(1);
        tvRouteTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tvRouteTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(this));

        tvRouteMeta = new TextView(this);
        tvRouteMeta.setTextSize(11.5f);
        tvRouteMeta.setMaxLines(1);
        tvRouteMeta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tvRouteMeta.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(this));

        info.addView(tvRouteTitle);
        info.addView(tvRouteMeta);

        btnRouteModeToggle = ShabramantModelsAndUtils.createActionButton(this, "🚶", "#E1F5EE", "#0F6E56");
        btnRouteModeToggle.setMinimumWidth(dp(34));
        btnRouteModeToggle.setMinWidth(dp(34));
        btnRouteModeToggle.setMinimumHeight(0);
        btnRouteModeToggle.setMinHeight(0);
        btnRouteModeToggle.setPadding(0, 0, 0, 0);
        btnRouteModeToggle.setInsetTop(0);
        btnRouteModeToggle.setInsetBottom(0);
        android.widget.LinearLayout.LayoutParams modeLp = new android.widget.LinearLayout.LayoutParams(dp(34), dp(34));
        modeLp.setMarginEnd(dp(6));
        btnRouteModeToggle.setLayoutParams(modeLp);
        btnRouteModeToggle.setOnClickListener(v -> toggleRouteProfileMode());

        com.google.android.material.button.MaterialButton btnX =
                ShabramantModelsAndUtils.createActionButton(this, "✕", "#FEE2E2", "#991B1B");
        btnX.setMinimumWidth(dp(34));
        btnX.setMinWidth(dp(34));
        btnX.setMinimumHeight(0);
        btnX.setMinHeight(0);
        btnX.setPadding(0, 0, 0, 0);
        btnX.setInsetTop(0);
        btnX.setInsetBottom(0);
        btnX.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(34), dp(34)));
        btnX.setOnClickListener(v -> clearInAppRoute());

        routeTopRow.addView(info);
        routeTopRow.addView(btnRouteModeToggle);
        routeTopRow.addView(btnX);

        // 3) صف الأزرار السفلي
        android.widget.LinearLayout btnRow = new android.widget.LinearLayout(this);
        btnRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        btnRow.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));
        btnRow.setPadding(0, dp(8), 0, 0);

        btnRouteLiveNav = ShabramantModelsAndUtils.createActionButton(this, "ابدأ هنا ▶", "#1A73E8", "#FFFFFF");
        android.widget.LinearLayout.LayoutParams navLp = new android.widget.LinearLayout.LayoutParams(0, dp(36), 1f);
        navLp.setMarginEnd(dp(6));
        btnRouteLiveNav.setLayoutParams(navLp);
        btnRouteLiveNav.setOnClickListener(v -> toggleLiveNavigation());

        com.google.android.material.button.MaterialButton btnGm =
                ShabramantModelsAndUtils.createActionButton(this, "خرائط جوجل", "#0F6E56", "#FFFFFF");
        btnGm.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0, dp(36), 1f));
        btnGm.setOnClickListener(v -> {
            if (activeRouteExternalMaps != null) activeRouteExternalMaps.run();
        });

        btnRow.addView(btnRouteLiveNav);
        btnRow.addView(btnGm);

        container.addView(navTurnBannerRow);
        container.addView(routeTopRow);
        container.addView(btnRow);
        routeBannerCard.addView(container);
        routeBannerCard.setVisibility(View.GONE);
        mapOverlayHost.addView(routeBannerCard);
    }

    private void syncRouteBannerHeaderMode() {
        if (navTurnBannerRow != null) {
            navTurnBannerRow.setVisibility(liveNavActive ? View.VISIBLE : View.GONE);
        }
        if (routeTopRow != null) {
            routeTopRow.setVisibility(liveNavActive ? View.GONE : View.VISIBLE);
        }
        updateRouteModeToggleUi();
    }

    private void updateRouteModeToggleUi() {
        if (btnRouteModeToggle == null) return;
        if (activeRouteShortLocalMode) {
            btnRouteModeToggle.setText("🚶");
            btnRouteModeToggle.setContentDescription("أقصر مسار محلي — اضغط للتبديل للسيارة");
            btnRouteModeToggle.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E1F5EE")));
            btnRouteModeToggle.setTextColor(Color.parseColor("#0F6E56"));
        } else {
            btnRouteModeToggle.setText("🚗");
            btnRouteModeToggle.setContentDescription("مسار سيارة — اضغط للتبديل لأقصر مسار داخلي");
            btnRouteModeToggle.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
            btnRouteModeToggle.setTextColor(Color.parseColor("#1E40AF"));
        }
    }

    private void toggleRouteProfileMode() {
        if (activeRouteDest == null) return;
        activeRouteShortLocalMode = !activeRouteShortLocalMode;
        updateRouteModeToggleUi();
        toast(activeRouteShortLocalMode
                ? "تم التبديل إلى: أقصر مسار داخلي"
                : "تم التبديل إلى: مسار السيارة");
        Location loc = getBestFreshUserLocation();
        LatLng origin = loc != null ? new LatLng(loc.getLatitude(), loc.getLongitude()) : SHABRAMANT_CENTER;
        fetchAndDrawRoute(origin, loc != null, activeRouteDest, activeRouteLabel, activeRouteExternalMaps, false);
    }

    private Location getBestFreshUserLocation() {
        Location last = getLastKnownUserLocation();
        if (userLocation != null && last != null) {
            return userLocation.getTime() >= last.getTime() ? userLocation : last;
        }
        return last != null ? last : userLocation;
    }

    private void showRouteBannerCard() {
        ensureRouteBanner();
        if (routeBannerCard == null) return;
        syncRouteBannerHeaderMode();
        routeBannerCard.setVisibility(View.VISIBLE);
        routeBannerCard.setElevation(dp(8));
        routeBannerCard.setTranslationZ(dp(8));
        routeBannerCard.bringToFront();
        if (routeBannerCard.getChildCount() > 0) {
            routeBannerCard.getChildAt(0).requestLayout();
        }
        routeBannerCard.requestLayout();
        routeBannerCard.invalidate();
        if (routeBannerCard.getParent() instanceof View) {
            ((View) routeBannerCard.getParent()).requestLayout();
        }
    }

    private void updateNavVoiceButtonUi() {
        if (btnNavVoiceToggle == null) return;
        btnNavVoiceToggle.setText(liveNavVoiceEnabled ? "🔊" : "🔇");
    }

    private void startInAppRoute(@NonNull LatLng dest, @NonNull String label, @NonNull Runnable openExternalMaps) {
        if (googleMap == null) { openExternalMaps.run(); return; }
        stopLiveNavigation(false);
        binding.motionRoot.transitionToStart();
        Runnable run = () -> {
            if (isFinishing() || isDestroyed()) return;
            Location loc = getBestFreshUserLocation();
            if (loc != null) userLocation = loc;
            if (hasLocationPermission()) {
                try { googleMap.setMyLocationEnabled(true); } catch (SecurityException ignored) {}
            }
            LatLng origin = loc != null ? new LatLng(loc.getLatitude(), loc.getLongitude()) : SHABRAMANT_CENTER;
            float[] directRes = new float[1];
            Location.distanceBetween(origin.latitude, origin.longitude, dest.latitude, dest.longitude, directRes);
            // للمشاوير القصيرة داخل شبرامنت (≤ 1.5 كم) نستخدم أقصر مسار محلي لتفادي لفّات الاتجاه الواحد الخاطئة في OSM
            activeRouteShortLocalMode = directRes[0] <= 1500f;
            fetchAndDrawRoute(origin, loc != null, dest, label, openExternalMaps, false);
        };
        if (!hasLocationPermission()) { requestLocationPermission(run); return; }
        run.run();
    }

    private void fetchAndDrawRoute(@NonNull LatLng origin, boolean fromGps, @NonNull LatLng dest,
                                   @NonNull String label, Runnable openExternalMaps,
                                   boolean silentRecalc) {
        ensureRouteBanner();
        activeRouteDest = dest;
        activeRouteLabel = label;
        activeRouteExternalMaps = openExternalMaps;
        final boolean shortLocal = activeRouteShortLocalMode;

        if (!silentRecalc && routeBannerCard != null) {
            tvRouteTitle.setText("المسار إلى: " + label);
            tvRouteMeta.setText(fromGps ? "جاري حساب أقصر مسار من موقعك..." : "جاري حساب المسار من مركز شبرامنت...");
            updateLiveNavButtonUi();
            showRouteBannerCard();
            routeBannerCard.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && activeRouteDest != null) {
                    showRouteBannerCard();
                }
            }, 350L);
        }

        String primaryUrl;
        String fallbackUrl;
        if (shortLocal) {
            primaryUrl = String.format(Locale.US,
                    "https://routing.openstreetmap.de/routed-foot/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true&alternatives=true",
                    origin.longitude, origin.latitude, dest.longitude, dest.latitude);
            fallbackUrl = String.format(Locale.US,
                    "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true&alternatives=true",
                    origin.longitude, origin.latitude, dest.longitude, dest.latitude);
        } else {
            primaryUrl = String.format(Locale.US,
                    "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true&alternatives=true",
                    origin.longitude, origin.latitude, dest.longitude, dest.latitude);
            fallbackUrl = String.format(Locale.US,
                    "https://routing.openstreetmap.de/routed-car/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true&alternatives=true",
                    origin.longitude, origin.latitude, dest.longitude, dest.latitude);
        }

        executeOsrmRouteRequest(primaryUrl, fallbackUrl, origin, fromGps, dest, shortLocal, silentRecalc);
    }

    private void executeOsrmRouteRequest(@NonNull String url, String fallbackUrl,
                                         @NonNull LatLng origin, boolean fromGps, @NonNull LatLng dest,
                                         boolean shortLocal, boolean silentRecalc) {
        okhttp3.Request req = new okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", "ShabramantLive/1.0 (Android)")
                .get()
                .build();
        httpClient.newCall(req).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull okhttp3.Call c, @NonNull java.io.IOException e) {
                if (fallbackUrl != null) {
                    executeOsrmRouteRequest(fallbackUrl, null, origin, fromGps, dest, false, silentRecalc);
                } else if (!silentRecalc) {
                    runOnUiThread(() -> drawFallbackDirectRoute(origin, fromGps, dest));
                }
            }

            @Override
            public void onResponse(@NonNull okhttp3.Call c, @NonNull okhttp3.Response r) throws java.io.IOException {
                String body = "";
                try (okhttp3.ResponseBody rb = r.body()) { if (rb != null) body = rb.string(); }
                try {
                    JSONObject j = new JSONObject(body);
                    JSONArray routes = j.optJSONArray("routes");
                    if (routes != null && routes.length() > 0) {
                        JSONObject bestRt = pickBestOsrmRoute(routes, shortLocal);
                        if (bestRt != null) {
                            double distM = bestRt.optDouble("distance", 0);
                            double durS = bestRt.optDouble("duration", 0);
                            JSONArray coords = bestRt.getJSONObject("geometry").getJSONArray("coordinates");
                            List<LatLng> pts = new ArrayList<>();
                            for (int i = 0; i < coords.length(); i++) {
                                JSONArray pt = coords.getJSONArray(i);
                                pts.add(new LatLng(pt.getDouble(1), pt.getDouble(0)));
                            }
                            List<RouteStep> parsedSteps = parseOsrmRouteSteps(bestRt, pts);
                            if (pts.size() >= 2) {
                                runOnUiThread(() -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    if (activeRouteDest == null || !activeRouteDest.equals(dest)) return;
                                    activeRoutePoints.clear();
                                    activeRoutePoints.addAll(pts);
                                    liveNavRemainingPoints.clear();
                                    activeRouteSteps.clear();
                                    activeRouteSteps.addAll(parsedSteps);
                                    activeRouteStepIndex = 0;
                                    redrawActiveRoutePolyline();
                                    showRouteBannerCard();
                                    if (!silentRecalc && !liveNavActive) {
                                        fitRouteBounds(pts);
                                        long mins = Math.max(1L, Math.round(durS / 60.0));
                                        String modeTag = shortLocal ? " • أقصر مسار" : " • سيارة";
                                        if (tvRouteMeta != null) {
                                            tvRouteMeta.setText((fromGps ? "من موقعك • " : "من شبرامنت • ")
                                                    + ShabramantModelsAndUtils.formatDistance((float) distM)
                                                    + " • ~" + mins + " د" + modeTag);
                                        }
                                    } else if (liveNavActive) {
                                        Location curLoc = getBestFreshUserLocation();
                                        if (curLoc != null) {
                                            int idx = findNearestRoutePointIndex(curLoc);
                                            updateTrimmedRoutePolyline(curLoc, idx);
                                            updateLiveNavTurnGuidance(curLoc, idx, false);
                                        } else {
                                            showInitialTurnBanner();
                                        }
                                    }
                                });
                                return;
                            }
                        }
                    }
                } catch (Exception ignored) {}

                if (fallbackUrl != null) {
                    executeOsrmRouteRequest(fallbackUrl, null, origin, fromGps, dest, false, silentRecalc);
                } else if (!silentRecalc) {
                    runOnUiThread(() -> drawFallbackDirectRoute(origin, fromGps, dest));
                }
            }
        });
    }

    private JSONObject pickBestOsrmRoute(@NonNull JSONArray routes, boolean preferShortest) {
        JSONObject best = null;
        double bestMetric = Double.MAX_VALUE;
        for (int i = 0; i < routes.length(); i++) {
            JSONObject rt = routes.optJSONObject(i);
            if (rt == null) continue;
            double dist = rt.optDouble("distance", Double.MAX_VALUE);
            double dur = rt.optDouble("duration", Double.MAX_VALUE);
            double metric = preferShortest ? dist : dur;
            if (best == null || metric < bestMetric) {
                best = rt;
                bestMetric = metric;
            }
        }
        return best;
    }

    private List<RouteStep> parseOsrmRouteSteps(@NonNull JSONObject routeObj, @NonNull List<LatLng> routePts) {
        List<RouteStep> stepsOut = new ArrayList<>();
        JSONArray legs = routeObj.optJSONArray("legs");
        if (legs == null || routePts.isEmpty()) return stepsOut;

        int searchFrom = 0;
        float[] tmp = new float[1];

        for (int li = 0; li < legs.length(); li++) {
            JSONObject leg = legs.optJSONObject(li);
            if (leg == null) continue;
            JSONArray steps = leg.optJSONArray("steps");
            if (steps == null) continue;

            for (int si = 0; si < steps.length(); si++) {
                JSONObject stepObj = steps.optJSONObject(si);
                if (stepObj == null) continue;
                JSONObject maneuver = stepObj.optJSONObject("maneuver");
                if (maneuver == null) continue;

                String type = maneuver.optString("type", "").trim().toLowerCase(Locale.ROOT);
                String modifier = maneuver.optString("modifier", "").trim().toLowerCase(Locale.ROOT);
                int exitNum = maneuver.optInt("exit", 0);
                String street = stepObj.optString("name", "").trim();
                if ("null".equalsIgnoreCase(street)) street = "";

                if ("depart".equals(type)) continue;
                if (("new name".equals(type) || "continue".equals(type))
                        && (modifier.isEmpty() || "straight".equals(modifier))) {
                    continue;
                }

                JSONArray locArr = maneuver.optJSONArray("location");
                if (locArr == null || locArr.length() < 2) continue;
                LatLng stepLatLng = new LatLng(locArr.optDouble(1), locArr.optDouble(0));

                String[] formatted = buildArabicStepInstruction(type, modifier, street, exitNum);
                RouteStep rs = new RouteStep(stepLatLng, type, formatted[1], formatted[0]);

                int bestIdx = searchFrom;
                float bestDist = Float.MAX_VALUE;
                boolean foundClose = false;
                for (int pi = searchFrom; pi < routePts.size(); pi++) {
                    LatLng rp = routePts.get(pi);
                    Location.distanceBetween(stepLatLng.latitude, stepLatLng.longitude, rp.latitude, rp.longitude, tmp);
                    if (tmp[0] < bestDist) {
                        bestDist = tmp[0];
                        bestIdx = pi;
                        if (bestDist <= 30f) foundClose = true;
                    } else if (foundClose && tmp[0] > 70f) {
                        break;
                    }
                }
                rs.routePointIndex = bestIdx;
                searchFrom = bestIdx;
                stepsOut.add(rs);
            }
        }
        return stepsOut;
    }

    private String[] buildArabicStepInstruction(@NonNull String type, @NonNull String modifier,
                                                @NonNull String street, int exitNum) {
        String arrow = "⬆️";
        String base = "استمر للأمام";

        if ("arrive".equals(type)) {
            return new String[]{"🏁", activeRouteLabel.isEmpty() ? "الوصول إلى وجهتك" : ("الوصول إلى " + activeRouteLabel)};
        } else if ("roundabout".equals(type) || "rotary".equals(type) || "roundabout turn".equals(type)) {
            arrow = "🔄";
            base = exitNum > 0 ? ("ادخل الدوار واخرج من المخرج رقم " + exitNum) : "ادخل الدوار";
        } else if ("exit roundabout".equals(type) || "exit rotary".equals(type)) {
            arrow = "↗️";
            base = "اخرج من الدوار";
        } else if ("fork".equals(type)) {
            if (modifier.contains("left")) {
                arrow = "↖️";
                base = "الزم اليسار عند التفرع";
            } else {
                arrow = "↗️";
                base = "الزم اليمين عند التفرع";
            }
        } else if ("off ramp".equals(type)) {
            if (modifier.contains("left")) {
                arrow = "↖️";
                base = "اسلك المخرج يساراً";
            } else {
                arrow = "↗️";
                base = "اسلك المخرج يميناً";
            }
        } else if ("merge".equals(type)) {
            arrow = "⬆️";
            base = "اندمج في الطريق";
        } else {
            switch (modifier) {
                case "uturn":
                    arrow = "↩️";
                    base = "اعمل دوران للخلف";
                    break;
                case "sharp right":
                    arrow = "➡️";
                    base = "انعطف يميناً بحدة";
                    break;
                case "right":
                    arrow = "➡️";
                    base = "اتجه يميناً";
                    break;
                case "slight right":
                    arrow = "↗️";
                    base = "الزم اليمين قليلاً";
                    break;
                case "sharp left":
                    arrow = "⬅️";
                    base = "انعطف يساراً بحدة";
                    break;
                case "left":
                    arrow = "⬅️";
                    base = "اتجه يساراً";
                    break;
                case "slight left":
                    arrow = "↖️";
                    base = "الزم اليسار قليلاً";
                    break;
                default:
                    arrow = "⬆️";
                    base = "استمر للأمام";
                    break;
            }
        }

        String text = street.isEmpty() ? base : (base + " إلى " + street);
        return new String[]{arrow, text};
    }

    private void drawFallbackDirectRoute(@NonNull LatLng origin, boolean fromGps, @NonNull LatLng dest) {
        if (isFinishing() || isDestroyed()) return;
        if (activeRouteDest == null || !activeRouteDest.equals(dest)) return;
        activeRoutePoints.clear();
        activeRoutePoints.add(origin);
        activeRoutePoints.add(dest);
        liveNavRemainingPoints.clear();
        activeRouteSteps.clear();
        activeRouteStepIndex = 0;
        redrawActiveRoutePolyline();
        showRouteBannerCard();
        if (!liveNavActive) {
            fitRouteBounds(activeRoutePoints);
            float[] res = new float[1];
            Location.distanceBetween(origin.latitude, origin.longitude, dest.latitude, dest.longitude, res);
            if (tvRouteMeta != null) {
                tvRouteMeta.setText((fromGps ? "من موقعك • " : "من شبرامنت • ")
                        + ShabramantModelsAndUtils.formatDistance(res[0]) + " (مسار مباشر)");
            }
        }
    }

    private void toggleLiveNavigation() {
        if (liveNavActive) {
            stopLiveNavigation(true);
            return;
        }
        if (googleMap == null || activeRouteDest == null) return;
        if (!hasLocationPermission()) {
            requestLocationPermission(this::startLiveNavigation);
            return;
        }
        startLiveNavigation();
    }

    private void startLiveNavigation() {
        if (googleMap == null || activeRouteDest == null || !hasLocationPermission()) return;
        liveNavActive = true;
        liveNavCameraFollow = true;
        liveNavArrivedAnnounced = false;
        activeRouteStepIndex = 0;
        for (RouteStep rs : activeRouteSteps) {
            rs.announcedFar = false;
            rs.announcedNear = false;
        }
        lastRouteRecalcElapsedMs = SystemClock.elapsedRealtime();
        binding.motionRoot.transitionToStart();
        try { googleMap.setMyLocationEnabled(true); } catch (SecurityException ignored) {}
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateLiveNavButtonUi();
        updateNavVoiceButtonUi();
        showInitialTurnBanner();
        showRouteBannerCard();
        startLiveNavLocationUpdates();

        Location initLoc = getBestFreshUserLocation();
        if (initLoc != null) {
            int idx = findNearestRoutePointIndex(initLoc);
            updateTrimmedRoutePolyline(initLoc, idx);
            updateLiveNavTurnGuidance(initLoc, idx, false);
            updateLiveNavCamera(initLoc);
        } else if (fusedLocationClient != null) {
            try {
                fusedLocationClient.getLastLocation().addOnSuccessListener(this, lastLoc -> {
                    if (lastLoc != null && liveNavActive && !isFinishing() && !isDestroyed()) {
                        onLiveNavLocationUpdate(lastLoc);
                    }
                });
            } catch (SecurityException ignored) {
            }
        }
        toast("بدأ التتبع الحي داخل الخريطة");
        if (liveNavVoiceEnabled && ttsReady && tts != null && !activeRouteLabel.isEmpty()) {
            tts.speak("بدأ التتبع الحي إلى " + activeRouteLabel,
                    TextToSpeech.QUEUE_FLUSH, null, "shabramant_nav_start");
        }
    }

    private void showInitialTurnBanner() {
        if (tvNavTurnArrow == null || tvNavTurnText == null) return;
        if (!activeRouteSteps.isEmpty() && activeRouteStepIndex < activeRouteSteps.size()) {
            RouteStep step = activeRouteSteps.get(activeRouteStepIndex);
            tvNavTurnArrow.setText(step.arrow);
            tvNavTurnText.setText(step.instructionAr);
        } else {
            tvNavTurnArrow.setText("⬆️");
            tvNavTurnText.setText(activeRouteLabel.isEmpty() ? "اتبع المسار الأزرق" : ("توجّه نحو " + activeRouteLabel));
        }
        if (tvNavTurnSub != null) {
            tvNavTurnSub.setText(activeRouteLabel.isEmpty() ? "تتبع حي نشط" : ("إلى: " + activeRouteLabel));
        }
    }

    private void stopLiveNavigation(boolean resetCamera) {
        boolean wasActive = liveNavActive;
        liveNavActive = false;
        liveNavCameraFollow = true;
        liveNavRemainingPoints.clear();
        stopLiveNavLocationUpdates();
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateLiveNavButtonUi();
        syncRouteBannerHeaderMode();
        if (routeBannerCard != null && routeBannerCard.getVisibility() == View.VISIBLE) {
            showRouteBannerCard();
        }
        redrawActiveRoutePolyline();
        if (wasActive && resetCamera) {
            if (!activeRoutePoints.isEmpty()) fitRouteBounds(activeRoutePoints);
            toast("تم إيقاف التتبع الحي");
        }
    }

    private void updateLiveNavButtonUi() {
        if (btnRouteLiveNav == null) return;
        if (liveNavActive) {
            btnRouteLiveNav.setText("إيقاف التتبع ■");
            btnRouteLiveNav.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#DC2626")));
        } else {
            btnRouteLiveNav.setText("ابدأ هنا ▶");
            btnRouteLiveNav.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#1A73E8")));
        }
        btnRouteLiveNav.setTextColor(Color.WHITE);
    }

    private void startLiveNavLocationUpdates() {
        if (!hasLocationPermission()) return;
        if (fusedLocationClient == null) {
            fusedLocationClient = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(this);
        }
        if (liveNavLocationCallback == null) {
            liveNavLocationCallback = new com.google.android.gms.location.LocationCallback() {
                @Override
                public void onLocationResult(@NonNull com.google.android.gms.location.LocationResult result) {
                    Location loc = result.getLastLocation();
                    if (loc != null) onLiveNavLocationUpdate(loc);
                }
            };
        }
        com.google.android.gms.location.LocationRequest req =
                new com.google.android.gms.location.LocationRequest.Builder(
                        com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, 2000L)
                        .setMinUpdateIntervalMillis(1000L)
                        .setMinUpdateDistanceMeters(3f)
                        .build();
        try {
            fusedLocationClient.removeLocationUpdates(liveNavLocationCallback);
            fusedLocationClient.requestLocationUpdates(req, liveNavLocationCallback, Looper.getMainLooper());
        } catch (SecurityException ignored) {
        }
    }

    private void stopLiveNavLocationUpdates() {
        if (fusedLocationClient != null && liveNavLocationCallback != null) {
            fusedLocationClient.removeLocationUpdates(liveNavLocationCallback);
        }
    }

    private void onLiveNavLocationUpdate(@NonNull Location loc) {
        if (!liveNavActive || activeRouteDest == null || isFinishing() || isDestroyed()) return;
        userLocation = loc;

        float[] directRes = new float[1];
        Location.distanceBetween(loc.getLatitude(), loc.getLongitude(),
                activeRouteDest.latitude, activeRouteDest.longitude, directRes);
        float directDistM = directRes[0];

        int nearestIdx = findNearestRoutePointIndex(loc);
        float distToRouteM = Float.MAX_VALUE;
        float remainingM = directDistM;
        if (nearestIdx >= 0 && activeRoutePoints.size() >= 2) {
            float[] tmp = new float[1];
            LatLng nearestPt = activeRoutePoints.get(nearestIdx);
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(),
                    nearestPt.latitude, nearestPt.longitude, tmp);
            distToRouteM = tmp[0];

            // مسح الجزء المقطوع من الخط الأزرق خلف المستخدم بسلاسة وبدون وميض
            updateTrimmedRoutePolyline(loc, nearestIdx);

            float sumM = distToRouteM;
            for (int i = nearestIdx; i < activeRoutePoints.size() - 1; i++) {
                LatLng a = activeRoutePoints.get(i);
                LatLng b = activeRoutePoints.get(i + 1);
                Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, tmp);
                sumM += tmp[0];
            }
            remainingM = sumM;
        }

        // تحديث التوجيه النصي والصوتي للمنعطف القادم
        updateLiveNavTurnGuidance(loc, nearestIdx, true);

        // إعادة حساب المسار تلقائياً عبر OSRM المجاني إذا ابتعد المستخدم أكثر من 70 متراً عن الخط
        long nowElapsed = SystemClock.elapsedRealtime();
        if (distToRouteM > 70f && directDistM > 40f && (nowElapsed - lastRouteRecalcElapsedMs) > 15000L) {
            lastRouteRecalcElapsedMs = nowElapsed;
            fetchAndDrawRoute(new LatLng(loc.getLatitude(), loc.getLongitude()), true,
                    activeRouteDest, activeRouteLabel, activeRouteExternalMaps, true);
        }

        float fallbackSpeed = activeRouteShortLocalMode ? 1.4f : 6.0f;
        float speedMs = (loc.hasSpeed() && loc.getSpeed() >= 1.2f) ? loc.getSpeed() : fallbackSpeed;
        long etaMin = Math.max(1L, Math.round((remainingM / speedMs) / 60.0));
        String distText = ShabramantModelsAndUtils.formatDistance(remainingM);
        if (tvRouteMeta != null) {
            tvRouteMeta.setText("تتبع حي • متبقي " + distText + " • ~" + etaMin + " د");
        }
        if (tvNavTurnSub != null) {
            String destPart = activeRouteLabel.isEmpty() ? "" : (" • " + activeRouteLabel);
            tvNavTurnSub.setText("متبقي " + distText + " • ~" + etaMin + " د" + destPart);
        }

        if (liveNavCameraFollow) {
            updateLiveNavCamera(loc);
        }

        if (directDistM <= 25f && !liveNavArrivedAnnounced) {
            liveNavArrivedAnnounced = true;
            String destName = activeRouteLabel.isEmpty() ? "وجهتك" : activeRouteLabel;
            if (tvRouteMeta != null) tvRouteMeta.setText("لقد وصلت إلى وجهتك ✓");
            toast("لقد وصلت إلى " + destName + " ✓");
            if (liveNavVoiceEnabled && ttsReady && tts != null) {
                tts.speak("لقد وصلت إلى " + destName,
                        TextToSpeech.QUEUE_FLUSH, null, "shabramant_arrived");
            }
            stopLiveNavigation(false);
        }
    }

    private void updateTrimmedRoutePolyline(@NonNull Location loc, int nearestIdx) {
        if (nearestIdx < 0 || activeRoutePoints.size() < 2) return;
        int startVertex = nearestIdx;
        if (nearestIdx + 1 < activeRoutePoints.size()) {
            LatLng curPt = activeRoutePoints.get(nearestIdx);
            LatLng nextPt = activeRoutePoints.get(nearestIdx + 1);
            float[] dUserNext = new float[1];
            float[] dSeg = new float[1];
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), nextPt.latitude, nextPt.longitude, dUserNext);
            Location.distanceBetween(curPt.latitude, curPt.longitude, nextPt.latitude, nextPt.longitude, dSeg);
            if (dUserNext[0] < dSeg[0]) {
                startVertex = nearestIdx + 1;
            }
        }
        liveNavRemainingPoints.clear();
        liveNavRemainingPoints.add(new LatLng(loc.getLatitude(), loc.getLongitude()));
        for (int i = startVertex; i < activeRoutePoints.size(); i++) {
            liveNavRemainingPoints.add(activeRoutePoints.get(i));
        }
        if (liveNavRemainingPoints.size() >= 2) {
            if (activeRouteOutlinePolyline != null && activeRoutePolyline != null) {
                activeRouteOutlinePolyline.setPoints(liveNavRemainingPoints);
                activeRoutePolyline.setPoints(liveNavRemainingPoints);
            } else {
                redrawActiveRoutePolyline();
            }
        }
    }

    private void updateLiveNavTurnGuidance(@NonNull Location loc, int nearestIdx, boolean allowVoice) {
        if (tvNavTurnArrow == null || tvNavTurnText == null) return;
        if (activeRouteSteps.isEmpty()) {
            showInitialTurnBanner();
            return;
        }

        float[] tmp = new float[1];
        // تخطي المنعطفات التي عبرها المستخدم بالفعل مع الإبقاء على خطوة الوصول الأخيرة
        while (activeRouteStepIndex < activeRouteSteps.size() - 1) {
            RouteStep curStep = activeRouteSteps.get(activeRouteStepIndex);
            boolean passedByIndex = nearestIdx >= 0 && curStep.routePointIndex >= 0
                    && nearestIdx > curStep.routePointIndex;
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(),
                    curStep.location.latitude, curStep.location.longitude, tmp);
            boolean passedClose = curStep.announcedNear && tmp[0] < 22f;
            if (passedByIndex || passedClose) {
                activeRouteStepIndex++;
            } else {
                break;
            }
        }

        if (activeRouteStepIndex >= activeRouteSteps.size()) return;
        RouteStep step = activeRouteSteps.get(activeRouteStepIndex);

        // حساب المسافة الفعلية على المسار حتى المنعطف القادم
        float distToStepM;
        if (nearestIdx >= 0 && step.routePointIndex >= nearestIdx && step.routePointIndex < activeRoutePoints.size()) {
            LatLng p0 = activeRoutePoints.get(nearestIdx);
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), p0.latitude, p0.longitude, tmp);
            float sum = tmp[0];
            for (int i = nearestIdx; i < step.routePointIndex; i++) {
                LatLng a = activeRoutePoints.get(i);
                LatLng b = activeRoutePoints.get(i + 1);
                Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, tmp);
                sum += tmp[0];
            }
            distToStepM = sum;
        } else {
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(),
                    step.location.latitude, step.location.longitude, tmp);
            distToStepM = tmp[0];
        }

        tvNavTurnArrow.setText(step.arrow);
        String distLabel = distToStepM <= 25f
                ? "الآن"
                : ("بعد " + ShabramantModelsAndUtils.formatDistance(distToStepM));
        tvNavTurnText.setText(distLabel + " • " + step.instructionAr);

        if (!allowVoice || !liveNavVoiceEnabled || !ttsReady || tts == null) return;
        if ("arrive".equals(step.type)) return;

        if (!step.announcedNear && distToStepM <= 60f && distToStepM > 10f) {
            step.announcedNear = true;
            step.announcedFar = true;
            tts.speak("الآن، " + step.instructionAr,
                    TextToSpeech.QUEUE_FLUSH, null, "shabramant_turn_near");
        } else if (!step.announcedFar && distToStepM <= 220f && distToStepM > 70f) {
            step.announcedFar = true;
            int roundedM = Math.max(50, Math.round(distToStepM / 50f) * 50);
            tts.speak("بعد " + roundedM + " متر، " + step.instructionAr,
                    TextToSpeech.QUEUE_FLUSH, null, "shabramant_turn_far");
        }
    }

    private int findNearestRoutePointIndex(@NonNull Location loc) {
        if (activeRoutePoints.isEmpty()) return -1;
        int bestIdx = 0;
        float bestDist = Float.MAX_VALUE;
        float[] res = new float[1];
        for (int i = 0; i < activeRoutePoints.size(); i++) {
            LatLng p = activeRoutePoints.get(i);
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), p.latitude, p.longitude, res);
            if (res[0] < bestDist) {
                bestDist = res[0];
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private void updateLiveNavCamera(@NonNull Location loc) {
        if (googleMap == null) return;
        float bearing = googleMap.getCameraPosition().bearing;
        if (loc.hasBearing() && loc.getSpeed() > 0.8f) {
            bearing = loc.getBearing();
        } else {
            int idx = findNearestRoutePointIndex(loc);
            if (idx >= 0 && idx + 1 < activeRoutePoints.size()) {
                LatLng nextPt = activeRoutePoints.get(Math.min(idx + 2, activeRoutePoints.size() - 1));
                Location targetLoc = new Location("route");
                targetLoc.setLatitude(nextPt.latitude);
                targetLoc.setLongitude(nextPt.longitude);
                bearing = loc.bearingTo(targetLoc);
                if (bearing < 0f) bearing += 360f;
            }
        }
        CameraPosition navPos = new CameraPosition.Builder()
                .target(new LatLng(loc.getLatitude(), loc.getLongitude()))
                .zoom(18f)
                .tilt(50f)
                .bearing(bearing)
                .build();
        googleMap.animateCamera(CameraUpdateFactory.newCameraPosition(navPos), 750, null);
    }

    private void redrawActiveRoutePolyline() {
        if (activeRouteOutlinePolyline != null) { activeRouteOutlinePolyline.remove(); activeRouteOutlinePolyline = null; }
        if (activeRoutePolyline != null) { activeRoutePolyline.remove(); activeRoutePolyline = null; }
        List<LatLng> drawPts = (liveNavActive && liveNavRemainingPoints.size() >= 2)
                ? liveNavRemainingPoints : activeRoutePoints;
        if (googleMap == null || drawPts.size() < 2) return;
        boolean darkMap = Boolean.TRUE.equals(lastAppliedMapDarkMode) || googleMap.getMapType() == GoogleMap.MAP_TYPE_HYBRID;
        int outlineColor = Color.parseColor(darkMap ? "#0B3B8C" : "#1557B0");
        int coreColor = Color.parseColor(darkMap ? "#38BDF8" : "#4285F4");
        activeRouteOutlinePolyline = googleMap.addPolyline(new com.google.android.gms.maps.model.PolylineOptions()
                .addAll(drawPts)
                .width(dp(9))
                .color(outlineColor)
                .geodesic(true)
                .startCap(new com.google.android.gms.maps.model.RoundCap())
                .endCap(new com.google.android.gms.maps.model.RoundCap())
                .jointType(com.google.android.gms.maps.model.JointType.ROUND)
                .zIndex(19f));
        activeRoutePolyline = googleMap.addPolyline(new com.google.android.gms.maps.model.PolylineOptions()
                .addAll(drawPts)
                .width(dp(5))
                .color(coreColor)
                .geodesic(true)
                .startCap(new com.google.android.gms.maps.model.RoundCap())
                .endCap(new com.google.android.gms.maps.model.RoundCap())
                .jointType(com.google.android.gms.maps.model.JointType.ROUND)
                .zIndex(20f));
        if (activeRouteDest != null && routeBannerCard != null && routeBannerCard.getVisibility() != View.VISIBLE) {
            showRouteBannerCard();
        }
    }

    private void fitRouteBounds(@NonNull List<LatLng> pts) {
        if (googleMap == null || pts.isEmpty()) return;
        try {
            com.google.android.gms.maps.model.LatLngBounds.Builder b = new com.google.android.gms.maps.model.LatLngBounds.Builder();
            for (LatLng p : pts) b.include(p);
            googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), dp(72)), 900, null);
        } catch (Exception e) {
            if (activeRouteDest != null) flyCameraTo(activeRouteDest, 15.5f, 35f, 0f);
        }
    }

    private ShabramantDynamicHelper.SectionItem findActiveAdForBusiness(ServiceItem item) {
        if (item == null || dynamicHelper == null) return null;
        List<ServiceItem> single = Collections.singletonList(item);
        for (ShabramantDynamicHelper.SectionItem ad : dynamicHelper.getApprovedAds()) {
            if (findMatchingBizForAd(single, ad) != null) return ad;
        }
        return null;
    }

    private void openSponsoredAdProfile(@NonNull ShabramantDynamicHelper.SectionItem ad) {
        ServiceItem match = findMatchingBizForAd(loadedServices, ad);
        if (match != null) { sheetsHelper.showBusinessProfileDialog(match, ad); return; }
        db.collection("services").whereEqualTo("status", "approved").limit(300).get()
            .addOnSuccessListener(snap -> {
                if (isFinishing() || isDestroyed()) return;
                List<ServiceItem> all = new ArrayList<>();
                for (QueryDocumentSnapshot d : snap) {
                    ServiceItem it = ShabramantModelsAndUtils.parseBusinessDoc(d, "approved");
                    if (it != null) all.add(it);
                }
                ServiceItem m2 = findMatchingBizForAd(all, ad);
                if (m2 != null) sheetsHelper.showBusinessProfileDialog(m2, ad);
                else openFallbackAdProfile(ad);
            })
            .addOnFailureListener(e -> { if (!isFinishing() && !isDestroyed()) openFallbackAdProfile(ad); });
    }

    private void openFallbackAdProfile(@NonNull ShabramantDynamicHelper.SectionItem ad) {
        List<ProductEntry> prods = new ArrayList<>();
        if (!ad.price.isEmpty()) prods.add(new ProductEntry(ad.bestHeading(), ad.price, ad.unit));
        LatLng pos = ad.hasLocation() ? new LatLng(ad.lat, ad.lng) : null;
        ServiceItem adBiz = new ServiceItem(
                "ad_" + ad.id, "", ad.bestHeading(), "إعلان ممول ★",
                ad.phone, ad.whatsapp, ad.bestLocation(), ad.bestContent(),
                "", prods, false, null, false, "approved", "",
                ad.imageUrl, ad.imageUrl, pos, "sponsored_ad", 0.0, ad.linkUrl);
        sheetsHelper.showBusinessProfileDialog(adBiz);
    }

    private ServiceItem findMatchingBizForAd(List<ServiceItem> list, ShabramantDynamicHelper.SectionItem ad) {
        if (list == null || list.isEmpty()) return null;
        String p1 = normPhoneTail(ad.phone), p2 = normPhoneTail(ad.whatsapp), adNorm = normArText(ad.bestHeading());
        ServiceItem bySub = null, byWord = null;
        int bestScore = 0;
        String stops = " شركه محل مركز مؤسسه مكتب للتجاره تجاره شبرامنت فرع عرض اعلان ";
        String[] adWords = adNorm.split("\\s+");
        for (ServiceItem it : list) {
            String ip1 = normPhoneTail(it.phone), ip2 = normPhoneTail(it.whatsapp);
            if ((p1.length() >= 8 && (p1.equals(ip1) || p1.equals(ip2))) || (p2.length() >= 8 && (p2.equals(ip1) || p2.equals(ip2)))) return it;
            String itNorm = normArText(it.name);
            if (!adNorm.isEmpty() && !itNorm.isEmpty()) {
                if (itNorm.contains(adNorm) || adNorm.contains(itNorm)) bySub = it;
                else {
                    int sc = 0;
                    for (String w : adWords) if (w.length() >= 4 && !stops.contains(" " + w + " ") && itNorm.contains(w)) sc++;
                    if (sc > bestScore) { bestScore = sc; byWord = it; }
                }
            }
        }
        return bySub != null ? bySub : byWord;
    }

    private String normPhoneTail(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
            else if (c >= '\u0660' && c <= '\u0669') sb.append((char) ('0' + (c - '\u0660')));
            else if (c >= '\u06F0' && c <= '\u06F9') sb.append((char) ('0' + (c - '\u06F0')));
        }
        String d = sb.toString();
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    private String normArText(String s) {
        if (s == null) return "";
        return s.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[\\u064B-\\u065F\\u0670]", "")
                .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
                .replace('ة', 'ه').replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي');
    }

    private void clearInAppRoute() {
        stopLiveNavigation(false);
        if (activeRouteOutlinePolyline != null) { activeRouteOutlinePolyline.remove(); activeRouteOutlinePolyline = null; }
        if (activeRoutePolyline != null) { activeRoutePolyline.remove(); activeRoutePolyline = null; }
        activeRoutePoints.clear();
        liveNavRemainingPoints.clear();
        activeRouteSteps.clear();
        activeRouteStepIndex = 0;
        activeRouteDest = null;
        activeRouteLabel = "";
        if (routeBannerCard != null) routeBannerCard.setVisibility(View.GONE);
    }

    // ==================== بطاقة البلاغات المعتمدة ====================

    private void initReportCardControls() {
        binding.cardCityReports.setOnClickListener(v -> {
            if (!approvedReports.isEmpty()) {
                sheetsHelper.showReportDetailBottomSheet(approvedReports.get(currentReportCardIndex));
            }
        });
        binding.tvReportCounter.setOnClickListener(v -> {
            if (approvedReports.size() > 1) {
                currentReportCardIndex = (currentReportCardIndex + 1) % approvedReports.size();
                updateReportCardUi();
            }
        });
        binding.btnReportViewAll.setOnClickListener(v ->
                dynamicHelper.showApprovedReportsListDialog("all"));
    }

    private void updateReportCardUi() {
        if (binding == null) return;
        if (approvedReports.isEmpty()) {
            binding.cardCityReports.setVisibility(View.GONE);
            return;
        }
        if (currentReportCardIndex < 0 || currentReportCardIndex >= approvedReports.size()) {
            currentReportCardIndex = 0;
        }
        ShabramantDynamicHelper.SectionItem report = approvedReports.get(currentReportCardIndex);
        ShabramantModelsAndUtils.applyCardTheme(this, binding.cardCityReports);

        String st = report.status.toLowerCase(Locale.ROOT);
        boolean night = ShabramantModelsAndUtils.isNightMode(this);
        int effectTheme = ReportEffectView.resolveThemeFromReport(
                report.type, report.bestHeading(), report.status);
        int effectAccentColor = ReportEffectView.getCardStrokeColor(effectTheme, night);
        binding.reportEffectBg.setReportTheme(effectTheme);
        binding.cardCityReports.setStrokeColor(effectAccentColor);
        binding.cardCityReports.setStrokeWidth(dp(1));

        String pillBgHex = "in_progress".equals(st) ? (night ? "#1E3A5F" : "#DBEAFE")
                : ("resolved".equals(st) ? (night ? "#0F4C3C" : "#DCFCE7")
                : (night ? "#3B2A10" : "#FEF3C7"));
        String pillTextHex = "in_progress".equals(st) ? (night ? "#93C5FD" : "#1E40AF")
                : ("resolved".equals(st) ? (night ? "#6EE7B7" : "#166534")
                : (night ? "#FCD34D" : "#92400E"));
        int iconRes = "resolved".equals(st) ? android.R.drawable.checkbox_on_background
                : ("in_progress".equals(st) ? android.R.drawable.ic_menu_recent_history
                : android.R.drawable.ic_dialog_alert);

        binding.vReportAccentBar.setBackgroundColor(effectAccentColor);
        binding.cardReportIconBg.setCardBackgroundColor(Color.parseColor(pillBgHex));
        binding.ivReportIcon.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(binding.ivReportIcon, ColorStateList.valueOf(Color.parseColor(pillTextHex)));

        binding.tvReportStatusPill.setText(ShabramantDynamicHelper.reportStatusLabelAr(report.status));
        binding.tvReportStatusPill.setTextColor(Color.parseColor(pillTextHex));
        binding.tvReportStatusPill.setBackground(ShabramantModelsAndUtils.createPillBackground(this, pillBgHex));

        String dateStr = ShabramantDynamicHelper.formatReportFriendlyDate(
                !report.updatedAt.isEmpty() ? report.updatedAt : report.createdAt);
        StringBuilder meta = new StringBuilder();
        if (report.pinned) meta.append("عاجل • ");
        if (!report.type.isEmpty()) meta.append(report.type);
        if (!dateStr.isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(dateStr);
        }
        binding.tvReportTypeMeta.setText(meta.length() > 0 ? meta.toString() : "شبرامنت");

        binding.tvReportCardTitle.setText(report.bestHeading());
        String sub = !report.adminNote.isEmpty()
                ? "رد الإدارة: " + report.adminNote
                : (!report.bestLocation().isEmpty() ? report.bestLocation()
                : (!report.bestContent().isEmpty() ? report.bestContent() : "اضغط لعرض التفاصيل"));
        binding.tvReportCardSub.setText(sub);

        if (approvedReports.size() > 1) {
            binding.tvReportCounter.setVisibility(View.VISIBLE);
            binding.tvReportCounter.setText((currentReportCardIndex + 1) + " / " + approvedReports.size());
            binding.tvReportCounter.setTextColor(ShabramantModelsAndUtils.primaryTextColor(this));
            binding.tvReportCounter.setBackground(
                    ShabramantModelsAndUtils.createPillBackground(this, night ? "#242B35" : "#E5E7EB"));
        } else {
            binding.tvReportCounter.setVisibility(View.GONE);
        }

        binding.cardCityReports.setVisibility(View.VISIBLE);
    }

    // ==================== المفضلة ====================

    private void toggleFavorite(ServiceItem item) {
        if (favoriteIds.contains(item.id)) {
            favoriteIds.remove(item.id);
            savedFavoriteItems.remove(item.id);
            toast("تمت الإزالة من المفضلة");
        } else {
            favoriteIds.add(item.id);
            savedFavoriteItems.put(item.id, item);
            toast("تم الحفظ في المفضلة");
        }
        ShabramantModelsAndUtils.persistFavorites(prefs, favoriteIds, savedFavoriteItems);
        applyLocalFiltersAndRender();
    }

    // ==================== المساعد الصوتي (Gemini + دليل شبرامنت + البورصة والأقسام) ====================

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(Locale.forLanguageTag("ar-EG"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    res = tts.setLanguage(Locale.forLanguageTag("ar"));
                }
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    private void initVoiceButton() {
        binding.cardAssistantReply.setOnClickListener(v -> {
            if (tts != null && tts.isSpeaking()) {
                tts.stop();
                toast("تم إيقاف الصوت");
            }
        });

        binding.fabVoice.setOnClickListener(v -> {
            if (tts != null) tts.stop();
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
                return;
            }
            if (!isListening) startVoiceListening();
            else stopVoiceListening();
        });
    }

    private void startVoiceListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("خدمة التعرف على الصوت غير متوفرة بالجهاز");
            return;
        }
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() { stopPulse(); }
                @Override public void onError(int error) {
                    stopPulse();
                    binding.tvStatus.setText("حاول التحدث مرة أخرى");
                }
                @Override public void onResults(Bundle results) {
                    stopPulse();
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        sendQueryToAssistant(matches.get(0));
                    }
                }
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
        }

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
        speechRecognizer.startListening(intent);
        isListening = true;
        binding.fabVoice.setText("بسمعك...");
        binding.fabVoice.animate().scaleX(1.08f).scaleY(1.08f).setDuration(250).start();
    }

    private void stopVoiceListening() {
        if (speechRecognizer != null) speechRecognizer.stopListening();
        stopPulse();
    }

    private void stopPulse() {
        isListening = false;
        binding.fabVoice.setText("اسأل");
        binding.fabVoice.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
    }

    private void sendQueryToAssistant(String spokenText) {
        String cleanQuery = spokenText == null ? "" : spokenText.trim();
        if (cleanQuery.isEmpty()) return;

        if (tts != null) tts.stop();
        binding.tvStatus.setText("جاري سؤال Gemini في دليل شبرامنت: " + cleanQuery);
        TransitionManager.beginDelayedTransition(binding.sheetCard, new AutoTransition());
        binding.cardAssistantReply.setVisibility(View.VISIBLE);
        binding.tvAssistantReply.setText("جاري البحث في دليل شبرامنت الموثق...");

        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "assistant");
            payload.put("query", cleanQuery);
            payload.put("category_hint", dynamicHelper.resolveAssistantCategoryHint(cleanQuery, currentCategory));
            attachUserLocation(payload);
            if (!chatHistory.isEmpty()) {
                JSONArray histArr = new JSONArray();
                for (JSONObject msg : chatHistory) histArr.put(msg);
                payload.put("history", histArr);
            }
        } catch (JSONException e) {
            showAssistantReply("حدث خطأ أثناء تجهيز السؤال.", null, "حدث خطأ أثناء تجهيز السؤال");
            return;
        }

        sendBackendRequest(payload, false, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                captureAdminFlag(json);
                String reply = json.optString("reply_ar", "مفيش نتيجة مطابقة دلوقتي في الدليل.");
                LatLng target = null;
                if (!json.isNull("lat") && !json.isNull("lng")) {
                    double lat = json.optDouble("lat");
                    double lng = json.optDouble("lng");
                    if (ShabramantModelsAndUtils.isFiniteCompat(lat)
                            && ShabramantModelsAndUtils.isFiniteCompat(lng)) {
                        target = new LatLng(lat, lng);
                    }
                }

                appendHistory("user", cleanQuery);
                appendHistory("assistant", reply);

                List<ServiceItem> places = ShabramantModelsAndUtils.parsePlacesArray(json.optJSONArray("places"));
                JSONArray mpArr = json.optJSONArray("market_prices");
                JSONArray secArr = json.optJSONArray("section_items");
                boolean hasExtras = (mpArr != null && mpArr.length() > 0)
                        || (secArr != null && secArr.length() > 0);

                if (!places.isEmpty() || hasExtras) {
                    assistantPlaces.clear();
                    assistantPlaces.addAll(places);
                    showingAssistantResults = true;
                    favoritesOnlyMode = false;
                    lastAssistantQuery = currentSearchQuery;
                    lastAssistantExtrasJson = hasExtras ? json : null;
                    updateFeatureChipStyles();
                    applyLocalFiltersAndRender();
                    showAssistantReply(reply, target, null);
                } else {
                    clearAssistantExtras();
                    showAssistantReply(reply, target, "تم الرد من Gemini • لا توجد بطاقات مطابقة في الدليل");
                }
            }

            @Override
            public void onError(String message) {
                showAssistantReply(message, null, "تعذر التواصل مع Gemini — حاول مرة أخرى");
            }
        });
    }

    private void sendBackendRequest(JSONObject payload, boolean requireToken, BackendCallback callback) {
        dynamicHelper.postAction(payload, requireToken, new ShabramantDynamicHelper.JsonCallback() {
            @Override
            public void onSuccess(@NonNull JSONObject json) {
                callback.onSuccess(json);
            }

            @Override
            public void onError(@NonNull String message) {
                callback.onError(message);
            }
        });
    }

    private void attachUserLocation(JSONObject payload) throws JSONException {
        Location loc = userLocation != null ? userLocation : getLastKnownUserLocation();
        if (loc != null) {
            userLocation = loc;
            payload.put("user_lat", loc.getLatitude());
            payload.put("user_lng", loc.getLongitude());
        }
    }

    private void appendHistory(String role, String text) {
        try {
            JSONObject msg = new JSONObject();
            msg.put("role", role);
            msg.put("text", text.length() > 260 ? text.substring(0, 260) : text);
            chatHistory.add(msg);
            while (chatHistory.size() > 6) {
                chatHistory.remove(0);
            }
        } catch (JSONException ignored) {
        }
    }

    private void showAssistantReply(String reply, LatLng target, String statusOverride) {
        if (isFinishing() || isDestroyed()) return;
        if (statusOverride != null && !statusOverride.trim().isEmpty()) {
            binding.tvStatus.setText(statusOverride);
        }
        TransitionManager.beginDelayedTransition(binding.sheetCard, new AutoTransition());
        binding.cardAssistantReply.setVisibility(View.VISIBLE);
        binding.tvAssistantReply.setText(reply);

        if (ttsReady && tts != null) {
            tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "shabramant_reply");
        }
        if (target != null) {
            binding.motionRoot.transitionToStart();
            flyCameraTo(target, 17.5f, 55f, 20f);
        }
    }

    // ==================== أدوات الموقع والاختصارات ====================

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocationPermission(Runnable onGranted) {
        pendingLocationAction = onGranted;
        locationPermissionLauncher.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    private Location getLastKnownUserLocation() {
        if (!hasLocationPermission()) return null;
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) return null;
        Location best = null;
        try {
            Location gps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            Location net = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (gps != null && net != null) {
                best = gps.getTime() >= net.getTime() ? gps : net;
            } else {
                best = gps != null ? gps : net;
            }
        } catch (SecurityException ignored) {
        }
        return best;
    }

    private float distanceMetersFromUser(LatLng target) {
        if (userLocation == null || target == null) return Float.MAX_VALUE;
        float[] res = new float[1];
        Location.distanceBetween(
                userLocation.getLatitude(), userLocation.getLongitude(),
                target.latitude, target.longitude, res);
        return res[0];
    }

    private void toast(String msg) {
        ShabramantModelsAndUtils.toast(this, msg);
    }

    private int dp(int value) {
        return ShabramantModelsAndUtils.dp(this, value);
    }

    // ==================== التبديل الرسمي المباشر للخريطة (ليل/نهار + نفق) ====================

    private void initSmartMapThemeController() {
        mapSensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (mapSensorManager != null) {
            ambientLightSensor = mapSensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (binding != null) {
                binding.mapCard.setForceDarkAllowed(false);
            }
            View mapFragView = findViewById(R.id.map_fragment);
            if (mapFragView != null) {
                mapFragView.setForceDarkAllowed(false);
            }
        }
    }

    private void scheduleMapThemeResumeConfirm() {
        mapThemeHandler.removeCallbacks(mapResumeConfirmRunnable);
        mapThemeHandler.postDelayed(mapResumeConfirmRunnable, MAP_RESUME_CONFIRM_DELAY_MS);
    }

    private void startSmartMapThemeMonitoring() {
        long nowElapsed = SystemClock.elapsedRealtime();
        // نصفر حالة النفق دائماً عند الرجوع للتطبيق حتى لا تفتح الخريطة سوداء بالنهار
        tunnelDarkActive = false;
        if (lastMapPausedElapsedMs > 0L && (nowElapsed - lastMapPausedElapsedMs) > TUNNEL_PAUSE_RESET_MS) {
            hasSeenOutdoorDaylight = false;
        }
        cancelPendingTunnelSwitch();
        // نطبق الوضع الصحيح فوراً ثم نؤكده بعد اكتمال ربط سطح الخريطة حتى لا يغلبه الوضع الليلي للهاتف
        evaluateAndApplyMapTheme(true);
        scheduleMapThemeResumeConfirm();

        if (mapSensorManager != null && ambientLightSensor != null) {
            mapSensorManager.unregisterListener(mapLightSensorListener);
            mapSensorManager.registerListener(
                    mapLightSensorListener, ambientLightSensor, SensorManager.SENSOR_DELAY_NORMAL);
        }
        mapThemeHandler.removeCallbacks(mapSunCheckRunnable);
        mapThemeHandler.postDelayed(mapSunCheckRunnable, MAP_SUN_CHECK_INTERVAL_MS);
    }

    private void stopSmartMapThemeMonitoring() {
        lastMapPausedElapsedMs = SystemClock.elapsedRealtime();
        if (mapSensorManager != null) {
            mapSensorManager.unregisterListener(mapLightSensorListener);
        }
        cancelPendingTunnelSwitch();
        mapThemeHandler.removeCallbacks(mapResumeConfirmRunnable);
        mapThemeHandler.removeCallbacks(mapSunCheckRunnable);
    }

    private void cancelPendingTunnelSwitch() {
        if (pendingTunnelRunnable != null) {
            mapThemeHandler.removeCallbacks(pendingTunnelRunnable);
            pendingTunnelRunnable = null;
        }
        pendingTunnelDarkState = null;
    }

    private void handleAmbientLightLux(float lux) {
        if (isNightBySun()) {
            cancelPendingTunnelSwitch();
            return;
        }

        if (lux >= OUTDOOR_DAYLIGHT_LUX) {
            hasSeenOutdoorDaylight = true;
        }

        if (!tunnelDarkActive) {
            if (hasSeenOutdoorDaylight && lux <= TUNNEL_ENTER_LUX) {
                if (!Boolean.TRUE.equals(pendingTunnelDarkState)) {
                    scheduleTunnelSwitch(true, TUNNEL_ENTER_DELAY_MS);
                }
            } else if (Boolean.TRUE.equals(pendingTunnelDarkState) && lux > TUNNEL_ENTER_LUX) {
                cancelPendingTunnelSwitch();
            }
        } else {
            if (lux >= TUNNEL_EXIT_LUX) {
                if (!Boolean.FALSE.equals(pendingTunnelDarkState)) {
                    scheduleTunnelSwitch(false, TUNNEL_EXIT_DELAY_MS);
                }
            } else if (Boolean.FALSE.equals(pendingTunnelDarkState) && lux < TUNNEL_EXIT_LUX) {
                cancelPendingTunnelSwitch();
            }
        }
    }

    private void scheduleTunnelSwitch(boolean targetDark, long delayMs) {
        cancelPendingTunnelSwitch();
        long nowElapsed = SystemClock.elapsedRealtime();
        long sinceLast = nowElapsed - lastTunnelSwitchElapsedMs;
        long effectiveDelay = delayMs;
        if (lastTunnelSwitchElapsedMs > 0L && sinceLast < TUNNEL_SWITCH_COOLDOWN_MS) {
            effectiveDelay = Math.max(delayMs, TUNNEL_SWITCH_COOLDOWN_MS - sinceLast);
        }
        pendingTunnelDarkState = targetDark;
        pendingTunnelRunnable = () -> {
            pendingTunnelRunnable = null;
            pendingTunnelDarkState = null;
            if (isFinishing() || isDestroyed()) return;
            tunnelDarkActive = targetDark;
            lastTunnelSwitchElapsedMs = SystemClock.elapsedRealtime();
            evaluateAndApplyMapTheme(false);
        };
        mapThemeHandler.postDelayed(pendingTunnelRunnable, effectiveDelay);
    }

    private void evaluateAndApplyMapTheme(boolean forceApply) {
        if (googleMap == null || isFinishing() || isDestroyed()) return;
        boolean shouldBeDark = isNightBySun() || tunnelDarkActive;
        if (!forceApply && lastAppliedMapDarkMode != null && lastAppliedMapDarkMode == shouldBeDark) {
            return;
        }
        lastAppliedMapDarkMode = shouldBeDark;
        googleMap.setMapColorScheme(shouldBeDark ? MapColorScheme.DARK : MapColorScheme.LIGHT);
        redrawActiveRoutePolyline();
    }

    /**
     * حساب وقت الشروق والغروب الفلكي بدقة حسب إحداثيات المستخدم (أو مركز شبرامنت افتراضياً)
     * لتتحول الخريطة لليلي عند الغروب وتعود للنهاري تلقائياً عند الشروق طوال العام.
     */
    private boolean isNightBySun() {
        Location refLoc = userLocation != null ? userLocation : getLastKnownUserLocation();
        double lat = refLoc != null ? refLoc.getLatitude() : SHABRAMANT_CENTER.latitude;
        double lng = refLoc != null ? refLoc.getLongitude() : SHABRAMANT_CENTER.longitude;

        Calendar cal = Calendar.getInstance();
        int dayOfYear = cal.get(Calendar.DAY_OF_YEAR);
        double tzOffsetMin = cal.getTimeZone().getOffset(cal.getTimeInMillis()) / 60000.0;

        double gamma = (2.0 * Math.PI / 365.0) * (dayOfYear - 1);
        double eqTime = 229.18 * (
                0.000075
                + 0.001868 * Math.cos(gamma)
                - 0.032077 * Math.sin(gamma)
                - 0.014615 * Math.cos(2.0 * gamma)
                - 0.040849 * Math.sin(2.0 * gamma)
        );
        double decl = 0.006918
                - 0.399912 * Math.cos(gamma)
                + 0.070257 * Math.sin(gamma)
                - 0.006758 * Math.cos(2.0 * gamma)
                + 0.000907 * Math.sin(2.0 * gamma)
                - 0.002697 * Math.cos(3.0 * gamma)
                + 0.001480 * Math.sin(3.0 * gamma);

        double latRad = Math.toRadians(lat);
        double zenithRad = Math.toRadians(90.833);
        double cosHa = (Math.cos(zenithRad) / (Math.cos(latRad) * Math.cos(decl)))
                - (Math.tan(latRad) * Math.tan(decl));

        if (cosHa > 1.0) return true;
        if (cosHa < -1.0) return false;

        double haDeg = Math.toDegrees(Math.acos(cosHa));
        double sunriseLocalMin = 720.0 - 4.0 * (lng + haDeg) - eqTime + tzOffsetMin;
        double sunsetLocalMin = 720.0 - 4.0 * (lng - haDeg) - eqTime + tzOffsetMin;
        double nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60.0
                + cal.get(Calendar.MINUTE)
                + (cal.get(Calendar.SECOND) / 60.0);

        return nowMin < sunriseLocalMin || nowMin >= sunsetLocalMin;
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        evaluateAndApplyMapTheme(true);
        scheduleMapThemeResumeConfirm();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null) {
            binding.reportEffectBg.resumeEffect();
        }
        startSmartMapThemeMonitoring();
        if (dynamicHelper != null) dynamicHelper.resumeAdAutoRotate();
        if (liveNavActive) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            startLiveNavLocationUpdates();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopLiveNavLocationUpdates();
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (dynamicHelper != null) dynamicHelper.stopAdAutoRotate();
        stopSmartMapThemeMonitoring();
        if (binding != null) {
            binding.reportEffectBg.pauseEffect();
        }
    }

    @Override
    protected void onDestroy() {
        stopLiveNavigation(false);
        if (dynamicHelper != null) dynamicHelper.stopAdAutoRotate();
        stopSmartMapThemeMonitoring();
        super.onDestroy();
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
            speechRecognizer = null;
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
    }
}
