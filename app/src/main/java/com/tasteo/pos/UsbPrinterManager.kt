package com.tasteo.pos

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Manages USB printer detection, connection, and communication using Android USB Host API.
 *
 * This class handles:
 * - USB device detection via BroadcastReceiver
 * - Permission requests for USB devices
 * - Connection management with UsbDeviceConnection
 * - Device and interface discovery for printers
 *
 * Printer detection uses a dual-check pattern:
 * 1. Check device class == USB_CLASS_PRINTER (0x07)
 * 2. Fallback: Check interface class for USB_CLASS_PER_INTERFACE devices
 *
 * Lifecycle: Call [register] in Activity.onCreate() and [unregister] in Activity.onDestroy()
 */
class UsbPrinterManager(private val context: Context) {

    companion object {
        private const val TAG = "UsbPrinterManager"
        const val ACTION_USB_PERMISSION = "com.tasteo.pos.USB_PERMISSION"

        /** Default timeout for USB bulk transfers in milliseconds */
        const val DEFAULT_TRANSFER_TIMEOUT_MS = 5000

        /** Maximum bytes per USB bulk transfer (16KB) */
        const val MAX_TRANSFER_CHUNK_SIZE = 16 * 1024
    }

    /**
     * Listener for USB printer connection state changes.
     */
    interface ConnectionListener {
        fun onPrinterConnected(device: UsbDevice)
        fun onPrinterDisconnected()
        fun onPermissionGranted(device: UsbDevice)
        fun onPermissionDenied(device: UsbDevice)
    }

    private val usbManager: UsbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    private var connectedDevice: UsbDevice? = null
    private var usbConnection: UsbDeviceConnection? = null
    private var printerInterface: UsbInterface? = null
    private var hasPermission: Boolean = false
    private var connectionListener: ConnectionListener? = null

    /**
     * Whether a printer is currently connected and ready for data transfer.
     * A printer is "connected" when:
     * 1. A USB printer device is attached
     * 2. User has granted USB permission
     * 3. UsbDeviceConnection has been opened
     */
    val isConnected: Boolean
        get() = connectedDevice != null && hasPermission && usbConnection != null

    /**
     * The currently connected printer device, or null if no printer is connected.
     */
    val device: UsbDevice?
        get() = connectedDevice

    /**
     * The device name for display purposes, or null if no printer is connected.
     */
    val deviceName: String?
        get() = connectedDevice?.productName ?: connectedDevice?.deviceName

    /**
     * Whether the user has granted permission to access the connected printer.
     */
    val permissionGranted: Boolean
        get() = hasPermission

    /**
     * The current USB device connection, or null if not connected.
     * Used by task-007 for bulk transfer operations.
     */
    val connection: UsbDeviceConnection?
        get() = usbConnection

    /**
     * The printer's USB interface for data transfer, or null if not connected.
     * Used by task-007 for claiming the interface and finding endpoints.
     */
    val printerUsbInterface: UsbInterface?
        get() = printerInterface

