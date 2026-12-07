package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AspectRatioOption
import com.example.model.VideoProject
import com.example.model.ViralCut
import com.example.model.formatTimeMs
import com.example.ui.components.ExoCutPreviewPlayer
import com.example.ui.components.GlassStudioCard
import com.example.ui.components.StudioHeaderBar
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun VideoEditorScreen(
    project: VideoProject?,
    cut: ViralCut?,
    onSaveChanges: (
        title: String,
        startMs: Long,
        endMs: Long,
        aspectRatio: AspectRatioOption,
        cropOffsetX: Double,
        cropOffsetY: Double,
        zoomScale: Double,
        captionsEnabled: Boolean
    ) -> Unit,
    onOpenCaptions: () -> Unit,
    onOpenExport: () -> Unit,
    onBack: () -> Unit
) {
    if (project == null || cut == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
        ) {
            StudioHeaderBar(title = "Editor de Vídeo", onBack = onBack)
            Text(
                text = "Selecione um corte para editar.",
                color = TextSecondary,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    val totalDuration = project.durationMs.coerceAtLeast(cut.endMs).coerceAtLeast(3000L)
    var title by remember(cut.id) { mutableStateOf(cut.title) }
    var startMsFloat by remember(cut.id) { mutableFloatStateOf(cut.startMs.toFloat()) }
    var endMsFloat by remember(cut.id) { mutableFloatStateOf(cut.endMs.toFloat()) }
    var aspectRatio by remember(cut.id) { mutableStateOf(cut.aspectRatioEnum) }
    var zoomScale by remember(cut.id) { mutableFloatStateOf(cut.zoomScale.toFloat()) }
    var offsetX by remember(cut.id) { mutableFloatStateOf(cut.cropOffsetX.toFloat()) }
    var offsetY by remember(cut.id) { mutableFloatStateOf(cut.cropOffsetY.toFloat()) }
    var captionsEnabled by remember(cut.id) { mutableStateOf(cut.captionsEnabled) }

    LaunchedEffect(cut.aspectRatio, cut.captionsEnabled, cut.captionFont, cut.captionColorHex) {
        aspectRatio = cut.aspectRatioEnum
        captionsEnabled = cut.captionsEnabled
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        StudioHeaderBar(
            title = "Editor de Vídeo",
            subtitle = "${aspectRatio.ratioText} • ${formatTimeMs((endMsFloat - startMsFloat).toLong())}",
            onBack = onBack,
            trailing = {
                OutlinedButton(
                    onClick = onOpenExport,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("editor_export_button")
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
            item {
                ExoCutPreviewPlayer(
                    videoUriString = project.sourceUri,
                    startMs = startMsFloat.toLong(),
                    endMs = endMsFloat.toLong(),
                    aspectRatio = aspectRatio,
                    zoomScale = zoomScale,
                    cropOffsetX = offsetX,
                    cropOffsetY = offsetY,
                    captionsEnabled = captionsEnabled,
                    captions = cut.captions,
                    captionFont = cut.captionFontEnum,
                    captionColorHex = cut.captionColorHex,
                    highlightColorHex = cut.highlightColorHex,
                    captionSizeSp = cut.captionSizeSp,
                    captionPosition = cut.captionPositionEnum
                )
            }

            // Proporção de tela
            item {
                GlassStudioCard {
                    Text(
                        text = "Proporção do Vídeo",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AspectRatioOption.entries.forEach { option ->
                            FilterChip(
                                selected = aspectRatio == option,
                                onClick = { aspectRatio = option },
                                label = { Text("${option.ratioText} ${option.labelPt.substringBefore(" ")}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ratio_chip_${option.name}")
                            )
                        }
                    }
                }
            }

            // Linha do Tempo e Corte (Trim)
            item {
                GlassStudioCard {
                    Text(
                        text = "Ajustar Corte (Início e Fim)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "De ${formatTimeMs(startMsFloat.toLong())} até ${formatTimeMs(endMsFloat.toLong())} (Duração: ${formatTimeMs((endMsFloat - startMsFloat).toLong())})",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan
                    )
                    RangeSlider(
                        value = startMsFloat..endMsFloat,
                        onValueChange = { range ->
                            if (range.endInclusive - range.start >= 1500f) {
                                startMsFloat = range.start
                                endMsFloat = range.endInclusive
                            }
                        },
                        valueRange = 0f..totalDuration.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = ElectricBlue
                        ),
                        modifier = Modifier.testTag("trim_range_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Título do corte") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_title_input")
                    )
                }
            }

            // Enquadramento (Zoom e Posição)
            item {
                GlassStudioCard {
                    Text(
                        text = "Enquadramento e Zoom",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Zoom: ${String.format("%.2fx", zoomScale)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Slider(
                        value = zoomScale,
                        onValueChange = { zoomScale = it },
                        valueRange = 1.0f..2.5f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                    )

                    Text(
                        text = "Posição Horizontal: ${String.format("%.0f%%", offsetX * 100)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Slider(
                        value = offsetX,
                        onValueChange = { offsetX = it },
                        valueRange = -1.0f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                    )

                    Text(
                        text = "Posição Vertical: ${String.format("%.0f%%", offsetY * 100)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Slider(
                        value = offsetY,
                        onValueChange = { offsetY = it },
                        valueRange = -1.0f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                    )
                }
            }

            // Legendas rápidas + Salvar
            item {
                GlassStudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Legendas no vídeo", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Exibir legendas sincronizadas ao exportar", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(
                            checked = captionsEnabled,
                            onCheckedChange = { captionsEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = NeonCyan)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onSaveChanges(
                                title,
                                startMsFloat.toLong(),
                                endMsFloat.toLong(),
                                aspectRatio,
                                offsetX.toDouble(),
                                offsetY.toDouble(),
                                zoomScale.toDouble(),
                                captionsEnabled
                            )
                            onOpenCaptions()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("editor_open_captions_button")
                    ) {
                        Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Personalizar Legendas Automáticas", color = TextPrimary)
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        onSaveChanges(
                            title,
                            startMsFloat.toLong(),
                            endMsFloat.toLong(),
                            aspectRatio,
                            offsetX.toDouble(),
                            offsetY.toDouble(),
                            zoomScale.toDouble(),
                            captionsEnabled
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("editor_save_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Salvar Edição")
                }
            }
        }
    }
}
