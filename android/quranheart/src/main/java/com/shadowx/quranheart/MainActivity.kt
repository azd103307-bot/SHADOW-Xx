package com.shadowx.quranheart

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import android.text.Editable
import android.text.TextWatcher
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val mint = 0xffd9eee6.toInt()
    private val mintDeep = 0xff77bda9.toInt()
    private val green = 0xff20483d.toInt()
    private val ink = 0xff253b34.toInt()
    private val ivory = 0xfff8f5e9.toInt()
    private val muted = 0xff858d85.toInt()
    private val red = 0xffbd7869.toInt()
    private val io = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("mushaf-heart-audio", MODE_PRIVATE) }

    private lateinit var pageHost: FrameLayout
    private lateinit var bottomNav: LinearLayout
    private var screen = 0
    private var reciters = JSONArray()
    private var reciterRows: LinearLayout? = null
    private var searchQuery = ""

    private var player: MediaPlayer? = null
    private var currentReciter = ""
    private var currentSurah = 0
    private var currentTitle = "اختر قارئاً وسورة"
    private var currentIsLocal = false
    private var currentFile: File? = null
    private var currentReciterJson: JSONObject? = null
    private var currentRecitation: JSONObject? = null
    private var queueReciter: JSONObject? = null
    private var queueRecitation: JSONObject? = null
    private var queueSurahs: List<Int> = emptyList()
    private var queueIndex = -1
    private var preparing = false
    private var seekBar: SeekBar? = null
    private var elapsedLabel: TextView? = null
    private var durationLabel: TextView? = null
    private var repeatMode = 0 // 0: off, 1: repeat current, 2: repeat queue
    private var playbackSpeed = 1.0f
    private var shuffleMode = false
    private var sleepTimer: Runnable? = null

    private val surahNames = listOf(
        "الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس",
        "هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه",
        "الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم",
        "لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر",
        "فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق",
        "الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة",
        "الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج",
        "نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس",
        "التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد",
        "الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات",
        "القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر",
        "المسد","الإخلاص","الفلق","الناس"
    )

    private val ticker = object : Runnable {
        override fun run() {
            val mp = player
            if (screen == 1 && mp != null && !preparing) {
                runCatching {
                    seekBar?.let { if (!it.isPressed) it.progress = mp.currentPosition }
                    elapsedLabel?.text = timeText(mp.currentPosition)
                    durationLabel?.text = timeText(mp.duration)
                }
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = mint
        window.navigationBarColor = ivory
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ivory)
        }
        pageHost = FrameLayout(this)
        root.addView(pageHost, LinearLayout.LayoutParams(-1, 0, 1f))
        bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(8))
            setBackgroundColor(ivory)
        }
        root.addView(bottomNav, LinearLayout.LayoutParams(-1, dp(72)))
        setContentView(root)

        val cached = prefs.getString("reciters", null)
        if (!cached.isNullOrBlank()) reciters = prioritizeReciters(runCatching { JSONArray(cached) }.getOrDefault(JSONArray()))
        renderScreen()
        if (reciters.length() == 0) loadReciters() else renderReciterRows()
        handler.post(ticker)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Float, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius.toInt()).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun text(value: String, size: Float = 14f, color: Int = ink, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }

    private fun action(value: String, primary: Boolean = false, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = value
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.WHITE else green)
            background = shape(if (primary) mintDeep else mint, 18f)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = shape(0xfffffef9.toInt(), 18f, 0xffe8e7dc.toInt())
        elevation = dp(1).toFloat()
    }

    private fun addGap(parent: LinearLayout, height: Int = 10) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun renderScreen() {
        when (screen) {
            0 -> renderRecitersPage()
            1 -> renderPlayerPage()
            else -> renderLibraryPage()
        }
        renderNavigation()
    }

    private fun renderNavigation() {
        bottomNav.removeAllViews()
        val items = listOf("♙\nالقرّاء", "▶\nالتشغيل", "⇩\nمكتبتي")
        items.forEachIndexed { index, title ->
            val selected = screen == index
            val item = TextView(this).apply {
                text = title
                textSize = 12f
                gravity = Gravity.CENTER
                setLineSpacing(0f, 1.0f)
                setTextColor(if (selected) green else muted)
                background = if (selected) shape(mint, 16f) else null
                isClickable = true
                setOnClickListener {
                    screen = index
                    renderScreen()
                    if (index == 0 && reciters.length() == 0) loadReciters()
                }
            }
            bottomNav.addView(item, LinearLayout.LayoutParams(0, -1, 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            })
        }
    }

    private fun pageContainer(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(8))
        setBackgroundColor(if (screen == 1) ivory else 0xfff5f6ed.toInt())
    }

    private fun setPage(page: View) {
        pageHost.removeAllViews()
        pageHost.addView(page, FrameLayout.LayoutParams(-1, -1))
    }

    private fun addHeader(parent: LinearLayout, title: String, trailing: String = "", click: (() -> Unit)? = null) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val titleView = text(title, 25f, ink, true)
        row.addView(titleView, LinearLayout.LayoutParams(0, dp(52), 1f))
        if (trailing.isNotBlank() && click != null) row.addView(action(trailing, false, click))
        parent.addView(row)
    }

    private fun renderRecitersPage() {
        val page = pageContainer()
        addHeader(page, "القرّاء", "↻") { loadReciters() }

        val search = EditText(this).apply {
            hint = "ابحث عن قارئ..."
            textSize = 14f
            isSingleLine = true
            setTextColor(ink)
            setHintTextColor(muted)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = shape(0xfffffefa.toInt(), 24f, 0xffe5e8df.toInt())
        }
        page.addView(search, LinearLayout.LayoutParams(-1, dp(48)))
        addGap(page, 10)

        val scroll = ScrollView(this)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(rows)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        reciterRows = rows
        setPage(page)
        search.setText(searchQuery)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString().orEmpty()
                renderReciterRows()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        renderReciterRows()
    }

    private fun renderReciterRows() {
        val target = reciterRows ?: return
        target.removeAllViews()
        val filtered = (0 until reciters.length()).map { reciters.getJSONObject(it) }
            .filter { it.optString("name").contains(searchQuery.trim(), true) }
        if (filtered.isEmpty()) {
            target.addView(text(if (reciters.length() == 0) "جارٍ تحميل قائمة القرّاء..." else "لا توجد نتائج مطابقة.", 14f, muted))
            return
        }
        filtered.forEach { reciter ->
            val name = reciter.optString("name", "قارئ القرآن")
            val row = card()
            val play = TextView(this).apply {
                text = "▶"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(green)
                background = shape(mint, 30f)
                isClickable = true
                setOnClickListener { loadRecitations(reciter) }
            }
            row.addView(play, LinearLayout.LayoutParams(dp(38), dp(38)))
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
            details.addView(text(name, 15f, ink, true))
            val country = reciter.optString("country", reciter.optString("country_name", "قارئ قرآن"))
            details.addView(text(if (country.contains("السعود", true) || reciter.optString("country_code") == "SA") "قارئ سعودي" else "قارئ قرآن", 10f, muted))
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f).apply {
                setMargins(dp(10), 0, dp(6), 0)
            })
            val avatar = TextView(this).apply {
                text = "🎙"
                textSize = 19f
                gravity = Gravity.CENTER
                background = shape(mint, 30f)
            }
            row.addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)))
            row.setOnClickListener { loadRecitations(reciter) }
            target.addView(row, LinearLayout.LayoutParams(-1, dp(66)).apply {
                bottomMargin = dp(8)
            })
        }
    }

    private fun prioritizeReciters(source: JSONArray): JSONArray {
        val priority = listOf("اسلام صبحي", "خالد الجليل", "محمد اللحيدان", "ماهر المعيقلي", "عبدالرحمن السديس")
        fun normalize(value: String): String = value
            .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
            .replace("ى", "ي").replace("عبد الرحمن", "عبدالرحمن")
        val items = (0 until source.length()).map { source.getJSONObject(it) }
        val sorted = items.sortedWith(compareBy<JSONObject> {
            val name = normalize(it.optString("name"))
            val index = priority.indexOfFirst { wanted -> name.contains(normalize(wanted), true) }
            if (index < 0) 999 else index
        }.thenBy { it.optString("name") })
        return JSONArray().apply { sorted.forEach { put(it) } }
    }

    private fun loadReciters() {
        reciterRows?.removeAllViews()
        reciterRows?.addView(text("جارٍ تحديث قائمة القرّاء...", 14f, muted))
        io.execute {
            try {
                val data = api("https://api.mp3quran.net/v4/reciters?all=true&locale=ar")
                    .optJSONArray("data") ?: JSONArray()
                val result = prioritizeReciters(data)
                prefs.edit().putString("reciters", result.toString()).apply()
                runOnUiThread {
                    reciters = result
                    renderReciterRows()
                }
            } catch (_: Exception) {
                runOnUiThread {
                    reciterRows?.removeAllViews()
                    reciterRows?.addView(text("تعذر تحميل القرّاء. تحقق من اتصال الإنترنت ثم اضغط تحديث.", 14f, muted))
                }
            }
        }
    }

    private fun loadRecitations(reciter: JSONObject) {
        val name = reciter.optString("name", "قارئ القرآن")
        Toast.makeText(this, "جارٍ تحميل روايات " + name, Toast.LENGTH_SHORT).show()
        io.execute {
            try {
                val code = Uri.encode(reciter.optString("code"))
                val response = api("https://api.mp3quran.net/v4/reciters/" + code + "?include=recitations&locale=ar")
                val items = response.optJSONObject("data")?.optJSONArray("recitations") ?: JSONArray()
                val available = (0 until items.length()).map { items.getJSONObject(it) }
                    .filter { it.optJSONObject("coverage")?.optJSONArray("surahs")?.length()?.let { n -> n > 0 } == true }
                runOnUiThread {
                    if (available.isEmpty()) {
                        Toast.makeText(this, "لا توجد روايات متاحة لهذا القارئ حالياً.", Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                    val labels = available.map { it.optString("name", it.optString("style", "رواية")) }.toTypedArray()
                    AlertDialog.Builder(this)
                        .setTitle("اختر الرواية · " + name)
                        .setItems(labels) { _, which -> showSurahPicker(reciter, available[which]) }
                        .setNegativeButton("إغلاق", null)
                        .show()
                }
            } catch (_: Exception) {
                runOnUiThread { Toast.makeText(this, "تعذر تحميل الروايات. تحقق من الإنترنت.", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun showSurahPicker(reciter: JSONObject, recitation: JSONObject) {
        val numbers = recitation.optJSONObject("coverage")?.optJSONArray("surahs")
        val allowed = if (numbers == null || numbers.length() == 0) (1..114).toList()
            else (0 until numbers.length()).map { numbers.optInt(it) }.filter { it in 1..114 }.distinct()
        queueReciter = reciter
        queueRecitation = recitation
        queueSurahs = allowed
        val dialogContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(ivory)
        }
        dialogContent.addView(text("اختر سورة · " + reciter.optString("name"), 18f, green, true))
        val scroll = ScrollView(this)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(rows)
        allowed.forEach { n ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = shape(0xfffffef9.toInt(), 14f, 0xffe8e7dc.toInt())
            }
            row.addView(text(n.toString() + ". " + surahNames[n - 1], 14f, ink, true), LinearLayout.LayoutParams(0, dp(48), 1f))
            row.addView(action("▶", true) { })
            row.addView(action("↓") { }.apply {
                setPadding(dp(12), dp(10), dp(12), dp(10))
            })
            rows.addView(row, LinearLayout.LayoutParams(-1, dp(58)).apply { bottomMargin = dp(6) })
        }
        dialogContent.addView(scroll, LinearLayout.LayoutParams(-1, dp(440)))
        val dialog = AlertDialog.Builder(this).setView(dialogContent).setNegativeButton("إغلاق", null).create()
        for (i in 0 until rows.childCount) {
            val row = rows.getChildAt(i) as LinearLayout
            row.getChildAt(1).setOnClickListener {
                queueIndex = queueSurahs.indexOf(allowed[i])
                dialog.dismiss()
                startQueueTrack()
            }
            row.getChildAt(2).setOnClickListener {
                dialog.dismiss()
                downloadAudio(reciter, recitation, allowed[i])
            }
        }
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.94f).toInt(), -2)
    }

    private fun startQueueTrack() {
        val reciter = queueReciter ?: return
        val recitation = queueRecitation ?: return
        val n = queueSurahs.getOrNull(queueIndex) ?: return
        currentReciterJson = reciter
        currentRecitation = recitation
        currentReciter = reciter.optString("name", "قارئ القرآن")
        currentSurah = n
        currentTitle = "سورة " + surahNames[n - 1]
        currentIsLocal = false
        currentFile = null
        preparing = true
        screen = 1
        renderScreen()
        io.execute {
            try {
                val audioUrl = fetchAudioUrl(recitation, n)
                runOnUiThread { prepareStream(audioUrl) }
            } catch (_: Exception) {
                runOnUiThread {
                    preparing = false
                    Toast.makeText(this, "تعذر جلب ملف التلاوة لهذه السورة.", Toast.LENGTH_LONG).show()
                    renderPlayerPage()
                }
            }
        }
    }

    private fun fetchAudioUrl(recitation: JSONObject, surah: Int): String {
        val code = Uri.encode(recitation.optString("code"))
        val response = api("https://api.mp3quran.net/v4/recitations/" + code + "/surahs/" + surah)
        val data = response.optJSONObject("data") ?: JSONObject()
        val files = data.optJSONObject("files") ?: data
        for (key in listOf("original", "mp3_128", "mp3_64", "mp3_32")) {
            val item = files.opt(key)
            val url = when (item) {
                is JSONObject -> item.optString("url")
                is String -> item
                else -> ""
            }
            if (url.startsWith("https://") || url.startsWith("http://")) return url
        }
        throw IllegalStateException("رابط الصوت غير متاح")
    }

    private fun prepareStream(url: String) {
        prepareMedia { mp ->
            mp.setDataSource(url)
            mp.prepareAsync()
        }
    }

    private fun prepareLocal(file: File) {
        prepareMedia { mp ->
            mp.setDataSource(file.absolutePath)
            mp.prepareAsync()
        }
    }

    private fun prepareMedia(setup: (MediaPlayer) -> Unit) {
        runCatching { player?.release() }
        val mp = MediaPlayer()
        player = mp
        preparing = true
        mp.setOnPreparedListener { ready ->
            preparing = false
            runCatching { ready.playbackParams = PlaybackParams().setSpeed(playbackSpeed) }
            ready.start()
            if (screen != 1) screen = 1
            renderPlayerPage()
        }
        mp.setOnCompletionListener {
            when {
                repeatMode == 1 -> {
                    it.seekTo(0)
                    it.start()
                }
                shuffleMode && queueSurahs.size > 1 -> {
                    val choices = queueSurahs.indices.filter { it != queueIndex }
                    queueIndex = choices.random()
                    startQueueTrack()
                }
                queueIndex >= 0 && queueIndex < queueSurahs.lastIndex -> {
                    queueIndex++
                    startQueueTrack()
                }
                repeatMode == 2 && queueSurahs.isNotEmpty() -> {
                    queueIndex = 0
                    startQueueTrack()
                }
                else -> {
                    it.seekTo(0)
                    renderPlayerPage()
                }
            }
        }
        mp.setOnErrorListener { _, _, _ ->
            preparing = false
            Toast.makeText(this, "تعذر تشغيل هذا الملف الصوتي.", Toast.LENGTH_LONG).show()
            renderPlayerPage()
            true
        }
        try {
            setup(mp)
        } catch (_: Exception) {
            preparing = false
            Toast.makeText(this, "تعذر فتح ملف الصوت.", Toast.LENGTH_LONG).show()
            renderPlayerPage()
        }
    }

    private fun renderPlayerPage() {
        val page = pageContainer()
        addHeader(page, "جاري التشغيل")
        page.addView(View(this), LinearLayout.LayoutParams(1, dp(25)))
        val ornament = TextView(this).apply {
            text = "۞"
            textSize = 94f
            gravity = Gravity.CENTER
            setTextColor(0xff6b9e8d.toInt())
            background = shape(mint, 120f)
        }
        page.addView(ornament, LinearLayout.LayoutParams(dp(174), dp(174)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        addGap(page, 18)
        page.addView(text(currentReciter.ifBlank { "اختر قارئاً من القائمة" }, 20f, ink, true).apply {
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        })
        page.addView(text(currentTitle, 18f, ink, true).apply {
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        })
        addGap(page, 16)
        val seek = SeekBar(this).apply {
            progressTintList = android.content.res.ColorStateList.valueOf(mintDeep)
            thumbTintList = android.content.res.ColorStateList.valueOf(mintDeep)
            max = (player?.duration ?: 1).coerceAtLeast(1)
            progress = (player?.currentPosition ?: 0).coerceAtLeast(0)
        }
        seekBar = seek
        page.addView(seek, LinearLayout.LayoutParams(-1, dp(36)))
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) elapsedLabel?.text = timeText(progress)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {
                runCatching { player?.seekTo(bar?.progress ?: 0) }
            }
        })
        val times = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        elapsedLabel = text(timeText(player?.currentPosition ?: 0), 11f, muted)
        durationLabel = text(timeText(player?.duration ?: 0), 11f, muted)
        times.addView(elapsedLabel, LinearLayout.LayoutParams(0, -2, 1f))
        times.addView(durationLabel)
        page.addView(times)

        addGap(page, 16)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(action("⏮") { moveQueue(-1) }, LinearLayout.LayoutParams(dp(58), dp(54)).apply {
            setMargins(dp(8), 0, dp(8), 0)
        })
        val playing = runCatching { player?.isPlaying == true }.getOrDefault(false)
        controls.addView(action(if (playing) "Ⅱ" else if (preparing) "…" else "▶", true) {
            runCatching {
                val mp = player
                if (mp != null && mp.isPlaying) mp.pause()
                else if (mp != null && !preparing) mp.start()
                renderPlayerPage()
            }
        }, LinearLayout.LayoutParams(dp(76), dp(76)).apply {
            setMargins(dp(8), 0, dp(8), 0)
        })
        controls.addView(action("⏭") { moveQueue(1) }, LinearLayout.LayoutParams(dp(58), dp(54)).apply {
            setMargins(dp(8), 0, dp(8), 0)
        })
        page.addView(controls)
        addGap(page, 12)
        val options1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        options1.addView(action(when (repeatMode) { 1 -> "تكرار السورة: واحد"; 2 -> "تكرار الكل"; else -> "التكرار: إيقاف" }) {
            repeatMode = (repeatMode + 1) % 3
            renderPlayerPage()
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        options1.addView(action("السرعة " + playbackSpeed + "x") {
            val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
            val next = (speeds.indexOf(playbackSpeed).coerceAtLeast(0) + 1) % speeds.size
            playbackSpeed = speeds[next]
            runCatching { player?.playbackParams = PlaybackParams().setSpeed(playbackSpeed) }
            renderPlayerPage()
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        page.addView(options1)
        addGap(page, 7)
        page.addView(action(if (shuffleMode) "التشغيل العشوائي: مفعّل" else "التشغيل العشوائي: متوقف") {
            shuffleMode = !shuffleMode
            renderPlayerPage()
        }, LinearLayout.LayoutParams(-1, dp(42)))
        addGap(page, 7)
        page.addView(action("مؤقت إيقاف الصوت") { showSleepTimer() }, LinearLayout.LayoutParams(-1, dp(42)))
        addGap(page, 18)
        val offline = text(
            if (currentIsLocal) "✓ محفوظ على جهازك · يعمل دون إنترنت" else "⇩  تنزيل للاستماع دون إنترنت",
            13f, green, true
        ).apply {
            gravity = Gravity.CENTER
            background = shape(mint, 22f)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            isClickable = !currentIsLocal && currentReciterJson != null && currentRecitation != null
            setOnClickListener {
                val r = currentReciterJson
                val rec = currentRecitation
                if (r != null && rec != null && currentSurah in 1..114) downloadAudio(r, rec, currentSurah)
            }
        }
        page.addView(offline, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER })
        addGap(page, 12)
        page.addView(text(
            if (currentReciter.isBlank()) "اختر قارئاً ثم حدد السورة لبدء الاستماع."
            else "التلاوة الحالية: " + (surahNames.getOrNull(currentSurah - 1) ?: currentTitle),
            12f, muted
        ).apply { gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER })
        setPage(page)
        renderNavigation()
    }

    private fun showSleepTimer() {
        val choices = arrayOf("إيقاف المؤقت", "15 دقيقة", "30 دقيقة", "45 دقيقة", "60 دقيقة")
        AlertDialog.Builder(this)
            .setTitle("مؤقت إيقاف التلاوة")
            .setItems(choices) { _, which ->
                sleepTimer?.let { handler.removeCallbacks(it) }
                sleepTimer = null
                if (which == 0) {
                    Toast.makeText(this, "تم إلغاء المؤقت", Toast.LENGTH_SHORT).show()
                } else {
                    val minutes = listOf(15, 30, 45, 60)[which - 1]
                    val task = Runnable {
                        runCatching { player?.pause() }
                        sleepTimer = null
                        if (screen == 1) renderPlayerPage()
                        Toast.makeText(this, "توقف التشغيل حسب المؤقت", Toast.LENGTH_LONG).show()
                    }
                    sleepTimer = task
                    handler.postDelayed(task, minutes * 60 * 1000L)
                    Toast.makeText(this, "سيتوقف الصوت بعد " + minutes + " دقيقة", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun moveQueue(direction: Int) {
        if (queueSurahs.isEmpty() || queueIndex < 0) {
            Toast.makeText(this, "اختر تلاوة من صفحة القرّاء أولاً.", Toast.LENGTH_SHORT).show()
            return
        }
        val next = queueIndex + direction
        if (next !in queueSurahs.indices) {
            Toast.makeText(this, if (direction < 0) "هذه أول سورة في القائمة." else "وصلت إلى آخر القائمة.", Toast.LENGTH_SHORT).show()
            return
        }
        queueIndex = next
        startQueueTrack()
    }

    private fun downloadAudio(reciter: JSONObject, recitation: JSONObject, surah: Int) {
        Toast.makeText(this, "جارٍ تجهيز التنزيل…", Toast.LENGTH_SHORT).show()
        io.execute {
            try {
                val url = fetchAudioUrl(recitation, surah)
                val reciterName = reciter.optString("name", "قارئ")
                val safeName = reciterName.replace(Regex("[^\\p{L}\\p{N}_.-]"), "_")
                val filename = surah.toString().padStart(3, '0') + "_" + safeName + ".mp3"
                runOnUiThread {
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setTitle("سورة " + surahNames[surah - 1] + " · " + reciterName)
                        .setDescription("مصحف مع القلب · حفظ للاستماع دون إنترنت")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setAllowedOverMetered(true)
                        .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_MUSIC, filename)
                    val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                    Toast.makeText(this, "بدأ تنزيل سورة " + surahNames[surah - 1] + ". ستظهر في مكتبتي بعد اكتماله.", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                runOnUiThread { Toast.makeText(this, "تعذر تجهيز التنزيل. تحقق من الإنترنت.", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun renderLibraryPage() {
        val page = pageContainer()
        addHeader(page, "مكتبتي", "↻") { renderLibraryPage() }
        page.addView(text("تلاواتك المحفوظة على هذا الجهاز", 13f, muted))
        addGap(page, 8)
        val scroll = ScrollView(this)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(rows)
        val directory = getExternalFilesDir(Environment.DIRECTORY_MUSIC)
        val files = directory?.listFiles()?.filter { it.isFile && it.extension.equals("mp3", true) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (files.isEmpty()) {
            rows.addView(text("لا توجد تلاوات محفوظة بعد.\nافتح صفحة القرّاء، واختر الرواية والسورة، ثم اضغط تنزيل.", 14f, muted).apply {
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                setPadding(dp(18), dp(35), dp(18), dp(35))
            })
        } else {
            files.forEach { file ->
                val number = file.name.substringBefore("_").toIntOrNull()
                val surahName = number?.let { surahNames.getOrNull(it - 1) } ?: file.nameWithoutExtension
                val reciterName = file.nameWithoutExtension.substringAfter("_", "تلاوة").replace("_", " ")
                val row = card()
                val remove = action("×") {
                    if (currentFile?.absolutePath == file.absolutePath) {
                        runCatching { player?.release() }
                        player = null
                        currentFile = null
                        currentTitle = "اختر قارئاً وسورة"
                        currentReciter = ""
                    }
                    file.delete()
                    renderLibraryPage()
                }.apply { setTextColor(red) }
                row.addView(remove, LinearLayout.LayoutParams(dp(40), dp(40)))
                val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                details.addView(text("سورة " + surahName, 15f, ink, true))
                details.addView(text(reciterName, 10f, muted))
                val savedAt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(file.lastModified()))
                details.addView(text("محفوظ دون إنترنت · " + savedAt, 10f, 0xff679987.toInt()))
                row.addView(details, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    setMargins(dp(8), 0, dp(5), 0)
                })
                row.addView(action("▶", true) { playLocal(file) }, LinearLayout.LayoutParams(dp(45), dp(42)))
                rows.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            }
        }
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addGap(page, 8)
        page.addView(text("تظل الملفات في مكتبتك ما دمت لم تحذفها أو تحذف التطبيق.", 11f, muted))
        setPage(page)
    }

    private fun playLocal(file: File) {
        currentFile = file
        currentIsLocal = true
        val n = file.name.substringBefore("_").toIntOrNull() ?: 0
        currentSurah = n
        currentTitle = if (n in 1..114) "سورة " + surahNames[n - 1] else file.nameWithoutExtension
        currentReciter = file.nameWithoutExtension.substringAfter("_", "تلاوة").replace("_", " ")
        currentReciterJson = null
        currentRecitation = null
        queueSurahs = emptyList()
        queueIndex = -1
        preparing = true
        screen = 1
        renderScreen()
        prepareLocal(file)
    }

    private fun timeText(milliseconds: Int): String {
        val total = (milliseconds / 1000).coerceAtLeast(0)
        return String.format(Locale.getDefault(), "%02d:%02d", total / 60, total % 60)
    }

    private fun api(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 18000
        connection.readTimeout = 30000
        connection.setRequestProperty("Accept", "application/json")
        try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP " + connection.responseCode)
            return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        sleepTimer?.let { handler.removeCallbacks(it) }
        runCatching { player?.release() }
        player = null
        io.shutdownNow()
        super.onDestroy()
    }
}