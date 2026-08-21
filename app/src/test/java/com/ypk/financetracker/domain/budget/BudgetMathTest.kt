package com.ypk.financetracker.domain.budget

import com.ypk.financetracker.domain.model.BudgetSummary
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream

class BudgetMathTest {

    @Nested
    @DisplayName("computePoolUsage (§12.1 ported cases)")
    inner class ComputePoolUsageTests {

        @Test
        fun `overspent 1200 pool 500 - used 500 remaining 0 deficit 700`() {
            val usage = BudgetMath.computePoolUsage(
                totalOverspentMinor = 1200,
                carryoverPoolMinor = 500,
            )
            assertEquals(500L, usage.carryoverUsedMinor)
            assertEquals(0L, usage.carryoverRemainingMinor)
            assertEquals(700L, usage.effectiveDeficitMinor)
        }

        @Test
        fun `overspent 400 pool 900 - used 400 remaining 500 deficit 0`() {
            val usage = BudgetMath.computePoolUsage(
                totalOverspentMinor = 400,
                carryoverPoolMinor = 900,
            )
            assertEquals(400L, usage.carryoverUsedMinor)
            assertEquals(500L, usage.carryoverRemainingMinor)
            assertEquals(0L, usage.effectiveDeficitMinor)
        }
    }

    @Nested
    @DisplayName("summarize (§12.1 cases)")
    inner class SummarizeTests {

        @Test
        fun empty() {
            val summary = BudgetMath.summarize(emptyMap(), emptyMap(), 0L)
            assertSummary(
                summary,
                planned = 0,
                spent = 0,
                raw = 0,
                overspent = 0,
                unused = 0,
                pool = 0,
                used = 0,
                remaining = 0,
                deficit = 0,
            )
            assertEquals(0L, BudgetMath.nextMonthPool(summary))
        }

        @Test
        fun `single category exactly on plan`() {
            val summary = BudgetMath.summarize(
                plannedByCategoryId = mapOf("food" to 100_000L),
                spentByCategoryId = mapOf("food" to 100_000L),
                carryoverPoolMinor = 0L,
            )
            assertSummary(
                summary,
                planned = 100_000,
                spent = 100_000,
                raw = 0,
                overspent = 0,
                unused = 0,
                pool = 0,
                used = 0,
                remaining = 0,
                deficit = 0,
            )
        }

        @Test
        fun `overspend with no pool`() {
            val summary = BudgetMath.summarize(
                plannedByCategoryId = mapOf("food" to 50_000L),
                spentByCategoryId = mapOf("food" to 80_000L),
                carryoverPoolMinor = 0L,
            )
            assertSummary(
                summary,
                planned = 50_000,
                spent = 80_000,
                raw = -30_000,
                overspent = 30_000,
                unused = 0,
                pool = 0,
                used = 0,
                remaining = 0,
                deficit = 30_000,
            )
        }

        @Test
        fun `overspend fully covered by pool`() {
            val summary = BudgetMath.summarize(
                plannedByCategoryId = mapOf("food" to 50_000L),
                spentByCategoryId = mapOf("food" to 80_000L),
                carryoverPoolMinor = 40_000L,
            )
            assertSummary(
                summary,
                planned = 50_000,
                spent = 80_000,
                raw = -30_000,
                overspent = 30_000,
                unused = 0,
                pool = 40_000,
                used = 30_000,
                remaining = 10_000,
                deficit = 0,
            )
            assertEquals(10_000L, BudgetMath.nextMonthPool(summary))
        }

        @Test
        fun `overspend partially covered by pool`() {
            val summary = BudgetMath.summarize(
                plannedByCategoryId = mapOf("food" to 50_000L),
                spentByCategoryId = mapOf("food" to 80_000L),
                carryoverPoolMinor = 10_000L,
            )
            assertSummary(
                summary,
                planned = 50_000,
                spent = 80_000,
                raw = -30_000,
                overspent = 30_000,
                unused = 0,
                pool = 10_000,
                used = 10_000,
                remaining = 0,
                deficit = 20_000,
            )
        }

        @Test
        fun `mixed overspend and underspend - FR-BM-2`() {
            // food: planned 100k spent 150k → over 50k
            // rent: planned 200k spent 120k → unused 80k
            // raw remaining = 300k - 270k = +30k while overspent = 50k
            val summary = BudgetMath.summarize(
                plannedByCategoryId = mapOf("food" to 100_000L, "rent" to 200_000L),
                spentByCategoryId = mapOf("food" to 150_000L, "rent" to 120_000L),
                carryoverPoolMinor = 0L,
            )
            assertEquals(30_000L, summary.totalRawRemainingMinor)
            assertEquals(50_000L, summary.totalOverspentMinor)
            assertTrue(summary.totalRawRemainingMinor > 0L && summary.totalOverspentMinor > 0L)
            assertSummary(
                summary,
                planned = 300_000,
                spent = 270_000,
                raw = 30_000,
                overspent = 50_000,
                unused = 80_000,
                pool = 0,
                used = 0,
                remaining = 0,
                deficit = 50_000,
            )
            assertEquals(80_000L, BudgetMath.nextMonthPool(summary))
        }

        @Test
        fun `spend without budget item - FR-BM-1`() {
            val summary = BudgetMath.summarize(
                plannedByCategoryId = mapOf("food" to 100_000L),
                spentByCategoryId = mapOf("food" to 40_000L, "misc" to 25_000L),
                carryoverPoolMinor = 0L,
            )
            assertEquals(40_000L, summary.totalSpentMinor)
            assertSummary(
                summary,
                planned = 100_000,
                spent = 40_000,
                raw = 60_000,
                overspent = 0,
                unused = 60_000,
                pool = 0,
                used = 0,
                remaining = 0,
                deficit = 0,
            )
        }

        @Test
        fun `zero planned category`() {
            val summary = BudgetMath.summarize(
                plannedByCategoryId = mapOf("food" to 0L),
                spentByCategoryId = mapOf("food" to 15_000L),
                carryoverPoolMinor = 5_000L,
            )
            assertSummary(
                summary,
                planned = 0,
                spent = 15_000,
                raw = -15_000,
                overspent = 15_000,
                unused = 0,
                pool = 5_000,
                used = 5_000,
                remaining = 0,
                deficit = 10_000,
            )
        }
    }

