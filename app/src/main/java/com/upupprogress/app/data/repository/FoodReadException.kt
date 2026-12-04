package com.upupprogress.app.data.repository

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Resultado fallido de una única solicitud; los reintentos automáticos pertenecen al backend. */
class FoodReadException(
    val status: Int,
    val retryAfterMillis: Long? = null,
    val productNotFound: Boolean = false,
) : Exception() {
    val rateLimited: Boolean get() = status == 429
    val sessionInvalid: Boolean get() = status == 401 || status == 403
}

internal fun foodRetryAfterMillis(value: String?, now: Long = System.currentTimeMillis()): Long? {
    val header = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
    header.toLongOrNull()?.takeIf { it >= 0 }?.let {
        return it.coerceAtMost(Long.MAX_VALUE / 1000) * 1000
    }
    return runCatching {
        (ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME)
            .toInstant().toEpochMilli() - now).coerceAtLeast(0)
    }.getOrNull()
}
