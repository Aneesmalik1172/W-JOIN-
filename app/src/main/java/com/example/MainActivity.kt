package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.components.WJoinStartupSplash
import com.example.ui.screens.SimpleHomeScreen
import com.example.ui.theme.GroupFlowTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { WJoinApp() }
  }
}

@Composable
fun WJoinApp(viewModel: MainViewModel = viewModel()) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var showSplash by remember { mutableStateOf(true) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

  LaunchedEffect(Unit) {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    viewModel.events.collect { message -> snackbarHostState.showSnackbar(message) }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionsAndSystem()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  GroupFlowTheme(darkTheme = uiState.settings.darkThemeEnabled) {
    Box(modifier = Modifier.fillMaxSize()) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      ) { innerPadding ->
        SimpleHomeScreen(
          uiState = uiState,
          onArrangeNumbers = { raw, cc -> viewModel.arrangePastedNumbers(raw, cc) },
          onImportUri = viewModel::importFromFile,
          onSaveGroupName = viewModel::saveTargetGroup,
          onStartFromBeginning = viewModel::startFromBeginning,
          onResumeFromPaused = viewModel::resumeFromPaused,
          onStop = viewModel::stopAutomation,
          onStepDelayChange = viewModel::updateStepDelayMs,
          onRedeemKey = viewModel::redeemCreditKey,
          onOpenWhatsAppSupport = viewModel::openWhatsAppSupport,
          onSaveSupportWhatsApp = viewModel::updateSupportWhatsAppNumber,
          onToggleFloatingBubble = viewModel::updateShowFloatingBubble,
          onDeleteNumber = viewModel::deleteNumber,
          onResetAllPending = viewModel::resetAllPending,
          onClearAllNumbers = viewModel::clearAllNumbers,
          onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
          onOpenOverlaySettings = viewModel::openOverlaySettings,
          onOpenAppInfoSettings = viewModel::openAppInfoSettings,
          onPreferredPackageChange = viewModel::updatePreferredPackage,
          onWipeAllLocalData = viewModel::wipeAllLocalData,
          modifier = Modifier.padding(innerPadding),
        )
      }

      AnimatedVisibility(
        visible = showSplash,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        WJoinStartupSplash(onFinished = { showSplash = false })
      }
    }
  }
}
