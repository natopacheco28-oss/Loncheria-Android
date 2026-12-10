package com.lonchi.movil;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Respaldos comprimidos y restauración verificada, sin salir del dispositivo. */
public final class BackupService {
    private BackupService() {}

    public static final class Info {
        public File file;
        public String name = "";
        public String label = "";
        public String created = "";
        public long size;
    }

    public static File dir(Context context) {
        File directory = new File(context.getFilesDir(), "respaldos");
        if (!directory.exists()) directory.mkdirs();
        return directory;
    }

    public static Info create(LonchiDb db, Context context, String label) throws Exception {
        SQLiteDatabase sql = db.getWritableDatabase();
        sql.execSQL("PRAGMA wal_checkpoint(TRUNCATE)");
        File directory = dir(context);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
        String safe = label == null ? "manual" : label.replaceAll("[^A-Za-z0-9_-]", "");
        if (safe.isEmpty()) safe = "manual";
        File archive = new File(directory, "lonchi-" + stamp + "-" + safe + ".zip");
        File temp = new File(directory, "tmp-lonchi.db");
        copy(db.file(), temp);
        JSONObject info = new JSONObject();
        info.put("created_at", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).format(new Date()));
        info.put("label", label == null ? "manual" : label);
        info.put("schema_version", LonchiDb.VERSION);
        info.put("app_version", "1.1.0");
        info.put("size_bytes", temp.length());
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("lonchi.db"));
            copy(temp, zip);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("info.json"));
            zip.write(info.toString(2).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } finally {
            if (temp.exists()) temp.delete();
        }
        Info result = new Info();
        result.file = archive;
        result.name = archive.getName();
        result.label = label;
        result.created = info.optString("created_at");
        result.size = archive.length();
        return result;
    }

    public static List<Info> list(Context context) {
        List<Info> result = new ArrayList<>();
        File[] files = dir(context).listFiles((directory, name) -> name.startsWith("lonchi-") && name.endsWith(".zip"));
        if (files == null) return result;
        for (File file : files) {
            Info info = new Info();
            info.file = file;
            info.name = file.getName();
            info.size = file.length();
            try (ZipFile zip = new ZipFile(file)) {
                ZipEntry entry = zip.getEntry("info.json");
                if (entry != null) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        JSONObject json = new JSONObject(new String(readAll(in), StandardCharsets.UTF_8));
                        info.created = json.optString("created_at");
                        info.label = json.optString("label");
                    }
                }
            } catch (Exception e) {
                info.label = "dañado";
            }
            result.add(info);
        }
        result.sort((a, b) -> b.name.compareTo(a.name));
        return result;
    }

    public static File restore(LonchiDb db, Context context, File archive) throws Exception {
        if (archive == null || !archive.exists()) throw new IllegalArgumentException("No encontramos ese respaldo.");
        File directory = dir(context);
        File temp = new File(directory, "restaurar.db");
        try {
            try (ZipFile zip = new ZipFile(archive)) {
                ZipEntry entry = zip.getEntry("lonchi.db");
                if (entry == null) throw new IllegalArgumentException("Ese respaldo no tiene la base de datos de LONCHI.");
                try (InputStream in = zip.getInputStream(entry)) {
                    copy(in, new FileOutputStream(temp));
                }
            } catch (java.util.zip.ZipException e) {
                throw new IllegalArgumentException("Ese respaldo está dañado. Elige otro archivo.");
            }
            SQLiteDatabase check = SQLiteDatabase.openDatabase(temp.getPath(), null, SQLiteDatabase.OPEN_READONLY);
            long tables;
            try (android.database.Cursor c = check.rawQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('orders','products','cash_sessions')", null)) {
                c.moveToFirst();
                tables = c.getLong(0);
            }
            check.close();
            if (tables < 3) throw new IllegalArgumentException("Ese archivo no parece un respaldo de LONCHI.");

            // Copia de seguridad de la base actual antes de reemplazarla.
            db.getWritableDatabase().execSQL("PRAGMA wal_checkpoint(TRUNCATE)");
            File safety = new File(directory, "antes-de-restaurar-" +
                    new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".db");
            copy(db.file(), safety);
            db.close();
            File database = db.file();
            for (String suffix : new String[]{"-wal", "-shm"}) {
                File sidecar = new File(database.getPath() + suffix);
                if (sidecar.exists()) sidecar.delete();
            }
            copy(temp, database);
            db.getWritableDatabase();
            return safety;
        } finally {
            if (temp.exists()) temp.delete();
        }
    }

    private static void copy(File source, File destination) throws Exception {
        try (InputStream in = new FileInputStream(source); OutputStream out = new FileOutputStream(destination)) {
            copy(in, out);
        }
    }

    private static void copy(File source, ZipOutputStream out) throws Exception {
        try (InputStream in = new FileInputStream(source)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        try (OutputStream target = out) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) target.write(buffer, 0, read);
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        return out.toByteArray();
    }
}
