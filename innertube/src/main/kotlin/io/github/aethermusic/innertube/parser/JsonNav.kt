package io.github.aethermusic.innertube.parser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal object JsonNav {
    fun JsonElement?.obj(): JsonObject? = this as? JsonObject

    fun JsonElement?.arr(): JsonArray? = this as? JsonArray

    fun JsonElement?.str(): String? = runCatching {
        this?.jsonPrimitive?.takeIf { it.isString }?.content
    }.getOrNull()

    fun JsonElement?.strAny(): String? = runCatching {
        this?.jsonPrimitive?.content
    }.getOrNull()

    fun JsonElement?.int(): Int? = runCatching {
        this?.jsonPrimitive?.intOrNull ?: this?.jsonPrimitive?.content?.toIntOrNull()
    }.getOrNull()

    fun JsonElement?.long(): Long? = runCatching {
        this?.jsonPrimitive?.content?.toLongOrNull()
    }.getOrNull()

    fun JsonElement?.double(): Double? = runCatching {
        this?.jsonPrimitive?.content?.toDoubleOrNull()
    }.getOrNull()

    fun JsonObject?.path(vararg keys: String): JsonElement? {
        var current: JsonElement? = this
        for (key in keys) {
            current = current.obj()?.get(key) ?: return null
        }
        return current
    }

    fun JsonObject?.runsText(vararg keys: String): String? {
        val runs = path(*keys, "runs").arr() ?: return null
        val joined = runs.mapNotNull { it.obj()?.get("text").str() }.joinToString("")
        return joined.ifBlank { null }
    }

    fun JsonObject?.simpleText(vararg keys: String): String? {
        return path(*keys, "simpleText").str() ?: runsText(*keys)
    }

    fun parseDurationToMs(text: String?): Long? {
        if (text.isNullOrBlank() || !text.contains(':')) return null
        val parts = text.trim().split(':').mapNotNull { it.toLongOrNull() }
        if (parts.size < 2 || parts.size > 3) return null
        var seconds = 0L
        for (part in parts) {
            seconds = seconds * 60L + part
        }
        return seconds * 1000L
    }
}

object ThumbnailHelper {
    private val sizeRegex = Regex("""=w\d+-h\d+[^?]*$""")

    fun pickBestUrl(thumbnailsArray: JsonArray?): String? {
        if (thumbnailsArray.isNullOrEmpty()) return null
        val objects = thumbnailsArray.mapNotNull { it as? JsonObject }
        if (objects.isEmpty()) return null
        val hasDimensions = objects.any { obj ->
            val w = obj["width"]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() } ?: 0
            val h = obj["height"]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() } ?: 0
            w * h > 0
        }
        val best = if (hasDimensions) {
            objects.maxByOrNull { obj ->
                val w = obj["width"]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() } ?: 0
                val h = obj["height"]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() } ?: 0
                w * h
            }
        } else {
            objects.lastOrNull()
        } ?: return null

        val rawUrl = best["url"]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return upgradeResolution(normalizeUrl(rawUrl))
    }

    fun normalizeUrl(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> trimmed
        }
    }

    fun videoFallbackUrl(videoId: String): String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

    fun upgradeResolution(url: String, size: Int = 544): String {
        return if (sizeRegex.containsMatchIn(url)) {
            url.replace(sizeRegex, "=w$size-h$size-l90-rj")
        } else {
            url
        }
    }
}
