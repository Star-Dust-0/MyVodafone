package io.github.stardust.myvodafone.data.remote

import io.github.stardust.myvodafone.core.network.SharedCookieJar
import io.github.stardust.myvodafone.data.Credentials
import io.github.stardust.myvodafone.data.Jwt
import io.github.stardust.myvodafone.data.LoginError
import io.github.stardust.myvodafone.data.parser.DashboardParser
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Signs in to the operator's own identity service the way the site's own page does, and reads the
 * figures its dashboard shows.
 *
 * <p>The site disables the direct password grant for this client, so the flow is the browser one: an
 * authorization request, the login form it returns, the form post with the number and password, then
 * the code exchanged for tokens. One cookie jar is shared across every step, because the identity
 * service binds the form to the session cookie its own first response set.
 *
 * <p>Every call is read-only; nothing here recharges, transfers, subscribes or changes anything.
 * Nothing here logs the password or a token: the diagnostics keep statuses, URLs with their values
 * masked, and the shape of the headers that were sent.
 */
class VodafoneApiClient @JvmOverloads constructor(
    private val cookieJar: SharedCookieJar = SharedCookieJar(),
    private val planVersion: String? = null,
    private val client: OkHttpClient = defaultClient(cookieJar)
) : AccountSource {

    /**
     * The same client, with redirects followed by the library instead of by hand.
     *
     * <p>The sign-in hops have to be recorded one by one, so they stay on [client], which follows
     * nothing. The token exchange and the two data calls only want the answer at the end of a chain,
     * and they used to ask for that with a header nothing reads. This client shares the connection
     * pool and the cookie jar, so a redirect cannot cost the session it was opened with.
     */
    internal val redirectClient: OkHttpClient = client.newBuilder()
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** One request in the sign-in chain, kept so a failure can be reported precisely. */
    data class Step(val name: String, val status: Int, val url: String, val note: String) {
        fun render(): String = name + ": " + (if (status == 0) "no response" else status.toString()) +
            " · " + url + (if (note.isEmpty()) "" else " · " + note)
    }

    /** The record of one sign-in attempt: statuses and URLs, never the password or any token. */
    class Diagnostics {
        val steps = ArrayList<Step>()
        var blocked = false

        internal fun add(name: String, response: Answer) {
            steps.add(
                Step(
                    name,
                    response.code,
                    describe(response.url),
                    if (response.code == 0) response.note else note(response)
                )
            )
            if (response.code == 555 || response.code == 403) blocked = true
        }

        fun addNote(name: String, note: String) {
            steps.add(Step(name, 0, "", note))
        }

        fun render(): String = steps.joinToString("\n") { it.render() }

        /** URL without query values: the parameter names still help, the session code is not logged. */
        private fun describe(url: String): String {
            val query = url.indexOf('?')
            if (query < 0) return url
            val shown = StringBuilder(url.substring(0, query)).append('?')
            val pairs = url.substring(query + 1).split("&")
            for ((index, pair) in pairs.withIndex()) {
                if (index > 0) shown.append('&')
                val equals = pair.indexOf('=')
                shown.append(if (equals < 0) pair else pair.substring(0, equals) + "=…")
            }
            return shown.toString()
        }

        private fun note(response: Answer): String {
            val note = StringBuilder()
            if (response.contentType.isNotEmpty()) {
                note.append(response.contentType.replace("; charset=utf-8", ""))
            }
            if (response.code in 300..399 && response.location != null) {
                if (note.isNotEmpty()) note.append(", ")
                note.append("redirect")
            }
            if (SignInForm.looksLikeEdgeRejection(response.body)) {
                if (note.isNotEmpty()) note.append(", ")
                note.append("edge rejection page")
            }
            return note.toString()
        }
    }

    /** What one attempt produced: a reading, or the reason it did not. */
    data class Outcome(
        val account: AccountSnapshot? = null,
        val credentials: Credentials? = null,
        val error: LoginError? = null,
        val diagnostics: Diagnostics = Diagnostics()
    ) {
        val ok: Boolean get() = account != null
    }

    /** The reading again with a stored session, refreshing the token when it has aged out. */
    override suspend fun refresh(credentials: Credentials): Outcome = withContext(Dispatchers.IO) {
        val diagnostics = Diagnostics()
        try {
            var current = credentials
            if (expired(current)) {
                // A token that has aged out with nothing to renew it is a session that is over, and
                // asking the network about it only wastes the person's time on a certain failure.
                val refreshToken = current.refreshToken
                    ?: return@withContext Outcome(error = LoginError.SESSION_EXPIRED, diagnostics = diagnostics)
                val token = send("POST", TOKEN_URL, refreshForm(refreshToken), null, true)
                diagnostics.add("token refresh", token)
                current = credentialsFrom(token, current.phone)
                    ?: return@withContext Outcome(
                        error = if (grantRefused(token)) LoginError.SESSION_EXPIRED else LoginError.SERVER,
                        diagnostics = diagnostics
                    )
            }
            val first = readAccount(current, diagnostics)
            // A read refused as unauthenticated, while a refresh token is still held: one exchange,
            // then one retry. A refusal after that is the session, not the connection and not the
            // password, so it is reported as the session it is.
            if (first.error == LoginError.SESSION_EXPIRED && current.refreshToken != null) {
                val token = send("POST", TOKEN_URL, refreshForm(current.refreshToken), null, true)
                diagnostics.add("token refresh", token)
                val renewed = credentialsFrom(token, current.phone)
                    ?: return@withContext Outcome(error = LoginError.SESSION_EXPIRED, diagnostics = diagnostics)
                val retried = readAccount(renewed, diagnostics)
                return@withContext if (retried.error == LoginError.SESSION_EXPIRED) {
                    Outcome(error = LoginError.SESSION_EXPIRED, diagnostics = diagnostics)
                } else {
                    retried
                }
            }
            first
        } catch (offline: IOException) {
            diagnostics.addNote("connection", offline.javaClass.simpleName)
            Outcome(error = LoginError.NETWORK, diagnostics = diagnostics)
        } catch (unexpected: Exception) {
            diagnostics.addNote("unexpected", unexpected.javaClass.simpleName)
            Outcome(error = LoginError.SITE, diagnostics = diagnostics)
        }
    }

    /** Signs in with the number and password, then reads the figures. */
    override suspend fun signIn(phone: String, password: String): Outcome = withContext(Dispatchers.IO) {
        val diagnostics = Diagnostics()
        try {
            val verifier = randomVerifier()
            val state = randomVerifier()
            val authorize = AUTHORIZE_URL +
                "?client_id=" + enc(CLIENT_ID) +
                "&redirect_uri=" + enc(REDIRECT_URI) +
                "&response_type=code&scope=openid" +
                "&code_challenge=" + challenge(verifier) +
                "&code_challenge_method=S256" +
                "&state=" + state

            val login = follow("GET", authorize, null, null, diagnostics, "authorize")
            if (login.code == 0) return@withContext Outcome(error = LoginError.NETWORK, diagnostics = diagnostics)
            if (login.code == 555 || login.code == 403 || SignInForm.looksLikeEdgeRejection(login.body)) {
                diagnostics.blocked = true
                return@withContext Outcome(error = LoginError.BLOCKED, diagnostics = diagnostics)
            }
            if (login.code >= 500) return@withContext Outcome(error = LoginError.SERVER, diagnostics = diagnostics)
            val action = formAction(login.body)
            if (action == null) {
                diagnostics.addNote("login form", "no form action in the page that came back")
                return@withContext Outcome(error = LoginError.SITE, diagnostics = diagnostics)
            }
            diagnostics.addNote(
                "login form",
                "action found" + if (login.body.contains("credentialId")) ", with credentialId" else ""
            )

            val form = formBody(
                hiddenFields(login.body),
                "username=" + enc(phone),
                "password=" + enc(password)
            )
            val posted = send("POST", action, form, null, false)
            diagnostics.add("form post", posted)
            if (posted.code == 0) return@withContext Outcome(error = LoginError.NETWORK, diagnostics = diagnostics)
            if (posted.code == 555 || posted.code == 403 || SignInForm.looksLikeEdgeRejection(posted.body)) {
                diagnostics.blocked = true
                return@withContext Outcome(error = LoginError.BLOCKED, diagnostics = diagnostics)
            }
            if (posted.code >= 500) return@withContext Outcome(error = LoginError.SERVER, diagnostics = diagnostics)

            val code = authorizationCode(posted.location, posted.body)
            if (code == null) {
                if (looksLikeLostSession(posted)) {
                    diagnostics.addNote("code", "the posted form was not matched to a session")
                    return@withContext Outcome(error = LoginError.SESSION, diagnostics = diagnostics)
                }
                // A rejected pair comes back as the login page again, with no redirect.
                val rejected = ERROR_TEXT.matcher(posted.body).find() ||
                    (posted.code == 200 && posted.location == null && formAction(posted.body) != null)
                diagnostics.addNote("code", if (rejected) "the form came back with a sign-in error" else "no code in the reply")
                return@withContext Outcome(
                    error = if (rejected) LoginError.PASSWORD else LoginError.SITE,
                    diagnostics = diagnostics
                )
            }
            diagnostics.addNote("code", "authorization code received")

            val token = send(
                "POST", TOKEN_URL,
                "grant_type=authorization_code" +
                    "&code=" + enc(code) +
                    "&redirect_uri=" + enc(REDIRECT_URI) +
                    "&client_id=" + enc(CLIENT_ID) +
                    "&code_verifier=" + verifier,
                null, true
            )
            diagnostics.add("token exchange", token)
            val credentials = credentialsFrom(token, phone)
            if (credentials == null) {
                // The password step already produced a code, so a refusal here is the exchange, not the password.
                diagnostics.addNote("token exchange", "no access token in the reply")
                return@withContext Outcome(
                    error = if (token.code >= 500) LoginError.SERVER else LoginError.SITE,
                    diagnostics = diagnostics
                )
            }
            readAccount(credentials, diagnostics)
        } catch (offline: IOException) {
            diagnostics.addNote("connection", offline.javaClass.simpleName)
            Outcome(error = LoginError.NETWORK, diagnostics = diagnostics)
        } catch (unexpected: Exception) {
            diagnostics.addNote("unexpected", unexpected.javaClass.simpleName)
            Outcome(error = LoginError.SITE, diagnostics = diagnostics)
        }
    }

    /** Drops every cookie the site set, for a sign-out. */
    fun forgetSession() = cookieJar.clear()

    private suspend fun readAccount(credentials: Credentials, diagnostics: Diagnostics): Outcome {
        var msisdn = Jwt.claim(credentials.accessToken, "msisdn")
        val serviceClass = Jwt.claim(credentials.accessToken, "serviceClassCode")
        val ratePlan = Jwt.claim(credentials.accessToken, "ratePlanCode")
        // The account identifiers live inside the token's userInfo object; the typed number is the fallback.
        if (msisdn == null) msisdn = credentials.phone
        if (msisdn == null) {
            diagnostics.addNote("token claims", "no msisdn in the token and no number to fall back on")
            return Outcome(error = LoginError.SITE, diagnostics = diagnostics)
        }
        val number = msisdn

        // The plan record does not depend on the usage report, so it is asked for at the same time: the
        // reading waits for both instead of paying for two round trips one after the other.
        return coroutineScope {
            val plan = if (serviceClass != null) {
                async { fetchPlan(credentials.accessToken, serviceClass, diagnostics) }
            } else {
                null
            }

            // The edge insists on a specific header set for these calls; try the closest-to-the-page
            // shape first and step through the remaining ordinary variants, recording each answer.
            val usage = fetchUsage(credentials.accessToken, number, credentials.phone, diagnostics)
            when {
                usage == null -> return@coroutineScope Outcome(error = LoginError.NETWORK, diagnostics = diagnostics)
                usage.code == 0 -> return@coroutineScope Outcome(error = LoginError.NETWORK, diagnostics = diagnostics)
                // A read with a token the service no longer accepts is an ended session. It is never
                // the password: this call never sent one.
                usage.code == 401 -> return@coroutineScope Outcome(error = LoginError.SESSION_EXPIRED, diagnostics = diagnostics)
                // The edge refusing the client is a wall to route around, not an ended session.
                usage.code == 403 || usage.code == 555 -> return@coroutineScope Outcome(error = LoginError.BLOCKED, diagnostics = diagnostics)
                usage.code >= 500 -> return@coroutineScope Outcome(error = LoginError.SERVER, diagnostics = diagnostics)
                usage.code >= 400 -> return@coroutineScope Outcome(error = LoginError.SITE, diagnostics = diagnostics)
            }

            val planBody = plan?.await() ?: ""
            // What the two payloads actually looked like, with the line's number and the session's
            // token taken out: the only way the next tariff quirk is fixed from a copied dialog.
            diagnostics.addNote("usage shape", RedactedPayload.summarize(usage.body))
            diagnostics.addNote("plan shape", RedactedPayload.summarize(planBody))
            val account = DashboardParser.parse(usage.body, planBody, credentials.phone, number, ratePlan)
            if (account == null) {
                diagnostics.addNote("figures", "the usage report did not contain the expected entries")
                return@coroutineScope Outcome(error = LoginError.SITE, diagnostics = diagnostics)
            }
            Outcome(account = account, credentials = credentials, diagnostics = diagnostics)
        }
    }

    /** Steps through the ordinary header shapes until the edge answers the usage report. */
    private fun fetchUsage(token: String, msisdn: String, typed: String?, diagnostics: Diagnostics): Answer? {
        var usage: Answer? = null
        for ((index, variant) in VARIANTS.withIndex()) {
            val headers = dataHeaders(token, msisdn, variant, typed)
            val number = if (variant.endsWith("typed-number") && typed != null) typed else msisdn
            usage = send(
                "GET",
                USAGE_URL + "?bucket.product.publicIdentifier=" + enc(number) + "&@type=aggregated",
                null, headers, true
            )
            diagnostics.add("usage report ($variant)", usage)
            diagnostics.addNote("request headers", usage.sent)
            diagnostics.addNote("msisdn", shape(number))
            if (usage.code != 555 && usage.code != 403 && !SignInForm.looksLikeEdgeRejection(usage.body)) return usage
            if (index == VARIANTS.size - 1) {
                diagnostics.blocked = true
                return usage
            }
        }
        return usage
    }

    /**
     * The plan record, which is optional: a miss leaves the reading intact and the plan name falls
     * back to the rate plan code inside the token.
     *
     * <p>The old build pinned a build number into this path ("?v=26.12.17.1_production"), which is a
     * value the site changes without telling anyone. The plain path is asked first; the version, when
     * the caller captured one from the site, is only a fallback.
     */
    private fun fetchPlan(token: String, serviceClass: String?, diagnostics: Diagnostics): String {
        if (serviceClass == null) return ""
        // The record endpoint is behind the same edge as the usage report, which refuses a call that
        // arrives without the session's own bearer token.
        val headers = linkedMapOf(
            "Authorization" to "Bearer $token",
            "Accept" to "application/json",
            "Referer" to SITE_ORIGIN + "/spa/myHome",
            "Origin" to SITE_ORIGIN
        )
        val plain = send("GET", PLAN_URL + enc(serviceClass), null, headers, true)
        diagnostics.add("plan record", plain)
        if (plain.code == 200 && plain.body.isNotBlank()) return plain.body
        // A data SIM's service class answers on the Arabic record when the English one is empty, and
        // the record is the only place that names the plan for it.
        val arabic = send("GET", PLAN_URL_AR + enc(serviceClass), null, headers, true)
        diagnostics.add("plan record (ar)", arabic)
        if (arabic.code == 200 && arabic.body.isNotBlank()) return arabic.body
        val version = planVersion
        if (version != null) {
            val versioned = send("GET", PLAN_URL + enc(serviceClass) + "?v=" + enc(version), null, headers, true)
            diagnostics.add("plan record (versioned)", versioned)
            if (versioned.code == 200 && versioned.body.isNotBlank()) return versioned.body
        }
        return ""
    }

    /** The ordinary header set a page on the site sends with one of these calls. */
    private fun dataHeaders(token: String, msisdn: String, variant: String, typed: String?): Map<String, String> {
        val headers = linkedMapOf(
            "Authorization" to "Bearer $token",
            "msisdn" to if (variant.endsWith("typed-number") && typed != null) typed else msisdn,
            "clientId" to "WebsiteConsumer",
            "Accept" to "application/json",
            "Referer" to SITE_ORIGIN + "/spa/myHome",
            "Accept-Language" to "ar-EG,ar;q=0.9,en;q=0.8"
        )
        if (!variant.endsWith("no-content-type")) headers["Content-Type"] = "application/json"
        if (variant.contains("origin")) headers["Origin"] = SITE_ORIGIN
        return headers
    }

    private fun credentialsFrom(token: Answer, phone: String): Credentials? {
        if (token.code != 200) return null
        return try {
            val json = org.json.JSONObject(token.body)
            val access = json.optString("access_token", "")
            if (access.isEmpty()) {
                null
            } else {
                val expires = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000L
                Credentials(phone, access, json.optString("refresh_token", "").ifEmpty { null }, expires)
            }
        } catch (notJson: Exception) {
            null
        }
    }

    private fun refreshForm(refreshToken: String): String =
        "grant_type=refresh_token&refresh_token=" + enc(refreshToken) + "&client_id=" + enc(CLIENT_ID)

    /** Follows redirects by hand so every hop is recorded and the code can be read from Location. */
    private fun follow(
        method: String,
        url: String,
        form: String?,
        headers: Map<String, String>?,
        diagnostics: Diagnostics,
        label: String
    ): Answer {
        var response = send(method, url, form, headers, false)
        var hop = 1
        while (response.code in 300..399 && response.location != null && hop <= 5) {
            response = send("GET", resolve(response.url, response.location), null, headers, false)
            hop++
        }
        diagnostics.add(label, response)
        return response
    }

    private fun send(
        method: String,
        url: String,
        form: String?,
        headers: Map<String, String>?,
        followRedirects: Boolean
    ): Answer {
        val request = requestOf(method, url, form, headers)
            ?: return Answer(0, "", null, url, "", "malformed URL", "")
        val sent = describeRequest(request)
        // The hop-by-hop reader needs every answer, so it stays on the client that follows nothing.
        val engine = if (followRedirects) redirectClient else client
        return try {
            engine.newCall(request).execute().use { response ->
                Answer(
                    code = response.code,
                    body = readBody(response),
                    location = response.header("Location"),
                    url = url,
                    contentType = response.header("Content-Type") ?: "",
                    note = "",
                    sent = sent
                )
            }
        } catch (offline: IOException) {
            Answer(0, "", null, url, "", offline.javaClass.simpleName, "")
        }
    }

    /**
     * One request, built apart from the call so a test can read exactly what would go on the wire.
     *
     * <p>Nothing here adds a header the site does not use: the old `X-No-Redirect` was read by no
     * one, and following redirects is a property of the client that runs the call, not of a header.
     */
    internal fun requestOf(
        method: String,
        url: String,
        form: String?,
        headers: Map<String, String>?
    ): Request? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        val builder = Request.Builder().url(parsed)
        for ((name, value) in headers ?: emptyMap()) builder.header(name, value)
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(formBodyOf(form ?: ""))
            else -> builder.method(method, null)
        }
        return builder.build()
    }

    private fun readBody(response: Response): String {
        val body = response.body ?: return ""
        return body.byteStream().use { stream ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val room = MAX_BODY_BYTES - buffer.size()
                if (room <= 0) break
                val count = stream.read(chunk, 0, minOf(chunk.size, room))
                if (count <= 0) break
                buffer.write(chunk, 0, count)
            }
            buffer.toString("UTF-8")
        }
    }

    /** The headers this request carries, with the token and the number reduced to their shape. */
    private fun describeRequest(request: Request): String =
        request.headers.joinToString(" | ") { header ->
            val value = when {
                header.first.equals("Authorization", true) ->
                    if (header.second.startsWith("Bearer ")) "Bearer …" else "…"
                header.first.equals("msisdn", true) -> shape(header.second)
                else -> header.second
            }
            header.first + ": " + value
        }

    /** A description of the number's form without printing it. */
    private fun shape(number: String?): String {
        if (number == null) return "none"
        val prefix = when {
            number.startsWith("20") -> "20"
            number.startsWith("0") -> "0"
            else -> "other"
        }
        return number.length.toString() + " digits starting " + prefix
    }

    private fun resolve(base: String, location: String?): String {
        if (location == null) return base
        val resolved = base.toHttpUrlOrNull()?.resolve(location)
        return resolved?.toString() ?: location
    }

    private fun formAction(html: String?): String? = SignInForm.formAction(html)

    private fun formBody(vararg parts: String): String = parts.filter { it.isNotEmpty() }.joinToString("&")

    private fun hiddenFields(html: String?): String = SignInForm.hiddenFields(html)

    private fun authorizationCode(location: String?, body: String?): String? =
        SignInForm.authorizationCode(location, body)

    /** A posted form that no longer matches the session cookie comes back as their own error page. */
    private fun looksLikeLostSession(posted: Answer): Boolean {
        if (posted.code != 400 && posted.code != 403) return false
        val lower = posted.body.lowercase()
        return lower.contains("it's not you") || lower.contains("its not you") ||
            lower.contains("cookie") || lower.contains("oops")
    }

    private fun expired(credentials: Credentials): Boolean =
        System.currentTimeMillis() > credentials.expiresAt - 60_000L

    /**
     * Whether a token refresh was refused because the grant is gone rather than because the service
     * had a bad moment: `400`/`401`, or the `invalid_grant` answer the identity service sends.
     */
    private fun grantRefused(token: Answer): Boolean =
        token.code == 400 || token.code == 401 ||
            token.body.contains("invalid_grant", ignoreCase = true) ||
            token.body.contains("invalid_token", ignoreCase = true)

    private fun randomVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64Url.encode(bytes)
    }

    private fun challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64Url.encode(digest)
    }

    internal data class Answer(
        val code: Int,
        val body: String,
        val location: String?,
        val url: String,
        val contentType: String,
        val note: String,
        val sent: String
    )

    companion object {
        /**
         * The form body for text this class built with [enc].
         *
         * <p>The values are percent-encoded once, when the form text is built, so they go in through
         * `addEncoded`: `add` would encode the percent signs a second time (`@` -> `%40` -> `%2540`)
         * and the identity service would then compare a corrupted password and a corrupted
         * `redirect_uri` against the real ones and refuse a correct sign-in.
         */
        internal fun formBodyOf(form: String): FormBody {
            val body = FormBody.Builder()
            for (field in form.split('&').filter { it.isNotEmpty() }) {
                val equals = field.indexOf('=')
                val name = if (equals < 0) field else field.substring(0, equals)
                val value = if (equals < 0) "" else field.substring(equals + 1)
                body.addEncoded(name, value)
            }
            return body.build()
        }

        /** Percent-encodes one value exactly once; every form and query string is built with it. */
        internal fun enc(value: String?): String = URLEncoder.encode(value ?: "", "UTF-8")

        private const val REALM = "https://web.vodafone.com.eg/auth/realms/vf-realm"
        private const val AUTHORIZE_URL = REALM + "/protocol/openid-connect/auth"
        private const val TOKEN_URL = REALM + "/protocol/openid-connect/token"
        private const val CLIENT_ID = "website"
        private const val REDIRECT_URI = "https://web.vodafone.com.eg/spa/myHome"
        private const val USAGE_URL = "https://web.vodafone.com.eg/services/dxl/usage/usageConsumptionReport"
        private const val PLAN_URL = "https://web.vodafone.com.eg/o/VodafoneDDLRecordRest/records/get/en/233987/PlanID/"
        private const val PLAN_URL_AR = "https://web.vodafone.com.eg/o/VodafoneDDLRecordRest/records/get/ar/233987/PlanID/"
        private const val SITE_ORIGIN = "https://web.vodafone.com.eg"
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024

        /** Fifteen seconds: long enough for a slow network, short enough not to leave the app waiting. */
        private const val TIMEOUT_SECONDS = 15L

        private const val BROWSER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; SM-S721B) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/126.0.0.0 Mobile Safari/537.36"

        private val VARIANTS = arrayOf("page", "page+origin", "page+typed-number", "page+no-content-type")

        private val ANY_FORM = Pattern.compile("<form[^>]*action=\"([^\"]+)\"[^>]*>", Pattern.CASE_INSENSITIVE)
        private val INPUT = Pattern.compile("<input([^>]*)>", Pattern.CASE_INSENSITIVE)
        private val NAME = Pattern.compile("name=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE)
        private val VALUE = Pattern.compile("value=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE)
        private val TYPE = Pattern.compile("type=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE)
        private val CODE = Pattern.compile("[?&]code=([^&\"'#\\s]+)")
        private val ERROR_TEXT = Pattern.compile(
            "kc-error-message|invalid username or password|invalid_grant|" +
                "خطأ في اسم المستخدم|اسم المستخدم أو كلمة المرور غير صحيحة|بيانات الدخول غير صحيحة",
            Pattern.CASE_INSENSITIVE
        )

        /** The one client this app uses: no redirects followed by the library, so every hop is recorded. */
        fun defaultClient(jar: SharedCookieJar): OkHttpClient = OkHttpClient.Builder()
            .cookieJar(jar)
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(TIMEOUT_SECONDS * 2, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder().header("User-Agent", BROWSER_AGENT).build()
                )
            }
            .build()
    }
}

