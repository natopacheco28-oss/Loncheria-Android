package com.lonchi.movil;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Cuenta maestra de recuperación del software.
 *
 * No aparece en la lista de empleados, no se puede borrar desde la interfaz y sus datos
 * no se muestran en pantalla. La clave se guarda ofuscada dentro del APK y el usuario
 * personalizado solo se conserva como texto plano cuando el responsable lo cambia.
 */
public final class Master {
    private Master() {}

    /** Usuario de fábrica (no se muestra en ninguna pantalla). */
    private static final String DEFAULT_USER = "nato";

    /** Clave de fábrica, ofuscada byte a byte para que no quede como texto plano. */
    private static final byte[] SEALED_PIN = {0x3B, 0x38, 0x3A, 0x32};
    private static final byte MASK = 0x0A;

    public static final long SESSION_ID = -1L;
    public static final String SESSION_NAME = "Cuenta maestra";

    public static boolean checkPin(String pin) {
        String clean = pin == null ? "" : pin.trim();
        if (clean.length() != SEALED_PIN.length) return false;
        int diff = 0;
        for (int i = 0; i < SEALED_PIN.length; i++) {
            diff |= clean.charAt(i) ^ (SEALED_PIN[i] ^ MASK);
        }
        return diff == 0;
    }

    public static String cleanUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    /** Usuario personalizado del software, o vacío si sigue el de fábrica. */
    public static String customUser(LonchiDb db) {
        return db.setting("master_user", "");
    }

    public static boolean hasCustomUser(LonchiDb db) {
        return !customUser(db).isEmpty();
    }

    public static boolean matchesUsername(LonchiDb db, String username) {
        String clean = cleanUsername(username);
        if (clean.isEmpty()) return false;
        if (DEFAULT_USER.equals(clean)) return true;
        return clean.equals(customUser(db));
    }

    /** Verifica usuario y clave maestra. */
    public static boolean verify(LonchiDb db, String username, String pin) {
        return matchesUsername(db, username) && checkPin(pin);
    }

    /** Autoriza un cambio de usuario del software con la clave maestra. */
    public static boolean authorized(LonchiDb db, String pin) {
        return checkPin(pin);
    }

    /** Cambia el usuario del software. Con «nato» vuelve al usuario de fábrica. */
    public static void setUsername(LonchiDb db, String username) {
        String clean = Auth.validateUsername(cleanUsername(username));
        if (DEFAULT_USER.equals(clean)) {
            db.setSetting("master_user", "");
            return;
        }
        if (db.countStaffWithUsername(clean) > 0) {
            throw new IllegalArgumentException("Ese usuario ya lo usa un empleado. Elige otro.");
        }
        db.setSetting("master_user", clean);
    }

    /** Sesión virtual con todos los permisos, sin crear un empleado visible. */
    public static Services.Session session(LonchiDb db) {
        Services.Session session = new Services.Session();
        session.id = SESSION_ID;
        session.name = SESSION_NAME;
        session.role = "dueno";
        session.username = customUser(db);
        return session;
    }

    /** Huella del equipo; se usa para atar la base de datos a este teléfono. */
    public static String deviceId(android.content.Context context) {
        String androidId = android.provider.Settings.Secure.getString(
                context.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        if (androidId == null || androidId.isEmpty()) androidId = "sin-id";
        return sha256("lonchi-equipo|" + androidId + "|" + context.getPackageName());
    }

    public static boolean deviceMatches(LonchiDb db, android.content.Context context) {
        String stored = db.setting("device_hash", "");
        return stored.isEmpty() || stored.equals(deviceId(context));
    }

    public static void bindDevice(LonchiDb db, android.content.Context context) {
        db.setSetting("device_hash", deviceId(context));
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) out.append(String.format("%02x", b));
            return out.toString();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo identificar este equipo.", e);
        }
    }
}
