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

internal fun isValidSavingsId(id: String): Boolean =
    id.isNotEmpty() &&
        id.toByteArray(StandardCharsets.UTF_8).size <= MAX_SAVINGS_ID_UTF8_BYTES &&
        id.none { it.code < 0x20 || it.code == 0x7F }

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

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.hvboq.savingswidget.LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object SavingsJson {
    // 알 수 없는 유형·과세안 값(상위 버전 데이터)은 기본값으로 읽어 목록 전체가 버려지지 않게 한다.
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val listSerializer = ListSerializer(Savings.serializer())

    fun encode(items: List<Savings>): String {
        require(items.all { it.interestRate.isFinite() && isValidSavingsId(it.id) }) {
            "Invalid savings item for encoding"
        }
        require(items.distinctBy { it.id }.size == items.size) { "Duplicate savings id" }
        return json.encodeToString(listSerializer, items)
    }

    fun decode(raw: String?): List<Savings> = decodeOrNull(raw) ?: emptyList()

    /** 저장값이 없거나 비어 있으면 빈 목록, 읽을 수 없으면 null을 돌려준다. */
    fun decodeOrNull(raw: String?): List<Savings>? {
        if (raw.isNullOrBlank()) return emptyList()
        val decoded = runCatching {
            json.parseToJsonElement(raw).jsonArray.map { element ->
                val obj = element.jsonObject
                val id = obj["id"]
                json.decodeFromJsonElement(Savings.serializer(), obj) to (id != null && id != JsonNull)
            }
        }.getOrNull() ?: return null
        val explicit = decoded.filter { it.second }.map { it.first.id }
        val usedIds = explicit.toMutableSet()
        if (usedIds.size != explicit.size) return null
        // 첫 저장에서 ID가 기록되기 전까지 같은 순서의 읽기마다 동일한 ID를 사용한다.
        val resolved = decoded.mapIndexed { index, (item, hasId) ->
            if (hasId) item else {
                var candidate = index.toLong()
                var id: String
                do {
                    id = UUID(0x4000, Long.MIN_VALUE + candidate++).toString()
                } while (!usedIds.add(id))
                item.copy(id = id)
            }
        }
        return resolved.takeIf { items -> items.all { it.interestRate.isFinite() && isValidSavingsId(it.id) } }
    }
}
