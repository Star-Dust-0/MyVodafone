package io.github.stardust.myvodafone.data;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

/** Reads the claims the identity service puts in its access token. */
public final class Jwt {
    private Jwt() {
    }

    /** A claim from the token, looked up inside {@code userInfo} first and then at the top level. */
    public static String claim(String jwt, String name) {
        if (jwt == null) return null;
        String[] parts = jwt.split("\\.");
        if (parts.length < 2) return null;
        try {
            JSONObject json = new JSONObject(new String(decodeUrl(parts[1]), StandardCharsets.UTF_8));
            JSONObject info = json.optJSONObject("userInfo");
            if (info != null) {
                String nested = info.optString(name, null);
                if (nested != null && !nested.isEmpty()) return nested;
            }
            String value = json.optString(name, null);
            return value == null || value.isEmpty() ? null : value;
        } catch (Exception unreadable) {
            return null;
        }
    }

    /**
     * Base64url without padding, decoded here rather than through a platform class so the same code
     * runs on every supported Android version and in a plain unit test.
     */
    static byte[] decodeUrl(String value) {
        if (value == null) return new byte[0];
        int length = value.length();
        while (length > 0 && value.charAt(length - 1) == '=') length--;
        byte[] out = new byte[length * 3 / 4 + 2];
        int buffer = 0;
        int bits = 0;
        int written = 0;
        for (int i = 0; i < length; i++) {
            int digit = digit(value.charAt(i));
            if (digit < 0) throw new IllegalArgumentException("not base64url");
            buffer = (buffer << 6) | digit;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out[written++] = (byte) ((buffer >> bits) & 0xFF);
            }
        }
        byte[] trimmed = new byte[written];
        System.arraycopy(out, 0, trimmed, 0, written);
        return trimmed;
    }

    private static int digit(char c) {
        if (c >= 'A' && c <= 'Z') return c - 'A';
        if (c >= 'a' && c <= 'z') return c - 'a' + 26;
        if (c >= '0' && c <= '9') return c - '0' + 52;
        if (c == '-' || c == '+') return 62;
        if (c == '_' || c == '/') return 63;
        return -1;
    }
}
