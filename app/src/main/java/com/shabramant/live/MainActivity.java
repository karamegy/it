package com.shabramant.live;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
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
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.shabramant.live.databinding.ActivityMainBinding;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    // عدّل الرابط بعد نشر خادم Python (Cloud Run / Hugging Face / VPS)
    private static final String BACKEND_URL = "https://YOUR_BACKEND_DOMAIN/api/assistant";
    // إحداثيات تقريبية لمركز شبرامنت (يمكنك ضبطها بدقة على الميدان الرئيسي)
    private static final LatLng SHABRAMANT_CENTER = new LatLng(29.945, 31.186);

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private ActivityMainBinding binding;
    private GoogleMap googleMap;
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private OkHttpClient httpClient;
    private SpeechRecognizer speechRecognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean isListening = false;
    private String currentCategory = "pharmacies";

    private final ActivityResultLauncher<String> audioPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startVoiceListening();
                } else {
                    Toast.makeText(this, "صلاحية الميكروفون مطلوبة للمساعد الصوتي", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // ضبط الهوامش تلقائياً لشريط الحالة وشريط التنقل
        ViewCompat.setOnApplyWindowInsetsListener(binding.motionRoot, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.headerContainer.setPadding(
                    dp(20), sysBars.top + dp(12), dp(20), dp(8));
            binding.sheetCard.setPadding(0, 0, 0, sysBars.bottom);
            return insets;
        });

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        httpClient = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();

        ensureUidAuth();
        initMap();
        initTts();
        initFilters();
        initVoiceButton();
    }

    // مصادقة مجهولة بالـ UID فقط بدون طلب بريد أو كلمة مرور
    private void ensureUidAuth() {
        if (auth.getCurrentUser() == null) {
            auth.signInAnonymously()
                    .addOnSuccessListener(res -> loadServicesByCategory(currentCategory))
                    .addOnFailureListener(e -> binding.tvStatus.setText("وضع عدم الاتصال (بيانات محلية)"));
        } else {
            loadServicesByCategory(currentCategory);
        }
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

        // حركة طيران ثلاثية الأبعاد (3D Fly-in) نحو شبرامنت
        flyCameraTo(SHABRAMANT_CENTER, 14.8f, 45f, 15f);
        loadServicesByCategory(currentCategory);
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

    private void initFilters() {
        binding.chipGroupFilters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_pharmacies) currentCategory = "pharmacies";
            else if (id == R.id.chip_transport) currentCategory = "transport";
            else if (id == R.id.chip_market) currentCategory = "market";
            else if (id == R.id.chip_emergency) currentCategory = "emergency";

            loadServicesByCategory(currentCategory);
        });
    }

    // استعلام عند الطلب (.get()) لتوفير الباقة واستغلال ذاكرة الأوفلاين
    private void loadServicesByCategory(String category) {
        binding.tvStatus.setText("جاري تحديث القسم...");
        db.collection("services")
                .whereEqualTo("category", category)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (googleMap != null) googleMap.clear();
                    binding.llServicesContainer.removeAllViews();

                    int count = 0;
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        String name = doc.getString("name");
                        String phone = doc.getString("phone");
                        Boolean isOpen = doc.getBoolean("isOpen");
                        Double lat = doc.getDouble("lat");
                        Double lng = doc.getDouble("lng");

                        if (name == null) continue;
                        count++;
                        LatLng pos = (lat != null && lng != null) ? new LatLng(lat, lng) : null;

                        if (googleMap != null && pos != null) {
                            googleMap.addMarker(new MarkerOptions()
                                    .position(pos)
                                    .title(name)
                                    .snippet(Boolean.TRUE.equals(isOpen) ? "مفتوح الآن" : "مغلق حالياً"));
                        }

                        addAnimatedServiceCard(name, phone, Boolean.TRUE.equals(isOpen), pos, count * 60L);
                    }

                    binding.tvStatus.setText(count > 0
                            ? "متاح " + count + " خدمة في هذا القسم"
                            : "لا توجد بيانات مسجلة بعد لهذا القسم");
                })
                .addOnFailureListener(e -> binding.tvStatus.setText("تعذر التحديث — يعمل من الذاكرة المحلية"));
    }

    // إضافة بطاقات بحركة دخول ناعمة متتابعة (Staggered Animation)
    private void addAnimatedServiceCard(String name, String phone, boolean isOpen, LatLng pos, long delayMs) {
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

        TextView tvName = new TextView(this);
        tvName.setText(name + (isOpen ? "  ● مفتوح" : "  ○ مغلق"));
        tvName.setTextSize(15f);
        tvName.setTextColor(isOpen ? Color.parseColor("#0F6E56") : Color.GRAY);
        row.addView(tvName);

        if (phone != null && !phone.isEmpty()) {
            MaterialButton btnCall = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonTonalStyle);
            btnCall.setText("اتصال: " + phone);
            btnCall.setOnClickListener(v ->
                    startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone))));
            row.addView(btnCall);
        }

        card.addView(row);
        card.setOnClickListener(v -> {
            if (pos != null) {
                binding.motionRoot.transitionToStart();
                flyCameraTo(pos, 17f, 52f, 25f);
            }
        });

        card.setAlpha(0f);
        card.setTranslationY(dp(18));
        binding.llServicesContainer.addView(card);
        card.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(320)
                .setInterpolator(new OvershootInterpolator(0.8f))
                .start();
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("ar", "EG"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    res = tts.setLanguage(new Locale("ar"));
                }
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    private void initVoiceButton() {
        binding.fabVoice.setOnClickListener(v -> {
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
            Toast.makeText(this, "خدمة التعرف على الصوت غير متوفرة بالجهاز", Toast.LENGTH_SHORT).show();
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
        binding.fabVoice.setText("اسأل بالصوت");
        binding.fabVoice.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
    }

    private void sendQueryToAssistant(String spokenText) {
        binding.tvStatus.setText("سؤالك: " + spokenText);
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;

        user.getIdToken(false).addOnSuccessListener(tokenResult -> {
            String idToken = tokenResult.getToken();
            JSONObject payload = new JSONObject();
            try {
                payload.put("query", spokenText);
                payload.put("category_hint", currentCategory);
            } catch (JSONException e) {
                return;
            }

            Request request = new Request.Builder()
                    .url(BACKEND_URL)
                    .addHeader("Authorization", "Bearer " + idToken)
                    .post(RequestBody.create(payload.toString(), JSON))
                    .build();

            httpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    runOnUiThread(() -> showAssistantReply("تعذر الوصول للمساعد حالياً. يمكنك تصفح القائمة المحفوظة بدون إنترنت.", null));
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    String body = response.body() != null ? response.body().string() : "{}";
                    runOnUiThread(() -> {
                        if (!response.isSuccessful()) {
                            showAssistantReply("حدث خطأ مؤقت بالخادم، جرّب بعد قليل.", null);
                            return;
                        }
                        try {
                            JSONObject json = new JSONObject(body);
                            String reply = json.optString("reply_ar", "مفيش نتيجة مطابقة دلوقتي.");
                            LatLng target = null;
                            if (!json.isNull("lat") && !json.isNull("lng")) {
                                target = new LatLng(json.getDouble("lat"), json.getDouble("lng"));
                            }
                            showAssistantReply(reply, target);
                        } catch (JSONException e) {
                            showAssistantReply("تعذر قراءة الرد.", null);
                        }
                    });
                }
            });
        });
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (speechRecognizer != null) speechRecognizer.destroy();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
    }
}
