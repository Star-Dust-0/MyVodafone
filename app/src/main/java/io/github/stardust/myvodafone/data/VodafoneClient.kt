package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.data.parser.DashboardParser
import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import kotlinx.coroutines.runBlocking

/**
 * The synchronous face of the network client, for the screens that still call it from their own
 * background thread.
 *
 * <p>Every request is made by [VodafoneApiClient]; this class only adapts it to the blocking call the
 * current activity makes and keeps the diagnostics type it renders. Phase 2 replaces these call sites
 * with the repository and the view models, and this adapter goes with them.
 */
class VodafoneClient {

    /** The record of one attempt: statuses and URLs, never the password or any token. */
    class Diagnostics internal constructor(private val text: String) {
        fun render(): String = text
    }

    /** What one attempt produced. */
    class Result(
        @JvmField val account: AccountSnapshot?,
        @JvmField val error: LoginError?,
        @JvmField val credentials: Credentials?,
        @JvmField val diagnostics: Diagnostics
    ) {
        fun ok(): Boolean = account != null
    }

    private val api = VodafoneApiClient()

    fun signIn(phone: String, password: String): Result =
        runBlocking { api.signIn(phone, password) }.asResult()

    fun refresh(credentials: Credentials): Result =
        runBlocking { api.refresh(credentials) }.asResult()

    private fun VodafoneApiClient.Outcome.asResult(): Result =
        Result(account, error, credentials, Diagnostics(diagnostics.render()))

    companion object {
        /** Parses a dashboard the WebView fallback captured, so both routes read figures the same way. */
        @JvmStatic
        fun accountFrom(usageJson: String?, planJson: String?, phone: String?, msisdn: String?): AccountSnapshot? =
            DashboardParser.parse(usageJson, planJson, phone, msisdn, null)

        /** Drops every cookie the site set, for a sign-out. */
        @JvmStatic
        fun forgetSession() {
            VodafoneApiClient().forgetSession()
        }
    }
}
