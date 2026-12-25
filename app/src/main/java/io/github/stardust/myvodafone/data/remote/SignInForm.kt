package io.github.stardust.myvodafone.data.remote

import io.github.stardust.myvodafone.data.Jwt
import java.net.URLEncoder
import java.util.regex.Pattern

/**
 * The small parsing steps the browser sign-in chain depends on, kept in one place so the client and
 * its tests read the same rules.
 */
object SignInForm {
    private val FORM = Pattern.compile(
        "<form[^>]*id=\"kc-form-login\"[^>]*action=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE
    )
    private val ANY_FORM = Pattern.compile("<form[^>]*action=\"([^\"]+)\"[^>]*>", Pattern.CASE_INSENSITIVE)
    private val INPUT = Pattern.compile("<input([^>]*)>", Pattern.CASE_INSENSITIVE)
    private val NAME = Pattern.compile("name=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE)
    private val VALUE = Pattern.compile("value=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE)
    private val TYPE = Pattern.compile("type=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE)
    private val CODE = Pattern.compile("[?&]code=([^&\"'#\\s]+)")

    /** The login form's own action URL, so the post goes where the site's page would send it. */
    @JvmStatic
    fun formAction(html: String?): String? {
        if (html == null) return null
        val login = FORM.matcher(html)
        if (login.find()) return unescape(login.group(1))
        val any = ANY_FORM.matcher(html)
        while (any.find()) {
            val action = unescape(any.group(1))
            if (action.contains("login-actions")) return action
        }
        return null
    }

    /** The form's hidden fields, which carry the session the identity service binds the post to. */
    @JvmStatic
    fun hiddenFields(html: String?): String {
        val fields = StringBuilder()
        val inputs = INPUT.matcher(html ?: "")
        while (inputs.find()) {
            val attributes = inputs.group(1) ?: ""
            val type = TYPE.matcher(attributes)
            if (!type.find() || !type.group(1).equals("hidden", true)) continue
            val name = NAME.matcher(attributes)
            if (!name.find()) continue
            val value = VALUE.matcher(attributes)
            val field = name.group(1)
            if (field == "username" || field == "password") continue
            if (fields.isNotEmpty()) fields.append('&')
            fields.append(enc(field)).append('=').append(enc(if (value.find()) unescape(value.group(1)) else ""))
        }
        return fields.toString()
    }

    /** The code arrives either in the redirect's Location or in a page that carries it. */
    @JvmStatic
    fun authorizationCode(location: String?, body: String?): String? {
        if (location != null) {
            val match = CODE.matcher(location)
            if (match.find()) return match.group(1)
        }
        val match = CODE.matcher(body ?: "")
        return if (match.find()) match.group(1) else null
    }

    /** Their edge answers a refused client with an HTML rejection page, not a clean status. */
    @JvmStatic
    fun looksLikeEdgeRejection(body: String?): Boolean {
        if (body.isNullOrEmpty()) return false
        val lower = body.lowercase()
        return lower.contains("request rejected") ||
            lower.contains("the requested url was rejected") ||
            lower.contains("support id") ||
            lower.contains("access denied") ||
            (lower.contains("<html") && lower.contains("blocked"))
    }

    /** A claim inside the access token, without verifying it: the app only reads its own numbers. */
    @JvmStatic
    fun claim(jwt: String?, name: String): String? = Jwt.claim(jwt, name)

    private fun unescape(value: String?): String = (value ?: "").replace("&amp;", "&")

    private fun enc(value: String?): String = URLEncoder.encode(value ?: "", "UTF-8")
}
