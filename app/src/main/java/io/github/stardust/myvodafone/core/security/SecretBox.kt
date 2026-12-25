package io.github.stardust.myvodafone.core.security

/**
 * Seals text with a key the device holds, so a stored session is useless to anyone who copies the
 * file off the phone.
 *
 * <p>Kept as an interface so the store that uses it can be tested on a plain JVM, where the Android
 * keystore does not exist.
 */
interface SecretBox {
    /** Returns the sealed text, or null when it could not be sealed. */
    fun seal(plain: String): String?

    /** Returns the text inside a sealed value, or null when it cannot be opened. */
    fun open(stored: String): String?

    /** Forgets the key, which makes every sealed value unreadable. */
    fun reset()
}
