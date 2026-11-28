package com.tasteo.pos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for WebViewConfigurator.
 * Tests the configuration logic that determines WebView settings.
 */
class WebViewConfiguratorTest {

    @Test
    fun `getDefaultConfig returns config with JavaScript enabled`() {
        val config = WebViewConfigurator.getDefaultConfig(isDebugBuild = false)
        assertTrue("JavaScript should be enabled", config.javaScriptEnabled)
    }

    @Test
    fun `getDefaultConfig returns config with DOM storage enabled`() {
        val config = WebViewConfigurator.getDefaultConfig(isDebugBuild = false)
        assertTrue("DOM storage should be enabled", config.domStorageEnabled)
    }

    @Test
    fun `getDefaultConfig returns config with database storage enabled`() {
        val config = WebViewConfigurator.getDefaultConfig(isDebugBuild = false)
        assertTrue("Database storage should be enabled", config.databaseEnabled)
    }

    @Test
    fun `getDefaultConfig allows mixed content in debug builds`() {
        val debugConfig = WebViewConfigurator.getDefaultConfig(isDebugBuild = true)
        assertTrue("Debug builds should allow mixed content", debugConfig.allowMixedContent)
    }

    @Test
    fun `getDefaultConfig disallows mixed content in release builds`() {
        val releaseConfig = WebViewConfigurator.getDefaultConfig(isDebugBuild = false)
        assertFalse("Release builds should not allow mixed content", releaseConfig.allowMixedContent)
    }

    @Test
    fun `getDefaultConfig disables file access for security`() {
        val config = WebViewConfigurator.getDefaultConfig(isDebugBuild = false)
        assertFalse("File access should be disabled", config.allowFileAccess)
    }

    @Test
    fun `getDefaultConfig disables content access for security`() {
        val config = WebViewConfigurator.getDefaultConfig(isDebugBuild = false)
        assertFalse("Content access should be disabled", config.allowContentAccess)
    }

    @Test
    fun `Config data class has correct default values`() {
        val config = WebViewConfigurator.Config()
        assertTrue("Default JavaScript should be enabled", config.javaScriptEnabled)
        assertTrue("Default DOM storage should be enabled", config.domStorageEnabled)
        assertTrue("Default database storage should be enabled", config.databaseEnabled)
        assertFalse("Default mixed content should be disabled", config.allowMixedContent)
        assertFalse("Default file access should be disabled", config.allowFileAccess)
        assertFalse("Default content access should be disabled", config.allowContentAccess)
    }

    @Test
    fun `Config data class allows custom values`() {
        val config = WebViewConfigurator.Config(
            javaScriptEnabled = false,
            domStorageEnabled = false,
            databaseEnabled = false,
            allowMixedContent = true,
            allowFileAccess = true,
            allowContentAccess = true
        )
        assertFalse(config.javaScriptEnabled)
        assertFalse(config.domStorageEnabled)
        assertFalse(config.databaseEnabled)
        assertTrue(config.allowMixedContent)
        assertTrue(config.allowFileAccess)
        assertTrue(config.allowContentAccess)
    }
}
