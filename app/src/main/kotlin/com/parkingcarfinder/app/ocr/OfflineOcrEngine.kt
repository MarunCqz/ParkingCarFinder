package com.parkingcarfinder.app.ocr

import android.content.Context
import com.googlecode.tesseract.android.TessBaseAPI
import com.parkingcarfinder.app.media.PhotoFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class OcrReading(
    val rawText: String,
    val confidence: Int,
)

/**
 * Offline Tesseract engine. Both fast LSTM models are APK assets; they are copied
 * once into app-private storage because TessBaseAPI requires a filesystem path.
 */
object OfflineOcrEngine {
    private const val LANGUAGES = "chi_sim+eng"
    private val recursiveLock = Mutex()

    @Volatile
    private var engine: TessBaseAPI? = null

    suspend fun recognize(
        context: Context,
        imagePath: String,
    ): Result<OcrReading> = withContext(Dispatchers.IO) {
        runCatching {
            recursiveLock.withLock {
                val appContext = context.applicationContext
                val api = obtainEngine(appContext)
                val bitmap = PhotoFiles.loadOrientedBitmap(imagePath, maxDimension = 1800)
                    ?: throw IOException("无法读取这张照片")
                try {
                    api.setImage(bitmap)
                    val text = api.utF8Text.orEmpty().trim()
                    val confidence = api.meanConfidence().coerceIn(0, 100)
                    api.clear()
                    OcrReading(rawText = text, confidence = confidence)
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun obtainEngine(context: Context): TessBaseAPI {
        engine?.let { return it }
        val dataRoot = ensureModels(context)
        val created = TessBaseAPI()
        if (!created.init(dataRoot.absolutePath, LANGUAGES, TessBaseAPI.OEM_LSTM_ONLY)) {
            created.recycle()
            throw IOException("离线识别模型初始化失败")
        }
        created.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
        created.setVariable("preserve_interword_spaces", "1")
        created.setVariable("user_defined_dpi", "300")
        engine = created
        return created
    }

    private fun ensureModels(context: Context): File {
        val root = File(context.filesDir, "offline_ocr")
        val tessdata = File(root, "tessdata")
        if (!tessdata.exists() && !tessdata.mkdirs()) {
            throw IOException("无法创建离线模型目录")
        }
        MODEL_FILES.forEach { (name, expectedSize) ->
            val destination = File(tessdata, name)
            if (destination.isFile && destination.length() == expectedSize) return@forEach
            val temporary = File(tessdata, "$name.part")
            try {
                context.assets.open("tessdata/$name").use { input ->
                    FileOutputStream(temporary).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                if (temporary.length() != expectedSize) {
                    throw IOException("离线模型文件不完整：$name")
                }
                if (destination.exists()) destination.delete()
                if (!temporary.renameTo(destination)) {
                    throw IOException("无法安装离线模型：$name")
                }
            } catch (error: Throwable) {
                temporary.delete()
                throw error
            }
        }
        return root
    }

    private val MODEL_FILES = linkedMapOf(
        "chi_sim.traineddata" to 2_469_156L,
        "eng.traineddata" to 4_113_088L,
    )
}
