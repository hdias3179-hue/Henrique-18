package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.model.LocalVideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer

private const val TAG = "VideoMetadataExtractor"

data class ExtractedFrame(
    val timestampMs: Long,
    val bitmap: Bitmap
)

data class ExtractedVideoContext(
    val metadata: LocalVideoMetadata,
    val frames: List<ExtractedFrame>,
    val audioFile: File?,
    val audioMimeType: String?
)

class VideoMetadataExtractor(private val context: Context) {

    suspend fun extractBasicMetadata(uri: Uri): Result<LocalVideoMetadata> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            var fileName = "video_${System.currentTimeMillis()}.mp4"
            var fileSize = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIndex >= 0) fileName = cursor.getString(nameIndex) ?: fileName
                    if (sizeIndex >= 0) fileSize = cursor.getLong(sizeIndex)
                }
            }

            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 1080
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 1920
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0

            val (width, height) = if (rotation == 90 || rotation == 270) {
                rawHeight to rawWidth
            } else {
                rawWidth to rawHeight
            }
            val mimeType = context.contentResolver.getType(uri) ?: "video/mp4"

            Result.success(
                LocalVideoMetadata(
                    uriString = uri.toString(),
                    fileName = fileName,
                    durationMs = durationMs.coerceAtLeast(1000L),
                    width = width.coerceAtLeast(1),
                    height = height.coerceAtLeast(1),
                    fileSizeBytes = fileSize,
                    mimeType = mimeType
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao ler metadados do vídeo", e)
            Result.failure(e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun extractThumbnails(
        uri: Uri,
        durationMs: Long,
        count: Int = 8
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val result = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val safeDuration = durationMs.coerceAtLeast(1000L)
            val step = safeDuration / count.coerceAtLeast(1)
            for (i in 0 until count) {
                val timeUs = (i * step + step / 2).coerceIn(0L, safeDuration) * 1000L
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    result += scaleBitmap(frame, maxWidth = 320)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falha parcial ao extrair miniaturas", e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
        result
    }

    suspend fun extractContextForAi(
        uri: Uri,
        metadata: LocalVideoMetadata,
        frameCount: Int = 6
    ): ExtractedVideoContext = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<ExtractedFrame>()
        try {
            retriever.setDataSource(context, uri)
            val safeDuration = metadata.durationMs.coerceAtLeast(1000L)
            val safeCount = frameCount.coerceIn(3, 10)
            for (i in 0 until safeCount) {
                val tsMs = ((i + 0.5) / safeCount * safeDuration).toLong()
                    .coerceIn(0L, safeDuration)
                val rawBitmap = retriever.getFrameAtTime(
                    tsMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (rawBitmap != null) {
                    frames += ExtractedFrame(tsMs, scaleBitmap(rawBitmap, maxWidth = 480))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Erro ao extrair quadros para IA", e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val audioFile = extractAudioTrackToM4a(uri, maxBytes = 11 * 1024 * 1024L)
        ExtractedVideoContext(
            metadata = metadata,
            frames = frames,
            audioFile = audioFile,
            audioMimeType = if (audioFile != null) "audio/mp4" else null
        )
    }

    private fun extractAudioTrackToM4a(uri: Uri, maxBytes: Long): File? {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        val outFile = File(context.cacheDir, "ai_audio_${System.currentTimeMillis()}.m4a")
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                return null
            }
            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val bufferInfo = android.media.MediaCodec.BufferInfo()
            var totalBytes = 0L

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                if (totalBytes + sampleSize > maxBytes) break

                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                totalBytes += sampleSize
                extractor.advance()
            }

            muxer.stop()
            if (outFile.exists() && outFile.length() > 1024L) outFile else null
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível extrair faixa de áudio isolada", e)
            outFile.delete()
            null
        } finally {
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun scaleBitmap(bitmap: Bitmap, maxWidth: Int): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val ratio = maxWidth.toFloat() / bitmap.width.toFloat()
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, maxWidth, targetHeight, true)
    }

    companion object {
        fun bitmapToJpegBytes(bitmap: Bitmap, quality: Int = 72): ByteArray {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            return stream.toByteArray()
        }
    }
}
