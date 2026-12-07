package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.AiVideoAnalyzerService
import com.example.data.ApiKeyRepository
import com.example.data.ProjectRepository
import com.example.data.VideoExportEngine
import com.example.data.VideoMetadataExtractor
import com.example.ui.screens.AiAnalysisScreen
import com.example.ui.screens.ApiSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CaptionsScreen
import com.example.ui.screens.CutResultsScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportVideoScreen
import com.example.ui.screens.ProjectHistoryScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.screens.signOutUser
import com.example.ui.theme.CardGlass
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.UiState
import com.example.viewmodel.ViralCutViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object ViralCutRoutes {
    const val HOME = "home"
    const val IMPORT_VIDEO = "import_video"
    const val AI_ANALYSIS = "ai_analysis"
    const val CUT_RESULTS = "cut_results"
    const val VIDEO_EDITOR = "video_editor"
    const val CAPTIONS = "captions"
    const val EXPORT = "export"
    const val PROJECT_HISTORY = "project_history"
    const val API_SETTINGS = "api_settings"
}

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val TOP_LEVEL_ITEMS = listOf(
    TopLevelNavItem(ViralCutRoutes.HOME, "Início", Icons.Rounded.Home, "nav_home"),
    TopLevelNavItem(ViralCutRoutes.IMPORT_VIDEO, "Importar", Icons.Rounded.AddCircle, "nav_import"),
    TopLevelNavItem(ViralCutRoutes.PROJECT_HISTORY, "Projetos", Icons.Rounded.History, "nav_history"),
    TopLevelNavItem(ViralCutRoutes.API_SETTINGS, "APIs IA", Icons.Rounded.Settings, "nav_api_settings")
)

