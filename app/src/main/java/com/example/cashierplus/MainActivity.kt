package com.example.cashierplus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.cashierplus.databinding.ActivityMainBinding
import com.example.cashierplus.databinding.ItemBillRowBinding
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private lateinit var catalogManager: CatalogManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        catalogManager = CatalogManager(this)
        setupUi()
        restoreTaxUiFromViewModel()
        refreshBillUi()
    }

    private fun setupUi() {
        val unitAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            BillCalculator.SUPPORTED_UNITS
        )
        binding.spinnerItemUnit.adapter = unitAdapter

        binding.switchTax.setOnCheckedChangeListener { _, isChecked ->
            viewModel.taxEnabled = isChecked
            binding.etTaxRate.isEnabled = isChecked
            binding.etTaxRate.alpha = if (isChecked) 1.0f else 0.5f
            if (viewModel.items.isNotEmpty()) {
                refreshBillUi()
            }
        }

        binding.btnManageCatalog.setOnClickListener {
            showCatalogDialog()
        }

        binding.btnClearBill.setOnClickListener {
            if (viewModel.items.isEmpty() && binding.etTargetAmount.text.isEmpty()) {
                Toast.makeText(this, "الفاتورة فارغة بالفعل", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            viewModel.clearBill()
            binding.etTargetAmount.text.clear()
            binding.etAutoItems.text.clear()
            refreshBillUi()
            Toast.makeText(this, "تم بدء فاتورة جديدة 🗑️", Toast.LENGTH_SHORT).show()
        }

        binding.btnAutoGenerate.setOnClickListener {
            val targetStr = binding.etTargetAmount.text.toString().trim()
            if (targetStr.isEmpty()) {
                Toast.makeText(this, "أدخل المبلغ المطلوب أولاً", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val parsedTarget = BillCalculator.parsePositiveDouble(targetStr)
            if (parsedTarget == null) {
                Toast.makeText(this, "أدخل مبلغاً صحيحاً أكبر من صفر", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (!syncTaxRateOrNotify()) return@setOnClickListener
            val itemNames = BillCalculator.parseItemNames(binding.etAutoItems.text.toString())

            when (val result = viewModel.generateAutoBill(
                targetAmount = parsedTarget,
                itemNames = itemNames,
                catalog = catalogManager.getCatalog()
            )) {
                is BillResult.Error -> {
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                }
                is BillResult.Success -> {
                    refreshBillUi()
                }
            }
        }

        binding.btnAddItem.setOnClickListener {
            val name = binding.etItemName.text.toString().trim()
            val qtyStr = binding.etItemQty.text.toString().trim()
            val priceStr = binding.etItemPrice.text.toString().trim()

            if (name.isEmpty() || qtyStr.isEmpty() || priceStr.isEmpty()) {
                Toast.makeText(this, "رجاء إدخال جميع البيانات", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val qty = BillCalculator.parsePositiveDouble(qtyStr)
            val price = BillCalculator.parsePositiveDouble(priceStr)
            if (qty == null || price == null) {
                Toast.makeText(this, "الكمية والسعر يجب أن يكونا أرقاماً أكبر من صفر", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val selectedUnit = binding.spinnerItemUnit.selectedItem?.toString()
                ?: catalogManager.getCatalog()[name]?.second
                ?: "عدد"

            viewModel.addManualItem(name, qty, price, selectedUnit)
            refreshBillUi()
            Toast.makeText(this, "تم إضافة الصنف", Toast.LENGTH_SHORT).show()
            binding.etItemName.text.clear()
            binding.etItemQty.text.clear()
            binding.etItemPrice.text.clear()
        }

        binding.btnCalcManual.setOnClickListener {
            if (viewModel.items.isEmpty()) {
                Toast.makeText(this, "لا توجد أصناف لحسابها", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!syncTaxRateOrNotify()) return@setOnClickListener
            refreshBillUi()
        }

        binding.btnCopy.setOnClickListener {
            val receiptText = getShareableReceiptText() ?: return@setOnClickListener
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Receipt", receiptText)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, "تم نسخ الفاتورة 📋", Toast.LENGTH_SHORT).show()
        }

        binding.btnShare.setOnClickListener {
            val receiptText = getShareableReceiptText() ?: return@setOnClickListener
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "فاتورة كاشير بلس")
                putExtra(Intent.EXTRA_TEXT, receiptText)
            }
            startActivity(Intent.createChooser(sendIntent, "مشاركة الفاتورة عبر"))
        }

        binding.tvDevEmail.setOnClickListener {
            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:${getString(R.string.dev_email_raw)}")
                putExtra(Intent.EXTRA_SUBJECT, "Cashier Plus")
            }
            runCatching { startActivity(emailIntent) }
        }

        binding.tvDevPhone.setOnClickListener {
            val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:${getString(R.string.dev_phone_raw)}")
            }
            runCatching { startActivity(dialIntent) }
        }
    }

    private fun restoreTaxUiFromViewModel() {
        binding.switchTax.isChecked = viewModel.taxEnabled
        binding.etTaxRate.isEnabled = viewModel.taxEnabled
        binding.etTaxRate.alpha = if (viewModel.taxEnabled) 1.0f else 0.5f
        val formattedRate = String.format(Locale.US, "%.2f", viewModel.taxRatePercent)
            .trimEnd('0')
            .trimEnd('.')
        binding.etTaxRate.setText(formattedRate)
    }

    private fun getShareableReceiptText(): String? {
        if (viewModel.items.isEmpty()) {
            Toast.makeText(this, "لا توجد فاتورة حالياً", Toast.LENGTH_SHORT).show()
            return null
        }
        return binding.tvOutput.text.toString()
    }

    private fun syncTaxRateOrNotify(): Boolean {
        viewModel.taxEnabled = binding.switchTax.isChecked
        if (!viewModel.taxEnabled) return true

        val percent = BillCalculator.parseNonNegativeDouble(binding.etTaxRate.text.toString())
        if (percent == null || percent > 100.0) {
            Toast.makeText(this, "نسبة الضريبة يجب أن تكون بين 0 و 100", Toast.LENGTH_SHORT).show()
            return false
        }
        viewModel.taxRatePercent = percent
        return true
    }

    private fun refreshBillUi() {
        renderBillItems()
        val receipt = viewModel.formatReceipt()
        binding.tvOutput.text = if (receipt.isEmpty()) {
            getString(R.string.receipt_placeholder)
        } else {
            receipt
        }
    }

    private fun renderBillItems() {
        binding.itemsContainer.removeAllViews()
        val items = viewModel.items
        if (items.isEmpty()) {
            binding.tvEmptyItems.visibility = View.VISIBLE
            return
        }
        binding.tvEmptyItems.visibility = View.GONE

        val inflater = LayoutInflater.from(this)
        items.forEachIndexed { index, item ->
            val rowBinding = ItemBillRowBinding.inflate(inflater, binding.itemsContainer, false)

            val lockIcon = if (item.isLocked) " 🔒" else ""
            rowBinding.tvRowItemName.text = "${item.name}$lockIcon"
            rowBinding.tvRowItemTotal.text = "${String.format(Locale.US, "%.2f", item.total)} ج"

            val qtyText = if (BillCalculator.isIntegerUnit(item.unit)) {
                String.format(Locale.US, "%.0f", item.qty)
            } else {
                String.format(Locale.US, "%.2f", item.qty)
            }
            rowBinding.tvRowItemDetails.text =
                "الكمية: $qtyText ${item.unit}  ×  السعر: ${String.format(Locale.US, "%.2f", item.price)}"

            if (item.isLocked) {
                rowBinding.btnRowLock.text = getString(R.string.btn_row_locked)
                rowBinding.btnRowLock.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.accent_amber_dark)
                )
            } else {
                rowBinding.btnRowLock.text = getString(R.string.btn_row_lock)
                rowBinding.btnRowLock.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.accent_gray)
                )
            }

            rowBinding.btnRowEdit.setOnClickListener {
                showEditItemDialog(index)
            }

            rowBinding.btnRowLock.setOnClickListener {
                viewModel.toggleLock(index)
                refreshBillUi()
            }

            rowBinding.btnRowDelete.setOnClickListener {
                val warning = viewModel.deleteItem(index, catalogManager.getCatalog())
                if (warning != null) {
                    Toast.makeText(this, "تم الحذف (تعذرت إعادة الموازنة: $warning)", Toast.LENGTH_SHORT).show()
                }
                refreshBillUi()
            }

            binding.itemsContainer.addView(rowBinding.root)
        }
    }

    private fun showEditItemDialog(index: Int) {
        val items = viewModel.items
        if (index !in items.indices) return
        val existing = items[index]

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val etQty = EditText(this).apply {
            hint = getString(R.string.hint_item_qty)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(
                if (BillCalculator.isIntegerUnit(existing.unit)) {
                    String.format(Locale.US, "%.0f", existing.qty)
                } else {
                    String.format(Locale.US, "%.2f", existing.qty)
                }
            )
        }

        val etPrice = EditText(this).apply {
            hint = getString(R.string.hint_item_price)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(String.format(Locale.US, "%.2f", existing.price))
        }

        val spinnerUnit = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                BillCalculator.SUPPORTED_UNITS
            )
            val currentPos = BillCalculator.SUPPORTED_UNITS.indexOf(existing.unit)
            if (currentPos >= 0) setSelection(currentPos)
        }

        container.addView(etQty)
        container.addView(etPrice)
        container.addView(spinnerUnit)

        AlertDialog.Builder(this)
            .setTitle("تعديل: ${existing.name}")
            .setView(container)
            .setPositiveButton("حفظ وإعادة الحساب") { _, _ ->
                val newQty = BillCalculator.parsePositiveDouble(etQty.text.toString())
                val newPrice = BillCalculator.parsePositiveDouble(etPrice.text.toString())
                if (newQty == null || newPrice == null) {
                    Toast.makeText(this, "الكمية والسعر يجب أن يكونا أكبر من صفر", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (!syncTaxRateOrNotify()) return@setPositiveButton
                val newUnit = spinnerUnit.selectedItem?.toString() ?: existing.unit

                when (val result = viewModel.updateItemAndRebalance(
                    index = index,
                    qty = newQty,
                    price = newPrice,
                    unit = newUnit,
                    catalog = catalogManager.getCatalog()
                )) {
                    is BillResult.Error -> {
                        Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                    }
                    is BillResult.Success -> {
                        refreshBillUi()
                    }
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showCatalogDialog() {
        val catalog = catalogManager.getCatalog()
        val entries = catalog.entries.toList()
        val labels = entries.map { (name, pair) ->
            "$name — ${String.format(Locale.US, "%.2f", pair.first)} ج (${pair.second})"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("📦 كتالوج الأصناف والأسعار")
            .setItems(labels) { _, which ->
                val selected = entries[which]
                showCatalogItemEditorDialog(
                    existingName = selected.key,
                    existingPrice = selected.value.first,
                    existingUnit = selected.value.second
                )
            }
            .setPositiveButton("➕ إضافة صنف") { _, _ ->
                showCatalogItemEditorDialog(null, null, null)
            }
            .setNeutralButton("استعادة الافتراضي") { _, _ ->
                catalogManager.resetToDefault()
                Toast.makeText(this, "تمت استعادة الكتالوج الافتراضي", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showCatalogItemEditorDialog(
        existingName: String?,
        existingPrice: Double?,
        existingUnit: String?
    ) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val etName = EditText(this).apply {
            hint = getString(R.string.hint_item_name)
            setText(existingName.orEmpty())
            isEnabled = existingName == null
        }

        val etPrice = EditText(this).apply {
            hint = "السعر الافتراضي"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            if (existingPrice != null) {
                setText(String.format(Locale.US, "%.2f", existingPrice))
            }
        }

        val spinnerUnit = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                BillCalculator.SUPPORTED_UNITS
            )
            val idx = BillCalculator.SUPPORTED_UNITS.indexOf(existingUnit ?: "عدد")
            if (idx >= 0) setSelection(idx)
        }

        container.addView(etName)
        container.addView(etPrice)
        container.addView(spinnerUnit)

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existingName == null) "إضافة صنف للكتالوج" else "تعديل صنف: $existingName")
            .setView(container)
            .setPositiveButton("حفظ") { _, _ ->
                val name = etName.text.toString().trim()
                val price = BillCalculator.parsePositiveDouble(etPrice.text.toString())
                val unit = spinnerUnit.selectedItem?.toString() ?: "عدد"

                if (name.isEmpty() || price == null) {
                    Toast.makeText(this, "أدخل اسماً وسعراً صحيحاً أكبر من صفر", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                catalogManager.upsertItem(name, price, unit)
                Toast.makeText(this, "تم حفظ الصنف في الكتالوج ✅", Toast.LENGTH_SHORT).show()
                showCatalogDialog()
            }
            .setNegativeButton("إلغاء", null)

        if (existingName != null) {
            builder.setNeutralButton("حذف الصنف") { _, _ ->
                catalogManager.removeItem(existingName)
                Toast.makeText(this, "تم حذف الصنف من الكتالوج", Toast.LENGTH_SHORT).show()
                showCatalogDialog()
            }
        }

        builder.show()
    }
}
