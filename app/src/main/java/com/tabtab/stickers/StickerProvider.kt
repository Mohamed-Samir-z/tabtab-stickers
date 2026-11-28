package com.tabtab.stickers

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

class StickerProvider : ContentProvider() {
    private lateinit var matcher: UriMatcher

    override fun onCreate(): Boolean {
        val auth = context!!.packageName + ".stickercontentprovider"
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(auth, "metadata", 1)
            addURI(auth, "metadata/*", 2)
            addURI(auth, "stickers/*", 3)
            addURI(auth, "stickers_asset/*/*", 4)
        }
        return true
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? {
        val ctx = context ?: return null
        return when (matcher.match(uri)) {
            1, 2 -> {
                val c = MatrixCursor(arrayOf(
                    "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
                    "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email",
                    "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website",
                    "sticker_pack_license_agreement_website", "image_data_version",
                    "whatsapp_will_not_cache_stickers", "animated_sticker_pack"))
                val tray = Store.trayFile(ctx)
                if (tray != null) {
                    c.addRow(arrayOf<Any>(Store.PACK_ID, Store.PACK_NAME, Store.PUBLISHER, "tray.png",
                        "", "", "", "", "", "", Store.version(ctx).toString(), 0, 1))
                }
                c.setNotificationUri(ctx.contentResolver, uri)
                c
            }
            3 -> {
                val c = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"))
                Store.packStickers(ctx).forEach {
                    c.addRow(arrayOf<Any>(it.id + ".webp", it.emoji, if (it.label.isBlank()) "ستيكر متحرك" else it.label))
                }
                c.setNotificationUri(ctx.contentResolver, uri)
                c
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val ctx = context ?: return null
        if (matcher.match(uri) != 4) throw FileNotFoundException("Unknown URI: $uri")
        val seg = uri.pathSegments
        val name = seg[seg.size - 1]
        val file: File = if (name == "tray.png") {
            Store.trayFile(ctx) ?: throw FileNotFoundException("no tray")
        } else {
            if (name.contains('/') || name.contains("..")) throw FileNotFoundException(name)
            File(Store.dir(ctx), name)
        }
        if (!file.exists()) throw FileNotFoundException(name)
        return AssetFileDescriptor(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        1 -> "vnd.android.cursor.dir/vnd.${context!!.packageName}.stickercontentprovider.metadata"
        2 -> "vnd.android.cursor.item/vnd.${context!!.packageName}.stickercontentprovider.metadata"
        3 -> "vnd.android.cursor.dir/vnd.${context!!.packageName}.stickercontentprovider.stickers"
        4 -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
        else -> throw IllegalArgumentException("Unknown URI: $uri")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = throw UnsupportedOperationException()
}
