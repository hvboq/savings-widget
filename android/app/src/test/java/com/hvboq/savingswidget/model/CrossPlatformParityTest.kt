package com.hvboq.savingswidget.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate

class CrossPlatformParityTest {
    private val vectors = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { it.resolve("shared/test-vectors/savings-parity.json") }
        .first { it.isFile }.let { Json.parseToJsonElement(it.readText()).jsonObject }

    private fun JsonObject.field(key: String) = getValue(key).jsonPrimitive
    private fun JsonObject.date(key: String) = LocalDate.parse(field(key).content)
    private fun JsonObject.cases(key: String) = getValue(key).jsonArray.map { it.jsonObject }

    @Test
    fun depositDates() {
        for (case in vectors.cases("depositDates")) {
            val expected = case.getValue("expected").jsonArray.map { LocalDate.parse(it.jsonPrimitive.content) }
            assertEquals(case.toString(), expected, SavingsCalculator.depositDates(case.date("startDate"), case.date("maturityDate")))
        }
    }

    @Test
    fun status() {
        for (case in vectors.cases("status")) {
            val savings = Json.decodeFromJsonElement<Savings>(case.getValue("savings"))
            val e = case.getValue("expected").jsonObject
            val expected = SavingsStatus(
                estimatedPrincipal = e.field("estimatedPrincipal").long,
                displayAmount = e.field("displayAmount").long,
                progress = e.field("progress").double,
                paidCount = e.field("paidCount").int,
                totalCount = e.field("totalCount").int,
                daysToMaturity = e.field("daysToMaturity").long,
                nextDepositDate = e.field("nextDepositDate").contentOrNull?.let(LocalDate::parse),
                isMatured = e.field("isMatured").boolean,
                expectedInterest = e.field("expectedInterest").long,
                principalAtMaturity = e.field("principalAtMaturity").long,
                totalBenefit = e["totalBenefit"]?.jsonPrimitive?.long ?: 0L,
            )
            assertEquals(savings.name, expected, SavingsCalculator.status(savings, case.date("today")))
        }
    }

    @Test
    fun estimateFinalAmount() {
        for (case in vectors.cases("estimateFinalAmount")) {
            val actual = SavingsCalculator.estimateFinalAmount(
                monthlyAmount = case.field("monthlyAmount").long,
                annualRatePercent = case.field("annualRatePercent").double,
                depositCount = case.field("depositCount").int,
                taxRate = case["taxRate"]?.jsonPrimitive?.double ?: SavingsCalculator.INTEREST_TAX_RATE,
                monthlyBenefit = case["monthlyBenefit"]?.jsonPrimitive?.long ?: 0L,
            )
            assertEquals(case.toString(), case.field("expected").long, actual)
        }
    }

    @Test
    fun estimateDepositFinalAmount() {
        for (case in vectors.cases("estimateDepositFinalAmount")) {
            val actual = SavingsCalculator.estimateDepositFinalAmount(
                principal = case.field("principal").long,
                annualRatePercent = case.field("annualRatePercent").double,
                startDate = case.date("startDate"),
                maturityDate = case.date("maturityDate"),
                taxRate = case["taxRate"]?.jsonPrimitive?.double ?: SavingsCalculator.INTEREST_TAX_RATE,
            )
            assertEquals(case.toString(), case.field("expected").long, actual)
        }
    }

    @Test
    fun format() {
        val formats = vectors.getValue("format").jsonObject
        fun check(key: String, format: (JsonPrimitive) -> String) {
            for (case in formats.cases(key)) {
                assertEquals("$key $case", case.field("expected").content, format(case.field("input")))
            }
        }
        check("won") { Format.won(it.long) }
        check("compactWon") { Format.compactWon(it.long) }
        check("koreanUnits") { Format.koreanUnits(it.long) }
        check("rateNumber") { Format.rateNumber(it.double) }
        check("percent") { Format.percent(it.double) }
        check("dDay") { Format.dDay(it.long) }
        check("shortDate") { Format.shortDate(LocalDate.parse(it.content)) }
        check("fullDate") { Format.fullDate(LocalDate.parse(it.content)) }
        for (case in formats.cases("remainingPeriod")) {
            assertEquals(
                "remainingPeriod $case",
                case.field("expected").content,
                Format.remainingPeriod(case.date("today"), case.date("maturityDate")),
            )
        }
    }
}
