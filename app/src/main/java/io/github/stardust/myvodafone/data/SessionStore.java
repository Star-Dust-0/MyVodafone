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
 * The password itself is never written anywhere.
 */
public final class SessionStore {
    public static final class Session {
        public final String phone;
        public final String cookie;

        Session(String phone, String cookie) {
            this.phone = phone;
            this.cookie = cookie;
        }
    }

    private static final String PREFS = "session";
    private static final String ENTRY = "payload";
    private static final String KEY_ALIAS = "myvodafone.session";
    private static final String SEPARATOR = "\n";

    private final SharedPreferences prefs;

    public SessionStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public Session load() {
        String stored = prefs.getString(ENTRY, null);
        if (stored == null) return null;
        try {
            byte[] raw = Base64.decode(stored, Base64.NO_WRAP);
            int ivLength = raw[0];
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, raw, 1, ivLength));
            String plain = new String(cipher.doFinal(raw, 1 + ivLength, raw.length - 1 - ivLength), "UTF-8");
            int split = plain.indexOf(SEPARATOR);
            if (split <= 0) return null;
            return new Session(plain.substring(0, split), plain.substring(split + 1));
        } catch (Exception unusable) {
            // A keystore key that no longer exists, or a payload from another install: start over.
            clear();
            return null;
        }
    }

    public void save(String phone, String cookie) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = cipher.getIV();
            byte[] body = cipher.doFinal((phone + SEPARATOR + cookie).getBytes("UTF-8"));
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
