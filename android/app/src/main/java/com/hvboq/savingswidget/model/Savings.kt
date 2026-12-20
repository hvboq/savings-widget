package com.hvboq.savingswidget.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.UUID

internal const val MAX_SAVINGS_ID_UTF8_BYTES = 128

internal fun isDisallowedControlOrBidiCodePoint(codePoint: Int): Boolean =
    codePoint < 0x20 ||
        codePoint in 0x7F..0x9F ||
        codePoint == 0x061C ||
        codePoint == 0x200E ||
        codePoint == 0x200F ||
        codePoint in 0x2028..0x202E ||
        codePoint in 0x2066..0x2069

internal fun stripControlAndBidiChars(text: String): String {
    val builder = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (Character.isHighSurrogate(ch)) {
            if (i + 1 < text.length && Character.isLowSurrogate(text[i + 1])) {
                val cp = Character.toCodePoint(ch, text[i + 1])
                if (!isDisallowedControlOrBidiCodePoint(cp)) {
                    builder.append(ch).append(text[i + 1])
                }
                i += 2
            } else {
                i += 1
            }
        } else if (Character.isLowSurrogate(ch)) {
            i += 1
        } else {
            if (!isDisallowedControlOrBidiCodePoint(ch.code)) {
                builder.append(ch)
            }
            i += 1
        }
    }
    return builder.toString()
}

internal fun sanitizeDisplayText(text: String): String =
    stripControlAndBidiChars(text).trim { it.isWhitespace() || Character.isSpaceChar(it) }

/** 멀티바이트 문자·서로게이트 페어를 깨지 않고 최대 [maxBytes] UTF-8 바이트까지만 유지한다. */
internal fun truncateUtf8Bytes(raw: String, maxBytes: Int): String {
    if (maxBytes <= 0 || raw.isEmpty()) return ""
    var usedBytes = 0
    var index = 0
    val length = raw.length
    var hasLoneSurrogate = false
    while (index < length) {
        val ch = raw[index]
        if (Character.isHighSurrogate(ch)) {
            if (index + 1 < length && Character.isLowSurrogate(raw[index + 1])) {
                if (usedBytes + 4 > maxBytes) break
                usedBytes += 4
                index += 2
            } else {
                hasLoneSurrogate = true
                break
            }
        } else if (Character.isLowSurrogate(ch)) {
            hasLoneSurrogate = true
            break
        } else {
            val byteCount = when {
                ch.code <= 0x7F -> 1
                ch.code <= 0x7FF -> 2
                else -> 3
            }
            if (usedBytes + byteCount > maxBytes) break
            usedBytes += byteCount
            index += 1
        }
    }
    if (!hasLoneSurrogate) {
        return if (index == length) raw else raw.substring(0, index)
    }
    val builder = StringBuilder(index)
    builder.append(raw, 0, index)
    while (index < length) {
        val ch = raw[index]
        if (Character.isHighSurrogate(ch)) {
            if (index + 1 < length && Character.isLowSurrogate(raw[index + 1])) {
                if (usedBytes + 4 > maxBytes) break
                usedBytes += 4
                builder.append(ch).append(raw[index + 1])
                index += 2
            } else {
                index += 1
            }
        } else if (Character.isLowSurrogate(ch)) {
            index += 1
        } else {
            val byteCount = when {
                ch.code <= 0x7F -> 1
                ch.code <= 0x7FF -> 2
                else -> 3
            }
            if (usedBytes + byteCount > maxBytes) break
            usedBytes += byteCount
            builder.append(ch)
            index += 1
        }
    }
    return builder.toString()
}

internal fun containsDisallowedControlOrBidiOrLoneSurrogate(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (Character.isHighSurrogate(ch)) {
            if (i + 1 >= text.length || !Character.isLowSurrogate(text[i + 1])) return true
            val cp = Character.toCodePoint(ch, text[i + 1])
            if (isDisallowedControlOrBidiCodePoint(cp)) return true
            i += 2
        } else if (Character.isLowSurrogate(ch)) {
            return true
        } else {
            if (isDisallowedControlOrBidiCodePoint(ch.code)) return true
            i += 1
        }
    }
    return false
}

