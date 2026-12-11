package com.ghostx.apk

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val Bg = Color(0xFF070A14); private val Pn = Color(0xFF0D1424); private val Ln = Color(0xFF17304A)
private val Cy = Color(0xFF22E6FF); private val Mg = Color(0xFFFF2E88); private val Gr = Color(0xFF39FF9C)
private val Tx = Color(0xFFDFF6FF); private val Mu = Color(0xFF7D98AD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { GhostX() } }
    }
}

private fun displayName(c: Context, u: Uri): String =
    c.contentResolver.query(u, null, null, null, null)?.use {
        val i = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (it.moveToFirst() && i >= 0) it.getString(i) else null
    } ?: "app.apk"

private fun reportText(r: Report, list: List<Finding>): String = buildString {
    appendLine("FREE GHOST X – تقرير تحليل"); appendLine("الملف: ${r.name}")
    appendLine("METHODS: ${r.methods} | DEX: ${r.dexCount} | STRINGS: ${r.strings} | PRIORITY: ${r.priority}"); appendLine()
    list.take(2000).forEach { appendLine("[${it.prob}%] (${if (it.isMethod) "METHOD" else "STRING"} / ${it.category}) ${it.text}") }
}

@Composable
fun GhostX() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var report by remember { mutableStateOf<Report?>(null) }
    var status by remember { mutableStateOf("اختر ملف APK لبدء التحليل") }
    var game by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(0) } // 0 الكل، 1 دوال، 2 نصوص

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; report = null; status = "جارٍ قراءة الملف…"
        scope.launch {
            try {
                report = withContext(Dispatchers.IO) {
                    val f = File(ctx.cacheDir, "input.apk")
                    ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    Analyzer.analyze(f, displayName(ctx, uri), game) { status = it }
                }
                status = "اكتمل التحليل"
            } catch (e: Exception) { status = "تعذّر التحليل: ${e.message}" }
            busy = false
        }
    }

    val view = remember(report, q, type) {
        report?.findings?.filter {
            (type == 0 || (type == 1) == it.isMethod) && (q.isBlank() || it.text.contains(q.trim(), true))
        } ?: emptyList()
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Cy, background = Bg, surface = Pn, onSurface = Tx)) {
        LazyColumn(
            Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("FREE GHOST X", color = Cy, fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Text("اكتشف ما وراء الأكواد", color = Mu, fontSize = 13.sp)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!game, { game = false }, { Text("تطبيق") })
                    FilterChip(game, { game = true }, { Text("لعبة") })
                }
            }
            item {
                Button(
                    onClick = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "application/zip")) },
                    enabled = !busy, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Cy, contentColor = Bg)
                ) { Text("اختيار ملف APK", fontWeight = FontWeight.Bold) }
                Text(status, color = Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Counter("METHODS", report?.methods ?: 0, Cy, Modifier.weight(1f))
                    Counter("DEX", report?.dexCount ?: 0, Cy, Modifier.weight(1f))
                    Counter("PRIORITY", report?.priority ?: 0, Mg, Modifier.weight(1f))
                    Counter("STRINGS", report?.strings ?: 0, Cy, Modifier.weight(1f))
                }
            }
            if (report != null) {
                item {
                    OutlinedTextField(
                        q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("ابحث في الدوال والنصوص…") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Tx, unfocusedTextColor = Tx, focusedBorderColor = Cy, unfocusedBorderColor = Ln)
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("الكل", "الدوال", "النصوص").forEachIndexed { i, t -> FilterChip(type == i, { type = i }, { Text(t) }) }
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { clip.setText(AnnotatedString(view.take(500).joinToString("\n") { it.text })) }) { Text("نسخ النتائج") }
                        OutlinedButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply { this.type = "text/plain"; putExtra(Intent.EXTRA_TEXT, reportText(report!!, view)) }
                            ctx.startActivity(Intent.createChooser(send, "تصدير التقرير"))
                        }) { Text("تصدير التقرير") }
                    }
                    Text("${report!!.name} · النتائج: ${view.size} · مكتبات native: ${report!!.libs}", color = Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                items(view.take(500)) { FindingCard(it) }
            }
            item { Text("للتحليل الساكن والأغراض التعليمية. حلّل التطبيقات التي تملكها أو لديك إذن بفحصها.", color = Mu, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun Counter(label: String, v: Int, c: Color, m: Modifier) {
    Column(m.background(Pn, RoundedCornerShape(4.dp)).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v.toString(), color = c, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text(label, color = Mu, fontSize = 10.sp)
    }
}

@Composable
private fun FindingCard(f: Finding) {
    val c = if (f.prob >= 85) Mg else if (f.prob >= 60) Cy else Gr
    Surface(color = Pn, shape = RoundedCornerShape(4.dp), border = BorderStroke(1.dp, Ln)) {
        Column(Modifier.padding(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${if (f.isMethod) "دالة" else "نص"} · ${f.category} · ${f.dex}", color = Mu, fontSize = 11.sp)
                Text("${f.prob}%", color = c, fontWeight = FontWeight.Black)
            }
            Text(f.text, color = Tx, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
