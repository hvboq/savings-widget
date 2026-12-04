package com.hvboq.savingswidget.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

/**
 * 적금 한 건.
 *
 * [currentAmount]는 [currentAmountDate] 기준 잔액이다. 이후 납입일(시작일과 같은 날짜)마다
 * [monthlyAmount]만큼 자동으로 더해서 보여준다.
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
)

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.hvboq.savingswidget.LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object SavingsJson {
    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(Savings.serializer())

    fun encode(items: List<Savings>): String = json.encodeToString(listSerializer, items)

    fun decode(raw: String?): List<Savings> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())
    }
}
