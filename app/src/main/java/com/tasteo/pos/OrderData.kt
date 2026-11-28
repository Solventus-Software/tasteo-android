package com.tasteo.pos

import org.json.JSONException
import org.json.JSONObject

/**
 * Data classes representing order information from the Tasteo web app.
 * Used for parsing JSON order data and generating ESC/POS receipts.
 */

/**
 * Represents an option/modifier for an order item.
 * Example: "Sin hielo" (No ice), "Extra queso" (Extra cheese)
 */
data class ItemOption(
    val name: String
) {
    companion object {
        /**
         * Parses an ItemOption from a JSON object.
         * @param json The JSON object with a "name" field
         * @return ItemOption instance
         * @throws JSONException if required fields are missing
         */
        fun fromJson(json: JSONObject): ItemOption {
            return ItemOption(
                name = json.getString("name")
            )
        }
    }
}

/**
 * Represents a single item in an order.
 */
data class OrderItem(
    val name: String,
    val quantity: Int,
    val unitPrice: Double,
    val totalPrice: Double,
    val options: List<ItemOption> = emptyList()
) {
    companion object {
        /**
         * Parses an OrderItem from a JSON object.
         * @param json The JSON object with item fields
         * @return OrderItem instance
         * @throws JSONException if required fields are missing or invalid
         */
        fun fromJson(json: JSONObject): OrderItem {
            val options = mutableListOf<ItemOption>()
            if (json.has("options")) {
                val optionsArray = json.getJSONArray("options")
                for (i in 0 until optionsArray.length()) {
                    options.add(ItemOption.fromJson(optionsArray.getJSONObject(i)))
                }
            }

            return OrderItem(
                name = json.getString("name"),
                quantity = json.getInt("quantity"),
                unitPrice = json.getDouble("unitPrice"),
                totalPrice = json.getDouble("totalPrice"),
                options = options
            )
        }
    }
}

/**
 * Represents a complete order from the Tasteo web app.
 * Contains restaurant info, order details, and line items.
 */
data class OrderData(
    val orderCode: String,
    val orderDate: String,
    val restaurantName: String,
    val restaurantAddress: String,
    val items: List<OrderItem>,
    val total: Double,
    val paymentMethod: String
) {
    companion object {
        /**
         * Parses OrderData from a JSON string.
         *
         * Expected JSON format:
         * ```json
         * {
         *   "orderCode": "ABC123",
         *   "orderDate": "2026-02-04T12:30:00Z",
         *   "restaurantName": "Mi Restaurante",
         *   "restaurantAddress": "Calle Principal 123",
         *   "items": [
         *     {
         *       "name": "Hamburguesa",
         *       "quantity": 2,
         *       "unitPrice": 6.00,
         *       "totalPrice": 12.00,
         *       "options": [{ "name": "Extra queso" }]
         *     }
         *   ],
         *   "total": 12.00,
         *   "paymentMethod": "card"
         * }
         * ```
         *
         * @param jsonString The JSON string to parse
         * @return OrderData instance
         * @throws JSONException if JSON is malformed or missing required fields
         */
        fun fromJson(jsonString: String): OrderData {
            val json = JSONObject(jsonString)

            val items = mutableListOf<OrderItem>()
            val itemsArray = json.getJSONArray("items")
            for (i in 0 until itemsArray.length()) {
                items.add(OrderItem.fromJson(itemsArray.getJSONObject(i)))
            }

            return OrderData(
                orderCode = json.getString("orderCode"),
                orderDate = json.getString("orderDate"),
                restaurantName = json.getString("restaurantName"),
                restaurantAddress = json.getString("restaurantAddress"),
                items = items,
                total = json.getDouble("total"),
                paymentMethod = json.getString("paymentMethod")
            )
        }
    }
}
