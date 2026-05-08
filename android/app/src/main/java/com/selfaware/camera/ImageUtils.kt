package com.selfaware.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

object ImageUtils {

    /** Convert a CameraX ImageProxy (YUV_420_888) to a JPEG byte array, rotated upright. */
    fun imageProxyToJpeg(image: ImageProxy, quality: Int = 70): ByteArray? {
        if (image.format != ImageFormat.YUV_420_888) return null
        val nv21 = yuv420ToNv21(image)
        val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuv.compressToJpeg(Rect(0, 0, image.width, image.height), quality, out)
        val jpeg = out.toByteArray()

        val rotation = image.imageInfo.rotationDegrees
        if (rotation == 0) return jpeg

        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        val rotOut = ByteArrayOutputStream()
        rotated.compress(Bitmap.CompressFormat.JPEG, quality, rotOut)
        bmp.recycle()
        rotated.recycle()
        return rotOut.toByteArray()
    }

    private fun yuv420ToNv21(image: ImageProxy): ByteArray {
        val planes = image.planes
        val ySize = planes[0].buffer.remaining()
        val uSize = planes[1].buffer.remaining()
        val vSize = planes[2].buffer.remaining()
        val nv21 = ByteArray(ySize + uSize + vSize)

        // Y
        copyPlane(planes[0].buffer, planes[0].rowStride, planes[0].pixelStride,
            image.width, image.height, nv21, 0)

        // VU interleaved (NV21)
        val chromaWidth = image.width / 2
        val chromaHeight = image.height / 2
        val vBuf = planes[2].buffer
        val uBuf = planes[1].buffer
        val vRowStride = planes[2].rowStride
        val uRowStride = planes[1].rowStride
        val vPixelStride = planes[2].pixelStride
        val uPixelStride = planes[1].pixelStride

        var pos = ySize
        for (row in 0 until chromaHeight) {
            for (col in 0 until chromaWidth) {
                nv21[pos++] = vBuf.get(row * vRowStride + col * vPixelStride)
                nv21[pos++] = uBuf.get(row * uRowStride + col * uPixelStride)
            }
        }
        return nv21
    }

    private fun copyPlane(buf: ByteBuffer, rowStride: Int, pixelStride: Int,
                          width: Int, height: Int, out: ByteArray, offset: Int) {
        var dst = offset
        val row = ByteArray(rowStride)
        for (y in 0 until height) {
            buf.position(y * rowStride)
            val toRead = minOf(rowStride, buf.remaining())
            buf.get(row, 0, toRead)
            if (pixelStride == 1) {
                System.arraycopy(row, 0, out, dst, width)
                dst += width
            } else {
                for (x in 0 until width) {
                    out[dst++] = row[x * pixelStride]
                }
            }
        }
    }
}
