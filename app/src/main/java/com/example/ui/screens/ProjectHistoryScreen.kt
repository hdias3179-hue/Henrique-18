package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.VideoProject
import com.example.model.formatTimeMs
import com.example.ui.components.GlassStudioCard
import com.example.ui.components.StudioHeaderBar
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardGlass
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.UiState

@Composable
fun ProjectHistoryScreen(
    projectsState: UiState<List<VideoProject>>,
    onOpenProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onImportNew: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var projectPendingDelete by remember { mutableStateOf<VideoProject?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        StudioHeaderBar(
            title = "Histórico de Projetos",
            subtitle = "Sincronizado na sua conta Google"
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = NeonCyan) },
            placeholder = { Text("Buscar por nome do vídeo ou modelo...") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("history_search_input")
        )

        when (projectsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonCyan)
                }
            }

            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    GlassStudioCard(borderColor = CoralError.copy(alpha = 0.5f)) {
                        Text(projectsState.message, color = Color(0xFFFCA5A5))
                    }
                }
            }

            is UiState.Success -> {
                val filtered = remember(projectsState.data, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    if (q.isEmpty()) projectsState.data
                    else projectsState.data.filter {
                        it.title.lowercase().contains(q) || it.aiModel.lowercase().contains(q)
                    }
                }

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_projects_1796669834738),
                                contentDescription = "Nenhum projeto encontrado",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(160.dp)
                                    .clip(RoundedCornerShape(20.dp))
                            )
                            Text(
                                text = if (searchQuery.isBlank()) "Seu histórico está vazio" else "Nenhum projeto encontrado",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Button(
                                onClick = onImportNew,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Importar Primeiro Vídeo")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { project ->
                            Surface(
                                color = CardGlass,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                                    .clickable { onOpenProject(project.id) }
                                    .testTag("history_project_card_${project.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ElectricBlue.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = NeonCyan)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = project.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatTimeMs(project.durationMs)} • ${project.aiModel} • ${project.exportedCount} exportados",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { projectPendingDelete = project },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_project_button_${project.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Excluir projeto",
                                            tint = CoralError
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetDelete = projectPendingDelete
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { projectPendingDelete = null },
            containerColor = CardGlass,
            title = { Text("Excluir projeto?", color = TextPrimary) },
            text = {
                Text(
                    "Os cortes e legendas salvos em \"${targetDelete.title}\" serão removidos da sua conta.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProject(targetDelete.id)
                        projectPendingDelete = null
                    }
                ) {
                    Text("Excluir", color = CoralError)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectPendingDelete = null }) {
                    Text("Cancelar", color = TextPrimary)
                }
            }
        )
    }
}
