package com.tasteo.pos

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for OrderData JSON parsing.
 */
class OrderDataTest {

    @Test
    fun `fromJson parses valid order JSON correctly`() {
        val json = """
            {
                "orderCode": "ABC123",
                "orderDate": "2026-02-04T12:30:00Z",
                "restaurantName": "Mi Restaurante",
                "restaurantAddress": "Calle Principal 123",
                "items": [
                    {
                        "name": "Hamburguesa",
                        "quantity": 2,
                        "unitPrice": 6.00,
                        "totalPrice": 12.00
                    }
                ],
                "total": 12.00,
                "paymentMethod": "card"
            }
        """.trimIndent()

        val order = OrderData.fromJson(json)

        assertEquals("ABC123", order.orderCode)
        assertEquals("2026-02-04T12:30:00Z", order.orderDate)
        assertEquals("Mi Restaurante", order.restaurantName)
        assertEquals("Calle Principal 123", order.restaurantAddress)
        assertEquals(1, order.items.size)
        assertEquals(12.00, order.total, 0.01)
        assertEquals("card", order.paymentMethod)
    }

    @Test
    fun `fromJson parses items with options correctly`() {
        val json = """
            {
                "orderCode": "XYZ789",
                "orderDate": "2026-02-04T14:00:00Z",
                "restaurantName": "Test Restaurant",
                "restaurantAddress": "Test Address",
                "items": [
                    {
                        "name": "Coca Cola",
                        "quantity": 1,
                        "unitPrice": 2.50,
                        "totalPrice": 2.50,
                        "options": [
                            { "name": "Sin hielo" },
                            { "name": "Con limon" }
                        ]
                    }
                ],
                "total": 2.50,
                "paymentMethod": "cash"
            }
        """.trimIndent()

        val order = OrderData.fromJson(json)

        assertEquals(1, order.items.size)
        val item = order.items[0]
        assertEquals("Coca Cola", item.name)
        assertEquals(1, item.quantity)
        assertEquals(2.50, item.unitPrice, 0.01)
        assertEquals(2.50, item.totalPrice, 0.01)
        assertEquals(2, item.options.size)
        assertEquals("Sin hielo", item.options[0].name)
        assertEquals("Con limon", item.options[1].name)
    }

    @Test
    fun `fromJson parses multiple items correctly`() {
        val json = """
            {
                "orderCode": "MULTI001",
                "orderDate": "2026-02-04T15:30:00Z",
                "restaurantName": "Multi Item Restaurant",
                "restaurantAddress": "456 Food Street",
                "items": [
                    {
                        "name": "Pizza",
                        "quantity": 1,
                        "unitPrice": 15.00,
                        "totalPrice": 15.00
                    },
                    {
                        "name": "Pasta",
                        "quantity": 2,
                        "unitPrice": 10.00,
                        "totalPrice": 20.00
                    },
                    {
                        "name": "Tiramisu",
                        "quantity": 1,
                        "unitPrice": 5.00,
                        "totalPrice": 5.00
                    }
                ],
                "total": 40.00,
                "paymentMethod": "online"
            }
        """.trimIndent()

        val order = OrderData.fromJson(json)

        assertEquals(3, order.items.size)
        assertEquals("Pizza", order.items[0].name)
        assertEquals("Pasta", order.items[1].name)
        assertEquals("Tiramisu", order.items[2].name)
        assertEquals(40.00, order.total, 0.01)
    }

