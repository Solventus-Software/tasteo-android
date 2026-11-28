package com.tasteo.pos

import android.annotation.SuppressLint
import android.hardware.usb.UsbDevice
import android.net.http.SslError
import android.os.Bundle
import android.util.Log
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

private const val TAG = "MainActivity"
private const val JAVASCRIPT_INTERFACE_NAME = "TasteoPrinter"

/**
 * Main activity that hosts a full-screen WebView for the Tasteo web app.
 *
 * Features:
 * - Loads URL from BuildConfig.TASTEO_URL (the tasteoUrl Gradle property)
 * - JavaScript and DOM storage enabled for React app
 * - Back button handles WebView navigation history before exiting
 * - SSL errors handled gracefully in debug builds for localhost development
 * - PrinterBridge exposed as window.TasteoPrinter for native printing
 */
class MainActivity : AppCompatActivity(), UsbPrinterManager.ConnectionListener {

    private lateinit var webView: WebView
    private lateinit var printerBridge: PrinterBridge
    private lateinit var usbPrinterManager: UsbPrinterManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize USB printer manager first (needed for PrinterBridge)
        usbPrinterManager = UsbPrinterManager(this)
        usbPrinterManager.setConnectionListener(this)
        usbPrinterManager.register()

        webView = findViewById(R.id.webView)
        configureWebView()
        setupBackPressedHandler()
        loadTasteoUrl()
    }

    @SuppressLint("JavascriptInterface")
    private fun configureWebView() {
        val config = WebViewConfigurator.getDefaultConfig(BuildConfig.DEBUG)
        WebViewConfigurator.applyConfig(webView, config)
        webView.webViewClient = TasteoWebViewClient()

        // Register PrinterBridge as window.TasteoPrinter for JavaScript access
        // Pass UsbPrinterManager to enable actual printing functionality
        printerBridge = PrinterBridge(usbPrinterManager)
        webView.addJavascriptInterface(printerBridge, JAVASCRIPT_INTERFACE_NAME)
    }

    private fun setupBackPressedHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    // No more history, allow default back behavior (exit app)
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun loadTasteoUrl() {
        webView.loadUrl(BuildConfig.TASTEO_URL)
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        usbPrinterManager.unregister()
        webView.destroy()
        super.onDestroy()
    }

    // UsbPrinterManager.ConnectionListener implementation

    override fun onPrinterConnected(device: UsbDevice) {
        Log.i(TAG, "Printer connected: ${device.productName ?: device.deviceName}")
    }

    override fun onPrinterDisconnected() {
        Log.i(TAG, "Printer disconnected")
    }

    override fun onPermissionGranted(device: UsbDevice) {
        Log.i(TAG, "USB permission granted for: ${device.productName ?: device.deviceName}")
    }

    override fun onPermissionDenied(device: UsbDevice) {
        Log.w(TAG, "USB permission denied for: ${device.productName ?: device.deviceName}")
    }

    /**
     * Custom WebViewClient for handling Tasteo-specific behavior.
     */
    private inner class TasteoWebViewClient : WebViewClient() {

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            // Handle all URLs within the WebView
            return false
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            super.onReceivedError(view, request, error)
            // Error handling can be enhanced later (e.g., show offline page)
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?
        ) {
            // In debug builds, allow SSL errors for localhost development
            // In release builds, reject all SSL errors for security
            if (BuildConfig.DEBUG) {
                handler?.proceed()
            } else {
                handler?.cancel()
            }
        }
    }
}
