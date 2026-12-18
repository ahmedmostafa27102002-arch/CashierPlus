package com.example.cashierplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MainViewModelTest {

    @Test
    fun viewModel_autoGenerate_edit_toggleLock_delete_clear_flow() {
        val vm = MainViewModel(BillCalculator(random = Random(9)))
        val catalog = BillCalculator.DEFAULT_CATALOG

        val gen = vm.generateAutoBill(2000.0, listOf("سكر", "شاي", "مياه"), catalog)
        assertTrue(gen is BillResult.Success)
        assertEquals(3, vm.items.size)
        assertEquals(2000.0, vm.targetAmount, 0.001)

        // Toggle lock
        assertFalse(vm.items[0].isLocked)
        vm.toggleLock(0)
        assertTrue(vm.items[0].isLocked)

        // Edit item and rebalance
        val edited = vm.updateItemAndRebalance(0, qty = 5.0, price = 40.0, unit = "كجم", catalog = catalog)
        assertTrue(edited is BillResult.Success)
        assertEquals(5.0, vm.items[0].qty, 0.001)
        assertEquals(40.0, vm.items[0].price, 0.001)
        assertTrue(vm.items[0].isLocked)

        // Delete item and rebalance
        val deleteWarning = vm.deleteItem(1, catalog)
        assertNull(deleteWarning)
        assertEquals(2, vm.items.size)

        // Disable tax and check formatted receipt
        vm.taxEnabled = false
        assertTrue(vm.formatReceipt().contains("الضريبة: معفى (0%)"))

        // Clear bill
        vm.clearBill()
        assertTrue(vm.items.isEmpty())
        assertEquals(0.0, vm.targetAmount, 0.001)
        assertEquals("", vm.formatReceipt())
    }
}
