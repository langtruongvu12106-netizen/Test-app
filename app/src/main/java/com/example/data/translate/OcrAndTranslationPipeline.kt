package com.example.data.translate

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import com.example.data.model.AppSettings
import com.example.data.model.OcrScript
import com.example.data.model.SupportedLanguages
import com.example.data.model.TranslatedBlock
import com.example.data.model.TranslationEngineMode
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PipelineResult(
    val blocks: List<TranslatedBlock>,
    val latencyMs: Long,
    val detectedSourceLang: String?,
    val engineLabel: String
)

class OcrAndTranslationPipeline(
    private val googleFallback: GoogleTranslateFallbackClient
) {
    private val recognizers = ConcurrentHashMap<OcrScript, TextRecognizer>()
    private val translators = ConcurrentHashMap<String, Translator>()
    private val translatorDownloadMutex = Mutex()

    private val languageIdentifier by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.45f)
                .build()
        )
    }

    private fun getRecognizer(script: OcrScript): TextRecognizer {
        return recognizers.getOrPut(script) {
            when (script) {
                OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                OcrScript.JAPANESE -> TextRecognition.getClient(
                    JapaneseTextRecognizerOptions.Builder().build()
                )
                OcrScript.KOREAN -> TextRecognition.getClient(
                    KoreanTextRecognizerOptions.Builder().build()
                )
                OcrScript.CHINESE -> TextRecognition.getClient(
                    ChineseTextRecognizerOptions.Builder().build()
                )
            }
        }
    }

    suspend fun processBitmap(
        rawBitmap: Bitmap,
        cropRectInScreenCoords: Rect?,
        settings: AppSettings
    ): PipelineResult = withContext(Dispatchers.Default) {
        val startMs = SystemClock.elapsedRealtime()
        var workingBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null

        try {
            // 1. Optional region crop in memory (never writes to disk)
            val offsetX: Int
            val offsetY: Int
            workingBitmap = if (cropRectInScreenCoords != null) {
                val safeRect = Rect(
                    cropRectInScreenCoords.left.coerceIn(0, rawBitmap.width - 1),
                    cropRectInScreenCoords.top.coerceIn(0, rawBitmap.height - 1),
                    cropRectInScreenCoords.right.coerceIn(1, rawBitmap.width),
                    cropRectInScreenCoords.bottom.coerceIn(1, rawBitmap.height)
                )
                if (safeRect.width() < 16 || safeRect.height() < 16) {
                    return@withContext PipelineResult(emptyList(), 0L, null, "ML Kit")
                }
                offsetX = safeRect.left
                offsetY = safeRect.top
                Bitmap.createBitmap(
                    rawBitmap,
                    safeRect.left,
                    safeRect.top,
                    safeRect.width(),
                    safeRect.height()
                )
            } else {
                offsetX = 0
                offsetY = 0
                rawBitmap
            }

            // 2. Downscale ultra-high-res screens (max 1280px longest edge) for <2s target latency
            val maxDim = 1280
            val longest = max(workingBitmap.width, workingBitmap.height)
            val scale = if (longest > maxDim) maxDim.toFloat() / longest.toFloat() else 1f
            val ocrBitmap = if (scale < 0.99f) {
                scaledBitmap = Bitmap.createScaledBitmap(
                    workingBitmap,
                    max(1, (workingBitmap.width * scale).roundToInt()),
                    max(1, (workingBitmap.height * scale).roundToInt()),
                    true
                )
                scaledBitmap
            } else {
                workingBitmap
            }

            val invScale = 1f / scale

            // 3. On-device OCR
            val recognizer = getRecognizer(settings.ocrScript)
            val visionImage = InputImage.fromBitmap(ocrBitmap, 0)
            val visionText: Text = recognizer.process(visionImage).awaitResult()

            val rawBlocks = visionText.textBlocks
                .mapNotNull { block ->
                    val text = block.text.trim()
                    val box = block.boundingBox ?: return@mapNotNull null
                    if (text.length < 2 || box.width() < 8 || box.height() < 8) {
                        return@mapNotNull null
                    }
                    // Map OCR coordinates back to physical screen coordinates
                    val screenRect = Rect(
                        (box.left * invScale).roundToInt() + offsetX,
                        (box.top * invScale).roundToInt() + offsetY,
                        (box.right * invScale).roundToInt() + offsetX,
                        (box.bottom * invScale).roundToInt() + offsetY
                    )
                    val tilt = computeTiltDegrees(block.cornerPoints)
                    val avgLineHeight = block.lines
                        .mapNotNull { it.boundingBox?.height() }
                        .takeIf { it.isNotEmpty() }
                        ?.average()
                        ?.toFloat()
                        ?.times(invScale)
                        ?: screenRect.height().toFloat()

                    val (bgColor, fgColor) = sampleAdaptiveColors(
                        bitmap = ocrBitmap,
                        ocrBox = box,
                        adaptive = settings.adaptiveContrast
                    )

                    ExtractedBlock(
                        text = text,
                        screenRect = screenRect,
                        tiltDegrees = tilt,
                        estimatedLineHeightPx = avgLineHeight,
                        bgColorArgb = bgColor,
                        fgColorArgb = fgColor
                    )
                }

            if (rawBlocks.isEmpty()) {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                return@withContext PipelineResult(emptyList(), elapsed, null, "ML Kit")
            }

            // 4. Language Detection (source = auto)
            val targetMlKit = TranslateLanguage.fromLanguageTag(settings.targetLanguageCode)
                ?: TranslateLanguage.VIETNAMESE

            val resolvedBlocks = coroutineScope {
                val detectedPerBlock = if (settings.sourceLanguageCode == SupportedLanguages.AUTO_CODE) {
                    rawBlocks.map { block ->
                        async {
                            val detected = runCatching {
                                languageIdentifier.identifyLanguage(block.text).awaitResult()
                            }.getOrDefault("und")
                            if (detected == "und") fallbackGuessLanguage(settings.ocrScript) else detected
                        }
                    }.awaitAll()
                } else {
                    List(rawBlocks.size) { settings.sourceLanguageCode }
                }

                // 5. Translate blocks concurrently
                val results = rawBlocks.mapIndexed { index, block ->
                    async {
                        val srcCode = detectedPerBlock[index]
                        if (srcCode.equals(settings.targetLanguageCode, ignoreCase = true)) {
                            // Already in target language
                            return@async TranslatedBlock(
                                id = "blk_$index",
                                originalText = block.text,
                                translatedText = block.text,
                                boundingBox = block.screenRect,
                                tiltDegrees = block.tiltDegrees,
                                estimatedTextSizePx = block.estimatedLineHeightPx * 0.78f,
                                backgroundColorArgb = block.bgColorArgb,
                                textColorArgb = block.fgColorArgb,
                                detectedLanguageCode = srcCode,
                                engineUsed = "Original"
                            )
                        }

                        val (translated, engineUsed) = translateSingle(
                            text = block.text,
                            sourceCode = srcCode,
                            targetCode = settings.targetLanguageCode,
                            targetMlKit = targetMlKit,
                            engineMode = settings.engineMode
                        )

                        TranslatedBlock(
                            id = "blk_$index",
                            originalText = block.text,
                            translatedText = translated,
                            boundingBox = block.screenRect,
                            tiltDegrees = block.tiltDegrees,
                            estimatedTextSizePx = block.estimatedLineHeightPx * 0.78f,
                            backgroundColorArgb = block.bgColorArgb,
                            textColorArgb = block.fgColorArgb,
                            detectedLanguageCode = srcCode,
                            engineUsed = engineUsed
                        )
                    }
                }.awaitAll()

                results
            }

            val dominantSource = resolvedBlocks
                .groupingBy { it.detectedLanguageCode }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key

            val primaryEngine = resolvedBlocks.firstOrNull { it.engineUsed != "Original" }?.engineUsed
                ?: "ML Kit Offline"

            val elapsed = SystemClock.elapsedRealtime() - startMs
            return@withContext PipelineResult(
                blocks = resolvedBlocks,
                latencyMs = elapsed,
                detectedSourceLang = dominantSource,
                engineLabel = primaryEngine
            )
        } finally {
            if (scaledBitmap != null && scaledBitmap !== workingBitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
            if (workingBitmap != null && workingBitmap !== rawBitmap && !workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
            if (!rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
        }
    }

    private suspend fun translateSingle(
        text: String,
        sourceCode: String,
        targetCode: String,
        targetMlKit: String,
        engineMode: TranslationEngineMode
    ): Pair<String, String> {
        val srcMlKit = TranslateLanguage.fromLanguageTag(sourceCode.lowercase().substringBefore("-"))

        if (engineMode == TranslationEngineMode.ONLINE_ONLY) {
            val online = tryGoogleFallback(text, sourceCode, targetCode)
            if (online != null) return online to "Google API"
            if (srcMlKit != null) {
                val offline = tryMlKitTranslate(text, srcMlKit, targetMlKit)
                if (offline != null) return offline to "ML Kit Offline"
            }
            return text to "Chưa có API Key"
        }

        // ON_DEVICE_FIRST or ON_DEVICE_ONLY
        if (srcMlKit != null) {
            val offline = tryMlKitTranslate(text, srcMlKit, targetMlKit)
            if (offline != null) return offline to "ML Kit Offline"
        }

        if (engineMode == TranslationEngineMode.ON_DEVICE_FIRST) {
            val online = tryGoogleFallback(text, sourceCode, targetCode)
            if (online != null) return online to "Google API Fallback"
        }

        return text to "Thiếu gói ngoại tuyến"
    }

    private suspend fun tryMlKitTranslate(
        text: String,
        srcMlKit: String,
        targetMlKit: String
    ): String? {
        return runCatching {
            val key = "${srcMlKit}_$targetMlKit"
            val translator = translators.getOrPut(key) {
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(srcMlKit)
                    .setTargetLanguage(targetMlKit)
                    .build()
                Translation.getClient(options)
            }
            translatorDownloadMutex.withLock {
                val conditions = DownloadConditions.Builder().build()
                translator.downloadModelIfNeeded(conditions).awaitResult()
            }
            translator.translate(text).awaitResult()
        }.getOrNull()
    }

    private suspend fun tryGoogleFallback(
        text: String,
        sourceCode: String,
        targetCode: String
    ): String? {
        if (!googleFallback.isConfigured()) return null
        return runCatching {
            googleFallback.translateTexts(
                texts = listOf(text),
                sourceLang = sourceCode,
                targetLang = targetCode
            ).firstOrNull()?.translatedText
        }.getOrNull()
    }

    private fun fallbackGuessLanguage(script: OcrScript): String = when (script) {
        OcrScript.LATIN -> "en"
        OcrScript.JAPANESE -> "ja"
        OcrScript.KOREAN -> "ko"
        OcrScript.CHINESE -> "zh"
    }

    private fun computeTiltDegrees(cornerPoints: Array<Point>?): Float {
        if (cornerPoints == null || cornerPoints.size < 2) return 0f
        val p0 = cornerPoints[0]
        val p1 = cornerPoints[1]
        val dx = (p1.x - p0.x).toDouble()
        val dy = (p1.y - p0.y).toDouble()
        if (dx == 0.0 && dy == 0.0) return 0f
        val angle = Math.toDegrees(atan2(dy, dx)).toFloat()
        return if (kotlin.math.abs(angle) < 1.8f) 0f else angle.coerceIn(-25f, 25f)
    }

    private fun sampleAdaptiveColors(
        bitmap: Bitmap,
        ocrBox: Rect,
        adaptive: Boolean
    ): Pair<Int, Int> {
        if (!adaptive) {
            return Color.rgb(15, 23, 42) to Color.WHITE
        }
        val safeLeft = ocrBox.left.coerceIn(0, bitmap.width - 1)
        val safeRight = ocrBox.right.coerceIn(safeLeft, bitmap.width - 1)
        val safeTop = ocrBox.top.coerceIn(0, bitmap.height - 1)
        val safeBottom = ocrBox.bottom.coerceIn(safeTop, bitmap.height - 1)

        // Sample 9 points around & inside box edge to measure background luminance
        val sampleXs = listOf(safeLeft, (safeLeft + safeRight) / 2, safeRight)
        val sampleYs = listOf(safeTop, (safeTop + safeBottom) / 2, safeBottom)
        var sumR = 0
        var sumG = 0
        var sumB = 0
        var count = 0
        for (x in sampleXs) {
            for (y in sampleYs) {
                val pixel = bitmap.getPixel(x, y)
                sumR += Color.red(pixel)
                sumG += Color.green(pixel)
                sumB += Color.blue(pixel)
                count++
            }
        }
        val avgR = sumR / max(1, count)
        val avgG = sumG / max(1, count)
        val avgB = sumB / max(1, count)
        val luminance = (0.299 * avgR + 0.587 * avgG + 0.114 * avgB)

        // Choose a high-contrast backdrop close to the underlying surface tone
        return if (luminance > 140.0) {
            Color.rgb(248, 250, 252) to Color.rgb(15, 23, 42)
        } else {
            Color.rgb(15, 23, 42) to Color.rgb(248, 250, 252)
        }
    }

    fun close() {
        recognizers.values.forEach { runCatching { it.close() } }
        recognizers.clear()
        translators.values.forEach { runCatching { it.close() } }
        translators.clear()
        runCatching { languageIdentifier.close() }
    }

    private data class ExtractedBlock(
        val text: String,
        val screenRect: Rect,
        val tiltDegrees: Float,
        val estimatedLineHeightPx: Float,
        val bgColorArgb: Int,
        val fgColorArgb: Int
    )
}
