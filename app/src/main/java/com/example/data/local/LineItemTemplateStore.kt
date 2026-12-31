package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class LineItemTemplate(
    val id: String = UUID.randomUUID().toString(),
    val description: String,
    val defaultQuantity: Double = 1.0,
    val unitPrice: Double,
    val taxRate: Double = 21.0,
    val discountPercent: Double = 0.0
)

/**
 * Local device-only store for reusable invoice line-item templates.
 */
class LineItemTemplateStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): List<LineItemTemplate> {
        val raw = prefs.getString(KEY_TEMPLATES, null)
        if (raw.isNullOrBlank()) {
            return DEFAULT_TEMPLATES
        }
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                LineItemTemplate(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    description = o.optString("description", "").trim(),
                    defaultQuantity = o.optDouble("defaultQuantity", 1.0).coerceAtLeast(0.01),
                    unitPrice = o.optDouble("unitPrice", 0.0).coerceAtLeast(0.0),
                    taxRate = o.optDouble("taxRate", 21.0).coerceIn(0.0, 100.0),
                    discountPercent = o.optDouble("discountPercent", 0.0).coerceIn(0.0, 100.0)
                )
            }.filter { it.description.isNotBlank() }
        }.getOrElse { DEFAULT_TEMPLATES }
    }

    fun saveTemplate(template: LineItemTemplate): List<LineItemTemplate> {
        val sanitized = template.copy(
            description = template.description.trim(),
            defaultQuantity = template.defaultQuantity.coerceAtLeast(0.01),
            unitPrice = template.unitPrice.coerceAtLeast(0.0),
            taxRate = template.taxRate.coerceIn(0.0, 100.0),
            discountPercent = template.discountPercent.coerceIn(0.0, 100.0)
        )
        require(sanitized.description.isNotBlank()) { "Template description cannot be blank." }
        val existing = loadAll().filterNot {
            it.id == sanitized.id || it.description.equals(sanitized.description, ignoreCase = true)
        }
        val updated = listOf(sanitized) + existing
        persist(updated)
        return updated
    }

    fun deleteTemplate(templateId: String): List<LineItemTemplate> {
        val updated = loadAll().filterNot { it.id == templateId }
        persist(updated)
        return updated
    }

    private fun persist(templates: List<LineItemTemplate>) {
        val arr = JSONArray()
        templates.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("description", t.description)
                put("defaultQuantity", t.defaultQuantity)
                put("unitPrice", t.unitPrice)
                put("taxRate", t.taxRate)
                put("discountPercent", t.discountPercent)
            })
        }
        prefs.edit().putString(KEY_TEMPLATES, arr.toString()).apply()
    }

    companion object {
        const val PREFS_NAME = "oistars_line_item_templates_prefs"
        private const val KEY_TEMPLATES = "templates_json"

        val DEFAULT_TEMPLATES = listOf(
            LineItemTemplate(
                id = "tpl-consulting",
                description = "Senior Consulting (Hour)",
                defaultQuantity = 1.0,
                unitPrice = 125.0,
                taxRate = 21.0,
                discountPercent = 0.0
            ),
            LineItemTemplate(
                id = "tpl-retainer",
                description = "Monthly Support Retainer",
                defaultQuantity = 1.0,
                unitPrice = 850.0,
                taxRate = 21.0,
                discountPercent = 0.0
            ),
            LineItemTemplate(
                id = "tpl-dev-sprint",
                description = "Software Development Sprint",
                defaultQuantity = 1.0,
                unitPrice = 1600.0,
                taxRate = 21.0,
                discountPercent = 0.0
            ),
            LineItemTemplate(
                id = "tpl-hosting",
                description = "Managed Cloud Hosting",
                defaultQuantity = 1.0,
                unitPrice = 75.0,
                taxRate = 21.0,
                discountPercent = 0.0
            )
        )
    }
}
