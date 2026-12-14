package com.nijika21.yourmoney.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.ui.cashentry.CatatScreen
import com.nijika21.yourmoney.ui.cashentry.CatatViewModel
import com.nijika21.yourmoney.ui.detail.TransactionSheetHost
import com.nijika21.yourmoney.ui.detail.TransactionSheetViewModel
import com.nijika21.yourmoney.ui.diagnostics.DiagnosticsScreen
import com.nijika21.yourmoney.ui.diagnostics.DiagnosticsViewModel
import com.nijika21.yourmoney.ui.dompet.DompetScreen
import com.nijika21.yourmoney.ui.dompet.DompetViewModel
import com.nijika21.yourmoney.ui.dompet.ReconcileSheetHost
import com.nijika21.yourmoney.ui.dompet.WalletDetailSheetHost
import com.nijika21.yourmoney.ui.home.HomeScreen
import com.nijika21.yourmoney.ui.home.HomeViewModel
import com.nijika21.yourmoney.ui.lainnya.LainnyaScreen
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

@Composable
fun YourMoneyNavGraph(
    onOpenListenerSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit = {},
    onOpenUsageAccessSettings: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    openReminderSignal: Int = 0,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val reminderPromptViewModel: ReminderPromptViewModel = hiltViewModel()
    val reminderPromptState by reminderPromptViewModel.uiState.collectAsStateWithLifecycle()
    val dompetViewModel: DompetViewModel = hiltViewModel()

    LaunchedEffect(openReminderSignal) {
        if (openReminderSignal > 0) {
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

            val riwayatViewModel: RiwayatViewModel = hiltViewModel()
            val riwayatState by riwayatViewModel.uiState.collectAsStateWithLifecycle()
            val riwayatPaged = riwayatViewModel.pagedItems.collectAsLazyPagingItems()

            val tabs = NavTab.entries
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
            val scope = rememberCoroutineScope()
            var fabMenuOpen by remember { mutableStateOf(false) }

            val anySheetOpen = sheetState.terbuka || walletSheetState.terbuka || reconcileState.terbuka

            BackHandler(enabled = fabMenuOpen || pagerState.currentPage != 0) {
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

            Box(Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 3,
                    userScrollEnabled = !anySheetOpen && !fabMenuOpen,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (tabs[page]) {
                        NavTab.HOME -> HomeScreen(
                            state = homeState,
                            pendingReminderCount = reminderPromptState.pendingCount,
                            onOpenReminder = { navController.navigate(Destination.REMINDER_SETTINGS) },
                            onOpenTransaction = sheetViewModel::open,
                            onAnswerDuplicate = homeViewModel::answerDuplicate,
                            onOpenUnmatched = { id -> navController.navigate(Destination.catat(unmatchedId = id)) },
                            bottomBarClearance = bottomBarClearance,
                        )

                        NavTab.RIWAYAT -> RiwayatScreen(
                            state = riwayatState,
                            pagedItems = riwayatPaged,
                            onSelectPeriod = riwayatViewModel::setPeriod,
                            onStepPeriod = riwayatViewModel::stepPeriod,
                            onQueryChange = riwayatViewModel::setQuery,
                            onToggleWallet = riwayatViewModel::toggleWallet,
                            onToggleJenis = riwayatViewModel::toggleJenis,
                            onTransactionClick = sheetViewModel::open,
                            onOpenMonthlySummary = { ym ->
                                navController.navigate(Destination.ringkasanBulanan(ym)) {
                                    launchSingleTop = true
                                }
                            },
                            onDismissMonthlyBanner = riwayatViewModel::dismissMonthlyBanner,
                            bottomBarClearance = bottomBarClearance,
                        )

                        NavTab.DOMPET -> DompetScreen(
                            state = dompetState,
                            onOpenWallet = dompetViewModel::openWallet,
                            onSamakanSaldo = dompetViewModel::openReconcile,
                            bottomBarClearance = bottomBarClearance,
                        )

                        NavTab.LAINNYA -> LainnyaScreen(
                            reminderTime = reminderPromptState.reminderTime,
                            pendingDaysCount = reminderPromptState.pendingCount,
                            onOpenReminderSettings = {
                                navController.navigate(Destination.REMINDER_SETTINGS) { launchSingleTop = true }
                            },
                            onOpenReminderQueue = {
                                navController.navigate(Destination.REMINDER_QUEUE) { launchSingleTop = true }
                            },
                            onOpenReminderPrompt = {
                                navController.navigate(Destination.REMINDER_PROMPT) { launchSingleTop = true }
                            },
                            onOpenDiagnostics = {
                                navController.navigate(Destination.DIAGNOSTICS) { launchSingleTop = true }
                            },
                            bottomBarClearance = bottomBarClearance,
                        )
                    }
                }

                YourMoneyBottomNavOverlay(
                    selectedTab = tabs[pagerState.targetPage.coerceIn(0, tabs.lastIndex)],
                    pagerPosition = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    pendingReminderCount = reminderPromptState.pendingCount,
                    fabMenuOpen = fabMenuOpen,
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

                // Sheets hosted outside HorizontalPager so background swipes stay disabled cleanly.
                TransactionSheetHost(
                    state = sheetState,
                    catatanDraft = catatanDraft,
                    onSetNominal = sheetViewModel::setNominal,
                    onSetBiayaAdmin = sheetViewModel::setBiayaAdmin,
                    onSambungkanPindah = sheetViewModel::sambungkanPindah,
                    onCatatan = sheetViewModel::setCatatan,
                    onSetWallet = sheetViewModel::setWalletId,
                    onSetWaktu = sheetViewModel::setWaktu,
                    onSimpanPerubahan = sheetViewModel::simpanPerubahan,
                    onDismiss = sheetViewModel::dismiss,
                    onBuangPerubahan = sheetViewModel::buangPerubahan,
                    onHapus = sheetViewModel::hapus,
                )

                WalletDetailSheetHost(
                    state = walletSheetState,
                    onSaldoAwalInput = dompetViewModel::setSaldoAwalInput,
                    onSimpanSaldoAwal = dompetViewModel::simpanSaldoAwal,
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
                    navController.navigate(Destination.catat(dateEpochDay = epochDay)) {
                        launchSingleTop = true
                    }
                },
                onTidakAdaPengeluaran = {
                    navController.navigate(Destination.REMINDER_KONFIRMASI_NOL) {
                        launchSingleTop = true
                    }
                },
                onSnooze = { minutes ->
                    reminderPromptViewModel.snooze(minutes) {
                        navController.popBackStack()
                    }
                },
                onOpenAntrean = {
                    navController.navigate(Destination.REMINDER_QUEUE) {
                        launchSingleTop = true
                    }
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

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                vm.refreshPermissions()
            }

            PengaturanPengingatScreen(
                state = settingsState,
                onSetTime = vm::setReminderTime,
                onSetVibrateMax = vm::setVibrateMaxMinutes,
                onSetRepeatInterval = vm::setRepeatIntervalMinutes,
                onSetSnoozePreset = vm::setSnoozePreset,
                onToggleBlacklist = vm::toggleBlacklist,
                onTestReminder = vm::testReminderNow,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onKembali = { navController.popBackStack() },
            )
        }

        composable(
            route = Destination.CATAT,
            arguments = listOf(
                navArgument("unmatchedId") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("dateEpochDay") {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument("nonTunai") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("initialJenis") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
            enterTransition = {
                slideInVertically(tween(YourMoneyMotion.MODAL_ENTER_MS, easing = YourMoneyMotion.EmphasizedDecelerate)) { it } +
                    fadeIn(tween(YourMoneyMotion.COLOR_MS))
            },
            popExitTransition = {
                slideOutVertically(tween(YourMoneyMotion.MODAL_EXIT_MS, easing = YourMoneyMotion.EmphasizedAccelerate)) { it } +
                    fadeOut(tween(220))
            },
        ) {
            val viewModel: CatatViewModel = hiltViewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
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

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                viewModel.refreshListenerState()
            }

            DiagnosticsScreen(
                state = state,
                onOpenListenerSettings = onOpenListenerSettings,
                onClearDiscovered = viewModel::clearDiscovered,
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
                onSharePdf = {},
                onSamakanSaldo = {
                    dompetViewModel.openReconcile()
                    navController.popBackStack(Destination.MAIN, inclusive = false)
                },
                onBack = { navController.popBackStack() },
            )
        }
    }
}

private fun parseEpochDay(isoDate: String): Long? =
    runCatching { LocalDate.parse(isoDate).toEpochDay() }.getOrNull()
