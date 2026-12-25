package io.github.stardust.myvodafone.domain.model

/**
 * One line the app is signed in to, as it is kept between launches.
 *
 * <p>Only tokens are held here; the password is never stored anywhere. The label is what the person
 * called the line ("خطي", "راوتر البيت", "شريحة الداتا"), and it is what the switcher shows.
 */
data class SavedLine(
    val id: String,
    val label: String,
    val phone: String,
    val accessToken: String,
    val refreshToken: String?,
    val expiresAt: Long,
    val lineType: LineType,
    val addedAt: Long
) {
    fun expired(now: Long = System.currentTimeMillis()): Boolean = now > expiresAt - 60_000L

    /** The same line with a token the site has just renewed. */
    fun renewed(access: String, refresh: String?, expires: Long): SavedLine =
        copy(accessToken = access, refreshToken = refresh ?: refreshToken, expiresAt = expires)
}
