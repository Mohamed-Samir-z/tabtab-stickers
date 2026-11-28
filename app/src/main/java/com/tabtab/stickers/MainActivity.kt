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
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.horizontalScroll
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
            Toast.makeText(this, "ستيكراتك اتضافت ✅ افتح واتساب واختار ستيكرات طبطب", Toast.LENGTH_LONG).show()
        } else if (res.resultCode != RESULT_OK) {
            val err = res.data?.getStringExtra("validation_error")
            if (err != null) Toast.makeText(this, "واتساب مقبلش الستيكرات: $err", Toast.LENGTH_LONG).show()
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
    var editMode by remember { mutableStateOf("video") }
    BackHandler(enabled = screen != "home") { screen = "home" }
    var stickers by remember { mutableStateOf(Store.load(ctx)) }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        if (screen == "home") {
            Home(stickers, onNew = { m -> editMode = m; screen = "edit" }, onAbout = { screen = "about" }, onAddPack = { act.addPack() },
                onDelete = { Store.delete(ctx, it.id); stickers = Store.load(ctx) })
        } else if (screen == "about") {
            About(onBack = { screen = "home" })
        } else {
            Editor(mode = editMode, onBack = { screen = "home" }, onSaved = { stickers = Store.load(ctx); screen = "home" })
        }
    }
}

@Composable
fun AnimatedWebp(file: File, modifier: Modifier = Modifier, restart: Int = 0, paused: Boolean = false) {
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
        modifier = modifier,
        update = { iv ->
            val key = file.path + file.lastModified() + file.length() + "#" + restart
            if (iv.tag != key) {
                iv.tag = key
                try {
                    val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                    iv.setImageDrawable(d)
                    (d as? AnimatedImageDrawable)?.let { it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; it.start() }
                } catch (_: Exception) { }
            }
            (iv.drawable as? AnimatedImageDrawable)?.let { if (paused) it.stop() else if (!it.isRunning) it.start() }
        },
    )
}

@Composable
fun Home(stickers: List<Sticker>, onNew: (String) -> Unit, onAbout: () -> Unit, onAddPack: () -> Unit, onDelete: (Sticker) -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Sticker?>(null) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF2A2113), Bg))).padding(20.dp, 24.dp, 20.dp, 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))) {
                    Image(painterResource(R.drawable.ic_bg), null, Modifier.fillMaxSize())
                    Image(painterResource(R.drawable.ic_fg), null, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(10.dp))
                Text("طبطب ستيكرز", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Accent, modifier = Modifier.weight(1f))
                IconButton(onClick = onAbout) { Icon(Icons.Filled.Info, "عن التطبيق", tint = Muted) }
            }
            Spacer(Modifier.height(2.dp))
            Text("ستيكرات متحركة مع أصواتها. ببساطة وببلاش.", color = Muted, fontSize = 14.sp)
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
                        Text("اختار صورة أو فيديو من معرض موبايلك، وأنا أطلعهولك ستيكر متحرك.", color = Muted, textAlign = TextAlign.Center)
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
              var libCat by remember { mutableStateOf("الكل") }
              Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("الكل") + SOUND_CATS).forEach { c -> FilterChip(selected = libCat == c, onClick = { libCat = c }, label = { Text(c) }) }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2), contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(SOUNDS.filter { libCat == "الكل" || it.cat == libCat }, key = { it.key }) { s ->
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
        }
        Column(Modifier.fillMaxWidth().background(Surf).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onNew("image") }, modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(16.dp)) {
                    Text("🖼️", fontSize = 20.sp); Spacer(Modifier.width(8.dp)); Text("ستيكر من صورة", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onNew("video") }, modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF00281D)),
                ) {
                    Text("🎬", fontSize = 20.sp); Spacer(Modifier.width(8.dp)); Text("ستيكر من فيديو", fontWeight = FontWeight.Bold)
                }
            }
            if (stickers.isNotEmpty()) OutlinedButton(onClick = onAddPack, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(16.dp)) {
                Text("أضف ستيكراتي لواتساب / حدّثها")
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
                var restart by remember { mutableIntStateOf(0) }
                Column {
                    AnimatedWebp(Store.webp(ctx, s.id), Modifier.size(180.dp).align(Alignment.CenterHorizontally), restart)
                    Spacer(Modifier.height(8.dp))
                    if (s.hasAudio) TextButton(onClick = { restart++; Player.playFile(Store.audio(ctx, s.id).path) }) { Text("اسمع الصوت") }
                    if (s.hasAudio) TextButton(onClick = { Share.sendAudio(ctx, s.id) }) { Text("ابعت الصوت (رسالة منفصلة)") }
                    TextButton(onClick = { selected = null; onAddPack() }) { Text("ابعت الستيكر (بدون صوت)") }
                    Text("ستيكر بصوت هيتضاف لما واتساب يتيحه", color = Muted, fontSize = 12.sp)
                    TextButton(onClick = { onDelete(s); selected = null }) { Text("احذف", color = Color(0xFFFF6B6B)) }
                }
            },
        )
    }
}

