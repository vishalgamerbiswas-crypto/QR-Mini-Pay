package com.example

import com.example.domain.IstDateTimeUtils
import com.example.domain.UpiUriUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiQrStudioUnitTest {

    @Test
    fun `upi id validation accepts valid handles and rejects invalid formats`() {
        assertTrue(UpiUriUtils.validateUpiId("Merchant.Shop_01@okaxis").isValid)
        assertEquals(
            "merchant.shop_01@okaxis",
            UpiUriUtils.validateUpiId("  Merchant.Shop_01@okaxis ").normalizedUpiId
        )

        assertFalse(UpiUriUtils.validateUpiId("").isValid)
        assertFalse(UpiUriUtils.validateUpiId("no-at-symbol").isValid)
        assertFalse(UpiUriUtils.validateUpiId("has space@okaxis").isValid)
        assertFalse(UpiUriUtils.validateUpiId("a@b@okaxis").isValid)
        assertFalse(UpiUriUtils.validateUpiId("user@123").isValid)
    }

    @Test
    fun `payment uri builds and parses cleanly across multiple amounts`() {
        val amounts = listOf(10.0, 20.0, 30.0, 50.0, 100.0, 149.5)
        for (amt in amounts) {
            val uri = UpiUriUtils.buildUpiPaymentUri(
                upiId = "chai.point@okicici",
                payeeName = "Chai & Snacks",
                amount = amt
            )
            assertTrue(uri.startsWith("upi://pay?pa=chai.point%40okicici"))
            assertTrue(uri.contains("pn=Chai%20%26%20Snacks"))
            assertTrue(uri.endsWith("&cu=INR"))

            val parsed = UpiUriUtils.parseUpiPaymentUri(uri)
            assertNotNull(parsed)
            assertEquals("chai.point@okicici", parsed?.upiId)
            assertEquals("Chai & Snacks", parsed?.payeeName)
            assertEquals(amt, parsed?.amount ?: 0.0, 0.001)
            assertTrue(parsed?.isValidUpiId == true)
        }
    }

    @Test
    fun `zxing qr round trip encodes and decodes exact upi payment uri and amount`() {
        val testAmounts = listOf(10.0, 20.0, 30.0, 50.0, 100.0, 299.75)
        val writer = QRCodeWriter()
        val reader = QRCodeReader()
        val encodeHints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val decodeHints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )

        for (amount in testAmounts) {
            val uri = UpiUriUtils.buildUpiPaymentUri("studio.merchant@ybl", "Studio Store", amount)
            val matrix = writer.encode(uri, BarcodeFormat.QR_CODE, 400, 400, encodeHints)
            val pixels = IntArray(matrix.width * matrix.height)
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    pixels[y * matrix.width + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                }
            }
            val source = RGBLuminanceSource(matrix.width, matrix.height, pixels)
            reader.reset()
            val decoded = reader.decode(BinaryBitmap(HybridBinarizer(source)), decodeHints).text
            assertEquals(uri, decoded)

            val parsed = UpiUriUtils.parseUpiPaymentUri(decoded)
            assertNotNull(parsed)
            assertEquals("studio.merchant@ybl", parsed?.upiId)
            assertEquals("Studio Store", parsed?.payeeName)
            assertEquals(amount, parsed?.amount ?: 0.0, 0.001)
        }
    }

    @Test
    fun `non upi qr string is rejected cleanly`() {
        assertNull(UpiUriUtils.parseUpiPaymentUri("https://example.com/pay"))
        val invalidUpi = UpiUriUtils.parseUpiPaymentUri("upi://pay?pa=invalid&am=50&cu=INR")
        assertNotNull(invalidUpi)
        assertFalse(invalidUpi!!.isValidUpiId)
    }

    @Test
    fun `ist timestamp formatter outputs IST timezone`() {
        val epochMillis = 1797069600000L
        val formatted = IstDateTimeUtils.formatIstDateTime(epochMillis)
        assertTrue("Expected IST suffix in $formatted", formatted.endsWith("IST"))
        assertTrue("Expected 12 Dec 2026 in $formatted", formatted.contains("12 Dec 2026"))
    }
}
