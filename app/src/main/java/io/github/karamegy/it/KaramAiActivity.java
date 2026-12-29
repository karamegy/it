package io.github.karamegy.it;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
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
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * شاشة القسم العاشر الكاملة: كرم AI (Karam AI) الكامل داخل تطبيق شبرامنت لايف.
 * تشغّل تجربة Karam AI الرسمية الكاملة (https://karamegy.github.io/Ai/) بجميع قدراتها:
 * - المحادثة الذكية الشاملة لكل أهالي شبرامنت في كافة المجالات
 * - البحث الحي في الويب وفيديوهات يوتيوب مع مشغل مدمج ووضع ملء الشاشة
 * - استوديو توليد وتعديل الصور والفيديو والستوري بورد عبر karam-media
 * - الخرائط التفاعلية والمحادثة الصوتية الحية (Karam Live) وإرفاق الصور والملفات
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

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(Color.parseColor("#0E0F12"));

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // شريط علوي رشيق للعودة السريعة إلى شبرامنت لايف وتحديث الصفحة
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#0E0F12"));
        topBar.setPadding(dp(10), dp(8), dp(10), dp(8));

        TextView btnBack = new TextView(this);
        btnBack.setText("← شبرامنت لايف");
        btnBack.setTextColor(Color.parseColor("#E2E8F0"));
        btnBack.setTextSize(12.5f);
        btnBack.setTypeface(null, Typeface.BOLD);
        btnBack.setPadding(dp(10), dp(6), dp(10), dp(6));
        btnBack.setOnClickListener(v -> finish());
        topBar.addView(btnBack);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("✦ كرم AI الشامل");
        tvTitle.setTextColor(Color.parseColor("#F5D061"));
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(tvTitle);

        TextView btnReload = new TextView(this);
        btnReload.setText("↻ تحديث");
        btnReload.setTextColor(Color.parseColor("#93C5FD"));
        btnReload.setTextSize(12.5f);
        btnReload.setTypeface(null, Typeface.BOLD);
        btnReload.setPadding(dp(10), dp(6), dp(10), dp(6));
        btnReload.setOnClickListener(v -> {
            if (errorOverlay != null) errorOverlay.setVisibility(View.GONE);
            if (webView != null) webView.reload();
        });
        topBar.addView(btnReload);
        mainCol.addView(topBar);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        progressBar.setVisibility(View.VISIBLE);
        mainCol.addView(progressBar);

        FrameLayout contentWrap = new FrameLayout(this);
        contentWrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0E0F12"));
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

        // دعم Edge-to-Edge ولوحة المفاتيح على Android 15/16 (targetSdk 36)
        ViewCompat.setOnApplyWindowInsetsListener(mainCol, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return insets;
        });

        setContentView(outer);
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

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(KARAM_AI_URL);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setGeolocationEnabled(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request != null ? request.getUrl() : null;
                if (uri == null) return false;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
                String path = uri.getPath() == null ? "" : uri.getPath();

                if ("https".equals(scheme) && "karamegy.github.io".equals(host)
                        && (path.startsWith("/Ai") || path.startsWith("/ai"))) {
                    return false;
                }
                if ("https".equals(scheme) || "http".equals(scheme)
                        || "tel".equals(scheme) || "mailto".equals(scheme) || "whatsapp".equals(scheme)) {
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

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (progressBar != null) progressBar.setVisibility(View.GONE);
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
                    if (accepts != null && accepts.length == 1 && accepts[0] != null && !accepts[0].trim().isEmpty()) {
                        pick.setType(accepts[0].trim());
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
                boolean allowedOrigin = origin != null && origin.startsWith("https://karamegy.github.io");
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
        if (webView != null) {
            try {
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
