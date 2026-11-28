package com.tasteo.pos

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for InvoicePrintData JSON parsing.
 */
class InvoicePrintDataTest {

    @Test
    fun `fromJson parses valid invoice JSON`() {
        val json = """
            {
                "type": "invoice",
                "content": "FACTURA SIMPLIFICADA\nLine 2\n",
                "invoiceNumber": "FS2026-000001"
            }
        """.trimIndent()

        val data = InvoicePrintData.fromJson(json)

        assertEquals("FACTURA SIMPLIFICADA\nLine 2\n", data.content)
        assertEquals("FS2026-000001", data.invoiceNumber)
    }

    @Test
    fun `TYPE constant is 'invoice'`() {
        assertEquals("invoice", InvoicePrintData.TYPE)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws for missing content`() {
        val json = """
            {
                "type": "invoice",
                "invoiceNumber": "FS2026-000001"
            }
        """.trimIndent()

        InvoicePrintData.fromJson(json)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws for missing invoiceNumber`() {
        val json = """
            {
                "type": "invoice",
                "content": "FACTURA SIMPLIFICADA"
            }
        """.trimIndent()

        InvoicePrintData.fromJson(json)
    }

    @Test(expected = JSONException::class)
    fun `fromJson throws for malformed JSON`() {
        InvoicePrintData.fromJson("{ not valid json")
    }

    @Test
    fun `fromJson handles multiline content`() {
        val multilineContent = """Line 1
Line 2
Line 3
====="""
        val json = """
            {
                "type": "invoice",
                "content": "${multilineContent.replace("\n", "\\n")}",
                "invoiceNumber": "FS2026-000042"
            }
        """.trimIndent()

        val data = InvoicePrintData.fromJson(json)

        assertEquals(multilineContent, data.content)
    }

    @Test
    fun `fromJson handles Spanish characters`() {
        val json = """
            {
                "type": "invoice",
                "content": "Café Señor José €",
                "invoiceNumber": "FS2026-000001"
            }
        """.trimIndent()

        val data = InvoicePrintData.fromJson(json)

        assertEquals("Café Señor José €", data.content)
    }
}
