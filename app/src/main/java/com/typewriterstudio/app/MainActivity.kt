package com.typewriterstudio.app

import android.content.Context
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.content.Intent
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.compose.animation.core.animateFloatAsState
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class Note(val id: Long, val title: String, val body: String, val date: Long, val paper: Int, val font: Int = 0, val ink: Int = 0)

data class Lamp(val on: Boolean = false, val intensity: Float = .7f, val warmth: Float = .6f, val reach: Float = .6f)

private const val BELL_AT = 34
private val fontTypefaces = listOf(Typeface.MONOSPACE, Typeface.create("serif-monospace", Typeface.NORMAL), Typeface.SERIF,
    Typeface.SANS_SERIF, Typeface.create("cursive", Typeface.NORMAL), Typeface.create("casual", Typeface.NORMAL))
private val fontFamilies = fontTypefaces.map { FontFamily(it) }
private val fontSizes = listOf(14, 16, 18, 20)
private val paperArgb = listOf(0xFFF0E0BD, 0xFFE8D4AA, 0xFFE5E1D0, 0xFFD8DCC7)
private val inkArgb = listOf(0xFF33241B, 0xFF183C55, 0xFF6A2822, 0xFF4B493B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TypewriterApp(this) }
    }
}

private val inkBrown = Color(0xFF38251B)
private val parchment = Color(0xFFF1E2C2)

@Composable
fun TypewriterApp(context: Context) {
    val prefs = remember { context.getSharedPreferences("typewriter_studio", Context.MODE_PRIVATE) }
    var arabic by remember { mutableStateOf(prefs.getBoolean("arabic", true)) }
    var tab by remember { mutableStateOf(0) }
    var body by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var paper by remember { mutableIntStateOf(prefs.getInt("paper", 0)) }
    var ink by remember { mutableIntStateOf(prefs.getInt("ink", 0)) }
    var font by remember { mutableIntStateOf(prefs.getInt("font", 0)) }
    var fsize by remember { mutableIntStateOf(prefs.getInt("fsize", 1)) }
    var power by remember { mutableFloatStateOf(prefs.getFloat("power", 1f)) }
    var draft by remember { mutableStateOf("") }
    var speed by remember { mutableFloatStateOf(prefs.getFloat("speed", 12f)) }
    var lamp by remember { mutableStateOf(Lamp(prefs.getBoolean("lampOn", false), prefs.getFloat("lampI", .7f), prefs.getFloat("lampW", .6f), prefs.getFloat("lampR", .6f))) }
    var lastDeleted by remember { mutableStateOf<Note?>(null) }
    var sounds by remember { mutableStateOf(prefs.getBoolean("sounds", true)) }
    var selectedNote by remember { mutableStateOf<Note?>(null) }
    var notes by remember { mutableStateOf(loadNotes(prefs)) }
    val rtl = arabic
    val direction = if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr
    val t: (String, String) -> String = { ar, en -> if (arabic) ar else en }

    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color(0xFF7A482B), onPrimary = Color.White,
        background = Color(0xFF211A15), surface = Color(0xFF30251E),
        onSurface = Color(0xFFF2E5CC)
    )) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Column(Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF1D1713), Color(0xFF39291F), Color(0xFF17120F)))
            )) {
                TopBar(t("مرسم الآلة الكاتبة", "TYPEWRITER STUDIO"), arabic) {
                    arabic = !arabic
                    prefs.edit().putBoolean("arabic", arabic).apply()
                }
                when (tab) {
                    0 -> WriteScreen(
                        title, { title = it }, body, { body = it }, paper, ink, sounds, font, fsize, power,
                        draft, { draft = it }, speed, { speed = it; prefs.edit().putFloat("speed", it).apply() },
                        lamp, { lamp = it; prefs.edit().putBoolean("lampOn", it.on).putFloat("lampI", it.intensity).putFloat("lampW", it.warmth).putFloat("lampR", it.reach).apply() },
                        onSave = {
                            if (body.isNotBlank()) {
                                val n = Note(System.currentTimeMillis(), title.ifBlank { t("رسالة بلا عنوان", "Untitled letter") }, body, System.currentTimeMillis(), paper, font, ink)
                                notes = listOf(n) + notes
                                saveNotes(prefs, notes)
                                title = ""; body = ""
                                tab = 1
                            }
                        },
                        onClear = { title = ""; body = "" },
                        t = t
                    )
                    1 -> LibraryScreen(notes, t, onOpen = { selectedNote = it; title = it.title; body = it.body; paper = it.paper; font = it.font; ink = it.ink; tab = 0 },
                        onDelete = { n -> notes = notes.filterNot { it.id == n.id }; saveNotes(prefs, notes); lastDeleted = n },
                        lastDeleted = lastDeleted,
                        onUndo = { n -> notes = (listOf(n) + notes).sortedByDescending { it.date }; saveNotes(prefs, notes); lastDeleted = null },
                        onExport = { n -> exportPdf(context, n) })
                    else -> SettingsScreen(paper, { paper = it; prefs.edit().putInt("paper", it).apply() },
                        ink, { ink = it; prefs.edit().putInt("ink", it).apply() },
                        sounds, { sounds = it; prefs.edit().putBoolean("sounds", it).apply() },
                        font, { font = it; prefs.edit().putInt("font", it).apply() },
                        fsize, { fsize = it; prefs.edit().putInt("fsize", it).apply() },
                        power, { power = it; prefs.edit().putFloat("power", it).apply() },
                        lamp, { lamp = it; prefs.edit().putBoolean("lampOn", it.on).putFloat("lampI", it.intensity).putFloat("lampW", it.warmth).putFloat("lampR", it.reach).apply() }, t)
                }
                Spacer(Modifier.weight(1f))
                NavigationBar(containerColor = Color(0xFF18120F), contentColor = Color(0xFFE7D5B6)) {
                    NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Edit, null) }, label = { Text(t("اكتب", "Write")) })
                    NavigationBarItem(selected = tab == 1, onClick = { notes = loadNotes(prefs); tab = 1 }, icon = { Icon(Icons.Default.Inventory2, null) }, label = { Text(t("المكتبة", "Library")) })
                    NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Default.Tune, null) }, label = { Text(t("الإعدادات", "Settings")) })
                }
            }
        }
        selectedNote?.let { selectedNote = null }
    }
}

