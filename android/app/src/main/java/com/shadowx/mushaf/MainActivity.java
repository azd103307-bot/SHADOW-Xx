package com.shadowx.mushaf;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.app.AlertDialog;
import android.net.Uri;
import android.content.Intent;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.ValueCallback;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.util.Base64;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST_CODE = 501;
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private long pendingApkDownloadId = -1;
    private String pendingBayerlControlJson;
    private String pendingBayerlDeepLink;
    private Uri pendingInstallerUri;
    private boolean downloadReceiverRegistered = false;
    private final Map<String, CADDownloadSession> cadDownloadSessions = new ConcurrentHashMap<>();

    private static final class CADDownloadSession {
        final Uri uri;
        final File file;
        final OutputStream output;
        CADDownloadSession(Uri uri, File file, OutputStream output) {
            this.uri = uri;
            this.file = file;
            this.output = output;
        }
    }

    private boolean isAllowedCADDownloadContext() {
        if (webView == null) return false;
        String page = webView.getUrl();
        return page != null && (
            page.startsWith("file:///android_asset/baser.html")
            || page.startsWith("file:///android_asset/cota/")
        );
    }

    private String safeCADFileName(String rawName) {
        String name = rawName == null ? "drawing.cota" : rawName;
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) name = "drawing.cota";
        if (name.length() > 120) name = name.substring(0, 120);
        return name;
    }

    private void showCADToast(String message) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show());
    }

    private final class BayerlCADDownloadBridge {
        @JavascriptInterface
        public String startFile(String rawName, String rawMimeType) {
            if (!isAllowedCADDownloadContext()) return null;
            String name = safeCADFileName(rawName);
            String mime = rawMimeType == null || rawMimeType.trim().isEmpty()
                ? "application/octet-stream" : rawMimeType.trim();
            if (mime.length() > 120) mime = "application/octet-stream";
            try {
                Uri uri = null;
                File file = null;
                OutputStream output;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/Bayerl CAD");
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) throw new IllegalStateException("تعذر إنشاء ملف التنزيل");
                    output = getContentResolver().openOutputStream(uri);
                    if (output == null) throw new IllegalStateException("تعذر فتح ملف التنزيل");
                } else {
                    File root = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (root == null) root = getFilesDir();
                    File folder = new File(root, "Bayerl CAD");
                    if (!folder.exists() && !folder.mkdirs()) throw new IllegalStateException("تعذر إنشاء مجلد الملفات");
                    file = new File(folder, name);
                    output = new FileOutputStream(file);
                }
                String id = UUID.randomUUID().toString();
                cadDownloadSessions.put(id, new CADDownloadSession(uri, file, output));
                return id;
            } catch (Exception e) {
                showCADToast("تعذر بدء حفظ ملف CAD.");
                return null;
            }
        }

        @JavascriptInterface
        public boolean appendFileChunk(String id, String base64Chunk) {
            if (!isAllowedCADDownloadContext() || id == null || base64Chunk == null || base64Chunk.length() > 400000) return false;
            CADDownloadSession session = cadDownloadSessions.get(id);
            if (session == null) return false;
            try {
                byte[] bytes = Base64.decode(base64Chunk, Base64.DEFAULT);
                session.output.write(bytes);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean finishFile(String id) {
            if (!isAllowedCADDownloadContext() || id == null) return false;
            CADDownloadSession session = cadDownloadSessions.remove(id);
            if (session == null) return false;
            try {
                session.output.close();
                if (session.uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    getContentResolver().update(session.uri, values, null, null);
                    showCADToast("تم حفظ الملف في التنزيلات / Bayerl CAD");
                } else {
                    showCADToast("تم حفظ الملف داخل مجلد ملفات بايرل.");
                }
                return true;
            } catch (Exception e) {
                showCADToast("تعذر إكمال حفظ ملف CAD.");
                return false;
            }
        }

        @JavascriptInterface
        public void cancelFile(String id) {
            if (!isAllowedCADDownloadContext() || id == null) return;
            CADDownloadSession session = cadDownloadSessions.remove(id);
            if (session == null) return;
            try { session.output.close(); } catch (Exception ignored) {}
            try {
                if (session.uri != null) getContentResolver().delete(session.uri, null, null);
                if (session.file != null) session.file.delete();
            } catch (Exception ignored) {}
        }
    }

    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id == pendingApkDownloadId) {
                    DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    pendingInstallerUri = manager.getUriForDownloadedFile(id);
                    if (pendingInstallerUri == null) {
                        showCommandMessage("اكتمل التنزيل لكن تعذر فتح ملف APK. تحقق من التنزيلات.");
                        return;
                    }
                    openApkInstallerWhenAllowed();
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri launchData = getIntent() == null ? null : getIntent().getData();
        if (launchData != null && "bayerl".equalsIgnoreCase(launchData.getScheme())) {
            pendingBayerlDeepLink = launchData.toString();
        }

        getWindow().setStatusBarColor(Color.rgb(9, 9, 9));
        getWindow().setNavigationBarColor(Color.rgb(9, 9, 9));
        getWindow().getDecorView().setSystemUiVisibility(0);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(9, 9, 9));
        webView.addJavascriptInterface(new BayerlCADDownloadBridge(), "BayerlCADFiles");

        // Keep the official ChatGPT website session in this app's WebView storage.
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setLoadsImagesAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        // The app loads its bundled interface locally and calls the HTTPS Quran audio API.
        settings.setAllowUniversalAccessFromFileURLs(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (pendingBayerlDeepLink != null && url != null
                        && url.startsWith("file:///android_asset/index.html")) {
                    String deepLink = pendingBayerlDeepLink;
                    pendingBayerlDeepLink = null;
                    view.post(() -> handleAssistantCommand(deepLink));
                }
                if (pendingBayerlControlJson != null && url != null
                        && url.startsWith("file:///android_asset/index.html")) {
                    String json = pendingBayerlControlJson;
                    pendingBayerlControlJson = null;
                    view.post(() -> executeBayerlControlCommand(json));
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                String targetUrl = request.getUrl().toString();
                if (handleNativeBrowserEntry(targetUrl)) return true;
                if (handleChatGPTEntry(targetUrl)) return true;
                return handleAssistantCommand(targetUrl);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (handleNativeBrowserEntry(url)) return true;
                if (handleChatGPTEntry(url)) return true;
                return handleAssistantCommand(url);
            }
        });
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            String fileName = safeCADFileName(URLUtil.guessFileName(url, contentDisposition, mimeType));
            boolean isApk = fileName.toLowerCase().endsWith(".apk")
                || (mimeType != null && mimeType.equalsIgnoreCase("application/vnd.android.package-archive"));
            try {
                Uri source = Uri.parse(url);
                String scheme = source.getScheme();
                if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                    showCommandMessage("تعذر تنزيل هذا النوع من الروابط. ملفات CAD من داخل باسر تُحفظ مباشرة في مجلد التنزيلات.");
                    return;
                }
                DownloadManager.Request request = new DownloadManager.Request(source);
                request.setTitle(fileName);
                request.setDescription(isApk ? "جارٍ تنزيل ملف تثبيت بايرل" : "جارٍ تنزيل ملف من بايرل");
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                String sessionCookies = CookieManager.getInstance().getCookie(url);
                if (sessionCookies != null && !sessionCookies.isEmpty()) {
                    request.addRequestHeader("Cookie", sessionCookies);
                }
                request.addRequestHeader("Referer", webView.getUrl() == null ? "https://chatgpt.com/" : webView.getUrl());
                if (isApk) {
                    request.setMimeType("application/vnd.android.package-archive");
                    request.setDestinationInExternalFilesDir(MainActivity.this, Environment.DIRECTORY_DOWNLOADS, fileName);
                    DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    pendingApkDownloadId = manager.enqueue(request);
                    showCommandMessage("بدأ تنزيل ملف APK. عند اكتماله سيفتح مُثبّت أندرويد تلقائيًا.");
                } else {
                    if (mimeType != null && !mimeType.trim().isEmpty()) request.setMimeType(mimeType);
                    request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
                    DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    manager.enqueue(request);
                    showCommandMessage("بدأ التنزيل. بعد اكتماله ستجد الملف في تطبيق ملفاتي ← التنزيلات.");
                }
            } catch (Exception e) {
                showCommandMessage("تعذر بدء التنزيل.");
            }
        });

        IntentFilter downloadFilter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(downloadReceiver, downloadFilter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(downloadReceiver, downloadFilter);
        }
        downloadReceiverRegistered = true;

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (MainActivity.this.filePathCallback != null) {
                    MainActivity.this.filePathCallback.onReceiveValue(null);
                }
                MainActivity.this.filePathCallback = callback;
                try {
                    Intent picker = params.createIntent();
                    startActivityForResult(picker, FILE_CHOOSER_REQUEST_CODE);
                    return true;
                } catch (Exception e) {
                    MainActivity.this.filePathCallback = null;
                    callback.onReceiveValue(null);
                    showCommandMessage("تعذر فتح منتقي الملفات على هذا الجهاز.");
                    return false;
                }
            }
        });
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    // Keep ChatGPT in the same WebView history. Returning to the home screen and
    // opening ChatGPT again moves forward to the existing page instead of reloading it.
    private boolean handleChatGPTEntry(String rawUrl) {
        Uri target;
        try { target = Uri.parse(rawUrl); } catch (Exception e) { return false; }
        if (target == null || !"https".equalsIgnoreCase(target.getScheme())) return false;
        String host = target.getHost();
        if (host == null || !("chatgpt.com".equalsIgnoreCase(host)
                || "www.chatgpt.com".equalsIgnoreCase(host))) return false;

        String current = webView == null ? null : webView.getUrl();
        boolean comingFromHome = current != null && (
            current.startsWith("file:///android_asset/index.html")
            || current.startsWith("https://azd103307-bot.github.io/SHADOW-Xx/quran-app/")
        );
        if (comingFromHome && webView.canGoForward()) {
            android.webkit.WebBackForwardList history = webView.copyBackForwardList();
            int next = history.getCurrentIndex() + 1;
            if (next < history.getSize()) {
                String nextUrl = history.getItemAtIndex(next).getUrl();
                if (nextUrl != null && nextUrl.startsWith("https://chatgpt.com")) {
                    webView.goForward();
                    return true;
                }
            }
        }
        return false;
    }

    private boolean handleNativeBrowserEntry(String rawUrl) {
        Uri target;
        try { target = Uri.parse(rawUrl); } catch (Exception e) { return false; }
        if (target == null) return false;
        String scheme = target.getScheme();
        String host = target.getHost();
        String path = target.getPath() == null ? "" : target.getPath();
        boolean localBrowserPage = "file".equalsIgnoreCase(scheme) && path.endsWith("/browser.html");
        boolean hostedBrowserPage = "https".equalsIgnoreCase(scheme)
            && "azd103307-bot.github.io".equalsIgnoreCase(host)
            && path.endsWith("/SHADOW-Xx/quran-app/browser.html");
        if (!localBrowserPage && !hostedBrowserPage) return false;
        startActivity(new Intent(MainActivity.this, BrowserActivity.class));
        return true;
    }

    // A narrowly scoped, user-confirmed command bridge for links sent by the assistant.
    // It deliberately exposes no JavaScript interface and cannot read device files or screen contents.
    private boolean handleAssistantCommand(String rawUrl) {
        Uri command;
        try {
            command = Uri.parse(rawUrl);
        } catch (Exception e) {
            return false;
        }

        if (command == null) return false;

        boolean appScheme = "bayerl".equalsIgnoreCase(command.getScheme());
        boolean trustedAssistantLink =
            "https".equalsIgnoreCase(command.getScheme())
            && "azd103307-bot.github.io".equalsIgnoreCase(command.getHost())
            && "/SHADOW-Xx/quran-app/assistant-command".equals(command.getPath());

        if (!appScheme && !trustedAssistantLink) return false;

        String action = trustedAssistantLink
            ? (command.getQueryParameter("action") == null ? "" : command.getQueryParameter("action").toLowerCase())
            : (command.getHost() == null ? "" : command.getHost().toLowerCase());
        String query = command.getQueryParameter("q");
        String kind = command.getQueryParameter("kind");
        String target = command.getQueryParameter("url");

        if ("browser".equals(action)) {
            startActivity(new Intent(MainActivity.this, BrowserActivity.class));
            return true;
        }

        if ("search".equals(action)) {
            if (query == null || query.trim().isEmpty() || query.length() > 240) {
                showCommandMessage("طلب البحث غير صالح أو طويل جدًا.");
                return true;
            }
            if (kind == null) kind = "web";
            if (!("web".equals(kind) || "images".equals(kind) || "videos".equals(kind)
                    || "posts".equals(kind) || "sites".equals(kind))) {
                showCommandMessage("نوع البحث غير مدعوم.");
                return true;
            }
            final String safeQuery = query.trim();
            final String safeKind = kind;
            new AlertDialog.Builder(this)
                .setTitle("طلب من المساعد")
                .setMessage("هل تسمح لبايرل بالبحث عن:\n\n" + safeQuery
                    + "\n\nنوع البحث: " + safeKind)
                .setNegativeButton("إلغاء", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("تنفيذ", (dialog, which) -> {
                    Uri page = Uri.parse("file:///android_asset/media.html").buildUpon()
                        .appendQueryParameter("assistant_query", safeQuery)
                        .appendQueryParameter("assistant_kind", safeKind)
                        .build();
                    webView.loadUrl(page.toString());
                })
                .show();
            return true;
        }

        if ("section".equals(action) || "play".equals(action) || "pause".equals(action)
                || "reciter".equals(action) || "surah".equals(action)) {
            handleBayerlControlCommand(action, command);
            return true;
        }

        if ("open".equals(action)) {
            Uri destination;
            try {
                destination = Uri.parse(target == null ? "" : target);
            } catch (Exception e) {
                showCommandMessage("الرابط غير صالح.");
                return true;
            }
            String scheme = destination.getScheme();
            if (destination.getHost() == null
                    || !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
                showCommandMessage("يسمح فقط بفتح روابط الويب HTTP أو HTTPS.");
                return true;
            }
            final String safeTarget = destination.toString();
            new AlertDialog.Builder(this)
                .setTitle("فتح رابط داخل بايرل")
                .setMessage(safeTarget)
                .setNegativeButton("إلغاء", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("فتح", (dialog, which) -> loadKnownPageOrUrl(destination))
                .show();
            return true;
        }

        if ("home".equals(action)) {
            new AlertDialog.Builder(this)
                .setTitle("العودة إلى بايرل")
                .setMessage("هل تريد العودة إلى الصفحة الرئيسية للتطبيق؟")
                .setNegativeButton("إلغاء", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("عودة", (dialog, which) -> webView.loadUrl("file:///android_asset/index.html"))
                .show();
            return true;
        }

        showCommandMessage("أمر بايرل غير معروف.");
        return true;
    }

    // User-confirmed, allow-listed commands for Quran playback and app navigation.
    private void handleBayerlControlCommand(String action, Uri command) {
        JSONObject payload = new JSONObject();
        String description;
        try {
            payload.put("action", action);
            if ("section".equals(action)) {
                String section = command.getQueryParameter("section");
                if (!("home".equals(section) || "reciters".equals(section)
                        || "surahs".equals(section) || "library".equals(section)
                        || "downloads".equals(section))) {
                    showCommandMessage("القسم المطلوب غير مدعوم.");
                    return;
                }
                payload.put("section", section);
                description = "فتح قسم " + section + " داخل بايرل؟";
            } else if ("reciter".equals(action)) {
                String query = command.getQueryParameter("q");
                if (query == null || query.trim().isEmpty() || query.length() > 100) {
                    showCommandMessage("اسم القارئ غير صالح.");
                    return;
                }
                payload.put("query", query.trim());
                description = "اختيار القارئ:\n\n" + query.trim();
            } else if ("surah".equals(action)) {
                String rawNumber = command.getQueryParameter("number");
                int number = Integer.parseInt(rawNumber == null ? "" : rawNumber);
                if (number < 1 || number > 114) {
                    showCommandMessage("رقم السورة يجب أن يكون من 1 إلى 114.");
                    return;
                }
                payload.put("number", number);
                description = "تشغيل السورة رقم " + number + "؟";
            } else if ("play".equals(action)) {
                description = "تشغيل التلاوة المحددة حالياً؟";
            } else {
                description = "إيقاف التلاوة مؤقتاً؟";
            }
        } catch (Exception e) {
            showCommandMessage("تعذر قراءة أمر التحكم.");
            return;
        }

        final String json = payload.toString();
        new AlertDialog.Builder(this)
            .setTitle("طلب تحكم في بايرل")
            .setMessage(description)
            .setNegativeButton("إلغاء", (dialog, which) -> dialog.dismiss())
            .setPositiveButton("تنفيذ", (dialog, which) -> {
                pendingBayerlControlJson = json;
                String current = webView == null ? null : webView.getUrl();
                if (current != null && current.startsWith("file:///android_asset/index.html")) {
                    pendingBayerlControlJson = null;
                    executeBayerlControlCommand(json);
                } else if (webView != null) {
                    webView.loadUrl("file:///android_asset/index.html");
                } else {
                    pendingBayerlControlJson = null;
                    showCommandMessage("واجهة بايرل غير جاهزة.");
                }
            })
            .show();
    }

    private void executeBayerlControlCommand(String json) {
        if (webView == null || json == null) return;
        String script = "(async function(){try{"
            + "if(!window.BayerlControl)throw new Error('واجهة التحكم غير متاحة. حدّث بايرل ثم أعد المحاولة.');"
            + "var result=await window.BayerlControl.execute(JSON.parse(" + JSONObject.quote(json) + "));"
            + "if(!result||result.ok!==true)throw new Error('تعذر تنفيذ الأمر.');"
            + "}catch(e){alert(String(e&&e.message?e.message:e));}})();";
        webView.evaluateJavascript(script, null);
    }

    // Open Bayerl pages from the bundled APK instead of sending users to a GitHub Pages URL.
    // This avoids a 404 when an assistant command points to one of the app's own pages.
    private void loadKnownPageOrUrl(Uri destination) {
        String host = destination.getHost();
        String path = destination.getPath() == null ? "" : destination.getPath();
        if ("azd103307-bot.github.io".equalsIgnoreCase(host)
                && path.startsWith("/SHADOW-Xx/quran-app/")) {
            String file = path.substring("/SHADOW-Xx/quran-app/".length());
            if (file.isEmpty() || "index.html".equals(file)) file = "index.html";
            if ("media.html".equals(file) || "sounds.html".equals(file)
                    || "files.html".equals(file) || "index.html".equals(file)) {
                String localUrl = "file:///android_asset/" + file;
                if (destination.getEncodedQuery() != null) {
                    localUrl += "?" + destination.getEncodedQuery();
                }
                webView.loadUrl(localUrl);
                return;
            }
        }
        webView.loadUrl(destination.toString());
    }

    private void openApkInstallerWhenAllowed() {
        if (pendingInstallerUri == null) return;
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            try {
                Intent settingsIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
                startActivityForResult(settingsIntent, 502);
            } catch (Exception e) {
                showCommandMessage("اسمح لبايرل بتثبيت التطبيقات من هذا المصدر من إعدادات أندرويد.");
            }
            return;
        }
        try {
            Intent installIntent = new Intent(Intent.ACTION_VIEW);
            installIntent.setDataAndType(pendingInstallerUri, "application/vnd.android.package-archive");
            installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            installIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(installIntent);
            pendingInstallerUri = null;
        } catch (Exception e) {
            showCommandMessage("تعذر فتح مُثبّت أندرويد. يمكنك فتح ملف APK من إشعار التنزيل.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            if (filePathCallback != null) {
                Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
            return;
        }
        if (requestCode == 502) {
            if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
                openApkInstallerWhenAllowed();
            } else {
                showCommandMessage("لم يتم منح بايرل إذن تثبيت التطبيقات من هذا المصدر.");
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onDestroy() {
        if (downloadReceiverRegistered) {
            unregisterReceiver(downloadReceiver);
            downloadReceiverRegistered = false;
        }
        if (webView != null) webView.destroy();
        super.onDestroy();
    }

    private void showCommandMessage(String message) {
        new AlertDialog.Builder(this)
            .setTitle("بايرل")
            .setMessage(message)
            .setPositiveButton("حسنًا", (dialog, which) -> dialog.dismiss())
            .show();
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            CookieManager.getInstance().flush();
        }
        super.onPause();
    }
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri data = intent == null ? null : intent.getData();
        if (data == null || !"bayerl".equalsIgnoreCase(data.getScheme())) return;
        pendingBayerlDeepLink = data.toString();
        if (webView != null) {
            webView.loadUrl("file:///android_asset/index.html");
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