    @Nested
    @DisplayName("MoneyFormat (FR-M-3 / FR-D-7)")
    inner class MoneyFormatTests {

        @Test
        fun formatMoney() {
            assertEquals("0 MMK", MoneyFormat.formatMoney(0))
            assertEquals("65,000 MMK", MoneyFormat.formatMoney(65_000))
            assertEquals("-12,500 MMK", MoneyFormat.formatMoney(-12_500))
            assertEquals("999 MMK", MoneyFormat.formatMoney(999))
            assertEquals("1,000 MMK", MoneyFormat.formatMoney(1_000))
            assertEquals("1,000,000 MMK", MoneyFormat.formatMoney(1_000_000))
        }

        @Test
        fun formatCompactMoney() {
            assertEquals("0", MoneyFormat.formatCompactMoney(0))
            assertEquals("999", MoneyFormat.formatCompactMoney(999))
            assertEquals("1k", MoneyFormat.formatCompactMoney(1_000))
            assertEquals("65k", MoneyFormat.formatCompactMoney(65_000))
            assertEquals("1000k", MoneyFormat.formatCompactMoney(999_999))
            assertEquals("1.0M", MoneyFormat.formatCompactMoney(1_000_000))
            assertEquals("1.2M", MoneyFormat.formatCompactMoney(1_200_000))
            assertEquals("1.3M", MoneyFormat.formatCompactMoney(1_250_000))
            assertEquals("-65k", MoneyFormat.formatCompactMoney(-65_000))
        }
    }

    @ParameterizedTest(name = "parity fixture: {0}")
    @MethodSource("parityFixtureNames")
    fun summarize_matchesParityFixtures(name: String) {
        val fixture = ParityFixtures.load().first { it.name == name }
        val summary = BudgetMath.summarize(
            plannedByCategoryId = fixture.plannedByCategoryId,
            spentByCategoryId = fixture.spentByCategoryId,
            carryoverPoolMinor = fixture.carryoverPoolMinor,
        )
        assertEquals(fixture.expected, summary, "fixture=$name")
        fixture.expectedNextMonthPool?.let { expectedPool ->
            assertEquals(expectedPool, BudgetMath.nextMonthPool(summary), "nextMonthPool for $name")
        }
    }

    companion object {
        @JvmStatic
        fun parityFixtureNames(): Stream<String> =
            ParityFixtures.load().map { it.name }.stream()

        private fun assertSummary(
            summary: BudgetSummary,
            planned: Long,
            spent: Long,
            raw: Long,
            overspent: Long,
            unused: Long,
            pool: Long,
            used: Long,
            remaining: Long,
            deficit: Long,
        ) {
            assertEquals(planned, summary.totalPlannedMinor, "totalPlannedMinor")
            assertEquals(spent, summary.totalSpentMinor, "totalSpentMinor")
            assertEquals(raw, summary.totalRawRemainingMinor, "totalRawRemainingMinor")
            assertEquals(overspent, summary.totalOverspentMinor, "totalOverspentMinor")
            assertEquals(unused, summary.totalUnusedMinor, "totalUnusedMinor")
            assertEquals(pool, summary.carryoverPoolMinor, "carryoverPoolMinor")
            assertEquals(used, summary.carryoverUsedMinor, "carryoverUsedMinor")
            assertEquals(remaining, summary.carryoverRemainingMinor, "carryoverRemainingMinor")
            assertEquals(deficit, summary.effectiveDeficitMinor, "effectiveDeficitMinor")
        }
    }
}

private data class ParityFixture(
    val name: String,
    val plannedByCategoryId: Map<String, Long>,
    val spentByCategoryId: Map<String, Long>,
    val carryoverPoolMinor: Long,
    val expected: BudgetSummary,
    val expectedNextMonthPool: Long? = null,
)

