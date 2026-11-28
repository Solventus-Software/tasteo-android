package com.tasteo.pos

import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * ESC/POS receipt builder for thermal printers.
 *
 * Converts OrderData to ESC/POS byte commands for USB thermal printers.
 * Uses standard ESC/POS command sequences for text formatting, alignment,
 * and paper control.
 *
 * Character encoding: Uses Windows-1252 with ESC/POS codepage 16 for Spanish characters and € symbol.
 */
class EscPosBuilder {

    private val output = ByteArrayOutputStream()
    private val currencyFormat = NumberFormat.getCurrencyInstance(Locale("es", "ES")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }

    companion object {
        // Printer initialization
        val RESET = byteArrayOf(0x1B, 0x40)

        // Line feed
        const val LF: Byte = 0x0A

        // Paper cut (partial cut)
        val CUT_PAPER = byteArrayOf(0x1D, 0x56, 0x01)

        // Text alignment
        val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
        val ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
        val ALIGN_RIGHT = byteArrayOf(0x1B, 0x61, 0x02)

        // Text style - bold
        val BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
        val BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)

        // Font size (height/width multipliers)
        val SIZE_NORMAL = byteArrayOf(0x1D, 0x21, 0x00)
        val SIZE_DOUBLE_HEIGHT = byteArrayOf(0x1D, 0x21, 0x01)
        val SIZE_DOUBLE_WIDTH = byteArrayOf(0x1D, 0x21, 0x10)
        val SIZE_BIG = byteArrayOf(0x1D, 0x21, 0x11) // Double height and width

        // Character set for Spanish with Euro support (Windows-1252)
        val SELECT_LATIN1 = byteArrayOf(0x1B, 0x74, 0x10) // ESC t 16 = Windows-1252 (Euro at 0x80)

        // Receipt paper width in characters (typical 58mm paper = 32 chars, 80mm = 48 chars)
        const val PAPER_WIDTH_CHARS = 32

        // Option prefix for indented items
        const val OPTION_PREFIX = "  > "

        // Date format for receipt display
        private val RECEIPT_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    }

    /**
     * Builds a complete receipt from order data.
     *
     * Receipt structure:
     * 1. RESET - Initialize printer
     * 2. Restaurant name (centered, bold, large)
     * 3. Restaurant address (centered)
     * 4. Separator line
     * 5. Order code and date
     * 6. Separator line
     * 7. Items list with quantities and prices
     * 8. Item options (indented)
     * 9. Separator line
     * 10. Total (bold)
     * 11. Payment method
     * 12. Footer message (centered)
     * 13. Paper cut
     *
     * @param orderData The order to generate a receipt for
     * @return ByteArray of ESC/POS commands ready to send to printer
     */
    fun buildReceipt(orderData: OrderData): ByteArray {
        output.reset()

        // Initialize printer and set character encoding
        writeBytes(RESET)
        writeBytes(SELECT_LATIN1)

        // Restaurant header
        printHeader(orderData.restaurantName, orderData.restaurantAddress)

        // Order info
        printOrderInfo(orderData.orderCode, orderData.orderDate)

        // Items
        printItems(orderData.items)

        // Total
        printTotal(orderData.total, orderData.paymentMethod)

        // Footer
        printFooter()

        // Cut paper
        lineFeed(3) // Feed paper before cutting
        writeBytes(CUT_PAPER)

        return output.toByteArray()
    }

    private fun printHeader(restaurantName: String, address: String) {
        // Restaurant name - centered, bold, large
        writeBytes(ALIGN_CENTER)
        writeBytes(SIZE_BIG)
        writeBytes(BOLD_ON)
        printLine(restaurantName)
        writeBytes(BOLD_OFF)
        writeBytes(SIZE_NORMAL)

        // Address - centered, normal
        printLine(address)

        lineFeed()
        printSeparator()
    }

    private fun printOrderInfo(orderCode: String, orderDate: String) {
        writeBytes(ALIGN_LEFT)

        // Order code
        writeBytes(BOLD_ON)
        printText("Pedido: ")
        writeBytes(BOLD_OFF)
        printLine(orderCode)

        // Date - parse ISO 8601 and format for display
        writeBytes(BOLD_ON)
        printText("Fecha: ")
        writeBytes(BOLD_OFF)
        printLine(formatDate(orderDate))

        printSeparator()
    }

    private fun printItems(items: List<OrderItem>) {
        writeBytes(ALIGN_LEFT)

        for (item in items) {
            // Item line: quantity x name ... price
            val itemLine = formatItemLine(item.quantity, item.name, item.totalPrice)
            printLine(itemLine)

            // Print options if any
            for (option in item.options) {
                printLine("$OPTION_PREFIX${option.name}")
            }
        }

        printSeparator()
    }

    private fun printTotal(total: Double, paymentMethod: String) {
        writeBytes(ALIGN_RIGHT)
        writeBytes(SIZE_DOUBLE_HEIGHT)
        writeBytes(BOLD_ON)
        printLine("TOTAL: ${formatCurrency(total)}")
        writeBytes(BOLD_OFF)
        writeBytes(SIZE_NORMAL)

        writeBytes(ALIGN_LEFT)
        printLine("Pago: ${translatePaymentMethod(paymentMethod)}")

        lineFeed()
    }

    private fun printFooter() {
        writeBytes(ALIGN_CENTER)
        writeBytes(BOLD_ON)
        printLine("¡Gracias por su compra!")
        writeBytes(BOLD_OFF)
        lineFeed()
        printLine("Powered by Tasteo")
    }

    private fun printSeparator() {
        printLine("-".repeat(PAPER_WIDTH_CHARS))
    }

    /**
     * Formats an item line with quantity, name, and price.
     * Uses space padding to align price on the right.
     *
     * Example output: "2x Hamburguesa        12.00€"
     */
    private fun formatItemLine(quantity: Int, name: String, totalPrice: Double): String {
        val prefix = "${quantity}x "
        val price = formatCurrency(totalPrice)

        // Calculate available space for the name
        val availableWidth = PAPER_WIDTH_CHARS - prefix.length - price.length - 1

        val truncatedName = if (name.length > availableWidth) {
            name.take(availableWidth - 1) + "…"
        } else {
            name
        }

        val padding = " ".repeat(maxOf(1, PAPER_WIDTH_CHARS - prefix.length - truncatedName.length - price.length))

        return "$prefix$truncatedName$padding$price"
    }

    private fun formatCurrency(amount: Double): String {
        // Format as "12.50€" for Spanish locale
        return String.format(Locale.US, "%.2f€", amount)
    }

    private fun formatDate(isoDate: String): String {
        return try {
            val zonedDateTime = ZonedDateTime.parse(isoDate)
            zonedDateTime.format(RECEIPT_DATE_FORMAT)
        } catch (e: Exception) {
            // Fallback: return as-is if parsing fails
            isoDate
        }
    }

    private fun translatePaymentMethod(method: String): String {
        return when (method.lowercase()) {
            "card" -> "Tarjeta"
            "cash" -> "Efectivo"
            "online" -> "En línea"
            else -> method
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
            output.write(LF.toInt())
        }
    }

    private fun writeBytes(bytes: ByteArray) {
        output.write(bytes)
    }
}
