package com.tabtab.stickers

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Sticker(val id: String, val emoji: String, val hasAudio: Boolean, val label: String)

object Store {
    const val PACK_ID = "tabtab_main"
    const val PACK_NAME = "طبطب ستيكرز"
    const val PUBLISHER = "Mohamed Samir"

    fun dir(ctx: Context): File = File(ctx.filesDir, "stickers").apply { mkdirs() }
    fun webp(ctx: Context, id: String) = File(dir(ctx), "$id.webp")
    fun audio(ctx: Context, id: String) = File(dir(ctx), "$id.m4a")
    fun thumb(ctx: Context, id: String) = File(dir(ctx), "$id.png")
    private fun index(ctx: Context) = File(dir(ctx), "index.json")
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("tabtab", Context.MODE_PRIVATE)

    fun authority(ctx: Context) = ctx.packageName + ".stickercontentprovider"

    fun load(ctx: Context): List<Sticker> {
        val f = index(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Sticker(o.getString("id"), o.optString("emoji", "😂"), o.optBoolean("audio", false), o.optString("label", ""))
            }.filter { webp(ctx, it.id).exists() }
        } catch (e: Exception) { emptyList() }
    }

    private fun save(ctx: Context, list: List<Sticker>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("emoji", it.emoji).put("audio", it.hasAudio).put("label", it.label))
        }
        index(ctx).writeText(arr.toString())
        prefs(ctx).edit().putInt("ver", prefs(ctx).getInt("ver", 0) + 1).apply()
    }

    fun version(ctx: Context): Int = prefs(ctx).getInt("ver", 1)

    fun add(ctx: Context, s: Sticker, webp: ByteArray, audioFile: File?, firstFrame: Bitmap) {
        webp(ctx, s.id).writeBytes(webp)
        if (audioFile != null) audioFile.copyTo(audio(ctx, s.id), overwrite = true)
        val t = Bitmap.createScaledBitmap(firstFrame, 96, 96, true)
        thumb(ctx, s.id).outputStream().use { t.compress(Bitmap.CompressFormat.PNG, 100, it) }
        save(ctx, load(ctx) + s)
    }

    fun delete(ctx: Context, id: String) {
        webp(ctx, id).delete(); audio(ctx, id).delete(); thumb(ctx, id).delete()
        save(ctx, load(ctx).filter { it.id != id })
    }

    /** Three small original starter stickers; WhatsApp needs at least 3 stickers per pack. */
    fun ensureStarters(ctx: Context) {
        for (n in 1..3) {
            for (ext in listOf("webp", "png")) {
                val f = File(dir(ctx), "starter$n.$ext")
                if (!f.exists() || f.length() == 0L) ctx.assets.open("starters/starter$n.$ext").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
        }
    }

    /** User stickers, padded with starters up to 3 so the pack is valid from the first sticker. */
    fun packStickers(ctx: Context): List<Sticker> {
        val mine = load(ctx)
        if (mine.size >= 3) return mine
        ensureStarters(ctx)
        val fill = (1..3).map { Sticker("starter$it", listOf("😂", "❤️", "⭐")[it - 1], false, "ستيكر بداية") }
        return mine + fill.take(3 - mine.size)
    }

    /** Tray icon: 96x96 PNG of the first sticker. */
    fun trayFile(ctx: Context): File? {
        ensureStarters(ctx)
        val first = packStickers(ctx).firstOrNull() ?: return null
        return thumb(ctx, first.id).takeIf { it.exists() }
    }

    fun decodeFirstFrame(file: File): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file))
    } catch (e: Exception) { null }
}

object Share {
    private const val WA = "com.whatsapp"

    fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun send(ctx: Context, f: File, mime: String, chooser: Boolean = false) {
        val u = uri(ctx, f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            if (chooser) throw IllegalStateException()
            ctx.startActivity(Intent(i).setPackage(WA))
        } catch (e: Exception) {
            try {
                i.clipData = android.content.ClipData.newRawUri("", u)
                ctx.startActivity(Intent.createChooser(i, "ابعت عن طريق").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) {
                Toast.makeText(ctx, "مش لاقي تطبيق أبعت بيه", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun sendFile(ctx: Context, f: File) {
        val dst = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("sound_${f.nameWithoutExtension}.m4a")
        f.copyTo(dst, overwrite = true)
        send(ctx, dst, "audio/mp4", chooser = true)
    }

    fun sendSticker(ctx: Context, id: String) {
        // WhatsApp treats a shared 512x512 webp as a sticker.
        val dst = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("$id.webp")
        Store.webp(ctx, id).copyTo(dst, overwrite = true)
        send(ctx, dst, "image/webp")
    }

    fun sendAudio(ctx: Context, id: String) {
        val dst = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("sound_$id.m4a")
        Store.audio(ctx, id).copyTo(dst, overwrite = true)
        send(ctx, dst, "audio/mp4", chooser = true)
    }

    fun sendAsset(ctx: Context, asset: String) {
        val dst = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve(asset.substringAfterLast('/'))
        ctx.assets.open(asset).use { i -> dst.outputStream().use { o -> i.copyTo(o) } }
        send(ctx, dst, "audio/mp4", chooser = true)
    }

    fun addPackIntent(ctx: Context): Intent = Intent().apply {
        action = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
        putExtra("sticker_pack_id", Store.PACK_ID)
        putExtra("sticker_pack_authority", Store.authority(ctx))
        putExtra("sticker_pack_name", Store.PACK_NAME)
    }
}
