package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.R
import com.example.model.CaptionFontOption
import com.example.model.CaptionPositionOption
import com.example.model.CaptionSegment
import com.example.model.ExportQuality
import com.example.model.ViralCut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private const val TAG = "VideoExportEngine"

data class ExportOutcome(
    val galleryUri: Uri,
    val shareUri: Uri,
    val fileName: String,
    val fileSizeBytes: Long
)

@OptIn(UnstableApi::class)
class VideoExportEngine(private val context: Context) {

    private var activeTransformer: Transformer? = null

    fun cancelActiveExport() {
        Handler(Looper.getMainLooper()).post {
            activeTransformer?.cancel()
            activeTransformer = null
        }
    }

    suspend fun exportCutToMp4(
        sourceUri: Uri,
        cut: ViralCut,
        quality: ExportQuality,
        onProgress: (Float) -> Unit
    ): Result<ExportOutcome> {
        val outputFileName = buildString {
            val safeTitle = cut.title
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(28)
                .ifBlank { "corte_viral" }
            append("ViralCut_${safeTitle}_${System.currentTimeMillis()}.mp4")
        }

        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val tempOutputFile = File(exportDir, outputFileName)
        if (tempOutputFile.exists()) tempOutputFile.delete()

        val (targetWidth, targetHeight) = cut.aspectRatioEnum.targetSize(quality)

        val videoEffects = mutableListOf<Effect>()

        // 1. Zoom & Enquadramento (Pan)
        val zoom = cut.zoomScale.toFloat().coerceIn(1.0f, 3.0f)
        if (zoom > 1.01f) {
            videoEffects += ScaleAndRotateTransformation.Builder()
                .setScale(zoom, zoom)
                .build()
        }

        // 2. Proporção & Resolução (720p / 1080p)
        videoEffects += Presentation.createForWidthAndHeight(
            targetWidth,
            targetHeight,
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        )

        // 3. Legendas sincronizadas queimadas no vídeo (BitmapOverlay dinâmico)
        if (cut.captionsEnabled && cut.captions.isNotEmpty()) {
            val typeface = resolveTypeface(cut.captionFontEnum)
            val overlay = DynamicCaptionBitmapOverlay(
                captions = cut.captions,
                videoWidth = targetWidth,
                videoHeight = targetHeight,
                typeface = typeface,
                textColorHex = cut.captionColorHex,
                highlightColorHex = cut.highlightColorHex,
                fontSizeSp = cut.captionSizeSp,
                position = cut.captionPositionEnum
            )
            videoEffects += OverlayEffect(listOf(overlay))
        }

        val mediaItem = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(cut.startMs.coerceAtLeast(0L))
                    .setEndPositionMs(cut.endMs.coerceAtLeast(cut.startMs + 500L))
                    .build()
            )
            .build()

        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val transformResult = runTransformerOnMainThread(
            editedMediaItem = editedMediaItem,
            outputPath = tempOutputFile.absolutePath,
            onProgress = onProgress
        )

        if (transformResult.isFailure) {
            tempOutputFile.delete()
            return Result.failure(transformResult.exceptionOrNull() ?: IllegalStateException("Falha ao renderizar MP4."))
        }

        // 4. Salvar na Galeria do Android via MediaStore
        return withContext(Dispatchers.IO) {
            try {
                val galleryUri = saveMp4ToGallery(tempOutputFile, outputFileName)
                val shareUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    tempOutputFile
                )
                onProgress(1f)
                Result.success(
                    ExportOutcome(
                        galleryUri = galleryUri,
                        shareUri = shareUri,
                        fileName = outputFileName,
                        fileSizeBytes = tempOutputFile.length()
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao salvar MP4 na galeria", e)
                Result.failure(e)
            }
        }
    }

    private suspend fun runTransformerOnMainThread(
        editedMediaItem: EditedMediaItem,
        outputPath: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val mainHandler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var isFinished = false

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    isFinished = true
                    activeTransformer = null
                    onProgress(1f)
                    if (continuation.isActive) {
                        continuation.resume(Result.success(Unit))
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exception: ExportException
                ) {
                    isFinished = true
                    activeTransformer = null
                    Log.e(TAG, "Erro no Media3 Transformer", exception)
                    if (continuation.isActive) {
                        continuation.resume(
                            Result.failure(
                                IllegalStateException(
                                    "Erro ao exportar vídeo: ${exception.localizedMessage ?: exception.errorCodeName}"
                                )
                            )
                        )
                    }
                }
            }

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(listener)
                .build()

            activeTransformer = transformer

            val progressRunnable = object : Runnable {
                override fun run() {
                    if (isFinished) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    mainHandler.postDelayed(this, 300L)
                }
            }

            continuation.invokeOnCancellation {
                mainHandler.post {
                    isFinished = true
                    transformer.cancel()
                    activeTransformer = null
                }
            }

