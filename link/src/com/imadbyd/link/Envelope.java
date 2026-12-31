package com.imadbyd.link;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES-256-GCM around every message: whoever carries it can neither read it nor change it nor turn it back the other way. */
public final class Envelope {
    public static final String TO_CAR = "to-car";
    public static final String TO_PHONE = "to-phone";
    private static final int IV = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Envelope() {}

    public static byte[] seal(byte[] key, String direction, String text) {
        try {
            byte[] iv = new byte[IV];
            RANDOM.nextBytes(iv);
            byte[] body = cipher(Cipher.ENCRYPT_MODE, key, direction, iv).doFinal(text.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[1 + IV + body.length];
            out[0] = 1;
            System.arraycopy(iv, 0, out, 1, IV);
            System.arraycopy(body, 0, out, 1 + IV, body.length);
            return out;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The text, or null when it was not sealed with this key for this direction. */
    public static String open(byte[] key, String direction, byte[] message) {
        if (message == null || message.length < 1 + IV + 16 || message[0] != 1) return null;
        try {
            byte[] iv = Arrays.copyOfRange(message, 1, 1 + IV);
            return new String(cipher(Cipher.DECRYPT_MODE, key, direction, iv).doFinal(message, 1 + IV, message.length - 1 - IV), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static Cipher cipher(int mode, byte[] key, String direction, byte[] iv) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(direction.getBytes(StandardCharsets.UTF_8));
        return c;
    }
}
