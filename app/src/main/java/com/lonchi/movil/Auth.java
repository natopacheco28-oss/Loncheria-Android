package com.lonchi.movil;

import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Empleados, roles y acceso con usuario y PIN (PBKDF2-HMAC-SHA256, 120 000 vueltas). */
public final class Auth {
    private Auth() {}

    public static final int ITERATIONS = 120_000;

    /** Devuelve {hashHex, saltHex}. */
    public static String[] hashPin(String pin, String saltHex) {
        try {
            byte[] salt;
            if (saltHex == null || saltHex.isEmpty()) {
                salt = new byte[16];
                new SecureRandom().nextBytes(salt);
            } else {
                salt = hexToBytes(saltHex);
            }
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] digest = factory.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return new String[]{toHex(digest), toHex(salt)};
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo proteger el PIN.", e);
        }
    }

    public static boolean checkPin(String pin, String storedHash, String saltHex) {
        if (storedHash == null || saltHex == null) return false;
        String[] candidate = hashPin(pin, saltHex);
        return MessageDigest.isEqual(candidate[0].getBytes(), storedHash.getBytes());
    }

    public static String validatePin(String pin) {
        String value = pin == null ? "" : pin.trim();
        if (!value.matches("[0-9]{4,6}")) {
            throw new IllegalArgumentException("La contraseña debe tener de 4 a 6 números.");
        }
        return value;
    }

    /** «Ana Pérez» -> «anaperez». */
    public static String usernameFrom(String name) {
        String ascii = (name == null ? "" : name).trim().toLowerCase(LocaleHolder.LOCALE)
                .replace("á", "a").replace("é", "e").replace("í", "i")
                .replace("ó", "o").replace("ú", "u").replace("ñ", "n").replace("ü", "u");
        String slug = ascii.replace(" ", "").replaceAll("[^a-z0-9._-]", "");
        return slug.isEmpty() ? "usuario" : slug;
    }

    public static String validateUsername(String username) {
        String value = username == null ? "" : username.trim().toLowerCase(LocaleHolder.LOCALE);
        if (!value.matches("[a-z0-9._-]{3,30}")) {
            throw new IllegalArgumentException("El usuario debe tener de 3 a 30 letras o números, sin espacios.");
        }
        return value;
    }

    private static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(String.format("%02x", b));
        return out.toString();
    }

    private static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static final class LocaleHolder {
        static final java.util.Locale LOCALE = java.util.Locale.ROOT;
    }
}
