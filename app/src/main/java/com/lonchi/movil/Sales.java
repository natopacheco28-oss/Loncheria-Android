package com.lonchi.movil;

/** Reglas puras de dinero: totales, cambio, propina y división de cuentas. */
public final class Sales {
    private Sales() {}

    public static long lineTotal(long unitPriceCents, int qty) {
        if (qty < 0) throw new IllegalArgumentException("La cantidad no puede ser negativa.");
        return unitPriceCents * qty;
    }

    public static long changeFor(long receivedCents, long dueCents) {
        if (receivedCents < 0 || dueCents < 0) throw new IllegalArgumentException("Los importes no pueden ser negativos.");
        if (receivedCents < dueCents) {
            throw new IllegalArgumentException("Faltan " + Money.fmt(dueCents - receivedCents) + ". Revisa cuánto recibiste.");
        }
        return receivedCents - dueCents;
    }

    /** Divide un importe en partes iguales sin perder centavos. */
    public static long[] splitEvenly(long totalCents, int parts) {
        if (parts <= 0) throw new IllegalArgumentException("El número de partes debe ser mayor que cero.");
        if (totalCents < 0) throw new IllegalArgumentException("El total no puede ser negativo.");
        long base = totalCents / parts;
        long rest = totalCents % parts;
        long[] result = new long[parts];
        for (int i = 0; i < parts; i++) result[i] = base + (i < rest ? 1 : 0);
        return result;
    }

    public static long validatePaymentSplit(long totalCents, long[] parts) {
        long paid = 0;
        for (long part : parts) paid += part;
        if (paid < totalCents) {
            throw new IllegalArgumentException("Faltan " + Money.fmt(totalCents - paid) + " para completar la cuenta.");
        }
        if (paid > totalCents) {
            throw new IllegalArgumentException("Sobran " + Money.fmt(paid - totalCents) + ". Revisa los importes.");
        }
        return paid;
    }
}
