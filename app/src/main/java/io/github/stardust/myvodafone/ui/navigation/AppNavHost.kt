package io.github.stardust.myvodafone.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.stardust.myvodafone.BuildConfig
import io.github.stardust.myvodafone.core.format.LoginMessages
import io.github.stardust.myvodafone.core.format.PhoneNumbers
import io.github.stardust.myvodafone.data.LoginError
import io.github.stardust.myvodafone.ui.DashboardViewModel
import io.github.stardust.myvodafone.core.update.AppUpdater
import io.github.stardust.myvodafone.core.update.InstallLaunchResult
import io.github.stardust.myvodafone.ui.components.AboutSheet
import io.github.stardust.myvodafone.ui.components.DashboardShimmer
import io.github.stardust.myvodafone.ui.components.LineSwitcherSheet
import io.github.stardust.myvodafone.ui.components.PrivacyDialog
import io.github.stardust.myvodafone.ui.components.RecoveryScreen
import io.github.stardust.myvodafone.ui.components.UpdateSheet
import io.github.stardust.myvodafone.ui.screens.home.HomeScreen
import io.github.stardust.myvodafone.ui.screens.more.MoreScreen
import io.github.stardust.myvodafone.ui.screens.plan.PlanScreen
import io.github.stardust.myvodafone.ui.screens.services.ServicesScreen
import io.github.stardust.myvodafone.ui.screens.signin.BrowserSignInDialog
import io.github.stardust.myvodafone.ui.screens.signin.SignInScreen
import io.github.stardust.myvodafone.ui.screens.site.SiteWebViewScreen
import io.github.stardust.myvodafone.widget.WidgetPin
import io.github.stardust.myvodafone.work.UsageSyncWorker

/** The site pages the app opens for anything that changes the account. */
object SitePages {
    const val HOME = "https://web.vodafone.com.eg/spa/myHome"
    const val PORTAL = "https://web.vodafone.com.eg/"
    const val RECHARGE = "https://web.vodafone.com.eg/spa/recharge"
    const val TRANSFER = "https://web.vodafone.com.eg/spa/balanceTransfer"
    const val STORES = "https://web.vodafone.com.eg/en/store-locator"
    const val FAMILY = "https://web.vodafone.com.eg/spa/familySharing"
    const val PLAN = "https://web.vodafone.com.eg/spa/myPlan"

    /** Pages that change the account, so closing them means the figures are worth reading again. */
    val CHANGING = setOf("/spa/recharge", "/spa/balanceTransfer", "/spa/myHome", "/spa/myPlan")
}

private object Routes {
    const val SIGN_IN = "signin"
    const val DASHBOARD = "dashboard"
    const val SITE = "site?url={url}&title={title}"

    fun site(url: String, title: String): String =
        "site?url=" + Uri.encode(url) + "&title=" + Uri.encode(title)
}

/**
 * Where the app is: the sign-in screen, the dashboard, or the operator's own page.
 *
 * <p>The sign-in screen and the dashboard are the two states of the app; the site is a place the
 * person goes and comes back from, so it is a destination of its own and closing it returns to
 * whatever was underneath.
 */