internal fun isValidSavingsId(id: String): Boolean =
    id.isNotEmpty() &&
        id.toByteArray(StandardCharsets.UTF_8).size <= MAX_SAVINGS_ID_UTF8_BYTES &&
        !containsDisallowedControlOrBidiOrLoneSurrogate(id)

@Serializable
enum class SavingsType(val title: String, val shortTitle: String) {
    @SerialName("regular")
    REGULAR_INSTALLMENT("정기적금", "정기적금"),

    @SerialName("free")
    FREE_INSTALLMENT("자유적금", "자유적금"),

    @SerialName("deposit")
    FIXED_DEPOSIT("정기예금", "정기예금"),

    @SerialName("housing")
    HOUSING_SUBSCRIPTION("주택청약", "주택청약"),

    @SerialName("youth")
    YOUTH_POLICY("청년·정책적금", "청년·정책"),
}

@Serializable
enum class FreeDepositMode(val title: String) {
    @SerialName("direct")
    DIRECT("직접 입력"),

    @SerialName("scheduled")
    SCHEDULED("정기적금 방식"),
}

@Serializable
enum class TaxType(
    val shortTitle: String,
    val title: String,
    val effectiveTaxRate: Double,
    val isSkipped: Boolean,
) {
    @SerialName("standard")
    STANDARD("일반", "일반과세 (15.4%)", SavingsCalculator.INTEREST_TAX_RATE, false),

    @SerialName("preferential")
    PREFERENTIAL("세금우대", "세금우대 (9.5%)", SavingsCalculator.PREFERENTIAL_TAX_RATE, false),

    @SerialName("exempt")
    TAX_EXEMPT("비과세", "비과세 (0%)", 0.0, false),

    @SerialName("skipped")
    SKIPPED("스킵", "선택 안 함", 0.0, true),
}

/**
 * 예·적금 한 건.
 *
 * [currentAmount]는 [currentAmountDate] 기준 잔액이다. 자동 월 납입 유형([usesAutoMonthlyAccrual])은
 * 이후 납입일(시작일과 같은 날짜)마다 [monthlyAmount]만큼 자동으로 더해서 보여준다.
 */
@Serializable
data class Savings(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    @Serializable(with = LocalDateSerializer::class)
    val startDate: LocalDate,
    @Serializable(with = LocalDateSerializer::class)
    val maturityDate: LocalDate,
    val currentAmount: Long,
    @Serializable(with = LocalDateSerializer::class)
    val currentAmountDate: LocalDate,
    val monthlyAmount: Long,
    val finalAmount: Long,
    val interestRate: Double,
    val type: SavingsType = SavingsType.REGULAR_INSTALLMENT,
    val freeDepositMode: FreeDepositMode = FreeDepositMode.DIRECT,
    val taxType: TaxType = TaxType.STANDARD,
    val hasMaturity: Boolean = true,
    val monthlyBenefit: Long = 0L,
) {
    val isOpenEnded: Boolean
        get() = type == SavingsType.HOUSING_SUBSCRIPTION && !hasMaturity

    val usesAutoMonthlyAccrual: Boolean
        get() = when (type) {
            SavingsType.FIXED_DEPOSIT -> false
            SavingsType.FREE_INSTALLMENT -> freeDepositMode == FreeDepositMode.SCHEDULED
            SavingsType.REGULAR_INSTALLMENT,
            SavingsType.HOUSING_SUBSCRIPTION,
            SavingsType.YOUTH_POLICY,
            -> true
        }
}

