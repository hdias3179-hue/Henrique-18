package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AiProvider
import com.example.model.ApiConfiguration
import com.example.model.ConnectionTestState
import com.example.ui.components.GlassStudioCard
import com.example.ui.components.StudioHeaderBar
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardGlass
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ApiSettingsScreen(
    userEmail: String?,
    apiConfig: ApiConfiguration,
    connectionTestState: ConnectionTestState,
    onSelectProvider: (AiProvider) -> Unit,
    onSelectModel: (AiProvider, String) -> Unit,
    onSaveApiKey: (AiProvider, String) -> Unit,
    onClearApiKey: (AiProvider) -> Unit,
    onTestConnection: (AiProvider, String, String) -> Unit,
    onSignOut: () -> Unit
) {
    val activeProvider = apiConfig.selectedProvider
    val activeModel = apiConfig.activeModel
    var keyDraft by remember(activeProvider) {
        mutableStateOf(apiConfig.apiKeys[activeProvider].orEmpty())
    }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(apiConfig.apiKeys[activeProvider]) {
        val stored = apiConfig.apiKeys[activeProvider].orEmpty()
        if (keyDraft.isEmpty() && stored.isNotEmpty()) {
            keyDraft = stored
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        StudioHeaderBar(
            title = "Configurações de IA e API",
            subtitle = "Integração real criptografada no dispositivo"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassStudioCard(borderColor = NeonCyan.copy(alpha = 0.35f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cofre Criptografado (Android Keystore)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Suas chaves são cifradas localmente em AES-256-GCM e enviadas diretamente via HTTPS apenas ao provedor selecionado.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            item {
                Text(
                    text = "Provedor de Inteligência Artificial",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }

            items(AiProvider.entries) { provider ->
                val isSelected = provider == activeProvider
                val hasKey = apiConfig.hasKeyFor(provider)
                Surface(
                    color = if (isSelected) ElectricBlue.copy(alpha = 0.14f) else CardGlass,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) NeonCyan else BorderSubtle,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelectProvider(provider) }
                        .testTag("provider_card_${provider.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectProvider(provider) },
                            colors = RadioButtonDefaults.colors(selectedColor = NeonCyan)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = provider.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = provider.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = "${provider.endpointHint} • ${if (hasKey) "Configurado" else "Requer chave"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasKey) EmeraldSuccess else Color(0xFFF59E0B),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            // Seleção de Modelo + Chave API do Provedor Ativo
            item {
                GlassStudioCard {
                    Text(
                        text = "Modelo para ${activeProvider.shortLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    LazyRow(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeProvider.availableModels) { modelName ->
                            FilterChip(
                                selected = activeModel == modelName,
                                onClick = { onSelectModel(activeProvider, modelName) },
                                label = { Text(modelName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier.testTag("model_chip_$modelName")
                            )
                        }
                    }

                    if (activeProvider.requiresApiKey) {
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = { Text("Chave de API (${activeProvider.shortLabel})") },
                            placeholder = { Text("Cole sua chave secreta aqui...") },
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = NeonCyan) },
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showKey) "Ocultar chave" else "Mostrar chave",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyan,
                                unfocusedBorderColor = BorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("api_key_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onSaveApiKey(activeProvider, keyDraft) },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_api_key_button")
                            ) {
                                Text("Salvar Chave")
                            }
                            if (!apiConfig.apiKeys[activeProvider].isNullOrBlank()) {
                                TextButton(
                                    onClick = {
                                        keyDraft = ""
                                        onClearApiKey(activeProvider)
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Limpar", color = CoralError)
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Este provedor utiliza Firebase AI Logic autenticado via App Check. Nenhuma chave manual é necessária.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldSuccess
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = { onTestConnection(activeProvider, activeModel, keyDraft) },
                        enabled = connectionTestState !is ConnectionTestState.Testing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("test_api_connection_button")
                    ) {
                        if (connectionTestState is ConnectionTestState.Testing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NeonCyan, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Testando conexão real...", color = TextPrimary)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = NeonCyan)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Testar Conexão Real", color = TextPrimary)
                        }
                    }

                    AnimatedVisibility(visible = connectionTestState is ConnectionTestState.Success || connectionTestState is ConnectionTestState.Error) {
                        Spacer(modifier = Modifier.height(10.dp))
                        when (connectionTestState) {
                            is ConnectionTestState.Success -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldSuccess)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${connectionTestState.message} (${connectionTestState.latencyMs}ms)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = EmeraldSuccess
                                    )
                                }
                            }
                            is ConnectionTestState.Error -> {
                                Text(
                                    text = connectionTestState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFFCA5A5)
                                )
                            }
                            else -> Unit
                        }
                    }
                }
            }

            // Conta Google Conectada
            item {
                GlassStudioCard {
                    Text(
                        text = "Conta Conectada",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = userEmail ?: "Conta Google autenticada",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CoralError)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sair da Conta Google", color = CoralError)
                    }
                }
            }
        }
    }
}