@Composable
fun ViralCutAppRoot() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedViralCutShell(
                currentUserId = uid,
                userName = user.displayName,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun AuthenticatedViralCutShell(
    currentUserId: String,
    userName: String?,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: ViralCutViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ViralCutViewModel(
                    projectRepository = ProjectRepository(db),
                    apiKeyRepository = ApiKeyRepository(app),
                    metadataExtractor = VideoMetadataExtractor(app),
                    aiAnalyzerService = AiVideoAnalyzerService(),
                    exportEngine = VideoExportEngine(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ViralCutRoutes.HOME

    val snackbarHostState = remember { SnackbarHostState() }
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    val apiConfig by viewModel.apiConfig.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val currentProject by viewModel.currentProject.collectAsStateWithLifecycle()
    val currentCutsState by viewModel.currentCutsState.collectAsStateWithLifecycle()
    val selectedCutId by viewModel.selectedCutId.collectAsStateWithLifecycle()

    val importedMetadata by viewModel.importedMetadata.collectAsStateWithLifecycle()
    val importedThumbnails by viewModel.importedThumbnails.collectAsStateWithLifecycle()
    val isLoadingImport by viewModel.isLoadingImport.collectAsStateWithLifecycle()
    val importError by viewModel.importError.collectAsStateWithLifecycle()
    val targetDurationSec by viewModel.targetDurationSec.collectAsStateWithLifecycle()
    val desiredCutCount by viewModel.desiredCutCount.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val focusTopic by viewModel.focusTopic.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val connectionTestState by viewModel.connectionTestState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    val activeCut = remember(currentCutsState, selectedCutId) {
        val cuts = (currentCutsState as? UiState.Success)?.data.orEmpty()
        cuts.firstOrNull { it.id == selectedCutId } ?: cuts.firstOrNull()
    }

    val showTopLevelNav = currentRoute in setOf(
        ViralCutRoutes.HOME,
        ViralCutRoutes.IMPORT_VIDEO,
        ViralCutRoutes.PROJECT_HISTORY,
        ViralCutRoutes.API_SETTINGS
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useNavRail) {
                    NavigationBar(containerColor = MidnightSurface) {
                        TOP_LEVEL_ITEMS.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(ViralCutRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.25f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavRail) {
                    NavigationRail(
                        containerColor = MidnightSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TOP_LEVEL_ITEMS.forEach { item ->
                            NavigationRailItem(
                                selected = currentRoute == item.route,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(ViralCutRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.25f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ViralCutRoutes.HOME
                    ) {
                        composable(ViralCutRoutes.HOME) {
                            HomeScreen(
                                userName = userName,
                                apiConfig = apiConfig,
                                projectsState = projectsState,
                                onImportClick = { navController.navigate(ViralCutRoutes.IMPORT_VIDEO) },
                                onOpenHistoryClick = { navController.navigate(ViralCutRoutes.PROJECT_HISTORY) },
                                onOpenApiSettingsClick = { navController.navigate(ViralCutRoutes.API_SETTINGS) },
                                onOpenProject = { projectId ->
                                    viewModel.selectProject(projectId)
                                    navController.navigate(ViralCutRoutes.CUT_RESULTS)
                                }
                            )
                        }

                        composable(ViralCutRoutes.IMPORT_VIDEO) {
                            ImportVideoScreen(
                                metadata = importedMetadata,
                                thumbnails = importedThumbnails,
                                isLoadingImport = isLoadingImport,
                                importError = importError,
                                targetDurationSec = targetDurationSec,
                                desiredCutCount = desiredCutCount,
                                selectedLanguage = selectedLanguage,
                                focusTopic = focusTopic,
                                apiConfig = apiConfig,
                                onVideoPicked = viewModel::onVideoPicked,
                                onTargetDurationChange = viewModel::setTargetDuration,
                                onCutCountChange = viewModel::setDesiredCutCount,
                                onLanguageChange = viewModel::setSelectedLanguage,
                                onFocusTopicChange = viewModel::setFocusTopic,
                                onStartAnalysis = {
                                    navController.navigate(ViralCutRoutes.AI_ANALYSIS)
                                    viewModel.startAiAnalysis {
                                        navController.navigate(ViralCutRoutes.CUT_RESULTS) {
                                            popUpTo(ViralCutRoutes.IMPORT_VIDEO) { inclusive = false }
                                        }
                                    }
                                },
                                onOpenApiSettings = { navController.navigate(ViralCutRoutes.API_SETTINGS) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ViralCutRoutes.AI_ANALYSIS) {
                            AiAnalysisScreen(
                                state = analysisState,
                                providerLabel = apiConfig.selectedProvider.shortLabel,
                                modelLabel = apiConfig.activeModel,
                                onRetry = {
                                    viewModel.startAiAnalysis {
                                        navController.navigate(ViralCutRoutes.CUT_RESULTS) {
                                            popUpTo(ViralCutRoutes.IMPORT_VIDEO) { inclusive = false }
                                        }
                                    }
                                },
                                onOpenApiSettings = { navController.navigate(ViralCutRoutes.API_SETTINGS) },
                                onBack = {
                                    viewModel.resetAnalysisState()
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable(ViralCutRoutes.CUT_RESULTS) {
                            CutResultsScreen(
                                project = currentProject,
                                cutsState = currentCutsState,
                                onEditCut = { cutId ->
                                    viewModel.selectCut(cutId)
                                    navController.navigate(ViralCutRoutes.VIDEO_EDITOR)
                                },
                                onEditCaptions = { cutId ->
                                    viewModel.selectCut(cutId)
                                    navController.navigate(ViralCutRoutes.CAPTIONS)
                                },
                                onExportCut = { cutId ->
                                    viewModel.selectCut(cutId)
                                    viewModel.resetExportState()
                                    navController.navigate(ViralCutRoutes.EXPORT)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ViralCutRoutes.VIDEO_EDITOR) {
                            VideoEditorScreen(
                                project = currentProject,
                                cut = activeCut,
                                onSaveChanges = { title, startMs, endMs, ratio, ox, oy, zoom, capEnabled ->
                                    activeCut?.let { cut ->
                                        viewModel.updateCutEdits(
                                            cut = cut,
                                            newTitle = title,
                                            newStartMs = startMs,
                                            newEndMs = endMs,
                                            aspectRatio = ratio,
                                            cropOffsetX = ox,
                                            cropOffsetY = oy,
                                            zoomScale = zoom,
                                            captionsEnabled = capEnabled,
                                            showToast = true
                                        )
                                    }
                                },
                                onOpenCaptions = { navController.navigate(ViralCutRoutes.CAPTIONS) },
                                onOpenExport = {
                                    viewModel.resetExportState()
                                    navController.navigate(ViralCutRoutes.EXPORT)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ViralCutRoutes.CAPTIONS) {
                            CaptionsScreen(
                                cut = activeCut,
                                onSaveCaptions = { enabled, font, colorHex, highlightHex, sizeSp, pos, segments ->
                                    activeCut?.let { cut ->
                                        viewModel.updateCutEdits(
                                            cut = cut,
                                            captionsEnabled = enabled,
                                            captionFont = font,
                                            captionColorHex = colorHex,
                                            highlightColorHex = highlightHex,
                                            captionSizeSp = sizeSp,
                                            captionPosition = pos,
                                            captions = segments,
                                            showToast = true
                                        )
                                    }
                                },
                                onGoToExport = {
                                    viewModel.resetExportState()
                                    navController.navigate(ViralCutRoutes.EXPORT)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ViralCutRoutes.EXPORT) {
                            ExportScreen(
                                project = currentProject,
                                cut = activeCut,
                                exportState = exportState,
                                onStartExport = { quality ->
                                    val proj = currentProject
                                    val cut = activeCut
                                    if (proj != null && cut != null) {
                                        viewModel.exportCut(proj, cut, quality)
                                    }
                                },
                                onCancelExport = viewModel::cancelExport,
                                onResetExport = viewModel::resetExportState,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ViralCutRoutes.PROJECT_HISTORY) {
                            ProjectHistoryScreen(
                                projectsState = projectsState,
                                onOpenProject = { projectId ->
                                    viewModel.selectProject(projectId)
                                    navController.navigate(ViralCutRoutes.CUT_RESULTS)
                                },
                                onDeleteProject = viewModel::deleteProject,
                                onImportNew = { navController.navigate(ViralCutRoutes.IMPORT_VIDEO) }
                            )
                        }

                        composable(ViralCutRoutes.API_SETTINGS) {
                            ApiSettingsScreen(
                                userEmail = userEmail,
                                apiConfig = apiConfig,
                                connectionTestState = connectionTestState,
                                onSelectProvider = viewModel::selectAiProvider,
                                onSelectModel = viewModel::selectAiModel,
                                onSaveApiKey = viewModel::saveApiKey,
                                onClearApiKey = viewModel::clearApiKey,
                                onTestConnection = viewModel::testProviderConnection,
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
