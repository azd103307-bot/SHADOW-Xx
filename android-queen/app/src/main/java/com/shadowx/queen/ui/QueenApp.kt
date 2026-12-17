package com.shadowx.queen.ui

import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shadowx.queen.data.LibraryEntity
import com.shadowx.queen.data.NoteEntity
import com.shadowx.queen.data.QueenDao
import com.shadowx.queen.data.TaskEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val Gold = Color(0xFFF2C66D)
private val Muted = Color(0xFFB9AACD)
private val WhiteGlass = Color.White.copy(alpha = 0.07f)

private enum class QueenPage(val title: String) {
    Home("الرئيسية"),
    Tasks("مهامي"),
    Notes("ملاحظاتي"),
    Library("مكتبتي"),
    Settings("إعداداتي")
}

@Composable
fun QueenApp(
    dao: QueenDao,
    preferences: SharedPreferences,
    onAccentChange: (String) -> Unit
) {
    val tasks by dao.observeTasks().collectAsState(initial = emptyList())
    val notes by dao.observeNotes().collectAsState(initial = emptyList())
    val library by dao.observeLibrary().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var page by remember { mutableStateOf(QueenPage.Home) }
    var userName by remember {
        mutableStateOf(preferences.getString("user_name", "ملكة") ?: "ملكة")
    }

    val addTask: (String) -> Unit = { title ->
        scope.launch { dao.insertTask(TaskEntity(title = title.trim())) }
    }
    val toggleTask: (TaskEntity) -> Unit = { task ->
        scope.launch { dao.updateTask(task.copy(completed = !task.completed)) }
    }
    val deleteTask: (TaskEntity) -> Unit = { task ->
        scope.launch { dao.deleteTask(task) }
    }
    val saveNote: (NoteEntity?) -> (String, String) -> Unit = { oldNote ->
        { title, body ->
            scope.launch {
                val updated = if (oldNote == null) {
                    NoteEntity(title = title.trim(), body = body.trim())
                } else {
                    oldNote.copy(title = title.trim(), body = body.trim())
                }
                if (oldNote == null) dao.insertNote(updated) else dao.updateNote(updated)
            }
        }
    }
    val deleteNote: (NoteEntity) -> Unit = { note ->
        scope.launch { dao.deleteNote(note) }
    }
    val addLibraryItem: (String, String) -> Unit = { title, url ->
        scope.launch {
            dao.insertLibraryItem(LibraryEntity(title = title.trim(), url = url.trim()))
        }
    }
    val deleteLibraryItem: (LibraryEntity) -> Unit = { item ->
        scope.launch { dao.deleteLibraryItem(item) }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF392052), Color(0xFF201235), Color(0xFF140B2B)),
                        radius = 1050f
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
            ) {
                if (page != QueenPage.Home) {
                    PageHeader(title = page.title, onBack = { page = QueenPage.Home })
                }

                when (page) {
                    QueenPage.Home -> HomeScreen(
                        userName = userName,
                        tasksOpen = tasks.count { !it.completed },
                        noteCount = notes.size,
                        libraryCount = library.size,
                        latestNotes = notes.take(2),
                        onNavigate = { page = it }
                    )
                    QueenPage.Tasks -> TasksScreen(
                        tasks = tasks,
                        onAdd = addTask,
                        onToggle = toggleTask,
                        onDelete = deleteTask
                    )
                    QueenPage.Notes -> NotesScreen(
                        notes = notes,
                        onSave = { old, title, body -> saveNote(old)(title, body) },
                        onDelete = deleteNote
                    )
                    QueenPage.Library -> LibraryScreen(
                        items = library,
                        onAdd = addLibraryItem,
                        onDelete = deleteLibraryItem
                    )
                    QueenPage.Settings -> SettingsScreen(
                        userName = userName,
                        accentName = preferences.getString("accent", "gold") ?: "gold",
                        onNameChange = {
                            userName = it
                            preferences.edit().putString("user_name", it).apply()
                        },
                        onAccentChange = onAccentChange,
                        onClearAll = {
                            scope.launch {
                                dao.clearTasks()
                                dao.clearNotes()
                                dao.clearLibrary()
                            }
                            preferences.edit().clear().apply()
                            userName = "ملكة"
                            onAccentChange("gold")
                            page = QueenPage.Home
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "رجوع", tint = Gold)
        }
        Spacer(Modifier.width(8.dp))
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Text("♡♕", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HomeScreen(
    userName: String,
    tasksOpen: Int,
    noteCount: Int,
    libraryCount: Int,
    latestNotes: List<NoteEntity>,
    onNavigate: (QueenPage) -> Unit
) {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = if (hour in 5..17) "صباح الخير" else "مساء الخير"
    val date = remember {
        SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(Date())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("♡♕", color = Gold, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
                Text("QUEEN", color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp, letterSpacing = 4.sp)
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Gold, Color(0xFFD89C48)))),
                contentAlignment = Alignment.Center
            ) {
                Text(userName.trim().firstOrNull()?.toString() ?: "Q", color = Color(0xFF26182D), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(greeting, color = Gold, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(userName.ifBlank { "ملكة" }, color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Bold)
            Text(date, color = Muted, fontSize = 13.sp)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            StatCard("مهام مفتوحة", tasksOpen.toString(), Icons.Rounded.TaskAlt, Modifier.weight(1f))
            StatCard("ملاحظات", noteCount.toString(), Icons.Rounded.Notes, Modifier.weight(1f))
            StatCard("عناصر المكتبة", libraryCount.toString(), Icons.Rounded.Bookmark, Modifier.weight(1f))
        }

        Text("مساحتك الخاصة", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NavigationCard("مهامي", "نظّمي يومك", Icons.Rounded.TaskAlt, Modifier.weight(1f)) { onNavigate(QueenPage.Tasks) }
                NavigationCard("ملاحظاتي", "أفكارك هنا", Icons.Rounded.Notes, Modifier.weight(1f)) { onNavigate(QueenPage.Notes) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NavigationCard("مكتبتي", "كل ما تحفظينه", Icons.Rounded.LibraryBooks, Modifier.weight(1f)) { onNavigate(QueenPage.Library) }
                NavigationCard("إعداداتي", "خصّصي تجربتك", Icons.Rounded.Settings, Modifier.weight(1f)) { onNavigate(QueenPage.Settings) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ملاحظات أخيرة", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onNavigate(QueenPage.Notes) }) {
                Text("عرض الكل", color = Gold)
            }
        }
        if (latestNotes.isEmpty()) {
            GlassCard {
                Text("لا توجد ملاحظات بعد. أضيفي أول فكرة لكِ.", color = Muted, fontSize = 14.sp)
            }
        } else {
            latestNotes.forEach { note ->
                GlassCard {
                    Text(note.title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(note.body, color = Muted, fontSize = 13.sp, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier) {
        Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(20.dp))
        Text(value, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun NavigationCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .heightIn(min = 116.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = WhiteGlass),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(26.dp))
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable Column.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = WhiteGlass),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

@Composable
private fun TasksScreen(
    tasks: List<TaskEntity>,
    onAdd: (String) -> Unit,
    onToggle: (TaskEntity) -> Unit,
    onDelete: (TaskEntity) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("مهمة جديدة") },
                    shape = RoundedCornerShape(16.dp),
                    colors = queenFieldColors()
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onAdd(draft)
                            draft = ""
                        }
                    },
                    modifier = Modifier.heightIn(min = 52.dp),
                    shape = RoundedCornerShape(15.dp),
                    contentPadding = PaddingValues(horizontal = 15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF24162A))
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "إضافة")
                }
            }
        }
        if (tasks.isEmpty()) {
            item { EmptyState("قائمة مهامك فارغة", "أضيفي مهمة صغيرة وابدئي بها.") }
        } else {
            items(tasks, key = { it.id }) { task ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = task.completed,
                            onCheckedChange = { onToggle(task) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = Gold,
                                uncheckedColor = Muted,
                                checkmarkColor = Color(0xFF24162A)
                            )
                        )
                        Text(
                            task.title,
                            modifier = Modifier.weight(1f),
                            color = if (task.completed) Muted else Color.White,
                            fontSize = 15.sp,
                            textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                        )
                        IconButton(onClick = { onDelete(task) }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف المهمة", tint = Color(0xFFE99AAA))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesScreen(
    notes: List<NoteEntity>,
    onSave: (NoteEntity?, String, String) -> Unit,
    onDelete: (NoteEntity) -> Unit
) {
    var showSheet by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = {
                editingNote = null
                showSheet = true
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(bottom = 10.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF24162A))
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("ملاحظة جديدة", fontWeight = FontWeight.Bold)
        }

        if (notes.isEmpty()) {
            EmptyState("لا توجد ملاحظات", "اكتبي أفكارك واحتفظي بها هنا.")
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    GlassCard {
                        Text(note.title, color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(note.body, color = Muted, fontSize = 13.sp, maxLines = 3)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            IconButton(onClick = { editingNote = note; showSheet = true }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = Gold)
                            }
                            IconButton(onClick = { onDelete(note) }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = Color(0xFFE99AAA))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSheet) {
        NoteEditorSheet(
            note = editingNote,
            onDismiss = { showSheet = false },
            onSave = { title, body ->
                if (title.isNotBlank() || body.isNotBlank()) onSave(editingNote, title, body)
                showSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(
    note: NoteEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember(note?.id) { mutableStateOf(note?.title.orEmpty()) }
    var body by remember(note?.id) { mutableStateOf(note?.body.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF211638),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (note == null) "ملاحظة جديدة" else "تعديل الملاحظة", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("العنوان") },
                shape = RoundedCornerShape(15.dp),
                colors = queenFieldColors()
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                label = { Text("نص الملاحظة") },
                shape = RoundedCornerShape(15.dp),
                colors = queenFieldColors()
            )
            Button(
                onClick = { onSave(title, body) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF24162A))
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("حفظ")
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun LibraryScreen(
    items: List<LibraryEntity>,
    onAdd: (String, String) -> Unit,
    onDelete: (LibraryEntity) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassCard {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("عنوان العنصر") },
                shape = RoundedCornerShape(15.dp),
                colors = queenFieldColors()
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("الرابط (اختياري)") },
                shape = RoundedCornerShape(15.dp),
                colors = queenFieldColors()
            )
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onAdd(title, url)
                        title = ""
                        url = ""
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF24162A))
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("إضافة إلى مكتبتي")
            }
        }
        Spacer(Modifier.height(12.dp))
        if (items.isEmpty()) {
            EmptyState("مكتبتك فارغة", "احفظي الروابط والعناصر المهمة للعودة إليها.")
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title, color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                if (item.url.isNotBlank()) {
                                    Text(item.url, color = Muted, fontSize = 12.sp, maxLines = 2)
                                }
                            }
                            IconButton(onClick = { onDelete(item) }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف العنصر", tint = Color(0xFFE99AAA))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    userName: String,
    accentName: String,
    onNameChange: (String) -> Unit,
    onAccentChange: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var showConfirm by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard {
            Text("الاسم في الترحيب", color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            OutlinedTextField(
                value = userName,
                onValueChange = onNameChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("اسم المستخدم") },
                shape = RoundedCornerShape(15.dp),
                colors = queenFieldColors()
            )
        }
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = Gold)
                Spacer(Modifier.width(8.dp))
                Text("لون التطبيق", color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentChoice("ذهبي", "gold", Gold, accentName == "gold", Modifier.weight(1f), onAccentChange)
                AccentChoice("وردي", "pink", Color(0xFFF08AB7), accentName == "pink", Modifier.weight(1f), onAccentChange)
                AccentChoice("تركواز", "teal", Color(0xFF62D6C7), accentName == "teal", Modifier.weight(1f), onAccentChange)
            }
        }
        GlassCard {
            Text("إدارة البيانات", color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("سيؤدي هذا الإجراء إلى حذف جميع المهام والملاحظات وعناصر المكتبة والإعدادات المحلية.", color = Muted, fontSize = 13.sp)
            Button(
                onClick = { showConfirm = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D3F66), contentColor = Color.White)
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("مسح كل البيانات")
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = Color(0xFF211638),
            title = { Text("تأكيد مسح البيانات", color = Gold) },
            text = { Text("هل أنتِ متأكدة؟ لا يمكن التراجع عن هذا الإجراء.", color = Color.White) },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; onClearAll() }) {
                    Text("مسح البيانات", color = Color(0xFFFF9DAE))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text("إلغاء", color = Muted)
                }
            }
        )
    }
}

@Composable
private fun AccentChoice(
    label: String,
    value: String,
    tint: Color,
    selected: Boolean,
    modifier: Modifier,
    onClick: (String) -> Unit
) {
    Button(
        onClick = { onClick(value) },
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        border = if (selected) BorderStroke(1.dp, tint) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) tint.copy(alpha = 0.23f) else Color.White.copy(alpha = 0.06f),
            contentColor = if (selected) tint else Color.White
        ),
        contentPadding = PaddingValues(horizontal = 6.dp)
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EmptyState(title: String, description: String) {
    GlassCard {
        Text(title, color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(description, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun queenFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Gold,
    unfocusedBorderColor = Color.White.copy(alpha = 0.20f),
    focusedLabelColor = Gold,
    unfocusedLabelColor = Muted,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = Gold
)
