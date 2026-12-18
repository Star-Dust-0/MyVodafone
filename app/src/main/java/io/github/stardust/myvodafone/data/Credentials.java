package io.github.stardust.myvodafone.data;

/** What the app keeps between launches: the refresh token, never the password. */
public final class Credentials {
    public final String phone;
    public final String accessToken;
    public final String refreshToken;
    public final long expiresAt;

    public Credentials(String phone, String accessToken, String refreshToken, long expiresAt) {
        this.phone = phone;
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresAt = expiresAt;
    }

    Credentials withToken(String access, String refresh, long expires) {
        return new Credentials(phone, access, refresh, expires);
    }

    boolean expired() {
        return System.currentTimeMillis() > expiresAt - 60_000L;
    }
}
