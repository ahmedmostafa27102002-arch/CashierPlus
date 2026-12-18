package com.example.cashierplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BillCalculatorTest {

    @Test
    fun generateAutoBill_withValidTarget_matchesTargetAmountAndAllPositive() {
        val calculator = BillCalculator(random = Random(42))
        val target = 5000.0

        val result = calculator.generateAutoBill(target, listOf("سكر", "شاي", "بسكويت", "زيت"))
        assertTrue(result is BillResult.Success)

        val items = (result as BillResult.Success).items
        assertEquals(4, items.size)
        items.forEach { item ->
            assertTrue("Qty must be positive for ${item.name}", item.qty > 0.0)
            assertTrue("Price must be positive for ${item.name}", item.price > 0.0)
            assertTrue("Total must be positive for ${item.name}", item.total > 0.0)
            assertTrue("Qty must be finite", item.qty.isFinite())
            assertTrue("Price must be finite", item.price.isFinite())
        }

        val summary = calculator.calculateSummary(items)
        assertEquals(target, summary.grandTotal, 0.05)
    }

    @Test
    fun generateAutoBill_repeatedRunsNeverProduceNegativeOrNaN() {
        for (seed in 1..200) {
            val calculator = BillCalculator(random = Random(seed))
            val target = 50.0 + (seed * 17.3)
            val result = calculator.generateAutoBill(target, listOf("سكر", "بسكويت", "مياه", "صابون", "شاي"))
            assertTrue("Run $seed should succeed", result is BillResult.Success)
            val items = (result as BillResult.Success).items
            items.forEach { item ->
                assertTrue("Seed $seed: qty > 0", item.qty > 0.0 && item.qty.isFinite())
                assertTrue("Seed $seed: price > 0", item.price > 0.0 && item.price.isFinite())
            }
            val summary = calculator.calculateSummary(items)
            assertEquals("Seed $seed grand total mismatch", target, summary.grandTotal, 0.05)
        }
    }

    @Test
    fun generateAutoBill_emptyItems_usesDefaultItems() {
        val calculator = BillCalculator(random = Random(1))
        val result = calculator.generateAutoBill(1000.0, emptyList())
        assertTrue(result is BillResult.Success)
        val items = (result as BillResult.Success).items
        assertEquals(BillCalculator.DEFAULT_AUTO_ITEMS.size, items.size)
    }

    @Test
    fun generateAutoBill_singleItem_returnsError() {
        val calculator = BillCalculator(random = Random(1))
        val result = calculator.generateAutoBill(1000.0, listOf("سكر"))
        assertTrue(result is BillResult.Error)
    }

    @Test
    fun generateAutoBill_zeroOrNegativeTarget_returnsError() {
        val calculator = BillCalculator(random = Random(1))
        assertTrue(calculator.generateAutoBill(0.0, emptyList()) is BillResult.Error)
        assertTrue(calculator.generateAutoBill(-100.0, emptyList()) is BillResult.Error)
        assertTrue(calculator.generateAutoBill(Double.NaN, emptyList()) is BillResult.Error)
    }

    @Test
    fun rebalanceBill_preservesLockedItemAndMatchesTarget() {
        val calculator = BillCalculator(random = Random(7))
        val target = 2000.0
        val initial = (calculator.generateAutoBill(target, listOf("سكر", "شاي", "مياه")) as BillResult.Success).items

        val edited = initial.map {
            if (it.name == "سكر") it.copy(qty = 10.0, price = 40.0, isLocked = true) else it
        }

        val rebalanced = calculator.rebalanceBill(edited, target)
        assertTrue(rebalanced is BillResult.Success)
        val updatedItems = (rebalanced as BillResult.Success).items

        val lockedSugar = updatedItems.first { it.name == "سكر" }
        assertEquals(10.0, lockedSugar.qty, 0.0001)
        assertEquals(40.0, lockedSugar.price, 0.0001)
        assertTrue(lockedSugar.isLocked)

        updatedItems.forEach { item ->
            assertTrue(item.qty > 0.0 && item.qty.isFinite())
            assertTrue(item.price > 0.0 && item.price.isFinite())
        }

        val summary = calculator.calculateSummary(updatedItems)
        assertEquals(target, summary.grandTotal, 0.05)
    }

    @Test
    fun rebalanceBill_lockedItemExceedsTarget_returnsError() {
        val calculator = BillCalculator(random = Random(7))
        val items = listOf(
            BillItem("سكر", qty = 100.0, price = 50.0, unit = "كجم", isLocked = true),
            BillItem("شاي", qty = 1.0, price = 150.0, unit = "كجم", isLocked = false)
        )

        val result = calculator.rebalanceBill(items, targetAmount = 1000.0)
        assertTrue(result is BillResult.Error)
    }

    @Test
    fun rebalanceBill_unlockedItemWithZeroPrice_doesNotDivideByZero() {
        val calculator = BillCalculator(random = Random(3))
        val items = listOf(
            BillItem("صنف جديد", qty = 1.0, price = 0.0, unit = "كجم", isLocked = false),
            BillItem("سكر", qty = 2.0, price = 35.0, unit = "كجم", isLocked = true)
        )

        val result = calculator.rebalanceBill(items, targetAmount = 1000.0)
        assertTrue(result is BillResult.Success)
        val updated = (result as BillResult.Success).items
        updated.forEach {
            assertTrue(it.qty.isFinite() && it.qty > 0.0)
            assertTrue(it.price.isFinite() && it.price > 0.0)
        }
    }

    @Test
    fun parsePositiveDouble_handlesValidAndInvalidInputs() {
        assertEquals(125.5, BillCalculator.parsePositiveDouble("125.5")!!, 0.0001)
        assertEquals(125.5, BillCalculator.parsePositiveDouble(" 125,5 ")!!, 0.0001)
        assertNotNull(BillCalculator.parsePositiveDouble("125٫5"))
        assertNull(BillCalculator.parsePositiveDouble(""))
        assertNull(BillCalculator.parsePositiveDouble("."))
        assertNull(BillCalculator.parsePositiveDouble("abc"))
        assertNull(BillCalculator.parsePositiveDouble("0"))
        assertNull(BillCalculator.parsePositiveDouble("-50"))
    }

    @Test
    fun formatReceipt_formatsBothIntegerUnitsWithoutDecimalsAndUsesUsLocale() {
        val calculator = BillCalculator()
        val items = listOf(
            BillItem("بسكويت", qty = 3.0, price = 5.0, unit = "عدد", isLocked = true),
            BillItem("قلم", qty = 2.0, price = 10.0, unit = "قطعة", isLocked = false),
            BillItem("سكر", qty = 1.5, price = 35.0, unit = "كجم", isLocked = false)
        )

        val receipt = calculator.formatReceipt(items)
        assertTrue(receipt.contains("الكمية: 3 عدد | السعر: 5.00"))
        assertTrue(receipt.contains("الكمية: 2 قطعة | السعر: 10.00"))
        assertTrue(receipt.contains("الكمية: 1.50 كجم | السعر: 35.00"))
        assertTrue(receipt.contains("🔒"))
        assertTrue(receipt.contains("الضريبة (14%):"))
    }

    @Test
    fun generateAutoBill_withZeroTaxRate_matchesTargetWithoutTax() {
        val calculator = BillCalculator(random = Random(11))
        val target = 1500.0
        val result = calculator.generateAutoBill(
            targetAmount = target,
            rawItemNames = listOf("سكر", "شاي", "مياه"),
            taxRateOverride = 0.0
        )
        assertTrue(result is BillResult.Success)
        val items = (result as BillResult.Success).items
        val summary = calculator.calculateSummary(items, taxRateOverride = 0.0)
        assertEquals(0.0, summary.tax, 0.0001)
        assertEquals(target, summary.subtotal, 0.05)
        assertEquals(target, summary.grandTotal, 0.05)

        val receipt = calculator.formatReceipt(items, taxRateOverride = 0.0)
        assertTrue(receipt.contains("الضريبة: معفى (0%)"))
    }

    @Test
    fun generateAutoBill_withCustomCatalog_usesCustomPriceAndUnit() {
        val calculator = BillCalculator(random = Random(5))
        val customCatalog = mapOf(
            "بن" to Pair(250.0, "كجم"),
            "عصير" to Pair(20.0, "لتر")
        )
        val result = calculator.generateAutoBill(
            targetAmount = 1000.0,
            rawItemNames = listOf("بن", "عصير"),
            taxRateOverride = 0.05,
            catalogOverride = customCatalog
        )
        assertTrue(result is BillResult.Success)
        val items = (result as BillResult.Success).items
        assertEquals("كجم", items[0].unit)
        assertEquals("لتر", items[1].unit)
        val summary = calculator.calculateSummary(items, taxRateOverride = 0.05)
        assertEquals(1000.0, summary.grandTotal, 0.05)
    }
}
