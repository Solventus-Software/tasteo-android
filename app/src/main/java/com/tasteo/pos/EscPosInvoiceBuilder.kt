package com.tasteo.pos

import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * ESC/POS invoice builder for thermal printers.
 *
 * Converts InvoiceData to ESC/POS byte commands for USB thermal printers.
 * Prints Spanish-style invoices (Factura Simplificada and Rectificativa). This is a
 * print layout only: it is not certified for Verifactu or TicketBAI, and whoever runs
 * Tasteo is responsible for their tax obligations.
 *
 * Character encoding: Uses Windows-1252 with ESC/POS codepage 16 for Spanish characters and € symbol.
 *
 * Layout, following the content RD 1619/2012 lists for simplified invoices:
 * - FACTURA SIMPLIFICADA header (centered, bold, large)
 * - Issuer data: Name, NIF, Address, City, Postal Code
 * - Invoice number, Date (DD/MM/YYYY), Time (HH:MM)
 * - Items with quantity, description, and price
 * - VAT breakdown: Base amount, VAT rate %, VAT amount, TOTAL
 * - Hash code (last 8 chars) for chain verification
 * - For rectificatives: original invoice reference and reason
 */
class EscPosInvoiceBuilder {

    private val output = ByteArrayOutputStream()

    companion object {
        // Receipt paper width in characters (80mm paper = 48 chars)
        const val PAPER_WIDTH_CHARS = 48
    }

    /**
     * Data class representing a Spanish tax-compliant invoice for printing.
     *
     * All monetary amounts are in cents for precision.
     */
    data class InvoiceData(
        // Invoice identification
        val invoiceNumber: String,
        val invoiceDate: String, // 'YYYY-MM-DD' format
        val invoiceTime: String, // 'HH:MM:SS' format
        val documentType: DocumentType,

        // Issuer (restaurant) data
        val issuerName: String,
        val issuerNif: String,
        val issuerAddress: String,
        val issuerCity: String,
        val issuerPostalCode: String,

        // Invoice items
        val items: List<InvoiceItem>,

        // Tax breakdown (all in cents)
        val baseAmount: Int,
        val vatRate: Double, // VAT rate as decimal (e.g., 0.10 for 10%)
        val vatAmount: Int,
        val totalAmount: Int,

        // Hash chain verification
        val invoiceHash: String,

        // Rectificative invoice fields (optional)
        val rectifies: String? = null,
        val rectificationReason: String? = null
    )

    data class InvoiceItem(
        val name: String,
        val quantity: Int,
        val unitPrice: Int, // In cents
        val totalPrice: Int // In cents
    )

    enum class DocumentType {
        SIMPLIFIED,
        RECTIFICATIVE
    }

    /**
     * Builds a complete invoice receipt from invoice data.
     *
     * Receipt structure:
     * 1. RESET - Initialize printer
     * 2. Document type header (FACTURA SIMPLIFICADA/RECTIFICATIVA)
     * 3. Separator line
     * 4. Issuer block (name, NIF, address)
     * 5. Separator line
     * 6. Invoice number, date, time
     * 7. Rectification info (if applicable)
     * 8. Separator line
     * 9. Items header (CONCEPTO / IMPORTE)
     * 10. Items list with quantities and prices
     * 11. Separator line
     * 12. VAT breakdown (Base, IVA %, Total)
     * 13. Hash code (last 8 chars)
     * 14. Footer message
     * 15. Paper cut
     *
     * @param invoiceData The invoice to generate a receipt for
     * @return ByteArray of ESC/POS commands ready to send to printer
     */
    fun buildReceipt(invoiceData: InvoiceData): ByteArray {
        output.reset()

        // Initialize printer and set character encoding
        writeBytes(EscPosBuilder.RESET)
        writeBytes(EscPosBuilder.SELECT_LATIN1)

        // Document type header
        printHeader(invoiceData.documentType)

        // Issuer block
        printIssuerBlock(invoiceData)

        // Invoice identification
        printInvoiceInfo(invoiceData)

        // Rectification info (if applicable)
        if (invoiceData.documentType == DocumentType.RECTIFICATIVE && invoiceData.rectifies != null) {
            printRectificationInfo(invoiceData.rectifies, invoiceData.rectificationReason)
        }

        // Items
        printItems(invoiceData.items)

        // VAT breakdown and total
        printVatBreakdown(invoiceData)

        // Hash code
        printHashCode(invoiceData.invoiceHash)

        // Footer
        printFooter()

        // Cut paper
        lineFeed(3) // Feed paper before cutting
        writeBytes(EscPosBuilder.CUT_PAPER)

        return output.toByteArray()
    }

