package com.example.cashierplus

import androidx.lifecycle.ViewModel

class MainViewModel(
    private val billCalculator: BillCalculator = BillCalculator()
) : ViewModel() {

    private val _items = mutableListOf<BillItem>()
    val items: List<BillItem>
        get() = _items.toList()

    var targetAmount: Double = 0.0
        private set

    var taxEnabled: Boolean = true
    var taxRatePercent: Double = 14.0

    fun currentTaxRate(): Double = if (taxEnabled) taxRatePercent / 100.0 else 0.0

    fun generateAutoBill(
        targetAmount: Double,
        itemNames: List<String>,
        catalog: Map<String, Pair<Double, String>>
    ): BillResult {
        val result = billCalculator.generateAutoBill(
            targetAmount = targetAmount,
            rawItemNames = itemNames,
            taxRateOverride = currentTaxRate(),
            catalogOverride = catalog
        )
        if (result is BillResult.Success) {
            this.targetAmount = targetAmount
            _items.clear()
            _items.addAll(result.items)
        }
        return result
    }

    fun addManualItem(name: String, qty: Double, price: Double, unit: String) {
        _items.add(BillItem(name = name, qty = qty, price = price, unit = unit, isLocked = true))
    }

    fun updateItemAndRebalance(
        index: Int,
        qty: Double,
        price: Double,
        unit: String,
        catalog: Map<String, Pair<Double, String>>
    ): BillResult {
        if (index !in _items.indices) {
            return BillResult.Error("الصنف غير موجود في الفاتورة!")
        }
        val candidateItems = _items.toMutableList()
        candidateItems[index] = candidateItems[index].copy(
            qty = qty,
            price = price,
            unit = unit,
            isLocked = true
        )

        val result = billCalculator.rebalanceBill(
            items = candidateItems,
            targetAmount = targetAmount,
            taxRateOverride = currentTaxRate(),
            catalogOverride = catalog
        )
        if (result is BillResult.Success) {
            _items.clear()
            _items.addAll(result.items)
        }
        return result
    }

    fun toggleLock(index: Int) {
        if (index !in _items.indices) return
        val current = _items[index]
        _items[index] = current.copy(isLocked = !current.isLocked)
    }

    fun deleteItem(
        index: Int,
        catalog: Map<String, Pair<Double, String>>
    ): String? {
        if (index !in _items.indices) return null

        val candidateItems = _items.toMutableList()
        candidateItems.removeAt(index)

        if (candidateItems.isEmpty()) {
            clearBill()
            return null
        }

        if (targetAmount > 0.0 && candidateItems.any { !it.isLocked }) {
            return when (val result = billCalculator.rebalanceBill(
                items = candidateItems,
                targetAmount = targetAmount,
                taxRateOverride = currentTaxRate(),
                catalogOverride = catalog
            )) {
                is BillResult.Error -> {
                    _items.clear()
                    _items.addAll(candidateItems)
                    result.message
                }
                is BillResult.Success -> {
                    _items.clear()
                    _items.addAll(result.items)
                    null
                }
            }
        }

        _items.clear()
        _items.addAll(candidateItems)
        return null
    }

    fun clearBill() {
        _items.clear()
        targetAmount = 0.0
    }

    fun formatReceipt(): String {
        if (_items.isEmpty()) return ""
        return billCalculator.formatReceipt(_items, currentTaxRate())
    }
}
