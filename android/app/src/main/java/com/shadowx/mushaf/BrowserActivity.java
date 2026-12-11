package com.shadowx.mushaf;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.SafeBrowsingResponse;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.URLUtil;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

public class BrowserActivity extends Activity {
    private static final int FILE_PICKER = 710;
    private static final int SITE_PERMISSION_REQUEST = 711;
    private static final int GEOLOCATION_REQUEST = 712;
    private static final int MAX_TABS = 12;

    private final ArrayList<BrowserTab> tabs = new ArrayList<>();
    private LinearLayout root;
    private LinearLayout tabsRow;
    private FrameLayout webContainer;
    private EditText address;
    private ProgressBar progress;
    private TextView backButton;
    private TextView forwardButton;
    private TextView reloadButton;
    private TextView engineButton;
    private ValueCallback<Uri[]> fileCallback;
    private int activeIndex = -1;
    private String searchEngine = "Google";
    private SharedPreferences preferences;

    private PermissionRequest pendingWebPermission;
    private AlertDialog pendingWebPermissionDialog;
    private String[] pendingWebResources = new String[0];
    private String[] pendingAndroidPermissions = new String[0];

    private GeolocationPermissions.Callback pendingGeoCallback;
    private String pendingGeoOrigin;
    private AlertDialog pendingGeoDialog;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private FrameLayout fullscreenContainer;
    private int previousSystemUiVisibility;

