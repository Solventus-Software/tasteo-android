package com.tasteo.pos

import org.json.JSONObject

/**
 * Data class for invoice print requests from the Tasteo web app.
 *
 * The React app sends pre-formatted invoice content as a string, ready to print.
 * This class extracts that content from the JSON payload.
 *
 * Expected JSON format:
 * ```json
 * {
 *   "type": "invoice",
 *   "content": "    FACTURA SIMPLIFICADA\n...",
 *   "invoiceNumber": "FS2026-000001"
 * }
 * ```
 */
data class InvoicePrintData(
    val content: String,
    val invoiceNumber: String
) {
    companion object {
        const val TYPE = "invoice"

        /**
         * Parses InvoicePrintData from a JSON string.
         *
         * @param jsonString The JSON string to parse
         * @return InvoicePrintData instance
         * @throws org.json.JSONException if JSON is malformed or missing required fields
         */
        fun fromJson(jsonString: String): InvoicePrintData {
            val json = JSONObject(jsonString)
            return InvoicePrintData(
                content = json.getString("content"),
                invoiceNumber = json.getString("invoiceNumber")
            )
        }
    }
}
