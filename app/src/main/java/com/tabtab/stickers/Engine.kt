package com.tabtab.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Crop of the video frame: center (0..1) and zoom (>=1). */
data class Crop(val cx: Float = 0.5f, val cy: Float = 0.5f, val zoom: Float = 1f, val aspect: Float = 1f, val pulse: Boolean = true)

class StickerResult(
    val webp: ByteArray,
    val durationMs: Long,
    val fps: Float,
    val quality: Int,
    val shortened: Boolean,
    val firstFrame: Bitmap,
)

class VideoInfo(val durationMs: Long, val width: Int, val height: Int, val hasAudio: Boolean, val isGif: Boolean = false, val isImage: Boolean = false)

object Engine {
    /** Largest region (w,h in source px) with aspect w/h = r that fits the source at zoom 1. */
    fun region(w: Int, h: Int, r: Float): Pair<Float, Float> {
        val sa = w.toFloat() / h
        return if (sa >= r) Pair(h * r, h.toFloat()) else Pair(w.toFloat(), w / r)
    }

    const val SIZE = 512
    const val MAX_BYTES = 500 * 1024
    const val MAX_MS = 5_000L
    const val IMAGE_MS = 1_920L
    private const val STEP_MS = 80L
    private val QUALITIES = intArrayOf(70, 54, 40, 30, 22)

    @Suppress("DEPRECATION")
    private fun movie(uri: Uri): android.graphics.Movie? = try {
        File(uri.path!!).inputStream().use { android.graphics.Movie.decodeStream(it) }
    } catch (e: Exception) { null }

    /** GIF frame at time t, scaled to w x h. */
    @Suppress("DEPRECATION")
    private fun gifFrame(m: android.graphics.Movie, t: Long, w: Int, h: Int): Bitmap {
        val dur = m.duration().coerceAtLeast(1)
        m.setTime((t % dur).toInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(android.graphics.Color.WHITE)
        c.scale(w.toFloat() / m.width(), h.toFloat() / m.height())
        m.draw(c, 0f, 0f)
        return bmp
    }

    @Suppress("DEPRECATION")
    fun info(ctx: Context, uri: Uri, gif: Boolean = false, image: Boolean = false): VideoInfo {
        if (image) {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(uri.path, o)
            if (o.outWidth <= 0) throw IllegalStateException("مقدرتش أقرا الصورة")
            return VideoInfo(IMAGE_MS, o.outWidth, o.outHeight, false, false, true)
        }
        if (gif) {
            val m = movie(uri) ?: throw IllegalStateException("مقدرتش أقرا الـ GIF")
            return VideoInfo(m.duration().toLong().coerceAtLeast(100), m.width(), m.height(), false, true)
        }
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
            val audio = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            return VideoInfo(dur, w, h, audio)
        } finally { r.release() }
    }

