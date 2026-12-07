package com.example.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiVideoAnalyzerService
import com.example.data.ApiKeyRepository
import com.example.data.ExportOutcome
import com.example.data.ProjectRepository
import com.example.data.VideoExportEngine
import com.example.data.VideoMetadataExtractor
import com.example.model.AiProvider
import com.example.model.ApiConfiguration
import com.example.model.AspectRatioOption
import com.example.model.CaptionFontOption
import com.example.model.CaptionLanguage
import com.example.model.CaptionPositionOption
import com.example.model.CaptionSegment
import com.example.model.ConnectionTestState
import com.example.model.ExportQuality
import com.example.model.LocalVideoMetadata
import com.example.model.VideoProject
import com.example.model.ViralCut
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "ViralCutViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AnalysisProgressState {
    data object Idle : AnalysisProgressState
    data class Running(val stepLabel: String, val progress: Float) : AnalysisProgressState
    data class Completed(val projectId: String) : AnalysisProgressState
    data class Error(val message: String) : AnalysisProgressState
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float, val statusLabel: String) : ExportUiState
    data class Completed(val outcome: ExportOutcome) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ViralCutViewModel(
    private val projectRepository: ProjectRepository,
    private val apiKeyRepository: ApiKeyRepository,
    private val metadataExtractor: VideoMetadataExtractor,
    private val aiAnalyzerService: AiVideoAnalyzerService,
    private val exportEngine: VideoExportEngine,
    val currentUserId: String
) : ViewModel() {

    val apiConfig: StateFlow<ApiConfiguration> = apiKeyRepository.configFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ApiConfiguration()
        )

    val projectsState: StateFlow<UiState<List<VideoProject>>> = projectRepository
        .observeProjects(currentUserId)
        .map<List<VideoProject>, UiState<List<VideoProject>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Erro ao observar projetos", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Falha ao carregar projetos."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    val currentProject: StateFlow<VideoProject?> = combine(
        projectsState,
        _selectedProjectId
    ) { state, id ->
        if (state is UiState.Success && id != null) {
            state.data.firstOrNull { it.id == id }
        } else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val currentCutsState: StateFlow<UiState<List<ViralCut>>> = _selectedProjectId
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                projectRepository.observeCuts(currentUserId, projectId)
                    .map<List<ViralCut>, UiState<List<ViralCut>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Erro ao observar cortes", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Falha ao carregar cortes."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _selectedCutId = MutableStateFlow<String?>(null)
    val selectedCutId: StateFlow<String?> = _selectedCutId.asStateFlow()

    private val _importedMetadata = MutableStateFlow<LocalVideoMetadata?>(null)
    val importedMetadata: StateFlow<LocalVideoMetadata?> = _importedMetadata.asStateFlow()

    private val _importedThumbnails = MutableStateFlow<List<Bitmap>>(emptyList())
    val importedThumbnails: StateFlow<List<Bitmap>> = _importedThumbnails.asStateFlow()

    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError.asStateFlow()

    private val _isLoadingImport = MutableStateFlow(false)
    val isLoadingImport: StateFlow<Boolean> = _isLoadingImport.asStateFlow()

    private val _targetDurationSec = MutableStateFlow(30)
    val targetDurationSec: StateFlow<Int> = _targetDurationSec.asStateFlow()

    private val _desiredCutCount = MutableStateFlow(3)
    val desiredCutCount: StateFlow<Int> = _desiredCutCount.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(CaptionLanguage.PT_BR)
    val selectedLanguage: StateFlow<CaptionLanguage> = _selectedLanguage.asStateFlow()

    private val _focusTopic = MutableStateFlow("")
    val focusTopic: StateFlow<String> = _focusTopic.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisProgressState>(AnalysisProgressState.Idle)
    val analysisState: StateFlow<AnalysisProgressState> = _analysisState.asStateFlow()

    private val _connectionTestState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val connectionTestState: StateFlow<ConnectionTestState> = _connectionTestState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun selectProject(projectId: String) {
        _selectedProjectId.value = projectId
        _selectedCutId.value = null
    }

    fun selectCut(cutId: String) {
        _selectedCutId.value = cutId
    }

    fun setTargetDuration(seconds: Int) {
        _targetDurationSec.value = seconds.coerceIn(10, 120)
    }

    fun setDesiredCutCount(count: Int) {
        _desiredCutCount.value = count.coerceIn(1, 6)
    }

    fun setSelectedLanguage(language: CaptionLanguage) {
        _selectedLanguage.value = language
    }

    fun setFocusTopic(topic: String) {
        _focusTopic.value = topic
    }

    fun onVideoPicked(uri: Uri) {
        viewModelScope.launch {
            _isLoadingImport.value = true
            _importError.value = null
            _importedThumbnails.value = emptyList()
            val metaResult = metadataExtractor.extractBasicMetadata(uri)
            metaResult.fold(
                onSuccess = { meta ->
                    _importedMetadata.value = meta
                    _isLoadingImport.value = false
                    val thumbs = metadataExtractor.extractThumbnails(uri, meta.durationMs, count = 8)
                    _importedThumbnails.value = thumbs
                },
                onFailure = { err ->
                    _isLoadingImport.value = false
                    _importError.value = err.localizedMessage ?: "Não foi possível ler o arquivo de vídeo."
                }
            )
        }
    }

    fun startAiAnalysis(onNavigateToResults: (String) -> Unit) {
        val meta = _importedMetadata.value ?: run {
            _analysisState.value = AnalysisProgressState.Error("Importe um vídeo antes de iniciar a análise.")
            return
        }
        val config = apiConfig.value
        val provider = config.selectedProvider
        val model = config.activeModel
        val apiKey = config.activeApiKey

        if (provider.requiresApiKey && apiKey.isBlank()) {
            _analysisState.value = AnalysisProgressState.Error(
                "Configure sua chave de API para ${provider.displayName} nas Configurações de API."
            )
            return
        }

        viewModelScope.launch {
            try {
                _analysisState.value = AnalysisProgressState.Running(
                    "Extraindo quadros-chave e faixa de áudio...",
                    0.22f
                )
                val videoUri = Uri.parse(meta.uriString)
                val extracted = metadataExtractor.extractContextForAi(
                    uri = videoUri,
                    metadata = meta,
                    frameCount = 6
                )

                _analysisState.value = AnalysisProgressState.Running(
                    "Analisando momentos virais com ${provider.shortLabel} ($model)...",
                    0.55f
                )
                val aiResult = aiAnalyzerService.analyzeVideo(
                    videoContext = extracted,
                    provider = provider,
                    model = model,
                    apiKey = apiKey,
                    targetDurationSec = _targetDurationSec.value,
                    desiredCutCount = _desiredCutCount.value,
                    language = _selectedLanguage.value,
                    focusTopic = _focusTopic.value
                ).getOrThrow()

                _analysisState.value = AnalysisProgressState.Running(
                    "Gerando legendas sincronizadas e salvando projeto...",
                    0.85f
                )

                val projectTitle = meta.fileName.substringBeforeLast('.').ifBlank { "Projeto ViralCut" }
                val project = VideoProject(
                    userId = currentUserId,
                    title = projectTitle,
                    sourceUri = meta.uriString,
                    sourceFileName = meta.fileName,
                    durationMs = meta.durationMs,
                    width = meta.width,
                    height = meta.height,
                    aiProvider = provider.name,
                    aiModel = model,
                    language = _selectedLanguage.value.code,
                    targetDurationSec = _targetDurationSec.value,
                    analysisSummary = aiResult.summary,
                    exportedCount = 0
                )

                val saved = projectRepository.saveProjectWithCuts(project, aiResult.cuts).getOrThrow()
                val projectId = saved.first
                val firstCutId = saved.second.firstOrNull()
                _selectedProjectId.value = projectId
                _selectedCutId.value = firstCutId
                _analysisState.value = AnalysisProgressState.Completed(projectId)
                onNavigateToResults(projectId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Erro na análise inteligente", e)
                _analysisState.value = AnalysisProgressState.Error(
                    e.localizedMessage ?: "Falha na análise inteligente. Verifique sua conexão e chave de API."
                )
            }
        }
    }

    fun resetAnalysisState() {
        _analysisState.value = AnalysisProgressState.Idle
    }

    fun updateCutEdits(
        cut: ViralCut,
        newTitle: String = cut.title,
        newStartMs: Long = cut.startMs,
        newEndMs: Long = cut.endMs,
        aspectRatio: AspectRatioOption = cut.aspectRatioEnum,
        cropOffsetX: Double = cut.cropOffsetX,
        cropOffsetY: Double = cut.cropOffsetY,
        zoomScale: Double = cut.zoomScale,
        captionsEnabled: Boolean = cut.captionsEnabled,
        captionFont: CaptionFontOption = cut.captionFontEnum,
        captionColorHex: String = cut.captionColorHex,
        highlightColorHex: String = cut.highlightColorHex,
        captionSizeSp: Int = cut.captionSizeSp,
        captionPosition: CaptionPositionOption = cut.captionPositionEnum,
        captions: List<CaptionSegment> = cut.captions,
        showToast: Boolean = false
    ) {
        viewModelScope.launch {
            val updated = cut.copy(
                title = newTitle,
                startMs = newStartMs,
                endMs = newEndMs,
                aspectRatio = aspectRatio.name,
                cropOffsetX = cropOffsetX,
                cropOffsetY = cropOffsetY,
                zoomScale = zoomScale,
                captionsEnabled = captionsEnabled,
                captionFont = captionFont.name,
                captionColorHex = captionColorHex,
                highlightColorHex = highlightColorHex,
                captionSizeSp = captionSizeSp,
                captionPosition = captionPosition.name,
                captions = captions
            )
            val result = projectRepository.updateCut(updated)
            result.fold(
                onSuccess = {
                    if (showToast) _actionMessage.value = "Alterações salvas no projeto!"
                },
                onFailure = { err ->
                    _actionMessage.value = "Erro ao salvar: ${err.localizedMessage}"
                }
            )
        }
    }

    fun exportCut(
        project: VideoProject,
        cut: ViralCut,
        quality: ExportQuality
    ) {
        viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0.05f, "Preparando renderização MP4 (${quality.shortLabel})...")
            try {
                val sourceUri = Uri.parse(project.sourceUri)
                val outcome = exportEngine.exportCutToMp4(
                    sourceUri = sourceUri,
                    cut = cut,
                    quality = quality,
                    onProgress = { prog ->
                        val label = when {
                            prog < 0.35f -> "Aplicando proporção ${cut.aspectRatioEnum.ratioText} e corte..."
                            prog < 0.85f -> "Renderizando vídeo e legendas em ${quality.shortLabel}..."
                            else -> "Salvando MP4 na galeria do dispositivo..."
                        }
                        _exportState.value = ExportUiState.Exporting(prog, label)
                    }
                ).getOrThrow()

                projectRepository.recordExportSuccess(
                    projectId = project.id,
                    cutId = cut.id,
                    exportUriString = outcome.galleryUri.toString()
                )
                _exportState.value = ExportUiState.Completed(outcome)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao exportar MP4", e)
                _exportState.value = ExportUiState.Error(
                    e.localizedMessage ?: "Não foi possível exportar este vídeo. Verifique se o arquivo original ainda existe na galeria."
                )
            }
        }
    }

    fun cancelExport() {
        exportEngine.cancelActiveExport()
        _exportState.value = ExportUiState.Idle
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val res = projectRepository.deleteProject(projectId)
            res.fold(
                onSuccess = {
                    if (_selectedProjectId.value == projectId) {
                        _selectedProjectId.value = null
                        _selectedCutId.value = null
                    }
                    _actionMessage.value = "Projeto removido."
                },
                onFailure = { err ->
                    _actionMessage.value = "Erro ao excluir projeto: ${err.localizedMessage}"
                }
            )
        }
    }

    fun selectAiProvider(provider: AiProvider) {
        viewModelScope.launch {
            apiKeyRepository.selectProvider(provider)
            _connectionTestState.value = ConnectionTestState.Idle
        }
    }

    fun selectAiModel(provider: AiProvider, model: String) {
        viewModelScope.launch {
            apiKeyRepository.selectModel(provider, model)
            _connectionTestState.value = ConnectionTestState.Idle
        }
    }

    fun saveApiKey(provider: AiProvider, key: String) {
        viewModelScope.launch {
            apiKeyRepository.saveApiKey(provider, key)
            _actionMessage.value = "Chave de ${provider.shortLabel} salva com criptografia local."
        }
    }

    fun clearApiKey(provider: AiProvider) {
        viewModelScope.launch {
            apiKeyRepository.clearApiKey(provider)
            _connectionTestState.value = ConnectionTestState.Idle
            _actionMessage.value = "Chave removida."
        }
    }

    fun testProviderConnection(provider: AiProvider, model: String, keyOverride: String) {
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestState.Testing
            val effectiveKey = keyOverride.ifBlank { apiConfig.value.apiKeys[provider].orEmpty() }
            val result = aiAnalyzerService.testConnection(provider, model, effectiveKey)
            _connectionTestState.value = result.fold(
                onSuccess = { (msg, latency) ->
                    ConnectionTestState.Success(provider, msg, latency)
                },
                onFailure = { err ->
                    ConnectionTestState.Error(
                        provider,
                        err.localizedMessage ?: "Falha na conexão com ${provider.displayName}."
                    )
                }
            )
        }
    }
}
