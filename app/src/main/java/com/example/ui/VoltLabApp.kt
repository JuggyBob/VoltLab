package com.example.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ai.data.AiConversationRepository
import com.example.ai.data.AiPreferencesRepository
import com.example.ai.model.AiSettings
import com.example.ai.security.AiKeyVault
import com.example.ai.tools.EditorViewModelWorkbenchGateway
import com.example.ai.ui.VoltLabAiViewModel
import com.example.catalog.GuidedLearningCatalog
import com.example.catalog.TroubleshootingCatalog
import com.example.ai.lab.CustomLabGenerator
import com.example.data.BomChecklistRepository
import com.example.data.CustomLabRepository
import com.example.data.PreferencesRepository
import com.example.data.ProjectRepository
import com.example.data.ReviewRepository
import com.example.data.SubcircuitLibraryRepository
import com.example.data.VoltLabDatabase
import com.example.editor.EditorViewModel
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.AccentPresets
import com.example.model.AppLanguage
import com.example.model.CustomLabRecord
import com.example.model.EditorPreferences
import com.example.model.UnitFormatter
import com.example.ui.screens.CustomLabBenchScreen
import com.example.ui.screens.CustomLabStudyScreen
import com.example.ui.screens.CustomLabsHubScreen
import com.example.ui.screens.SavedCustomLabsScreen
import com.example.ui.screens.DemosScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.GuidedCurriculumScreen
import com.example.ui.screens.GuidedLessonScreen
import com.example.ui.screens.LearnScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.QuickDrillScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsSubRoute
import com.example.physics.PhysicsProgressRepository
import com.example.physics.PhysicsProgressState
import com.example.physics.PhysicsRepository
import com.example.ui.screens.TroubleshootingChallengeScreen
import com.example.ui.screens.TroubleshootingScreen
import com.example.ui.screens.physics.PhysicsHubScreen
import com.example.ui.screens.physics.PhysicsLessonScreen
import com.example.ui.screens.physics.PhysicsModuleScreen
import com.example.BuildConfig
import com.example.sharing.CircuitShareCodec
import com.example.ui.components.IncomingShareImportDialog
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.theme.VoltLabTheme
import com.example.ui.theme.VoltLabThemeTokens
import com.example.update.ApkUpdateInstaller
import com.example.update.AvailableAppUpdate
import com.example.update.GitHubUpdateChecker
import com.example.update.UpdateCheckResult
import com.example.update.UpdateDownloadError
import com.example.update.UpdateDownloadState
import com.example.update.VoltLabLinks
import com.example.update.VoltLabUpdateDialog
import com.example.update.openExternalUrlSafely
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID

@Serializable object ProjectsRoute
@Serializable object LearnRoute
@Serializable object DemosRoute
@Serializable object LibraryRoute
@Serializable object SettingsRoute
@Serializable data class EditorRoute(val projectId: String, val isDemo: Boolean = false)
@Serializable object GuidedCurriculumRoute
@Serializable data class GuidedLessonRoute(val lessonId: String)
@Serializable object TroubleshootRoute
@Serializable data class TroubleChallengeRoute(val challengeId: String)
@Serializable object CustomLabsHubRoute
@Serializable object SavedCustomLabsRoute
@Serializable data class CustomLabStudyRoute(val labId: String)
@Serializable data class CustomLabBenchRoute(val labId: String)
@Serializable object QuickDrillRoute
@Serializable object PhysicsHubRoute
@Serializable data class PhysicsModuleRoute(val moduleNumber: Int)
@Serializable data class PhysicsLessonRoute(val lessonId: String)

private data class TopTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val route: Any,
  val tag: String,
)