    /**
     * BroadcastReceiver for USB events: attach, detach, and permission responses.
     */
    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = getUsbDeviceFromIntent(intent)
                    Log.d(TAG, "USB device attached: ${device?.deviceName}")
                    device?.let { handleDeviceAttached(it) }
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = getUsbDeviceFromIntent(intent)
                    Log.d(TAG, "USB device detached: ${device?.deviceName}")
                    device?.let { handleDeviceDetached(it) }
                }

                ACTION_USB_PERMISSION -> {
                    synchronized(this) {
                        val device = getUsbDeviceFromIntent(intent)
                        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                        Log.d(TAG, "USB permission response for ${device?.deviceName}: granted=$granted")
                        device?.let { handlePermissionResult(it, granted) }
                    }
                }
            }
        }
    }

    /**
     * Extracts UsbDevice from intent, handling API level differences.
     */
    @Suppress("DEPRECATION")
    private fun getUsbDeviceFromIntent(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }

    /**
     * Registers the USB broadcast receiver. Call in Activity.onCreate().
     */
    fun register() {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }

        ContextCompat.registerReceiver(
            context,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        Log.d(TAG, "USB receiver registered")

        // Check for already-connected printers on startup
        scanForPrinters()
    }

    /**
     * Unregisters the USB broadcast receiver. Call in Activity.onDestroy().
     */
    fun unregister() {
        try {
            context.unregisterReceiver(usbReceiver)
            Log.d(TAG, "USB receiver unregistered")
        } catch (e: IllegalArgumentException) {
            // Receiver was not registered
            Log.w(TAG, "USB receiver was not registered")
        }
        closeConnection()
    }

    /**
     * Sets a listener for connection state changes.
     */
    fun setConnectionListener(listener: ConnectionListener?) {
        this.connectionListener = listener
    }

    /**
     * Scans connected USB devices for printers and requests permission if found.
     * Called automatically on [register], but can be called manually to re-scan.
     */
    fun scanForPrinters() {
        Log.d(TAG, "Scanning for USB printers...")
        val device = findPrinterDevice()
        if (device != null) {
            Log.d(TAG, "Found printer: ${device.deviceName}")
            handleDeviceAttached(device)
        } else {
            Log.d(TAG, "No printers found")
        }
    }

    /**
     * Finds a printer among connected USB devices.
     *
     * Detection strategy:
     * 1. Check device class == USB_CLASS_PRINTER (0x07)
     * 2. If device class is USB_CLASS_PER_INTERFACE, check if any interface is a printer
     *
     * @return The first printer device found, or null if none
     */
    fun findPrinterDevice(): UsbDevice? {
        val deviceList = usbManager.deviceList
        Log.d(TAG, "Found ${deviceList.size} USB devices")

        for ((_, device) in deviceList) {
            if (isPrinterDevice(device)) {
                return device
            }
        }
        return null
    }

    /**
     * Checks if a USB device is a printer.
     */
    private fun isPrinterDevice(device: UsbDevice): Boolean {
        // First check: device class is USB_CLASS_PRINTER
        if (device.deviceClass == UsbConstants.USB_CLASS_PRINTER) {
            Log.d(TAG, "Device ${device.deviceName} is printer (device class)")
            return true
        }

        // Fallback: device class is PER_INTERFACE, check interfaces
        if (device.deviceClass == UsbConstants.USB_CLASS_PER_INTERFACE) {
            val printerInterface = findPrinterInterface(device)
            if (printerInterface != null) {
                Log.d(TAG, "Device ${device.deviceName} is printer (interface class)")
                return true
            }
        }

        return false
    }

    /**
     * Finds the printer interface on a USB device.
     *
     * @param device The USB device to search
     * @return The printer interface if found, or interface 0 as fallback for non-compliant printers
     */
    fun findPrinterInterface(device: UsbDevice): UsbInterface? {
        // Search for an interface with USB_CLASS_PRINTER
        for (i in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(i)
            if (usbInterface.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                Log.d(TAG, "Found printer interface at index $i")
                return usbInterface
            }
        }

        // Fallback: return interface 0 for non-compliant devices
        // Many thermal printers report as vendor-specific but work with interface 0
        if (device.interfaceCount > 0) {
            Log.d(TAG, "No printer interface found, falling back to interface 0")
            return device.getInterface(0)
        }

        return null
    }

    /**
     * Requests USB permission for the given device.
     *
     * @param device The USB device to request permission for
     */
    fun requestPermission(device: UsbDevice) {
        if (usbManager.hasPermission(device)) {
            Log.d(TAG, "Already have permission for ${device.deviceName}")
            handlePermissionResult(device, true)
            return
        }

        Log.d(TAG, "Requesting permission for ${device.deviceName}")
        val permissionIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(ACTION_USB_PERMISSION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        usbManager.requestPermission(device, permissionIntent)
    }

    /**
     * Opens a connection to the given USB device.
     *
     * @param device The USB device to connect to
     * @return true if connection was successful, false otherwise
     */
    fun openConnection(device: UsbDevice): Boolean {
        if (!usbManager.hasPermission(device)) {
            Log.e(TAG, "Cannot open connection: no permission for ${device.deviceName}")
            return false
        }

        val connection = usbManager.openDevice(device)
        if (connection == null) {
            Log.e(TAG, "Failed to open device ${device.deviceName}")
            return false
        }

        val usbInterface = findPrinterInterface(device)
        if (usbInterface == null) {
            Log.e(TAG, "No suitable interface found on ${device.deviceName}")
            connection.close()
            return false
        }

        connectedDevice = device
        usbConnection = connection
        printerInterface = usbInterface
        hasPermission = true

        Log.i(TAG, "Connected to printer: ${device.productName ?: device.deviceName}")
        return true
    }

    /**
     * Finds the bulk OUT endpoint on the given USB interface.
     *
     * The bulk OUT endpoint is used for sending data to the printer.
     * It must have:
     * - Type: USB_ENDPOINT_XFER_BULK (bulk transfer)
     * - Direction: USB_DIR_OUT (host to device)
     *
     * @param usbInterface The interface to search for endpoints
     * @return The bulk OUT endpoint if found, null otherwise
     */
    fun findBulkOutEndpoint(usbInterface: UsbInterface): UsbEndpoint? {
        for (i in 0 until usbInterface.endpointCount) {
            val endpoint = usbInterface.getEndpoint(i)
            if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                endpoint.direction == UsbConstants.USB_DIR_OUT
            ) {
                Log.d(TAG, "Found bulk OUT endpoint at index $i")
                return endpoint
            }
        }
        Log.w(TAG, "No bulk OUT endpoint found on interface")
        return null
    }

    /**
     * Sends data to the connected printer via USB bulk transfer.
     *
     * This method:
     * 1. Claims the printer interface exclusively
     * 2. Finds the bulk OUT endpoint
     * 3. Sends data in chunks (max 16KB per transfer)
     * 4. Releases the interface when done
     *
     * @param data The byte array to send to the printer
     * @param timeoutMs Timeout for each bulk transfer in milliseconds (default: 5000ms)
     * @return Result.success if all data was sent, Result.failure with error message otherwise
     */
    fun sendData(data: ByteArray, timeoutMs: Int = DEFAULT_TRANSFER_TIMEOUT_MS): Result<Unit> {
        val connection = usbConnection
        val usbInterface = printerInterface

        if (connection == null || usbInterface == null) {
            val errorMsg = "Printer not connected"
            Log.e(TAG, errorMsg)
            return Result.failure(PrinterNotConnectedException(errorMsg))
        }

        val endpoint = findBulkOutEndpoint(usbInterface)
        if (endpoint == null) {
            val errorMsg = "No bulk OUT endpoint found"
            Log.e(TAG, errorMsg)
            return Result.failure(EndpointNotFoundException(errorMsg))
        }

        // Claim the interface exclusively for this transfer
        if (!connection.claimInterface(usbInterface, true)) {
            val errorMsg = "Failed to claim USB interface"
            Log.e(TAG, errorMsg)
            return Result.failure(InterfaceClaimException(errorMsg))
        }

        try {
            // Send data in chunks if larger than MAX_TRANSFER_CHUNK_SIZE
            var offset = 0
            while (offset < data.size) {
                val chunkSize = minOf(MAX_TRANSFER_CHUNK_SIZE, data.size - offset)
                val chunk = if (offset == 0 && chunkSize == data.size) {
                    // Optimization: avoid copy if data fits in single chunk
                    data
                } else {
                    data.copyOfRange(offset, offset + chunkSize)
                }

                val bytesTransferred = connection.bulkTransfer(
                    endpoint,
                    chunk,
                    chunk.size,
                    timeoutMs
                )

                if (bytesTransferred < 0) {
                    val errorMsg = "Bulk transfer failed at offset $offset (error code: $bytesTransferred)"
                    Log.e(TAG, errorMsg)
                    return Result.failure(BulkTransferException(errorMsg))
                }

                Log.d(TAG, "Transferred $bytesTransferred bytes (offset: $offset, chunk: $chunkSize)")
                offset += bytesTransferred
            }

            Log.i(TAG, "Successfully sent ${data.size} bytes to printer")
            return Result.success(Unit)
        } finally {
            // Always release the interface
            connection.releaseInterface(usbInterface)
            Log.d(TAG, "Released USB interface")
        }
    }

    /**
     * Closes the current USB connection and resets state.
     */
    fun closeConnection() {
        usbConnection?.close()
        usbConnection = null
        printerInterface = null
        hasPermission = false
        connectedDevice = null
        Log.d(TAG, "Connection closed")
    }

    /**
     * Handles a USB device attachment event.
     */
    private fun handleDeviceAttached(device: UsbDevice) {
        if (!isPrinterDevice(device)) {
            Log.d(TAG, "Attached device ${device.deviceName} is not a printer")
            return
        }

        connectedDevice = device
        connectionListener?.onPrinterConnected(device)
        requestPermission(device)
    }

    /**
     * Handles a USB device detachment event.
     */
    private fun handleDeviceDetached(device: UsbDevice) {
        if (connectedDevice?.deviceId == device.deviceId) {
            Log.i(TAG, "Printer disconnected: ${device.deviceName}")
            closeConnection()
            connectionListener?.onPrinterDisconnected()
        }
    }

    /**
     * Handles the result of a USB permission request.
     */
    private fun handlePermissionResult(device: UsbDevice, granted: Boolean) {
        if (granted) {
            Log.i(TAG, "Permission granted for ${device.deviceName}")
            if (openConnection(device)) {
                connectionListener?.onPermissionGranted(device)
            }
        } else {
            Log.w(TAG, "Permission denied for ${device.deviceName}")
            hasPermission = false
            connectionListener?.onPermissionDenied(device)
        }
    }
}

/**
 * Exception thrown when attempting to send data without a connected printer.
 */
class PrinterNotConnectedException(message: String) : Exception(message)

/**
 * Exception thrown when no bulk OUT endpoint is found on the printer interface.
 */
class EndpointNotFoundException(message: String) : Exception(message)

/**
 * Exception thrown when the USB interface cannot be claimed.
 */
class InterfaceClaimException(message: String) : Exception(message)

/**
 * Exception thrown when a USB bulk transfer fails.
 */
class BulkTransferException(message: String) : Exception(message)
