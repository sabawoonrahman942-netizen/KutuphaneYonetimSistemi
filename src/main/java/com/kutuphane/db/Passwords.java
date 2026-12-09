package com.kutuphane.db;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class Passwords {
    private static final String PREFIX = "pbkdf2-sha256$";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Passwords() {}

    static boolean isEncoded(String value) {
        return value.startsWith(PREFIX);
    }

    public static String hash(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        var encoder = Base64.getEncoder();
        return PREFIX + encoder.encodeToString(salt) + "$" + encoder.encodeToString(derive(password, salt));
    }

    public static boolean matches(String password, String stored) {
        if (!isEncoded(stored)) return false;
        String[] fields = stored.split("\\$");
        if (fields.length != 3) return false;
        try {
            var decoder = Base64.getDecoder();
            return MessageDigest.isEqual(decoder.decode(fields[2]), derive(password, decoder.decode(fields[1])));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] derive(String password, byte[] salt) {
        var spec = new PBEKeySpec(password.toCharArray(), salt, 600_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Parola doğrulama bileşeni kullanılamıyor.", e);
        } finally {
            spec.clearPassword();
        }
    }
}