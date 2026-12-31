package com.leemcut.app.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.leemcut.app.data.RemoteAssetItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * On-demand asset downloader & disk cache so heavy packs (music, stickers, fonts,
 * effects, templates) are NEVER bundled into the APK. Everything downloaded here keeps
 * working offline afterwards, and can be deleted to free space.
 */
class RemoteAssetCache(private val context: Context) {

    private val cacheRoot: File
        get() = File(context.cacheDir, "leemcut_assets").apply { mkdirs() }

    fun getCachedFile(assetId: String): File? {
        val f = File(cacheRoot, assetId)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun isCached(assetId: String): Boolean = getCachedFile(assetId) != null

    fun getTotalCacheSizeKb(): Long {
        return (cacheRoot.walkTopDown().filter { it.isFile }.sumOf { it.length() }) / 1024L
    }

    fun clearCache() {
        cacheRoot.deleteRecursively()
        cacheRoot.mkdirs()
    }

    /**
     * Remove a single downloaded item (and any partial file) to free space.
     * The small cached thumbnail is intentionally kept so the item still shows in the
     * library (with its image) even when the user is offline.
     */
    fun delete(assetId: String) {
        File(cacheRoot, assetId).takeIf { it.exists() }?.delete()
        File(cacheRoot, "$assetId.part").takeIf { it.exists() }?.delete()
    }

    /** Ids currently present in the cache that start with [prefix]. */
    fun cachedIds(prefix: String): List<String> =
        cacheRoot.listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) && !it.name.endsWith(".part") }
            ?.map { it.name }
            ?: emptyList()

    fun readText(assetId: String): String? =
        getCachedFile(assetId)?.let { runCatching { it.readText() }.getOrNull() }

    suspend fun downloadIfNeeded(item: RemoteAssetItem): Result<File> =
        downloadWithProgress(item.id, item.downloadUrl)

    /**
     * Download [url] into the cache under [key], reporting 0f..1f progress.
     * Already-downloaded files are returned immediately (offline friendly).
     */
    suspend fun downloadWithProgress(
        key: String,
        url: String,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        getCachedFile(key)?.let { return@withContext Result.success(it) }
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 25000
            }
            conn.connect()
            val total = conn.contentLengthLong
            val target = File(cacheRoot, key)
            val tmp = File(cacheRoot, "$key.part")
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var readTotal = 0L
                    var read = input.read(buffer)
                    while (read > 0) {
                        output.write(buffer, 0, read)
                        readTotal += read
                        if (total > 0L) onProgress((readTotal.toFloat() / total).coerceIn(0f, 1f))
                        read = input.read(buffer)
                    }
                }
            }
            conn.disconnect()
            if (tmp.length() <= 0L) error("Downloaded file is empty")
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            onProgress(1f)
            target
        }
    }

    /** Download (and cache) a thumbnail image and decode it. */
    suspend fun loadBitmap(key: String, url: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = getCachedFile(key) ?: downloadWithProgress(key, url).getOrNull() ?: return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    companion object {
        val starterStickers = listOf(
            "🔥", "✨", "❤️", "😂", "🎉", "🎬", "⭐", "💯",
            "🎵", "💥", "👑", "🚀", "💎", "🌈", "😎", "🙌",
            "📍", "⚡", "🎯", "🦋", "🌙", "☀️", "📸", "🏆"
        )

        val starterAudioLibrary = listOf(
            RemoteAssetItem("aud_lofi_chill", "Midnight Lo-Fi Beat", "Lo-Fi", 820, "https://leemcut.vercel.app/assets/audio/lofi_chill.mp3", "🎧"),
            RemoteAssetItem("aud_cinematic", "Epic Horizon", "Cinematic", 1240, "https://leemcut.vercel.app/assets/audio/epic_horizon.mp3", "🎻"),
            RemoteAssetItem("aud_phonk", "Bass Boosted Drift", "Trending", 950, "https://leemcut.vercel.app/assets/audio/drift_beat.mp3", "🔊"),
            RemoteAssetItem("aud_acoustic", "Warm Sunset Guitar", "Vlog", 760, "https://leemcut.vercel.app/assets/audio/sunset_guitar.mp3", "🎸"),
            RemoteAssetItem("aud_whoosh", "Transition Whoosh SFX", "SFX", 95, "https://leemcut.vercel.app/assets/audio/whoosh.mp3", "💨"),
            RemoteAssetItem("aud_pop", "Clean Pop SFX", "SFX", 48, "https://leemcut.vercel.app/assets/audio/pop.mp3", "🫧")
        )
    }
}
