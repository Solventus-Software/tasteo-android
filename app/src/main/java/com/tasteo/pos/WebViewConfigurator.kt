package com.tasteo.pos

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView

/**
 * Configures WebView settings for the Tasteo app.
 * Extracted as a separate class to allow testing of configuration logic.
 */
object WebViewConfigurator {

    /**
     * Configuration parameters for the WebView.
     */
    data class Config(
        val javaScriptEnabled: Boolean = true,
        val domStorageEnabled: Boolean = true,
        val databaseEnabled: Boolean = true,
        val allowMixedContent: Boolean = false,
        val allowFileAccess: Boolean = false,
        val allowContentAccess: Boolean = false
    )

    /**
     * Returns the default configuration for the Tasteo app.
     * @param isDebugBuild Whether this is a debug build (affects mixed content policy)
     */
    fun getDefaultConfig(isDebugBuild: Boolean): Config {
        return Config(
            javaScriptEnabled = true,
            domStorageEnabled = true,
            databaseEnabled = true,
            allowMixedContent = isDebugBuild,
            allowFileAccess = false,
            allowContentAccess = false
        )
    }

    /**
     * Applies the configuration to a WebView.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun applyConfig(webView: WebView, config: Config) {
        webView.settings.apply {
            javaScriptEnabled = config.javaScriptEnabled
            domStorageEnabled = config.domStorageEnabled
            databaseEnabled = config.databaseEnabled

            mixedContentMode = if (config.allowMixedContent) {
                WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            } else {
                WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }

            cacheMode = WebSettings.LOAD_DEFAULT
            loadWithOverviewMode = true
            useWideViewPort = true

            allowFileAccess = config.allowFileAccess
            allowContentAccess = config.allowContentAccess
        }
    }
}
