package io.github.asturis.ersystem;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.*;
import java.util.HexFormat;

final class Passwords {
    private static final HexFormat HEX = HexFormat.of();

    static String encode(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return HEX.formatHex(salt) + "." + HEX.formatHex(hash(password, salt));
    }

    static boolean matches(String password, String encoded) {
        String[] parts = encoded.split("\\.");
        return MessageDigest.isEqual(hash(password, HEX.parseHex(parts[0])), HEX.parseHex(parts[1]));
    }

    private static byte[] hash(String password, byte[] salt) {
        try {
            var spec = new PBEKeySpec(password.toCharArray(), salt, 600_000, 256);
            try {
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            } finally {
                spec.clearPassword();
            }
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Password hashing unavailable.", ex);
        }
    }
}
