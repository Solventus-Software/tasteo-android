package com.tasteo.pos

import org.json.JSONObject

/**
 * Data class for pre-invoice (La Cuenta) print requests from the Tasteo web app.
 *
 * The React app sends pre-formatted pre-invoice content as a string, ready to print.
 * A pre-invoice is NOT a legal invoice - it's a customer preview of what they'll pay.
 *
 * Expected JSON format:
 * ```json
 * {
 *   "type": "pre-invoice",
 *   "content": "        LA CUENTA\n...",
 *   "tableNumber": "5"
 * }
 * ```
 */
data class PreInvoicePrintData(
    val content: String,
    val tableNumber: String
) {
    companion object {
        const val TYPE = "pre-invoice"

        /**
         * Parses PreInvoicePrintData from a JSON string.
         *
         * @param jsonString The JSON string to parse
         * @return PreInvoicePrintData instance
         * @throws org.json.JSONException if JSON is malformed or missing required fields
         */
        fun fromJson(jsonString: String): PreInvoicePrintData {
            val json = JSONObject(jsonString)
            return PreInvoicePrintData(
                content = json.getString("content"),
                tableNumber = json.getString("tableNumber")
            )
        }
    }
}