    private fun printHeader(documentType: DocumentType) {
        writeBytes(EscPosBuilder.ALIGN_CENTER)
        writeBytes(EscPosBuilder.SIZE_BIG)
        writeBytes(EscPosBuilder.BOLD_ON)

        when (documentType) {
            DocumentType.SIMPLIFIED -> printLine("FACTURA SIMPLIFICADA")
            DocumentType.RECTIFICATIVE -> printLine("FACTURA RECTIFICATIVA")
        }

        writeBytes(EscPosBuilder.BOLD_OFF)
        writeBytes(EscPosBuilder.SIZE_NORMAL)

        printSeparator('=')
        lineFeed()
    }

    private fun printIssuerBlock(invoiceData: InvoiceData) {
        writeBytes(EscPosBuilder.ALIGN_CENTER)

        // Restaurant name - bold
        writeBytes(EscPosBuilder.BOLD_ON)
        printLine(invoiceData.issuerName)
        writeBytes(EscPosBuilder.BOLD_OFF)

        // NIF
        printLine("NIF: ${invoiceData.issuerNif}")

        // Address
        printLine(invoiceData.issuerAddress)

        // Postal code and city
        printLine("${invoiceData.issuerPostalCode} ${invoiceData.issuerCity}")

        lineFeed()
        printSeparator('-')
    }

    private fun printInvoiceInfo(invoiceData: InvoiceData) {
        writeBytes(EscPosBuilder.ALIGN_LEFT)
        lineFeed()

        // Invoice number
        writeBytes(EscPosBuilder.BOLD_ON)
        printText("Factura: ")
        writeBytes(EscPosBuilder.BOLD_OFF)
        printLine(invoiceData.invoiceNumber)

        // Date and time
        val formattedDate = formatDateSpanish(invoiceData.invoiceDate)
        val formattedTime = invoiceData.invoiceTime.take(5) // HH:MM from HH:MM:SS
        printLine("Fecha: $formattedDate  Hora: $formattedTime")

        lineFeed()
    }

    private fun printRectificationInfo(originalInvoice: String, reason: String?) {
        printSeparator('-')
        lineFeed()

        writeBytes(EscPosBuilder.ALIGN_LEFT)
        writeBytes(EscPosBuilder.BOLD_ON)
        printText("Rectifica a: ")
        writeBytes(EscPosBuilder.BOLD_OFF)
        printLine(originalInvoice)

        if (!reason.isNullOrBlank()) {
            printText("Motivo: ")
            printLine(reason)
        }

        lineFeed()
    }

    private fun printItems(items: List<InvoiceItem>) {
        printSeparator('-')

        // Items header
        writeBytes(EscPosBuilder.ALIGN_LEFT)
        writeBytes(EscPosBuilder.BOLD_ON)
        printLine(formatLeftRight("CONCEPTO", "IMPORTE"))
        writeBytes(EscPosBuilder.BOLD_OFF)

        printSeparator('-')

        // Items list
        for (item in items) {
            val itemLine = formatItemLine(item.quantity, item.name, item.totalPrice)
            printLine(itemLine)
        }

        lineFeed()
    }

    private fun printVatBreakdown(invoiceData: InvoiceData) {
        printSeparator('-')

        writeBytes(EscPosBuilder.ALIGN_LEFT)

        // Base amount
        printLine(formatLeftRight("Base Imponible:", formatCurrency(invoiceData.baseAmount)))

        // VAT rate and amount
        val vatRatePercent = (invoiceData.vatRate * 100).toInt()
        printLine(formatLeftRight("IVA ($vatRatePercent%):", formatCurrency(invoiceData.vatAmount)))

        printSeparator('=')

        // Total - bold and larger
        writeBytes(EscPosBuilder.SIZE_DOUBLE_HEIGHT)
        writeBytes(EscPosBuilder.BOLD_ON)
        printLine(formatLeftRight("TOTAL:", formatCurrency(invoiceData.totalAmount)))
        writeBytes(EscPosBuilder.BOLD_OFF)
        writeBytes(EscPosBuilder.SIZE_NORMAL)

        printSeparator('=')
    }

