package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CaptionFontOption
import com.example.model.CaptionPositionOption
import com.example.model.CaptionSegment
import com.example.model.ViralCut
import com.example.model.formatTimeMs
import com.example.ui.components.GlassStudioCard
import com.example.ui.components.StudioHeaderBar
import com.example.ui.components.parseComposeColor
import com.example.ui.components.resolveComposeFont
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

private val TEXT_COLOR_PRESETS = listOf("#FFFFFF", "#F8FAFC", "#FDE047", "#38BDF8")
private val HIGHLIGHT_COLOR_PRESETS = listOf("#00D4FF", "#3B82F6", "#FACC15", "#10B981", "#F43F5E")

@Composable
fun CaptionsScreen(
    cut: ViralCut?,
    onSaveCaptions: (
        enabled: Boolean,
        font: CaptionFontOption,
        colorHex: String,
        highlightHex: String,
        sizeSp: Int,
        position: CaptionPositionOption,
        segments: List<CaptionSegment>
    ) -> Unit,
    onGoToExport: () -> Unit,
    onBack: () -> Unit
) {
    if (cut == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
        ) {
            StudioHeaderBar(title = "Legendas Automáticas", onBack = onBack)
            Text(
                text = "Selecione um corte para editar as legendas.",
                color = TextSecondary,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    var enabled by remember(cut.id) { mutableStateOf(cut.captionsEnabled) }
    var selectedFont by remember(cut.id) { mutableStateOf(cut.captionFontEnum) }
    var textColorHex by remember(cut.id) { mutableStateOf(cut.captionColorHex) }
    var highlightColorHex by remember(cut.id) { mutableStateOf(cut.highlightColorHex) }
    var fontSizeSp by remember(cut.id) { mutableIntStateOf(cut.captionSizeSp) }
    var position by remember(cut.id) { mutableStateOf(cut.captionPositionEnum) }
    var segments by remember(cut.id) { mutableStateOf(cut.captions) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        StudioHeaderBar(
            title = "Legendas Automáticas",
            subtitle = cut.title,
            onBack = onBack,
            trailing = {
                OutlinedButton(
                    onClick = {
                        onSaveCaptions(enabled, selectedFont, textColorHex, highlightColorHex, fontSizeSp, position, segments)
                        onGoToExport()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Exportar", color = TextPrimary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Prévia visual do estilo de legenda
            item {
                val sampleSeg = segments.firstOrNull() ?: CaptionSegment(
                    startMs = 0L,
                    endMs = 2500L,
                    text = "Esse corte vai prender atenção nos primeiros segundos",
                    keywords = listOf("atenção", "primeiros")
                )
                val baseColor = parseComposeColor(textColorHex, Color.White)
                val kwColor = parseComposeColor(highlightColorHex, NeonCyan)
                val kwSet = sampleSeg.keywords.map { it.lowercase() }.toSet()

                GlassStudioCard(borderColor = NeonCyan.copy(alpha = 0.4f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Prévia da Legenda", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Switch(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = NeonCyan),
                            modifier = Modifier.testTag("captions_enable_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF03050B)),
                        contentAlignment = when (position) {
                            CaptionPositionOption.TOP -> Alignment.TopCenter
                            CaptionPositionOption.CENTER -> Alignment.Center
                            CaptionPositionOption.BOTTOM -> Alignment.BottomCenter
                        }
                    ) {
                        if (enabled) {
                            Text(
                                text = buildAnnotatedString {
                                    sampleSeg.text.split(" ").forEachIndexed { idx, w ->
                                        val isKw = kwSet.any { k -> k.isNotBlank() && w.lowercase().contains(k) }
                                        withStyle(
                                            SpanStyle(
                                                color = if (isKw) kwColor else baseColor,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        ) {
                                            append(w)
                                        }
                                        if (idx < sampleSeg.text.split(" ").lastIndex) append(" ")
                                    }
                                },
                                fontFamily = resolveComposeFont(selectedFont),
                                fontSize = fontSizeSp.coerceIn(14, 30).sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(12.dp)
                            )
                        } else {
                            Text("Legendas desativadas", color = TextSecondary, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            }

            // Personalização: Fonte, Cores, Tamanho e Posição
            item {
                GlassStudioCard {
                    Text("Fonte da Legenda", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    LazyRow(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(CaptionFontOption.entries) { fontOpt ->
                            FilterChip(
                                selected = selectedFont == fontOpt,
                                onClick = { selectedFont = fontOpt },
                                label = { Text(fontOpt.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier.testTag("caption_font_${fontOpt.name}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Cor do Texto Principal", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TEXT_COLOR_PRESETS.forEach { hex ->
                            ColorSwatchDot(
                                hex = hex,
                                selected = textColorHex.equals(hex, ignoreCase = true),
                                onClick = { textColorHex = hex }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Cor de Destaque (Palavras-Chave)", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HIGHLIGHT_COLOR_PRESETS.forEach { hex ->
                            ColorSwatchDot(
                                hex = hex,
                                selected = highlightColorHex.equals(hex, ignoreCase = true),
                                onClick = { highlightColorHex = hex }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Tamanho: ${fontSizeSp}sp", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Slider(
                        value = fontSizeSp.toFloat(),
                        onValueChange = { fontSizeSp = it.roundToInt() },
                        valueRange = 14f..36f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Posição na Tela", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CaptionPositionOption.entries.forEach { posOpt ->
                            FilterChip(
                                selected = position == posOpt,
                                onClick = { position = posOpt },
                                label = { Text(posOpt.labelPt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Lista editável das legendas sincronizadas
            item {
                Text(
                    text = "Trechos Sincronizados (${segments.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }

            itemsIndexed(segments) { index, segment ->
                GlassStudioCard {
                    Text(
                        text = "${formatTimeMs(segment.startMs)} → ${formatTimeMs(segment.endMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = segment.text,
                        onValueChange = { newText ->
                            segments = segments.toMutableList().also {
                                it[index] = segment.copy(text = newText)
                            }
                        },
                        label = { Text("Texto da legenda") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = segment.keywords.joinToString(", "),
                        onValueChange = { kwRaw ->
                            val kws = kwRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            segments = segments.toMutableList().also {
                                it[index] = segment.copy(keywords = kws)
                            }
                        },
                        label = { Text("Palavras destacadas (separadas por vírgula)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Button(
                    onClick = {
                        onSaveCaptions(
                            enabled,
                            selectedFont,
                            textColorHex,
                            highlightColorHex,
                            fontSizeSp,
                            position,
                            segments
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_captions_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Salvar Estilo e Legendas")
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchDot(
    hex: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val color = parseComposeColor(hex, Color.White)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) NeonCyan else BorderSubtle,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}
