package com.shadowx.germany;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int PERMISSION_REQUEST = 2001;
    private static final String PREFS = "germany";

    private static final String[] CITY_NAMES = {
            "برلين", "ميونخ", "هامبورغ", "فرانكفورت", "كولونيا", "شتوتغارت",
            "دوسلدورف", "لايبزيغ", "درزدن", "نورنبيرغ", "هانوفر", "بريمن"
    };
    private static final double[][] CITY_COORDS = {
            {52.5200, 13.4050},
            {48.1351, 11.5820},
            {53.5511, 9.9937},
            {50.1109, 8.6821},
            {50.9375, 6.9603},
            {48.7758, 9.1829},
            {51.2277, 6.7735},
            {51.3372, 12.3747},
            {51.0504, 13.7373},
            {49.4521, 11.0767},
            {52.3759, 9.7320},
            {53.0793, 8.8017}
    };

    private EditText latInput;
    private EditText lngInput;
    private TextView statusText;
    private TextView helpText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        loadSaved();
        if (!hasLocationPermission()) requestLocationPermission();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0E1B26);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(20), dp(26), dp(20), dp(20));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(0xFFF2F7FA);
        title.setTextSize(26);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(R.string.subtitle);
        subtitle.setTextColor(0xFF9FB3C8);
        subtitle.setTextSize(15);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle);

        TextView cityLabel = new TextView(this);
        cityLabel.setText(R.string.city_label);
        cityLabel.setTextColor(0xFFCBD5E1);
        cityLabel.setTextSize(14);
        root.addView(cityLabel);

        Spinner citySpinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, CITY_NAMES);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        citySpinner.setAdapter(adapter);
        root.addView(citySpinner);

        latInput = addField(root, R.string.lat_label);
        lngInput = addField(root, R.string.lng_label);

        citySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                latInput.setText(String.format(java.util.Locale.US, "%.4f", CITY_COORDS[position][0]));
                lngInput.setText(String.format(java.util.Locale.US, "%.4f", CITY_COORDS[position][1]));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        Button start = new Button(this);
        start.setText(R.string.start);
        start.setAllCaps(false);
        start.setTextSize(17);
        start.setOnClickListener(v -> startMock());
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        startLp.topMargin = dp(16);
        root.addView(start, startLp);

        Button stop = new Button(this);
        stop.setText(R.string.stop);
        stop.setAllCaps(false);
        stop.setTextSize(17);
        stop.setOnClickListener(v -> stopMock());
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stopLp.topMargin = dp(8);
        root.addView(stop, stopLp);

        statusText = new TextView(this);
        statusText.setTextColor(0xFF7DE3A1);
        statusText.setTextSize(16);
        statusText.setPadding(0, dp(16), 0, dp(8));
        root.addView(statusText);

        helpText = new TextView(this);
        helpText.setText(R.string.not_mock_help);
        helpText.setTextColor(0xFFFFC56B);
        helpText.setTextSize(14);
        helpText.setPadding(0, dp(8), 0, dp(8));
        root.addView(helpText);

        Button dev = new Button(this);
        dev.setText(R.string.developer_settings);
        dev.setAllCaps(false);
        dev.setOnClickListener(v -> openDeveloperSettings());
        root.addView(dev);

        TextView note = new TextView(this);
        note.setText(R.string.note);
        note.setTextColor(0xFF7F93A8);
        note.setTextSize(12);
        note.setPadding(0, dp(16), 0, 0);
        root.addView(note);

        setContentView(scroll);
    }

    private EditText addField(LinearLayout root, int labelRes) {
        TextView label = new TextView(this);
        label.setText(labelRes);
        label.setTextColor(0xFFCBD5E1);
        label.setTextSize(14);
        label.setPadding(0, dp(10), 0, 0);
        root.addView(label);

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setTextColor(0xFFF2F7FA);
        input.setTextSize(16);
        input.setSingleLine(true);
        root.addView(input);
        return input;
    }

    private void loadSaved() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        latInput.setText(p.getString("lat", "52.5200"));
        lngInput.setText(p.getString("lng", "13.4050"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean running = p.getBoolean("running", false);
        statusText.setText(running ? R.string.running : R.string.stopped);
        statusText.setTextColor(running ? 0xFF7DE3A1 : 0xFF9FB3C8);
        helpText.setVisibility(isMockAllowed(this) ? View.GONE : View.VISIBLE);
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocationPermission() {
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        }, PERMISSION_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST && !hasLocationPermission()) {
            Toast.makeText(this, R.string.need_permission, Toast.LENGTH_LONG).show();
        }
    }

    private void startMock() {
        Double la = parseNumber(latInput.getText().toString());
        Double ln = parseNumber(lngInput.getText().toString());
        if (la == null || ln == null || la < -90 || la > 90 || ln < -180 || ln > 180) {
            Toast.makeText(this, R.string.bad_coords, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!hasLocationPermission()) {
            requestLocationPermission();
            return;
        }
        if (!isMockAllowed(this)) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.not_mock_title)
                    .setMessage(R.string.not_mock_help)
                    .setPositiveButton(R.string.developer_settings, (d, w) -> openDeveloperSettings())
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }

        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        p.edit().putString("lat", latInput.getText().toString().trim())
                .putString("lng", lngInput.getText().toString().trim()).apply();

        Intent i = new Intent(this, MockLocationService.class);
        i.putExtra("lat", la);
        i.putExtra("lng", ln);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);

        p.edit().putBoolean("running", true).apply();
        statusText.setText(R.string.running);
        statusText.setTextColor(0xFF7DE3A1);
    }

    private void stopMock() {
        stopService(new Intent(this, MockLocationService.class));
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("running", false).apply();
        refreshStatus();
    }

    private void openDeveloperSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) { }
        }
    }

    private Double parseNumber(String s) {
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isMockAllowed(Context ctx) {
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) return true;
            int mode;
            if (Build.VERSION.SDK_INT >= 29) {
                mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, android.os.Process.myUid(), ctx.getPackageName());
            } else {
                mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, android.os.Process.myUid(), ctx.getPackageName());
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return true;
        }
    }
}
