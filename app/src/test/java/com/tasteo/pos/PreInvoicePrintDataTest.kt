package com.tasteo.pos

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for PreInvoicePrintData JSON parsing.
 */
class PreInvoicePrintDataTest {

    @Test
    fun `fromJson parses valid pre-invoice JSON`() {
        val json = """
            {
                "type": "pre-invoice",
                "content": "LA CUENTA\nLine 2\n",
                "tableNumber": "5"
            }
        """.trimIndent()

        val data = PreInvoicePrintData.fromJson(json)

        assertEquals("LA CUENTA\nLine 2\n", data.content)
        assertEquals("5", data.tableNumber)
    }

    @Test
    fun `TYPE constant is 'pre-invoice'`() {
        assertEquals("pre-invoice", PreInvoicePrintData.TYPE)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws for missing content`() {
        val json = """
            {
                "type": "pre-invoice",
                "tableNumber": "5"
            }
        """.trimIndent()

        PreInvoicePrintData.fromJson(json)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws for missing tableNumber`() {
        val json = """
            {
                "type": "pre-invoice",
                "content": "LA CUENTA"
            }
        """.trimIndent()

        PreInvoicePrintData.fromJson(json)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws for malformed JSON`() {
        PreInvoicePrintData.fromJson("{ not valid json")
    }

    @Test
    fun `fromJson handles multiline content`() {
        val multilineContent = """Line 1
Line 2
Line 3
====="""
        val json = """
            {
                "type": "pre-invoice",
                "content": "${multilineContent.replace("\n", "\\n")}",
                "tableNumber": "12"
            }
        """.trimIndent()

        val data = PreInvoicePrintData.fromJson(json)

        assertEquals(multilineContent, data.content)
    }

    @Test
    fun `fromJson handles Spanish characters`() {
        val json = """
            {
                "type": "pre-invoice",
                "content": "La Cuenta - Café €",
                "tableNumber": "Terraza 1"
            }
        """.trimIndent()

        val data = PreInvoicePrintData.fromJson(json)

        assertEquals("La Cuenta - Café €", data.content)
        assertEquals("Terraza 1", data.tableNumber)
    }

    @Test
    fun `fromJson handles table number as string`() {
        // Table number might be a number or a string like "Terraza 1"
        val json = """
            {
                "type": "pre-invoice",
                "content": "Content",
                "tableNumber": "Mesa VIP 3"
            }
        """.trimIndent()

        val data = PreInvoicePrintData.fromJson(json)

        assertEquals("Mesa VIP 3", data.tableNumber)
    }
}