@Composable
fun TopBar(label: String, arabic: Boolean, onLanguage: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Color(0xFFEAD8B8), fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = if (arabic) 0.sp else 2.sp)
            Text("THE ART OF SLOW WRITING", color = Color(0xFFB58D62), fontSize = 9.sp, letterSpacing = 2.sp)
        }
        OutlinedButton(onClick = onLanguage, border = BorderStroke(1.dp, Color(0xFF94704E)), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            Text(if (arabic) "EN" else "ع", color = Color(0xFFF0DDBD), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun WriteScreen(
    title: String, onTitle: (String) -> Unit, body: String, onBody: (String) -> Unit,
    paper: Int, ink: Int, sounds: Boolean, font: Int, fsize: Int, power: Float,
    draft: String, onDraft: (String) -> Unit, speed: Float, onSpeed: (Float) -> Unit, lamp: Lamp, onLamp: (Lamp) -> Unit, onSave: () -> Unit, onClear: () -> Unit,
    t: (String, String) -> String
) {
    val paperColors = listOf(Color(0xFFF0E0BD), Color(0xFFE8D4AA), Color(0xFFE5E1D0), Color(0xFFD8DCC7))
    val inkColors = listOf(Color(0xFF33241B), Color(0xFF183C55), Color(0xFF6A2822), Color(0xFF4B493B))
    val page = paperColors[paper.coerceIn(0, 3)]
    val textInk = inkColors[ink.coerceIn(0, 3)]
    val fs = fontSizes[fsize.coerceIn(0, 3)]
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var playing by remember { mutableStateOf(false) }
    val speedNow by rememberUpdatedState(speed)
    val stop = { job?.cancel(); job = null; playing = false }
    val run = {
        job?.cancel()
        playing = true
        job = scope.launch {
            onBody("")
            var acc = ""
            for (ch in draft.take(3000)) {
                val prev = acc
                acc += ch
                onBody(acc)
                if (sounds) typeFeedback(prev, acc)
                val base = 1000f / speedNow.coerceAtLeast(1f)
                delay((base * (0.75f + 0.5f * Random.nextFloat()) * (if (ch == '\n') 2.5f else 1f)).toLong())
            }
            playing = false
        }
    }
    val ff = fontFamilies[font.coerceIn(0, 5)]
    val lineLen = body.substringAfterLast('\n').length
    val railFrac by animateFloatAsState((lineLen % BELL_AT) / BELL_AT.toFloat(), label = "carriage")
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t("ورقة جديدة", "A FRESH PAGE"), color = Color(0xFFC9A77D), fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${body.length} / 3000", color = Color(0xFFB99A78), fontSize = 11.sp)
                IconButton(onClick = { onLamp(lamp.copy(on = !lamp.on)) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Lightbulb, null, tint = if (lamp.on) Color(0xFFFFC96B) else Color(0xFF9B7B59))
                }
            }
        }
        // Typewriter body: layered metallic housing, roller and keys.
        Column(Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF78604A), Color(0xFF30231B), Color(0xFF171310))))
            .border(1.dp, Color(0xFF9A7957), RoundedCornerShape(22.dp))
            .pointerInput(lamp) { detectTapGestures(onLongPress = { onLamp(lamp.copy(on = !lamp.on)) }) }.padding(12.dp)) {
            Row(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF28221D), Color(0xFF77614A), Color(0xFF211B16)))),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                repeat(7) { Box(Modifier.width(2.dp).fillMaxHeight().padding(vertical = 4.dp).background(Color(0xFFB99B73))) }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 5.dp).height(12.dp).background(Color(0xFF171310))) {
                Box(Modifier.fillMaxWidth((0.08f + 0.92f * railFrac).coerceAtMost(1f)).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
                    Box(Modifier.width(24.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFFD9BE90), Color(0xFF7A5C3A)))))
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFB6A17F), Color(0xFF79674F))))
                .padding(horizontal = 10.dp, vertical = 9.dp)) {
                Box(Modifier.fillMaxWidth().height(330.dp).shadow(5.dp).background(page)
                    .drawWithContent {
                        drawContent()
                        if (lamp.on) {
                            val rtlDir = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                            val cx = if (rtlDir) size.width * (1f - railFrac) else size.width * railFrac
                            val warm = lerp(Color(0xFFFFF1D6), Color(0xFFFFA64D), lamp.warmth)
                            drawRect(Brush.radialGradient(
                                0f to warm.copy(alpha = .40f * lamp.intensity), 0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = .5f),
                                center = Offset(cx, 0f), radius = size.width * (0.45f + lamp.reach)
                            ))
                        }
                    }.padding(16.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        // paper grain and subtle fibers
                        for (i in 0..55) {
                            val x = (i * 73f) % size.width
                            val y = (i * 47f) % size.height
                            drawLine(Color(0x187B5C35), Offset(x, y), Offset(x + 10f, y + 1f), 0.7f)
                        }
                        drawLine(Color(0x55A34C3A), Offset(18f, 0f), Offset(18f, size.height), 1f)
                        drawLine(Color(0x22865F37), Offset(0f, 4f), Offset(size.width, 4f), 1f)
                    }
                    Column(Modifier.fillMaxSize()) {
                        BasicTextField(value = title, onValueChange = onTitle, singleLine = true,
                            textStyle = TextStyle(color = textInk, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp),
                            decorationBox = { inner -> if (title.isEmpty()) Text(t("عنوان الرسالة...", "LETTER TITLE..."), color = textInk.copy(alpha = .42f), fontSize = 17.sp, fontFamily = FontFamily.Serif); inner() })
                        Spacer(Modifier.height(13.dp))
                        BasicTextField(value = body, readOnly = playing, onValueChange = { if (it.length <= 3000) { if (sounds) typeFeedback(body, it); onBody(it) } },
                            modifier = Modifier.fillMaxSize(), textStyle = TextStyle(color = textInk.copy(alpha = power), fontFamily = ff, fontSize = fs.sp, lineHeight = (fs * 1.55f).sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                            decorationBox = { inner -> if (body.isEmpty()) Text(t("ابدأ الكتابة هنا...\n\nكل حرف هو أثر صغير على الورق.", "Start typing here...\n\nEvery letter leaves a little mark."), color = textInk.copy(alpha = .45f), fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 25.sp); inner() })
                    }
                }
            }
            // Roller
            Box(Modifier.fillMaxWidth().padding(horizontal = 7.dp).height(23.dp).clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF171411), Color(0xFF8D7658), Color(0xFF25201B)))),
                contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth(.82f).height(4.dp).clip(CircleShape).background(Color(0xFFB9A17C)))
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 3.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                repeat(10) { i ->
                    Box(Modifier.size(25.dp).shadow(3.dp, CircleShape).background(
                        Brush.verticalGradient(listOf(Color(0xFFB5A184), Color(0xFF39302A))), CircleShape
                    ).border(1.dp, Color(0xFFCCB58F), CircleShape), contentAlignment = Alignment.Center) {
                        Text(listOf("Q","W","E","R","T","Y","U","I","O","P")[i], color = Color(0xFFF0DCC0), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("✦  VINTAGE MECHANISM", color = Color(0xFFB99B76), fontSize = 8.sp, letterSpacing = 1.4.sp)
                Text("EST. 1924", color = Color(0xFFB99B76), fontSize = 8.sp, letterSpacing = 1.4.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2B211A)).padding(12.dp)) {
            Text(t("نص للتنفيذ", "TEXT TO TYPE"), color = Color(0xFFC9A77D), fontSize = 11.sp, letterSpacing = 1.5.sp)
            BasicTextField(value = draft, onValueChange = { if (it.length <= 3000) onDraft(it) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 160.dp).padding(vertical = 8.dp),
                textStyle = TextStyle(color = Color(0xFFF1E2C8), fontSize = 14.sp), cursorBrush = SolidColor(Color(0xFFE8C18D)),
                decorationBox = { inner -> if (draft.isEmpty()) Text(t("اكتب النص هنا ثم اضغط تنفيذ...", "Write here, then press Run..."), color = Color(0xFF9B7B59), fontSize = 14.sp); inner() })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("السرعة", "SPEED"), color = Color(0xFFB99A78), fontSize = 11.sp)
                Slider(value = speed, onValueChange = onSpeed, valueRange = 2f..40f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFE8C18D), activeTrackColor = Color(0xFF8A5735)))
                Text(t("${speed.toInt()} حرف/ث", "${speed.toInt()} cps"), color = Color(0xFFB99A78), fontSize = 11.sp)
            }
            Button(onClick = { if (playing) stop() else if (draft.isNotBlank()) run() }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = if (playing) Color(0xFF7A3A2B) else Color(0xFF8A5735)), shape = RoundedCornerShape(12.dp)) {
                Icon(if (playing) Icons.Default.Stop else Icons.Default.PlayArrow, null, Modifier.size(20.dp)); Spacer(Modifier.width(7.dp))
                Text(if (playing) t("إيقاف", "Stop") else t("تنفيذ", "Run"))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { stop(); onSave() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A5735)), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)); Text(t("حفظ الرسالة", "Save letter"))
            }
            OutlinedButton(onClick = { stop(); onClear() }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF967451))) {
                Icon(Icons.Default.DeleteSweep, null, tint = Color(0xFFE6D2B1)); Text(t("مسح", "Clear"), color = Color(0xFFE6D2B1))
            }
        }
        Text(t("اضغط على الورقة واكتب. يتم حفظ رسائلك على هذا الجهاز.", "Type on the page. Your letters stay on this device."),
            color = Color(0xFFB99A78), fontSize = 10.sp, modifier = Modifier.padding(top = 9.dp, bottom = 14.dp), textAlign = TextAlign.Center)
    }
}