    /** Upright frame for preview, max ~720 on the long side. */
    fun previewFrame(ctx: Context, uri: Uri, info: VideoInfo, atMs: Long): Bitmap? {
        if (info.isImage) return android.graphics.BitmapFactory.decodeFile(uri.path)
        if (info.isGif) {
            val m = movie(uri) ?: return null
            val f = min(1f, 720f / max(info.width, info.height).coerceAtLeast(1))
            return gifFrame(m, atMs, (info.width * f).roundToInt().coerceAtLeast(2), (info.height * f).roundToInt().coerceAtLeast(2))
        }
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val f = min(1f, 720f / max(info.width, info.height).coerceAtLeast(1))
            val w = (info.width * f).roundToInt().coerceAtLeast(2)
            val h = (info.height * f).roundToInt().coerceAtLeast(2)
            return r.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
        } catch (e: Exception) { return null } finally { r.release() }
    }

    private fun encode(bmp: Bitmap, q: Int): ByteArray {
        val bos = ByteArrayOutputStream()
        val fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        bmp.compress(fmt, q, bos)
        return bos.toByteArray()
    }

    suspend fun build(
        ctx: Context, uri: Uri, info: VideoInfo, startMs: Long, endMs: Long, crop: Crop, caption: String,
        onProgress: (Float) -> Unit,
    ): StickerResult = withContext(Dispatchers.Default) {
        val gifMovie = if (info.isGif) movie(uri) else null
        try {
            val total = if (info.isImage) IMAGE_MS else (endMs - startMs).coerceIn(STEP_MS, MAX_MS)
            val n = (total / STEP_MS).toInt().coerceAtLeast(1)
            val ar = crop.aspect.coerceIn(0.2f, 5f)
            val (rw0, rh0) = region(info.width, info.height, ar)
            val tw = if (ar >= 1f) SIZE else (SIZE * ar).roundToInt().coerceAtLeast(8)
            val th = if (ar >= 1f) (SIZE / ar).roundToInt().coerceAtLeast(8) else SIZE
            val ox = (SIZE - tw) / 2; val oy = (SIZE - th) / 2
            val f = min(1f, max(tw * crop.zoom / rw0, th * crop.zoom / rh0) * (if (info.isImage) 1.1f else 1f))
            val sw = (info.width * f).roundToInt().coerceAtLeast(2)
            val sh = (info.height * f).roundToInt().coerceAtLeast(2)
            val imgScaled: Bitmap? = if (info.isImage) {
                val raw = android.graphics.BitmapFactory.decodeFile(uri.path) ?: throw IllegalStateException("مقدرتش أقرا الصورة")
                Bitmap.createScaledBitmap(raw, sw, sh, true)
            } else null
            val slots = arrayOfNulls<Array<ByteArray>>(n)
            val firstRef = java.util.concurrent.atomic.AtomicReference<Bitmap?>(null)
            val done = java.util.concurrent.atomic.AtomicInteger(0)
            val workers = if (info.isGif) 1 else 4
            val twoPi = (2.0 * Math.PI).toFloat()
            coroutineScope {
                (0 until workers).map { w ->
                    async {
                        val rr = MediaMetadataRetriever()
                        if (!info.isGif && !info.isImage) rr.setDataSource(ctx, uri)
                        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                        try {
                            var i = w
                            while (i < n) {
                                ensureActive()
                                val t = startMs + i * STEP_MS
                                val zm = if (info.isImage && crop.pulse) crop.zoom * (1f + 0.08f * (0.5f - 0.5f * kotlin.math.cos(twoPi * i / n))) else crop.zoom
                                val src = if (imgScaled != null) imgScaled.copy(Bitmap.Config.ARGB_8888, false)
                                else if (gifMovie != null) gifFrame(gifMovie, t, sw, sh)
                                else rr.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST, sw, sh)
                                if (src != null) {
                                    val k = src.width.toFloat() / info.width
                                    val rw = rw0 * k / zm; val rh = rh0 * k / zm
                                    val left = (crop.cx * src.width - rw / 2).coerceIn(0f, (src.width - rw).coerceAtLeast(0f))
                                    val top = (crop.cy * src.height - rh / 2).coerceIn(0f, (src.height - rh).coerceAtLeast(0f))
                                    val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
                                    val c = Canvas(out)
                                    c.drawBitmap(src, Rect(left.toInt(), top.toInt(), (left + rw).toInt().coerceAtLeast(left.toInt() + 1), (top + rh).toInt().coerceAtLeast(top.toInt() + 1)), Rect(ox, oy, ox + tw, oy + th), paint)
                                    src.recycle()
                                    if (caption.isNotBlank()) drawCaption(c, caption.trim())
                                    slots[i] = Array(QUALITIES.size) { encode(out, QUALITIES[it]) }
                                    if (i == 0) firstRef.set(out.copy(Bitmap.Config.ARGB_8888, false))
                                    out.recycle()
                                }
                                onProgress(done.incrementAndGet().toFloat() / n * 0.9f)
                                i += workers
                            }
                        } finally { rr.release() }
                    }
                }.forEach { it.await() }
            }
            // repeat neighbours for frames that could not be read
            var lastGood: Array<ByteArray>? = slots.firstOrNull { it != null }
            if (lastGood == null) throw IllegalStateException("مقدرتش أقرا الفيديو")
            val frames = ArrayList<Array<ByteArray>>()
            for (sl in slots) { if (sl != null) lastGood = sl; frames.add(lastGood!!) }
            val first: Bitmap? = firstRef.get()
            val firstFrame = first ?: throw IllegalStateException("مفيش فريمات")

            // pick the best combo (frame skip k, quality index) that fits under the limit
            var count = frames.size
            var shortened = false
            while (true) {
                // prefer smooth motion: lowest frame skip first, then the best quality that fits
                var pick: Pair<Int, Int>? = null
                for (k in 1..4) {
                    val idxs = (0 until count step k).toList()
                    for (qi in QUALITIES.indices) {
                        if (k == 1 && QUALITIES[qi] < 30) continue
                        val size = 200 + idxs.sumOf { frames[it][qi].size + 40 }
                        if (size <= MAX_BYTES - 1500) { pick = Pair(k, qi); break }
                    }
                    if (pick != null) break
                }
                if (pick != null) {
                    val (k, qi) = pick
                    val idxs = (0 until count step k).toList()
                    val dur = idxs.size * STEP_MS * k
                    val bytes = Webp.assemble(idxs.map { frames[it][qi] }, (STEP_MS * k).toInt())
                    onProgress(1f)
                    return@withContext StickerResult(bytes, dur, 1000f / (STEP_MS * k), QUALITIES[qi], shortened, firstFrame)
                }
                if (count <= 8) throw IllegalStateException("الفيديو تقيل أوي، جرب مقطع أقصر")
                count = (count * 0.85).toInt()
                shortened = true
            }
            @Suppress("UNREACHABLE_CODE")
            error("unreachable")
        } finally { }
    }

    private fun drawCaption(c: Canvas, text: String) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD }
        val stroke = Paint(fill).apply { color = android.graphics.Color.BLACK; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
        var size = 64f
        fill.textSize = size
        while (fill.measureText(text) > SIZE - 40 && size > 20f) { size -= 2f; fill.textSize = size }
        stroke.textSize = size; stroke.strokeWidth = size / 5f
        val y = SIZE - 34f
        c.drawText(text, SIZE / 2f, y, stroke)
        c.drawText(text, SIZE / 2f, y, fill)
    }

    /** Copy the (AAC) audio of [start,end] to an m4a file. Returns false if not possible. */
    fun extractAudio(ctx: Context, uri: Uri, startMs: Long, endMs: Long, out: File): Boolean {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(ctx, uri, null)
            var track = -1
            for (i in 0 until ex.trackCount) {
                val m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (m.startsWith("audio/")) { track = i; break }
            }
            if (track < 0) return false
            val fmt = ex.getTrackFormat(track)
            if (fmt.getString(MediaFormat.KEY_MIME) != "audio/mp4a-latm") return false
            ex.selectTrack(track)
            ex.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            if (out.exists()) out.delete()
            val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val ti = mux.addTrack(fmt)
            mux.start()
            val buf = ByteBuffer.allocate(1 shl 18)
            val bi = android.media.MediaCodec.BufferInfo()
            var wrote = 0
            while (true) {
                val sz = ex.readSampleData(buf, 0)
                if (sz < 0) break
                val t = ex.sampleTime
                if (t > endMs * 1000) break
                if (t >= startMs * 1000) {
                    bi.set(0, sz, t - startMs * 1000, ex.sampleFlags)
                    mux.writeSampleData(ti, buf, bi)
                    wrote++
                }
                ex.advance()
            }
            mux.stop(); mux.release()
            return wrote > 0
        } catch (e: Exception) {
            return false
        } finally { ex.release() }
    }
}

