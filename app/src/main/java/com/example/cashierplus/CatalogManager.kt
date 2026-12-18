package com.example.cashierplus

import android.content.Context
import org.json.JSONObject

class CatalogManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCatalog(): Map<String, Pair<Double, String>> {
        val raw = prefs.getString(KEY_CATALOG, null)
            ?: return BillCalculator.DEFAULT_CATALOG.toMap()

        return try {
            val json = JSONObject(raw)
            val result = linkedMapOf<String, Pair<Double, String>>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                val obj = json.optJSONObject(name) ?: continue
                val price = obj.optDouble("price", 0.0)
                val unit = obj.optString("unit", "عدد")
                if (name.isNotBlank() && price.isFinite() && price > 0.0) {
                    result[name] = Pair(price, unit)
                }
            }
            if (result.isEmpty()) BillCalculator.DEFAULT_CATALOG.toMap() else result
        } catch (_: Exception) {
            BillCalculator.DEFAULT_CATALOG.toMap()
        }
    }

    fun upsertItem(name: String, price: Double, unit: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || !price.isFinite() || price <= 0.0) return

        val updated = getCatalog().toMutableMap()
        updated[cleanName] = Pair(price, unit.ifBlank { "عدد" })
        saveCatalog(updated)
    }

    fun removeItem(name: String) {
        val updated = getCatalog().toMutableMap()
        updated.remove(name)
        saveCatalog(updated)
    }

    fun resetToDefault() {
        prefs.edit().remove(KEY_CATALOG).apply()
    }

    private fun saveCatalog(map: Map<String, Pair<Double, String>>) {
        val root = JSONObject()
        for ((name, entry) in map) {
            val itemObj = JSONObject()
            itemObj.put("price", entry.first)
            itemObj.put("unit", entry.second)
            root.put(name, itemObj)
        }
        prefs.edit().putString(KEY_CATALOG, root.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "CatalogPrefs"
        private const val KEY_CATALOG = "custom_catalog_json"
    }
}
