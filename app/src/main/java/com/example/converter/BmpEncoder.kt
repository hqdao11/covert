package com.example.converter

import android.graphics.Bitmap
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Clean 24-bit uncompressed BMP encoder (little-endian DIB BITMAPINFOHEADER).
 */
object BmpEncoder {
    fun writeBmp(bitmap: Bitmap, out: OutputStream) {
        val width = bitmap.width
        val height = bitmap.height
        val rowBytes = width * 3
        val rowPadding = (4 - (rowBytes % 4)) % 4
        val paddedRowSize = rowBytes + rowPadding
        val imageSize = paddedRowSize * height
        val fileSize = 54 + imageSize

        val header = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN)
        // BITMAPFILEHEADER (14 bytes)
        header.put('B'.code.toByte())
        header.put('M'.code.toByte())
        header.putInt(fileSize)
        header.putShort(0)
        header.putShort(0)
        header.putInt(54) // pixel data offset

        // BITMAPINFOHEADER (40 bytes)
        header.putInt(40) // header size
        header.putInt(width)
        header.putInt(height) // positive = bottom-up
        header.putShort(1) // planes
        header.putShort(24) // bits per pixel
        header.putInt(0) // BI_RGB uncompressed
        header.putInt(imageSize)
        header.putInt(2835) // 72 DPI
        header.putInt(2835)
        header.putInt(0)
        header.putInt(0)

        out.write(header.array())

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val rowBuf = ByteArray(paddedRowSize)

        for (y in height - 1 downTo 0) {
            val rowOffset = y * width
            var pos = 0
            for (x in 0 until width) {
                val c = pixels[rowOffset + x]
                rowBuf[pos++] = (c and 0xFF).toByte() // B
                rowBuf[pos++] = ((c shr 8) and 0xFF).toByte() // G
                rowBuf[pos++] = ((c shr 16) and 0xFF).toByte() // R
            }
            for (p in 0 until rowPadding) {
                rowBuf[pos++] = 0
            }
            out.write(rowBuf)
        }
        out.flush()
    }
}