private fun typeFeedback(old: String, new: String) {
    if (new.length <= old.length) return
    val tone = when {
        new.endsWith("\n") -> ToneGenerator.TONE_PROP_ACK
        new.substringAfterLast('\n').length % BELL_AT == 0 -> ToneGenerator.TONE_PROP_PROMPT
        else -> { typeClick(); return }
    }
    try { ToneGenerator(AudioManager.STREAM_SYSTEM, 40).startTone(tone, 120) } catch (_: Exception) {}
}

private fun exportPdf(context: Context, n: Note) {
    try {
        val w = 595; val h = 842; val m = 50
        val doc = PdfDocument()
        val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fontTypefaces[n.font.coerceIn(0, 5)]; textSize = fontSizes[1].toFloat() + 0f; color = inkArgb[n.ink.coerceIn(0, 3)].toInt()
        }
        val full = n.title + "\n\n" + n.body
        val layout = StaticLayout.Builder.obtain(full, 0, full.length, paint, w - 2 * m).setLineSpacing(4f, 1f).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        val pageH = h - 2 * m
        var line = 0; var pageNo = 1
        while (line < layout.lineCount || pageNo == 1) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
            val c = page.canvas
            c.drawColor(paperArgb[n.paper.coerceIn(0, 3)].toInt())
            val top = layout.getLineTop(line)
            var end = line
            while (end < layout.lineCount && layout.getLineBottom(end) - top <= pageH) end++
            if (end == line) end = line + 1
            c.save(); c.translate(m.toFloat(), m.toFloat() - top); c.clipRect(0f, top.toFloat(), (w - 2 * m).toFloat(), layout.getLineBottom(end - 1).toFloat()); layout.draw(c); c.restore()
            doc.finishPage(page)
            line = end; pageNo++
            if (line >= layout.lineCount) break
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "letter_${n.id}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

private fun typeClick() {
    try { ToneGenerator(AudioManager.STREAM_SYSTEM, 22).startTone(ToneGenerator.TONE_PROP_BEEP, 18) } catch (_: Exception) {}
}

@Composable
fun LibraryScreen(notes: List<Note>, t: (String, String) -> String, onOpen: (Note) -> Unit, onDelete: (Note) -> Unit,
                  lastDeleted: Note?, onUndo: (Note) -> Unit, onExport: (Note) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Text(t("صندوق الرسائل", "YOUR LETTER BOX"), color = Color(0xFFE9D6B7), fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Text(t("${notes.size} رسالة محفوظة", "${notes.size} saved letters"), color = Color(0xFFB99A78), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 15.dp))
        lastDeleted?.let { d ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF5A4332)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("تم حذف الرسالة", "Letter deleted"), color = Color(0xFFF1E2C8), modifier = Modifier.weight(1f))
                TextButton(onClick = { onUndo(d) }) { Text(t("تراجع", "UNDO"), color = Color(0xFFE8C18D), fontWeight = FontWeight.Bold) }
            }
        }
        if (notes.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.MarkunreadMailbox, null, tint = Color(0xFF987653), modifier = Modifier.size(52.dp))
                    Text(t("صندوقك ما زال فارغاً", "Your letter box is empty"), color = Color(0xFFE5D2B3), modifier = Modifier.padding(top = 12.dp))
                    Text(t("اكتب أول رسالة واحفظها هنا.", "Write and save your first letter."), color = Color(0xFFB99A78), fontSize = 12.sp)
                }
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(notes, key = { it.id }) { note ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF46362A)).clickable { onOpen(note) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(6.dp)).background(listOf(parchment, Color(0xFFE8D4AA), Color(0xFFE5E1D0), Color(0xFFD8DCC7))[note.paper.coerceIn(0,3)]), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Description, null, tint = Color(0xFF765238), modifier = Modifier.size(24.dp))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(note.title, color = Color(0xFFF1E2C8), fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(note.body.replace('\n', ' '), color = Color(0xFFCAB394), fontSize = 11.sp, maxLines = 2)
                        Text(SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault()).format(Date(note.date)), color = Color(0xFFAE8D69), fontSize = 9.sp)
                    }
                    IconButton(onClick = { onExport(note) }) { Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFFD6B99A)) }
                    IconButton(onClick = { onDelete(note) }) { Icon(Icons.Default.DeleteOutline, null, tint = Color(0xFFD6B99A)) }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(paper: Int, onPaper: (Int) -> Unit, ink: Int, onInk: (Int) -> Unit, sounds: Boolean, onSounds: (Boolean) -> Unit,
                   font: Int, onFont: (Int) -> Unit, fsize: Int, onFsize: (Int) -> Unit, power: Float, onPower: (Float) -> Unit, lamp: Lamp, onLamp: (Lamp) -> Unit, t: (String, String) -> String) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text(t("تخصيص الآلة", "PERSONALIZE YOUR MACHINE"), color = Color(0xFFE9D6B7), fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Text(t("اجعل كل صفحة تحمل طابعك الخاص.", "Make every page feel like yours."), color = Color(0xFFB99A78), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 22.dp))
        Text(t("خامة الورق", "PAPER STOCK"), color = Color(0xFFC9A77D), fontSize = 11.sp, letterSpacing = 1.5.sp)
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val colors = listOf(Color(0xFFF0E0BD), Color(0xFFE8D4AA), Color(0xFFE5E1D0), Color(0xFFD8DCC7))
            val labels = listOf(t("عاجي", "Ivory"), t("قديم", "Aged"), t("قطني", "Cotton"), t("أخضر", "Sage"))
            colors.forEachIndexed { i, c ->
                Column(Modifier.weight(1f).clickable { onPaper(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(9.dp)).background(c).border(if (paper == i) 3.dp else 1.dp, if (paper == i) Color(0xFFD2A16B) else Color(0xFF80664B), RoundedCornerShape(9.dp)))
                    Text(labels[i], color = Color(0xFFE3D0B1), fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        HorizontalDivider(color = Color(0xFF69513C), modifier = Modifier.padding(vertical = 15.dp))
        Text(t("لون الحبر", "INK COLOR"), color = Color(0xFFC9A77D), fontSize = 11.sp, letterSpacing = 1.5.sp)
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(17.dp)) {
            val colors = listOf(Color(0xFF33241B), Color(0xFF183C55), Color(0xFF6A2822), Color(0xFF4B493B))
            colors.forEachIndexed { i, c ->
                Box(Modifier.size(43.dp).clip(CircleShape).background(c).border(if (ink == i) 3.dp else 1.dp, if (ink == i) Color(0xFFE8C18D) else Color(0xFF80664B), CircleShape).clickable { onInk(i) })
            }
        }
        HorizontalDivider(color = Color(0xFF69513C), modifier = Modifier.padding(vertical = 15.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("المصباح", "LAMP"), color = Color(0xFFE9D6B7), fontWeight = FontWeight.Medium)
                Text(t("يتبع العربة. اضغط مطولاً على الآلة لتشغيله", "Follows the carriage. Long-press the machine to toggle"), color = Color(0xFFB99A78), fontSize = 11.sp)
            }
            Switch(checked = lamp.on, onCheckedChange = { onLamp(lamp.copy(on = it)) }, colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFFD58A), checkedTrackColor = Color(0xFF8A5735)))
        }
        Text(t("الشدة", "INTENSITY"), color = Color(0xFFC9A77D), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
        Slider(value = lamp.intensity, onValueChange = { onLamp(lamp.copy(intensity = it)) }, colors = SliderDefaults.colors(thumbColor = Color(0xFFFFD58A), activeTrackColor = Color(0xFF8A5735)))
        Text(t("الدفء", "WARMTH"), color = Color(0xFFC9A77D), fontSize = 10.sp)
        Slider(value = lamp.warmth, onValueChange = { onLamp(lamp.copy(warmth = it)) }, colors = SliderDefaults.colors(thumbColor = Color(0xFFFFD58A), activeTrackColor = Color(0xFF8A5735)))
        Text(t("المدى", "REACH"), color = Color(0xFFC9A77D), fontSize = 10.sp)
        Slider(value = lamp.reach, onValueChange = { onLamp(lamp.copy(reach = it)) }, colors = SliderDefaults.colors(thumbColor = Color(0xFFFFD58A), activeTrackColor = Color(0xFF8A5735)))
        HorizontalDivider(color = Color(0xFF69513C), modifier = Modifier.padding(vertical = 15.dp))
        Text(t("قوة الحبر", "INK STRENGTH"), color = Color(0xFFC9A77D), fontSize = 11.sp, letterSpacing = 1.5.sp)
        Slider(value = power, onValueChange = onPower, valueRange = 0.45f..1f, colors = SliderDefaults.colors(thumbColor = Color(0xFFE8C18D), activeTrackColor = Color(0xFF8A5735)))
        HorizontalDivider(color = Color(0xFF69513C), modifier = Modifier.padding(vertical = 15.dp))
        Text(t("الخط", "TYPEFACE"), color = Color(0xFFC9A77D), fontSize = 11.sp, letterSpacing = 1.5.sp)
        val fontNames = listOf(t("آلة", "Typewriter"), "Courier", "Serif", "Sans", t("خط يد", "Script"), "Casual")
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fontNames.chunked(3).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { c, name ->
                        val i = r * 3 + c
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (font == i) Color(0xFF8A5735) else Color(0xFF46362A)).clickable { onFont(i) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text(name, color = Color(0xFFF1E2C8), fontFamily = fontFamilies[i], fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        Text(t("حجم الخط", "FONT SIZE"), color = Color(0xFFC9A77D), fontSize = 11.sp, letterSpacing = 1.5.sp)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fontSizes.forEachIndexed { i, sz ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (fsize == i) Color(0xFF8A5735) else Color(0xFF46362A)).clickable { onFsize(i) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text("$sz", color = Color(0xFFF1E2C8), fontSize = 14.sp)
                }
            }
        }
        HorizontalDivider(color = Color(0xFF69513C), modifier = Modifier.padding(vertical = 15.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("أصوات المفاتيح", "KEY SOUNDS"), color = Color(0xFFE9D6B7), fontWeight = FontWeight.Medium)
                Text(t("نقرة مع جرس عند الهامش ونغمة لسطر جديد", "Click, margin bell and carriage-return tone"), color = Color(0xFFB99A78), fontSize = 11.sp)
            }
            Switch(checked = sounds, onCheckedChange = onSounds, colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFF0D6B2), checkedTrackColor = Color(0xFF8A5735)))
        }
        Spacer(Modifier.height(20.dp))
        Text("TYPEWRITER STUDIO  •  VERSION 1.2", color = Color(0xFF9B7B59), fontSize = 9.sp, letterSpacing = 1.5.sp)
    }
}

private fun loadNotes(prefs: android.content.SharedPreferences): List<Note> {
    return try {
        val arr = JSONArray(prefs.getString("notes", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Note(o.getLong("id"), o.getString("title"), o.getString("body"), o.getLong("date"), o.optInt("paper", 0), o.optInt("font", 0), o.optInt("ink", 0))
        }.sortedByDescending { it.date }
    } catch (_: Exception) { emptyList() }
}
private fun saveNotes(prefs: android.content.SharedPreferences, notes: List<Note>) {
    val arr = JSONArray()
    notes.forEach { n ->
        arr.put(JSONObject().put("id", n.id).put("title", n.title).put("body", n.body).put("date", n.date).put("paper", n.paper).put("font", n.font).put("ink", n.ink))
    }
    prefs.edit().putString("notes", arr.toString()).apply()
}
