package com.lonchi.movil;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Impresión de tickets y comandas en impresoras térmicas Bluetooth (ESC/POS). */
public final class BtPrinter {
    private BtPrinter() {}

    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    public interface Callback {
        void done();
        void fail(String message);
    }

    public static final class DeviceInfo {
        public final String name;
        public final String address;

        DeviceInfo(String name, String address) {
            this.name = name;
            this.address = address;
        }

        @Override public String toString() {
            return name + "\n" + address;
        }
    }

    public static boolean available() {
        return BluetoothAdapter.getDefaultAdapter() != null;
    }

    public static boolean permitted(Activity activity) {
        if (Build.VERSION.SDK_INT < 31) return true;
        return activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestPermission(Activity activity, int code) {
        if (Build.VERSION.SDK_INT >= 31) {
            activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, code);
        }
    }

    public static boolean enabled() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        return adapter != null && adapter.isEnabled();
    }

    public static List<DeviceInfo> bonded(Activity activity) {
        List<DeviceInfo> list = new ArrayList<>();
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !permitted(activity)) return list;
        try {
            Set<BluetoothDevice> devices = adapter.getBondedDevices();
            if (devices == null) return list;
            for (BluetoothDevice device : devices) {
                String name = device.getName();
                if (name == null || name.trim().isEmpty()) name = "Impresora";
                list.add(new DeviceInfo(name, device.getAddress()));
            }
        } catch (SecurityException ignored) {
            // Sin permiso de Bluetooth: la pantalla pedirá autorización.
        }
        list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    /**
     * Conecta con la impresora configurada y envía el logo (si hay), el texto y el corte.
     * Todo ocurre en un hilo aparte; el resultado se reporta en el hilo principal.
     */
    public static void print(Activity activity, LonchiDb db, String text, Bitmap logo, Callback callback) {
        final String mac = db.setting("printer_bt_mac", "");
        final int widthMm = "58".equals(db.setting("printer_width_mm", "80")) ? 58 : 80;
        if (mac == null || mac.isEmpty()) {
            callback.fail("No hay una impresora Bluetooth configurada.");
            return;
        }
        new Thread(() -> {
            BluetoothSocket socket = null;
            try {
                if (!permitted(activity)) throw new IllegalStateException("Autoriza el acceso a Bluetooth para imprimir.");
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null) throw new IllegalStateException("Este equipo no tiene Bluetooth.");
                if (!adapter.isEnabled()) throw new IllegalStateException("Activa el Bluetooth del teléfono e inténtalo de nuevo.");
                BluetoothDevice device = adapter.getRemoteDevice(mac);
                socket = connect(device);
                OutputStream out = socket.getOutputStream();

                // Inicializar, seleccionar página de códigos (IBM850 para acentos) y alinear.
                out.write(new byte[]{0x1B, 0x40});
                out.write(new byte[]{0x1B, 0x74, 0x02});
                if (logo != null) {
                    out.write(raster(logo, widthMm));
                    out.write(encode("\n"));
                }
                out.write(encode(text));
                out.write(encode("\n\n\n\n"));
                out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
                out.flush();
                activity.runOnUiThread(callback::done);
            } catch (Exception e) {
                final String message = friendly(e);
                activity.runOnUiThread(() -> callback.fail(message));
            } finally {
                if (socket != null) {
                    try { socket.close(); } catch (Exception ignored) {}
                }
            }
        }, "lonchi-print").start();
    }

    private static BluetoothSocket connect(BluetoothDevice device) throws Exception {
        BluetoothSocket socket;
        try {
            socket = device.createRfcommSocketToServiceRecord(SPP);
            socket.connect();
            return socket;
        } catch (Exception first) {
            try {
                java.lang.reflect.Method method = device.getClass().getMethod("createRfcommSocket", int.class);
                socket = (BluetoothSocket) method.invoke(device, 1);
                socket.connect();
                return socket;
            } catch (Exception second) {
                throw new IllegalStateException(
                        "No se pudo conectar con la impresora. Revisa que esté encendida, vinculada y cerca del teléfono.",
                        second);
            }
        }
    }

    private static String friendly(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "No se pudo imprimir. Revisa la impresora y vuelve a intentarlo.";
        }
        return message;
    }

    private static Charset charset() {
        for (String name : new String[]{"IBM850", "Cp850", "ISO-8859-1"}) {
            try {
                Charset charset = Charset.forName(name);
                if (charset != null) return charset;
            } catch (Exception ignored) {}
        }
        return Charset.forName("UTF-8");
    }

    private static byte[] encode(String text) {
        Charset charset = charset();
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t') {
                clean.append(c);
            } else if (Character.isHighSurrogate(c) || Character.isLowSurrogate(c)) {
                // Emojis fuera del juego de caracteres de la impresora.
                if (Character.isHighSurrogate(c) && i + 1 < text.length()
                        && Character.isLowSurrogate(text.charAt(i + 1))) {
                    i++;
                }
            } else if (charset.newEncoder().canEncode(c)) {
                clean.append(c);
            } else {
                clean.append('*');
            }
        }
        return clean.toString().getBytes(charset);
    }

    /** Convierte el logo a mapa de bits monocromo ESC/POS (GS v 0). */
    private static byte[] raster(Bitmap source, int widthMm) {
        int maxWidth = widthMm <= 58 ? 384 : 576;
        int maxHeight = 240;
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= 0 || height <= 0) return new byte[0];

        float scale = Math.min(1f, (float) maxWidth / width);
        int targetWidth = Math.max(1, Math.round(width * scale));
        int targetHeight = Math.max(1, Math.round(height * scale));
        if (targetHeight > maxHeight) {
            float shrink = (float) maxHeight / targetHeight;
            targetHeight = maxHeight;
            targetWidth = Math.max(1, Math.round(targetWidth * shrink));
        }

        Bitmap scaled = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true);
        int bytesPerRow = (targetWidth + 7) / 8;
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (int y = 0; y < targetHeight; y++) {
            for (int block = 0; block < bytesPerRow; block++) {
                int value = 0;
                for (int bit = 0; bit < 8; bit++) {
                    value <<= 1;
                    int x = block * 8 + bit;
                    if (x >= targetWidth) continue;
                    int color = scaled.getPixel(x, y);
                    int alpha = (color >>> 24) & 0xFF;
                    int red = (color >> 16) & 0xFF;
                    int green = (color >> 8) & 0xFF;
                    int blue = color & 0xFF;
                    int luminance = (red * 299 + green * 587 + blue * 114) / 1000;
                    int ink = (255 - luminance) * alpha / 255;
                    if (ink > 90) value |= 1;
                }
                body.write(value);
            }
        }
        if (scaled != source) scaled.recycle();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x1D);
        out.write('v');
        out.write('0');
        out.write(0);
        out.write(bytesPerRow & 0xFF);
        out.write((bytesPerRow >> 8) & 0xFF);
        out.write(targetHeight & 0xFF);
        out.write((targetHeight >> 8) & 0xFF);
        byte[] data = body.toByteArray();
        out.write(data, 0, data.length);
        return out.toByteArray();
    }
}
