package io.github.stardust.myvodafone.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Keeps the signed-in session between launches, encrypted with a key held in the Android keystore.
 * Only the refresh token is stored; the password itself is never written anywhere.
 */
public final class SessionStore {
    private static final String PREFS = "session";
    private static final String ENTRY = "payload";
    private static final String KEY_ALIAS = "myvodafone.session";

    private final SharedPreferences prefs;

    public SessionStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public Credentials load() {
        String stored = prefs.getString(ENTRY, null);
        if (stored == null) return null;
        try {
            byte[] raw = Base64.decode(stored, Base64.NO_WRAP);
            int ivLength = raw[0];
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, raw, 1, ivLength));
            String plain = new String(cipher.doFinal(raw, 1 + ivLength, raw.length - 1 - ivLength), "UTF-8");
            String[] parts = plain.split("\n", -1);
            if (parts.length < 4) return null;
            return new Credentials(parts[0], parts[1], parts[2], Long.parseLong(parts[3]));
        } catch (Exception unusable) {
            // A keystore key that no longer exists, or a payload from another install: start over.
            clear();
            return null;
        }
    }

    public void save(Credentials credentials) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = cipher.getIV();
            String plain = credentials.phone + "\n" + credentials.accessToken + "\n"
                    + credentials.refreshToken + "\n" + credentials.expiresAt;
            byte[] body = cipher.doFinal(plain.getBytes("UTF-8"));
            byte[] packed = new byte[1 + iv.length + body.length];
            packed[0] = (byte) iv.length;
            System.arraycopy(iv, 0, packed, 1, iv.length);
            System.arraycopy(body, 0, packed, 1 + iv.length, body.length);
            prefs.edit().putString(ENTRY, Base64.encodeToString(packed, Base64.NO_WRAP)).apply();
        } catch (Exception unwritable) {
            prefs.edit().remove(ENTRY).apply();
        }
    }

    public void clear() {
        prefs.edit().remove(ENTRY).apply();
    }

    private SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) return (SecretKey) store.getKey(KEY_ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }
}
