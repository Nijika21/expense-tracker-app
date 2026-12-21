package com.nijika21.yourmoney.ui.nav

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.core.content.ContextCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.paging.compose.collectAsLazyPagingItems
import com.nijika21.yourmoney.data.security.AppGateState
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.platform.notification.TxNotificationListenerService
import com.nijika21.yourmoney.ui.backup.AutoBackupScreen
import com.nijika21.yourmoney.ui.backup.AutoBackupViewModel
import com.nijika21.yourmoney.ui.backup.BackupRestoreSheetHost
import com.nijika21.yourmoney.ui.backup.BackupViewModel
import com.nijika21.yourmoney.ui.budget.BudgetScreen
import com.nijika21.yourmoney.ui.category.CategoryRulesScreen
import com.nijika21.yourmoney.ui.recurring.RecurringScreen
import com.nijika21.yourmoney.ui.talangan.TalanganScreen
import com.nijika21.yourmoney.ui.cashentry.BlindQuickCashScreen
import com.nijika21.yourmoney.ui.cashentry.CatatScreen
import com.nijika21.yourmoney.ui.cashentry.CatatViewModel
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.detail.TransactionSheetHost
import com.nijika21.yourmoney.ui.detail.TransactionSheetViewModel
import com.nijika21.yourmoney.ui.diagnostics.DiagnosticsScreen
import com.nijika21.yourmoney.ui.diagnostics.DiagnosticsViewModel
import com.nijika21.yourmoney.ui.dompet.DompetScreen
import com.nijika21.yourmoney.ui.dompet.DompetViewModel
import com.nijika21.yourmoney.ui.dompet.ManageWalletsSheetHost
import com.nijika21.yourmoney.ui.dompet.ReconcileSheetHost
import com.nijika21.yourmoney.ui.dompet.WalletDetailSheetHost
import com.nijika21.yourmoney.ui.home.HomeScreen
import com.nijika21.yourmoney.ui.home.HomeViewModel
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.lainnya.LainnyaScreen
import com.nijika21.yourmoney.ui.lainnya.ParserRulesScreen
import com.nijika21.yourmoney.ui.lainnya.ParserRulesViewModel
import com.nijika21.yourmoney.ui.review.NotificationReviewSheet
import com.nijika21.yourmoney.ui.reminder.AntreanTertunggakScreen
import com.nijika21.yourmoney.ui.reminder.KonfirmasiNolScreen
import com.nijika21.yourmoney.ui.reminder.PengaturanPengingatScreen
import com.nijika21.yourmoney.ui.reminder.PengingatMalamScreen
import com.nijika21.yourmoney.ui.reminder.ReminderPromptViewModel
import com.nijika21.yourmoney.ui.reminder.ReminderSettingsViewModel
import com.nijika21.yourmoney.ui.riwayat.RingkasanBulananScreen
import com.nijika21.yourmoney.ui.riwayat.RingkasanBulananViewModel
import com.nijika21.yourmoney.ui.riwayat.RiwayatScreen
import com.nijika21.yourmoney.ui.riwayat.RiwayatViewModel
import com.nijika21.yourmoney.ui.security.ChangeOrResetPinScreen
import com.nijika21.yourmoney.ui.security.DisablePinScreen
import com.nijika21.yourmoney.ui.security.EditRecoveryQuestionsScreen
import com.nijika21.yourmoney.ui.security.PinGateScreen
import com.nijika21.yourmoney.ui.security.QuickPinMigrationScreen
import com.nijika21.yourmoney.ui.security.RecoveryVerifyScreen
import com.nijika21.yourmoney.ui.security.SecurityViewModel
import com.nijika21.yourmoney.ui.security.SetupPinWithRecoveryScreen
import com.nijika21.yourmoney.ui.setup.PermissionReadinessScreen
import com.nijika21.yourmoney.ui.setup.SetupWizardScreen
import com.nijika21.yourmoney.ui.setup.SetupWizardViewModel
import com.nijika21.yourmoney.ui.tutorial.LocalSpotlightRegistry
import com.nijika21.yourmoney.ui.tutorial.SpotlightRegistry
import com.nijika21.yourmoney.ui.tutorial.SpotlightTutorialOverlay
import com.nijika21.yourmoney.ui.tutorial.TutorialSteps
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

object Destination {
    const val MAIN = "main"
    private const val CATAT_BASE = "catat"
    const val CATAT =
        "$CATAT_BASE?unmatchedId={unmatchedId}&dateEpochDay={dateEpochDay}&nonTunai={nonTunai}&initialJenis={initialJenis}"
    const val DIAGNOSTICS = "diagnostics"
    const val REMINDER_PROMPT = "reminder_prompt"
    const val REMINDER_KONFIRMASI_NOL = "reminder_konfirmasi_nol"
    const val REMINDER_QUEUE = "reminder_queue"
    const val REMINDER_SETTINGS = "reminder_settings"
    private const val RINGKASAN_BASE = "ringkasan_bulanan"
    const val RINGKASAN_BULANAN = "$RINGKASAN_BASE?yearMonth={yearMonth}"
    const val SETUP_PIN = "setup_pin"
    const val CHANGE_PIN = "change_pin"
    const val DISABLE_PIN = "disable_pin"
    const val EDIT_RECOVERY = "edit_recovery"
    const val PERMISSION_READINESS = "permission_readiness"
    const val PARSER_RULES = "parser_rules"
    const val BUDGET = "budget"
    const val RECURRING = "recurring"
    const val CATEGORIES = "categories"
    const val TALANGAN = "talangan"
    const val AUTO_BACKUP = "auto_backup"

    fun ringkasanBulanan(yearMonth: String? = null): String =
        if (yearMonth.isNullOrBlank()) RINGKASAN_BASE else "$RINGKASAN_BASE?yearMonth=$yearMonth"

