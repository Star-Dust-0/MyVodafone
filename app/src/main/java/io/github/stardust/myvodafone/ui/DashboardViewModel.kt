package io.github.stardust.myvodafone.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.stardust.myvodafone.core.security.MultiSessionStore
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
        val diagnostics: String = "",
        val showDiagnostics: Boolean = false,
        /** How many sign-ins have completed in this process, so the sign-in screen knows to move on. */
        val signInCount: Int = 0,
        /** What the line spent on each of the last days, for the chart on the plan tab. */
        val usage: List<DailyUsage> = emptyList(),
        /** The mean of those days, or null while there is nothing to average. */
        val usageAverage: Double? = null,
        /** The allowance the history belongs to, so the chart is drawn in the right unit. */
        val usageBucket: QuotaBucket? = null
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
    private val store: MultiSessionStore = MultiSessionStore.forContext(application)
    private val cache: AccountCache = AccountCache.forContext(application)
    private val history: UsageHistoryRepository = UsageHistoryRepository.forContext(application)
    private val widgets: WidgetStore = WidgetStore.forContext(application)
    private val api = VodafoneApiClient()
    private val repository = AccountRepository(api, viewModelScope)

    val preferences: SettingsRepository get() = settings

    init {
        // v1.0.4 kept one session in its own file; carry it over before anything reads the store.
        store.migrateFromV1IfNeeded(
            legacy = { MultiSessionStore.legacyPayload(application) },
            forget = { MultiSessionStore.forgetLegacy(application) }
        )
        if (DemoData.enabled()) {
            // Debug builds only: the screens are exercised on an emulator without a real line.
            val account = DemoData.account()
            _state.value = UiState(account = account, firstLoad = false)
            keep(account)
        } else {
            val snapshot = store.load()
            val cached = cache.load()
            _state.value = _state.value.copy(
                account = cached,
                lines = snapshot.lines,
                activeLineId = snapshot.activeLineId,
                firstLoad = cached == null
            )
            keep(cached)
            if (snapshot.lines.isNotEmpty()) refresh()
        }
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
                _state.value = _state.value.copy(lines = snapshot.lines, activeLineId = snapshot.activeLineId)
            } else if (credentials != null) {
                // Not written to disk, but still the session this process reads with.
                ephemeralCredentials = credentials
            }
            cache.save(account)
            _state.value = _state.value.copy(
                account = account,
                busy = false,
                firstLoad = false,
                failure = null,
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
                _state.value = _state.value.copy(
                    busy = false,
                    firstLoad = false,
                    failure = outcome.error,
                    diagnostics = outcome.diagnostics.render()
                )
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
            cache.save(account)
            _state.value = _state.value.copy(
                account = account,
                busy = false,
                firstLoad = false,
                failure = null
            )
            keep(account)
        }
    }

    /** Switches which line the screens read. */
    fun selectLine(id: String) {
        val snapshot = store.setActive(id)
        // A session for another line is not this line's session.
        ephemeralCredentials = null
        _state.value = _state.value.copy(
            lines = snapshot.lines,
            activeLineId = snapshot.activeLineId,
            account = null,
            firstLoad = true
        )
        cache.clear()
        refresh()
    }

    fun removeLine(id: String) {
        val snapshot = store.remove(id)
        if (snapshot.lines.isEmpty()) ephemeralCredentials = null
        _state.value = _state.value.copy(
            lines = snapshot.lines,
            activeLineId = snapshot.activeLineId,
            account = if (snapshot.lines.isEmpty()) null else _state.value.account
        )
        if (snapshot.lines.isEmpty()) cache.clear()
    }

    /** Forgets the session on this phone, for a sign-out. */
    fun signOut() {
        store.clear()
        cache.clear()
        ephemeralCredentials = null
        api.forgetSession()
        _state.value = UiState(lines = emptyList(), firstLoad = false)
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
        cache.save(account)
        val current = _state.value
        val active = current.lines.firstOrNull { it.id == current.activeLineId } ?: current.lines.firstOrNull()
        var lines = current.lines
        var activeId = current.activeLineId
        if (active != null && active.lineType != account.lineType) {
            val snapshot = store.saveLine(active.copy(lineType = account.lineType))
            lines = snapshot.lines
            activeId = snapshot.activeLineId
        }
        _state.value = current.copy(
            account = account,
            busy = false,
            firstLoad = false,
            failure = null,
            lines = lines,
            activeLineId = activeId,
            signInCount = current.signInCount + 1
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
        _state.value = _state.value.copy(lines = snapshot.lines, activeLineId = snapshot.activeLineId)
    }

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
}
