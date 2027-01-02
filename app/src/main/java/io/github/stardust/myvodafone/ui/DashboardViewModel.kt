package io.github.stardust.myvodafone.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.stardust.myvodafone.BuildConfig
import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.core.security.SavedAccountMeta
import io.github.stardust.myvodafone.core.security.SavedAccountsIndex
import io.github.stardust.myvodafone.core.update.AppUpdater
import io.github.stardust.myvodafone.core.update.UpdateState
import io.github.stardust.myvodafone.DemoData
import io.github.stardust.myvodafone.data.Credentials
import io.github.stardust.myvodafone.data.LoginError
import io.github.stardust.myvodafone.data.local.AccountCache
import io.github.stardust.myvodafone.data.local.WidgetSnapshot
import io.github.stardust.myvodafone.data.local.WidgetStore
import io.github.stardust.myvodafone.data.local.history.DailyUsage
import io.github.stardust.myvodafone.data.local.history.UsageHistoryRepository
import io.github.stardust.myvodafone.data.local.history.UsageStats
import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import io.github.stardust.myvodafone.data.repository.AccountRepository
import io.github.stardust.myvodafone.data.settings.SettingsRepository
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import io.github.stardust.myvodafone.domain.model.SavedLine
import io.github.stardust.myvodafone.widget.AllowanceWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Everything the screens read, in one place.
 *
 * <p>One reading at a time, from one line at a time, held as state the screens observe. The cache
 * fills the screens on launch so there is never an empty page where figures used to be, and a
 * refresh replaces them in place.
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    data class UiState(
        val account: AccountSnapshot? = null,
        val lines: List<SavedLine> = emptyList(),
        val activeLineId: String? = null,
        val busy: Boolean = false,
        val firstLoad: Boolean = true,
        val failure: LoginError? = null,
        /**
         * A failure of a dashboard read that left the last reading on screen. Kept apart from
         * [failure] so a transient refresh error does not follow the person to the sign-in screen,
         * and a sign-in error does not follow them back to the dashboard.
         */
        val refreshFailure: LoginError? = null,
        /** The line whose session just ended, so the sign-in screen can fill its number in. */
        val expiredLine: SavedAccountMeta? = null,
        /** Moves every time a session ends and no session is left behind, so navigation can react. */
        val sessionInvalidatedCount: Int = 0,
        /** A newer release is out, said as a dot rather than a dialog. */
        val updateBadge: Boolean = false,
        val diagnostics: String = "",
        val showDiagnostics: Boolean = false,
        /** How many sign-ins have completed in this process, so the sign-in screen knows to move on. */
        val signInCount: Int = 0,
        /** What the line spent on each of the last days, for the chart on the plan tab. */
        val usage: List<DailyUsage> = emptyList(),
        /** The mean of those days, or null while there is nothing to average. */
        val usageAverage: Double? = null,
        /** The allowance the history belongs to, so the chart is drawn in the right unit. */
        val usageBucket: QuotaBucket? = null,
        /**
         * The numbers the app remembers, without their passwords, for the sign-in screen. They
         * outlive a sign-out: what a sign-out forgets is the session, not the number.
         */
        val savedAccounts: List<SavedAccountMeta> = emptyList()
    ) {
        val signedIn: Boolean get() = account != null || lines.isNotEmpty()
        val lineLabel: String get() = lines.firstOrNull { it.id == activeLineId }?.label ?: "خطي"
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /**
     * A session for a sign-in the person asked not to keep. It lives as long as this process, so a
     * refresh still reads the figures instead of returning quietly because there is no saved line.
     */
    private var ephemeralCredentials: Credentials? = null

    private val settings: SettingsRepository = SettingsRepository.forContext(application)
    private val savedAccountsIndex: SavedAccountsIndex = SavedAccountsIndex.forContext(application)
    private val store: MultiSessionStore = MultiSessionStore.forContext(application)
    private val cache: AccountCache = AccountCache.forContext(application)
    private val history: UsageHistoryRepository = UsageHistoryRepository.forContext(application)
    private val widgets: WidgetStore = WidgetStore.forContext(application)
    private val api = VodafoneApiClient()
    private val repository = AccountRepository(api, viewModelScope)

    val preferences: SettingsRepository get() = settings

    /** What the updater is doing, so the update sheet draws the state instead of guessing it. */
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var downloadJob: Job? = null

    /** The release the sheet is offering, kept so a cancelled download can go back to it. */
    private var offeredUpdate: UpdateState.Available? = null

    init {
        // v1.0.4 kept one session in its own file; carry it over before anything reads the store.
        store.migrateFromV1IfNeeded(
            legacy = { MultiSessionStore.legacyPayload(application) },
            forget = { MultiSessionStore.forgetLegacy(application) }
        )
        // The saved numbers the sign-in screen draws: the index itself, plus every line the session
        // store already holds, so upgrading from v2.0.2 does not cost the person their numbers.
        val snapshot = store.load()
        var saved = savedAccountsIndex.list()
        for (line in snapshot.lines) {
            if (saved.none { it.id == line.id }) {
                saved = savedAccountsIndex.upsert(line.phone, line.label, line.lineType, line.addedAt)
            }
        }
        if (DemoData.enabled()) {
            // Debug builds only: the screens are exercised on an emulator without a real line.
            val account = DemoData.account()
            _state.value = UiState(account = account, firstLoad = false, savedAccounts = saved)
            keep(account)
        } else {
            // The reading belongs to the line it came from, so the app opens on the active line's own
            // figures rather than on whichever line was read last.
            val cached = cache.load(snapshot.activeLineId ?: snapshot.lines.firstOrNull()?.id)
            _state.value = _state.value.copy(
                account = cached,
                lines = snapshot.lines,
                activeLineId = snapshot.activeLineId,
                firstLoad = cached == null,
                savedAccounts = saved
            )
            keep(cached)
            if (snapshot.lines.isNotEmpty()) refresh()
        }
        // An installer that has already been applied has no reason to keep the device's space.
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { AppUpdater.cleanStaleApks(application) }
        }
        // Once a day, quietly: a dot when there is a new release, and never a dialog nobody asked for.
        checkForUpdatesQuietly()
    }

    /** Signs in with the number and password the person typed, and keeps the line under its label. */
    fun signIn(phone: String, password: String, label: String) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, failure = null)
        viewModelScope.launch {
            val outcome = repository.signIn(phone, password).await()
            val account = outcome.account
            if (account == null) {
                _state.value = _state.value.copy(
                    busy = false,
                    failure = outcome.error ?: LoginError.SITE,
                    diagnostics = outcome.diagnostics.render()
                )
                return@launch
            }
            val credentials = outcome.credentials
            if (credentials != null && settings.remember) {
                ephemeralCredentials = null
                val line = SavedLine(
                    id = credentials.phone,
                    label = label.ifBlank { "خطي" },
                    phone = credentials.phone,
                    accessToken = credentials.accessToken,
                    refreshToken = credentials.refreshToken,
                    expiresAt = credentials.expiresAt,
                    lineType = account.lineType,
                    addedAt = System.currentTimeMillis()
                )
                val snapshot = store.saveLine(line)
                val saved = savedAccountsIndex.upsert(credentials.phone, line.label, account.lineType)
                _state.value = _state.value.copy(
                    lines = snapshot.lines,
                    activeLineId = snapshot.activeLineId,
                    savedAccounts = saved
                )
            } else if (credentials != null) {
                // Not written to disk, but still the session this process reads with.
                ephemeralCredentials = credentials
            }
            cache.save(credentials?.phone ?: account.phone, account)
            _state.value = _state.value.copy(
                account = account,
                busy = false,
                firstLoad = false,
                failure = null,
                refreshFailure = null,
                expiredLine = null,
                diagnostics = "",
                signInCount = _state.value.signInCount + 1
            )
            // The history and the widget draw from the first reading too, not only from a refresh.
            keep(account)
        }
    }

    /** Reads the figures again with the line on screen. */
    fun refresh() {
        val line = activeLine()
        // A session the person chose not to keep is still the one this process signs in with.
        val credentials = line?.let { credentialsOf(it) } ?: ephemeralCredentials ?: return
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch {
            val outcome = repository.refresh(credentials).await()
            val account = outcome.account
            if (account == null) {
                onRefreshFailed(line, outcome)
                return@launch
            }
            val renewed = outcome.credentials
            if (renewed != null) {
                if (line == null) {
                    ephemeralCredentials = renewed
                } else {
                    val snapshot = store.saveLine(
                        line.copy(
                            accessToken = renewed.accessToken,
                            refreshToken = renewed.refreshToken ?: line.refreshToken,
                            expiresAt = renewed.expiresAt,
                            lineType = account.lineType
                        )
                    )
                    _state.value = _state.value.copy(lines = snapshot.lines, activeLineId = snapshot.activeLineId)
                }
            }
            cache.save(line?.id ?: account.phone, account)
            // A reading is a use of this number, and it is the reading that knows what kind of line
            // it is: the saved index follows both without touching a name the person typed.
            val saved = if (line != null) {
                savedAccountsIndex.upsert(line.phone, "", account.lineType)
            } else {
                _state.value.savedAccounts
            }
            _state.value = _state.value.copy(
                account = account,
                busy = false,
                firstLoad = false,
                failure = null,
                refreshFailure = null,
                savedAccounts = saved
            )
            keep(account)
        }
    }

    /**
     * A refresh that produced no reading.
     *
     * <p>An ended session signs that one line out cleanly: its dead token and its reading go, the
     * number stays saved, and the app moves to the sign-in screen with the number already filled in.
     * Anything else - offline, the operator's server, the edge refusing the client - keeps the last
     * reading on screen and says so in a line the person can retry or dismiss.
     */
    private fun onRefreshFailed(line: SavedLine?, outcome: VodafoneApiClient.Outcome) {
        val error = outcome.error ?: LoginError.SITE
        val current = _state.value
        if (error == LoginError.SESSION_EXPIRED) {
            val expiry = SessionLifecycle.expire(
                current = current,
                lineId = line?.id,
                store = store,
                index = savedAccountsIndex,
                cache = cache,
                diagnostics = outcome.diagnostics.render()
            )
            ephemeralCredentials = null
            api.forgetSession()
            if (line != null) widgets.remove(line.id)
            _state.value = expiry.state
            updateWidgets()
            return
        }
        _state.value = SessionLifecycle.afterTransientFailure(
            current = current,
            error = error,
            diagnostics = outcome.diagnostics.render()
        )
    }

    /** Switches which line the screens read. */
    fun selectLine(id: String) {
        val snapshot = store.setActive(id)
        // A session for another line is not this line's session.
        ephemeralCredentials = null
        // The line's own reading is already here, so a switch shows figures instead of a shimmer and
        // the read that follows only corrects them.
        val cached = cache.load(id)
        _state.value = _state.value.copy(
            lines = snapshot.lines,
            activeLineId = snapshot.activeLineId,
            account = cached,
            firstLoad = cached == null,
            failure = null,
            refreshFailure = null,
            savedAccounts = savedAccountsIndex.touch(id)
        )
        if (cached != null) keep(cached)
        refresh()
    }

    fun removeLine(id: String) {
        val snapshot = store.remove(id)
        if (snapshot.lines.isEmpty()) ephemeralCredentials = null
        cache.clear(id)
        widgets.remove(id)
        _state.value = _state.value.copy(
            lines = snapshot.lines,
            activeLineId = snapshot.activeLineId,
            account = if (snapshot.lines.isEmpty()) null else _state.value.account
        )
        updateWidgets()
    }

    /** Forgets the session on this phone, for a sign-out. */
    fun signOut() {
        store.clear()
        cache.clearAll()
        // A widget is not allowed to outlive the session it draws: it says so until the next sign-in.
        widgets.removeAll()
        ephemeralCredentials = null
        api.forgetSession()
        // The sessions go; the numbers stay, so the next sign-in is a password and not a number too.
        _state.value = UiState(lines = emptyList(), firstLoad = false, savedAccounts = _state.value.savedAccounts)
        updateWidgets()
    }

    /** Dismisses the dashboard's warning line about a read that failed without ending the session. */
    fun clearRefreshFailure() {
        if (_state.value.refreshFailure != null) {
            _state.value = _state.value.copy(refreshFailure = null)
        }
    }

    /** The sign-in screen has taken the number of the line whose session ended. */
    fun consumeExpiredLine() {
        if (_state.value.expiredLine != null) {
            _state.value = _state.value.copy(expiredLine = null)
        }
    }

    /**
     * Coming back to the app.
     *
     * <p>Opening the app the next morning from the recent list does not run the launch code, so this
     * is what notices a session that died overnight: an old reading, or a token that has already
     * expired, is read again, which either brings fresh figures or moves cleanly to the sign-in screen.
     */
    fun onAppResumed() {
        val current = _state.value
        if (!SessionLifecycle.shouldRefreshOnResume(current, activeLine(), settings.autoRefresh)) return
        refresh()
    }

    /**
     * Shows a reading the WebView captured, without asking the services again.
     *
     * <p>It counts as a completed sign-in, because that is what it is: the sign-in screen waits for
     * that count to move, and v2.0.0 left the person sitting on it with the dialog closed. It also
     * writes back the line type the reading settled on, because the session usually arrives before
     * the reading does and the line was saved with the default one.
     */
    fun adoptReading(account: AccountSnapshot) {
        val activeForCache = _state.value.lines.firstOrNull { it.id == _state.value.activeLineId }
        cache.save(activeForCache?.id ?: account.phone, account)
        val current = _state.value
        val active = current.lines.firstOrNull { it.id == current.activeLineId } ?: current.lines.firstOrNull()
        var lines = current.lines
        var activeId = current.activeLineId
        if (active != null && active.lineType != account.lineType) {
            val snapshot = store.saveLine(active.copy(lineType = account.lineType))
            lines = snapshot.lines
            activeId = snapshot.activeLineId
        }
        val saved = savedAccountsIndex.upsert(account.phone, active?.label.orEmpty(), account.lineType)
        _state.value = current.copy(
            account = account,
            busy = false,
            firstLoad = false,
            failure = null,
            lines = lines,
            activeLineId = activeId,
            signInCount = current.signInCount + 1,
            savedAccounts = saved
        )
        keep(account)
    }

    fun toggleDiagnostics() {
        _state.value = _state.value.copy(showDiagnostics = !_state.value.showDiagnostics)
    }

    /** Keeps a session the WebView captured, so a refresh after the page sign-in works. */
    fun adoptSession(credentials: Credentials, label: String) {
        val line = SavedLine(
            id = credentials.phone,
            label = label.ifBlank { "خطي" },
            phone = credentials.phone,
            accessToken = credentials.accessToken,
            refreshToken = credentials.refreshToken,
            expiresAt = credentials.expiresAt,
            lineType = LineType.FLEX,
            addedAt = System.currentTimeMillis()
        )
        val snapshot = store.saveLine(line)
        val saved = savedAccountsIndex.upsert(credentials.phone, line.label, LineType.FLEX)
        _state.value = _state.value.copy(
            lines = snapshot.lines,
            activeLineId = snapshot.activeLineId,
            savedAccounts = saved
        )
    }

    /** True when this number is a line the app already holds a session for. */
    fun hasActiveSession(id: String): Boolean = _state.value.lines.any { it.id == id }

    /** Renames a saved number, on the line itself too when that line is a session the app keeps. */
    fun renameSavedAccount(id: String, newLabel: String) {
        val saved = savedAccountsIndex.rename(id, newLabel)
        val line = _state.value.lines.firstOrNull { it.id == id }
        if (line == null) {
            _state.value = _state.value.copy(savedAccounts = saved)
            return
        }
        val snapshot = store.saveLine(line.copy(label = newLabel.trim().ifBlank { line.label }))
        _state.value = _state.value.copy(
            lines = snapshot.lines,
            activeLineId = snapshot.activeLineId,
            savedAccounts = saved
        )
    }

    /** Drops a saved number, and the session under it when one is open. */
    fun removeSavedAccount(id: String) {
        val saved = savedAccountsIndex.remove(id)
        if (_state.value.lines.none { it.id == id }) {
            _state.value = _state.value.copy(savedAccounts = saved)
            return
        }
        val snapshot = store.remove(id)
        cache.clear(id)
        widgets.remove(id)
        if (snapshot.lines.isEmpty()) {
            ephemeralCredentials = null
        }
        _state.value = _state.value.copy(
            lines = snapshot.lines,
            activeLineId = snapshot.activeLineId,
            account = if (snapshot.lines.isEmpty()) null else _state.value.account,
            savedAccounts = saved
        )
        updateWidgets()
    }

    /** Asks GitHub for the latest release and says what it means for this build. */
    fun checkForUpdates(force: Boolean = false) {
        if (!force && _updateState.value is UpdateState.Checking) return
        _updateState.value = UpdateState.Checking
        viewModelScope.launch {
            val result = AppUpdater.check(BuildConfig.VERSION_NAME)
            offeredUpdate = result as? UpdateState.Available
            _updateState.value = result
            // The dot and the sheet agree: a release the quiet check found is the one the sheet offers.
            _state.value = _state.value.copy(updateBadge = result is UpdateState.Available)
        }
    }

    /**
     * The once-a-day check nobody asked for: no sheet, no dialog, only a dot when there is something.
     *
     * <p>It keeps the last time it ran, so opening the app ten times in a morning costs one request.
     */
    private fun checkForUpdatesQuietly() {
        val now = System.currentTimeMillis()
        val last = settings.lastUpdateCheckMillis()
        if (last > 0L && now - last < UPDATE_CHECK_INTERVAL_MS) return
        settings.updateLastUpdateCheck(now)
        viewModelScope.launch {
            val result = runCatching { AppUpdater.check(BuildConfig.VERSION_NAME) }.getOrNull() ?: return@launch
            val available = result as? UpdateState.Available
            offeredUpdate = available ?: offeredUpdate
            _state.value = _state.value.copy(updateBadge = available != null)
        }
    }

    /** Redraws every widget after the sessions behind them changed. */
    private fun updateWidgets() {
        viewModelScope.launch {
            runCatching { AllowanceWidget().updateAll(getApplication()) }
        }
    }

    /** Downloads the offered release into the app's cache, reporting progress as it goes. */
    fun startUpdateDownload() {
        val available = offeredUpdate ?: return
        if (downloadJob?.isActive == true) return
        val context = getApplication<Application>()
        _updateState.value = UpdateState.Downloading(available.latestVersion, null, 0L, available.apkSizeBytes)
        downloadJob = viewModelScope.launch {
            try {
                val file = AppUpdater.downloadApk(context, available) { done, total ->
                    _updateState.value = UpdateState.Downloading(
                        latestVersion = available.latestVersion,
                        progress = if (total > 0) done.toFloat() / total else null,
                        downloadedBytes = done,
                        totalBytes = total
                    )
                }
                _updateState.value = UpdateState.ReadyToInstall(available.latestVersion, file)
            } catch (cancelled: CancellationException) {
                // The person asked for it to stop: the offer is still there to start again from.
                _updateState.value = available
                throw cancelled
            } catch (failed: Exception) {
                _updateState.value = UpdateState.Error(
                    failed.message ?: "التحديث ماقدرش ينزل. جرّب تاني."
                )
            }
        }
    }

    fun cancelUpdateDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _updateState.value = offeredUpdate ?: UpdateState.Idle
    }

    /** Clears a failed check so the next visit to the sheet asks again instead of showing the error. */
    fun resetUpdateError() {
        if (_updateState.value is UpdateState.Error) _updateState.value = UpdateState.Idle
    }

    /** The APK waiting to be installed, when the sheet has one. */
    fun readyApk(): File? = (_updateState.value as? UpdateState.ReadyToInstall)?.apkFile

    private fun activeLine(): SavedLine? {
        val current = _state.value
        return current.lines.firstOrNull { it.id == current.activeLineId } ?: current.lines.firstOrNull()
    }

    /**
     * Keeps what a reading says: today's figures in the history, the chart that comes from it, and the
     * copy a widget draws. Called for every reading that reaches the screens, from the cache on launch
     * and from a refresh afterwards.
     */
    private fun keep(account: AccountSnapshot?) {
        if (account == null) return
        val lineId = _state.value.activeLineId ?: account.phone
        widgets.save(lineId, WidgetSnapshot.of(_state.value.lineLabel, account))
        viewModelScope.launch {
            runCatching { history.record(lineId, account) }
            val bucket = account.primaryBucket() ?: return@launch
            var points = runCatching { history.daily(lineId, bucket.type) }.getOrDefault(emptyList())
            if (points.isEmpty() && DemoData.enabled()) {
                // Debug builds only: the emulator has one day of readings, so a week is seeded for the
                // chart to have something to draw. Nothing like this runs in a release build.
                runCatching { history.seedDemoWeek(lineId, bucket) }
                points = runCatching { history.daily(lineId, bucket.type) }.getOrDefault(emptyList())
            }
            _state.value = _state.value.copy(
                usage = points,
                usageAverage = UsageStats.average(points),
                usageBucket = bucket
            )
        }
    }

    private fun credentialsOf(line: SavedLine) =
        Credentials(line.phone, line.accessToken, line.refreshToken, line.expiresAt)

    private companion object {
        /** A day between the quiet update checks. */
        const val UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}
