package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.engine.OfferLogFormatter
import com.example.domain.model.CaptureMethod
import com.example.service.DiDiOfferAccessibilityService
import com.example.service.ShiftCaptureService
import com.example.ui.components.AdBannerPlaceholder
import com.example.ui.screens.DaySummaryScreen
import com.example.ui.screens.OffersScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SystemPermissionsState
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.AceptaONelTheme
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

object AppRoutes {
  const val TODAY = "today"
  const val SUMMARY = "summary"
  const val OFFERS = "offers"
  const val SETTINGS = "settings"
}

private data class NavTab(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String
)

private val navTabs = listOf(
  NavTab(AppRoutes.TODAY, "Hoy", Icons.Filled.Speed, Icons.Outlined.Speed, "nav_today"),
  NavTab(AppRoutes.SUMMARY, "Resumen", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_summary"),
  NavTab(AppRoutes.OFFERS, "Ofertas", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_offers"),
  NavTab(AppRoutes.SETTINGS, "Ajustes", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

class MainActivity : ComponentActivity() {
  private var relaunchProjectionNonce by mutableIntStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (intent?.getBooleanExtra(EXTRA_RELAUNCH_PROJECTION, false) == true) {
      relaunchProjectionNonce++
      intent.removeExtra(EXTRA_RELAUNCH_PROJECTION)
    }
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )
    setContent {
      AceptaONelTheme {
        AceptaONelRoot(
          relaunchProjectionNonce = relaunchProjectionNonce,
          onMinimizeApp = { moveTaskToBack(true) }
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.getBooleanExtra(EXTRA_RELAUNCH_PROJECTION, false)) {
      relaunchProjectionNonce++
      intent.removeExtra(EXTRA_RELAUNCH_PROJECTION)
    }
  }

  companion object {
    const val EXTRA_RELAUNCH_PROJECTION = "extra_relaunch_projection"
  }
}

@Composable
private fun AceptaONelRoot(
  relaunchProjectionNonce: Int,
  onMinimizeApp: () -> Unit,
  mainViewModel: MainViewModel = viewModel()
) {
  val profile by mainViewModel.driverProfile.collectAsStateWithLifecycle()
  val rules by mainViewModel.ruleConfig.collectAsStateWithLifecycle()
  val regexConfig by mainViewModel.regexConfig.collectAsStateWithLifecycle()
  val todaySummary by mainViewModel.todaySummary.collectAsStateWithLifecycle()
  val allDays by mainViewModel.allDays.collectAsStateWithLifecycle()
  val selectedHistoryDateIso by mainViewModel.selectedHistoryDateIso.collectAsStateWithLifecycle()
  val availableHistoryDates by mainViewModel.availableHistoryDates.collectAsStateWithLifecycle()
  val selectedDayOffers by mainViewModel.selectedDayOffers.collectAsStateWithLifecycle()
  val overlayState by mainViewModel.overlayState.collectAsStateWithLifecycle()
  val realSpeedStats by mainViewModel.realSpeedStats.collectAsStateWithLifecycle()
  val suggestedMinPerKm by mainViewModel.suggestedMinPerKm.collectAsStateWithLifecycle()
  val otaState by mainViewModel.otaState.collectAsStateWithLifecycle()
  val rejectionStreak by mainViewModel.rejectionStreak.collectAsStateWithLifecycle()
  val billingMessage by mainViewModel.billingMessage.collectAsStateWithLifecycle()
  val decisionMessage by mainViewModel.decisionMessage.collectAsStateWithLifecycle()

  val currentProfile = profile
  if (currentProfile == null) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      CircularProgressIndicator()
    }
    return
  }

  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var permissionsState by remember { mutableStateOf(readPermissionsState(context)) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        permissionsState = readPermissionsState(context)
        mainViewModel.checkForUpdatesOnAppOpen()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) {
    permissionsState = readPermissionsState(context)
  }

  val settingsActivityLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) {
    permissionsState = readPermissionsState(context)
  }

  val installPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) {
    mainViewModel.onInstallPermissionReturned(context)
  }

  fun requestNotifications() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  fun requestOverlayPermission() {
    val intent = Intent(
      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
      Uri.parse("package:${context.packageName}")
    )
    settingsActivityLauncher.launch(intent)
  }

  @SuppressLint("BatteryLife")
  fun requestBatteryOptimizationExemption() {
    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
      data = Uri.parse("package:${context.packageName}")
    }
    runCatching { settingsActivityLauncher.launch(intent) }.onFailure {
      settingsActivityLauncher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
  }

  fun requestAccessibilitySettings() {
    settingsActivityLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
  }

  fun handleStartOtaUpdate() {
    val permissionIntent = mainViewModel.startOtaInstall(context)
    if (permissionIntent != null) {
      installPermissionLauncher.launch(permissionIntent)
    }
  }

  fun copyOfferLogToClipboard() {
    val logText = OfferLogFormatter.formatPlainTextLog(
      offers = selectedDayOffers,
      rules = rules,
      versionName = BuildConfig.VERSION_NAME,
      versionCode = BuildConfig.VERSION_CODE,
      dateLabel = selectedHistoryDateIso
    )
    clipboardManager.setText(AnnotatedString(logText))
    scope.launch {
      snackbarHostState.showSnackbar("Registro copiado al portapapeles")
    }
  }

  if (!currentProfile.onboardingCompleted) {
    OnboardingWizardScreen(
      initialProfile = currentProfile,
      initialRules = rules,
      realSpeedStats = realSpeedStats,
      permissions = permissionsState,
      onRequestNotifications = ::requestNotifications,
      onRequestOverlay = ::requestOverlayPermission,
      onRequestBattery = ::requestBatteryOptimizationExemption,
      onComplete = { savedProfile, savedRules ->
        mainViewModel.completeOnboarding(savedProfile, savedRules)
      }
    )
    return
  }

  LaunchedEffect(Unit) {
    mainViewModel.checkForUpdatesOnAppOpen()
  }

  LaunchedEffect(overlayState.isShiftActive) {
    if (overlayState.isShiftActive) {
      mainViewModel.checkForUpdatesDuringShiftIfDue()
    }
  }

  LaunchedEffect(billingMessage) {
    billingMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      mainViewModel.clearBillingMessage()
    }
  }

  LaunchedEffect(decisionMessage) {
    decisionMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      mainViewModel.clearDecisionMessage()
    }
  }

  val mediaProjectionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK && result.data != null) {
      mainViewModel.onShiftStartedInDb()
      ShiftCaptureService.startWithProjection(
        context = context,
        resultCode = result.resultCode,
        data = result.data!!,
        captureMethod = currentProfile.captureMethod
      )
      onMinimizeApp()
    } else {
      if (currentProfile.captureMethod == CaptureMethod.AUTOMATIC) {
        mainViewModel.onShiftStartedInDb()
        ShiftCaptureService.startFallbackMode(context, CaptureMethod.AUTOMATIC)
        scope.launch {
          snackbarHostState.showSnackbar("Pantalla compartida cancelada. Reiníciala desde la burbuja para capturar ofertas.")
        }
        onMinimizeApp()
      } else {
        scope.launch {
          snackbarHostState.showSnackbar("Se requiere permiso de captura de pantalla para iniciar.")
        }
      }
    }
  }

  fun handleStartShift() {
    val currentPerms = readPermissionsState(context)
    permissionsState = currentPerms

    if (!currentPerms.overlayGranted) {
      scope.launch {
        snackbarHostState.showSnackbar("Activa 'Mostrar sobre otras apps' para mostrar el marco y la burbuja.")
      }
      requestOverlayPermission()
      return
    }

    if (!currentPerms.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      requestNotifications()
      return
    }

    when (currentProfile.captureMethod) {
      CaptureMethod.AUTOMATIC, CaptureMethod.SCREEN_SHARING -> {
        val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
        if (projectionManager != null) {
          mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
        } else {
          mainViewModel.onShiftStartedInDb()
          ShiftCaptureService.startFallbackMode(context, currentProfile.captureMethod)
          onMinimizeApp()
        }
      }
      CaptureMethod.ACCESSIBILITY_FALLBACK -> {
        val safeMethod = if (BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK) {
          CaptureMethod.ACCESSIBILITY_FALLBACK
        } else {
          CaptureMethod.AUTOMATIC
        }
        mainViewModel.onShiftStartedInDb()
        ShiftCaptureService.startFallbackMode(context, safeMethod)
        onMinimizeApp()
      }
    }
  }

  LaunchedEffect(relaunchProjectionNonce) {
    if (relaunchProjectionNonce > 0) {
      val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
      if (projectionManager != null) {
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
      }
    }
  }

  fun handleStopShift() {
    ShiftCaptureService.stop(context)
    mainViewModel.onShiftStoppedInDb()
  }

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route ?: AppRoutes.TODAY

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useNavigationRail) {
          Column {
            AdBannerPlaceholder(
              adsRemoved = currentProfile.adsRemoved,
              onRemoveAdsClick = { mainViewModel.purchaseRemoveAds() },
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface
            ) {
              navTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                  selected = selected,
                  onClick = {
                    if (currentRoute != tab.route) {
                      navController.navigate(tab.route) {
                        popUpTo(AppRoutes.TODAY) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                      }
                    }
                  },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label
                    )
                  },
                  label = { Text(tab.label) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                  ),
                  modifier = Modifier.testTag(tab.testTag)
                )
              }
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
        if (useNavigationRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
          ) {
            navTabs.forEach { tab ->
              val selected = currentRoute == tab.route
              NavigationRailItem(
                selected = selected,
                onClick = {
                  if (currentRoute != tab.route) {
                    navController.navigate(tab.route) {
                      popUpTo(AppRoutes.TODAY) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  }
                },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label
                  )
                },
                label = { Text(tab.label) },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.primary,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag(tab.testTag)
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
          if (useNavigationRail) {
            AdBannerPlaceholder(
              adsRemoved = currentProfile.adsRemoved,
              onRemoveAdsClick = { mainViewModel.purchaseRemoveAds() },
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
          }

          NavHost(
            navController = navController,
            startDestination = AppRoutes.TODAY,
            modifier = Modifier.weight(1f).fillMaxSize()
          ) {
            composable(AppRoutes.TODAY) {
              TodayScreen(
                profile = currentProfile,
                rules = rules,
                todaySummary = todaySummary,
                overlayState = overlayState,
                otaState = otaState,
                rejectionStreak = rejectionStreak,
                permissions = permissionsState,
                onStartShift = ::handleStartShift,
                onStopShift = ::handleStopShift,
                onStartOtaUpdate = ::handleStartOtaUpdate,
                onDismissOtaBanner = { mainViewModel.dismissOtaBanner() },
                onRequestNotifications = ::requestNotifications,
                onRequestOverlay = ::requestOverlayPermission,
                onRequestBattery = ::requestBatteryOptimizationExemption,
                onRequestAccessibility = ::requestAccessibilitySettings,
                onRecordDecision = { id, decision ->
                  mainViewModel.recordDecision(id, decision, clearTodayCard = true)
                }
              )
            }

            composable(AppRoutes.SUMMARY) {
              DaySummaryScreen(
                days = allDays,
                onUpdateDay = { updated -> mainViewModel.updateDayManual(updated) }
              )
            }

            composable(AppRoutes.OFFERS) {
              OffersScreen(
                offers = selectedDayOffers,
                rejectionStreak = rejectionStreak,
                rules = rules,
                selectedDateIso = selectedHistoryDateIso,
                availableDates = availableHistoryDates,
                todayIso = mainViewModel.todayIso,
                onSelectDate = { mainViewModel.selectHistoryDate(it) },
                onRecordDecision = { id, decision ->
                  mainViewModel.recordDecision(id, decision, clearTodayCard = false)
                },
                onCopyLog = ::copyOfferLogToClipboard
              )
            }

            composable(AppRoutes.SETTINGS) {
              SettingsScreen(
                profile = currentProfile,
                rules = rules,
                regexConfig = regexConfig,
                overlayState = overlayState,
                realSpeedStats = realSpeedStats,
                suggestedMinPerKm = suggestedMinPerKm,
                otaState = otaState,
                onSaveProfile = { mainViewModel.updateProfile(it) },
                onSaveRules = { mainViewModel.updateRules(it) },
                onSaveRegex = { mainViewModel.updateRegexConfig(it) },
                onApplySuggestedMinPerKm = { mainViewModel.applySuggestedMinPerKm(it) },
                onSimulateOcrText = { raw -> mainViewModel.simulateRawOfferText(raw) },
                onCheckOtaUpdates = { mainViewModel.checkForUpdatesManually() },
                onStartOtaUpdate = ::handleStartOtaUpdate,
                onCopyLog = ::copyOfferLogToClipboard,
                onPurchaseRemoveAds = { mainViewModel.purchaseRemoveAds() },
                onReopenWizard = { mainViewModel.reopenOnboarding() }
              )
            }
          }
        }
      }
    }
  }
}

private fun readPermissionsState(context: Context): SystemPermissionsState {
  val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
  } else {
    true
  }
  val overlayGranted = Settings.canDrawOverlays(context)
  val powerManager = context.getSystemService(PowerManager::class.java)
  val batteryIgnored = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
  val accessibilityEnabled = isAccessibilityServiceEnabled(context)

  return SystemPermissionsState(
    notificationsGranted = notificationsGranted,
    overlayGranted = overlayGranted,
    batteryOptimizationIgnored = batteryIgnored,
    accessibilityEnabled = accessibilityEnabled
  )
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
  val expectedComponent = "${context.packageName}/${DiDiOfferAccessibilityService::class.java.name}"
  val enabledServices = Settings.Secure.getString(
    context.contentResolver,
    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
  ) ?: return false
  val splitter = TextUtils.SimpleStringSplitter(':')
  splitter.setString(enabledServices)
  while (splitter.hasNext()) {
    if (splitter.next().equals(expectedComponent, ignoreCase = true)) {
      return true
    }
  }
  return false
}
