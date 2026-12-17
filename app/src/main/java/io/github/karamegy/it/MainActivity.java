package io.github.karamegy.it;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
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
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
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
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import io.github.karamegy.it.databinding.ActivityMainBinding;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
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

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final String BACKEND_URL = "https://dry-voice-98ef.haretg.workers.dev/api/assistant";
    private static final LatLng SHABRAMANT_CENTER = new LatLng(29.945, 31.186);

    // ضع رقم طوارئ الغاز المعتمد في منطقتك قبل النشر
    private static final String GAS_EMERGENCY_NUMBER = "";

    private static final String PREFS_NAME = "shabramant_live_prefs";
    private static final String KEY_FAVORITES = "favorite_service_ids";
    private static final String KEY_FAVORITE_PLACES_JSON = "favorite_places_json";

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private static final String[] CATEGORY_KEYS = {
            "all", "pharmacies", "clinics", "labs", "vet",
            "transport", "market", "grocery", "food", "crafts",
            "cars", "utilities", "emergency", "gov", "education",
            "banks_atm", "real_estate", "jobs_used", "mosques_charity", "news_lost"
    };

    private static final String[] CATEGORY_LABELS = {
            "الكل", "صيدليات ونوبتجية", "أطباء وعيادات ومستشفيات", "معامل تحاليل وأشعة",
            "بيطري وثروة حيوانية", "مواصلات ومواقف ونقل", "السوق والأعلاف والحبوب",
            "سوبرماركت ومخابز وخضار", "مطاعم ومشويات وحلويات", "صنايعية وصيانة منزلية",
            "سيارات وميكانيكا وقطع غيار", "غاز ومياه وكهرباء وإنترنت", "طوارئ وشرطة وإسعاف",
            "جهات حكومية وبريد وتموين", "مدارس وحضانات ومكتبات", "بنوك وATM ومدفوعات",
            "عقارات وإيجارات ومواد بناء", "وظائف وسوق المستعمل", "مساجد وخير ومناسبات",
            "أخبار ومفقودات ووفيات"
    };

    private static final int[] CATEGORY_CHIP_IDS = {
            R.id.chip_all, R.id.chip_pharmacies, R.id.chip_clinics, R.id.chip_labs,
            R.id.chip_vet, R.id.chip_transport, R.id.chip_market, R.id.chip_grocery,
            R.id.chip_food, R.id.chip_crafts, R.id.chip_cars, R.id.chip_utilities,
            R.id.chip_emergency, R.id.chip_gov, R.id.chip_education, R.id.chip_banks_atm,
            R.id.chip_real_estate, R.id.chip_jobs_used, R.id.chip_mosques_charity, R.id.chip_news_lost
    };

    private static final class ServiceItem {
        final String id;
        final String name;
        final String category;
        final String phone;
        final String address;
        final Boolean isOpen; // null = غير محدد من خرائط جوجل
        final LatLng position;
        final String source; // "firestore" | "google_maps"
        final double rating;
        final String mapsUrl;

        ServiceItem(String id, String name, String category, String phone, String address,
                    Boolean isOpen, LatLng position, String source, double rating, String mapsUrl) {
            this.id = id;
            this.name = name;
            this.category = category == null ? "" : category;
            this.phone = phone == null ? "" : phone;
            this.address = address == null ? "" : address;
            this.isOpen = isOpen;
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
    private OkHttpClient httpClient;
    private SpeechRecognizer speechRecognizer;
    private TextToSpeech tts;
    private SharedPreferences prefs;

    private final Map<Integer, String> chipToCategory = new HashMap<>();
    private final List<ServiceItem> loadedServices = new ArrayList<>();
    private final List<ServiceItem> assistantPlaces = new ArrayList<>();
    private final Map<String, List<ServiceItem>> mapsCategoryCache = new HashMap<>();
    private final Set<String> pendingBrowseCategories = new HashSet<>();
    private final Map<String, ServiceItem> savedFavoriteItems = new HashMap<>();
    private final List<JSONObject> chatHistory = new ArrayList<>();

    private List<ServiceItem> displayedServices = new ArrayList<>();
    private Set<String> favoriteIds = new HashSet<>();

    private boolean ttsReady = false;
    private boolean isListening = false;
    private boolean openNowOnly = false;
    private boolean nearestSortEnabled = false;
    private boolean favoritesOnlyMode = false;
    private boolean showingAssistantResults = false;
    private boolean hasLoadedOnce = false;
    private int mapLayerStep = 0;

    private String currentCategory = "pharmacies";
    private String currentSearchQuery = "";
    private String lastAssistantQuery = "";
    private Location userLocation;
    private Runnable pendingLocationAction;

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
            binding.sheetCard.setPadding(0, 0, 0, sysBars.bottom);
            View drawerScroll = binding.navigationDrawer.getChildAt(0);
            if (drawerScroll != null) {
                drawerScroll.setPadding(
                        dp(16), sysBars.top + dp(16), dp(16), sysBars.bottom + dp(20));
            }
            return insets;
        });

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        loadSavedFavorites();

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        httpClient = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build();

        initCategoryMaps();
        initMap();
        initTts();
        initHeaderButtons();
        initMapControls();
        initFilters();
        initSearch();
        initSuperFeatureChips();
        initHighlightsAndBusinessButtons();
        initEmergencyChips();
        initVoiceButton();
        initBackNavigation();
        ensureUidAuth();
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
        for (int i = 0; i < CATEGORY_CHIP_IDS.length; i++) {
            chipToCategory.put(CATEGORY_CHIP_IDS[i], CATEGORY_KEYS[i]);
        }
    }

    private void ensureUidAuth() {
        if (auth.getCurrentUser() == null) {
            auth.signInAnonymously()
                    .addOnSuccessListener(res -> {
                        if (isFinishing() || isDestroyed()) return;
                        initialLoadData();
                    })
                    .addOnFailureListener(e -> {
                        if (isFinishing() || isDestroyed()) return;
                        binding.tvSyncBadge.setText("وضع Gemini وخرائط جوجل");
                        initialLoadData();
                    });
        } else {
            initialLoadData();
        }
    }

    private void initialLoadData() {
        if (hasLoadedOnce) return;
        hasLoadedOnce = true;
        loadServicesByCategory(currentCategory);
        loadCityAlert(false);
    }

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

        flyCameraTo(SHABRAMANT_CENTER, 14.8f, 45f, 15f);
        if (!displayedServices.isEmpty()) {
            renderMarkersOnly(displayedServices);
        } else if (!hasLoadedOnce) {
            initialLoadData();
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

        binding.btnHeaderAdd.setOnClickListener(v -> showAddBusinessDialog());

        binding.btnHeaderAlerts.setOnClickListener(v -> {
            boolean show = binding.cardCityAlert.getVisibility() != View.VISIBLE;
            if (show) {
                binding.cardCityAlert.setVisibility(View.VISIBLE);
                binding.tvCityAlert.setText("جاري فحص التنبيهات العاجلة لشبرامنت...");
                loadCityAlert(true);
            } else {
                binding.cardCityAlert.setVisibility(View.GONE);
            }
        });

        binding.cardCityAlert.setOnClickListener(v -> binding.cardCityAlert.setVisibility(View.GONE));
        binding.btnHeaderSos.setOnClickListener(v -> showEmergencyDialog());

        binding.tvSyncBadge.setOnClickListener(v -> {
            binding.tvSyncBadge.setText("جاري التحديث...");
            mapsCategoryCache.remove(currentCategory);
            showingAssistantResults = false;
            loadServicesByCategory(favoritesOnlyMode ? "all" : currentCategory);
            loadCityAlert(false);
        });
    }

    // 2) أزرار التحكم بالخريطة
    private void initMapControls() {
        binding.btnMapMyLocation.setOnClickListener(v -> {
            if (googleMap == null) {
                toast("الخريطة لم تكتمل تحميلها بعد — تحقق من مفتاح Google Maps API والإنترنت");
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

    // 3) فلاتر الأقسام العشرين + زر كل الأقسام
    private void initFilters() {
        binding.btnShowAllSections.setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("أقسام شبرامنت (20 قسماً)")
                        .setItems(CATEGORY_LABELS, (dialog, which) -> {
                            favoritesOnlyMode = false;
                            showingAssistantResults = false;
                            updateFeatureChipStyles();
                            binding.chipGroupFilters.check(CATEGORY_CHIP_IDS[which]);
                            binding.motionRoot.transitionToEnd();
                        })
                        .show());

        binding.chipGroupFilters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            String selected = chipToCategory.get(checkedIds.get(0));
            if (selected == null) return;

            currentCategory = selected;
            favoritesOnlyMode = false;
            showingAssistantResults = false;
            updateFeatureChipStyles();
            loadServicesByCategory(currentCategory);
            closeDrawerIfOpen();
        });
    }

    // 4) البحث الفوري + البحث الذكي عبر Gemini وخرائط جوجل عند الضغط على زر البحث بالكيبورد
    private void initSearch() {
        binding.etSearchServices.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int after) {}

            @Override
            public void afterTextChanged(Editable s) {
                currentSearchQuery = s == null ? "" : s.toString().trim();
                if (showingAssistantResults && !currentSearchQuery.equals(lastAssistantQuery)) {
                    showingAssistantResults = false;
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
            showMarketPricesDialog();
        });

        binding.btnFeatPrayer.setOnClickListener(v -> {
            closeDrawerIfOpen();
            showPrayerTimesDialog();
        });

        binding.btnFeatDelivery.setOnClickListener(v -> {
            favoritesOnlyMode = false;
            showingAssistantResults = false;
            updateFeatureChipStyles();
            binding.chipGroupFilters.check(R.id.chip_transport);
            closeDrawerIfOpen();
            binding.motionRoot.transitionToEnd();
            toast("تم فتح قسم المواصلات والدليفري والنقل");
        });

        binding.btnFeatReport.setOnClickListener(v -> {
            closeDrawerIfOpen();
            showCitizenReportDialog("بلاغ مواطن");
        });

        binding.btnFeatLost.setOnClickListener(v -> {
            favoritesOnlyMode = false;
            showingAssistantResults = false;
            updateFeatureChipStyles();
            binding.chipGroupFilters.check(R.id.chip_news_lost);
            closeDrawerIfOpen();
            binding.motionRoot.transitionToEnd();
            toast("تم فتح قسم الأخبار والمفقودات والوفيات");
        });

        binding.btnFeatFavorites.setOnClickListener(v -> {
            favoritesOnlyMode = !favoritesOnlyMode;
            showingAssistantResults = false;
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
            showBloodRequestsDialog();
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
            showMarketPricesDialog();
        });
        binding.btnSubmitReport.setOnClickListener(v -> {
            closeDrawerIfOpen();
            showCitizenReportDialog("بلاغ مواطن");
        });
        binding.btnAddBusiness.setOnClickListener(v -> {
            closeDrawerIfOpen();
            showAddBusinessDialog();
        });
    }

    // 7) شرائح الطوارئ الفورية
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
        binding.chipEmGas.setOnClickListener(v -> {
            closeDrawerIfOpen();
            dialNumber(GAS_EMERGENCY_NUMBER);
        });
    }

    private void dialNumber(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            toast("أضف رقم طوارئ الغاز في GAS_EMERGENCY_NUMBER داخل MainActivity.java أولاً");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.trim())));
        } catch (ActivityNotFoundException e) {
            toast("لا يوجد تطبيق اتصال على هذا الجهاز");
        }
    }

    private void showEmergencyDialog() {
        String[] labels = {"إسعاف 123", "نجدة 122", "مطافئ 180", "كهرباء 121", "مياه 125", "طوارئ الغاز"};
        String[] numbers = {"123", "122", "180", "121", "125", GAS_EMERGENCY_NUMBER};
        new AlertDialog.Builder(this)
                .setTitle("أرقام الطوارئ الفورية")
                .setItems(labels, (dialog, which) -> dialNumber(numbers[which]))
                .show();
    }

    // جلب الخدمات من Firestore + تعبئة تلقائية من خرائط جوجل إن كانت القائمة قليلة أو فارغة
    private void loadServicesByCategory(String category) {
        binding.tvStatus.setText("جاري تحديث القسم...");
        (category.equals("all")
                ? db.collection("services")
                : db.collection("services").whereEqualTo("category", category))
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!favoritesOnlyMode && !category.equals(currentCategory)) return;

                    loadedServices.clear();
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        String name = doc.getString("name");
                        if (name == null || name.trim().isEmpty()) continue;
                        String cat = doc.getString("category");
                        String phone = doc.getString("phone");
                        String address = doc.getString("address");
                        Boolean isOpen = doc.getBoolean("isOpen");
                        Double lat = doc.getDouble("lat");
                        Double lng = doc.getDouble("lng");
                        LatLng pos = (lat != null && lng != null) ? new LatLng(lat, lng) : null;
                        loadedServices.add(new ServiceItem(
                                doc.getId(), name, cat, phone, address, isOpen, pos, "firestore", 0.0, ""));
                    }
                    String time = new SimpleDateFormat("h:mm a", Locale.US).format(new Date());
                    binding.tvSyncBadge.setText("متزامن • " + time);
                    applyLocalFiltersAndRender();

                    if (!favoritesOnlyMode && loadedServices.size() < 3) {
                        fetchCategoryFromGoogleMaps(category);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.tvSyncBadge.setText("خرائط جوجل + Gemini");
                    applyLocalFiltersAndRender();
                    if (!favoritesOnlyMode) {
                        fetchCategoryFromGoogleMaps(category);
                    }
                });
    }

    private void fetchCategoryFromGoogleMaps(String category) {
        if (mapsCategoryCache.containsKey(category) || pendingBrowseCategories.contains(category)) {
            return;
        }
        pendingBrowseCategories.add(category);
        if (loadedServices.isEmpty() && !showingAssistantResults) {
            binding.tvStatus.setText("جاري جلب أماكن شبرامنت من خرائط جوجل...");
        }

        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "browse_category");
            payload.put("category_hint", category);
            attachUserLocation(payload);
        } catch (JSONException e) {
            pendingBrowseCategories.remove(category);
            return;
        }

        sendBackendRequest(payload, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                pendingBrowseCategories.remove(category);
                List<ServiceItem> mapsPlaces = parsePlacesArray(json.optJSONArray("places"));
                if (!mapsPlaces.isEmpty()) {
                    mapsCategoryCache.put(category, mapsPlaces);
                    String time = new SimpleDateFormat("h:mm a", Locale.US).format(new Date());
                    binding.tvSyncBadge.setText("خرائط جوجل • " + time);
                }
                if (category.equals(currentCategory) && !favoritesOnlyMode && !showingAssistantResults) {
                    applyLocalFiltersAndRender();
                }
            }

            @Override
            public void onError(String message) {
                pendingBrowseCategories.remove(category);
                if (category.equals(currentCategory) && !favoritesOnlyMode && !showingAssistantResults
                        && loadedServices.isEmpty()) {
                    binding.tvStatus.setText("تعذر جلب القسم من خرائط جوجل — جرّب البحث أو الصوت");
                }
            }
        });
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
            Set<String> seenNames = new HashSet<>();
            for (ServiceItem item : loadedServices) {
                String key = item.name.toLowerCase(Locale.ROOT).trim();
                if (seenNames.add(key)) sourceList.add(item);
            }
            List<ServiceItem> cachedMaps = mapsCategoryCache.get(currentCategory);
            if (cachedMaps != null) {
                for (ServiceItem item : cachedMaps) {
                    String key = item.name.toLowerCase(Locale.ROOT).trim();
                    if (seenNames.add(key)) sourceList.add(item);
                }
            }
        }

        List<ServiceItem> filtered = new ArrayList<>();
        String query = currentSearchQuery.toLowerCase(Locale.ROOT);

        for (ServiceItem item : sourceList) {
            if (openNowOnly && !Boolean.TRUE.equals(item.isOpen)) continue;
            if (!showingAssistantResults && !query.isEmpty()) {
                String haystack = (item.name + " " + item.address + " " + item.phone).toLowerCase(Locale.ROOT);
                if (!haystack.contains(query)) continue;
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
            addAnimatedServiceCard(item, count * 40L);
        }

        if (count > 0) {
            if (favoritesOnlyMode) {
                binding.tvStatus.setText("المفضلة: " + count + " مكان");
            } else if (showingAssistantResults) {
                binding.tvStatus.setText("نتائج Gemini وخرائط جوجل: " + count);
            } else {
                binding.tvStatus.setText("متاح " + count + " مكان وخدمة");
            }
        } else if (favoritesOnlyMode) {
            binding.tvStatus.setText("لا توجد أماكن محفوظة في المفضلة بعد (اضغط ☆ على أي بطاقة)");
        } else if (!currentSearchQuery.isEmpty()) {
            binding.tvStatus.setText("اضغط زر البحث في الكيبورد أو اسأل بالصوت للبحث عبر Gemini وخرائط جوجل");
        } else if (openNowOnly) {
            binding.tvStatus.setText("لا توجد أماكن مؤكَّد أنها مفتوحة الآن في هذا القسم");
        } else if (!pendingBrowseCategories.contains(currentCategory)) {
            binding.tvStatus.setText("جرّب البحث بالصوت أو الكتابة عبر Gemini");
        }
    }

    private void renderMarkersOnly(List<ServiceItem> items) {
        if (googleMap == null) return;
        googleMap.clear();
        for (ServiceItem item : items) {
            if (item.position != null) {
                String snippet = item.isOpen == null
                        ? ("google_maps".equals(item.source) ? "خرائط جوجل" : "شبرامنت لايف")
                        : (item.isOpen ? "مفتوح الآن" : "مغلق حالياً");
                googleMap.addMarker(new MarkerOptions()
                        .position(item.position)
                        .title(item.name)
                        .snippet(snippet));
            }
        }
    }

    private void addAnimatedServiceCard(ServiceItem item, long delayMs) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(dp(1));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);

        String statusSuffix = item.isOpen == null
                ? ""
                : (item.isOpen ? "  ● مفتوح" : "  ○ مغلق");

        TextView tvName = new TextView(this);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvName.setLayoutParams(nameLp);
        tvName.setText(item.name + statusSuffix);
        tvName.setTextSize(15f);
        tvName.setTextColor(Boolean.FALSE.equals(item.isOpen) ? Color.GRAY : Color.parseColor("#0F6E56"));
        titleRow.addView(tvName);

        boolean isFav = favoriteIds.contains(item.id);
        MaterialButton btnFav = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnFav.setText(isFav ? "★" : "☆");
        btnFav.setTextColor(isFav ? Color.parseColor("#D97706") : Color.GRAY);
        btnFav.setMinWidth(dp(42));
        btnFav.setMinimumWidth(dp(42));
        btnFav.setPadding(0, 0, 0, 0);
        btnFav.setOnClickListener(v -> toggleFavorite(item));
        titleRow.addView(btnFav);

        row.addView(titleRow);

        StringBuilder meta = new StringBuilder();
        meta.append("google_maps".equals(item.source) ? "خرائط جوجل" : "شبرامنت لايف");
        if (item.rating > 0) {
            meta.append(" • ★ ").append(String.format(Locale.US, "%.1f", item.rating));
        }
        if (nearestSortEnabled && userLocation != null && item.position != null) {
            float meters = distanceMetersFromUser(item.position);
            if (meters < Float.MAX_VALUE) {
                meta.append(" • ").append(meters < 1000
                        ? Math.round(meters) + " م"
                        : String.format(Locale.US, "%.1f كم", meters / 1000f));
            }
        }
        if (!item.address.trim().isEmpty()) {
            meta.append("\n").append(item.address);
        }

        TextView tvMeta = new TextView(this);
        tvMeta.setText(meta.toString());
        tvMeta.setTextSize(12.5f);
        tvMeta.setTextColor(resolveThemeColor(android.R.attr.textColorSecondary, Color.GRAY));
        row.addView(tvMeta);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setPadding(0, dp(6), 0, 0);

        if (!item.phone.trim().isEmpty()) {
            MaterialButton btnCall = new MaterialButton(this);
            btnCall.setText("اتصال: " + item.phone);
            btnCall.setTextColor(Color.parseColor("#0F6E56"));
            btnCall.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E1F5EE")));
            btnCall.setCornerRadius(dp(12));
            btnCall.setElevation(0f);
            btnCall.setOnClickListener(v -> dialNumber(item.phone));
            actionsRow.addView(btnCall);
        }

        if (item.position != null || !item.mapsUrl.isEmpty()) {
            MaterialButton btnDir = new MaterialButton(this);
            LinearLayout.LayoutParams dirLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (actionsRow.getChildCount() > 0) dirLp.setMarginStart(dp(8));
            btnDir.setLayoutParams(dirLp);
            btnDir.setText("الاتجاهات");
            btnDir.setTextColor(Color.WHITE);
            btnDir.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#0F6E56")));
            btnDir.setCornerRadius(dp(12));
            btnDir.setElevation(0f);
            btnDir.setOnClickListener(v -> openDirections(item));
            actionsRow.addView(btnDir);
        }

        if (actionsRow.getChildCount() > 0) {
            row.addView(actionsRow);
        }

        card.addView(row);
        card.setOnClickListener(v -> {
            if (item.position != null) {
                binding.motionRoot.transitionToStart();
                flyCameraTo(item.position, 17f, 52f, 25f);
            } else if (!item.mapsUrl.isEmpty()) {
                openDirections(item);
            }
        });

        card.setAlpha(0f);
        card.setTranslationY(dp(16));
        binding.llServicesContainer.addView(card);
        card.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(Math.min(delayMs, 320L))
                .setDuration(280)
                .setInterpolator(new OvershootInterpolator(0.8f))
                .start();
    }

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
                obj.put("name", item.name);
                obj.put("category", item.category);
                obj.put("phone", item.phone);
                obj.put("address", item.address);
                obj.put("source", item.source);
                obj.put("rating", item.rating);
                obj.put("maps_url", item.mapsUrl);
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

    // التنبيهات العاجلة (تُقرأ من collection: city_alerts)
    private void loadCityAlert(boolean showFeedbackIfEmpty) {
        db.collection("city_alerts")
                .limit(1)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (snapshot.isEmpty()) {
                        if (showFeedbackIfEmpty) {
                            binding.tvCityAlert.setText("لا توجد تنبيهات عاجلة حالياً.");
                        } else {
                            binding.cardCityAlert.setVisibility(View.GONE);
                        }
                        return;
                    }
                    String text = snapshot.getDocuments().get(0).getString("message");
                    if (text != null && !text.trim().isEmpty()) {
                        binding.tvCityAlert.setText(text);
                        binding.cardCityAlert.setVisibility(View.VISIBLE);
                        binding.tvHighlightsSummary.setText(text);
                        binding.tvHighlightsUpdated.setText("محدّث");
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (showFeedbackIfEmpty) {
                        binding.tvCityAlert.setText("تعذر جلب التنبيهات حالياً — تحقق من الإنترنت.");
                    }
                });
    }

    // لوحة الأسعار
    private void showMarketPricesDialog() {
        db.collection("market_prices")
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (snapshot.isEmpty()) {
                        showSimpleDialog("بورصة وأسعار اليوم",
                                "لا توجد أسعار مسجلة بعد.\nأضف مستندات داخل مجموعة market_prices في Firestore بالحقول: item وprice.");
                        return;
                    }
                    StringBuilder sb = new StringBuilder();
                    for (QueryDocumentSnapshot doc : snapshot) {
                        String item = doc.getString("item");
                        String price = doc.getString("price");
                        if (item != null) {
                            sb.append("• ").append(item)
                                    .append(": ").append(price == null ? "-" : price)
                                    .append("\n");
                        }
                    }
                    String result = sb.toString().trim();
                    binding.tvHighlightsSummary.setText(result.replace("\n", " | "));
                    binding.tvHighlightsUpdated.setText("محدّث الآن");
                    showSimpleDialog("بورصة وأسعار اليوم", result);
                })
                .addOnFailureListener(e ->
                        showSimpleDialog("بورصة وأسعار اليوم", "تعذر جلب الأسعار الآن — تحقق من الإنترنت."));
    }

    // نداءات التبرع بالدم
    private void showBloodRequestsDialog() {
        db.collection("blood_requests")
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (snapshot.isEmpty()) {
                        showSimpleDialog("نداءات التبرع بالدم",
                                "لا توجد نداءات عاجلة حالياً.");
                        return;
                    }
                    StringBuilder sb = new StringBuilder();
                    for (QueryDocumentSnapshot doc : snapshot) {
                        String type = doc.getString("bloodType");
                        String hospital = doc.getString("location");
                        String phone = doc.getString("phone");
                        sb.append("• فصيلة ").append(type == null ? "غير محددة" : type)
                                .append(" — ").append(hospital == null ? "شبرامنت" : hospital)
                                .append(phone == null ? "" : "\n  للتواصل: " + phone)
                                .append("\n\n");
                    }
                    showSimpleDialog("نداءات التبرع بالدم", sb.toString().trim());
                })
                .addOnFailureListener(e ->
                        showSimpleDialog("نداءات التبرع بالدم", "تعذر جلب النداءات حالياً."));
    }

    // مواقيت الصلاة التقديرية محلياً بدون إنترنت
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

    // تسجيل نشاط جديد
    private void showAddBusinessDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(form);

        EditText etName = createInput("اسم المحل / العيادة / الحرفة");
        EditText etPhone = createInput("رقم الهاتف");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText etAddress = createInput("العنوان بالتفصيل في شبرامنت");

        String[] bizLabels = new String[CATEGORY_LABELS.length - 1];
        String[] bizKeys = new String[CATEGORY_KEYS.length - 1];
        System.arraycopy(CATEGORY_LABELS, 1, bizLabels, 0, bizLabels.length);
        System.arraycopy(CATEGORY_KEYS, 1, bizKeys, 0, bizKeys.length);

        Spinner spCategory = new Spinner(this);
        spCategory.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, bizLabels));

        form.addView(etName);
        form.addView(spCategory);
        form.addView(etPhone);
        form.addView(etAddress);

        new AlertDialog.Builder(this)
                .setTitle("تسجيل نشاط جديد")
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال للمراجعة", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    String address = etAddress.getText().toString().trim();
                    if (name.isEmpty()) {
                        toast("اكتب اسم النشاط أولاً");
                        return;
                    }
                    Map<String, Object> data = new HashMap<>();
                    data.put("name", name);
                    data.put("category", bizKeys[spCategory.getSelectedItemPosition()]);
                    data.put("phone", phone);
                    data.put("address", address);
                    data.put("status", "pending");
                    data.put("createdAt", FieldValue.serverTimestamp());
                    if (auth.getCurrentUser() != null) {
                        data.put("uid", auth.getCurrentUser().getUid());
                    }
                    Location loc = getLastKnownUserLocation();
                    if (loc != null) {
                        data.put("lat", loc.getLatitude());
                        data.put("lng", loc.getLongitude());
                    }
                    db.collection("business_requests")
                            .add(data)
                            .addOnSuccessListener(ref -> toast("تم إرسال طلبك بنجاح للمراجعة"))
                            .addOnFailureListener(e -> toast("تعذر الإرسال — تأكد من الإنترنت وصلاحيات business_requests"));
                })
                .show();
    }

    // بلاغ مواطن
    private void showCitizenReportDialog(String title) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(form);

        String[] reportTypes = {"انقطاع مياه", "انقطاع كهرباء", "مشكلة طريق", "قمامة ونظافة", "أخرى"};
        Spinner spType = new Spinner(this);
        spType.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, reportTypes));

        EditText etDetails = createInput("اكتب تفاصيل البلاغ ومكانه...");
        etDetails.setMinLines(3);

        form.addView(spType);
        form.addView(etDetails);

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إرسال البلاغ", (dialog, which) -> {
                    String details = etDetails.getText().toString().trim();
                    if (details.isEmpty()) {
                        toast("اكتب تفاصيل البلاغ أولاً");
                        return;
                    }
                    Map<String, Object> report = new HashMap<>();
                    report.put("type", reportTypes[spType.getSelectedItemPosition()]);
                    report.put("details", details);
                    report.put("createdAt", FieldValue.serverTimestamp());
                    if (auth.getCurrentUser() != null) {
                        report.put("uid", auth.getCurrentUser().getUid());
                    }
                    db.collection("city_reports")
                            .add(report)
                            .addOnSuccessListener(ref -> toast("تم استلام بلاغك بنجاح"))
                            .addOnFailureListener(e -> toast("تعذر إرسال البلاغ — تحقق من الإنترنت."));
                })
                .show();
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

    // المساعد الصوتي (Gemini + Google Maps)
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
        binding.tvStatus.setText("جاري البحث والتفكير بـ Gemini: " + cleanQuery);
        TransitionManager.beginDelayedTransition(binding.sheetCard, new AutoTransition());
        binding.cardAssistantReply.setVisibility(View.VISIBLE);
        binding.tvAssistantReply.setText("جاري سؤال Gemini والبحث على خرائط جوجل...");

        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "assistant");
            payload.put("query", cleanQuery);
            payload.put("category_hint", currentCategory);
            attachUserLocation(payload);
            if (!chatHistory.isEmpty()) {
                JSONArray histArr = new JSONArray();
                for (JSONObject msg : chatHistory) histArr.put(msg);
                payload.put("history", histArr);
            }
        } catch (JSONException e) {
            showAssistantReply("حدث خطأ أثناء تجهيز السؤال.", null);
            return;
        }

        sendBackendRequest(payload, new BackendCallback() {
            @Override
            public void onSuccess(JSONObject json) {
                String reply = json.optString("reply_ar", "مفيش نتيجة مطابقة دلوقتي.");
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
                if (!places.isEmpty()) {
                    assistantPlaces.clear();
                    assistantPlaces.addAll(places);
                    showingAssistantResults = true;
                    favoritesOnlyMode = false;
                    lastAssistantQuery = currentSearchQuery;
                    updateFeatureChipStyles();
                    applyLocalFiltersAndRender();
                }

                showAssistantReply(reply, target);
            }

            @Override
            public void onError(String message) {
                showAssistantReply(message, null);
            }
        });
    }

    private void sendBackendRequest(JSONObject payload, BackendCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user != null) {
            user.getIdToken(false)
                    .addOnSuccessListener(res -> executeBackendPost(payload, res.getToken(), callback))
                    .addOnFailureListener(e -> executeBackendPost(payload, null, callback));
            return;
        }
        // محاولة تسجيل دخول مجهول سريعاً، مع الإرسال حتى لو لم يُفعَّل Anonymous بعد
        auth.signInAnonymously()
                .addOnSuccessListener(authResult -> {
                    FirebaseUser newUser = authResult.getUser();
                    if (newUser != null) {
                        newUser.getIdToken(false)
                                .addOnSuccessListener(res -> executeBackendPost(payload, res.getToken(), callback))
                                .addOnFailureListener(e -> executeBackendPost(payload, null, callback));
                    } else {
                        executeBackendPost(payload, null, callback);
                    }
                })
                .addOnFailureListener(e -> executeBackendPost(payload, null, callback));
    }

    private void executeBackendPost(JSONObject payload, String idToken, BackendCallback callback) {
        Request.Builder reqBuilder = new Request.Builder()
                .url(BACKEND_URL)
                .post(RequestBody.create(payload.toString(), JSON));
        if (idToken != null && !idToken.isEmpty()) {
            reqBuilder.addHeader("Authorization", "Bearer " + idToken);
        }

        httpClient.newCall(reqBuilder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    callback.onError("تعذر الوصول للخادم حالياً — تحقق من الإنترنت.");
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                final boolean ok = response.isSuccessful();
                final int code = response.code();
                final String body;
                try (ResponseBody rb = response.body()) {
                    body = rb != null ? rb.string() : "{}";
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    try {
                        JSONObject json = new JSONObject(body);
                        if (!ok) {
                            String errMsg = json.optString("reply_ar", "حدث خطأ مؤقت بالخادم (" + code + ").");
                            callback.onError(errMsg);
                            return;
                        }
                        callback.onSuccess(json);
                    } catch (JSONException e) {
                        callback.onError("تعذر قراءة رد الخادم.");
                    }
                });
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
            String name = obj.optString("name", "").trim();
            if (name.isEmpty()) continue;

            String id = obj.optString("id", "gmap_" + name.hashCode());
            String category = obj.optString("category", "");
            String phone = obj.optString("phone", "");
            String address = obj.optString("address", "");
            String source = obj.optString("source", "google_maps");
            String mapsUrl = obj.optString("mapsUrl", obj.optString("maps_url", ""));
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

            out.add(new ServiceItem(id, name, category, phone, address, isOpen, pos, source, rating, mapsUrl));
        }
        return out;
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

    private void showAssistantReply(String reply, LatLng target) {
        if (isFinishing() || isDestroyed()) return;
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

    // أدوات مساعدة للموقع والواجهة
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

    private boolean isFiniteCompat(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    private int resolveThemeColor(int attrResId, int fallbackColor) {
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(attrResId, tv, true)) {
            return tv.data;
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
