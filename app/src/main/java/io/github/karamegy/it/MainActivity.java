package io.github.karamegy.it;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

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
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.tasks.Task;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import io.github.karamegy.it.databinding.ActivityMainBinding;
import io.github.karamegy.it.databinding.BottomSheetBusinessProfileBinding;
import io.github.karamegy.it.databinding.BottomSheetReportDetailsBinding;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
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
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final String BACKEND_URL = "https://dry-voice-98ef.haretg.workers.dev/api/assistant";
    private static final LatLng SHABRAMANT_CENTER = new LatLng(29.945, 31.186);

    // بريد ومعرّف المشرف المطابقان لإعدادات السيرفر وقواعد Firestore
    private static final String ADMIN_EMAIL = "haretg@gmail.com";
    private static final String ADMIN_UID = "deJCEEu5FjY82yS2lMLIc6h3jVy1";

    private static final String PREFS_NAME = "shabramant_live_prefs";
    private static final String KEY_FAVORITES = "favorite_service_ids";
    private static final String KEY_FAVORITE_PLACES_JSON = "favorite_places_json";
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

    private static final class ProductEntry {
        final String name;
        final String price;
        final String unit;

        ProductEntry(String name, String price, String unit) {
            this.name = name == null ? "" : name.trim();
            this.price = price == null ? "" : price.trim();
            this.unit = unit == null ? "" : unit.trim();
        }

        String formattedPriceTag() {
            StringBuilder rhs = new StringBuilder();
            if (!price.isEmpty()) rhs.append(price);
            if (!unit.isEmpty()) {
                if (rhs.length() > 0) rhs.append(" ");
                rhs.append(unit);
            }
            return rhs.toString();
        }

        String toDisplayLine() {
            String rhs = formattedPriceTag();
            if (rhs.isEmpty()) return name;
            return name + " - " + rhs;
        }
    }

    private static final class ServiceItem {
        final String id;
        final String ownerUid;
        final String name;
        final String category;
        final String phone;
        final String whatsapp;
        final String address;
        final String description;
        final String workingHours;
        final List<ProductEntry> products;
        final boolean delivery;
        final Boolean isOpen;
        final boolean verified;
        final String status;
        final String rejectionReason;
        final String logoUrl;
        final String coverUrl;
        final LatLng position;
        final String source;
        final double rating;
        final String mapsUrl;

        ServiceItem(String id, String ownerUid, String name, String category,
                    String phone, String whatsapp, String address, String description,
                    String workingHours, List<ProductEntry> products, boolean delivery,
                    Boolean isOpen, boolean verified, String status, String rejectionReason,
                    String logoUrl, String coverUrl, LatLng position, String source,
                    double rating, String mapsUrl) {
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
        }
    }

    private interface BackendCallback {
        void onSuccess(JSONObject json);
        void onError(String message);
    }

    private ActivityMainBinding binding;
    private GoogleMap googleMap;
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private GoogleSignInClient googleSignInClient;
    private OkHttpClient httpClient;
    private ShabramantDynamicHelper dynamicHelper;
    private SpeechRecognizer speechRecognizer;
    private TextToSpeech tts;
    private SharedPreferences prefs;

    private final Map<Integer, String> chipToCategory = new HashMap<>();
    private final List<ServiceItem> loadedServices = new ArrayList<>();
    private final List<ServiceItem> assistantPlaces = new ArrayList<>();
    private final List<ServiceItem> myBusinesses = new ArrayList<>();
    private final Map<String, ServiceItem> savedFavoriteItems = new HashMap<>();
    private final List<JSONObject> chatHistory = new ArrayList<>();

    private List<ServiceItem> displayedServices = new ArrayList<>();
    private Set<String> favoriteIds = new HashSet<>();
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
    private boolean suppressChipListener = false;
    private int mapLayerStep = 0;
    private int lastAppliedBottomInset = -1;

    private String currentCategory = "pharmacies";
    private String currentSearchQuery = "";
    private String lastAssistantQuery = "";
    private String gasEmergencyNumber = "";
    private JSONObject lastAssistantExtrasJson;
    private Location userLocation;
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

    private String pendingImageUploadType = "logo";
    private EditText pendingLogoUrlInput;
    private EditText pendingCoverUrlInput;
    private ImageView pendingLogoPreview;
    private ImageView pendingCoverPreview;
    private TextView pendingLogoStatus;
    private TextView pendingCoverStatus;
    private MaterialButton pendingPickLogoBtn;
    private MaterialButton pendingPickCoverBtn;
    private String pendingLogoSavedUrl = "";
    private String pendingCoverSavedUrl = "";
    private AlertDialog activeBusinessFormDialog;
    private int activeImageUploads = 0;

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;
                boolean isLogo = "logo".equals(pendingImageUploadType);
                EditText targetInput = isLogo ? pendingLogoUrlInput : pendingCoverUrlInput;
                ImageView targetPreview = isLogo ? pendingLogoPreview : pendingCoverPreview;
                TextView targetStatus = isLogo ? pendingLogoStatus : pendingCoverStatus;
                MaterialButton pickBtn = isLogo ? pendingPickLogoBtn : pendingPickCoverBtn;
                String fallbackUrl = isLogo ? pendingLogoSavedUrl : pendingCoverSavedUrl;
                if (targetInput == null || targetPreview == null) {
                    toast("تم إعادة تحميل الشاشة — افتح التعديل واختر الصورة مرة أخرى");
                    return;
                }
                uploadSelectedImage(uri, pendingImageUploadType, targetInput, targetPreview,
                        targetStatus, pickBtn, fallbackUrl);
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
        loadSavedFavorites();
        String savedSync = formatSyncTime(prefs.getLong(KEY_LAST_SYNC_MS, 0L));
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
        initCategoryMaps();
        initGoogleSignIn();
        initMap();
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
        updateAccountUi();
        ensureUidAuth();
    }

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
                        showReportDetailBottomSheet(report);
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
                            pendingLocationAction = capture;
                            locationPermissionLauncher.launch(new String[]{
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                            });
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
                binding.drawerLayout.openDrawer(GravityCompat.START);
            } else {
                startGoogleSignIn(null);
            }
        });

        binding.btnGoogleSignIn.setOnClickListener(v -> startGoogleSignIn(null));

        binding.btnMyBusiness.setOnClickListener(v -> {
            closeDrawerIfOpen();
            requireGoogleSignIn(this::showMyBusinessDialog);
        });

        binding.btnAdminPanel.setOnClickListener(v -> {
            closeDrawerIfOpen();
            if (isAdminUser(auth.getCurrentUser())) {
                showAdminPanelDialog("pending");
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
                    isAdminFromServer = false;
                    if (dynamicHelper != null) dynamicHelper.resetAdminState();
                    updateAccountUi();
                    syncServerSession();
                    loadMyBusinesses(false);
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
                    toast("فشل ربط حساب جوجل بـ Firebase: " + safeMsg(e));
                });
    }

    private void signOutGoogle() {
        isAdminFromServer = false;
        if (dynamicHelper != null) dynamicHelper.resetAdminState();
        myBusinesses.clear();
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
            binding.tvAccountBadge.setText("مشرف الدليل ✓");
            binding.tvAccountBadge.setBackground(createPillBackground("#0F766E"));
            binding.tvAccountBadge.setVisibility(View.VISIBLE);
            return;
        }
        if (myBusinesses.isEmpty()) {
            binding.tvAccountBadge.setVisibility(View.GONE);
            return;
        }
        ServiceItem primary = myBusinesses.get(0);
        if (primary.verified) {
            binding.tvAccountBadge.setText("نشاط موثق ✓");
            binding.tvAccountBadge.setBackground(createPillBackground("#166534"));
        } else if ("approved".equals(primary.status)) {
            binding.tvAccountBadge.setText("نشاط معتمد");
            binding.tvAccountBadge.setBackground(createPillBackground("#0F6E56"));
        } else if ("pending".equals(primary.status)) {
            binding.tvAccountBadge.setText("قيد المراجعة");
            binding.tvAccountBadge.setBackground(createPillBackground("#D97706"));
        } else {
            binding.tvAccountBadge.setText("مرفوض / موقوف");
            binding.tvAccountBadge.setBackground(createPillBackground("#DC2626"));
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
                        String savedSync = formatSyncTime(prefs.getLong(KEY_LAST_SYNC_MS, 0L));
                        binding.tvSyncBadge.setText(savedSync.isEmpty()
                                ? "دليل شبرامنت • Gemini"
                                : "آخر مزامنة • " + savedSync);
                        initialLoadData();
                    });
        } else {
            if (isSignedInWithGoogle()) {
                syncServerSession();
                loadMyBusinesses(false);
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

        if (hasLocationPermission()) {
            try {
                map.setMyLocationEnabled(true);
            } catch (SecurityException ignored) {
            }
        }

        map.setOnInfoWindowClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof ShabramantDynamicHelper.SectionItem) {
                showReportDetailBottomSheet((ShabramantDynamicHelper.SectionItem) tag);
            } else if (tag instanceof ServiceItem) {
                showBusinessProfileDialog((ServiceItem) tag);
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
                requireGoogleSignIn(() -> showBusinessFormDialog(null)));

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
            showingAssistantResults = false;
            clearAssistantExtras();
            dynamicHelper.refreshAppConfig(false);
            loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
            dynamicHelper.loadCityAlerts(false);
            dynamicHelper.loadCityReports(false);
            if (isSignedInWithGoogle()) {
                syncServerSession();
                loadMyBusinesses(false);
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
                pendingLocationAction = this::moveCameraToUserLocation;
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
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
                    toast("إظهار حركة المرور والزحمة");
                    break;
            }
        });

        binding.btnMapReset.setOnClickListener(v -> {
            if (googleMap == null) {
                toast("الخريطة غير جاهزة حالياً");
                return;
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
        Location loc = getLastKnownUserLocation();
        if (loc != null) {
            userLocation = loc;
            binding.motionRoot.transitionToStart();
            flyCameraTo(new LatLng(loc.getLatitude(), loc.getLongitude()), 16.5f, 45f, 0f);
            toast("تم التمركز على موقعك الحالي");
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
                hideKeyboard(tv);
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
                    pendingLocationAction = this::activateNearestSort;
                    locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    });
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
            showPrayerTimesDialog();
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
            requireGoogleSignIn(() -> showBusinessFormDialog(null));
        });
    }

    // 7) شرائح الطوارئ الفورية (الأساسية + طوارئ الغاز الديناميكية من السيرفر)
    private void initEmergencyChips() {
        binding.chipEmAmbulance.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dialNumber("123");
        });
        binding.chipEmPolice.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dialNumber("122");
        });
        binding.chipEmFire.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dialNumber("180");
        });
        binding.chipEmElectricity.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dialNumber("121");
        });
        binding.chipEmWater.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dialNumber("125");
        });
        updateGasEmergencyChip();
    }

    private void updateGasEmergencyChip() {
        if (gasEmergencyNumber.isEmpty()) {
            binding.chipEmGas.setVisibility(View.GONE);
        } else {
            binding.chipEmGas.setVisibility(View.VISIBLE);
            binding.chipEmGas.setOnClickListener(v -> {
                closeDrawerIfOpen();
                dialNumber(gasEmergencyNumber);
            });
        }
    }

    private void dialNumber(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            toast("رقم الاتصال غير متاح حالياً");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.trim())));
        } catch (ActivityNotFoundException e) {
            toast("لا يوجد تطبيق اتصال على هذا الجهاز");
        }
    }

    private void openWhatsApp(String rawPhone, String bizName) {
        String digits = normalizeEgyptianPhoneForWhatsApp(rawPhone);
        if (digits.isEmpty()) {
            toast("لا يوجد رقم واتساب صالح لهذا النشاط");
            return;
        }
        String appName = (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
        String text = "السلام عليكم، بخصوص " + bizName + " (من تطبيق " + appName + ")";
        String encoded;
        try {
            encoded = URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            encoded = "";
        }
        String url = "https://wa.me/" + digits + (encoded.isEmpty() ? "" : "?text=" + encoded);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("تعذر فتح واتساب على هذا الجهاز");
        }
    }

    private void shareBusiness(ServiceItem item) {
        String appName = (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
        StringBuilder sb = new StringBuilder();
        sb.append(item.name).append(" (").append(getCategoryLabel(item.category)).append(")\n");
        if (!item.address.isEmpty()) sb.append("العنوان: ").append(item.address).append("\n");
        if (!item.workingHours.isEmpty()) sb.append("المواعيد: ").append(item.workingHours).append("\n");
        if (!item.phone.isEmpty()) sb.append("الهاتف: ").append(item.phone).append("\n");
        if (item.position != null) {
            sb.append("الموقع: https://maps.google.com/?q=")
                    .append(item.position.latitude).append(",").append(item.position.longitude).append("\n");
        } else if (!item.mapsUrl.isEmpty()) {
            sb.append("الموقع: ").append(item.mapsUrl).append("\n");
        }
        sb.append("\nعبر تطبيق ").append(appName);

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, sb.toString().trim());
        try {
            startActivity(Intent.createChooser(sendIntent, "مشاركة " + item.name));
        } catch (ActivityNotFoundException e) {
            toast("تعذر فتح قائمة المشاركة");
        }
    }

    private void copyToClipboard(String label, String text) {
        if (text == null || text.trim().isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text.trim()));
            toast("تم نسخ " + label);
        }
    }

    private String normalizeEgyptianPhoneForWhatsApp(String raw) {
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
                        ServiceItem item = parseBusinessDoc(doc, "approved");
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
                List<ServiceItem> items = parsePlacesArray(json.optJSONArray("places"));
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
            binding.tvSyncBadge.setText("دليل شبرامنت • " + formatSyncTime(nowMs));
        }
        applyLocalFiltersAndRender();
    }

    private void handleServicesLoadError() {
        String lastSync = formatSyncTime(prefs.getLong(KEY_LAST_SYNC_MS, 0L));
        if (lastSync.isEmpty()) {
            binding.tvSyncBadge.setText("تعذر التحديث");
            binding.tvStatus.setText("تعذر قراءة الدليل — تأكد من الإنترنت وقواعد Firestore");
        } else {
            binding.tvSyncBadge.setText("آخر مزامنة • " + lastSync);
            binding.tvStatus.setText("تعذر التحديث — آخر مزامنة محفوظة: " + lastSync);
        }
        applyLocalFiltersAndRender();
    }

    private ServiceItem parseBusinessDoc(QueryDocumentSnapshot doc, String defaultStatus) {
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

        return new ServiceItem(
                doc.getId(), ownerUid, name.trim(), cat, phone, whatsapp, address,
                description, workingHours, products, delivery, isOpen, verified,
                status, rejectionReason, logoUrl, coverUrl, pos, "firestore", rating, mapsUrl);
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
            addAnimatedServiceCard(item, count * 35L);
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
    }

    private void addAnimatedServiceCard(ServiceItem item, long delayMs) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);
        card.setRadius(dp(18));
        card.setCardElevation(dp(1));
        applyCardTheme(card);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(14), dp(12), dp(14), dp(12));

        // صف العنوان + الشعار + زر المفضلة
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        if (!item.logoUrl.isEmpty() && !isFinishing() && !isDestroyed()) {
            MaterialCardView logoWrap = new MaterialCardView(this);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(42), dp(42));
            logoLp.setMarginEnd(dp(10));
            logoWrap.setLayoutParams(logoLp);
            logoWrap.setRadius(dp(12));
            logoWrap.setCardElevation(0f);

            ImageView ivLogo = new ImageView(this);
            ivLogo.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
            ivLogo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            logoWrap.addView(ivLogo);
            Glide.with(this).load(item.logoUrl).into(ivLogo);
            topRow.addView(logoWrap);
        }

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvName = new TextView(this);
        tvName.setText(item.name);
        tvName.setTextSize(15.5f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(primaryTextColor());
        titleCol.addView(tvName);

        // صف الشارات (موثق / مفتوح / مغلق / توصيل)
        HorizontalScrollView badgesScroll = new HorizontalScrollView(this);
        badgesScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout badgesRow = new LinearLayout(this);
        badgesRow.setOrientation(LinearLayout.HORIZONTAL);
        badgesRow.setPadding(0, dp(4), 0, 0);
        if (item.verified) {
            badgesRow.addView(createBadgeView("موثق ✓", "#DCFCE7", "#166534"));
        }
        if (item.isOpen != null) {
            badgesRow.addView(item.isOpen
                    ? createBadgeView("● مفتوح الآن", "#E1F5EE", "#0F6E56")
                    : createBadgeView("○ مغلق حالياً", "#FEE2E2", "#991B1B"));
        }
        if (item.delivery) {
            badgesRow.addView(createBadgeView("توصيل متاح", "#DBEAFE", "#1E40AF"));
        }
        if (badgesRow.getChildCount() > 0) {
            badgesScroll.addView(badgesRow);
            titleCol.addView(badgesScroll);
        }
        topRow.addView(titleCol);

        boolean isFav = favoriteIds.contains(item.id);
        MaterialButton btnFav = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnFav.setText(isFav ? "★" : "☆");
        btnFav.setTextColor(isFav
                ? (isNightMode() ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706"))
                : secondaryTextColor());
        btnFav.setMinWidth(dp(40));
        btnFav.setMinimumWidth(dp(40));
        btnFav.setPadding(0, 0, 0, 0);
        btnFav.setOnClickListener(v -> toggleFavorite(item));
        topRow.addView(btnFav);

        container.addView(topRow);

        // البيانات الوصفية المختصرة
        StringBuilder meta = new StringBuilder();
        meta.append(getCategoryLabel(item.category));
        if (item.rating > 0) {
            meta.append(" • ★ ").append(String.format(Locale.US, "%.1f", item.rating));
        }
        if (nearestSortEnabled && userLocation != null && item.position != null) {
            float meters = distanceMetersFromUser(item.position);
            if (meters < Float.MAX_VALUE) {
                meta.append(" • ").append(formatDistance(meters));
            }
        }
        if (!item.workingHours.isEmpty()) {
            meta.append("\nالمواعيد: ").append(item.workingHours);
        }
        if (!item.address.trim().isEmpty()) {
            meta.append("\n").append(item.address);
        }

        TextView tvMeta = new TextView(this);
        tvMeta.setPadding(0, dp(6), 0, 0);
        tvMeta.setText(meta.toString());
        tvMeta.setTextSize(12.5f);
        tvMeta.setTextColor(secondaryTextColor());
        container.addView(tvMeta);

        // معاينة أول منتجين/أسعار
        if (!item.products.isEmpty()) {
            StringBuilder pPreview = new StringBuilder("أبرز المنتجات: ");
            int limit = Math.min(2, item.products.size());
            for (int i = 0; i < limit; i++) {
                if (i > 0) pPreview.append(" | ");
                pPreview.append(item.products.get(i).toDisplayLine());
            }
            if (item.products.size() > 2) {
                pPreview.append(" ... (+").append(item.products.size() - 2).append(")");
            }
            TextView tvProducts = new TextView(this);
            tvProducts.setPadding(0, dp(4), 0, 0);
            tvProducts.setText(pPreview.toString());
            tvProducts.setTextSize(12f);
            tvProducts.setTextColor(accentGreenTextColor());
            tvProducts.setMaxLines(2);
            tvProducts.setEllipsize(TextUtils.TruncateAt.END);
            container.addView(tvProducts);
        }

        // صف الأزرار القابل للتمرير أفقياً لمنع القص على الشاشات الصغيرة
        HorizontalScrollView actionsScroll = new HorizontalScrollView(this);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setPadding(0, dp(8), 0, 0);

        if (!item.phone.trim().isEmpty()) {
            MaterialButton btnCall = createActionButton("اتصال", "#E1F5EE", "#0F6E56");
            btnCall.setOnClickListener(v -> dialNumber(item.phone));
            actionsRow.addView(btnCall);
        }

        String waNumber = !item.whatsapp.trim().isEmpty() ? item.whatsapp : item.phone;
        if (!waNumber.trim().isEmpty()) {
            MaterialButton btnWa = createActionButton("واتساب", "#DCFCE7", "#166534");
            btnWa.setOnClickListener(v -> openWhatsApp(waNumber, item.name));
            actionsRow.addView(btnWa);
        }

        if (item.position != null || !item.mapsUrl.isEmpty()) {
            MaterialButton btnDir = createActionButton("الاتجاهات", "#0F6E56", "#FFFFFF");
            btnDir.setOnClickListener(v -> openDirections(item));
            actionsRow.addView(btnDir);
        }

        MaterialButton btnDetails = createActionButton("البروفايل", "#D3E3FD", "#041E49");
        btnDetails.setOnClickListener(v -> showBusinessProfileDialog(item));
        actionsRow.addView(btnDetails);

        actionsScroll.addView(actionsRow);
        container.addView(actionsScroll);

        card.addView(container);
        card.setOnClickListener(v -> showBusinessProfileDialog(item));

        card.setAlpha(0f);
        card.setTranslationY(dp(16));
        binding.llServicesContainer.addView(card);
        card.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(Math.min(delayMs, 300L))
                .setDuration(260)
                .setInterpolator(new OvershootInterpolator(0.7f))
                .start();
    }

    private MaterialButton createActionButton(String text, String bgHex, String textHex) {
        MaterialButton btn = new MaterialButton(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
        lp.setMarginEnd(dp(8));
        btn.setLayoutParams(lp);
        btn.setText(text);
        btn.setTextSize(12f);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(bgHex)));
        btn.setCornerRadius(dp(12));
        btn.setElevation(0f);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setPadding(dp(12), 0, dp(12), 0);
        return btn;
    }

    private TextView createBadgeView(String text, String bgHex, String textHex) {
        TextView badge = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(6));
        badge.setLayoutParams(lp);
        badge.setText(text);
        badge.setTextSize(11f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(Color.parseColor(textHex));
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        badge.setBackground(createPillBackground(bgHex));
        return badge;
    }

    private GradientDrawable createPillBackground(String colorHex) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(colorHex));
        gd.setCornerRadius(dp(12));
        return gd;
    }

    // ==================== نافذة بروفايل النشاط التجاري المتكامل (BottomSheet بدون تعديل Manifest) ====================

    private void showBusinessProfileDialog(ServiceItem item) {
        if (isFinishing() || isDestroyed()) return;

        BottomSheetDialog sheetDialog = new BottomSheetDialog(this);
        BottomSheetBusinessProfileBinding sb = BottomSheetBusinessProfileBinding.inflate(getLayoutInflater());
        sheetDialog.setContentView(sb.getRoot());

        int sheetBgFallback = isNightMode() ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF");
        int sheetBg = resolveThemeColor(com.google.android.material.R.attr.colorSurfaceContainerLow, sheetBgFallback);
        GradientDrawable topRounded = new GradientDrawable();
        topRounded.setColor(sheetBg);
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        sb.bsRoot.setBackground(topRounded);

        int handleColor = isNightMode() ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1");
        sb.bsHandle.setBackground(createPillBackground(String.format(Locale.US, "#%06X", 0xFFFFFF & handleColor)));

        ViewCompat.setOnApplyWindowInsetsListener(sb.bsRoot, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            sb.bsScrollContent.setPadding(dp(18), dp(4), dp(18), sysBars.bottom + dp(20));
            return insets;
        });

        sheetDialog.setOnShowListener(d -> {
            View bottomSheet = sheetDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        // صورة الغلاف
        if (!item.coverUrl.isEmpty()) {
            sb.cardProfileCover.setVisibility(View.VISIBLE);
            Glide.with(this).load(item.coverUrl).centerCrop().into(sb.ivProfileCover);
        }

        // الشعار أو الحرف الافتراضي
        if (!item.logoUrl.isEmpty()) {
            sb.tvProfileLogoFallback.setVisibility(View.GONE);
            sb.ivProfileLogo.setVisibility(View.VISIBLE);
            Glide.with(this).load(item.logoUrl).centerCrop().into(sb.ivProfileLogo);
        } else {
            String initial = item.name.isEmpty() ? "ش" : item.name.substring(0, 1);
            sb.tvProfileLogoFallback.setText(initial);
            sb.tvProfileLogoFallback.setVisibility(View.VISIBLE);
            sb.ivProfileLogo.setVisibility(View.GONE);
        }

        // العنوان والقسم والتقييم
        sb.tvProfileName.setText(item.name);
        sb.tvProfileName.setTextColor(primaryTextColor());
        sb.tvProfileCategory.setText(getCategoryLabel(item.category));
        sb.tvProfileCategory.setTextColor(accentGreenTextColor());
        if (item.rating > 0) {
            sb.tvProfileRating.setText("★ " + String.format(Locale.US, "%.1f", item.rating));
            sb.tvProfileRating.setTextColor(isNightMode() ? Color.parseColor("#FBBF24") : Color.parseColor("#B45309"));
            sb.tvProfileRating.setVisibility(View.VISIBLE);
        }

        // زر المفضلة داخل البروفايل
        updateProfileFavButton(sb.btnProfileFav, favoriteIds.contains(item.id));
        sb.btnProfileFav.setOnClickListener(v -> {
            toggleFavorite(item);
            updateProfileFavButton(sb.btnProfileFav, favoriteIds.contains(item.id));
        });

        // الشارات
        if (item.verified) sb.llProfileBadges.addView(createBadgeView("موثق ✓", "#DCFCE7", "#166534"));
        if ("pending".equals(item.status)) sb.llProfileBadges.addView(createBadgeView("قيد المراجعة", "#FEF3C7", "#92400E"));
        if ("rejected".equals(item.status)) sb.llProfileBadges.addView(createBadgeView("مرفوض", "#FEE2E2", "#991B1B"));
        if ("suspended".equals(item.status)) sb.llProfileBadges.addView(createBadgeView("موقوف مؤقتاً", "#FEE2E2", "#991B1B"));
        if (item.isOpen != null) {
            sb.llProfileBadges.addView(item.isOpen
                    ? createBadgeView("● مفتوح الآن", "#E1F5EE", "#0F6E56")
                    : createBadgeView("○ مغلق حالياً", "#FEE2E2", "#991B1B"));
        }
        if (item.delivery) sb.llProfileBadges.addView(createBadgeView("توصيل متاح", "#DBEAFE", "#1E40AF"));
        sb.scrollProfileBadges.setVisibility(sb.llProfileBadges.getChildCount() > 0 ? View.VISIBLE : View.GONE);

        // أزرار الإجراءات السريعة
        if (!item.phone.trim().isEmpty()) {
            sb.btnProfileCall.setVisibility(View.VISIBLE);
            sb.btnProfileCall.setOnClickListener(v -> dialNumber(item.phone));
        } else {
            sb.btnProfileCall.setVisibility(View.GONE);
        }

        String waNum = !item.whatsapp.trim().isEmpty() ? item.whatsapp : item.phone;
        if (!waNum.trim().isEmpty()) {
            sb.btnProfileWhatsapp.setVisibility(View.VISIBLE);
            sb.btnProfileWhatsapp.setOnClickListener(v -> openWhatsApp(waNum, item.name));
        } else {
            sb.btnProfileWhatsapp.setVisibility(View.GONE);
        }

        if (item.position != null || !item.mapsUrl.isEmpty()) {
            sb.btnProfileDirections.setVisibility(View.VISIBLE);
            sb.btnProfileDirections.setOnClickListener(v -> openDirections(item));
        } else {
            sb.btnProfileDirections.setVisibility(View.GONE);
        }
        sb.btnProfileShare.setOnClickListener(v -> shareBusiness(item));

        // سبب الرفض أو الإيقاف
        if (!item.rejectionReason.isEmpty() && ("rejected".equals(item.status) || "suspended".equals(item.status))) {
            sb.cardProfileStatusNote.setVisibility(View.VISIBLE);
            sb.cardProfileStatusNote.setCardBackgroundColor(
                    Color.parseColor(isNightMode() ? "#3A1B1D" : "#FEE2E2"));
            sb.tvProfileStatusNoteTitle.setTextColor(dangerTextColor());
            sb.tvProfileStatusNote.setText(item.rejectionReason);
            sb.tvProfileStatusNote.setTextColor(primaryTextColor());
        }

        // بطاقة المعلومات والتواصل
        applyCardTheme(sb.cardProfileInfo);
        sb.tvProfileInfoTitle.setTextColor(primaryTextColor());
        int dividerColor = isNightMode() ? Color.parseColor("#2B3440") : Color.parseColor("#EEF2F6");

        if (!item.description.isEmpty()) {
            addProfileInfoRow(sb.llProfileInfoRows, "عن النشاط", item.description, dividerColor, null);
        }
        if (!item.workingHours.isEmpty()) {
            addProfileInfoRow(sb.llProfileInfoRows, "مواعيد العمل", item.workingHours, dividerColor, null);
        }
        if (!item.address.isEmpty()) {
            String addrText = item.address;
            Location refLoc = userLocation != null ? userLocation : getLastKnownUserLocation();
            if (refLoc != null && item.position != null) {
                float[] res = new float[1];
                Location.distanceBetween(
                        refLoc.getLatitude(), refLoc.getLongitude(),
                        item.position.latitude, item.position.longitude, res);
                addrText += " (" + formatDistance(res[0]) + ")";
            }
            addProfileInfoRow(sb.llProfileInfoRows, "العنوان (اضغط للنسخ)", addrText, dividerColor,
                    () -> copyToClipboard("العنوان", item.address));
        }
        if (!item.phone.isEmpty()) {
            addProfileInfoRow(sb.llProfileInfoRows, "رقم الهاتف (اضغط للنسخ)", item.phone, dividerColor,
                    () -> copyToClipboard("رقم الهاتف", item.phone));
        }
        if (!item.whatsapp.isEmpty() && !item.whatsapp.equals(item.phone)) {
            addProfileInfoRow(sb.llProfileInfoRows, "واتساب (اضغط للنسخ)", item.whatsapp, dividerColor,
                    () -> copyToClipboard("رقم الواتساب", item.whatsapp));
        }
        sb.cardProfileInfo.setVisibility(sb.llProfileInfoRows.getChildCount() > 0 ? View.VISIBLE : View.GONE);

        // بطاقة المنتجات والأسعار
        if (!item.products.isEmpty()) {
            applyCardTheme(sb.cardProfileProducts);
            sb.tvProfileProductsTitle.setTextColor(primaryTextColor());
            for (int i = 0; i < item.products.size(); i++) {
                ProductEntry p = item.products.get(i);
                if (i > 0) {
                    View div = new View(this);
                    LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
                    dLp.setMargins(0, dp(6), 0, dp(6));
                    div.setLayoutParams(dLp);
                    div.setBackgroundColor(dividerColor);
                    sb.llProfileProductsList.addView(div);
                }
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(2), 0, dp(2));

                TextView tvPName = new TextView(this);
                tvPName.setLayoutParams(new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                tvPName.setText(p.name);
                tvPName.setTextSize(14f);
                tvPName.setTextColor(primaryTextColor());
                row.addView(tvPName);

                String priceTag = p.formattedPriceTag();
                if (!priceTag.isEmpty()) {
                    TextView tvPPrice = new TextView(this);
                    tvPPrice.setText(priceTag);
                    tvPPrice.setTextSize(12.5f);
                    tvPPrice.setTypeface(null, Typeface.BOLD);
                    tvPPrice.setTextColor(Color.parseColor("#0F6E56"));
                    tvPPrice.setPadding(dp(10), dp(3), dp(10), dp(3));
                    tvPPrice.setBackground(createPillBackground("#E1F5EE"));
                    LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    pLp.setMarginStart(dp(8));
                    tvPPrice.setLayoutParams(pLp);
                    row.addView(tvPPrice);
                }
                sb.llProfileProductsList.addView(row);
            }
            sb.cardProfileProducts.setVisibility(View.VISIBLE);
        }

        // أزرار أسفل البروفايل
        if (item.position != null) {
            sb.btnProfileMap.setVisibility(View.VISIBLE);
            sb.btnProfileMap.setOnClickListener(v -> {
                sheetDialog.dismiss();
                binding.motionRoot.transitionToStart();
                flyCameraTo(item.position, 17f, 52f, 25f);
            });
        } else {
            sb.btnProfileMap.setVisibility(View.GONE);
        }

        FirebaseUser curUser = auth.getCurrentUser();
        boolean isOwner = curUser != null && !curUser.isAnonymous()
                && !item.ownerUid.isEmpty() && curUser.getUid().equals(item.ownerUid);
        boolean canEdit = isAdminUser(curUser)
                || (isOwner && (("approved".equals(item.status) && item.verified)
                || "rejected".equals(item.status)));
        if (canEdit) {
            sb.btnProfileEdit.setVisibility(View.VISIBLE);
            sb.btnProfileEdit.setOnClickListener(v -> {
                sheetDialog.dismiss();
                showBusinessFormDialog(item);
            });
        } else {
            sb.btnProfileEdit.setVisibility(View.GONE);
        }

        sb.btnProfileClose.setTextColor(primaryTextColor());
        sb.btnProfileClose.setStrokeColor(ColorStateList.valueOf(
                isNightMode() ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1")));
        sb.btnProfileClose.setOnClickListener(v -> sheetDialog.dismiss());

        sheetDialog.show();
    }

    private void updateProfileFavButton(MaterialButton btn, boolean isFav) {
        btn.setText(isFav ? "★" : "☆");
        btn.setTextColor(isFav
                ? (isNightMode() ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706"))
                : secondaryTextColor());
        btn.setStrokeColor(ColorStateList.valueOf(
                isNightMode() ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1")));
    }

    private void addProfileInfoRow(LinearLayout parent, String label, String value,
                                   int dividerColor, Runnable onTap) {
        if (parent.getChildCount() > 0) {
            View div = new View(this);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
            dLp.setMargins(0, dp(8), 0, dp(8));
            div.setLayoutParams(dLp);
            div.setBackgroundColor(dividerColor);
            parent.addView(div);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextSize(11.5f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(accentGreenTextColor());
        row.addView(tvLabel);

        TextView tvVal = new TextView(this);
        tvVal.setPadding(0, dp(2), 0, 0);
        tvVal.setText(value);
        tvVal.setTextSize(14f);
        tvVal.setTextColor(primaryTextColor());
        tvVal.setTextIsSelectable(onTap == null);
        row.addView(tvVal);

        if (onTap != null) {
            row.setClickable(true);
            row.setFocusable(true);
            TypedValue outVal = new TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outVal, true)) {
                row.setBackgroundResource(outVal.resourceId);
            }
            row.setOnClickListener(v -> onTap.run());
        }
        parent.addView(row);
    }

    // ==================== بطاقة البلاغات المعتمدة ونافذة تفاصيل البلاغ ====================

    private void initReportCardControls() {
        binding.cardCityReports.setOnClickListener(v -> {
            if (!approvedReports.isEmpty()) {
                showReportDetailBottomSheet(approvedReports.get(currentReportCardIndex));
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
        applyCardTheme(binding.cardCityReports);

        String st = report.status.toLowerCase(Locale.ROOT);
        boolean night = isNightMode();
        String accentHex = "in_progress".equals(st) ? (night ? "#8AB4F8" : "#1A73E8")
                : ("resolved".equals(st) ? (night ? "#6EE7B7" : "#0F6E56")
                : (night ? "#FBBF24" : "#D97706"));
        String pillBgHex = "in_progress".equals(st) ? (night ? "#1E3A5F" : "#DBEAFE")
                : ("resolved".equals(st) ? (night ? "#0F4C3C" : "#DCFCE7")
                : (night ? "#3B2A10" : "#FEF3C7"));
        String pillTextHex = "in_progress".equals(st) ? (night ? "#93C5FD" : "#1E40AF")
                : ("resolved".equals(st) ? (night ? "#6EE7B7" : "#166534")
                : (night ? "#FCD34D" : "#92400E"));
        int iconRes = "resolved".equals(st) ? android.R.drawable.checkbox_on_background
                : ("in_progress".equals(st) ? android.R.drawable.ic_menu_recent_history
                : android.R.drawable.ic_dialog_alert);

        binding.vReportAccentBar.setBackgroundColor(Color.parseColor(accentHex));
        binding.cardReportIconBg.setCardBackgroundColor(Color.parseColor(pillBgHex));
        binding.ivReportIcon.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(binding.ivReportIcon, ColorStateList.valueOf(Color.parseColor(pillTextHex)));

        binding.tvReportStatusPill.setText(ShabramantDynamicHelper.reportStatusLabelAr(report.status));
        binding.tvReportStatusPill.setTextColor(Color.parseColor(pillTextHex));
        binding.tvReportStatusPill.setBackground(createPillBackground(pillBgHex));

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
            binding.tvReportCounter.setTextColor(primaryTextColor());
            binding.tvReportCounter.setBackground(createPillBackground(night ? "#242B35" : "#E5E7EB"));
        } else {
            binding.tvReportCounter.setVisibility(View.GONE);
        }

        binding.cardCityReports.setVisibility(View.VISIBLE);
    }

    private void showReportDetailBottomSheet(@NonNull ShabramantDynamicHelper.SectionItem report) {
        if (isFinishing() || isDestroyed()) return;

        BottomSheetDialog sheetDialog = new BottomSheetDialog(this);
        BottomSheetReportDetailsBinding rb = BottomSheetReportDetailsBinding.inflate(getLayoutInflater());
        sheetDialog.setContentView(rb.getRoot());

        boolean night = isNightMode();
        int sheetBgFallback = night ? Color.parseColor("#151A22") : Color.parseColor("#FFFFFF");
        int sheetBg = resolveThemeColor(com.google.android.material.R.attr.colorSurfaceContainerLow, sheetBgFallback);
        GradientDrawable topRounded = new GradientDrawable();
        topRounded.setColor(sheetBg);
        float topR = dp(24);
        topRounded.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        rb.bsReportRoot.setBackground(topRounded);

        int handleColor = night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1");
        rb.bsReportHandle.setBackground(createPillBackground(String.format(Locale.US, "#%06X", 0xFFFFFF & handleColor)));

        ViewCompat.setOnApplyWindowInsetsListener(rb.bsReportRoot, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            rb.bsReportScrollContent.setPadding(dp(18), dp(4), dp(18), sysBars.bottom + dp(20));
            return insets;
        });

        sheetDialog.setOnShowListener(d -> {
            View bottomSheet = sheetDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        if (!report.imageUrl.isEmpty()) {
            rb.cardReportCover.setVisibility(View.VISIBLE);
            Glide.with(this).load(report.imageUrl).centerCrop().into(rb.ivReportCover);
        }

        String st = report.status.toLowerCase(Locale.ROOT);
        String pillBgHex = "in_progress".equals(st) ? (night ? "#1E3A5F" : "#DBEAFE")
                : ("resolved".equals(st) ? (night ? "#0F4C3C" : "#DCFCE7")
                : (night ? "#3B2A10" : "#FEF3C7"));
        String pillTextHex = "in_progress".equals(st) ? (night ? "#93C5FD" : "#1E40AF")
                : ("resolved".equals(st) ? (night ? "#6EE7B7" : "#166534")
                : (night ? "#FCD34D" : "#92400E"));
        int iconRes = "resolved".equals(st) ? android.R.drawable.checkbox_on_background
                : ("in_progress".equals(st) ? android.R.drawable.ic_menu_recent_history
                : android.R.drawable.ic_dialog_alert);

        rb.cardReportDetailIconBg.setCardBackgroundColor(Color.parseColor(pillBgHex));
        rb.ivReportDetailIcon.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(rb.ivReportDetailIcon, ColorStateList.valueOf(Color.parseColor(pillTextHex)));

        rb.tvReportDetailTitle.setText(report.bestHeading());
        rb.tvReportDetailTitle.setTextColor(primaryTextColor());

        String dateStr = ShabramantDynamicHelper.formatReportFriendlyDate(
                !report.updatedAt.isEmpty() ? report.updatedAt : report.createdAt);
        StringBuilder meta = new StringBuilder();
        if (!report.type.isEmpty()) meta.append(report.type);
        if (!report.bestLocation().isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(report.bestLocation());
        }
        if (!dateStr.isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(dateStr);
        }
        rb.tvReportDetailMeta.setText(meta.length() > 0 ? meta.toString() : "شبرامنت");
        rb.tvReportDetailMeta.setTextColor(secondaryTextColor());

        rb.llReportDetailBadges.addView(createBadgeView(
                ShabramantDynamicHelper.reportStatusLabelAr(report.status), pillBgHex, pillTextHex));
        if (report.pinned) {
            rb.llReportDetailBadges.addView(createBadgeView(
                    "عاجل ومثبّت", night ? "#3B1D1E" : "#FEE2E2", night ? "#FCA5A5" : "#991B1B"));
        }
        if (!report.type.isEmpty()) {
            rb.llReportDetailBadges.addView(createBadgeView(
                    report.type, night ? "#242B35" : "#F1F5F9", night ? "#E6EAF0" : "#334155"));
        }
        if (report.hasLocation()) {
            rb.llReportDetailBadges.addView(createBadgeView(
                    "على الخريطة", night ? "#1E3A5F" : "#DBEAFE", night ? "#93C5FD" : "#1E40AF"));
        }

        if (report.hasLocation()) {
            rb.btnReportDirections.setVisibility(View.VISIBLE);
            rb.btnReportDirections.setOnClickListener(v -> openReportDirections(report));
        }
        if (!report.phone.isEmpty()) {
            rb.btnReportCall.setVisibility(View.VISIBLE);
            rb.btnReportCall.setOnClickListener(v -> dialNumber(report.phone));
        }
        String wa = !report.whatsapp.isEmpty() ? report.whatsapp : report.phone;
        if (!wa.isEmpty()) {
            rb.btnReportWhatsapp.setVisibility(View.VISIBLE);
            rb.btnReportWhatsapp.setOnClickListener(v -> openWhatsApp(wa, "بلاغ: " + report.bestHeading()));
        }
        rb.btnReportShare.setOnClickListener(v -> shareReport(report));

        if (!report.adminNote.isEmpty()) {
            rb.cardReportAdminNote.setVisibility(View.VISIBLE);
            rb.cardReportAdminNote.setCardBackgroundColor(
                    Color.parseColor(night ? "#0F4C3C" : "#E1F5EE"));
            rb.tvReportAdminNoteTitle.setTextColor(accentGreenTextColor());
            rb.tvReportAdminNote.setText(report.adminNote);
            rb.tvReportAdminNote.setTextColor(primaryTextColor());
        }

        applyCardTheme(rb.cardReportInfo);
        rb.tvReportInfoTitle.setTextColor(primaryTextColor());
        int dividerColor = night ? Color.parseColor("#2B3440") : Color.parseColor("#EEF2F6");

        String content = report.bestContent();
        if (!content.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "تفاصيل البلاغ", content, dividerColor, null);
        }
        if (!report.type.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "تصنيف البلاغ", report.type, dividerColor, null);
        }
        String loc = report.bestLocation();
        if (!loc.isEmpty()) {
            String locText = loc;
            Location refLoc = userLocation != null ? userLocation : getLastKnownUserLocation();
            if (refLoc != null && report.hasLocation()) {
                float[] res = new float[1];
                Location.distanceBetween(refLoc.getLatitude(), refLoc.getLongitude(),
                        report.lat, report.lng, res);
                locText += " (" + formatDistance(res[0]) + ")";
            }
            addProfileInfoRow(rb.llReportInfoRows, "الموقع (اضغط للنسخ)", locText, dividerColor,
                    () -> copyToClipboard("موقع البلاغ", loc));
        }
        if (!report.phone.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "هاتف المتابعة (اضغط للنسخ)", report.phone, dividerColor,
                    () -> copyToClipboard("رقم الهاتف", report.phone));
        }
        if (!dateStr.isEmpty()) {
            addProfileInfoRow(rb.llReportInfoRows, "آخر تحديث", dateStr, dividerColor, null);
        }
        rb.cardReportInfo.setVisibility(rb.llReportInfoRows.getChildCount() > 0 ? View.VISIBLE : View.GONE);

        if (report.hasLocation()) {
            rb.btnReportShowMap.setVisibility(View.VISIBLE);
            rb.btnReportShowMap.setOnClickListener(v -> {
                sheetDialog.dismiss();
                binding.motionRoot.transitionToStart();
                flyCameraTo(new LatLng(report.lat, report.lng), 17f, 52f, 20f);
            });
        }
        if (isAdminUser(auth.getCurrentUser())) {
            rb.btnReportAdminEdit.setVisibility(View.VISIBLE);
            rb.btnReportAdminEdit.setOnClickListener(v -> {
                sheetDialog.dismiss();
                dynamicHelper.openAdminEditReport(report);
            });
        }

        rb.btnReportClose.setTextColor(primaryTextColor());
        rb.btnReportClose.setStrokeColor(ColorStateList.valueOf(
                night ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1")));
        rb.btnReportClose.setOnClickListener(v -> sheetDialog.dismiss());

        sheetDialog.show();
    }

    private void openReportDirections(@NonNull ShabramantDynamicHelper.SectionItem report) {
        if (!report.hasLocation()) return;
        try {
            Uri navUri = Uri.parse("google.navigation:q=" + report.lat + "," + report.lng);
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, navUri);
            mapIntent.setPackage("com.google.android.apps.maps");
            if (mapIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(mapIntent);
            } else {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/dir/?api=1&destination="
                                + report.lat + "," + report.lng)));
            }
        } catch (ActivityNotFoundException e) {
            toast("لا يوجد تطبيق خرائط أو متصفح لفتح الاتجاهات");
        }
    }

    private void shareReport(@NonNull ShabramantDynamicHelper.SectionItem report) {
        String appName = (dynamicHelper != null && !dynamicHelper.getConfig().appName.isEmpty())
                ? dynamicHelper.getConfig().appName : "شبرامنت لايف";
        StringBuilder sb = new StringBuilder();
        sb.append(report.bestHeading())
                .append(" (").append(ShabramantDynamicHelper.reportStatusLabelAr(report.status)).append(")\n");
        if (!report.type.isEmpty()) sb.append("النوع: ").append(report.type).append("\n");
        if (!report.bestContent().isEmpty()) sb.append(report.bestContent()).append("\n");
        if (!report.bestLocation().isEmpty()) sb.append("الموقع: ").append(report.bestLocation()).append("\n");
        if (report.hasLocation()) {
            sb.append("الخريطة: https://maps.google.com/?q=").append(report.lat).append(",").append(report.lng).append("\n");
        }
        sb.append("\nعبر تطبيق ").append(appName);

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, sb.toString().trim());
        try {
            startActivity(Intent.createChooser(sendIntent, "مشاركة البلاغ"));
        } catch (ActivityNotFoundException e) {
            toast("تعذر فتح قائمة المشاركة");
        }
    }

    // ==================== نشاطي التجاري وبروفايلي (عبر السيرفر get_my_businesses) ====================

    private void loadMyBusinesses(boolean openDialogAfter) {
        if (!isSignedInWithGoogle()) return;
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "get_my_businesses");
        } catch (JSONException e) {
            return;
        }
        sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                captureAdminFlag(json);
                myBusinesses.clear();
                myBusinesses.addAll(parsePlacesArray(json.optJSONArray("businesses")));
                updateAccountUi();
                if (openDialogAfter) {
                    renderMyBusinessDialog();
                }
            }

            @Override
            public void onError(String message) {
                if (openDialogAfter) {
                    toast(message.isEmpty() ? "تعذر جلب بيانات نشاطك حالياً" : message);
                }
            }
        });
    }

    private void showMyBusinessDialog() {
        toast("جاري تحميل بيانات نشاطك...");
        loadMyBusinesses(true);
    }

    private String getOwnerEditLockMessage(ServiceItem biz) {
        if ("pending".equals(biz.status)) {
            return "نشاطك قيد المراجعة حالياً من الإدارة. بعد التوثيق هيتفتحلك التحكم الكامل في المنتجات والأسعار وحالة الفتح.";
        }
        if ("rejected".equals(biz.status)) {
            String why = biz.rejectionReason.isEmpty() ? "" : " السبب: " + biz.rejectionReason;
            return "تم رفض طلب النشاط." + why + " عدّل البيانات وأعد الإرسال للمراجعة.";
        }
        if ("suspended".equals(biz.status)) {
            return "تم إيقاف هذا النشاط مؤقتاً من الإدارة.";
        }
        if ("approved".equals(biz.status) && !biz.verified) {
            return "النشاط ظاهر في الدليل لكنه غير موثّق حالياً، ولا يمكن تعديله إلا بعد حصوله على التوثيق من الإدارة.";
        }
        return "";
    }

    private void renderMyBusinessDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(8));
        scroll.addView(box);

        AlertDialog[] holder = new AlertDialog[1];
        final boolean isAdmin = isAdminUser(auth.getCurrentUser());

        if (myBusinesses.isEmpty()) {
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText("لم تقم بتسجيل أي نشاط تجاري بعد بحسابك.\nسجّل محلك أو عيادتك الآن مع المنتجات والأسعار والمواعيد وموقعك.");
            tvEmpty.setTextSize(14f);
            tvEmpty.setTextColor(secondaryTextColor());
            tvEmpty.setPadding(0, dp(6), 0, dp(14));
            box.addView(tvEmpty);
        } else {
            for (ServiceItem biz : myBusinesses) {
                MaterialCardView card = new MaterialCardView(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, dp(12));
                card.setLayoutParams(lp);
                card.setRadius(dp(14));
                card.setCardElevation(dp(1));
                applyCardTheme(card);

                LinearLayout inner = new LinearLayout(this);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(12), dp(12), dp(12), dp(12));

                TextView tvName = new TextView(this);
                tvName.setText(biz.name + " • " + getCategoryLabel(biz.category));
                tvName.setTextSize(15f);
                tvName.setTypeface(null, Typeface.BOLD);
                tvName.setTextColor(primaryTextColor());
                inner.addView(tvName);

                LinearLayout badges = new LinearLayout(this);
                badges.setOrientation(LinearLayout.HORIZONTAL);
                badges.setPadding(0, dp(6), 0, dp(4));
                if (biz.verified) {
                    badges.addView(createBadgeView("موثق ✓", "#DCFCE7", "#166534"));
                }
                if ("approved".equals(biz.status)) {
                    badges.addView(createBadgeView("معتمد ومنشور", "#E1F5EE", "#0F6E56"));
                } else if ("pending".equals(biz.status)) {
                    badges.addView(createBadgeView("قيد المراجعة", "#FEF3C7", "#92400E"));
                } else if ("rejected".equals(biz.status)) {
                    badges.addView(createBadgeView("مرفوض", "#FEE2E2", "#991B1B"));
                } else {
                    badges.addView(createBadgeView("موقوف مؤقتاً", "#FEE2E2", "#991B1B"));
                }
                if (biz.isOpen != null) {
                    badges.addView(biz.isOpen
                            ? createBadgeView("مفتوح", "#E1F5EE", "#0F6E56")
                            : createBadgeView("مغلق", "#FEE2E2", "#991B1B"));
                }
                inner.addView(badges);

                boolean canToggle = isAdmin || ("approved".equals(biz.status) && biz.verified);
                boolean canEdit = isAdmin
                        || ("approved".equals(biz.status) && biz.verified)
                        || "rejected".equals(biz.status);
                String lockMsg = isAdmin ? "" : getOwnerEditLockMessage(biz);

                if (!biz.rejectionReason.isEmpty()
                        && !"approved".equals(biz.status)
                        && !"rejected".equals(biz.status)) {
                    TextView tvReason = new TextView(this);
                    tvReason.setText("ملاحظة الإدارة: " + biz.rejectionReason);
                    tvReason.setTextColor(dangerTextColor());
                    tvReason.setTextSize(12.5f);
                    inner.addView(tvReason);
                }

                if (!lockMsg.isEmpty()) {
                    TextView tvLock = new TextView(this);
                    tvLock.setText(lockMsg);
                    tvLock.setTextColor("rejected".equals(biz.status) || "suspended".equals(biz.status)
                            ? dangerTextColor() : warningTextColor());
                    tvLock.setTextSize(12f);
                    tvLock.setPadding(0, dp(2), 0, dp(2));
                    inner.addView(tvLock);
                }

                HorizontalScrollView hs = new HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout actions = new LinearLayout(this);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                actions.setPadding(0, dp(8), 0, 0);

                boolean nextOpen = !Boolean.TRUE.equals(biz.isOpen);
                MaterialButton btnToggle;
                if (canToggle) {
                    btnToggle = createActionButton(
                            nextOpen ? "جعله مفتوح الآن" : "جعله مغلق مؤقتاً",
                            nextOpen ? "#DCFCE7" : "#FEE2E2",
                            nextOpen ? "#166534" : "#991B1B");
                    btnToggle.setOnClickListener(v -> toggleBusinessOpen(biz, nextOpen, holder[0]));
                } else {
                    btnToggle = createActionButton("مفتوح/مغلق (مقفول)", "#E5E7EB", "#6B7280");
                    btnToggle.setEnabled(false);
                    btnToggle.setAlpha(0.8f);
                }
                actions.addView(btnToggle);

                MaterialButton btnEdit;
                if (canEdit) {
                    String editLabel = "rejected".equals(biz.status) ? "تعديل وإعادة إرسال" : "تعديل البيانات";
                    btnEdit = createActionButton(editLabel, "#D3E3FD", "#041E49");
                    btnEdit.setOnClickListener(v -> {
                        if (holder[0] != null) holder[0].dismiss();
                        showBusinessFormDialog(biz);
                    });
                } else {
                    btnEdit = createActionButton("تعديل (مقفول)", "#E5E7EB", "#6B7280");
                    btnEdit.setEnabled(false);
                    btnEdit.setAlpha(0.8f);
                }
                actions.addView(btnEdit);

                MaterialButton btnPreview = createActionButton("معاينة", "#E1F5EE", "#0F6E56");
                btnPreview.setOnClickListener(v -> showBusinessProfileDialog(biz));
                actions.addView(btnPreview);

                hs.addView(actions);
                inner.addView(hs);
                card.addView(inner);
                box.addView(card);
            }
        }

        holder[0] = new AlertDialog.Builder(this)
                .setTitle("نشاطي التجاري وبروفايلي")
                .setView(scroll)
                .setNegativeButton("إغلاق", null)
                .setPositiveButton("تسجيل نشاط جديد", (d, w) -> showBusinessFormDialog(null))
                .create();
        holder[0].show();
    }

    private void toggleBusinessOpen(ServiceItem biz, boolean newOpenState, AlertDialog parentDialog) {
        if (!isAdminUser(auth.getCurrentUser())
                && !("approved".equals(biz.status) && biz.verified)) {
            toast(getOwnerEditLockMessage(biz));
            return;
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "toggle_open");
            payload.put("service_id", biz.id);
            payload.put("isOpen", newOpenState);
        } catch (JSONException e) {
            return;
        }
        sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                captureAdminFlag(json);
                toast(newOpenState ? "تم تحديث الحالة إلى: مفتوح الآن" : "تم تحديث الحالة إلى: مغلق");
                if (parentDialog != null) parentDialog.dismiss();
                loadMyBusinesses(true);
                loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    // ==================== نموذج إضافة / تعديل نشاط تجاري ====================

    private void showBusinessFormDialog(ServiceItem existing) {
        if (!isSignedInWithGoogle()) {
            requireGoogleSignIn(() -> showBusinessFormDialog(existing));
            return;
        }

        if (existing != null && !isAdminUser(auth.getCurrentUser())) {
            boolean isRejected = "rejected".equals(existing.status);
            boolean isApprovedVerified = "approved".equals(existing.status) && existing.verified;
            if (!isRejected && !isApprovedVerified) {
                toast(getOwnerEditLockMessage(existing));
                return;
            }
        }

        final boolean isResubmit = existing != null
                && "rejected".equals(existing.status)
                && !isAdminUser(auth.getCurrentUser());

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(form);

        EditText etName = createInput("اسم المحل / العيادة / الحرفة *");
        EditText etPhone = createInput("رقم الهاتف للتواصل *");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etWhatsapp = createInput("رقم واتساب (اختياري — يُستخدم الهاتف لو فارغ)");
        etWhatsapp.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etAddress = createInput("العنوان بالتفصيل في شبرامنت *");
        EditText etDescription = createInput("وصف النشاط والخدمات المميزة");
        etDescription.setMinLines(2);
        EditText etHours = createInput("مواعيد العمل (مثال: يومياً 9 ص – 11 م أو 24 ساعة)");
        EditText etProducts = createInput("المنتجات والأسعار (مثال بكل سطر: علف تسمين - 1500 جنيه)");
        etProducts.setMinLines(3);
        etProducts.setGravity(Gravity.TOP | Gravity.START);
        etProducts.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText etLogoUrl = createInput("رابط صورة الشعار (اختياري https://...)");
        EditText etCoverUrl = createInput("رابط صورة الغلاف (اختياري https://...)");

        CheckBox cbDelivery = new CheckBox(this);
        cbDelivery.setText("يوجد خدمة توصيل (دليفري)");
        CheckBox cbOpen = new CheckBox(this);
        cbOpen.setText("مفتوح الآن");
        cbOpen.setChecked(existing == null || !Boolean.FALSE.equals(existing.isOpen));

        String preserveCategory = existing != null ? existing.category : null;
        String[] bizKeys = dynamicHelper.getBusinessCategoryKeys(preserveCategory);
        String[] bizLabels = dynamicHelper.getBusinessCategoryLabels(preserveCategory);

        Spinner spCategory = new Spinner(this);
        spCategory.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, bizLabels));

        final boolean[] hasCoords = {false};
        final double[] chosenLat = {SHABRAMANT_CENTER.latitude};
        final double[] chosenLng = {SHABRAMANT_CENTER.longitude};

        Location lastLoc = getLastKnownUserLocation();
        if (existing != null && existing.position != null) {
            hasCoords[0] = true;
            chosenLat[0] = existing.position.latitude;
            chosenLng[0] = existing.position.longitude;
        } else if (existing == null && lastLoc != null) {
            hasCoords[0] = true;
            chosenLat[0] = lastLoc.getLatitude();
            chosenLng[0] = lastLoc.getLongitude();
        }

        TextView tvGps = new TextView(this);
        tvGps.setTextSize(12f);
        tvGps.setTextColor(secondaryTextColor());
        tvGps.setPadding(0, dp(4), 0, dp(4));
        tvGps.setText(hasCoords[0]
                ? String.format(Locale.US, "الإحداثيات الملتقطة: %.5f, %.5f", chosenLat[0], chosenLng[0])
                : "لم يتم تحديد موقع GPS بعد (اختياري، يظهر المحل على الخريطة)");

        MaterialButton btnGrabGps = createActionButton("تحديث موقعي الحالي (GPS)", "#D3E3FD", "#041E49");
        btnGrabGps.setOnClickListener(v -> {
            if (!hasLocationPermission()) {
                pendingLocationAction = () -> {
                    Location loc = getLastKnownUserLocation();
                    if (loc != null) {
                        hasCoords[0] = true;
                        chosenLat[0] = loc.getLatitude();
                        chosenLng[0] = loc.getLongitude();
                        tvGps.setText(String.format(Locale.US,
                                "الإحداثيات الملتقطة: %.5f, %.5f", chosenLat[0], chosenLng[0]));
                    } else {
                        toast("شغّل GPS وحاول مجدداً");
                    }
                };
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
                return;
            }
            Location loc = getLastKnownUserLocation();
            if (loc != null) {
                hasCoords[0] = true;
                chosenLat[0] = loc.getLatitude();
                chosenLng[0] = loc.getLongitude();
                tvGps.setText(String.format(Locale.US,
                        "الإحداثيات الملتقطة: %.5f, %.5f", chosenLat[0], chosenLng[0]));
                toast("تم التقاط موقعك الحالي");
            } else {
                toast("تعذر قراءة الموقع — تأكد من تشغيل GPS");
            }
        });

        // تعبئة البيانات في حالة التعديل
        if (existing != null) {
            etName.setText(existing.name);
            etPhone.setText(existing.phone);
            etWhatsapp.setText(existing.whatsapp);
            etAddress.setText(existing.address);
            etDescription.setText(existing.description);
            etHours.setText(existing.workingHours);
            etLogoUrl.setText(existing.logoUrl);
            etCoverUrl.setText(existing.coverUrl);
            cbDelivery.setChecked(existing.delivery);
            StringBuilder pLines = new StringBuilder();
            for (ProductEntry p : existing.products) {
                if (pLines.length() > 0) pLines.append("\n");
                pLines.append(p.toDisplayLine());
            }
            etProducts.setText(pLines.toString());
            spCategory.setSelection(dynamicHelper.findCategoryIndex(bizKeys, existing.category));
        }

        form.addView(etName);
        form.addView(spCategory);
        form.addView(etPhone);
        form.addView(etWhatsapp);
        form.addView(etAddress);
        form.addView(etDescription);
        form.addView(etHours);
        form.addView(etProducts);
        // إخفاء حقول الرابط افتراضياً (الرفع من المعرض يملأها تلقائياً)
        etLogoUrl.setVisibility(View.GONE);
        etCoverUrl.setVisibility(View.GONE);
        pendingLogoSavedUrl = existing != null ? existing.logoUrl : "";
        pendingCoverSavedUrl = existing != null ? existing.coverUrl : "";

        // قسم رفع ومعاينة الشعار (Logo)
        TextView tvLogoLabel = new TextView(this);
        tvLogoLabel.setText("شعار النشاط");
        tvLogoLabel.setTextSize(12.5f);
        tvLogoLabel.setTypeface(null, Typeface.BOLD);
        tvLogoLabel.setTextColor(accentGreenTextColor());
        tvLogoLabel.setPadding(0, dp(6), 0, dp(4));

        LinearLayout logoRow = new LinearLayout(this);
        logoRow.setOrientation(LinearLayout.HORIZONTAL);
        logoRow.setGravity(Gravity.CENTER_VERTICAL);
        logoRow.setPadding(0, 0, 0, dp(4));

        ImageView ivLogoPreview = new ImageView(this);
        LinearLayout.LayoutParams lpLogoImg = new LinearLayout.LayoutParams(dp(56), dp(56));
        lpLogoImg.setMarginEnd(dp(10));
        ivLogoPreview.setLayoutParams(lpLogoImg);
        ivLogoPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ivLogoPreview.setBackgroundColor(isNightMode() ? Color.parseColor("#2A313D") : Color.parseColor("#E5E7EB"));
        if (!pendingLogoSavedUrl.isEmpty()) {
            Glide.with(this).load(pendingLogoSavedUrl).centerCrop().into(ivLogoPreview);
        }

        TextView tvLogoStatus = new TextView(this);
        tvLogoStatus.setTextSize(11.5f);
        tvLogoStatus.setTextColor(pendingLogoSavedUrl.isEmpty() ? secondaryTextColor() : accentGreenTextColor());
        tvLogoStatus.setText(pendingLogoSavedUrl.isEmpty() ? "لم يتم رفع شعار بعد" : "الشعار الحالي محفوظ ✓");
        tvLogoStatus.setPadding(0, 0, 0, dp(6));

        MaterialButton btnPickLogo = createActionButton("اختر شعار من المعرض", "#0F6E56", "#FFFFFF");
        btnPickLogo.setOnClickListener(v -> {
            pendingImageUploadType = "logo";
            pendingLogoUrlInput = etLogoUrl;
            pendingLogoPreview = ivLogoPreview;
            pendingLogoStatus = tvLogoStatus;
            pendingPickLogoBtn = btnPickLogo;
            imagePickerLauncher.launch("image/*");
        });
        logoRow.addView(ivLogoPreview);
        logoRow.addView(btnPickLogo);

        // قسم رفع ومعاينة الغلاف (Cover)
        TextView tvCoverLabel = new TextView(this);
        tvCoverLabel.setText("صورة الغلاف");
        tvCoverLabel.setTextSize(12.5f);
        tvCoverLabel.setTypeface(null, Typeface.BOLD);
        tvCoverLabel.setTextColor(accentGreenTextColor());
        tvCoverLabel.setPadding(0, dp(6), 0, dp(4));

        LinearLayout coverRow = new LinearLayout(this);
        coverRow.setOrientation(LinearLayout.HORIZONTAL);
        coverRow.setGravity(Gravity.CENTER_VERTICAL);
        coverRow.setPadding(0, 0, 0, dp(4));

        ImageView ivCoverPreview = new ImageView(this);
        LinearLayout.LayoutParams lpCoverImg = new LinearLayout.LayoutParams(dp(84), dp(52));
        lpCoverImg.setMarginEnd(dp(10));
        ivCoverPreview.setLayoutParams(lpCoverImg);
        ivCoverPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ivCoverPreview.setBackgroundColor(isNightMode() ? Color.parseColor("#2A313D") : Color.parseColor("#E5E7EB"));
        if (!pendingCoverSavedUrl.isEmpty()) {
            Glide.with(this).load(pendingCoverSavedUrl).centerCrop().into(ivCoverPreview);
        }

        TextView tvCoverStatus = new TextView(this);
        tvCoverStatus.setTextSize(11.5f);
        tvCoverStatus.setTextColor(pendingCoverSavedUrl.isEmpty() ? secondaryTextColor() : accentGreenTextColor());
        tvCoverStatus.setText(pendingCoverSavedUrl.isEmpty() ? "لم يتم رفع غلاف بعد" : "صورة الغلاف الحالية محفوظة ✓");
        tvCoverStatus.setPadding(0, 0, 0, dp(6));

        MaterialButton btnPickCover = createActionButton("اختر غلاف من المعرض", "#0F6E56", "#FFFFFF");
        btnPickCover.setOnClickListener(v -> {
            pendingImageUploadType = "cover";
            pendingCoverUrlInput = etCoverUrl;
            pendingCoverPreview = ivCoverPreview;
            pendingCoverStatus = tvCoverStatus;
            pendingPickCoverBtn = btnPickCover;
            imagePickerLauncher.launch("image/*");
        });
        coverRow.addView(ivCoverPreview);
        coverRow.addView(btnPickCover);

        // زر اختياري فقط لو احتجت لصق رابط جاهز بدل الرفع
        TextView tvToggleUrls = new TextView(this);
        tvToggleUrls.setText("لديك رابط صورة مباشر؟ اضغط هنا (اختياري)");
        tvToggleUrls.setTextSize(11.5f);
        tvToggleUrls.setTextColor(secondaryTextColor());
        tvToggleUrls.setPadding(0, dp(4), 0, dp(8));
        tvToggleUrls.setOnClickListener(v -> {
            boolean show = etLogoUrl.getVisibility() != View.VISIBLE;
            etLogoUrl.setVisibility(show ? View.VISIBLE : View.GONE);
            etCoverUrl.setVisibility(show ? View.VISIBLE : View.GONE);
            tvToggleUrls.setText(show ? "إخفاء حقول الروابط" : "لديك رابط صورة مباشر؟ اضغط هنا (اختياري)");
        });

        form.addView(tvLogoLabel);
        form.addView(logoRow);
        form.addView(tvLogoStatus);
        form.addView(tvCoverLabel);
        form.addView(coverRow);
        form.addView(tvCoverStatus);
        form.addView(tvToggleUrls);
        form.addView(etLogoUrl);
        form.addView(etCoverUrl);
        form.addView(cbDelivery);
        form.addView(cbOpen);
        form.addView(tvGps);
        form.addView(btnGrabGps);

        String positiveText = existing == null
                ? "إرسال للمراجعة"
                : (isResubmit ? "إعادة إرسال للمراجعة" : "حفظ التعديلات");

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "تسجيل نشاط تجاري جديد" : "تعديل بيانات نشاطي")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton(positiveText, null)
                .create();

        activeImageUploads = 0;
        activeBusinessFormDialog = dialog;
        dialog.setOnDismissListener(d -> {
            activeBusinessFormDialog = null;
            activeImageUploads = 0;
        });

        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (activeImageUploads > 0) {
                toast("انتظر اكتمال رفع الصورة أولاً");
                return;
            }
            String name = etName.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            String address = etAddress.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("اكتب اسم النشاط");
                etName.requestFocus();
                return;
            }
            if (phone.isEmpty()) {
                etPhone.setError("اكتب رقم الهاتف");
                etPhone.requestFocus();
                return;
            }
            if (address.isEmpty()) {
                etAddress.setError("اكتب العنوان في شبرامنت");
                etAddress.requestFocus();
                return;
            }

            String logoUrl = etLogoUrl.getText().toString().trim();
            String coverUrl = etCoverUrl.getText().toString().trim();
            if (logoUrl.toLowerCase(Locale.ROOT).startsWith("http://")
                    || coverUrl.toLowerCase(Locale.ROOT).startsWith("http://")) {
                toast("تنبيه: السيرفر يقبل روابط صور https:// فقط وسيحذف رابط http://");
            }

            JSONArray productsArr = dynamicHelper.parseProductsInputSafe(etProducts.getText().toString());
            int catIndex = Math.max(0, Math.min(spCategory.getSelectedItemPosition(), bizKeys.length - 1));
            JSONObject payload = new JSONObject();
            try {
                String actionName = existing == null
                        ? "submit_business"
                        : (isResubmit ? "resubmit_business" : "update_my_business");
                payload.put("action", actionName);
                if (existing != null) {
                    payload.put("service_id", existing.id);
                }
                payload.put("name", name);
                payload.put("category", bizKeys[catIndex]);
                payload.put("phone", phone);
                payload.put("whatsapp", etWhatsapp.getText().toString().trim());
                payload.put("address", address);
                payload.put("description", etDescription.getText().toString().trim());
                payload.put("hours", etHours.getText().toString().trim());
                payload.put("products", productsArr);
                payload.put("hasDelivery", cbDelivery.isChecked());
                payload.put("isOpen", cbOpen.isChecked());
                payload.put("logoUrl", logoUrl);
                payload.put("coverUrl", coverUrl);
                if (hasCoords[0]) {
                    payload.put("lat", chosenLat[0]);
                    payload.put("lng", chosenLng[0]);
                }
            } catch (JSONException e) {
                toast("تعذر تجهيز البيانات");
                return;
            }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            sendBackendRequest(payload, true, new BackendCallback() {
                @Override
                public void onSuccess(JSONObject json) {
                    captureAdminFlag(json);
                    dialog.dismiss();
                    toast(json.optString("reply_ar",
                            existing == null
                                    ? "تم إرسال نشاطك بنجاح وسيُراجع قريباً"
                                    : "تم حفظ تعديلات نشاطك بنجاح"));
                    loadMyBusinesses(false);
                    loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
                }

                @Override
                public void onError(String message) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    // ==================== لوحة الإدارة والتوثيق + مركز الإدارة الديناميكية ====================

    private void showAdminPanelDialog(String statusFilter) {
        if (!isAdminUser(auth.getCurrentUser())) {
            toast("غير مصرح بالدخول للوحة الإدارة");
            return;
        }
        toast("جاري جلب قائمة (" + statusLabelAr(statusFilter) + ")...");
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_list_businesses");
            payload.put("filter_status", statusFilter);
        } catch (JSONException e) {
            return;
        }
        sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                captureAdminFlag(json);
                List<ServiceItem> items = parsePlacesArray(json.optJSONArray("businesses"));
                renderAdminListDialog(statusFilter, items);
            }

            @Override
            public void onError(String message) {
                toast(message.isEmpty() ? "تعذر قراءة طلبات الإدارة" : message);
            }
        });
    }

    private void renderAdminListDialog(String currentFilter, List<ServiceItem> items) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(8));
        scroll.addView(box);

        AlertDialog[] holder = new AlertDialog[1];

        // زر فتح مركز الإدارة الديناميكية الكامل
        MaterialButton btnDynamicHub = createActionButton(
                "مركز الإدارة الديناميكية (الأقسام • البورصة • التنبيهات • الإعدادات)",
                "#0F6E56", "#FFFFFF");
        LinearLayout.LayoutParams hubLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        hubLp.setMargins(0, 0, 0, dp(10));
        btnDynamicHub.setLayoutParams(hubLp);
        btnDynamicHub.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            dynamicHelper.showDynamicAdminHubDialog();
        });
        box.addView(btnDynamicHub);

        // أزرار تبديل الفلتر الإداري
        HorizontalScrollView fScroll = new HorizontalScrollView(this);
        fScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout fRow = new LinearLayout(this);
        fRow.setOrientation(LinearLayout.HORIZONTAL);
        fRow.setPadding(0, 0, 0, dp(10));
        String[] filters = {"pending", "approved", "rejected", "suspended", "all"};
        for (String f : filters) {
            boolean active = f.equals(currentFilter);
            MaterialButton b = createActionButton(
                    statusLabelAr(f),
                    active ? "#0F766E" : "#E5E7EB",
                    active ? "#FFFFFF" : "#1F2937");
            b.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                showAdminPanelDialog(f);
            });
            fRow.addView(b);
        }
        fScroll.addView(fRow);
        box.addView(fScroll);

        if (items.isEmpty()) {
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText("لا توجد أنشطة في قائمة «" + statusLabelAr(currentFilter) + "» حالياً.");
            tvEmpty.setTextColor(secondaryTextColor());
            tvEmpty.setPadding(0, dp(12), 0, dp(12));
            box.addView(tvEmpty);
        } else {
            for (ServiceItem item : items) {
                MaterialCardView card = new MaterialCardView(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, dp(10));
                card.setLayoutParams(lp);
                card.setRadius(dp(14));
                card.setCardElevation(dp(1));
                applyCardTheme(card);

                LinearLayout inner = new LinearLayout(this);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(12), dp(10), dp(12), dp(10));

                TextView tvTitle = new TextView(this);
                tvTitle.setText(item.name + (item.verified ? "  ✓" : ""));
                tvTitle.setTypeface(null, Typeface.BOLD);
                tvTitle.setTextSize(15f);
                tvTitle.setTextColor(primaryTextColor());
                inner.addView(tvTitle);

                TextView tvInfo = new TextView(this);
                String statusSuffix = "all".equals(currentFilter)
                        ? " • " + statusLabelAr(item.status) : "";
                tvInfo.setText(getCategoryLabel(item.category)
                        + statusSuffix
                        + (item.phone.isEmpty() ? "" : " • " + item.phone)
                        + (item.address.isEmpty() ? "" : "\n" + item.address));
                tvInfo.setTextSize(12.5f);
                tvInfo.setTextColor(secondaryTextColor());
                inner.addView(tvInfo);

                if (!item.rejectionReason.isEmpty() && !"approved".equals(item.status)) {
                    TextView tvReason = new TextView(this);
                    tvReason.setText("السبب: " + item.rejectionReason);
                    tvReason.setTextColor(dangerTextColor());
                    tvReason.setTextSize(12f);
                    inner.addView(tvReason);
                }

                HorizontalScrollView hs = new HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(8), 0, 0);

                if (!"approved".equals(item.status)) {
                    MaterialButton bApprove = createActionButton("اعتماد ونشر", "#E1F5EE", "#0F6E56");
                    bApprove.setOnClickListener(v -> sendAdminReview(
                            item.id, "approve", "", true,
                            "تم اعتماد النشاط ونشره في الدليل بنجاح.",
                            currentFilter, holder[0]));
                    row.addView(bApprove);

                    MaterialButton bApproveVerify = createActionButton("اعتماد + توثيق ✓", "#DCFCE7", "#166534");
                    bApproveVerify.setOnClickListener(v -> sendAdminReview(
                            item.id, "approve_verify", "", true,
                            "تم اعتماد النشاط ومنحه شارة التوثيق بنجاح ✓",
                            currentFilter, holder[0]));
                    row.addView(bApproveVerify);
                } else {
                    boolean grantVerify = !item.verified;
                    MaterialButton bToggleVerify = createActionButton(
                            grantVerify ? "منح شارة التوثيق ✓" : "إلغاء التوثيق",
                            grantVerify ? "#DCFCE7" : "#FEF3C7",
                            grantVerify ? "#166534" : "#92400E");
                    bToggleVerify.setOnClickListener(v -> sendAdminReview(
                            item.id,
                            grantVerify ? "approve_verify" : "unverify",
                            "",
                            true,
                            grantVerify ? "تم منح شارة التوثيق ✓" : "تم إزالة شارة التوثيق",
                            currentFilter,
                            holder[0]));
                    row.addView(bToggleVerify);

                    MaterialButton bSuspend = createActionButton("إيقاف مؤقت", "#FEE2E2", "#991B1B");
                    bSuspend.setOnClickListener(v -> sendAdminReview(
                            item.id, "suspend", "تم الإيقاف بواسطة المشرف",
                            false, null, currentFilter, holder[0]));
                    row.addView(bSuspend);
                }

                if (!"rejected".equals(item.status)) {
                    MaterialButton bReject = createActionButton("رفض", "#FEE2E2", "#991B1B");
                    bReject.setOnClickListener(v -> promptRejectionReason(item, currentFilter, holder[0]));
                    row.addView(bReject);
                }

                MaterialButton bEdit = createActionButton("تعديل", "#E5E7EB", "#1F2937");
                bEdit.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showBusinessFormDialog(item);
                });
                row.addView(bEdit);

                MaterialButton bView = createActionButton("معاينة", "#D3E3FD", "#041E49");
                bView.setOnClickListener(v -> showBusinessProfileDialog(item));
                row.addView(bView);

                MaterialButton bDelete = createActionButton("حذف", "#FEE2E2", "#7F1D1D");
                bDelete.setOnClickListener(v -> dynamicHelper.confirmDeleteBusiness(
                        item.id,
                        item.name,
                        () -> {
                            if (holder[0] != null) holder[0].dismiss();
                            loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
                            showAdminPanelDialog(currentFilter);
                        }));
                row.addView(bDelete);

                hs.addView(row);
                inner.addView(hs);
                card.addView(inner);
                box.addView(card);
            }
        }

        holder[0] = new AlertDialog.Builder(this)
                .setTitle("لوحة الإدارة والتوثيق (" + items.size() + ")")
                .setView(scroll)
                .setNegativeButton("إغلاق", null)
                .setPositiveButton("تحديث", (d, w) -> showAdminPanelDialog(currentFilter))
                .create();
        holder[0].show();
    }

    private void promptRejectionReason(ServiceItem item, String currentFilter, AlertDialog parentDialog) {
        EditText etReason = createInput("سبب الرفض (سيظهر لصاحب النشاط)");
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
        wrap.addView(etReason);

        new AlertDialog.Builder(this)
                .setTitle("رفض: " + item.name)
                .setView(wrap)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تأكيد الرفض", (d, w) -> {
                    String reason = etReason.getText().toString().trim();
                    sendAdminReview(
                            item.id,
                            "reject",
                            reason.isEmpty() ? "يرجى استكمال البيانات وإعادة الإرسال" : reason,
                            false,
                            null,
                            currentFilter,
                            parentDialog);
                })
                .show();
    }

    private void sendAdminReview(String serviceId, String decision, String reason,
                                 boolean keepVisible, String successMsg,
                                 String currentFilter, AlertDialog parentDialog) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "admin_review_business");
            payload.put("service_id", serviceId);
            payload.put("decision", decision);
            if ("unverify".equals(decision)) {
                payload.put("keep_visible", keepVisible);
            }
            if (reason != null && !reason.isEmpty()) {
                payload.put("reason", reason);
            }
        } catch (JSONException e) {
            return;
        }
        sendBackendRequest(payload, true, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                captureAdminFlag(json);
                String msg = (successMsg != null && !successMsg.isEmpty())
                        ? successMsg
                        : json.optString("reply_ar", "تم تنفيذ قرار الإدارة");
                toast(msg);
                if (parentDialog != null) parentDialog.dismiss();
                loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
                showAdminPanelDialog(currentFilter);
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    private String statusLabelAr(String status) {
        if ("pending".equals(status)) return "قيد المراجعة";
        if ("approved".equals(status)) return "المعتمدة";
        if ("rejected".equals(status)) return "المرفوضة";
        if ("suspended".equals(status)) return "الموقوفة";
        if ("all".equals(status)) return "الكل";
        return status;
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
        Boolean serverAdmin = null;
        if (json.has("isAdmin") || json.has("is_admin")) {
            serverAdmin = json.optBoolean("isAdmin", json.optBoolean("is_admin", false));
        } else {
            JSONObject profile = json.optJSONObject("profile");
            if (profile != null && (profile.has("isAdmin") || profile.has("is_admin"))) {
                serverAdmin = profile.optBoolean("isAdmin", profile.optBoolean("is_admin", false));
            }
        }
        if (serverAdmin != null && serverAdmin != isAdminFromServer) {
            isAdminFromServer = serverAdmin;
            updateAccountUi();
        }
    }

    // ==================== المفضلة المحفوظة أوفلاين ====================

    private void loadSavedFavorites() {
        favoriteIds = new HashSet<>(prefs.getStringSet(KEY_FAVORITES, Collections.emptySet()));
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

    private void persistFavorites() {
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
        persistFavorites();
        applyLocalFiltersAndRender();
    }

    private void openDirections(ServiceItem item) {
        try {
            if (item.position != null) {
                Uri navUri = Uri.parse("google.navigation:q=" + item.position.latitude + "," + item.position.longitude);
                Intent mapIntent = new Intent(Intent.ACTION_VIEW, navUri);
                mapIntent.setPackage("com.google.android.apps.maps");
                if (mapIntent.resolveActivity(getPackageManager()) != null) {
                    startActivity(mapIntent);
                } else {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/maps/dir/?api=1&destination="
                                    + item.position.latitude + "," + item.position.longitude)));
                }
            } else if (!item.mapsUrl.isEmpty()) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(item.mapsUrl)));
            }
        } catch (ActivityNotFoundException e) {
            toast("لا يوجد تطبيق خرائط أو متصفح لفتح الاتجاهات");
        }
    }

    // ==================== مواقيت الصلاة (حساب محلي بدون إنترنت) ====================

    private void showPrayerTimesDialog() {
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
        showSimpleDialog("مواقيت الصلاة اليوم", message);
    }

    private double hourAngle(double lat, double decl, double sunAlt) {
        double cosHa = (sinDeg(sunAlt) - sinDeg(lat) * sinDeg(decl)) / (cosDeg(lat) * cosDeg(decl));
        cosHa = Math.max(-1.0, Math.min(1.0, cosHa));
        return Math.toDegrees(Math.acos(cosHa)) / 15.0;
    }

    private double sinDeg(double deg) { return Math.sin(Math.toRadians(deg)); }
    private double cosDeg(double deg) { return Math.cos(Math.toRadians(deg)); }
    private double fixAngle(double a) { return a - 360.0 * Math.floor(a / 360.0); }
    private double fixHour(double h) { return h - 24.0 * Math.floor(h / 24.0); }

    private String formatHour(double hours) {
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

    private EditText createInput(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        et.setLayoutParams(lp);
        return et;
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
                    if (isFiniteCompat(lat) && isFiniteCompat(lng)) {
                        target = new LatLng(lat, lng);
                    }
                }

                appendHistory("user", cleanQuery);
                appendHistory("assistant", reply);

                List<ServiceItem> places = parsePlacesArray(json.optJSONArray("places"));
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

    private List<ServiceItem> parsePlacesArray(JSONArray arr) {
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
                    rejectionReason, logoUrl, coverUrl, pos, source, rating, mapsUrl));
        }
        return out;
    }

    private List<ProductEntry> parseProductsObject(Object raw) {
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
                    if (!pName.isEmpty()) list.add(new ProductEntry(pName, pPrice, pUnit));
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
                    String pName = n == null ? "" : String.valueOf(n).trim();
                    String pPrice = formatPriceValue(p);
                    String pUnit = u == null ? "" : String.valueOf(u).trim();
                    if (!pName.isEmpty()) list.add(new ProductEntry(pName, pPrice, pUnit));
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

    private String formatPriceValue(Object p) {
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

    private void addProductLine(List<ProductEntry> list, String line) {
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

    // ==================== أدوات مساعدة للموقع والألوان والواجهة ====================

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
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

    private String formatDistance(float meters) {
        return meters < 1000
                ? Math.round(meters) + " م"
                : String.format(Locale.US, "%.1f كم", meters / 1000f);
    }

    private Double getDoubleSafe(QueryDocumentSnapshot doc, String field) {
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

    private String optCleanString(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) return "";
        String s = obj.optString(key, "").trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    private String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private String safeMsg(Exception e) {
        return e == null || e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
    }

    private boolean isFiniteCompat(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    private String formatSyncTime(long ms) {
        if (ms <= 0L) return "";
        Calendar syncCal = Calendar.getInstance();
        syncCal.setTimeInMillis(ms);
        Calendar nowCal = Calendar.getInstance();
        boolean sameDay = syncCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
                && syncCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR);
        SimpleDateFormat fmt = new SimpleDateFormat(sameDay ? "h:mm a" : "d/M h:mm a", Locale.US);
        return fmt.format(new Date(ms));
    }

    private boolean isNightMode() {
        return (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private int primaryTextColor() {
        int fallback = isNightMode() ? Color.parseColor("#E6EAF0") : Color.parseColor("#111827");
        return resolveThemeColor(com.google.android.material.R.attr.colorOnSurface, fallback);
    }

    private int secondaryTextColor() {
        int fallback = isNightMode() ? Color.parseColor("#B0BAC5") : Color.parseColor("#4B5563");
        return resolveThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, fallback);
    }

    private int accentGreenTextColor() {
        return isNightMode() ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F6E56");
    }

    private int dangerTextColor() {
        return isNightMode() ? Color.parseColor("#FCA5A5") : Color.parseColor("#991B1B");
    }

    private int warningTextColor() {
        return isNightMode() ? Color.parseColor("#FCD34D") : Color.parseColor("#92400E");
    }

    private void applyCardTheme(MaterialCardView card) {
        int bgFallback = isNightMode() ? Color.parseColor("#1C222B") : Color.parseColor("#FFFFFF");
        int strokeFallback = isNightMode() ? Color.parseColor("#323B47") : Color.parseColor("#E5E7EB");
        card.setCardBackgroundColor(resolveThemeColor(
                com.google.android.material.R.attr.colorSurfaceContainer, bgFallback));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(resolveThemeColor(
                com.google.android.material.R.attr.colorOutlineVariant, strokeFallback));
    }

    private int resolveThemeColor(int attrResId, int fallbackColor) {
        TypedValue tv = new TypedValue();
        if (!getTheme().resolveAttribute(attrResId, tv, true)) {
            return fallbackColor;
        }
        if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return tv.data;
        }
        if (tv.resourceId != 0) {
            try {
                return ContextCompat.getColor(this, tv.resourceId);
            } catch (Exception ignored) {
                return fallbackColor;
            }
        }
        return fallbackColor;
    }

    private void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private void showSimpleDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("حسناً", null)
                .show();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ==================== رفع وضغط الصور من المعرض (الشعار والغلاف) ====================

    private void uploadSelectedImage(Uri uri, String imageType, EditText targetInput,
                                     ImageView targetPreview, TextView targetStatus,
                                     MaterialButton pickBtn, String fallbackUrl) {
        activeImageUploads++;
        setDialogSaveEnabled(false);
        if (pickBtn != null) pickBtn.setEnabled(false);
        if (targetStatus != null) {
            targetStatus.setTextColor(secondaryTextColor());
            targetStatus.setText("جاري ضغط ورفع الصورة للسيرفر...");
        }
        if (targetPreview != null && !isFinishing() && !isDestroyed()) {
            Glide.with(this).load(uri).centerCrop().into(targetPreview);
        }

        new Thread(() -> {
            int maxDim = "logo".equals(imageType) ? 512 : 1280;
            String base64 = compressImageToBase64(uri, maxDim, 80);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    activeImageUploads = 0;
                    return;
                }
                if (base64 == null || base64.isEmpty()) {
                    finishUploadUi(pickBtn);
                    restorePreview(targetPreview, fallbackUrl);
                    if (targetStatus != null) {
                        targetStatus.setTextColor(dangerTextColor());
                        targetStatus.setText("فشل: تعذر قراءة أو ضغط الصورة المختارة");
                    }
                    return;
                }

                JSONObject payload = new JSONObject();
                try {
                    payload.put("action", "upload_image");
                    payload.put("image_type", imageType);
                    payload.put("mime_type", "image/jpeg");
                    payload.put("image_base64", base64);
                } catch (JSONException e) {
                    finishUploadUi(pickBtn);
                    restorePreview(targetPreview, fallbackUrl);
                    if (targetStatus != null) {
                        targetStatus.setTextColor(dangerTextColor());
                        targetStatus.setText("فشل: تعذر تجهيز بيانات الصورة");
                    }
                    return;
                }

                sendBackendRequest(payload, true, new BackendCallback() {
                    @Override
                    public void onSuccess(JSONObject json) {
                        finishUploadUi(pickBtn);
                        String uploadedUrl = firstNonEmpty(
                                optCleanString(json, "url"),
                                optCleanString(json, "image_url"),
                                optCleanString(json, "imageUrl"));
                        if (uploadedUrl.isEmpty()) {
                            restorePreview(targetPreview, fallbackUrl);
                            String serverReply = optCleanString(json, "reply_ar");
                            if (targetStatus != null) {
                                targetStatus.setTextColor(dangerTextColor());
                                targetStatus.setText(serverReply.isEmpty()
                                        ? "السيرفر رد لكن لم يعد رابط الصورة (راجع تفعيل upload_image و ?test=diag)"
                                        : "فشل الرفع: " + serverReply);
                            }
                            return;
                        }
                        if (targetInput != null) {
                            targetInput.setText(uploadedUrl);
                        }
                        if ("logo".equals(imageType)) {
                            pendingLogoSavedUrl = uploadedUrl;
                        } else {
                            pendingCoverSavedUrl = uploadedUrl;
                        }
                        if (targetPreview != null && !isFinishing() && !isDestroyed()) {
                            Glide.with(MainActivity.this).load(uploadedUrl).centerCrop().into(targetPreview);
                        }
                        if (targetStatus != null) {
                            targetStatus.setTextColor(accentGreenTextColor());
                            targetStatus.setText("تم رفع الصورة بنجاح ✓ — اضغط حفظ التعديلات");
                        }
                    }

                    @Override
                    public void onError(String message) {
                        finishUploadUi(pickBtn);
                        restorePreview(targetPreview, fallbackUrl);
                        if (targetStatus != null) {
                            targetStatus.setTextColor(dangerTextColor());
                            targetStatus.setText("فشل الرفع: " + (message.isEmpty()
                                    ? "تأكد من تفعيل upload_image وإضافة Cloudinary/ImgBB"
                                    : message));
                        }
                    }
                });
            });
        }).start();
    }

    private void finishUploadUi(MaterialButton pickBtn) {
        activeImageUploads = Math.max(0, activeImageUploads - 1);
        if (pickBtn != null) pickBtn.setEnabled(true);
        setDialogSaveEnabled(activeImageUploads == 0);
    }

    private void setDialogSaveEnabled(boolean enabled) {
        if (activeBusinessFormDialog != null && activeBusinessFormDialog.isShowing()) {
            View posBtn = activeBusinessFormDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (posBtn != null) posBtn.setEnabled(enabled);
        }
    }

    private void restorePreview(ImageView preview, String fallbackUrl) {
        if (preview == null || isFinishing() || isDestroyed()) return;
        if (fallbackUrl != null && !fallbackUrl.trim().isEmpty()) {
            Glide.with(this).load(fallbackUrl.trim()).centerCrop().into(preview);
        } else {
            Glide.with(this).clear(preview);
            preview.setImageDrawable(null);
        }
    }

    private String compressImageToBase64(Uri uri, int maxDim, int quality) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int inSample = 1;
            while ((bounds.outWidth / inSample) > maxDim * 2
                    || (bounds.outHeight / inSample) > maxDim * 2) {
                inSample *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = inSample;
            Bitmap orig;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                orig = BitmapFactory.decodeStream(in, null, decodeOpts);
            }
            if (orig == null) return null;

            int w = orig.getWidth();
            int h = orig.getHeight();
            Bitmap scaled = orig;
            if (w > maxDim || h > maxDim) {
                float ratio = Math.min((float) maxDim / w, (float) maxDim / h);
                int nw = Math.max(1, Math.round(w * ratio));
                int nh = Math.max(1, Math.round(h * ratio));
                scaled = Bitmap.createScaledBitmap(orig, nw, nh, true);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out);
            byte[] bytes = out.toByteArray();
            if (scaled != orig) scaled.recycle();
            orig.recycle();
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    protected void onDestroy() {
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
