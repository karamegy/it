package io.github.karamegy.it;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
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
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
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
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.appupdate.AppUpdateOptions;
import com.google.android.play.core.install.InstallStateUpdatedListener;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.InstallStatus;
import com.google.android.play.core.install.model.UpdateAvailability;
import com.google.android.play.core.review.ReviewManager;
import com.google.android.play.core.review.ReviewManagerFactory;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.google.firebase.firestore.DocumentSnapshot;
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
    private static final String KEY_NOTIF_PERM_REQUESTED = "notif_perm_requested_v1";
    private static final String EXTRA_NOTIF_HANDLED = "shabramant_notif_handled";
    private static final String EXTRA_DEEPLINK_HANDLED = "shabramant_deeplink_handled";
    private static final String KEY_LAST_REVIEW_PROMPT_MS = "last_review_prompt_ms";
    private static final String KEY_POSITIVE_EVENTS_COUNT = "positive_engagement_events";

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
    private ShabramantMapClusterHelper mapClusterHelper;
    private AppUpdateManager appUpdateManager;
    private InstallStateUpdatedListener appUpdateListener;
    private String pendingDeepLinkReportId = "";
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private GoogleSignInClient googleSignInClient;
    private OkHttpClient httpClient;
    private ShabramantDynamicHelper dynamicHelper;
    private ShabramantSheetsHelper sheetsHelper;
    private ShabramantOwnerAdminHelper ownerAdminHelper;
    private ShabramantChatHelper chatHelper;
    private ShabramantCommerceHelper commerceHelper;
    private ShabramantCityHubHelper cityHubHelper;
    private ShabramantCommunityCoreHelper communityCoreHelper;
    private ShabramantCommunityServicesHelper communityServicesHelper;
    private ShabramantSocialProfileHelper socialProfileHelper;
    private ShabramantKaramAiHelper karamAiHelper;
    private SpeechRecognizer speechRecognizer;
    private TextToSpeech tts;
    private SharedPreferences prefs;

    private final Map<Integer, String> chipToCategory = new HashMap<>();
    private final List<ServiceItem> loadedServices = new ArrayList<>();
    private final List<ServiceItem> assistantPlaces = new ArrayList<>();
    private final List<ShabramantGeminiCommunityBridge.CommunityMatch> lastGeminiCommunityMatches = new ArrayList<>();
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

    // إعدادات التبديل الرسمي المباشر للخريطة (ليل/نهار فلكي ثابت + دخول النفق فقط أثناء القيادة الحية بسرعة مركبة)
    private static final float OUTDOOR_DAYLIGHT_LUX = 3500f;
    private static final float TUNNEL_ENTER_LUX = 4f;
    private static final float TUNNEL_EXIT_LUX = 250f;
    private static final float TUNNEL_MIN_VEHICLE_SPEED_MPS = 4.0f; // ~14.4 كم/س
    private static final long TUNNEL_ENTER_DELAY_MS = 6000L;
    private static final long TUNNEL_EXIT_DELAY_MS = 2500L;
    private static final long TUNNEL_SWITCH_COOLDOWN_MS = 15_000L;
    private static final long TUNNEL_PAUSE_RESET_MS = 60_000L;
    private static final long MAP_RESUME_CONFIRM_DELAY_MS = 500L;
    private static final long MAP_SUN_CHECK_INTERVAL_MS = 60_000L;

    private SensorManager mapSensorManager;
    private Sensor ambientLightSensor;
    private final Handler mapThemeHandler = new Handler(Looper.getMainLooper());
    private boolean hasSeenOutdoorDaylight = false;
    private boolean tunnelDarkActive = false;
    private float smoothedAmbientLux = -1f;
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
    private com.google.android.gms.maps.model.Polyline activeRoutePolyline, activeRouteOutlinePolyline, activeRouteTailPolyline;
    private final List<LatLng> activeRoutePoints = new ArrayList<>();
    private int activeRouteRequestSeq = 0;
    private int offRouteConsecutiveCount = 0;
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
    private android.widget.LinearLayout routeTopRow;
    private android.graphics.drawable.GradientDrawable routeNavActiveBg;
    private com.google.android.material.button.MaterialButton btnRouteModeToggle;
    private boolean activeRouteShortLocalMode = false;
    private String lastPreviewRouteMeta = "";
    private String lastLiveTurnInstruction = "";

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

    private static final class RouteProjection {
        final int segmentIndex;
        final LatLng snappedPoint;
        final float distanceMeters;

        RouteProjection(int segmentIndex, LatLng snappedPoint, float distanceMeters) {
            this.segmentIndex = segmentIndex;
            this.snappedPoint = snappedPoint;
            this.distanceMeters = distanceMeters;
        }
    }
    private static final class PendingNotificationRoute {
        final String notifId;
        final String type;
        final String screen;
        final String serviceId;
        final String category;
        final String title;
        final String body;

        PendingNotificationRoute(String notifId, String type, String screen,
                                 String serviceId, String category, String title, String body) {
            this.notifId = notifId == null ? "" : notifId;
            this.type = type == null ? "" : type;
            this.screen = screen == null ? "" : screen;
            this.serviceId = serviceId == null ? "" : serviceId;
            this.category = category == null ? "" : category;
            this.title = title == null ? "" : title;
            this.body = body == null ? "" : body;
        }
    }

    private Runnable pendingLocationAction;
    private Runnable pendingPostLoginAction;
    private boolean notifReceiverRegistered = false;
    private String lastHandledNotifKey = "";
    private PendingNotificationRoute pendingNotificationRoute;

    private final BroadcastReceiver notifUpdatedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isFinishing() || isDestroyed() || binding == null) return;
            updateNotificationBadgeUi();
            if (NotificationHelper.getUnreadCount(MainActivity.this) > 0) {
                binding.btnHeaderAlerts.animate()
                        .scaleX(1.15f)
                        .scaleY(1.15f)
                        .setDuration(140L)
                        .withEndAction(() -> {
                            if (binding != null && !isFinishing() && !isDestroyed()) {
                                binding.btnHeaderAlerts.animate()
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .setDuration(140L)
                                        .start();
                            }
                        })
                        .start();
            }
        }
    };

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (isFinishing() || isDestroyed()) return;
                if (Boolean.TRUE.equals(granted)) {
                    syncNotificationTokenAndTopics(false);
                    updateNotificationBadgeUi();
                    toast("تم تفعيل إشعارات شبرامنت لايف");
                }
            });

    private final ActivityResultLauncher<IntentSenderRequest> inAppUpdateLauncher =
            registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                // في التحديث المرن (FLEXIBLE) يستمر المستخدم باستخدام التطبيق بشكل طبيعي
            });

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
                if (uri == null) {
                    if (karamAiHelper != null) karamAiHelper.clearPendingPhotoPick();
                    if (socialProfileHelper != null) socialProfileHelper.clearPendingPhotoPick();
                    if (communityCoreHelper != null) communityCoreHelper.clearPendingPhotoPick();
                    if (communityServicesHelper != null) communityServicesHelper.clearPendingPhotoPick();
                    if (dynamicHelper != null) dynamicHelper.clearPendingImagePick();
                    return;
                }
                if (karamAiHelper != null && karamAiHelper.isWaitingForPhoto()) {
                    karamAiHelper.handlePickedPhotoUri(uri);
                    return;
                }
                if (socialProfileHelper != null && socialProfileHelper.handlePickedImage(uri)) {
                    return;
                }
                if (communityCoreHelper != null && communityCoreHelper.handlePickedImage(uri)) {
                    return;
                }
                if (communityServicesHelper != null && communityServicesHelper.handlePickedImage(uri)) {
                    return;
                }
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
        if (savedInstanceState == null) {
            ShabramantCinematicSplash.showIfNeeded(this);
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.drawerLayout, (v, insets) -> {
            Insets sysBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            binding.headerContainer.setPadding(
                    dp(10) + sysBars.left, sysBars.top + dp(12), dp(10) + sysBars.right, dp(8));
            binding.sheetCard.setContentPadding(0, 0, 0, sysBars.bottom);
            View drawerScroll = binding.navigationDrawer.getChildAt(0);
            if (drawerScroll != null) {
                drawerScroll.setPadding(
                        dp(16) + sysBars.left, sysBars.top + dp(16), dp(16) + sysBars.right, sysBars.bottom + dp(20));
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
        initExpansionHelpers();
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
        ShabramantFeatureControls.fetchFromCloud(this, () -> {
            if (!isFinishing() && !isDestroyed() && binding != null) {
                applyLocalFiltersAndRender();
            }
        });
        commerceHelper.syncFlashDealsAndCoupons(() -> {
            if (!isFinishing() && !isDestroyed() && binding != null) {
                applyLocalFiltersAndRender();
            }
        });
        cityHubHelper.syncTransportRoutes();
        ShabramantGeminiCommunityBridge.prefetchAllCollectionsAsync(this);
        ShabramantWidgetProvider.refreshAllWidgets(this);
        updateAccountUi();
        updateNotificationBadgeUi();
        requestNotificationPermissionIfNeeded();
        ensureUidAuth();
        handleNotificationIntent(getIntent());
        handleDeepLinkIntent(getIntent());
        checkForPlayInAppUpdates();
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleNotificationIntent(intent);
        handleDeepLinkIntent(intent);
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
                            syncNotificationTokenAndTopics(false);
                        }
                        dispatchPendingAdminNotificationIfReady();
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
                            ShabramantWidgetProvider.updateCachedSnapshot(MainActivity.this, text, null);
                        } else {
                            binding.cardCityAlert.setVisibility(View.GONE);
                        }
                    }

                    @Override
                    public void onHighlightsChanged(@NonNull String summary, @NonNull String updatedLabel) {
                        if (binding == null || isFinishing() || isDestroyed()) return;
                        if (!summary.trim().isEmpty()) {
                            binding.tvHighlightsSummary.setText(summary);
                            ShabramantWidgetProvider.updateCachedSnapshot(MainActivity.this, null, summary);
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
                        if (!pendingDeepLinkReportId.isEmpty()) {
                            String targetId = pendingDeepLinkReportId;
                            for (ShabramantDynamicHelper.SectionItem rep : approvedReports) {
                                if (targetId.equals(rep.id)) {
                                    pendingDeepLinkReportId = "";
                                    sheetsHelper.showReportDetailBottomSheet(rep);
                                    break;
                                }
                            }
                        }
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
                    @Override public void onRequestImagePick() {
                        if (karamAiHelper != null) karamAiHelper.clearPendingPhotoPick();
                        if (socialProfileHelper != null) socialProfileHelper.clearPendingPhotoPick();
                        if (communityCoreHelper != null) communityCoreHelper.clearPendingPhotoPick();
                        if (communityServicesHelper != null) communityServicesHelper.clearPendingPhotoPick();
                        imagePickerLauncher.launch("image/*");
                    }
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
                return isAdminUser(auth.getCurrentUser()) || hasAdminPermission("reports");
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

            @Override
            public void onReportBusinessAbuse(@NonNull ServiceItem item) {
                if (dynamicHelper != null) {
                    dynamicHelper.showAbuseReportDialog("نشاط تجاري", item.id, item.name);
                }
            }

            @Override
            public void onReportItemAbuse(@NonNull ShabramantDynamicHelper.SectionItem report) {
                if (dynamicHelper != null) {
                    dynamicHelper.showAbuseReportDialog("بلاغ مواطن", report.id, report.bestHeading());
                }
            }

            @Override
            public boolean isSignedInWithGoogle() {
                return MainActivity.this.isSignedInWithGoogle();
            }

            @Override
            public void onRequireGoogleSignIn(@NonNull Runnable afterLogin) {
                requireGoogleSignIn(afterLogin);
            }

            @Override
            public void onPositiveEngagementEvent() {
                recordPositiveEngagementAndMaybeReview();
            }

            @Override
            public void onStartPrivateChat(@NonNull ServiceItem item) {
                if (chatHelper != null) chatHelper.openPrivateChatWithBusiness(item);
            }

            @Override
            public boolean hasCouponForBusiness(@NonNull ServiceItem item) {
                return commerceHelper != null && commerceHelper.hasCouponForBusiness(item);
            }

            @Override
            public void onOpenBusinessCoupon(@NonNull ServiceItem item) {
                if (commerceHelper != null) commerceHelper.openCouponForBusiness(item);
            }

            @Override
            public void onTrackBusinessMetric(@NonNull String serviceId, @NonNull String metric) {
                if (commerceHelper != null) commerceHelper.trackBusinessMetric(serviceId, metric);
            }

            @Override
            public void onShareToPublicGroup(@NonNull ServiceItem item, ProductEntry product, String resolvedImgUrl) {
                if (socialProfileHelper != null) {
                    socialProfileHelper.showShareBusinessOrProductToGroup(item, product, resolvedImgUrl);
                }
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
                        if (karamAiHelper != null) karamAiHelper.clearPendingPhotoPick();
                        if (dynamicHelper != null) dynamicHelper.clearPendingImagePick();
                        if (socialProfileHelper != null) socialProfileHelper.clearPendingPhotoPick();
                        if (communityCoreHelper != null) communityCoreHelper.clearPendingPhotoPick();
                        if (communityServicesHelper != null) communityServicesHelper.clearPendingPhotoPick();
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

                    @Override
                    public void onOpenMyChats(String filterServiceId) {
                        if (chatHelper != null) chatHelper.showMyChatsInbox(filterServiceId);
                    }

                    @Override
                    public void onOpenBusinessInsights(@NonNull ServiceItem item) {
                        if (commerceHelper != null) commerceHelper.showBusinessInsightsSheet(item);
                    }

                    @Override
                    public void onCreateBusinessCoupon(@NonNull ServiceItem item) {
                        if (commerceHelper != null) commerceHelper.showCreateCouponDialog(item);
                    }

                    @Override
                    public void onOpenAdminChatsModeration() {
                        if (chatHelper != null) chatHelper.showAdminChatsModerationDialog();
                    }

                    @Override
                    public void onOpenAdminUtilitiesControl() {
                        if (cityHubHelper != null) cityHubHelper.showAdminUtilitiesOverrideDialog();
                    }

                    @Override
                    public void onOpenAdminCommunityModeration() {
                        if (communityServicesHelper != null) communityServicesHelper.showAdminCommunityModerationSheet();
                    }

                    @Override
                    public void onOpenAdminReviewsModeration() {
                        if (sheetsHelper != null) sheetsHelper.showAdminReviewsModerationDialog(new ArrayList<>(loadedServices));
                    }

                    @Override
                    public void onOpenUserPublicProfile(@NonNull String uid, @NonNull String name, @NonNull String photoUrl) {
                        if (socialProfileHelper != null) socialProfileHelper.showRichUserProfileSheet(uid, name, photoUrl);
                    }

                    @Override
                    public void onStartPrivateChatWithUser(@NonNull String uid, @NonNull String name) {
                        openCommunityPrivateChat("adm_" + uid, uid, name);
                    }

                    @Override
                    public void onFeatureControlChanged() {
                        if (!isFinishing() && !isDestroyed() && binding != null) {
                            applyLocalFiltersAndRender();
                        }
                    }
                });
    }

    private void initExpansionHelpers() {
        chatHelper = new ShabramantChatHelper(this, new ShabramantChatHelper.Callbacks() {
            @Override
            public boolean isSignedInWithGoogle() {
                return MainActivity.this.isSignedInWithGoogle();
            }

            @Override
            public boolean isAdmin() {
                return isAdminUser(auth.getCurrentUser());
            }

            @Override
            public void onRequireGoogleSignIn(@NonNull Runnable afterLogin) {
                requireGoogleSignIn(afterLogin);
            }

            @Override
            public void onReportChatAbuse(@NonNull String chatId, @NonNull String title) {
                if (dynamicHelper != null) {
                    dynamicHelper.showAbuseReportDialog("محادثة خاصة", chatId, title);
                }
            }

            @Override
            public void onChatStartedForBusiness(@NonNull String serviceId) {
                if (commerceHelper != null) commerceHelper.trackBusinessMetric(serviceId, "chats");
            }
        });

        commerceHelper = new ShabramantCommerceHelper(this, dynamicHelper, new ShabramantCommerceHelper.Callbacks() {
            @Override
            public String getAppName() {
                return (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                        ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
            }

            @Override
            public boolean isAdmin() {
                return isAdminUser(auth.getCurrentUser());
            }

            @Override
            public boolean isSignedInWithGoogle() {
                return MainActivity.this.isSignedInWithGoogle();
            }

            @Override
            public void onRequireGoogleSignIn(@NonNull Runnable afterLogin) {
                requireGoogleSignIn(afterLogin);
            }

            @Override
            public void onOpenSponsoredAdProfile(@NonNull ShabramantDynamicHelper.SectionItem ad) {
                openSponsoredAdProfile(ad);
            }

            @Override
            public void onOpenBusinessByHint(@NonNull String name, @NonNull String phone) {
                String q = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
                for (ServiceItem it : loadedServices) {
                    if ((!q.isEmpty() && it.name.toLowerCase(Locale.ROOT).contains(q))
                            || (!phone.isEmpty() && it.phone.contains(phone))) {
                        sheetsHelper.showBusinessProfileDialog(it);
                        return;
                    }
                }
            }

            @Override
            public void onStartChatForAd(@NonNull ShabramantDynamicHelper.SectionItem ad) {
                String q = ad.bestHeading().toLowerCase(Locale.ROOT);
                for (ServiceItem it : loadedServices) {
                    if (it.name.toLowerCase(Locale.ROOT).contains(q)
                            || (!ad.phone.isEmpty() && it.phone.contains(ad.phone))) {
                        chatHelper.openPrivateChatWithBusiness(it);
                        return;
                    }
                }
                ServiceItem virtualBiz = new ServiceItem(
                        "ad_" + ad.id, "", ad.bestHeading(), "market",
                        ad.phone, ad.whatsapp, ad.bestLocation(), ad.bestContent(),
                        "", Collections.emptyList(), false, true, true,
                        "approved", "", "", ad.imageUrl, null, "sponsored_ad", 0.0, "");
                chatHelper.openPrivateChatWithBusiness(virtualBiz);
            }
        });

        cityHubHelper = new ShabramantCityHubHelper(this, dynamicHelper, new ShabramantCityHubHelper.Callbacks() {
            @Override
            public String getAppName() {
                return (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                        ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
            }

            @Override
            public boolean isAdmin() {
                return isAdminUser(auth.getCurrentUser());
            }

            @Override
            public Location getUserLocation() {
                return userLocation != null ? userLocation : getLastKnownUserLocation();
            }

            @Override
            public List<ServiceItem> getAllLoadedServices() {
                return new ArrayList<>(loadedServices);
            }

            @Override
            public void onOpenReportDetails(@NonNull ShabramantDynamicHelper.SectionItem report) {
                if (sheetsHelper != null) sheetsHelper.showReportDetailBottomSheet(report);
            }

            @Override
            public void onOpenAllReports() {
                if (dynamicHelper != null) dynamicHelper.showApprovedReportsListDialog("all");
            }

            @Override
            public void onRequireGoogleSignIn(@NonNull Runnable afterLogin) {
                requireGoogleSignIn(afterLogin);
            }

            @Override
            public void onStartInAppRoute(@NonNull LatLng dest, @NonNull String label, @NonNull Runnable externalMaps) {
                startInAppRoute(dest, label, externalMaps);
            }

            @Override
            public void onOpenBusinessProfile(@NonNull ServiceItem item) {
                if (sheetsHelper != null) sheetsHelper.showBusinessProfileDialog(item);
            }

            @Override
            public void onStartPrivateChat(@NonNull ServiceItem item) {
                if (chatHelper != null) chatHelper.openPrivateChatWithBusiness(item);
            }

            @Override
            public void onOpenMyChats() {
                if (chatHelper != null) chatHelper.showMyChatsInbox("");
            }

            @Override
            public void onOpenCoupons() {
                if (commerceHelper != null) commerceHelper.showCouponsDirectorySheet();
            }

            @Override
            public void onOpenCategory(@NonNull String categoryKey) {
                selectCategory(categoryKey);
            }

            @Override
            public void onSpeakText(@NonNull String arabicText) {
                if (ttsReady && tts != null) {
                    String spoken = formatTextForTts(arabicText);
                    if (!spoken.isEmpty()) {
                        tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "shabramant_voice_action");
                    }
                }
            }

            @Override
            public void onUiRefreshRequested() {
                if (!isFinishing() && !isDestroyed() && binding != null) {
                    applyLocalFiltersAndRender();
                }
            }

            @Override
            public void onOpenCommunityModule(@NonNull String moduleKey) {
                openCommunityModuleByKey(moduleKey);
            }
        });

        communityCoreHelper = new ShabramantCommunityCoreHelper(this, new ShabramantCommunityCoreHelper.Callbacks() {
            @Override public boolean isSignedInWithGoogle() { return MainActivity.this.isSignedInWithGoogle(); }
            @Override public boolean isAdmin() { return isAdminUser(auth.getCurrentUser()); }
            @Override public String getAppName() {
                return (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                        ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
            }
            @Override public void onRequireGoogleSignIn(@NonNull Runnable afterLogin) { requireGoogleSignIn(afterLogin); }
            @Override public void onOpenPrivateChat(@NonNull String roomKey, @NonNull String targetUid, @NonNull String title) {
                openCommunityPrivateChat(roomKey, targetUid, title);
            }
            @Override public void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken, @NonNull BackendCallback callback) {
                sendBackendRequest(payload, requireToken, callback);
            }
            @Override public void onRequestPhotoPick() {
                if (karamAiHelper != null) karamAiHelper.clearPendingPhotoPick();
                if (dynamicHelper != null) dynamicHelper.clearPendingImagePick();
                if (socialProfileHelper != null) socialProfileHelper.clearPendingPhotoPick();
                if (communityServicesHelper != null) communityServicesHelper.clearPendingPhotoPick();
                imagePickerLauncher.launch("image/*");
            }
            @Override public void onOpenBloodUrgentDialog() {
                if (dynamicHelper != null) dynamicHelper.showBloodRequestsDialog();
            }
            @Override public void onOpenPublicGroupModule() {
                if (socialProfileHelper != null) socialProfileHelper.showPublicGroupSheet();
            }
            @Override public void onOpenKaramAiModule() {
                if (karamAiHelper != null) karamAiHelper.showKaramAiSheet();
            }
            @Override public void onOpenLostFoundModule() {
                if (communityServicesHelper != null) communityServicesHelper.showLostFoundMapSheet();
            }
            @Override public void onOpenUnifiedDeliveryModule() {
                if (communityServicesHelper != null) communityServicesHelper.showUnifiedDeliverySheet();
            }
            @Override public void onOpenEduHubModule() {
                if (communityServicesHelper != null) communityServicesHelper.showEduHubSheet();
            }
            @Override public void onOpenCarpoolModule() {
                if (communityServicesHelper != null) communityServicesHelper.showCarpoolRidesSheet();
            }
            @Override public void onOpenAdminModeration() {
                if (communityServicesHelper != null) communityServicesHelper.showAdminCommunityModerationSheet();
            }
        });

        communityServicesHelper = new ShabramantCommunityServicesHelper(this, new ShabramantCommunityServicesHelper.Callbacks() {
            @Override public boolean isSignedInWithGoogle() { return MainActivity.this.isSignedInWithGoogle(); }
            @Override public boolean isAdmin() { return isAdminUser(auth.getCurrentUser()); }
            @Override public String getAppName() {
                return (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                        ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
            }
            @Override public Location getLastKnownLocation() {
                return userLocation != null ? userLocation : getLastKnownUserLocation();
            }
            @Override public void onRequireGoogleSignIn(@NonNull Runnable afterLogin) { requireGoogleSignIn(afterLogin); }
            @Override public void onOpenPrivateChat(@NonNull String roomKey, @NonNull String targetUid, @NonNull String title) {
                openCommunityPrivateChat(roomKey, targetUid, title);
            }
            @Override public void onFocusMapLocation(@NonNull LatLng target, float zoom) {
                if (binding != null) {
                    binding.motionRoot.transitionToStart();
                    flyCameraTo(target, zoom, 45f, 0f);
                }
            }
            @Override public void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken, @NonNull BackendCallback callback) {
                sendBackendRequest(payload, requireToken, callback);
            }
            @Override public void onRequestPhotoPick() {
                if (karamAiHelper != null) karamAiHelper.clearPendingPhotoPick();
                if (dynamicHelper != null) dynamicHelper.clearPendingImagePick();
                if (socialProfileHelper != null) socialProfileHelper.clearPendingPhotoPick();
                if (communityCoreHelper != null) communityCoreHelper.clearPendingPhotoPick();
                imagePickerLauncher.launch("image/*");
            }
        });

        socialProfileHelper = new ShabramantSocialProfileHelper(this, new ShabramantSocialProfileHelper.Callbacks() {
            @Override public boolean isSignedInWithGoogle() { return MainActivity.this.isSignedInWithGoogle(); }
            @Override public boolean isAdmin() { return isAdminUser(auth.getCurrentUser()); }
            @Override public boolean isSuperAdmin() { return isSuperAdminUser(auth.getCurrentUser()); }
            @Override public String getAppName() {
                return (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                        ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
            }
            @Override public List<ServiceItem> getMyBusinesses() {
                return ownerAdminHelper != null ? ownerAdminHelper.getMyBusinesses() : Collections.emptyList();
            }
            @Override public List<ServiceItem> getAllLoadedServices() {
                return new ArrayList<>(loadedServices);
            }
            @Override public void onRequireGoogleSignIn(@NonNull Runnable afterLogin) { requireGoogleSignIn(afterLogin); }
            @Override public void onOpenPrivateChat(@NonNull String roomKey, @NonNull String targetUid, @NonNull String title) {
                openCommunityPrivateChat(roomKey, targetUid, title);
            }
            @Override public void onOpenBusinessProfile(@NonNull ServiceItem item) {
                if (sheetsHelper != null) sheetsHelper.showBusinessProfileDialog(item);
            }
            @Override public void onOpenManageMyBusinesses() {
                if (ownerAdminHelper != null) ownerAdminHelper.showMyBusinessDialog();
            }
            @Override public void onOpenManageBusinessProducts(@NonNull ServiceItem item) {
                if (ownerAdminHelper != null) ownerAdminHelper.showProductsManagerDialog(item);
            }
            @Override public void onOpenAddBusinessForm() {
                if (ownerAdminHelper != null) ownerAdminHelper.showBusinessFormDialog(null);
            }
            @Override public void onOpenMyChatsInbox() {
                if (chatHelper != null) chatHelper.showMyChatsInbox("");
            }
            @Override public void onOpenAdminDashboard() {
                if (ownerAdminHelper != null) ownerAdminHelper.showAdminPanelDialog("pending");
            }
            @Override public void onOpenCommunityModule(@NonNull String moduleKey) {
                openCommunityModuleByKey(moduleKey);
            }
            @Override public void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken, @NonNull BackendCallback callback) {
                sendBackendRequest(payload, requireToken, callback);
            }
            @Override public void onRequestPhotoPick() {
                if (karamAiHelper != null) karamAiHelper.clearPendingPhotoPick();
                if (dynamicHelper != null) dynamicHelper.clearPendingImagePick();
                if (communityCoreHelper != null) communityCoreHelper.clearPendingPhotoPick();
                if (communityServicesHelper != null) communityServicesHelper.clearPendingPhotoPick();
                imagePickerLauncher.launch("image/*");
            }
        });

        karamAiHelper = new ShabramantKaramAiHelper(this, new ShabramantKaramAiHelper.Callbacks() {
            @Override public boolean isAdmin() { return isAdminUser(auth.getCurrentUser()); }
            @Override public void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken,
                                                       @NonNull ShabramantModelsAndUtils.BackendCallback callback) {
                sendBackendRequest(payload, requireToken, callback);
            }
            @Override public void onRequestPhotoPick() {
                if (dynamicHelper != null) dynamicHelper.clearPendingImagePick();
                if (socialProfileHelper != null) socialProfileHelper.clearPendingPhotoPick();
                if (communityCoreHelper != null) communityCoreHelper.clearPendingPhotoPick();
                if (communityServicesHelper != null) communityServicesHelper.clearPendingPhotoPick();
                imagePickerLauncher.launch("image/*");
            }
            @Override public void onSpeakText(@NonNull String text) {
                if (tts != null && ttsReady && !isFinishing() && !isDestroyed()) {
                    String spoken = formatTextForTts(text);
                    int maxLen = Math.max(500, TextToSpeech.getMaxSpeechInputLength() - 50);
                    if (spoken.length() > maxLen) spoken = spoken.substring(0, maxLen);
                    if (!spoken.isEmpty()) {
                        tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "karam_ai_tts");
                    }
                }
            }
            @Override public void onStopSpeaking() {
                if (tts != null) tts.stop();
            }
        });
    }

    private void openCommunityPrivateChat(@NonNull String roomKey, @NonNull String targetUid, @NonNull String title) {
        if (chatHelper == null) return;
        ServiceItem virtualTarget = new ServiceItem(
                roomKey, targetUid, title, "community",
                "", "", "شبرامنت", "", "",
                Collections.emptyList(), false, true, true,
                "approved", "", "", "", null, "community", 0.0, "");
        chatHelper.openPrivateChatWithBusiness(virtualTarget);
    }

    private void openCommunityModuleByKey(@NonNull String key) {
        switch (key) {
            case "karam_ai":
                if (karamAiHelper != null) karamAiHelper.showKaramAiSheet();
                break;
            case "public_group":
                if (socialProfileHelper != null) socialProfileHelper.showPublicGroupSheet();
                break;
            case "rich_profile":
                if (socialProfileHelper != null) socialProfileHelper.showRichUserProfileSheet("", "", "");
                break;
            case "used_market":
                if (communityCoreHelper != null) communityCoreHelper.showUsedMarketSheet();
                break;
            case "clinic_queue":
                if (communityCoreHelper != null) communityCoreHelper.showClinicQueueSheet();
                break;
            case "local_jobs":
                if (communityCoreHelper != null) communityCoreHelper.showLocalJobsSheet();
                break;
            case "charity_bank":
                if (communityCoreHelper != null) communityCoreHelper.showCharityBankSheet();
                break;
            case "lost_found":
                if (communityServicesHelper != null) communityServicesHelper.showLostFoundMapSheet();
                break;
            case "unified_delivery":
                if (communityServicesHelper != null) communityServicesHelper.showUnifiedDeliverySheet();
                break;
            case "edu_hub":
                if (communityServicesHelper != null) communityServicesHelper.showEduHubSheet();
                break;
            case "carpool_rides":
                if (communityServicesHelper != null) communityServicesHelper.showCarpoolRidesSheet();
                break;
            default:
                if (communityCoreHelper != null) communityCoreHelper.showCommunityEcosystemLauncherSheet();
                break;
        }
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
                if (socialProfileHelper != null) {
                    socialProfileHelper.showRichUserProfileSheet("", "", "");
                } else {
                    ownerAdminHelper.showMyBusinessDialog();
                }
            } else {
                startGoogleSignIn(null);
            }
        });

        binding.btnGoogleSignIn.setOnClickListener(v -> startGoogleSignIn(null));

        binding.btnMyBusiness.setOnClickListener(v -> {
            closeDrawerIfOpen();
            requireGoogleSignIn(() -> ownerAdminHelper.showMyBusinessDialog());
        });

        binding.btnMyChats.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (chatHelper != null) chatHelper.showMyChatsInbox("");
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

        binding.btnDeleteAccount.setOnClickListener(v -> {
            closeDrawerIfOpen();
            confirmAccountDeletion();
        });

        binding.btnNotifPrefs.setOnClickListener(v -> {
            closeDrawerIfOpen();
            showNotificationTopicPreferencesSheet();
        });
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
                    syncNotificationTokenAndTopics(false);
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
        pendingNotificationRoute = null;
        if (dynamicHelper != null) dynamicHelper.resetAdminState();
        if (ownerAdminHelper != null) ownerAdminHelper.clearMyBusinesses();
        if (googleSignInClient != null) {
            googleSignInClient.signOut();
        }
        auth.signOut();
        NotificationHelper.syncTopics(this, false);
        updateAccountUi();
        toast("تم تسجيل الخروج");
        auth.signInAnonymously()
                .addOnCompleteListener(task -> {
                    if (isFinishing() || isDestroyed()) return;
                    syncNotificationTokenAndTopics(false);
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
                        syncNotificationTokenAndTopics(false);
                        initialLoadData();
                    })
                    .addOnFailureListener(e -> {
                        if (isFinishing() || isDestroyed()) return;
                        String savedSync = ShabramantModelsAndUtils.formatSyncTime(prefs.getLong(KEY_LAST_SYNC_MS, 0L));
                        binding.tvSyncBadge.setText(savedSync.isEmpty()
                                ? "دليل شبرامنت • Gemini"
                                : "آخر مزامنة • " + savedSync);
                        syncNotificationTokenAndTopics(false);
                        initialLoadData();
                    });
        } else {
            syncNotificationTokenAndTopics(false);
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
                if (!isAdminUser(auth.getCurrentUser())) {
                    pendingNotificationRoute = null;
                } else {
                    dispatchPendingAdminNotificationIfReady();
                }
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
            syncNotificationTokenAndTopics(false);
            dispatchPendingAdminNotificationIfReady();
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
            syncNotificationTokenAndTopics(false);
        }
        dispatchPendingAdminNotificationIfReady();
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

        mapClusterHelper = new ShabramantMapClusterHelper(this, map, new ShabramantMapClusterHelper.Callbacks() {
            @Override
            public void onBusinessMarkerInfoClicked(@NonNull ServiceItem item) {
                if (!isFinishing() && !isDestroyed() && sheetsHelper != null) {
                    sheetsHelper.showBusinessProfileDialog(item);
                }
            }

            @Override
            public void onReportMarkerInfoClicked(@NonNull ShabramantDynamicHelper.SectionItem report) {
                if (!isFinishing() && !isDestroyed() && sheetsHelper != null) {
                    sheetsHelper.showReportDetailBottomSheet(report);
                }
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
            if (NotificationHelper.getUnreadCount(this) > 0) {
                showNotificationHistoryDialog();
                return;
            }
            toggleCityAlertsBanner();
        });

        binding.btnHeaderAlerts.setOnLongClickListener(v -> {
            showNotificationHistoryDialog();
            return true;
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
        Location loc = getBestFreshUserLocation();
        if (loc != null) {
            focusCameraOnLocation(loc);
            return;
        }
        try {
            ensureFusedLocationClient().getLastLocation().addOnSuccessListener(this, fusedLoc -> {
                if (isFinishing() || isDestroyed()) return;
                if (fusedLoc != null) {
                    focusCameraOnLocation(fusedLoc);
                } else {
                    toast("تعذر قراءة الموقع الآن — تأكد من تشغيل GPS");
                }
            }).addOnFailureListener(this, e -> {
                if (!isFinishing() && !isDestroyed()) {
                    toast("تعذر قراءة الموقع الآن — تأكد من تشغيل GPS");
                }
            });
        } catch (SecurityException ignored) {
            toast("تعذر قراءة الموقع الآن — تأكد من تشغيل GPS");
        }
    }

    private void focusCameraOnLocation(@NonNull Location loc) {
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
    }

    private com.google.android.gms.location.FusedLocationProviderClient ensureFusedLocationClient() {
        if (fusedLocationClient == null) {
            fusedLocationClient = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(this);
        }
        return fusedLocationClient;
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

        binding.btnFeatMyChats.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (chatHelper != null) chatHelper.showMyChatsInbox("");
        });

        binding.btnFeatTransportFares.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (cityHubHelper != null) cityHubHelper.showTransportGuideSheet();
        });

        binding.btnFeatArtisanNow.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (cityHubHelper != null) cityHubHelper.showArtisanDispatchSheet();
        });

        binding.btnFeatCoupons.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (commerceHelper != null) commerceHelper.showCouponsDirectorySheet();
        });

        binding.btnFeatCommunityHub.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("hub");
        });
        binding.btnFeatKaramAi.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("karam_ai");
        });
        binding.btnFeatPublicGroup.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("public_group");
        });
        binding.btnFeatRichProfile.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("rich_profile");
        });
        binding.btnFeatUsedMarket.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("used_market");
        });
        binding.btnFeatClinicQueue.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("clinic_queue");
        });
        binding.btnFeatLocalJobs.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("local_jobs");
        });
        binding.btnFeatCharityBank.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("charity_bank");
        });
        binding.btnFeatLostFoundMap.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("lost_found");
        });
        binding.btnFeatUnifiedDelivery.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("unified_delivery");
        });
        binding.btnFeatEduHub.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("edu_hub");
        });
        binding.btnFeatCarpoolRides.setOnClickListener(v -> {
            closeDrawerIfOpen();
            openCommunityModuleByKey("carpool_rides");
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

        // وضع Offline-First: عرض الدليل المخزّن محلياً فوراً بينما يتم التحديث من السحابة
        if (cityHubHelper != null) {
            List<ServiceItem> cached = cityHubHelper.loadCachedServicesForCategory(targetCategory);
            if (!cached.isEmpty()) {
                applyLoadedServices(cached, false);
                binding.tvStatus.setText("عرض النسخة المحفوظة (" + cached.size() + ") • جاري المزامنة...");
            } else {
                binding.tvStatus.setText("جاري تحديث الدليل الموثق...");
            }
        } else {
            binding.tvStatus.setText("جاري تحديث الدليل الموثق...");
        }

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
                    if (cityHubHelper != null && !items.isEmpty()) {
                        cityHubHelper.cacheServicesForCategory(targetCategory, items);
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
                if (cityHubHelper != null && !items.isEmpty()) {
                    cityHubHelper.cacheServicesForCategory(category, items);
                }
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
        ShabramantCommunityCoreHelper.updateVerifiedBusinessOwners(loadedServices);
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
        if (!loadedServices.isEmpty()) {
            binding.tvSyncBadge.setText("وضع بدون إنترنت ✓");
            binding.tvStatus.setText("تصفح بدون إنترنت • " + loadedServices.size() + " نشاط محفوظ");
        } else if (lastSync.isEmpty()) {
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
        lastGeminiCommunityMatches.clear();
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

        if (!favoritesOnlyMode && !showingAssistantResults) {
            if (dynamicHelper != null) {
                dynamicHelper.renderSponsoredAdBanner(binding.llServicesContainer, isAdminUser(auth.getCurrentUser()));
            }
            if (("pharmacies".equals(currentCategory) || "clinics".equals(currentCategory))
                    && ShabramantFeatureControls.isEnabled(this, ShabramantFeatureControls.FLAG_ON_DUTY_CARD)) {
                renderOnDutyHighlightCard(filtered);
            }
            if (commerceHelper != null) {
                commerceHelper.renderFlashDealsStoryStrip(binding.llServicesContainer);
            }
            if (communityCoreHelper != null) {
                communityCoreHelper.renderCommunityEcosystemStrip(binding.llServicesContainer);
            }
            if (cityHubHelper != null) {
                cityHubHelper.renderLiveUtilitiesStrip(binding.llServicesContainer, approvedReports);
                cityHubHelper.renderNearbyReportAlertIfClose(binding.llServicesContainer, approvedReports);
            }
            renderAdminBroadcastBannerIfActive();
        }

        // عرض بطاقات بورصة الأسعار ونتائج الأقسام الراجعة من Gemini بعد removeAllViews حتى لا تُحذف
        boolean hasExtrasRendered = false;
        if (showingAssistantResults && !favoritesOnlyMode && lastAssistantExtrasJson != null) {
            dynamicHelper.handleAssistantResponseExtras(
                    lastAssistantExtrasJson, binding.llServicesContainer);
            hasExtrasRendered = true;
        }
        if (showingAssistantResults && !favoritesOnlyMode && !lastGeminiCommunityMatches.isEmpty()) {
            ShabramantGeminiCommunityBridge.renderGeminiCommunityMatches(
                    this, binding.llServicesContainer, lastGeminiCommunityMatches,
                    new ShabramantGeminiCommunityBridge.MatchCallbacks() {
                        @Override public void onOpenModule(@NonNull String moduleKey) { openCommunityModuleByKey(moduleKey); }
                        @Override public void onCallPhone(@NonNull String phone) { ShabramantModelsAndUtils.dialNumber(MainActivity.this, phone); }
                        @Override public void onOpenPrivateChat(@NonNull String roomKey, @NonNull String ownerUid, @NonNull String title) {
                            openCommunityPrivateChat(roomKey, ownerUid, title);
                        }
                    });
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

    private void renderAdminBroadcastBannerIfActive() {
        if (binding == null || !ShabramantFeatureControls.isBroadcastEnabled(this)) return;
        String body = ShabramantFeatureControls.getBroadcastBody(this);
        if (body.isEmpty()) return;
        String title = ShabramantFeatureControls.getBroadcastTitle(this);
        if (title.isEmpty()) title = "تنويه هام من إدارة شبرامنت لايف";
        String style = ShabramantFeatureControls.getBroadcastStyle(this);

        int startColor = Color.parseColor("#064E3B");
        int endColor = Color.parseColor("#0D9488");
        int iconRes = R.drawable.ic_notifications;
        if ("amber".equals(style)) {
            startColor = Color.parseColor("#78350F");
            endColor = Color.parseColor("#D97706");
        } else if ("crimson".equals(style)) {
            startColor = Color.parseColor("#7F1D1D");
            endColor = Color.parseColor("#DC2626");
            iconRes = R.drawable.ic_report_alert;
        } else if ("royal".equals(style)) {
            startColor = Color.parseColor("#1E3A8A");
            endColor = Color.parseColor("#2563EB");
        }

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);
        card.setRadius(dp(18));
        card.setCardElevation(dp(3));
        card.setStrokeWidth(0);

        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{startColor, endColor});
        bg.setCornerRadius(dp(18));

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(14), dp(12), dp(14), dp(12));
        inner.setBackground(bg);

        android.graphics.drawable.GradientDrawable icBg = new android.graphics.drawable.GradientDrawable();
        icBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        icBg.setColor(Color.parseColor("#28FFFFFF"));

        ImageView iv = new ImageView(this);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        ivLp.setMarginEnd(dp(11));
        iv.setLayoutParams(ivLp);
        iv.setBackground(icBg);
        iv.setPadding(dp(9), dp(9), dp(9), dp(9));
        iv.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(Color.WHITE));
        inner.addView(iv);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.WHITE);
        textCol.addView(tvTitle);

        TextView tvBody = new TextView(this);
        tvBody.setText(body);
        tvBody.setTextSize(12.5f);
        tvBody.setTextColor(Color.parseColor("#E6FFFFFF"));
        tvBody.setPadding(0, dp(3), 0, 0);
        textCol.addView(tvBody);

        if (isAdminUser(auth.getCurrentUser())) {
            TextView tvAdmHint = new TextView(this);
            tvAdmHint.setText("إدارة البث الفوري ✏️");
            tvAdmHint.setTextSize(11f);
            tvAdmHint.setTypeface(null, Typeface.BOLD);
            tvAdmHint.setTextColor(Color.parseColor("#FDE68A"));
            tvAdmHint.setPadding(0, dp(5), 0, 0);
            tvAdmHint.setOnClickListener(v -> {
                if (ownerAdminHelper != null) ownerAdminHelper.showAdminPanelDialog("pending");
            });
            textCol.addView(tvAdmHint);
        }

        inner.addView(textCol);
        card.addView(inner);
        binding.llServicesContainer.addView(card, 0);
    }

    private void renderMarkersOnly(List<ServiceItem> items) {
        if (googleMap == null) return;
        if (mapClusterHelper != null) {
            mapClusterHelper.updateMarkers(items == null ? Collections.emptyList() : items, approvedReports);
            redrawActiveRoutePolyline();
            return;
        }
        googleMap.clear();
        if (items != null) {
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

        routeNavActiveBg = new android.graphics.drawable.GradientDrawable();
        routeNavActiveBg.setColor(Color.parseColor("#0F6E56"));
        routeNavActiveBg.setCornerRadius(dp(12));

        // صف علوي موحّد دائم الظهور (يتحوّل لونياً ونصياً بين المعاينة والتوجيه الحي بدون إخفاء/إظهار أو فراغ)
        routeTopRow = new android.widget.LinearLayout(this);
        routeTopRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        routeTopRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        routeTopRow.setPadding(dp(8), dp(6), dp(8), dp(6));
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
        tvRouteTitle.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));
        tvRouteTitle.setTextSize(13f);
        tvRouteTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvRouteTitle.setMaxLines(1);
        tvRouteTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tvRouteTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(this));

        tvRouteMeta = new TextView(this);
        tvRouteMeta.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));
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
        btnRouteModeToggle.setOnClickListener(v -> {
            if (liveNavActive) {
                liveNavVoiceEnabled = !liveNavVoiceEnabled;
                if (!liveNavVoiceEnabled && tts != null) {
                    tts.stop();
                }
                updateRouteModeToggleUi();
                toast(liveNavVoiceEnabled ? "تم تفعيل التوجيه الصوتي" : "تم كتم التوجيه الصوتي");
            } else {
                toggleRouteProfileMode();
            }
        });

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

        // صف الأزرار السفلي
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

        container.addView(routeTopRow);
        container.addView(btnRow);
        routeBannerCard.addView(container);
        routeBannerCard.setVisibility(View.GONE);
        mapOverlayHost.addView(routeBannerCard);
    }

    private void syncRouteBannerHeaderMode() {
        if (routeTopRow != null) {
            routeTopRow.setVisibility(View.VISIBLE);
            routeTopRow.setBackground(liveNavActive ? routeNavActiveBg : null);
            routeTopRow.invalidate();
        }
        if (tvRouteTitle != null) {
            tvRouteTitle.setTextColor(liveNavActive
                    ? Color.WHITE
                    : ShabramantModelsAndUtils.primaryTextColor(this));
            if (!liveNavActive && !activeRouteLabel.isEmpty()) {
                tvRouteTitle.setText("المسار إلى: " + activeRouteLabel);
            }
        }
        if (tvRouteMeta != null) {
            tvRouteMeta.setTextColor(liveNavActive
                    ? Color.parseColor("#D1FAE5")
                    : ShabramantModelsAndUtils.accentGreenTextColor(this));
            if (!liveNavActive && !liveNavArrivedAnnounced && !lastPreviewRouteMeta.isEmpty()) {
                tvRouteMeta.setText(lastPreviewRouteMeta);
            }
        }
        updateRouteModeToggleUi();
    }

    private void updateRouteModeToggleUi() {
        if (btnRouteModeToggle == null) return;
        if (liveNavActive) {
            btnRouteModeToggle.setText(liveNavVoiceEnabled ? "🔊" : "🔇");
            btnRouteModeToggle.setContentDescription(liveNavVoiceEnabled ? "كتم التوجيه الصوتي" : "تفعيل التوجيه الصوتي");
            btnRouteModeToggle.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#14532D")));
            btnRouteModeToggle.setTextColor(Color.WHITE);
        } else if (activeRouteShortLocalMode) {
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
        btnRouteModeToggle.invalidate();
    }

    private void toggleRouteProfileMode() {
        if (activeRouteDest == null) return;
        activeRouteShortLocalMode = !activeRouteShortLocalMode;
        updateRouteModeToggleUi();
        toast(activeRouteShortLocalMode
                ? "تم التبديل إلى: مسار المشي (الأقصر)"
                : "تم التبديل إلى: مسار السيارة");
        Location loc = getBestFreshUserLocation();
        LatLng origin = loc != null ? new LatLng(loc.getLatitude(), loc.getLongitude()) : SHABRAMANT_CENTER;
        fetchAndDrawRoute(origin, loc != null, activeRouteDest, activeRouteLabel, activeRouteExternalMaps, false);
    }

    private Location getBestFreshUserLocation() {
        return chooseBetterLocation(userLocation, getLastKnownUserLocation());
    }

    private void showRouteBannerCard() {
        ensureRouteBanner();
        if (routeBannerCard == null) return;
        syncRouteBannerHeaderMode();
        routeBannerCard.setVisibility(View.VISIBLE);
        routeBannerCard.setElevation(dp(8));
        routeBannerCard.setTranslationZ(dp(8));
        routeBannerCard.bringToFront();
        forceLayoutRouteBanner();
        routeBannerCard.post(this::forceLayoutRouteBanner);
    }

    private void forceLayoutRouteBanner() {
        if (routeBannerCard == null || routeBannerCard.getVisibility() != View.VISIBLE) return;
        if (isFinishing() || isDestroyed()) return;
        if (routeBannerCard.getChildCount() > 0) {
            routeBannerCard.getChildAt(0).requestLayout();
        }
        routeBannerCard.requestLayout();
        if (routeBannerCard.getParent() instanceof View) {
            View parent = (View) routeBannerCard.getParent();
            parent.requestLayout();
            int pw = parent.getWidth();
            int ph = parent.getHeight();
            if (pw > 0 && ph > 0 && (routeBannerCard.getWidth() == 0 || routeBannerCard.getHeight() == 0)) {
                int margin = dp(10);
                int availW = Math.max(0, pw - margin * 2);
                routeBannerCard.measure(
                        View.MeasureSpec.makeMeasureSpec(availW, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.AT_MOST));
                int mw = routeBannerCard.getMeasuredWidth();
                int mh = routeBannerCard.getMeasuredHeight();
                if (mw > 0 && mh > 0) {
                    int bottom = ph - margin;
                    int top = Math.max(margin, bottom - mh);
                    routeBannerCard.layout(margin, top, margin + mw, bottom);
                }
            }
        }
        routeBannerCard.invalidate();
    }

    private void startInAppRoute(@NonNull LatLng dest, @NonNull String label, @NonNull Runnable openExternalMaps) {
        if (googleMap == null) { openExternalMaps.run(); return; }
        stopLiveNavigation(false);
        liveNavArrivedAnnounced = false;
        activeRouteShortLocalMode = false;
        if (binding.motionRoot.getCurrentState() != R.id.start || binding.motionRoot.getProgress() > 0.01f) {
            binding.motionRoot.transitionToStart();
        }
        Runnable run = () -> {
            if (isFinishing() || isDestroyed()) return;
            if (hasLocationPermission()) {
                try { googleMap.setMyLocationEnabled(true); } catch (SecurityException ignored) {}
            }
            ensureRouteBanner();
            activeRouteDest = dest;
            activeRouteLabel = label;
            activeRouteExternalMaps = openExternalMaps;
            final int startSeq = ++activeRouteRequestSeq;
            if (routeBannerCard != null) {
                lastPreviewRouteMeta = "جاري تحديد موقعك بدقة وحساب المسار...";
                tvRouteTitle.setText("المسار إلى: " + label);
                tvRouteMeta.setText(lastPreviewRouteMeta);
                updateLiveNavButtonUi();
                showRouteBannerCard();
                routeBannerCard.postDelayed(() -> {
                    if (!isFinishing() && !isDestroyed() && activeRouteDest != null) {
                        showRouteBannerCard();
                    }
                }, 350L);
            }
            Location cached = getBestFreshUserLocation();
            boolean isVeryFresh = cached != null
                    && (System.currentTimeMillis() - cached.getTime()) <= 15_000L
                    && (!cached.hasAccuracy() || cached.getAccuracy() <= 25f);
            if (isVeryFresh) {
                userLocation = cached;
                fetchAndDrawRoute(new LatLng(cached.getLatitude(), cached.getLongitude()), true, dest, label, openExternalMaps, false);
                return;
            }
            fetchFreshLocationThenRoute(dest, label, openExternalMaps, startSeq);
        };
        if (!hasLocationPermission()) { requestLocationPermission(run); return; }
        run.run();
    }

    private void fetchFreshLocationThenRoute(@NonNull LatLng dest, @NonNull String label,
                                             @NonNull Runnable openExternalMaps, int startSeq) {
        final boolean[] dispatched = {false};
        final com.google.android.gms.tasks.CancellationTokenSource cts =
                new com.google.android.gms.tasks.CancellationTokenSource();
        final Runnable dispatchBest = () -> {
            if (dispatched[0]) return;
            dispatched[0] = true;
            cts.cancel();
            if (isFinishing() || isDestroyed() || startSeq != activeRouteRequestSeq) return;
            Location loc = getBestFreshUserLocation();
            if (loc != null) userLocation = loc;
            LatLng origin = loc != null ? new LatLng(loc.getLatitude(), loc.getLongitude()) : SHABRAMANT_CENTER;
            fetchAndDrawRoute(origin, loc != null, dest, label, openExternalMaps, false);
        };
        mapThemeHandler.postDelayed(dispatchBest, 2500L);
        try {
            ensureFusedLocationClient()
                    .getCurrentLocation(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, cts.getToken())
                    .addOnSuccessListener(this, freshLoc -> {
                        if (dispatched[0]) return;
                        mapThemeHandler.removeCallbacks(dispatchBest);
                        if (freshLoc != null && (!freshLoc.hasAccuracy() || freshLoc.getAccuracy() <= 60f)) {
                            userLocation = freshLoc;
                        }
                        dispatchBest.run();
                    })
                    .addOnFailureListener(this, e -> {
                        if (dispatched[0]) return;
                        mapThemeHandler.removeCallbacks(dispatchBest);
                        dispatchBest.run();
                    });
        } catch (SecurityException e) {
            mapThemeHandler.removeCallbacks(dispatchBest);
            dispatchBest.run();
        }
    }

    private void fetchAndDrawRoute(@NonNull LatLng origin, boolean fromGps, @NonNull LatLng dest,
                                   @NonNull String label, Runnable openExternalMaps,
                                   boolean silentRecalc) {
        ensureRouteBanner();
        activeRouteDest = dest;
        activeRouteLabel = label;
        activeRouteExternalMaps = openExternalMaps;
        final boolean shortLocal = activeRouteShortLocalMode;
        final int reqSeq = ++activeRouteRequestSeq;

        if (!silentRecalc && routeBannerCard != null) {
            lastPreviewRouteMeta = fromGps ? "جاري حساب أدق مسار من موقعك..." : "جاري حساب المسار من مركز شبرامنت...";
            tvRouteTitle.setText("المسار إلى: " + label);
            tvRouteMeta.setText(lastPreviewRouteMeta);
            updateLiveNavButtonUi();
            showRouteBannerCard();
            routeBannerCard.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && activeRouteDest != null) {
                    showRouteBannerCard();
                }
            }, 350L);
        }

        // الأولوية لمحرك Google Routes API عبر Worker السيرفر لتطابق 100% مع شوارع وحواري خرائط جوجل، مع بديل OSRM تلقائي
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "compute_route");
            payload.put("origin_lat", origin.latitude);
            payload.put("origin_lng", origin.longitude);
            payload.put("dest_lat", dest.latitude);
            payload.put("dest_lng", dest.longitude);
            payload.put("mode", shortLocal ? "WALK" : "DRIVE");
        } catch (JSONException e) {
            fetchRouteViaOsrmFallback(origin, fromGps, dest, shortLocal, silentRecalc, reqSeq);
            return;
        }

        sendBackendRequest(payload, false, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                if (isFinishing() || isDestroyed() || reqSeq != activeRouteRequestSeq) return;
                if (json != null && json.optBoolean("ok", false)) {
                    String encoded = json.optString("encoded_polyline", "").trim();
                    List<LatLng> pts = decodeGooglePolyline(encoded);
                    if (pts.size() >= 2) {
                        double distM = json.optDouble("distance_m", 0);
                        double durS = json.optDouble("duration_s", 0);
                        List<RouteStep> parsedSteps = parseGoogleRouteSteps(json.optJSONArray("steps"), pts);
                        applyComputedRouteOnUi(pts, parsedSteps, distM, durS, fromGps, dest, shortLocal, silentRecalc, reqSeq);
                        return;
                    }
                }
                fetchRouteViaOsrmFallback(origin, fromGps, dest, shortLocal, silentRecalc, reqSeq);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed() || reqSeq != activeRouteRequestSeq) return;
                fetchRouteViaOsrmFallback(origin, fromGps, dest, shortLocal, silentRecalc, reqSeq);
            }
        });
    }

    private void fetchRouteViaOsrmFallback(@NonNull LatLng origin, boolean fromGps, @NonNull LatLng dest,
                                           boolean shortLocal, boolean silentRecalc, int reqSeq) {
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
        executeOsrmRouteRequest(primaryUrl, fallbackUrl, origin, fromGps, dest, shortLocal, silentRecalc, reqSeq);
    }

    private void applyComputedRouteOnUi(@NonNull List<LatLng> pts, @NonNull List<RouteStep> parsedSteps,
                                        double distM, double durS, boolean fromGps, @NonNull LatLng dest,
                                        boolean shortLocal, boolean silentRecalc, int reqSeq) {
        if (isFinishing() || isDestroyed()) return;
        if (reqSeq != activeRouteRequestSeq) return;
        if (activeRouteDest == null || !activeRouteDest.equals(dest)) return;
        activeRoutePoints.clear();
        activeRoutePoints.addAll(pts);
        liveNavRemainingPoints.clear();
        activeRouteSteps.clear();
        activeRouteSteps.addAll(parsedSteps);
        activeRouteStepIndex = 0;
        offRouteConsecutiveCount = 0;
        long mins = Math.max(1L, Math.round(durS / 60.0));
        String modeTag = shortLocal ? " • مشي" : " • سيارة";
        lastPreviewRouteMeta = (fromGps ? "من موقعك • " : "من شبرامنت • ")
                + ShabramantModelsAndUtils.formatDistance((float) distM)
                + " • ~" + mins + " د" + modeTag;
        redrawActiveRoutePolyline();
        showRouteBannerCard();
        if (!silentRecalc && !liveNavActive) {
            fitRouteBounds(pts);
            if (tvRouteMeta != null) {
                tvRouteMeta.setText(lastPreviewRouteMeta);
            }
        } else if (liveNavActive) {
            Location curLoc = getBestFreshUserLocation();
            if (curLoc != null) {
                RouteProjection proj = findNearestRouteProjection(curLoc);
                updateTrimmedRoutePolyline(curLoc, proj);
                updateLiveNavTurnGuidance(curLoc, proj, false);
            } else {
                showInitialTurnBanner();
            }
        }
    }

    private List<LatLng> decodeGooglePolyline(String encoded) {
        List<LatLng> poly = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) return poly;
        int index = 0, len = encoded.length();
        int lat = 0, lng = 0;
        while (index < len) {
            int b, shift = 0, result = 0;
            do {
                if (index >= len) return poly;
                b = encoded.charAt(index++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20);
            int dlat = ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));
            lat += dlat;

            shift = 0;
            result = 0;
            do {
                if (index >= len) return poly;
                b = encoded.charAt(index++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20);
            int dlng = ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));
            lng += dlng;

            poly.add(new LatLng(lat / 1e5, lng / 1e5));
        }
        return poly;
    }

    private List<RouteStep> parseGoogleRouteSteps(JSONArray stepsArr, @NonNull List<LatLng> routePts) {
        List<RouteStep> stepsOut = new ArrayList<>();
        if (stepsArr == null || routePts.isEmpty()) return stepsOut;

        int searchFrom = 0;
        float[] tmp = new float[1];

        for (int i = 0; i < stepsArr.length(); i++) {
            JSONObject st = stepsArr.optJSONObject(i);
            if (st == null || st.isNull("lat") || st.isNull("lng")) continue;
            double sLat = st.optDouble("lat", Double.NaN);
            double sLng = st.optDouble("lng", Double.NaN);
            if (!ShabramantModelsAndUtils.isFiniteCompat(sLat) || !ShabramantModelsAndUtils.isFiniteCompat(sLng)) continue;

            String maneuver = st.optString("maneuver", "").trim().toUpperCase(Locale.ROOT);
            String rawAr = st.optString("instruction_ar", "").trim();
            boolean isArrive = "ARRIVE".equals(maneuver);
            String arrow = resolveGoogleManeuverArrow(maneuver);
            String text = isArrive
                    ? (activeRouteLabel.isEmpty() ? "الوصول إلى وجهتك" : ("الوصول إلى " + activeRouteLabel))
                    : (!rawAr.isEmpty() ? rawAr : resolveGoogleManeuverFallbackAr(maneuver));
            String stepType = isArrive ? "arrive" : maneuver.toLowerCase(Locale.ROOT);

            LatLng stepLatLng = new LatLng(sLat, sLng);
            RouteStep rs = new RouteStep(stepLatLng, stepType, text, arrow);

            if (isArrive) {
                rs.routePointIndex = routePts.size() - 1;
            } else {
                int bestIdx = searchFrom;
                float bestDist = Float.MAX_VALUE;
                boolean foundClose = false;
                for (int pi = searchFrom; pi < routePts.size(); pi++) {
                    LatLng rp = routePts.get(pi);
                    Location.distanceBetween(stepLatLng.latitude, stepLatLng.longitude, rp.latitude, rp.longitude, tmp);
                    if (tmp[0] < bestDist) {
                        bestDist = tmp[0];
                        bestIdx = pi;
                        if (bestDist <= 25f) foundClose = true;
                    } else if (foundClose && tmp[0] > 60f) {
                        break;
                    }
                }
                rs.routePointIndex = bestIdx;
                searchFrom = bestIdx;
            }
            stepsOut.add(rs);
        }
        return stepsOut;
    }

    private String resolveGoogleManeuverArrow(@NonNull String maneuver) {
        switch (maneuver) {
            case "ARRIVE": return "🏁";
            case "TURN_SHARP_RIGHT":
            case "TURN_RIGHT": return "➡️";
            case "TURN_SLIGHT_RIGHT":
            case "RAMP_RIGHT":
            case "FORK_RIGHT": return "↗️";
            case "TURN_SHARP_LEFT":
            case "TURN_LEFT": return "⬅️";
            case "TURN_SLIGHT_LEFT":
            case "RAMP_LEFT":
            case "FORK_LEFT": return "↖️";
            case "UTURN_LEFT":
            case "UTURN_RIGHT": return "↩️";
            case "ROUNDABOUT_LEFT":
            case "ROUNDABOUT_RIGHT": return "🔄";
            default: return "⬆️";
        }
    }

    private String resolveGoogleManeuverFallbackAr(@NonNull String maneuver) {
        switch (maneuver) {
            case "TURN_SHARP_RIGHT": return "انعطف يميناً بحدة";
            case "TURN_RIGHT": return "اتجه يميناً";
            case "TURN_SLIGHT_RIGHT": return "الزم اليمين قليلاً";
            case "RAMP_RIGHT": return "اسلك المخرج يميناً";
            case "FORK_RIGHT": return "الزم اليمين عند التفرع";
            case "TURN_SHARP_LEFT": return "انعطف يساراً بحدة";
            case "TURN_LEFT": return "اتجه يساراً";
            case "TURN_SLIGHT_LEFT": return "الزم اليسار قليلاً";
            case "RAMP_LEFT": return "اسلك المخرج يساراً";
            case "FORK_LEFT": return "الزم اليسار عند التفرع";
            case "UTURN_LEFT":
            case "UTURN_RIGHT": return "اعمل دوران للخلف";
            case "ROUNDABOUT_LEFT":
            case "ROUNDABOUT_RIGHT": return "ادخل الدوار";
            case "MERGE": return "اندمج في الطريق";
            default: return "استمر للأمام";
        }
    }

    private void executeOsrmRouteRequest(@NonNull String url, String fallbackUrl,
                                         @NonNull LatLng origin, boolean fromGps, @NonNull LatLng dest,
                                         boolean shortLocal, boolean silentRecalc, int reqSeq) {
        okhttp3.Request req = new okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", "ShabramantLive/1.0 (Android)")
                .get()
                .build();
        httpClient.newCall(req).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull okhttp3.Call c, @NonNull java.io.IOException e) {
                if (fallbackUrl != null) {
                    executeOsrmRouteRequest(fallbackUrl, null, origin, fromGps, dest, false, silentRecalc, reqSeq);
                } else if (!silentRecalc) {
                    runOnUiThread(() -> {
                        if (reqSeq == activeRouteRequestSeq) drawFallbackDirectRoute(origin, fromGps, dest);
                    });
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
                                runOnUiThread(() -> applyComputedRouteOnUi(
                                        pts, parsedSteps, distM, durS, fromGps, dest, shortLocal, silentRecalc, reqSeq));
                                return;
                            }
                        }
                    }
                } catch (Exception ignored) {}

                if (fallbackUrl != null) {
                    executeOsrmRouteRequest(fallbackUrl, null, origin, fromGps, dest, false, silentRecalc, reqSeq);
                } else if (!silentRecalc) {
                    runOnUiThread(() -> {
                        if (reqSeq == activeRouteRequestSeq) drawFallbackDirectRoute(origin, fromGps, dest);
                    });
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
        float[] res = new float[1];
        Location.distanceBetween(origin.latitude, origin.longitude, dest.latitude, dest.longitude, res);
        lastPreviewRouteMeta = (fromGps ? "من موقعك • " : "من شبرامنت • ")
                + ShabramantModelsAndUtils.formatDistance(res[0]) + " (مسار مباشر)";
        redrawActiveRoutePolyline();
        showRouteBannerCard();
        if (!liveNavActive) {
            fitRouteBounds(activeRoutePoints);
            if (tvRouteMeta != null) {
                tvRouteMeta.setText(lastPreviewRouteMeta);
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
        if (binding.motionRoot.getCurrentState() != R.id.start || binding.motionRoot.getProgress() > 0.01f) {
            binding.motionRoot.transitionToStart();
        }
        try { googleMap.setMyLocationEnabled(true); } catch (SecurityException ignored) {}
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateLiveNavButtonUi();
        showInitialTurnBanner();
        showRouteBannerCard();
        startLiveNavLocationUpdates();

        offRouteConsecutiveCount = 0;
        Location initLoc = getBestFreshUserLocation();
        if (initLoc != null) {
            RouteProjection initProj = findNearestRouteProjection(initLoc);
            updateTrimmedRoutePolyline(initLoc, initProj);
            updateLiveNavTurnGuidance(initLoc, initProj, false);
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
        if (tvRouteTitle == null || tvRouteMeta == null) return;
        if (!activeRouteSteps.isEmpty() && activeRouteStepIndex < activeRouteSteps.size()) {
            RouteStep step = activeRouteSteps.get(activeRouteStepIndex);
            lastLiveTurnInstruction = step.arrow + " " + step.instructionAr;
        } else {
            lastLiveTurnInstruction = "⬆️ " + (activeRouteLabel.isEmpty() ? "اتبع المسار الأزرق" : ("توجّه نحو " + activeRouteLabel));
        }
        tvRouteTitle.setText(lastLiveTurnInstruction);
        tvRouteMeta.setText(activeRouteLabel.isEmpty()
                ? "تتبع حي نشط"
                : ("تتبع حي • إلى: " + activeRouteLabel));
    }

    private void stopLiveNavigation(boolean resetCamera) {
        boolean wasActive = liveNavActive;
        liveNavActive = false;
        liveNavCameraFollow = true;
        offRouteConsecutiveCount = 0;
        liveNavRemainingPoints.clear();
        stopLiveNavLocationUpdates();
        if (tunnelDarkActive || pendingTunnelDarkState != null) {
            tunnelDarkActive = false;
            cancelPendingTunnelSwitch();
            evaluateAndApplyMapTheme(false);
        }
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
        // تجاهل قفزات GPS الضعيفة التي تشوه الموقع على الطريق
        if (loc.hasAccuracy() && loc.getAccuracy() > 45f) return;
        userLocation = loc;

        float[] directRes = new float[1];
        Location.distanceBetween(loc.getLatitude(), loc.getLongitude(),
                activeRouteDest.latitude, activeRouteDest.longitude, directRes);
        float directDistM = directRes[0];

        RouteProjection proj = findNearestRouteProjection(loc);
        float distToRouteM = proj != null ? proj.distanceMeters : Float.MAX_VALUE;
        float remainingM = directDistM;
        if (proj != null && activeRoutePoints.size() >= 2) {
            // مسح الجزء المقطوع من الخط الأزرق خلف المستخدم بسلاسة وبدون وميض
            updateTrimmedRoutePolyline(loc, proj);

            float[] tmp = new float[1];
            LatLng nextVertex = activeRoutePoints.get(proj.segmentIndex + 1);
            Location.distanceBetween(proj.snappedPoint.latitude, proj.snappedPoint.longitude,
                    nextVertex.latitude, nextVertex.longitude, tmp);
            float sumM = tmp[0] + (distToRouteM > 35f ? distToRouteM : 0f);
            for (int i = proj.segmentIndex + 1; i < activeRoutePoints.size() - 1; i++) {
                LatLng a = activeRoutePoints.get(i);
                LatLng b = activeRoutePoints.get(i + 1);
                Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, tmp);
                sumM += tmp[0];
            }
            remainingM = sumM;
        }

        // تحديث التوجيه النصي والصوتي للمنعطف القادم
        updateLiveNavTurnGuidance(loc, proj, true);

        // إعادة حساب المسار تلقائياً فقط بعد قراءتين متتاليتين مؤكدتين خارج المسار
        if (distToRouteM > 55f && directDistM > 35f && (!loc.hasAccuracy() || loc.getAccuracy() <= 30f)) {
            offRouteConsecutiveCount++;
        } else if (distToRouteM <= 40f) {
            offRouteConsecutiveCount = 0;
        }
        long nowElapsed = SystemClock.elapsedRealtime();
        if (offRouteConsecutiveCount >= 2 && (nowElapsed - lastRouteRecalcElapsedMs) > 12000L) {
            offRouteConsecutiveCount = 0;
            lastRouteRecalcElapsedMs = nowElapsed;
            fetchAndDrawRoute(new LatLng(loc.getLatitude(), loc.getLongitude()), true,
                    activeRouteDest, activeRouteLabel, activeRouteExternalMaps, true);
        }

        float fallbackSpeed = activeRouteShortLocalMode ? 1.4f : 7.5f;
        float speedMs = (loc.hasSpeed() && loc.getSpeed() >= 1.2f) ? loc.getSpeed() : fallbackSpeed;
        long etaMin = Math.max(1L, Math.round((remainingM / speedMs) / 60.0));
        String distText = ShabramantModelsAndUtils.formatDistance(remainingM);
        if (tvRouteMeta != null) {
            String destPart = activeRouteLabel.isEmpty() ? "" : (" • " + activeRouteLabel);
            tvRouteMeta.setText("متبقي " + distText + " • ~" + etaMin + " د" + destPart);
        }

        if (liveNavCameraFollow) {
            updateLiveNavCamera(loc);
        }

        if (directDistM <= 25f && !liveNavArrivedAnnounced) {
            liveNavArrivedAnnounced = true;
            String destName = activeRouteLabel.isEmpty() ? "وجهتك" : activeRouteLabel;
            toast("لقد وصلت إلى " + destName + " ✓");
            if (liveNavVoiceEnabled && ttsReady && tts != null) {
                tts.speak("لقد وصلت إلى " + destName,
                        TextToSpeech.QUEUE_FLUSH, null, "shabramant_arrived");
            }
            stopLiveNavigation(false);
            if (tvRouteMeta != null) tvRouteMeta.setText("لقد وصلت إلى وجهتك ✓");
            recordPositiveEngagementAndMaybeReview();
        }
    }

    private void updateTrimmedRoutePolyline(@NonNull Location loc, RouteProjection proj) {
        if (proj == null || activeRoutePoints.size() < 2) return;
        LatLng startPt = proj.distanceMeters <= 35f
                ? proj.snappedPoint
                : new LatLng(loc.getLatitude(), loc.getLongitude());
        liveNavRemainingPoints.clear();
        liveNavRemainingPoints.add(startPt);
        for (int i = proj.segmentIndex + 1; i < activeRoutePoints.size(); i++) {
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

    private void updateLiveNavTurnGuidance(@NonNull Location loc, RouteProjection proj, boolean allowVoice) {
        if (tvRouteTitle == null) return;
        if (activeRouteSteps.isEmpty()) {
            showInitialTurnBanner();
            return;
        }

        int currentSegIdx = proj != null ? proj.segmentIndex : -1;
        float[] tmp = new float[1];
        // تخطي المنعطفات التي عبرها المستخدم بالفعل مع الإبقاء على خطوة الوصول الأخيرة
        while (activeRouteStepIndex < activeRouteSteps.size() - 1) {
            RouteStep curStep = activeRouteSteps.get(activeRouteStepIndex);
            boolean passedByIndex = currentSegIdx >= 0 && curStep.routePointIndex >= 0
                    && currentSegIdx > curStep.routePointIndex;
            boolean passedJustAfterVertex = false;
            if (proj != null && currentSegIdx == curStep.routePointIndex) {
                Location.distanceBetween(proj.snappedPoint.latitude, proj.snappedPoint.longitude,
                        curStep.location.latitude, curStep.location.longitude, tmp);
                passedJustAfterVertex = tmp[0] > 12f;
            }
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(),
                    curStep.location.latitude, curStep.location.longitude, tmp);
            boolean passedClose = curStep.announcedNear && tmp[0] < 20f;
            if (passedByIndex || passedJustAfterVertex || passedClose) {
                activeRouteStepIndex++;
            } else {
                break;
            }
        }

        if (activeRouteStepIndex >= activeRouteSteps.size()) return;
        RouteStep step = activeRouteSteps.get(activeRouteStepIndex);

        // حساب المسافة الفعلية على المسار حتى المنعطف القادم بدقة القطع المستقيمة
        float distToStepM;
        if (proj != null && step.routePointIndex > currentSegIdx && step.routePointIndex < activeRoutePoints.size()) {
            LatLng nextVertex = activeRoutePoints.get(currentSegIdx + 1);
            Location.distanceBetween(proj.snappedPoint.latitude, proj.snappedPoint.longitude,
                    nextVertex.latitude, nextVertex.longitude, tmp);
            float sum = tmp[0];
            for (int i = currentSegIdx + 1; i < step.routePointIndex; i++) {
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

        String distLabel = distToStepM <= 25f
                ? "الآن"
                : ("بعد " + ShabramantModelsAndUtils.formatDistance(distToStepM));
        lastLiveTurnInstruction = step.arrow + " " + distLabel + " • " + step.instructionAr;
        tvRouteTitle.setText(lastLiveTurnInstruction);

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

    private RouteProjection findNearestRouteProjection(@NonNull Location loc) {
        if (activeRoutePoints.size() < 2) return null;
        int bestSeg = 0;
        LatLng bestSnap = activeRoutePoints.get(0);
        float bestDist = Float.MAX_VALUE;
        float[] tmp = new float[1];
        double pLat = loc.getLatitude();
        double pLng = loc.getLongitude();

        for (int i = 0; i < activeRoutePoints.size() - 1; i++) {
            LatLng a = activeRoutePoints.get(i);
            LatLng b = activeRoutePoints.get(i + 1);
            double latScale = 111320.0;
            double lngScale = 111320.0 * Math.cos(Math.toRadians(a.latitude));
            double abx = (b.longitude - a.longitude) * lngScale;
            double aby = (b.latitude - a.latitude) * latScale;
            double apx = (pLng - a.longitude) * lngScale;
            double apy = (pLat - a.latitude) * latScale;
            double abLenSq = abx * abx + aby * aby;
            double t = abLenSq > 1e-6 ? ((apx * abx + apy * aby) / abLenSq) : 0.0;
            if (t < 0.0) t = 0.0;
            else if (t > 1.0) t = 1.0;

            double projLat = a.latitude + t * (b.latitude - a.latitude);
            double projLng = a.longitude + t * (b.longitude - a.longitude);
            Location.distanceBetween(pLat, pLng, projLat, projLng, tmp);
            if (tmp[0] < bestDist) {
                bestDist = tmp[0];
                bestSeg = i;
                bestSnap = new LatLng(projLat, projLng);
            }
        }
        return new RouteProjection(bestSeg, bestSnap, bestDist);
    }

    private void updateLiveNavCamera(@NonNull Location loc) {
        if (googleMap == null) return;
        RouteProjection proj = findNearestRouteProjection(loc);
        LatLng camTarget = (proj != null && proj.distanceMeters <= 35f)
                ? proj.snappedPoint
                : new LatLng(loc.getLatitude(), loc.getLongitude());
        float bearing = googleMap.getCameraPosition().bearing;
        if (loc.hasBearing() && loc.getSpeed() > 0.8f) {
            bearing = loc.getBearing();
        } else if (proj != null && proj.segmentIndex + 1 < activeRoutePoints.size()) {
            LatLng nextPt = activeRoutePoints.get(Math.min(proj.segmentIndex + 1, activeRoutePoints.size() - 1));
            Location fromLoc = new Location("route");
            fromLoc.setLatitude(camTarget.latitude);
            fromLoc.setLongitude(camTarget.longitude);
            Location targetLoc = new Location("route");
            targetLoc.setLatitude(nextPt.latitude);
            targetLoc.setLongitude(nextPt.longitude);
            if (fromLoc.distanceTo(targetLoc) > 2f) {
                bearing = fromLoc.bearingTo(targetLoc);
                if (bearing < 0f) bearing += 360f;
            }
        }
        CameraPosition navPos = new CameraPosition.Builder()
                .target(camTarget)
                .zoom(18f)
                .tilt(50f)
                .bearing(bearing)
                .build();
        googleMap.animateCamera(CameraUpdateFactory.newCameraPosition(navPos), 750, null);
    }

    private void redrawActiveRoutePolyline() {
        if (activeRouteOutlinePolyline != null) { activeRouteOutlinePolyline.remove(); activeRouteOutlinePolyline = null; }
        if (activeRoutePolyline != null) { activeRoutePolyline.remove(); activeRoutePolyline = null; }
        if (activeRouteTailPolyline != null) { activeRouteTailPolyline.remove(); activeRouteTailPolyline = null; }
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
        if (activeRouteDest != null && !drawPts.isEmpty()) {
            LatLng lastRoutePt = drawPts.get(drawPts.size() - 1);
            float[] gap = new float[1];
            Location.distanceBetween(
                    lastRoutePt.latitude, lastRoutePt.longitude,
                    activeRouteDest.latitude, activeRouteDest.longitude, gap);
            if (gap[0] > 15f) {
                activeRouteTailPolyline = googleMap.addPolyline(new com.google.android.gms.maps.model.PolylineOptions()
                        .add(lastRoutePt, activeRouteDest)
                        .width(dp(4))
                        .color(Color.parseColor(darkMap ? "#F87171" : "#EF4444"))
                        .pattern(java.util.Arrays.asList(
                                new com.google.android.gms.maps.model.Dot(),
                                new com.google.android.gms.maps.model.Gap(dp(6))))
                        .zIndex(21f));
            }
        }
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
        activeRouteRequestSeq++;
        stopLiveNavigation(false);
        if (activeRouteOutlinePolyline != null) { activeRouteOutlinePolyline.remove(); activeRouteOutlinePolyline = null; }
        if (activeRoutePolyline != null) { activeRoutePolyline.remove(); activeRoutePolyline = null; }
        if (activeRouteTailPolyline != null) { activeRouteTailPolyline.remove(); activeRouteTailPolyline = null; }
        activeRoutePoints.clear();
        liveNavRemainingPoints.clear();
        activeRouteSteps.clear();
        activeRouteStepIndex = 0;
        activeRouteDest = null;
        activeRouteLabel = "";
        lastPreviewRouteMeta = "";
        lastLiveTurnInstruction = "";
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
        int iconRes = "resolved".equals(st) ? R.drawable.ic_report_resolved
                : ("in_progress".equals(st) ? R.drawable.ic_report_progress
                : R.drawable.ic_report_alert);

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
            recordPositiveEngagementAndMaybeReview();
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
        if (cityHubHelper != null && cityHubHelper.tryHandleVoiceActionCommand(cleanQuery)) {
            binding.tvStatus.setText("تم تنفيذ الأمر المباشر: " + cleanQuery);
            return;
        }
        binding.tvStatus.setText("جاري سؤال Gemini: " + cleanQuery);
        TransitionManager.beginDelayedTransition(binding.sheetCard, new AutoTransition());
        binding.cardAssistantReply.setVisibility(View.VISIBLE);
        binding.tvAssistantReply.setText("جاري التواصل مع Gemini...");

        // تجهيز نتائج المجتمع محلياً دون حقنها في history (لا تُعرض إلا إذا قرر Gemini أن السؤال بحث داخل التطبيق)
        final ShabramantGeminiCommunityBridge.SearchBundle communityBundle =
                ShabramantGeminiCommunityBridge.searchCommunityEcosystem(this, cleanQuery);

        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "assistant");
            payload.put("query", cleanQuery);
            payload.put("category_hint", dynamicHelper.resolveAssistantCategoryHint(cleanQuery, currentCategory));
            if (communityBundle.hasMatches() && !communityBundle.contextSummaryForGemini.isEmpty()) {
                payload.put("community_context", communityBundle.contextSummaryForGemini);
            }
            attachUserLocation(payload);
            JSONArray histArr = new JSONArray();
            for (JSONObject msg : chatHistory) histArr.put(msg);
            if (histArr.length() > 0) {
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
                boolean isChat = json.optBoolean("is_chat", false);

                LatLng target = null;
                if (!isChat && !json.isNull("lat") && !json.isNull("lng")) {
                    double lat = json.optDouble("lat");
                    double lng = json.optDouble("lng");
                    if (ShabramantModelsAndUtils.isFiniteCompat(lat)
                            && ShabramantModelsAndUtils.isFiniteCompat(lng)) {
                        target = new LatLng(lat, lng);
                    }
                }

                List<ServiceItem> places = isChat
                        ? Collections.emptyList()
                        : ShabramantModelsAndUtils.parsePlacesArray(json.optJSONArray("places"));
                JSONArray mpArr = isChat ? null : json.optJSONArray("market_prices");
                JSONArray secArr = isChat ? null : json.optJSONArray("section_items");
                boolean hasExtras = !isChat && ((mpArr != null && mpArr.length() > 0)
                        || (secArr != null && secArr.length() > 0));
                boolean hasCommunity = !isChat && communityBundle.hasMatches();

                // عند الدردشة أو السؤال العام أو الطلب الخاص نُبقي رد Gemini كما هو دون أي تعديل أو بطاقات بحث
                if (!isChat && hasCommunity) {
                    boolean mentionsNotFound = reply.trim().isEmpty()
                            || reply.contains("غير مسجل")
                            || reply.contains("مفيش نتيجة");
                    if (places.isEmpty() && !hasExtras && mentionsNotFound) {
                        reply = buildCompactCommunityNote(communityBundle.matches.size(), false);
                    } else if (!reply.contains("أقسام مجتمع") && !reply.contains("أقسام المجتمع")) {
                        reply = reply + "\n\n" + buildCompactCommunityNote(communityBundle.matches.size(), true);
                    }
                }

                appendHistory("user", cleanQuery);
                appendHistory("assistant", reply);

                if (!isChat && (!places.isEmpty() || hasExtras || hasCommunity)) {
                    assistantPlaces.clear();
                    assistantPlaces.addAll(places);
                    lastGeminiCommunityMatches.clear();
                    if (hasCommunity) lastGeminiCommunityMatches.addAll(communityBundle.matches);
                    showingAssistantResults = true;
                    favoritesOnlyMode = false;
                    lastAssistantQuery = currentSearchQuery;
                    lastAssistantExtrasJson = hasExtras ? json : null;
                    updateFeatureChipStyles();
                    applyLocalFiltersAndRender();
                    showAssistantReply(reply, target, null);
                } else {
                    if (showingAssistantResults) {
                        showingAssistantResults = false;
                        assistantPlaces.clear();
                        clearAssistantExtras();
                        applyLocalFiltersAndRender();
                    } else {
                        clearAssistantExtras();
                    }
                    showAssistantReply(reply, target,
                            isChat ? "رد Gemini" : "تم الرد من Gemini • لا توجد بطاقات مطابقة في الدليل");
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
            String spokenReply = formatTextForTts(reply);
            if (!spokenReply.isEmpty()) {
                tts.speak(spokenReply, TextToSpeech.QUEUE_FLUSH, null, "shabramant_reply");
            }
        }
        if (target != null) {
            binding.motionRoot.transitionToStart();
            flyCameraTo(target, 17.5f, 55f, 20f);
        }
    }

    private String buildCompactCommunityNote(int count, boolean isAppend) {
        String prefix = isAppend ? "ولقيتلك كمان " : "لقيتلك ";
        if (count <= 1) {
            return prefix + "نتيجة مطابقة في أقسام مجتمع شبرامنت والجروب العام بالأسفل.";
        } else if (count == 2) {
            return prefix + "نتيجتين مطابقتين في أقسام مجتمع شبرامنت والجروب العام بالأسفل.";
        } else if (count <= 10) {
            return prefix + count + " نتائج مطابقة في أقسام مجتمع شبرامنت والجروب العام بالأسفل.";
        } else {
            return prefix + count + " نتيجة مطابقة في أقسام مجتمع شبرامنت والجروب العام بالأسفل.";
        }
    }

    private static String formatTextForTts(String text) {
        if (text == null) return "";
        String cleaned = text
                .replace("•", " ")
                .replace("✦", " ")
                .replace("★", " ")
                .replace("✓", " ")
                .replaceAll("[\\r\\n]+", ". ")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleaned.isEmpty()) return "";
        // فصل أرقام التليفونات (من 8 إلى 13 رقم) بمسافات للنطق الصوتي رقم رقم بدون المساس بالأسعار
        java.util.regex.Pattern phonePattern = java.util.regex.Pattern.compile(
                "(?<![0-9\\u0660-\\u0669.,])[0-9\\u0660-\\u0669]{8,13}(?![0-9\\u0660-\\u0669.,])");
        java.util.regex.Matcher matcher = phonePattern.matcher(cleaned);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String rawPhone = matcher.group();
            StringBuilder spaced = new StringBuilder();
            for (int i = 0; i < rawPhone.length(); i++) {
                char c = rawPhone.charAt(i);
                if (c >= '\u0660' && c <= '\u0669') {
                    c = (char) ('0' + (c - '\u0660'));
                }
                if (i > 0) spaced.append(' ');
                spaced.append(c);
            }
            matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(spaced.toString()));
        }
        matcher.appendTail(sb);
        return sb.toString();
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
        try {
            Location gps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            Location net = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            return chooseBetterLocation(gps, net);
        } catch (SecurityException ignored) {
            return null;
        }
    }

    private Location chooseBetterLocation(Location a, Location b) {
        if (a == null) return b;
        if (b == null) return a;
        long now = System.currentTimeMillis();
        long ageA = Math.max(0L, now - a.getTime());
        long ageB = Math.max(0L, now - b.getTime());
        float accA = a.hasAccuracy() ? a.getAccuracy() : 200f;
        float accB = b.hasAccuracy() ? b.getAccuracy() : 200f;
        boolean aFresh = ageA <= 120_000L;
        boolean bFresh = ageB <= 120_000L;
        if (aFresh && !bFresh && accA <= 100f) return a;
        if (bFresh && !aFresh && accB <= 100f) return b;
        if (accA + 25f < accB && ageA <= 300_000L) return a;
        if (accB + 25f < accA && ageB <= 300_000L) return b;
        return a.getTime() >= b.getTime() ? a : b;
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
        // نصفر حالة النفق وفلتر الإضاءة دائماً عند الرجوع للتطبيق حتى لا تفتح الخريطة سوداء بالنهار
        tunnelDarkActive = false;
        smoothedAmbientLux = -1f;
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
        smoothedAmbientLux = -1f;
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

    private void handleAmbientLightLux(float rawLux) {
        if (Float.isNaN(rawLux) || rawLux < 0f) return;

        // فلتر تنعيم (EMA) لمنع قفزات الحساس المفاجئة بسبب مرور يد أو ظل عابر
        smoothedAmbientLux = smoothedAmbientLux < 0f
                ? rawLux
                : (0.25f * rawLux + 0.75f * smoothedAmbientLux);
        float lux = smoothedAmbientLux;

        // وضع النفق بالحساس يعمل فقط أثناء القيادة الحية (التتبع الحي) بالنهار — يمنع تماماً التبديل العشوائي أثناء التصفح العادي
        if (isNightBySun() || !liveNavActive) {
            cancelPendingTunnelSwitch();
            if (tunnelDarkActive) {
                tunnelDarkActive = false;
                evaluateAndApplyMapTheme(false);
            }
            return;
        }

        if (lux >= OUTDOOR_DAYLIGHT_LUX) {
            hasSeenOutdoorDaylight = true;
        }

        boolean movingInVehicle = userLocation != null
                && userLocation.hasSpeed()
                && userLocation.getSpeed() >= TUNNEL_MIN_VEHICLE_SPEED_MPS;

        if (!tunnelDarkActive) {
            if (hasSeenOutdoorDaylight && movingInVehicle && lux <= TUNNEL_ENTER_LUX) {
                if (!Boolean.TRUE.equals(pendingTunnelDarkState)) {
                    scheduleTunnelSwitch(true, TUNNEL_ENTER_DELAY_MS);
                }
            } else if (Boolean.TRUE.equals(pendingTunnelDarkState) && (lux > TUNNEL_ENTER_LUX || !movingInVehicle)) {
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
            tunnelDarkActive = liveNavActive && targetDark;
            lastTunnelSwitchElapsedMs = SystemClock.elapsedRealtime();
            evaluateAndApplyMapTheme(false);
        };
        mapThemeHandler.postDelayed(pendingTunnelRunnable, effectiveDelay);
    }

    private void evaluateAndApplyMapTheme(boolean forceApply) {
        if (googleMap == null || isFinishing() || isDestroyed()) return;
        boolean shouldBeDark = isNightBySun() || (liveNavActive && tunnelDarkActive);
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

    // ==================== تكامل الإشعارات الفورية (FCM + أذونات + توجيه عميق + NOTIF_UPDATED) ====================

    private void requestNotificationPermissionIfNeeded() {
        NotificationHelper.createChannels(this);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (NotificationHelper.canPostNotifications(this)) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (prefs != null && prefs.getBoolean(KEY_NOTIF_PERM_REQUESTED, false)) {
            return;
        }
        if (prefs != null) {
            prefs.edit().putBoolean(KEY_NOTIF_PERM_REQUESTED, true).apply();
        }
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void syncNotificationTokenAndTopics(boolean force) {
        if (isFinishing() || isDestroyed()) return;
        FirebaseUser curUser = auth != null ? auth.getCurrentUser() : null;
        boolean isAdmin = isAdminUser(curUser);
        NotificationHelper.fetchAndRegisterCurrentToken(
                this,
                httpClient,
                BACKEND_URL,
                auth,
                isAdmin,
                force
        );
    }

    private void registerNotifUpdatedReceiver() {
        if (notifReceiverRegistered) return;
        IntentFilter filter = new IntentFilter(NotificationHelper.ACTION_NOTIF_UPDATED);
        ContextCompat.registerReceiver(this, notifUpdatedReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        notifReceiverRegistered = true;
    }

    private void unregisterNotifUpdatedReceiver() {
        if (!notifReceiverRegistered) return;
        try {
            unregisterReceiver(notifUpdatedReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        notifReceiverRegistered = false;
    }

    private void updateNotificationBadgeUi() {
        if (binding == null || isFinishing() || isDestroyed()) return;
        int unread = NotificationHelper.getUnreadCount(this);
        if (unread > 0) {
            int alertTint = Color.parseColor(ShabramantModelsAndUtils.isNightMode(this) ? "#FBBF24" : "#D97706");
            ImageViewCompat.setImageTintList(binding.btnHeaderAlerts, ColorStateList.valueOf(alertTint));
            binding.btnHeaderAlerts.setContentDescription("التنبيهات والإشعارات (" + unread + " غير مقروء)");
        } else {
            int normalTint = ShabramantModelsAndUtils.secondaryTextColor(this);
            ImageViewCompat.setImageTintList(binding.btnHeaderAlerts, ColorStateList.valueOf(normalTint));
            binding.btnHeaderAlerts.setContentDescription("التنبيهات والأخبار العاجلة");
        }
    }

    private void toggleCityAlertsBanner() {
        if (binding == null) return;
        boolean show = binding.cardCityAlert.getVisibility() != View.VISIBLE;
        if (show) {
            binding.cardCityAlert.setVisibility(View.VISIBLE);
            binding.tvCityAlert.setText("جاري فحص التنبيهات العاجلة لشبرامنت...");
            dynamicHelper.loadCityAlerts(true);
        } else {
            binding.cardCityAlert.setVisibility(View.GONE);
        }
    }

    private void showNotificationHistoryDialog() {
        if (isFinishing() || isDestroyed()) return;
        JSONArray saved = NotificationHelper.getSavedNotifications(this);
        NotificationHelper.markAllRead(this);
        updateNotificationBadgeUi();

        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(10));
        scroll.addView(box);

        AlertDialog[] dlgRef = new AlertDialog[1];

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.canPostNotifications(this)) {
            com.google.android.material.button.MaterialButton btnEnable =
                    ShabramantModelsAndUtils.createActionButton(this, "تفعيل إشعارات التطبيق", "#0F6E56", "#FFFFFF");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
            lp.bottomMargin = dp(8);
            btnEnable.setLayoutParams(lp);
            btnEnable.setOnClickListener(v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            });
            box.addView(btnEnable);
        }

        MaterialButton btnTopicPrefs = ShabramantModelsAndUtils.createActionButton(
                this, "تخصيص وتفضيلات الإشعارات", "#E1F5EE", "#0F6E56");
        LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        tpLp.bottomMargin = dp(10);
        btnTopicPrefs.setLayoutParams(tpLp);
        btnTopicPrefs.setOnClickListener(v -> {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            showNotificationTopicPreferencesSheet();
        });
        box.addView(btnTopicPrefs);

        if (saved.length() == 0) {
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText("لا توجد إشعارات واردة محفوظة حتى الآن.");
            tvEmpty.setTextSize(13.5f);
            tvEmpty.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(this));
            tvEmpty.setGravity(Gravity.CENTER);
            tvEmpty.setPadding(dp(8), dp(20), dp(8), dp(20));
            box.addView(tvEmpty);
        } else {
            for (int i = 0; i < saved.length(); i++) {
                JSONObject o = saved.optJSONObject(i);
                if (o == null) continue;
                String nId = ShabramantModelsAndUtils.optCleanString(o, "id");
                String nTitle = ShabramantModelsAndUtils.firstNonEmpty(
                        ShabramantModelsAndUtils.optCleanString(o, "title"), "شبرامنت لايف");
                String nBody = ShabramantModelsAndUtils.optCleanString(o, "body");
                String nType = ShabramantModelsAndUtils.optCleanString(o, "type").toLowerCase(Locale.ROOT);
                String nScreen = ShabramantModelsAndUtils.optCleanString(o, "screen").toLowerCase(Locale.ROOT);
                String nServiceId = ShabramantModelsAndUtils.optCleanString(o, "service_id");
                String nCategory = ShabramantModelsAndUtils.optCleanString(o, "category");
                long ts = o.optLong("ts", 0L);
                boolean wasUnread = !o.optBoolean("read", true);

                MaterialCardView card = new MaterialCardView(this);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                cLp.bottomMargin = dp(8);
                card.setLayoutParams(cLp);
                card.setRadius(dp(14));
                card.setCardElevation(dp(1));
                ShabramantModelsAndUtils.applyCardTheme(this, card);

                LinearLayout inner = new LinearLayout(this);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(12), dp(10), dp(12), dp(10));

                LinearLayout headerRow = new LinearLayout(this);
                headerRow.setOrientation(LinearLayout.HORIZONTAL);
                headerRow.setGravity(Gravity.CENTER_VERTICAL);

                TextView tvT = new TextView(this);
                tvT.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                tvT.setText(nTitle);
                tvT.setTextSize(14f);
                tvT.setTypeface(null, Typeface.BOLD);
                tvT.setTextColor(ShabramantModelsAndUtils.primaryTextColor(this));
                headerRow.addView(tvT);

                if (wasUnread) {
                    headerRow.addView(ShabramantModelsAndUtils.createBadgeView(this, "جديد", "#FEF3C7", "#92400E"));
                }
                inner.addView(headerRow);

                if (!nBody.isEmpty()) {
                    TextView tvB = new TextView(this);
                    tvB.setPadding(0, dp(3), 0, 0);
                    tvB.setText(nBody);
                    tvB.setTextSize(12.5f);
                    tvB.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(this));
                    inner.addView(tvB);
                }

                String timeStr = NotificationHelper.formatTime(ts);
                if (!timeStr.isEmpty()) {
                    TextView tvTime = new TextView(this);
                    tvTime.setPadding(0, dp(4), 0, 0);
                    tvTime.setText(timeStr);
                    tvTime.setTextSize(11f);
                    tvTime.setTextColor(ShabramantModelsAndUtils.accentGreenTextColor(this));
                    inner.addView(tvTime);
                }

                PendingNotificationRoute route = new PendingNotificationRoute(
                        nId,
                        nType,
                        nScreen.isEmpty() ? inferScreenFromNotificationType(nType) : nScreen,
                        nServiceId,
                        nCategory,
                        nTitle,
                        nBody
                );
                card.setClickable(true);
                card.setFocusable(true);
                card.setOnClickListener(v -> {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    routeToNotificationTarget(route);
                });

                card.addView(inner);
                box.addView(card);
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("مركز الإشعارات والتنبيهات (" + saved.length() + ")")
                .setView(scroll)
                .setNegativeButton("إغلاق", null)
                .setPositiveButton("التنبيهات العاجلة", (d, w) -> {
                    if (binding != null) {
                        binding.cardCityAlert.setVisibility(View.VISIBLE);
                        binding.tvCityAlert.setText("جاري فحص التنبيهات العاجلة لشبرامنت...");
                    }
                    dynamicHelper.loadCityAlerts(true);
                });
        if (saved.length() > 0) {
            builder.setNeutralButton("مسح السجل", (d, w) -> {
                NotificationHelper.clearHistory(this);
                toast("تم مسح سجل الإشعارات");
            });
        }
        dlgRef[0] = builder.create();
        dlgRef[0].show();
    }

    private void handleNotificationIntent(Intent intent) {
        if (intent == null || isFinishing() || isDestroyed()) return;
        if (intent.getBooleanExtra(EXTRA_NOTIF_HANDLED, false)) return;
        Bundle extras = intent.getExtras();
        if (extras == null || extras.isEmpty()) return;

        String notifId = readIntentExtra(extras, NotificationHelper.EXTRA_NOTIF_ID, "id", "google.message_id");
        String notifType = readIntentExtra(extras, NotificationHelper.EXTRA_NOTIF_TYPE, "type").toLowerCase(Locale.ROOT);
        String notifScreen = readIntentExtra(extras, NotificationHelper.EXTRA_NOTIF_SCREEN, "screen").toLowerCase(Locale.ROOT);
        String serviceId = readIntentExtra(extras, NotificationHelper.EXTRA_SERVICE_ID, "serviceId");
        String category = readIntentExtra(extras, NotificationHelper.EXTRA_CATEGORY);
        String title = readIntentExtra(extras, NotificationHelper.EXTRA_TITLE, "title");
        String body = readIntentExtra(extras, NotificationHelper.EXTRA_BODY, "body", "message");

        boolean hasNotifPayload = !notifId.isEmpty()
                || !notifType.isEmpty()
                || !notifScreen.isEmpty()
                || !serviceId.isEmpty()
                || !category.isEmpty()
                || !title.isEmpty()
                || !body.isEmpty();
        if (!hasNotifPayload) return;

        String dedupKey = notifId + "|" + notifType + "|" + notifScreen + "|" + serviceId + "|" + category;
        if (!notifId.isEmpty() && dedupKey.equals(lastHandledNotifKey)) {
            intent.putExtra(EXTRA_NOTIF_HANDLED, true);
            return;
        }
        intent.putExtra(EXTRA_NOTIF_HANDLED, true);
        lastHandledNotifKey = dedupKey;

        NotificationHelper.markAllRead(this);
        updateNotificationBadgeUi();

        String resolvedScreen = notifScreen.isEmpty()
                ? inferScreenFromNotificationType(notifType)
                : notifScreen;
        PendingNotificationRoute route = new PendingNotificationRoute(
                notifId, notifType, resolvedScreen, serviceId, category, title, body);

        if (binding != null) {
            binding.getRoot().post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    routeToNotificationTarget(route);
                }
            });
        }
    }

    private void routeToNotificationTarget(@NonNull PendingNotificationRoute route) {
        if (isFinishing() || isDestroyed() || binding == null) return;
        closeDrawerIfOpen();

        String screen = route.screen.trim().toLowerCase(Locale.ROOT);
        String type = route.type.trim().toLowerCase(Locale.ROOT);
        String serviceId = route.serviceId.trim();
        String category = route.category.trim();

        boolean isAdminTarget = screen.startsWith("admin")
                || type.startsWith("admin")
                || "new_business".equals(type)
                || "pending_review".equals(type)
                || "citizen_report".equals(type)
                || "report".equals(type);

        if (isAdminTarget) {
            FirebaseUser curUser = auth != null ? auth.getCurrentUser() : null;
            if (isAdminUser(curUser)) {
                pendingNotificationRoute = null;
                boolean isReportAdmin = "admin_reports".equals(screen)
                        || "citizen_report".equals(type)
                        || "report".equals(type);
                if (isReportAdmin && hasAdminPermission("reports") && dynamicHelper != null) {
                    dynamicHelper.openAdminSection("city_reports", "بلاغات المواطنين");
                } else if (ownerAdminHelper != null) {
                    ownerAdminHelper.showAdminPanelDialog("pending");
                }
            } else if (isSignedInWithGoogle()) {
                pendingNotificationRoute = route;
                syncServerSession();
            } else {
                toast("هذا الإشعار مخصص لإدارة الدليل");
            }
            return;
        }

        if (("business_profile".equals(screen) || "service".equals(screen) || "business".equals(screen))
                && !serviceId.isEmpty()) {
            openServiceById(serviceId, route.title, route.body);
            return;
        }

        boolean isMyBusinessTarget = "my_business".equals(screen)
                || type.startsWith("business")
                || "approved".equals(type)
                || "rejected".equals(type)
                || "verified".equals(type);
        if (isMyBusinessTarget) {
            if (isSignedInWithGoogle()) {
                if (ownerAdminHelper != null) ownerAdminHelper.showMyBusinessDialog();
            } else {
                requireGoogleSignIn(() -> {
                    if (ownerAdminHelper != null) ownerAdminHelper.showMyBusinessDialog();
                });
            }
            return;
        }

        if ("alerts".equals(screen) || "city_alerts".equals(screen)
                || "city_alert".equals(type) || "alert".equals(type)) {
            binding.cardCityAlert.setVisibility(View.VISIBLE);
            String preview = !route.body.isEmpty() ? route.body
                    : (!route.title.isEmpty() ? route.title : "جاري فحص التنبيهات العاجلة لشبرامنت...");
            binding.tvCityAlert.setText(preview);
            if (dynamicHelper != null) dynamicHelper.loadCityAlerts(true);
            return;
        }

        if ("market_prices".equals(screen) || "market_price".equals(type) || "price".equals(type)) {
            if (dynamicHelper != null) dynamicHelper.showMarketPricesDialog();
            return;
        }

        if ("blood_requests".equals(screen) || "blood_request".equals(type) || "blood".equals(type)) {
            if (dynamicHelper != null) dynamicHelper.showBloodRequestsDialog();
            return;
        }

        if ("reports".equals(screen) || "city_reports".equals(screen)) {
            if (dynamicHelper != null) dynamicHelper.loadCityReports(true);
            return;
        }

        if ("karam_ai".equals(screen) || "karam_ai".equals(type)) {
            if (karamAiHelper != null) karamAiHelper.showKaramAiSheet();
            return;
        }

        if (!serviceId.isEmpty()) {
            openServiceById(serviceId, route.title, route.body);
            return;
        }

        if (!category.isEmpty()) {
            selectCategory(category);
            return;
        }

        if (!route.title.isEmpty() || !route.body.isEmpty()) {
            String safeTitle = route.title.isEmpty() ? "إشعار شبرامنت لايف" : route.title;
            String safeBody = route.body.isEmpty() ? safeTitle : route.body;
            ShabramantModelsAndUtils.showSimpleDialog(this, safeTitle, safeBody);
        }
    }

    private void dispatchPendingAdminNotificationIfReady() {
        if (pendingNotificationRoute == null || isFinishing() || isDestroyed()) return;
        if (isAdminUser(auth != null ? auth.getCurrentUser() : null)) {
            PendingNotificationRoute next = pendingNotificationRoute;
            pendingNotificationRoute = null;
            routeToNotificationTarget(next);
        }
    }

    private void openServiceById(@NonNull String serviceId, @NonNull String fallbackTitle, @NonNull String fallbackBody) {
        String cleanId = serviceId.trim();
        if (cleanId.isEmpty() || isFinishing() || isDestroyed()) return;

        for (ServiceItem item : loadedServices) {
            if (cleanId.equals(item.id)) {
                openServiceProfileAndFocus(item);
                return;
            }
        }
        ServiceItem favItem = savedFavoriteItems.get(cleanId);
        if (favItem != null) {
            openServiceProfileAndFocus(favItem);
            return;
        }
        if (ownerAdminHelper != null) {
            for (ServiceItem mine : ownerAdminHelper.getMyBusinesses()) {
                if (cleanId.equals(mine.id)) {
                    openServiceProfileAndFocus(mine);
                    return;
                }
            }
        }

        if (db == null) return;
        db.collection("services").document(cleanId).get()
                .addOnSuccessListener(doc -> {
                    if (isFinishing() || isDestroyed()) return;
                    ServiceItem parsed = parseServiceDocumentSnapshot(doc);
                    if (parsed != null) {
                        openServiceProfileAndFocus(parsed);
                    } else if (!fallbackTitle.isEmpty() || !fallbackBody.isEmpty()) {
                        ShabramantModelsAndUtils.showSimpleDialog(
                                this,
                                fallbackTitle.isEmpty() ? "إشعار شبرامنت لايف" : fallbackTitle,
                                fallbackBody.isEmpty() ? fallbackTitle : fallbackBody);
                    } else {
                        toast("النشاط المطلوب غير متاح حالياً");
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!fallbackTitle.isEmpty() || !fallbackBody.isEmpty()) {
                        ShabramantModelsAndUtils.showSimpleDialog(
                                this,
                                fallbackTitle.isEmpty() ? "إشعار شبرامنت لايف" : fallbackTitle,
                                fallbackBody.isEmpty() ? fallbackTitle : fallbackBody);
                    } else {
                        toast("تعذر فتح بيانات النشاط المطلوب حالياً");
                    }
                });
    }

    private void openServiceProfileAndFocus(@NonNull ServiceItem item) {
        if (isFinishing() || isDestroyed()) return;
        if (item.position != null && googleMap != null) {
            flyCameraTo(item.position, 17f, 52f, 20f);
        }
        if (sheetsHelper != null) {
            sheetsHelper.showBusinessProfileDialog(item);
        }
    }

    private ServiceItem parseServiceDocumentSnapshot(DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return null;
        String name = doc.getString("name");
        if (name == null || name.trim().isEmpty()) return null;

        String ownerUid = ShabramantModelsAndUtils.firstNonEmpty(doc.getString("ownerUid"), doc.getString("uid"));
        String cat = doc.getString("category");
        String phone = doc.getString("phone");
        String whatsapp = ShabramantModelsAndUtils.firstNonEmpty(doc.getString("whatsapp"), doc.getString("whatsApp"));
        String address = doc.getString("address");
        String description = doc.getString("description");
        String workingHours = ShabramantModelsAndUtils.firstNonEmpty(
                doc.getString("hours"), doc.getString("workingHours"), doc.getString("working_hours"));
        List<ProductEntry> products = ShabramantModelsAndUtils.parseProductsObject(doc.get("products"));
        boolean delivery = Boolean.TRUE.equals(doc.getBoolean("hasDelivery"))
                || Boolean.TRUE.equals(doc.getBoolean("delivery"));
        Boolean isOpen = doc.getBoolean("isOpen");
        boolean verified = Boolean.TRUE.equals(doc.getBoolean("verified"));
        String status = ShabramantModelsAndUtils.firstNonEmpty(doc.getString("status"), "approved");
        String rejectionReason = ShabramantModelsAndUtils.firstNonEmpty(
                doc.getString("rejectReason"),
                doc.getString("rejectionReason"),
                doc.getString("rejection_reason"),
                doc.getString("reason"));
        String logoUrl = ShabramantModelsAndUtils.firstNonEmpty(doc.getString("logoUrl"), doc.getString("logo_url"));
        String coverUrl = ShabramantModelsAndUtils.firstNonEmpty(doc.getString("coverUrl"), doc.getString("cover_url"));
        Double lat = getDoubleFromDoc(doc, "lat");
        Double lng = getDoubleFromDoc(doc, "lng");
        LatLng pos = (lat != null && lng != null
                && ShabramantModelsAndUtils.isFiniteCompat(lat)
                && ShabramantModelsAndUtils.isFiniteCompat(lng))
                ? new LatLng(lat, lng) : null;
        Double ratingObj = getDoubleFromDoc(doc, "rating");
        double rating = (ratingObj != null && ShabramantModelsAndUtils.isFiniteCompat(ratingObj)) ? ratingObj : 0.0;
        String mapsUrl = ShabramantModelsAndUtils.firstNonEmpty(doc.getString("mapsUrl"), doc.getString("maps_url"));
        String cardTheme = ShabramantCardThemes.normalizeKey(
                ShabramantModelsAndUtils.firstNonEmpty(doc.getString("cardTheme"), doc.getString("card_theme")));

        return new ServiceItem(
                doc.getId(), ownerUid, name.trim(), cat, phone, whatsapp, address,
                description, workingHours, products, delivery, isOpen, verified,
                status, rejectionReason, logoUrl, coverUrl, pos, "firestore", rating, mapsUrl, cardTheme);
    }

    private Double getDoubleFromDoc(@NonNull DocumentSnapshot doc, @NonNull String field) {
        Object raw = doc.get(field);
        if (raw instanceof Number) {
            double v = ((Number) raw).doubleValue();
            return ShabramantModelsAndUtils.isFiniteCompat(v) ? v : null;
        }
        if (raw instanceof String) {
            try {
                double v = Double.parseDouble(((String) raw).trim());
                return ShabramantModelsAndUtils.isFiniteCompat(v) ? v : null;
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    @NonNull
    private String inferScreenFromNotificationType(@NonNull String type) {
        return ShabramantDeepLinkHelper.inferScreenFromNotificationType(type);
    }

    @NonNull
    private String readIntentExtra(@NonNull Bundle extras, @NonNull String... keys) {
        return ShabramantDeepLinkHelper.readIntentExtra(extras, keys);
    }

    // ==================== روابط المشاركة العميقة (App Links / Deep Links) ====================

    private void handleDeepLinkIntent(Intent intent) {
        if (intent == null || isFinishing() || isDestroyed()) return;
        if (intent.getBooleanExtra(EXTRA_DEEPLINK_HANDLED, false)) return;
        ShabramantDeepLinkHelper.ParsedLink parsed = ShabramantDeepLinkHelper.parseDeepLinkUri(intent.getData());
        if (!parsed.valid) return;

        intent.putExtra(EXTRA_DEEPLINK_HANDLED, true);

        String serviceId = parsed.serviceId;
        String reportId = parsed.reportId;
        String category = parsed.category;

        final String finalServiceId = serviceId.trim();
        final String finalReportId = reportId.trim();
        final String finalCategory = category.trim();

        if (binding != null) {
            binding.getRoot().post(() -> {
                if (isFinishing() || isDestroyed()) return;
                closeDrawerIfOpen();
                if (!finalServiceId.isEmpty()) {
                    openServiceById(finalServiceId, "", "");
                } else if (!finalReportId.isEmpty()) {
                    openReportById(finalReportId);
                } else if (!finalCategory.isEmpty()) {
                    selectCategory(finalCategory);
                }
            });
        }
    }

    private void openReportById(@NonNull String reportId) {
        String cleanId = reportId.trim();
        if (cleanId.isEmpty() || isFinishing() || isDestroyed()) return;
        for (ShabramantDynamicHelper.SectionItem rep : approvedReports) {
            if (cleanId.equals(rep.id)) {
                if (rep.hasLocation() && googleMap != null) {
                    flyCameraTo(new LatLng(rep.lat, rep.lng), 17f, 52f, 20f);
                }
                if (sheetsHelper != null) sheetsHelper.showReportDetailBottomSheet(rep);
                return;
            }
        }
        if (dynamicHelper != null) {
            for (ShabramantDynamicHelper.SectionItem rep : dynamicHelper.getApprovedReports()) {
                if (cleanId.equals(rep.id)) {
                    if (rep.hasLocation() && googleMap != null) {
                        flyCameraTo(new LatLng(rep.lat, rep.lng), 17f, 52f, 20f);
                    }
                    if (sheetsHelper != null) sheetsHelper.showReportDetailBottomSheet(rep);
                    return;
                }
            }
            pendingDeepLinkReportId = cleanId;
            dynamicHelper.loadCityReports(false);
        }
    }

    // ==================== تفضيلات اهتمامات الإشعارات (FCM Topics BottomSheet) ====================

    private void showNotificationTopicPreferencesSheet() {
        if (isFinishing() || isDestroyed()) return;
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        boolean night = ShabramantModelsAndUtils.isNightMode(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        int sheetBgFallback = night ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF");
        int sheetBg = ShabramantModelsAndUtils.resolveThemeColor(this,
                com.google.android.material.R.attr.colorSurfaceContainerLow, sheetBgFallback);
        android.graphics.drawable.GradientDrawable topRounded = new android.graphics.drawable.GradientDrawable();
        topRounded.setColor(sheetBg);
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        root.setBackground(topRounded);

        View handle = new View(this);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.setMargins(0, dp(10), 0, dp(10));
        handle.setLayoutParams(hLp);
        handle.setBackground(ShabramantModelsAndUtils.createPillBackground(this, night ? "#3B4554" : "#CBD5E1"));
        root.addView(handle);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(2), dp(18), dp(20));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("تفضيلات الإشعارات والتنبيهات");
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ShabramantModelsAndUtils.primaryTextColor(this));
        body.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setPadding(0, dp(3), 0, dp(12));
        tvSub.setText("اختر نوع التنبيهات التي تهمك في شبرامنت لتصلك فور حدوثها دون إزعاج.");
        tvSub.setTextSize(12.5f);
        tvSub.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(this));
        body.addView(tvSub);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.canPostNotifications(this)) {
            MaterialButton btnAllow = ShabramantModelsAndUtils.createActionButton(
                    this, "السماح بإشعارات التطبيق أولاً", "#0F6E56", "#FFFFFF");
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
            aLp.bottomMargin = dp(10);
            btnAllow.setLayoutParams(aLp);
            btnAllow.setOnClickListener(v -> {
                sheet.dismiss();
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            });
            body.addView(btnAllow);
        }

        for (String[] topicInfo : NotificationHelper.INTEREST_TOPICS) {
            final String topicKey = topicInfo[0];
            final String label = topicInfo[1];
            final String desc = topicInfo[2];

            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = dp(8);
            card.setLayoutParams(cLp);
            card.setRadius(dp(14));
            card.setCardElevation(0f);
            ShabramantModelsAndUtils.applyCardTheme(this, card);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvL = new TextView(this);
            tvL.setText(label);
            tvL.setTextSize(14f);
            tvL.setTypeface(null, Typeface.BOLD);
            tvL.setTextColor(ShabramantModelsAndUtils.primaryTextColor(this));
            textCol.addView(tvL);

            TextView tvD = new TextView(this);
            tvD.setText(desc);
            tvD.setTextSize(11.5f);
            tvD.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(this));
            textCol.addView(tvD);

            SwitchMaterial sw = new SwitchMaterial(this);
            sw.setChecked(NotificationHelper.isInterestTopicEnabled(this, topicKey));
            sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
                NotificationHelper.setInterestTopicEnabled(this, topicKey, isChecked);
                toast(isChecked ? "تم تفعيل: " + label : "تم إيقاف: " + label);
            });

            row.addView(textCol);
            row.addView(sw);
            card.addView(row);
            body.addView(card);
        }

        MaterialButton btnDone = ShabramantModelsAndUtils.createActionButton(this, "تم", "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        dLp.topMargin = dp(6);
        btnDone.setLayoutParams(dLp);
        btnDone.setOnClickListener(v -> sheet.dismiss());
        body.addView(btnDone);

        root.addView(body);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            body.setPadding(dp(18), dp(2), dp(18), sysBars.bottom + dp(20));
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

    // ==================== حذف الحساب والبيانات من داخل التطبيق (Google Play Data Safety) ====================

    private void confirmAccountDeletion() {
        FirebaseUser user = auth != null ? auth.getCurrentUser() : null;
        if (user == null || user.isAnonymous()) {
            toast("أنت تتصفح كضيف حالياً ولا يوجد حساب مسجل لحذفه");
            return;
        }
        String email = user.getEmail() == null ? "" : user.getEmail();
        new AlertDialog.Builder(this)
                .setTitle("طلب حذف الحساب والبيانات")
                .setMessage("هل تريد حذف حسابك (" + (email.isEmpty() ? user.getUid() : email) + ") وجميع بياناتك المحلية والمرتبطة بالتطبيق؟\n\nسيتم إرسال طلب إزالة كامل لإدارة الدليل وحذف حساب المصادقة وتسجيل خروجك فوراً.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("متابعة", (d, w) ->
                        new AlertDialog.Builder(this)
                                .setTitle("تأكيد نهائي لحذف الحساب")
                                .setMessage("لا يمكن التراجع عن هذه الخطوة. هل أنت متأكد من رغبتك في حذف الحساب؟")
                                .setNegativeButton("تراجع", null)
                                .setPositiveButton("نعم، احذف حسابي", (d2, w2) -> executeAccountDeletion(user))
                                .show())
                .show();
    }

    private void executeAccountDeletion(@NonNull FirebaseUser user) {
        String email = user.getEmail() == null ? "" : user.getEmail();
        String uid = user.getUid();
        String displayName = user.getDisplayName() == null ? "" : user.getDisplayName();
        toast("جاري تنفيذ طلب حذف الحساب والبيانات...");

        Runnable finishLocalCleanup = () -> {
            if (isFinishing() || isDestroyed()) return;
            favoriteIds.clear();
            savedFavoriteItems.clear();
            ShabramantModelsAndUtils.persistFavorites(prefs, favoriteIds, savedFavoriteItems);
            NotificationHelper.clearHistory(this);
            getSharedPreferences("shabramant_community_prefs", MODE_PRIVATE).edit().clear().apply();
            getSharedPreferences(ShabramantCommunityCoreHelper.CACHE_PREFS, MODE_PRIVATE).edit().clear().apply();
            getSharedPreferences("shabramant_private_chats_v1", MODE_PRIVATE).edit().clear().apply();
            ShabramantKaramAiHelper.clearAllLocalData(this);
            resetLocalAdminSessionState();
            pendingNotificationRoute = null;
            if (dynamicHelper != null) dynamicHelper.resetAdminState();
            if (ownerAdminHelper != null) ownerAdminHelper.clearMyBusinesses();

            user.delete().addOnCompleteListener(deleteTask -> {
                if (isFinishing() || isDestroyed()) return;
                if (googleSignInClient != null) {
                    googleSignInClient.signOut();
                }
                auth.signOut();
                NotificationHelper.syncTopics(this, false);
                updateAccountUi();
                auth.signInAnonymously().addOnCompleteListener(t -> {
                    if (!isFinishing() && !isDestroyed()) {
                        loadServicesByCategory(currentCategory);
                    }
                });
                String msg = deleteTask.isSuccessful()
                        ? "تم حذف حسابك وتصفير بياناتك من الجهاز وتسجيل طلب إزالة الأنشطة المرتبطة بنجاح ✓"
                        : "تم تسجيل خروجك وتصفير بياناتك المحلية وإرسال طلب الحذف الكامل للإدارة للمعالجة الفورية ✓";
                ShabramantModelsAndUtils.showSimpleDialog(this, "طلب حذف الحساب والبيانات", msg);
            });
        };

        if (dynamicHelper != null) {
            dynamicHelper.submitAccountDeletionTicket(email, uid, displayName, finishLocalCleanup);
        } else {
            finishLocalCleanup.run();
        }
    }

    // ==================== تحديثات وتقييم Google Play داخل التطبيق (In-App Updates & Review) ====================

    private void checkForPlayInAppUpdates() {
        try {
            appUpdateManager = AppUpdateManagerFactory.create(this);
            appUpdateListener = state -> {
                if (state.installStatus() == InstallStatus.DOWNLOADED) {
                    showUpdateDownloadedSnackbar();
                }
            };
            appUpdateManager.registerListener(appUpdateListener);
            appUpdateManager.getAppUpdateInfo().addOnSuccessListener(info -> {
                if (isFinishing() || isDestroyed() || info == null) return;
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    showUpdateDownloadedSnackbar();
                } else if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                        && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                    try {
                        appUpdateManager.startUpdateFlowForResult(
                                info,
                                inAppUpdateLauncher,
                                AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build());
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
            // يتجاهل تلقائياً عند التشغيل خارج متجر Google Play (مثل تثبيت APK مباشر)
        }
    }

    private void showUpdateDownloadedSnackbar() {
        if (binding == null || isFinishing() || isDestroyed()) return;
        try {
            Snackbar.make(binding.getRoot(), "تم تنزيل تحديث جديد لشبرامنت لايف", Snackbar.LENGTH_INDEFINITE)
                    .setAction("إعادة التشغيل", v -> {
                        if (appUpdateManager != null) {
                            appUpdateManager.completeUpdate();
                        }
                    })
                    .show();
        } catch (Throwable ignored) {
        }
    }

    private void recordPositiveEngagementAndMaybeReview() {
        if (prefs == null) return;
        int nextCount = prefs.getInt(KEY_POSITIVE_EVENTS_COUNT, 0) + 1;
        prefs.edit().putInt(KEY_POSITIVE_EVENTS_COUNT, nextCount).apply();
        if (nextCount >= 2) {
            maybeRequestInAppReview();
        }
    }

    private void maybeRequestInAppReview() {
        if (prefs == null || isFinishing() || isDestroyed()) return;
        long now = System.currentTimeMillis();
        long lastPrompt = prefs.getLong(KEY_LAST_REVIEW_PROMPT_MS, 0L);
        long thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L;
        if (lastPrompt > 0L && (now - lastPrompt) < thirtyDaysMs) return;
        prefs.edit().putLong(KEY_LAST_REVIEW_PROMPT_MS, now).apply();

        try {
            ReviewManager reviewManager = ReviewManagerFactory.create(this);
            reviewManager.requestReviewFlow().addOnCompleteListener(task -> {
                if (task.isSuccessful() && !isFinishing() && !isDestroyed()) {
                    try {
                        reviewManager.launchReviewFlow(this, task.getResult());
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    // ==================== بطاقة النوبتجية والمتاح الآن (الصيدليات والعيادات) ====================

    private void renderOnDutyHighlightCard(@NonNull List<ServiceItem> filtered) {
        if (binding == null || filtered.isEmpty()) return;
        List<ServiceItem> onDuty = new ArrayList<>();
        for (ServiceItem item : filtered) {
            String hrs = item.workingHours == null ? "" : item.workingHours.toLowerCase(Locale.ROOT);
            boolean is24h = hrs.contains("24") || hrs.contains("٢٤") || hrs.contains("نوبتج") || hrs.contains("طوال");
            if (Boolean.TRUE.equals(item.isOpen) || is24h) {
                onDuty.add(item);
            }
        }
        if (onDuty.isEmpty()) return;

        boolean isPharm = "pharmacies".equals(currentCategory);
        boolean night = ShabramantModelsAndUtils.isNightMode(this);

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setRadius(dp(18));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(Color.parseColor(night ? "#0D2B24" : "#ECFDF5"));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(Color.parseColor(night ? "#10B981" : "#0F6E56"));

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvTitle.setText(isPharm
                ? "صيدليات مفتوحة ونوبتجية الآن (" + onDuty.size() + ")"
                : "عيادات متاحة الآن (" + onDuty.size() + ")");
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.parseColor(night ? "#6EE7B7" : "#065F46"));
        header.addView(tvTitle);

        header.addView(ShabramantModelsAndUtils.createBadgeView(
                this, "● متاح الآن", night ? "#064E3B" : "#D1FAE5", night ? "#A7F3D0" : "#065F46"));
        inner.addView(header);

        int limit = Math.min(3, onDuty.size());
        for (int i = 0; i < limit; i++) {
            ServiceItem svc = onDuty.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(2));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvN = new TextView(this);
            tvN.setText(svc.name + (svc.verified ? " ✓" : ""));
            tvN.setTextSize(13.5f);
            tvN.setTypeface(null, Typeface.BOLD);
            tvN.setTextColor(ShabramantModelsAndUtils.primaryTextColor(this));
            col.addView(tvN);

            String subTxt = !svc.workingHours.isEmpty() ? svc.workingHours : svc.address;
            if (!subTxt.isEmpty()) {
                TextView tvS = new TextView(this);
                tvS.setText(subTxt);
                tvS.setTextSize(11.5f);
                tvS.setMaxLines(1);
                tvS.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tvS.setTextColor(ShabramantModelsAndUtils.secondaryTextColor(this));
                col.addView(tvS);
            }
            col.setOnClickListener(v -> sheetsHelper.showBusinessProfileDialog(svc));
            row.addView(col);

            if (!svc.phone.trim().isEmpty()) {
                MaterialButton btnCall = ShabramantModelsAndUtils.createActionButton(this, "اتصال", "#0F6E56", "#FFFFFF");
                btnCall.setOnClickListener(v -> ShabramantModelsAndUtils.dialNumber(this, svc.phone));
                row.addView(btnCall);
            }
            if (svc.position != null) {
                MaterialButton btnDir = ShabramantModelsAndUtils.createActionButton(this, "مسار", "#D1FAE5", "#065F46");
                btnDir.setOnClickListener(v -> startInAppRoute(svc.position, svc.name,
                        () -> ShabramantModelsAndUtils.openDirections(this, svc)));
                row.addView(btnDir);
            }
            inner.addView(row);
        }

        card.addView(inner);
        binding.llServicesContainer.addView(card, 0);
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerNotifUpdatedReceiver();
        updateNotificationBadgeUi();
        try {
            FirebaseCrashlytics.getInstance().setCustomKey("user_role", adminRoleFromServer);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onStop() {
        unregisterNotifUpdatedReceiver();
        super.onStop();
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
        if (appUpdateManager != null) {
            try {
                appUpdateManager.getAppUpdateInfo().addOnSuccessListener(info -> {
                    if (info != null && info.installStatus() == InstallStatus.DOWNLOADED) {
                        showUpdateDownloadedSnackbar();
                    }
                });
            } catch (Throwable ignored) {
            }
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
        if (appUpdateManager != null && appUpdateListener != null) {
            try {
                appUpdateManager.unregisterListener(appUpdateListener);
            } catch (Throwable ignored) {
            }
            appUpdateListener = null;
        }
        unregisterNotifUpdatedReceiver();
        stopLiveNavigation(false);
        if (dynamicHelper != null) dynamicHelper.stopAdAutoRotate();
        if (karamAiHelper != null) karamAiHelper.cleanupOnDestroy();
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