    @Test
    fun `fromJson parses item without options correctly`() {
        val json = """
            {
                "orderCode": "NO_OPT",
                "orderDate": "2026-02-04T16:00:00Z",
                "restaurantName": "Simple Restaurant",
                "restaurantAddress": "789 Simple St",
                "items": [
                    {
                        "name": "Water",
                        "quantity": 3,
                        "unitPrice": 1.00,
                        "totalPrice": 3.00
                    }
                ],
                "total": 3.00,
                "paymentMethod": "cash"
            }
        """.trimIndent()

        val order = OrderData.fromJson(json)

        assertEquals(1, order.items.size)
        assertTrue("Options should be empty when not provided", order.items[0].options.isEmpty())
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws on missing orderCode`() {
        val json = """
            {
                "orderDate": "2026-02-04T12:30:00Z",
                "restaurantName": "Test",
                "restaurantAddress": "Test",
                "items": [],
                "total": 0.00,
                "paymentMethod": "cash"
            }
        """.trimIndent()

        OrderData.fromJson(json)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws on missing items array`() {
        val json = """
            {
                "orderCode": "TEST",
                "orderDate": "2026-02-04T12:30:00Z",
                "restaurantName": "Test",
                "restaurantAddress": "Test",
                "total": 0.00,
                "paymentMethod": "cash"
            }
        """.trimIndent()

        OrderData.fromJson(json)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws on malformed JSON`() {
        val json = "{ this is not valid json"
        OrderData.fromJson(json)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws on empty string`() {
        OrderData.fromJson("")
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws on item missing name`() {
        val json = """
            {
                "orderCode": "TEST",
                "orderDate": "2026-02-04T12:30:00Z",
                "restaurantName": "Test",
                "restaurantAddress": "Test",
                "items": [
                    {
                        "quantity": 1,
                        "unitPrice": 5.00,
                        "totalPrice": 5.00
                    }
                ],
                "total": 5.00,
                "paymentMethod": "cash"
            }
        """.trimIndent()

        OrderData.fromJson(json)
    }

    @Test
    fun `OrderItem data class holds correct values`() {
        val options = listOf(ItemOption("Extra cheese"), ItemOption("No onions"))
        val item = OrderItem(
            name = "Burger",
            quantity = 2,
            unitPrice = 8.50,
            totalPrice = 17.00,
            options = options
        )

        assertEquals("Burger", item.name)
        assertEquals(2, item.quantity)
        assertEquals(8.50, item.unitPrice, 0.01)
        assertEquals(17.00, item.totalPrice, 0.01)
        assertEquals(2, item.options.size)
        assertEquals("Extra cheese", item.options[0].name)
    }

    @Test
    fun `ItemOption data class holds correct name`() {
        val option = ItemOption("Sin hielo")
        assertEquals("Sin hielo", option.name)
    }

    @Test
    fun `fromJson handles decimal precision correctly`() {
        val json = """
            {
                "orderCode": "DECIMAL",
                "orderDate": "2026-02-04T12:30:00Z",
                "restaurantName": "Precision Restaurant",
                "restaurantAddress": "123 Math St",
                "items": [
                    {
                        "name": "Item with decimals",
                        "quantity": 3,
                        "unitPrice": 3.33,
                        "totalPrice": 9.99
                    }
                ],
                "total": 9.99,
                "paymentMethod": "card"
            }
        """.trimIndent()

        val order = OrderData.fromJson(json)

        assertEquals(3.33, order.items[0].unitPrice, 0.001)
        assertEquals(9.99, order.items[0].totalPrice, 0.001)
        assertEquals(9.99, order.total, 0.001)
    }

    @Test
    fun `fromJson handles Spanish characters in names`() {
        val json = """
            {
                "orderCode": "ESPAÑOL",
                "orderDate": "2026-02-04T12:30:00Z",
                "restaurantName": "Café Español",
                "restaurantAddress": "Calle Niño 123",
                "items": [
                    {
                        "name": "Jamón Ibérico",
                        "quantity": 1,
                        "unitPrice": 25.00,
                        "totalPrice": 25.00,
                        "options": [
                            { "name": "Añejo" }
                        ]
                    }
                ],
                "total": 25.00,
                "paymentMethod": "card"
            }
        """.trimIndent()

        val order = OrderData.fromJson(json)

        assertEquals("Café Español", order.restaurantName)
        assertEquals("Calle Niño 123", order.restaurantAddress)
        assertEquals("Jamón Ibérico", order.items[0].name)
        assertEquals("Añejo", order.items[0].options[0].name)
    }
}
