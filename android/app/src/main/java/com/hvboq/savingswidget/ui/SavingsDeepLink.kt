package com.hvboq.savingswidget.ui

import com.hvboq.savingswidget.model.Savings
import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

internal sealed interface SavingsDeepLink {
    data object Add : SavingsDeepLink
    data class Edit(val savingsId: String) : SavingsDeepLink
    data object Portfolio : SavingsDeepLink
}

internal data class DeepLinkRequest(
    val id: String,
    val rawUri: String,
    val link: SavingsDeepLink,
)

internal sealed interface DeepLinkResolution {
    data object Defer : DeepLinkResolution
    data object Ignore : DeepLinkResolution
    data object OpenAdd : DeepLinkResolution
    data class OpenEdit(val savingsId: String) : DeepLinkResolution
    data object OpenPortfolio : DeepLinkResolution
}

internal fun createDeepLinkRequest(
    rawUri: String?,
    id: String = UUID.randomUUID().toString(),
): DeepLinkRequest? {
    val uriText = rawUri ?: return null
    val parsed = parseSavingsDeepLink(uriText) ?: return null
    return DeepLinkRequest(id = id, rawUri = uriText, link = parsed)
}

/**
 * 위젯 탭 딥링크 URI를 순수 JVM 규칙으로 파싱한다.
 *
 * 지원 계약:
 * - `savingswidget://add`
 * - `savingswidget://savings/<percent-encoded-id>`
 * - `savingswidget://portfolio`
 */
internal fun parseSavingsDeepLink(rawUri: String?): SavingsDeepLink? {
    if (rawUri.isNullOrBlank()) return null
    val uri = runCatching { URI(rawUri) }.getOrNull() ?: return null
    if (!uri.scheme.equals("savingswidget", ignoreCase = true)) return null
    if (uri.isOpaque) return null
    if (uri.rawUserInfo != null || uri.port != -1 || uri.rawQuery != null || uri.rawFragment != null) return null

    val host = uri.host ?: return null
    if (uri.rawAuthority != host) return null
    val rawPath = uri.rawPath.orEmpty()

    return when (host.lowercase(Locale.ROOT)) {
        "add" -> if (rawPath.isEmpty()) SavingsDeepLink.Add else null
        "portfolio" -> if (rawPath.isEmpty()) SavingsDeepLink.Portfolio else null
        "savings" -> {
            if (!rawPath.startsWith("/")) return null
            val segment = rawPath.substring(1)
            if (segment.isEmpty() || '/' in segment) return null
            val decoded = decodePercentEncodedUtf8(segment) ?: return null
            if (decoded.isEmpty()) null else SavingsDeepLink.Edit(decoded)
        }
        else -> null
    }
}

internal fun resolveDeepLink(link: SavingsDeepLink, items: List<Savings>?): DeepLinkResolution = when (link) {
    SavingsDeepLink.Add -> DeepLinkResolution.OpenAdd
    SavingsDeepLink.Portfolio -> DeepLinkResolution.OpenPortfolio
    is SavingsDeepLink.Edit -> when {
        items == null -> DeepLinkResolution.Defer
        items.any { it.id == link.savingsId } -> DeepLinkResolution.OpenEdit(link.savingsId)
        else -> DeepLinkResolution.Ignore
    }
}

/** RFC 3986 경로 세그먼트 퍼센트 디코딩 (`+`는 그대로 유지, 잘못된 UTF-8/16진수는 거부). */
private fun decodePercentEncodedUtf8(segment: String): String? {
    val bytes = ByteArrayOutputStream(segment.length)
    var i = 0
    while (i < segment.length) {
        val ch = segment[i]
        if (ch == '%') {
            if (i + 2 >= segment.length) return null
            val hi = hexDigit(segment[i + 1])
            val lo = hexDigit(segment[i + 2])
            if (hi < 0 || lo < 0) return null
            bytes.write((hi shl 4) or lo)
            i += 3
        } else {
            val encoded = ch.toString().toByteArray(StandardCharsets.UTF_8)
            bytes.write(encoded)
            i += 1
        }
    }
    val decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    return runCatching { decoder.decode(ByteBuffer.wrap(bytes.toByteArray())).toString() }.getOrNull()
}

private fun hexDigit(c: Char): Int = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> -1
}
