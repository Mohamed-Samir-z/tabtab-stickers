package com.tabtab.stickers

import android.content.Context
import android.media.MediaPlayer

data class Snd(val key: String, val name: String, val emoji: String, val cat: String) {
    val asset get() = "sounds/$key.m4a"
}

val SOUND_CATS = listOf("ضحك", "تصفيق", "تنبيه", "مفاجأة", "حزن", "موسيقى", "هزار")

val SOUNDS = listOf(
    Snd("haha", "ههههه", "😂", "ضحك"),
    Snd("hehe", "هيهي", "😄", "ضحك"),
    Snd("giggle", "قهقهة", "🤭", "ضحك"),
    Snd("evil", "ضحكة شريرة", "😈", "ضحك"),
    Snd("chuckle", "ضحكة خفيفة", "😏", "ضحك"),
    Snd("lol", "ضحك متواصل", "🤣", "ضحك"),
    Snd("snort", "شخرة", "🐷", "ضحك"),
    Snd("clap", "تصفيقة", "👏", "تصفيق"),
    Snd("claps", "تصفيق", "👏", "تصفيق"),
    Snd("applause", "جمهور بيصفق", "🙌", "تصفيق"),
    Snd("rimshot", "نكتة بايخة", "🥁", "تصفيق"),
    Snd("cheer", "هتاف", "🎉", "تصفيق"),
    Snd("snap", "طقطقة", "🫰", "تصفيق"),
    Snd("ding", "دينج", "🔔", "تنبيه"),
    Snd("notify", "إشعار", "📲", "تنبيه"),
    Snd("message", "رسالة", "💬", "تنبيه"),
    Snd("doorbell", "جرس الباب", "🚪", "تنبيه"),
    Snd("ring", "رنة موبايل", "📞", "تنبيه"),
    Snd("beep", "بيب", "⏰", "تنبيه"),
    Snd("siren", "سارينة", "🚨", "تنبيه"),
    Snd("alarm", "إنذار", "🚨", "تنبيه"),
    Snd("buzzer", "غلط", "❌", "تنبيه"),
    Snd("warning", "تحذير", "⚠️", "تنبيه"),
    Snd("chime", "رنين", "✨", "تنبيه"),
    Snd("tick", "تك تك", "⏱️", "تنبيه"),
    Snd("wow", "واااو", "😮", "مفاجأة"),
    Snd("gasp", "شهقة", "😱", "مفاجأة"),
    Snd("boom", "انفجار", "💥", "مفاجأة"),
    Snd("sting", "صدمة", "🎬", "مفاجأة"),
    Snd("scratch", "سكراتش", "💿", "مفاجأة"),
    Snd("suspense", "تشويق", "😰", "مفاجأة"),
    Snd("spring", "نطة", "🪀", "مفاجأة"),
    Snd("magic", "سحر", "🪄", "مفاجأة"),
    Snd("whoosh", "ووش", "💨", "مفاجأة"),
    Snd("sad", "فشل حزين", "😢", "حزن"),
    Snd("trombone", "ترومبون حزين", "📯", "حزن"),
    Snd("fail", "فشل", "🤦", "حزن"),
    Snd("sigh", "تنهيدة", "😮‍💨", "حزن"),
    Snd("cry", "عياط", "😭", "حزن"),
    Snd("down", "وقعة", "⬇️", "حزن"),
    Snd("sadviolin", "كمان حزين", "🎻", "حزن"),
    Snd("tada", "تادا", "🎉", "موسيقى"),
    Snd("win", "فوز", "🏆", "موسيقى"),
    Snd("levelup", "مرحلة جديدة", "🎮", "موسيقى"),
    Snd("gameover", "خسارة اللعبة", "👾", "موسيقى"),
    Snd("funk", "إيقاع فانك", "🕺", "موسيقى"),
    Snd("jingle", "لحن قصير", "🎵", "موسيقى"),
    Snd("fanfare", "احتفال", "🎺", "موسيقى"),
    Snd("lullaby", "تهويدة", "🌙", "موسيقى"),
    Snd("disco", "ديسكو", "🪩", "موسيقى"),
    Snd("oriental", "لحن شرقي", "🪕", "موسيقى"),
    Snd("harp", "قيثارة", "🎶", "موسيقى"),
    Snd("drum", "طبلة", "🥁", "موسيقى"),
    Snd("coin", "عملة", "🪙", "موسيقى"),
    Snd("pop", "بوب", "🫧", "هزار"),
    Snd("boing", "بوينج", "🪀", "هزار"),
    Snd("bubble", "فقاعات", "🫧", "هزار"),
    Snd("zap", "زَب", "⚡", "هزار"),
)

object Player {
    fun playItem(ctx: Context, it: LibItem) { if (it.asset != null) playAsset(ctx, it.asset) else if (it.file != null) playFile(it.file.path) }

    private var mp: MediaPlayer? = null
    fun stop() { try { mp?.release() } catch (_: Exception) {}; mp = null }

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
