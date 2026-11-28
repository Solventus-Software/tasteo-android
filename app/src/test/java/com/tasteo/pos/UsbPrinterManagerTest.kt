package com.tasteo.pos

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * Unit tests for UsbPrinterManager bulk transfer functionality.
 *
 * Tests verify:
 * - findBulkOutEndpoint returns null when no OUT endpoint exists
 * - sendData returns failure when not connected
 * - Correct exception types are returned for different error conditions
 */
class UsbPrinterManagerTest {

    private lateinit var mockContext: Context
    private lateinit var mockUsbManager: UsbManager
    private lateinit var usbPrinterManager: UsbPrinterManager

    @Before
    fun setUp() {
        mockContext = mock()
        mockUsbManager = mock()
        whenever(mockContext.getSystemService(Context.USB_SERVICE)).thenReturn(mockUsbManager)
        usbPrinterManager = UsbPrinterManager(mockContext)
    }

    // ========== findBulkOutEndpoint tests ==========

    @Test
    fun `findBulkOutEndpoint returns null when interface has no endpoints`() {
        val mockInterface: UsbInterface = mock()
        whenever(mockInterface.endpointCount).thenReturn(0)

        val result = usbPrinterManager.findBulkOutEndpoint(mockInterface)

        assertNull("Should return null when no endpoints exist", result)
    }

    @Test
    fun `findBulkOutEndpoint returns null when no OUT endpoint exists`() {
        val mockInterface: UsbInterface = mock()
        val mockInEndpoint: UsbEndpoint = mock()

        whenever(mockInterface.endpointCount).thenReturn(1)
        whenever(mockInterface.getEndpoint(0)).thenReturn(mockInEndpoint)
        // Endpoint is bulk but IN direction (not OUT)
        whenever(mockInEndpoint.type).thenReturn(UsbConstants.USB_ENDPOINT_XFER_BULK)
        whenever(mockInEndpoint.direction).thenReturn(UsbConstants.USB_DIR_IN)

        val result = usbPrinterManager.findBulkOutEndpoint(mockInterface)

        assertNull("Should return null when only IN endpoints exist", result)
    }

    @Test
    fun `findBulkOutEndpoint returns null when endpoint is not bulk type`() {
        val mockInterface: UsbInterface = mock()
        val mockControlEndpoint: UsbEndpoint = mock()

        whenever(mockInterface.endpointCount).thenReturn(1)
        whenever(mockInterface.getEndpoint(0)).thenReturn(mockControlEndpoint)
        // Endpoint is OUT but control transfer (not bulk)
        whenever(mockControlEndpoint.type).thenReturn(UsbConstants.USB_ENDPOINT_XFER_CONTROL)
        whenever(mockControlEndpoint.direction).thenReturn(UsbConstants.USB_DIR_OUT)

        val result = usbPrinterManager.findBulkOutEndpoint(mockInterface)

        assertNull("Should return null when endpoint is not bulk type", result)
    }

    @Test
    fun `findBulkOutEndpoint returns endpoint when bulk OUT exists`() {
        val mockInterface: UsbInterface = mock()
        val mockBulkOutEndpoint: UsbEndpoint = mock()

        whenever(mockInterface.endpointCount).thenReturn(1)
        whenever(mockInterface.getEndpoint(0)).thenReturn(mockBulkOutEndpoint)
        whenever(mockBulkOutEndpoint.type).thenReturn(UsbConstants.USB_ENDPOINT_XFER_BULK)
        whenever(mockBulkOutEndpoint.direction).thenReturn(UsbConstants.USB_DIR_OUT)

        val result = usbPrinterManager.findBulkOutEndpoint(mockInterface)

        assertEquals("Should return the bulk OUT endpoint", mockBulkOutEndpoint, result)
    }

    @Test
    fun `findBulkOutEndpoint finds endpoint among multiple endpoints`() {
        val mockInterface: UsbInterface = mock()
        val mockInEndpoint: UsbEndpoint = mock()
        val mockBulkOutEndpoint: UsbEndpoint = mock()

        whenever(mockInterface.endpointCount).thenReturn(2)
        whenever(mockInterface.getEndpoint(0)).thenReturn(mockInEndpoint)
        whenever(mockInterface.getEndpoint(1)).thenReturn(mockBulkOutEndpoint)

        // First endpoint: bulk IN
        whenever(mockInEndpoint.type).thenReturn(UsbConstants.USB_ENDPOINT_XFER_BULK)
        whenever(mockInEndpoint.direction).thenReturn(UsbConstants.USB_DIR_IN)

        // Second endpoint: bulk OUT
        whenever(mockBulkOutEndpoint.type).thenReturn(UsbConstants.USB_ENDPOINT_XFER_BULK)
        whenever(mockBulkOutEndpoint.direction).thenReturn(UsbConstants.USB_DIR_OUT)

        val result = usbPrinterManager.findBulkOutEndpoint(mockInterface)

        assertEquals("Should find bulk OUT endpoint at index 1", mockBulkOutEndpoint, result)
    }

    // ========== sendData tests ==========

    @Test
    fun `sendData returns failure when not connected`() {
        // UsbPrinterManager starts in disconnected state
        val data = byteArrayOf(0x1B, 0x40) // ESC/POS reset command

        val result = usbPrinterManager.sendData(data)

        assertTrue("Should return failure", result.isFailure)
        assertTrue(
            "Exception should be PrinterNotConnectedException",
            result.exceptionOrNull() is PrinterNotConnectedException
        )
    }

    @Test
    fun `sendData failure message indicates not connected`() {
        val data = byteArrayOf(0x1B, 0x40)

        val result = usbPrinterManager.sendData(data)

        val exception = result.exceptionOrNull()
        assertTrue("Should contain 'not connected' message",
            exception?.message?.contains("not connected", ignoreCase = true) == true)
    }

    // ========== Exception class tests ==========

    @Test
    fun `PrinterNotConnectedException contains message`() {
        val exception = PrinterNotConnectedException("Test message")
        assertEquals("Test message", exception.message)
    }

    @Test
    fun `EndpointNotFoundException contains message`() {
        val exception = EndpointNotFoundException("No endpoint")
        assertEquals("No endpoint", exception.message)
    }

    @Test
    fun `InterfaceClaimException contains message`() {
        val exception = InterfaceClaimException("Claim failed")
        assertEquals("Claim failed", exception.message)
    }

    @Test
    fun `BulkTransferException contains message`() {
        val exception = BulkTransferException("Transfer error")
        assertEquals("Transfer error", exception.message)
    }

    // ========== Constant tests ==========

    @Test
    fun `DEFAULT_TRANSFER_TIMEOUT_MS is reasonable value`() {
        // Timeout should be between 1 second and 30 seconds
        assertTrue("Timeout should be at least 1000ms",
            UsbPrinterManager.DEFAULT_TRANSFER_TIMEOUT_MS >= 1000)
        assertTrue("Timeout should be at most 30000ms",
            UsbPrinterManager.DEFAULT_TRANSFER_TIMEOUT_MS <= 30000)
    }

    @Test
    fun `MAX_TRANSFER_CHUNK_SIZE is 16KB`() {
        assertEquals("Chunk size should be 16KB", 16 * 1024, UsbPrinterManager.MAX_TRANSFER_CHUNK_SIZE)
    }
}