    private fun printHashCode(invoiceHash: String) {
        lineFeed()
        writeBytes(EscPosBuilder.ALIGN_CENTER)

        // Extract last 8 characters and uppercase
        val hashCode = invoiceHash.takeLast(8).uppercase(Locale.ROOT)
        printLine("Cod: $hashCode")

        lineFeed()
    }

    private fun printFooter() {
        printSeparator('-')
        writeBytes(EscPosBuilder.ALIGN_CENTER)
        writeBytes(EscPosBuilder.BOLD_ON)
        printLine("Gracias por su visita")
        writeBytes(EscPosBuilder.BOLD_OFF)
        lineFeed()
    }

    private fun printSeparator(char: Char = '-') {
        printLine(char.toString().repeat(PAPER_WIDTH_CHARS))
    }

    /**
     * Formats an item line with quantity, name, and price.
     * Uses space padding to align price on the right.
     *
     * Example output: "2x Hamburguesa              12.00 €"
     */
    private fun formatItemLine(quantity: Int, name: String, totalPriceCents: Int): String {
        val prefix = if (quantity > 1) "${quantity}x " else ""
        val price = formatCurrency(totalPriceCents)

        // Calculate available space for the name
        val availableWidth = PAPER_WIDTH_CHARS - prefix.length - price.length - 1

        val truncatedName = if (name.length > availableWidth) {
            // Use "..." instead of "…" (unicode ellipsis) for ISO-8859-1 compatibility
            name.take(availableWidth - 2) + ".."
        } else {
            name
        }

        val padding = " ".repeat(maxOf(1, PAPER_WIDTH_CHARS - prefix.length - truncatedName.length - price.length))

        return "$prefix$truncatedName$padding$price"
    }

    /**
     * Formats a line with left and right aligned text.
     */
    private fun formatLeftRight(left: String, right: String): String {
        val availableSpace = PAPER_WIDTH_CHARS - right.length - 1
        val truncatedLeft = if (left.length > availableSpace) {
            left.take(availableSpace)
        } else {
            left
        }
        val spaces = PAPER_WIDTH_CHARS - truncatedLeft.length - right.length
        return truncatedLeft + " ".repeat(maxOf(1, spaces)) + right
    }

    /**
     * Formats a currency amount from cents to Spanish format (X.XX €)
     */
    private fun formatCurrency(cents: Int): String {
        val euros = cents / 100.0
        return String.format(Locale.US, "%.2f €", euros)
    }

    /**
     * Formats a date string from 'YYYY-MM-DD' to 'DD/MM/YYYY'
     */
    private fun formatDateSpanish(dateStr: String): String {
        return try {
            val parts = dateStr.split("-")
            if (parts.size == 3) {
                "${parts[2]}/${parts[1]}/${parts[0]}"
            } else {
                dateStr
            }
        } catch (e: Exception) {
            dateStr
        }
    }

    private fun printLine(text: String) {
        printText(text)
        lineFeed()
    }

    private fun printText(text: String) {
        // Use ISO-8859-1 (Latin-1) encoding for Spanish characters
        // Replace Euro symbol with CP858 byte (0xD5) since € is not in ISO-8859-1
        output.write(encodeForPrinter(text))
    }

    /**
     * Encodes text for ESC/POS printer using Windows-1252 codepage.
     *
     * Codepage 16 on ESC/POS printers maps to Windows-1252, where Euro is at byte 0x80.
     * Java's built-in Windows-1252 charset handles this correctly.
     */
    private fun encodeForPrinter(text: String): ByteArray {
        return text.toByteArray(java.nio.charset.Charset.forName("windows-1252"))
    }

    private fun lineFeed(count: Int = 1) {
        repeat(count) {
            output.write(EscPosBuilder.LF.toInt())
        }
    }

    private fun writeBytes(bytes: ByteArray) {
        output.write(bytes)
    }
}