/**
 * A structural summary of one payload, safe to copy out of the diagnostics dialog.
 *
 * <p>A tariff quirk can only be fixed from the shape the operator really sends, and the payload that
 * carries it also carries the line's number and the session's token. This keeps what explains the
 * shape: the type codes, the key names, the units, where the validity object sits, and what its dates
 * and figures look like. It drops what identifies the line: a value that is only digits becomes a
 * placeholder, a long opaque string is replaced by its length, and a key that names a token, a number
 * or an identifier never prints its value at all.
 */
internal object RedactedPayload {

    private const val LIMIT = 1800

    /**
     * Deep enough for the deepest object the report nests (entry, bucket, balance, value, validity),
     * because the whole point of the summary is the level where the unit and the date are written.
     */
    private const val MAX_DEPTH = 14
    private const val MAX_ITEMS = 3

    private val DIGITS = Regex("^\\+?\\d[\\d\\s-]*$")
    private val DATE_LIKE = Regex("^\\d{4}-\\d{2}-\\d{2}.*$|^\\d{2}[/-]\\d{2}[/-]\\d{4}.*$")
    private val SECRET_KEY =
        Regex("(token|password|secret|authorization|msisdn|phone|subscriber|identifier)", RegexOption.IGNORE_CASE)

    /** The shape of one response body: never a value that could identify the line. */
    fun summarize(body: String?): String {
        val text = body?.trim().orEmpty()
        if (text.isEmpty()) return "empty"
        val parsed: Any = try {
            when {
                text.startsWith("[") -> JSONArray(text)
                text.startsWith("{") -> JSONObject(text)
                else -> return "not JSON · " + text.length + " chars"
            }
        } catch (broken: Exception) {
            return "unreadable · " + text.length + " chars"
        }
        val out = StringBuilder()
        render(parsed, out, 0)
        return if (out.length > LIMIT) out.substring(0, LIMIT) + "…" else out.toString()
    }

