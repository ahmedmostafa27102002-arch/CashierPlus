package com.example.cashierplus

import java.util.Locale
import kotlin.math.floor
import kotlin.math.round
import kotlin.random.Random

data class BillItem(
    val name: String,
    val qty: Double,
    val price: Double,
    val unit: String,
    val isLocked: Boolean = false
) {
    val total: Double
        get() = qty * price
}

data class BillSummary(
    val subtotal: Double,
    val tax: Double,
    val grandTotal: Double
)

sealed class BillResult {
    data class Success(val items: List<BillItem>) : BillResult()
    data class Error(val message: String) : BillResult()
}

class BillCalculator(
    private val catalog: Map<String, Pair<Double, String>> = DEFAULT_CATALOG,
    private val random: Random = Random.Default,
    private val taxRate: Double = DEFAULT_TAX_RATE
) {

    fun generateAutoBill(
        targetAmount: Double,
        rawItemNames: List<String>,
        taxRateOverride: Double = taxRate,
        catalogOverride: Map<String, Pair<Double, String>> = catalog
    ): BillResult {
        if (!targetAmount.isFinite() || targetAmount <= 0.0) {
            return BillResult.Error("المبلغ المطلوب يجب أن يكون أكبر من صفر")
        }
        val safeTaxRate = taxRateOverride.takeIf { it.isFinite() && it >= 0.0 }
            ?: return BillResult.Error("نسبة الضريبة غير صالحة")

        val itemNames = rawItemNames.map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { DEFAULT_AUTO_ITEMS }

        if (itemNames.size < 2) {
            return BillResult.Error("اكتب صنفين على الأقل لتوزيع سليم")
        }

        val targetSubtotal = targetAmount / (1.0 + safeTaxRate)
        val initialItems = itemNames.map { name ->
            val catalogEntry = catalogOverride[name]
            val basePrice = catalogEntry?.first?.takeIf { it.isFinite() && it > 0.0 }
                ?: (10.0 + random.nextInt(30))
            val unit = catalogEntry?.second ?: "عدد"
            BillItem(name = name, qty = 1.0, price = basePrice, unit = unit, isLocked = false)
        }

        return distributeBudget(initialItems, targetSubtotal, catalogOverride)
    }

    fun rebalanceBill(
        items: List<BillItem>,
        targetAmount: Double,
        taxRateOverride: Double = taxRate,
        catalogOverride: Map<String, Pair<Double, String>> = catalog
    ): BillResult {
        if (items.isEmpty()) {
            return BillResult.Error("لا توجد أصناف لإعادة حسابها")
        }
        if (!targetAmount.isFinite() || targetAmount <= 0.0) {
            return BillResult.Success(items)
        }
        val safeTaxRate = taxRateOverride.takeIf { it.isFinite() && it >= 0.0 }
            ?: return BillResult.Error("نسبة الضريبة غير صالحة")

        val targetSubtotal = targetAmount / (1.0 + safeTaxRate)
        val lockedTotal = items.filter { it.isLocked }.sumOf { it.total }
        val remainingBudget = targetSubtotal - lockedTotal

        if (remainingBudget < -EPSILON) {
            return BillResult.Error("خطأ: قيمة الأصناف المعدلة تخطت إجمالي الفاتورة!")
        }

        val unlockedItems = items.filter { !it.isLocked }
        if (unlockedItems.isEmpty()) {
            return BillResult.Success(items)
        }

        if (remainingBudget <= EPSILON) {
            return BillResult.Error("خطأ: لم يتبقَ مبلغ كافٍ لباقي الأصناف في الفاتورة!")
        }

        return when (val distributed = distributeBudget(unlockedItems, remainingBudget, catalogOverride)) {
            is BillResult.Error -> distributed
            is BillResult.Success -> {
                val updatedUnlocked = distributed.items.iterator()
                val merged = items.map { item ->
                    if (item.isLocked) item else updatedUnlocked.next()
                }
                BillResult.Success(merged)
            }
        }
    }

    private fun distributeBudget(
        unlockedItems: List<BillItem>,
        totalBudget: Double,
        activeCatalog: Map<String, Pair<Double, String>>
    ): BillResult {
        if (unlockedItems.isEmpty()) {
            return BillResult.Success(emptyList())
        }
        if (!totalBudget.isFinite() || totalBudget <= 0.0) {
            return BillResult.Error("المبلغ المتاح للتوزيع غير صالح")
        }

        var remaining = totalBudget
        val result = mutableListOf<BillItem>()

        for (i in 0 until unlockedItems.size - 1) {
            val item = unlockedItems[i]
            val itemsLeft = unlockedItems.size - i
            val avg = remaining / itemsLeft

            // Keep factor in [0.6, 1.2] so at least 40% of remaining budget stays for subsequent items.
            val factor = 0.6 + (random.nextDouble() * 0.6)
            val minBudget = avg * 0.4
            val maxBudget = minOf(avg * 1.2, remaining * 0.7)
            val itemBudget = (avg * factor).coerceIn(minBudget, maxBudget)

            val allocated = allocateItem(item, itemBudget, roundPriceDown = true, activeCatalog)
            val safeAllocated = if (allocated.total > 0.0 && allocated.total < remaining) {
                allocated
            } else {
                allocateItem(item, itemBudget, roundPriceDown = false, activeCatalog)
            }

            remaining -= safeAllocated.total
            result.add(safeAllocated)
        }

        val lastItem = unlockedItems.last()
        result.add(allocateItem(lastItem, remaining, roundPriceDown = false, activeCatalog))

        return BillResult.Success(result)
    }

    private fun allocateItem(
        item: BillItem,
        budget: Double,
        roundPriceDown: Boolean,
        activeCatalog: Map<String, Pair<Double, String>>
    ): BillItem {
        val safeBasePrice = (activeCatalog[item.name]?.first ?: item.price)
            .takeIf { it.isFinite() && it > 0.0 } ?: 10.0

        return if (isIntegerUnit(item.unit)) {
            val qty = maxOf(1.0, round(budget / safeBasePrice))
            val rawPrice = budget / qty
            val price = if (roundPriceDown) {
                floorTo2Decimals(rawPrice).takeIf { it > 0.0 } ?: rawPrice
            } else {
                rawPrice
            }
            item.copy(qty = qty, price = price)
        } else {
            val price = safeBasePrice
            val rawQty = budget / price
            val qty = if (roundPriceDown) {
                floorTo2Decimals(rawQty).takeIf { it > 0.0 } ?: rawQty
            } else {
                rawQty
            }
            item.copy(qty = qty, price = price)
        }
    }

    fun calculateSummary(items: List<BillItem>, taxRateOverride: Double = taxRate): BillSummary {
        val safeTaxRate = taxRateOverride.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val subtotal = items.sumOf { it.total }
        val tax = subtotal * safeTaxRate
        val grandTotal = subtotal + tax
        return BillSummary(subtotal = subtotal, tax = tax, grandTotal = grandTotal)
    }

    fun formatReceipt(items: List<BillItem>, taxRateOverride: Double = taxRate): String {
        if (items.isEmpty()) return ""

        val safeTaxRate = taxRateOverride.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val summary = calculateSummary(items, safeTaxRate)
        val taxPercent = String.format(Locale.US, "%.2f", safeTaxRate * 100.0)
            .trimEnd('0')
            .trimEnd('.')

        return buildString {
            append("================================\n")
            append(" فاتورة كاشير بلس \n")
            append("================================\n\n")

            for (item in items) {
                val lockSymbol = if (item.isLocked) " 🔒" else ""
                append("الصنف: ${item.name}$lockSymbol\n")

                val qtyFormatted = if (isIntegerUnit(item.unit)) {
                    String.format(Locale.US, "%.0f", item.qty)
                } else {
                    String.format(Locale.US, "%.2f", item.qty)
                }
                val priceFormatted = String.format(Locale.US, "%.2f", item.price)
                val totalFormatted = String.format(Locale.US, "%.2f", item.total)

                append("الكمية: $qtyFormatted ${item.unit} | السعر: $priceFormatted\n")
                append("الإجمالي: $totalFormatted\n")
                append("--------------------------------\n")
            }

            append("\nإجمالي (بدون ضريبة): ${String.format(Locale.US, "%.2f", summary.subtotal)}\n")
            if (safeTaxRate > 0.0) {
                append("الضريبة ($taxPercent%): ${String.format(Locale.US, "%.2f", summary.tax)}\n")
            } else {
                append("الضريبة: معفى (0%)\n")
            }
            append("الإجمالي النهائي: ${String.format(Locale.US, "%.2f", summary.grandTotal)}\n")
        }
    }

    companion object {
        const val DEFAULT_TAX_RATE = 0.14
        private const val EPSILON = 1e-6

        val DEFAULT_AUTO_ITEMS = listOf("سكر", "شاي", "مياه", "بسكويت")

        val SUPPORTED_UNITS = listOf("عدد", "قطعة", "كجم", "لتر")

        val DEFAULT_CATALOG: Map<String, Pair<Double, String>> = mapOf(
            "سكر" to Pair(35.0, "كجم"),
            "شاي" to Pair(150.0, "كجم"),
            "ارز" to Pair(30.0, "كجم"),
            "مكرونة" to Pair(25.0, "كجم"),
            "زيت" to Pair(60.0, "لتر"),
            "بسكويت" to Pair(5.0, "عدد"),
            "مكنسة يد" to Pair(45.0, "عدد"),
            "صابون" to Pair(15.0, "عدد"),
            "مياه" to Pair(5.0, "عدد")
        )

        fun isIntegerUnit(unit: String): Boolean = unit == "عدد" || unit == "قطعة"

        fun parsePositiveDouble(raw: String): Double? {
            val normalized = raw.trim().replace("٫", ".").replace(",", ".")
            val value = normalized.toDoubleOrNull() ?: return null
            return value.takeIf { it.isFinite() && it > 0.0 }
        }

        fun parseNonNegativeDouble(raw: String): Double? {
            val normalized = raw.trim().replace("٫", ".").replace(",", ".")
            val value = normalized.toDoubleOrNull() ?: return null
            return value.takeIf { it.isFinite() && it >= 0.0 }
        }

        fun parseItemNames(raw: String): List<String> {
            return raw.replace("،", ",")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }

        private fun floorTo2Decimals(value: Double): Double = floor(value * 100.0) / 100.0
    }
}
