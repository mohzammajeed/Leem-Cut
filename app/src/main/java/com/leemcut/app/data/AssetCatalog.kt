package com.leemcut.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Online templates & assets system.
 *
 * The app only ever knows ONE link: [AssetCatalogRepository.BOOTSTRAP_CONFIG_URL].
 * Everything else (catalog location, item list, thumbnails, downloads) is controlled
 * from the website, so new items appear in the app automatically without an app update.
 */
@Serializable
data class AssetConfig(
    val schema: Int = 1,
    val app: String = "leemcut",
    val catalogUrl: String = "",
    val supportUrl: String = "",
    val minAppVersion: Int = 1
)

@Serializable
data class AssetCatalogItem(
    val id: String,
    val type: String,
    val name: String,
    @SerialName("name_ur") val nameUr: String = "",
    val thumb: String = "",
    val download: String = "",
    val size: Int = 0,
    val version: Int = 1,
    val category: String = ""
)

@Serializable
data class AssetCatalog(
    val schema: Int = 1,
    val app: String = "leemcut",
    val updatedAt: String = "",
    val baseUrl: String = "",
    val items: List<AssetCatalogItem> = emptyList()
)

/** Recipe stored by template/filter/effect/transition/text_style downloads on the website. */
@Serializable
data class AssetRecipe(
    val schema: Int = 1,
    val kind: String = "",
    val filter: String = "NONE",
    val effect: String = "NONE",
    val speedCurve: String = "NORMAL",
    val transition: String = "NONE",
    val preset: String = "",
    val clipCount: Int = 5,
    val durationSec: Int = 15,
    val aspectRatio: String = "RATIO_9_16",
    val accentColorHex: Long = 0xFF0F766E,
    val colorHex: Long = 0xFFFFFFFF,
    val sizeSp: Int = 30,
    val intensity: Float = 0.8f
)

/** Human labels for each asset type, in catalogue display order. */
object AssetTypes {
    val order = listOf(
        "template", "text_style", "overlay", "sticker",
        "filter", "effect", "transition", "font", "music"
    )

    fun label(type: String): String = when (type) {
        "template" -> "Templates"
        "text_style" -> "Text Styles"
        "overlay" -> "Overlays"
        "sticker" -> "Stickers"
        "filter" -> "Filters"
        "effect" -> "Effects"
        "transition" -> "Transitions"
        "font" -> "Fonts"
        "music" -> "Music"
        else -> type.replaceFirstChar { it.uppercase() }
    }
}

class AssetCatalogRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val root: File
        get() = File(context.filesDir, "asset_catalog").apply { mkdirs() }

    private val configFile: File get() = File(root, "config.json")
    private val catalogFile: File get() = File(root, "catalog.json")

    /** Last known catalog (works with no internet). */
    fun cachedCatalog(): AssetCatalog? = runCatching {
        catalogFile.takeIf { it.exists() }?.let { json.decodeFromString<AssetCatalog>(it.readText()) }
    }.getOrNull()

    fun cachedSupportUrl(): String? = runCatching {
        configFile.takeIf { it.exists() }
            ?.let { json.decodeFromString<AssetConfig>(it.readText()).supportUrl }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /**
     * Fetch config.json from the website, then the catalog it points to.
     * Falls back to the cached copy when offline so previously seen items keep showing.
     */
    suspend fun refresh(): Result<AssetCatalog> = withContext(Dispatchers.IO) {
        runCatching {
            val configText = httpGet(BOOTSTRAP_CONFIG_URL)
                ?: configFile.takeIf { it.exists() }?.readText()
                ?: error("No connection and no cached config")
            configFile.writeText(configText)
            val config = json.decodeFromString<AssetConfig>(configText)
            val catalogUrl = config.catalogUrl.ifBlank { error("catalogUrl missing in config.json") }

            val catalogText = httpGet(catalogUrl)
                ?: catalogFile.takeIf { it.exists() }?.readText()
                ?: error("Catalog unavailable offline")
            catalogFile.writeText(catalogText)

            val base = catalogUrl.substringBeforeLast('/')
            val parsed = json.decodeFromString<AssetCatalog>(catalogText)
            parsed.copy(
                baseUrl = parsed.baseUrl.ifBlank { base },
                items = parsed.items.map {
                    it.copy(thumb = resolve(base, it.thumb), download = resolve(base, it.download))
                }
            )
        }
    }

    fun decodeRecipe(file: File): AssetRecipe? =
        runCatching { json.decodeFromString<AssetRecipe>(file.readText()) }.getOrNull()

    private fun resolve(base: String, url: String): String = when {
        url.isBlank() -> ""
        url.startsWith("http://") || url.startsWith("https://") -> url
        else -> "$base/$url"
    }

    private fun httpGet(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
        }
        val text = conn.inputStream.use { String(it.readBytes(), Charsets.UTF_8) }
        conn.disconnect()
        text
    }.getOrNull()

    companion object {
        /**
         * The single bootstrap link that lives in the app. Point this at your website's
         * config.json; change catalogUrl / items on the website to update the app remotely.
         */
        const val BOOTSTRAP_CONFIG_URL = "https://leemcut.vercel.app/config.json"
    }
}

/** Turn a downloaded template recipe into a usable in-app [TemplateItem]. */
fun AssetRecipe.toTemplateItem(item: AssetCatalogItem, fallbackName: String): TemplateItem {
    val filterPreset = FilterPreset.entries.firstOrNull { it.name.equals(filter, true) } ?: FilterPreset.NONE
    val effectType = VideoEffectType.entries.firstOrNull { it.name.equals(effect, true) } ?: VideoEffectType.NONE
    val curve = SpeedCurvePreset.entries.firstOrNull { it.name.equals(speedCurve, true) } ?: SpeedCurvePreset.NORMAL
    val ratio = AspectRatioPreset.entries.firstOrNull { it.name.equals(aspectRatio, true) } ?: AspectRatioPreset.RATIO_9_16
    return TemplateItem(
        id = item.id,
        title = item.name.ifBlank { fallbackName },
        category = item.category.ifBlank { "Online" },
        durationSec = durationSec.coerceIn(5, 120),
        aspectRatio = ratio,
        accentColorHex = accentColorHex,
        clipCount = clipCount.coerceIn(1, 30),
        isTrending = false,
        filter = filterPreset,
        effect = effectType,
        speedCurve = curve,
        description = item.nameUr.ifBlank { item.name },
        downloadableSizeKb = item.size
    )
}
