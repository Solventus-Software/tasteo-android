package com.tasteo.pos

import android.content.Context
import android.hardware.usb.UsbManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Unit tests for PrinterBridge JavaScript interface.
 *
 * Tests verify:
 * - JSON response structure is valid
 * - Error codes are consistent
 * - Integration with mocked UsbPrinterManager
 * - Methods return expected values in disconnected state
 * - Multi-type print routing (invoice, pre-invoice, legacy order)
 */
class PrinterBridgeTest {

    private lateinit var printerBridgeNoManager: PrinterBridge
    private lateinit var printerBridgeWithMock: PrinterBridge
    private lateinit var mockContext: Context
    private lateinit var mockUsbManager: UsbManager
    private lateinit var mockUsbPrinterManager: UsbPrinterManager

    @Before
    fun setUp() {
        // PrinterBridge without UsbPrinterManager (backward compatibility)
        printerBridgeNoManager = PrinterBridge()

        // Setup mocks for UsbPrinterManager integration tests
        mockContext = mock()
        mockUsbManager = mock()
        whenever(mockContext.getSystemService(Context.USB_SERVICE)).thenReturn(mockUsbManager)
        mockUsbPrinterManager = UsbPrinterManager(mockContext)
        printerBridgeWithMock = PrinterBridge(mockUsbPrinterManager)
    }

    // ========== print() tests - No Manager ==========

    @Test
    fun `print returns valid JSON structure on success`() {
        // Note: Currently always returns NOT_CONNECTED since no printer is wired
        // This test validates the JSON structure of the response
        val orderJson = createValidOrderJson()
        val result = printerBridgeNoManager.print(orderJson)

        // Parse should not throw
        val json = JSONObject(result)

        // Must have "success" field
        assertTrue("Response must have 'success' field", json.has("success"))
    }

    @Test
    fun `print returns INVALID_ORDER_JSON for malformed JSON`() {
        val result = printerBridgeNoManager.print("{ this is not valid json")

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
        assertTrue("errorMessage should not be empty", json.getString("errorMessage").isNotEmpty())
    }

    @Test
    fun `print returns INVALID_ORDER_JSON for empty string`() {
        val result = printerBridgeNoManager.print("")

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
    }

    @Test
    fun `print returns INVALID_ORDER_JSON for missing required fields`() {
        // Missing orderCode
        val incompleteJson = """
            {
                "orderDate": "2026-02-04T12:30:00Z",
                "restaurantName": "Test",
                "restaurantAddress": "Test",
                "items": [],
                "total": 0.00,
                "paymentMethod": "cash"
            }
        """.trimIndent()

        val result = printerBridgeNoManager.print(incompleteJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
    }

    @Test
    fun `print returns NOT_CONNECTED when printer not connected`() {
        val orderJson = createValidOrderJson()
        val result = printerBridgeNoManager.print(orderJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.NOT_CONNECTED, json.getString("errorCode"))
        assertEquals("Printer not connected", json.getString("errorMessage"))
    }

    @Test
    fun `print error response contains all required fields`() {
        val result = printerBridgeNoManager.print("invalid json")

        val json = JSONObject(result)
        assertTrue("Must have 'success' field", json.has("success"))
        assertTrue("Must have 'errorCode' field", json.has("errorCode"))
        assertTrue("Must have 'errorMessage' field", json.has("errorMessage"))
    }

    // ========== print() tests - With Mocked Manager ==========

    @Test
    fun `print returns NOT_CONNECTED when UsbPrinterManager not connected`() {
        // mockUsbPrinterManager starts in disconnected state
        val orderJson = createValidOrderJson()
        val result = printerBridgeWithMock.print(orderJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.NOT_CONNECTED, json.getString("errorCode"))
    }

    @Test
    fun `print validates JSON before checking connection`() {
        // Even with a mock manager, invalid JSON should fail first
        val result = printerBridgeWithMock.print("{ invalid json")

        val json = JSONObject(result)
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
    }

    // ========== Invoice print tests ==========

    @Test
    fun `print handles invoice type correctly`() {
        val invoiceJson = createValidInvoiceJson()
        val result = printerBridgeNoManager.print(invoiceJson)

        val json = JSONObject(result)
        // Should fail with NOT_CONNECTED (not INVALID_ORDER_JSON) since JSON is valid
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.NOT_CONNECTED, json.getString("errorCode"))
    }

