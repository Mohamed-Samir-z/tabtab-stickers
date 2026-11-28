@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tabtab.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Bundle
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private val Bg = Color(0xFF0E0F13)
private val Surf = Color(0xFF1A1C23)
private val CardC = Color(0xFF22252E)
private val Accent = Color(0xFFFFB84D)
private val Mint = Color(0xFF5CE1B9)
private val TextC = Color(0xFFF2F2F5)
private val Muted = Color(0xFF9AA0AE)

class MainActivity : ComponentActivity() {
    private val packLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            Toast.makeText(this, "الباك اتحدّث ✅ افتح واتساب > ستيكرز > طبطب ستيكرز", Toast.LENGTH_LONG).show()
        } else if (res.resultCode != RESULT_OK) {
            val err = res.data?.getStringExtra("validation_error")
            if (err != null) Toast.makeText(this, "واتساب رفض الباك: $err", Toast.LENGTH_LONG).show()
        }
    }

    fun addPack() {
        try { packLauncher.launch(Share.addPackIntent(this)) }
        catch (e: Exception) { Toast.makeText(this, "واتساب مش متثبت أو محتاج تحديث", Toast.LENGTH_LONG).show() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent, onPrimary = Color(0xFF1B1200), secondary = Mint,
                background = Bg, surface = Surf, onSurface = TextC, onBackground = TextC, surfaceVariant = CardC,
            )) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize(), color = Bg) { App(this@MainActivity) }
                }
            }
        }
    }
}

@Composable
fun App(act: MainActivity) {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf("home") }
    BackHandler(enabled = screen != "home") { screen = "home" }
    var stickers by remember { mutableStateOf(Store.load(ctx)) }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        if (screen == "home") {
            Home(stickers, onNew = { screen = "edit" }, onAbout = { screen = "about" }, onAddPack = { act.addPack() },
                onDelete = { Store.delete(ctx, it.id); stickers = Store.load(ctx) })
        } else if (screen == "about") {
            About(onBack = { screen = "home" })
        } else {
            Editor(onBack = { screen = "home" }, onSaved = { stickers = Store.load(ctx); screen = "home" })
        }
    }
}

@Composable
fun AnimatedWebp(file: File, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
        modifier = modifier,
        update = { iv ->
            val key = file.path + file.lastModified() + file.length()
            if (iv.tag != key) {
                iv.tag = key
                try {
                    val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                    iv.setImageDrawable(d)
                    (d as? AnimatedImageDrawable)?.start()
                } catch (_: Exception) { }
            }
        },
    )
}