internal fun Savings.hasValidMonetaryAmounts(): Boolean =
    currentAmount >= 0L &&
        monthlyAmount >= 0L &&
        finalAmount >= 0L &&
        monthlyBenefit >= 0L

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.hvboq.savingswidget.LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object SavingsJson {
    internal const val MAX_SAVINGS_ITEMS = 1_000
    internal const val MAX_JSON_UTF8_BYTES = 1_048_576
    internal const val MAX_JSON_NESTING_DEPTH = 16

    // 알 수 없는 유형·과세안 값(상위 버전 데이터)은 기본값으로 읽어 목록 전체가 버려지지 않게 한다.
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val listSerializer = ListSerializer(Savings.serializer())

    private fun isJsonWhitespace(c: Char): Boolean = c == ' ' || c == '\t' || c == '\r' || c == '\n'

    /** 파싱 전에 JSON 중첩 깊이, 최상위 배열, 괄호 정합성 및 각 적금 객체 내 중복 키를 선형 스캔으로 검증한다. */
    internal fun validateJsonStructure(raw: String, maxDepth: Int = MAX_JSON_NESTING_DEPTH): Boolean {
        var i = 0
        val n = raw.length
        while (i < n && isJsonWhitespace(raw[i])) i++
        if (i >= n || raw[i] != '[') return false

        val isObjectAtDepth = BooleanArray(maxDepth + 1)
        var depth = 0
        var finished = false
        var inDepth2Object = false
        var expectingKey = false
        val seenKeys = HashSet<String>()

        while (i < n) {
            val c = raw[i]
            if (finished) {
                if (!isJsonWhitespace(c)) return false
                i++
                continue
            }
            when (c) {
                '"' -> {
                    val readKey = inDepth2Object && depth == 2 && expectingKey
                    val keyBuilder = if (readKey) StringBuilder() else null
                    i++
                    var closed = false
                    while (i < n) {
                        val ch = raw[i]
                        if (ch == '\\') {
                            i++
                            if (i >= n) return false
                            when (val esc = raw[i]) {
                                'u' -> {
                                    if (i + 4 >= n) return false
                                    val u1 = parseHex4(raw, i + 1)
                                    if (u1 < 0) return false
                                    i += 5
                                    if (u1 in 0xD800..0xDBFF) {
                                        if (i + 5 >= n || raw[i] != '\\' || raw[i + 1] != 'u') return false
                                        val u2 = parseHex4(raw, i + 2)
                                        if (u2 !in 0xDC00..0xDFFF) return false
                                        keyBuilder?.append(u1.toChar())?.append(u2.toChar())
                                        i += 6
                                    } else if (u1 in 0xDC00..0xDFFF) {
                                        return false
                                    } else {
                                        keyBuilder?.append(u1.toChar())
                                    }
                                }
                                '"', '\\', '/', 'b', 'f', 'n', 'r', 't' -> {
                                    keyBuilder?.append(
                                        when (esc) {
                                            '"' -> '"'
                                            '\\' -> '\\'
                                            '/' -> '/'
                                            'b' -> '\b'
                                            'f' -> '\u000C'
                                            'n' -> '\n'
                                            'r' -> '\r'
                                            else -> '\t'
                                        },
                                    )
                                    i++
                                }
                                else -> return false
                            }
                        } else if (ch == '"') {
                            closed = true
                            i++
                            break
                        } else if (ch.code < 0x20) {
                            return false
                        } else if (Character.isHighSurrogate(ch)) {
                            if (i + 1 >= n || !Character.isLowSurrogate(raw[i + 1])) return false
                            keyBuilder?.append(ch)?.append(raw[i + 1])
                            i += 2
                        } else if (Character.isLowSurrogate(ch)) {
                            return false
                        } else {
                            keyBuilder?.append(ch)
                            i++
                        }
                    }
                    if (!closed) return false
                    if (readKey) {
                        if (!seenKeys.add(keyBuilder!!.toString())) return false
                        expectingKey = false
                    }
                }
                '{', '[' -> {
                    depth++
                    if (depth > maxDepth) return false
                    val isObject = c == '{'
                    isObjectAtDepth[depth] = isObject
                    if (depth == 2 && isObject) {
                        inDepth2Object = true
                        expectingKey = true
                        seenKeys.clear()
                    }
                    i++
                }
                '}', ']' -> {
                    if (depth == 0 || isObjectAtDepth[depth] != (c == '}')) return false
                    if (depth == 2 && c == '}') {
                        inDepth2Object = false
                        expectingKey = false
                        seenKeys.clear()
                    }
                    depth--
                    if (depth == 0) finished = true
                    i++
                }
                ',' -> {
                    if (inDepth2Object && depth == 2) {
                        expectingKey = true
                    }
                    i++
                }
                else -> i++
            }
        }
        return finished && depth == 0
    }

    private fun parseHex4(raw: String, start: Int): Int {
        var acc = 0
        for (offset in 0 until 4) {
            val d = when (val c = raw[start + offset]) {
                in '0'..'9' -> c - '0'
                in 'a'..'f' -> c - 'a' + 10
                in 'A'..'F' -> c - 'A' + 10
                else -> return -1
            }
            acc = (acc shl 4) or d
        }
        return acc
    }

    fun encode(items: List<Savings>): String {
        require(items.size <= MAX_SAVINGS_ITEMS) { "Too many savings items" }
        require(
            items.all {
                it.interestRate.isFinite() &&
                    it.interestRate >= 0.0 &&
                    it.hasValidMonetaryAmounts() &&
                    isValidSavingsId(it.id)
            },
        ) {
            "Invalid savings item for encoding"
        }
        require(items.distinctBy { it.id }.size == items.size) { "Duplicate savings id" }
        val sanitized = items.map { item ->
            val cleanName = stripControlAndBidiChars(item.name)
            if (cleanName == item.name) item else item.copy(name = cleanName)
        }
        val encoded = json.encodeToString(listSerializer, sanitized)
        require(encoded.toByteArray(StandardCharsets.UTF_8).size <= MAX_JSON_UTF8_BYTES) {
            "Encoded savings payload exceeds size limit"
        }
        return encoded
    }

    fun decode(raw: String?): List<Savings> = decodeOrNull(raw) ?: emptyList()

    /** 저장값이 없거나 비어 있으면 빈 목록, 읽을 수 없으면 null을 돌려준다. */
    fun decodeOrNull(raw: String?): List<Savings>? {
        if (raw == null || raw.all(::isJsonWhitespace)) return emptyList()
        if (raw.toByteArray(StandardCharsets.UTF_8).size > MAX_JSON_UTF8_BYTES) return null
        if (!validateJsonStructure(raw)) return null
        val decoded = runCatching {
            json.parseToJsonElement(raw).jsonArray.map { element ->
                val obj = element.jsonObject
                val id = obj["id"]
                json.decodeFromJsonElement(Savings.serializer(), obj) to (id != null && id != JsonNull)
            }
        }.getOrNull() ?: return null
        if (decoded.size > MAX_SAVINGS_ITEMS) return null
        val explicit = decoded.filter { it.second }.map { it.first.id }
        val usedIds = explicit.toMutableSet()
        if (usedIds.size != explicit.size) return null
        // 첫 저장에서 ID가 기록되기 전까지 같은 순서의 읽기마다 동일한 ID를 사용한다.
        val resolved = decoded.mapIndexed { index, (item, hasId) ->
            val withId = if (hasId) item else {
                var candidate = index.toLong()
                var id: String
                do {
                    id = UUID(0x4000, Long.MIN_VALUE + candidate++).toString()
                } while (!usedIds.add(id))
                item.copy(id = id)
            }
            val cleanName = stripControlAndBidiChars(withId.name)
            if (cleanName == withId.name) withId else withId.copy(name = cleanName)
        }
        return resolved.takeIf { items ->
            items.all {
                it.interestRate.isFinite() &&
                    it.interestRate >= 0.0 &&
                    it.hasValidMonetaryAmounts() &&
                    isValidSavingsId(it.id)
            }
        }
    }
}
