@file:kotlin.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.tabtab.stickers

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.effect.Crop as CropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min

/** Exports the trimmed, square-cropped clip as a short MP4 (with its original audio) for WhatsApp's own sticker creator. */
object VideoExport {
    suspend fun export(
        ctx: Context, uri: Uri, info: VideoInfo, startMs: Long, endMs: Long, crop: Crop,
        keepAudio: Boolean, out: File, onProgress: (Float) -> Unit,
    ) {
        if (out.exists()) out.delete()
        suspendCancellableCoroutine<Unit> { cont ->
            val side = min(info.width, info.height).toFloat() / crop.zoom
            val halfW = side / 2f / info.width
            val halfH = side / 2f / info.height
            val cx = crop.cx.coerceIn(halfW, 1f - halfW)
            val cy = crop.cy.coerceIn(halfH, 1f - halfH)
            val l = cx - halfW; val r = cx + halfW; val t = cy - halfH; val b = cy + halfH
            val effects = listOf<Effect>(
                CropEffect(2f * l - 1f, 2f * r - 1f, 1f - 2f * b, 1f - 2f * t),
                Presentation.createForWidthAndHeight(512, 512, Presentation.LAYOUT_SCALE_TO_FIT),
            )
            val item = MediaItem.Builder().setUri(uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build()
                ).build()
            val edited = EditedMediaItem.Builder(item)
                .setRemoveAudio(!keepAudio)
                .setEffects(Effects(listOf<AudioProcessor>(), effects))
                .build()
            val handler = Handler(Looper.getMainLooper())
            val transformer = Transformer.Builder(ctx)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        handler.removeCallbacksAndMessages(null)
                        if (cont.isActive) cont.resume(Unit)
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        handler.removeCallbacksAndMessages(null)
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()
            transformer.start(edited, out.path)
            val holder = ProgressHolder()
            val poll = object : Runnable {
                override fun run() {
                    if (transformer.getProgress(holder) != Transformer.PROGRESS_STATE_NOT_STARTED) onProgress(holder.progress / 100f)
                    handler.postDelayed(this, 200)
                }
            }
            handler.postDelayed(poll, 200)
            cont.invokeOnCancellation { handler.removeCallbacksAndMessages(null); transformer.cancel() }
        }
    }

    /** Saves to Movies/Tabtab Stickers so it shows in WhatsApp's gallery picker. */
    fun saveToGallery(ctx: Context, f: File): Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        val v = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "tabtab_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Tabtab Stickers")
        }
        val u = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v) ?: return null
        ctx.contentResolver.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o) } }
        return u
    }
}
