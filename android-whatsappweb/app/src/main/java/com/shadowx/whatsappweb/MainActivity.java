package com.shadowx.whatsappweb;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private WebView web;
    private EditText linkField;
    private SharedPreferences prefs;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER = 1;
    private boolean showingWeb = false;
    private boolean desktopMode = false;
    private String currentUrl = "https://web.whatsapp.com";
    private TextView modeButton;

    private static final String MOBILE_UA_MARK = "; wv";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("whatsappweb", Context.MODE_PRIVATE);
        desktopMode = prefs.getBoolean("desktop_mode", false);
        showInput();
    }

    private void showInput() {
        showingWeb = false;
        web = null;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(22), dp(40), dp(22), dp(22));
        root.setBackgroundColor(Color.parseColor("#0B141A"));

        TextView title = new TextView(this);
        title.setText("واتساب ويب");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("الصق رابط واتساب ويب هنا ثم اضغط فتح");
        hint.setTextSize(14);
        hint.setTextColor(Color.parseColor("#AAB6BD"));
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(8), 0, dp(22));
        root.addView(hint);

        linkField = new EditText(this);
        linkField.setHint("https://web.whatsapp.com");
        linkField.setTextSize(15);
        linkField.setSingleLine(true);
        linkField.setTextColor(Color.WHITE);
        linkField.setHintTextColor(Color.parseColor("#6A7A84"));
        linkField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        linkField.setBackgroundColor(Color.parseColor("#16222A"));
        linkField.setPadding(dp(14), dp(14), dp(14), dp(14));
        linkField.setText(prefs.getString("last_link", "https://web.whatsapp.com"));
        root.addView(linkField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        Button openButton = new Button(this);
        openButton.setText("فتح");
        openButton.setTextSize(17);
        openButton.setTextColor(Color.parseColor("#0B141A"));
        openButton.setBackgroundColor(Color.parseColor("#25D366"));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        buttonParams.topMargin = dp(16);
        openButton.setOnClickListener(v -> openLink());
        root.addView(openButton, buttonParams);

        setContentView(root);
    }

    private void openLink() {
        String raw = linkField.getText() == null ? "" : linkField.getText().toString().trim();
        if (raw.isEmpty()) {
            Toast.makeText(this, "الصق الرابط أولاً", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
            raw = "https://" + raw;
        }
        currentUrl = raw;
        prefs.edit().putString("last_link", raw).apply();
        showWeb(raw);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void showWeb(String url) {
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0B141A"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(desktopMode);
        s.setBuiltInZoomControls(desktopMode);
        s.setDisplayZoomControls(false);
        applyUserAgent();
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                filePathCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "اختر ملفاً"), FILE_CHOOSER);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        web.setDownloadListener((downloadUrl, userAgent, contentDisposition, mimetype, contentLength) -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)));
            } catch (Exception ignored) {
            }
        });

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.parseColor("#0B141A"));
        frame.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        modeButton = new TextView(this);
        updateModeButton();
        modeButton.setTextSize(12);
        modeButton.setTextColor(Color.WHITE);
        modeButton.setGravity(Gravity.CENTER);
        modeButton.setPadding(dp(10), dp(6), dp(10), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#CC25D366"));
        bg.setCornerRadius(dp(18));
        modeButton.setBackground(bg);
        modeButton.setElevation(dp(6));
        modeButton.setOnClickListener(v -> toggleDesktopMode());
        FrameLayout.LayoutParams btnParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnParams.gravity = Gravity.TOP | Gravity.START;
        btnParams.topMargin = dp(48);
        btnParams.leftMargin = dp(10);
        frame.addView(modeButton, btnParams);

        setContentView(frame);
        showingWeb = true;
        web.loadUrl(url);
    }

    private void applyUserAgent() {
        if (web == null) return;
        if (desktopMode) {
            web.getSettings().setUserAgentString(DESKTOP_UA);
        } else {
            String ua = WebSettings.getDefaultUserAgent(this);
            web.getSettings().setUserAgentString(ua.replace(MOBILE_UA_MARK, ""));
        }
    }

    private void updateModeButton() {
        if (modeButton != null) {
            modeButton.setText(desktopMode ? "📱 جوال" : "🖥 كمبيوتر");
        }
    }

    private void toggleDesktopMode() {
        desktopMode = !desktopMode;
        prefs.edit().putBoolean("desktop_mode", desktopMode).apply();
        if (web != null) {
            WebSettings s = web.getSettings();
            s.setSupportZoom(desktopMode);
            s.setBuiltInZoomControls(desktopMode);
            s.setDisplayZoomControls(false);
            applyUserAgent();
            updateModeButton();
            String u = web.getUrl();
            web.loadUrl(u != null ? u : currentUrl);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER) {
            if (filePathCallback != null) {
                Uri[] results = null;
                if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onBackPressed() {
        if (showingWeb && web != null) {
            if (web.canGoBack()) {
                web.goBack();
                return;
            }
            showInput();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
