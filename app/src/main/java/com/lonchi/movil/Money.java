package com.lonchi.movil;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Dinero en centavos. Nunca se guardan pesos con decimales flotantes. */
public final class Money {
    private Money() {}

    /** Convierte pesos escritos por el usuario a centavos enteros. */
    public static long parse(String text) {
        String raw = text == null ? "" : text.trim().replace("$", "").replace(" ", "");
        if (raw.contains(",") && !raw.contains(".")) {
            raw = raw.replace(",", ".");
        } else {
            raw = raw.replace(",", "");
        }
        if (raw.isEmpty()) throw new IllegalArgumentException("Escribe un importe.");
        if (raw.indexOf('.') != raw.lastIndexOf('.')) {
            throw new IllegalArgumentException("Escribe un importe válido, por ejemplo 85.50.");
        }
        try {
            BigDecimal amount = new BigDecimal(raw);
            if (amount.signum() < 0) throw new IllegalArgumentException("El importe no puede ser negativo.");
            return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("Escribe un importe válido, por ejemplo 85.50.");
        }
    }

    /** Formatea centavos como pesos mexicanos: $1,234.50 (negativo: -$12.00). */
    public static String fmt(long cents) {
        String sign = cents < 0 ? "-" : "";
        long abs = Math.abs(cents);
        String whole = String.valueOf(abs / 100);
        StringBuilder grouped = new StringBuilder();
        int count = 0;
        for (int i = whole.length() - 1; i >= 0; i--) {
            grouped.insert(0, whole.charAt(i));
            count++;
            if (count % 3 == 0 && i > 0) grouped.insert(0, ',');
        }
        long decimals = abs % 100;
        return sign + "$" + grouped + "." + (decimals < 10 ? "0" + decimals : String.valueOf(decimals));
    }

    /** Cantidad sin símbolo, para archivos CSV. */
    public static String plain(long cents) {
        long abs = Math.abs(cents);
        long decimals = abs % 100;
        return (cents < 0 ? "-" : "") + (abs / 100) + "." + (decimals < 10 ? "0" + decimals : String.valueOf(decimals));
    }

    public static long percentOf(long cents, int percent) {
        if (percent < 0) throw new IllegalArgumentException("El porcentaje no puede ser negativo.");
        return BigDecimal.valueOf(cents)
                .multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .longValue();
    }
}
