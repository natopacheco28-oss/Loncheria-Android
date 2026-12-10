package com.lonchi.movil;

import java.util.ArrayList;
import java.util.List;

/** Ticket y comanda en texto plano, listos para imprimir o compartir desde Android. */
public final class Receipt {
    private Receipt() {}

    public static String ticket(LonchiDb db, long orderId) {
        LonchiDb.Row order = db.orderSummary(orderId);
        if (order == null) throw new IllegalArgumentException("Esa cuenta ya no existe.");
        int width = "58".equals(db.setting("printer_width_mm", "80")) ? 32 : 48;
        StringBuilder out = new StringBuilder();
        out.append(center(db.setting("business_name", "Mi lonchería"), width)).append('\n');
        String address = db.setting("business_address", "");
        if (!address.isEmpty()) out.append(center(address, width)).append('\n');
        String phone = db.setting("business_phone", "");
        if (!phone.isEmpty()) out.append(center("Tel. " + phone, width)).append('\n');
        out.append(repeat('-', width)).append('\n');
        out.append("Cuenta #").append(orderId).append("   ").append(order.s("opened_at")).append('\n');
        out.append("Tipo: ").append(Models.label(Models.ORDER_KINDS, order.s("kind")));
        if (!order.s("table_name").isEmpty()) out.append(" · ").append(order.s("table_name"));
        out.append('\n');
        if (!order.s("customer_name").isEmpty()) out.append("Cliente: ").append(order.s("customer_name")).append('\n');
        if (!order.s("address").isEmpty()) out.append("Dirección: ").append(order.s("address")).append('\n');
        out.append(repeat('-', width)).append('\n');
        for (LonchiDb.Row item : db.orderItems(orderId)) {
            long line = item.i("qty") * item.l("unit_price_cents");
            String head = item.i("qty") + " x " + item.s("name");
            out.append(pair(head, Money.fmt(line), width)).append('\n');
            for (LonchiDb.Row option : db.itemOptions(item.l("id"))) {
                out.append("   ").append(optionLine(option)).append('\n');
            }
            if (!item.s("notes").isEmpty()) out.append("   ").append(wrap(item.s("notes"), width - 3)).append('\n');
        }
        out.append(repeat('-', width)).append('\n');
        long subtotal = db.orderSubtotal(orderId);
        long tip = order.l("tip_cents");
        out.append(pair("Subtotal", Money.fmt(subtotal), width)).append('\n');
        if (tip > 0) out.append(pair("Propina", Money.fmt(tip), width)).append('\n');
        out.append(pair("TOTAL", Money.fmt(subtotal + tip), width)).append('\n');
        long received = 0, change = 0;
        List<String> methods = new ArrayList<>();
        for (LonchiDb.Row payment : db.orderPayments(orderId)) {
            methods.add(Models.label(Models.PAYMENT_METHODS, payment.s("method")));
            received += payment.l("received_cents");
            change += payment.l("change_cents");
        }
        out.append("Pago: ").append(String.join(", ", methods)).append('\n');
        for (LonchiDb.Row payment : db.orderPayments(orderId)) {
            String reference = payment.s("reference").trim();
            if (!reference.isEmpty()) {
                out.append("Folio ").append(Models.label(Models.PAYMENT_METHODS, payment.s("method")))
                        .append(": ").append(reference).append('\n');
            }
        }
        if (received > 0) out.append(pair("Recibido", Money.fmt(received), width)).append('\n');
        if (change > 0) out.append(pair("Cambio", Money.fmt(change), width)).append('\n');
        out.append(repeat('-', width)).append('\n');
        out.append(center(db.setting("ticket_footer", "¡Gracias por su visita!"), width)).append('\n');
        out.append(center("LONCHI · funciona sin internet", width)).append('\n');
        return out.toString();
    }

