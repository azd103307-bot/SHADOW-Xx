package com.shadowx.chat58;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.InputStream;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER = 1001;
    private static final int NOTIFY_PERMISSION = 1002;
    private static final int MEDIA_PERMISSION = 1003;
    private static final String CHANNEL_SOUND = "chat_messages";
    private static final String CHANNEL_SILENT = "chat_messages_silent";
    private static final String CHAT_URL = "https://chat-ammar-tammam-0j.app.pally.site/";

    private WebView web;
    private LinearLayout errorBox;
    private ValueCallback<Uri[]> fileCallback;
    private boolean soundPlayed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        goFullScreen();
        createChannels();
        askNotificationPermission();
        askMediaPermissions();

        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        web.addJavascriptInterface(new NotifyBridge(), "AndroidNotify");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) { applyWallpaperStyles(view); hideError(); }
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showError();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), FILE_CHOOSER);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    try {
                        request.grant(request.getResources());
                    } catch (Exception e) { }
                });
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B2B2B);

        ImageView wallpaper = new ImageView(this);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap wallpaperBitmap = loadWallpaper();
        if (wallpaperBitmap != null) wallpaper.setImageBitmap(wallpaperBitmap);
        root.addView(wallpaper, new FrameLayout.LayoutParams(-1, -1));

        View wallpaperShade = new View(this);
        wallpaperShade.setBackgroundColor(0x38000000);
        root.addView(wallpaperShade, new FrameLayout.LayoutParams(-1, -1));

        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        errorBox = new LinearLayout(this);
        errorBox.setOrientation(LinearLayout.VERTICAL);
        errorBox.setGravity(android.view.Gravity.CENTER);
        TextView msg = new TextView(this);
        msg.setText(R.string.error);
        msg.setTextColor(0xFFEAFBF4);
        msg.setTextSize(18);
        Button retry = new Button(this);
        retry.setText(R.string.retry);
        retry.setOnClickListener(v -> {
            hideError();
            web.loadUrl(CHAT_URL);
        });
        errorBox.addView(msg);
        errorBox.addView(retry);
        root.addView(errorBox, new FrameLayout.LayoutParams(-1, -1));
        hideError();

        setContentView(root);

        web.loadUrl(CHAT_URL);
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel loud = new NotificationChannel(CHANNEL_SOUND, "رسائل الدردشة", NotificationManager.IMPORTANCE_HIGH);
            loud.enableVibration(true);
            loud.setShowBadge(true);
            Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build();
            loud.setSound(sound, attrs);
            nm.createNotificationChannel(loud);

            NotificationChannel quiet = new NotificationChannel(CHANNEL_SILENT, "رسائل الدردشة (بدون صوت)", NotificationManager.IMPORTANCE_LOW);
            quiet.setSound(null, null);
            quiet.enableVibration(false);
            quiet.setShowBadge(true);
            nm.createNotificationChannel(quiet);
        }
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, NOTIFY_PERMISSION);
            }
        }
    }

    private void askMediaPermissions() {
        if (Build.VERSION.SDK_INT >= 23) {
            java.util.List<String> need = new java.util.ArrayList<>();
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO);
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.CAMERA);
            if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), MEDIA_PERMISSION);
        }
    }

    public class NotifyBridge {
        @JavascriptInterface
        public void notify(String title, String text) {
            runOnUiThread(() -> showNotification(title, text));
        }
        @JavascriptInterface
        public void vibrate() {
            try {
                android.os.Vibrator v = (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) v.vibrate(120);
            } catch (Exception e) { }
        }
    }

    private void showNotification(String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            Intent intent = new Intent(this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            boolean loud = !soundPlayed;
            android.app.Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new android.app.Notification.Builder(this, loud ? CHANNEL_SOUND : CHANNEL_SILENT);
            } else {
                b = new android.app.Notification.Builder(this);
                if (loud) b.setDefaults(android.app.Notification.DEFAULT_ALL);
            }
            b.setContentTitle(title == null ? "رسالة جديدة" : title)
             .setContentText(text == null ? "" : text)
             .setSmallIcon(R.drawable.ic_launcher)
             .setAutoCancel(true)
             .setContentIntent(pi);
            nm.notify(loud ? 5000 : 5001, b.build());
            soundPlayed = true;
        } catch (Exception e) { }
    }

    @Override
    protected void onResume() {
        super.onResume();
        soundPlayed = false;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancelAll();
        } catch (Exception e) { }
    }

    private void goFullScreen() {
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        getWindow().setStatusBarColor(0x00000000);
        getWindow().setNavigationBarColor(0x00000000);
    }

    private Bitmap loadWallpaper() {
        Bitmap result = null;
        try {
            result = Bitmap.createBitmap(360, 240, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            String[] assets = {
                    "chat58_wall_strip_0.webp",
                    "chat58_wall_strip_1.webp",
                    "chat58_wall_strip_2.webp",
                    "chat58_wall_strip_3.webp",
                    "chat58_wall_strip_4.webp",
                    "chat58_wall_strip_5.webp"
            };
            for (int i = 0; i < assets.length; i++) {
                try (InputStream input = getAssets().open(assets[i])) {
                    Bitmap strip = BitmapFactory.decodeStream(input);
                    if (strip != null) {
                        canvas.drawBitmap(strip, 0f, i * 40f, null);
                        strip.recycle();
                    }
                }
            }
            return result;
        } catch (Exception e) {
            if (result != null && !result.isRecycled()) result.recycle();
            return null;
        }
    }

    private void applyWallpaperStyles(WebView view) {
        if (view == null) return;
        String script = "(function(){try{var s=document.getElementById('chat58-wallpaper-style');if(!s){s=document.createElement('style');s.id='chat58-wallpaper-style';(document.head||document.documentElement).appendChild(s);}s.textContent='html,body{background:transparent!important;background-color:transparent!important;}body>div,body>#root,body>#__next{background:transparent!important;background-color:transparent!important;}';}catch(e){}})();";
        view.evaluateJavascript(script, null);
    }

    private void showError() { errorBox.setVisibility(View.VISIBLE); }
    private void hideError() { errorBox.setVisibility(View.GONE); }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER && fileCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) result = new Uri[]{ data.getData() };
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goFullScreen();
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
