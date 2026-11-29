package com.salem.masoudi;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.webkit.*;
import android.widget.*;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Typeface;
import android.view.ViewGroup;

public class MainActivity extends Activity {
    private WebView web;
    private final int ink = Color.rgb(23,16,43);
    private final int gold = Color.rgb(213,169,79);
    private final String album = "https://suhaail.com/album/%D8%B2%D9%88%D8%A7%D9%85%D9%84-%D8%B3%D8%A7%D9%84%D9%85-%D8%A7%D9%84%D9%85%D8%B3%D8%B9%D9%88%D8%AF%D9%8A";
    private final String artist = "https://suhaail.com/artist/%D8%B3%D8%A7%D9%84%D9%85-%D8%A7%D9%84%D9%85%D8%B3%D8%B9%D9%88%D8%AF%D9%8A";
    private final String youtube = "https://www.youtube.com/@SalemAlMasoudi2";
    private final String audioApp = "https://audio.suhaail.com/";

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
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(12, 18, 12, 10);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("مكتبة الاستماع الرسمية • يلزم الاتصال بالإنترنت");
        subtitle.setTextColor(gold);
        subtitle.setTextSize(13);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(8, 0, 8, 12);
        root.addView(subtitle);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(6, 0, 6, 8);
        Button home = makeButton("الألبوم");
        home.setOnClickListener(v -> web.loadUrl(album));
        row.addView(home, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button all = makeButton("كل الأعمال");
        all.setOnClickListener(v -> web.loadUrl(artist));
        row.addView(all, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button refresh = makeButton("تحديث");
        refresh.setOnClickListener(v -> web.reload());
        row.addView(refresh, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(row);

        LinearLayout links = new LinearLayout(this);
        links.setGravity(Gravity.CENTER);
        links.setPadding(6, 0, 6, 8);
        Button channel = makeButton("قناة سالم الرسمية");
        channel.setOnClickListener(v -> openExternal(youtube));
        links.addView(channel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button official = makeButton("صوتيات سهيل");
        official.setOnClickListener(v -> openExternal(audioApp));
        links.addView(official, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(links);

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
            Toast.makeText(this, "للتنزيل دون إنترنت استخدم تطبيق صوتيات سهيل الرسمي، إذا كان التنزيل متاحاً للمقطع.", Toast.LENGTH_LONG).show()
        );
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (state == null) web.loadUrl(album); else web.restoreState(state);
    }

    private Button makeButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(75,55,95)));
        return b;
    }

    private void openExternal(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show();
        }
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