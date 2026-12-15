package io.github.asturis.ersystem.persistence;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Salted PBKDF2-HMAC-SHA256 password hashes, stored as {@code saltHex.hashHex}.
 * 600,000 iterations make each guess slow; the random salt makes equal passwords hash differently.
 */
final class Passwords {
    private static final HexFormat HEX = HexFormat.of();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int ITERATIONS = 600_000;

    private Passwords() {}

    static String encode(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return HEX.formatHex(salt) + "." + HEX.formatHex(hash(password, salt));
    }

    /** Compares in constant time, so the response time reveals nothing about the stored hash. */
    static boolean matches(String password, String encoded) {
        String[] parts = encoded == null ? new String[0] : encoded.split("\\.");
        if (parts.length != 2) return false;
        try {
            return MessageDigest.isEqual(hash(password, HEX.parseHex(parts[0])), HEX.parseHex(parts[1]));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    private static byte[] hash(String password, byte[] salt) {
        var spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Password hashing unavailable.", ex);
        } finally {
            spec.clearPassword();
        }
    }
}
