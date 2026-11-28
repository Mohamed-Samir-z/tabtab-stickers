package com.tabtab.stickers

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One sound row in the library. Either a bundled asset or a file saved by the user. */
data class LibItem(val name: String, val emoji: String, val section: String, val cat: String, val asset: String?, val file: File?)

object MySounds {
    fun dir(ctx: Context) = File(ctx.filesDir, "mysounds").apply { mkdirs() }
    /** Saves the audio of a clip the user just made, so it can be shared on its own. */
    fun save(ctx: Context, src: File) {
        val now = System.currentTimeMillis()
        val dst = File(dir(ctx), "$now.m4a")
        src.copyTo(dst, overwrite = true)
    }
    fun list(ctx: Context): List<LibItem> {
        val fmt = SimpleDateFormat("d/M HH:mm", Locale("ar"))
        return (dir(ctx).listFiles { f -> f.extension == "m4a" } ?: emptyArray())
            .sortedByDescending { it.name }
            .map { LibItem("صوت فيديو ${fmt.format(Date(it.nameWithoutExtension.toLongOrNull() ?: it.lastModified()))}", "🎞️", SEC_MY, "", null, it) }
    }
}

const val SEC_EG = "الميمز المصرية"
const val SEC_WORLD = "ميمز تانية"
const val SEC_HUMAN = "أصوات بشرية"
const val SEC_READY = "أصوات جاهزة"
const val SEC_MY = "أصوات فيديوهاتي"

/** Extra meme sounds are only present in builds that bundle assets/msounds/index.json. */
private fun extra(ctx: Context): List<LibItem> = try {
    val arr = JSONArray(ctx.assets.open("msounds/index.json").bufferedReader().use { it.readText() })
    (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        val sk = o.getString("s")
        val sec = when (sk) { "eg" -> SEC_EG; "human" -> SEC_HUMAN; else -> SEC_WORLD }
        LibItem(o.getString("n"), o.optString("e", if (sec == SEC_EG) "🇪🇬" else "😜"), sec, "", "msounds/$sk/${o.getString("f")}.m4a", null)
    }
} catch (e: Exception) { emptyList() }

@Composable
fun SoundLibrary(selected: LibItem? = null, onPick: ((LibItem) -> Unit)? = null) {
    val ctx = LocalContext.current
    val base = remember { extra(ctx) + SOUNDS.map { LibItem(it.name, it.emoji, SEC_READY, it.cat, it.asset, null) } }
    var refresh by remember { mutableIntStateOf(0) }
    val mine = remember(refresh) { MySounds.list(ctx) }
    val sections = remember(base) { listOf(SEC_EG, SEC_WORLD, SEC_HUMAN, SEC_READY, SEC_MY).filter { s -> s == SEC_MY || base.any { it.section == s } } }
    var sec by remember { mutableStateOf(sections.first()) }
    var cat by remember { mutableStateOf("الكل") }
    var q by remember { mutableStateOf("") }
    val all = base + mine
    val shown = remember(q, sec, cat, mine, base) {
        val qq = q.trim()
        if (qq.isNotEmpty()) all.filter { it.name.contains(qq, ignoreCase = true) }
        else all.filter { it.section == sec && (sec != SEC_READY || cat == "الكل" || it.cat == cat) }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = q, onValueChange = { q = it }, singleLine = true,
            placeholder = { Text("دوّر على صوت...") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sections.forEach { s -> FilterChip(selected = sec == s && q.isBlank(), onClick = { sec = s; q = ""; cat = "الكل" }, label = { Text(s) }) }
        }
        if (sec == SEC_READY && q.isBlank()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("الكل") + SOUND_CATS).forEach { c -> FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) }) }
        }
        if (shown.isEmpty()) Text(
            if (sec == SEC_MY && q.isBlank()) "لما تعمل ستيكر من فيديو، صوته بيتحفظ هنا تلقائي وتقدر تبعته لوحده." else "مفيش نتيجة",
            color = Color(0xFF9AA0AE), modifier = Modifier.padding(24.dp),
        )
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { (it.asset ?: it.file!!.path) }) { s ->
                val isSel = selected != null && selected.asset == s.asset && selected.file == s.file
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (isSel) Color(0xFF3A3322) else Color(0xFF22252E))
                        .clickable(enabled = onPick != null) { onPick?.invoke(s); Player.playItem(ctx, s) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.emoji, fontSize = 22.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 2)
                    IconButton(onClick = { Player.playItem(ctx, s) }, Modifier.size(38.dp)) { Icon(Icons.Filled.PlayArrow, "شغل", tint = Color(0xFF5CE1B9)) }
                    IconButton(onClick = { if (s.asset != null) Share.sendAsset(ctx, s.asset) else Share.sendFile(ctx, s.file!!) }, Modifier.size(38.dp)) { Icon(Icons.Filled.Share, "ابعت", tint = Color(0xFFFFB84D)) }
                    if (s.file != null && onPick == null) IconButton(onClick = { s.file.delete(); refresh++ }, Modifier.size(38.dp)) { Icon(Icons.Filled.Delete, "احذف", tint = Color(0xFFFF6B6B)) }
                }
            }
        }
    }
}
