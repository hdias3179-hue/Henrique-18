package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.VideoProject
import com.example.model.ViralCut
import com.example.model.formatTimeMs
import com.example.ui.components.CategoryPill
import com.example.ui.components.GlassStudioCard
import com.example.ui.components.StudioHeaderBar
import com.example.ui.components.ViralScoreBadge
import com.example.ui.theme.BorderActive
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.UiState

@Composable
fun CutResultsScreen(
    project: VideoProject?,
    cutsState: UiState<List<ViralCut>>,
    onEditCut: (String) -> Unit,
    onEditCaptions: (String) -> Unit,
    onExportCut: (String) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        StudioHeaderBar(
            title = "Cortes Encontrados",
            subtitle = project?.title ?: "Resultados da IA",
            onBack = onBack
        )

        when (cutsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonCyan)
                }
            }

            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    GlassStudioCard(borderColor = CoralError.copy(alpha = 0.5f)) {
                        Text(
                            text = cutsState.message,
                            color = Color(0xFFFCA5A5),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            is UiState.Success -> {
                val cuts = cutsState.data
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (project != null) {
                        item {
                            GlassStudioCard(borderColor = BorderActive.copy(alpha = 0.4f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonCyan)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Resumo da IA (${project.aiModel})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = project.analysisSummary.ifBlank { "${cuts.size} momentos virais prontos para edição." },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    if (cuts.isEmpty()) {
                        item {
                            GlassStudioCard {
                                Text(
                                    text = "Nenhum corte encontrado neste projeto.",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                    } else {
                        items(cuts, key = { it.id }) { cut ->
                            CutResultCard(
                                cut = cut,
                                onEdit = { onEditCut(cut.id) },
                                onCaptions = { onEditCaptions(cut.id) },
                                onExport = { onExportCut(cut.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CutResultCard(
    cut: ViralCut,
    onEdit: () -> Unit,
    onCaptions: () -> Unit,
    onExport: () -> Unit
) {
    GlassStudioCard(modifier = Modifier.testTag("cut_result_card_${cut.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryPill(category = cut.categoryEnum)
            ViralScoreBadge(score = cut.viralScore)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = cut.title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "Trecho: ${formatTimeMs(cut.startMs)} → ${formatTimeMs(cut.endMs)} (${formatTimeMs(cut.durationMs)}) • ${cut.aspectRatioEnum.ratioText} • ${cut.captions.size} legendas",
            style = MaterialTheme.typography.labelMedium,
            color = NeonCyan
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = cut.hookReason,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onEdit,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("edit_cut_button_${cut.id}")
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Editar")
            }

            OutlinedButton(
                onClick = onCaptions,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("captions_cut_button_${cut.id}")
            ) {
                Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = NeonCyan)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Legendas", color = TextPrimary)
            }

            OutlinedButton(
                onClick = onExport,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("export_cut_button_${cut.id}")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = "Exportar corte", tint = NeonCyan)
            }
        }
    }
}
