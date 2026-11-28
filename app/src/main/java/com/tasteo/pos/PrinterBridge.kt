package com.tasteo.pos

import android.webkit.JavascriptInterface
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * JavaScript interface for the Tasteo web app to interact with the thermal printer.
 * Exposed to JavaScript as `window.TasteoPrinter`.
 *
 * This class provides three main methods:
 * - [print]: Send an order, invoice, or pre-invoice to the printer
 * - [isConnected]: Check if a printer is connected
 * - [getPrinterStatus]: Get detailed printer status
 *
 * All methods that return structured data use JSON strings for cross-platform compatibility.
 *
 * Supported print types:
 * - Legacy order data (no type field): Parsed as OrderData, uses EscPosBuilder
 * - Invoice (type="invoice"): Pre-formatted content, sent directly to printer
 * - Pre-invoice (type="pre-invoice"): Pre-formatted content, sent directly to printer
 *
 * @param usbPrinterManager The USB printer manager for device communication
 */
class PrinterBridge(
    private val usbPrinterManager: UsbPrinterManager? = null
) {

    /**
     * Error codes returned by printer operations.
     * These are exposed as part of the JSON response for JavaScript error handling.
     */
    object ErrorCode {
        const val NOT_CONNECTED = "NOT_CONNECTED"
        const val PERMISSION_DENIED = "PERMISSION_DENIED"
        const val TRANSFER_FAILED = "TRANSFER_FAILED"
        const val INVALID_ORDER_JSON = "INVALID_ORDER_JSON"
        const val INVALID_PRINT_TYPE = "INVALID_PRINT_TYPE"
    }

    /**
     * Prints content to the connected thermal printer.
     *
     * This method detects the print type from the JSON payload and routes to the appropriate handler:
     * - If JSON contains "type": "invoice" → prints pre-formatted invoice content
     * - If JSON contains "type": "pre-invoice" → prints pre-formatted pre-invoice content
     * - If no "type" field (legacy) → parses as OrderData and uses EscPosBuilder
     *
     * Flow:
     * 1. Parse JSON and detect type field
     * 2. Route to appropriate handler based on type
     * 3. Check printer connection status
     * 4. Send bytes to printer via USB bulk transfer
     *
     * Note: This method is called from WebView's JavaScript thread, not the main thread.
     * USB operations are performed synchronously on this thread to provide immediate
     * feedback to JavaScript callers.
     *
     * @param printJson JSON string containing print data (see supported formats below)
     * @return JSON string with result: `{"success": true}` on success,
     *         or `{"success": false, "errorCode": "...", "errorMessage": "..."}` on failure
     *
     * Supported JSON formats:
     *
     * 1. Invoice (Spanish tax-compliant):
     * ```json
     * {
     *   "type": "invoice",
     *   "content": "    FACTURA SIMPLIFICADA\n...",
     *   "invoiceNumber": "FS2026-000001"
     * }
     * ```
     *
     * 2. Pre-invoice (La Cuenta - bill preview):
     * ```json
     * {
     *   "type": "pre-invoice",
     *   "content": "        LA CUENTA\n...",
     *   "tableNumber": "5"
     * }
     * ```
     *
     * 3. Legacy order receipt (no type field):
     * ```json
     * {
     *   "orderCode": "ABC123",
     *   "orderDate": "2026-02-04T12:30:00Z",
     *   "restaurantName": "Mi Restaurante",
     *   ...
     * }
     * ```
     */
    @JavascriptInterface
    fun print(printJson: String): String {
        // Step 1: Parse JSON and detect type
        val printType: String?
        try {
            val json = JSONObject(printJson)
            printType = if (json.has("type")) json.getString("type") else null
        } catch (e: Exception) {
            return buildErrorResponse(
                ErrorCode.INVALID_ORDER_JSON,
                "Failed to parse JSON: ${e.message}"
            )
        }

        // Step 2: Route to appropriate handler based on type
        return when (printType) {
            InvoicePrintData.TYPE -> printInvoice(printJson)
            PreInvoicePrintData.TYPE -> printPreInvoice(printJson)
            null -> printLegacyOrder(printJson)
            else -> buildErrorResponse(
                ErrorCode.INVALID_PRINT_TYPE,
                "Unknown print type: '$printType'. Supported types: 'invoice', 'pre-invoice', or no type for legacy orders."
            )
        }
    }

    /**
     * Prints a Spanish tax-compliant invoice.
     * The content is pre-formatted by the React app, so we just need to send it to the printer.
     */
    private fun printInvoice(jsonString: String): String {
        // Parse invoice data
        val invoiceData: InvoicePrintData
        try {
            invoiceData = InvoicePrintData.fromJson(jsonString)
        } catch (e: Exception) {
            return buildErrorResponse(
                ErrorCode.INVALID_ORDER_JSON,
                "Failed to parse invoice JSON: ${e.message}"
            )
        }

        // Send pre-formatted content to printer
        return sendTextToPrinter(invoiceData.content)
    }

    /**
     * Prints a pre-invoice (La Cuenta) - customer bill preview.
     * The content is pre-formatted by the React app, so we just need to send it to the printer.
     */
    private fun printPreInvoice(jsonString: String): String {
        // Parse pre-invoice data
        val preInvoiceData: PreInvoicePrintData
        try {
            preInvoiceData = PreInvoicePrintData.fromJson(jsonString)
        } catch (e: Exception) {
            return buildErrorResponse(
                ErrorCode.INVALID_ORDER_JSON,
                "Failed to parse pre-invoice JSON: ${e.message}"
            )
        }

        // Send pre-formatted content to printer
        return sendTextToPrinter(preInvoiceData.content)
    }

    /**
     * Prints a legacy order receipt using EscPosBuilder.
     * This maintains backward compatibility with the original API.
     */
    private fun printLegacyOrder(jsonString: String): String {
        // Parse and validate order JSON
        val orderData: OrderData
        try {
            orderData = OrderData.fromJson(jsonString)
        } catch (e: Exception) {
            return buildErrorResponse(
                ErrorCode.INVALID_ORDER_JSON,
                "Failed to parse order JSON: ${e.message}"
            )
        }

        // Check printer connection
        val printerManager = usbPrinterManager
        if (printerManager == null || !printerManager.isConnected) {
            return buildErrorResponse(
                ErrorCode.NOT_CONNECTED,
                "Printer not connected"
            )
        }

        // Check USB permission
        if (!printerManager.permissionGranted) {
            return buildErrorResponse(
                ErrorCode.PERMISSION_DENIED,
                "USB permission not granted"
            )
        }

        // Build receipt bytes using EscPosBuilder
        val escPosBuilder = EscPosBuilder()
        val receiptBytes = escPosBuilder.buildReceipt(orderData)

        // Send to printer
        val result = printerManager.sendData(receiptBytes)

        return result.fold(
            onSuccess = {
                buildSuccessResponse()
            },
            onFailure = { exception ->
                val errorCode = mapExceptionToErrorCode(exception)
                buildErrorResponse(errorCode, exception.message ?: "Unknown error")
            }
        )
    }

    /**
     * Sends pre-formatted text content to the printer.
     * Used for invoices and pre-invoices where the React app provides the formatted content.
     *
     * Adds ESC/POS commands for:
     * - Printer initialization (RESET)
     * - Character encoding (Latin-1 for Spanish)
     * - Paper cut after printing
     */
    private fun sendTextToPrinter(content: String): String {
        // Check printer connection
        val printerManager = usbPrinterManager
        if (printerManager == null || !printerManager.isConnected) {
            return buildErrorResponse(
                ErrorCode.NOT_CONNECTED,
                "Printer not connected"
            )
        }

        // Check USB permission
        if (!printerManager.permissionGranted) {
            return buildErrorResponse(
                ErrorCode.PERMISSION_DENIED,
                "USB permission not granted"
            )
        }

        // Build print bytes with ESC/POS commands
        val printBytes = buildTextPrintBytes(content)

        // Send to printer
        val result = printerManager.sendData(printBytes)

        return result.fold(
            onSuccess = {
                buildSuccessResponse()
            },
            onFailure = { exception ->
                val errorCode = mapExceptionToErrorCode(exception)
                buildErrorResponse(errorCode, exception.message ?: "Unknown error")
            }
        )
    }

    /**
     * Builds ESC/POS byte array for text content.
     * Adds initialization, character encoding, and paper cut commands.
     *
     * Supports simple formatting markers:
     * - **text** = bold + big (2x size) + centered
     * - *text* = bold only
     * - ^^text^^ = centered text
     */
    private fun buildTextPrintBytes(content: String): ByteArray {
        val output = ByteArrayOutputStream()

        // Initialize printer
        output.write(EscPosBuilder.RESET)

        // Set character encoding for Spanish (Latin-1 with Euro)
        output.write(EscPosBuilder.SELECT_LATIN1)

        // Left alignment by default
        output.write(EscPosBuilder.ALIGN_LEFT)

        // Parse and write formatted content
        writeFormattedContent(output, content)

        // Reset to normal
        output.write(EscPosBuilder.SIZE_NORMAL)
        output.write(EscPosBuilder.BOLD_OFF)
        output.write(EscPosBuilder.ALIGN_LEFT)

        // Feed paper before cutting
        repeat(3) {
            output.write(EscPosBuilder.LF.toInt())
        }

        // Cut paper
        output.write(EscPosBuilder.CUT_PAPER)

        return output.toByteArray()
    }

    /**
     * Parses and writes formatted content to output.
     *
     * Formatting markers:
     * - **text** = bold + big (SIZE_DOUBLE_HEIGHT) + centered
     * - *text* = bold only
     * - ^^text^^ = centered text
     */
    private fun writeFormattedContent(output: ByteArrayOutputStream, content: String) {
        var i = 0
        while (i < content.length) {
            when {
                // Check for ** (bold + big + centered)
                content.startsWith("**", i) -> {
                    val endIndex = content.indexOf("**", i + 2)
                    if (endIndex != -1) {
                        output.write(EscPosBuilder.ALIGN_CENTER)
                        output.write(EscPosBuilder.BOLD_ON)
                        output.write(EscPosBuilder.SIZE_DOUBLE_HEIGHT)
                        output.write(encodeForPrinter(content.substring(i + 2, endIndex)))
                        output.write(EscPosBuilder.SIZE_NORMAL)
                        output.write(EscPosBuilder.BOLD_OFF)
                        output.write(EscPosBuilder.ALIGN_LEFT)
                        i = endIndex + 2
                    } else {
                        output.write(encodeForPrinter("*"))
                        i++
                    }
                }
                // Check for ^^ (centered text)
                content.startsWith("^^", i) -> {
                    val endIndex = content.indexOf("^^", i + 2)
                    if (endIndex != -1) {
                        output.write(EscPosBuilder.ALIGN_CENTER)
                        output.write(encodeForPrinter(content.substring(i + 2, endIndex)))
                        output.write(EscPosBuilder.ALIGN_LEFT)
                        i = endIndex + 2
                    } else {
                        output.write(encodeForPrinter("^"))
                        i++
                    }
                }
                // Check for * (bold only) - but not if followed by another *
                content.startsWith("*", i) && !content.startsWith("**", i) -> {
                    val endIndex = content.indexOf("*", i + 1)
                    if (endIndex != -1 && !content.startsWith("**", endIndex)) {
                        output.write(EscPosBuilder.BOLD_ON)
                        output.write(encodeForPrinter(content.substring(i + 1, endIndex)))
                        output.write(EscPosBuilder.BOLD_OFF)
                        i = endIndex + 1
                    } else {
                        output.write(encodeForPrinter("*"))
                        i++
                    }
                }
                else -> {
                    output.write(encodeForPrinter(content[i].toString()))
                    i++
                }
            }
        }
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

    /**
     * Maps printer exceptions to error codes.
     */
    private fun mapExceptionToErrorCode(exception: Throwable): String {
        return when (exception) {
            is PrinterNotConnectedException -> ErrorCode.NOT_CONNECTED
            is EndpointNotFoundException -> ErrorCode.TRANSFER_FAILED
            is InterfaceClaimException -> ErrorCode.TRANSFER_FAILED
            is BulkTransferException -> ErrorCode.TRANSFER_FAILED
            else -> ErrorCode.TRANSFER_FAILED
        }
    }

    /**
     * Checks if a printer is currently connected and ready.
     *
     * @return true if printer is connected and ready, false otherwise
     */
    @JavascriptInterface
    fun isConnected(): Boolean {
        return usbPrinterManager?.isConnected ?: false
    }

    /**
     * Gets detailed status information about the printer.
     *
     * @return JSON string with printer status:
     * ```json
     * {
     *   "connected": true,
     *   "deviceName": "USB Thermal Printer",
     *   "hasPermission": true
     * }
     * ```
     */
    @JavascriptInterface
    fun getPrinterStatus(): String {
        val printerManager = usbPrinterManager
        return JSONObject().apply {
            put("connected", printerManager?.isConnected ?: false)
            put("deviceName", printerManager?.deviceName ?: JSONObject.NULL)
            put("hasPermission", printerManager?.permissionGranted ?: false)
        }.toString()
    }

    /**
     * Builds a success response JSON string.
     */
    private fun buildSuccessResponse(): String {
        return JSONObject().apply {
            put("success", true)
        }.toString()
    }

    /**
     * Builds an error response JSON string with the given error code and message.
     */
    private fun buildErrorResponse(errorCode: String, errorMessage: String): String {
        return JSONObject().apply {
            put("success", false)
            put("errorCode", errorCode)
            put("errorMessage", errorMessage)
        }.toString()
    }
}
