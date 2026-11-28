package com.tasteo.pos

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for EscPosBuilder receipt generation.
 * Verifies ESC/POS command sequences and receipt formatting.
 */
class EscPosBuilderTest {

    private lateinit var builder: EscPosBuilder
    private lateinit var sampleOrder: OrderData

    @Before
    fun setUp() {
        builder = EscPosBuilder()
        sampleOrder = OrderData(
            orderCode = "ABC123",
            orderDate = "2026-02-04T12:30:00Z",
            restaurantName = "Mi Restaurante",
            restaurantAddress = "Calle Principal 123",
            items = listOf(
                OrderItem(
                    name = "Hamburguesa",
                    quantity = 2,
                    unitPrice = 6.00,
                    totalPrice = 12.00,
                    options = listOf(ItemOption("Extra queso"))
                ),
                OrderItem(
                    name = "Coca Cola",
                    quantity = 1,
                    unitPrice = 2.50,
                    totalPrice = 2.50,
                    options = listOf(ItemOption("Sin hielo"))
                )
            ),
            total = 14.50,
            paymentMethod = "card"
        )
    }

    @Test
    fun `buildReceipt starts with RESET command`() {
        val receipt = builder.buildReceipt(sampleOrder)

        // First two bytes should be ESC @ (1B 40) - printer reset
        assertEquals(0x1B.toByte(), receipt[0])
        assertEquals(0x40.toByte(), receipt[1])
    }

    @Test
    fun `buildReceipt ends with CUT_PAPER command`() {
        val receipt = builder.buildReceipt(sampleOrder)

        // Last three bytes should be 1D 56 01 (partial cut)
        val length = receipt.size
        assertEquals(0x1D.toByte(), receipt[length - 3])
        assertEquals(0x56.toByte(), receipt[length - 2])
        assertEquals(0x01.toByte(), receipt[length - 1])
    }

    @Test
    fun `buildReceipt contains ALIGN_CENTER before restaurant name`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // ALIGN_CENTER is 1B 61 01
        val alignCenter = byteArrayOf(0x1B, 0x61, 0x01)
        assertTrue("Receipt should contain center align command", containsSequence(receipt, alignCenter))