@Composable
fun Home(stickers: List<Sticker>, onNew: () -> Unit, onAbout: () -> Unit, onAddPack: () -> Unit, onDelete: (Sticker) -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Sticker?>(null) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF2A2113), Bg))).padding(20.dp, 24.dp, 20.dp, 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("طبطب ستيكرز", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Accent, modifier = Modifier.weight(1f))
                IconButton(onClick = onAbout) { Icon(Icons.Filled.Info, "عن التطبيق", tint = Muted) }
            }
            Spacer(Modifier.height(2.dp))
            Text("ستيكر متحرك + صوته. ببساطة وببلاش.", color = Muted, fontSize = 14.sp)
        }
        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = Accent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("ستيكراتي (${stickers.size})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("مكتبة الأصوات") })
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (tab == 0) {
                if (stickers.isEmpty()) {
                    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🎬", fontSize = 56.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("لسه مفيش ستيكرات", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("اختار فيديو من معرضك، قصه، وأنا أطلعهولك ستيكر متحرك مع صوته.", color = Muted, textAlign = TextAlign.Center)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3), contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(stickers, key = { it.id }) { s ->
                            Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(CardC).clickable { selected = s }) {
                                AnimatedWebp(Store.webp(ctx, s.id), Modifier.fillMaxSize().padding(4.dp))
                                if (s.hasAudio) Box(
                                    Modifier.align(Alignment.BottomStart).padding(6.dp).size(32.dp).clip(CircleShape).background(Mint).clickable { Share.sendAudio(ctx, s.id) },
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Filled.Send, "ابعت الصوت", tint = Color.Black, modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2), contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(SOUNDS, key = { it.key }) { s ->
                        Row(
                            Modifier.clip(RoundedCornerShape(16.dp)).background(CardC).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(s.emoji, fontSize = 24.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = { Player.playAsset(ctx, s.asset) }, Modifier.size(36.dp)) { Icon(Icons.Filled.PlayArrow, "شغل", tint = Mint) }
                            IconButton(onClick = { Share.sendAsset(ctx, s.asset) }, Modifier.size(36.dp)) { Icon(Icons.Filled.Share, "ابعت", tint = Accent) }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(Surf).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onNew, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text("ستيكر جديد من فيديو", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            if (stickers.isNotEmpty()) OutlinedButton(onClick = onAddPack, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(16.dp)) {
                Text("ضيف / حدّث الباك في واتساب")
            }
        }
    }
    selected?.let { s ->
        AlertDialog(
            onDismissRequest = { selected = null },
            confirmButton = {},
            containerColor = Surf,
            title = { Text("الستيكر ${s.emoji}") },
            text = {
                Column {
                    AnimatedWebp(Store.webp(ctx, s.id), Modifier.size(160.dp).align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { selected = null; onAddPack() }) { Text("ابعته في واتساب (من باك ستيكرات واتساب)") }
                    Text("واتساب مش بيبعت الستيكر المتحرك لو اتشير كملف، لازم يكون جوه باك. اضغط وبعدين افتح ستيكرات واتساب > طبطب ستيكرز.", color = Muted, fontSize = 12.sp)
                    if (s.hasAudio) {
                        TextButton(onClick = { Player.playFile(Store.audio(ctx, s.id).path) }) { Text("اسمع الصوت") }
                        TextButton(onClick = { Share.sendAudio(ctx, s.id) }) { Text("ابعت الصوت (رسالة منفصلة)") }
                        TextButton(onClick = {
                            Toast.makeText(ctx, "ابعت الصوت دلوقتي، وبعدين افتح نفس الشات وابعت الستيكر من ستيكرات واتساب > طبطب ستيكرز", Toast.LENGTH_LONG).show()
                            Share.sendAudio(ctx, s.id)
                        }) { Text("ستيكر + صوت (الصوت الأول، بعده الستيكر)") }
                        Text("الستيكر نفسه مفيهوش صوت (واتساب مبيدعمش ده في الباكات)، فالصوت بيتبعت رسالة منفصلة جنب الستيكر.", color = Muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { onDelete(s); selected = null }) { Text("احذف", color = Color(0xFFFF6B6B)) }
                }
            },
        )
    }
}

@Composable
fun Editor(onBack: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var src by remember { mutableStateOf<Uri?>(null) }
    var info by remember { mutableStateOf<VideoInfo?>(null) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var range by remember { mutableStateOf(0f..3000f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var cx by remember { mutableFloatStateOf(0.5f) }
    var cy by remember { mutableFloatStateOf(0.5f) }
    var audioMode by remember { mutableIntStateOf(0) } // 0 video audio, 1 app sound, 2 none
    var snd by remember { mutableStateOf(SOUNDS.first()) }
    var emoji by remember { mutableStateOf("😂") }
    var caption by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<StickerResult?>(null) }
    var audioNote by remember { mutableStateOf<String?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var showGuide by remember { mutableStateOf(false) }
    val previewFile = remember { File(ctx.cacheDir, "preview.webp") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            error = null
            try {
                val local = withContext(Dispatchers.IO) {
                    val isGif = ctx.contentResolver.getType(uri) == "image/gif"
                    val f = File(ctx.cacheDir, if (isGif) "source.gif" else "source.mp4")
                    ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    Uri.fromFile(f)
                }
                val inf = withContext(Dispatchers.IO) { Engine.info(ctx, local, local.path?.endsWith(".gif") == true) }
                if (inf.durationMs <= 0 || inf.width <= 0) throw IllegalStateException("ده مش فيديو أقدر أقراه")
                info = inf; src = local; zoom = 1f; cx = 0.5f; cy = 0.5f
                range = 0f..min(inf.durationMs, Engine.MAX_MS).toFloat()
                if (!inf.hasAudio) audioMode = 2 else audioMode = 0
            } catch (e: Exception) { error = e.message ?: "حصلت مشكلة في الفيديو" }
        }
    }

    if (showGuide) AlertDialog(
        onDismissRequest = { showGuide = false },
        containerColor = Surf,
        title = { Text("الفيديو جاهز في المعرض ✅") },
        text = {
            Text("1) في واتساب افتح أي شات واضغط على أيقونة الستيكر.\n2) دوس «إنشاء ملصق» (Create sticker).\n3) اختار الفيديو من المعرض (مجلد Tabtab Stickers، أحدث واحد).\n4) دوس زرار الصوت فوق واختار صوت الفيديو الأصلي.\n5) ابعت. الصوت بيظهر بعلامة صغيرة والمستلم يدوس عليها يسمعه.\n\nلازم واتساب يكون محدّث والميزة ظاهرة عندك.")
        },
        confirmButton = {
            TextButton(onClick = {
                showGuide = false
                val i = ctx.packageManager.getLaunchIntentForPackage("com.whatsapp")
                if (i != null) ctx.startActivity(i) else Toast.makeText(ctx, "واتساب مش متثبت", Toast.LENGTH_SHORT).show()
            }) { Text("افتح واتساب") }
        },
        dismissButton = { TextButton(onClick = { showGuide = false }) { Text("لاحقاً") } },
    )

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "رجوع") }
            Text("ستيكر جديد", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val res = result
            if (res != null) {
                // ---- result ----
                remember(res) { previewFile.writeBytes(res.webp); true }
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(CardC), contentAlignment = Alignment.Center) {
                    AnimatedWebp(previewFile, Modifier.fillMaxSize().padding(8.dp))
                }
                Text(
                    "الحجم ${res.webp.size / 1024} كيلو (الحد 500) • ${String.format(Locale.US, "%.1f", res.durationMs / 1000f)} ث • ${res.fps.toInt()} فريم/ث • جودة ${res.quality}",
                    color = Muted, fontSize = 13.sp,
                )
                if (res.shortened) Text("⚠️ الفيديو كان تقيل، فقصيت جزء من آخره عشان يدخل في حد واتساب.", color = Accent, fontSize = 13.sp)
                audioNote?.let { Text(it, color = if (audioFile != null) Mint else Accent, fontSize = 13.sp) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardC).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("فيديو بصوت (شغال دلوقتي)", fontWeight = FontWeight.Bold)
                    Text("بيوصل في الشات فيديو قصير مربع بصوته، تدوس عليه يشتغل بالصوت. مش ستيكر، بس ده أقرب حاجة متاحة من غير ميزة واتساب الجديدة.", color = Muted, fontSize = 12.sp)
                    Button(
                        enabled = !exporting && info?.isGif != true,
                        onClick = {
                            val u = src ?: return@Button; val inf = info ?: return@Button
                            exporting = true; exportProgress = 0f; error = null
                            scope.launch {
                                try {
                                    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                                    val out = File(dir, "tabtab_video.mp4")
                                    VideoExport.export(ctx, u, inf, range.start.toLong(), range.endInclusive.toLong(), Crop(cx, cy, zoom), audioMode == 0, out) { exportProgress = it }
                                    Share.send(ctx, out, "video/mp4")
                                } catch (ex: kotlinx.coroutines.CancellationException) { throw ex
                                } catch (ex: Exception) { error = "معرفتش أجهز الفيديو: " + (ex.message ?: "") }
                                exporting = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    ) { Text(if (exporting) "بجهز الفيديو... ${(exportProgress * 100).toInt()}%" else "ابعت فيديو بصوت") }
                    if (info?.isGif == true) Text("ده GIF ومفيهوش صوت.", color = Accent, fontSize = 12.sp)
                    if (audioMode == 2) Text("الصوت مكتوم، الفيديو هيتبعت من غير صوت.", color = Accent, fontSize = 12.sp)
                    if (audioMode == 1) Text("صوت المكتبة مش بيدخل في الفيديو؛ هيتبعت بصوت الفيديو الأصلي لو موجود.", color = Accent, fontSize = 12.sp)
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardC).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ستيكر بصوت حقيقي (لما الميزة تظهر عندك)", fontWeight = FontWeight.Bold)
                    Text("واتساب نفسه هو اللي بيعمل ستيكر الصوت. هجهزلك الفيديو مقصوص ومربع بصوته في المعرض وأفتحلك واتساب.", color = Muted, fontSize = 12.sp)
                    Button(
                        enabled = !exporting && info?.isGif != true,
                        onClick = {
                            val u = src ?: return@Button; val inf = info ?: return@Button
                            exporting = true; exportProgress = 0f; error = null
                            scope.launch {
                                try {
                                    val tmp = File(ctx.cacheDir, "wa_export.mp4")
                                    VideoExport.export(ctx, u, inf, range.start.toLong(), range.endInclusive.toLong(), Crop(cx, cy, zoom), audioMode == 0, tmp) { exportProgress = it }
                                    val saved = VideoExport.saveToGallery(ctx, tmp)
                                    if (saved == null) error = "حفظ الفيديو محتاج أندرويد 10 أو أحدث"
                                    else showGuide = true
                                } catch (ex: kotlinx.coroutines.CancellationException) { throw ex
                                } catch (ex: Exception) { error = "معرفتش أجهز الفيديو: " + (ex.message ?: "") }
                                exporting = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    ) { Text(if (exporting) "بجهز الفيديو... ${(exportProgress * 100).toInt()}%" else "جهّز الفيديو في المعرض (دليل ستيكر واتساب)") }
                    if (info?.isGif == true) Text("ده GIF ومفيهوش صوت، الخطوة دي للفيديو بس.", color = Accent, fontSize = 12.sp)
                    if (audioMode == 1) Text("الصوت المختار من المكتبة مش هيدخل في الفيديو. هتختاره من أصوات واتساب الجاهزة جوه شاشة الستيكر.", color = Accent, fontSize = 12.sp)
                }
                audioFile?.let { af -> OutlinedButton(onClick = { Player.playFile(af.path) }, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("اسمع الصوت") } }
            } else {
                // ---- setup ----
                if (src == null) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardC).clickable { picker.launch(arrayOf("video/*", "image/gif")) }.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("🎞️", fontSize = 52.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("اختار فيديو أو GIF", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("فيديو أو GIF لحد 5 ثواني هيتحول لستيكر متحرك", color = Muted, fontSize = 13.sp)
                    }
                } else {
                    val inf = info!!
                    Text("اسحب الصورة وكبّر بصباعين عشان تظبط القص المربع", color = Muted, fontSize = 13.sp)
                    var muted by remember { mutableStateOf(false) }
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.Black)
                            .border(1.dp, Accent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    ) {
                        LivePreview(
                            uri = src!!, info = inf, startMs = range.start.toLong(), endMs = range.endInclusive.toLong(),
                            cx = cx, cy = cy, zoom = zoom, audioMode = audioMode, snd = snd, muted = muted || busy,
                        )
                        Box(
                            Modifier.fillMaxSize().pointerInput(inf) {
                                detectTransformGestures { _, pan, zc, _ ->
                                    zoom = (zoom * zc).coerceIn(1f, 4f)
                                    val minSide = min(inf.width, inf.height).toFloat()
                                    val side = minSide / zoom
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val halfX = side / 2f / inf.width
                                    val halfY = side / 2f / inf.height
                                    cx = (cx - pan.x / w * side / inf.width).coerceIn(halfX, 1f - halfX)
                                    cy = (cy - pan.y / w * side / inf.height).coerceIn(halfY, 1f - halfY)
                                }
                            }
                        )
                        IconButton(onClick = { muted = !muted }, Modifier.align(Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(Color(0x88000000))) {
                            Icon(if (muted) Icons.Filled.Clear else Icons.Filled.PlayArrow, "كتم", tint = if (muted) Color(0xFFFF6B6B) else Mint)
                        }
                    }
                    TextButton(onClick = { picker.launch(arrayOf("video/*", "image/gif")) }) { Text("غيّر الفيديو") }

                    // trim
                    val maxEnd = inf.durationMs.toFloat()
                    Text("القص الزمني: من ${fmt(range.start)} إلى ${fmt(range.endInclusive)} (المدة ${fmt(range.endInclusive - range.start)}، الحد 5 ث)", fontSize = 14.sp)
                    RangeSlider(
                        value = range, valueRange = 0f..maxEnd,
                        onValueChange = { r ->
                            var s = r.start; var e = r.endInclusive
                            if (e - s > Engine.MAX_MS) { if (s != range.start) e = s + Engine.MAX_MS else s = e - Engine.MAX_MS }
                            if (e - s < 300f) e = min(maxEnd, s + 300f)
                            range = s..e
                        },
                    )

                    // audio
                    Text("الصوت", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = audioMode == 0, enabled = inf.hasAudio, onClick = { audioMode = 0 }, label = { Text("صوت الفيديو") })
                        FilterChip(selected = audioMode == 1, onClick = { audioMode = 1 }, label = { Text("من مكتبة الأصوات") })
                        FilterChip(selected = audioMode == 2, onClick = { audioMode = 2 }, label = { Text("من غير صوت") })
                    }
                    if (audioMode == 1) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SOUNDS.forEach { s ->
                                FilterChip(selected = snd == s, onClick = { snd = s; Player.playAsset(ctx, s.asset) }, label = { Text("${s.emoji} ${s.name}") })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = caption, onValueChange = { caption = it.take(40) }, singleLine = true,
                        label = { Text("نص على الستيكر (اختياري)") }, modifier = Modifier.fillMaxWidth(),
                    )
                    Text("إيموجي الستيكر", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("😂", "😍", "🔥", "😎", "🥲", "😡", "👏", "🤯", "❤️", "🙏").forEach { e ->
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(if (emoji == e) Accent.copy(alpha = 0.3f) else CardC)
                                    .border(if (emoji == e) 2.dp else 0.dp, Accent, CircleShape).clickable { emoji = e },
                                contentAlignment = Alignment.Center,
                            ) { Text(e, fontSize = 22.sp) }
                        }
                    }
                }
            }
            error?.let { Text("⚠️ $it", color = Color(0xFFFF6B6B)) }
            Spacer(Modifier.height(8.dp))
        }
        Column(Modifier.fillMaxWidth().background(Surf).padding(16.dp)) {
            val res = result
            if (busy) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Accent)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("بجهز الستيكر... ${(progress * 100).toInt()}%", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { job?.cancel(); busy = false; error = "اتلغى" }) { Text("إلغاء", color = Color(0xFFFF6B6B)) }
                }
            } else if (res != null) {
                Button(
                    onClick = {
                        val id = System.currentTimeMillis().toString(36)
                        Store.add(ctx, Sticker(id, emoji, audioFile != null, ""), res.webp, audioFile, res.firstFrame)
                        onSaved()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                ) { Icon(Icons.Filled.Check, null); Spacer(Modifier.width(8.dp)); Text("احفظ في ستيكراتي", fontWeight = FontWeight.Bold) }
                TextButton(onClick = { result = null; audioFile = null; audioNote = null }, Modifier.fillMaxWidth()) { Text("عدّل وجرب تاني") }
            } else if (src != null) {
                Button(
                    onClick = {
                        val u = src!!; val inf = info!!
                        busy = true; progress = 0f; error = null
                        job = scope.launch {
                            try {
                                val s = range.start.toLong(); val e = range.endInclusive.toLong()
                                val r = Engine.build(ctx, u, inf, s, e, Crop(cx, cy, zoom), caption) { progress = it }
                                // audio
                                val out = File(ctx.cacheDir, "clip_audio.m4a")
                                audioFile = null; audioNote = null
                                withContext(Dispatchers.IO) {
                                    when (audioMode) {
                                        0 -> if (Engine.extractAudio(ctx, u, s, s + min(e - s, Engine.MAX_MS), out)) {
                                            audioFile = out; audioNote = "الصوت جاهز، هتبعته برسالة لوحده."
                                        } else audioNote = "مقدرتش أطلّع صوت الفيديو ده (صيغته مش مدعومة). الستيكر هيتحفظ من غير صوت."
                                        1 -> {
                                            ctx.assets.open(snd.asset).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                                            audioFile = out; audioNote = "الصوت: ${snd.name}."
                                        }
                                    }
                                }
                                result = r
                            } catch (ex: kotlinx.coroutines.CancellationException) { busy = false; throw ex
                            } catch (ex: Exception) { error = ex.message ?: "حصلت مشكلة وأنا بعمل الستيكر" }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                ) { Text("اعمل الستيكر", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            }
        }
    }
}

private fun fmt(ms: Float) = String.format(Locale.US, "%.1f ث", ms / 1000f)

private const val DEV_CARD = "https://mohamed-samir-profile.mo2868417.workers.dev"
private const val DEV_WA = "201007569287"

@Composable
fun About(onBack: () -> Unit) {
    val ctx = LocalContext.current
    fun open(url: String) {
        try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { Toast.makeText(ctx, "مش لاقي تطبيق يفتح اللينك", Toast.LENGTH_SHORT).show() }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "رجوع") }
            Text("عن التطبيق", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.size(96.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) { Text("😊", fontSize = 48.sp) }
            Text("طبطب ستيكرز", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Accent)
            Text("حوّل فيديو أو GIF لستيكر متحرك لواتساب، وابعت صوته معاه. ببلاش ومن غير إعلانات.", color = Muted, textAlign = TextAlign.Center)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardC).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("من تطوير الباشمهندس محمد سمير", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("عاوز ستيكرات أكتر؟ كلم المطور محمد سمير", color = Mint, textAlign = TextAlign.Center)
            }
            Button(
                onClick = { open("https://wa.me/$DEV_WA?text=" + java.net.URLEncoder.encode("ازيك يا باشمهندس، عاوز شوية ستيكرات", "UTF-8")) },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
            ) { Icon(Icons.Filled.Send, null); Spacer(Modifier.width(8.dp)); Text("كلم المطور على واتساب", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { open(DEV_CARD) },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
            ) { Icon(Icons.Filled.Person, null); Spacer(Modifier.width(8.dp)); Text("كارت التواصل بتاعه") }
            Text("الإصدار 0.4", color = Muted, fontSize = 12.sp)
        }
    }
}

/** Plays the trimmed range in a loop, cropped like the final sticker, with the chosen audio. */
@Composable
fun LivePreview(
    uri: Uri, info: VideoInfo, startMs: Long, endMs: Long, cx: Float, cy: Float, zoom: Float,
    audioMode: Int, snd: Snd, muted: Boolean,
) {
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val box = maxWidth
        val minSide = min(info.width, info.height).coerceAtLeast(1).toFloat()
        val dw = box * (zoom * info.width / minSide)
        val dh = box * (zoom * info.height / minSide)
        val ox = box / 2 - dw * cx
        val oy = box / 2 - dh * cy
        val m = Modifier.requiredSize(dw, dh).offset(ox + (box - dw) / 2, oy + (box - dh) / 2)
        if (info.isGif) {
            AnimatedWebp(File(uri.path!!), m)
        } else {
            val mpRef = remember(uri) { arrayOfNulls<android.media.MediaPlayer>(1) }
            val st by rememberUpdatedState(startMs)
            val en by rememberUpdatedState(endMs)
            val am by rememberUpdatedState(audioMode)
            val sd by rememberUpdatedState(snd)
            val mu by rememberUpdatedState(muted)
            DisposableEffect(uri) { onDispose { try { mpRef[0]?.release() } catch (_: Exception) {}; mpRef[0] = null; Player.stop() } }
            LaunchedEffect(startMs) { try { mpRef[0]?.seekTo(startMs, android.media.MediaPlayer.SEEK_CLOSEST) } catch (_: Exception) {} }
            LaunchedEffect(audioMode, muted) {
                val v = if (audioMode == 0 && !muted) 1f else 0f
                try { mpRef[0]?.setVolume(v, v) } catch (_: Exception) {}
                if (audioMode != 1 || muted) Player.stop()
            }
            LaunchedEffect(uri) {
                while (true) {
                    delay(40)
                    val mp = mpRef[0] ?: continue
                    try {
                        if (mp.isPlaying && mp.currentPosition >= en) {
                            mp.seekTo(st, android.media.MediaPlayer.SEEK_CLOSEST)
                            if (am == 1 && !mu) Player.playAsset(ctx, sd.asset)
                        }
                    } catch (_: Exception) {}
                }
            }
            AndroidView(
                modifier = m,
                factory = { c ->
                    android.view.TextureView(c).apply {
                        surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(t: android.graphics.SurfaceTexture, w: Int, h: Int) {
                                try {
                                    val mp = android.media.MediaPlayer()
                                    mp.setDataSource(c, uri)
                                    mp.setSurface(android.view.Surface(t))
                                    mp.setOnPreparedListener {
                                        val v = if (am == 0 && !mu) 1f else 0f
                                        it.setVolume(v, v)
                                        it.seekTo(st, android.media.MediaPlayer.SEEK_CLOSEST)
                                        it.start()
                                        if (am == 1 && !mu) Player.playAsset(c, sd.asset)
                                    }
                                    mp.setOnCompletionListener { it.seekTo(st, android.media.MediaPlayer.SEEK_CLOSEST); it.start() }
                                    mp.prepareAsync()
                                    mpRef[0] = mp
                                } catch (_: Exception) {}
                            }
                            override fun onSurfaceTextureSizeChanged(t: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(t: android.graphics.SurfaceTexture): Boolean {
                                try { mpRef[0]?.release() } catch (_: Exception) {}
                                mpRef[0] = null
                                return true
                            }
                            override fun onSurfaceTextureUpdated(t: android.graphics.SurfaceTexture) {}
                        }
                    }
                },
            )
        }
    }
}
