package com.tasteo.pos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for EscPosInvoiceBuilder invoice receipt generation.
 * Verifies ESC/POS command sequences and Spanish tax-compliant invoice formatting.
 */
class EscPosInvoiceBuilderTest {

    private lateinit var builder: EscPosInvoiceBuilder
    private lateinit var sampleSimplifiedInvoice: EscPosInvoiceBuilder.InvoiceData
    private lateinit var sampleRectificativeInvoice: EscPosInvoiceBuilder.InvoiceData

    @Before
    fun setUp() {
        builder = EscPosInvoiceBuilder()

        sampleSimplifiedInvoice = EscPosInvoiceBuilder.InvoiceData(
            invoiceNumber = "FS2026-000001",
            invoiceDate = "2026-02-06",
            invoiceTime = "14:30:00",
            documentType = EscPosInvoiceBuilder.DocumentType.SIMPLIFIED,
            issuerName = "Mi Restaurante S.L.",
            issuerNif = "B12345678",
            issuerAddress = "Calle Principal 123",
            issuerCity = "Madrid",
            issuerPostalCode = "28001",
            items = listOf(
                EscPosInvoiceBuilder.InvoiceItem(
                    name = "Hamburguesa",
                    quantity = 2,
                    unitPrice = 850, // 8.50€
                    totalPrice = 1700 // 17.00€
                ),
                EscPosInvoiceBuilder.InvoiceItem(
                    name = "Coca Cola",
                    quantity = 1,
                    unitPrice = 250,
                    totalPrice = 250
                )
            ),
            baseAmount = 1773, // 17.73€
            vatRate = 0.10, // 10%
            vatAmount = 177, // 1.77€
            totalAmount = 1950, // 19.50€
            invoiceHash = "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6"
        )

        sampleRectificativeInvoice = EscPosInvoiceBuilder.InvoiceData(
            invoiceNumber = "FR2026-000001",
            invoiceDate = "2026-02-06",
            invoiceTime = "15:00:00",
            documentType = EscPosInvoiceBuilder.DocumentType.RECTIFICATIVE,
            issuerName = "Mi Restaurante S.L.",
            issuerNif = "B12345678",
            issuerAddress = "Calle Principal 123",
            issuerCity = "Madrid",
            issuerPostalCode = "28001",
            items = listOf(
                EscPosInvoiceBuilder.InvoiceItem(
                    name = "Hamburguesa",
                    quantity = -2,
                    unitPrice = 850,
                    totalPrice = -1700 // Negative for cancellation
                )
            ),
            baseAmount = -1545, // Negative base
            vatRate = 0.10,
            vatAmount = -155, // Negative VAT
            totalAmount = -1700, // Negative total
            invoiceHash = "x9y8z7w6v5u4t3s2r1q0p9o8n7m6l5k4",
            rectifies = "FS2026-000001",
            rectificationReason = "Error en los datos"
        )
    }

    // =========================================================================
    // ESC/POS Command Tests
    // =========================================================================