    public static String comanda(LonchiDb db, long orderId) {
        LonchiDb.Row order = db.orderSummary(orderId);
        if (order == null) throw new IllegalArgumentException("Esa cuenta ya no existe.");
        int width = 32;
        StringBuilder out = new StringBuilder();
        out.append(center("COMANDA", width)).append('\n');
        out.append(center("Cuenta #" + orderId, width)).append('\n');
        out.append(repeat('=', width)).append('\n');
        out.append("Tipo: ").append(Models.label(Models.ORDER_KINDS, order.s("kind")));
        if (!order.s("table_name").isEmpty()) out.append(" · ").append(order.s("table_name"));
        out.append('\n');
        if (!order.s("customer_name").isEmpty()) out.append("Cliente: ").append(order.s("customer_name")).append('\n');
        out.append(repeat('-', width)).append('\n');
        for (LonchiDb.Row item : db.orderItems(orderId)) {
            out.append(item.i("qty")).append(" x ").append(wrap(item.s("name"), width - 4)).append('\n');
            for (LonchiDb.Row option : db.itemOptions(item.l("id"))) {
                out.append("   · ").append(wrap(option.s("name"), width - 6)).append('\n');
            }
            if (!item.s("notes").isEmpty()) out.append("   > ").append(wrap(item.s("notes"), width - 5)).append('\n');
        }
        out.append(repeat('=', width)).append('\n');
        out.append(order.s("opened_at")).append('\n');
        return out.toString();
    }

    public static String cutSummary(LonchiDb db, Services.CutResult result) {
        int width = 40;
        StringBuilder out = new StringBuilder();
        out.append(center(db.setting("business_name", "Mi lonchería"), width)).append('\n');
        out.append(center("CORTE DE CAJA", width)).append('\n');
        out.append(center("Caja #" + result.sessionId, width)).append('\n');
        out.append(repeat('-', width)).append('\n');
        out.append(pair("Fondo inicial", Money.fmt(result.openingCents), width)).append('\n');
        out.append(pair("Ventas en efectivo", Money.fmt(result.cashSalesCents), width)).append('\n');
        out.append(pair("Propinas en efectivo", Money.fmt(result.cashTipsCents), width)).append('\n');
        out.append(pair("Entradas", Money.fmt(result.entriesCents), width)).append('\n');
        out.append(pair("Salidas", Money.fmt(result.withdrawalsCents), width)).append('\n');
        out.append(repeat('-', width)).append('\n');
        out.append(pair("Esperado", Money.fmt(result.expectedCents), width)).append('\n');
        out.append(pair("Contado", Money.fmt(result.countedCents), width)).append('\n');
        out.append(pair("Diferencia", Money.fmt(result.differenceCents), width)).append('\n');
        out.append("Tickets: ").append(result.tickets).append('\n');
        out.append(repeat('-', width)).append('\n');
        out.append(center(Models.nowText(), width)).append('\n');
        return out.toString();
    }

    /** Línea de detalle para una opción del platillo (guiso o presentación). */
    private static String optionLine(LonchiDb.Row option) {
        String line = "· " + option.s("name");
        if ("guiso".equals(option.s("kind")) && option.l("price_cents") > 0) {
            line += " (+" + Money.fmt(option.l("price_cents")) + ")";
        }
        return line;
    }

    public static String center(String text, int width) {
        String clean = text == null ? "" : text;
        if (clean.length() >= width) return clean;
        int left = (width - clean.length()) / 2;
        return repeat(' ', left) + clean;
    }

    public static String pair(String left, String right, int width) {
        String a = left == null ? "" : left;
        String b = right == null ? "" : right;
        int space = width - a.length() - b.length();
        if (space < 1) return a + " " + b;
        return a + repeat(' ', space) + b;
    }

    public static String wrap(String text, int width) {
        String[] words = (text == null ? "" : text).trim().split("\\s+");
        if (words.length == 0) return "";
        StringBuilder out = new StringBuilder();
        int line = 0;
        for (String word : words) {
            if (line > 0 && line + 1 + word.length() > width) {
                out.append('\n');
                line = 0;
            }
            if (line > 0) { out.append(' '); line++; }
            out.append(word);
            line += word.length();
        }
        return out.toString();
    }

    public static String repeat(char value, int count) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < count; i++) out.append(value);
        return out.toString();
    }
}
