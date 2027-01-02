package io.github.stardust.myvodafone.data;

/** Why a sign-in or a dashboard read did not produce figures. */
public enum LoginError {
    /** The number is not a valid 11-digit local mobile number. */
    NUMBER,
    /** The site rejected the number and password pair. */
    PASSWORD,
    /** The phone has no working connection right now. */
    NETWORK,
    /** The site answered, but not in a shape this build understands. */
    SITE,
    /** The site is reachable but failing on its side. */
    SERVER,
    /** Their edge refused the client outright, which is not a wrong password. */
    BLOCKED,
    /** The sign-in page lost the session it set, so the posted form could not be matched to it. */
    SESSION,
    /**
     * The session the app held is over: the token aged out with nothing to renew it, the identity
     * service refused the refresh, or the read was refused as unauthenticated. This is not a wrong
     * password, so it must not be said as one: the person has to sign in again.
     */
    SESSION_EXPIRED
}
