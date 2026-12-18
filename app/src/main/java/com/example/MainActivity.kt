package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.navigation.CharacterStudioRoute
import com.example.ui.navigation.CreateStoryRoute
import com.example.ui.navigation.ExportStudioRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.ImageStudioRoute
import com.example.ui.navigation.ProjectsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.StoryStudioRoute
import com.example.ui.navigation.StudioModuleTab
import com.example.ui.navigation.VideoEditorRoute
import com.example.ui.navigation.VoiceAudioStudioRoute
import com.example.ui.screens.CharacterStudioScreen
import com.example.ui.screens.CreateStoryScreen
import com.example.ui.screens.ExportStudioScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoryStudioScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.screens.VoiceAudioStudioScreen
import com.example.ui.theme.AiStoryStudioTheme
import com.example.ui.theme.StudioGold
import com.example.ui.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AiStoryStudioTheme {
                AiStoryStudioRoot()
            }
        }
    }
}

private data class TopNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
    val route: Any
)

@Composable
fun AiStoryStudioRoot(
    viewModel: StudioViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val strings by viewModel.strings.collectAsStateWithLifecycle()
    val uiLanguage by viewModel.uiLanguage.collectAsStateWithLifecycle()
    val allProjects by viewModel.allProjects.collectAsStateWithLifecycle()
    val filteredProjects by viewModel.filteredProjects.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val showArchived by viewModel.showArchived.collectAsStateWithLifecycle()
    val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()
    val providerConfigs by viewModel.providerConfigs.collectAsStateWithLifecycle()
    val configuredProviders by viewModel.configuredProviders.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val regeneratingSceneId by viewModel.regeneratingSceneId.collectAsStateWithLifecycle()
    val sceneActionMessage by viewModel.sceneActionMessage.collectAsStateWithLifecycle()
    val keyValidationMap by viewModel.keyValidationMap.collectAsStateWithLifecycle()

    val imageProviderSettings by viewModel.imageProviderSettings.collectAsStateWithLifecycle()
    val providerPolicySettings by viewModel.providerPolicySettings.collectAsStateWithLifecycle()
    val usageSnapshot by viewModel.usageSnapshot.collectAsStateWithLifecycle()
    val multiTtsSettings by viewModel.multiTtsSettings.collectAsStateWithLifecycle()
    val cloudflareCatalog by viewModel.cloudflareCatalog.collectAsStateWithLifecycle()
    val isRefreshingCloudflareCatalog by viewModel.isRefreshingCloudflareCatalog.collectAsStateWithLifecycle()
    val cloudflareCatalogNote by viewModel.cloudflareCatalogNote.collectAsStateWithLifecycle()
    val ttsEngineStatuses by viewModel.ttsEngineStatuses.collectAsStateWithLifecycle()
    val isCheckingTtsEngines by viewModel.isCheckingTtsEngines.collectAsStateWithLifecycle()
    val isComparingVoices by viewModel.isComparingVoices.collectAsStateWithLifecycle()
    val downloadingModelEngine by viewModel.downloadingModelEngine.collectAsStateWithLifecycle()
    val ttsTestResult by viewModel.ttsTestResult.collectAsStateWithLifecycle()
    val isAiTaskRunning by viewModel.isAiTaskRunning.collectAsStateWithLifecycle()

    val imageProviderCheck by viewModel.imageProviderCheck.collectAsStateWithLifecycle()
    val isCheckingImageProvider by viewModel.isCheckingImageProvider.collectAsStateWithLifecycle()
    val naraSchemaInfo by viewModel.naraSchemaInfo.collectAsStateWithLifecycle()
    val isCheckingNaraSchema by viewModel.isCheckingNaraSchema.collectAsStateWithLifecycle()
    val ttsGeneratingSceneId by viewModel.ttsGeneratingSceneId.collectAsStateWithLifecycle()
    val mixerPlaybackState by viewModel.mixerPlaybackState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(sceneActionMessage) {
        val msg = sceneActionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSceneActionMessage()
        }
    }

    val navItems = listOf(
        TopNavItem(strings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home", HomeRoute),
        TopNavItem(strings.navProjects, Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy, "nav_projects", ProjectsRoute),
        TopNavItem(strings.navCreate, Icons.Filled.AddCircle, Icons.Outlined.AddCircleOutline, "nav_create", CreateStoryRoute()),
        TopNavItem(
            strings.navStudio,
            Icons.Filled.MovieCreation,
            Icons.Outlined.MovieCreation,
            "nav_studio",
            StoryStudioRoute(activeProjectId)
        ),
        TopNavItem(strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings", SettingsRoute)
    )

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToModule(projectId: String?, tab: StudioModuleTab) {
        val targetId = projectId ?: activeProjectId
        when (tab) {
            StudioModuleTab.STORY -> navController.navigate(StoryStudioRoute(targetId)) { launchSingleTop = true }
            StudioModuleTab.CHARACTER -> navController.navigate(CharacterStudioRoute(targetId)) { launchSingleTop = true }
            StudioModuleTab.IMAGE -> navController.navigate(ImageStudioRoute(targetId)) { launchSingleTop = true }
            StudioModuleTab.VOICE -> navController.navigate(VoiceAudioStudioRoute(targetId)) { launchSingleTop = true }
            StudioModuleTab.VIDEO -> navController.navigate(VideoEditorRoute(targetId)) { launchSingleTop = true }
            StudioModuleTab.EXPORT -> navController.navigate(ExportStudioRoute(targetId)) { launchSingleTop = true }
        }
    }

    fun isNavSelected(item: TopNavItem): Boolean {
        val dest = currentDestination ?: return false
        return when (item.route) {
            is HomeRoute -> dest.hasRoute<HomeRoute>()
            is ProjectsRoute -> dest.hasRoute<ProjectsRoute>()
            is CreateStoryRoute -> dest.hasRoute<CreateStoryRoute>()
            is StoryStudioRoute -> dest.hasRoute<StoryStudioRoute>() ||
                dest.hasRoute<CharacterStudioRoute>() ||
                dest.hasRoute<ImageStudioRoute>() ||
                dest.hasRoute<VoiceAudioStudioRoute>() ||
                dest.hasRoute<VideoEditorRoute>() ||
                dest.hasRoute<ExportStudioRoute>()
            is SettingsRoute -> dest.hasRoute<SettingsRoute>()
            else -> false
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        navItems.forEach { item ->
                            val selected = isNavSelected(item)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                modifier = Modifier.testTag(item.tag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StudioGold,
                                    selectedTextColor = StudioGold,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = isNavSelected(item)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                modifier = Modifier.testTag(item.tag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StudioGold,
                                    selectedTextColor = StudioGold,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            strings = strings,
                            projects = allProjects,
                            providerConfigs = providerConfigs,
                            configuredProviders = configuredProviders,
                            onCreateStory = { navController.navigate(CreateStoryRoute()) },
                            onOpenProjects = { navigateTopLevel(ProjectsRoute) },
                            onOpenProjectInStoryStudio = { id ->
                                val target = id.ifBlank { null }
                                target?.let { viewModel.setActiveProject(it) }
                                navController.navigate(StoryStudioRoute(target))
                            },
                            onOpenCharacterStudio = { id ->
                                navController.navigate(CharacterStudioRoute(id ?: activeProjectId))
                            },
                            onOpenImageStudio = { id ->
                                navController.navigate(ImageStudioRoute(id ?: activeProjectId))
                            },
                            onOpenVoiceStudio = { id ->
                                navController.navigate(VoiceAudioStudioRoute(id ?: activeProjectId))
                            },
                            onOpenVideoEditor = { id ->
                                navController.navigate(VideoEditorRoute(id ?: activeProjectId))
                            },
                            onOpenExportStudio = { id ->
                                navController.navigate(ExportStudioRoute(id ?: activeProjectId))
                            },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) }
                        )
                    }

                    composable<ProjectsRoute> {
                        ProjectsScreen(
                            strings = strings,
                            projects = filteredProjects,
                            searchQuery = searchQuery,
                            sortOption = sortOption,
                            showArchived = showArchived,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onSortChange = viewModel::updateSortOption,
                            onShowArchivedChange = viewModel::setShowArchived,
                            onCreateProject = { title, genre ->
                                viewModel.createBlankProject(title, genre) { newId ->
                                    navController.navigate(StoryStudioRoute(newId))
                                }
                            },
                            onCreateStoryAi = { navController.navigate(CreateStoryRoute()) },
                            onOpenProject = { id ->
                                viewModel.setActiveProject(id)
                                navController.navigate(StoryStudioRoute(id))
                            },
                            onRenameProject = viewModel::renameProject,
                            onDuplicateProject = viewModel::duplicateProject,
                            onArchiveProject = viewModel::archiveProject,
                            onDeleteProject = viewModel::deleteProject
                        )
                    }

                    composable<CreateStoryRoute> { entry ->
                        val route = entry.toRoute<CreateStoryRoute>()
                        CreateStoryScreen(
                            strings = strings,
                            existingProjectId = route.projectId,
                            providerConfigs = providerConfigs,
                            configuredProviders = configuredProviders,
                            policySettings = providerPolicySettings,
                            generationState = generationState,
                            onGenerateStory = viewModel::startStoryGeneration,
                            onStoryGenerated = { generatedProjectId ->
                                viewModel.clearGenerationState()
                                navController.navigate(StoryStudioRoute(generatedProjectId)) {
                                    popUpTo<CreateStoryRoute> { inclusive = true }
                                }
                            },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<StoryStudioRoute> { entry ->
                        val route = entry.toRoute<StoryStudioRoute>()
                        val resolvedId = route.projectId ?: activeProjectId
                        val details = resolvedId?.let { id ->
                            val flow = remember(id) { viewModel.observeProject(id) }
                            val state by flow.collectAsStateWithLifecycle(initialValue = null)
                            state
                        }
                        StoryStudioScreen(
                            strings = strings,
                            projectDetails = details,
                            allProjects = allProjects,
                            regeneratingSceneId = regeneratingSceneId,
                            isAiTaskRunning = isAiTaskRunning,
                            onSelectProject = { id ->
                                viewModel.setActiveProject(id)
                                navController.navigate(StoryStudioRoute(id)) {
                                    popUpTo<StoryStudioRoute> { inclusive = true }
                                }
                            },
                            onCreateStory = { navController.navigate(CreateStoryRoute(resolvedId)) },
                            onNavigateModule = { tab -> navigateToModule(resolvedId, tab) },
                            onUpdateStory = viewModel::updateStory,
                            onSaveSnapshot = viewModel::saveStorySnapshot,
                            onRestoreVersion = viewModel::restoreStoryVersion,
                            onImproveStory = { pId, notes -> viewModel.improveProjectStory(pId, notes) },
                            onUpdateScene = viewModel::updateScene,
                            onToggleApproveScene = viewModel::toggleSceneApproved,
                            onAddScene = viewModel::addScene,
                            onDeleteScene = viewModel::deleteScene,
                            onMoveScene = viewModel::moveScene,
                            onRegenerateScene = viewModel::regenerateScene,
                            onEnhanceDialogue = { pId, sId -> viewModel.enhanceSceneDialogue(pId, sId) },
                            onGenerateAiImagePrompt = { pId, sId -> viewModel.generateAiImagePrompt(pId, sId) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<CharacterStudioRoute> { entry ->
                        val route = entry.toRoute<CharacterStudioRoute>()
                        val resolvedId = route.projectId ?: activeProjectId
                        val details = resolvedId?.let { id ->
                            val flow = remember(id) { viewModel.observeProject(id) }
                            val state by flow.collectAsStateWithLifecycle(initialValue = null)
                            state
                        }
                        CharacterStudioScreen(
                            strings = strings,
                            projectDetails = details,
                            allProjects = allProjects,
                            providerConfigs = providerConfigs,
                            imageProviderSettings = imageProviderSettings,
                            isAiTaskRunning = isAiTaskRunning,
                            onSelectProject = { id ->
                                viewModel.setActiveProject(id)
                                navController.navigate(CharacterStudioRoute(id)) {
                                    popUpTo<CharacterStudioRoute> { inclusive = true }
                                }
                            },
                            onCreateStory = { navController.navigate(CreateStoryRoute(resolvedId)) },
                            onNavigateModule = { tab -> navigateToModule(resolvedId, tab) },
                            onSaveCharacter = viewModel::saveCharacter,
                            onCreateCharacterWithAi = { pId, concept -> viewModel.generateAiCharacter(pId, concept) },
                            onDeleteCharacter = viewModel::deleteCharacter,
                            onGenerateCharacterReference = viewModel::enqueueCharacterReferenceGeneration,
                            onUploadCharacterReference = viewModel::uploadManualCharacterReference,
                            onSetPrimaryCharacterImage = viewModel::setPrimaryCharacterImage,
                            onDeleteCharacterImage = viewModel::deleteCharacterImage,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<ImageStudioRoute> { entry ->
                        val route = entry.toRoute<ImageStudioRoute>()
                        val resolvedId = route.projectId ?: activeProjectId
                        val details = resolvedId?.let { id ->
                            val flow = remember(id) { viewModel.observeProject(id) }
                            val state by flow.collectAsStateWithLifecycle(initialValue = null)
                            state
                        }
                        val projectJobs = resolvedId?.let { id ->
                            val jobsFlow = remember(id) { viewModel.observeProjectImageJobs(id) }
                            val jobs by jobsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                            jobs
                        } ?: emptyList()

                        ImageStudioScreen(
                            strings = strings,
                            projectDetails = details,
                            allProjects = allProjects,
                            imageProviderSettings = imageProviderSettings,
                            imageProviderCheck = imageProviderCheck,
                            isCheckingProvider = isCheckingImageProvider,
                            projectJobs = projectJobs,
                            onSelectProject = { id ->
                                viewModel.setActiveProject(id)
                                navController.navigate(ImageStudioRoute(id)) {
                                    popUpTo<ImageStudioRoute> { inclusive = true }
                                }
                            },
                            onCreateStory = { navController.navigate(CreateStoryRoute(resolvedId)) },
                            onNavigateModule = { tab -> navigateToModule(resolvedId, tab) },
                            onSelectImageProvider = { provider ->
                                viewModel.updateImageProviderSettings(activeProvider = provider)
                            },
                            onCheckProviderAvailability = viewModel::checkImageProviderAvailability,
                            onGenerateSceneImage = viewModel::enqueueSceneImageGeneration,
                            onUploadSceneImage = viewModel::uploadManualSceneImage,
                            onSelectCandidate = viewModel::selectSceneImageCandidate,
                            onToggleApproveImage = viewModel::toggleApproveSceneImage,
                            onDeleteSceneImage = viewModel::deleteSceneImage,
                            onCancelJob = viewModel::cancelImageJob,
                            onRetryJob = viewModel::retryImageJob,
                            onGenerateAiImagePrompt = { pId, sId -> viewModel.generateAiImagePrompt(pId, sId) },
                            onShowMessage = viewModel::showMessage,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<VoiceAudioStudioRoute> { entry ->
                        val route = entry.toRoute<VoiceAudioStudioRoute>()
                        val resolvedId = route.projectId ?: activeProjectId
                        val details = resolvedId?.let { id ->
                            val flow = remember(id) { viewModel.observeProject(id) }
                            val state by flow.collectAsStateWithLifecycle(initialValue = null)
                            state
                        }
                        VoiceAudioStudioScreen(
                            strings = strings,
                            projectDetails = details,
                            allProjects = allProjects,
                            policySettings = providerPolicySettings,
                            multiTtsSettings = multiTtsSettings,
                            naraSchemaInfo = naraSchemaInfo,
                            ttsEngineStatuses = ttsEngineStatuses,
                            isCheckingEngines = isCheckingTtsEngines,
                            isComparingVoices = isComparingVoices,
                            downloadingModelEngine = downloadingModelEngine,
                            ttsTestResult = ttsTestResult,
                            ttsGeneratingSceneId = ttsGeneratingSceneId,
                            playbackState = mixerPlaybackState,
                            builtInBgmPresets = viewModel.builtInBgmPresets,
                            builtInSfxPresets = viewModel.builtInSfxPresets,
                            onSelectProject = { id ->
                                viewModel.setActiveProject(id)
                                navController.navigate(VoiceAudioStudioRoute(id)) {
                                    popUpTo<VoiceAudioStudioRoute> { inclusive = true }
                                }
                            },
                            onCreateStory = { navController.navigate(CreateStoryRoute(resolvedId)) },
                            onNavigateModule = { tab -> navigateToModule(resolvedId, tab) },
                            onInspectAllEngines = viewModel::inspectAllTtsEngines,
                            onUpdateMultiTtsSettings = viewModel::updateMultiTtsSettings,
                            onImportF5ReferenceAudio = viewModel::importF5ReferenceAudio,
                            onDownloadLocalModelWeights = viewModel::downloadLocalTtsModelWeights,
                            onTestSingleTtsEngine = viewModel::testSingleTtsEngine,
                            onRunVoiceComparison = viewModel::runVoiceComparisonBenchmark,
                            onUpdateComparisonRating = viewModel::updateVoiceComparisonRating,
                            onGenerateMyanmarVoice = viewModel::generateMyanmarVoice,
                            onUploadManualSceneAudio = viewModel::uploadManualSceneAudio,
                            onUpdateSceneNarrationText = viewModel::updateScene,
                            onToggleApproveAudio = viewModel::toggleApproveSceneAudio,
                            onDeleteSceneAudio = viewModel::deleteSceneAudio,
                            onAddBuiltInBgm = viewModel::addBuiltInBgmTrack,
                            onUploadUserBgm = viewModel::uploadUserBgmTrack,
                            onUpdateAudioTrack = viewModel::updateAudioTrack,
                            onDeleteAudioTrack = viewModel::deleteAudioTrack,
                            onAddBuiltInSfx = viewModel::addBuiltInSfxToScene,
                            onUploadUserSfx = viewModel::uploadUserSfxToScene,
                            onUpdateSceneSfx = viewModel::updateSceneSfx,
                            onDeleteSceneSfx = viewModel::deleteSceneSfx,
                            onSynchronizeAudio = viewModel::synchronizeProjectAudio,
                            onPlaySingleClip = viewModel::playSingleAudioClip,
                            onPlayMixedScene = viewModel::playMixedScene,
                            onStopPlayback = viewModel::stopAudioPlayback,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<VideoEditorRoute> { entry ->
                        val route = entry.toRoute<VideoEditorRoute>()
                        val resolvedId = route.projectId ?: activeProjectId
                        val details = resolvedId?.let { id ->
                            val flow = remember(id) { viewModel.observeProject(id) }
                            val state by flow.collectAsStateWithLifecycle(initialValue = null)
                            state
                        }
                        VideoEditorScreen(
                            strings = strings,
                            projectDetails = details,
                            allProjects = allProjects,
                            playbackState = mixerPlaybackState,
                            onSelectProject = { id ->
                                viewModel.setActiveProject(id)
                                navController.navigate(VideoEditorRoute(id)) {
                                    popUpTo<VideoEditorRoute> { inclusive = true }
                                }
                            },
                            onCreateStory = { navController.navigate(CreateStoryRoute(resolvedId)) },
                            onNavigateModule = { tab -> navigateToModule(resolvedId, tab) },
                            onMoveScene = viewModel::moveScene,
                            onUpdateScene = viewModel::updateScene,
                            onUpdateTimelineConfig = viewModel::updateTimelineConfig,
                            onAutoGenerateSubtitles = viewModel::autoGenerateSubtitles,
                            onUpsertSubtitle = viewModel::upsertSubtitle,
                            onDeleteSubtitle = viewModel::deleteSubtitle,
                            onApplySubtitleStyleAll = viewModel::applySubtitleStyleToAll,
                            onPlayTimelinePreview = viewModel::playTimelinePreview,
                            onStopPlayback = viewModel::stopAudioPlayback,
                            onOpenExportStudio = { id ->
                                navController.navigate(ExportStudioRoute(id))
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<ExportStudioRoute> { entry ->
                        val route = entry.toRoute<ExportStudioRoute>()
                        val resolvedId = route.projectId ?: activeProjectId
                        val details = resolvedId?.let { id ->
                            val flow = remember(id) { viewModel.observeProject(id) }
                            val state by flow.collectAsStateWithLifecycle(initialValue = null)
                            state
                        }
                        val capabilities = remember { viewModel.inspectDeviceRenderCapabilities() }
                        ExportStudioScreen(
                            strings = strings,
                            projectDetails = details,
                            allProjects = allProjects,
                            deviceCapabilities = capabilities,
                            onSelectProject = { id ->
                                viewModel.setActiveProject(id)
                                navController.navigate(ExportStudioRoute(id)) {
                                    popUpTo<ExportStudioRoute> { inclusive = true }
                                }
                            },
                            onCreateStory = { navController.navigate(CreateStoryRoute(resolvedId)) },
                            onNavigateModule = { tab -> navigateToModule(resolvedId, tab) },
                            onStartRender = viewModel::startVideoRender,
                            onCancelRender = viewModel::cancelRenderJob,
                            onRetryRender = viewModel::retryRenderJob,
                            onSaveToGallery = viewModel::saveRenderedVideoToGallery,
                            onExportToSafUri = viewModel::exportRenderedVideoToSafUri,
                            onDeleteRenderedVideo = viewModel::deleteRenderedVideo,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            strings = strings,
                            currentLanguage = uiLanguage,
                            providerConfigs = providerConfigs,
                            configuredProviders = configuredProviders,
                            keyValidationMap = keyValidationMap,
                            imageProviderSettings = imageProviderSettings,
                            policySettings = providerPolicySettings,
                            usageSnapshot = usageSnapshot,
                            multiTtsSettings = multiTtsSettings,
                            cloudflareCatalog = cloudflareCatalog,
                            isRefreshingCloudflareCatalog = isRefreshingCloudflareCatalog,
                            cloudflareCatalogNote = cloudflareCatalogNote,
                            naraSchemaInfo = naraSchemaInfo,
                            isCheckingNaraSchema = isCheckingNaraSchema,
                            getMaskedKeyPreview = viewModel::getMaskedKeyPreview,
                            onSetLanguage = viewModel::setUiLanguage,
                            onSetPrimaryProvider = viewModel::setPrimaryProvider,
                            onUpdateModel = viewModel::updateProviderModel,
                            onSaveApiKey = viewModel::saveApiKey,
                            onDeleteApiKey = viewModel::deleteApiKey,
                            onTestConnection = viewModel::testProviderConnection,
                            onUpdatePolicySettings = viewModel::updateProviderPolicySettings,
                            onRefreshCloudflareCatalog = viewModel::refreshCloudflareCatalog,
                            onUpdateImageProviderSettings = viewModel::updateImageProviderSettings,
                            onUpdateMultiTtsSettings = viewModel::updateMultiTtsSettings,
                            onInspectNaraSchema = viewModel::inspectNaraTtsSchema,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
