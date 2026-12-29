package io.github.karamegy.it;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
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

import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * شاشة القسم العاشر الكاملة: كرم AI (Karam AI) الشامل داخل تطبيق شبرامنت لايف.
 * تشغّل تجربة Karam AI الرسمية الكاملة (https://karamegy.github.io/Ai/) بنفس نهج التطبيق الأصلي:
 * - تناسق كامل للأبعاد والشاشة (Edge-to-Edge مع استهلاك الحواف ومنع تضاعف المسافات وتثبيت TextZoom=100)
 * - تسجيل دخول أصلي بمكتبة جوجل (GoogleSignInClient) بدون فتح متصفح خارجي عبر جسر Capacitor الأصلي
 * - جسر النطق الصوتي الأصلي (NativeTTS) ودعم الميكروفون ورفع الصور والملفات ووضع ملء الشاشة للفيديو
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

    @Nullable private TextToSpeech nativeTts;
    private boolean ttsReady = false;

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
                if (req == null) return;
                try {
                    if (granted) {
                        req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        req.deny();
                        Toast.makeText(this, "يلزم إذن الميكروفون للمحادثة الصوتية", Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable ignored) {}
            });

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                String reqId = pendingAuthReqId;
                pendingAuthReqId = null;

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
                    String email = account.getEmail() != null ? account.getEmail() : "";
                    String displayName = account.getDisplayName() != null ? account.getDisplayName() : "";
                    String uid = account.getId() != null ? account.getId() : "";
                    String photoUrl = account.getPhotoUrl() != null ? account.getPhotoUrl().toString() : "";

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

                    JSONObject credObj = new JSONObject();
                    credObj.put("idToken", idToken);
                    credObj.put("accessToken", "");

                    JSONObject userObj = new JSONObject();
                    userObj.put("uid", uid);
                    userObj.put("email", email);
                    userObj.put("displayName", displayName);
                    userObj.put("photoUrl", photoUrl);

                    JSONObject payload = new JSONObject();
                    payload.put("credential", credObj);
                    payload.put("idToken", idToken);
                    payload.put("accessToken", "");
                    payload.put("user", userObj);

                    resolveNativeAuth(reqId, payload, null);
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

        applySystemBarsTheme();
        initGoogleSignIn();
        initNativeTts();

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

    private void initNativeTts() {
        try {
            nativeTts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS && nativeTts != null) {
                    ttsReady = true;
                    try {
                        nativeTts.setLanguage(new Locale("ar", "EG"));
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}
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
                if (newProgress >= 15) {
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
     * يحقن جسر Capacitor الأصلي (GoogleSignInClient + NativeTTS) وإصلاح تناسق الشاشة (إزالة تضاعف safe-area)
     * قبل وبعد تحميل app.js ليتم تسجيل الدخول بمكتبة جوجل الأصلية بدون متصفح.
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
                // 2) جسر Capacitor الأصلي لتفعيل تسجيل الدخول بمكتبة جوجل الأصلية
                + "if(!window.__shabramantKaramBridgeReady){"
                + "  window.__shabramantKaramBridgeReady=true;"
                + "  window.__shabramantAuthPending={};"
                + "  var NATIVE_USER_KEY='shabramant_karam_native_user';"
                + "  var OWNER_EMAIL='haretg@gmail.com';"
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
                + "    try{localStorage.removeItem(NATIVE_USER_KEY);}catch(e){}"
                + "    var lb=document.getElementById('login-google-btn');"
                + "    var up=document.getElementById('user-profile');"
                + "    if(lb)lb.style.display='flex';"
                + "    if(up)up.style.display='none';"
                + "    try{window.dispatchEvent(new CustomEvent('karamAuthStateChanged',{detail:{loggedIn:false,email:'',isOwner:false,chats:[]}}));}catch(e){}"
                + "  };"
                + "  window.__shabramantResolveAuth=function(reqId,resJson,errMsg){"
                + "    var p=window.__shabramantAuthPending[reqId];"
                + "    delete window.__shabramantAuthPending[reqId];"
                + "    if(errMsg){"
                + "      if(p&&p.reject)p.reject(new Error(errMsg));"
                + "      return;"
                + "    }"
                + "    try{"
                + "      var parsed=JSON.parse(resJson||'{}');"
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
                + "      try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.speak){"
                + "        window.ShabramantKaramNative.speak(String(o&&o.text||''),String(o&&o.lang||'ar-EG'),Number(o&&o.rate||1),Number(o&&o.pitch||1));"
                + "      }}catch(e){}"
                + "      return Promise.resolve();"
                + "    },"
                + "    stop:function(){"
                + "      try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.stopSpeak)window.ShabramantKaramNative.stopSpeak();}catch(e){}"
                + "      return Promise.resolve();"
                + "    }"
                + "  };"
                + "}"
                // 3) ربط زر تسجيل الخروج وتطبيق جلسة جوجل الموثّقة بسلاسة دون أخطاء
                + "if(window.KaramAI&&!window.__shabramantErrHooked){"
                + "  window.__shabramantErrHooked=true;"
                + "  var origErr=window.KaramAI.renderErrorBubble.bind(window.KaramAI);"
                + "  window.KaramAI.renderErrorBubble=function(msg){"
                + "    var m=String(msg||'');"
                + "    var recentNative=window.__shabramantLastNativeUser&&(Date.now()-(window.__shabramantLastNativeAuthTs||0)<12000);"
                + "    if(recentNative&&(m.indexOf('حسابات الجهاز')!==-1||m.indexOf('invalid-credential')!==-1||m.indexOf('aud')!==-1)){"
                + "      window.__shabramantApplyNativeProfile(window.__shabramantLastNativeUser);"
                + "      return;"
                + "    }"
                + "    return origErr(msg);"
                + "  };"
                + "  var loBtn=document.getElementById('logout-btn');"
                + "  if(loBtn&&!loBtn.__shabramantHooked){"
                + "    loBtn.__shabramantHooked=true;"
                + "    loBtn.addEventListener('click',function(){"
                + "      window.__shabramantClearNativeProfile();"
                + "      try{if(window.ShabramantKaramNative&&window.ShabramantKaramNative.signOut)window.ShabramantKaramNative.signOut();}catch(e){}"
                + "    });"
                + "  }"
                // استعادة الجلسة الموثقة محلياً إن لم تكن Firebase Web قد سجلت بالفعل
                + "  setTimeout(function(){"
                + "    try{"
                + "      if(!(window.KaramFirebase&&window.KaramFirebase.isLoggedIn&&window.KaramFirebase.isLoggedIn())){"
                + "        var saved=localStorage.getItem('shabramant_karam_native_user');"
                + "        if(saved){var u=JSON.parse(saved);if(u&&u.email)window.__shabramantApplyNativeProfile(u);}"
                + "      }"
                + "    }catch(e){}"
                + "  },600);"
                + "}"
                + "}catch(e){}})();";
        try {
            view.evaluateJavascript(js, null);
        } catch (Throwable ignored) {}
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

            GoogleSignInClient clientToUse = googleSignInClient;
            if (!TextUtils.isEmpty(scopesJson) && !"[]".equals(scopesJson.trim())) {
                try {
                    JSONArray arr = new JSONArray(scopesJson);
                    if (arr.length() > 0) {
                        GoogleSignInOptions.Builder b = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                .requestIdToken(cachedWebClientId)
                                .requestEmail()
                                .requestProfile();
                        for (int i = 0; i < arr.length(); i++) {
                            String sc = arr.optString(i, "").trim();
                            if (!sc.isEmpty()) b.requestScopes(new Scope(sc));
                        }
                        clientToUse = GoogleSignIn.getClient(this, b.build());
                    }
                } catch (Throwable ignored) {}
            }

            pendingAuthReqId = reqId;
            try {
                googleSignInLauncher.launch(clientToUse.getSignInIntent());
            } catch (Throwable t) {
                pendingAuthReqId = null;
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
            runOnUiThread(() -> {
                if (googleSignInClient != null) {
                    try { googleSignInClient.signOut(); } catch (Throwable ignored) {}
                }
            });
        }

        @JavascriptInterface
        public void speak(String text, String lang, float rate, float pitch) {
            if (TextUtils.isEmpty(text)) return;
            runOnUiThread(() -> {
                if (nativeTts == null || !ttsReady) return;
                try {
                    if (!TextUtils.isEmpty(lang)) {
                        String[] parts = lang.split("[-_]");
                        Locale loc = parts.length >= 2 ? new Locale(parts[0], parts[1]) : new Locale(parts[0]);
                        nativeTts.setLanguage(loc);
                    }
                    nativeTts.setSpeechRate(Math.max(0.5f, Math.min(2.0f, rate <= 0f ? 1.0f : rate)));
                    nativeTts.setPitch(Math.max(0.5f, Math.min(2.0f, pitch <= 0f ? 1.0f : pitch)));
                    nativeTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "karam_ai_tts");
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void stopSpeak() {
            runOnUiThread(() -> {
                if (nativeTts != null) {
                    try { nativeTts.stop(); } catch (Throwable ignored) {}
                }
            });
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
        if (webView != null) webView.onPause();
        if (nativeTts != null) {
            try { nativeTts.stop(); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        hideFullscreenCustomView();
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (pendingAudioPermissionRequest != null) {
            try { pendingAudioPermissionRequest.deny(); } catch (Throwable ignored) {}
            pendingAudioPermissionRequest = null;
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
