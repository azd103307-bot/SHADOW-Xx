package com.shadowx.germany;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

public class MockLocationService extends Service {
    private static final String PREFS = "germany";
    private static final String CHANNEL_ID = "mock_location";
    private static final int NOTIFICATION_ID = 4711;
    private static final String[] PROVIDERS = {
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
    };

    private Handler handler;
    private LocationManager locationManager;
    private double lat = 52.5200;
    private double lng = 13.4050;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            pushLocation();
            if (handler != null) handler.postDelayed(this, 2000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            lat = intent.getDoubleExtra("lat", lat);
            lng = intent.getDoubleExtra("lng", lng);
        }

        startForeground(NOTIFICATION_ID, buildNotification());

        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!MainActivity.isMockAllowed(this)) {
            p.edit().putBoolean("running", false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }

        p.edit().putBoolean("running", true).apply();

        for (String provider : PROVIDERS) {
            setupProvider(provider);
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    private void setupProvider(String name) {
        try {
            locationManager.addTestProvider(name, false, false, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
        } catch (IllegalArgumentException e) {
            try {
                locationManager.removeTestProvider(name);
                locationManager.addTestProvider(name, false, false, false, false, true, true, true,
                        Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
            } catch (Exception ignored) { }
        } catch (Exception e) {
            // not allowed as mock location app or provider unsupported
        }
        try {
            locationManager.setTestProviderEnabled(name, true);
        } catch (Exception ignored) { }
    }

    private void pushLocation() {
        long now = System.currentTimeMillis();
        long nano = SystemClock.elapsedRealtimeNanos();
        for (String provider : PROVIDERS) {
            try {
                Location loc = new Location(provider);
                loc.setLatitude(lat);
                loc.setLongitude(lng);
                loc.setAltitude(40.0);
                loc.setAccuracy(5.0f);
                loc.setSpeed(0.0f);
                loc.setBearing(0.0f);
                loc.setTime(now);
                loc.setElapsedRealtimeNanos(nano);
                locationManager.setTestProviderLocation(provider, loc);
            } catch (SecurityException e) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("running", false).apply();
                stopSelf();
                return;
            } catch (Exception ignored) { }
        }
    }

    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "الموقع الوهمي", NotificationManager.IMPORTANCE_LOW);
            channel.setShowBadge(false);
            nm.createNotificationChannel(channel);
            return new Notification.Builder(this, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                    .setContentTitle(getString(R.string.running))
                    .setContentText(getString(R.string.app_name))
                    .setOngoing(true)
                    .build();
        }
        return new Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(getString(R.string.running))
                .setContentText(getString(R.string.app_name))
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            handler.removeCallbacks(tick);
        }
        for (String provider : PROVIDERS) {
            try {
                locationManager.setTestProviderEnabled(provider, false);
                locationManager.removeTestProvider(provider);
            } catch (Exception ignored) { }
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("running", false).apply();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
