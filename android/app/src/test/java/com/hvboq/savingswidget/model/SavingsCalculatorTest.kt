package com.hvboq.savingswidget.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.UUID

class SavingsCalculatorTest {

    private val savings = Savings(
        id = "test",
        name = "청년 적금",
        startDate = LocalDate.of(2026, 1, 10),
        maturityDate = LocalDate.of(2027, 1, 10),
        currentAmount = 11_000_000,
        currentAmountDate = LocalDate.of(2026, 12, 4),
        monthlyAmount = 1_000_000,
        finalAmount = 12_300_000,
        interestRate = 4.5,
    )

    @Test
    fun json_missingIdsRemainStableAndAvoidExplicitCollisions() {
        val legacy = SavingsJson.encode(listOf(savings)).removePrefix("[").removeSuffix("]")
            .replace("\"id\":\"test\",", "")
        val candidate = SavingsJson.decode("[$legacy]").single().id
        assertEquals(candidate, UUID.fromString(candidate).toString())
        assertEquals(candidate, SavingsJson.decode("[{\"id\":null,${legacy.drop(1)}]").single().id)
        val explicit = SavingsJson.encode(listOf(savings.copy(id = candidate))).removePrefix("[").removeSuffix("]")
        val raw = "[$legacy,$explicit,$legacy]"
        val items = SavingsJson.decode(raw)
        assertEquals(items, SavingsJson.decode(raw))
        assertEquals(candidate, items[1].id)
        assertEquals(3, items.map { it.id }.toSet().size)
        assertTrue(items[0].id != candidate)
        assertEquals(9, Json.parseToJsonElement(SavingsJson.encode(items)).jsonArray.first().jsonObject.size)

        val edited = items[0].copy(name = "수정")
        val reread = SavingsJson.decode(raw).map { if (it.id == edited.id) edited else it }
        assertEquals(listOf(edited, items[1], items[2]), SavingsJson.decode(SavingsJson.encode(reread)))
        val remaining = SavingsJson.decode(raw).filterNot { it.id == items[0].id }
        assertEquals(items.drop(1), SavingsJson.decode(SavingsJson.encode(remaining)))
    }

