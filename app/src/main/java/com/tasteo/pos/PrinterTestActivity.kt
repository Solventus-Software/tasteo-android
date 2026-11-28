package com.tasteo.pos

import android.content.Intent
import android.graphics.Color
import android.hardware.usb.UsbDevice
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Test activity for verifying USB printer functionality without WebView.
 *
 * This activity provides:
 * - Real-time printer connection status display
 * - Manual scan for printers button
 * - Test print button that sends a hardcoded test receipt
 * - Result log showing success/failure details
 *
 * Use this to verify the Kotlin USB printing module works independently
 * before testing the full WebView integration.
 */
class PrinterTestActivity : AppCompatActivity(), UsbPrinterManager.ConnectionListener {

    private lateinit var usbPrinterManager: UsbPrinterManager

    private lateinit var statusIndicator: View
    private lateinit var statusText: TextView
    private lateinit var deviceNameText: TextView
    private lateinit var scanButton: Button
    private lateinit var testPrintButton: Button
    private lateinit var resultText: TextView
    private lateinit var backButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_printer_test)

        // Initialize views
        statusIndicator = findViewById(R.id.statusIndicator)
        statusText = findViewById(R.id.statusText)
        deviceNameText = findViewById(R.id.deviceNameText)
        scanButton = findViewById(R.id.scanButton)
        testPrintButton = findViewById(R.id.testPrintButton)
        resultText = findViewById(R.id.resultText)
        backButton = findViewById(R.id.backButton)

        // Initialize USB printer manager
        usbPrinterManager = UsbPrinterManager(this)
        usbPrinterManager.setConnectionListener(this)
        usbPrinterManager.register()

        // Set up button listeners
        scanButton.setOnClickListener {
            appendLog("Scanning for printers...")
            usbPrinterManager.scanForPrinters()
        }

        testPrintButton.setOnClickListener {
            performTestPrint()
        }

        backButton.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        // Update initial UI state
        updateConnectionStatus()
    }

    override fun onDestroy() {
        usbPrinterManager.unregister()
        super.onDestroy()
    }

    // UsbPrinterManager.ConnectionListener implementation

    override fun onPrinterConnected(device: UsbDevice) {
        appendLog("Printer connected: ${device.productName ?: device.deviceName}")
        updateConnectionStatus()
    }

    override fun onPrinterDisconnected() {
        appendLog("Printer disconnected")
        updateConnectionStatus()
    }

    override fun onPermissionGranted(device: UsbDevice) {
        appendLog("USB permission granted")
        updateConnectionStatus()
    }

    override fun onPermissionDenied(device: UsbDevice) {
        appendLog("USB permission DENIED - cannot print")
        updateConnectionStatus()
    }

    private fun updateConnectionStatus() {
        runOnUiThread {
            if (usbPrinterManager.isConnected) {
                statusIndicator.setBackgroundColor(Color.parseColor("#4CAF50")) // Green
                statusText.text = "Connected"
                deviceNameText.text = usbPrinterManager.deviceName ?: "Unknown device"
                testPrintButton.isEnabled = true
            } else if (usbPrinterManager.device != null) {
                // Device attached but not fully connected (waiting for permission)
                statusIndicator.setBackgroundColor(Color.parseColor("#FFC107")) // Yellow
                statusText.text = "Waiting for permission..."
                deviceNameText.text = usbPrinterManager.device?.productName
                    ?: usbPrinterManager.device?.deviceName
                    ?: "Unknown device"
                testPrintButton.isEnabled = false
            } else {
                statusIndicator.setBackgroundColor(Color.parseColor("#F44336")) // Red
                statusText.text = "Disconnected"
                deviceNameText.text = "No printer detected"
                testPrintButton.isEnabled = false
            }
        }
    }

    private fun performTestPrint() {
        appendLog("Starting test print...")
        testPrintButton.isEnabled = false

        // Create test order data
        val testOrder = createTestOrder()
        appendLog("Test order created: ${testOrder.orderCode}")

        // Build ESC/POS receipt
        val escPosBuilder = EscPosBuilder()
        val receiptBytes = escPosBuilder.buildReceipt(testOrder)
        appendLog("Receipt built: ${receiptBytes.size} bytes")

        // Send to printer
        appendLog("Sending to printer...")
        val result = usbPrinterManager.sendData(receiptBytes)

        result.fold(
            onSuccess = {
                appendLog("SUCCESS! Receipt printed.")
                appendLog("Check the printer for output.")
            },
            onFailure = { exception ->
                appendLog("FAILED: ${exception.message}")
                appendLog("Exception type: ${exception::class.simpleName}")
            }
        )

        testPrintButton.isEnabled = usbPrinterManager.isConnected
    }

    private fun createTestOrder(): OrderData {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val currentDate = dateFormat.format(Date())

        return OrderData(
            orderCode = "TEST-${System.currentTimeMillis() % 10000}",
            orderDate = currentDate,
            restaurantName = "Test Restaurant",
            restaurantAddress = "123 Test Street, Test City",
            items = listOf(
                OrderItem(
                    name = "Hamburguesa Clasica",
                    quantity = 2,
                    unitPrice = 8.50,
                    totalPrice = 17.00,
                    options = listOf(
                        ItemOption("Extra queso"),
                        ItemOption("Sin cebolla")
                    )
                ),
                OrderItem(
                    name = "Coca Cola",
                    quantity = 2,
                    unitPrice = 2.50,
                    totalPrice = 5.00,
                    options = emptyList()
                ),
                OrderItem(
                    name = "Patatas Fritas",
                    quantity = 1,
                    unitPrice = 3.50,
                    totalPrice = 3.50,
                    options = listOf(
                        ItemOption("Con ketchup")
                    )
                )
            ),
            total = 25.50,
            paymentMethod = "card"
        )
    }

    private fun appendLog(message: String) {
        runOnUiThread {
            val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val currentText = resultText.text.toString()
            val newText = if (currentText == "Waiting for test...") {
                "[$timestamp] $message"
            } else {
                "$currentText\n[$timestamp] $message"
            }
            resultText.text = newText
        }
    }
}
