package com.tabtab.stickers

import android.content.Context
import android.media.MediaPlayer

data class Snd(val key: String, val name: String, val emoji: String) {
    val asset get() = "sounds/$key.m4a"
}

val SOUNDS = listOf(
    Snd("pop", "بوب", "🫧"), Snd("boing", "بوينج", "🪀"), Snd("ding", "دينج", "🔔"),
    Snd("whoosh", "ووش", "💨"), Snd("tada", "تادا", "🎉"), Snd("sad", "فشل حزين", "😢"),
    Snd("coin", "عملة", "🪙"), Snd("wow", "واااو", "😮"), Snd("bubble", "فقاعات", "🫧"),
    Snd("drum", "طبلة", "🥁"), Snd("alarm", "إنذار", "🚨"), Snd("zap", "زَب", "⚡"),
)

object Player {
    private var mp: MediaPlayer? = null
    private fun stop() { try { mp?.release() } catch (_: Exception) {}; mp = null }

    fun playAsset(ctx: Context, asset: String) {
        stop()
        try {
            val afd = ctx.assets.openFd(asset)
            mp = MediaPlayer().apply {
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnCompletionListener { stop() }
                prepare(); start()
            }
        } catch (_: Exception) { stop() }
    }

    fun playFile(path: String) {
        stop()
        try {
            mp = MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener { stop() }
                prepare(); start()
            }
        } catch (_: Exception) { stop() }
    }
}