@Composable
fun VoltLabApp(
  incomingShareUri: String? = null,
  onConsumeIncomingShareUri: () -> Unit = {},
) {
  val context = LocalContext.current.applicationContext
  val database = remember { VoltLabDatabase.getInstance(context) }
  val projectRepository = remember { ProjectRepository(database.projectDao()) }
  val customLabRepository = remember { CustomLabRepository(database.customLabDao()) }
  val bomChecklistRepository = remember { BomChecklistRepository(database.bomChecklistDao()) }
  val subcircuitLibraryRepository = remember { SubcircuitLibraryRepository(database.savedSubcircuitDao()) }
  val reviewRepository = remember { ReviewRepository(database.reviewCardDao(), context) }
  val customLabGenerator = remember { CustomLabGenerator() }
  val preferencesRepository = remember { PreferencesRepository(context) }
  val aiPreferencesRepository = remember { AiPreferencesRepository(context) }
  val aiKeyVault = remember { AiKeyVault.getInstance(context) }
  val aiConversationRepository = remember { AiConversationRepository(context) }
  val physicsProgressRepository = remember { PhysicsProgressRepository(context) }

  LaunchedEffect(Unit) {
    projectRepository.seedInitialProjectsIfEmpty()
  }

  val loadedPrefs by preferencesRepository.preferencesOrNull.collectAsStateWithLifecycle(initialValue = null)
  val aiSettings by aiPreferencesRepository.aiSettings.collectAsStateWithLifecycle(initialValue = AiSettings())
  val prefs = loadedPrefs ?: EditorPreferences()
  val preset = AccentPresets.findById(prefs.accentPresetId)
  val accentColor = prefs.customAccentHex?.let { Color(it) } ?: Color(preset.primaryHex)
  val activeLanguage =
    remember(prefs.languageCode) {
      AppLanguage.fromCode(prefs.languageCode) ?: AppLanguage.fromSystemLocale()
    }
  val catalogBundle =
    remember(activeLanguage) {
      UnitFormatter.activeLocale = activeLanguage.locale
      LocalizationManager.loadBundle(context, activeLanguage)
    }

  CompositionLocalProvider(
    LocalAppLanguage provides activeLanguage,
    LocalStrings provides catalogBundle.ui,
    LocalLocalizedCatalog provides catalogBundle,
  ) {
    VoltLabTheme(
      themeMode = prefs.themeMode,
      accentColor = accentColor,
      secondaryAccent = Color(preset.tertiaryHex),
      fontFamilyId = prefs.fontFamilyId,
      fontScalePreset = prefs.fontScalePreset,
      uiDensity = prefs.uiDensity,
      animationsEnabled = prefs.animationsEnabled,
      isCjk = activeLanguage.isCjk,
    ) {
      val scope = rememberCoroutineScope()
      val tokens = VoltLabThemeTokens.current
      val strings = LocalStrings.current

      var replayingOnboarding by remember { mutableStateOf(false) }
      var pendingSettingsSubRouteName by rememberSaveable { mutableStateOf<String?>(null) }
      val pendingSettingsSubRoute =
        pendingSettingsSubRouteName?.let { name -> SettingsSubRoute.entries.firstOrNull { it.name == name } }
      var pendingShareDialog by remember { mutableStateOf<Pair<com.example.model.CircuitProject?, String?>?>(null) }
      var lastConsumedShareUri by rememberSaveable { mutableStateOf<String?>(null) }

      LaunchedEffect(incomingShareUri) {
        if (!incomingShareUri.isNullOrBlank() && incomingShareUri != lastConsumedShareUri) {
          lastConsumedShareUri = incomingShareUri
          val decoded = withContext(Dispatchers.Default) { CircuitShareCodec.decodeShareLink(incomingShareUri) }
          pendingShareDialog =
            decoded.fold(
              onSuccess = { proj -> proj to null },
              onFailure = { null to strings["share_import_invalid"] },
            )
          onConsumeIncomingShareUri()
        } else if (!incomingShareUri.isNullOrBlank()) {
          onConsumeIncomingShareUri()
        }
      }

      val updateChecker = remember { GitHubUpdateChecker() }
      var autoCheckAttempted by rememberSaveable { mutableStateOf(false) }
      var isCheckingForUpdate by remember { mutableStateOf(false) }
      var lastUpdateCheckResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
      var activePromptUpdate by remember { mutableStateOf<AvailableAppUpdate?>(null) }
      var downloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
      var pendingApkPath by rememberSaveable { mutableStateOf<String?>(null) }
      var downloadJob by remember { mutableStateOf<Job?>(null) }

      fun resolvePendingApkFile(): File? {
        val fromState =
          when (val current = downloadState) {
            is UpdateDownloadState.NeedsInstallPermission -> current.apkFile
            is UpdateDownloadState.ReadyToInstall -> current.apkFile
            else -> null
          }
        return fromState?.takeIf { it.exists() }
          ?: pendingApkPath?.let { File(it) }?.takeIf { it.exists() }
      }

      val installPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
          val pendingFile = resolvePendingApkFile()
          if (pendingFile != null && ApkUpdateInstaller.canInstallPackages(context)) {
            if (ApkUpdateInstaller.launchApkInstaller(context, pendingFile)) {
              downloadState = UpdateDownloadState.ReadyToInstall(pendingFile)
            } else {
              pendingApkPath = null
              downloadState = UpdateDownloadState.Failed(UpdateDownloadError.INSTALL_LAUNCH_FAILED)
            }
          }
        }

      fun triggerUpdateCheck(isManual: Boolean) {
        if (isCheckingForUpdate) return
        isCheckingForUpdate = true
        scope.launch {
          try {
            val result = updateChecker.checkForUpdates(BuildConfig.VERSION_NAME)
            if (isManual || result is UpdateCheckResult.UpdateAvailable) {
              lastUpdateCheckResult = result
            }
            if (result is UpdateCheckResult.UpdateAvailable) {
              val isSuppressed = result.update.normalizedVersion in prefs.suppressedUpdateVersions
              if (isManual || !isSuppressed) {
                activePromptUpdate = result.update
                downloadState = UpdateDownloadState.Idle
                pendingApkPath = null
              }
            }
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            if (isManual) {
              lastUpdateCheckResult = UpdateCheckResult.NetworkError("Request failed")
            }
          } finally {
            isCheckingForUpdate = false
          }
        }
      }

      LaunchedEffect(loadedPrefs?.hasCompletedOnboarding, loadedPrefs?.autoCheckUpdatesEnabled) {
        val loaded = loadedPrefs ?: return@LaunchedEffect
        if (!autoCheckAttempted && loaded.hasCompletedOnboarding && loaded.autoCheckUpdatesEnabled) {
          autoCheckAttempted = true
          triggerUpdateCheck(isManual = false)
        }
      }

      val navController = rememberNavController()
      val backStack by navController.currentBackStackEntryAsState()
      val currentDest = backStack?.destination
      val isInFullCanvas =
        currentDest?.hasRoute<EditorRoute>() == true ||
          currentDest?.hasRoute<GuidedLessonRoute>() == true ||
          currentDest?.hasRoute<TroubleChallengeRoute>() == true ||
          currentDest?.hasRoute<CustomLabStudyRoute>() == true ||
          currentDest?.hasRoute<CustomLabBenchRoute>() == true ||
          currentDest?.hasRoute<PhysicsLessonRoute>() == true

      when {
        loadedPrefs == null -> {
          Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        }
        !prefs.hasCompletedOnboarding -> {
          OnboardingScreen(
            preferences = prefs,
            onSelectTheme = { mode -> scope.launch { preferencesRepository.updateThemeMode(mode) } },
            onSelectAccentPreset = { id -> scope.launch { preferencesRepository.selectAccentPreset(id) } },
            onSelectFontFamily = { fontId -> scope.launch { preferencesRepository.updatePreferences { it.copy(fontFamilyId = fontId) } } },
            onCompleteOnboarding = { scope.launch { preferencesRepository.setOnboardingCompleted(true) } },
          )
        }
        else -> {

      val tabs =
        listOf(
          TopTab(strings["nav_projects"], Icons.Rounded.FolderOpen, Icons.Outlined.Folder, ProjectsRoute, "tab_projects"),
          TopTab(strings["nav_learn"], Icons.Rounded.School, Icons.Outlined.School, LearnRoute, "tab_learn"),
          TopTab(strings["nav_demos"], Icons.Rounded.Science, Icons.Outlined.Science, DemosRoute, "tab_demos"),
          TopTab(strings["nav_library"], Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, LibraryRoute, "tab_library"),
          TopTab(strings["nav_settings"], Icons.Rounded.Settings, Icons.Outlined.Settings, SettingsRoute, "tab_settings"),
        )

    fun navigateTopTab(route: Any) {
      navController.navigate(route) {
        popUpTo(ProjectsRoute) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }

    val transitionDuration = if (prefs.animationsEnabled) 180 else 0

    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
      val useRail = maxWidth >= 700.dp

      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (isInFullCanvas) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
        bottomBar = {
          if (!isInFullCanvas && !useRail) {
            Column(modifier = Modifier.fillMaxWidth()) {
              HorizontalDivider(thickness = 1.dp, color = tokens.borderSubtle)
              NavigationBar(
                containerColor = tokens.surfaceCard,
                tonalElevation = 0.dp,
              ) {
                val navColors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = tokens.accentSoftFill,
                    unselectedIconColor = tokens.textSecondary,
                    unselectedTextColor = tokens.textSecondary,
                  )
                tabs.forEach { tab ->
                  val selected =
                    when (tab.route) {
                      is ProjectsRoute -> currentDest?.hasRoute<ProjectsRoute>() == true
                      is LearnRoute ->
                        currentDest?.hasRoute<LearnRoute>() == true ||
                          currentDest?.hasRoute<GuidedCurriculumRoute>() == true ||
                          currentDest?.hasRoute<TroubleshootRoute>() == true ||
                          currentDest?.hasRoute<CustomLabsHubRoute>() == true ||
                          currentDest?.hasRoute<SavedCustomLabsRoute>() == true ||
                          currentDest?.hasRoute<PhysicsHubRoute>() == true ||
                          currentDest?.hasRoute<PhysicsModuleRoute>() == true
                      is DemosRoute -> currentDest?.hasRoute<DemosRoute>() == true
                      is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                      else -> currentDest?.hasRoute<SettingsRoute>() == true
                    }
                  NavigationBarItem(
                    selected = selected,
                    onClick = { navigateTopTab(tab.route) },
                    icon = {
                      AnimatedNavTabIcon(
                        tab = tab,
                        selected = selected,
                        animationsEnabled = tokens.animationsEnabled,
                      )
                    },
                    label = {
                      Text(
                        text = tab.label,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                    colors = navColors,
                    modifier = Modifier.testTag(tab.tag),
                  )
                }
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (!isInFullCanvas && useRail) {
            Row(modifier = Modifier.fillMaxHeight()) {
              NavigationRail(
                containerColor = tokens.surfaceCard,
                modifier = Modifier.padding(top = 8.dp),
              ) {
                val railColors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = tokens.accentSoftFill,
                    unselectedIconColor = tokens.textSecondary,
                    unselectedTextColor = tokens.textSecondary,
                  )
                tabs.forEach { tab ->
                  val selected =
                    when (tab.route) {
                      is ProjectsRoute -> currentDest?.hasRoute<ProjectsRoute>() == true
                      is LearnRoute ->
                        currentDest?.hasRoute<LearnRoute>() == true ||
                          currentDest?.hasRoute<GuidedCurriculumRoute>() == true ||
                          currentDest?.hasRoute<TroubleshootRoute>() == true ||
                          currentDest?.hasRoute<CustomLabsHubRoute>() == true ||
                          currentDest?.hasRoute<SavedCustomLabsRoute>() == true ||
                          currentDest?.hasRoute<PhysicsHubRoute>() == true ||
                          currentDest?.hasRoute<PhysicsModuleRoute>() == true
                      is DemosRoute -> currentDest?.hasRoute<DemosRoute>() == true
                      is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                      else -> currentDest?.hasRoute<SettingsRoute>() == true
                    }
                  NavigationRailItem(
                    selected = selected,
                    onClick = { navigateTopTab(tab.route) },
                    icon = {
                      AnimatedNavTabIcon(
                        tab = tab,
                        selected = selected,
                        animationsEnabled = tokens.animationsEnabled,
                      )
                    },
                    label = {
                      Text(
                        text = tab.label,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                    colors = railColors,
                    modifier = Modifier.testTag(tab.tag),
                  )
                }
              }
              VerticalDivider(thickness = 1.dp, color = tokens.borderSubtle)
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            NavHost(
              navController = navController,
              startDestination = ProjectsRoute,
              enterTransition = { fadeIn(tween(transitionDuration)) },
              exitTransition = { fadeOut(tween((transitionDuration * 0.78f).toInt())) },
              popEnterTransition = { fadeIn(tween(transitionDuration)) },
              popExitTransition = { fadeOut(tween((transitionDuration * 0.78f).toInt())) },
              modifier = Modifier.fillMaxSize(),
            ) {
              composable<ProjectsRoute> {
                ProjectsScreen(
                  projectRepository = projectRepository,
                  preferencesRepository = preferencesRepository,
                  preferences = prefs,
                  onOpenProject = { id -> navController.navigate(EditorRoute(projectId = id, isDemo = false)) },
                  aiSettings = aiSettings,
                  aiKeyVault = aiKeyVault,
                  onOpenAiSettings = {
                    pendingSettingsSubRouteName = SettingsSubRoute.AI_TOOLS.name
                    navigateTopTab(SettingsRoute)
                  },
                )
              }
              composable<LearnRoute> {
                val reviewCards by reviewRepository.allCards.collectAsStateWithLifecycle(initialValue = emptyList())
                val physicsProgress by physicsProgressRepository.progress.collectAsStateWithLifecycle(
                  initialValue = PhysicsProgressState(),
                )
                val physicsIndex = remember(activeLanguage) { PhysicsRepository.loadIndex(context, activeLanguage) }
                val physicsCompleted = remember(physicsProgress, physicsIndex) {
                  physicsIndex.lessons.count { physicsProgress.isCompleted(it.id) }
                }
                val dueCount = remember(reviewCards) {
                  val now = System.currentTimeMillis()
                  reviewCards.count { it.dueAtMillis <= now }
                }
                LearnScreen(
                  preferences = prefs,
                  preferencesRepository = preferencesRepository,
                  customLabRepository = customLabRepository,
                  onOpenLesson = { lessonId -> navController.navigate(GuidedLessonRoute(lessonId)) },
                  onOpenCurriculum = { navController.navigate(GuidedCurriculumRoute) },
                  onOpenCustomLabs = { navController.navigate(CustomLabsHubRoute) },
                  onOpenSavedCustomLabs = { navController.navigate(SavedCustomLabsRoute) },
                  onOpenCustomLabBench = { labId -> navController.navigate(CustomLabBenchRoute(labId)) },
                  onOpenTroubleshoot = { navController.navigate(TroubleshootRoute) },
                  onOpenQuickDrills = { navController.navigate(QuickDrillRoute) },
                  dueDrillCount = dueCount,
                  onOpenPhysics = { navController.navigate(PhysicsHubRoute) },
                  physicsCompletedCount = physicsCompleted,
                  physicsTotalCount = physicsIndex.lessons.size.coerceAtLeast(100),
                  physicsModuleCount = physicsIndex.modules.size.coerceAtLeast(10),
                  onOpenBlueprintAsProject = { bp ->
                    scope.launch {
                      val created = projectRepository.createProjectFromBlueprint(bp)
                      withContext(Dispatchers.Main) {
                        navController.navigate(EditorRoute(projectId = created.id, isDemo = false))
                      }
                    }
                  },
                )
              }
              val pushDur = if (prefs.animationsEnabled) 220 else 0
              val popDur = if (prefs.animationsEnabled) 190 else 0
              val fadeDur = if (prefs.animationsEnabled) 180 else 0
              val slideEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
                slideInHorizontally(tween(pushDur)) { it / 6 } + fadeIn(tween(fadeDur))
              }
              val slideExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
                slideOutHorizontally(tween(popDur)) { -it / 10 } + fadeOut(tween((fadeDur * 0.8f).toInt()))
              }
              val slidePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
                slideInHorizontally(tween(popDur)) { -it / 10 } + fadeIn(tween(fadeDur))
              }
              val slidePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
                slideOutHorizontally(tween(popDur)) { it / 5 } + fadeOut(tween((fadeDur * 0.8f).toInt()))
              }

              composable<GuidedCurriculumRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) {
                GuidedCurriculumScreen(
                  preferences = prefs,
                  preferencesRepository = preferencesRepository,
                  onOpenLesson = { lessonId -> navController.navigate(GuidedLessonRoute(lessonId)) },
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<CustomLabsHubRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) {
                CustomLabsHubScreen(
                  customLabRepository = customLabRepository,
                  customLabGenerator = customLabGenerator,
                  aiSettings = aiSettings,
                  aiKeyVault = aiKeyVault,
                  selectedDifficultyName = prefs.customLabDifficulty,
                  selectedKnowledgeName = prefs.customLabKnowledgeLevel,
                  onUpdateDefaults = { diff, know ->
                    scope.launch {
                      preferencesRepository.updatePreferences {
                        it.copy(
                          customLabDifficulty = diff.name,
                          customLabKnowledgeLevel = know.name,
                        )
                      }
                    }
                  },
                  onOpenStudy = { labId -> navController.navigate(CustomLabStudyRoute(labId)) },
                  onOpenSavedLabs = { navController.navigate(SavedCustomLabsRoute) },
                  onOpenAiSettings = {
                    pendingSettingsSubRouteName = SettingsSubRoute.AI_TOOLS.name
                    navigateTopTab(SettingsRoute)
                  },
                  onNavigateBack = {
                    val poppedToLearn = navController.popBackStack<LearnRoute>(inclusive = false)
                    if (!poppedToLearn) {
                      navController.navigate(LearnRoute) {
                        popUpTo<ProjectsRoute> { saveState = true }
                        launchSingleTop = true
                      }
                    }
                  },
                )
              }
              composable<SavedCustomLabsRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) {
                SavedCustomLabsScreen(
                  customLabRepository = customLabRepository,
                  onOpenStudy = { labId -> navController.navigate(CustomLabStudyRoute(labId)) },
                  onOpenBench = { labId -> navController.navigate(CustomLabBenchRoute(labId)) },
                  onCreateNew = {
                    navController.navigate(CustomLabsHubRoute) {
                      launchSingleTop = true
                    }
                  },
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<DemosRoute> {
                DemosScreen(
                  onOpenDemo = { demo -> navController.navigate(EditorRoute(projectId = demo.id, isDemo = true)) },
                )
              }
              composable<LibraryRoute> {
                val savedSubs by subcircuitLibraryRepository.allSubcircuits.collectAsStateWithLifecycle(initialValue = emptyList())
                LibraryScreen(
                  visualizationMode = prefs.defaultVisualization,
                  preferences = prefs,
                  savedSubcircuits = savedSubs,
                  onToggleFavorite = { typeId -> scope.launch { preferencesRepository.toggleFavoriteComponent(typeId) } },
                  onSaveCustomComponent = { def -> scope.launch { preferencesRepository.saveCustomComponent(def) } },
                  onDeleteCustomComponent = { id -> scope.launch { preferencesRepository.deleteCustomComponent(id) } },
                  onToggleSubcircuitFavorite = { id, cur -> scope.launch { subcircuitLibraryRepository.toggleFavorite(id, cur) } },
                  onUpdateSubcircuitMetadata = { id, n, c, t, d ->
                    scope.launch { subcircuitLibraryRepository.updateMetadata(id, n, c, t, d) }
                  },
                  onDeleteSubcircuit = { id -> scope.launch { subcircuitLibraryRepository.deleteSubcircuit(id) } },
                )
              }
              composable<SettingsRoute> {
                SettingsScreen(
                  preferences = prefs,
                  preferencesRepository = preferencesRepository,
                  projectRepository = projectRepository,
                  onReplayOnboarding = { replayingOnboarding = true },
                  isCheckingForUpdate = isCheckingForUpdate,
                  lastUpdateCheckResult = lastUpdateCheckResult,
                  onCheckForUpdates = { triggerUpdateCheck(isManual = true) },
                  aiSettings = aiSettings,
                  aiKeyVault = aiKeyVault,
                  aiPreferencesRepository = aiPreferencesRepository,
                  initialSubRoute = pendingSettingsSubRoute,
                  onConsumeInitialSubRoute = { pendingSettingsSubRouteName = null },
                )
              }
              composable<EditorRoute>(
                enterTransition = {
                  slideInHorizontally(tween(if (prefs.animationsEnabled) 240 else 0)) { it / 6 } +
                    fadeIn(tween(if (prefs.animationsEnabled) 200 else 0))
                },
                exitTransition = {
                  slideOutHorizontally(tween(if (prefs.animationsEnabled) 200 else 0)) { it / 6 } +
                    fadeOut(tween(if (prefs.animationsEnabled) 160 else 0))
                },
                popEnterTransition = {
                  fadeIn(tween(transitionDuration))
                },
                popExitTransition = {
                  slideOutHorizontally(tween(if (prefs.animationsEnabled) 220 else 0)) { it / 5 } +
                    fadeOut(tween(if (prefs.animationsEnabled) 160 else 0))
                },
              ) { entry ->
                val route = entry.toRoute<EditorRoute>()
                val vm: EditorViewModel =
                  viewModel(
                    factory =
                      object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                          return EditorViewModel(projectRepository, preferencesRepository) as T
                        }
                      }
                  )
                val aiVm: VoltLabAiViewModel =
                  viewModel(
                    key = "voltlab_ai_${route.projectId}",
                    factory =
                      object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                          return VoltLabAiViewModel(
                            keyVault = aiKeyVault,
                            aiPreferencesRepository = aiPreferencesRepository,
                            conversationRepository = aiConversationRepository,
                            gateway = EditorViewModelWorkbenchGateway(vm),
                          ) as T
                        }
                      }
                  )
                LaunchedEffect(catalogBundle) {
                  vm.updateLocalization(catalogBundle)
                }
                LaunchedEffect(route.projectId, route.isDemo) {
                  vm.updateLocalization(catalogBundle)
                  vm.loadProject(route.projectId, route.isDemo)
                }
                EditorScreen(
                  viewModel = vm,
                  preferences = prefs,
                  onNavigateBack = {
                    vm.saveNow()
                    navController.popBackStack()
                  },
                  aiViewModel = aiVm,
                  aiSettings = aiSettings,
                  onOpenAiSettings = {
                    pendingSettingsSubRouteName = SettingsSubRoute.AI_TOOLS.name
                    navigateTopTab(SettingsRoute)
                  },
                  bomChecklistRepository = bomChecklistRepository,
                  subcircuitLibraryRepository = subcircuitLibraryRepository,
                )
              }
              composable<GuidedLessonRoute>(
                enterTransition = {
                  slideInHorizontally(tween(if (prefs.animationsEnabled) 220 else 0)) { it / 6 } +
                    fadeIn(tween(transitionDuration))
                },
                popExitTransition = {
                  slideOutHorizontally(tween(if (prefs.animationsEnabled) 200 else 0)) { it / 5 } +
                    fadeOut(tween((transitionDuration * 0.85f).toInt()))
                },
              ) { entry ->
                val route = entry.toRoute<GuidedLessonRoute>()
                val lesson = remember(route.lessonId) { GuidedLearningCatalog.findLesson(route.lessonId) }
                if (lesson == null) {
                  BackHandler { navController.popBackStack() }
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VoltLabEmptyState(
                      icon = Icons.Rounded.ErrorOutline,
                      title = strings["nav_item_not_found_title"],
                      subtitle = strings["nav_item_not_found_sub"],
                      action = {
                        Button(onClick = { navController.popBackStack() }) {
                          Text(strings["common_back"])
                        }
                      },
                    )
                  }
                } else {
                  val vm: EditorViewModel =
                    viewModel(
                      factory =
                        object : ViewModelProvider.Factory {
                          @Suppress("UNCHECKED_CAST")
                          override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return EditorViewModel(projectRepository, preferencesRepository) as T
                          }
                        }
                    )
                  LaunchedEffect(catalogBundle) {
                    vm.updateLocalization(catalogBundle)
                  }
                  GuidedLessonScreen(
                    lesson = lesson,
                    viewModel = vm,
                    preferences = prefs,
                    preferencesRepository = preferencesRepository,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenNextLesson = { nextId ->
                      navController.navigate(GuidedLessonRoute(nextId)) {
                        popUpTo<GuidedLessonRoute> { inclusive = true }
                      }
                    },
                  )
                }
              }
              composable<TroubleshootRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) {
                TroubleshootingScreen(
                  preferences = prefs,
                  onOpenChallenge = { cid -> navController.navigate(TroubleChallengeRoute(cid)) },
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<TroubleChallengeRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) { entry ->
                val route = entry.toRoute<TroubleChallengeRoute>()
                val challenge = remember(route.challengeId) { TroubleshootingCatalog.find(route.challengeId) }
                if (challenge == null) {
                  BackHandler { navController.popBackStack() }
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VoltLabEmptyState(
                      icon = Icons.Rounded.ErrorOutline,
                      title = strings["nav_item_not_found_title"],
                      subtitle = strings["nav_item_not_found_sub"],
                      action = {
                        Button(onClick = { navController.popBackStack() }) {
                          Text(strings["common_back"])
                        }
                      },
                    )
                  }
                } else {
                  val vm: EditorViewModel =
                    viewModel(
                      factory =
                        object : ViewModelProvider.Factory {
                          @Suppress("UNCHECKED_CAST")
                          override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return EditorViewModel(projectRepository, preferencesRepository) as T
                          }
                        }
                    )
                  LaunchedEffect(catalogBundle) {
                    vm.updateLocalization(catalogBundle)
                  }
                  TroubleshootingChallengeScreen(
                    challenge = challenge,
                    viewModel = vm,
                    preferences = prefs,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenNextChallenge = { nextId ->
                      navController.navigate(TroubleChallengeRoute(nextId)) {
                        popUpTo<TroubleChallengeRoute> { inclusive = true }
                      }
                    },
                    reviewRepository = reviewRepository,
                    onOpenQuickDrills = { navController.navigate(QuickDrillRoute) },
                  )
                }
              }
              composable<CustomLabStudyRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) { entry ->
                val route = entry.toRoute<CustomLabStudyRoute>()
                val labs by customLabRepository.allLabs.collectAsStateWithLifecycle(initialValue = null)
                val record = labs?.firstOrNull { it.spec.id == route.labId }
                if (labs == null) {
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {}
                } else if (record == null) {
                  BackHandler { navController.popBackStack() }
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VoltLabEmptyState(
                      icon = Icons.Rounded.ErrorOutline,
                      title = strings["nav_item_not_found_title"],
                      subtitle = strings["nav_item_not_found_sub"],
                      action = {
                        Button(onClick = { navController.popBackStack() }) {
                          Text(strings["common_back"])
                        }
                      },
                    )
                  }
                } else {
                  CustomLabStudyScreen(
                    record = record,
                    onMarkStudying = {
                      scope.launch { customLabRepository.markStudying(record.spec.id) }
                    },
                    onStartPracticalLab = {
                      navController.navigate(CustomLabBenchRoute(record.spec.id)) {
                        popUpTo<CustomLabStudyRoute> { inclusive = true }
                      }
                    },
                    onNavigateBack = { navController.popBackStack() },
                  )
                }
              }
              composable<CustomLabBenchRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) { entry ->
                val route = entry.toRoute<CustomLabBenchRoute>()
                val labs by customLabRepository.allLabs.collectAsStateWithLifecycle(initialValue = null)
                val record = labs?.firstOrNull { it.spec.id == route.labId }
                if (labs == null) {
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {}
                } else if (record == null) {
                  BackHandler { navController.popBackStack() }
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VoltLabEmptyState(
                      icon = Icons.Rounded.ErrorOutline,
                      title = strings["nav_item_not_found_title"],
                      subtitle = strings["nav_item_not_found_sub"],
                      action = {
                        Button(onClick = { navController.popBackStack() }) {
                          Text(strings["common_back"])
                        }
                      },
                    )
                  }
                } else {
                  val vm: EditorViewModel =
                    viewModel(
                      factory =
                        object : ViewModelProvider.Factory {
                          @Suppress("UNCHECKED_CAST")
                          override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return EditorViewModel(projectRepository, preferencesRepository) as T
                          }
                        }
                    )
                  val aiVm: VoltLabAiViewModel =
                    viewModel(
                      key = "voltlab_ai_custom_lab_${route.labId}",
                      factory =
                        object : ViewModelProvider.Factory {
                          @Suppress("UNCHECKED_CAST")
                          override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return VoltLabAiViewModel(
                              keyVault = aiKeyVault,
                              aiPreferencesRepository = aiPreferencesRepository,
                              conversationRepository = aiConversationRepository,
                              gateway = EditorViewModelWorkbenchGateway(vm),
                            ) as T
                          }
                        }
                    )
                  LaunchedEffect(catalogBundle) {
                    vm.updateLocalization(catalogBundle)
                  }
                  CustomLabBenchScreen(
                    record = record,
                    viewModel = vm,
                    aiViewModel = aiVm,
                    aiSettings = aiSettings,
                    customLabRepository = customLabRepository,
                    preferences = prefs,
                    onOpenStudy = { navController.navigate(CustomLabStudyRoute(route.labId)) },
                    onOpenAiSettings = {
                      pendingSettingsSubRouteName = SettingsSubRoute.AI_TOOLS.name
                      navigateTopTab(SettingsRoute)
                    },
                    onNavigateBack = { navController.popBackStack() },
                    reviewRepository = reviewRepository,
                    onOpenQuickDrills = { navController.navigate(QuickDrillRoute) },
                  )
                }
              }
              composable<QuickDrillRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) {
                val labs by customLabRepository.allLabs.collectAsStateWithLifecycle(initialValue = emptyList())
                val learningProgress by preferencesRepository.learningProgress.collectAsStateWithLifecycle(
                  initialValue = com.example.model.LearningProgress(),
                )
                QuickDrillScreen(
                  reviewRepository = reviewRepository,
                  preferences = prefs,
                  customLabs = labs,
                  onBack = { navController.popBackStack() },
                  completedLessonIds = learningProgress.completedLessonIds,
                )
              }
              composable<PhysicsHubRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) {
                PhysicsHubScreen(
                  progressRepository = physicsProgressRepository,
                  onOpenModule = { modNum -> navController.navigate(PhysicsModuleRoute(modNum)) },
                  onOpenLesson = { lessonId -> navController.navigate(PhysicsLessonRoute(lessonId)) },
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<PhysicsModuleRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) { entry ->
                val route = entry.toRoute<PhysicsModuleRoute>()
                PhysicsModuleScreen(
                  moduleNumber = route.moduleNumber,
                  progressRepository = physicsProgressRepository,
                  onOpenLesson = { lessonId -> navController.navigate(PhysicsLessonRoute(lessonId)) },
                  onNavigateBack = { navController.popBackStack() },
                )
              }
              composable<PhysicsLessonRoute>(
                enterTransition = slideEnter,
                exitTransition = slideExit,
                popEnterTransition = slidePopEnter,
                popExitTransition = slidePopExit,
              ) { entry ->
                val route = entry.toRoute<PhysicsLessonRoute>()
                PhysicsLessonScreen(
                  lessonId = route.lessonId,
                  progressRepository = physicsProgressRepository,
                  onOpenLesson = { nextId ->
                    navController.navigate(PhysicsLessonRoute(nextId)) {
                      popUpTo<PhysicsLessonRoute> { inclusive = true }
                    }
                  },
                  onNavigateBack = { navController.popBackStack() },
                )
              }
            }
          }
        }
      }

      if (replayingOnboarding) {
        BackHandler { replayingOnboarding = false }
        OnboardingScreen(
          preferences = prefs,
          onSelectTheme = { mode -> scope.launch { preferencesRepository.updateThemeMode(mode) } },
          onSelectAccentPreset = { id -> scope.launch { preferencesRepository.selectAccentPreset(id) } },
          onSelectFontFamily = { fontId -> scope.launch { preferencesRepository.updatePreferences { it.copy(fontFamilyId = fontId) } } },
          onCompleteOnboarding = { replayingOnboarding = false },
        )
      }

      activePromptUpdate?.let { pendingUpdate ->
        VoltLabUpdateDialog(
          update = pendingUpdate,
          downloadState = downloadState,
          onDownloadUpdate = {
            downloadJob?.cancel()
            pendingApkPath = null
            downloadState = UpdateDownloadState.Downloading(0L, pendingUpdate.apkSizeBytes)
            downloadJob =
              scope.launch {
                val result =
                  ApkUpdateInstaller.downloadAndVerifyApk(
                    context = context,
                    update = pendingUpdate,
                    currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
                    currentVersionName = BuildConfig.VERSION_NAME,
                    onProgress = { read, total ->
                      downloadState = UpdateDownloadState.Downloading(read, total)
                    },
                    onVerifying = {
                      downloadState = UpdateDownloadState.Verifying
                    },
                  )
                downloadState =
                  when (result) {
                    is UpdateDownloadState.ReadyToInstall -> {
                      pendingApkPath = result.apkFile.absolutePath
                      if (ApkUpdateInstaller.launchApkInstaller(context, result.apkFile)) {
                        result
                      } else {
                        pendingApkPath = null
                        UpdateDownloadState.Failed(UpdateDownloadError.INSTALL_LAUNCH_FAILED)
                      }
                    }
                    is UpdateDownloadState.NeedsInstallPermission -> {
                      pendingApkPath = result.apkFile.absolutePath
                      result
                    }
                    else -> {
                      pendingApkPath = null
                      result
                    }
                  }
              }
          },
          onCancelDownload = {
            downloadJob?.cancel()
            downloadJob = null
            pendingApkPath = null
            downloadState = UpdateDownloadState.Idle
          },
          onDismiss = { suppressVersion ->
            downloadJob?.cancel()
            downloadJob = null
            if (suppressVersion) {
              scope.launch { preferencesRepository.suppressUpdateVersion(pendingUpdate.normalizedVersion) }
            }
            activePromptUpdate = null
            pendingApkPath = null
            downloadState = UpdateDownloadState.Idle
          },
          onOpenInstallPermissionSettings = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
              val settingsIntent =
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                  data = Uri.parse("package:${context.packageName}")
                }
              runCatching { installPermissionLauncher.launch(settingsIntent) }
            }
          },
          onRetryInstall = {
            val file = resolvePendingApkFile()
            if (file != null) {
              pendingApkPath = file.absolutePath
              if (!ApkUpdateInstaller.canInstallPackages(context)) {
                downloadState = UpdateDownloadState.NeedsInstallPermission(file)
              } else if (ApkUpdateInstaller.launchApkInstaller(context, file)) {
                downloadState = UpdateDownloadState.ReadyToInstall(file)
              } else {
                pendingApkPath = null
                downloadState = UpdateDownloadState.Failed(UpdateDownloadError.INSTALL_LAUNCH_FAILED)
              }
            }
          },
          onOpenExternalRelease = {
            openExternalUrlSafely(context, pendingUpdate.htmlUrl.ifBlank { VoltLabLinks.RELEASES_PAGE_URL })
          },
        )
      }

      pendingShareDialog?.let { (sharedProj, errMsg) ->
        IncomingShareImportDialog(
          project = sharedProj,
          errorMessage = errMsg,
          onDismiss = { pendingShareDialog = null },
          onImport = { proj ->
            scope.launch {
              val saved = proj.copy(
                id = UUID.randomUUID().toString(),
                updatedAtMillis = System.currentTimeMillis(),
                lastOpenedAtMillis = System.currentTimeMillis(),
              )
              projectRepository.saveProject(saved)
              withContext(Dispatchers.Main) {
                pendingShareDialog = null
                navController.navigate(EditorRoute(projectId = saved.id, isDemo = false))
              }
            }
          },
        )
      }
        }
      }
    }
  }
  }
}

