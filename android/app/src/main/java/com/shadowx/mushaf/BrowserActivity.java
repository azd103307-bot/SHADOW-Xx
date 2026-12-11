package com.shadowx.mushaf;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.SafeBrowsingResponse;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.URLUtil;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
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
        view.setTextSize(17);
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(Color.rgb(28, 28, 28), Color.rgb(62, 62, 62)));
        view.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(widthDp == 0 ? -2 : dp(widthDp), dp(42));
        lp.setMargins(dp(2), dp(3), dp(2), dp(3));
        view.setLayoutParams(lp);
        view.setPadding(dp(7), 0, dp(7), 0);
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
        address.setPadding(dp(12), 0, dp(12), 0);
        address.setSelectAllOnFocus(true);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setBackground(rounded(Color.rgb(25, 25, 25), Color.rgb(66, 66, 66)));
        LinearLayout.LayoutParams addressLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        addressLp.setMargins(dp(2), dp(3), dp(2), dp(3));
        toolbar.addView(address, addressLp);
        toolbar.addView(tool("اذهب", this::goAddress, 48));
        address.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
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
        bottom.addView(tool("☆ حفظ", this::addBookmark, 0), new LinearLayout.LayoutParams(0, dp(42), 1f));
        bottom.addView(tool("المحفوظات", this::showBookmarks, 0), new LinearLayout.LayoutParams(0, dp(42), 1f));
        bottom.addView(tool("السجل", this::showHistory, 0), new LinearLayout.LayoutParams(0, dp(42), 1f));
        bottom.addView(tool("التنزيلات", this::showDownloads, 0), new LinearLayout.LayoutParams(0, dp(42), 1f));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, -2));

        root.addView(tool("⌂  العودة إلى بايرل", this::finish, 0),
            new LinearLayout.LayoutParams(-1, dp(38)));
        setContentView(root);
        refreshEngineButton();
    }

    private void addTab(String initialUrl, boolean load) {
        if (tabs.size() >= MAX_TABS) {
            Toast.makeText(this, "وصلت إلى الحد الأقصى: " + MAX_TABS + " تبويباً", Toast.LENGTH_SHORT).show();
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
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        if (android.os.Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(view, true);

        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView webView, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                return handleNonWebScheme(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView webView, String url) {
                return handleNonWebScheme(url);
            }

            @Override
            public void onPageStarted(WebView webView, String url, android.graphics.Bitmap favicon) {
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
                if (pageTitle != null && !pageTitle.trim().isEmpty()) tab.title = pageTitle;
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
            public void onReceivedError(WebView webView, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && isActive(tab)) {
                    progress.setVisibility(View.GONE);
                    Toast.makeText(BrowserActivity.this, "تعذر تحميل الصفحة. تحقق من الاتصال أو عنوان الموقع.", Toast.LENGTH_LONG).show();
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
            public boolean onCreateWindow(WebView webView, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                if (!isUserGesture || tabs.size() >= MAX_TABS) return false;
                addTab("about:blank", false);
                BrowserTab newTab = tabs.get(tabs.size() - 1);
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(newTab.view);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onCloseWindow(WebView webView) {
                closeActiveTab();
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    Intent picker = params.createIntent();
                    startActivityForResult(picker, FILE_PICKER);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    callback.onReceiveValue(null);
                    Toast.makeText(BrowserActivity.this, "تعذر فتح منتقي الملفات", Toast.LENGTH_SHORT).show();
                    return false;
                }
            }
        });

        view.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
            downloadFile(url, userAgent, contentDisposition, mimeType));
    }

    private boolean handleNonWebScheme(String rawUrl) {
        Uri uri;
        try { uri = Uri.parse(rawUrl); } catch (Exception e) { return true; }
        String scheme = uri.getScheme();
        if (scheme == null || "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)
                || "about".equalsIgnoreCase(scheme)) return false;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "لا يوجد تطبيق لفتح هذا الرابط", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private boolean isActive(BrowserTab tab) {
        return activeIndex >= 0 && activeIndex < tabs.size() && tabs.get(activeIndex) == tab;
    }

    private void switchTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        activeIndex = index;
        BrowserTab tab = tabs.get(index);
        if (tab.view.getParent() != null) ((ViewGroup) tab.view.getParent()).removeView(tab.view);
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
            chip.setBackground(rounded(i == activeIndex ? Color.rgb(55, 55, 55) : Color.rgb(25, 25, 25),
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
        if (removed.view.getParent() != null) ((ViewGroup) removed.view.getParent()).removeView(removed.view);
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

    private void closeActiveTab() { closeTab(activeIndex); }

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
        if (input.matches("(?i)^[a-z0-9.-]+\\.[a-z]{2,}(:[0-9]+)?(/.*)?$")) return "https://" + input;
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
            .setSingleChoiceItems(engines, Arrays.asList(engines).indexOf(searchEngine), (dialog, which) -> {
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

    private void addBookmark() {
        BrowserTab tab = activeTab();
        if (tab == null || tab.url == null || !tab.url.startsWith("http")) return;
        Set<String> saved = new LinkedHashSet<>(preferences.getStringSet("bookmarks", new HashSet<>()));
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
        showUrlList("المحفوظات", items);
    }

    private void saveHistory(String url, String title) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        try {
            JSONArray old = new JSONArray(preferences.getString("history", "[]"));
            JSONArray next = new JSONArray();
            next.put(new JSONObject().put("url", url).put("title", title == null ? url : title));
            for (int i = 0; i < old.length() && next.length() < 50; i++) {
                JSONObject item = old.optJSONObject(i);
                if (item == null || url.equals(item.optString("url"))) continue;
                next.put(item);
            }
            preferences.edit().putString("history", next.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void showHistory() {
        ArrayList<String> items = new ArrayList<>();
        try {
            JSONArray history = new JSONArray(preferences.getString("history", "[]"));
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item != null) items.add(item.optString("title", item.optString("url")));
            }
            // Titles are paired with URLs in the saved JSON; the menu below reloads by index.
            showHistoryDialog(history);
        } catch (Exception e) {
            showUrlList("سجل التصفح", items);
        }
    }

    private void showHistoryDialog(JSONArray history) {
        if (history.length() == 0) {
            new AlertDialog.Builder(this).setTitle("سجل التصفح").setMessage("لا توجد صفحات في السجل بعد.")
                .setPositiveButton("حسنًا", null).show();
            return;
        }
        String[] labels = new String[history.length()];
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            labels[i] = item == null ? "" : item.optString("title", item.optString("url"));
        }
        new AlertDialog.Builder(this).setTitle("سجل التصفح")
            .setItems(labels, (dialog, which) -> {
                JSONObject item = history.optJSONObject(which);
                if (item != null) loadUrl(item.optString("url", ""));
            })
            .setNeutralButton("مسح السجل", (dialog, which) -> {
                preferences.edit().putString("history", "[]").apply();
                Toast.makeText(this, "تم مسح سجل التصفح", Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("إغلاق", null).show();
    }

    private void showUrlList(String title, List<String> urls) {
        if (urls.isEmpty()) {
            new AlertDialog.Builder(this).setTitle(title).setMessage("لا توجد مواقع محفوظة.")
                .setPositiveButton("حسنًا", null).show();
            return;
        }
        String[] labels = urls.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(title)
            .setItems(labels, (dialog, which) -> loadUrl(urls.get(which)))
            .setNegativeButton("إغلاق", null).show();
    }

    private void loadUrl(String url) {
        if (url == null || url.trim().isEmpty()) return;
        BrowserTab tab = activeTab();
        if (tab == null) addTab(url, true);
        else tab.view.loadUrl(url);
    }

    private void downloadFile(String url, String userAgent, String contentDisposition, String mimeType) {
        try {
            Uri uri = Uri.parse(url);
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                Toast.makeText(this, "هذا النوع من التنزيلات غير مدعوم من مدير التنزيلات.", Toast.LENGTH_LONG).show();
                return;
            }
            String filename = URLUtil.guessFileName(url, contentDisposition, mimeType);
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(filename);
            request.setDescription("تنزيل من متصفح بايرل");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
            if (mimeType != null && !mimeType.trim().isEmpty()) request.setMimeType(mimeType);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            manager.enqueue(request);
            Toast.makeText(this, "بدأ التنزيل. ستجده في مجلد التنزيلات.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذر بدء التنزيل من هذا الرابط.", Toast.LENGTH_LONG).show();
        }
    }

    private void showDownloads() {
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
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
                String title = titleColumn < 0 ? "ملف تم تنزيله" : cursor.getString(titleColumn);
                String state = status == DownloadManager.STATUS_SUCCESSFUL ? "مكتمل"
                    : status == DownloadManager.STATUS_FAILED ? "فشل"
                    : status == DownloadManager.STATUS_RUNNING ? "جارٍ التنزيل" : "قيد الانتظار";
                ids.add(id);
                labels.add(title + " · " + state);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        if (ids.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("التنزيلات").setMessage("لا توجد تنزيلات مسجلة بعد.")
                .setPositiveButton("حسنًا", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("التنزيلات")
            .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                Uri fileUri = manager.getUriForDownloadedFile(ids.get(which));
                if (fileUri == null) {
                    Toast.makeText(this, "لم يكتمل هذا التنزيل بعد.", Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    Intent open = new Intent(Intent.ACTION_VIEW);
                    open.setDataAndType(fileUri, manager.getMimeTypeForDownloadedFile(ids.get(which)));
                    open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(open);
                } catch (Exception e) {
                    Toast.makeText(this, "لا يوجد تطبيق مناسب لفتح هذا الملف.", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("إغلاق", null).show();
    }

    @Override
    public void onBackPressed() {
        BrowserTab tab = activeTab();
        if (tab != null && tab.view.canGoBack()) tab.view.goBack();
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
    protected void onDestroy() {
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }
        for (BrowserTab tab : tabs) {
            try {
                tab.view.stopLoading();
                if (tab.view.getParent() != null) ((ViewGroup) tab.view.getParent()).removeView(tab.view);
                tab.view.destroy();
            } catch (Exception ignored) { }
        }
        tabs.clear();
        super.onDestroy();
    }
}