    private fun render(value: Any?, out: StringBuilder, depth: Int) {
        when (value) {
            is JSONObject -> renderObject(value, out, depth)
            is JSONArray -> renderArray(value, out, depth)
            else -> out.append(scalar(value))
        }
    }

    private fun renderObject(obj: JSONObject, out: StringBuilder, depth: Int) {
        if (depth >= MAX_DEPTH) {
            out.append("{…}")
            return
        }
        out.append('{')
        var first = true
        for (key in obj.keys()) {
            if (!first) out.append(", ")
            first = false
            out.append(key).append('=')
            if (SECRET_KEY.containsMatchIn(key)) {
                out.append("⟨redacted⟩")
                continue
            }
            render(obj.opt(key), out, depth + 1)
        }
        out.append('}')
    }

    /** An array is written as its length and its first few items, so a long list cannot fill the card. */
    private fun renderArray(array: JSONArray, out: StringBuilder, depth: Int) {
        out.append('[').append(array.length()).append("]:{")
        if (depth >= MAX_DEPTH) return
        val shown = Math.min(array.length(), MAX_ITEMS)
        for (i in 0 until shown) {
            if (i > 0) out.append(", ")
            render(array.opt(i), out, depth + 1)
        }
        if (array.length() > shown) out.append(", …")
        out.append('}')
    }

    private fun scalar(value: Any?): String {
        if (value == null || value == JSONObject.NULL) return "null"
        return when (value) {
            is Boolean -> value.toString()
            is Number -> number(value)
            else -> text(value.toString())
        }
    }

    private fun number(value: Number): String {
        val amount = value.toDouble()
        return if (amount == Math.rint(amount)) amount.toLong().toString()
        else String.format(Locale.US, "%.1f", amount)
    }

    private fun text(value: String): String = when {
        value.isEmpty() -> "\"\""
        DIGITS.matches(value) -> "⟨number⟩"
        DATE_LIKE.matches(value) -> "\"" + value + "\""
        value.length > 40 -> "⟨" + value.length + " chars⟩"
        else -> "\"" + value + "\""
    }
}