    @Test
    fun `print returns INVALID_ORDER_JSON for invoice with missing content`() {
        val invalidInvoiceJson = """
            {
                "type": "invoice",
                "invoiceNumber": "FS2026-000001"
            }
        """.trimIndent()

        val result = printerBridgeNoManager.print(invalidInvoiceJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
    }

    @Test
    fun `print returns INVALID_ORDER_JSON for invoice with missing invoiceNumber`() {
        val invalidInvoiceJson = """
            {
                "type": "invoice",
                "content": "    FACTURA SIMPLIFICADA\n..."
            }
        """.trimIndent()

        val result = printerBridgeNoManager.print(invalidInvoiceJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
    }

    // ========== Pre-invoice print tests ==========

    @Test
    fun `print handles pre-invoice type correctly`() {
        val preInvoiceJson = createValidPreInvoiceJson()
        val result = printerBridgeNoManager.print(preInvoiceJson)

        val json = JSONObject(result)
        // Should fail with NOT_CONNECTED (not INVALID_ORDER_JSON) since JSON is valid
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.NOT_CONNECTED, json.getString("errorCode"))
    }

    @Test
    fun `print returns INVALID_ORDER_JSON for pre-invoice with missing content`() {
        val invalidPreInvoiceJson = """
            {
                "type": "pre-invoice",
                "tableNumber": "5"
            }
        """.trimIndent()

        val result = printerBridgeNoManager.print(invalidPreInvoiceJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
    }

    @Test
    fun `print returns INVALID_ORDER_JSON for pre-invoice with missing tableNumber`() {
        val invalidPreInvoiceJson = """
            {
                "type": "pre-invoice",
                "content": "        LA CUENTA\n..."
            }
        """.trimIndent()

        val result = printerBridgeNoManager.print(invalidPreInvoiceJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_ORDER_JSON, json.getString("errorCode"))
    }

    // ========== Unknown print type tests ==========

    @Test
    fun `print returns INVALID_PRINT_TYPE for unknown type`() {
        val unknownTypeJson = """
            {
                "type": "unknown-type",
                "content": "some content"
            }
        """.trimIndent()

        val result = printerBridgeNoManager.print(unknownTypeJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_PRINT_TYPE, json.getString("errorCode"))
        assertTrue(
            "errorMessage should mention the unknown type",
            json.getString("errorMessage").contains("unknown-type")
        )
    }

    @Test
    fun `print returns INVALID_PRINT_TYPE for empty type string`() {
        val emptyTypeJson = """
            {
                "type": "",
                "content": "some content"
            }
        """.trimIndent()

        val result = printerBridgeNoManager.print(emptyTypeJson)

        val json = JSONObject(result)
        assertFalse("success should be false", json.getBoolean("success"))
        assertEquals(PrinterBridge.ErrorCode.INVALID_PRINT_TYPE, json.getString("errorCode"))
    }

    // ========== isConnected() tests ==========

    @Test
    fun `isConnected returns false when no manager provided`() {
        assertFalse("Should return false when no manager", printerBridgeNoManager.isConnected())
    }

    @Test
    fun `isConnected returns false when manager not connected`() {
        // mockUsbPrinterManager starts in disconnected state
        assertFalse("Should return false when not connected", printerBridgeWithMock.isConnected())
    }

    // ========== getPrinterStatus() tests ==========

    @Test
    fun `getPrinterStatus returns valid JSON structure`() {
        val result = printerBridgeNoManager.getPrinterStatus()

        // Parse should not throw
        val json = JSONObject(result)

        // Must have required fields
        assertTrue("Must have 'connected' field", json.has("connected"))
        assertTrue("Must have 'deviceName' field", json.has("deviceName"))
        assertTrue("Must have 'hasPermission' field", json.has("hasPermission"))
    }

    @Test
    fun `getPrinterStatus shows disconnected state correctly when no manager`() {
        val result = printerBridgeNoManager.getPrinterStatus()
        val json = JSONObject(result)

        assertFalse("connected should be false", json.getBoolean("connected"))
        assertTrue("deviceName should be null", json.isNull("deviceName"))
        assertFalse("hasPermission should be false", json.getBoolean("hasPermission"))
    }

    @Test
    fun `getPrinterStatus shows disconnected state correctly with mock manager`() {
        val result = printerBridgeWithMock.getPrinterStatus()
        val json = JSONObject(result)

        assertFalse("connected should be false", json.getBoolean("connected"))
        assertTrue("deviceName should be null", json.isNull("deviceName"))
        assertFalse("hasPermission should be false", json.getBoolean("hasPermission"))
    }

    // ========== Error code consistency tests ==========

    @Test
    fun `error codes are defined as expected constants`() {
        // Verify error code values match documentation
        assertEquals("NOT_CONNECTED", PrinterBridge.ErrorCode.NOT_CONNECTED)
        assertEquals("PERMISSION_DENIED", PrinterBridge.ErrorCode.PERMISSION_DENIED)
        assertEquals("TRANSFER_FAILED", PrinterBridge.ErrorCode.TRANSFER_FAILED)
        assertEquals("INVALID_ORDER_JSON", PrinterBridge.ErrorCode.INVALID_ORDER_JSON)
        assertEquals("INVALID_PRINT_TYPE", PrinterBridge.ErrorCode.INVALID_PRINT_TYPE)
    }

    @Test
    fun `all error codes are non-empty strings`() {
        // Verify no error codes are empty
        assertTrue(PrinterBridge.ErrorCode.NOT_CONNECTED.isNotEmpty())
        assertTrue(PrinterBridge.ErrorCode.PERMISSION_DENIED.isNotEmpty())
        assertTrue(PrinterBridge.ErrorCode.TRANSFER_FAILED.isNotEmpty())
        assertTrue(PrinterBridge.ErrorCode.INVALID_ORDER_JSON.isNotEmpty())
        assertTrue(PrinterBridge.ErrorCode.INVALID_PRINT_TYPE.isNotEmpty())
    }

    // ========== Constructor tests ==========

    @Test
    fun `PrinterBridge can be created without UsbPrinterManager`() {
        val bridge = PrinterBridge()
        assertFalse("Should not be connected without manager", bridge.isConnected())
    }

    @Test
    fun `PrinterBridge can be created with null UsbPrinterManager`() {
        val bridge = PrinterBridge(null)
        assertFalse("Should not be connected with null manager", bridge.isConnected())
    }

    // ========== Helper functions ==========

    private fun createValidOrderJson(): String {
        return """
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
    }

    private fun createValidInvoiceJson(): String {
        return """
            {
                "type": "invoice",
                "content": "    FACTURA SIMPLIFICADA\n================================================\n\n               Mi Restaurante\n             NIF: B12345678\n         Calle Principal 123\n           28001 Madrid\n\n------------------------------------------------\n\nFactura: FS2026-000001\nFecha: 05/02/2026  Hora: 14:30\n\n------------------------------------------------\nCONCEPTO                               IMPORTE\n------------------------------------------------\n2x Hamburguesa                         17.00 €\n1x Coca Cola                            2.50 €\n\n------------------------------------------------\nBase Imponible:                        17.73 €\nIVA (10%):                              1.77 €\n================================================\nTOTAL:                                 19.50 €\n================================================\n\n              Cod: A1B2C3D4\n\n------------------------------------------------\n            Gracias por su visita\n",
                "invoiceNumber": "FS2026-000001"
            }
        """.trimIndent()
    }

    private fun createValidPreInvoiceJson(): String {
        return """
            {
                "type": "pre-invoice",
                "content": "        LA CUENTA\n================================================\n\n               Mi Restaurante\n\n------------------------------------------------\n\nMesa: 5\nPedido(s): ABC123\nFecha: 05/02/2026  Hora: 14:30\n\n------------------------------------------------\nCONCEPTO                               IMPORTE\n------------------------------------------------\n2x Hamburguesa                         17.00 €\n1x Coca Cola                            2.50 €\n\n------------------------------------------------\nSubtotal:                              17.73 €\nIVA:                                    1.77 €\n================================================\nTOTAL:                                 19.50 €\n================================================\n\n    Este documento no es una factura\n\n------------------------------------------------\n            Gracias por su visita\n",
                "tableNumber": "5"
            }
        """.trimIndent()
    }
}
