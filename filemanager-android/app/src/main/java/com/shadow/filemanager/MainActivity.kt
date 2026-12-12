package com.shadow.filemanager

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.documentfile.provider.DocumentFile

class MainActivity : Activity() {
    private val bg = Color.rgb(16,20,28)
    private val panel = Color.rgb(27,33,44)
    private val fg = Color.rgb(238,242,248)
    private val muted = Color.rgb(154,166,184)
    private var treeUri: Uri? = null
    private var left: DocumentFile? = null
    private var right: DocumentFile? = null
    private var split = false
    private var selected: DocumentFile? = null
    private var copied: DocumentFile? = null
    private lateinit var page: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        treeUri = getPreferences(0).getString("tree", null)?.let { Uri.parse(it) }
        treeUri?.let {
            left = DocumentFile.fromTreeUri(this, it)
            right = left
        }
        render()
    }

    private fun render() {
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14,14,14,10)
            setBackgroundColor(bg)
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(text("مدير الملفات",23,fg,true), LinearLayout.LayoutParams(0,-2,1f))
        top.addView(button(if (split) "لوحة واحدة" else "لوحتان") { split = !split; render() })
        page.addView(top)
        page.addView(text("واجهة ثنائية اللوحات • إدارة ملفات الهاتف",12,muted,false))
        page.addView(button(if (treeUri == null) "＋ اختيار مجلد الهاتف" else "تغيير مجلد الوصول") { chooseFolder() })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("مجلد جديد") { newFolder() }, weight())
        actions.addView(button("نسخ") { copySelected() }, weight())
        actions.addView(button("لصق") { paste() }, weight())
        page.addView(actions)
        val actions2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions2.addView(button("إعادة تسمية") { rename() }, weight())
        actions2.addView(button("حذف") { deleteSelected() }, weight())
        actions2.addView(button("تحديث") { render() }, weight())
        page.addView(actions2)
        status = text(if (treeUri == null) "اختر مجلدًا لمنح التطبيق صلاحية الوصول." else "اضغط على مجلد لفتحه، أو اضغط مطولًا لتحديد ملف.",12,muted,false)
        page.addView(status)
        val panes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        panes.addView(makePane("المجلد الأول",left,true), LinearLayout.LayoutParams(0,-1,1f))
        if (split) {
            val line = android.view.View(this).apply { setBackgroundColor(Color.DKGRAY) }
            panes.addView(line, LinearLayout.LayoutParams(1,-1))
            panes.addView(makePane("المجلد الثاني",right,false), LinearLayout.LayoutParams(0,-1,1f))
        }
        page.addView(panes, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(page)
    }

    private fun makePane(title: String, dir: DocumentFile?, first: Boolean): ScrollView {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(6,8,6,8)
            setBackgroundColor(panel)
        }
        box.addView(text(title,14,fg,true))
        box.addView(text(dir?.name ?: "لم يتم اختيار مجلد",11,muted,false))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val files = dir?.listFiles()?.sortedWith(compareByDescending<DocumentFile> { it.isDirectory }.thenBy { it.name ?: "" })
        if (files.isNullOrEmpty()) {
            list.addView(text(if (dir == null) "اختر مجلدًا للبدء" else "المجلد فارغ",13,muted,false))
        } else {
            files.forEach { item ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(7,10,5,10)
                    setBackgroundColor(if (selected?.uri == item.uri) Color.rgb(42,67,102) else panel)
                }
                val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                line.addView(text(if (item.isDirectory) "📁" else fileIcon(item.name),17,fg,false))
                line.addView(text(item.name ?: "بدون اسم",13,fg,false), LinearLayout.LayoutParams(0,-2,1f))
                row.addView(line)
                row.addView(text(if (item.isDirectory) "مجلد" else sizeText(item.length()),10,muted,false))
                row.setOnClickListener {
                    selected = item
                    if (item.isDirectory) {
                        if (first) left = item else right = item
                        render()
                    } else {
                        openItem(item)
                        render()
                    }
                }
                row.setOnLongClickListener {
                    selected = item
                    render()
                    status.text = "تم تحديد: " + (item.name ?: "")
                    true
                }
                list.addView(row)
                list.addView(android.view.View(this).apply { setBackgroundColor(Color.rgb(45,53,67)) }, LinearLayout.LayoutParams(-1,1))
            }
        }
        val scroll = ScrollView(this)
        scroll.addView(list)
        box.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        val outer = ScrollView(this)
        outer.addView(box)
        return outer
    }

    private fun chooseFolder() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(i,100)
    }

    @Deprecated("Kept for Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            contentResolver.takePersistableUriPermission(uri,flags)
            treeUri = uri
            getPreferences(0).edit().putString("tree",uri.toString()).apply()
            left = DocumentFile.fromTreeUri(this,uri)
            right = left
            selected = null
            render()
        }
    }

    private fun current() = left

    private fun newFolder() {
        val dir = current() ?: return toast("اختر مجلد الهاتف أولًا")
        ask("اسم المجلد الجديد","") { name ->
            if (name.isNotBlank()) {
                if (dir.findFile(name) != null) toast("الاسم مستخدم بالفعل")
                else { dir.createDirectory(name); render() }
            }
        }
    }

    private fun copySelected() {
        val item = selected ?: return toast("حدد عنصرًا أولًا")
        copied = item
        toast("تم نسخ العنصر")
    }

    private fun paste() {
        val source = copied ?: return toast("لا يوجد عنصر منسوخ")
        val target = current() ?: return toast("اختر مجلد الهاتف أولًا")
        val name = source.name ?: "نسخة"
        if (target.findFile(name) != null) return toast("يوجد عنصر بالاسم نفسه")
        try {
            copyDocument(source,target,name)
            toast("اكتمل النسخ")
            render()
        } catch (e: Exception) {
            toast("فشل النسخ")
        }
    }

    private fun copyDocument(source: DocumentFile, target: DocumentFile, name: String) {
        if (source.isDirectory) {
            val folder = target.createDirectory(name) ?: throw Exception("create directory failed")
            source.listFiles().forEach { child -> copyDocument(child,folder,child.name ?: "ملف") }
        } else {
            val outFile = target.createFile(source.type ?: "application/octet-stream",name) ?: throw Exception("create file failed")
            val input = contentResolver.openInputStream(source.uri) ?: throw Exception("open input failed")
            val output = contentResolver.openOutputStream(outFile.uri) ?: throw Exception("open output failed")
            input.use { ins -> output.use { outs -> ins.copyTo(outs) } }
        }
    }

    private fun rename() {
        val item = selected ?: return toast("حدد عنصرًا أولًا")
        ask("الاسم الجديد",item.name ?: "") { name ->
            if (name.isNotBlank()) {
                if (item.renameTo(name)) { selected = null; render() } else toast("تعذرت إعادة التسمية")
            }
        }
    }

    private fun deleteSelected() {
        val item = selected ?: return toast("حدد عنصرًا أولًا")
        AlertDialog.Builder(this).setTitle("حذف العنصر")
            .setMessage("هل تريد حذف " + (item.name ?: "هذا العنصر") + "؟")
            .setNegativeButton("إلغاء",null)
            .setPositiveButton("حذف") { _,_ ->
                if (item.delete()) { selected = null; render() } else toast("تعذر الحذف")
            }.show()
    }

    private fun openItem(item: DocumentFile) {
        try {
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(item.uri,item.type ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(i)
        } catch (_: Exception) { toast("لا يوجد تطبيق مناسب لفتح هذا الملف") }
    }

    private fun ask(title: String, initial: String, done: (String) -> Unit) {
        val input = EditText(this).apply { setText(initial); setTextColor(fg) }
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setNegativeButton("إلغاء",null)
            .setPositiveButton("موافق") { _,_ -> done(input.text.toString().trim()) }.show()
    }

    private fun button(caption: String, click: () -> Unit) = Button(this).apply {
        text = caption
        isAllCaps = false
        textSize = 12f
        setTextColor(fg)
        setBackgroundColor(Color.rgb(39,52,72))
        setOnClickListener { click() }
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface,android.graphics.Typeface.BOLD)
        setPadding(4,6,4,6)
    }

    private fun weight() = LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd = 4 }
    private fun fileIcon(name: String?): String {
        val ext = name?.substringAfterLast('.',"")?.lowercase()
        return when (ext) {
            "jpg","jpeg","png","gif","webp" -> "🖼️"
            "mp4","mkv","avi","mov" -> "🎬"
            "mp3","wav","m4a","ogg" -> "🎵"
            "pdf" -> "📕"
            "zip","rar","7z" -> "🗜️"
            "apk" -> "📦"
            else -> "📄"
        }
    }
    private fun sizeText(bytes: Long): String = when {
        bytes < 1024 -> bytes.toString() + " B"
        bytes < 1024*1024 -> String.format("%.1f KB",bytes/1024.0)
        bytes < 1024L*1024L*1024L -> String.format("%.1f MB",bytes/(1024.0*1024.0))
        else -> String.format("%.2f GB",bytes/(1024.0*1024.0*1024.0))
    }
    private fun toast(message: String) = Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
}
