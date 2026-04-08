package com.example.androidocr

import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Preprocesses a grayscale bitmap into the input tensor expected by the TFLite OCR model.
 * Model expects: [1, 1, height, width] float32 tensor normalized to [-1, 1] (mean=0.5, std=0.5)
 * Input: Bitmap (any width, height=32, grayscale or will be converted)
 */
object ImagePreprocessor {

    private const val INPUT_HEIGHT = 32
    private const val INPUT_CHANNELS = 1
    private const val PIXEL_MEAN = 0.5f
    private const val PIXEL_STD = 0.5f

    /**
     * Converts Bitmap to normalized float tensor.
     * Assumes bitmap is already resized to height=32; width is preserved.
     * Normalization: (pixel / 255 - mean) / std
     */
    fun preprocess(bitmap: Bitmap): ByteBuffer {
        // Ensure bitmap is grayscale and height=32
        val inputBitmap = if (bitmap.width <= 0 || bitmap.height <= 0) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap,
                (bitmap.width * INPUT_HEIGHT / bitmap.height).coerceAtLeast(1),
                INPUT_HEIGHT,
                true)
        }

        // Force to grayscale (already grayscale in practice)
        val width = inputBitmap.width
        val height = inputBitmap.height
        val inputSize = 1 * 1 * height * width * 4 // 4 bytes per float
        val inputBuffer: ByteBuffer = ByteBuffer.allocateDirect(inputSize)
            .order(ByteOrder.nativeOrder())

        // Temporary array for RGB values
        val pixels = IntArray(width * height)
        inputBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        // Convert each pixel to normalized float
        for (pixelValue in pixels) {
            // Extract grayscale value (assuming RGB, but we take average or R channel if already gray)
            val red = (pixelValue shr 16 and 0xFF)
            val green = (pixelValue shr 8 and 0xFF)
            val blue = pixelValue and 0xFF
            val gray = (red + green + blue) / 3

            // Normalize to [-1, 1] : (gray/255 - 0.5) / 0.5 = gray/127.5 - 1
            val normalized = (gray / 127.5f) - 1f
            inputBuffer.putFloat(normalized)
        }

        inputBuffer.rewind()
        return inputBuffer
    }
}