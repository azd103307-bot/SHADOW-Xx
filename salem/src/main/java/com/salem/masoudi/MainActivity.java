package com.salem.masoudi;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import android.content.Intent;
import android.net.Uri;

public class MainActivity extends Activity {
    private WebView web;
    private final int ink = Color.rgb(23,16,43);
    private final int gold = Color.rgb(213,169,79);
    private final String album = "https://suhaail.com/album/%D8%B2%D9%88%D8%A7%D9%85%D9%84-%D8%B3%D8%A7%D9%84%D9%85-%D8%A7%D9%84%D9%85%D8%B3%D8%B9%D9%88%D8%AF%D9%8A";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(ink);
        getWindow().setNavigationBarColor(ink);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ink);

        TextView title = new TextView(this);
        title.setText("زوامل سالم المسعودي");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setTypeface(null, 1);
        title.setGravity(Gravity.CENTER);
        title.setPadding(12, 17, 12, 12);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("استماع مباشر عبر الإنترنت • دون تنزيل");
        subtitle.setTextColor(gold);
        subtitle.setTextSize(13);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(8, 0, 8, 14);
        root.addView(subtitle);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        Button refresh = new Button(this);
        refresh.setText("تحديث القائمة");
        refresh.setAllCaps(false);
        refresh.setTextColor(Color.WHITE);
        refresh.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(75,55,95)));
        refresh.setOnClickListener(v -> web.reload());
        actions.addView(refresh);
        Button home = new Button(this);
        home.setText("الرئيسية");
        home.setAllCaps(false);
        home.setTextColor(Color.WHITE);
        home.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(75,55,95)));
        home.setOnClickListener(v -> web.loadUrl(album));
        actions.addView(home);
        root.addView(actions);

        web = new WebView(this);
        web.setBackgroundColor(Color.WHITE);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }
        });
        web.setWebChromeClient(new WebChromeClient());
        web.setDownloadListener((url, ua, disposition, mime, length) ->
            Toast.makeText(this, "التنزيل غير مفعّل في هذا التطبيق. استخدم زر الاستماع بالموقع.", Toast.LENGTH_LONG).show()
        );
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (state == null) web.loadUrl(album); else web.restoreState(state);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        if (web != null) web.saveState(out);
        super.onSaveInstanceState(out);
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (web != null) { web.stopLoading(); web.destroy(); }
        super.onDestroy();
    }
}