package com.ghbuilder.my_app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {
    private static final String APP_NAME = GHVault.s(0);
    private static final String START_URL = GHVault.s(1);
    private static final String START_HOST = GHVault.s(2);
    private static final String[] ALLOWED_DOMAINS = new String[0];
    private static final String THEME_COLOR = GHVault.s(3);
    private static final String SPLASH_BG = GHVault.s(4);
    private static final boolean SPLASH_ENABLED = true;
    private static final boolean FULLSCREEN = false;
    private static final boolean PULL_TO_REFRESH = true;
    private static final boolean PINCH_ZOOM = true;
    private static final boolean EXIT_CONFIRM = true;
    private static final boolean OPEN_EXTERNAL = false;
    private static final boolean BOTTOM_NAV_FLOATING = false;
    private static final boolean CACHE_FIRST_OFFLINE = false;
    private static final boolean ASK_NOTIF = false;
    private static final boolean BRIDGE_ENABLED = true;
    private static final boolean APP_LOCK_BIO = false;
    private static final boolean VAULT_SEALED = true;
    private static final int CURRENT_VERSION_CODE = 1;
    private static final String UPDATE_FEED_URL = "";
    private static final String REMOTE_CONFIG_URL = "";
    private static final String OTA_BUNDLE_URL = "";
    private static final String OFFLINE_MESSAGE = GHVault.s(5);
    private static final String CUSTOM_CSS = "";
    private static final String CUSTOM_JS = "";
    private static final String ADMOB_APP_ID = "";
    private static final String ADMOB_BANNER_ID = "";
    private static final String ADMOB_INTER_ID = "";
    private static final String PREFS_NAME = "ghbuilder_app_prefs";
    private static final String LOCAL_NOTIF_CHANNEL = "ghbuilder_local";

    private static final int REQ_FILE = 1001;
    private static final int REQ_MEDIA = 1002;
    private static final int REQ_GEO = 1003;
    private static final int REQ_NOTIF = 1004;
    private static final int REQ_LOCK = 1005;

    private WebView webView;
    private ProgressBar progressBar;
    private View splashOverlay;
    private FrameLayout adBannerContainer;
    private LinearLayout bottomNavBar;
    private boolean appUnlocked = !APP_LOCK_BIO;
    private boolean hasFinishedInitialLoad = false;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingMediaRequest;
    private String pendingGeoOrigin;
    private GeolocationPermissions.Callback pendingGeoCallback;
    private float pullStartY = -1f;
    private boolean pullTriggered = false;
    private final List<ImageView> navIconViews = new ArrayList<>();
    private final List<TextView> navLabelViews = new ArrayList<>();
    private final List<String[]> navItems = new ArrayList<>();

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyWindowStyle(THEME_COLOR);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);

        FrameLayout stage = new FrameLayout(this);
        webView = new WebView(this);
        stage.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        int barHeight = Math.max(4, Math.round(3 * getResources().getDisplayMetrics().density));
        stage.addView(progressBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, barHeight, Gravity.TOP));

        if (SPLASH_ENABLED) {
            splashOverlay = buildSplashOverlay();
            stage.addView(splashOverlay, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        }

        shell.addView(stage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        if (!ADMOB_BANNER_ID.isEmpty()) {
            adBannerContainer = new FrameLayout(this);
            adBannerContainer.setBackgroundColor(Color.parseColor("#0f172a"));
            shell.addView(adBannerContainer, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }


        if (navItems.size() >= 2) {
            bottomNavBar = buildBottomNavBar();
            LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (BOTTOM_NAV_FLOATING) {
                int m = Math.round(12 * getResources().getDisplayMetrics().density);
                navLp.setMargins(m, Math.round(4 * getResources().getDisplayMetrics().density), m, m);
            }
            shell.addView(bottomNavBar, navLp);
        }

        setContentView(shell);

        if (Build.VERSION.SDK_INT >= 33) {
            try {
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                        this::handleBackAction);
            } catch (Throwable ignored) { }
        }

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setGeolocationEnabled(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(PINCH_ZOOM);
        settings.setSupportZoom(PINCH_ZOOM);
        settings.setDisplayZoomControls(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (CACHE_FIRST_OFFLINE) {
            settings.setCacheMode(isNetworkAvailable() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK);
        }
        String effectiveInitialUrl = resolveEffectiveStartUrl();
        if (effectiveInitialUrl.startsWith("file://")) {
            settings.setAllowFileAccessFromFileURLs(true);
            settings.setAllowUniversalAccessFromFileURLs(true);
        }
        

        if (BRIDGE_ENABLED) {
            webView.addJavascriptInterface(new GHBridge(), "GHBridge");
        }

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        if (PULL_TO_REFRESH) {
            webView.setOnTouchListener((v, ev) -> {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    pullStartY = webView.getScrollY() == 0 ? ev.getY() : -1f;
                    pullTriggered = false;
                } else if (action == MotionEvent.ACTION_MOVE && pullStartY >= 0 && !pullTriggered) {
                    if (webView.getScrollY() == 0 && (ev.getY() - pullStartY) > 180f) {
                        pullTriggered = true;
                        Toast.makeText(MainActivity.this, "Refreshing...", Toast.LENGTH_SHORT).show();
                        webView.reload();
                    }
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    pullStartY = -1f;
                    pullTriggered = false;
                }
                return false;
            });
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) return super.shouldInterceptRequest(view, request);
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.US) : "";
                String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";
                if ("https".equals(scheme) && "appassets.ghb.local".equals(host)) {
                    Map<String, String> headers = new HashMap<>();
                    headers.put("Access-Control-Allow-Origin", "*");
                    headers.put("Cache-Control", "no-store");
                    if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
                        return new WebResourceResponse("text/plain", "UTF-8", 204, "No Content", headers, new ByteArrayInputStream(new byte[0]));
                    }
                    GHVault.AssetHit hit = GHVault.openAsset(MainActivity.this, uri.getPath());
                    if (hit != null && hit.stream != null) {
                        String mime = GHVault.mime(hit.path);
                        return new WebResourceResponse(mime, GHVault.encoding(mime), 200, "OK", headers, hit.stream);
                    }
                    return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", headers, new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null) return false;
                Uri uri = request.getUrl();
                if (uri == null) return false;
                if (Build.VERSION.SDK_INT >= 21 && !request.isForMainFrame()) {
                    return false;
                }
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.US) : "";
                if ("http".equals(scheme) || "https".equals(scheme) || "file".equals(scheme)
                        || "about".equals(scheme) || "data".equals(scheme) || "blob".equals(scheme)) {
                    if (OPEN_EXTERNAL && ("http".equals(scheme) || "https".equals(scheme))) {
                        String reqHost = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";
                        if (!isOwnOrAllowedHost(reqHost)) {
                            boolean initialAutoRedirect = Build.VERSION.SDK_INT >= 21 && !request.hasGesture() && !hasFinishedInitialLoad;
                            if (!initialAutoRedirect) {
                                openUriExternally(uri);
                                return true;
                            }
                        }
                    }
                    return false;
                }
                if ("intent".equals(scheme)) {
                    try {
                        Intent intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                        if (intent != null && intent.resolveActivity(getPackageManager()) != null) {
                            startActivity(intent);
                            return true;
                        }
                        String fallback = intent != null ? intent.getStringExtra("browser_fallback_url") : null;
                        if (fallback != null && !fallback.isEmpty()) {
                            view.loadUrl(fallback);
                            return true;
                        }
                    } catch (Exception ignored) { }
                    return true;
                }
                openUriExternally(uri);
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (url != null && !"about:blank".equals(url) && !url.startsWith("data:")) {
                    hasFinishedInitialLoad = true;
                }
                dismissSplash();
                if (!CUSTOM_CSS.isEmpty()) {
                    String cssJs = "(function(){var s=document.getElementById('ghb-css');if(!s){s=document.createElement('style');s.id='ghb-css';document.head.appendChild(s);}s.textContent=" + JSONObject.quote(CUSTOM_CSS) + ";})();";
                    view.evaluateJavascript(cssJs, null);
                }
                if (!CUSTOM_JS.isEmpty()) {
                    view.evaluateJavascript(CUSTOM_JS, null);
                }
                updateActiveTabHighlight(url);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (Build.VERSION.SDK_INT >= 23 && request != null && request.isForMainFrame()) {
                    dismissSplash();
                    String retry = "<!doctype html><html><head><meta charset='utf-8'>"
                            + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                            + "<style>body{font-family:sans-serif;display:grid;place-items:center;min-height:100vh;margin:0;background:#f4f6fb;color:#0f172a;text-align:center;padding:24px}"
                            + ".card{max-width:340px;background:#fff;padding:24px;border-radius:18px;box-shadow:0 8px 28px rgba(15,23,42,.08)}"
                            + "button{padding:12px 24px;border:0;border-radius:10px;background:" + THEME_COLOR + ";color:#fff;font-size:16px;font-weight:600;margin-top:14px;width:100%}</style>"
                            + "</head><body><div class='card'><h2>" + escapeHtml(APP_NAME) + "</h2><p>" + escapeHtml(OFFLINE_MESSAGE) + "</p>"
                            + "<button onclick=\"location.href=" + escapeHtml(JSONObject.quote(START_URL)).replace("\"", "&quot;") + "\">Retry</button></div></body></html>";
                    view.loadDataWithBaseURL(null, retry, "text/html", "utf-8", null);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress >= 85) dismissSplash();
                if (newProgress >= 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    if (progressBar.getVisibility() != View.VISIBLE) progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                }
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                if (resultMsg == null) return false;
                WebView temp = new WebView(MainActivity.this);
                temp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                        Uri u = req != null ? req.getUrl() : null;
                        if (u != null) {
                            String scheme = u.getScheme() != null ? u.getScheme().toLowerCase(Locale.US) : "";
                            String host = u.getHost() != null ? u.getHost().toLowerCase(Locale.US) : "";
                            if (OPEN_EXTERNAL && ("http".equals(scheme) || "https".equals(scheme)) && !isOwnOrAllowedHost(host)) {
                                openUriExternally(u);
                            } else if ("http".equals(scheme) || "https".equals(scheme)) {
                                webView.loadUrl(u.toString());
                            } else {
                                openUriExternally(u);
                            }
                        }
                        v.destroy();
                        return true;
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(temp);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> handleMediaPermission(request));
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                handleGeoPermission(origin, callback);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE);
                    return true;
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
                try {
                    if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                        DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                        if (dm != null) {
                            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                            if (mimetype != null) req.setMimeType(mimetype);
                            req.addRequestHeader("User-Agent", userAgent);
                            String fname = URLUtil.guessFileName(url, contentDisposition, mimetype);
                            req.setTitle(fname);
                            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fname);
                            dm.enqueue(req);
                            Toast.makeText(MainActivity.this, "Downloading " + fname, Toast.LENGTH_SHORT).show();
                            return;
                        }
                    }
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception e) {
                    openUriExternally(Uri.parse(url));
                }
            }
        });

        if (ASK_NOTIF && Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
            }
        }

        if (!ADMOB_APP_ID.isEmpty()) {
            initAdMobOptional();
        }
        if (!UPDATE_FEED_URL.isEmpty()) {
            fetchRemoteJsonFeed(UPDATE_FEED_URL);
        }
        if (!REMOTE_CONFIG_URL.isEmpty() && !REMOTE_CONFIG_URL.equals(UPDATE_FEED_URL)) {
            fetchRemoteJsonFeed(REMOTE_CONFIG_URL);
        }
        if (!OTA_BUNDLE_URL.isEmpty()) {
            syncOtaWebBundle();
        }

        String deepUrl = extractLaunchUrl(getIntent());
        if (APP_LOCK_BIO && !appUnlocked) {
            promptDeviceUnlock(savedInstanceState, deepUrl);
        } else if (savedInstanceState != null && deepUrl == null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(deepUrl != null ? deepUrl : effectiveInitialUrl);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String deepUrl = extractLaunchUrl(intent);
        if (deepUrl != null && webView != null && appUnlocked) {
            webView.loadUrl(deepUrl);
        }
    }

    private String resolveEffectiveStartUrl() {
        File otaIndex = new File(new File(getFilesDir(), "ota_www"), "index.html");
        if (otaIndex.isFile() && (START_URL.startsWith("file://") || START_URL.startsWith("https://appassets.ghb.local/"))) {
            return Uri.fromFile(otaIndex).toString();
        }
        return START_URL;
    }

    private String extractLaunchUrl(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return null;
        Uri data = intent.getData();
        if (data == null) return null;
        String s = data.toString();
        return (s.startsWith("http://") || s.startsWith("https://")) ? s : null;
    }

    private static String baseDomain(String host) {
        if (host == null) return "";
        String h = host.toLowerCase(Locale.US);
        if (h.startsWith("www.")) h = h.substring(4);
        else if (h.startsWith("m.")) h = h.substring(2);
        else if (h.startsWith("mobile.")) h = h.substring(7);
        return h;
    }

    private boolean isOwnOrAllowedHost(String reqHost) {
        if (reqHost == null || reqHost.isEmpty()) return false;
        String req = reqHost.toLowerCase(Locale.US);
        if (VAULT_SEALED && "appassets.ghb.local".equals(req)) {
            return true;
        }
        String reqBase = baseDomain(req);
        if (!START_HOST.isEmpty()) {
            String startBase = baseDomain(START_HOST);
            if (req.equals(START_HOST) || req.endsWith("." + START_HOST) || reqBase.equals(startBase)) {
                return true;
            }
        }
        for (String rule : ALLOWED_DOMAINS) {
            if (rule == null || rule.isEmpty()) continue;
            if (rule.startsWith("*.")) {
                String root = rule.substring(2);
                if (req.equals(root) || req.endsWith("." + root)) return true;
            } else if (req.equals(rule) || req.endsWith("." + rule)) {
                return true;
            }
        }
        return false;
    }

    private void openUriExternally(Uri uri) {
        if (uri == null) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException ignored) { }
    }

    @SuppressWarnings("deprecation")
    private boolean isNetworkAvailable() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            if (Build.VERSION.SDK_INT >= 23) {
                Network nw = cm.getActiveNetwork();
                if (nw == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(nw);
                return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            }
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception e) {
            return true;
        }
    }

    private View buildSplashOverlay() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        try {
            box.setBackgroundColor(Color.parseColor(SPLASH_BG));
        } catch (Exception e) {
            box.setBackgroundColor(Color.parseColor("#2563eb"));
        }
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        ImageView logo = new ImageView(this);
        int iconRes = getApplicationInfo().icon;
        if (iconRes != 0) logo.setImageResource(iconRes);
        int iconSize = Math.round(88 * getResources().getDisplayMetrics().density);
        box.addView(logo, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView title = new TextView(this);
        title.setText(APP_NAME);
        title.setTextSize(20f);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setTextColor(isLightColor(SPLASH_BG) ? Color.parseColor("#0f172a") : Color.WHITE);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Math.round(14 * getResources().getDisplayMetrics().density);
        box.addView(title, tp);
        return box;
    }

    private void dismissSplash() {
        if (splashOverlay == null || splashOverlay.getVisibility() == View.GONE) return;
        splashOverlay.animate().alpha(0f).setDuration(220).withEndAction(() -> splashOverlay.setVisibility(View.GONE)).start();
    }

    private LinearLayout buildBottomNavBar() {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setElevation(BOTTOM_NAV_FLOATING ? 12f * d : 8f);
        if (BOTTOM_NAV_FLOATING) {
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(Color.parseColor("#ffffff"));
            pill.setCornerRadius(24f * d);
            pill.setStroke(Math.max(1, Math.round(d)), Color.parseColor("#e2e8f0"));
            bar.setBackground(pill);
            bar.setPadding(Math.round(8 * d), Math.round(4 * d), Math.round(8 * d), Math.round(4 * d));
        } else {
            bar.setBackgroundColor(Color.parseColor("#ffffff"));
        }

        int activeColor = parseSafeColor(THEME_COLOR, Color.BLUE);
        int mutedColor = Color.parseColor("#64748b");
        int iconSize = Math.round(20 * d);
        int padV = Math.round(8 * d);

        for (int i = 0; i < navItems.size(); i++) {
            final String[] item = navItems.get(i);
            LinearLayout tab = new LinearLayout(this);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(Math.round(4 * d), padV, Math.round(4 * d), padV);

            ImageView iv = new ImageView(this);
            String iconKey = item.length > 2 ? item[2] : "home";
            int drw = getResources().getIdentifier("ic_nav_" + iconKey, "drawable", getPackageName());
            if (drw != 0) iv.setImageResource(drw);
            iv.setColorFilter(i == 0 ? activeColor : mutedColor);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            ivLp.bottomMargin = Math.round(2 * d);
            tab.addView(iv, ivLp);

            TextView tv = new TextView(this);
            tv.setText(item[0]);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setTextSize(11.5f);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setTextColor(i == 0 ? activeColor : mutedColor);
            tab.addView(tv, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            final int idx = i;
            tab.setOnClickListener(v -> {
                String target = item[1];
                if (target != null && !target.isEmpty()) {
                    if (!target.contains("://") && START_URL.startsWith("http")) {
                        try {
                            URL base = new URL(START_URL);
                            target = new URL(base, target).toString();
                        } catch (Exception ignored) { }
                    }
                    highlightTabIndex(idx);
                    webView.loadUrl(target);
                }
            });
            navIconViews.add(iv);
            navLabelViews.add(tv);
            bar.addView(tab, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bar;
    }

    private void highlightTabIndex(int activeIdx) {
        int active = parseSafeColor(THEME_COLOR, Color.BLUE);
        int muted = Color.parseColor("#64748b");
        for (int i = 0; i < navLabelViews.size(); i++) {
            int color = (i == activeIdx) ? active : muted;
            navLabelViews.get(i).setTextColor(color);
            if (i < navIconViews.size()) navIconViews.get(i).setColorFilter(color);
        }
    }

    private void updateActiveTabHighlight(String url) {
        if (url == null || navLabelViews.isEmpty()) return;
        for (int i = 0; i < navItems.size(); i++) {
            String target = navItems.get(i)[1];
            if (target != null && !target.isEmpty() && url.contains(target)) {
                highlightTabIndex(i);
                return;
            }
        }
    }

    private void promptDeviceUnlock(Bundle savedInstanceState, String deepUrl) {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km == null || !km.isKeyguardSecure()) {
            appUnlocked = true;
            if (savedInstanceState != null && deepUrl == null) webView.restoreState(savedInstanceState);
            else webView.loadUrl(deepUrl != null ? deepUrl : resolveEffectiveStartUrl());
            return;
        }
        Intent intent = km.createConfirmDeviceCredentialIntent(APP_NAME, "Unlock to continue");
        if (intent != null) {
            try {
                startActivityForResult(intent, REQ_LOCK);
                return;
            } catch (Exception ignored) { }
        }
        appUnlocked = true;
        webView.loadUrl(deepUrl != null ? deepUrl : resolveEffectiveStartUrl());
    }

    private void initAdMobOptional() {
        try {
            Class<?> adsCls = Class.forName("com.google.android.gms.ads.MobileAds");
            Method initM = adsCls.getMethod("initialize", Context.class);
            initM.invoke(null, this);

            if (!ADMOB_BANNER_ID.isEmpty() && adBannerContainer != null) {
                Class<?> adViewCls = Class.forName("com.google.android.gms.ads.AdView");
                Class<?> adSizeCls = Class.forName("com.google.android.gms.ads.AdSize");
                Class<?> adReqCls = Class.forName("com.google.android.gms.ads.AdRequest");
                Class<?> adReqBuilderCls = Class.forName("com.google.android.gms.ads.AdRequest$Builder");
                View adView = (View) adViewCls.getConstructor(Context.class).newInstance(this);
                adViewCls.getMethod("setAdUnitId", String.class).invoke(adView, ADMOB_BANNER_ID);
                Object bannerSize = adSizeCls.getField("BANNER").get(null);
                adViewCls.getMethod("setAdSize", adSizeCls).invoke(adView, bannerSize);
                Object builder = adReqBuilderCls.getConstructor().newInstance();
                Object req = adReqBuilderCls.getMethod("build").invoke(builder);
                adBannerContainer.addView(adView, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                adViewCls.getMethod("loadAd", adReqCls).invoke(adView, req);
            }
        } catch (Throwable ignored) { }
    }

    private void fetchRemoteJsonFeed(String feedUrl) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(feedUrl).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("Accept", "application/json");
                if (conn.getResponseCode() != 200) return;
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                JSONObject json = new JSONObject(sb.toString());
                if (json.optBoolean("maintenanceMode", false)) {
                    String mMsg = json.optString("maintenanceMessage", APP_NAME + " is currently under maintenance.");
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(APP_NAME)
                                .setMessage(mMsg)
                                .setCancelable(false)
                                .setPositiveButton("Exit", (d, w) -> finish())
                                .show();
                    });
                    return;
                }
                int remoteCode = json.optInt("versionCode", 0);
                String dlUrl = json.optString("apkUrl", json.optString("html_url", ""));
                if (remoteCode > CURRENT_VERSION_CODE && !dlUrl.isEmpty()) {
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Update Available")
                                .setMessage(APP_NAME + " has a newer version available.")
                                .setPositiveButton("Update", (d, w) -> openUriExternally(Uri.parse(dlUrl)))
                                .setNegativeButton("Later", null)
                                .show();
                    });
                    return;
                }
                String noticeMsg = json.optString("noticeMessage", "");
                if (!noticeMsg.isEmpty()) {
                    String noticeTitle = json.optString("noticeTitle", APP_NAME);
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(noticeTitle)
                                .setMessage(noticeMsg)
                                .setPositiveButton("OK", null)
                                .show();
                    });
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void syncOtaWebBundle() {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(OTA_BUNDLE_URL).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("Accept", "application/json");
                if (conn.getResponseCode() != 200) return;
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                JSONObject json = new JSONObject(sb.toString());
                int remoteVer = json.optInt("version", 0);
                String zipUrl = json.optString("bundleUrl", "");
                if (remoteVer <= 0 || zipUrl.isEmpty()) return;
                SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                int currentOtaVer = sp.getInt("ota_ver", 0);
                if (remoteVer <= currentOtaVer) return;

                HttpURLConnection zc = (HttpURLConnection) new URL(zipUrl).openConnection();
                zc.setConnectTimeout(10000);
                zc.setReadTimeout(20000);
                if (zc.getResponseCode() != 200) {
                    zc.disconnect();
                    return;
                }
                File otaStage = new File(getFilesDir(), "ota_www_tmp");
                deleteRecursive(otaStage);
                otaStage.mkdirs();
                String stageCanon = otaStage.getCanonicalPath() + File.separator;
                try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(zc.getInputStream()))) {
                    ZipEntry entry;
                    byte[] buf = new byte[8192];
                    while ((entry = zis.getNextEntry()) != null) {
                        File target = new File(otaStage, entry.getName());
                        String targetCanon = target.getCanonicalPath();
                        if (!targetCanon.startsWith(stageCanon)) continue;
                        if (entry.isDirectory()) {
                            target.mkdirs();
                        } else {
                            File parent = target.getParentFile();
                            if (parent != null) parent.mkdirs();
                            try (FileOutputStream fos = new FileOutputStream(target)) {
                                int n;
                                while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                            }
                        }
                        zis.closeEntry();
                    }
                }
                zc.disconnect();
                File idx = new File(otaStage, "index.html");
                if (idx.isFile()) {
                    File finalDir = new File(getFilesDir(), "ota_www");
                    deleteRecursive(finalDir);
                    if (otaStage.renameTo(finalDir)) {
                        sp.edit().putInt("ota_ver", remoteVer).apply();
                        if (START_URL.startsWith("file://") || START_URL.startsWith("https://appassets.ghb.local/")) {
                            String otaUrl = Uri.fromFile(new File(finalDir, "index.html")).toString();
                            runOnUiThread(() -> {
                                if (!isFinishing() && webView != null) webView.loadUrl(otaUrl);
                            });
                        }
                    }
                } else {
                    deleteRecursive(otaStage);
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursive(c);
        }
        f.delete();
    }

    private class GHBridge {
        @JavascriptInterface
        public boolean isNativeApp() {
            return true;
        }

        @JavascriptInterface
        public void toast(String msg) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, msg != null ? msg : "", Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            int dur = Math.max(10, Math.min(2000, ms));
            try {
                Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (v == null) return;
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE));
                else v.vibrate(dur);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void share(String title, String text, String url) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                if (title != null && !title.isEmpty()) i.putExtra(Intent.EXTRA_SUBJECT, title);
                String body = (text != null ? text : "") + (url != null && !url.isEmpty() ? "\n" + url : "");
                i.putExtra(Intent.EXTRA_TEXT, body.trim());
                try { startActivity(Intent.createChooser(i, title != null ? title : APP_NAME)); }
                catch (Exception ignored) { }
            });
        }

        @JavascriptInterface
        public void copy(String text) {
            runOnUiThread(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null && text != null) {
                    cm.setPrimaryClip(ClipData.newPlainText(APP_NAME, text));
                }
            });
        }

        @JavascriptInterface
        public void openExternal(String url) {
            if (url == null || url.trim().isEmpty()) return;
            runOnUiThread(() -> openUriExternally(Uri.parse(url.trim())));
        }

        @JavascriptInterface
        public void notify(String title, String body) {
            runOnUiThread(() -> {
                try {
                    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                    if (nm == null) return;
                    if (Build.VERSION.SDK_INT >= 26) {
                        NotificationChannel ch = new NotificationChannel(LOCAL_NOTIF_CHANNEL, "App Alerts", NotificationManager.IMPORTANCE_DEFAULT);
                        nm.createNotificationChannel(ch);
                    }
                    Notification.Builder b = Build.VERSION.SDK_INT >= 26
                            ? new Notification.Builder(MainActivity.this, LOCAL_NOTIF_CHANNEL)
                            : new Notification.Builder(MainActivity.this);
                    b.setContentTitle(title != null && !title.isEmpty() ? title : APP_NAME)
                            .setContentText(body != null ? body : "")
                            .setSmallIcon(android.R.drawable.ic_dialog_info)
                            .setAutoCancel(true);
                    nm.notify((int) (System.currentTimeMillis() & 0xfffffff), b.build());
                } catch (Exception ignored) { }
            });
        }

        @JavascriptInterface
        public int batteryLevel() {
            try {
                BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
                return bm != null ? bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) : -1;
            } catch (Exception e) {
                return -1;
            }
        }

        @JavascriptInterface
        public boolean isOnline() {
            return isNetworkAvailable();
        }

        @JavascriptInterface
        public void setStatusBarColor(String hex) {
            if (hex == null) return;
            runOnUiThread(() -> applyWindowStyle(hex));
        }

        @JavascriptInterface
        public boolean torch(boolean on) {
            try {
                if (Build.VERSION.SDK_INT < 23) return false;
                CameraManager cam = (CameraManager) getSystemService(CAMERA_SERVICE);
                if (cam == null) return false;
                String[] ids = cam.getCameraIdList();
                if (ids.length == 0) return false;
                cam.setTorchMode(ids[0], on);
                return true;
            } catch (Throwable e) {
                return false;
            }
        }

        @JavascriptInterface
        public String deviceInfo() {
            try {
                JSONObject o = new JSONObject();
                o.put("appName", APP_NAME);
                o.put("packageName", getPackageName());
                o.put("versionCode", CURRENT_VERSION_CODE);
                o.put("sdk", Build.VERSION.SDK_INT);
                o.put("model", Build.MODEL);
                o.put("online", isNetworkAvailable());
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }
    }

    private static boolean isLightColor(String hex) {
        try {
            int color = Color.parseColor(hex);
            double lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
            return lum > 0.65;
        } catch (Exception e) {
            return false;
        }
    }

    private static int parseSafeColor(String hex, int fallback) {
        try { return Color.parseColor(hex); } catch (Exception e) { return fallback; }
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @SuppressWarnings("deprecation")
    private void applyWindowStyle(String hexColor) {
        try {
            int color = Color.parseColor(hexColor);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            getWindow().setStatusBarColor(color);
            boolean lightBg = isLightColor(hexColor);
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController wc = getWindow().getInsetsController();
                if (wc != null) {
                    wc.setSystemBarsAppearance(
                            lightBg ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0,
                            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                    if (FULLSCREEN) wc.hide(WindowInsets.Type.statusBars());
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                View decor = getWindow().getDecorView();
                int flags = decor.getSystemUiVisibility();
                if (lightBg) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                decor.setSystemUiVisibility(flags);
            }
        } catch (Exception ignored) { }
        if (FULLSCREEN && Build.VERSION.SDK_INT < 30) {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
    }

    private boolean hasPerm(String perm) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private void handleMediaPermission(PermissionRequest request) {
        if (Build.VERSION.SDK_INT < 23) {
            request.grant(request.getResources());
            return;
        }
        List<String> needed = new ArrayList<>();
        for (String r : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r) && !hasPerm(Manifest.permission.CAMERA)) {
                needed.add(Manifest.permission.CAMERA);
            } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r) && !hasPerm(Manifest.permission.RECORD_AUDIO)) {
                needed.add(Manifest.permission.RECORD_AUDIO);
            }
        }
        if (needed.isEmpty()) {
            request.grant(request.getResources());
            return;
        }
        if (pendingMediaRequest != null) pendingMediaRequest.deny();
        pendingMediaRequest = request;
        requestPermissions(needed.toArray(new String[0]), REQ_MEDIA);
    }

    private void handleGeoPermission(String origin, GeolocationPermissions.Callback callback) {
        if (hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) || hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            callback.invoke(origin, true, false);
            return;
        }
        pendingGeoOrigin = origin;
        pendingGeoCallback = callback;
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_GEO);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MEDIA && pendingMediaRequest != null) {
            boolean ok = grantResults.length > 0;
            for (int g : grantResults) {
                if (g != PackageManager.PERMISSION_GRANTED) { ok = false; break; }
            }
            if (ok) pendingMediaRequest.grant(pendingMediaRequest.getResources());
            else pendingMediaRequest.deny();
            pendingMediaRequest = null;
        } else if (requestCode == REQ_GEO && pendingGeoCallback != null) {
            boolean ok = false;
            for (int g : grantResults) {
                if (g == PackageManager.PERMISSION_GRANTED) { ok = true; break; }
            }
            pendingGeoCallback.invoke(pendingGeoOrigin, ok, false);
            pendingGeoOrigin = null;
            pendingGeoCallback = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
        } else if (requestCode == REQ_LOCK) {
            if (resultCode == RESULT_OK) {
                appUnlocked = true;
                String deepUrl = extractLaunchUrl(getIntent());
                webView.loadUrl(deepUrl != null ? deepUrl : resolveEffectiveStartUrl());
            } else {
                finish();
            }
        }
    }

    private void handleBackAction() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else if (EXIT_CONFIRM) {
            new AlertDialog.Builder(this)
                    .setTitle(APP_NAME)
                    .setMessage("Do you want to exit the app?")
                    .setPositiveButton("Exit", (d, w) -> finish())
                    .setNegativeButton("Stay", null)
                    .show();
        } else {
            finish();
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBackAction();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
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
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
