package com.shadowx.mushaf;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import java.util.ArrayList;
import java.io.OutputStream;
import java.io.IOException;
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
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.ValueCallback;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.util.Base64;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.File;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST_CODE = 501;
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private long pendingApkDownloadId = -1;
    private String pendingBayerlControlJson;
    private String pendingBayerlDeepLink;
    private Uri pendingInstallerUri;
    private boolean downloadReceiverRegistered = false;
    private OutputStream phoneDownloadStream;
    private Uri phoneDownloadUri;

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

        getWindow().setStatusBarColor(Color.rgb(236, 243, 237));
        getWindow().setNavigationBarColor(Color.rgb(245, 248, 245));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(239, 244, 239));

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

        webView.addJavascriptInterface(new PhoneDownloadsBridge(), "PhoneDownloads");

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
                if (handleAiRoomEntry(targetUrl)) return true;
                if (handleChatProfileEntry(targetUrl)) return true;
                if (handlePallyEntry(targetUrl)) return true;
                if (handleNativeBrowserEntry(targetUrl)) return true;
                if (handleChatGPTEntry(targetUrl)) return true;
                return handleAssistantCommand(targetUrl);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (handleAiRoomEntry(url)) return true;
                if (handleChatProfileEntry(url)) return true;
                if (handlePallyEntry(url)) return true;
                if (handleNativeBrowserEntry(url)) return true;
                if (handleChatGPTEntry(url)) return true;
                return handleAssistantCommand(url);
            }
        });
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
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
        handleIncomingIntent(getIntent());
    }



    // Accept files and links only after the user explicitly selects bnm♡.
    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) {
                copySharedUriToDownloads(stream);
                return;
            }
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            handleSharedText(text == null ? null : text.toString());
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> streams = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (streams != null) {
                for (Uri uri : streams) copySharedUriToDownloads(uri);
                showCommandMessage("استقبل bnm♡ الملفات المشتركة. ستجدها في Download/bnm.");
            }
        } else if (Intent.ACTION_VIEW.equals(action)) {
            Uri uri = intent.getData();
            if (uri != null && ("content".equalsIgnoreCase(uri.getScheme())
                    || "file".equalsIgnoreCase(uri.getScheme()))) {
                copySharedUriToDownloads(uri);
            }
        }
    }

    private void handleSharedText(String text) {
        if (text == null || text.trim().isEmpty()) {
            showCommandMessage("لم يصل ملف أو رابط إلى bnm♡.");
            return;
        }
        String[] parts = text.trim().split("\\s+");
        String link = null;
        for (String part : parts) {
            if (part.startsWith("https://") || part.startsWith("http://")) {
                link = part.replaceAll("[),.]+$", "");
                break;
            }
        }
        if (link == null) {
            showCommandMessage("وصل النص إلى bnm♡، لكنه لا يحتوي على رابط ويب.");
            return;
        }
        try {
            Uri uri = Uri.parse(link);
            String name = URLUtil.guessFileName(link, null, null);
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(name);
            request.setDescription("رابط تمت مشاركته إلى bnm♡");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(request);
            showCommandMessage("بدأ تنزيل الرابط. ستجد الملف في مجلد التنزيلات.");
        } catch (Exception e) {
            showCommandMessage("تعذر تنزيل الرابط المشترك؛ قد يتطلب تسجيل دخول أو رابطًا مباشرًا.");
        }
    }

    private void copySharedUriToDownloads(Uri source) {
        if (source == null) return;
        new Thread(() -> {
            Uri destination = null;
            try {
                String name = getSharedDisplayName(source);
                String mime = getContentResolver().getType(source);
                if (mime == null || mime.trim().isEmpty()) mime = "application/octet-stream";
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, name);
                values.put(MediaStore.Downloads.MIME_TYPE, mime);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/bnm");
                values.put(MediaStore.Downloads.IS_PENDING, 1);
                destination = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (destination == null) throw new IOException("Could not create destination");
                try (java.io.InputStream input = getContentResolver().openInputStream(source);
                     OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
                    if (input == null || output == null) throw new IOException("Could not open shared file");
                    byte[] buffer = new byte[65536];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    output.flush();
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.Downloads.IS_PENDING, 0);
                getContentResolver().update(destination, ready, null, null);
                runOnUiThread(() -> showCommandMessage("تم حفظ الملف في Download/bnm/" + name));
            } catch (Exception e) {
                if (destination != null) {
                    try { getContentResolver().delete(destination, null, null); } catch (Exception ignored) {}
                }
                runOnUiThread(() -> showCommandMessage("تعذر حفظ الملف المشترك من التطبيق المرسل."));
            }
        }).start();
    }

    private String getSharedDisplayName(Uri uri) {
        String name = null;
        try (android.database.Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (Exception ignored) {}
        if (name == null || name.trim().isEmpty()) name = "shared-" + System.currentTimeMillis();
        return name.replace("/", "_").replace("\\\\", "_");
    }

    // Writes app downloads into the public Downloads folder using Android's MediaStore.
    // The bridge is only callable while the bundled home page is loaded.
    private final class PhoneDownloadsBridge {
        private boolean trustedPage() {
            String current = webView == null ? "" : webView.getUrl();
            return current != null && current.startsWith("file:///android_asset/index.html");
        }

        @JavascriptInterface
        public synchronized boolean beginDownload(String requestedName, String mimeType) {
            if (!trustedPage()) return false;
            try {
                if (phoneDownloadStream != null) phoneDownloadStream.close();
                String name = requestedName == null ? "bnm-download" : requestedName.replaceAll("[\\\\/:*?\"<>|]", "_");
                if (name.trim().isEmpty()) name = "bnm-download";
                String type = mimeType == null || mimeType.trim().isEmpty() ? "application/octet-stream" : mimeType;
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, name);
                values.put(MediaStore.Downloads.MIME_TYPE, type);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/bnm");
                values.put(MediaStore.Downloads.IS_PENDING, 1);
                phoneDownloadUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (phoneDownloadUri == null) return false;
                phoneDownloadStream = getContentResolver().openOutputStream(phoneDownloadUri, "w");
                if (phoneDownloadStream == null) {
                    getContentResolver().delete(phoneDownloadUri, null, null);
                    phoneDownloadUri = null;
                    return false;
                }
                return true;
            } catch (Exception e) {
                closePhoneDownload(false);
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean writeChunk(String base64) {
            if (!trustedPage() || phoneDownloadStream == null || base64 == null) return false;
            try {
                phoneDownloadStream.write(Base64.decode(base64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                closePhoneDownload(false);
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean finishDownload() {
            if (!trustedPage() || phoneDownloadStream == null || phoneDownloadUri == null) return false;
            try {
                phoneDownloadStream.flush();
                phoneDownloadStream.close();
                phoneDownloadStream = null;
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.IS_PENDING, 0);
                getContentResolver().update(phoneDownloadUri, values, null, null);
                phoneDownloadUri = null;
                return true;
            } catch (Exception e) {
                closePhoneDownload(false);
                return false;
            }
        }

        @JavascriptInterface
        public synchronized void cancelDownload() {
            closePhoneDownload(false);
        }
    }

    private synchronized void closePhoneDownload(boolean keepFile) {
        try { if (phoneDownloadStream != null) phoneDownloadStream.close(); } catch (Exception ignored) {}
        phoneDownloadStream = null;
        if (!keepFile && phoneDownloadUri != null) {
            try { getContentResolver().delete(phoneDownloadUri, null, null); } catch (Exception ignored) {}
        }
        phoneDownloadUri = null;
    }

    // Keep ChatGPT in the same WebView history. Returning to the home screen and
    // opening ChatGPT again moves forward to the existing page instead of reloading it.

    private boolean handleAiRoomEntry(String rawUrl) {
        Uri target;
        try { target = Uri.parse(rawUrl); } catch (Exception e) { return false; }
        if (target == null || !"bayerl".equalsIgnoreCase(target.getScheme())
                || !"room".equalsIgnoreCase(target.getHost())) return false;
        Intent roomIntent = getPackageManager().getLaunchIntentForPackage("com.shadowx.airoom");
        if (roomIntent == null) {
            showCommandMessage("ثبّت تطبيق غرفة الذكاء المستقل أولاً.");
            return true;
        }
        startActivity(roomIntent);
        return true;
    }

    private boolean handleChatProfileEntry(String rawUrl) {
        Uri target;
        try { target = Uri.parse(rawUrl); } catch (Exception e) { return false; }
        if (target == null || !"bayerl".equalsIgnoreCase(target.getScheme())
                || !"chatgpt".equalsIgnoreCase(target.getHost())) return false;
        String profile = target.getLastPathSegment();
        Intent launch;
        switch (profile == null ? "" : profile) {
            case "1": launch = new Intent(MainActivity.this, ChatGPT1Activity.class); break;
            case "2": launch = new Intent(MainActivity.this, ChatGPT2Activity.class); break;
            case "3": launch = new Intent(MainActivity.this, ChatGPT3Activity.class); break;
            case "4": launch = new Intent(MainActivity.this, ChatGPT4Activity.class); break;
            case "5": launch = new Intent(MainActivity.this, ChatGPT5Activity.class); break;
            default:
                showCommandMessage("مساحة ChatGPT غير معروفة.");
                return true;
        }
        startActivity(launch);
        return true;
    }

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

    private boolean handlePallyEntry(String rawUrl) {
        Uri target;
        try { target = Uri.parse(rawUrl); } catch (Exception e) { return false; }
        if (target == null || !"bayerl".equalsIgnoreCase(target.getScheme())
                || !"pally".equalsIgnoreCase(target.getHost())) return false;
        startActivity(new Intent(MainActivity.this, PallyActivity.class));
        return true;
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
        if (data != null && "bayerl".equalsIgnoreCase(data.getScheme())) {
            pendingBayerlDeepLink = data.toString();
            if (webView != null) webView.loadUrl("file:///android_asset/index.html");
            return;
        }
        handleIncomingIntent(intent);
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
