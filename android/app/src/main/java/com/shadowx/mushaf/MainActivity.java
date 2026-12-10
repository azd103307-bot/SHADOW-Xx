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

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST_CODE = 501;
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private long pendingApkDownloadId = -1;
    private Uri pendingInstallerUri;
    private boolean downloadReceiverRegistered = false;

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

        getWindow().setStatusBarColor(Color.rgb(9, 9, 9));
        getWindow().setNavigationBarColor(Color.rgb(9, 9, 9));
        getWindow().getDecorView().setSystemUiVisibility(0);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(9, 9, 9));

        // Keep the official ChatGPT website session in this app's WebView storage.
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        // The app loads its bundled interface locally and calls the HTTPS Quran audio API.
        settings.setAllowUniversalAccessFromFileURLs(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                return handleAssistantCommand(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleAssistantCommand(url);
            }
        });
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
            boolean isApk = fileName != null && fileName.toLowerCase().endsWith(".apk");
            if (!isApk && (mimeType == null || !mimeType.equalsIgnoreCase("application/vnd.android.package-archive"))) {
                showCommandMessage("هذا التنزيل ليس ملف APK. يمكن تثبيت ملفات APK مباشرة من بايرل.");
                return;
            }
            try {
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                request.setTitle(fileName == null ? "تحديث بايرل" : fileName);
                request.setDescription("جارٍ تنزيل ملف التثبيت");
                request.setMimeType("application/vnd.android.package-archive");
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalFilesDir(MainActivity.this, Environment.DIRECTORY_DOWNLOADS,
                    fileName == null ? "update.apk" : fileName);
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                pendingApkDownloadId = manager.enqueue(request);
                showCommandMessage("بدأ تنزيل ملف APK. عند اكتماله سيفتح مُثبّت أندرويد تلقائيًا.");
            } catch (Exception e) {
                showCommandMessage("تعذر بدء تنزيل ملف APK.");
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
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