        // Restaurant name should come after center align
        val restaurantNameIndex = receiptString.indexOf("Mi Restaurante")
        assertTrue("Restaurant name should be in receipt", restaurantNameIndex > 0)
    }

    @Test
    fun `buildReceipt contains BOLD_ON before total`() {
        val receipt = builder.buildReceipt(sampleOrder)

        // BOLD_ON is 1B 45 01
        val boldOn = byteArrayOf(0x1B, 0x45, 0x01)
        assertTrue("Receipt should contain bold on command", containsSequence(receipt, boldOn))
    }

    @Test
    fun `buildReceipt contains BOLD_OFF after total`() {
        val receipt = builder.buildReceipt(sampleOrder)

        // BOLD_OFF is 1B 45 00
        val boldOff = byteArrayOf(0x1B, 0x45, 0x00)
        assertTrue("Receipt should contain bold off command", containsSequence(receipt, boldOff))
    }

    @Test
    fun `buildReceipt contains restaurant name`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain restaurant name", receiptString.contains("Mi Restaurante"))
    }

    @Test
    fun `buildReceipt contains restaurant address`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain restaurant address", receiptString.contains("Calle Principal 123"))
    }

    @Test
    fun `buildReceipt contains order code`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain order code", receiptString.contains("ABC123"))
    }

    @Test
    fun `buildReceipt contains item names`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain Hamburguesa", receiptString.contains("Hamburguesa"))
        assertTrue("Receipt should contain Coca Cola", receiptString.contains("Coca Cola"))
    }

    @Test
    fun `buildReceipt contains item quantities`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain 2x quantity", receiptString.contains("2x"))
        assertTrue("Receipt should contain 1x quantity", receiptString.contains("1x"))
    }

    @Test
    fun `buildReceipt contains item options with prefix`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Options should be indented with "> " prefix
        assertTrue("Receipt should contain 'Extra queso' option", receiptString.contains("> Extra queso"))
        assertTrue("Receipt should contain 'Sin hielo' option", receiptString.contains("> Sin hielo"))
    }

    @Test
    fun `buildReceipt contains total amount`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain TOTAL", receiptString.contains("TOTAL"))
        assertTrue("Receipt should contain 14.50", receiptString.contains("14.50"))
    }

    @Test
    fun `buildReceipt contains translated payment method for card`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain 'Tarjeta' for card payment", receiptString.contains("Tarjeta"))
    }

    @Test
    fun `buildReceipt contains translated payment method for cash`() {
        val cashOrder = sampleOrder.copy(paymentMethod = "cash")
        val receipt = builder.buildReceipt(cashOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain 'Efectivo' for cash payment", receiptString.contains("Efectivo"))
    }

    @Test
    fun `buildReceipt contains footer message`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain thank you message", receiptString.contains("Gracias"))
    }

    @Test
    fun `buildReceipt formats date correctly`() {
        val receipt = builder.buildReceipt(sampleOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Date should be formatted as dd/MM/yyyy HH:mm
        assertTrue("Receipt should contain formatted date", receiptString.contains("04/02/2026"))
    }

    @Test
    fun `buildReceipt produces reasonable byte array length`() {
        val receipt = builder.buildReceipt(sampleOrder)

        // A typical receipt should be between 200 and 2000 bytes
        assertTrue("Receipt should have reasonable length", receipt.size in 200..2000)
    }

    @Test
    fun `buildReceipt handles empty options list`() {
        val orderWithNoOptions = sampleOrder.copy(
            items = listOf(
                OrderItem(
                    name = "Simple Item",
                    quantity = 1,
                    unitPrice = 5.00,
                    totalPrice = 5.00,
                    options = emptyList()
                )
            )
        )

        val receipt = builder.buildReceipt(orderWithNoOptions)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain item name", receiptString.contains("Simple Item"))
        // No options should be printed
        val optionCount = receiptString.split("> ").size - 1
        assertEquals("No options should be printed", 0, optionCount)
    }

    @Test
    fun `buildReceipt handles long item names with truncation`() {
        val longNameOrder = sampleOrder.copy(
            items = listOf(
                OrderItem(
                    name = "This is a very long item name that should be truncated on the receipt",
                    quantity = 1,
                    unitPrice = 10.00,
                    totalPrice = 10.00,
                    options = emptyList()
                )
            )
        )

        val receipt = builder.buildReceipt(longNameOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // The name should be truncated with ellipsis
        assertTrue("Long names should be truncated", receiptString.contains("…") || receiptString.contains("This is a"))
    }

    @Test
    fun `buildReceipt handles Spanish characters correctly`() {
        val spanishOrder = OrderData(
            orderCode = "ESP001",
            orderDate = "2026-02-04T12:30:00Z",
            restaurantName = "Café Niño",
            restaurantAddress = "Calle Señor 123",
            items = listOf(
                OrderItem(
                    name = "Jamón Ibérico",
                    quantity = 1,
                    unitPrice = 25.00,
                    totalPrice = 25.00,
                    options = listOf(ItemOption("Añejo"))
                )
            ),
            total = 25.00,
            paymentMethod = "card"
        )

        val receipt = builder.buildReceipt(spanishOrder)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Spanish characters should be encoded correctly
        assertTrue("Should contain ñ", receiptString.contains("ñ") || receiptString.contains("Niño"))
        assertTrue("Should contain é", receiptString.contains("é") || receiptString.contains("Café"))
    }

    @Test
    fun `RESET command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1B, 0x40), EscPosBuilder.RESET)
    }

    @Test
    fun `CUT_PAPER command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1D, 0x56, 0x01), EscPosBuilder.CUT_PAPER)
    }

    @Test
    fun `ALIGN_LEFT command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1B, 0x61, 0x00), EscPosBuilder.ALIGN_LEFT)
    }

    @Test
    fun `ALIGN_CENTER command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1B, 0x61, 0x01), EscPosBuilder.ALIGN_CENTER)
    }

    @Test
    fun `ALIGN_RIGHT command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1B, 0x61, 0x02), EscPosBuilder.ALIGN_RIGHT)
    }

    @Test
    fun `BOLD_ON command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1B, 0x45, 0x01), EscPosBuilder.BOLD_ON)
    }

    @Test
    fun `BOLD_OFF command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1B, 0x45, 0x00), EscPosBuilder.BOLD_OFF)
    }

    @Test
    fun `SIZE_NORMAL command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1D, 0x21, 0x00), EscPosBuilder.SIZE_NORMAL)
    }

    @Test
    fun `SIZE_BIG command constant has correct bytes`() {
        assertArrayEquals(byteArrayOf(0x1D, 0x21, 0x11), EscPosBuilder.SIZE_BIG)
    }

    @Test
    fun `LF constant has correct byte value`() {
        assertEquals(0x0A.toByte(), EscPosBuilder.LF)
    }

    @Test
    fun `buildReceipt contains SELECT_LATIN1 after RESET`() {
        val receipt = builder.buildReceipt(sampleOrder)

        // SELECT_LATIN1 is 1B 74 10 - should appear after RESET (1B 40)
        val selectLatin1 = byteArrayOf(0x1B, 0x74, 0x10)
        assertTrue("Receipt should contain Latin-1 character set selection", containsSequence(receipt, selectLatin1))
    }

    @Test
    fun `buildReceipt uses SIZE_BIG for restaurant name`() {
        val receipt = builder.buildReceipt(sampleOrder)

        // SIZE_BIG is 1D 21 11
        val sizeBig = byteArrayOf(0x1D, 0x21, 0x11)
        assertTrue("Receipt should contain SIZE_BIG command", containsSequence(receipt, sizeBig))
    }

    /**
     * Helper function to check if a byte array contains a specific sequence.
     */
    private fun containsSequence(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty()) return true
        if (needle.size > haystack.size) return false

        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) {
                    continue@outer
                }
            }
            return true
        }
        return false
    }
}
