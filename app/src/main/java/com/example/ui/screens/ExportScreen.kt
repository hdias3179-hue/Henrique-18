package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.VideoExportEngine
import com.example.model.ExportQuality
import com.example.model.VideoProject
import com.example.model.ViralCut
import com.example.model.formatTimeMs
import com.example.ui.components.GlassStudioCard
import com.example.ui.components.StudioHeaderBar
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ExportUiState

@Composable
fun ExportScreen(
    project: VideoProject?,
    cut: ViralCut?,
    exportState: ExportUiState,
    onStartExport: (ExportQuality) -> Unit,
    onCancelExport: () -> Unit,
    onResetExport: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedQuality by remember { mutableStateOf(ExportQuality.FULL_HD_1080P) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        StudioHeaderBar(
            title = "Exportar MP4",
            subtitle = cut?.title ?: "TikTok, Reels e Shorts",
            onBack = onBack
        )

        if (project == null || cut == null) {
            Text(
                text = "Nenhum corte selecionado para exportação.",
                color = TextSecondary,
                modifier = Modifier.padding(24.dp)
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                val (w, h) = cut.aspectRatioEnum.targetSize(selectedQuality)
                GlassStudioCard {
                    Text(
                        text = "Resumo da Renderização",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "• Formato: MP4 (H.264)\n• Proporção: ${cut.aspectRatioEnum.labelPt} (${w}x${h})\n• Duração: ${formatTimeMs(cut.durationMs)}\n• Legendas automáticas: ${if (cut.captionsEnabled) "Ativas (${cut.captions.size} trechos)" else "Desativadas"}\n• Destino: Galeria (Movies/ViralCutAI)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            item {
                GlassStudioCard {
                    Text(
                        text = "Qualidade do Vídeo",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExportQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = selectedQuality == quality,
                                onClick = { selectedQuality = quality },
                                enabled = exportState !is ExportUiState.Exporting,
                                label = { Text(quality.labelPt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quality_chip_${quality.name}")
                            )
                        }
                    }
                }
            }

            item {
                when (exportState) {
                    is ExportUiState.Idle -> {
                        Button(
                            onClick = { onStartExport(selectedQuality) },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("start_export_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = NeonCyan)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Exportar e Salvar na Galeria",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    is ExportUiState.Exporting -> {
                        GlassStudioCard(borderColor = NeonCyan.copy(alpha = 0.5f)) {
                            Text(
                                text = exportState.statusLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { exportState.progress },
                                color = NeonCyan,
                                trackColor = ElectricBlue.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${(exportState.progress * 100).toInt()}% concluído",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = onCancelExport,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("cancel_export_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = CoralError)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cancelar Exportação", color = TextPrimary)
                            }
                        }
                    }

                    is ExportUiState.Completed -> {
                        val sizeMb = String.format("%.2f MB", exportState.outcome.fileSizeBytes / (1024.0 * 1024.0))
                        GlassStudioCard(borderColor = EmeraldSuccess.copy(alpha = 0.6f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Exportação concluída",
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Vídeo Salvo na Galeria!",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${exportState.outcome.fileName} ($sizeMb)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val shareIntent = VideoExportEngine.buildShareIntent(
                                        shareUri = exportState.outcome.shareUri,
                                        title = cut.title
                                    )
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Compartilhar corte para TikTok, Reels ou Shorts")
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("share_exported_video_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = NeonCyan)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Compartilhar nas Redes Sociais")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onResetExport,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Exportar Outra Qualidade", color = TextPrimary)
                            }
                        }
                    }

                    is ExportUiState.Error -> {
                        GlassStudioCard(borderColor = CoralError.copy(alpha = 0.6f)) {
                            Text(
                                text = "Erro na Exportação",
                                style = MaterialTheme.typography.titleMedium,
                                color = CoralError
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = exportState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFFCA5A5)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { onStartExport(selectedQuality) },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Tentar Exportar Novamente")
                            }
                        }
                    }
                }
            }
        }
    }
}