@Composable
private fun AnimatedNavTabIcon(
  tab: TopTab,
  selected: Boolean,
  animationsEnabled: Boolean,
) {
  var prevSelected by remember { mutableStateOf(selected) }
  val animScale = remember { Animatable(1f) }
  val animRotation = remember { Animatable(0f) }
  val animTranslationY = remember { Animatable(0f) }

  val settingsGearSpinState: State<Float>? =
    if (tab.route is SettingsRoute && animationsEnabled) {
      val infinite = rememberInfiniteTransition(label = "settings_gear_spin")
      infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 5200, easing = LinearEasing), RepeatMode.Restart),
        label = "gear_delta",
      )
    } else {
      null
    }

  val folderScaleState =
    animateFloatAsState(
      targetValue = if (selected && animationsEnabled && tab.route is ProjectsRoute) 1.07f else 1f,
      animationSpec =
        if (animationsEnabled) {
          spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
          tween(0)
        },
      label = "projects_folder_scale",
    )

  LaunchedEffect(selected, animationsEnabled, tab.route) {
    val justSelected = !prevSelected && selected
    prevSelected = selected

    if (!animationsEnabled) {
      animScale.snapTo(1f)
      animTranslationY.snapTo(0f)
      animRotation.snapTo(0f)
      return@LaunchedEffect
    }

    when (tab.route) {
      is ProjectsRoute -> {
        if (justSelected) {
          animRotation.snapTo(-6f)
          animRotation.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
          )
        }
      }
      is LearnRoute -> {
        if (justSelected) {
          animTranslationY.snapTo(-4.5f)
          animRotation.snapTo(-7f)
          animScale.snapTo(1.12f)
          launch {
            animTranslationY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
          }
          launch {
            animRotation.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
          }
          animScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
      }
      is DemosRoute -> {
        if (justSelected) {
          animRotation.snapTo(0f)
          animScale.snapTo(1.10f)
          launch {
            animScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
          }
          animRotation.animateTo(-10f, tween(90))
          animRotation.animateTo(7f, tween(110))
          animRotation.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
      }
      is LibraryRoute -> {
        if (justSelected) {
          animScale.snapTo(0.92f)
          animScale.animateTo(1.13f, tween(110))
          animScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
      }
      else -> Unit
    }
  }

  val crossfadeDuration = if (animationsEnabled) 180 else 0

  AnimatedContent(
    targetState = selected,
    transitionSpec = {
      fadeIn(tween(crossfadeDuration)) togetherWith fadeOut(tween((crossfadeDuration * 0.78f).toInt()))
    },
    label = "nav_tab_icon_${tab.tag}",
    modifier =
      Modifier.graphicsLayer {
        val sc = if (tab.route is ProjectsRoute) folderScaleState.value else animScale.value
        scaleX = sc
        scaleY = sc
        rotationZ =
          if (tab.route is SettingsRoute) {
            if (animationsEnabled && selected) settingsGearSpinState?.value ?: 0f else 0f
          } else {
            animRotation.value
          }
        translationY = animTranslationY.value
      },
  ) { isSel ->
    Icon(
      imageVector = if (isSel) tab.selectedIcon else tab.unselectedIcon,
      contentDescription = tab.label,
    )
  }
}