@Composable
fun Editor(mode: String, onBack: () -> Unit, onSaved: () -> Unit) {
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
    val previewFile = remember { File(ctx.cacheDir, "preview.webp") }
    var gesturing by remember { mutableStateOf(false) }
    var aspKey by remember { mutableStateOf("sq") }
    val ar = when (aspKey) { "tall" -> 2f / 3f; "wide" -> 3f / 2f; "free" -> info?.let { it.width.toFloat() / it.height } ?: 1f; else -> 1f }.coerceIn(0.25f, 4f)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            error = null
            try {
                val type = ctx.contentResolver.getType(uri) ?: ""
                val isGif = type == "image/gif"
                val isImg = type.startsWith("image/") && !isGif
                val local = withContext(Dispatchers.IO) {
                    val f = File(ctx.cacheDir, if (isGif) "source.gif" else if (isImg) "source_img.png" else "source.mp4")
                    if (isImg) {
                        val d = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, i, _ ->
                            val m = max(i.size.width, i.size.height)
                            if (m > 1200) dec.setTargetSize(i.size.width * 1200 / m, i.size.height * 1200 / m)
                            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                        f.outputStream().use { o -> d.compress(Bitmap.CompressFormat.PNG, 100, o) }
                    } else {
                        ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    }
                    Uri.fromFile(f)
                }
                val inf = withContext(Dispatchers.IO) { Engine.info(ctx, local, isGif, isImg) }
                if (inf.durationMs <= 0 || inf.width <= 0) throw IllegalStateException("مقدرتش أقرا الملف ده")
                info = inf; src = local; zoom = 1f; cx = 0.5f; cy = 0.5f
                range = 0f..min(inf.durationMs, Engine.MAX_MS).toFloat()
                audioMode = if (!inf.hasAudio) 2 else 0
            } catch (e: Exception) { error = e.message ?: "حصلت مشكلة في الملف" }
        }
    }
    fun pickNow() {
        picker.launch(androidx.activity.result.PickVisualMediaRequest(
            if (mode == "image") ActivityResultContracts.PickVisualMedia.ImageOnly else ActivityResultContracts.PickVisualMedia.VideoOnly
        ))
    }
    LaunchedEffect(Unit) { if (src == null) pickNow() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "رجوع") }
            Text("ستيكر جديد", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState(), enabled = !gesturing).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val res = result
            if (res != null) {
                // ---- result ----
                remember(res) { previewFile.writeBytes(res.webp); true }
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(CardC), contentAlignment = Alignment.Center) {
                    AnimatedWebp(previewFile, Modifier.fillMaxSize().padding(8.dp))
                }
                Text(
                    "حجم الستيكر ${res.webp.size / 1024} كيلو (الأقصى 500) • مدته ${String.format(Locale.US, "%.1f", res.durationMs / 1000f)} ثانية",
                    color = Muted, fontSize = 13.sp,
                )
                if (res.shortened) Text("⚠️ المقطع كان تقيل، فقصيت جزء من آخره عشان واتساب يقبله.", color = Accent, fontSize = 13.sp)
                audioNote?.let { Text(it, color = if (audioFile != null) Mint else Accent, fontSize = 13.sp) }
                audioFile?.let { af -> OutlinedButton(onClick = { Player.playFile(af.path) }, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("اسمع الصوت") } }
            } else {
                // ---- setup ----
                if (src == null) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardC).clickable { pickNow() }.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(if (mode == "image") "🖼️" else "🎞️", fontSize = 52.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(if (mode == "image") "اختار صورة من المعرض" else "اختار فيديو من المعرض", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(if (mode == "image") "الصورة هتتحول لستيكر بحركة خفيفة" else "المقطع لحد 5 ثواني هيتحول لستيكر متحرك", color = Muted, fontSize = 13.sp)
                    }
                } else {
                    val inf = info!!
                    Text("اسحب الصورة وكبّر بصباعين عشان تظبط القص", color = Muted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("sq" to "مربع", "tall" to "طولي", "wide" to "عرضي", "free" to "حر").forEach { (k, l) ->
                            FilterChip(selected = aspKey == k, onClick = { aspKey = k; cx = 0.5f; cy = 0.5f; zoom = 1f }, label = { Text(l) })
                        }
                    }
                    var muted by remember { mutableStateOf(false) }
                    var paused by remember { mutableStateOf(false) }
                    Box(
                        Modifier.fillMaxWidth(if (ar < 1f) ar else 1f).aspectRatio(ar).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(24.dp)).background(Color.Black)
                            .border(1.dp, Accent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    ) {
                        LivePreview(
                            uri = src!!, info = inf, startMs = range.start.toLong(), endMs = range.endInclusive.toLong(),
                            cx = cx, cy = cy, zoom = zoom, aspect = ar, audioMode = audioMode, snd = snd, muted = muted || busy, paused = paused || busy,
                        )
                        Box(
                            Modifier.fillMaxSize().pointerInput(inf, ar) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    gesturing = true
                                    try {
                                        do {
                                            val ev = awaitPointerEvent()
                                            val zc = ev.calculateZoom(); val pan = ev.calculatePan()
                                            if (zc != 1f || pan != androidx.compose.ui.geometry.Offset.Zero) {
                                                zoom = (zoom * zc).coerceIn(1f, 6f)
                                                val (rw0, rh0) = Engine.region(inf.width, inf.height, ar)
                                                val rw = rw0 / zoom; val rh = rh0 / zoom
                                                val bw = size.width.toFloat().coerceAtLeast(1f); val bh = size.height.toFloat().coerceAtLeast(1f)
                                                val halfX = rw / 2f / inf.width
                                                val halfY = rh / 2f / inf.height
                                                cx = (cx - pan.x / bw * rw / inf.width).coerceIn(halfX, 1f - halfX)
                                                cy = (cy - pan.y / bh * rh / inf.height).coerceIn(halfY, 1f - halfY)
                                                ev.changes.forEach { it.consume() }
                                            }
                                        } while (ev.changes.any { it.pressed })
                                    } finally { gesturing = false }
                                }
                            }
                        )
                        IconButton(onClick = { paused = !paused }, Modifier.align(Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(Color(0x88000000))) {
                            Icon(if (paused) Icons.Filled.PlayArrow else PauseIcon, if (paused) "شغّل" else "وقّف", tint = Mint)
                        }
                        IconButton(onClick = { muted = !muted }, Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color(0x88000000))) {
                            Icon(if (muted) MicOffIcon else MicIcon, if (muted) "شغّل الصوت" else "اكتم الصوت", tint = if (muted) Color(0xFFFF6B6B) else Mint)
                        }
                    }
                    TextButton(onClick = { pickNow() }) { Text(if (mode == "image") "غيّر الصورة" else "غيّر الفيديو") }

                    // trim
                    if (!inf.isImage) {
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
                    }

                    // audio
                    Text("الصوت", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!inf.isImage) FilterChip(selected = audioMode == 0, enabled = inf.hasAudio, onClick = { audioMode = 0 }, label = { Text("صوت الفيديو") })
                        FilterChip(selected = audioMode == 1, onClick = { audioMode = 1 }, label = { Text("من مكتبة الأصوات") })
                        if (inf.isImage) FilterChip(selected = audioMode == 2, onClick = { audioMode = 2 }, label = { Text("صورة فقط") }) else FilterChip(selected = audioMode == 2, onClick = { audioMode = 2 }, label = { Text("من غير صوت") })
                    }
                    if (audioMode == 1) {
                        var eCat by remember { mutableStateOf(SOUND_CATS.first()) }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SOUND_CATS.forEach { c -> FilterChip(selected = eCat == c, onClick = { eCat = c }, label = { Text(c) }) }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SOUNDS.filter { it.cat == eCat }.forEach { s ->
                                FilterChip(selected = snd == s, onClick = { snd = s; Player.playAsset(ctx, s.asset) }, label = { Text("${s.emoji} ${s.name}") })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = caption, onValueChange = { caption = it.take(40) }, singleLine = true,
                        label = { Text("نص على الستيكر (اختياري)") }, modifier = Modifier.fillMaxWidth(),
                    )
                    Text("الرمز اللي هيظهر للستيكر", fontWeight = FontWeight.Bold)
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
                                val r = Engine.build(ctx, u, inf, s, e, Crop(cx, cy, zoom, ar, audioMode == 1), caption) { progress = it }
                                // audio
                                val out = File(ctx.cacheDir, "clip_audio.m4a")
                                audioFile = null; audioNote = null
                                withContext(Dispatchers.IO) {
                                    when (audioMode) {
                                        0 -> if (Engine.extractAudio(ctx, u, s, s + min(e - s, Engine.MAX_MS), out)) {
                                            audioFile = out; audioNote = "الصوت جاهز، هتبعته في رسالة لوحده."
                                        } else audioNote = "مقدرتش أطلّع صوت الفيديو ده (نوعه مش مدعوم). الستيكر هيتحفظ من غير صوت."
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
            val photo = remember { ctx.assets.open("dev/mohamed.jpg").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap() }
            Image(photo, "محمد سمير", Modifier.size(120.dp).clip(CircleShape).border(2.dp, Accent, CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Text("طبطب ستيكرز", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Accent)
            Text("حوّل صورة أو فيديو لستيكر متحرك لواتساب، وابعت صوته معاه. ببلاش ومن غير إعلانات.", color = Muted, textAlign = TextAlign.Center)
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
            Text("الإصدار 0.3.1", color = Muted, fontSize = 12.sp)
        }
    }
}

/** Plays the trimmed range in a loop, cropped like the final sticker, with the chosen audio. */
@Composable
fun LivePreview(
    uri: Uri, info: VideoInfo, startMs: Long, endMs: Long, cx: Float, cy: Float, zoom: Float, aspect: Float,
    audioMode: Int, snd: Snd, muted: Boolean, paused: Boolean = false,
) {
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val boxW = maxWidth; val boxH = maxHeight
        val (rw0, rh0) = Engine.region(info.width, info.height, aspect)
        val rw = rw0 / zoom
        val dw = boxW * (info.width / rw)
        val dh = dw * (info.height.toFloat() / info.width)
        val ox = boxW / 2 - dw * cx
        val oy = boxH / 2 - dh * cy
        val m = Modifier.requiredSize(dw, dh).offset(ox + (boxW - dw) / 2, oy + (boxH - dh) / 2)
        if (info.isImage) {
            val bmp = remember(uri) { android.graphics.BitmapFactory.decodeFile(uri.path!!)?.asImageBitmap() }
            if (bmp != null) Image(bmp, null, m, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
        } else if (info.isGif) {
            AnimatedWebp(File(uri.path!!), m, 0, paused)
        } else {
            val mpRef = remember(uri) { arrayOfNulls<android.media.MediaPlayer>(1) }
            val st by rememberUpdatedState(startMs)
            val en by rememberUpdatedState(endMs)
            val am by rememberUpdatedState(audioMode)
            val sd by rememberUpdatedState(snd)
            val mu by rememberUpdatedState(muted)
            val pz by rememberUpdatedState(paused)
            LaunchedEffect(paused) {
                try {
                    val mp = mpRef[0]
                    if (paused) { mp?.pause(); Player.stop() }
                    else { mp?.start(); if (am == 1 && !mu) Player.playAsset(ctx, sd.asset) }
                } catch (_: Exception) {}
            }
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
                        if (!pz && mp.isPlaying && mp.currentPosition >= en) {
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
                                        if (!pz) { it.start(); if (am == 1 && !mu) Player.playAsset(c, sd.asset) }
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
