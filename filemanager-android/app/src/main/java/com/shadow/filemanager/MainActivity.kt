package com.shadow.filemanager

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageInstaller
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val pageBg = Color.rgb(14, 18, 26)
    private val cardBg = Color.rgb(25, 32, 44)
    private val itemBg = Color.rgb(31, 40, 54)
    private val accent = Color.rgb(76, 145, 255)
    private val textMain = Color.rgb(241, 245, 251)
    private val textMuted = Color.rgb(154, 169, 190)
    private val green = Color.rgb(81, 190, 145)

    private val storageRoot: File by lazy { Environment.getExternalStorageDirectory() }
    private val currentPaths = arrayOf("", "")
    private val selectedPaths = arrayListOf(LinkedHashSet<String>(), LinkedHashSet<String>())
    private val searchTerms = arrayOf("", "")
    private val searchResults = arrayOfNulls<List<File>>(2)
    private val searching = booleanArrayOf(false, false)

    private var activePane = 0
    private var splitMode = false
    private var clipboardFiles: List<File> = emptyList()
    private var clipboardIsCut = false
    private var sortMode = SortMode.NAME
    private var statusMessage = "اضغط على مجلد لفتحه، واضغط مطولًا على عنصر لتحديده."
    private var statusView: TextView? = null
    private var searchInput: EditText? = null
    private var pendingInstallUri: Uri? = null

    companion object {
        private const val ACTION_INSTALL_STATUS = "com.shadow.filemanager.INSTALL_STATUS"
    }

    private enum class SortMode { NAME, SIZE, DATE }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = pageBg
        window.navigationBarColor = pageBg
        currentPaths[0] = storageRoot.absolutePath
        currentPaths[1] = storageRoot.absolutePath
        render()
        checkStoragePermission()
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (statusView != null) {
            if (hasStorageAccess()) {
                statusMessage = "التخزين جاهز • يمكنك تصفح الملفات وإدارتها."
            } else {
                statusMessage = "امنح إذن إدارة كل الملفات لعرض محتويات الهاتف."
            }
            render()
        }
        val waitingUri = pendingInstallUri
        if (waitingUri != null && canInstallUnknownApps()) {
            pendingInstallUri = null
            beginApkInstall(waitingUri)
        }
    }

    private fun hasStorageAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun checkStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                AlertDialog.Builder(this)
                    .setTitle("السماح بإدارة الملفات")
                    .setMessage("يحتاج التطبيق إلى إذن إدارة كل الملفات حتى يعرض المجلدات وينسخها وينقلها ويحذفها من مساحة التخزين الداخلية.")
                    .setPositiveButton("فتح الإعدادات") { _, _ -> openPermissionSettings() }
                    .setNegativeButton("ليس الآن") { _, _ ->
                        statusMessage = "لم يتم منح الإذن. اضغط زر صلاحية التخزين عند الاستعداد."
                        render()
                    }
                    .show()
            }
        } else if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                41
            )
        }
    }

    private fun openPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + packageName)
                )
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            checkStoragePermission()
        }
    }

    @Deprecated("Kept for Android compatibility")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) {
            statusMessage = if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                "تم منح إذن التخزين."
            } else {
                "إذن التخزين غير ممنوح."
            }
            render()
        }
    }

    private fun render() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(12), dp(14), dp(8))
            setBackgroundColor(pageBg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = label("SF", 16, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = rounded(accent, 15)
            setPadding(dp(13), dp(10), dp(13), dp(10))
        }
        header.addView(logo)
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        titleBox.addView(label("ملفاتي", 21, textMain, true))
        titleBox.addView(label("إدارة ملفات الهاتف", 11, textMuted, false))
        header.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(actionButton(if (splitMode) "لوحة واحدة" else "لوحتان") {
            splitMode = !splitMode
            render()
        }, LinearLayout.LayoutParams(-2, dp(42)))
        page.addView(header)

        page.addView(storageCard(), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
            bottomMargin = dp(10)
        })

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val input = EditText(this).apply {
            setSingleLine(true)
            textSize = 14f
            setTextColor(textMain)
            setHintTextColor(textMuted)
            hint = "ابحث داخل المجلد الحالي..."
            inputType = InputType.TYPE_CLASS_TEXT
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(itemBg, 13)
            setText(searchTerms[activePane])
        }
        searchInput = input
        searchRow.addView(input, LinearLayout.LayoutParams(0, dp(46), 1f))
        searchRow.addView(actionButton("بحث") { runSearch(input.text.toString()) }, LinearLayout.LayoutParams(dp(66), dp(46)).apply {
            marginStart = dp(7)
        })
        searchRow.addView(actionButton("×") {
            searchTerms[activePane] = ""
            searchResults[activePane] = null
            searching[activePane] = false
            render()
        }, LinearLayout.LayoutParams(dp(44), dp(46)))
        page.addView(searchRow)

        val selectedCount = selectedPaths[activePane].size
        val toolsScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(8))
        }
        if (selectedCount > 0) {
            toolsRow.addView(actionButton("✓ تحديد الكل") { selectAllVisible() })
            toolsRow.addView(actionButton("نسخ") { copySelection(false) })
            toolsRow.addView(actionButton("قص") { copySelection(true) })
            toolsRow.addView(actionButton("لصق") { pasteClipboard() })
            toolsRow.addView(actionButton("إعادة تسمية") { renameSelection() })
            toolsRow.addView(actionButton("حذف") { deleteSelection() })
            toolsRow.addView(actionButton("مشاركة") { shareSelection() })
            toolsRow.addView(actionButton("إلغاء") { selectedPaths[activePane].clear(); statusMessage = "تم إلغاء التحديد."; render() })
        } else {
            toolsRow.addView(actionButton("＋ مجلد") { createEntry(true) })
            toolsRow.addView(actionButton("＋ ملف") { createEntry(false) })
            toolsRow.addView(actionButton("لصق") { pasteClipboard() })
            toolsRow.addView(actionButton("ترتيب") { cycleSort() })
            toolsRow.addView(actionButton("تحديد الكل") { selectAllVisible() })
        }
        toolsScroll.addView(toolsRow)
        page.addView(toolsScroll)
        if (selectedCount > 0) page.addView(label("تم تحديد $selectedCount عنصر", 12, accent, true).apply { setPadding(dp(3), 0, dp(3), dp(7)) })

        val status = label(statusMessage, 11, textMuted, false).apply {
            setPadding(dp(3), dp(2), dp(3), dp(8))
        }
        statusView = status
        page.addView(status)

        val panes = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = if (splitMode) 2f else 1f
        }
        if (splitMode) {
            panes.addView(makePane(0), LinearLayout.LayoutParams(0, -1, 1f))
            val separator = View(this).apply { setBackgroundColor(Color.rgb(55, 68, 88)) }
            panes.addView(separator, LinearLayout.LayoutParams(dp(1), -1))
            panes.addView(makePane(1), LinearLayout.LayoutParams(0, -1, 1f))
        } else {
            panes.addView(makePane(activePane), LinearLayout.LayoutParams(-1, -1))
        }
        page.addView(panes, LinearLayout.LayoutParams(-1, 0, 1f))

        page.addView(label("اضغط لفتح • ضغط مطول للتحديد • النسخ أو القص ثم اللصق", 10, textMuted, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(3))
        })

        setContentView(page)
    }

    private fun storageCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(11), dp(13), dp(11))
            background = rounded(cardBg, 17)
        }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(label("التخزين الداخلي", 14, textMain, true), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(actionButton("صلاحية التخزين") { openPermissionSettings() })
        card.addView(head)
        try {
            val stat = StatFs(storageRoot.absolutePath)
            val total = stat.totalBytes
            val free = stat.availableBytes
            val used = (total - free).coerceAtLeast(0L)
            card.addView(label(formatBytes(used) + " مستخدم  •  " + formatBytes(free) + " متاح من " + formatBytes(total), 11, textMuted, false))
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = rounded(Color.rgb(48, 59, 77), 8)
                clipToOutline = true
            }
            val ratio = if (total <= 0L) 0.0 else used.toDouble() / total.toDouble()
            val usedView = View(this).apply { setBackgroundColor(accent) }
            val freeView = View(this).apply { setBackgroundColor(Color.rgb(48, 59, 77)) }
            bar.addView(usedView, LinearLayout.LayoutParams(0, dp(7), ratio.toFloat().coerceIn(0.01f, 0.99f)))
            bar.addView(freeView, LinearLayout.LayoutParams(0, dp(7), (1.0 - ratio).toFloat().coerceIn(0.01f, 0.99f)))
            card.addView(bar, LinearLayout.LayoutParams(-1, dp(7)).apply { topMargin = dp(8) })
        } catch (_: Exception) {
            card.addView(label("تعذر قراءة مساحة التخزين.", 11, textMuted, false))
        }
        return card
    }

    private fun makePane(index: Int): View {
        val pane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(8), dp(7), dp(7))
            background = rounded(if (activePane == index) Color.rgb(30, 43, 61) else cardBg, 16)
            setOnClickListener {
                if (activePane != index) {
                    activePane = index
                    render()
                }
            }
        }
        val current = File(currentPaths[index])
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = if (index == 0) "المجلد الأول" else "المجلد الثاني"
        val titleColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleColumn.addView(label(title + if (activePane == index) " • نشطة" else "", 13, textMain, true))
        titleColumn.addView(label(displayPath(current), 10, textMuted, false).apply { maxLines = 2 })
        top.addView(titleColumn, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(actionButton("↑") { activePane = index; goUp(index) }, LinearLayout.LayoutParams(dp(42), dp(38)))
        top.addView(actionButton("⟳") { activePane = index; searchTerms[index] = ""; searchResults[index] = null; render() },
            LinearLayout.LayoutParams(dp(42), dp(38)).apply { marginStart = dp(5) })
        pane.addView(top)
        pane.addView(View(this).apply { setBackgroundColor(Color.rgb(52, 65, 84)) }, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(8)
            bottomMargin = dp(5)
        })

        if (!hasStorageAccess()) {
            pane.addView(label("يلزم منح إذن إدارة كل الملفات لعرض المجلدات.", 13, textMuted, false).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(28), dp(12), dp(28))
            })
            return pane
        }

        val visible = visibleFiles(index)
        val countText = if (searching[index]) {
            "جارٍ البحث..."
        } else {
            visible.size.toString() + " عنصر"
        }
        pane.addView(label(countText, 10, textMuted, false).apply {
            setPadding(dp(4), dp(3), dp(4), dp(5))
        })

        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (!current.exists() || !current.isDirectory || !current.canRead()) {
            list.addView(label("لا يمكن فتح هذا المجلد.", 13, textMuted, false).apply {
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(30), dp(10), dp(30))
            })
        } else if (visible.isEmpty()) {
            val emptyText = if (searchTerms[index].isNotBlank()) "لا توجد نتائج مطابقة." else "هذا المجلد فارغ."
            list.addView(label(emptyText, 13, textMuted, false).apply {
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(30), dp(10), dp(30))
            })
        } else {
            visible.forEach { file -> list.addView(fileRow(file, index)) }
        }
        scroll.addView(list)
        pane.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return pane
    }

    private fun visibleFiles(index: Int): List<File> {
        val folder = File(currentPaths[index])
        val base = if (searchTerms[index].isNotBlank()) {
            searchResults[index] ?: emptyList()
        } else {
            folder.listFiles()?.toList() ?: emptyList()
        }
        return base.filter { it.exists() }.sortedWith(Comparator { a, b ->
            if (a.isDirectory != b.isDirectory) {
                if (a.isDirectory) -1 else 1
            } else {
                when (sortMode) {
                    SortMode.NAME -> a.name.lowercase(Locale.getDefault()).compareTo(b.name.lowercase(Locale.getDefault()))
                    SortMode.SIZE -> b.length().compareTo(a.length())
                    SortMode.DATE -> b.lastModified().compareTo(a.lastModified())
                }
            }
        })
    }

    private fun fileRow(file: File, paneIndex: Int): View {
        val selected = selectedPaths[paneIndex].contains(file.absolutePath)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(11), dp(10), dp(11))
            background = rounded(if (selected) Color.rgb(40, 73, 112) else itemBg, 12)
            setOnClickListener { onFileClicked(file, paneIndex) }
            setOnLongClickListener {
                activePane = paneIndex
                val set = selectedPaths[paneIndex]
                if (!set.add(file.absolutePath)) set.remove(file.absolutePath)
                statusMessage = "العناصر المحددة: " + set.size
                render()
                true
            }
        }
        val icon = label(fileIcon(file), 27, textMain, false).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(42, 54, 72), 10)
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
        row.addView(icon)
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), 0, dp(3), 0)
        }
        details.addView(label(file.name, 15, textMain, true).apply { maxLines = 1 })
        val info = if (file.isDirectory) {
            val number = try { file.list()?.size ?: 0 } catch (_: Exception) { 0 }
            "مجلد • " + number + " عنصر"
        } else {
            formatBytes(file.length()) + " • " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(file.lastModified()))
        }
        details.addView(label(info, 11, textMuted, false).apply { maxLines = 1 })
        row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
        if (selected) row.addView(label("✓", 18, green, true).apply { setPadding(dp(5), 0, dp(2), 0) })
        return row
    }

    private fun onFileClicked(file: File, paneIndex: Int) {
        activePane = paneIndex
        val selection = selectedPaths[paneIndex]
        if (selection.isNotEmpty()) {
            if (!selection.add(file.absolutePath)) selection.remove(file.absolutePath)
            statusMessage = "العناصر المحددة: " + selection.size
            render()
        } else if (file.isDirectory) {
            currentPaths[paneIndex] = file.absolutePath
            searchTerms[paneIndex] = ""
            searchResults[paneIndex] = null
            render()
        } else {
            openFile(file)
        }
    }

    private fun goUp(index: Int) {
        val current = File(currentPaths[index])
        val parent = current.parentFile ?: return
        val root = storageRoot.absolutePath
        if (parent.absolutePath == root || parent.absolutePath.startsWith(root + File.separator)) {
            currentPaths[index] = parent.absolutePath
            searchTerms[index] = ""
            searchResults[index] = null
            selectedPaths[index].clear()
            render()
        } else {
            toast("وصلت إلى جذر التخزين الداخلي.")
        }
    }

    override fun onBackPressed() {
        if (searchTerms[activePane].isNotBlank()) {
            searchTerms[activePane] = ""
            searchResults[activePane] = null
            searching[activePane] = false
            render()
            return
        }
        if (selectedPaths[activePane].isNotEmpty()) {
            selectedPaths[activePane].clear()
            render()
            return
        }
        val before = currentPaths[activePane]
        goUp(activePane)
        if (before == currentPaths[activePane]) super.onBackPressed()
    }

    private fun runSearch(rawQuery: String) {
        val query = rawQuery.trim()
        val pane = activePane
        if (query.isEmpty()) {
            searchTerms[pane] = ""
            searchResults[pane] = null
            searching[pane] = false
            statusMessage = "تم إلغاء البحث."
            render()
            return
        }
        val start = File(currentPaths[pane])
        searchTerms[pane] = query
        searchResults[pane] = emptyList()
        searching[pane] = true
        statusMessage = "يتم البحث داخل " + start.name + " ..."
        render()
        thread(name = "file-search") {
            val results = ArrayList<File>()
            val pending = java.util.ArrayDeque<File>()
            pending.add(start)
            var visited = 0
            while (pending.isNotEmpty() && results.size < 500 && visited < 8000) {
                val folder = pending.removeFirst()
                visited++
                val children = try { folder.listFiles() } catch (_: Exception) { null } ?: continue
                for (child in children) {
                    if (child.name.contains(query, ignoreCase = true)) results.add(child)
                    if (child.isDirectory && child.canRead() && !child.name.startsWith(".")) {
                        pending.add(child)
                    }
                    if (results.size >= 500 || visited >= 8000) break
                }
            }
            runOnUiThread {
                searchResults[pane] = results
                searching[pane] = false
                statusMessage = "نتائج البحث: " + results.size + " • الحد الأقصى 500 نتيجة."
                render()
            }
        }
    }

    private fun createEntry(folder: Boolean) {
        val parent = activeDirectory()
        if (!parent.isDirectory || !parent.canWrite()) return toast("لا يمكن الكتابة داخل هذا المجلد.")
        val field = EditText(this).apply {
            setTextColor(textMain)
            setHintTextColor(textMuted)
            hint = if (folder) "اسم المجلد" else "اسم الملف مع الامتداد"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        AlertDialog.Builder(this)
            .setTitle(if (folder) "إنشاء مجلد" else "إنشاء ملف")
            .setView(field)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("إنشاء") { _, _ ->
                val name = field.text.toString().trim()
                if (!validName(name)) return@setPositiveButton toast("اسم الملف غير صالح.")
                val target = File(parent, name)
                if (target.exists()) return@setPositiveButton toast("يوجد عنصر بهذا الاسم.")
                val ok = if (folder) target.mkdir() else target.createNewFile()
                statusMessage = if (ok) "تم إنشاء " + name else "تعذر إنشاء العنصر."
                render()
            }.show()
    }

    private fun copySelection(cut: Boolean) {
        val selected = selectedNow()
        if (selected.isEmpty()) return toast("حدد عنصرًا واحدًا على الأقل بالضغط المطول.")
        clipboardFiles = selected
        clipboardIsCut = cut
        statusMessage = if (cut) "تم تجهيز " + selected.size + " عنصر للنقل." else "تم نسخ " + selected.size + " عنصر."
        render()
    }

    private fun pasteClipboard() {
        if (clipboardFiles.isEmpty()) return toast("الحافظة فارغة.")
        val destination = activeDirectory()
        if (!destination.isDirectory || !destination.canWrite()) return toast("لا يمكن الكتابة في هذا المجلد.")
        val sources = clipboardFiles.toList()
        val move = clipboardIsCut
        val pane = activePane
        runFileOperation(if (move) "جارٍ نقل العناصر..." else "جارٍ نسخ العناصر...") {
            var completed = 0
            for (source in sources) {
                if (!source.exists()) continue
                val sourcePath = source.canonicalPath
                val destPath = destination.canonicalPath
                if (destPath == sourcePath || destPath.startsWith(sourcePath + File.separator)) {
                    throw IllegalStateException("لا يمكن وضع المجلد داخل نفسه.")
                }
                if (move && source.parentFile?.canonicalPath == destPath) {
                    completed++
                    continue
                }
                val target = uniqueTarget(destination, source)
                if (move) {
                    if (!source.renameTo(target)) {
                        source.copyRecursively(target, overwrite = false)
                        if (!source.deleteRecursively()) throw IllegalStateException("تم النسخ لكن تعذر حذف الأصل.")
                    }
                } else {
                    source.copyRecursively(target, overwrite = false)
                }
                completed++
            }
            if (move) {
                clipboardFiles = emptyList()
                clipboardIsCut = false
            }
            selectedPaths[pane].clear()
            "اكتملت العملية • " + completed + " عنصر."
        }
    }

    private fun uniqueTarget(destination: File, source: File): File {
        val name = source.name
        var candidate = File(destination, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val stem = if (!source.isDirectory && dot > 0) name.substring(0, dot) else name
        val extension = if (!source.isDirectory && dot > 0) name.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(destination, stem + " (" + index + ")" + extension)
            index++
        }
        return candidate
    }

    private fun renameSelection() {
        val selected = selectedNow()
        if (selected.size != 1) return toast("حدد عنصرًا واحدًا فقط لإعادة تسميته.")
        val item = selected[0]
        val field = EditText(this).apply {
            setText(item.name)
            setSelection(text.length)
            setTextColor(textMain)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        AlertDialog.Builder(this)
            .setTitle("إعادة تسمية")
            .setView(field)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                val name = field.text.toString().trim()
                if (!validName(name)) return@setPositiveButton toast("اسم الملف غير صالح.")
                val target = File(item.parentFile, name)
                if (target.exists()) return@setPositiveButton toast("يوجد عنصر بهذا الاسم.")
                if (item.renameTo(target)) {
                    selectedPaths[activePane].clear()
                    statusMessage = "تمت إعادة التسمية."
                    render()
                } else toast("تعذرت إعادة التسمية.")
            }.show()
    }

    private fun deleteSelection() {
        val selected = selectedNow()
        if (selected.isEmpty()) return toast("حدد الملفات التي تريد حذفها.")
        val names = selected.take(4).joinToString("\n") { it.name } +
            if (selected.size > 4) "\nو " + (selected.size - 4) + " عناصر أخرى" else ""
        AlertDialog.Builder(this)
            .setTitle("تأكيد الحذف")
            .setMessage("سيتم حذف هذه العناصر نهائيًا:\n" + names)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حذف") { _, _ ->
                val pane = activePane
                runFileOperation("جارٍ حذف العناصر...") {
                    var deleted = 0
                    selected.forEach { if (it.exists() && it.deleteRecursively()) deleted++ }
                    selectedPaths[pane].clear()
                    "تم حذف " + deleted + " عنصر."
                }
            }.show()
    }

    private fun shareSelection() {
        val selected = selectedNow()
        if (selected.size != 1 || selected[0].isDirectory) return toast("حدد ملفًا واحدًا لمشاركته.")
        try {
            val file = selected[0]
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType(file)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "مشاركة الملف"))
        } catch (_: Exception) {
            toast("تعذرت مشاركة هذا الملف.")
        }
    }

    private fun openFile(file: File) {
        val ext = file.extension.lowercase(Locale.ROOT)
        if (ext == "apk") {
            try {
                installApkUri(FileProvider.getUriForFile(this, packageName + ".fileprovider", file))
            } catch (_: Exception) {
                toast("تعذر تجهيز ملف APK للتثبيت.")
            }
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "فتح باستخدام"))
        } catch (_: Exception) {
            AlertDialog.Builder(this)
                .setTitle(file.name)
                .setMessage("لم يتم العثور على تطبيق لفتح الملف.\\n" + file.absolutePath)
                .setPositiveButton("حسنًا", null)
                .show()
        }
    }

    private fun handleIncomingIntent(source: Intent?) {
        if (source == null) return
        if (source.action == ACTION_INSTALL_STATUS) {
            handleInstallStatus(source)
            return
        }
        if (source.action != Intent.ACTION_VIEW && source.action != Intent.ACTION_SEND && source.action != "android.intent.action.INSTALL_PACKAGE") return
        val uri = source.data
            ?: source.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            ?: source.clipData?.getItemAt(0)?.uri
            ?: return
        val incomingType = source.type ?: try { contentResolver.getType(uri) } catch (_: Exception) { null }
        val looksLikeApk = incomingType == "application/vnd.android.package-archive" ||
            uri.toString().substringBefore('?').lowercase(Locale.ROOT).endsWith(".apk")
        if (looksLikeApk) installApkUri(uri)
    }

    private fun canInstallUnknownApps(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()
    }

    private fun installApkUri(uri: Uri) {
        if (!canInstallUnknownApps()) {
            pendingInstallUri = uri
            AlertDialog.Builder(this)
                .setTitle("السماح بتثبيت التطبيقات")
                .setMessage("فعّل السماح بتثبيت التطبيقات من ملفاتي. بعد الرجوع سيبدأ مُثبّت أندرويد الرسمي.")
                .setPositiveButton("فتح الإعدادات") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + packageName)))
                }
                .setNegativeButton("إلغاء") { _, _ -> pendingInstallUri = null }
                .show()
            return
        }
        beginApkInstall(uri)
    }

    private fun beginApkInstall(uri: Uri) {
        statusMessage = "جارٍ تجهيز التطبيق لمُثبّت أندرويد..."
        render()
        thread(name = "apk-install-session") {
            var sessionId = -1
            try {
                val installer = packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    val input = contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("تعذر قراءة ملف APK.")
                    input.use { source ->
                        session.openWrite("base.apk", 0, -1).use { output ->
                            source.copyTo(output)
                            session.fsync(output)
                        }
                    }
                    val callback = Intent(this, MainActivity::class.java).apply {
                        action = ACTION_INSTALL_STATUS
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val statusPendingIntent = PendingIntent.getActivity(this, sessionId, callback, flags)
                    session.commit(statusPendingIntent.intentSender)
                }
                runOnUiThread {
                    statusMessage = "تم إرسال الملف إلى مُثبّت أندرويد. أكمل التأكيد على الشاشة."
                    render()
                    toast("أكمل تثبيت التطبيق من نافذة أندرويد.")
                }
            } catch (error: Exception) {
                if (sessionId >= 0) {
                    try { packageManager.packageInstaller.abandonSession(sessionId) } catch (_: Exception) { }
                }
                runOnUiThread {
                    statusMessage = "تعذر تجهيز ملف APK للتثبيت."
                    render()
                    toast(error.message ?: "فشل تجهيز ملف التثبيت.")
                }
            }
        }
    }

    private fun handleInstallStatus(result: Intent) {
        val status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmation: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                result.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirmation != null) {
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(confirmation)
            } else {
                toast("افتح إشعار مُثبّت أندرويد لإكمال التثبيت.")
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            statusMessage = "اكتمل تثبيت التطبيق."
            render()
            toast("تم تثبيت التطبيق بنجاح.")
        } else {
            val detail = result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "رفض النظام تثبيت التطبيق."
            statusMessage = "لم يكتمل التثبيت."
            render()
            toast("تعذر التثبيت: " + detail)
        }
    }

    private fun cycleSort() {
        sortMode = when (sortMode) {
            SortMode.NAME -> SortMode.DATE
            SortMode.DATE -> SortMode.SIZE
            SortMode.SIZE -> SortMode.NAME
        }
        val name = when (sortMode) {
            SortMode.NAME -> "الاسم"
            SortMode.DATE -> "الأحدث"
            SortMode.SIZE -> "الحجم"
        }
        statusMessage = "الترتيب حسب: " + name
        render()
    }

    private fun selectAllVisible() {
        val files = visibleFiles(activePane)
        selectedPaths[activePane].clear()
        files.forEach { selectedPaths[activePane].add(it.absolutePath) }
        statusMessage = "تم تحديد " + files.size + " عنصر."
        render()
    }

    private fun runFileOperation(message: String, operation: () -> String) {
        val pane = activePane
        statusMessage = message
        render()
        thread(name = "file-operation") {
            try {
                val result = operation()
                runOnUiThread {
                    statusMessage = result
                    render()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    statusMessage = "تعذرت العملية: " + (error.message ?: "خطأ غير معروف")
                    render()
                }
            }
        }
    }

    private fun selectedNow(): List<File> {
        return selectedPaths[activePane].map { File(it) }.filter { it.exists() }
    }

    private fun activeDirectory(): File = File(currentPaths[activePane])

    private fun displayPath(file: File): String {
        val root = storageRoot.absolutePath
        val relative = file.absolutePath.removePrefix(root).trim(File.separatorChar)
        return if (relative.isBlank()) "التخزين الداخلي" else "التخزين الداخلي / " + relative
    }

    private fun validName(name: String): Boolean {
        return name.isNotBlank() && name != "." && name != ".." &&
            !name.contains("/") && !name.contains("\\") && name.length <= 240
    }

    private fun fileIcon(file: File): String {
        if (file.isDirectory) return "📁"
        return when (file.extension.lowercase(Locale.getDefault())) {
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic" -> "🖼️"
            "mp4", "mkv", "avi", "mov", "3gp", "webm" -> "🎬"
            "mp3", "wav", "m4a", "ogg", "flac", "aac" -> "🎵"
            "pdf" -> "📕"
            "zip", "rar", "7z", "tar", "gz" -> "🗜️"
            "apk", "xapk" -> "📦"
            "doc", "docx", "txt", "rtf" -> "📝"
            "html", "htm", "js", "css", "json", "xml", "kt", "java", "py" -> "💻"
            else -> "📄"
        }
    }

    private fun mimeType(file: File): String {
        return when (file.extension.lowercase(Locale.getDefault())) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            "txt" -> "text/plain"
            "html", "htm" -> "text/html"
            else -> "*/*"
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return bytes.toString() + " B"
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 2
        }
    }

    private fun actionButton(value: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = value
            textSize = 12f
            setTextColor(textMain)
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setPadding(dp(11), dp(7), dp(11), dp(7))
            background = rounded(Color.rgb(40, 54, 73), 12)
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(-2, dp(40)).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
