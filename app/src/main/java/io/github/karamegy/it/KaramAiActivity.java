package io.github.karamegy.it;

import android.Manifest;
import android.accounts.Account;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.UserRecoverableAuthException;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * شاشة القسم العاشر الكاملة: كرم AI (Karam AI) الشامل داخل تطبيق شبرامنت لايف.
 * تشغّل تجربة Karam AI الرسمية الكاملة (https://karamegy.github.io/Ai/) بنفس نهج التطبيق الأصلي:
 * - تناسق كامل للأبعاد والشاشة (Edge-to-Edge مع استهلاك الحواف ومنع تضاعف المسافات وتثبيت TextZoom=100)
 * - تسجيل دخول أصلي بمكتبة جوجل (GoogleSignInClient + GoogleAuthUtil) مع استخراج Access Token حقيقي لـ Google Workspace
 * - محرك النطق الصوتي الأصلي الكامل (window.speechSynthesis -> Google TTS + UtteranceProgressListener + Voice Barge-In)
 * - محرك التعرف الصوتي الأصلي الصامت بدون نقرات (window.SpeechRecognition -> Android SpeechRecognizer + RMS)
 * - حفظ أصلي فوري للصور والفيديوهات المولّدة مباشرة إلى معرض الجهاز (MediaStore)
 */
public final class KaramAiActivity extends AppCompatActivity {

    public static final String KARAM_AI_URL = "https://karamegy.github.io/Ai/";

    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout errorOverlay;
    private FrameLayout fullscreenContainer;
    @Nullable private View customView;
    @Nullable private WebChromeClient.CustomViewCallback customViewCallback;

    @Nullable private ValueCallback<Uri[]> filePathCallback;
    @Nullable private PermissionRequest pendingAudioPermissionRequest;

    @Nullable private GoogleSignInClient googleSignInClient;
    @Nullable private String cachedWebClientId;
    @Nullable private String pendingAuthReqId;
    @Nullable private List<String> pendingAuthScopes;
    @Nullable private String pendingConsentReqId;
    @Nullable private GoogleSignInAccount pendingConsentAccount;
    @Nullable private List<String> pendingConsentScopes;
    @Nullable private volatile String lastIssuedAccessToken;
    private final ExecutorService authExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService mediaIoExecutor = Executors.newSingleThreadExecutor();

    // محرك النطق الصوتي الأصلي (مطابق لـ NativeTTSPlugin في تطبيق Karam AI + المقاطعة الصوتية الحية)
    @Nullable private TextToSpeech nativeTts;
    private boolean ttsReady = false;
    private int ttsInitAttempts = 0;
    @Nullable private String pendingTtsText;
    @Nullable private String pendingTtsLang = "ar-EG";
    private float pendingTtsRate = 1.0f;
    private float pendingTtsPitch = 1.0f;
    @Nullable private String pendingTtsJsId;
    private boolean pendingTtsBargeIn = false;
    private long ttsSessionSeq = 0L;
    @NonNull private volatile String activeTtsPrefix = "";
    @NonNull private volatile String activeTtsFinalChunkId = "";
    @NonNull private volatile String activeTtsJsId = "";
    private volatile boolean activeTtsBargeIn = false;

    // مراقب المقاطعة الصوتية الحية (Voice Barge-In)
    private final Object bargeLock = new Object();
    private final AtomicBoolean bargeInRunning = new AtomicBoolean(false);
    @Nullable private volatile AudioRecord activeBargeRecord = null;
    @Nullable private volatile Thread activeBargeThread = null;

    // محرك التعرف الصوتي الأصلي الصامت (مع عزل الجلسات وبث مستوى الصوت وكتم نقرة البدء)
    @Nullable private SpeechRecognizer speechRecognizer;
    @Nullable private String pendingSttLang;
    private int pendingSttSessionId = 0;
    private int activeNativeSttSession = 0;
    private boolean sttListeningActive = false;
    private boolean sttNeedsRecreate = false;
    private long lastRmsEmitMs = 0L;

    // حارس كتم نقرة بدء SpeechRecognizer في أجهزة سامسونج وأندرويد (آمن ومضمون الاستعادة)
    private final Handler audioGuardHandler = new Handler(Looper.getMainLooper());
    private boolean sttMutedMusic = false;
    private boolean sttMutedNotification = false;
    private boolean sttMutedSystem = false;

    private final ActivityResultLauncher<Intent> fileChooserLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                ValueCallback<Uri[]> cb = filePathCallback;
                filePathCallback = null;
                if (cb == null) return;
                Uri[] uris = null;
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                        int count = data.getClipData().getItemCount();
                        uris = new Uri[count];
                        for (int i = 0; i < count; i++) {
                            uris[i] = data.getClipData().getItemAt(i).getUri();
                        }
                    } else if (data.getData() != null) {
                        uris = new Uri[]{data.getData()};
                    }
                }
                cb.onReceiveValue(uris);
            });

    private final ActivityResultLauncher<String> audioPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                PermissionRequest req = pendingAudioPermissionRequest;
                pendingAudioPermissionRequest = null;
                if (req != null) {
                    try {
                        if (granted) {
                            req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                        } else {
                            req.deny();
                            Toast.makeText(this, "يلزم إذن الميكروفون للمحادثة الصوتية", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Throwable ignored) {}
                }
                String sttLang = pendingSttLang;
                int sttSid = pendingSttSessionId;
                pendingSttLang = null;
                pendingSttSessionId = 0;
                if (sttLang != null) {
                    if (granted) {
                        startNativeSttInternal(sttLang, sttSid);
                    } else {
                        dispatchSttEvent("error", "not-allowed", sttSid);
                        dispatchSttEvent("end", "", sttSid);
                        Toast.makeText(this, "يلزم إذن الميكروفون للإملاء والمحادثة الصوتية", Toast.LENGTH_SHORT).show();
                    }
                }
            });

    private final ActivityResultLauncher<Intent> workspaceConsentLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                String reqId = pendingConsentReqId;
                GoogleSignInAccount account = pendingConsentAccount;
                List<String> scopes = pendingConsentScopes;
                pendingConsentReqId = null;
                pendingConsentAccount = null;
                pendingConsentScopes = null;

                if (result.getResultCode() != RESULT_OK || account == null || scopes == null || scopes.isEmpty()) {
                    resolveNativeAuth(reqId, null, "User cancelled sign-in (12501)");
                    return;
                }
                fetchOAuthAccessTokenAndResolve(reqId, account, scopes, false);
            });

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                String reqId = pendingAuthReqId;
                List<String> scopes = pendingAuthScopes;
                pendingAuthReqId = null;
                pendingAuthScopes = null;

                if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                    resolveNativeAuth(reqId, null, "User cancelled sign-in (12501)");
                    return;
                }
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    if (account == null) {
                        resolveNativeAuth(reqId, null, "لم يتم اختيار حساب جوجل.");
                        return;
                    }
                    String idToken = account.getIdToken() != null ? account.getIdToken() : "";

                    // مزامنة جلسة شبرامنت لايف أيضاً إذا لم يكن المستخدم مسجلاً بحساب جوجل بعد
                    if (!idToken.isEmpty()) {
                        try {
                            FirebaseAuth fbAuth = FirebaseAuth.getInstance();
                            FirebaseUser cur = fbAuth.getCurrentUser();
                            if (cur == null || cur.isAnonymous()) {
                                AuthCredential cred = GoogleAuthProvider.getCredential(idToken, null);
                                fbAuth.signInWithCredential(cred);
                            }
                        } catch (Throwable ignored) {}
                    }

                    // إذا كانت هناك صلاحيات Google Workspace مطلوبة، نستخرج OAuth2 Access Token الحقيقي في الخلفية
                    if (scopes != null && !scopes.isEmpty()) {
                        fetchOAuthAccessTokenAndResolve(reqId, account, scopes, true);
                        return;
                    }

                    resolveNativeAuth(reqId, buildAuthPayload(account, ""), null);
                } catch (ApiException e) {
                    int code = e.getStatusCode();
                    if (code == 12501 || code == 12502) {
                        resolveNativeAuth(reqId, null, "User cancelled sign-in (12501)");
                    } else {
                        resolveNativeAuth(reqId, null, "تعذر إتمام الدخول بحساب جوجل (رمز: " + code + ")");
                    }
                } catch (Throwable t) {
                    resolveNativeAuth(reqId, null, "تعذر إتمام تسجيل الدخول بحساب جوجل.");
                }
            });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        applySystemBarsTheme();
        initGoogleSignIn();
        ttsInitAttempts = 0;
        initNativeTts(true);

        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(Color.parseColor("#0E0F12"));

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setBackgroundColor(Color.parseColor("#0E0F12"));
        mainCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // شريط علوي رشيق ومدمج للعودة السريعة إلى شبرامنت لايف دون استقطاع مساحة كبيرة
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#0E0F12"));
        topBar.setPadding(dp(8), dp(4), dp(8), dp(4));
        topBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));

        TextView btnBack = new TextView(this);
        btnBack.setText("← شبرامنت لايف");
        btnBack.setTextColor(Color.parseColor("#E2E8F0"));
        btnBack.setTextSize(12f);
        btnBack.setTypeface(null, Typeface.BOLD);
        btnBack.setPadding(dp(8), dp(4), dp(8), dp(4));
        btnBack.setOnClickListener(v -> finish());
        topBar.addView(btnBack);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("✦ كرم AI");
        tvTitle.setTextColor(Color.parseColor("#F5D061"));
        tvTitle.setTextSize(13.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(tvTitle);

        TextView btnReload = new TextView(this);
        btnReload.setText("↻ تحديث");
        btnReload.setTextColor(Color.parseColor("#93C5FD"));
        btnReload.setTextSize(12f);
        btnReload.setTypeface(null, Typeface.BOLD);
        btnReload.setPadding(dp(8), dp(4), dp(8), dp(4));
        btnReload.setOnClickListener(v -> {
            if (errorOverlay != null) errorOverlay.setVisibility(View.GONE);
            if (webView != null) webView.reload();
        });
        topBar.addView(btnReload);
        mainCol.addView(topBar);

        // خط فاصل رقيق
        View divider = new View(this);
        divider.setBackgroundColor(Color.parseColor("#1D222B"));
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        mainCol.addView(divider);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        progressBar.setVisibility(View.VISIBLE);
        mainCol.addView(progressBar);

        FrameLayout contentWrap = new FrameLayout(this);
        contentWrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0E0F12"));
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        contentWrap.addView(webView);

        errorOverlay = buildErrorOverlay();
        errorOverlay.setVisibility(View.GONE);
        contentWrap.addView(errorOverlay);

        mainCol.addView(contentWrap);
        outer.addView(mainCol);

        // حاوية عرض الفيديوهات بملء الشاشة (YouTube & AI Video)
        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);
        fullscreenContainer.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        outer.addView(fullscreenContainer);

        setContentView(outer);

        // استهلاك حواف النظام ولوحة المفاتيح بدقة (Edge-to-Edge SDK 36) ومنع تضاعف safe-area داخل الويب
        ViewCompat.setOnApplyWindowInsetsListener(mainCol, (v, insets) -> {
            Insets sysBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(sysBars.left, sysBars.top, sysBars.right, Math.max(sysBars.bottom, ime.bottom));
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(mainCol);

        configureWebView();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (customView != null) {
                    hideFullscreenCustomView();
                    return;
                }
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                    return;
                }
                finish();
            }
        });

        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            webView.loadUrl(KARAM_AI_URL);
        }
    }

    @SuppressWarnings("deprecation")
    private void applySystemBarsTheme() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.parseColor("#0E0F12"));
        getWindow().setNavigationBarColor(Color.parseColor("#0E0F12"));
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }
    }

    private void initGoogleSignIn() {
        int webClientResId = getResources().getIdentifier(
                "default_web_client_id", "string", getPackageName());
        if (webClientResId == 0) {
            googleSignInClient = null;
            cachedWebClientId = null;
            return;
        }
        String webClientId = getString(webClientResId).trim();
        if (webClientId.isEmpty()) {
            googleSignInClient = null;
            cachedWebClientId = null;
            return;
        }
        cachedWebClientId = webClientId;
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(webClientId)
                .requestEmail()
                .requestProfile()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);
    }

    // ==================== محرك النطق الصوتي الأصلي (Google TTS + Fallback) ====================

    private void initNativeTts(boolean preferGoogle) {
        ttsReady = false;
        ttsInitAttempts++;
        if (nativeTts != null) {
            try {
                nativeTts.stop();
                nativeTts.shutdown();
            } catch (Throwable ignored) {}
            nativeTts = null;
        }
        TextToSpeech.OnInitListener listener = status -> {
            if (isFinishing() || isDestroyed()) return;
            if (status == TextToSpeech.SUCCESS && nativeTts != null) {
                try {
                    AudioAttributes attrs = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build();
                    nativeTts.setAudioAttributes(attrs);
                } catch (Throwable ignored) {}

                nativeTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {
                        String prefix = activeTtsPrefix;
                        if (utteranceId != null && !prefix.isEmpty() && utteranceId.equals(prefix + "0")) {
                            final String trackedJsId = activeTtsJsId;
                            dispatchTtsEvent("start", trackedJsId);
                            if (activeTtsBargeIn) {
                                startBargeIn(() -> {
                                    if (!trackedJsId.equals(activeTtsJsId)) return;
                                    activeTtsJsId = "";
                                    activeTtsPrefix = "";
                                    activeTtsFinalChunkId = "";
                                    activeTtsBargeIn = false;
                                    if (nativeTts != null) {
                                        try { nativeTts.stop(); } catch (Throwable ignored) {}
                                    }
                                    dispatchTtsEvent("bargein", "");
                                });
                            }
                        }
                    }

                    @Override
                    public void onDone(String utteranceId) {
                        if (utteranceId != null && utteranceId.equals(activeTtsFinalChunkId)) {
                            String doneId = activeTtsJsId;
                            activeTtsJsId = "";
                            activeTtsPrefix = "";
                            activeTtsFinalChunkId = "";
                            activeTtsBargeIn = false;
                            stopBargeIn();
                            dispatchTtsEvent("done", doneId);
                        }
                    }

                    @Override
                    @SuppressWarnings("deprecation")
                    public void onError(String utteranceId) {
                        String prefix = activeTtsPrefix;
                        if (utteranceId != null && !prefix.isEmpty() && utteranceId.startsWith(prefix)) {
                            String doneId = activeTtsJsId;
                            activeTtsJsId = "";
                            activeTtsPrefix = "";
                            activeTtsFinalChunkId = "";
                            activeTtsBargeIn = false;
                            stopBargeIn();
                            dispatchTtsEvent("done", doneId);
                        }
                    }

                    @Override
                    public void onError(String utteranceId, int errorCode) {
                        onError(utteranceId);
                    }
                });

                int langRes = applyTtsLanguage(pendingTtsLang);
                if ((langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED)
                        && ttsInitAttempts < 2) {
                    initNativeTts(false);
                    return;
                }

                ttsReady = true;
                if (!TextUtils.isEmpty(pendingTtsText)) {
                    String toSpeak = pendingTtsText;
                    String lang = pendingTtsLang;
                    float rate = pendingTtsRate;
                    float pitch = pendingTtsPitch;
                    String jsId = pendingTtsJsId;
                    boolean bargeIn = pendingTtsBargeIn;
                    pendingTtsText = null;
                    pendingTtsJsId = null;
                    pendingTtsBargeIn = false;
                    speakNativeInternal(toSpeak, lang, rate, pitch, jsId, bargeIn);
                }
            } else if (ttsInitAttempts < 2) {
                initNativeTts(false);
            } else {
                pendingTtsText = null;
                pendingTtsBargeIn = false;
                String failedJsId = pendingTtsJsId;
                pendingTtsJsId = null;
                stopBargeIn();
                if (failedJsId != null) {
                    dispatchTtsEvent("done", failedJsId);
                }
            }
        };
        try {
            if (preferGoogle) {
                nativeTts = new TextToSpeech(this, listener, "com.google.android.tts");
            } else {
                nativeTts = new TextToSpeech(this, listener);
            }
        } catch (Throwable t) {
            if (preferGoogle && ttsInitAttempts < 2) {
                initNativeTts(false);
            } else {
                pendingTtsText = null;
                pendingTtsBargeIn = false;
                String failedJsId = pendingTtsJsId;
                pendingTtsJsId = null;
                stopBargeIn();
                if (failedJsId != null) {
                    dispatchTtsEvent("done", failedJsId);
                }
            }
        }
    }

    private int applyTtsLanguage(@Nullable String lang) {
        if (nativeTts == null) return TextToSpeech.LANG_NOT_SUPPORTED;
        Locale locale;
        if (!TextUtils.isEmpty(lang)) {
            String[] parts = lang.split("[-_]");
            locale = parts.length >= 2 ? new Locale(parts[0], parts[1]) : new Locale(parts[0]);
        } else {
            locale = new Locale("ar", "EG");
        }
        int res = nativeTts.setLanguage(locale);
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            res = nativeTts.setLanguage(new Locale("ar"));
        }
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            res = nativeTts.setLanguage(Locale.US);
        }
        return res;
    }

    @SuppressWarnings("deprecation")
    private void speakNativeInternal(@NonNull String rawText, @Nullable String lang,
                                     float rate, float pitch, @Nullable String jsId, boolean enableBargeIn) {
        if (nativeTts == null || !ttsReady || isFinishing() || isDestroyed()) {
            pendingTtsText = rawText;
            pendingTtsLang = TextUtils.isEmpty(lang) ? "ar-EG" : lang;
            pendingTtsRate = rate;
            pendingTtsPitch = pitch;
            pendingTtsJsId = jsId;
            pendingTtsBargeIn = enableBargeIn;
            if (nativeTts == null) {
                ttsInitAttempts = 0;
                initNativeTts(true);
            }
            return;
        }
        stopBargeIn();
        restoreSttMutedStreams();
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            }
        } catch (Throwable ignored) {}

        String cleanText = rawText.replaceAll("[*#`_~]", " ").trim();
        if (cleanText.isEmpty()) {
            dispatchTtsEvent("done", jsId);
            return;
        }

        try {
            applyTtsLanguage(lang);
            float safeRate = (Float.isNaN(rate) || Float.isInfinite(rate) || rate <= 0f) ? 1.0f : rate;
            float safePitch = (Float.isNaN(pitch) || Float.isInfinite(pitch) || pitch <= 0f) ? 1.0f : pitch;
            nativeTts.setSpeechRate(Math.max(0.5f, Math.min(2.0f, safeRate)));
            nativeTts.setPitch(Math.max(0.5f, Math.min(2.0f, safePitch)));

            int maxLen = 3500;
            List<String> chunks = new ArrayList<>();
            int idx = 0;
            while (idx < cleanText.length()) {
                int end = Math.min(idx + maxLen, cleanText.length());
                if (end < cleanText.length()) {
                    int lastSpace = cleanText.lastIndexOf(' ', end);
                    if (lastSpace > idx) end = lastSpace;
                }
                String piece = cleanText.substring(idx, end).trim();
                if (!piece.isEmpty()) chunks.add(piece);
                idx = end;
            }
            if (chunks.isEmpty()) {
                dispatchTtsEvent("done", jsId);
                return;
            }

            String prefix = "karam_tts_" + (++ttsSessionSeq) + "_";
            activeTtsJsId = jsId != null ? jsId : "";
            activeTtsPrefix = prefix;
            activeTtsFinalChunkId = prefix + (chunks.size() - 1);
            activeTtsBargeIn = enableBargeIn;
            for (int i = 0; i < chunks.size(); i++) {
                int queueMode = (i == 0) ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
                String uId = prefix + i;
                Bundle params = new Bundle();
                params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);
                int res = nativeTts.speak(chunks.get(i), queueMode, params, uId);
                if (res == TextToSpeech.ERROR) {
                    activeTtsJsId = "";
                    activeTtsPrefix = "";
                    activeTtsFinalChunkId = "";
                    activeTtsBargeIn = false;
                    stopBargeIn();
                    dispatchTtsEvent("done", jsId);
                    return;
                }
            }
        } catch (Throwable t) {
            activeTtsBargeIn = false;
            stopBargeIn();
            dispatchTtsEvent("done", jsId);
        }
    }

    private void startBargeIn(@NonNull Runnable onUserSpeech) {
        if (isFinishing() || isDestroyed()) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        stopBargeIn();
        synchronized (bargeLock) {
            bargeInRunning.set(true);
            Thread t = new Thread(() -> {
                AudioRecord recorder = null;
                AcousticEchoCanceler aec = null;
                NoiseSuppressor ns = null;
                boolean triggered = false;
                try {
                    int sampleRate = 16000;
                    int minBuf = AudioRecord.getMinBufferSize(
                            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    if (minBuf <= 0) return;
                    int bufBytes = Math.max(minBuf * 2, 4096);
                    recorder = new AudioRecord(
                            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                            sampleRate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            bufBytes
                    );
                    if (recorder.getState() != AudioRecord.STATE_INITIALIZED) return;
                    activeBargeRecord = recorder;
                    int sessionId = recorder.getAudioSessionId();
                    if (AcousticEchoCanceler.isAvailable()) {
                        try {
                            aec = AcousticEchoCanceler.create(sessionId);
                            if (aec != null) aec.setEnabled(true);
                        } catch (Throwable ignored) {}
                    }
                    if (NoiseSuppressor.isAvailable()) {
                        try {
                            ns = NoiseSuppressor.create(sessionId);
                            if (ns != null) ns.setEnabled(true);
                        } catch (Throwable ignored) {}
                    }
                    recorder.startRecording();

                    short[] pcm = new short[960];
                    long startedAt = SystemClock.uptimeMillis();
                    double echoFloor = 1200.0;
                    int speechHits = 0;

                    while (bargeInRunning.get()) {
                        int read = recorder.read(pcm, 0, pcm.length);
                        if (read <= 0) break;
                        double sumSq = 0.0;
                        for (int i = 0; i < read; i++) {
                            double s = pcm[i];
                            sumSq += s * s;
                        }
                        double rms = Math.sqrt(sumSq / read);
                        long elapsed = SystemClock.uptimeMillis() - startedAt;

                        if (elapsed < 550L) {
                            if (rms > echoFloor) {
                                echoFloor = echoFloor * 0.45 + rms * 0.55;
                            }
                            speechHits = 0;
                            continue;
                        }

                        double threshold = Math.max(2500.0, echoFloor * 1.95);
                        if (rms >= threshold) {
                            speechHits++;
                            if (speechHits >= 4) {
                                triggered = true;
                                bargeInRunning.set(false);
                                break;
                            }
                        } else {
                            speechHits = 0;
                            if (rms < threshold * 0.72) {
                                echoFloor = echoFloor * 0.94 + rms * 0.06;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    bargeInRunning.set(false);
                    if (ns != null) { try { ns.release(); } catch (Throwable ignored) {} }
                    if (aec != null) { try { aec.release(); } catch (Throwable ignored) {} }
                    if (recorder != null) {
                        try { recorder.stop(); } catch (Throwable ignored) {}
                        try { recorder.release(); } catch (Throwable ignored) {}
                    }
                    synchronized (bargeLock) {
                        if (activeBargeRecord == recorder) activeBargeRecord = null;
                        if (activeBargeThread == Thread.currentThread()) activeBargeThread = null;
                    }
                }
                if (triggered && !isFinishing() && !isDestroyed()) {
                    audioGuardHandler.post(onUserSpeech);
                }
            }, "ShabramantBargeIn");
            t.setDaemon(true);
            activeBargeThread = t;
            t.start();
        }
    }

    private void stopBargeIn() {
        Thread toJoin;
        AudioRecord recToStop;
        synchronized (bargeLock) {
            bargeInRunning.set(false);
            recToStop = activeBargeRecord;
            toJoin = activeBargeThread;
        }
        if (recToStop != null) {
            try { recToStop.stop(); } catch (Throwable ignored) {}
        }
        if (toJoin != null && toJoin != Thread.currentThread()) {
            try { toJoin.join(140L); } catch (InterruptedException ignored) {}
        }
    }

    private void dispatchTtsEvent(@NonNull String type, @Nullable String jsId) {
        if (webView == null || isFinishing() || isDestroyed()) return;
        runOnUiThread(() -> {
            if (webView == null || isFinishing() || isDestroyed()) return;
            String call = "if(window.__shabramantTtsEvent){window.__shabramantTtsEvent("
                    + JSONObject.quote(type) + "," + JSONObject.quote(jsId == null ? "" : jsId) + ");}";
            try {
                webView.evaluateJavascript(call, null);
            } catch (Throwable ignored) {}
        });
    }

    // ==================== حارس كتم نقرة بدء SpeechRecognizer (آمن لسامسونج وأندرويد) ====================

    private synchronized void muteSttStartBeep() {
        audioGuardHandler.removeCallbacksAndMessages(null);
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            if (!sttMutedMusic && !am.isStreamMute(AudioManager.STREAM_MUSIC)) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
                sttMutedMusic = true;
            }
        } catch (Throwable ignored) {}
        try {
            if (!sttMutedNotification && !am.isStreamMute(AudioManager.STREAM_NOTIFICATION)) {
                am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0);
                sttMutedNotification = true;
            }
        } catch (Throwable ignored) {}
        try {
            if (!sttMutedSystem && !am.isStreamMute(AudioManager.STREAM_SYSTEM)) {
                am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
                sttMutedSystem = true;
            }
        } catch (Throwable ignored) {}
        audioGuardHandler.postDelayed(this::restoreSttMutedStreams, 700L);
    }

    private synchronized void scheduleRestoreSttBeep(long delayMs) {
        if (!sttMutedMusic && !sttMutedNotification && !sttMutedSystem) return;
        audioGuardHandler.removeCallbacksAndMessages(null);
        audioGuardHandler.postDelayed(this::restoreSttMutedStreams, Math.max(0L, delayMs));
    }

    private synchronized void restoreSttMutedStreams() {
        audioGuardHandler.removeCallbacksAndMessages(null);
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            sttMutedMusic = false;
            sttMutedNotification = false;
            sttMutedSystem = false;
            return;
        }
        if (sttMutedMusic) {
            try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0); } catch (Throwable ignored) {}
            sttMutedMusic = false;
        }
        if (sttMutedNotification) {
            try { am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0); } catch (Throwable ignored) {}
            sttMutedNotification = false;
        }
        if (sttMutedSystem) {
            try { am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0); } catch (Throwable ignored) {}
            sttMutedSystem = false;
        }
    }

    // ==================== محرك التعرف الصوتي الأصلي الصامت (SpeechRecognizer + RMS) ====================

    private void startNativeStt(@Nullable String lang, int clientSessionId) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            String effectiveLang = TextUtils.isEmpty(lang) ? "ar-EG" : lang;
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                pendingSttLang = effectiveLang;
                pendingSttSessionId = clientSessionId;
                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO);
                return;
            }
            startNativeSttInternal(effectiveLang, clientSessionId);
        });
    }

    private void startNativeSttInternal(@NonNull String lang, int reqSessionId) {
        stopBargeIn();
        final int nativeSession = ++activeNativeSttSession;
        final int clientSid = reqSessionId > 0 ? reqSessionId : nativeSession;
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                dispatchSttEvent("error", "service-not-allowed", clientSid);
                dispatchSttEvent("end", "", clientSid);
                return;
            }
            if (speechRecognizer != null && (sttNeedsRecreate || sttListeningActive)) {
                try { speechRecognizer.cancel(); } catch (Throwable ignored) {}
                try { speechRecognizer.destroy(); } catch (Throwable ignored) {}
                speechRecognizer = null;
            }
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            }
            sttNeedsRecreate = false;
            sttListeningActive = true;
            lastRmsEmitMs = 0L;

            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    if (nativeSession != activeNativeSttSession) return;
                    scheduleRestoreSttBeep(240L);
                    dispatchSttEvent("start", "", clientSid);
                }

                @Override
                public void onBeginningOfSpeech() {
                    if (nativeSession != activeNativeSttSession) return;
                    restoreSttMutedStreams();
                }

                @Override
                public void onRmsChanged(float rmsdB) {
                    if (nativeSession != activeNativeSttSession) return;
                    long now = SystemClock.uptimeMillis();
                    if (now - lastRmsEmitMs < 75L) return;
                    lastRmsEmitMs = now;
                    float norm = (rmsdB + 2.0f) / 12.0f;
                    if (norm < 0f) norm = 0f;
                    if (norm > 1f) norm = 1f;
                    String levelStr = String.format(Locale.US, "%.2f", norm);
                    dispatchSttEvent("rms", levelStr, clientSid);
                }

                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}

                @Override
                public void onError(int error) {
                    if (nativeSession != activeNativeSttSession) return;
                    sttListeningActive = false;
                    restoreSttMutedStreams();

                    String errName = "no-speech";
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        errName = "not-allowed";
                    } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                        errName = "network";
                    } else if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        errName = "aborted";
                        sttNeedsRecreate = true;
                    } else if (error == SpeechRecognizer.ERROR_AUDIO) {
                        errName = "audio-capture";
                        sttNeedsRecreate = true;
                    }
                    dispatchSttEvent("error", errName, clientSid);
                    dispatchSttEvent("end", "", clientSid);
                }

                @Override
                public void onResults(Bundle results) {
                    if (nativeSession != activeNativeSttSession) return;
                    sttListeningActive = false;
                    restoreSttMutedStreams();

                    ArrayList<String> matches = results != null
                            ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                    if (matches != null && !matches.isEmpty()) {
                        dispatchSttEvent("result", matches.get(0), clientSid);
                    }
                    dispatchSttEvent("end", "", clientSid);
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    if (nativeSession != activeNativeSttSession) return;
                    ArrayList<String> partial = partialResults != null
                            ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                    if (partial != null && !partial.isEmpty()) {
                        dispatchSttEvent("partial", partial.get(0), clientSid);
                    }
                }

                @Override public void onEvent(int eventType, Bundle params) {}
            });

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 8000L);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2600L);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);

            muteSttStartBeep();
            speechRecognizer.startListening(intent);
        } catch (Throwable t) {
            sttListeningActive = false;
            sttNeedsRecreate = true;
            restoreSttMutedStreams();
            dispatchSttEvent("error", "audio-capture", clientSid);
            dispatchSttEvent("end", "", clientSid);
        }
    }

    private void dispatchSttEvent(@NonNull String type, @Nullable String text, int sessionId) {
        if (webView == null || isFinishing() || isDestroyed()) return;
        runOnUiThread(() -> {
            if (webView == null || isFinishing() || isDestroyed()) return;
            String call = "if(window.__shabramantSttEvent){window.__shabramantSttEvent("
                    + JSONObject.quote(type) + "," + JSONObject.quote(text == null ? "" : text)
                    + "," + sessionId + ");}";
            try {
                webView.evaluateJavascript(call, null);
            } catch (Throwable ignored) {}
        });
    }

    // ==================== الحفظ الأصلي الفوري للصور والفيديوهات المولّدة (MediaStore) ====================

    private String sanitizeDownloadFileName(@Nullable String rawName, @NonNull String mimeType) {
        String name = rawName == null ? "" : rawName.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|]+", "_");
        if (name.isEmpty()) {
            String ext = mimeType.startsWith("video/") ? ".mp4" : (mimeType.startsWith("image/") ? ".jpg" : ".bin");
            name = "karam-ai-" + System.currentTimeMillis() + ext;
        }
        return name;
    }

    private String inferMimeType(@Nullable String providedMime, @NonNull String fileName) {
        if (!TextUtils.isEmpty(providedMime) && providedMime.contains("/")
                && !"application/octet-stream".equalsIgnoreCase(providedMime.trim())) {
            return providedMime.trim();
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        return "image/jpeg";
    }

    @NonNull
    private String saveMediaBytesToDevice(@NonNull byte[] data, @NonNull String fileName, @NonNull String mimeType) throws Exception {
        if (data.length == 0) {
            throw new IllegalArgumentException("الملف فارغ ولا يمكن حفظه");
        }
        boolean isImage = mimeType.startsWith("image/");
        boolean isVideo = mimeType.startsWith("video/");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);

            Uri collection;
            String relPath;
            if (isImage) {
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                relPath = Environment.DIRECTORY_PICTURES + "/Karam AI";
            } else if (isVideo) {
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                relPath = Environment.DIRECTORY_MOVIES + "/Karam AI";
            } else {
                collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                relPath = Environment.DIRECTORY_DOWNLOADS + "/Karam AI";
            }
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, relPath);

            Uri insertedUri = resolver.insert(collection, values);
            if (insertedUri == null) {
                throw new IllegalStateException("تعذر إنشاء الملف في معرض الجهاز");
            }
            try (OutputStream out = resolver.openOutputStream(insertedUri)) {
                if (out == null) throw new IllegalStateException("تعذر فتح مسار الحفظ");
                out.write(data);
                out.flush();
            } catch (Exception writeErr) {
                try { resolver.delete(insertedUri, null, null); } catch (Throwable ignored) {}
                throw writeErr;
            }
            ContentValues doneValues = new ContentValues();
            doneValues.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(insertedUri, doneValues, null, null);
            return insertedUri.toString();
        }

        // أندرويد 7–9 (API 24–28): حفظ آمن في مجلد التطبيق الخارجي بدون الحاجة لأذونات تخزين إضافية
        String dirType = isImage ? Environment.DIRECTORY_PICTURES
                : (isVideo ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_DOWNLOADS);
        File baseDir = getExternalFilesDir(dirType);
        if (baseDir == null) baseDir = getFilesDir();
        File targetDir = new File(baseDir, "Karam AI");
        if (!targetDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            targetDir.mkdirs();
        }
        File outFile = new File(targetDir, fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(data);
            fos.flush();
        }
        try {
            MediaScannerConnection.scanFile(
                    getApplicationContext(),
                    new String[]{outFile.getAbsolutePath()},
                    new String[]{mimeType},
                    null
            );
        } catch (Throwable ignored) {}
        return Uri.fromFile(outFile).toString();
    }

    private void saveBase64MediaAsync(@Nullable String reqId, @Nullable String fileName,
                                      @Nullable String mimeType, @Nullable String base64Payload) {
        mediaIoExecutor.execute(() -> {
            if (isFinishing() || isDestroyed()) {
                resolveNativeMediaSave(reqId, null, "Activity closed");
                return;
            }
            try {
                if (TextUtils.isEmpty(base64Payload)) {
                    throw new IllegalArgumentException("لا توجد بيانات صالحة للحفظ");
                }
                String cleanB64 = base64Payload.trim();
                String detectedMime = mimeType;
                int commaIdx = cleanB64.indexOf(',');
                if (cleanB64.startsWith("data:") && commaIdx > 0) {
                    String header = cleanB64.substring(5, commaIdx);
                    int semiIdx = header.indexOf(';');
                    if (semiIdx > 0) {
                        detectedMime = header.substring(0, semiIdx);
                    }
                    cleanB64 = cleanB64.substring(commaIdx + 1);
                }
                String finalMime = inferMimeType(detectedMime, fileName == null ? "" : fileName);
                String safeName = sanitizeDownloadFileName(fileName, finalMime);
                byte[] bytes = Base64.decode(cleanB64, Base64.DEFAULT);
                String savedUri = saveMediaBytesToDevice(bytes, safeName, finalMime);

                String toastMsg = finalMime.startsWith("video/")
                        ? "تم حفظ الفيديو في المعرض بنجاح ✓"
                        : (finalMime.startsWith("image/") ? "تم حفظ الصورة في المعرض بنجاح ✓" : "تم حفظ الملف بنجاح ✓");
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(KaramAiActivity.this, toastMsg, Toast.LENGTH_LONG).show();
                    }
                });
                resolveNativeMediaSave(reqId, savedUri, null);
            } catch (Throwable t) {
                String msg = t.getMessage() != null ? t.getMessage() : "تعذر حفظ الملف على الجهاز";
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(KaramAiActivity.this, "تعذر الحفظ: " + msg, Toast.LENGTH_LONG).show();
                    }
                });
                resolveNativeMediaSave(reqId, null, msg);
            }
        });
    }

    private void saveRemoteMediaAsync(@Nullable String reqId, @Nullable String remoteUrl,
                                      @Nullable String fileName, @Nullable String mimeType) {
        mediaIoExecutor.execute(() -> {
            if (isFinishing() || isDestroyed()) {
                resolveNativeMediaSave(reqId, null, "Activity closed");
                return;
            }
            HttpURLConnection conn = null;
            try {
                if (TextUtils.isEmpty(remoteUrl) || (!URLUtil.isHttpsUrl(remoteUrl) && !URLUtil.isHttpUrl(remoteUrl))) {
                    throw new IllegalArgumentException("رابط التحميل غير صالح");
                }
                URL urlObj = new URL(remoteUrl);
                conn = (HttpURLConnection) urlObj.openConnection();
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(45000);
                conn.setInstanceFollowRedirects(true);
                int status = conn.getResponseCode();
                if (status < 200 || status >= 300) {
                    throw new IllegalStateException("تعذر تنزيل الملف من الخادم (" + status + ")");
                }
                String contentType = conn.getContentType();
                if (contentType != null && contentType.contains(";")) {
                    contentType = contentType.substring(0, contentType.indexOf(';')).trim();
                }
                String finalMime = inferMimeType(!TextUtils.isEmpty(contentType) ? contentType : mimeType,
                        fileName == null ? "" : fileName);
                String safeName = sanitizeDownloadFileName(fileName, finalMime);

                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                try (InputStream in = conn.getInputStream()) {
                    byte[] buf = new byte[16384];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        baos.write(buf, 0, read);
                        if (baos.size() > 35 * 1024 * 1024) {
                            throw new IllegalStateException("حجم الملف أكبر من الحد المسموح");
                        }
                    }
                }
                String savedUri = saveMediaBytesToDevice(baos.toByteArray(), safeName, finalMime);
                String toastMsg = finalMime.startsWith("video/")
                        ? "تم حفظ الفيديو في المعرض بنجاح ✓"
                        : (finalMime.startsWith("image/") ? "تم حفظ الصورة في المعرض بنجاح ✓" : "تم حفظ الملف بنجاح ✓");
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(KaramAiActivity.this, toastMsg, Toast.LENGTH_LONG).show();
                    }
                });
                resolveNativeMediaSave(reqId, savedUri, null);
            } catch (Throwable t) {
                String msg = t.getMessage() != null ? t.getMessage() : "تعذر تنزيل الملف";
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(KaramAiActivity.this, "تعذر الحفظ: " + msg, Toast.LENGTH_LONG).show();
                    }
                });
                resolveNativeMediaSave(reqId, null, msg);
            } finally {
                if (conn != null) {
                    try { conn.disconnect(); } catch (Throwable ignored) {}
                }
            }
        });
    }

    private void resolveNativeMediaSave(@Nullable String reqId, @Nullable String savedUri, @Nullable String errorMsg) {
        if (TextUtils.isEmpty(reqId) || webView == null) return;
        runOnUiThread(() -> {
            if (webView == null || isFinishing() || isDestroyed()) return;
            String jsReqId = JSONObject.quote(reqId);
            String jsUri = savedUri != null ? JSONObject.quote(savedUri) : "null";
            String jsErr = errorMsg != null ? JSONObject.quote(errorMsg) : "null";
            String call = "if(window.__shabramantResolveMedia){window.__shabramantResolveMedia("
                    + jsReqId + "," + jsUri + "," + jsErr + ");}";
            try {
                webView.evaluateJavascript(call, null);
            } catch (Throwable ignored) {}
        });
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        // تثبيت التناسب 1:1 بدقة لمنع تضخم الخطوط أو تشوه الأبعاد على الشاشات المختلفة
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setAllowContentAccess(true);
        s.setAllowFileAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setGeolocationEnabled(true);

        webView.addJavascriptInterface(new KaramNativeBridge(), "ShabramantKaramNative");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                injectNativeBridgeAndLayoutFix(view);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) return false;
                // السماح للـ iframes المدمجة (مثل YouTube و Google Maps Embed) بالعمل داخل الصفحة
                if (!request.isForMainFrame()) {
                    return false;
                }
                return handleMainFrameNavigation(request.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                injectNativeBridgeAndLayoutFix(view);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request != null && request.isForMainFrame() && errorOverlay != null) {
                    errorOverlay.setVisibility(View.VISIBLE);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress >= 10) {
                    injectNativeBridgeAndLayoutFix(view);
                }
                if (progressBar == null) return;
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                fullscreenContainer.removeAllViews();
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
            }

            @Override
            public void onHideCustomView() {
                hideFullscreenCustomView();
            }

            @Override
            public boolean onShowFileChooser(WebView webView,
                                             ValueCallback<Uri[]> filePathCallbackArg,
                                             FileChooserParams fileChooserParams) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = filePathCallbackArg;
                try {
                    Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    String[] accepts = fileChooserParams != null ? fileChooserParams.getAcceptTypes() : null;
                    String singleMime = (accepts != null && accepts.length == 1 && accepts[0] != null)
                            ? accepts[0].trim() : "";
                    if (!singleMime.isEmpty() && singleMime.contains("/")
                            && !singleMime.contains(",") && !singleMime.contains(" ")) {
                        pick.setType(singleMime);
                    } else {
                        pick.setType("*/*");
                        pick.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                                "image/*", "video/*", "text/*", "application/pdf", "application/json"
                        });
                    }
                    fileChooserLauncher.launch(Intent.createChooser(pick, "اختر ملفاً أو صورة أو فيديو لـ كرم AI"));
                    return true;
                } catch (Throwable t) {
                    filePathCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                if (request == null) return;
                runOnUiThread(() -> {
                    String[] resources = request.getResources();
                    List<String> audioOnly = new ArrayList<>();
                    if (resources != null) {
                        for (String r : resources) {
                            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                                audioOnly.add(r);
                            }
                        }
                    }
                    if (audioOnly.isEmpty()) {
                        try { request.deny(); } catch (Throwable ignored) {}
                        return;
                    }
                    if (ContextCompat.checkSelfPermission(KaramAiActivity.this, Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED) {
                        try {
                            request.grant(audioOnly.toArray(new String[0]));
                        } catch (Throwable ignored) {}
                    } else {
                        if (pendingAudioPermissionRequest != null) {
                            try { pendingAudioPermissionRequest.deny(); } catch (Throwable ignored) {}
                        }
                        pendingAudioPermissionRequest = request;
                        audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO);
                    }
                });
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                boolean allowedOrigin = false;
                if (origin != null) {
                    Uri parsed = Uri.parse(origin);
                    allowedOrigin = "https".equalsIgnoreCase(parsed.getScheme())
                            && "karamegy.github.io".equalsIgnoreCase(parsed.getHost());
                }
                boolean hasLoc = ContextCompat.checkSelfPermission(KaramAiActivity.this, Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED
                        || ContextCompat.checkSelfPermission(KaramAiActivity.this, Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
                callback.invoke(origin, allowedOrigin && hasLoc, false);
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimetype, long contentLength) {
                if (url == null || url.trim().isEmpty()) return;
                if (URLUtil.isHttpsUrl(url) || URLUtil.isHttpUrl(url)) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (Throwable ignored) {}
                }
            }
        });
    }

    private boolean isSafeExternalScheme(@Nullable String scheme) {
        if (scheme == null) return false;
        String s = scheme.toLowerCase(Locale.ROOT);
        return "https".equals(s) || "http".equals(s)
                || "tel".equals(s) || "mailto".equals(s)
                || "whatsapp".equals(s) || "geo".equals(s);
    }

    private boolean handleMainFrameNavigation(@NonNull Uri uri) {
        String url = uri.toString();
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath() == null ? "" : uri.getPath();

        // 1) صفحات كرم AI الرسمية تبقى داخل الـ WebView
        if ("https".equals(scheme) && "karamegy.github.io".equals(host)
                && (path.startsWith("/Ai") || path.startsWith("/ai"))) {
            return false;
        }

        // 2) منع فتح المتصفح الخارجي عند محاولة OAuth / Firebase Auth وتشغيل مكتبة جوجل الأصلية بدلاً منه
        if ("https".equals(scheme) && (host.equals("accounts.google.com")
                || (host.endsWith(".firebaseapp.com") && path.contains("/__/auth")))) {
            launchNativeGoogleSignIn("redirect_fallback_" + System.currentTimeMillis(), "");
            return true;
        }

        // 3) روابط intent:// (مع تعقيم صارم ضد ثغرة Intent Redirection لمتجر Google Play)
        if ("intent".equals(scheme)) {
            try {
                Intent intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                intent.setComponent(null);
                intent.setSelector(null);
                String fallbackUrl = intent.getStringExtra("browser_fallback_url");
                Uri dataUri = intent.getData();
                if (dataUri != null && isSafeExternalScheme(dataUri.getScheme())) {
                    try {
                        startActivity(intent);
                        return true;
                    } catch (ActivityNotFoundException ignored) {}
                }
                if (!TextUtils.isEmpty(fallbackUrl)
                        && (URLUtil.isHttpsUrl(fallbackUrl) || URLUtil.isHttpUrl(fallbackUrl))) {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)));
                } else if (dataUri != null && isSafeExternalScheme(dataUri.getScheme())) {
                    startActivity(new Intent(Intent.ACTION_VIEW, dataUri));
                }
            } catch (URISyntaxException | ActivityNotFoundException ignored) {}
            return true;
        }

        // 4) الروابط الخارجية الآمنة (روابط بحث ويب، خرائط، واتساب، اتصال، بريد)
        if (isSafeExternalScheme(scheme)) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (ActivityNotFoundException ignored) {
                Toast.makeText(KaramAiActivity.this, "تعذر فتح الرابط الخارجي", Toast.LENGTH_SHORT).show();
            }
            return true;
        }

        // حظر أي مخططات غير آمنة مثل file:// أو javascript:
        return true;
    }

    /**
     * يحقن جسر Capacitor الأصلي + Web Speech API الكامل (window.speechSynthesis للنطق + window.SpeechRecognition للميكروفون)
     * + إصلاح تناسق الشاشة قبل وبعد تحميل app.js و ai-engine.js ليعمل الصوت والميكروفون وتسجيل الدخول 100% مثل تطبيق Karam AI.
     */
    private void injectNativeBridgeAndLayoutFix(@Nullable WebView view) {
        if (view == null) return;
        String js = "(function(){"
                + "try{"
                // 1) تنسيق دقيق للشاشة بدون فراغ علوي مضاعف أو أشرطة تمرير جانبية
                + "if(document.head && !document.getElementById('shabramant-karam-fit')){"
                + "  var st=document.createElement('style');"
                + "  st.id='shabramant-karam-fit';"
                + "  st.textContent=':root{--safe-top:0px!important;--safe-bottom:0px!important;--safe-left:0px!important;--safe-right:0px!important;}'"
                + "    +'html,body{width:100%!important;max-width:100%!important;height:100%!important;max-height:100%!important;padding-top:0!important;padding-bottom:0!important;overflow-x:hidden!important;}'"
                + "    +'.app-container{height:100%!important;width:100%!important;max-width:100%!important;}'"
                + "    +'.sidebar{padding-top:14px!important;padding-bottom:18px!important;}'"
                + "    +'::-webkit-scrollbar{width:0px!important;height:0px!important;display:none!important;}';"
                + "  document.head.appendChild(st);"
                + "  try{document.documentElement.style.setProperty('--app-height',window.innerHeight+'px');window.dispatchEvent(new Event('resize'));}catch(e){}"
                + "}"
                // 2) جسر الصوت الأصلي (window.speechSynthesis) والتعرف الصوتي (window.SpeechRecognition) و Capacitor
                + "if(!window.__shabramantKaramBridgeReady){"
                + "  window.__shabramantKaramBridgeReady=true;"
                + "  window.__shabramantAuthPending={};"
                + "  var NATIVE_USER_KEY='shabramant_karam_native_user';"
                + "  var OWNER_EMAIL='haretg@gmail.com';"
                // --- SpeechSynthesis Polyfill (Android WebView لا يدعمه افتراضياً) ---
                + "  var activeUtt=null;"
                + "  var activeUttId='';"
                + "  var uttCounter=0;"
                + "  var NativeUtt=function(text){"
                + "    this.text=text||'';this.lang='ar-EG';this.rate=1.0;this.pitch=1.0;this.volume=1.0;"
                + "    this.voice=null;this.onstart=null;this.onend=null;this.onerror=null;"
                + "  };"
                + "  try{Object.defineProperty(window,'SpeechSynthesisUtterance',{value:NativeUtt,writable:true,configurable:true});}"
                + "  catch(e){window.SpeechSynthesisUtterance=NativeUtt;}"
                + "  var synthObj={"
                + "    speaking:false,paused:false,pending:false,onvoiceschanged:null,"
                + "    getVoices:function(){return [{name:'Arabic Egypt (Google)',lang:'ar-EG',default:true,localService:true,voiceURI:'ar-EG'}];},"
                + "    speak:function(u){"
                + "      var txt=(typeof u==='string')?u:(u&&u.text?String(u.text):'');"
                + "      if(!txt.trim()){if(u&&typeof u.onend==='function'){setTimeout(function(){try{u.onend();}catch(e){}},0);}return;}"
                + "      var lang=(u&&u.lang)?String(u.lang):'ar-EG';"
                + "      var rate=(u&&u.rate)?Number(u.rate):1.0;"
                + "      var pitch=(u&&u.pitch)?Number(u.pitch):1.0;"
                + "      var bargeIn=Boolean((u&&u.__bargeIn)||(window.KaramAI&&window.KaramAI.isLiveActive&&!window.KaramAI.liveMicPaused));"
                + "      activeUtt=(typeof u==='object')?u:null;"
                + "      activeUttId='u_'+(++uttCounter)+'_'+Date.now();"
                + "      synthObj.speaking=true;synthObj.paused=false;"
                + "      if(window.ShabramantKaramNative&&window.ShabramantKaramNative.speakLive){"
                + "        window.ShabramantKaramNative.speakLive(txt,lang,rate,pitch,activeUttId,bargeIn);"
                + "      }else if(window.ShabramantKaramNative&&window.ShabramantKaramNative.speakWithId){"
                + "        window.ShabramantKaramNative.speakWithId(txt,lang,rate,pitch,activeUttId);"
                + "      }else if(window.ShabramantKaramNative&&window.ShabramantKaramNative.speak){"
                + "        window.ShabramantKaramNative.speak(txt,lang,rate,pitch);"
                + "      }"
                + "    },"
                + "    cancel:function(){"
                + "      synthObj.speaking=false;synthObj.paused=false;activeUtt=null;activeUttId='';"
                + "      try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.stopSpeak)window.ShabramantKaramNative.stopSpeak();}catch(e){}"
                + "    },"
                + "    pause:function(){synthObj.cancel();},"
                + "    resume:function(){}"
                + "  };"
                + "  try{Object.defineProperty(window,'speechSynthesis',{value:synthObj,writable:true,configurable:true});}"
                + "  catch(e){window.speechSynthesis=synthObj;}"
                + "  window.__shabramantTtsEvent=function(type,id){"
                + "    if(type==='bargein'){"
                + "      synthObj.speaking=false;activeUtt=null;activeUttId='';"
                + "      try{window.dispatchEvent(new CustomEvent('karamLiveBargeIn'));}catch(e){}"
                + "      return;"
                + "    }"
                + "    if(id && activeUttId && id!==activeUttId)return;"
                + "    if(type==='start'){"
                + "      if(activeUtt&&typeof activeUtt.onstart==='function'){try{activeUtt.onstart();}catch(e){}}"
                + "    }else if(type==='done'){"
                + "      synthObj.speaking=false;"
                + "      var doneUtt=activeUtt;activeUtt=null;activeUttId='';"
                + "      if(doneUtt&&typeof doneUtt.onend==='function'){try{doneUtt.onend();}catch(e){}}"
                + "    }"
                + "  };"
                // --- SpeechRecognition Polyfill (للإملاء الصوتي و Karam Live مع عزل الجلسات وبث مستوى الصوت) ---
                + "  var activeRec=null;"
                + "  var activeSttSeq=0;"
                + "  window.__shabramantSttEvent=function(type,txt,sid){"
                + "    if(typeof sid==='number'&&sid>0&&activeSttSeq>0&&sid!==activeSttSeq)return;"
                + "    if(type==='rms'){"
                + "      var lv=parseFloat(txt)||0;"
                + "      try{window.dispatchEvent(new CustomEvent('karamLiveRms',{detail:{level:lv}}));}catch(e){}"
                + "      return;"
                + "    }"
                + "    var rec=activeRec;if(!rec)return;"
                + "    if(type==='start'){if(typeof rec.onstart==='function'){try{rec.onstart();}catch(e){}}}"
                + "    else if(type==='partial'&&txt){"
                + "      var it=[{transcript:txt,confidence:0.85}];it.isFinal=false;"
                + "      if(typeof rec.onresult==='function'){try{rec.onresult({resultIndex:0,results:[it]});}catch(e){}}"
                + "    }else if(type==='result'&&txt){"
                + "      var it2=[{transcript:txt,confidence:0.95}];it2.isFinal=true;"
                + "      if(typeof rec.onresult==='function'){try{rec.onresult({resultIndex:0,results:[it2]});}catch(e){}}"
                + "    }else if(type==='error'){"
                + "      if(typeof rec.onerror==='function'){try{rec.onerror({error:txt||'no-speech'});}catch(e){}}"
                + "    }else if(type==='end'){"
                + "      activeRec=null;"
                + "      try{window.dispatchEvent(new CustomEvent('karamLiveRms',{detail:{level:0}}));}catch(e){}"
                + "      if(typeof rec.onend==='function'){try{rec.onend();}catch(e){}}"
                + "    }"
                + "  };"
                + "  function NativeSR(){this.lang='ar-EG';this.continuous=false;this.interimResults=true;this.onstart=null;this.onresult=null;this.onerror=null;this.onend=null;}"
                + "  NativeSR.prototype.start=function(){"
                + "    var mySeq=++activeSttSeq;"
                + "    activeRec=this;"
                + "    if(window.ShabramantKaramNative&&window.ShabramantKaramNative.startSttWithSession){"
                + "      window.ShabramantKaramNative.startSttWithSession(this.lang||'ar-EG',mySeq);"
                + "    }else if(window.ShabramantKaramNative&&window.ShabramantKaramNative.startStt){"
                + "      window.ShabramantKaramNative.startStt(this.lang||'ar-EG');"
                + "    }else{"
                + "      activeRec=null;"
                + "      if(typeof this.onerror==='function')this.onerror({error:'not-allowed'});"
                + "      if(typeof this.onend==='function')this.onend();"
                + "    }"
                + "  };"
                + "  NativeSR.prototype.stop=function(){try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.stopStt)window.ShabramantKaramNative.stopStt();}catch(e){}};"
                + "  NativeSR.prototype.abort=function(){activeSttSeq++;activeRec=null;try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.cancelStt)window.ShabramantKaramNative.cancelStt();}catch(e){}};"
                + "  window.SpeechRecognition=NativeSR;"
                + "  window.webkitSpeechRecognition=NativeSR;"
                // --- Native Media Gallery Saver Bridge (لحفظ الصور والفيديوهات المولّدة مباشرة في المعرض) ---
                + "  window.__shabramantMediaPending={};"
                + "  window.__shabramantResolveMedia=function(reqId,uri,errMsg){"
                + "    var p=window.__shabramantMediaPending[reqId];"
                + "    delete window.__shabramantMediaPending[reqId];"
                + "    if(!p)return;"
                + "    if(errMsg){if(p.reject)p.reject(new Error(errMsg));}"
                + "    else{if(p.resolve)p.resolve({uri:uri||''});}"
                + "  };"
                + "  window.ShabramantKaramMedia={"
                + "    saveBase64:function(fileName,mimeType,base64Data){"
                + "      return new Promise(function(resolve,reject){"
                + "        if(!window.ShabramantKaramNative||!window.ShabramantKaramNative.saveMediaBase64){"
                + "          reject(new Error('ميزة الحفظ الأصلي غير متوفرة حالياً'));return;"
                + "        }"
                + "        var reqId='m_'+Date.now()+'_'+Math.floor(Math.random()*10000);"
                + "        window.__shabramantMediaPending[reqId]={resolve:resolve,reject:reject};"
                + "        try{window.ShabramantKaramNative.saveMediaBase64(reqId,String(fileName||''),String(mimeType||''),String(base64Data||''));}"
                + "        catch(e){delete window.__shabramantMediaPending[reqId];reject(e);}"
                + "      });"
                + "    },"
                + "    saveUrl:function(url,fileName,mimeType){"
                + "      return new Promise(function(resolve,reject){"
                + "        if(!window.ShabramantKaramNative||!window.ShabramantKaramNative.saveMediaUrl){"
                + "          reject(new Error('ميزة تنزيل الروابط غير متوفرة حالياً'));return;"
                + "        }"
                + "        var reqId='mu_'+Date.now()+'_'+Math.floor(Math.random()*10000);"
                + "        window.__shabramantMediaPending[reqId]={resolve:resolve,reject:reject};"
                + "        try{window.ShabramantKaramNative.saveMediaUrl(reqId,String(url||''),String(fileName||''),String(mimeType||''));}"
                + "        catch(e){delete window.__shabramantMediaPending[reqId];reject(e);}"
                + "      });"
                + "    }"
                + "  };"
                // --- Native Google Auth + Capacitor Plugins ---
                + "  window.__shabramantApplyNativeProfile=function(u){"
                + "    if(!u||!u.email)return;"
                + "    try{localStorage.setItem(NATIVE_USER_KEY,JSON.stringify(u));}catch(e){}"
                + "    var lb=document.getElementById('login-google-btn');"
                + "    var up=document.getElementById('user-profile');"
                + "    var un=document.getElementById('user-name');"
                + "    if(lb)lb.style.display='none';"
                + "    if(up)up.style.display='flex';"
                + "    if(un)un.innerText=u.displayName||(u.email.split('@')[0])||'مستخدم';"
                + "    var isOwner=(String(u.email||'').trim().toLowerCase()===OWNER_EMAIL);"
                + "    try{window.dispatchEvent(new CustomEvent('karamAuthStateChanged',{detail:{loggedIn:true,uid:u.uid||u.email,email:u.email,isOwner:isOwner,chats:[]}}));}catch(e){}"
                + "  };"
                + "  window.__shabramantClearNativeProfile=function(){"
                + "    try{localStorage.removeItem(NATIVE_USER_KEY);localStorage.removeItem('karam_google_workspace_token');localStorage.removeItem('karam_google_workspace_token_time');sessionStorage.removeItem('karam_google_workspace_token');}catch(e){}"
                + "    var lb=document.getElementById('login-google-btn');"
                + "    var up=document.getElementById('user-profile');"
                + "    if(lb)lb.style.display='flex';"
                + "    if(up)up.style.display='none';"
                + "    try{window.dispatchEvent(new CustomEvent('karamAuthStateChanged',{detail:{loggedIn:false,email:'',isOwner:false,chats:[]}}));}catch(e){}"
                + "  };"
                + "  window.__shabramantResolveAuth=function(reqId,resJson,errMsg){"
                + "    var p=window.__shabramantAuthPending[reqId];"
                + "    delete window.__shabramantAuthPending[reqId];"
                + "    if(errMsg){if(p&&p.reject)p.reject(new Error(errMsg));return;}"
                + "    try{"
                + "      var parsed=JSON.parse(resJson||'{}');"
                + "      var tok=(parsed&&parsed.credential&&parsed.credential.accessToken)||(parsed&&parsed.accessToken)||'';"
                + "      if(tok){"
                + "        try{"
                + "          localStorage.setItem('karam_google_workspace_token',tok);"
                + "          localStorage.setItem('karam_google_workspace_token_time',String(Date.now()));"
                + "          sessionStorage.setItem('karam_google_workspace_token',tok);"
                + "          if(window.KaramWorkspace&&window.KaramWorkspace.setToken)window.KaramWorkspace.setToken(tok);"
                + "        }catch(e){}"
                + "      }"
                + "      if(parsed&&parsed.user&&parsed.user.email){"
                + "        window.__shabramantLastNativeUser=parsed.user;"
                + "        window.__shabramantLastNativeAuthTs=Date.now();"
                + "      }"
                + "      if(p&&p.resolve){p.resolve(parsed);}"
                + "      else if(parsed&&parsed.user){window.__shabramantApplyNativeProfile(parsed.user);}"
                + "    }catch(e){if(p&&p.reject)p.reject(e);}"
                + "  };"
                + "  window.Capacitor=window.Capacitor||{};"
                + "  window.Capacitor.isNativePlatform=function(){return true;};"
                + "  window.Capacitor.getPlatform=function(){return 'android';};"
                + "  window.Capacitor.Plugins=window.Capacitor.Plugins||{};"
                + "  window.Capacitor.Plugins.FirebaseAuthentication={"
                + "    signInWithGoogle:function(opts){"
                + "      return new Promise(function(resolve,reject){"
                + "        var reqId='g_'+Date.now()+'_'+Math.floor(Math.random()*10000);"
                + "        window.__shabramantAuthPending[reqId]={resolve:resolve,reject:reject};"
                + "        var scopes=(opts&&Array.isArray(opts.scopes))?JSON.stringify(opts.scopes):'[]';"
                + "        if(window.ShabramantKaramNative&&window.ShabramantKaramNative.signInWithGoogle){"
                + "          window.ShabramantKaramNative.signInWithGoogle(reqId,scopes);"
                + "        }else{"
                + "          delete window.__shabramantAuthPending[reqId];"
                + "          reject(new Error('مكتبة تسجيل الدخول غير متوفرة حالياً'));"
                + "        }"
                + "      });"
                + "    },"
                + "    signOut:function(){"
                + "      window.__shabramantClearNativeProfile();"
                + "      try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.signOut)window.ShabramantKaramNative.signOut();}catch(e){}"
                + "      return Promise.resolve();"
                + "    }"
                + "  };"
                + "  window.Capacitor.Plugins.NativeTTS={"
                + "    speak:function(o){"
                + "      try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.speakWithId){"
                + "        window.ShabramantKaramNative.speakWithId(String(o&&o.text||''),String(o&&o.lang||'ar-EG'),Number(o&&o.rate||1),Number(o&&o.pitch||1),'cap_'+Date.now());"
                + "      }}catch(e){}"
                + "      return Promise.resolve();"
                + "    },"
                + "    stop:function(){"
                + "      try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.stopSpeak)window.ShabramantKaramNative.stopSpeak();}catch(e){}"
                + "      return Promise.resolve();"
                + "    }"
                + "  };"
                + "  window.Capacitor.Plugins.Filesystem={"
                + "    writeFile:function(opts){"
                + "      var dir=String(opts&&opts.directory||'').toUpperCase();"
                + "      if(dir==='CACHE'){return Promise.resolve({uri:''});}"
                + "      var p=String(opts&&opts.path||('karam-ai-'+Date.now()+'.jpg'));"
                + "      var baseName=p.indexOf('/')!==-1?p.substring(p.lastIndexOf('/')+1):p;"
                + "      return window.ShabramantKaramMedia.saveBase64(baseName,'',String(opts&&opts.data||''));"
                + "    }"
                + "  };"
                + "}"
                // 3) إعادة تهيئة الصوت والميكروفون داخل KaramAI لو كان قد تحمّل قبل اكتمال الحقن + ربط جلسة الدخول
                + "if(window.KaramAI){"
                + "  if(!window.KaramAI.arabicVoice&&typeof window.KaramAI.initSpeechSynthesis==='function'){try{window.KaramAI.initSpeechSynthesis();}catch(e){}}"
                + "  if(!window.KaramAI.recognition&&typeof window.KaramAI.initSpeechRecognition==='function'){try{window.KaramAI.initSpeechRecognition();}catch(e){}}"
                + "  if(!window.__shabramantErrHooked){"
                + "    window.__shabramantErrHooked=true;"
                + "    var origErr=window.KaramAI.renderErrorBubble.bind(window.KaramAI);"
                + "    window.KaramAI.renderErrorBubble=function(msg){"
                + "      var m=String(msg||'');"
                + "      var recentNative=window.__shabramantLastNativeUser&&(Date.now()-(window.__shabramantLastNativeAuthTs||0)<12000);"
                + "      if(recentNative&&(m.indexOf('حسابات الجهاز')!==-1||m.indexOf('invalid-credential')!==-1||m.indexOf('aud')!==-1)){"
                + "        window.__shabramantApplyNativeProfile(window.__shabramantLastNativeUser);"
                + "        return;"
                + "      }"
                + "      return origErr(msg);"
                + "    };"
                + "    var loBtn=document.getElementById('logout-btn');"
                + "    if(loBtn&&!loBtn.__shabramantHooked){"
                + "      loBtn.__shabramantHooked=true;"
                + "      loBtn.addEventListener('click',function(){"
                + "        window.__shabramantClearNativeProfile();"
                + "        try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.signOut)window.ShabramantKaramNative.signOut();}catch(e){}"
                + "      });"
                + "    }"
                + "    setTimeout(function(){"
                + "      try{"
                + "        if(!(window.KaramFirebase&&window.KaramFirebase.isLoggedIn&&window.KaramFirebase.isLoggedIn())){"
                + "          var saved=localStorage.getItem('shabramant_karam_native_user');"
                + "          if(saved){var u=JSON.parse(saved);if(u&&u.email)window.__shabramantApplyNativeProfile(u);}"
                + "        }"
                + "      }catch(e){}"
                + "    },600);"
                + "  }"
                + "}"
                + "}catch(e){}})();";
        try {
            view.evaluateJavascript(js, null);
        } catch (Throwable ignored) {}
    }

    /**
     * ينقّي صلاحيات Google Workspace المطلوبة: يُبقي صلاحيات الإنتاجية الأساسية
     * (التقويم، درايف، المستندات، الجداول، المهام، العروض) ويستبعد صلاحيات الإدارة الحساسة
     * (cloud-platform و androidpublisher و drive.activity.readonly) في الطلبات المجمّعة لتقليل تحذيرات جوجل.
     */
    @NonNull
    private List<String> sanitizeWorkspaceScopes(@Nullable String scopesJson) {
        List<String> raw = new ArrayList<>();
        if (!TextUtils.isEmpty(scopesJson) && !"[]".equals(scopesJson.trim())) {
            try {
                JSONArray arr = new JSONArray(scopesJson);
                for (int i = 0; i < arr.length(); i++) {
                    String sc = arr.optString(i, "").trim();
                    if (!sc.isEmpty()) raw.add(sc);
                }
            } catch (Throwable ignored) {}
        }
        Set<String> clean = new LinkedHashSet<>();
        boolean isBulk = raw.size() > 1;
        for (String sc : raw) {
            if (isBulk && ("https://www.googleapis.com/auth/cloud-platform".equals(sc)
                    || "https://www.googleapis.com/auth/androidpublisher".equals(sc)
                    || "https://www.googleapis.com/auth/drive.activity.readonly".equals(sc))) {
                continue;
            }
            clean.add(sc);
        }
        return new ArrayList<>(clean);
    }

    @NonNull
    private JSONObject buildAuthPayload(@NonNull GoogleSignInAccount account, @NonNull String accessToken) throws Exception {
        String idToken = account.getIdToken() != null ? account.getIdToken() : "";
        String email = account.getEmail() != null ? account.getEmail() : "";
        String displayName = account.getDisplayName() != null ? account.getDisplayName() : "";
        String uid = account.getId() != null ? account.getId() : "";
        String photoUrl = account.getPhotoUrl() != null ? account.getPhotoUrl().toString() : "";

        JSONObject credObj = new JSONObject();
        credObj.put("idToken", idToken);
        credObj.put("accessToken", accessToken);

        JSONObject userObj = new JSONObject();
        userObj.put("uid", uid);
        userObj.put("email", email);
        userObj.put("displayName", displayName);
        userObj.put("photoUrl", photoUrl);

        JSONObject payload = new JSONObject();
        payload.put("credential", credObj);
        payload.put("idToken", idToken);
        payload.put("accessToken", accessToken);
        payload.put("user", userObj);
        return payload;
    }

    private void fetchOAuthAccessTokenAndResolve(@Nullable String reqId,
                                                 @NonNull GoogleSignInAccount account,
                                                 @NonNull List<String> scopes,
                                                 boolean allowConsentRecovery) {
        if (TextUtils.isEmpty(reqId)) return;
        authExecutor.execute(() -> {
            if (isFinishing() || isDestroyed()) {
                resolveNativeAuth(reqId, null, "Activity closed");
                return;
            }
            Account androidAccount = account.getAccount();
            if (androidAccount == null && !TextUtils.isEmpty(account.getEmail())) {
                androidAccount = new Account(account.getEmail(), "com.google");
            }
            if (androidAccount == null) {
                resolveNativeAuth(reqId, null, "يرجى تسجيل الدخول بحساب جوجل أولاً.");
                return;
            }
            String oauthScope = "oauth2:" + TextUtils.join(" ", scopes);
            try {
                String prevToken = lastIssuedAccessToken;
                if (!TextUtils.isEmpty(prevToken)) {
                    try {
                        GoogleAuthUtil.clearToken(getApplicationContext(), prevToken);
                    } catch (Throwable ignored) {}
                    lastIssuedAccessToken = null;
                }
                String token = GoogleAuthUtil.getToken(getApplicationContext(), androidAccount, oauthScope);
                if (TextUtils.isEmpty(token)) {
                    resolveNativeAuth(reqId, null, "يرجى الموافقة على صلاحيات Google Workspace لإتمام هذا الطلب.");
                    return;
                }
                lastIssuedAccessToken = token;
                JSONObject payload = buildAuthPayload(account, token);
                resolveNativeAuth(reqId, payload, null);
            } catch (UserRecoverableAuthException e) {
                Intent consentIntent = e.getIntent();
                if (allowConsentRecovery && consentIntent != null) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) {
                            resolveNativeAuth(reqId, null, "Activity closed");
                            return;
                        }
                        pendingConsentReqId = reqId;
                        pendingConsentAccount = account;
                        pendingConsentScopes = scopes;
                        try {
                            workspaceConsentLauncher.launch(consentIntent);
                        } catch (Throwable t) {
                            pendingConsentReqId = null;
                            pendingConsentAccount = null;
                            pendingConsentScopes = null;
                            resolveNativeAuth(reqId, null, "تعذر فتح نافذة موافقة Google Workspace.");
                        }
                    });
                } else {
                    resolveNativeAuth(reqId, null, "يرجى الموافقة على صلاحيات Google Workspace لإتمام هذا الطلب.");
                }
            } catch (Throwable t) {
                resolveNativeAuth(reqId, null, "تعذر استخراج صلاحية Google Workspace، حاول مرة أخرى.");
            }
        });
    }

    private void launchNativeGoogleSignIn(@NonNull String reqId, @Nullable String scopesJson) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                resolveNativeAuth(reqId, null, "Activity closed");
                return;
            }
            if (googleSignInClient == null || TextUtils.isEmpty(cachedWebClientId)) {
                initGoogleSignIn();
            }
            if (googleSignInClient == null || TextUtils.isEmpty(cachedWebClientId)) {
                Toast.makeText(this, "خدمة تسجيل الدخول بجوجل غير مهيأة حالياً", Toast.LENGTH_SHORT).show();
                resolveNativeAuth(reqId, null, "Google Sign-In not configured");
                return;
            }

            List<String> requestedScopes = sanitizeWorkspaceScopes(scopesJson);

            // المسار السريع الصامت: إذا كان المستخدم مسجلاً بالفعل ومنح صلاحيات Workspace مسبقاً، نستخرج الرمز مباشرة بدون نوافذ متكررة
            if (!requestedScopes.isEmpty()) {
                GoogleSignInAccount lastAcc = GoogleSignIn.getLastSignedInAccount(this);
                if (lastAcc != null && (lastAcc.getAccount() != null || !TextUtils.isEmpty(lastAcc.getEmail()))) {
                    Scope[] scopeArr = new Scope[requestedScopes.size()];
                    for (int i = 0; i < requestedScopes.size(); i++) {
                        scopeArr[i] = new Scope(requestedScopes.get(i));
                    }
                    if (GoogleSignIn.hasPermissions(lastAcc, scopeArr)) {
                        fetchOAuthAccessTokenAndResolve(reqId, lastAcc, requestedScopes, true);
                        return;
                    }
                }
            }

            GoogleSignInClient clientToUse = googleSignInClient;
            if (!requestedScopes.isEmpty()) {
                try {
                    GoogleSignInOptions.Builder b = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .requestIdToken(cachedWebClientId)
                            .requestEmail()
                            .requestProfile();
                    for (String sc : requestedScopes) {
                        b.requestScopes(new Scope(sc));
                    }
                    clientToUse = GoogleSignIn.getClient(this, b.build());
                } catch (Throwable ignored) {}
            }

            pendingAuthReqId = reqId;
            pendingAuthScopes = requestedScopes;
            try {
                googleSignInLauncher.launch(clientToUse.getSignInIntent());
            } catch (Throwable t) {
                pendingAuthReqId = null;
                pendingAuthScopes = null;
                resolveNativeAuth(reqId, null, "تعذر فتح نافذة حسابات جوجل.");
            }
        });
    }

    private void resolveNativeAuth(@Nullable String reqId, @Nullable JSONObject payload, @Nullable String errorMsg) {
        if (TextUtils.isEmpty(reqId) || webView == null) return;
        runOnUiThread(() -> {
            if (webView == null || isFinishing() || isDestroyed()) return;
            String jsReqId = JSONObject.quote(reqId);
            String jsPayload = payload != null ? JSONObject.quote(payload.toString()) : "null";
            String jsErr = errorMsg != null ? JSONObject.quote(errorMsg) : "null";
            String call = "if(window.__shabramantResolveAuth){window.__shabramantResolveAuth("
                    + jsReqId + "," + jsPayload + "," + jsErr + ");}";
            try {
                webView.evaluateJavascript(call, null);
            } catch (Throwable ignored) {}
        });
    }

    @Keep
    private final class KaramNativeBridge {
        @JavascriptInterface
        public void signInWithGoogle(String reqId, String scopesJson) {
            if (TextUtils.isEmpty(reqId)) return;
            launchNativeGoogleSignIn(reqId, scopesJson);
        }

        @JavascriptInterface
        public void signOut() {
            lastIssuedAccessToken = null;
            runOnUiThread(() -> {
                if (googleSignInClient != null) {
                    try { googleSignInClient.signOut(); } catch (Throwable ignored) {}
                }
            });
        }

        @JavascriptInterface
        public void speak(String text, String lang, float rate, float pitch) {
            speakLive(text, lang, rate, pitch, "", false);
        }

        @JavascriptInterface
        public void speakWithId(String text, String lang, float rate, float pitch, String jsId) {
            speakLive(text, lang, rate, pitch, jsId, false);
        }

        @JavascriptInterface
        public void speakLive(String text, String lang, float rate, float pitch, String jsId, boolean enableBargeIn) {
            if (TextUtils.isEmpty(text)) {
                dispatchTtsEvent("done", jsId);
                return;
            }
            runOnUiThread(() -> speakNativeInternal(text, lang, rate, pitch, jsId, enableBargeIn));
        }

        @JavascriptInterface
        public void stopSpeak() {
            runOnUiThread(() -> {
                pendingTtsText = null;
                pendingTtsJsId = null;
                pendingTtsBargeIn = false;
                activeTtsPrefix = "";
                activeTtsFinalChunkId = "";
                activeTtsJsId = "";
                activeTtsBargeIn = false;
                stopBargeIn();
                if (nativeTts != null) {
                    try { nativeTts.stop(); } catch (Throwable ignored) {}
                }
            });
        }

        @JavascriptInterface
        public void startStt(String lang) {
            startNativeStt(lang, 0);
        }

        @JavascriptInterface
        public void startSttWithSession(String lang, int sessionId) {
            startNativeStt(lang, sessionId);
        }

        @JavascriptInterface
        public void stopStt() {
            runOnUiThread(() -> {
                sttListeningActive = false;
                restoreSttMutedStreams();
                if (speechRecognizer != null) {
                    try { speechRecognizer.stopListening(); } catch (Throwable ignored) {}
                }
            });
        }

        @JavascriptInterface
        public void cancelStt() {
            runOnUiThread(() -> {
                activeNativeSttSession++;
                sttListeningActive = false;
                sttNeedsRecreate = true;
                restoreSttMutedStreams();
                if (speechRecognizer != null) {
                    try { speechRecognizer.cancel(); } catch (Throwable ignored) {}
                }
            });
        }

        @JavascriptInterface
        public void saveMediaBase64(String reqId, String fileName, String mimeType, String base64Data) {
            saveBase64MediaAsync(reqId, fileName, mimeType, base64Data);
        }

        @JavascriptInterface
        public void saveMediaUrl(String reqId, String url, String fileName, String mimeType) {
            saveRemoteMediaAsync(reqId, url, fileName, mimeType);
        }
    }

    private LinearLayout buildErrorOverlay() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.parseColor("#0E0F12"));
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        box.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView tv = new TextView(this);
        tv.setText("تعذر الاتصال بـ كرم AI حالياً\nتأكد من اتصال الإنترنت وحاول مرة أخرى");
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(15f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, 0, 0, dp(16));
        box.addView(tv);

        MaterialButton btnRetry = ShabramantModelsAndUtils.createActionButton(
                this, "إعادة المحاولة ↻", "#6D28D9", "#FFFFFF");
        btnRetry.setOnClickListener(v -> {
            box.setVisibility(View.GONE);
            if (webView != null) webView.loadUrl(KARAM_AI_URL);
        });
        box.addView(btnRetry);
        return box;
    }

    private void hideFullscreenCustomView() {
        if (customView == null) return;
        fullscreenContainer.removeAllViews();
        fullscreenContainer.setVisibility(View.GONE);
        customView = null;
        if (customViewCallback != null) {
            try { customViewCallback.onCustomViewHidden(); } catch (Throwable ignored) {}
            customViewCallback = null;
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onPause() {
        activeNativeSttSession++;
        sttListeningActive = false;
        activeTtsBargeIn = false;
        stopBargeIn();
        restoreSttMutedStreams();
        if (webView != null) webView.onPause();
        if (nativeTts != null) {
            try { nativeTts.stop(); } catch (Throwable ignored) {}
        }
        if (speechRecognizer != null) {
            try { speechRecognizer.cancel(); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        activeNativeSttSession++;
        sttListeningActive = false;
        activeTtsBargeIn = false;
        stopBargeIn();
        restoreSttMutedStreams();
        authExecutor.shutdownNow();
        mediaIoExecutor.shutdownNow();
        hideFullscreenCustomView();
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (pendingAudioPermissionRequest != null) {
            try { pendingAudioPermissionRequest.deny(); } catch (Throwable ignored) {}
            pendingAudioPermissionRequest = null;
        }
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
                speechRecognizer.destroy();
            } catch (Throwable ignored) {}
            speechRecognizer = null;
        }
        if (nativeTts != null) {
            try {
                nativeTts.stop();
                nativeTts.shutdown();
            } catch (Throwable ignored) {}
            nativeTts = null;
        }
        if (webView != null) {
            try {
                webView.removeJavascriptInterface("ShabramantKaramNative");
                webView.stopLoading();
                webView.loadUrl("about:blank");
                webView.removeAllViews();
                webView.destroy();
            } catch (Throwable ignored) {}
            webView = null;
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
