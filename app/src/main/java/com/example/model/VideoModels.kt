package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CutCategory(val labelPt: String) {
    VIRAL("Alto Potencial Viral"),
    ENGRAÇADO("Momento Engraçado"),
    FALA_CHAVE("Fala Importante"),
    CURIOSIDADE("Curiosidade"),
    EMOCIONANTE("Emocionante");

    companion object {
        fun fromRaw(raw: String): CutCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VIRAL
    }
}

enum class AspectRatioOption(val labelPt: String, val ratioText: String, val widthRatio: Int, val heightRatio: Int) {
    NINE_SIXTEEN("Vertical (Reels/TikTok)", "9:16", 9, 16),
    SIXTEEN_NINE("Horizontal (YouTube)", "16:9", 16, 9),
    ONE_ONE("Quadrado (Feed)", "1:1", 1, 1);

    fun targetSize(quality: ExportQuality): Pair<Int, Int> {
        val base = if (quality == ExportQuality.FULL_HD_1080P) 1080 else 720
        return when (this) {
            NINE_SIXTEEN -> base to (base * 16 / 9) // 1080x1920 or 720x1280
            SIXTEEN_NINE -> (base * 16 / 9) to base // 1920x1080 or 1280x720
            ONE_ONE -> base to base                 // 1080x1080 or 720x720
        }
    }

    companion object {
        fun fromRaw(raw: String): AspectRatioOption =
            entries.firstOrNull { it.name == raw } ?: NINE_SIXTEEN
    }
}

enum class CaptionFontOption(val displayName: String) {
    SPACE_GROTESK("Space Grotesk"),
    MONTSERRAT("Montserrat Bold"),
    BEBAS_NEUE("Bebas Neue"),
    OSWALD("Oswald Impact");

    companion object {
        fun fromRaw(raw: String): CaptionFontOption =
            entries.firstOrNull { it.name == raw } ?: SPACE_GROTESK
    }
}

enum class CaptionPositionOption(val labelPt: String) {
    BOTTOM("Inferior"),
    CENTER("Centro"),
    TOP("Superior");

    companion object {
        fun fromRaw(raw: String): CaptionPositionOption =
            entries.firstOrNull { it.name == raw } ?: BOTTOM
    }
}

enum class ExportQuality(val labelPt: String, val shortLabel: String, val bitrate: Int) {
    HD_720P("HD 720p (Rápido)", "720p", 5_000_000),
    FULL_HD_1080P("Full HD 1080p (Pro)", "1080p", 10_000_000)
}

enum class CaptionLanguage(val code: String, val labelPt: String) {
    PT_BR("pt-BR", "Português (Brasil)"),
    EN_US("en", "Inglês"),
    ES("es", "Espanhol"),
    FR("fr", "Francês"),
    AUTO("auto", "Detectar Idioma")
}

@Keep
@IgnoreExtraProperties
data class CaptionSegment(
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val text: String = "",
    val keywords: List<String> = emptyList()
) {
    fun toMap(): Map<String, Any> = mapOf(
        "startMs" to startMs.coerceAtLeast(0L),
        "endMs" to endMs.coerceAtLeast(startMs + 200L),
        "text" to text.take(200),
        "keywords" to keywords.take(10).map { it.take(40) }
    )
}

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val sourceUri: String = "",
    val sourceFileName: String = "",
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val aiProvider: String = AiProvider.GEMINI_FIREBASE.name,
    val aiModel: String = AiProvider.GEMINI_FIREBASE.defaultModel,
    val language: String = "pt-BR",
    val targetDurationSec: Int = 30,
    val analysisSummary: String = "",
    val exportedCount: Int = 0,
    val lastExportPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "title" to title.ifBlank { "Projeto ViralCut" }.take(140),
            "sourceUri" to sourceUri.take(1000),
            "sourceFileName" to sourceFileName.ifBlank { "video.mp4" }.take(200),
            "durationMs" to durationMs.coerceAtLeast(0L),
            "width" to width.coerceAtLeast(0),
            "height" to height.coerceAtLeast(0),
            "aiProvider" to aiProvider.ifBlank { AiProvider.GEMINI_FIREBASE.name }.take(50),
            "aiModel" to aiModel.ifBlank { AiProvider.GEMINI_FIREBASE.defaultModel }.take(120),
            "language" to language.ifBlank { "pt-BR" }.take(20),
            "targetDurationSec" to targetDurationSec.coerceIn(5, 300),
            "analysisSummary" to analysisSummary.take(2500),
            "exportedCount" to exportedCount.coerceAtLeast(0),
            "lastExportPath" to lastExportPath?.take(1000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class ViralCut(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val category: String = CutCategory.VIRAL.name,
    val viralScore: Int = 85,
    val hookReason: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 15000L,
    val aspectRatio: String = AspectRatioOption.NINE_SIXTEEN.name,
    val cropOffsetX: Double = 0.0,
    val cropOffsetY: Double = 0.0,
    val zoomScale: Double = 1.0,
    val captionsEnabled: Boolean = true,
    val captionFont: String = CaptionFontOption.SPACE_GROTESK.name,
    val captionColorHex: String = "#FFFFFF",
    val highlightColorHex: String = "#00D4FF",
    val captionSizeSp: Int = 22,
    val captionPosition: String = CaptionPositionOption.BOTTOM.name,
    val captions: List<CaptionSegment> = emptyList(),
    val lastExportUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(500L)

    val categoryEnum: CutCategory
        get() = CutCategory.fromRaw(category)

    val aspectRatioEnum: AspectRatioOption
        get() = AspectRatioOption.fromRaw(aspectRatio)

    val captionFontEnum: CaptionFontOption
        get() = CaptionFontOption.fromRaw(captionFont)

    val captionPositionEnum: CaptionPositionOption
        get() = CaptionPositionOption.fromRaw(captionPosition)

    fun toCreateMap(ownerUid: String, parentProjectId: String): Map<String, Any> {
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 500L)
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "projectId" to parentProjectId,
            "title" to title.ifBlank { "Corte Viral" }.take(140),
            "category" to CutCategory.fromRaw(category).name,
            "viralScore" to viralScore.coerceIn(0, 100),
            "hookReason" to hookReason.take(800),
            "startMs" to safeStart,
            "endMs" to safeEnd,
            "aspectRatio" to AspectRatioOption.fromRaw(aspectRatio).name,
            "cropOffsetX" to cropOffsetX.coerceIn(-1.0, 1.0),
            "cropOffsetY" to cropOffsetY.coerceIn(-1.0, 1.0),
            "zoomScale" to zoomScale.coerceIn(1.0, 3.0),
            "captionsEnabled" to captionsEnabled,
            "captionFont" to CaptionFontOption.fromRaw(captionFont).name,
            "captionColorHex" to captionColorHex.ifBlank { "#FFFFFF" }.take(20),
            "highlightColorHex" to highlightColorHex.ifBlank { "#00D4FF" }.take(20),
            "captionSizeSp" to captionSizeSp.coerceIn(12, 56),
            "captionPosition" to CaptionPositionOption.fromRaw(captionPosition).name,
            "captions" to captions.take(150).map { it.toMap() },
            "lastExportUri" to lastExportUri?.take(1000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

data class LocalVideoMetadata(
    val uriString: String,
    val fileName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val mimeType: String
)

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