    fun catat(
        unmatchedId: String? = null,
        dateEpochDay: Long? = null,
        nonTunai: Boolean = false,
        initialJenis: Jenis? = null,
    ): String {
        val params = buildList {
            if (!unmatchedId.isNullOrBlank()) add("unmatchedId=$unmatchedId")
            if (dateEpochDay != null && dateEpochDay > 0L) add("dateEpochDay=$dateEpochDay")
            if (nonTunai) add("nonTunai=true")
            if (initialJenis != null) add("initialJenis=${initialJenis.name}")
        }
        return if (params.isEmpty()) CATAT_BASE else "$CATAT_BASE?${params.joinToString("&")}"
    }
}

private enum class LockOverlayScreen { PIN, RECOVERY, RESET_PIN }

private data class NavPermissionFlags(
    val postNotificationsGranted: Boolean,
    val notificationListenerGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val batteryUnrestricted: Boolean,
)

private fun readNavPermissionFlags(context: Context): NavPermissionFlags {
    val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val exactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    } else {
        true
    }
    val batteryOk = context.getSystemService(PowerManager::class.java)
        ?.isIgnoringBatteryOptimizations(context.packageName) == true
    return NavPermissionFlags(
        postNotificationsGranted = postNotif,
        notificationListenerGranted = TxNotificationListenerService.isEnabled(context),
        exactAlarmGranted = exactAlarm,
        batteryUnrestricted = batteryOk,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YourMoneyNavGraph(
    onOpenListenerSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit = {},
    onOpenUsageAccessSettings: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onPromptStartupPermissions: () -> Unit = {},
    permissionRefreshTick: Int = 0,
    onOpenBatterySettings: () -> Unit = {},
    onSuppressNextLock: () -> Unit = {},
    onRestartApp: () -> Unit = {},
    openReminderSignal: Int = 0,
    onReminderSignalConsumed: () -> Unit = {},
    openQuickCashSignal: Int = 0,
    onQuickCashSignalConsumed: () -> Unit = {},
    openRecurringSignal: Int = 0,
    onRecurringSignalConsumed: () -> Unit = {},
    dismissBlindQuickCashSignal: Int = 0,
    onDismissBlindQuickCashConsumed: () -> Unit = {},
    onExitBlindQuickEntry: () -> Unit = {},
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val securityViewModel: SecurityViewModel = hiltViewModel()
    val gateState by securityViewModel.gateState.collectAsStateWithLifecycle()
    val pinGateState by securityViewModel.pinGate.collectAsStateWithLifecycle()
    val securitySettings by securityViewModel.settings.collectAsStateWithLifecycle()
    val recoveryState by securityViewModel.recovery.collectAsStateWithLifecycle()
    val backupViewModel: BackupViewModel = hiltViewModel()
    val backupState by backupViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var lockOverlay by rememberSaveable { mutableStateOf(LockOverlayScreen.PIN) }
    var blindQuickCashActive by rememberSaveable { mutableStateOf(false) }
    var hasUnlockedOnce by rememberSaveable { mutableStateOf(false) }
    var onSetupRestoreComplete by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(openQuickCashSignal, gateState, hasUnlockedOnce) {
        if (openQuickCashSignal > 0) {
            when (gateState) {
                AppGateState.Loading -> Unit
                AppGateState.Unlocked -> if (hasUnlockedOnce) {
                    onQuickCashSignalConsumed()
                    blindQuickCashActive = false
                    navController.navigate(Destination.catat()) { launchSingleTop = true }
                }
                is AppGateState.Locked -> {
                    onQuickCashSignalConsumed()
                    blindQuickCashActive = true
                }
                AppGateState.SetupWizard, AppGateState.QuickPinMigration -> {
                    onQuickCashSignalConsumed()
                }
            }
        }
    }

    LaunchedEffect(dismissBlindQuickCashSignal) {
        if (dismissBlindQuickCashSignal > 0) {
            onDismissBlindQuickCashConsumed()
            blindQuickCashActive = false
        }
    }

    LaunchedEffect(openRecurringSignal, gateState, hasUnlockedOnce) {
        if (openRecurringSignal > 0) {
            when (gateState) {
                AppGateState.Loading, is AppGateState.Locked -> Unit
                AppGateState.Unlocked -> if (hasUnlockedOnce) {
                    onRecurringSignalConsumed()
                    navController.navigate(Destination.RECURRING) { launchSingleTop = true }
                }
                AppGateState.SetupWizard, AppGateState.QuickPinMigration -> {
                    onRecurringSignalConsumed()
                }
            }
        }
    }

    LaunchedEffect(gateState) {
        if (gateState == AppGateState.SetupWizard || gateState == AppGateState.Unlocked) {
            onPromptStartupPermissions()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (gateState == AppGateState.SetupWizard || gateState == AppGateState.Unlocked) {
            onPromptStartupPermissions()
        }
    }

    Box(modifier.fillMaxSize()) {
        when (gateState) {
            AppGateState.Loading -> {
                Box(Modifier.fillMaxSize().background(YourMoneyTheme.colors.background))
            }

            AppGateState.SetupWizard -> {
                val setupVm: SetupWizardViewModel = hiltViewModel()
                val setupState by setupVm.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(permissionRefreshTick) {
                    setupVm.refreshReadiness()
                }
                SetupWizardScreen(
                    state = setupState,
                    onRefreshReadiness = setupVm::refreshReadiness,
                    onPageChanged = setupVm::setPage,
                    onToggleBuiltInWallet = setupVm::toggleBuiltInWallet,
                    onSearchQueryChanged = setupVm::updateSearchQuery,
                    onAddCustomWallet = setupVm::addCustomWallet,
                    onRemoveCustomWallet = setupVm::removeCustomWallet,
                    onConfirmWallets = setupVm::confirmWalletSelectionAndAdvance,
                    onChooseCashOnly = setupVm::chooseCashOnly,
                    onPinAndRecoverySaved = setupVm::setDraftPinWithRecovery,
                    onClearDraftPin = setupVm::clearDraftPin,
                    onUpdateSaldo = setupVm::updateSaldoInput,
                    onOpenRestoreBackup = {
                        onSetupRestoreComplete = setupVm::markRestoredFromBackup
                        backupViewModel.openRestore()
                    },
                    onFinish = setupVm::finishSetup,
                    onOpenListenerSettings = onOpenListenerSettings,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                    onOpenBatterySettings = onOpenBatterySettings,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            AppGateState.QuickPinMigration -> {
                QuickPinMigrationScreen(
                    onComplete = securityViewModel::completeQuickPinMigration,
                    onSkip = securityViewModel::skipQuickPinMigration,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            is AppGateState.Locked, AppGateState.Unlocked -> {
                val reminderPromptViewModel: ReminderPromptViewModel = hiltViewModel()
                val reminderPromptState by reminderPromptViewModel.uiState.collectAsStateWithLifecycle()
                val dompetViewModel: DompetViewModel = hiltViewModel()
                val autoBackupViewModel: AutoBackupViewModel = hiltViewModel()
                val autoBackupConfig by autoBackupViewModel.config.collectAsStateWithLifecycle()
                val autoBackupLabel = if (autoBackupConfig.enabled) autoBackupConfig.frequency.label else "Nonaktif"
                var pendingTabAfterPop by rememberSaveable { mutableStateOf<NavTab?>(null) }

                LaunchedEffect(dompetViewModel) {
                    dompetViewModel.events.collect { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }

                LaunchedEffect(gateState) {
                    if (gateState is AppGateState.Unlocked) {
                        hasUnlockedOnce = true
                        blindQuickCashActive = false
                        securityViewModel.refreshAll()
                    } else if (gateState is AppGateState.Locked) {
                        lockOverlay = LockOverlayScreen.PIN
                        backupViewModel.clearSensitiveState()
                        securityViewModel.refreshAll()
                    }
                }

                LaunchedEffect(openReminderSignal, gateState) {
                    if (openReminderSignal > 0 && gateState is AppGateState.Unlocked) {
                        onReminderSignalConsumed()
                        navController.navigate(Destination.REMINDER_PROMPT) {
                            launchSingleTop = true
                        }
                    }
                }

                val subEnter = {
                    slideInHorizontally(tween(YourMoneyMotion.ROUTE_ENTER_MS, easing = YourMoneyMotion.EmphasizedDecelerate)) { it / 4 } +
                        fadeIn(tween(YourMoneyMotion.COLOR_MS))
                }
                val subExit = {
                    slideOutHorizontally(tween(YourMoneyMotion.ROUTE_EXIT_MS, easing = YourMoneyMotion.EmphasizedAccelerate)) { it / 4 } +
                        fadeOut(tween(240))
                }

                val lockedGate = gateState as? AppGateState.Locked

                Box(Modifier.fillMaxSize()) {
        // Defer NavHost creation until first unlock; clear semantics when re-locked so no ledger data leaks.
        if (hasUnlockedOnce) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (lockedGate != null) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                NavHost(
        navController = navController,
        startDestination = Destination.MAIN,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
        modifier = modifier.fillMaxSize(),
    ) {
        composable(Destination.MAIN) {
            val homeViewModel: HomeViewModel = hiltViewModel()
            val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()

            val sheetViewModel: TransactionSheetViewModel = hiltViewModel()
            val sheetState by sheetViewModel.state.collectAsStateWithLifecycle()
            val catatanDraft by sheetViewModel.draft.collectAsStateWithLifecycle()

            val dompetState by dompetViewModel.uiState.collectAsStateWithLifecycle()
            val walletSheetState by dompetViewModel.sheet.collectAsStateWithLifecycle()
            val reconcileState by dompetViewModel.reconcile.collectAsStateWithLifecycle()
            val manageWalletsState by dompetViewModel.manageSheet.collectAsStateWithLifecycle()
            val dompetReview by dompetViewModel.activeReview.collectAsStateWithLifecycle()
            val dompetWalletChoices by dompetViewModel.activeWalletChoices.collectAsStateWithLifecycle()

            val riwayatViewModel: RiwayatViewModel = hiltViewModel()
            val riwayatState by riwayatViewModel.uiState.collectAsStateWithLifecycle()
            val riwayatPaged = riwayatViewModel.pagedItems.collectAsLazyPagingItems()
            val tutorialPending by securityViewModel.tutorialPending.collectAsStateWithLifecycle()

            var permFlags by remember { mutableStateOf(readNavPermissionFlags(context)) }
            LaunchedEffect(permissionRefreshTick) {
                permFlags = readNavPermissionFlags(context)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                permFlags = readNavPermissionFlags(context)
            }
            val reminderEnabled = reminderPromptState.enabled
            val postNotifMissing = !permFlags.postNotificationsGranted
            val listenerMissing = dompetState.hasNonCashWallets && !permFlags.notificationListenerGranted
            val exactAlarmMissing = reminderEnabled && !permFlags.exactAlarmGranted
            val batteryRestricted = !permFlags.batteryUnrestricted
            val hasReminderPermissionIssue = reminderEnabled &&
                (postNotifMissing || exactAlarmMissing || batteryRestricted)
            val hasAnyPermissionIssue = postNotifMissing || listenerMissing || exactAlarmMissing || batteryRestricted
            var showEmptyRemindersSheet by remember { mutableStateOf(false) }

            LaunchedEffect(riwayatViewModel) {
                riwayatViewModel.events.collect { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }

            val tabs = NavTab.entries
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
            val scope = rememberCoroutineScope()
            var fabMenuOpen by remember { mutableStateOf(false) }
            var tutorialActive by rememberSaveable { mutableStateOf(false) }
            var tutorialStep by rememberSaveable { mutableIntStateOf(0) }
            val spotlightRegistry = remember { SpotlightRegistry() }

            val anySheetOpen = sheetState.terbuka || walletSheetState.terbuka || reconcileState.terbuka ||
                manageWalletsState.terbuka || dompetReview != null ||
                backupState.mode != com.nijika21.yourmoney.ui.backup.BackupSheetMode.CLOSED

            LaunchedEffect(pendingTabAfterPop) {
                val target = pendingTabAfterPop ?: return@LaunchedEffect
                pendingTabAfterPop = null
                pagerState.scrollToPage(target.ordinal)
            }

            LaunchedEffect(tutorialPending, gateState, openReminderSignal) {
                if (tutorialPending && gateState is AppGateState.Unlocked && openReminderSignal == 0 && !tutorialActive) {
                    tutorialStep = 0
                    tutorialActive = true
                }
            }

            LaunchedEffect(tutorialActive, tutorialStep) {
                if (tutorialActive) {
                    val step = TutorialSteps[tutorialStep.coerceIn(0, TutorialSteps.lastIndex)]
                    fabMenuOpen = step.requiresFabMenu
                    pagerState.animateScrollToPage(
                        step.tab.ordinal,
                        animationSpec = YourMoneyMotion.pagerTabSpring,
                    )
                }
            }

            BackHandler(enabled = !tutorialActive && (fabMenuOpen || pagerState.currentPage != 0)) {
                if (fabMenuOpen) {
                    fabMenuOpen = false
                } else {
                    scope.launch {
                        pagerState.animateScrollToPage(0, animationSpec = YourMoneyMotion.pagerTabSpring)
                    }
                }
            }

            val dimens = YourMoneyTheme.dimens
            val navInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val bottomBarClearance = dimens.navHeight + navInsetBottom + dimens.gapXl

            CompositionLocalProvider(LocalSpotlightRegistry provides spotlightRegistry) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { spotlightRegistry.updateRoot(it) },
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 3,
                    userScrollEnabled = !anySheetOpen && !fabMenuOpen && !tutorialActive,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val pageActive = pagerState.currentPage == page || pagerState.targetPage == page
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusProperties {
                                canFocus = pageActive
                                onEnter = { if (!pageActive) cancelFocusChange() }
                            },
                    ) {
                        when (tabs[page]) {
                            NavTab.HOME -> HomeScreen(
                                state = homeState,
                                pendingReminderCount = reminderPromptState.pendingCount,
                                onOpenReminder = {
                                    when {
                                        reminderPromptState.pendingCount > 1 ->
                                            navController.navigate(Destination.REMINDER_QUEUE) { launchSingleTop = true }
                                        reminderPromptState.pendingCount == 1 ->
                                            navController.navigate(Destination.REMINDER_PROMPT) { launchSingleTop = true }
                                        else -> showEmptyRemindersSheet = true
                                    }
                                },
                                onOpenTransaction = sheetViewModel::open,
                                onAnswerDuplicate = homeViewModel::answerDuplicate,
                                onOpenUnmatched = { id -> navController.navigate(Destination.catat(unmatchedId = id)) { launchSingleTop = true } },
                                onRefreshDetectedApps = homeViewModel::refreshDetectedNewApps,
                                onRefreshOnResume = homeViewModel::refreshOnResume,
                                onActivateDetectedWallet = { presetId ->
                                    homeViewModel.activateDetectedWallet(presetId) { activatedId ->
                                        scope.launch {
                                            pagerState.animateScrollToPage(
                                                NavTab.DOMPET.ordinal,
                                                animationSpec = YourMoneyMotion.pagerTabSpring,
                                            )
                                        }
                                        dompetViewModel.openReconcileForWallet(activatedId)
                                    }
                                },
                                onDismissDetectedWallet = homeViewModel::dismissDetectedWallet,
                                onConfirmReview = homeViewModel::confirmReview,
                                onIgnoreReview = homeViewModel::ignoreReview,
                                onOpenBudget = { navController.navigate(Destination.BUDGET) { launchSingleTop = true } },
                                onOpenTalangan = { navController.navigate(Destination.TALANGAN) { launchSingleTop = true } },
                                focusSpotlightHero = tutorialActive && tutorialStep == 0,
                                bottomBarClearance = bottomBarClearance,
                            )

                        NavTab.RIWAYAT -> RiwayatScreen(
                            state = riwayatState,
                            pagedItems = riwayatPaged,
                            onSelectPeriod = riwayatViewModel::setPeriod,
                            onStepPeriod = riwayatViewModel::stepPeriod,
                            onQueryChange = riwayatViewModel::setQuery,
                            onSelectWallet = riwayatViewModel::selectWallet,
                            onSelectJenis = riwayatViewModel::selectJenis,
                            onSelectSort = riwayatViewModel::setSort,
                            onResetFilters = riwayatViewModel::resetFilters,
                            onTransactionClick = sheetViewModel::open,
                            onOpenMonthlySummary = { ym ->
                                navController.navigate(Destination.ringkasanBulanan(ym)) { launchSingleTop = true }
                            },
                            onDismissMonthlyBanner = riwayatViewModel::dismissMonthlyBanner,
                            onRefreshOnResume = riwayatViewModel::refreshOnResume,
                            csvFileName = riwayatViewModel.defaultCsvFileName(),
                            onSuppressNextLock = onSuppressNextLock,
                            onExportCsv = { uri -> riwayatViewModel.exportFilteredCsv(context, uri) },
                            focusSpotlightFilter = tutorialActive && tutorialStep == 4,
                            bottomBarClearance = bottomBarClearance,
                        )

                        NavTab.DOMPET -> DompetScreen(
                            state = dompetState,
                            onOpenWallet = dompetViewModel::openWallet,
                            onSamakanSaldo = dompetViewModel::openReconcile,
                            onKelolaDompet = dompetViewModel::openManageWallets,
                            onDismissGap = dompetViewModel::dismissCaptureGap,
                            focusSpotlightSamakan = tutorialActive && tutorialStep == 5,
                            bottomBarClearance = bottomBarClearance,
                        )

                        NavTab.LAINNYA -> LainnyaScreen(
                            reminderTime = reminderPromptState.reminderTime,
                            pendingDaysCount = reminderPromptState.pendingCount,
                            securityState = securitySettings,
                            onOpenReminderSettings = {
                                navController.navigate(Destination.REMINDER_SETTINGS) { launchSingleTop = true }
                            },
                            onOpenReminderQueue = {
                                navController.navigate(Destination.REMINDER_QUEUE) { launchSingleTop = true }
                            },
                            onOpenReminderPrompt = {
                                navController.navigate(Destination.REMINDER_PROMPT) { launchSingleTop = true }
                            },
                            onOpenSetupPin = {
                                navController.navigate(Destination.SETUP_PIN) { launchSingleTop = true }
                            },
                            onOpenChangePin = {
                                navController.navigate(Destination.CHANGE_PIN) { launchSingleTop = true }
                            },
                            onOpenDisablePin = {
                                navController.navigate(Destination.DISABLE_PIN) { launchSingleTop = true }
                            },
                            onOpenEditRecovery = {
                                navController.navigate(Destination.EDIT_RECOVERY) { launchSingleTop = true }
                            },
                            onToggleBiometric = securityViewModel::setBiometricEnabled,
                            onSelectAutoLockSeconds = securityViewModel::setAutoLockSeconds,
                            onOpenMonthlySummary = {
                                navController.navigate(Destination.ringkasanBulanan()) { launchSingleTop = true }
                            },
                            onOpenExportBackup = backupViewModel::openExport,
                            onOpenRestoreBackup = backupViewModel::openRestore,
                            onOpenPermissionReadiness = {
                                navController.navigate(Destination.PERMISSION_READINESS) { launchSingleTop = true }
                            },
                            onOpenParserRules = {
                                navController.navigate(Destination.PARSER_RULES) { launchSingleTop = true }
                            },
                            onReplayTutorial = {
                                securityViewModel.replayTutorial()
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        NavTab.HOME.ordinal,
                                        animationSpec = YourMoneyMotion.pagerTabSpring,
                                    )
                                }
                            },
                            onOpenDiagnostics = {
                                navController.navigate(Destination.DIAGNOSTICS) { launchSingleTop = true }
                            },
                            budgetSummaryLabel = homeState.budgetSummaryLabel,
                            recurringDueCount = homeState.recurringDueCount,
                            openTalanganCount = homeState.openTalanganCount,
                            autoBackupLabel = autoBackupLabel,
                            onOpenBudget = { navController.navigate(Destination.BUDGET) { launchSingleTop = true } },
                            onOpenRecurring = { navController.navigate(Destination.RECURRING) { launchSingleTop = true } },
                            onOpenCategories = { navController.navigate(Destination.CATEGORIES) { launchSingleTop = true } },
                            onOpenTalangan = { navController.navigate(Destination.TALANGAN) { launchSingleTop = true } },
                            onOpenAutoBackup = { navController.navigate(Destination.AUTO_BACKUP) { launchSingleTop = true } },
                            showReminderPermissionDot = hasReminderPermissionIssue,
                            showSystemPermissionDot = hasAnyPermissionIssue,
                            bottomBarClearance = bottomBarClearance,
                        )
                        }
                    }
                }

                YourMoneyBottomNavOverlay(
                    selectedTab = tabs[pagerState.targetPage.coerceIn(0, tabs.lastIndex)],
                    pagerPosition = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    pendingReminderCount = reminderPromptState.pendingCount,
                    fabMenuOpen = fabMenuOpen,
                    showPermissionDot = hasAnyPermissionIssue,
                    suppressScrim = tutorialActive && tutorialStep == 2,
                    hasNonCashWallets = dompetState.hasNonCashWallets,
                    onSelectTab = { tab ->
                        scope.launch {
                            pagerState.animateScrollToPage(
                                tab.ordinal,
                                animationSpec = YourMoneyMotion.pagerTabSpring,
                            )
                        }
                    },
                    onCatatTap = { navController.navigate(Destination.catat()) { launchSingleTop = true } },
                    onFabMenuOpenChange = { fabMenuOpen = it },
                    onShortcut = { shortcut ->
                        when (shortcut) {
                            FabShortcut.NON_TUNAI ->
                                navController.navigate(Destination.catat(nonTunai = true)) { launchSingleTop = true }
                            FabShortcut.UANG_MASUK ->
                                navController.navigate(Destination.catat(initialJenis = Jenis.MASUK)) { launchSingleTop = true }
                            FabShortcut.SAMAKAN_SALDO ->
                                dompetViewModel.openReconcile()
                            FabShortcut.JAWAB_PENGINGAT ->
                                navController.navigate(Destination.REMINDER_PROMPT) { launchSingleTop = true }
                        }
                    },
                )

                TransactionSheetHost(
                    state = sheetState,
                    catatanDraft = catatanDraft,
                    onSetNominal = sheetViewModel::setNominal,
                    onSetBiayaAdmin = sheetViewModel::setBiayaAdmin,
                    onSetKeterangan = sheetViewModel::setKeterangan,
                    onSambungkanPindah = sheetViewModel::sambungkanPindah,
                    onCatatan = sheetViewModel::setCatatan,
                    onSetWallet = sheetViewModel::setWalletId,
                    onSetWalletTujuan = sheetViewModel::setWalletTujuan,
                    onSetWaktu = sheetViewModel::setWaktu,
                    onSetCategory = sheetViewModel::setCategory,
                    onToggleTalangan = sheetViewModel::toggleTalangan,
                    onOpenTalangan = {
                        sheetViewModel.dismiss()
                        navController.navigate(Destination.TALANGAN) { launchSingleTop = true }
                    },
                    onSimpanPerubahan = sheetViewModel::simpanPerubahan,
                    onDismiss = sheetViewModel::dismiss,
                    onBuangPerubahan = sheetViewModel::buangPerubahan,
                    onHapus = sheetViewModel::hapus,
                )

                if (showEmptyRemindersSheet) {
                    val colors = YourMoneyTheme.colors
                    val type = YourMoneyTheme.typography
                    val shapes = YourMoneyTheme.shapes
                    ModalBottomSheet(
                        onDismissRequest = { showEmptyRemindersSheet = false },
                        containerColor = colors.surface,
                        shape = shapes.sheet,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimens.screenPadding)
                                .navigationBarsPadding(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            YmIcon(
                                icon = YourMoneyIcons.Bell,
                                tint = colors.textSecondary,
                                size = 28.dp,
                            )
                            Spacer(Modifier.height(dimens.gapM))
                            Text(
                                text = "Tidak ada pengingat hari ini",
                                style = type.screenTitle,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(dimens.gapS))
                            Text(
                                text = "Pengingat tunai yang belum dijawab akan muncul di sini.",
                                style = type.body,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(dimens.gapL))
                            TonalButton(
                                text = "Tutup",
                                onClick = { showEmptyRemindersSheet = false },
                                shape = shapes.controlCompact,
                            )
                            Spacer(Modifier.height(dimens.gapL))
                        }
                    }
                }

                WalletDetailSheetHost(
                    state = walletSheetState,
                    onSaldoAwalInput = dompetViewModel::setSaldoAwalInput,
                    onSimpanSaldoAwal = dompetViewModel::simpanSaldoAwal,
                    onOpenReview = dompetViewModel::openReviewForWallet,
                    onRateInput = dompetViewModel::setRateInput,
                    onSimpanKurs = dompetViewModel::simpanKurs,
                    onAddSubWallet = dompetViewModel::addSubWallet,
                    onDismiss = dompetViewModel::dismissWallet,
                )

                ReconcileSheetHost(
                    state = reconcileState,
                    onPilihWallet = dompetViewModel::pilihWalletReconcile,
                    onKembali = dompetViewModel::kembaliPilihDompet,
                    onSaldoAsliInput = dompetViewModel::setSaldoAsliInputReconcile,
                    onCocokkanSaldo = dompetViewModel::cocokkanSaldo,
                    onDismiss = dompetViewModel::dismissReconcile,
                )

                ManageWalletsSheetHost(
                    state = manageWalletsState,
                    onToggleWallet = dompetViewModel::toggleWalletAktif,
                    onActivatePreset = dompetViewModel::activatePresetWallet,
                    onAddCustomWallet = { nama, jenis, pkg ->
                        dompetViewModel.addCustomWallet(nama, jenis, pkg)
                    },
                    onUpdateCustomWallet = { id, nama, jenis, pkg ->
                        dompetViewModel.updateCustomWallet(id, nama, jenis, pkg)
                    },
                    onAddCustomWalletFx = { nama, jenis, pkg, currency, rate ->
                        dompetViewModel.addCustomWallet(nama, jenis, pkg, currency, rate)
                    },
                    onUpdateCustomWalletFx = { id, nama, jenis, pkg, currency, rate ->
                        dompetViewModel.updateCustomWallet(id, nama, jenis, pkg, currency, rate)
                    },
                    onDeleteCustomWallet = dompetViewModel::deleteCustomWalletPermanently,
                    onDismiss = dompetViewModel::dismissManageWallets,
                )

                dompetReview?.let { item ->
                    NotificationReviewSheet(
                        item = item,
                        activeWallets = dompetWalletChoices,
                        onConfirm = dompetViewModel::confirmReview,
                        onIgnore = dompetViewModel::ignoreReview,
                        onDismiss = dompetViewModel::dismissReview,
                    )
                }

                if (tutorialActive && !anySheetOpen) {
                    SpotlightTutorialOverlay(
                        stepIndex = tutorialStep,
                        registry = spotlightRegistry,
                        onNext = {
                            if (tutorialStep < TutorialSteps.lastIndex) {
                                tutorialStep += 1
                            } else {
                                fabMenuOpen = false
                                tutorialActive = false
                                securityViewModel.markTutorialDone()
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        NavTab.HOME.ordinal,
                                        animationSpec = YourMoneyMotion.pagerTabSpring,
                                    )
                                }
                            }
                        },
                        onPrev = {
                            if (tutorialStep > 0) tutorialStep -= 1
                        },
                        onFinish = {
                            fabMenuOpen = false
                            tutorialActive = false
                            securityViewModel.markTutorialDone()
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    NavTab.HOME.ordinal,
                                    animationSpec = YourMoneyMotion.pagerTabSpring,
                                )
                            }
                        },
                    )
                }
            }
            }
        }

        composable(
            route = Destination.REMINDER_PROMPT,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            PengingatMalamScreen(
                state = reminderPromptState,
                onCatatSekarang = {
                    val epochDay = parseEpochDay(reminderPromptState.activeIsoDate)
                    navController.navigate(Destination.catat(dateEpochDay = epochDay)) { launchSingleTop = true }
                },
                onTidakAdaPengeluaran = {
                    navController.navigate(Destination.REMINDER_KONFIRMASI_NOL) { launchSingleTop = true }
                },
                onSnooze = { minutes ->
                    reminderPromptViewModel.snooze(minutes) { navController.popBackStack() }
                },
                onOpenAntrean = {
                    navController.navigate(Destination.REMINDER_QUEUE) { launchSingleTop = true }
                },
                onTutup = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.REMINDER_KONFIRMASI_NOL,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            KonfirmasiNolScreen(
                state = reminderPromptState,
                onAdaSayaMauCatat = {
                    val epochDay = parseEpochDay(reminderPromptState.activeIsoDate)
                    navController.navigate(Destination.catat(dateEpochDay = epochDay)) {
                        popUpTo(Destination.REMINDER_KONFIRMASI_NOL) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onYaTandaiNol = {
                    reminderPromptViewModel.markNol { hasMore ->
                        if (hasMore) {
                            navController.popBackStack()
                        } else {
                            navController.popBackStack(Destination.MAIN, inclusive = false)
                        }
                    }
                },
                onTandaiTercatat = {
                    reminderPromptViewModel.markTercatat { hasMore ->
                        if (hasMore) {
                            navController.popBackStack()
                        } else {
                            navController.popBackStack(Destination.MAIN, inclusive = false)
                        }
                    }
                },
                onKembali = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.REMINDER_QUEUE,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            AntreanTertunggakScreen(
                state = reminderPromptState,
                onJawabHari = { isoDate ->
                    reminderPromptViewModel.selectDate(isoDate)
                    navController.navigate(Destination.REMINDER_PROMPT) {
                        popUpTo(Destination.REMINDER_PROMPT) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onMulaiDariHariIni = {
                    reminderPromptState.queueRows.firstOrNull { it.pending }?.let {
                        reminderPromptViewModel.selectDate(it.isoDate)
                    }
                    navController.navigate(Destination.REMINDER_PROMPT) {
                        popUpTo(Destination.REMINDER_PROMPT) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onKembali = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.REMINDER_SETTINGS,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            val vm: ReminderSettingsViewModel = hiltViewModel()
            val settingsState by vm.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(permissionRefreshTick) {
                vm.refreshPermissions()
            }

            PengaturanPengingatScreen(
                state = settingsState,
                onSetEnabled = vm::setEnabled,
                onSetTime = vm::setReminderTime,
                onSetVibrateMax = vm::setVibrateMaxMinutes,
                onSetRepeatInterval = vm::setRepeatIntervalMinutes,
                onSetSnoozePreset = vm::setSnoozePreset,
                onToggleBlacklist = vm::toggleBlacklist,
                onTestReminder = vm::testReminderNow,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onRefreshPermissions = vm::refreshPermissions,
                onKembali = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.CATAT,
            arguments = listOf(
                navArgument("unmatchedId") { type = NavType.StringType; defaultValue = "" },
                navArgument("dateEpochDay") { type = NavType.LongType; defaultValue = -1L },
                navArgument("nonTunai") { type = NavType.BoolType; defaultValue = false },
                navArgument("initialJenis") { type = NavType.StringType; defaultValue = "" },
            ),
            enterTransition = {
                slideInVertically(tween(YourMoneyMotion.MODAL_ENTER_MS, easing = YourMoneyMotion.EmphasizedDecelerate)) { it / 3 } +
                    fadeIn(tween(YourMoneyMotion.COLOR_MS))
            },
            popExitTransition = {
                slideOutVertically(tween(YourMoneyMotion.MODAL_EXIT_MS, easing = YourMoneyMotion.EmphasizedAccelerate)) { it / 3 } +
                    fadeOut(tween(240))
            },
        ) {
            val viewModel: CatatViewModel = hiltViewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(viewModel) {
                viewModel.saved.collect { navController.popBackStack() }
            }

            CatatScreen(
                state = state,
                onNominal = viewModel::setNominal,
                onBiayaAdmin = viewModel::setBiayaAdmin,
                onJenis = viewModel::setJenis,
                onKeterangan = viewModel::setKeterangan,
                onCatatan = viewModel::setCatatan,
                onTanggal = viewModel::setTanggal,
                onWaktu = viewModel::setWaktu,
                onWallet = viewModel::setWallet,
                onWalletTujuan = viewModel::setWalletTujuan,
                onCategory = viewModel::setCategory,
                onTalangan = viewModel::setTalangan,
                onSimpan = viewModel::simpan,
                onBatal = { navController.popBackStack() },
                onBuangDraft = viewModel::buangDraft,
                modifier = Modifier.systemBarsPadding(),
            )
        }

        composable(
            route = Destination.DIAGNOSTICS,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            val viewModel: DiagnosticsViewModel = hiltViewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            DiagnosticsScreen(
                state = state,
                onOpenListenerSettings = onOpenListenerSettings,
                onToggleDiscoveryScan = viewModel::toggleDiscoveryScan,
                onClearDiscovered = viewModel::clearDiscovered,
                onReprocess = viewModel::reprocessUnrecognized,
                onRefreshListener = viewModel::refreshListenerState,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.PARSER_RULES,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            val vm: ParserRulesViewModel = hiltViewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            ParserRulesScreen(
                state = state,
                onDeleteRule = vm::deleteRule,
                onSampleChange = vm::setSampleInput,
                onSampleTitleChange = vm::onSampleTitleChange,
                onRunTest = vm::runLocalTest,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.RINGKASAN_BULANAN,
            arguments = listOf(
                navArgument("yearMonth") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            val vm: RingkasanBulananViewModel = hiltViewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            RingkasanBulananScreen(
                state = state,
                onStepMonth = vm::stepMonth,
                onExportPdf = vm::exportPdf,
                onSharePdf = { onSuppressNextLock() },
                onSamakanSaldo = {
                    pendingTabAfterPop = NavTab.DOMPET
                    dompetViewModel.openReconcile()
                    navController.popBackStack(Destination.MAIN, inclusive = false)
                },
                onRefresh = vm::refresh,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.SETUP_PIN,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            SetupPinWithRecoveryScreen(
                onComplete = { pin, pairs ->
                    securityViewModel.setupPinWithRecovery(pin, pairs) {
                        Toast.makeText(context, "PIN berhasil dipasang.", Toast.LENGTH_SHORT).show()
                        navController.popBackStack()
                    }
                },
                onCancel = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.CHANGE_PIN,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            ChangeOrResetPinScreen(
                requireCurrentPin = true,
                lockoutRemainingSeconds = pinGateState.lockoutRemainingSeconds,
                onVerifyCurrentPin = securityViewModel::verifyCurrentPin,
                onCommitNewPin = { newPin ->
                    securityViewModel.saveNewPin(newPin) {
                        Toast.makeText(context, "PIN berhasil diubah.", Toast.LENGTH_SHORT).show()
                        navController.popBackStack()
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.DISABLE_PIN,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            DisablePinScreen(
                lockoutRemainingSeconds = pinGateState.lockoutRemainingSeconds,
                onVerifyCurrentPin = securityViewModel::verifyCurrentPin,
                onConfirmDisable = {
                    securityViewModel.disablePin {
                        Toast.makeText(context, "PIN berhasil dimatikan.", Toast.LENGTH_SHORT).show()
                        navController.popBackStack()
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.EDIT_RECOVERY,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            EditRecoveryQuestionsScreen(
                initialQuestions = securitySettings.recoveryQuestions,
                lockoutRemainingSeconds = pinGateState.lockoutRemainingSeconds,
                onVerifyCurrentPin = securityViewModel::verifyCurrentPin,
                onSave = { pairs ->
                    securityViewModel.saveRecoveryPairs(pairs) {
                        Toast.makeText(context, "Pertanyaan pemulihan berhasil disimpan.", Toast.LENGTH_SHORT).show()
                        navController.popBackStack()
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.PERMISSION_READINESS,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            val setupVm: SetupWizardViewModel = hiltViewModel()
            val setupState by setupVm.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(permissionRefreshTick) {
                setupVm.refreshReadiness()
            }
            PermissionReadinessScreen(
                readiness = setupState.readiness,
                onRefresh = setupVm::refreshReadiness,
                onOpenListenerSettings = onOpenListenerSettings,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onOpenBatterySettings = onOpenBatterySettings,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.BUDGET,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            BudgetScreen(
                onBack = { navController.popBackStack() },
                onOpenRecurring = { navController.navigate(Destination.RECURRING) { launchSingleTop = true } },
            )
        }

        composable(
            route = Destination.RECURRING,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            RecurringScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.CATEGORIES,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            CategoryRulesScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.TALANGAN,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            TalanganScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.AUTO_BACKUP,
            enterTransition = { subEnter() },
            popExitTransition = { subExit() },
        ) {
            AutoBackupScreen(
                onSuppressNextLock = onSuppressNextLock,
                onBack = { navController.popBackStack() },
                viewModel = autoBackupViewModel,
            )
        }
    }
            }
        }

    // Full-screen lock overlay above the kept-alive NavHost so tab/scroll/SAF state is preserved across locks.
    if (lockedGate != null) {
        BackHandler(enabled = blindQuickCashActive || lockOverlay != LockOverlayScreen.PIN) {
            if (blindQuickCashActive) {
                blindQuickCashActive = false
                onExitBlindQuickEntry()
            } else if (lockOverlay == LockOverlayScreen.RESET_PIN) {
                lockOverlay = LockOverlayScreen.RECOVERY
            } else if (lockOverlay == LockOverlayScreen.RECOVERY) {
                lockOverlay = LockOverlayScreen.PIN
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        ) {
            if (blindQuickCashActive) {
                BlindQuickCashScreen(
                    onSavedAndExit = {
                        blindQuickCashActive = false
                        onExitBlindQuickEntry()
                    },
                    onCancelExit = {
                        blindQuickCashActive = false
                        onExitBlindQuickEntry()
                    },
                    onUnlockWithPin = {
                        blindQuickCashActive = false
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                when (lockOverlay) {
                    LockOverlayScreen.PIN -> PinGateScreen(
                        state = pinGateState,
                        deepLinkSubtitle = lockedGate.deepLinkSubtitle,
                        biometricAuth = securityViewModel.biometricAuth,
                        onDigit = securityViewModel::appendPinDigit,
                        onBackspace = securityViewModel::backspacePin,
                        onBiometricSuccess = securityViewModel::onBiometricSuccess,
                        onForgotPin = {
                            securityViewModel.refreshAll()
                            lockOverlay = LockOverlayScreen.RECOVERY
                        },
                    )

                    LockOverlayScreen.RECOVERY -> RecoveryVerifyScreen(
                        state = recoveryState,
                        onAnswerChange = securityViewModel::updateRecoveryAnswer,
                        onSubmit = {
                            securityViewModel.submitRecoveryAnswers {
                                lockOverlay = LockOverlayScreen.RESET_PIN
                            }
                        },
                        onEmergencyWipe = {
                            securityViewModel.emergencyWipe(onRestartApp = onRestartApp)
                        },
                        onBack = { lockOverlay = LockOverlayScreen.PIN },
                    )

                    LockOverlayScreen.RESET_PIN -> ChangeOrResetPinScreen(
                        requireCurrentPin = false,
                        onVerifyCurrentPin = securityViewModel::verifyCurrentPin,
                        onCommitNewPin = { newPin ->
                            securityViewModel.resetPinFromRecovery(newPin) {
                                lockOverlay = LockOverlayScreen.PIN
                                Toast.makeText(context, "PIN baru berhasil disimpan.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onBack = { lockOverlay = LockOverlayScreen.RECOVERY },
                    )
                }
            }
        }
    }
    }
            }
        }
        if (gateState !is AppGateState.Locked && gateState !is AppGateState.Loading) {
            BackupRestoreSheetHost(
                state = backupState,
                defaultFileName = backupViewModel.defaultBackupFileName(),
                onSuppressNextLock = onSuppressNextLock,
                onPassphraseChange = backupViewModel::setPassphrase,
                onConfirmPassphraseChange = backupViewModel::setConfirmPassphrase,
                onExportUriPicked = { uri ->
                    backupViewModel.onExportUriPicked(uri) { securityViewModel.refreshAll() }
                },
                onRestoreUriPicked = backupViewModel::onRestoreUriPicked,
                onDecryptPreview = backupViewModel::decryptAndPreview,
                onConfirmRestore = {
                    backupViewModel.confirmRestore {
                        securityViewModel.refreshAll()
                        onSetupRestoreComplete?.invoke()
                        onSetupRestoreComplete = null
                    }
                },
                onDismiss = {
                    onSetupRestoreComplete = null
                    backupViewModel.dismiss()
                },
            )
        }
    }
}

private fun parseEpochDay(isoDate: String): Long? =
    runCatching { LocalDate.parse(isoDate).toEpochDay() }.getOrNull()
