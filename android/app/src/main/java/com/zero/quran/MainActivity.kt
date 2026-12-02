package com.zero.quran

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

private val Purple = Color(0xFF3B1235)
private val Deep = Color(0xFF210D22)
private val Gold = Color(0xFFD5B46B)
private val surahs = listOf(
"الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس","هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه","الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر","فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة","الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس","التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد","الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات","القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص","الفلق","الناس"
)

class MainActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent { QuranHome(
            onPlay = { index ->
                val name = "%03d.mp3".format(index + 1)
                val file = File(filesDir, "audio/$name")
                if (file.exists()) {
                    player?.setMediaItem(MediaItem.fromUri(file.toURI().toString()))
                    player?.prepare()
                    player?.play()
                    true
                } else false
            },
            onPause = { player?.pause() },
            onNext = { player?.seekToNextMediaItem() }
        ) }
    }
    override fun onDestroy() { player?.release(); player = null; super.onDestroy() }
}

@Composable
private fun QuranHome(onPlay: (Int) -> Boolean, onPause: () -> Unit, onNext: () -> Unit) {
    var selected by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("ملفات التلاوة غير مضافة بعد") }
    var query by remember { mutableStateOf("") }
    val filtered = surahs.mapIndexed { i, s -> i to s }.filter { it.second.contains(query) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Deep, surface = Purple)) {
        Column(Modifier.fillMaxSize().background(Deep)) {
            Row(Modifier.fillMaxWidth().background(Purple).padding(horizontal = 18.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("☰", color = Gold, fontSize = 25.sp)
                Spacer(Modifier.width(18.dp))
                Text("القرآن الكريم | بدون نت", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(12.dp), placeholder = { Text("ابحث عن سورة") }, singleLine = true)
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(filtered) { _, item ->
                    val (index, name) = item
                    Column(Modifier.fillMaxWidth().clickable { selected = index }.padding(horizontal = 18.dp, vertical = 13.dp)) {
                        Text("%03d : %s".format(index + 1, name), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("أحمد العجمي", color = Color.LightGray, fontSize = 15.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = .08f))
                }
            }
            Column(Modifier.fillMaxWidth().background(Purple).padding(14.dp)) {
                Text(surahs[selected] + " | أحمد العجمي", color = Color.White, fontWeight = FontWeight.Bold)
                Text(message, color = Gold, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selected = (selected - 1).coerceAtLeast(0) }) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White) }
                    IconButton(onClick = {
                        if (playing) { onPause(); playing = false }
                        else { val ok = onPlay(selected); playing = ok; message = if (ok) "يعمل من التخزين المحلي" else "أضف الملف audio/%03d.mp3 لتشغيل السورة دون إنترنت".format(selected + 1) }
                    }) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Gold, modifier = Modifier.size(42.dp)) }
                    IconButton(onClick = { selected = (selected + 1).coerceAtMost(113); onNext() }) { Icon(Icons.Default.SkipNext, null, tint = Color.White) }
                }
            }
        }
    }
}
