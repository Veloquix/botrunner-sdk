package com.veloquix.botrunner.internal;

import com.veloquix.botrunner.BotRunnerException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Opens secret values BotRunner sealed for one conversation: AES-256-GCM, laid out as base64 of
 * nonce (12 bytes) + ciphertext + tag (16 bytes), bound to the secret's name.
 */
public final class SecretCipher {
    private static final int KEY_SIZE = 32;
    private static final int NONCE_SIZE = 12;
    private static final int TAG_SIZE = 16;

    private SecretCipher() {
    }

    /** Returns the secret's value, or throws when it cannot be opened with this key and name. */
    public static String open(String key, String name, String sealedValue) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(key == null ? "" : key);
            byte[] sealedBytes = Base64.getDecoder().decode(sealedValue == null ? "" : sealedValue);
            if (keyBytes.length != KEY_SIZE || sealedBytes.length < NONCE_SIZE + TAG_SIZE) {
                throw new BotRunnerException("The secret '" + name + "' could not be read.");
            }

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"),
                    new GCMParameterSpec(TAG_SIZE * 8, sealedBytes, 0, NONCE_SIZE));
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));

            byte[] plain = cipher.doFinal(sealedBytes, NONCE_SIZE, sealedBytes.length - NONCE_SIZE);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new BotRunnerException("The secret '" + name + "' could not be read.", ex);
        }
    }
}