@Composable
fun AppNavHost(viewModel: DashboardViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val preferences = viewModel.preferences
    val nav = rememberNavController()
    val context = LocalContext.current
    var browserSignIn by remember { mutableStateOf(false) }
    var browserPhone by remember { mutableStateOf("") }
    var switchLines by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    // Both the sign-in screen and المزيد open the same two sheets, so there is one of each.
    var showUpdate by remember { mutableStateOf(false) }

    fun openSite(url: String, title: String) {
        nav.navigate(Routes.site(url, title))
    }

    // Coming back to the app is a moment worth checking: a session that died overnight is noticed
    // here, on the screen the person is actually looking at, instead of when they next pull to refresh.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onAppResumed() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(
            navController = nav,
            startDestination = if (state.signedIn) Routes.DASHBOARD else Routes.SIGN_IN
        ) {
            composable(Routes.SIGN_IN) {
                SignInScreen(
                    busy = state.busy,
                    failure = LoginMessages.of(state.failure),
                    diagnostics = state.diagnostics,
                    showDiagnostics = state.showDiagnostics,
                    rememberMe = preferences.remember,
                    savedAccounts = state.savedAccounts,
                    activeSessionIds = state.lines.map { it.id }.toSet(),
                    prefillAccount = state.expiredLine,
                    onPrefillConsumed = viewModel::consumeExpiredLine,
                    updateBadge = state.updateBadge,
                    onSignIn = { phone, password, label ->
                        viewModel.signIn(phone, password, label)
                    },
                    onRememberMeChanged = preferences::updateRemember,
                    onBrowserSignIn = { phone ->
                        // The page signs in to the number typed here; without it the captured session
                        // had no line to belong to.
                        browserPhone = phone
                        browserSignIn = true
                    },
                    onForgotPassword = { openSite(SitePages.PORTAL, "نسيت كلمة المرور؟") },
                    onSignUp = { openSite(SitePages.PORTAL, "تسجيل حساب جديد") },
                    onToggleDiagnostics = viewModel::toggleDiagnostics,
                    onSelectSavedAccount = { saved ->
                        // Its session is still open, so this is a switch, not a sign-in.
                        viewModel.selectLine(saved.id)
                        nav.navigate(Routes.DASHBOARD) { popUpTo(Routes.SIGN_IN) { inclusive = true } }
                    },
                    onRenameSavedAccount = viewModel::renameSavedAccount,
                    onRemoveSavedAccount = viewModel::removeSavedAccount,
                    onOpenAbout = { showAbout = true },
                    onOpenUpdate = { showUpdate = true }
                )
                // A sign-in that landed moves the app on. The guard is the count of completed sign-ins,
                // not "is there an account": someone opening this screen from المزيد already has one.
                val enteredAt = remember { state.signInCount }
                androidx.compose.runtime.LaunchedEffect(state.signInCount) {
                    if (state.signInCount > enteredAt) {
                        nav.navigate(Routes.DASHBOARD) { popUpTo(Routes.SIGN_IN) { inclusive = true } }
                    }
                }
            }

            composable(Routes.DASHBOARD) {
                // A session that has ended moves the app to the sign-in screen and leaves no dashboard
                // behind to come back to. The count is what changes, not the account: a dashboard read
                // can be empty for a dozen harmless reasons and none of them should sign anyone out.
                val invalidatedAt = remember { state.sessionInvalidatedCount }
                LaunchedEffect(state.sessionInvalidatedCount) {
                    if (state.sessionInvalidatedCount > invalidatedAt) {
                        nav.navigate(Routes.SIGN_IN) { popUpTo(Routes.DASHBOARD) { inclusive = true } }
                    }
                }
                val account = state.account
                when {
                    account == null && state.busy -> DashboardShimmer()
                    // No reading and none coming: say why, and offer the two ways forward.
                    account == null -> RecoveryScreen(
                        message = LoginMessages.of(state.failure) ?: "مش قادرين نعرض بياناتك دلوقتي.",
                        busy = state.busy,
                        onRetry = {
                            if (state.lines.isEmpty()) {
                                nav.navigate(Routes.SIGN_IN) { popUpTo(Routes.DASHBOARD) { inclusive = true } }
                            } else {
                                viewModel.refresh()
                            }
                        },
                        onSignOut = {
                            viewModel.signOut()
                            nav.navigate(Routes.SIGN_IN) { popUpTo(Routes.DASHBOARD) { inclusive = true } }
                        }
                    )
                    else -> DashboardScaffold(
                        moreBadge = state.updateBadge,
                        home = { insets ->
                            HomeScreen(
                                account = account,
                                lineLabel = state.lineLabel,
                                busy = state.busy,
                                linesCount = state.lines.size,
                                refreshError = LoginMessages.of(state.refreshFailure),
                                onDismissError = viewModel::clearRefreshFailure,
                                onOpenBrowserSignIn = if (state.refreshFailure == LoginError.BLOCKED) {
                                    { browserPhone = account.phone; browserSignIn = true }
                                } else null,
                                onRefresh = viewModel::refresh,
                                onSwitchLine = { switchLines = true },
                                onManagePlan = { openSite(SitePages.PLAN, "إدارة الباقة") },
                                onCharge = { openSite(SitePages.RECHARGE, "شحن الرصيد") },
                                onTransfer = { openSite(SitePages.TRANSFER, "تحويل الرصيد") },
                                onNearestStore = { openSite(SitePages.STORES, "محدد الفروع") },
                                onOpenSite = { openSite(SitePages.HOME, "موقع ڤودافون") },
                                insets = insets
                            )
                        },
                        plan = { insets ->
                            PlanScreen(
                                account = account,
                                onManagePlan = { openSite(SitePages.PLAN, "إدارة الباقة") },
                                insets = insets,
                                history = state.usage,
                                average = state.usageAverage,
                                unit = state.usageBucket?.unit
                            )
                        },
                        services = { insets ->
                            ServicesScreen(
                                account = account,
                                onCharge = { openSite(SitePages.RECHARGE, "شحن الرصيد") },
                                onTransfer = { openSite(SitePages.TRANSFER, "تحويل الرصيد") },
                                onNearestStore = { openSite(SitePages.STORES, "محدد الفروع") },
                                onFamilySharing = { openSite(SitePages.FAMILY, "مشاركة العائلة") },
                                insets = insets
                            )
                        },
                        more = { insets ->
                            MoreScreen(
                                account = account,
                                lines = state.lines,
                                activeId = state.activeLineId,
                                themeMode = preferences.themeMode.collectAsStateWithLifecycle().value,
                                dynamicColor = preferences.dynamicColor,
                                autoRefresh = preferences.autoRefresh,
                                notifications = preferences.notifications,
                                diagnostics = state.diagnostics,
                                version = BuildConfig.VERSION_NAME,
                                updateBadge = state.updateBadge,
                                onRefresh = viewModel::refresh,
                                onOpenSite = { openSite(SitePages.HOME, "موقع ڤودافون") },
                                onNearestStore = { openSite(SitePages.STORES, "محدد الفروع") },
                                onSelectLine = viewModel::selectLine,
                                onRemoveLine = viewModel::removeLine,
                                onAddLine = {
                                    nav.navigate(Routes.SIGN_IN) { popUpTo(Routes.DASHBOARD) { inclusive = false } }
                                },
                                onThemeMode = preferences::setThemeMode,
                                onDynamicColor = preferences::updateDynamicColor,
                                onAutoRefresh = { enabled ->
                                    preferences.updateAutoRefresh(enabled)
                                    // The switch is the schedule: off cancels the work, on puts it back.
                                    if (enabled) UsageSyncWorker.schedule(context) else UsageSyncWorker.cancel(context)
                                },
                                onNotifications = preferences::updateNotifications,
                                // Debug builds only: the screen test and a device check need a way
                                // to ask for the widget that does not depend on dragging it out of
                                // the launcher's sheet.
                                onPinWidget = if (io.github.stardust.myvodafone.BuildConfig.DEBUG) {
                                    { WidgetPin.request(context) }
                                } else null,
                                onPrivacy = { showPrivacy = true },
                                onAbout = { showAbout = true },
                                onCheckUpdate = { showUpdate = true },
                                onSignOut = {
                                    viewModel.signOut()
                                    nav.navigate(Routes.SIGN_IN) { popUpTo(Routes.DASHBOARD) { inclusive = true } }
                                },
                                insets = insets
                            )
                        }
                    )
                }
            }

            composable(
                route = Routes.SITE,
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType }
                )
            ) { entry ->
                val url = entry.arguments?.getString("url") ?: SitePages.HOME
                val title = entry.arguments?.getString("title") ?: "موقع ڤودافون"
                SiteWebViewScreen(
                    startUrl = url,
                    title = title,
                    onClose = { visited ->
                        nav.popBackStack()
                        if (visited.any { it in SitePages.CHANGING }) viewModel.refresh()
                    }
                )
            }
        }

        if (browserSignIn) {
            BrowserSignInDialog(
                phone = browserPhone.ifBlank { state.lines.firstOrNull()?.phone ?: "" },
                onAccount = { account ->
                    browserSignIn = false
                    viewModel.adoptReading(account)
                },
                onSession = { credentials ->
                    viewModel.adoptSession(credentials, state.lineLabel)
                },
                onProblem = { },
                onDismiss = { browserSignIn = false }
            )
        }

        if (showPrivacy) PrivacyDialog(onDismiss = { showPrivacy = false })
        if (showAbout) {
            AboutSheet(
                version = BuildConfig.VERSION_NAME,
                onCheckUpdates = {
                    showAbout = false
                    showUpdate = true
                },
                onOpenPrivacy = {
                    showAbout = false
                    showPrivacy = true
                },
                onOpenGitHub = { openUrl(context, AppUpdater.REPO_URL) },
                onDismiss = { showAbout = false }
            )
        }
        if (showUpdate) {
            UpdateSheet(
                state = updateState,
                onCheck = { viewModel.checkForUpdates(force = true) },
                onDownload = viewModel::startUpdateDownload,
                onCancelDownload = viewModel::cancelUpdateDownload,
                onInstall = {
                    val apk = viewModel.readyApk()
                    if (apk == null) InstallLaunchResult.Failed else AppUpdater.installApk(context, apk)
                },
                onOpenReleases = { openUrl(context, AppUpdater.RELEASES_URL) },
                onDismiss = {
                    showUpdate = false
                    viewModel.resetUpdateError()
                }
            )
        }

        if (switchLines) {
            LineSwitcherSheet(
                lines = state.lines,
                activeId = state.activeLineId,
                onSelect = { line ->
                    switchLines = false
                    viewModel.selectLine(line.id)
                },
                onAddLine = {
                    switchLines = false
                    nav.navigate(Routes.SIGN_IN)
                },
                onDismiss = { switchLines = false }
            )
        }
    }
}

/** Opens a page in whatever browser the phone has, for the two addresses that are not the operator's. */
private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
