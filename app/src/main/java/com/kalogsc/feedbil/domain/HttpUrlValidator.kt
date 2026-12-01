package com.kalogsc.feedbil.domain

import java.net.URI

/**
 * Returns [value] only when it is an absolute http(s) URL with a host, or
 * `null` otherwise. Feed content is untrusted: this is the single gate used
 * before a URL is opened or rendered as an image or link. [resolve] and
 * [resolveImage] expand relative references before applying the same gate.
 */
object HttpUrlValidator {

    fun sanitize(value: String?): String? {
        val candidate = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase()
            if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrEmpty()) {
                candidate
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns an absolute HTTP(S) URL, resolving [value] against [baseUrl] when
     * the value is relative. The base must itself be a valid absolute HTTP(S)
     * URL; the resolved result is validated again. Absolute values keep their
     * existing [sanitize] behavior and do not require a base.
     */
    fun resolve(value: String?, baseUrl: String?): String? {
        val candidate = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        sanitize(candidate)?.let { return it }
        val safeBase = sanitize(baseUrl) ?: return null
        return try {
            sanitize(URI(safeBase).resolve(candidate).toString())
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Resolves an image source like [resolve], then rejects relative
     * placeholders that point at the article itself or a directory instead of
     * an image resource. Absolute URLs keep their existing [sanitize] behavior.
     */
    fun resolveImage(value: String?, baseUrl: String?): String? {
        val candidate = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        sanitize(candidate)?.let { return it }
        if (candidate.startsWith('#') || candidate.startsWith('?')) return null
        val resolved = resolve(candidate, baseUrl) ?: return null
        return try {
            val path = URI(resolved).path.orEmpty()
            resolved.takeIf { path.isNotEmpty() && !path.endsWith('/') }
        } catch (_: Exception) {
            null
        }
    }
}
