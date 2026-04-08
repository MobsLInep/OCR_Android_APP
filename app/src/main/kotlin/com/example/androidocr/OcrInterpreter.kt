package com.example.androidocr

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import org.tensorflow.lite.nnapi.NnApiDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Loads the quantized TFLite OCR model from assets and runs inference with GPU/NNAPI/CPU fallback.
 * Greedily decodes CTC output to text.
 *
 * @param context Android context
 */
class OcrInterpreter private constructor(
    private val interpreter: Interpreter,
    private val delegate: Any? // Holds GpuDelegate or NnApiDelegate for closing
) : AutoCloseable {

    companion object {
        private const val MODEL_NAME = "ocr_int8.tflite"

        /**
         * Creates an OcrInterpreter, loading the model from assets and selecting the best delegate.
         */
        fun create(context: Context): OcrInterpreter {
            // Load model file into ByteBuffer
            val fileDescriptor = context.assets.openFd(MODEL_NAME)
            val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
            val fileChannel = inputStream.channel
            val startOffset = fileDescriptor.startOffset
            val declaredLength = fileDescriptor.declaredLength
            val modelBuffer: ByteBuffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
            modelBuffer.order(ByteOrder.nativeOrder())

            // Try GPU delegate, fallback to NNAPI, then CPU
            var delegateObj: Any? = null
            val options = Interpreter.Options().apply {
                // Enable NNAPI by default if no explicit delegate added
                setUseNNAPI(false) // we will add delegate explicitly if available
                // Set number of threads for CPU
                setNumThreads(4)
            }

            // Try GPU first (requires OpenGL ES 3.1+)
            try {
                if (GpuDelegate.isSupported()) {
                    delegateObj = GpuDelegate()
                    options.addDelegate(delegateObj)
                }
            } catch (e: Exception) {
                // GPU not available; continue
            }

            // If no GPU delegate, try NNAPI
            if (delegateObj == null) {
                try {
                    if (NnApiDelegate.isAvailable()) {
                        delegateObj = NnApiDelegate()
                        options.addDelegate(delegateObj)
                    }
                } catch (e: Exception) {
                    // NNAPI not available; continue with CPU
                }
            }

            val interpreter = Interpreter(modelBuffer, options)
            return OcrInterpreter(interpreter, delegateObj)
        }
    }

    /**
     * Runs OCR on a preprocessed grayscale bitmap (already resized to 32px height).
     * Returns extracted text or throws.
     */
    fun runOcr(bitmap: Bitmap): String {
        // Preprocess bitmap to input tensor (1x1x32xW)
        val inputBuffer = ImagePreprocessor.preprocess(bitmap)

        // Get output shape from model: typically [1, timeSteps, numClasses]
        val outputShape = interpreter.getOutputTensor(0).shape // e.g., [1, T, C]
        val timeSteps = outputShape[1]
        val numClasses = outputShape[2]

        // Allocate output array
        val output = Array(1) { Array(timeSteps) { FloatArray(numClasses) } }

        // Run inference
        interpreter.run(inputBuffer, output)

        // Greedy CTC decode
        return decodeCtc(output[0])
    }

    /**
     * CTC greedy decoder assuming blank token at index 0.
     */
    private fun decodeCtc(sequence: Array<FloatArray>): String {
        val sb = StringBuilder()
        var prevClass = -1
        for (timestep in sequence) {
            // Find max class index
            var maxIdx = 0
            var maxVal = Float.NEGATIVE_INFINITY
            for (i in timestep.indices) {
                if (timestep[i] > maxVal) {
                    maxVal = timestep[i]
                    maxIdx = i
                }
            }
            // Skip blanks (assuming blank=0) and repeated labels
            if (maxIdx == 0) continue
            if (maxIdx == prevClass) continue
            // Convert label to character (here we just use raw integer string; a real mapping would be applied)
            sb.append(maxIdx.toString()).append(' ')
            prevClass = maxIdx
        }
        return sb.toString().trimEnd()
    }

    override fun close() {
        interpreter.close()
        if (delegate is AutoCloseable) {
            try {
                delegate.close()
            } catch (_: Exception) {
                // ignore
            }
        }
    }
}
