package com.shadowx.whatsappweb;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private EditText linkField;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("whatsappweb", Context.MODE_PRIVATE);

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
        linkField.setText(prefs.getString("last_link", ""));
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
        Uri uri = Uri.parse(raw);
        prefs.edit().putString("last_link", raw).apply();

        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        intent.setPackage("com.android.chrome");
        try {
            startActivity(intent);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_VIEW, uri);
            try {
                startActivity(Intent.createChooser(fallback, "افتح عبر المتصفح"));
            } catch (Exception e2) {
                Toast.makeText(this, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