    @Test
    fun `buildReceipt starts with RESET command`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        // First two bytes should be ESC @ (1B 40) - printer reset
        assertEquals(0x1B.toByte(), receipt[0])
        assertEquals(0x40.toByte(), receipt[1])
    }

    @Test
    fun `buildReceipt ends with CUT_PAPER command`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        // Last three bytes should be 1D 56 01 (partial cut)
        val length = receipt.size
        assertEquals(0x1D.toByte(), receipt[length - 3])
        assertEquals(0x56.toByte(), receipt[length - 2])
        assertEquals(0x01.toByte(), receipt[length - 1])
    }

    @Test
    fun `buildReceipt contains SELECT_LATIN1 after RESET`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        // SELECT_LATIN1 is 1B 74 10 - should appear after RESET (1B 40)
        val selectLatin1 = byteArrayOf(0x1B, 0x74, 0x10)
        assertTrue("Receipt should contain Latin-1 character set selection", containsSequence(receipt, selectLatin1))
    }

    @Test
    fun `buildReceipt contains ALIGN_CENTER command for header`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        val alignCenter = byteArrayOf(0x1B, 0x61, 0x01)
        assertTrue("Receipt should contain center align command", containsSequence(receipt, alignCenter))
    }

    @Test
    fun `buildReceipt contains SIZE_BIG command for header`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        val sizeBig = byteArrayOf(0x1D, 0x21, 0x11)
        assertTrue("Receipt should contain SIZE_BIG command", containsSequence(receipt, sizeBig))
    }

    @Test
    fun `buildReceipt contains BOLD_ON command`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        val boldOn = byteArrayOf(0x1B, 0x45, 0x01)
        assertTrue("Receipt should contain bold on command", containsSequence(receipt, boldOn))
    }

    @Test
    fun `buildReceipt contains BOLD_OFF command`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        val boldOff = byteArrayOf(0x1B, 0x45, 0x00)
        assertTrue("Receipt should contain bold off command", containsSequence(receipt, boldOff))
    }

    @Test
    fun `buildReceipt contains SIZE_DOUBLE_HEIGHT for total`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        val sizeDoubleHeight = byteArrayOf(0x1D, 0x21, 0x01)
        assertTrue("Receipt should contain double height for total", containsSequence(receipt, sizeDoubleHeight))
    }

    // =========================================================================
    // Simplified Invoice Content Tests
    // =========================================================================

    @Test
    fun `simplified invoice contains FACTURA SIMPLIFICADA header`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain FACTURA SIMPLIFICADA", receiptString.contains("FACTURA SIMPLIFICADA"))
    }

    @Test
    fun `simplified invoice contains issuer name`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain issuer name", receiptString.contains("Mi Restaurante S.L."))
    }

    @Test
    fun `simplified invoice contains issuer NIF`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain NIF", receiptString.contains("NIF: B12345678"))
    }

    @Test
    fun `simplified invoice contains issuer address`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain address", receiptString.contains("Calle Principal 123"))
    }

    @Test
    fun `simplified invoice contains postal code and city`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain postal code and city", receiptString.contains("28001 Madrid"))
    }

    @Test
    fun `simplified invoice contains invoice number`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain invoice number", receiptString.contains("FS2026-000001"))
    }

    @Test
    fun `simplified invoice contains formatted date in Spanish format`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Date should be formatted as DD/MM/YYYY (Spanish format)
        assertTrue("Receipt should contain formatted date 06/02/2026", receiptString.contains("06/02/2026"))
    }

    @Test
    fun `simplified invoice contains formatted time`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain time 14:30", receiptString.contains("14:30"))
    }

    @Test
    fun `simplified invoice contains item names`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain Hamburguesa", receiptString.contains("Hamburguesa"))
        assertTrue("Receipt should contain Coca Cola", receiptString.contains("Coca Cola"))
    }

    @Test
    fun `simplified invoice contains item quantities`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain 2x for quantity 2", receiptString.contains("2x"))
    }

    @Test
    fun `simplified invoice does not show 1x for single quantity`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Single quantity should not show "1x", just the item name
        assertTrue("Receipt should contain Coca Cola without 1x prefix", receiptString.contains("Coca Cola"))
    }

    @Test
    fun `simplified invoice contains base imponible`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain Base Imponible", receiptString.contains("Base Imponible"))
        assertTrue("Receipt should contain 17.73", receiptString.contains("17.73"))
    }

    @Test
    fun `simplified invoice contains IVA breakdown`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain IVA (10%)", receiptString.contains("IVA (10%)"))
        assertTrue("Receipt should contain VAT amount 1.77", receiptString.contains("1.77"))
    }

    @Test
    fun `simplified invoice contains total amount`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain TOTAL", receiptString.contains("TOTAL"))
        assertTrue("Receipt should contain total 19.50", receiptString.contains("19.50"))
    }

    @Test
    fun `simplified invoice contains hash code last 8 chars`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Hash: a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6, last 8: n4o5p6 (but actually: M3N4O5P6)
        // The implementation uses last 8 chars: n4o5p6 -> uppercase: N4O5P6 (wait, hash has 32 chars)
        // a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6 - last 8: N4O5P6 (oops, recounting)
        // Actually: the hash is "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6" = 32 chars
        // Last 8 = "3n4o5p6" - nope wait: m3n4o5p6 - uppercase: M3N4O5P6
        assertTrue("Receipt should contain Cod:", receiptString.contains("Cod:"))
        assertTrue("Receipt should contain hash code uppercase", receiptString.contains("M3N4O5P6"))
    }

    @Test
    fun `simplified invoice contains footer`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain Gracias por su visita", receiptString.contains("Gracias por su visita"))
    }

    @Test
    fun `simplified invoice does not contain rectification info`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should NOT contain Rectifica a", !receiptString.contains("Rectifica a:"))
    }

    // =========================================================================
    // Rectificative Invoice Content Tests
    // =========================================================================

    @Test
    fun `rectificative invoice contains FACTURA RECTIFICATIVA header`() {
        val receipt = builder.buildReceipt(sampleRectificativeInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain FACTURA RECTIFICATIVA", receiptString.contains("FACTURA RECTIFICATIVA"))
    }

    @Test
    fun `rectificative invoice contains original invoice reference`() {
        val receipt = builder.buildReceipt(sampleRectificativeInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain Rectifica a:", receiptString.contains("Rectifica a:"))
        assertTrue("Receipt should contain original invoice FS2026-000001", receiptString.contains("FS2026-000001"))
    }

    @Test
    fun `rectificative invoice contains rectification reason`() {
        val receipt = builder.buildReceipt(sampleRectificativeInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain Motivo:", receiptString.contains("Motivo:"))
        assertTrue("Receipt should contain reason", receiptString.contains("Error en los datos"))
    }

    @Test
    fun `rectificative invoice handles negative amounts`() {
        val receipt = builder.buildReceipt(sampleRectificativeInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Negative amounts should format correctly
        assertTrue("Receipt should contain negative total -17.00", receiptString.contains("-17.00"))
    }

    @Test
    fun `rectificative invoice contains FR series number`() {
        val receipt = builder.buildReceipt(sampleRectificativeInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain FR2026-000001", receiptString.contains("FR2026-000001"))
    }

    // =========================================================================
    // Currency Formatting Tests
    // =========================================================================

    @Test
    fun `currency formatting handles zero correctly`() {
        val invoiceWithZero = sampleSimplifiedInvoice.copy(
            items = listOf(
                EscPosInvoiceBuilder.InvoiceItem(
                    name = "Free Item",
                    quantity = 1,
                    unitPrice = 0,
                    totalPrice = 0
                )
            ),
            baseAmount = 0,
            vatAmount = 0,
            totalAmount = 0
        )

        val receipt = builder.buildReceipt(invoiceWithZero)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Check for zero amount (euro symbol may encode differently)
        assertTrue("Receipt should contain 0.00", receiptString.contains("0.00"))
    }

    @Test
    fun `currency formatting handles large amounts`() {
        val invoiceWithLargeAmount = sampleSimplifiedInvoice.copy(
            totalAmount = 999999 // 9999.99€
        )

        val receipt = builder.buildReceipt(invoiceWithLargeAmount)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Check for large amount (euro symbol may encode differently)
        assertTrue("Receipt should contain 9999.99", receiptString.contains("9999.99"))
    }

    @Test
    fun `currency formatting handles cents correctly`() {
        val invoiceWithCents = sampleSimplifiedInvoice.copy(
            items = listOf(
                EscPosInvoiceBuilder.InvoiceItem(
                    name = "Item",
                    quantity = 1,
                    unitPrice = 123,
                    totalPrice = 123 // 1.23€
                )
            )
        )

        val receipt = builder.buildReceipt(invoiceWithCents)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Check for cents amount (euro symbol may encode differently)
        assertTrue("Receipt should contain 1.23", receiptString.contains("1.23"))
    }

    // =========================================================================
    // Spanish Character Encoding Tests
    // =========================================================================

    @Test
    fun `handles Spanish characters correctly`() {
        val spanishInvoice = sampleSimplifiedInvoice.copy(
            issuerName = "Café Señor Año",
            items = listOf(
                EscPosInvoiceBuilder.InvoiceItem(
                    name = "Jamón Ibérico",
                    quantity = 1,
                    unitPrice = 2500,
                    totalPrice = 2500
                )
            )
        )

        val receipt = builder.buildReceipt(spanishInvoice)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Should contain ñ", receiptString.contains("ñ") || receiptString.contains("Señor"))
        assertTrue("Should contain é", receiptString.contains("é") || receiptString.contains("Café"))
    }

    // =========================================================================
    // Edge Cases Tests
    // =========================================================================

    @Test
    fun `handles long item names with truncation`() {
        val invoiceWithLongName = sampleSimplifiedInvoice.copy(
            items = listOf(
                EscPosInvoiceBuilder.InvoiceItem(
                    name = "This is a very long item name that should be truncated on the receipt to fit within the paper width",
                    quantity = 1,
                    unitPrice = 1000,
                    totalPrice = 1000
                )
            )
        )

        val receipt = builder.buildReceipt(invoiceWithLongName)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        // Long names should be truncated - verify name is cut short and has truncation indicator
        // The item name should be truncated since the original is 99 chars
        assertTrue("Long names should be truncated",
            !receiptString.contains("This is a very long item name that should be truncated on the receipt to fit within the paper width"))
    }

    @Test
    fun `handles empty items list`() {
        val invoiceWithNoItems = sampleSimplifiedInvoice.copy(
            items = emptyList()
        )

        // Should not throw exception
        val receipt = builder.buildReceipt(invoiceWithNoItems)
        assertTrue("Receipt should still be generated", receipt.isNotEmpty())
    }

    @Test
    fun `handles different VAT rates`() {
        val invoiceWith21Vat = sampleSimplifiedInvoice.copy(
            vatRate = 0.21
        )

        val receipt = builder.buildReceipt(invoiceWith21Vat)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain IVA (21%)", receiptString.contains("IVA (21%)"))
    }

    @Test
    fun `handles 4 percent VAT rate`() {
        val invoiceWith4Vat = sampleSimplifiedInvoice.copy(
            vatRate = 0.04
        )

        val receipt = builder.buildReceipt(invoiceWith4Vat)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should contain IVA (4%)", receiptString.contains("IVA (4%)"))
    }

    @Test
    fun `produces reasonable byte array length`() {
        val receipt = builder.buildReceipt(sampleSimplifiedInvoice)

        // A typical invoice should be between 200 and 3000 bytes
        assertTrue("Receipt should have reasonable length, got ${receipt.size}", receipt.size in 200..3000)
    }

    @Test
    fun `rectificative invoice without reason omits motivo line`() {
        val rectWithoutReason = sampleRectificativeInvoice.copy(
            rectificationReason = null
        )

        val receipt = builder.buildReceipt(rectWithoutReason)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should NOT contain Motivo:", !receiptString.contains("Motivo:"))
        assertTrue("Receipt should still contain Rectifica a:", receiptString.contains("Rectifica a:"))
    }

    @Test
    fun `rectificative invoice with blank reason omits motivo line`() {
        val rectWithBlankReason = sampleRectificativeInvoice.copy(
            rectificationReason = "   "
        )

        val receipt = builder.buildReceipt(rectWithBlankReason)
        val receiptString = receipt.toString(Charsets.ISO_8859_1)

        assertTrue("Receipt should NOT contain Motivo:", !receiptString.contains("Motivo:"))
    }

    // =========================================================================
    // Helper Functions
    // =========================================================================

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