            transformer.start(editedMediaItem, outputPath)
            mainHandler.postDelayed(progressRunnable, 300L)
        }
    }

    private fun saveMp4ToGallery(sourceFile: File, displayName: String): Uri {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/ViralCutAI"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, contentValues)
            ?: throw IllegalStateException("Não foi possível criar entrada na galeria do dispositivo.")

        resolver.openOutputStream(itemUri)?.use { outputStream ->
            FileInputStream(sourceFile).use { inputStream ->
                inputStream.copyTo(outputStream)
            }
        } ?: throw IllegalStateException("Falha ao gravar arquivo MP4 na galeria.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val doneValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(itemUri, doneValues, null, null)
        }

        return itemUri
    }

    private fun resolveTypeface(fontOption: CaptionFontOption): Typeface {
        val fontRes = when (fontOption) {
            CaptionFontOption.SPACE_GROTESK -> R.font.space_grotesk
            CaptionFontOption.MONTSERRAT -> R.font.montserrat
            CaptionFontOption.BEBAS_NEUE -> R.font.bebas_neue
            CaptionFontOption.OSWALD -> R.font.oswald
        }
        return ResourcesCompat.getFont(context, fontRes) ?: Typeface.DEFAULT_BOLD
    }

    companion object {
        fun buildShareIntent(shareUri: Uri, title: String): Intent {
            return Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}

@OptIn(UnstableApi::class)
private class DynamicCaptionBitmapOverlay(
    private val captions: List<CaptionSegment>,
    private val videoWidth: Int,
    private val videoHeight: Int,
    private val typeface: Typeface,
    private val textColorHex: String,
    private val highlightColorHex: String,
    private val fontSizeSp: Int,
    private val position: CaptionPositionOption
) : BitmapOverlay() {

    private val emptyBitmap: Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private var cachedSegmentIndex = -2
    private var cachedBitmap: Bitmap = emptyBitmap

    private val normalColor = parseColorSafe(textColorHex, Color.WHITE)
    private val highlightColor = parseColorSafe(highlightColorHex, Color.CYAN)

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val timeMs = presentationTimeUs / 1000L
        val idx = captions.indexOfFirst { timeMs in it.startMs..it.endMs }
        if (idx == cachedSegmentIndex) {
            return cachedBitmap
        }
        cachedSegmentIndex = idx
        if (idx < 0) {
            cachedBitmap = emptyBitmap
            return cachedBitmap
        }

        val segment = captions[idx]
        cachedBitmap = renderCaptionBitmap(segment)
        return cachedBitmap
    }

    private fun renderCaptionBitmap(segment: CaptionSegment): Bitmap {
        val bmpWidth = videoWidth.coerceAtLeast(320)
        val bmpHeight = videoHeight.coerceAtLeast(320)
        val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val scaledTextSize = (fontSizeSp * (bmpWidth / 420f)).coerceIn(28f, 96f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(this@DynamicCaptionBitmapOverlay.typeface, Typeface.BOLD)
            textSize = scaledTextSize
            color = normalColor
            setShadowLayer(8f, 0f, 3f, Color.argb(210, 0, 0, 0))
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 5, 8, 17)
        }

        val maxLineWidth = bmpWidth * 0.84f
        val words = segment.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return bitmap

        val lines = mutableListOf<List<String>>()
        var currentLine = mutableListOf<String>()
        var currentWidth = 0f
        val spaceWidth = textPaint.measureText(" ")

        for (word in words) {
            val w = textPaint.measureText(word)
            if (currentLine.isNotEmpty() && currentWidth + spaceWidth + w > maxLineWidth) {
                lines += currentLine
                currentLine = mutableListOf(word)
                currentWidth = w
            } else {
                if (currentLine.isNotEmpty()) currentWidth += spaceWidth
                currentLine += word
                currentWidth += w
            }
        }
        if (currentLine.isNotEmpty()) lines += currentLine

        val lineHeight = scaledTextSize * 1.25f
        val totalTextHeight = lines.size * lineHeight
        val padH = scaledTextSize * 0.6f
        val padV = scaledTextSize * 0.35f

        val centerY = when (position) {
            CaptionPositionOption.TOP -> bmpHeight * 0.16f
            CaptionPositionOption.CENTER -> bmpHeight * 0.50f
            CaptionPositionOption.BOTTOM -> bmpHeight * 0.82f
        }

        val maxMeasuredLine = lines.maxOf { line ->
            line.sumOf { textPaint.measureText(it).toDouble() }.toFloat() +
                (line.size - 1).coerceAtLeast(0) * spaceWidth
        }

        val boxLeft = ((bmpWidth - maxMeasuredLine) / 2f - padH).coerceAtLeast(16f)
        val boxRight = ((bmpWidth + maxMeasuredLine) / 2f + padH).coerceAtMost(bmpWidth - 16f)
        val boxTop = centerY - totalTextHeight / 2f - padV
        val boxBottom = centerY + totalTextHeight / 2f + padV

        canvas.drawRoundRect(
            RectF(boxLeft, boxTop, boxRight, boxBottom),
            20f,
            20f,
            bgPaint
        )

        val keywordSet = segment.keywords.map { it.lowercase().trim('.', ',', '!', '?') }.toSet()
        var y = centerY - totalTextHeight / 2f + scaledTextSize * 0.9f
        for (line in lines) {
            val lineW = line.sumOf { textPaint.measureText(it).toDouble() }.toFloat() +
                (line.size - 1).coerceAtLeast(0) * spaceWidth
            var x = (bmpWidth - lineW) / 2f
            for (word in line) {
                val cleanWord = word.lowercase().trim('.', ',', '!', '?')
                val isHighlighted = keywordSet.any { kw -> kw.isNotEmpty() && cleanWord.contains(kw) }
                textPaint.color = if (isHighlighted) highlightColor else normalColor
                canvas.drawText(word, x, y, textPaint)
                x += textPaint.measureText(word) + spaceWidth
            }
            y += lineHeight
        }

        return bitmap
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int =
        try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
}