    @Test
    fun depositDates_clampToMonthEnd_andExcludeMaturityDay() {
        val dates = SavingsCalculator.depositDates(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 5, 31))
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30),
            ),
            dates,
        )
    }

    @Test
    fun depositDates_emptyWhenMaturityNotAfterStart() {
        assertTrue(SavingsCalculator.depositDates(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 1)).isEmpty())
        assertTrue(SavingsCalculator.depositDates(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 1)).isEmpty())
    }

    @Test
    fun status_onBaseDate_usesEnteredAmount() {
        val status = SavingsCalculator.status(savings, LocalDate.of(2026, 12, 4))
        assertEquals(11_000_000, status.estimatedPrincipal)
        assertEquals(11_000_000, status.displayAmount)
        assertEquals(11, status.paidCount)
        assertEquals(12, status.totalCount)
        assertEquals(37, status.daysToMaturity)
        assertEquals(LocalDate.of(2026, 12, 10), status.nextDepositDate)
        assertFalse(status.isMatured)
        assertEquals(300_000, status.expectedInterest)
        assertEquals("89%", Format.percent(status.progress))
    }

    @Test
    fun status_youthInterestExcludesBenefitAndSaturates() {
        val youth = savings.copy(type = SavingsType.YOUTH_POLICY, monthlyBenefit = 30_000L, finalAmount = 12_660_000L)
        assertEquals(300_000L, SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest)
        assertEquals(300_000L, SavingsCalculator.status(youth, youth.maturityDate).expectedInterest)
        assertEquals(0L, SavingsCalculator.status(youth.copy(finalAmount = 12_360_000L), youth.currentAmountDate).expectedInterest)
        assertEquals(660_000L, SavingsCalculator.status(youth.copy(type = SavingsType.REGULAR_INSTALLMENT), youth.currentAmountDate).expectedInterest)
        assertEquals(660_000L, SavingsCalculator.status(youth.copy(monthlyBenefit = -1L), youth.currentAmountDate).expectedInterest)
        assertEquals(0L, SavingsCalculator.status(youth.copy(monthlyBenefit = Long.MAX_VALUE), youth.currentAmountDate).expectedInterest)
        assertEquals(0L, SavingsCalculator.status(youth.copy(currentAmount = Long.MAX_VALUE - 1, monthlyAmount = 100), youth.currentAmountDate).expectedInterest)
        assertEquals(Long.MAX_VALUE, SavingsCalculator.status(youth.copy(type = SavingsType.FIXED_DEPOSIT, currentAmount = Long.MIN_VALUE, finalAmount = 1), youth.currentAmountDate).expectedInterest)
    }

    @Test
    fun status_addsMonthlyAmountOnEachDepositDateAfterBase() {
        assertEquals(11_000_000, SavingsCalculator.status(savings, LocalDate.of(2026, 12, 9)).estimatedPrincipal)

        val onDepositDay = SavingsCalculator.status(savings, LocalDate.of(2026, 12, 10))
        assertEquals(12_000_000, onDepositDay.estimatedPrincipal)
        assertEquals(12, onDepositDay.paidCount)
        assertNull(onDepositDay.nextDepositDate)
        assertEquals(300_000, onDepositDay.expectedInterest)
    }

    @Test
    fun status_onAndAfterMaturity_showsFinalAmount() {
        val maturityDay = SavingsCalculator.status(savings, LocalDate.of(2027, 1, 10))
        assertTrue(maturityDay.isMatured)
        assertEquals(12_300_000, maturityDay.displayAmount)
        assertEquals(1.0, maturityDay.progress, 0.0)
        assertEquals(0, maturityDay.daysToMaturity)

        val afterMaturity = SavingsCalculator.status(savings, LocalDate.of(2027, 2, 1))
        assertEquals(-22, afterMaturity.daysToMaturity)
        assertEquals(12_300_000, afterMaturity.displayAmount)
    }

    @Test
    fun status_beforeStart_hasNoPaymentsYet() {
        val future = savings.copy(
            startDate = LocalDate.of(2026, 3, 15),
            maturityDate = LocalDate.of(2026, 9, 15),
            currentAmount = 0,
            currentAmountDate = LocalDate.of(2026, 3, 1),
            finalAmount = 6_100_000,
        )
        val status = SavingsCalculator.status(future, LocalDate.of(2026, 3, 1))
        assertEquals(0, status.estimatedPrincipal)
        assertEquals(0, status.paidCount)
        assertEquals(6, status.totalCount)
        assertEquals(LocalDate.of(2026, 3, 15), status.nextDepositDate)
        assertEquals(1_000_000, SavingsCalculator.status(future, LocalDate.of(2026, 3, 15)).estimatedPrincipal)
    }

    @Test
    fun progress_isClampedWhenAmountExceedsFinalAmount() {
        val status = SavingsCalculator.status(savings.copy(currentAmount = 20_000_000), LocalDate.of(2026, 12, 4))
        assertEquals(1.0, status.progress, 0.0)
        assertEquals("100%", Format.percent(status.progress))
        assertEquals(0, status.expectedInterest)
    }

    @Test
    fun scheduledPrincipal_countsDepositsUpToToday() {
        assertEquals(
            11_000_000,
            SavingsCalculator.scheduledPrincipal(savings.startDate, savings.maturityDate, 1_000_000, LocalDate.of(2026, 12, 4)),
        )
        assertEquals(
            0,
            SavingsCalculator.scheduledPrincipal(savings.startDate, savings.maturityDate, 1_000_000, LocalDate.of(2026, 1, 9)),
        )
    }

    @Test
    fun estimateInterest_preservesBoundaryAndNonFiniteFallback() {
        assertEquals(1_200_000L, SavingsCalculator.estimateFinalAmount(1_199_999L, 0.001, 1, taxRate = 0.0))
        assertEquals(1_199_998L, SavingsCalculator.estimateFinalAmount(1_199_998L, 0.001, 1, taxRate = 0.0))
        assertEquals(1L, SavingsCalculator.estimateFinalAmount(1L, Double.NaN, 1))
        assertEquals(1L, SavingsCalculator.estimateFinalAmount(1L, Double.POSITIVE_INFINITY, 1))
        val start = LocalDate.of(2026, 1, 1)
        val maturity = LocalDate.of(2027, 1, 1)
        assertEquals(
            Long.MAX_VALUE,
            SavingsCalculator.estimateDepositFinalAmount(9_000_000_000_000L, 999.999, start, LocalDate.of(202026, 1, 1), 0.0),
        )
        assertEquals(16_795_732L, SavingsCalculator.estimateDepositFinalAmount(16_795_580L, 0.001, start, maturity, 0.095))
        assertEquals(16_795_730L, SavingsCalculator.estimateDepositFinalAmount(16_795_579L, 0.001, start, maturity, 0.095))
        assertEquals(1L, SavingsCalculator.estimateDepositFinalAmount(1L, Double.NaN, start, maturity))
        assertEquals(1L, SavingsCalculator.estimateDepositFinalAmount(1L, Double.POSITIVE_INFINITY, start, maturity))
    }

    @Test
    fun estimateFinalAmount_simpleInterestAfterTax() {
        assertEquals(12_247_455, SavingsCalculator.estimateFinalAmount(1_000_000, 4.5, 12))
        assertEquals(12_370_125, SavingsCalculator.estimateFinalAmount(500_000, 3.5, 24))
        assertEquals(12_000_000, SavingsCalculator.estimateFinalAmount(1_000_000, 0.0, 12))
    }

    @Test
    fun json_roundTrip_andInvalidInput() {
        val items = listOf(savings, savings.copy(id = "second", name = "두 번째"))
        assertEquals(items, SavingsJson.decode(SavingsJson.encode(items)))
        assertTrue(SavingsJson.decode(null).isEmpty())
        assertTrue(SavingsJson.decode("not json").isEmpty())
    }

    @Test
    fun json_rejectsNonFiniteInterestRate() {
        assertTrue(runCatching { SavingsJson.encode(listOf(savings.copy(interestRate = Double.NaN))) }.isFailure)
        assertTrue(
            runCatching { SavingsJson.encode(listOf(savings.copy(interestRate = Double.POSITIVE_INFINITY))) }.isFailure,
        )
        val hugeToken =
            """[{"id":"a","name":"x","startDate":"2026-01-10","maturityDate":"2027-01-10",""" +
                """"currentAmount":0,"currentAmountDate":"2026-01-10","monthlyAmount":0,"finalAmount":0,"""
        assertTrue(SavingsJson.decode(hugeToken + """"interestRate":1e400}]""").isEmpty())
        assertTrue(SavingsJson.decode(hugeToken + """"interestRate":NaN}]""").isEmpty())
    }

    @Test
    fun json_rejectsInvalidOrDuplicateIds() {
        val longValidId = "가".repeat(42) // 126 UTF-8 bytes
        val validItem = savings.copy(id = longValidId)
        assertEquals(listOf(validItem), SavingsJson.decode(SavingsJson.encode(listOf(validItem))))

        val oversizedId = "가".repeat(43) // 129 UTF-8 bytes
        for (badId in listOf("", "a\nb", "a\u0000b", "a\u007Fb", oversizedId)) {
            val bad = savings.copy(id = badId)
            assertTrue("Expected encode failure for id='$badId'", runCatching { SavingsJson.encode(listOf(bad)) }.isFailure)
            val escapedId = badId
                .replace("\\", "\\\\")
                .replace("\n", "\\n")
                .replace("\u0000", "\\u0000")
                .replace("\u007F", "\\u007f")
            val raw = SavingsJson.encode(listOf(savings)).replace(""""id":"test"""", """"id":"$escapedId"""")
            assertTrue("Expected decode empty for id='$badId'", SavingsJson.decode(raw).isEmpty())
        }

        assertTrue(runCatching { SavingsJson.encode(listOf(savings, savings)) }.isFailure)
        val singleJson = SavingsJson.encode(listOf(savings))
        val dupJson = "[" + singleJson.removePrefix("[").removeSuffix("]") + "," + singleJson.removePrefix("[").removeSuffix("]") + "]"
        assertTrue(SavingsJson.decode(dupJson).isEmpty())
    }

    @Test
    fun status_fixedDeposit_usesTimeProgressAndMaturityAmount() {
        val deposit = Savings(
            id = "dep-1",
            name = "정기예금 1년",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 10_000_000L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 500_000L,
            finalAmount = 10_296_100L,
            interestRate = 3.5,
            type = SavingsType.FIXED_DEPOSIT,
        )
        val mid = SavingsCalculator.status(deposit, LocalDate.of(2026, 7, 10))
        assertEquals(10_000_000L, mid.estimatedPrincipal)
        assertEquals(10_000_000L, mid.displayAmount)
        assertEquals(181.0 / 365.0, mid.progress, 1e-12)
        assertEquals(0, mid.paidCount)
        assertEquals(0, mid.totalCount)
        assertEquals(184L, mid.daysToMaturity)
        assertNull(mid.nextDepositDate)
        assertFalse(mid.isMatured)
        assertEquals(296_100L, mid.expectedInterest)

        val matured = SavingsCalculator.status(deposit, LocalDate.of(2027, 1, 10))
        assertTrue(matured.isMatured)
        assertEquals(10_296_100L, matured.displayAmount)
        assertEquals(1.0, matured.progress, 0.0)

        val maturedNoFinal = SavingsCalculator.status(deposit.copy(finalAmount = 0L), LocalDate.of(2027, 1, 10))
        assertEquals(10_000_000L, maturedNoFinal.displayAmount)
    }

    @Test
    fun status_freeInstallment_directAndScheduledModes() {
        val direct = Savings(
            id = "free-d",
            name = "자유적금",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 1_500_000L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 300_000L,
            finalAmount = 5_000_000L,
            interestRate = 3.5,
            type = SavingsType.FREE_INSTALLMENT,
            freeDepositMode = FreeDepositMode.DIRECT,
        )
        val directStatus = SavingsCalculator.status(direct, LocalDate.of(2026, 7, 10))
        assertEquals(1_500_000L, directStatus.estimatedPrincipal)
        assertEquals(0.3, directStatus.progress, 1e-12)
        assertEquals(0, directStatus.paidCount)
        assertNull(directStatus.nextDepositDate)

        val directNoGoal = SavingsCalculator.status(direct.copy(finalAmount = 0L), LocalDate.of(2026, 7, 10))
        assertEquals(181.0 / 365.0, directNoGoal.progress, 1e-12)

        val scheduled = direct.copy(
            id = "free-s",
            maturityDate = LocalDate.of(2026, 7, 10),
            currentAmount = 300_000L,
            monthlyAmount = 300_000L,
            finalAmount = 2_000_000L,
            freeDepositMode = FreeDepositMode.SCHEDULED,
        )
        val scheduledStatus = SavingsCalculator.status(scheduled, LocalDate.of(2026, 3, 10))
        assertEquals(900_000L, scheduledStatus.estimatedPrincipal)
        assertEquals(3, scheduledStatus.paidCount)
        assertEquals(6, scheduledStatus.totalCount)
        assertEquals(LocalDate.of(2026, 4, 10), scheduledStatus.nextDepositDate)
    }

    @Test
    fun status_openEndedHousing_tracksPaidCountWithoutMaturity() {
        val housing = Savings(
            id = "house-1",
            name = "주택청약종합저축",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 100_000L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 100_000L,
            finalAmount = 6_000_000L,
            interestRate = 2.8,
            type = SavingsType.HOUSING_SUBSCRIPTION,
            hasMaturity = false,
            taxType = TaxType.SKIPPED,
        )
        assertTrue(housing.isOpenEnded)
        assertTrue(housing.usesAutoMonthlyAccrual)

        val status = SavingsCalculator.status(housing, LocalDate.of(2026, 4, 10))
        assertFalse(status.isMatured)
        assertEquals(0L, status.daysToMaturity)
        assertEquals(4, status.paidCount)
        assertEquals(4, status.totalCount)
        assertEquals(400_000L, status.estimatedPrincipal)
        assertEquals(400_000.0 / 6_000_000.0, status.progress, 1e-12)
        assertEquals(LocalDate.of(2026, 5, 10), status.nextDepositDate)

        val zeroMonthly = SavingsCalculator.status(housing.copy(monthlyAmount = 0L), LocalDate.of(2026, 4, 10))
        assertNull(zeroMonthly.nextDepositDate)
    }

    @Test
    fun estimateFinalAmount_andEstimateDepositFinalAmount_supportTaxRatesAndBenefits() {
        assertEquals(
            12_264_712L,
            SavingsCalculator.estimateFinalAmount(1_000_000L, 4.5, 12, taxRate = SavingsCalculator.PREFERENTIAL_TAX_RATE),
        )
        assertEquals(
            20_328_750L,
            SavingsCalculator.estimateFinalAmount(500_000L, 4.5, 36, taxRate = 0.0, monthlyBenefit = 30_000L),
        )
        assertEquals(
            10_296_100L,
            SavingsCalculator.estimateDepositFinalAmount(
                principal = 10_000_000L,
                annualRatePercent = 3.5,
                startDate = LocalDate.of(2026, 1, 10),
                maturityDate = LocalDate.of(2027, 1, 10),
            ),
        )
        assertEquals(
            10_158_375L,
            SavingsCalculator.estimateDepositFinalAmount(
                principal = 10_000_000L,
                annualRatePercent = 3.5,
                startDate = LocalDate.of(2026, 1, 31),
                maturityDate = LocalDate.of(2026, 7, 31),
                taxRate = SavingsCalculator.PREFERENTIAL_TAX_RATE,
            ),
        )
        assertEquals(
            10_100_000L,
            SavingsCalculator.estimateDepositFinalAmount(
                principal = 10_000_000L,
                annualRatePercent = 3.65,
                startDate = LocalDate.of(2026, 1, 1),
                maturityDate = LocalDate.of(2026, 4, 11),
                taxRate = 0.0,
            ),
        )
        assertEquals(
            10_000_000L,
            SavingsCalculator.estimateDepositFinalAmount(
                principal = 10_000_000L,
                annualRatePercent = 3.5,
                startDate = LocalDate.of(2026, 1, 10),
                maturityDate = LocalDate.of(2026, 1, 10),
            ),
        )
    }

    @Test
    fun json_omitsDefaultsForRegular_andRoundTripsExtendedFields() {
        val regularEncoded = SavingsJson.encode(listOf(savings))
        val regularObj = Json.parseToJsonElement(regularEncoded).jsonArray.first().jsonObject
        assertEquals(9, regularObj.size)

        val legacyJson =
            """[{"id":"legacy","name":"구버전","startDate":"2026-01-10","maturityDate":"2027-01-10",""" +
                """"currentAmount":100000,"currentAmountDate":"2026-01-10","monthlyAmount":100000,""" +
                """"finalAmount":1220000,"interestRate":4.0}]"""
        val decodedLegacy = SavingsJson.decode(legacyJson).single()
        assertEquals(SavingsType.REGULAR_INSTALLMENT, decodedLegacy.type)
        assertEquals(FreeDepositMode.DIRECT, decodedLegacy.freeDepositMode)
        assertEquals(TaxType.STANDARD, decodedLegacy.taxType)
        assertTrue(decodedLegacy.hasMaturity)
        assertEquals(0L, decodedLegacy.monthlyBenefit)

        val extended = listOf(
            savings.copy(
                id = "youth-1",
                type = SavingsType.YOUTH_POLICY,
                taxType = TaxType.TAX_EXEMPT,
                monthlyBenefit = 30_000L,
            ),
            savings.copy(
                id = "free-1",
                type = SavingsType.FREE_INSTALLMENT,
                freeDepositMode = FreeDepositMode.SCHEDULED,
                taxType = TaxType.PREFERENTIAL,
            ),
            savings.copy(
                id = "housing-1",
                type = SavingsType.HOUSING_SUBSCRIPTION,
                hasMaturity = false,
                taxType = TaxType.SKIPPED,
            ),
        )
        assertEquals(extended, SavingsJson.decode(SavingsJson.encode(extended)))
    }

    @Test
    fun json_unknownEnumValuesFallBackToDefaults_andUnreadableDataIsFlagged() {
        val future =
            """[{"id":"f","name":"미래 유형","startDate":"2026-01-10","maturityDate":"2027-01-10",""" +
                """"currentAmount":1000,"currentAmountDate":"2026-01-10","monthlyAmount":100,"finalAmount":2000,""" +
                """"interestRate":3.0,"type":"pension","freeDepositMode":"weekly","taxType":"isa","hasMaturity":null}]"""
        val decoded = SavingsJson.decodeOrNull(future)!!.single()
        assertEquals(SavingsType.REGULAR_INSTALLMENT, decoded.type)
        assertEquals(FreeDepositMode.DIRECT, decoded.freeDepositMode)
        assertEquals(TaxType.STANDARD, decoded.taxType)
        assertTrue(decoded.hasMaturity)
        assertEquals(1000L, decoded.currentAmount)

        assertEquals(emptyList<Savings>(), SavingsJson.decodeOrNull(null))
        assertEquals(emptyList<Savings>(), SavingsJson.decodeOrNull("  "))
        assertEquals(emptyList<Savings>(), SavingsJson.decodeOrNull("[]"))
        assertNull(SavingsJson.decodeOrNull("{damaged"))
        assertTrue(SavingsJson.decode("{damaged").isEmpty())
    }

    @Test
    fun json_enforcesItemCountAndPayloadSizeCaps() {
        val tooMany = List(SavingsJson.MAX_SAVINGS_ITEMS + 1) { idx -> savings.copy(id = "id-$idx") }
        assertTrue(runCatching { SavingsJson.encode(tooMany) }.isFailure)

        val tooManyJson = "[" + tooMany.joinToString(",") { item ->
            SavingsJson.encode(listOf(item)).removePrefix("[").removeSuffix("]")
        } + "]"
        assertNull(SavingsJson.decodeOrNull(tooManyJson))
        assertTrue(SavingsJson.decode(tooManyJson).isEmpty())

        val hugeNameItem = savings.copy(name = "가".repeat(400_000)) // ~1.2 MB UTF-8
        assertTrue(runCatching { SavingsJson.encode(listOf(hugeNameItem)) }.isFailure)
        val hugePayload = "[" + " ".repeat(SavingsJson.MAX_JSON_UTF8_BYTES + 16) + "]"
        assertNull(SavingsJson.decodeOrNull(hugePayload))
        assertTrue(SavingsJson.decode(hugePayload).isEmpty())
    }

    @Test
    fun json_rejectsDuplicateKeysDeepNestingNegativeRateAndSanitizesBidi() {
        val baseSingle = SavingsJson.encode(listOf(savings)).removePrefix("[").removeSuffix("]")

        val dupKey =
            """[{"id":"a","id":"b","name":"중복","startDate":"2026-01-10","maturityDate":"2027-01-10",""" +
                """"currentAmount":100,"currentAmountDate":"2026-01-10","monthlyAmount":100,"finalAmount":200,"interestRate":3.0}]"""
        assertFalse(SavingsJson.validateJsonStructure(dupKey))
        assertNull(SavingsJson.decodeOrNull(dupKey))

        val escapedDuplicateKey = "[" + baseSingle.replaceFirst(""""id":"test"""", """"id":"test","\u0069d":"other"""") + "]"
        assertFalse(SavingsJson.validateJsonStructure(escapedDuplicateKey))
        assertNull(SavingsJson.decodeOrNull(escapedDuplicateKey))

        val deep = "[".repeat(SavingsJson.MAX_JSON_NESTING_DEPTH + 1) + "]".repeat(SavingsJson.MAX_JSON_NESTING_DEPTH + 1)
        assertFalse(SavingsJson.validateJsonStructure(deep))
        assertNull(SavingsJson.decodeOrNull(deep))

        val nestingBomb = "[".repeat(20_000) + "]".repeat(20_000)
        assertFalse(SavingsJson.validateJsonStructure(nestingBomb))
        assertNull(SavingsJson.decodeOrNull(nestingBomb))

        val allowedNested = "[" + baseSingle.removeSuffix("}") + ""","extra":""" +
            "[".repeat(SavingsJson.MAX_JSON_NESTING_DEPTH - 2) + "1" +
            "]".repeat(SavingsJson.MAX_JSON_NESTING_DEPTH - 2) + "}]"
        assertTrue(SavingsJson.validateJsonStructure(allowedNested))
        assertEquals(listOf(savings), SavingsJson.decode(allowedNested))

        val tooDeepNested = "[" + baseSingle.removeSuffix("}") + ""","extra":""" +
            "[".repeat(SavingsJson.MAX_JSON_NESTING_DEPTH - 1) + "1" +
            "]".repeat(SavingsJson.MAX_JSON_NESTING_DEPTH - 1) + "}]"
        assertFalse(SavingsJson.validateJsonStructure(tooDeepNested))
        assertNull(SavingsJson.decodeOrNull(tooDeepNested))

        assertFalse(SavingsJson.validateJsonStructure("[] []"))
        assertFalse(SavingsJson.validateJsonStructure("[{]"))

        assertTrue(runCatching { SavingsJson.encode(listOf(savings.copy(interestRate = -0.1))) }.isFailure)
        val negativeRate = SavingsJson.encode(listOf(savings)).replace("4.5", "-1.0")
        assertNull(SavingsJson.decodeOrNull(negativeRate))

        val bidiAndControl = "\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069\u200E\u200F\u061C\u0000\u000A\u007F\u0085\u2028\u2029"
        val bidiName = savings.copy(name = "청년${bidiAndControl}적금💰")
        assertEquals("청년적금💰", SavingsJson.decode(SavingsJson.encode(listOf(bidiName))).single().name)

        val rawInjected = SavingsJson.encode(listOf(savings))
            .replace(""""name":"청년 적금"""", """"name":"청년\u202e\u2066\u200f\u061c\u0085 적금"""")
        assertEquals("청년 적금", SavingsJson.decode(rawInjected).single().name)

        for (badId in listOf("bad\u202Eid", "bad\uD800id", "id\u20661", "id\u200F1", "id\u061C1", "id\u00851", "id\u20281")) {
            assertFalse("Expected invalid id '$badId'", isValidSavingsId(badId))
            assertTrue(runCatching { SavingsJson.encode(listOf(savings.copy(id = badId))) }.isFailure)
        }
        assertEquals("청년적금", sanitizeDisplayText("  청년\u2066적금\u2069  "))
    }

    @Test
    fun json_rejectsLoneSurrogatesAndAllowsValidSurrogatePairs() {
        val baseSingle = SavingsJson.encode(listOf(savings)).removePrefix("[").removeSuffix("]")
        val rawHigh = 0xD800.toChar().toString()
        val rawLow = 0xDC00.toChar().toString()

        // JSON 문자열 값과 키의 고립 이스케이프·raw 서로게이트를 모두 거부한다.
        val badTokens = listOf(
            "\\uD800",
            "\\uDC00",
            "\\uD800x",
            "\\uD800\\u0041",
            "\\uD83D\\u0041",
            rawHigh,
            rawLow,
            "${rawHigh}x",
        )
        for (bad in badTokens) {
            val badValue = "[" + baseSingle.replace(""""name":"청년 적금"""", """"name":"청년 $bad 적금"""") + "]"
            assertFalse("Expected value rejected for '$bad'", SavingsJson.validateJsonStructure(badValue))
            assertNull("Expected decodeOrNull null for value '$bad'", SavingsJson.decodeOrNull(badValue))

            val badKey = "[" + baseSingle.removeSuffix("}") + ""","$bad":1}]"""
            assertFalse("Expected key rejected for '$bad'", SavingsJson.validateJsonStructure(badKey))
            assertNull("Expected decodeOrNull null for key '$bad'", SavingsJson.decodeOrNull(badKey))
        }

        // 정상 서로게이트 페어(이스케이프 \uD83D\uDCB0, raw 💰)는 값과 키 모두 허용하고 중복 키로 인식한다.
        val escapedEmojiValue = "[" + baseSingle.replace(""""name":"청년 적금"""", """"name":"청년 적금\uD83D\uDCB0"""") + "]"
        assertTrue(SavingsJson.validateJsonStructure(escapedEmojiValue))
        assertEquals("청년 적금💰", SavingsJson.decodeOrNull(escapedEmojiValue)!!.single().name)

        val rawEmojiValue = "[" + baseSingle.replace(""""name":"청년 적금"""", """"name":"청년 적금💰"""") + "]"
        assertTrue(SavingsJson.validateJsonStructure(rawEmojiValue))
        assertEquals("청년 적금💰", SavingsJson.decodeOrNull(rawEmojiValue)!!.single().name)

        val escapedEmojiKey = "[" + baseSingle.removeSuffix("}") + ""","\uD83D\uDCB0":1}]"""
        assertTrue(SavingsJson.validateJsonStructure(escapedEmojiKey))
        assertEquals(listOf(savings), SavingsJson.decodeOrNull(escapedEmojiKey))

        val duplicateEmojiKey = "[" + baseSingle.removeSuffix("}") + ""","\uD83D\uDCB0":1,"💰":2}]"""
        assertFalse(SavingsJson.validateJsonStructure(duplicateEmojiKey))
        assertNull(SavingsJson.decodeOrNull(duplicateEmojiKey))
    }

    @Test
    fun arithmetic_saturatesAndHandlesNonFiniteRatesAndExtremeDates() {
        assertEquals(0L, SavingsCalculator.estimateFinalAmount(0L, 4.0, 12))
        assertEquals(0L, SavingsCalculator.estimateFinalAmount(-100_000L, 4.5, 12))
        assertEquals(0L, SavingsCalculator.estimateFinalAmount(100_000L, 4.5, -12))
        assertEquals(360_000L, SavingsCalculator.estimateFinalAmount(0L, 4.0, 12, monthlyBenefit = 30_000L))
        assertEquals(1_200_000L, SavingsCalculator.estimateFinalAmount(100_000L, Double.NaN, 12))
        assertEquals(1_200_000L, SavingsCalculator.estimateFinalAmount(100_000L, Double.POSITIVE_INFINITY, 12))
        assertEquals(1_200_000L, SavingsCalculator.estimateFinalAmount(100_000L, Double.NEGATIVE_INFINITY, 12))
        assertEquals(1_200_000L, SavingsCalculator.estimateFinalAmount(100_000L, -3.0, 12))
        assertEquals(1_200_000L, SavingsCalculator.estimateFinalAmount(100_000L, 4.0, 12, taxRate = Double.NaN))
        assertEquals(1_200_000L, SavingsCalculator.estimateFinalAmount(100_000L, 4.5, 12, taxRate = 2.0))
        assertEquals(
            SavingsCalculator.estimateFinalAmount(100_000L, 4.5, 12, taxRate = 0.0),
            SavingsCalculator.estimateFinalAmount(100_000L, 4.5, 12, taxRate = -1.0),
        )
        assertEquals(Long.MAX_VALUE, SavingsCalculator.estimateFinalAmount(Long.MAX_VALUE / 2L, 4.5, 12))

        val dStart = LocalDate.of(2026, 1, 1)
        val dEnd = LocalDate.of(2027, 1, 1)
        assertEquals(0L, SavingsCalculator.estimateDepositFinalAmount(-100L, 3.5, dStart, dEnd))
        assertEquals(10_000_000L, SavingsCalculator.estimateDepositFinalAmount(10_000_000L, Double.NaN, dStart, dEnd))
        assertEquals(10_000_000L, SavingsCalculator.estimateDepositFinalAmount(10_000_000L, Double.POSITIVE_INFINITY, dStart, dEnd))
        assertEquals(10_000_000L, SavingsCalculator.estimateDepositFinalAmount(10_000_000L, Double.NEGATIVE_INFINITY, dStart, dEnd))
        assertEquals(10_000_000L, SavingsCalculator.estimateDepositFinalAmount(10_000_000L, -3.5, dStart, dEnd))
        assertEquals(10_000_000L, SavingsCalculator.estimateDepositFinalAmount(10_000_000L, 3.5, dStart, dEnd, taxRate = Double.NaN))
        assertEquals(10_000_000L, SavingsCalculator.estimateDepositFinalAmount(10_000_000L, 3.5, dStart, dEnd, taxRate = 2.0))
        assertEquals(
            SavingsCalculator.estimateDepositFinalAmount(10_000_000L, 3.5, dStart, dEnd, taxRate = 0.0),
            SavingsCalculator.estimateDepositFinalAmount(10_000_000L, 3.5, dStart, dEnd, taxRate = -1.0),
        )
        assertEquals(Long.MAX_VALUE, SavingsCalculator.estimateDepositFinalAmount(Long.MAX_VALUE - 10L, 10.0, dStart, dEnd))

        val maxStart = LocalDate.of(LocalDate.MAX.year, 12, 1)
        assertTrue(SavingsCalculator.openEndedDepositDates(maxStart).size == 1)
        assertEquals(listOf(LocalDate.MAX), SavingsCalculator.openEndedDepositDates(LocalDate.MAX))
        assertTrue(SavingsCalculator.depositDates(LocalDate.MAX, LocalDate.MAX).isEmpty())

        val hugeStatus = SavingsCalculator.status(
            savings.copy(
                currentAmount = Long.MAX_VALUE - 10L,
                currentAmountDate = LocalDate.of(2026, 1, 1),
                monthlyAmount = 1_000_000L,
            ),
            LocalDate.of(2026, 6, 10),
        )
        assertEquals(Long.MAX_VALUE, hugeStatus.estimatedPrincipal)
    }

    @Test
    fun json_rejectsNegativeMonetaryAmountsAndNonJsonWhitespace() {
        assertTrue(savings.hasValidMonetaryAmounts())
        assertTrue(
            savings.copy(currentAmount = 0L, monthlyAmount = 0L, finalAmount = 0L, monthlyBenefit = 0L)
                .hasValidMonetaryAmounts(),
        )

        val negativeItems = listOf(
            "currentAmount" to savings.copy(currentAmount = -1L),
            "monthlyAmount" to savings.copy(monthlyAmount = -1L),
            "finalAmount" to savings.copy(finalAmount = -1L),
            "monthlyBenefit" to savings.copy(monthlyBenefit = -1L),
        )
        for ((field, bad) in negativeItems) {
            assertFalse("Expected invalid monetary amounts for $field", bad.hasValidMonetaryAmounts())
            assertTrue(
                "Expected encode failure for negative $field",
                runCatching { SavingsJson.encode(listOf(bad)) }.isFailure,
            )
        }

        val baseJson = SavingsJson.encode(listOf(savings))
        val benefitJson = SavingsJson.encode(listOf(savings.copy(monthlyBenefit = 30_000L)))
        val negativeJsons = listOf(
            baseJson.replace(""""currentAmount":11000000""", """"currentAmount":-1"""),
            baseJson.replace(""""monthlyAmount":1000000""", """"monthlyAmount":-1"""),
            baseJson.replace(""""finalAmount":12300000""", """"finalAmount":-1"""),
            benefitJson.replace(""""monthlyBenefit":30000""", """"monthlyBenefit":-1"""),
        )
        for (raw in negativeJsons) {
            assertTrue(raw.contains(":-1"))
            assertNull("Expected decodeOrNull null for $raw", SavingsJson.decodeOrNull(raw))
            assertTrue(SavingsJson.decode(raw).isEmpty())
        }

        assertEquals("", sanitizeDisplayText("\u3000\u00A0"))
        assertEquals("청년 적금", sanitizeDisplayText("\u3000\u00A0청년 적금\u00A0\u3000"))

        assertEquals(emptyList<Savings>(), SavingsJson.decodeOrNull(" \t\r\n "))
        assertNull(SavingsJson.decodeOrNull("\u00A0"))
        assertNull(SavingsJson.decodeOrNull("\u3000"))
        assertNull(SavingsJson.decodeOrNull("\u0085"))
    }

    @Test
    fun truncateUtf8Bytes_preservesMultibyteAndSurrogateBoundaries() {
        assertEquals("", truncateUtf8Bytes("abc", 0))
        assertEquals("", truncateUtf8Bytes("abc", -5))
        assertEquals("", truncateUtf8Bytes("", 10))
        assertEquals("ab", truncateUtf8Bytes("abc", 2))
        assertEquals("abc", truncateUtf8Bytes("abc", 3))

        // 2바이트 UTF-8 문자 경계
        assertEquals("é", truncateUtf8Bytes("éé", 3))
        assertEquals("éé", truncateUtf8Bytes("éé", 4))

        // 3바이트 UTF-8 한글 경계
        assertEquals("", truncateUtf8Bytes("가나다", 2))
        assertEquals("가", truncateUtf8Bytes("가나다", 3))
        assertEquals("가", truncateUtf8Bytes("가나다", 5))
        assertEquals("가나", truncateUtf8Bytes("가나다", 6))
        assertEquals("가나다", truncateUtf8Bytes("가나다", 9))

        // 4바이트 UTF-8 서로게이트 페어(이모지) 경계
        assertEquals("", truncateUtf8Bytes("💰", 3))
        assertEquals("💰", truncateUtf8Bytes("💰", 4))
        assertEquals("a", truncateUtf8Bytes("a💰b", 4))
        assertEquals("a💰", truncateUtf8Bytes("a💰b", 5))
        assertEquals("a💰b", truncateUtf8Bytes("a💰b", 6))

        // 고립 서로게이트가 포함돼도 결과 문자열에 남지 않는다.
        val cleaned = truncateUtf8Bytes("a\uD800b\uDC00c", 10)
        assertEquals("abc", cleaned)
        assertFalse(containsDisallowedControlOrBidiOrLoneSurrogate(cleaned))

        val mixed = "a가💰나b"
        for (limit in 0..15) {
            val cut = truncateUtf8Bytes(mixed, limit)
            assertTrue(cut.toByteArray(StandardCharsets.UTF_8).size <= limit)
            assertTrue(mixed.startsWith(cut))
            assertFalse(containsDisallowedControlOrBidiOrLoneSurrogate(cut))
        }
    }
}