/** Builds an animated WebP from single-frame lossy WebP files. */
object Webp {
    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    private fun le24(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte())
    private fun fourcc(s: String) = s.toByteArray(Charsets.US_ASCII)

    private fun chunk(tag: String, payload: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        bos.write(fourcc(tag)); bos.write(le32(payload.size)); bos.write(payload)
        if (payload.size % 2 == 1) bos.write(0)
        return bos.toByteArray()
    }

    /** Pull the image chunks (ALPH, VP8, VP8L) out of a simple WebP file. */
    private fun imageChunks(webp: ByteArray): ByteArray {
        val bb = ByteBuffer.wrap(webp).order(ByteOrder.LITTLE_ENDIAN)
        val bos = ByteArrayOutputStream()
        var pos = 12
        while (pos + 8 <= webp.size) {
            val tag = String(webp, pos, 4, Charsets.US_ASCII)
            val size = bb.getInt(pos + 4)
            val padded = size + (size and 1)
            if (tag == "VP8 " || tag == "VP8L" || tag == "ALPH") {
                bos.write(webp, pos, 8 + min(padded, webp.size - pos - 8))
            }
            pos += 8 + padded
        }
        return bos.toByteArray()
    }

    fun assemble(frames: List<ByteArray>, durationMs: Int): ByteArray {
        val body = ByteArrayOutputStream()
        val vp8x = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x02, 0, 0, 0)) // animation flag
            write(le24(Engine.SIZE - 1)); write(le24(Engine.SIZE - 1))
        }.toByteArray()
        body.write(chunk("VP8X", vp8x))
        body.write(chunk("ANIM", byteArrayOf(0, 0, 0, 0, 0, 0))) // bg color, loop forever
        for (fr in frames) {
            val data = imageChunks(fr)
            val hdr = ByteArrayOutputStream().apply {
                write(le24(0)); write(le24(0))
                write(le24(Engine.SIZE - 1)); write(le24(Engine.SIZE - 1))
                write(le24(max(durationMs, 8)))
                write(byteArrayOf(0x02)) // no blending needed, don't dispose
            }.toByteArray()
            body.write(chunk("ANMF", hdr + data))
        }
        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(fourcc("RIFF")); out.write(le32(4 + bodyBytes.size)); out.write(fourcc("WEBP")); out.write(bodyBytes)
        return out.toByteArray()
    }
}
