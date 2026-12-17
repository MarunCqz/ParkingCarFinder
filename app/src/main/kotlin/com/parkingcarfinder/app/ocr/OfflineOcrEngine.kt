package com.parkingcarfinder.app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import com.parkingcarfinder.app.media.PhotoFiles
import com.parkingcarfinder.app.data.ParkingTextParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt

data class OcrReading(
    val rawText: String,
    val confidence: Int,
)

/**
 * Recognition-only PP-OCRv4 mobile model running through ONNX Runtime.
 *
 * The guided shutter places the floor label inside a fixed band, so the costly
 * text detector is unnecessary: we crop that band, resize it to the recognizer's
 * 48px input height and decode the model's embedded character dictionary.
 */
object OfflineOcrEngine {
    const val INPUT_HEIGHT = 48

    // Keep these values in sync with CameraReadingOverlay's target rectangle.
    const val ROI_LEFT = 0.06f
    const val ROI_TOP = 0.68f
    const val ROI_RIGHT = 0.94f
    const val ROI_BOTTOM = 0.93f

    // Scan from the floor upward. The bottom line wins whenever it contains a
    // valid parking label, so a higher licence plate or body decal is ignored.
    private data class TextLane(val top: Float, val bottom: Float)
    private val TEXT_LANES = listOf(
        TextLane(top = 0.76f, bottom = 0.93f),
        TextLane(top = 0.70f, bottom = 0.88f),
        TextLane(top = 0.68f, bottom = 0.83f),
    )

    private val lock = Mutex()

    @Volatile
    private var recognizer: PpOcrRecognizer? = null

    suspend fun recognize(
        context: Context,
        imagePath: String,
    ): Result<OcrReading> = withContext(Dispatchers.Default) {
        runCatching {
            lock.withLock {
                val model = recognizer ?: PpOcrRecognizer(context.applicationContext).also {
                    recognizer = it
                }
                val source = PhotoFiles.loadOrientedBitmap(imagePath, maxDimension = 2400)
                    ?: throw IOException("无法读取这张照片")
                try {
                    var fallback = OcrReading(rawText = "", confidence = 0)
                    var chosen: OcrReading? = null
                    for (lane in TEXT_LANES) {
                        val left = (source.width * ROI_LEFT).roundToInt().coerceIn(0, source.width - 1)
                        val top = (source.height * lane.top).roundToInt().coerceIn(0, source.height - 1)
                        val right = (source.width * ROI_RIGHT).roundToInt().coerceIn(left + 1, source.width)
                        val bottom = (source.height * lane.bottom).roundToInt().coerceIn(top + 1, source.height)
                        val crop = Bitmap.createBitmap(source, left, top, right - left, bottom - top)
                        val reading = try {
                            model.recognize(crop)
                        } finally {
                            crop.recycle()
                        }
                        if (reading.confidence > fallback.confidence) fallback = reading
                        val hasParkingCandidate = ParkingTextParser.candidates(reading.rawText).isNotEmpty()
                        if (hasParkingCandidate && reading.confidence >= 45) {
                            chosen = reading
                            break
                        }
                    }
                    chosen ?: fallback
                } finally {
                    source.recycle()
                }
            }
        }
    }
}

private class PpOcrRecognizer(context: Context) {
    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val vocabulary: List<String>

    init {
        val modelBytes = context.assets.open("ocr/ppocrv4_rec.ort").use { it.readBytes() }
        val options = OrtSession.SessionOptions()
        val created = try {
            environment.createSession(modelBytes, options)
        } finally {
            options.close()
        }
        val characterList = created.metadata.customMetadata["character"]
            ?: run {
                created.close()
                throw IOException("离线识别模型缺少字符表")
            }
        vocabulary = buildList {
            add("blank")
            addAll(characterList.split('\n'))
            add(" ")
        }
        session = created
    }

    fun recognize(bitmap: Bitmap): OcrReading {
        val resizedWidth = ceil(OfflineOcrEngine.INPUT_HEIGHT * bitmap.width.toDouble() / bitmap.height)
            .toInt()
            .coerceAtLeast(32)
        // PP-OCR pads short lines to a minimum width of 320 with midpoint gray (0 after normalization).
        val tensorWidth = maxOf(320, resizedWidth)
        val scaled = Bitmap.createScaledBitmap(bitmap, resizedWidth, OfflineOcrEngine.INPUT_HEIGHT, true)
        return try {
            val pixels = IntArray(resizedWidth * OfflineOcrEngine.INPUT_HEIGHT)
            scaled.getPixels(pixels, 0, resizedWidth, 0, 0, resizedWidth, OfflineOcrEngine.INPUT_HEIGHT)
            val plane = tensorWidth * OfflineOcrEngine.INPUT_HEIGHT
            val input = FloatArray(plane * 3)
            pixels.forEachIndexed { index, color ->
                val row = index / resizedWidth
                val column = index % resizedWidth
                val target = row * tensorWidth + column
                // PaddleOCR training/inference consumes BGR channel order.
                input[target] = ((color and 0xFF) / 127.5f) - 1f
                input[plane + target] = (((color ushr 8) and 0xFF) / 127.5f) - 1f
                input[plane * 2 + target] = (((color ushr 16) and 0xFF) / 127.5f) - 1f
            }
            val shape = longArrayOf(1, 3, OfflineOcrEngine.INPUT_HEIGHT.toLong(), tensorWidth.toLong())
            OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), shape).use { tensor ->
                session.run(mapOf("x" to tensor)).use { outputs ->
                    val output = outputs[0] as OnnxTensor
                    @Suppress("UNCHECKED_CAST")
                    val logits = output.value as Array<Array<FloatArray>>
                    decode(logits[0])
                }
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun decode(logits: Array<FloatArray>): OcrReading {
        val text = StringBuilder()
        var previous = -1
        var confidenceSum = 0f
        var emitted = 0
        for (row in logits) {
            var bestIndex = 0
            var bestProbability = row[0]
            for (index in 1 until row.size) {
                if (row[index] > bestProbability) {
                    bestProbability = row[index]
                    bestIndex = index
                }
            }
            if (bestIndex != 0 && bestIndex != previous && bestIndex < vocabulary.size) {
                text.append(vocabulary[bestIndex])
                confidenceSum += bestProbability
                emitted += 1
            }
            previous = bestIndex
        }
        val confidence = if (emitted == 0) 0 else ((confidenceSum / emitted) * 100f).roundToInt()
        return OcrReading(
            rawText = text.toString().trim(),
            confidence = confidence.coerceIn(0, 100),
        )
    }
}