private object ParityFixtures {
    fun load(): List<ParityFixture> {
        val text = checkNotNull(
            ParityFixtures::class.java.classLoader.getResourceAsStream("parity-fixtures.json"),
        ) { "parity-fixtures.json missing from test resources" }
            .bufferedReader()
            .use { it.readText() }
        return ParityFixtureJson.parse(text)
    }
}

/**
 * Minimal JSON reader for parity-fixtures.json — avoids Android and keeps tests JVM-pure.
 */
private object ParityFixtureJson {
    fun parse(text: String): List<ParityFixture> {
        val root = JsonValue.parse(text) as JsonObject
        val fixtures = root.getArray("fixtures")
        return fixtures.map { el ->
            val obj = el as JsonObject
            val expectedObj = obj.getObject("expected")
            ParityFixture(
                name = obj.getString("name"),
                plannedByCategoryId = obj.getObject("plannedByCategoryId").toLongMap(),
                spentByCategoryId = obj.getObject("spentByCategoryId").toLongMap(),
                carryoverPoolMinor = obj.getLong("carryoverPoolMinor"),
                expected = BudgetSummary(
                    totalPlannedMinor = expectedObj.getLong("totalPlannedMinor"),
                    totalSpentMinor = expectedObj.getLong("totalSpentMinor"),
                    totalRawRemainingMinor = expectedObj.getLong("totalRawRemainingMinor"),
                    totalOverspentMinor = expectedObj.getLong("totalOverspentMinor"),
                    totalUnusedMinor = expectedObj.getLong("totalUnusedMinor"),
                    carryoverPoolMinor = expectedObj.getLong("carryoverPoolMinor"),
                    carryoverUsedMinor = expectedObj.getLong("carryoverUsedMinor"),
                    carryoverRemainingMinor = expectedObj.getLong("carryoverRemainingMinor"),
                    effectiveDeficitMinor = expectedObj.getLong("effectiveDeficitMinor"),
                ),
                expectedNextMonthPool = if (obj.map.containsKey("expectedNextMonthPool")) {
                    obj.getLong("expectedNextMonthPool")
                } else {
                    null
                },
            )
        }
    }

    private fun JsonObject.toLongMap(): Map<String, Long> =
        map.mapValues { (_, v) -> (v as JsonNumber).value }
}

private sealed interface JsonValue {
    companion object {
        fun parse(text: String): JsonValue = Parser(text).parseValue()
    }
}

private class JsonObject(val map: Map<String, JsonValue>) : JsonValue {
    fun getObject(key: String): JsonObject = map.getValue(key) as JsonObject
    fun getArray(key: String): List<JsonValue> = (map.getValue(key) as JsonArray).items
    fun getString(key: String): String = (map.getValue(key) as JsonString).value
    fun getLong(key: String): Long = (map.getValue(key) as JsonNumber).value
}

private class JsonArray(val items: List<JsonValue>) : JsonValue
private class JsonString(val value: String) : JsonValue
private class JsonNumber(val value: Long) : JsonValue

private class Parser(private val text: String) {
    private var i = 0

    fun parseValue(): JsonValue {
        skipWs()
        return when (val c = peek()) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> JsonString(parseString())
            else -> when {
                c == '-' || c in '0'..'9' -> JsonNumber(parseNumber())
                else -> error("Unexpected '$c' at $i")
            }
        }
    }

    private fun parseObject(): JsonObject {
        expect('{')
        skipWs()
        if (peek() == '}') {
            i++
            return JsonObject(emptyMap())
        }
        val map = linkedMapOf<String, JsonValue>()
        while (true) {
            skipWs()
            val key = parseString()
            skipWs()
            expect(':')
            map[key] = parseValue()
            skipWs()
            when (peek()) {
                ',' -> {
                    i++
                    continue
                }
                '}' -> {
                    i++
                    break
                }
                else -> error("Expected , or } at $i")
            }
        }
        return JsonObject(map)
    }

    private fun parseArray(): JsonArray {
        expect('[')
        skipWs()
        if (peek() == ']') {
            i++
            return JsonArray(emptyList())
        }
        val items = mutableListOf<JsonValue>()
        while (true) {
            items += parseValue()
            skipWs()
            when (peek()) {
                ',' -> {
                    i++
                    continue
                }
                ']' -> {
                    i++
                    break
                }
                else -> error("Expected , or ] at $i")
            }
        }
        return JsonArray(items)
    }

    private fun parseString(): String {
        expect('"')
        val start = i
        while (peek() != '"') {
            if (peek() == '\\') {
                error("Escapes not supported in parity fixtures at $i")
            }
            i++
        }
        val value = text.substring(start, i)
        i++ // closing quote
        return value
    }

    private fun parseNumber(): Long {
        val start = i
        if (peek() == '-') i++
        while (i < text.length && text[i] in '0'..'9') i++
        return text.substring(start, i).toLong()
    }

    private fun skipWs() {
        while (i < text.length && text[i].isWhitespace()) i++
    }

    private fun peek(): Char {
        check(i < text.length) { "Unexpected end of JSON" }
        return text[i]
    }

    private fun expect(c: Char) {
        check(peek() == c) { "Expected '$c' at $i but was '${peek()}'" }
        i++
    }
}
