package io.github.aethermusic.innertube.client

import java.security.MessageDigest

/**
 * Computes InnerTube SAPISIDHASH authorization headers from a browser cookie string.
 */
object AuthHelper {
    private val sapisidKeys = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")
    private val sessionIdKeys = listOf("SID", "__Secure-3PSID", "__Secure-1PSID")

    fun parseCookieMap(cookieHeader: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        cookieHeader.split(';').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).trim()
                val value = part.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    result[key] = value
                }
            }
        }
        return result
    }

    fun extractSapiSid(cookieHeader: String): String? {
        val map = parseCookieMap(cookieHeader)
        return sapisidKeys.firstNotNullOfOrNull { key -> map[key]?.takeIf { it.isNotBlank() } }
    }

    fun hasRequiredAuthCookies(cookieHeader: String): Boolean {
        return !extractSapiSid(cookieHeader).isNullOrBlank()
    }

    /**
     * Stricter check used during WebView auto-capture to avoid grabbing incomplete
     * intermediate cookies before the full session cookie set finishes syncing.
     */
    fun hasCompleteSessionCookies(cookieHeader: String): Boolean {
        val map = parseCookieMap(cookieHeader)
        val hasApiSid = sapisidKeys.any { !map[it].isNullOrBlank() }
        val hasSessionSid = sessionIdKeys.any { !map[it].isNullOrBlank() }
        return hasApiSid && hasSessionSid
    }

    fun computeSapiSidHash(
        cookieHeader: String,
        origin: String,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
    ): String? {
        val map = parseCookieMap(cookieHeader)
        val sapisid = map["SAPISID"] ?: map["__Secure-3PAPISID"] ?: map["__Secure-1PAPISID"]
            ?: return null
        val parts = mutableListOf<String>()
        parts += "SAPISIDHASH ${timestampSec}_${sha1Hex("$timestampSec $sapisid $origin")}"
        map["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }?.let { sid1p ->
            parts += "SAPISID1PHASH ${timestampSec}_${sha1Hex("$timestampSec $sid1p $origin")}"
        }
        map["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }?.let { sid3p ->
            parts += "SAPISID3PHASH ${timestampSec}_${sha1Hex("$timestampSec $sid3p $origin")}"
        }
        return parts.joinToString(" ")
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
