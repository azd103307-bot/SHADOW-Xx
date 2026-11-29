package com.sindbad.adventures;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

public class SpacetoonPlayerActivity extends Activity {
    private WebView webView;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(7, 24, 48));
        getWindow().setNavigationBarColor(Color.rgb(4, 14, 28));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(7, 24, 48));

        TextView heading = new TextView(this);
        heading.setText("سندباد • بث سبيستون الرسمي");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(18);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(12, 18, 12, 18);
        root.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadsImagesAutomatically(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        root.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView note = new TextView(this);
        note.setText("المصدر: قناة Spacetoon الموثّقة على YouTube. هذا بث/فيديو رسمي مضمّن؛ لا يضمن اختيار حلقة محددة أو توافر الحلقات الـ52 كاملة.");
        note.setTextColor(Color.rgb(190, 203, 215));
        note.setTextSize(12);
        note.setGravity(Gravity.CENTER);
        note.setPadding(14, 12, 14, 14);
        root.addView(note, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        String html = "<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=1'></head>"
            + "<body style='margin:0;background:#000'><iframe width='100%' height='100%' "
            + "src='https://www.youtube.com/embed/3VvIDKkzgy4?autoplay=1&playsinline=1&rel=0' "
            + "title='Spacetoon Sindbad official stream' frameborder='0' "
            + "allow='accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share' "
            + "referrerpolicy='strict-origin-when-cross-origin' allowfullscreen></iframe></body></html>";
        webView.loadDataWithBaseURL("https://www.youtube.com/", html, "text/html", "UTF-8", null);
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
