package com.leemcut.app.assets

import android.content.Context
import com.leemcut.app.data.FilterPreset
import com.leemcut.app.data.TransitionType
import com.leemcut.app.data.VideoEffectType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Exposes recipes the user downloaded from the website so they can be used directly
 * inside the editor tool panels (filters, effects, transitions and music). This is what
 * makes a downloaded item "ready to use" with no further steps for the user.
 */
class DownloadedAssets(context: Context) {

    private val cache = RemoteAssetCache(context)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun field(id: String, key: String): String? = runCatching {
        val text = cache.readText(id) ?: return@runCatching null
        json.parseToJsonElement(text).jsonObject[key]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    fun filters(): List<FilterPreset> = cache.cachedIds("flt_").mapNotNull { id ->
        field(id, "preset")?.let { name -> FilterPreset.entries.firstOrNull { it.name.equals(name, true) } }
    }.distinct()

    fun effects(): List<VideoEffectType> = cache.cachedIds("eff_").mapNotNull { id ->
        field(id, "effect")?.let { name -> VideoEffectType.entries.firstOrNull { it.name.equals(name, true) } }
    }.distinct()

    fun transitions(): List<TransitionType> = cache.cachedIds("trn_").mapNotNull { id ->
        field(id, "transition")?.let { name -> TransitionType.entries.firstOrNull { it.name.equals(name, true) } }
    }.distinct()

    fun musicNames(): List<String> = cache.cachedIds("mus_").map {
        it.removePrefix("mus_").replace('_', ' ').replaceFirstChar { c -> c.uppercase() }
    }

    fun hasAnyDownload(): Boolean =
        cache.cachedIds("tpl_").isNotEmpty() || cache.cachedIds("flt_").isNotEmpty() ||
            cache.cachedIds("eff_").isNotEmpty() || cache.cachedIds("trn_").isNotEmpty() ||
            cache.cachedIds("mus_").isNotEmpty() || cache.cachedIds("stk_").isNotEmpty()
}
