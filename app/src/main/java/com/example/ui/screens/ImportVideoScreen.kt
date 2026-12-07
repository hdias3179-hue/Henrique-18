package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ApiConfiguration
import com.example.model.AspectRatioOption
import com.example.model.CaptionLanguage
import com.example.model.LocalVideoMetadata
import com.example.model.formatTimeMs
import com.example.ui.components.ExoCutPreviewPlayer
import com.example.ui.components.GlassStudioCard
import com.example.ui.components.StudioHeaderBar
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardGlass
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun ImportVideoScreen(
    metadata: LocalVideoMetadata?,
    thumbnails: List<Bitmap>,
    isLoadingImport: Boolean,
    importError: String?,
    targetDurationSec: Int,
    desiredCutCount: Int,
    selectedLanguage: CaptionLanguage,
    focusTopic: String,
    apiConfig: ApiConfiguration,
    onVideoPicked: (android.net.Uri) -> Unit,
    onTargetDurationChange: (Int) -> Unit,
    onCutCountChange: (Int) -> Unit,
    onLanguageChange: (CaptionLanguage) -> Unit,
    onFocusTopicChange: (String) -> Unit,
    onStartAnalysis: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onBack: () -> Unit
) {
    // Photo Picker oficial sem necessidade de permissões amplas de armazenamento (Play Policy)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onVideoPicked(uri)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onVideoPicked(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        StudioHeaderBar(
            title = "Importar Vídeo",
            subtitle = "MP4, MOV, MKV e outros formatos",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                GlassStudioCard(borderColor = NeonCyan.copy(alpha = 0.35f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("pick_gallery_video_button")
                        ) {
                            Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = NeonCyan)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Galeria", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                openDocumentLauncher.launch(arrayOf("video/mp4", "video/quicktime", "video/*"))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("pick_file_video_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = NeonCyan)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Arquivos", color = TextPrimary)
                        }
                    }

                    if (isLoadingImport) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = NeonCyan, strokeWidth = 2.dp)
                            Text("Lendo metadados e quadros do vídeo...", color = TextSecondary)
                        }
                    }

                    if (!importError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = importError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoralError
                        )
                    }
                }
            }

            if (metadata != null) {
                item {
                    ExoCutPreviewPlayer(
                        videoUriString = metadata.uriString,
                        aspectRatio = if (metadata.width >= metadata.height) {
                            AspectRatioOption.SIXTEEN_NINE
                        } else {
                            AspectRatioOption.NINE_SIXTEEN
                        }
                    )
                }

                item {
                    GlassStudioCard {
                        Text(
                            text = metadata.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val sizeMb = String.format("%.1f MB", metadata.fileSizeBytes / (1024.0 * 1024.0))
                        Text(
                            text = "Duração: ${formatTimeMs(metadata.durationMs)} • ${metadata.width}x${metadata.height} • $sizeMb",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan
                        )

                        if (thumbnails.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(thumbnails) { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Quadro do vídeo importado",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 68.dp, height = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Configurações de Corte com IA
            item {
                GlassStudioCard {
                    Text(
                        text = "Configurações dos Cortes Automáticos",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Duração média de cada corte: ${targetDurationSec}s",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Slider(
                        value = targetDurationSec.toFloat(),
                        onValueChange = { onTargetDurationChange((it / 5f).roundToInt() * 5) },
                        valueRange = 15f..90f,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = ElectricBlue
                        ),
                        modifier = Modifier.testTag("cut_duration_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Quantidade de cortes a gerar: $desiredCutCount",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2, 3, 4, 5).forEach { count ->
                            FilterChip(
                                selected = desiredCutCount == count,
                                onClick = { onCutCountChange(count) },
                                label = { Text("$count cortes") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier.testTag("cut_count_chip_$count")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Idioma das Legendas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    LazyRow(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(CaptionLanguage.entries) { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.labelPt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = focusTopic,
                        onValueChange = onFocusTopicChange,
                        label = { Text("Tema ou foco dos cortes (opcional)") },
                        placeholder = { Text("Ex.: dicas práticas, momentos engraçados, frases de impacto") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_topic_input")
                    )
                }
            }

            // Provedor ativo + Botão Analisar
            item {
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenApiSettings)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Motor de IA: ${apiConfig.selectedProvider.displayName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Modelo: ${apiConfig.activeModel}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Text("Alterar", color = NeonCyan, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            item {
                Button(
                    onClick = onStartAnalysis,
                    enabled = metadata != null && !isLoadingImport,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("start_ai_analysis_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Iniciar Análise Inteligente",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
