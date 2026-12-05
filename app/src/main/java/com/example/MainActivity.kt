package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ImportNumbersScreen
import com.example.ui.screens.NumberManagerScreen
import com.example.ui.screens.OperationHistoryScreen
import com.example.ui.screens.OperationProgressScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TargetGroupScreen
import com.example.ui.theme.GroupFlowTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { GroupFlowRoot() }
  }
}

private data class TopLevelNavItem(
  val route: AppRoute,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val TOP_LEVEL_ITEMS =
  listOf(
    TopLevelNavItem(
      route = AppRoute.Dashboard,
      label = "Home",
      selectedIcon = Icons.Rounded.Dashboard,
      unselectedIcon = Icons.Outlined.Dashboard,
      testTag = "nav_dashboard",
    ),
    TopLevelNavItem(
      route = AppRoute.NumberManager,
      label = "Numbers",
      selectedIcon = Icons.Rounded.FormatListNumbered,
      unselectedIcon = Icons.Outlined.FormatListNumbered,
      testTag = "nav_numbers",
    ),
    TopLevelNavItem(
      route = AppRoute.TargetGroup,
      label = "Target",
      selectedIcon = Icons.Rounded.Groups,
      unselectedIcon = Icons.Outlined.Groups,
      testTag = "nav_target",
    ),
    TopLevelNavItem(
      route = AppRoute.OperationProgress,
      label = "Session",
      selectedIcon = Icons.Rounded.PlayCircle,
      unselectedIcon = Icons.Outlined.PlayCircle,
      testTag = "nav_session",
    ),
    TopLevelNavItem(
      route = AppRoute.OperationHistory,
      label = "History",
      selectedIcon = Icons.Rounded.History,
      unselectedIcon = Icons.Outlined.History,
      testTag = "nav_history",
    ),
  )

@Composable
fun GroupFlowRoot(viewModel: MainViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination

  LaunchedEffect(Unit) {
    viewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
  }

  val showChrome =
    currentDestination != null &&
      !currentDestination.hasRoute<AppRoute.Splash>() &&
      !currentDestination.hasRoute<AppRoute.ImportNumbers>() &&
      !currentDestination.hasRoute<AppRoute.Permissions>() &&
      !currentDestination.hasRoute<AppRoute.Settings>()

  fun navigateTopLevel(route: AppRoute) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  GroupFlowTheme(darkTheme = uiState.settings.darkThemeEnabled) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavRail = maxWidth >= 600.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
          if (showChrome && !useNavRail) {
            NavigationBar(
              modifier = Modifier.navigationBarsPadding(),
              containerColor = MaterialTheme.colorScheme.surface,
            ) {
              TOP_LEVEL_ITEMS.forEach { item ->
                val selected =
                  when (item.route) {
                    AppRoute.Dashboard -> currentDestination?.hasRoute<AppRoute.Dashboard>() == true
                    AppRoute.NumberManager ->
                      currentDestination?.hasRoute<AppRoute.NumberManager>() == true
                    AppRoute.TargetGroup ->
                      currentDestination?.hasRoute<AppRoute.TargetGroup>() == true
                    AppRoute.OperationProgress ->
                      currentDestination?.hasRoute<AppRoute.OperationProgress>() == true
                    AppRoute.OperationHistory ->
                      currentDestination?.hasRoute<AppRoute.OperationHistory>() == true
                    else -> false
                  }
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateTopLevel(item.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  },
                  label = { Text(item.label, maxLines = 1) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (showChrome && useNavRail) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
              TOP_LEVEL_ITEMS.forEach { item ->
                val selected =
                  when (item.route) {
                    AppRoute.Dashboard -> currentDestination?.hasRoute<AppRoute.Dashboard>() == true
                    AppRoute.NumberManager ->
                      currentDestination?.hasRoute<AppRoute.NumberManager>() == true
                    AppRoute.TargetGroup ->
                      currentDestination?.hasRoute<AppRoute.TargetGroup>() == true
                    AppRoute.OperationProgress ->
                      currentDestination?.hasRoute<AppRoute.OperationProgress>() == true
                    AppRoute.OperationHistory ->
                      currentDestination?.hasRoute<AppRoute.OperationHistory>() == true
                    else -> false
                  }
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateTopLevel(item.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  },
                  label = { Text(item.label, maxLines = 1) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }

          NavHost(
            navController = navController,
            startDestination = AppRoute.Splash,
            modifier = Modifier.weight(1f).fillMaxSize(),
          ) {
            composable<AppRoute.Splash> {
              SplashScreen(
                onFinished = {
                  navController.navigate(AppRoute.Dashboard) {
                    popUpTo<AppRoute.Splash> { inclusive = true }
                  }
                }
              )
            }

            composable<AppRoute.Dashboard> {
              DashboardScreen(
                uiState = uiState,
                onNavigateToNumbers = { navigateTopLevel(AppRoute.NumberManager) },
                onNavigateToImport = { navController.navigate(AppRoute.ImportNumbers) },
                onNavigateToTargetGroup = { navigateTopLevel(AppRoute.TargetGroup) },
                onNavigateToPermissions = { navController.navigate(AppRoute.Permissions) },
                onNavigateToOperation = { navigateTopLevel(AppRoute.OperationProgress) },
                onNavigateToHistory = { navigateTopLevel(AppRoute.OperationHistory) },
                onNavigateToSettings = { navController.navigate(AppRoute.Settings) },
                onStartOperation = {
                  if (viewModel.startGuidedOperation()) {
                    navigateTopLevel(AppRoute.OperationProgress)
                  }
                },
                onStopOperation = { viewModel.stopOperation() },
              )
            }

            composable<AppRoute.NumberManager> {
              NumberManagerScreen(
                uiState = uiState,
                onSearchQueryChange = viewModel::setNumberSearchQuery,
                onFilterStatusChange = viewModel::setNumberFilter,
                onAddNumber = viewModel::addManualNumber,
                onUpdateNumber = viewModel::updateNumber,
                onDeleteNumber = viewModel::deleteNumber,
                onRemoveDuplicates = viewModel::removeDuplicates,
                onDeleteInvalid = viewModel::deleteInvalidNumbers,
                onResetUnfinished = viewModel::resetUnfinishedToPending,
                onNavigateToImport = { navController.navigate(AppRoute.ImportNumbers) },
              )
            }

            composable<AppRoute.ImportNumbers> {
              ImportNumbersScreen(
                uiState = uiState,
                onParseUri = viewModel::parseImportUri,
                onParsePastedText = viewModel::parsePastedText,
                onCommitImport = viewModel::commitImport,
                onClearPreview = viewModel::clearImportPreview,
                onBack = { navController.popBackStack() },
              )
            }

            composable<AppRoute.TargetGroup> {
              TargetGroupScreen(
                uiState = uiState,
                onOpenWhatsApp = { pkg -> viewModel.openOfficialWhatsApp(pkg) },
                onSaveTargetGroup = viewModel::saveConfirmedTargetGroup,
                onClearTargetGroup = viewModel::clearTargetGroup,
              )
            }

            composable<AppRoute.Permissions> {
              PermissionsScreen(
                uiState = uiState,
                onRefreshSystem = viewModel::refreshSystemStatus,
                onOpenWhatsApp = { pkg -> viewModel.openOfficialWhatsApp(pkg) },
                onBack = { navController.popBackStack() },
              )
            }

            composable<AppRoute.OperationProgress> {
              OperationProgressScreen(
                uiState = uiState,
                onStartOperation = { viewModel.startGuidedOperation() },
                onConfirmGroupOpened = viewModel::confirmGroupOpenedInWhatsApp,
                onPauseOperation = viewModel::pauseOperation,
                onResumeOperation = viewModel::resumeOperation,
                onStopOperation = viewModel::stopOperation,
                onCopyAndLaunchWhatsApp = viewModel::copyAndLaunchWhatsApp,
                onSaveContact = viewModel::saveContactInDeviceAddressBook,
                onRecordOutcome = viewModel::recordStepOutcome,
                onOpenWhatsApp = { pkg -> viewModel.openOfficialWhatsApp(pkg) },
                onNavigateToTargetGroup = { navigateTopLevel(AppRoute.TargetGroup) },
              )
            }

            composable<AppRoute.OperationHistory> { OperationHistoryScreen(uiState = uiState) }

            composable<AppRoute.Settings> {
              SettingsScreen(
                uiState = uiState,
                onDefaultCountryCodeChange = viewModel::updateDefaultCountryCode,
                onPreferredPackageChange = viewModel::updatePreferredWhatsAppPackage,
                onDarkThemeChange = viewModel::updateDarkTheme,
                onAutoCopyChange = viewModel::updateCopyNumberAuto,
                onNavigateToPermissions = { navController.navigate(AppRoute.Permissions) },
                onWipeAllData = viewModel::wipeAllLocalData,
                onBack = { navController.popBackStack() },
              )
            }
          }
        }
      }
    }
  }
}