    private static final class BrowserTab {
        WebView view;
        String title = "تبويب جديد";
        String url = "https://www.google.com";
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(5, 5, 5));
        getWindow().setNavigationBarColor(Color.rgb(5, 5, 5));
        preferences = getSharedPreferences("bayerl_browser", MODE_PRIVATE);
        searchEngine = preferences.getString("engine", "Google");
        buildInterface();
        addTab("https://www.google.com", true);
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(12));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private TextView tool(String label, Runnable action, int widthDp) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(Color.WHITE);
        view.setTextSize(15);
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(Color.rgb(28, 28, 28), Color.rgb(62, 62, 62)));
        view.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            widthDp == 0 ? -2 : dp(widthDp), dp(42));
        lp.setMargins(dp(2), dp(3), dp(2), dp(3));
        view.setLayoutParams(lp);
        view.setPadding(dp(6), 0, dp(6), 0);
        return view;
    }

    private void buildInterface() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(4), dp(5), dp(4), dp(3));
        toolbar.setBackgroundColor(Color.rgb(8, 8, 8));

        backButton = tool("‹", this::goBack, 34);
        forwardButton = tool("›", this::goForward, 34);
        reloadButton = tool("↻", this::reload, 34);
        toolbar.addView(backButton);
        toolbar.addView(forwardButton);
        toolbar.addView(reloadButton);

        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextColor(Color.WHITE);
        address.setHintTextColor(Color.LTGRAY);
        address.setHint("ابحث أو اكتب عنوان موقع");
        address.setTextSize(14);
        address.setPadding(dp(10), 0, dp(10), 0);
        address.setSelectAllOnFocus(true);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setBackground(rounded(Color.rgb(25, 25, 25), Color.rgb(66, 66, 66)));
        LinearLayout.LayoutParams addressLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        addressLp.setMargins(dp(2), dp(3), dp(2), dp(3));
        toolbar.addView(address, addressLp);
        toolbar.addView(tool("اذهب", this::goAddress, 48));
        toolbar.addView(tool("⋮", this::showBrowserMenu, 36));

        address.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE) {
                goAddress();
                return true;
            }
            return false;
        });
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView tabsScroll = new HorizontalScrollView(this);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsRow = new LinearLayout(this);
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        tabsRow.setPadding(dp(5), dp(2), dp(5), dp(2));
        tabsScroll.addView(tabsRow, new HorizontalScrollView.LayoutParams(-2, -2));
        tabsScroll.setBackgroundColor(Color.rgb(14, 14, 14));
        root.addView(tabsScroll, new LinearLayout.LayoutParams(-1, dp(48)));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(0);
        progress.setVisibility(View.GONE);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        webContainer = new FrameLayout(this);
        webContainer.setBackgroundColor(Color.BLACK);
        root.addView(webContainer, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(dp(3), dp(4), dp(3), dp(5));
        bottom.setBackgroundColor(Color.rgb(10, 10, 10));
        engineButton = tool("Google ▾", this::chooseEngine, 0);
        bottom.addView(engineButton, new LinearLayout.LayoutParams(0, dp(42), 1f));
        bottom.addView(tool("☆ حفظ", this::addBookmark, 0),
            new LinearLayout.LayoutParams(0, dp(42), 1f));
        bottom.addView(tool("المحفوظات", this::showBookmarks, 0),
            new LinearLayout.LayoutParams(0, dp(42), 1f));
        bottom.addView(tool("السجل", this::showHistory, 0),
            new LinearLayout.LayoutParams(0, dp(42), 1f));
        bottom.addView(tool("التنزيلات", this::showDownloads, 0),
            new LinearLayout.LayoutParams(0, dp(42), 1f));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, -2));

        root.addView(tool("⌂  العودة إلى بايرل", this::finish, 0),
            new LinearLayout.LayoutParams(-1, dp(38)));
        setContentView(root);
        refreshEngineButton();
    }

    private void showBrowserMenu() {
        String[] options = {
            "فتح الصفحة الحالية في تطبيق أو متصفح خارجي",
            "علامة تبويب جديدة",
            "مشاركة رابط الصفحة",
            "معلومات الموقع والاتصال"
        };
        new AlertDialog.Builder(this)
            .setTitle("خيارات المتصفح")
            .setItems(options, (dialog, which) -> {
                if (which == 0) openCurrentExternally();
                else if (which == 1) addTab("https://www.google.com", true);
                else if (which == 2) shareCurrentPage();
                else showSiteInformation();
            })
            .setNegativeButton("إغلاق", null)
            .show();
    }

    private void addTab(String initialUrl, boolean load) {
        if (tabs.size() >= MAX_TABS) {
            Toast.makeText(this, "وصلت إلى الحد الأقصى: " + MAX_TABS + " تبويباً",
                Toast.LENGTH_SHORT).show();
            return;
        }
        BrowserTab tab = new BrowserTab();
        tab.url = initialUrl;
        tab.view = new WebView(this);
        configureWebView(tab);
        tabs.add(tab);
        switchTab(tabs.size() - 1);
        if (load) tab.view.loadUrl(initialUrl);
    }

    private void configureWebView(BrowserTab tab) {
        WebView view = tab.view;
        view.setBackgroundColor(Color.WHITE);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setGeolocationEnabled(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            settings.setSafeBrowsingEnabled(true);
        }

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(view, true);

        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView webView, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                String targetUrl = request.getUrl().toString();
                if (isGoogleAuthenticationUrl(targetUrl)) {
                    askToOpenAuthenticationExternally(targetUrl);
                    return true;
                }
                boolean userGesture = android.os.Build.VERSION.SDK_INT < 24 || request.hasGesture();
                return handleExternalNavigation(tab, targetUrl, userGesture);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView webView, String url) {
                if (isGoogleAuthenticationUrl(url)) {
                    askToOpenAuthenticationExternally(url);
                    return true;
                }
                return handleExternalNavigation(tab, url, true);
            }

            @Override
            public void onPageStarted(WebView webView, String url,
                    android.graphics.Bitmap favicon) {
                tab.url = url;
                if (isActive(tab)) {
                    updateAddress(url);
                    progress.setVisibility(View.VISIBLE);
                    progress.setProgress(5);
                    updateNavigationButtons();
                }
            }

            @Override
            public void onPageFinished(WebView webView, String url) {
                tab.url = url;
                String pageTitle = webView.getTitle();
                if (pageTitle != null && !pageTitle.trim().isEmpty()) {
                    tab.title = pageTitle;
                }
                saveHistory(tab.url, tab.title);
                if (isActive(tab)) {
                    updateAddress(url);
                    progress.setProgress(100);
                    progress.setVisibility(View.GONE);
                    renderTabs();
                    updateNavigationButtons();
                }
            }

            @Override
            public void onReceivedError(WebView webView, WebResourceRequest request,
                    WebResourceError error) {
                if (request.isForMainFrame() && isActive(tab)) {
                    progress.setVisibility(View.GONE);
                    showPageLoadError(tab, request.getUrl().toString(),
                        error == null ? "تعذر تحميل الصفحة." : error.getDescription().toString());
                }
            }

            @Override
            public void onReceivedHttpError(WebView webView, WebResourceRequest request,
                    android.webkit.WebResourceResponse response) {
                if (!request.isForMainFrame() || !isActive(tab) || response == null) return;
                int status = response.getStatusCode();
                if (status == 401 || status == 403 || status == 406 || status == 451) {
                    progress.setVisibility(View.GONE);
                    showPageLoadError(tab, request.getUrl().toString(),
                        "رفض الموقع الطلب برمز HTTP " + status
                        + ". قد يتطلب تسجيل دخول أو متصفحًا خارجيًا أو يفرض سياسة وصول خاصة.");
                }
            }


            @Override
            public void onReceivedSslError(WebView webView, SslErrorHandler handler,
                    SslError error) {
                handler.cancel();
                if (isActive(tab)) {
                    new AlertDialog.Builder(BrowserActivity.this)
                        .setTitle("تعذر التحقق من أمان الاتصال")
                        .setMessage("رفض بايرل الاتصال لأن شهادة الأمان للموقع غير موثوقة أو منتهية. "
                            + "لم يتم تجاوز التحذير. تحقق من التاريخ والوقت أو افتح موقعاً آخر.")
                        .setPositiveButton("حسنًا", null)
                        .show();
                }
            }

            @Override
            public void onSafeBrowsingHit(WebView webView, WebResourceRequest request,
                    int threatType, SafeBrowsingResponse callback) {
                if (android.os.Build.VERSION.SDK_INT >= 27) {
                    callback.backToSafety(true);
                }
                if (isActive(tab)) {
                    Toast.makeText(BrowserActivity.this,
                        "حظر Android صفحة صنّفها التصفح الآمن على أنها خطرة.",
                        Toast.LENGTH_LONG).show();
                }
            }
        });

        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView webView, int value) {
                if (isActive(tab)) {
                    progress.setProgress(value);
                    progress.setVisibility(value >= 100 ? View.GONE : View.VISIBLE);
                }
            }

            @Override
            public void onReceivedTitle(WebView webView, String title) {
                if (title != null && !title.trim().isEmpty()) tab.title = title;
                if (isActive(tab)) renderTabs();
            }

            @Override
            public boolean onCreateWindow(WebView webView, boolean isDialog,
                    boolean isUserGesture, android.os.Message resultMsg) {
                if (!isUserGesture || tabs.size() >= MAX_TABS) {
                    Toast.makeText(BrowserActivity.this,
                        "تعذر فتح تبويب منبثق؛ تحقق من حد التبويبات أو اضغط الرابط بنفسك.",
                        Toast.LENGTH_SHORT).show();
                    return false;
                }
                addTab("about:blank", false);
                BrowserTab newTab = tabs.get(tabs.size() - 1);
                WebView.WebViewTransport transport =
                    (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(newTab.view);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onCloseWindow(WebView webView) {
                closeActiveTab();
            }

            @Override
            public boolean onShowFileChooser(WebView webView,
                    ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    Intent picker = params.createIntent();
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    startActivityForResult(picker, FILE_PICKER);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    callback.onReceiveValue(null);
                    Toast.makeText(BrowserActivity.this,
                        "تعذر فتح منتقي الملفات. اختر الملف من مدير الملفات مباشرة.",
                        Toast.LENGTH_LONG).show();
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> askForWebsitePermission(request));
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                runOnUiThread(() -> cancelWebsitePermission(request));
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin,
                    GeolocationPermissions.Callback callback) {
                runOnUiThread(() -> askForGeolocation(origin, callback));
            }


            @Override
            public boolean onJsAlert(WebView webView, String url, String message,
                    android.webkit.JsResult result) {
                new AlertDialog.Builder(BrowserActivity.this)
                    .setTitle("رسالة من الموقع")
                    .setMessage(message)
                    .setPositiveButton("حسنًا", (d, w) -> result.confirm())
                    .setOnCancelListener(d -> result.cancel())
                    .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView webView, String url, String message,
                    android.webkit.JsResult result) {
                new AlertDialog.Builder(BrowserActivity.this)
                    .setTitle("تأكيد من الموقع")
                    .setMessage(message)
                    .setPositiveButton("موافق", (d, w) -> result.confirm())
                    .setNegativeButton("إلغاء", (d, w) -> result.cancel())
                    .setOnCancelListener(d -> result.cancel())
                    .show();
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView webView, String url, String message,
                    String defaultValue, android.webkit.JsPromptResult result) {
                EditText answer = new EditText(BrowserActivity.this);
                answer.setText(defaultValue == null ? "" : defaultValue);
                answer.setSingleLine(true);
                new AlertDialog.Builder(BrowserActivity.this)
                    .setTitle("إدخال من الموقع")
                    .setMessage(message)
                    .setView(answer)
                    .setPositiveButton("موافق", (d, w) -> result.confirm(answer.getText().toString()))
                    .setNegativeButton("إلغاء", (d, w) -> result.cancel())
                    .setOnCancelListener(d -> result.cancel())
                    .show();
                return true;
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                showFullscreenContent(view, callback);
            }

            @Override
            public void onHideCustomView() {
                hideFullscreenContent();
            }
        });

        view.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
            confirmDownload(url, userAgent, contentDisposition, mimeType));
    }

    private boolean isGoogleAuthenticationUrl(String rawUrl) {
        try {
            Uri uri = Uri.parse(rawUrl);
            String host = uri.getHost();
            if (host == null || !"accounts.google.com".equalsIgnoreCase(host)) return false;
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase();
            return path.contains("oauth") || path.contains("signin")
                || path.contains("servicelogin") || path.contains("identifier");
        } catch (Exception e) {
            return false;
        }
    }

    private void askToOpenAuthenticationExternally(String url) {
        new AlertDialog.Builder(this)
            .setTitle("تسجيل الدخول عبر Google")
            .setMessage("Google لا تسمح بإجراء OAuth داخل WebView المدمج. "
                + "سيُفتح تسجيل الدخول في متصفح Android الخارجي، دون محاولة تجاوز سياسة Google.")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("فتح المتصفح الخارجي",
                (dialog, which) -> launchExternalUrl(url))
            .show();
    }

    private boolean handleExternalNavigation(BrowserTab tab, String rawUrl,
            boolean userGesture) {
        Uri uri;
        try {
            uri = Uri.parse(rawUrl);
        } catch (Exception e) {
            return true;
        }

        String scheme = uri.getScheme();
        if (scheme == null) return true;
        if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
            if (userGesture && shouldDispatchToInstalledApp(rawUrl)) {
                launchExternalUrl(rawUrl);
                return true;
            }
            return false;
        }
        if ("about".equalsIgnoreCase(scheme)) return false;

        if ("javascript".equalsIgnoreCase(scheme)
                || "data".equalsIgnoreCase(scheme)
                || "file".equalsIgnoreCase(scheme)
                || "content".equalsIgnoreCase(scheme)
                || "blob".equalsIgnoreCase(scheme)) {
            Toast.makeText(this,
                "لم يفتح بايرل هذا النوع من الروابط داخل تطبيق آخر.",
                Toast.LENGTH_SHORT).show();
            return true;
        }

        if (!userGesture) {
            Toast.makeText(this,
                "تم منع محاولة فتح تطبيق خارجي دون ضغط مباشر من المستخدم.",
                Toast.LENGTH_SHORT).show();
            return true;
        }

        if ("intent".equalsIgnoreCase(scheme)) {
            openIntentUri(tab, rawUrl);
            return true;
        }

        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (Exception e) {
            if ("market".equalsIgnoreCase(scheme)) {
                String appId = uri.getQueryParameter("id");
                if (appId != null && appId.matches("[A-Za-z0-9._]+")) {
                    launchExternalUrl("https://play.google.com/store/apps/details?id="
                        + Uri.encode(appId));
                    return true;
                }
            }
            Toast.makeText(this,
                "لا يوجد تطبيق مثبت يتعامل مع هذا الرابط. استخدم رابط الموقع أو ثبّت التطبيق المناسب.",
                Toast.LENGTH_LONG).show();
        }
        return true;
    }


    // Verified Android App Links and user-selected HTTPS handlers are resolved by Android.
    // Ordinary browser handlers stay inside this WebView.
    private boolean shouldDispatchToInstalledApp(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            ResolveInfo resolved = getPackageManager().resolveActivity(
                intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (resolved == null || resolved.activityInfo == null) return false;

            String packageName = resolved.activityInfo.packageName;
            if (packageName == null || packageName.equals(getPackageName())) return false;

            String name = packageName.toLowerCase();
            String[] browserPackages = {
                "com.android.chrome", "com.chrome.beta", "com.chrome.dev",
                "com.google.android.apps.chrome", "com.sec.android.app.sbrowser",
                "org.mozilla.firefox", "org.mozilla.firefox_beta",
                "com.opera.browser", "com.opera.mini.native",
                "com.microsoft.emmx", "com.brave.browser",
                "com.duckduckgo.mobile.android", "com.vivaldi.browser",
                "com.yandex.browser", "com.kiwibrowser.browser",
                "com.android.browser", "com.UCMobile.intl",
                "com.android.intentresolver", "com.google.android.permissioncontroller"
            };
            for (String browserPackage : browserPackages) {
                if (browserPackage.equalsIgnoreCase(name)) return false;
            }
            String activityName = resolved.activityInfo.name == null
                ? "" : resolved.activityInfo.name.toLowerCase();
            return !activityName.contains("resolver");
        } catch (Exception e) {
            return false;
        }
    }

    private void openIntentUri(BrowserTab tab, String rawUrl) {
        String fallback = null;
        try {
            Intent parsed = Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME);
            fallback = parsed.getStringExtra("browser_fallback_url");
            Uri targetData = parsed.getData();
            String targetPackage = parsed.getPackage();

            if (targetData == null) {
                throw new IllegalArgumentException("رابط التطبيق لا يحتوي على عنوان صالح.");
            }

            Intent safeIntent = new Intent(Intent.ACTION_VIEW, targetData);
            safeIntent.addCategory(Intent.CATEGORY_BROWSABLE);
            if (targetPackage != null && targetPackage.matches("[A-Za-z0-9._]+")) {
                safeIntent.setPackage(targetPackage);
            }
            startActivity(safeIntent);
        } catch (Exception e) {
            if (isWebUrl(fallback)) {
                tab.view.loadUrl(fallback);
            } else {
                Toast.makeText(this,
                    "لم يتم العثور على التطبيق المرتبط بهذا الرابط.",
                    Toast.LENGTH_LONG).show();
            }
        }
    }

    private boolean isWebUrl(String value) {
        if (value == null) return false;
        try {
            Uri uri = Uri.parse(value);
            return uri.getHost() != null
                && ("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (Exception e) {
            return false;
        }
    }

    private void launchExternalUrl(String url) {
        if (!isWebUrl(url)) {
            Toast.makeText(this, "الرابط الخارجي غير صالح.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this,
                "لا يوجد متصفح خارجي مثبت لفتح هذا الرابط.",
                Toast.LENGTH_LONG).show();
        }
    }

    private void openCurrentExternally() {
        BrowserTab tab = activeTab();
        if (tab == null || !isWebUrl(tab.url)) {
            Toast.makeText(this, "لا توجد صفحة ويب صالحة لفتحها خارجياً.",
                Toast.LENGTH_SHORT).show();
            return;
        }
        launchExternalUrl(tab.url);
    }

    private void shareCurrentPage() {
        BrowserTab tab = activeTab();
        if (tab == null || !isWebUrl(tab.url)) return;
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, tab.url);
        try {
            startActivity(Intent.createChooser(share, "مشاركة رابط الصفحة"));
        } catch (Exception e) {
            Toast.makeText(this, "تعذرت مشاركة الرابط.", Toast.LENGTH_SHORT).show();
        }
    }

    private void showSiteInformation() {
        BrowserTab tab = activeTab();
        if (tab == null || tab.url == null) return;
        Uri uri = Uri.parse(tab.url);
        String scheme = uri.getScheme();
        boolean secure = "https".equalsIgnoreCase(scheme);
        String message = "العنوان:\n" + tab.url + "\n\n"
            + "الاتصال: " + (secure ? "HTTPS مشفر" : "غير مشفر أو صفحة داخلية") + "\n\n"
            + "تُحفظ ملفات Cookies لتسهيل تسجيل الدخول. لا تشارك كلمات المرور أو رموز التحقق مع أي جهة.";
        new AlertDialog.Builder(this)
            .setTitle("معلومات الصفحة")
            .setMessage(message)
            .setPositiveButton("حسنًا", null)
            .show();
    }

    private void showPageLoadError(BrowserTab tab, String url, String description) {
        if (isFinishing() || tab == null || !isActive(tab)) return;
        String message = "تعذر تحميل الصفحة داخل المتصفح المدمج.\n\n"
            + description
            + "\n\nقد يرفض الموقع WebView، أو يتطلب تسجيل دخول خارجيًا، أو يستخدم ميزة غير مدعومة. "
            + "جرّب فتحه في Chrome أو المتصفح الافتراضي دون تجاوز قيود الموقع.";
        new AlertDialog.Builder(this)
            .setTitle("تعذر فتح الموقع")
            .setMessage(message)
            .setNegativeButton("إغلاق", null)
            .setNeutralButton("إعادة المحاولة", (dialog, which) -> tab.view.reload())
            .setPositiveButton("فتح خارجياً", (dialog, which) -> launchExternalUrl(url))
            .show();
    }

    private void askForWebsitePermission(PermissionRequest request) {
        if (request == null) return;
        if (pendingWebPermission != null && pendingWebPermission != request) {
            try { pendingWebPermission.deny(); } catch (Exception ignored) { }
            clearWebsitePermissionState();
        }

        ArrayList<String> approvedResources = new ArrayList<>();
        ArrayList<String> androidPermissions = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        for (String resource : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                approvedResources.add(resource);
                androidPermissions.add(Manifest.permission.CAMERA);
                labels.add("الكاميرا");
            } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                approvedResources.add(resource);
                androidPermissions.add(Manifest.permission.RECORD_AUDIO);
                labels.add("الميكروفون");
            }
        }

        if (approvedResources.isEmpty()) {
            request.deny();
            return;
        }

        pendingWebPermission = request;
        pendingWebResources = approvedResources.toArray(new String[0]);
        pendingAndroidPermissions = unique(androidPermissions).toArray(new String[0]);

        String origin = request.getOrigin() == null ? "موقع غير معروف"
            : request.getOrigin().toString();
        String message = "الموقع التالي يطلب الوصول إلى: "
            + joinArabic(labels)
            + "\n\n" + origin
            + "\n\nلن يمنح بايرل الإذن إلا بعد موافقتك وموافقة Android. "
            + "سيقتصر الإذن على الموارد المطلوبة أعلاه.";
        pendingWebPermissionDialog = new AlertDialog.Builder(this)
            .setTitle("طلب صلاحية من موقع")
            .setMessage(message)
            .setNegativeButton("رفض", (dialog, which) -> denyPendingWebsitePermission())
            .setPositiveButton("سماح", (dialog, which) -> continueWebsitePermissionRequest())
            .setOnCancelListener(dialog -> denyPendingWebsitePermission())
            .create();
        pendingWebPermissionDialog.show();
    }

    private ArrayList<String> unique(List<String> values) {
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    private String joinArabic(List<String> values) {
        if (values.isEmpty()) return "صلاحية غير معروفة";
        if (values.size() == 1) return values.get(0);
        if (values.size() == 2) return values.get(0) + " و" + values.get(1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) out.append(i == values.size() - 1 ? " و" : "، ");
            out.append(values.get(i));
        }
        return out.toString();
    }

    private void continueWebsitePermissionRequest() {
        if (pendingWebPermission == null) return;
        ArrayList<String> missing = new ArrayList<>();
        for (String permission : pendingAndroidPermissions) {
            if (!hasAndroidPermission(permission)) missing.add(permission);
        }
        if (missing.isEmpty()) {
            grantPendingWebsitePermission();
            return;
        }
        pendingAndroidPermissions = missing.toArray(new String[0]);
        requestPermissions(pendingAndroidPermissions, SITE_PERMISSION_REQUEST);
    }

    private void grantPendingWebsitePermission() {
        PermissionRequest request = pendingWebPermission;
        String[] resources = pendingWebResources;
        clearWebsitePermissionState();
        if (request == null) return;

        ArrayList<String> grant = new ArrayList<>();
        for (String resource : resources) {
            String androidPermission = null;
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                androidPermission = Manifest.permission.CAMERA;
            } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                androidPermission = Manifest.permission.RECORD_AUDIO;
            }
            if (androidPermission != null && hasAndroidPermission(androidPermission)) {
                grant.add(resource);
            }
        }
        try {
            if (grant.isEmpty()) request.deny();
            else request.grant(grant.toArray(new String[0]));
        } catch (Exception ignored) { }
    }

    private void denyPendingWebsitePermission() {
        PermissionRequest request = pendingWebPermission;
        clearWebsitePermissionState();
        if (request != null) {
            try { request.deny(); } catch (Exception ignored) { }
        }
    }

    private void cancelWebsitePermission(PermissionRequest request) {
        if (pendingWebPermission == request) {
            if (pendingWebPermissionDialog != null) pendingWebPermissionDialog.dismiss();
            denyPendingWebsitePermission();
        }
    }

    private void clearWebsitePermissionState() {
        pendingWebPermission = null;
        pendingWebPermissionDialog = null;
        pendingWebResources = new String[0];
        pendingAndroidPermissions = new String[0];
    }

    private boolean hasAndroidPermission(String permission) {
        return android.os.Build.VERSION.SDK_INT < 23
            || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void askForGeolocation(String origin,
            GeolocationPermissions.Callback callback) {
        if (callback == null) return;
        if (pendingGeoCallback != null) {
            try { pendingGeoCallback.invoke(pendingGeoOrigin, false, false); }
            catch (Exception ignored) { }
        }
        pendingGeoCallback = callback;
        pendingGeoOrigin = origin;

        String message = "الموقع التالي يطلب معرفة موقعك الجغرافي:\n\n"
            + origin
            + "\n\nلن يرسل بايرل موقعك إلا بعد موافقتك، ثم موافقة Android. "
            + "يمكنك رفض الطلب ومتابعة استخدام الموقع دون مشاركة موقعك.";
        pendingGeoDialog = new AlertDialog.Builder(this)
            .setTitle("طلب الموقع الجغرافي")
            .setMessage(message)
            .setNegativeButton("رفض", (dialog, which) -> finishGeolocation(false))
            .setPositiveButton("سماح", (dialog, which) -> continueGeolocationRequest())
            .setOnCancelListener(dialog -> finishGeolocation(false))
            .create();
        pendingGeoDialog.show();
    }

    private void continueGeolocationRequest() {
        if (pendingGeoCallback == null) return;
        if (hasAndroidPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                || hasAndroidPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            finishGeolocation(true);
            return;
        }
        requestPermissions(new String[] {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        }, GEOLOCATION_REQUEST);
    }

    private void finishGeolocation(boolean granted) {
        GeolocationPermissions.Callback callback = pendingGeoCallback;
        String origin = pendingGeoOrigin;
        pendingGeoCallback = null;
        pendingGeoOrigin = null;
        pendingGeoDialog = null;
        if (callback != null) {
            try {
                boolean hasLocation = hasAndroidPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    || hasAndroidPermission(Manifest.permission.ACCESS_COARSE_LOCATION);
                callback.invoke(origin, granted && hasLocation, false);
            } catch (Exception ignored) { }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == SITE_PERMISSION_REQUEST) {
            boolean allGranted = true;
            for (String permission : pendingAndroidPermissions) {
                if (!hasAndroidPermission(permission)) {
                    allGranted = false;
                    break;
                }
            }
            if (allGranted) {
                grantPendingWebsitePermission();
            } else {
                denyPendingWebsitePermission();
                Toast.makeText(this,
                    "لم يمنح Android كل الصلاحيات المطلوبة. لم يسمح بايرل للموقع باستخدامها.",
                    Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == GEOLOCATION_REQUEST) {
            boolean granted = hasAndroidPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                || hasAndroidPermission(Manifest.permission.ACCESS_COARSE_LOCATION);
            finishGeolocation(granted);
            if (!granted) {
                Toast.makeText(this, "لم يتم منح إذن الموقع الجغرافي.",
                    Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showFullscreenContent(View view, WebChromeClient.CustomViewCallback callback) {
        if (customView != null) {
            callback.onCustomViewHidden();
            return;
        }
        customView = view;
        customViewCallback = callback;
        previousSystemUiVisibility = getWindow().getDecorView().getSystemUiVisibility();
        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.addView(view, new FrameLayout.LayoutParams(-1, -1));
        View decor = getWindow().getDecorView();
        if (decor instanceof FrameLayout) {
            ((FrameLayout) decor).addView(fullscreenContainer,
                new FrameLayout.LayoutParams(-1, -1));
        }
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        );
    }

    private void hideFullscreenContent() {
        if (customView == null) return;
        if (fullscreenContainer != null && fullscreenContainer.getParent() instanceof ViewGroup) {
            ((ViewGroup) fullscreenContainer.getParent()).removeView(fullscreenContainer);
        }
        if (customViewCallback != null) {
            try { customViewCallback.onCustomViewHidden(); } catch (Exception ignored) { }
        }
        customView = null;
        customViewCallback = null;
        fullscreenContainer = null;
        getWindow().getDecorView().setSystemUiVisibility(previousSystemUiVisibility);
    }

    private boolean isActive(BrowserTab tab) {
        return activeIndex >= 0 && activeIndex < tabs.size() && tabs.get(activeIndex) == tab;
    }

    private void switchTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        activeIndex = index;
        BrowserTab tab = tabs.get(index);
        if (tab.view.getParent() != null) {
            ((ViewGroup) tab.view.getParent()).removeView(tab.view);
        }
        webContainer.removeAllViews();
        webContainer.addView(tab.view, new FrameLayout.LayoutParams(-1, -1));
        updateAddress(tab.url);
        renderTabs();
        updateNavigationButtons();
    }

    private void renderTabs() {
        tabsRow.removeAllViews();
        for (int i = 0; i < tabs.size(); i++) {
            final int position = i;
            BrowserTab tab = tabs.get(i);
            LinearLayout chip = new LinearLayout(this);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(8), 0, dp(4), 0);
            chip.setBackground(rounded(
                i == activeIndex ? Color.rgb(55, 55, 55) : Color.rgb(25, 25, 25),
                i == activeIndex ? Color.LTGRAY : Color.rgb(65, 65, 65)));

            TextView title = new TextView(this);
            title.setTextColor(Color.WHITE);
            title.setTextSize(12);
            String text = tab.title == null ? "تبويب" : tab.title;
            if (text.length() > 16) text = text.substring(0, 16) + "…";
            title.setText(text);
            title.setMaxWidth(dp(125));
            title.setOnClickListener(v -> switchTab(position));
            chip.addView(title);

            TextView close = new TextView(this);
            close.setText(" × ");
            close.setTextColor(Color.LTGRAY);
            close.setTextSize(16);
            close.setPadding(dp(4), 0, dp(2), 0);
            close.setOnClickListener(v -> closeTab(position));
            chip.addView(close);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            tabsRow.addView(chip, lp);
        }
        tabsRow.addView(tool("+", () -> addTab("https://www.google.com", true), 42));
    }

    private void closeTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        BrowserTab removed = tabs.remove(index);
        if (removed.view.getParent() != null) {
            ((ViewGroup) removed.view.getParent()).removeView(removed.view);
        }
        removed.view.stopLoading();
        removed.view.destroy();
        if (tabs.isEmpty()) {
            addTab("https://www.google.com", true);
            return;
        }
        if (activeIndex > index) activeIndex--;
        else if (activeIndex == index) activeIndex = Math.min(index, tabs.size() - 1);
        switchTab(activeIndex);
    }

    private void closeActiveTab() {
        closeTab(activeIndex);
    }

    private void updateAddress(String url) {
        if (address == null) return;
        address.setText(url == null ? "" : url);
        address.setSelection(address.getText().length());
    }

    private void goAddress() {
        String input = address.getText().toString().trim();
        if (input.isEmpty()) return;
        String target = resolveInput(input);
        BrowserTab tab = activeTab();
        if (tab != null) tab.view.loadUrl(target);
    }

    private String resolveInput(String input) {
        if (input.matches("(?i)^https?://.*")) return input;
        if (input.matches("(?i)^[\\p{L}0-9-]+(?:\\.[\\p{L}0-9-]+)+(?:\\:[0-9]+)?(?:/.*)?$")) {
            return "https://" + input;
        }
        if (input.matches("(?i)^localhost(?::[0-9]+)?(?:/.*)?$")
                || input.matches("^\\d{1,3}(?:\\.\\d{1,3}){3}(?::[0-9]+)?(?:/.*)?$")) {
            return "http://" + input;
        }
        String base;
        switch (searchEngine) {
            case "Bing": base = "https://www.bing.com/search?q="; break;
            case "DuckDuckGo": base = "https://duckduckgo.com/?q="; break;
            case "Brave": base = "https://search.brave.com/search?q="; break;
            default: base = "https://www.google.com/search?q="; break;
        }
        return base + Uri.encode(input);
    }

    private BrowserTab activeTab() {
        return activeIndex >= 0 && activeIndex < tabs.size() ? tabs.get(activeIndex) : null;
    }

    private void goBack() {
        BrowserTab tab = activeTab();
        if (tab != null && tab.view.canGoBack()) tab.view.goBack();
    }

    private void goForward() {
        BrowserTab tab = activeTab();
        if (tab != null && tab.view.canGoForward()) tab.view.goForward();
    }

    private void reload() {
        BrowserTab tab = activeTab();
        if (tab != null) tab.view.reload();
    }

    private void updateNavigationButtons() {
        BrowserTab tab = activeTab();
        if (tab == null) return;
        backButton.setAlpha(tab.view.canGoBack() ? 1f : 0.45f);
        forwardButton.setAlpha(tab.view.canGoForward() ? 1f : 0.45f);
    }

    private void chooseEngine() {
        String[] engines = {"Google", "Bing", "DuckDuckGo", "Brave"};
        new AlertDialog.Builder(this)
            .setTitle("اختر محرك البحث")
            .setSingleChoiceItems(engines,
                Arrays.asList(engines).indexOf(searchEngine), (dialog, which) -> {
                    searchEngine = engines[which];
                    preferences.edit().putString("engine", searchEngine).apply();
                    refreshEngineButton();
                    dialog.dismiss();
                })
            .setNegativeButton("إغلاق", null)
            .show();
    }

    private void refreshEngineButton() {
        if (engineButton != null) engineButton.setText(searchEngine + " ▾");
    }

    private boolean containsSensitiveQuery(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase();
        String[] sensitive = {
            "access_token=", "refresh_token=", "id_token=", "authorization_code=",
            "client_secret=", "password=", "session_token=", "oauth_token="
        };
        for (String key : sensitive) {
            if (lower.contains(key)) return true;
        }
        return false;
    }

    private void addBookmark() {
        BrowserTab tab = activeTab();
        if (tab == null || !isWebUrl(tab.url)) return;
        if (containsSensitiveQuery(tab.url)) {
            Toast.makeText(this,
                "لم تُحفظ الصفحة لأنها تحتوي على رمز أو معلومة حساسة في العنوان.",
                Toast.LENGTH_LONG).show();
            return;
        }
        Set<String> saved = new LinkedHashSet<>(
            preferences.getStringSet("bookmarks", new HashSet<>()));
        if (saved.contains(tab.url)) {
            Toast.makeText(this, "هذا الموقع محفوظ بالفعل", Toast.LENGTH_SHORT).show();
            return;
        }
        saved.add(tab.url);
        preferences.edit().putStringSet("bookmarks", saved).apply();
        Toast.makeText(this, "تم حفظ الموقع في المحفوظات", Toast.LENGTH_SHORT).show();
    }

    private void showBookmarks() {
        Set<String> saved = preferences.getStringSet("bookmarks", new HashSet<>());
        ArrayList<String> items = new ArrayList<>(saved);
        if (items.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("المحفوظات")
                .setMessage("لا توجد مواقع محفوظة بعد.")
                .setPositiveButton("حسنًا", null).show();
            return;
        }
        String[] labels = items.toArray(new String[0]);
        new AlertDialog.Builder(this)
            .setTitle("المواقع المحفوظة")
            .setItems(labels, (dialog, which) -> loadUrl(items.get(which)))
            .setNeutralButton("إدارة الحذف", (dialog, which) -> showBookmarkManager())
            .setNegativeButton("إغلاق", null)
            .show();
    }

    private void showBookmarkManager() {
        Set<String> saved = new LinkedHashSet<>(
            preferences.getStringSet("bookmarks", new HashSet<>()));
        ArrayList<String> items = new ArrayList<>(saved);
        if (items.isEmpty()) {
            Toast.makeText(this, "لا توجد مواقع محفوظة.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("اختر موقعًا لحذفه")
            .setItems(items.toArray(new String[0]), (dialog, which) -> {
                saved.remove(items.get(which));
                preferences.edit().putStringSet("bookmarks", saved).apply();
                Toast.makeText(this, "تم حذف الموقع من المحفوظات.", Toast.LENGTH_SHORT).show();
            })
            .setNeutralButton("مسح الكل", (dialog, which) -> new AlertDialog.Builder(this)
                .setTitle("مسح جميع المحفوظات؟")
                .setMessage("سيتم حذف قائمة المواقع المحفوظة من بايرل.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("مسح", (d, w) -> {
                    preferences.edit().remove("bookmarks").apply();
                    Toast.makeText(this, "تم مسح المحفوظات.", Toast.LENGTH_SHORT).show();
                }).show())
            .setNegativeButton("إغلاق", null)
            .show();
    }

    private void saveHistory(String url, String title) {
        if (!isWebUrl(url) || containsSensitiveQuery(url)) return;
        try {
            JSONArray old = new JSONArray(preferences.getString("history", "[]"));
            JSONArray next = new JSONArray();
            next.put(new JSONObject().put("url", url)
                .put("title", title == null ? url : title));
            for (int i = 0; i < old.length() && next.length() < 50; i++) {
                JSONObject item = old.optJSONObject(i);
                if (item == null || url.equals(item.optString("url"))) continue;
                next.put(item);
            }
            preferences.edit().putString("history", next.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void showHistory() {
        JSONArray history;
        try {
            history = new JSONArray(preferences.getString("history", "[]"));
        } catch (Exception e) {
            history = new JSONArray();
        }
        if (history.length() == 0) {
            new AlertDialog.Builder(this).setTitle("سجل التصفح")
                .setMessage("لا توجد صفحات في السجل بعد.")
                .setPositiveButton("حسنًا", null).show();
            return;
        }
        String[] labels = new String[history.length()];
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            labels[i] = item == null ? "" : item.optString("title", item.optString("url"));
        }
        JSONArray savedHistory = history;
        new AlertDialog.Builder(this).setTitle("سجل التصفح")
            .setItems(labels, (dialog, which) -> {
                JSONObject item = savedHistory.optJSONObject(which);
                if (item != null) loadUrl(item.optString("url", ""));
            })
            .setNeutralButton("مسح السجل", (dialog, which) -> new AlertDialog.Builder(this)
                .setTitle("مسح سجل التصفح؟")
                .setMessage("سيتم حذف سجل الصفحات المخزن في بايرل.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("مسح", (d, w) -> {
                    preferences.edit().putString("history", "[]").apply();
                    Toast.makeText(this, "تم مسح سجل التصفح", Toast.LENGTH_SHORT).show();
                }).show())
            .setNegativeButton("إغلاق", null)
            .show();
    }

    private void loadUrl(String url) {
        if (!isWebUrl(url)) return;
        BrowserTab tab = activeTab();
        if (tab == null) addTab(url, true);
        else tab.view.loadUrl(url);
    }

    private void confirmDownload(String url, String userAgent,
            String contentDisposition, String mimeType) {
        Uri uri;
        try {
            uri = Uri.parse(url);
        } catch (Exception e) {
            Toast.makeText(this, "رابط التنزيل غير صالح.", Toast.LENGTH_SHORT).show();
            return;
        }
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            String note = "هذا الموقع يستخدم رابط تنزيل مؤقتًا أو من نوع blob لا يدعمه "
                + "مدير تنزيلات Android مباشرة. استخدم زر التنزيل الرسمي داخل الموقع "
                + "أو افتح الصفحة في Chrome.";
            new AlertDialog.Builder(this)
                .setTitle("نوع التنزيل غير مدعوم مباشرة")
                .setMessage(note)
                .setPositiveButton("فتح خارجياً", (dialog, which) -> openCurrentExternally())
                .setNegativeButton("إغلاق", null)
                .show();
            return;
        }

        String filename = URLUtil.guessFileName(url, contentDisposition, mimeType);
        String host = uri.getHost() == null ? "الموقع الحالي" : uri.getHost();
        new AlertDialog.Builder(this)
            .setTitle("تأكيد تنزيل الملف")
            .setMessage("الملف: " + filename + "\nالمصدر: " + host
                + "\n\nسيحفظ Android الملف في مجلد Download. تابع فقط إذا كنت تثق بالمصدر.")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("تنزيل", (dialog, which) ->
                enqueueDownload(uri, filename, userAgent, mimeType))
            .show();
    }

    private void enqueueDownload(Uri uri, String filename,
            String userAgent, String mimeType) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(filename);
            request.setDescription("تنزيل من متصفح بايرل");
            request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(false);

            if (userAgent != null && !userAgent.trim().isEmpty()) {
                request.addRequestHeader("User-Agent", userAgent);
            }
            if (mimeType != null && !mimeType.trim().isEmpty()) {
                request.setMimeType(mimeType);
            }

            String cookies = CookieManager.getInstance().getCookie(uri.toString());
            if (cookies != null && !cookies.isEmpty()) {
                request.addRequestHeader("Cookie", cookies);
            }
            BrowserTab tab = activeTab();
            String referer = tab == null ? null : tab.view.getUrl();
            if (referer != null && isWebUrl(referer)) {
                request.addRequestHeader("Referer", referer);
            }

            request.setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS, filename);
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("مدير التنزيلات غير متاح.");
            manager.enqueue(request);
            Toast.makeText(this,
                "بدأ التنزيل. ستجد الملف في مجلد Download.",
                Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this,
                "تعذر بدء التنزيل. تحقق من اتصالك ومن إعدادات مدير التنزيلات.",
                Toast.LENGTH_LONG).show();
        }
    }

    private void showDownloads() {
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) {
            Toast.makeText(this, "مدير التنزيلات غير متاح.", Toast.LENGTH_SHORT).show();
            return;
        }
        Cursor cursor = null;
        ArrayList<Long> ids = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        try {
            cursor = manager.query(new DownloadManager.Query());
            while (cursor != null && cursor.moveToNext()) {
                int idColumn = cursor.getColumnIndex(DownloadManager.COLUMN_ID);
                int titleColumn = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE);
                int statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                if (idColumn < 0) continue;
                long id = cursor.getLong(idColumn);
                int status = statusColumn < 0 ? -1 : cursor.getInt(statusColumn);
                String title = titleColumn < 0 ? "ملف تم تنزيله"
                    : cursor.getString(titleColumn);
                String state = status == DownloadManager.STATUS_SUCCESSFUL ? "مكتمل"
                    : status == DownloadManager.STATUS_FAILED ? "فشل"
                    : status == DownloadManager.STATUS_RUNNING ? "جارٍ التنزيل"
                    : status == DownloadManager.STATUS_PAUSED ? "متوقف مؤقتًا"
                    : "قيد الانتظار";
                ids.add(id);
                labels.add(title + " · " + state);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        if (ids.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("التنزيلات")
                .setMessage("لا توجد تنزيلات مسجلة بعد.")
                .setPositiveButton("حسنًا", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("التنزيلات")
            .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                Uri fileUri = manager.getUriForDownloadedFile(ids.get(which));
                if (fileUri == null) {
                    Toast.makeText(this, "لم يكتمل هذا التنزيل بعد.",
                        Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    Intent open = new Intent(Intent.ACTION_VIEW);
                    String type = manager.getMimeTypeForDownloadedFile(ids.get(which));
                    open.setDataAndType(fileUri,
                        type == null ? "application/octet-stream" : type);
                    open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(open);
                } catch (Exception e) {
                    Toast.makeText(this,
                        "لا يوجد تطبيق مناسب لفتح هذا الملف.",
                        Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("إغلاق", null)
            .show();
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            hideFullscreenContent();
            return;
        }
        BrowserTab tab = activeTab();
        if (tab != null && tab.view.canGoBack()) tab.view.goBack();
        else if (tabs.size() > 1) closeActiveTab();
        else finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_PICKER) {
            if (fileCallback != null) {
                Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
                fileCallback.onReceiveValue(results);
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onPause() {
        for (BrowserTab tab : tabs) {
            try { tab.view.onPause(); } catch (Exception ignored) { }
        }
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (BrowserTab tab : tabs) {
            try { tab.view.onResume(); } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onDestroy() {
        denyPendingWebsitePermission();
        if (pendingGeoDialog != null) pendingGeoDialog.dismiss();
        finishGeolocation(false);
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }
        hideFullscreenContent();
        for (BrowserTab tab : tabs) {
            try {
                tab.view.stopLoading();
                if (tab.view.getParent() != null) {
                    ((ViewGroup) tab.view.getParent()).removeView(tab.view);
                }
                tab.view.destroy();
            } catch (Exception ignored) { }
        }
        tabs.clear();
        super.onDestroy();
    }
}