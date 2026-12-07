package dev.pispark.app.pairing

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadQrTest {
    /** A camera-like frame: grey, with the code drawn in the middle and the rows padded as cameras do. */
    private fun frame(
        text: String,
        width: Int = 640,
        height: Int = 480,
        stride: Int = 704,
    ): ByteArray {
        val bytes = ByteArray(stride * height) { 0x80.toByte() }
        val code = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 300, 300)
        val left = (width - code.width) / 2
        val top = (height - code.height) / 2
        for (y in 0 until code.height) {
            for (x in 0 until code.width) {
                bytes[(top + y) * stride + left + x] = if (code[x, y]) 0x10 else 0xF0.toByte()
            }
        }
        return bytes
    }

    @Test
    fun readsPiSparksPairingCodeFromAFrame() {
        val link = "https://hydrogen.tail1a4.ts.net/pair#code=123456&name=Hydrogen"
        val text = readQr(qrReader(), frame(link), 704, 640, 480)
        assertEquals(link, text)
        assertEquals(PairingLink("https://hydrogen.tail1a4.ts.net", "123456", "Hydrogen"), parsePairingLink(text!!, false))
    }

    @Test
    fun aFrameWithoutACodeReadsNothing() {
        assertNull(readQr(qrReader(), ByteArray(704 * 480) { 0x80.toByte() }, 704, 640, 480))
    }
}
