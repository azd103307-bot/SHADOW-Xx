package com.sindbad.adventures;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final String SPACETOON_URL = "https://www.youtube.com/watch?v=3VvIDKkzgy4";
    private static final String SHAHID_URL = "https://shahid.mbc.net/ar/series/%D9%85%D8%BA%D8%A7%D9%85%D8%B1%D8%A7%D8%AA-%D8%B3%D9%86%D8%AF%D8%A8%D8%A7%D8%AF-%D8%A7%D9%84%D9%85%D9%88%D8%B3%D9%85-1/season-890967-890969";
    private static final int NAVY = Color.rgb(7, 24, 48);
    private static final int CARD = Color.rgb(16, 43, 70);
    private static final int GOLD = Color.rgb(235, 190, 91);
    private static final int WHITE = Color.rgb(248, 245, 236);
    private static final int MUTED = Color.rgb(183, 199, 212);

    private final String[] titles = {
        "قبل الرحيل", "الجزيرة العائمة", "العنقاء", "العجوز الغريب",
        "نهر الجواهر", "جبل العاج", "الوليمة", "رحلة حب الكنوز",
        "سر الغزالة", "العجوز والكلبان", "اللؤلؤة السوداء", "هدية الحورية",
        "الحصان الطائر", "كنوز الكهف", "ابنة الحاكم", "بائع المصابيح",
        "سجين البحر", "المشط العجيب", "علي بابا واللصوص", "جزيرة النساء",
        "ابن العنقاء", "رحلة جوز الهند", "وحش النهر", "سكان الكهف",
        "ابن العملاق", "جبل الجليد", "لصوص بغداد", "افتح يا سمسم",
        "بساط الريح", "القراصنة الأقزام", "حرب على جزيرة الأقزام", "سر ياسمينة",
        "ناطور الثلج", "الطائر الوحش", "نونو وفوفو", "اللصوص داخل الهرم",
        "علي بابا والأميرة الحسناء", "التنين", "الواحة المحترقة", "فتاة من الفضاء",
        "السمكة التي ابتلعت السفينة", "رحلة إلى بلاد علاء الدين", "أسرع يا علي بابا",
        "سفينة في الصحراء", "الحصان الأبيض", "علي بابا والمغامرة العجيبة",
        "برج بابل", "الاجتماع الكبير", "الأميرة ياسمينة", "العفريت الأزرق",
        "المعركة الأخيرة", "نهاية الرحلات"
    };

    private LinearLayout episodeList;
    private TextView countLabel;
    private EditText searchBox;
    private SharedPreferences favorites;
    private boolean favoritesOnly = false;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(Color.rgb(4, 14, 28));
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        favorites = getSharedPreferences("sindbad_favorites", MODE_PRIVATE);
        buildScreen();
        renderEpisodes("");
    }

    private int dp(float value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int radius, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (strokeColor != 0) d.setStroke(dp(1), strokeColor);
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(NAVY);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setBackground(shape(GOLD, 14, 0));
        return b;
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(8));
        root.setBackgroundColor(NAVY);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(dp(16), dp(18), dp(16), dp(18));
        hero.setBackground(shape(CARD, 22, Color.rgb(73, 104, 130)));

        TextView emblem = text("☾  ⛵  ✦", 30, GOLD, true);
        emblem.setGravity(Gravity.CENTER);
        hero.addView(emblem, new LinearLayout.LayoutParams(-1, dp(48)));

        TextView title = text("سندباد", 30, WHITE, true);
        title.setGravity(Gravity.CENTER);
        hero.addView(title);
        TextView subtitle = text("المغامرات الكاملة • النسخة العربية", 14, MUTED, false);
        subtitle.setGravity(Gravity.CENTER);
        hero.addView(subtitle);
        TextView quality = text("فهرس 52 حلقة  |  واجهة واضحة عالية الدقة", 12, GOLD, true);
        quality.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, -2);
        qp.topMargin = dp(8);
        hero.addView(quality, qp);

        Button watch = button("▶  تشغيل بث سندباد الرسمي داخل التطبيق");
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, dp(50));
        wp.topMargin = dp(12);
        hero.addView(watch, wp);
        watch.setOnClickListener(v -> openSpacetoonPlayer());

        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.bottomMargin = dp(12);
        root.addView(hero, hp);

        TextView note = text("يمكنك تشغيل بث سندباد المنشور على قناة سبيستون الرسمية من داخل التطبيق. هذا بث يوتيوب وليس قائمة تشغيل مؤكدة للحلقات الـ52 واحدةً واحدة.", 12, MUTED, false);
        note.setPadding(dp(4), dp(2), dp(4), dp(10));
        root.addView(note);

        searchBox = new EditText(this);
        searchBox.setSingleLine(true);
        searchBox.setTextSize(15);
        searchBox.setTextColor(WHITE);
        searchBox.setHintTextColor(MUTED);
        searchBox.setHint("ابحث عن رقم الحلقة أو اسمها...");
        searchBox.setPadding(dp(14), 0, dp(14), 0);
        searchBox.setBackground(shape(CARD, 14, Color.rgb(58, 88, 113)));
        root.addView(searchBox, new LinearLayout.LayoutParams(-1, dp(48)));

        LinearLayout filters = new LinearLayout(this);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        countLabel = text("كل الحلقات", 13, GOLD, true);
        filters.addView(countLabel, new LinearLayout.LayoutParams(0, dp(42), 1));
        Button all = button("كل الحلقات");
        Button fav = button("★ المفضلة");
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-2, dp(40));
        fp.leftMargin = dp(6);
        filters.addView(all, fp);
        filters.addView(fav, new LinearLayout.LayoutParams(-2, dp(40)));
        root.addView(filters);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        episodeList = new LinearLayout(this);
        episodeList.setOrientation(LinearLayout.VERTICAL);
        episodeList.setPadding(0, dp(4), 0, dp(16));
        scroll.addView(episodeList);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView footer = text("البث المضمّن: قناة Spacetoon الرسمية على YouTube", 11, MUTED, false);
        footer.setGravity(Gravity.CENTER);
        root.addView(footer, new LinearLayout.LayoutParams(-1, dp(32)));

        setContentView(root);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderEpisodes(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });
        all.setOnClickListener(v -> { favoritesOnly = false; renderEpisodes(searchBox.getText().toString()); });
        fav.setOnClickListener(v -> { favoritesOnly = true; renderEpisodes(searchBox.getText().toString()); });
    }

    private void openSpacetoonPlayer() {\n        Intent intent = new Intent(this, SpacetoonPlayerActivity.class);\n        startActivity(intent);\n    }\n\n    private void openShahid() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(SHAHID_URL));
            startActivity(i);
        } catch (Exception e) {
            new AlertDialog.Builder(this).setMessage("تعذر فتح منصة شاهد على هذا الجهاز.")
                .setPositiveButton("حسناً", null).show();
        }
    }

    private void renderEpisodes(String query) {
        if (episodeList == null) return;
        episodeList.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (int i = 0; i < titles.length; i++) {
            final int number = i + 1;
            boolean isFavorite = favorites.getBoolean("ep_" + number, false);
            if (favoritesOnly && !isFavorite) continue;
            String haystack = (number + " " + titles[i]).toLowerCase(Locale.ROOT);
            if (!q.isEmpty() && !haystack.contains(q)) continue;
            shown++;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12), dp(10), dp(10), dp(10));
            card.setBackground(shape(CARD, 16, Color.rgb(40, 68, 91)));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.topMargin = dp(5);
            cp.bottomMargin = dp(5);
            episodeList.addView(card, cp);

            TextView numberView = text(String.format(Locale.US, "%02d", number), 18, GOLD, true);
            numberView.setGravity(Gravity.CENTER);
            numberView.setBackground(shape(Color.rgb(29, 65, 91), 12, 0));
            card.addView(numberView, new LinearLayout.LayoutParams(dp(48), dp(48)));

            LinearLayout labels = new LinearLayout(this);
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.setPadding(dp(12), 0, dp(6), 0);
            card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));

            labels.addView(text("الحلقة " + number + " • " + titles[i], 15, WHITE, true));
            String state = number <= 48 ? "متاحة في فهرس شاهد • افتح المنصة لاختيار الحلقة" : "غير ظاهرة في فهرس شاهد الحالي";
            labels.addView(text(state, 11, number <= 48 ? MUTED : Color.rgb(255, 190, 145), false));

            Button star = button(isFavorite ? "★" : "☆");
            star.setTextSize(20);
            star.setMinWidth(dp(44));
            star.setPadding(0, 0, 0, 0);
            card.addView(star, new LinearLayout.LayoutParams(dp(46), dp(46)));
            star.setOnClickListener(v -> {
                boolean next = !favorites.getBoolean("ep_" + number, false);
                favorites.edit().putBoolean("ep_" + number, next).apply();
                renderEpisodes(searchBox.getText().toString());
            });

            if (number <= 48) {
                card.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("الحلقة " + number + " • " + titles[number - 1])
                    .setMessage("سيتم فتح صفحة الموسم الرسمية على شاهد. اختر الحلقة رقم " + number + " من القائمة هناك. قد تحتاج إلى اشتراك.")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("فتح شاهد", (d, w) -> openShahid())
                    .show());
            } else {
                card.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("الحلقة غير متاحة حالياً")
                    .setMessage("هذه الحلقة ضمن فهرس المسلسل الأصلي، لكنها لا تظهر ضمن الحلقات الـ48 المدرجة حالياً في صفحة شاهد التي تم التحقق منها.")
                    .setPositiveButton("حسناً", null).show());
            }
        }
        countLabel.setText((favoritesOnly ? "المفضلة: " : "الحلقات المعروضة: ") + shown + " / 52");
        if (shown == 0) episodeList.addView(text("لا توجد حلقات مطابقة.", 14, MUTED, false));
    }
}
