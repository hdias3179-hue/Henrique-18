package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.AspectRatioOption
import com.example.model.CaptionFontOption
import com.example.model.CaptionPositionOption
import com.example.model.CaptionSegment
import com.example.model.CutCategory
import com.example.model.formatTimeMs
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BebasNeueFontFamily
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardGlass
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MontserratFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OswaldFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun GlassStudioCard(
    modifier: Modifier = Modifier,
    borderColor: Color = BorderSubtle,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = CardGlass.copy(alpha = 0.88f),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StudioHeaderBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CardGlass)
                    .testTag("back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Voltar",
                    tint = TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun ViralScoreBadge(score: Int) {
    val badgeColor = when {
        score >= 88 -> EmeraldSuccess
        score >= 70 -> NeonCyan
        else -> AmberWarning
    }
    Surface(
        color = badgeColor.copy(alpha = 0.16f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
    ) {
        Text(
            text = "VIRAL $score%",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = badgeColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CategoryPill(category: CutCategory) {
    val color = when (category) {
        CutCategory.VIRAL -> NeonCyan
        CutCategory.ENGRAÇADO -> AmberWarning
        CutCategory.FALA_CHAVE -> ElectricBlue
        CutCategory.CURIOSIDADE -> CyberViolet
        CutCategory.EMOCIONANTE -> EmeraldSuccess
    }
    Surface(
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = category.labelPt,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
fun ExoCutPreviewPlayer(
    videoUriString: String,
    startMs: Long = 0L,
    endMs: Long? = null,
    aspectRatio: AspectRatioOption = AspectRatioOption.SIXTEEN_NINE,
    zoomScale: Float = 1f,
    cropOffsetX: Float = 0f,
    cropOffsetY: Float = 0f,
    captionsEnabled: Boolean = false,
    captions: List<CaptionSegment> = emptyList(),
    captionFont: CaptionFontOption = CaptionFontOption.SPACE_GROTESK,
    captionColorHex: String = "#FFFFFF",
    highlightColorHex: String = "#00D4FF",
    captionSizeSp: Int = 20,
    captionPosition: CaptionPositionOption = CaptionPositionOption.BOTTOM,
    modifier: Modifier = Modifier,
    onPositionChanged: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentRelMs by remember { mutableLongStateOf(0L) }
    var hasLoadError by remember { mutableStateOf(false) }

    val exoPlayer = remember(videoUriString) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    LaunchedEffect(videoUriString, startMs, endMs) {
        hasLoadError = false
        try {
            val uri = Uri.parse(videoUriString)
            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
            if (endMs != null && endMs > startMs) {
                mediaItemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs.coerceAtLeast(0L))
                        .setEndPositionMs(endMs)
                        .build()
                )
            }
            exoPlayer.setMediaItem(mediaItemBuilder.build())
            exoPlayer.prepare()
        } catch (_: Exception) {
            hasLoadError = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                hasLoadError = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isPlaying, exoPlayer) {
        while (isPlaying) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentRelMs = pos
            onPositionChanged(pos)
            delay(80L)
        }
    }

    val ratioFloat = aspectRatio.widthRatio.toFloat() / aspectRatio.heightRatio.toFloat()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianBlack)
            .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(if (aspectRatio == AspectRatioOption.NINE_SIXTEEN) 0.56f else 1f)
                .aspectRatio(ratioFloat)
                .clip(RoundedCornerShape(14.dp))
                .clipToBounds()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (hasLoadError || videoUriString.isBlank()) {
                Text(
                    text = "Prévia indisponível.\nVerifique o arquivo original na galeria.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoralError,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { view ->
                        if (view.player != exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale.coerceIn(1f, 3f)
                            scaleY = zoomScale.coerceIn(1f, 3f)
                            translationX = cropOffsetX * size.width * 0.25f
                            translationY = cropOffsetY * size.height * 0.25f
                        }
                )

                if (captionsEnabled && captions.isNotEmpty()) {
                    val activeSegment = captions.firstOrNull { currentRelMs in it.startMs..it.endMs }
                        ?: captions.firstOrNull()
                    if (activeSegment != null) {
                        LiveCaptionOverlay(
                            segment = activeSegment,
                            fontOption = captionFont,
                            colorHex = captionColorHex,
                            highlightColorHex = highlightColorHex,
                            sizeSp = captionSizeSp,
                            position = captionPosition
                        )
                    }
                }

                // Controles minimalistas de reprodução
                IconButton(
                    onClick = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ObsidianBlack.copy(alpha = 0.7f))
                        .testTag("video_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pausar vídeo" else "Reproduzir vídeo",
                        tint = NeonCyan
                    )
                }

                Surface(
                    color = ObsidianBlack.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = formatTimeMs(currentRelMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun BoxScope.LiveCaptionOverlay(
    segment: CaptionSegment,
    fontOption: CaptionFontOption,
    colorHex: String,
    highlightColorHex: String,
    sizeSp: Int,
    position: CaptionPositionOption
) {
    val alignment = when (position) {
        CaptionPositionOption.TOP -> Alignment.TopCenter
        CaptionPositionOption.CENTER -> Alignment.Center
        CaptionPositionOption.BOTTOM -> Alignment.BottomCenter
    }
    val verticalPadding = when (position) {
        CaptionPositionOption.BOTTOM -> 48.dp
        CaptionPositionOption.TOP -> 20.dp
        CaptionPositionOption.CENTER -> 0.dp
    }

    val fontFamily = resolveComposeFont(fontOption)
    val baseColor = parseComposeColor(colorHex, Color.White)
    val highlightColor = parseComposeColor(highlightColorHex, NeonCyan)
    val keywordSet = remember(segment.keywords) {
        segment.keywords.map { it.lowercase().trim('.', ',', '!', '?') }.toSet()
    }

    val styledText = remember(segment.text, keywordSet, baseColor, highlightColor) {
        buildAnnotatedString {
            val words = segment.text.split(Regex("\\s+"))
            words.forEachIndexed { idx, word ->
                val clean = word.lowercase().trim('.', ',', '!', '?')
                val isKw = keywordSet.any { kw -> kw.isNotEmpty() && clean.contains(kw) }
                withStyle(
                    SpanStyle(
                        color = if (isKw) highlightColor else baseColor,
                        fontWeight = FontWeight.ExtraBold
                    )
                ) {
                    append(word)
                }
                if (idx < words.lastIndex) append(" ")
            }
        }
    }

    Surface(
        color = ObsidianBlack.copy(alpha = 0.75f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .align(alignment)
            .padding(horizontal = 16.dp, vertical = verticalPadding)
    ) {
        Text(
            text = styledText,
            fontFamily = fontFamily,
            fontSize = sizeSp.coerceIn(13, 30).sp,
            lineHeight = (sizeSp.coerceIn(13, 30) + 6).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

fun resolveComposeFont(option: CaptionFontOption): FontFamily =
    when (option) {
        CaptionFontOption.SPACE_GROTESK -> SpaceGroteskFontFamily
        CaptionFontOption.MONTSERRAT -> MontserratFontFamily
        CaptionFontOption.BEBAS_NEUE -> BebasNeueFontFamily
        CaptionFontOption.OSWALD -> OswaldFontFamily
    }

fun parseComposeColor(hex: String, fallback: Color): Color =
    try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
