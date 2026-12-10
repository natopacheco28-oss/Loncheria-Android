package com.lonchi.movil;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pantallas de administración: pedidos, menú, inventario, caja, reportes, personal y respaldos. */
public final class AdminScreens {
    private final MainActivity a;

    public AdminScreens(MainActivity a) {
        this.a = a;
    }

    public void build(String screen) {
        switch (screen) {
            case "more": more(); break;
            case "orders": orders(); break;
            case "cash": cash(); break;
            case "history": history(); break;
            case "menu": menu(); break;
            case "productForm": productForm(); break;
            case "recipe": recipe(); break;
            case "inventory": inventory(); break;
            case "inventoryItem": inventoryItem(); break;
            case "expenses": expenses(); break;
            case "reports": reports(); break;
            case "staff": staff(); break;
            case "staffForm": staffForm(); break;
            case "settings": settings(); break;
            case "guisos": guisos(); break;
            case "help": help(); break;
            case "credit": credit(); break;
            case "customer": customer(); break;
            default: more();
        }
    }

    // ------------------------------------------------------------------
    // Más
    // ------------------------------------------------------------------

    private void more() {
        a.title("Más", "Todo lo que necesitas para administrar tu lonchería.");

        LinearLayout user = a.card(a.body);
        LinearLayout head = a.row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout info = a.column();
        TextView name = a.text(a.session.name, 16, MainActivity.BROWN);
        name.setTypeface(null, Typeface.BOLD);
        info.addView(name);
        info.addView(a.hint(a.session.roleLabel() +
                (a.session.username.isEmpty() ? "" : " · @" + a.session.username)));
        head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(a.badge(a.db.currentCash() == null ? "Caja cerrada" : "Caja abierta",
                a.db.currentCash() == null ? MainActivity.RED : MainActivity.GREEN));
        user.addView(head);
        a.button(user, "Cerrar sesión", MainActivity.OUTLINE, a::logout);

        String[][] items = {
                {"orders", "🧾 Pedidos abiertos", "orders"},
                {"guisos", "🥣 Guisos y salsas", "guisos"},
                {"menu", "🍽️ Platillos y menú", "menu"},
                {"inventory", "📦 Inventario", "inventory"},
                {"expenses", "💸 Gastos", "expenses"},
                {"reports", "📊 Reportes", "reports"},
                {"credit", "🤝 Fiado y clientes", "credit"},
                {"staff", "👥 Empleados", "staff"},
                {"settings", "⚙️ Configuración", "backups"},
                {"help", "❓ Ayuda", null}
        };
        GridLayout grid = a.grid(a.body, 2);
        int index = 0;
        for (String[] item : items) {
            if (item[2] != null && !a.session.can(item[2])) continue;
            final String target = item[0];
            Button button = a.makeButton(item[1], MainActivity.OUTLINE);
            button.setTextSize(14);
            button.setMinHeight(a.dp(64));
            button.setGravity(Gravity.CENTER);
            button.setOnClickListener(v -> a.go(target));
            a.gridAdd(grid, button, index++);
        }
    }

    // ------------------------------------------------------------------
    // Pedidos abiertos
    // ------------------------------------------------------------------

    private void orders() {
        a.title("Pedidos abiertos", "Cuentas que todavía no se cobran.");
        a.button(a.body, "Nueva venta", MainActivity.PRIMARY, () -> {
            a.orderId = 0;
            a.go("sale");
        });
        LinearLayout chips = a.chips(a.body);
        String[][] filters = {{"", "Todas"}, {"llevar", "Para llevar"}, {"domicilio", "Domicilio"},
                {"mostrador", "Mostrador"}, {"mesa", "Mesas"}};
        for (String[] filter : filters) {
            final String key = filter[0];
            a.chip(chips, filter[1], key.equals(a.ordersFilter), () -> {
                a.ordersFilter = key;
                a.render();
            });
        }
        List<LonchiDb.Row> list = a.db.openOrders(a.ordersFilter.isEmpty() ? null : a.ordersFilter);
        if (list.isEmpty()) {
            a.card(a.body).addView(a.hint("No hay pedidos abiertos con ese filtro."));
        }
        for (LonchiDb.Row order : list) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            TextView title = a.text("Cuenta #" + order.l("id") + " · " +
                    Models.label(Models.ORDER_KINDS, order.s("kind")), 15, MainActivity.BROWN);
            title.setTypeface(null, Typeface.BOLD);
            info.addView(title);
            String detail = a.dateText(order.s("opened_at"));
            if (!order.s("table_name").isEmpty()) detail = order.s("table_name") + " · " + detail;
            if (!order.s("customer_name").isEmpty()) detail = order.s("customer_name") + " · " + detail;
            info.addView(a.hint(detail + " · " + order.i("items_count") + " partidas"));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            head.addView(a.badge(Money.fmt(order.l("subtotal_cents")), MainActivity.ORANGE));
            card.addView(head);
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Abrir", MainActivity.OUTLINE, 1, () -> {
                a.orderId = order.l("id");
                a.go("cart");
            });
            a.inlineButton(actions, "Cobrar", MainActivity.SUCCESS, 1, () -> {
                a.orderId = order.l("id");
                a.payTip = 0;
                a.payMethod = "efectivo";
                a.payReceived = "";
                a.payMixedCash = "";
                a.payReference = "";
                a.payCustomerId = null;
                a.go("payment");
            });
            card.addView(actions);
        }
    }

    // ------------------------------------------------------------------
    // Caja
    // ------------------------------------------------------------------

    private void cash() {
        LonchiDb.Row session = a.db.currentCash();
        if (session == null) {
            a.title("Caja", "Abre la caja para cobrar en efectivo y llevar el control del día.");
            LinearLayout card = a.card(a.body);
            card.addView(a.text("La caja está cerrada.", 15, MainActivity.BROWN));
            card.addView(a.hint("Escribe el fondo con el que empiezas (el cambio que tienes en el cajón)."));
            a.button(card, "Abrir caja", MainActivity.SUCCESS,
                    () -> a.promptMoney("Fondo de caja", 0, cents -> {
                        Services.openSession(a.db, cents, a.session.id);
                        a.render();
                        a.toast("Caja abierta con " + Money.fmt(cents));
                    }));
            a.button(a.body, "Ver ventas del día", MainActivity.OUTLINE, () -> a.go("history"));
            a.button(a.body, "Ver cortes anteriores", MainActivity.OUTLINE, this::cashSessions);
            return;
        }

        Services.CashBreakdown data = Services.breakdown(a.db, session.l("id"));
        a.title("Caja #" + data.sessionId, "Abierta el " + a.dateText(data.openedAt));
        LinearLayout metrics = a.row();
        a.metric(metrics, "Fondo inicial", Money.fmt(data.openingCents), null);
        a.metric(metrics, "Ventas efectivo", Money.fmt(data.cashSalesCents), data.tickets + " tickets");
        a.body.addView(metrics);
        LinearLayout metrics2 = a.row();
        a.metric(metrics2, "Propinas efectivo", Money.fmt(data.cashTipsCents), null);
        a.metric(metrics2, "Esperado en cajón", Money.fmt(data.expectedCents), "Incluye movimientos");
        a.body.addView(metrics2);

        LinearLayout actions = a.row();
        a.inlineButton(actions, "Entrada", MainActivity.OUTLINE, 1, () -> cashMovement("entrada"));
        a.inlineButton(actions, "Salida", MainActivity.OUTLINE, 1, () -> cashMovement("salida"));
        a.body.addView(actions);
        a.button(a.body, "Hacer corte de caja", MainActivity.PRIMARY, this::cutDialog);
        a.button(a.body, "Ventas del día", MainActivity.OUTLINE, () -> a.go("history"));

        a.divider(a.body);
        a.body.addView(a.h2("Movimientos de la caja"));
        List<LonchiDb.Row> movements = a.db.cashMovements(data.sessionId);
        if (movements.isEmpty()) a.body.addView(a.hint("Sin entradas ni salidas de efectivo."));
        for (LonchiDb.Row movement : movements) {
            boolean entry = "entrada".equals(movement.s("kind"));
            LinearLayout row = a.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            info.addView(a.text(movement.s("reason"), 14, MainActivity.BROWN));
            info.addView(a.hint(a.dateText(movement.s("created_at"))));
            row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(a.text((entry ? "+" : "−") + " " + Money.fmt(movement.l("amount_cents")), 15,
                    entry ? MainActivity.GREEN : MainActivity.RED));
            a.body.addView(row);
        }
    }

    private void cashMovement(String kind) {
        a.promptMoney("entrada".equals(kind) ? "Entrada de efectivo" : "Salida de efectivo", 0, cents ->
                a.promptText("Motivo", "Ej. cambio, compra de hielo, pago a proveedor", "", reason -> {
                    Services.addMovement(a.db, kind, cents, reason);
                    a.render();
                }));
    }

    private void cutDialog() {
        Services.CashBreakdown data = Services.breakdown(a.db, a.db.currentCash().l("id"));
        a.promptMoney("Efectivo contado en el cajón", data.expectedCents, counted ->
                a.promptText("Nota del corte (opcional)", "Ej. todo en orden", "", note -> {
                    Services.CutResult result = Services.closeSession(a.db, counted, a.session.id, note);
                    String summary = Receipt.cutSummary(a.db, result);
                    a.screen = "cash";
                    a.render();
                    a.showReceipt("Corte de caja", summary);
                    String message = "Corte guardado. Diferencia: " + Money.fmt(result.differenceCents);
                    a.toast(message);
                }));
    }

    private void cashSessions() {
        a.title("Cortes anteriores", "Historial de cajas cerradas.");
        List<LonchiDb.Row> sessions = a.db.cashSessions(30);
        if (sessions.isEmpty()) a.body.addView(a.hint("Todavía no hay cortes."));
        for (LonchiDb.Row session : sessions) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            info.addView(a.text("Caja #" + session.l("id"), 15, MainActivity.BROWN));
            info.addView(a.hint(a.dateText(session.s("opened_at")) + " → " + a.dateText(session.s("closed_at"))));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            long difference = session.l("difference_cents");
            head.addView(a.badge(Money.fmt(difference), difference == 0 ? MainActivity.GREEN :
                    (difference < 0 ? MainActivity.RED : MainActivity.ORANGE)));
            card.addView(head);
            card.addView(a.hint("Fondo " + Money.fmt(session.l("opening_cents")) +
                    " · Esperado " + Money.fmt(session.l("expected_cents")) +
                    " · Contado " + Money.fmt(session.l("counted_cents"))));
            if (!session.s("note").isEmpty()) card.addView(a.hint("Nota: " + session.s("note")));
        }
    }

    // ------------------------------------------------------------------
    // Ventas del día
    // ------------------------------------------------------------------

    private void history() {
        a.title("Ventas del día", a.historyDay);
        LinearLayout actions = a.row();
        a.inlineButton(actions, "Cambiar fecha", MainActivity.OUTLINE, 1, () ->
                a.promptText("Fecha de las ventas", "Formato AAAA-MM-DD", a.historyDay, value -> {
                    if (!value.trim().matches("\\d{4}-\\d{2}-\\d{2}")) {
                        throw new IllegalArgumentException("Escribe la fecha como 2026-12-09.");
                    }
                    a.historyDay = value.trim();
                    a.render();
                }));
        a.inlineButton(actions, "Hoy", MainActivity.OUTLINE, 1, () -> {
            a.historyDay = Models.today();
            a.render();
        });
        a.body.addView(actions);

        long paid = a.db.paidTotal(a.historyDay, a.historyDay);
        LonchiDb.Row summary = a.db.salesSummary(a.historyDay, a.historyDay);
        long tips = summary == null ? 0 : summary.l("tips");
        List<LonchiDb.Row> orders = a.db.paidOrders(a.historyDay);
        LinearLayout metrics = a.row();
        a.metric(metrics, "Cobrado", Money.fmt(paid), orders.size() + " cuentas");
        a.metric(metrics, "Propinas", Money.fmt(tips), "Del día");
        a.body.addView(metrics);

        a.body.addView(a.h2("Formas de pago"));
        for (LonchiDb.Row row : a.db.totalsByMethod(a.historyDay, a.historyDay)) {
            LinearLayout line = a.row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(a.text(Models.label(Models.PAYMENT_METHODS, row.s("method")), 14, MainActivity.BROWN),
                    new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(a.text(row.l("tickets") + " tickets · " + Money.fmt(row.l("amount_cents")),
                    13, MainActivity.MUTED));
            a.body.addView(line);
        }

        a.divider(a.body);
        if (orders.isEmpty()) a.body.addView(a.hint("No hay ventas cobradas ese día."));
        for (LonchiDb.Row order : orders) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            info.addView(a.text("#" + order.l("id") + " · " +
                    Models.label(Models.ORDER_KINDS, order.s("kind")), 14, MainActivity.BROWN));
            info.addView(a.hint(a.dateText(order.s("closed_at")) + " · " +
                    (order.s("methods").isEmpty() ? "sin pago" : order.s("methods"))));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            head.addView(a.text(Money.fmt(order.l("subtotal_cents") + order.l("tip_cents")), 15,
                    MainActivity.BROWN));
            card.addView(head);
            LinearLayout actionsRow = a.row();
            a.inlineButton(actionsRow, "Ver ticket", MainActivity.OUTLINE, 1, () -> a.safe(() ->
                    a.showReceipt("Ticket #" + order.l("id"), Receipt.ticket(a.db, order.l("id")))));
            card.addView(actionsRow);
        }
    }

    // ------------------------------------------------------------------
    // Platillos y menú
    // ------------------------------------------------------------------

    private void menu() {
        a.title("Platillos y menú", "Precios, platillos agotados y menú de hoy.");
        a.button(a.body, "＋ Nuevo platillo", MainActivity.PRIMARY, () -> {
            a.productId = 0;
            a.go("productForm");
        });

        a.label(a.body, "Menú de hoy · " + Models.today());
        List<LonchiDb.Row> daily = a.db.dailyMenu(Models.today());
        if (daily.isEmpty()) {
            a.body.addView(a.hint("Hoy se usan los precios normales de cada platillo."));
        }
        for (LonchiDb.Row row : daily) {
            LinearLayout line = a.row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            info.addView(a.text(row.s("name"), 14, MainActivity.BROWN));
            info.addView(a.hint(Money.fmt(row.l("price_cents")) + (row.b("available") ? "" : " · no disponible")));
            line.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            Button price = a.makeButton("Precio", MainActivity.GHOST);
            price.setOnClickListener(v -> a.promptMoney("Precio de hoy para " + row.s("name"),
                    row.l("price_cents"), cents -> {
                        Services.setDailyMenu(a.db, row.l("product_id"), cents, Models.today(), row.b("available"));
                        a.render();
                    }));
            line.addView(price);
            Button remove = a.makeButton("Quitar", MainActivity.GHOST);
            remove.setOnClickListener(v -> {
                a.db.removeDailyMenu(Models.today(), row.l("product_id"));
                a.render();
            });
            line.addView(remove);
            a.body.addView(line);
        }
        a.button(a.body, "Agregar platillo al menú de hoy", MainActivity.OUTLINE, () -> {
            List<LonchiDb.Row> products = a.db.products(null, "", true);
            if (products.isEmpty()) {
                a.showError("Primero crea platillos.");
                return;
            }
            String[] labels = new String[products.size()];
            for (int i = 0; i < products.size(); i++) {
                labels[i] = products.get(i).s("name") + " · " + Money.fmt(products.get(i).l("price_cents"));
            }
            a.choose("Platillo del menú", labels, index -> {
                LonchiDb.Row product = products.get(index);
                a.promptMoney("Precio de hoy para " + product.s("name"), product.l("price_cents"),
                        cents -> {
                            Services.setDailyMenu(a.db, product.l("id"), cents, Models.today(), true);
                            a.render();
                        });
            });
        });

        a.label(a.body, "Platillos");
        List<LonchiDb.Row> products = a.db.products(null, "", false);
        if (products.isEmpty()) a.body.addView(a.hint("No hay platillos. Crea el primero."));
        for (LonchiDb.Row product : products) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            TextView name = a.text(product.s("name"), 15, MainActivity.BROWN);
            name.setTypeface(null, Typeface.BOLD);
            info.addView(name);
            info.addView(a.hint(product.s("category") + " · " + Money.fmt(product.l("price_cents"))
                    + (product.b("is_package") ? " · paquete" : "")));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            if (!product.b("active")) head.addView(a.badge("Baja", MainActivity.RED));
            else if (product.b("sold_out")) head.addView(a.badge("Agotado", MainActivity.RED));
            else head.addView(a.badge("Disponible", MainActivity.GREEN));
            card.addView(head);
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Editar", MainActivity.OUTLINE, 1, () -> {
                a.productId = product.l("id");
                a.go("productForm");
            });
            a.inlineButton(actions, product.b("sold_out") ? "Disponible" : "Agotado",
                    MainActivity.OUTLINE, 1, () -> {
                        a.db.setSoldOut(product.l("id"), !product.b("sold_out"));
                        a.render();
                    });
            a.inlineButton(actions, "Receta", MainActivity.GHOST, 1, () -> {
                a.productId = product.l("id");
                a.go("recipe");
            });
            card.addView(actions);
        }
    }

    private void productForm() {
        boolean isNew = a.productId == 0;
        LonchiDb.Row product = isNew ? null : a.db.product(a.productId);
        if (!isNew && product == null) {
            a.go("menu");
            return;
        }
        a.title(isNew ? "Nuevo platillo" : "Editar platillo",
                isNew ? "Se guardará en el menú de esta lonchería." : "Cambia el precio o el nombre cuando quieras.");

        LinearLayout card = a.card(a.body);
        final EditText name = a.input(card, "Nombre del platillo", isNew ? "" : product.s("name"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        final EditText category = a.input(card, "Categoría (Comida, Bebidas, Postres…)",
                isNew ? "Comida" : product.s("category"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        final EditText price = a.input(card, "Precio en pesos", isNew ? "" : Money.plain(product.l("price_cents")),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final CheckBox isPackage = new CheckBox(a);
        isPackage.setText("Es un paquete o combo");
        isPackage.setTextColor(MainActivity.BROWN);
        isPackage.setChecked(!isNew && product.b("is_package"));
        card.addView(isPackage);

        final CheckBox needsGuiso = new CheckBox(a);
        needsGuiso.setText("Pide guiso al venderlo (tacos, tortas, panuchos, salbutes…)");
        needsGuiso.setTextColor(MainActivity.BROWN);
        needsGuiso.setChecked(!isNew && product.b("needs_guiso"));
        card.addView(needsGuiso);

        a.button(a.body, isNew ? "Crear platillo" : "Guardar cambios", MainActivity.PRIMARY, () -> {
            try {
                long cents = Money.parse(price.getText().toString());
                long id = Services.saveProduct(a.db, isNew ? null : a.productId,
                        name.getText().toString(), category.getText().toString(), cents,
                        isPackage.isChecked(), null, needsGuiso.isChecked());
                a.productId = id;
                a.toast("Platillo guardado");
                a.screen = "productForm";
                a.render();
            } catch (Exception e) {
                a.showError(e);
            }
        });

        if (!isNew) {
            a.label(a.body, "Presentaciones (tamaño o sabor, opcional)");
            a.body.addView(a.hint("Útil para refrescos y aguas: al tocar el platillo en la venta se pedirá elegir una. " +
                    "Si agregas presentaciones, cada una lleva su propio precio."));
            List<LonchiDb.Row> variants = a.db.variants(a.productId);
            for (LonchiDb.Row variant : variants) {
                LinearLayout line = a.row();
                line.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout info = a.column();
                TextView variantName = a.text(variant.s("name"), 14, MainActivity.BROWN);
                variantName.setTypeface(null, Typeface.BOLD);
                info.addView(variantName);
                info.addView(a.hint(Money.fmt(variant.l("price_cents"))
                        + (variant.b("active") ? "" : " · pausada")));
                line.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
                Button editVariant = a.makeButton("Editar", MainActivity.GHOST);
                editVariant.setOnClickListener(v -> a.promptText("Presentación", "Nombre (ej. Coca-Cola 1 L)",
                        variant.s("name"), newName -> a.promptMoney("Precio de " + newName.trim(),
                                variant.l("price_cents"), priceCents -> {
                                    try {
                                        Services.saveVariant(a.db, variant.l("id"), a.productId, newName,
                                                priceCents, variant.b("active"));
                                        a.render();
                                    } catch (Exception e) { a.showError(e); }
                                })));
                line.addView(editVariant);
                Button toggle = a.makeButton(variant.b("active") ? "Pausar" : "Activar", MainActivity.GHOST);
                toggle.setOnClickListener(v -> {
                    try {
                        Services.saveVariant(a.db, variant.l("id"), a.productId, variant.s("name"),
                                variant.l("price_cents"), !variant.b("active"));
                    } catch (Exception e) {
                        a.showError(e);
                        return;
                    }
                    a.render();
                });
                line.addView(toggle);
                Button deleteVariant = a.makeButton("Quitar", MainActivity.GHOST);
                deleteVariant.setOnClickListener(v -> a.confirm("Borrar presentación",
                        "¿Borrar «" + variant.s("name") + "»? Las ventas anteriores se conservan.",
                        () -> { a.db.deleteVariant(variant.l("id")); a.render(); }));
                line.addView(deleteVariant);
                a.body.addView(line);
            }
            a.button(a.body, "Agregar presentación", MainActivity.OUTLINE, () ->
                    a.promptText("Nueva presentación", "Ej. Coca-Cola 1 L, Media hora, Grande", "", newVariant ->
                            a.promptMoney("Precio de «" + newVariant.trim() + "»",
                                    product == null ? 0 : product.l("price_cents"), cents -> {
                                        try {
                                            Services.createVariant(a.db, a.productId, newVariant, cents);
                                            a.render();
                                        } catch (Exception e) {
                                            a.showError(e);
                                        }
                                    })));
        }

        if (isPackage.isChecked() && a.productId > 0) {
            a.label(a.body, "Componentes del paquete");
            List<LonchiDb.Row> parts = a.db.packageItems(a.productId);
            if (parts.isEmpty()) a.body.addView(a.hint("Agrega qué incluye el paquete."));
            for (LonchiDb.Row part : parts) {
                LinearLayout line = a.row();
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.addView(a.text(part.i("qty") + " × " + part.s("name"), 14, MainActivity.BROWN),
                        new LinearLayout.LayoutParams(0, -2, 1));
                Button remove = a.makeButton("Quitar", MainActivity.GHOST);
                remove.setOnClickListener(v -> {
                    List<String[]> remaining = new ArrayList<>();
                    for (LonchiDb.Row other : a.db.packageItems(a.productId)) {
                        if (other.l("id") == part.l("id")) continue;
                        remaining.add(new String[]{other.s("name"), String.valueOf(other.i("qty")),
                                other.s("product_id")});
                    }
                    a.db.replacePackageItems(a.productId, remaining);
                    a.render();
                });
                line.addView(remove);
                a.body.addView(line);
            }
            a.button(a.body, "Agregar componente", MainActivity.OUTLINE, () ->
                    a.promptText("Componente", "Ej. Agua fresca", "", partName ->
                            a.promptNumber("Cantidad", "Cantidad incluida", 1, qty -> {
                                if (partName.trim().isEmpty()) {
                                    throw new IllegalArgumentException("Escribe el nombre del componente.");
                                }
                                List<String[]> parts2 = new ArrayList<>();
                                for (LonchiDb.Row row : a.db.packageItems(a.productId)) {
                                    parts2.add(new String[]{row.s("name"), String.valueOf(row.i("qty")),
                                            row.s("product_id")});
                                }
                                parts2.add(new String[]{partName.trim(), String.valueOf((int) qty)});
                                a.db.replacePackageItems(a.productId, parts2);
                                a.render();
                            })));
        }

        if (!isNew) {
            LinearLayout actions = a.row();
            a.inlineButton(actions, product.b("sold_out") ? "Marcar disponible" : "Marcar agotado",
                    MainActivity.OUTLINE, 1, () -> {
                        a.db.setSoldOut(a.productId, !product.b("sold_out"));
                        a.render();
                    });
            a.inlineButton(actions, "Receta", MainActivity.OUTLINE, 1, () -> a.go("recipe"));
            a.body.addView(actions);
            a.button(a.body, "Dar de baja el platillo", MainActivity.DANGER, () ->
                    a.confirm("Dar de baja", "Si el platillo ya tiene ventas solo se ocultará; si no, se borrará.",
                            () -> {
                                boolean deleted = Services.deleteProduct(a.db, a.productId);
                                a.productId = 0;
                                a.go("menu");
                                a.toast(deleted ? "Platillo borrado" : "Platillo dado de baja");
                            }));
        }
    }

    private void recipe() {
        LonchiDb.Row product = a.productId == 0 ? null : a.db.product(a.productId);
        if (product == null) {
            a.go("menu");
            return;
        }
        a.title("Receta de " + product.s("name"),
                "Cada venta descuenta estos insumos del inventario.");
        List<LonchiDb.Row> ingredients = a.db.productIngredients(a.productId);
        if (ingredients.isEmpty()) a.body.addView(a.hint("Sin receta: las ventas no descuentan inventario de este platillo."));
        for (LonchiDb.Row ingredient : ingredients) {
            LinearLayout line = a.row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(a.text(ingredient.d("qty") + " " + ingredient.s("unit") + " · " +
                    ingredient.s("name"), 14, MainActivity.BROWN), new LinearLayout.LayoutParams(0, -2, 1));
            Button remove = a.makeButton("Quitar", MainActivity.GHOST);
            remove.setOnClickListener(v -> {
                List<double[]> rows = new ArrayList<>();
                for (LonchiDb.Row row : a.db.productIngredients(a.productId)) {
                    if (row.l("id") == ingredient.l("id")) continue;
                    rows.add(new double[]{row.l("item_id"), row.d("qty")});
                }
                Services.setRecipe(a.db, a.productId, rows);
                a.render();
            });
            line.addView(remove);
            a.body.addView(line);
        }
        a.button(a.body, "Agregar insumo a la receta", MainActivity.PRIMARY, () -> {
            List<LonchiDb.Row> items = a.db.inventoryItems(true);
            if (items.isEmpty()) {
                a.showError("Primero agrega insumos en Inventario.");
                return;
            }
            String[] labels = new String[items.size()];
            for (int i = 0; i < items.size(); i++) {
                labels[i] = items.get(i).s("name") + " (" + items.get(i).s("unit") + ")";
            }
            a.choose("Insumo", labels, index -> a.promptNumber("Cantidad por platillo",
                    "Ej. 0.15", 0, qty -> {
                        List<double[]> rows = new ArrayList<>();
                        for (LonchiDb.Row row : a.db.productIngredients(a.productId)) {
                            rows.add(new double[]{row.l("item_id"), row.d("qty")});
                        }
                        rows.add(new double[]{items.get(index).l("id"), qty});
                        Services.setRecipe(a.db, a.productId, rows);
                        a.render();
                    }));
        });
        a.button(a.body, "Volver al platillo", MainActivity.OUTLINE, () -> a.go("productForm"));
    }

    // ------------------------------------------------------------------
    // Inventario
    // ------------------------------------------------------------------

    private void inventory() {
        a.title("Inventario", "Insumos, existencias y recetas.");
        a.button(a.body, "＋ Nuevo insumo", MainActivity.PRIMARY, () -> {
            a.inventoryId = 0;
            a.go("inventoryItem");
        });
        a.metric(a.body, "Valor aproximado del inventario", Money.fmt(Services.inventoryValue(a.db)),
                "Costo × existencia");

        List<LonchiDb.Row> low = a.db.lowStock();
        if (!low.isEmpty()) {
            LinearLayout card = a.card(a.body);
            card.setBackground(a.shape(MainActivity.SOFT_RED, 0, 14));
            card.addView(a.text("⚠️ Insumos bajos", 14, MainActivity.RED));
            StringBuilder names = new StringBuilder();
            for (LonchiDb.Row row : low) {
                if (names.length() > 0) names.append(", ");
                names.append(row.s("name"));
            }
            card.addView(a.hint(names.toString()));
        }

        List<LonchiDb.Row> items = a.db.inventoryItems(false);
        if (items.isEmpty()) a.body.addView(a.hint("Aún no hay insumos. Agrega el primero."));
        for (LonchiDb.Row item : items) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            TextView name = a.text(item.s("name"), 15, MainActivity.BROWN);
            name.setTypeface(null, Typeface.BOLD);
            info.addView(name);
            info.addView(a.hint("Existencia " + trim(item.d("stock")) + " " + item.s("unit") +
                    " · mínimo " + trim(item.d("min_stock")) + " · costo " + Money.fmt(item.l("cost_cents"))));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            if (item.d("stock") <= item.d("min_stock")) head.addView(a.badge("Bajo", MainActivity.RED));
            card.addView(head);
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Editar", MainActivity.OUTLINE, 1, () -> {
                a.inventoryId = item.l("id");
                a.go("inventoryItem");
            });
            a.inlineButton(actions, "Movimiento", MainActivity.OUTLINE, 1, () -> inventoryMovement(item));
            card.addView(actions);
        }
        if (!a.db.inventoryEnabled()) {
            a.body.addView(a.hint("El descuento automático de inventario está apagado en Configuraciones."));
        }
    }

    private void inventoryMovement(LonchiDb.Row item) {
        String[] kinds = {"Entrada (compra)", "Salida (merma o uso)", "Ajuste (contar existencia)"};
        a.choose("Movimiento de " + item.s("name"), kinds, index -> {
            String kind = index == 0 ? "entrada" : index == 1 ? "salida" : "ajuste";
            a.promptNumber(index == 2 ? "Existencia contada en " + item.s("unit") : "Cantidad en " + item.s("unit"),
                    "Cantidad", index == 2 ? item.d("stock") : 0, qty ->
                            a.promptText("Nota del movimiento", "Ej. compra, merma, conteo", "", note -> {
                                Services.addInventoryMovement(a.db, item.l("id"), qty, kind, note);
                                a.render();
                            }));
        });
    }

    private void inventoryItem() {
        boolean isNew = a.inventoryId == 0;
        LonchiDb.Row item = isNew ? null : a.db.inventoryItem(a.inventoryId);
        if (!isNew && item == null) {
            a.go("inventory");
            return;
        }
        a.title(isNew ? "Nuevo insumo" : item.s("name"),
                isNew ? "Ej. tortillas, refrescos, jitomate." : "Existencia actual: " +
                        trim(item.d("stock")) + " " + item.s("unit"));

        LinearLayout card = a.card(a.body);
        final EditText name = a.input(card, "Nombre del insumo", isNew ? "" : item.s("name"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        final EditText unit = a.input(card, "Unidad (pieza, kilo, litro, caja)",
                isNew ? "pieza" : item.s("unit"), InputType.TYPE_CLASS_TEXT);
        final EditText stock = a.input(card, "Existencia inicial", isNew ? "0" : Money.plain(0),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        stock.setText(isNew ? "0" : trim(item.d("stock")));
        final EditText min = a.input(card, "Mínimo para avisar", isNew ? "0" : trim(item.d("min_stock")),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText cost = a.input(card, "Costo por unidad en pesos",
                isNew ? "" : Money.plain(item.l("cost_cents")),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        a.button(a.body, isNew ? "Crear insumo" : "Guardar cambios", MainActivity.PRIMARY, () -> {
            try {
                String clean = name.getText().toString().trim();
                if (clean.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del insumo.");
                String unitText = unit.getText().toString().trim();
                if (unitText.isEmpty()) throw new IllegalArgumentException("Escribe la unidad, por ejemplo pieza.");
                double minValue = parseDouble(min.getText().toString(), "el mínimo");
                long costCents = cost.getText().toString().trim().isEmpty() ? 0
                        : Money.parse(cost.getText().toString());
                if (isNew) {
                    double initial = parseDouble(stock.getText().toString(), "la existencia inicial");
                    long id = a.db.createInventoryItem(clean, unitText, 0, minValue, costCents);
                    if (initial > 0) Services.addInventoryMovement(a.db, id, initial, "entrada", "Existencia inicial");
                    a.inventoryId = id;
                    a.toast("Insumo creado");
                } else {
                    a.db.updateInventoryItem(a.inventoryId, clean, unitText, minValue, costCents);
                    a.toast("Insumo actualizado");
                }
                a.go("inventory");
            } catch (Exception e) {
                a.showError(e);
            }
        });

        if (!isNew) {
            a.label(a.body, "Movimientos recientes");
            List<LonchiDb.Row> movements = a.db.inventoryMovements(a.inventoryId, 20);
            if (movements.isEmpty()) a.body.addView(a.hint("Sin movimientos."));
            for (LonchiDb.Row movement : movements) {
                LinearLayout line = a.row();
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.addView(a.text(Models.label(inventoryKinds(), movement.s("kind")) + " · " +
                        trim(movement.d("qty")), 13, MainActivity.BROWN), new LinearLayout.LayoutParams(0, -2, 1));
                line.addView(a.text(a.dateText(movement.s("created_at")), 11, MainActivity.MUTED));
                a.body.addView(line);
                if (!movement.s("note").isEmpty()) a.body.addView(a.hint("   " + movement.s("note")));
            }
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Entrada", MainActivity.OUTLINE, 1, () -> inventoryMovement(item));
            a.inlineButton(actions, "Salida", MainActivity.OUTLINE, 1, () -> inventoryMovement(item));
            a.body.addView(actions);
            a.button(a.body, "Borrar insumo", MainActivity.DANGER, () ->
                    a.confirm("Borrar insumo", "Se borrará «" + item.s("name") + "» y sus recetas. ¿Continuar?", () -> {
                        a.db.exec("DELETE FROM inventory_items WHERE id=?", a.inventoryId);
                        a.inventoryId = 0;
                        a.go("inventory");
                    }));
        }
    }

    private Map<String, String> inventoryKinds() {
        java.util.LinkedHashMap<String, String> map = new java.util.LinkedHashMap<>();
        map.put("entrada", "Entrada");
        map.put("salida", "Salida");
        map.put("venta", "Venta");
        map.put("ajuste", "Ajuste");
        return map;
    }

    // ------------------------------------------------------------------
    // Gastos
    // ------------------------------------------------------------------

    private void expenses() {
        a.title("Gastos", "Compras y pagos del negocio.");
        a.metric(a.body, "Gastos de hoy", Money.fmt(a.db.expenseTotal(Models.today(), Models.today())), null);
        a.button(a.body, "＋ Registrar gasto", MainActivity.PRIMARY, () ->
                a.promptText("¿Qué se compró o pagó?", "Ej. verdura, gas, luz", "", description ->
                        a.promptMoney("Importe del gasto", 0, cents ->
                                a.promptText("Categoría", "Ej. Insumos, Servicios, Otros", "General", category -> {
                                    Services.addExpense(a.db, description, cents, category, a.session.id);
                                    a.render();
                                    a.toast("Gasto registrado");
                                }))));

        List<LonchiDb.Row> list = a.db.expenses(null, null, 100);
        if (list.isEmpty()) a.body.addView(a.hint("Todavía no hay gastos registrados."));
        for (LonchiDb.Row expense : list) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            info.addView(a.text(expense.s("description"), 15, MainActivity.BROWN));
            info.addView(a.hint(expense.s("category") + " · " + a.dateText(expense.s("created_at"))));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            head.addView(a.text(Money.fmt(expense.l("amount_cents")), 15, MainActivity.RED));
            card.addView(head);
            Button delete = a.makeButton("Borrar", MainActivity.GHOST);
            delete.setOnClickListener(v -> a.confirm("Borrar gasto", "¿Borrar «" + expense.s("description") + "»?",
                    () -> { a.db.deleteExpense(expense.l("id")); a.render(); }));
            card.addView(delete);
        }
    }

    // ------------------------------------------------------------------
    // Reportes
    // ------------------------------------------------------------------

    private void reports() {
        a.title("Reportes", "Resultados del " + a.reportStart + " al " + a.reportEnd);
        LinearLayout chips = a.chips(a.body);
        a.chip(chips, "Hoy", a.reportStart.equals(Models.today()) && a.reportEnd.equals(Models.today()), () -> {
            a.reportStart = Models.today();
            a.reportEnd = Models.today();
            a.render();
        });
        a.chip(chips, "Ayer", false, () -> {
            a.reportStart = dayOffset(-1);
            a.reportEnd = dayOffset(-1);
            a.render();
        });
        a.chip(chips, "Últimos 7 días", false, () -> {
            a.reportStart = dayOffset(-6);
            a.reportEnd = Models.today();
            a.render();
        });
        LinearLayout range = a.row();
        a.inlineButton(range, "Desde", MainActivity.OUTLINE, 1, () -> a.promptText("Fecha inicial",
                "AAAA-MM-DD", a.reportStart, value -> {
                    a.reportStart = validDate(value);
                    a.render();
                }));
        a.inlineButton(range, "Hasta", MainActivity.OUTLINE, 1, () -> a.promptText("Fecha final",
                "AAAA-MM-DD", a.reportEnd, value -> {
                    a.reportEnd = validDate(value);
                    a.render();
                }));
        a.body.addView(range);

        LonchiDb.Row summary = a.db.salesSummary(a.reportStart, a.reportEnd);
        long subtotal = summary == null ? 0 : summary.l("subtotal");
        long paid = a.db.paidTotal(a.reportStart, a.reportEnd);
        long tips = summary == null ? 0 : summary.l("tips");
        long expenses = a.db.expenseTotal(a.reportStart, a.reportEnd);
        long tickets = summary == null ? 0 : summary.l("tickets");

        LinearLayout metrics = a.row();
        a.metric(metrics, "Ventas", Money.fmt(subtotal), tickets + " tickets");
        a.metric(metrics, "Cobrado", Money.fmt(paid), "Incluye propinas");
        a.body.addView(metrics);
        LinearLayout metrics2 = a.row();
        a.metric(metrics2, "Propinas", Money.fmt(tips), null);
        a.metric(metrics2, "Utilidad aprox.", Money.fmt(subtotal - expenses),
                "Ventas − gastos " + Money.fmt(expenses));
        a.body.addView(metrics2);

        a.label(a.body, "Por forma de pago");
        List<LonchiDb.Row> methods = a.db.totalsByMethod(a.reportStart, a.reportEnd);
        if (methods.isEmpty()) a.body.addView(a.hint("Sin pagos en ese periodo."));
        for (LonchiDb.Row row : methods) {
            LinearLayout line = a.row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(a.text(Models.label(Models.PAYMENT_METHODS, row.s("method")), 14, MainActivity.BROWN),
                    new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(a.text(Money.fmt(row.l("amount_cents")) + " · " + row.l("tickets") + " tickets",
                    13, MainActivity.MUTED));
            a.body.addView(line);
        }

        a.label(a.body, "Platillos más vendidos");
        List<LonchiDb.Row> top = a.db.topProducts(a.reportStart, a.reportEnd, 8);
        if (top.isEmpty()) a.body.addView(a.hint("Sin ventas en ese periodo."));
        for (LonchiDb.Row row : top) {
            LinearLayout line = a.row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(a.text(row.s("name"), 14, MainActivity.BROWN), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(a.text(row.l("qty") + " pzas · " + Money.fmt(row.l("total_cents")), 13, MainActivity.MUTED));
            a.body.addView(line);
        }

        a.label(a.body, "Ventas por día");
        List<LonchiDb.Row> days = a.db.salesByDay(a.reportStart, a.reportEnd);
        if (days.isEmpty()) a.body.addView(a.hint("Sin días con ventas."));
        for (LonchiDb.Row row : days) {
            LinearLayout line = a.row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(a.text(row.s("day"), 14, MainActivity.BROWN), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(a.text(Money.fmt(row.l("subtotal_cents")) + " · " + row.l("tickets") + " tickets",
                    13, MainActivity.MUTED));
            a.body.addView(line);
        }

        LonchiDb.Row credit = a.db.creditSummary();
        a.label(a.body, "Fiado");
        a.body.addView(a.hint("Saldo pendiente: " + Money.fmt(credit == null ? 0 : credit.l("total")) +
                " · Clientes con deuda: " + (credit == null ? 0 : credit.l("debtors"))));

        a.button(a.body, "Exportar reporte (CSV)", MainActivity.OUTLINE, this::exportReport);
    }

    private void exportReport() {
        StringBuilder csv = new StringBuilder();
        csv.append("Reporte LONCHI;").append(a.reportStart).append(";").append(a.reportEnd).append('\n');
        csv.append("Sección;Concepto;Tickets;Importe\n");
        for (LonchiDb.Row row : a.db.totalsByMethod(a.reportStart, a.reportEnd)) {
            csv.append("Pago;").append(Models.label(Models.PAYMENT_METHODS, row.s("method"))).append(';')
                    .append(row.l("tickets")).append(';').append(Money.plain(row.l("amount_cents"))).append('\n');
        }
        for (LonchiDb.Row row : a.db.salesByDay(a.reportStart, a.reportEnd)) {
            csv.append("Día;").append(row.s("day")).append(';').append(row.l("tickets")).append(';')
                    .append(Money.plain(row.l("subtotal_cents"))).append('\n');
        }
        for (LonchiDb.Row row : a.db.topProducts(a.reportStart, a.reportEnd, 50)) {
            csv.append("Platillo;").append(row.s("name").replace(";", ",")).append(';')
                    .append(row.l("qty")).append(';').append(Money.plain(row.l("total_cents"))).append('\n');
        }
        LonchiDb.Row summary = a.db.salesSummary(a.reportStart, a.reportEnd);
        csv.append("Resumen;Ventas;").append(summary == null ? 0 : summary.l("tickets")).append(';')
                .append(Money.plain(summary == null ? 0 : summary.l("subtotal"))).append('\n');
        csv.append("Resumen;Propinas;;").append(Money.plain(a.db.tipTotal(a.reportStart, a.reportEnd))).append('\n');
        csv.append("Resumen;Gastos;;").append(Money.plain(a.db.expenseTotal(a.reportStart, a.reportEnd))).append('\n');
        File file = a.writeTextFile("reportes", "reporte-" + a.reportStart + "-a-" + a.reportEnd + "-" +
                a.stamp() + ".csv", csv.toString());
        a.shareFile(file, "text/csv", "Compartir reporte");
    }

    // ------------------------------------------------------------------
    // Fiado y clientes
    // ------------------------------------------------------------------

    private void credit() {
        a.title("Fiado y clientes", "Lo que te deben y los abonos que reciben.");
        LonchiDb.Row summary = a.db.creditSummary();
        LinearLayout metrics = a.row();
        a.metric(metrics, "Total fiado", Money.fmt(summary == null ? 0 : summary.l("total")), "Saldo pendiente");
        a.metric(metrics, "Clientes con deuda", String.valueOf(summary == null ? 0 : summary.l("debtors")), null);
        a.body.addView(metrics);

        a.button(a.body, "＋ Nuevo cliente", MainActivity.PRIMARY, () -> {
            a.customerId = 0;
            a.go("customer");
        });

        List<LonchiDb.Row> customers = a.db.customers(a.creditSearch);
        if (customers.isEmpty()) a.body.addView(a.hint("Todavía no hay clientes registrados."));
        for (LonchiDb.Row customer : customers) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            TextView name = a.text(customer.s("name"), 15, MainActivity.BROWN);
            name.setTypeface(null, Typeface.BOLD);
            info.addView(name);
            info.addView(a.hint(customer.s("phone").isEmpty() ? "Sin teléfono" : customer.s("phone")));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            head.addView(a.badge(Money.fmt(customer.l("balance_cents")),
                    customer.l("balance_cents") > 0 ? MainActivity.RED : MainActivity.GREEN));
            card.addView(head);
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Ver cliente", MainActivity.OUTLINE, 1, () -> {
                a.customerId = customer.l("id");
                a.go("customer");
            });
            a.inlineButton(actions, "Abonar", MainActivity.SUCCESS, 1, () ->
                    a.promptMoney("Abono de " + customer.s("name"), 0, cents -> {
                        Services.addCreditPayment(a.db, customer.l("id"), cents, "Abono");
                        a.render();
                        a.toast("Abono registrado");
                    }));
            card.addView(actions);
        }
    }

    private void customer() {
        boolean isNew = a.customerId == 0;
        LonchiDb.Row customer = isNew ? null : a.db.customer(a.customerId);
        if (!isNew && customer == null) {
            a.go("credit");
            return;
        }
        a.title(isNew ? "Nuevo cliente" : customer.s("name"),
                isNew ? "Para fiar o llevar el control de sus abonos." : "Debe " +
                        Money.fmt(customer.l("balance_cents")));

        LinearLayout card = a.card(a.body);
        final EditText name = a.input(card, "Nombre completo", isNew ? "" : customer.s("name"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        final EditText phone = a.input(card, "Teléfono (opcional)", isNew ? "" : customer.s("phone"),
                InputType.TYPE_CLASS_PHONE);
        final EditText notes = a.input(card, "Notas (opcional)", isNew ? "" : customer.s("notes"),
                InputType.TYPE_CLASS_TEXT);

        if (isNew) {
            a.button(a.body, "Crear cliente", MainActivity.PRIMARY, () -> {
                long id = Services.createCustomer(a.db, name.getText().toString(),
                        phone.getText().toString(), notes.getText().toString());
                a.customerId = id;
                a.go("credit");
                a.toast("Cliente creado");
            });
            return;
        }

        a.button(a.body, "Guardar datos", MainActivity.OUTLINE, () -> {
            String clean = name.getText().toString().trim();
            if (clean.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del cliente.");
            LonchiDb.Row other = a.db.customerByName(clean);
            if (other != null && other.l("id") != a.customerId) {
                throw new IllegalArgumentException("Ya hay otro cliente con ese nombre.");
            }
            a.db.updateCustomer(a.customerId, clean, phone.getText().toString().trim(),
                    notes.getText().toString().trim());
            a.render();
            a.toast("Datos guardados");
        });

        LinearLayout actions = a.row();
        a.inlineButton(actions, "Abonar", MainActivity.SUCCESS, 1, () ->
                a.promptMoney("Abono de " + customer.s("name"), 0, cents -> {
                    Services.addCreditPayment(a.db, a.customerId, cents, "Abono");
                    a.render();
                    a.toast("Abono registrado");
                }));
        a.inlineButton(actions, "Cargar fiado", MainActivity.OUTLINE, 1, () ->
                a.promptMoney("Nuevo cargo a " + customer.s("name"), 0, cents ->
                        a.promptText("Motivo del cargo", "Ej. comida del día", "", note -> {
                            Services.addCharge(a.db, a.customerId, cents, note, null);
                            a.render();
                        })));
        a.body.addView(actions);

        LinearLayout balance = a.card(a.body);
        balance.addView(a.text("Saldo pendiente", 12, MainActivity.MUTED));
        TextView amount = a.text(Money.fmt(customer.l("balance_cents")), 30,
                customer.l("balance_cents") > 0 ? MainActivity.RED : MainActivity.GREEN);
        amount.setTypeface(null, Typeface.BOLD);
        balance.addView(amount);

        a.label(a.body, "Movimientos");
        List<LonchiDb.Row> entries = a.db.creditEntries(a.customerId, 50);
        if (entries.isEmpty()) a.body.addView(a.hint("Sin cargos ni abonos."));
        for (LonchiDb.Row entry : entries) {
            boolean charge = "cargo".equals(entry.s("kind"));
            LinearLayout line = a.row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            info.addView(a.text(charge ? "Cargo" : "Abono", 14,
                    charge ? MainActivity.RED : MainActivity.GREEN));
            info.addView(a.hint(a.dateText(entry.s("created_at")) +
                    (entry.s("note").isEmpty() ? "" : " · " + entry.s("note"))));
            line.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(a.text((charge ? "+ " : "− ") + Money.fmt(entry.l("amount_cents")), 14,
                    MainActivity.BROWN));
            a.body.addView(line);
        }
    }

    // ------------------------------------------------------------------
    // Empleados
    // ------------------------------------------------------------------

    private void staff() {
        a.title("Empleados", "Cada quien entra con su usuario y PIN.");
        a.button(a.body, "＋ Nuevo empleado", MainActivity.PRIMARY, () -> {
            a.staffId = 0;
            a.go("staffForm");
        });
        for (LonchiDb.Row row : a.db.staffList()) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            TextView name = a.text(row.s("name") + (row.l("id") == a.session.id ? " (tú)" : ""), 15,
                    MainActivity.BROWN);
            name.setTypeface(null, Typeface.BOLD);
            info.addView(name);
            info.addView(a.hint(Models.label(Models.ROLE_LABELS, row.s("role")) + " · @" + row.s("username")));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            head.addView(a.badge(row.b("active") ? "Activo" : "Inactivo",
                    row.b("active") ? MainActivity.GREEN : MainActivity.RED));
            card.addView(head);
            Button edit = a.makeButton("Editar", MainActivity.OUTLINE);
            edit.setOnClickListener(v -> {
                a.staffId = row.l("id");
                a.go("staffForm");
            });
            card.addView(edit);
        }
        a.body.addView(a.hint("Permisos: el dueño ve todo; el cajero vende, cobra caja, fiado y reportes; " +
                "cocina solo ve comandas."));
    }

    private void staffForm() {
        boolean isNew = a.staffId == 0;
        LonchiDb.Row row = isNew ? null : a.db.staff(a.staffId);
        if (!isNew && row == null) {
            a.go("staff");
            return;
        }
        a.title(isNew ? "Nuevo empleado" : "Editar empleado",
                isNew ? "Dale acceso propio y un PIN." : "Puedes cambiar el puesto y el PIN.");

        String[] roleKeys = Models.ROLE_LABELS.keySet().toArray(new String[0]);
        String[] roleLabels = Models.ROLE_LABELS.values().toArray(new String[0]);
        int selected = isNew ? 1 : Math.max(0, Arrays.asList(roleKeys).indexOf(row.s("role")));

        LinearLayout card = a.card(a.body);
        final EditText name = a.input(card, "Nombre completo", isNew ? "" : row.s("name"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        final EditText username = a.input(card, "Usuario (sin espacios)", isNew ? "" : row.s("username"),
                InputType.TYPE_CLASS_TEXT);
        if (!isNew) username.setEnabled(false);
        a.field(card, "Puesto", new android.view.View(a));
        final Spinner role = a.spinner(card, roleLabels, selected);
        final EditText pin = a.input(card, "PIN de 4 a 6 números", "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        final EditText repeat = a.input(card, "Repite el PIN", "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        if (!isNew) {
            pin.setHint("Nuevo PIN (déjalo vacío para no cambiarlo)");
            repeat.setVisibility(android.view.View.GONE);
        }

        a.button(a.body, isNew ? "Crear empleado" : "Guardar cambios", MainActivity.PRIMARY, () -> {
            try {
                String cleanName = name.getText().toString().trim();
                if (cleanName.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del empleado.");
                String roleKey = roleKeys[role.getSelectedItemPosition()];
                if (isNew) {
                    String one = pin.getText().toString().trim();
                    String two = repeat.getText().toString().trim();
                    if (!one.equals(two)) throw new IllegalArgumentException("Los dos PIN no coinciden.");
                    long id = Services.createStaff(a.db, cleanName, roleKey, one,
                            username.getText().toString());
                    a.staffId = id;
                    a.toast("Empleado creado");
                    a.go("staff");
                    return;
                }
                a.db.renameStaff(a.staffId, cleanName);
                a.db.setStaffRole(a.staffId, roleKey);
                String newPin = pin.getText().toString().trim();
                if (!newPin.isEmpty()) Services.changePin(a.db, a.staffId, newPin);
                a.toast("Empleado actualizado");
                a.go("staff");
            } catch (Exception e) {
                a.showError(e);
            }
        });

        if (!isNew) {
            a.button(a.body, row.b("active") ? "Desactivar acceso" : "Activar acceso",
                    row.b("active") ? MainActivity.DANGER : MainActivity.OUTLINE, () -> {
                        if (a.staffId == a.session.id) {
                            throw new IllegalArgumentException("No puedes desactivar tu propio usuario mientras lo usas.");
                        }
                        Services.setStaffActive(a.db, a.staffId, !row.b("active"));
                        a.render();
                    });
            a.button(a.body, "Borrar empleado", MainActivity.DANGER, () -> {
                if (a.staffId == a.session.id) {
                    a.showError("No puedes borrar tu propio usuario mientras lo usas. Entra con otro y vuelve a intentarlo.");
                    return;
                }
                a.confirm("Borrar empleado", "¿Borrar a «" + row.s("name") + "»? Sus ventas se conservan.", () -> {
                    Services.deleteStaff(a.db, a.staffId);
                    a.staffId = 0;
                    a.go("staff");
                });
            });
        }
    }

    // ------------------------------------------------------------------
    // Configuraciones
    // ------------------------------------------------------------------

    private void settings() {
        a.title("Configuración", "Todo en un solo lugar.");
        LinearLayout tabs = a.chips(a.body);
        a.chip(tabs, "General", "general".equals(a.settingsTab), () -> { a.settingsTab = "general"; a.render(); });
        a.chip(tabs, "Impresora", "printer".equals(a.settingsTab), () -> { a.settingsTab = "printer"; a.render(); });
        a.chip(tabs, "Respaldos", "backups".equals(a.settingsTab), () -> { a.settingsTab = "backups"; a.render(); });
        a.chip(tabs, "Cuentas del software", "accounts".equals(a.settingsTab), () -> { a.settingsTab = "accounts"; a.render(); });
        switch (a.settingsTab == null ? "general" : a.settingsTab) {
            case "printer": printerTab(); break;
            case "backups": backupsTab(); break;
            case "accounts": accountsTab(); break;
            default: generalTab();
        }
    }

    private void generalTab() {
        LinearLayout card = a.card(a.body);
        final EditText name = a.input(card, "Nombre del negocio",
                a.db.setting("business_name", "Mi lonchería"), InputType.TYPE_CLASS_TEXT);
        final EditText address = a.input(card, "Dirección (para el ticket)",
                a.db.setting("business_address", ""), InputType.TYPE_CLASS_TEXT);
        final EditText phone = a.input(card, "Teléfono",
                a.db.setting("business_phone", ""), InputType.TYPE_CLASS_PHONE);
        final EditText footer = a.input(card, "Mensaje al pie del ticket",
                a.db.setting("ticket_footer", "¡Gracias por su visita!"), InputType.TYPE_CLASS_TEXT);

        final EditText tip = a.input(card, "Propina sugerida (%)",
                a.db.setting("tip_suggested_percent", "10"), InputType.TYPE_CLASS_NUMBER);

        final CheckBox inventory = new CheckBox(a);
        inventory.setText("Descontar inventario al vender");
        inventory.setTextColor(MainActivity.BROWN);
        inventory.setChecked(a.db.inventoryEnabled());
        card.addView(inventory);

        a.button(a.body, "Guardar cambios", MainActivity.PRIMARY, () -> {
            try {
                String business = name.getText().toString().trim();
                if (business.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del negocio.");
                String tipRaw = tip.getText().toString().trim();
                int percent = 10;
                if (!tipRaw.isEmpty()) {
                    percent = Integer.parseInt(tipRaw);
                    if (percent < 0 || percent > 100) {
                        throw new IllegalArgumentException("La propina debe estar entre 0 y 100.");
                    }
                }
                a.db.setSetting("business_name", business);
                a.db.setSetting("business_address", address.getText().toString().trim());
                a.db.setSetting("business_phone", phone.getText().toString().trim());
                a.db.setSetting("ticket_footer", footer.getText().toString().trim());
                a.db.setSetting("tip_suggested_percent", String.valueOf(percent));
                a.db.setSetting("inventory_enabled", inventory.isChecked() ? "1" : "0");
                a.render();
                a.toast("Datos guardados");
            } catch (NumberFormatException e) {
                a.showError("Escribe un porcentaje válido, por ejemplo 10.");
            } catch (Exception e) {
                a.showError(e);
            }
        });

        a.body.addView(a.hint("Esta app funciona sin internet. Todos los datos viven en este teléfono; " +
                "haz respaldos con frecuencia. · Lonchi Móvil v" + a.appVersion()));
    }

    // ------------------------------------------------------------------
    // Impresora Bluetooth
    // ------------------------------------------------------------------

    private void printerTab() {
        // El logo y la opción de impresora se muestran siempre; lo demás depende del equipo.
        if (!BtPrinter.available()) {
            a.card(a.body).addView(a.hint("Este equipo no tiene Bluetooth. Conecta una impresora por USB o usa otro teléfono."));
        } else if (!a.hasBluetoothPermission()) {
            LinearLayout card = a.card(a.body);
            card.addView(a.text("Permiso necesario", 15, MainActivity.RED));
            card.addView(a.hint("Android necesita autorización para ver y usar la impresora Bluetooth."));
            a.button(card, "Permitir Bluetooth", MainActivity.PRIMARY, a::requestBluetoothPermission);
        } else {
            if (!BtPrinter.enabled()) {
                LinearLayout card = a.card(a.body);
                card.addView(a.hint("El Bluetooth está apagado. Enciéndelo en los ajustes de Android y vuelve aquí."));
                a.button(card, "Ya lo encendí", MainActivity.OUTLINE, a::render);
            }

        LinearLayout status = a.card(a.body);
        TextView title = a.text(a.printerConfigured() ? "Impresora activa" : "Sin impresora", 16,
                a.printerConfigured() ? MainActivity.GREEN : MainActivity.RED);
        title.setTypeface(null, Typeface.BOLD);
        status.addView(title);
        if (a.printerConfigured()) {
            status.addView(a.hint(a.printerName()));
            status.addView(a.hint("Ancho: " + a.db.setting("printer_width_mm", "80") + " mm"));
        }
        a.button(status, "Elegir impresora vinculada", MainActivity.PRIMARY, () -> {
            List<BtPrinter.DeviceInfo> devices = BtPrinter.bonded(a);
            if (devices.isEmpty()) {
                a.info("Sin impresoras vinculadas",
                        "Primero vincula la impresora desde los ajustes de Bluetooth de Android. " +
                                "Después vuelve a esta pantalla.");
                return;
            }
            String[] names = new String[devices.size() + 1];
            names[0] = "Quitar impresora";
            for (int i = 0; i < devices.size(); i++) {
                names[i + 1] = devices.get(i).name + "\n" + devices.get(i).address;
            }
            a.choose("Impresoras vinculadas", names, index -> {
                if (index == 0) {
                    a.db.setSetting("printer_bt_mac", "");
                    a.db.setSetting("printer_bt_name", "");
                    a.toast("Impresora quitada.");
                } else {
                    BtPrinter.DeviceInfo info = devices.get(index - 1);
                    a.db.setSetting("printer_bt_mac", info.address);
                    a.db.setSetting("printer_bt_name", info.name);
                    a.db.setSetting("printer_bt_enabled", "1");
                    a.toast("Impresora guardada: " + info.name);
                }
                a.render();
            });
        });

        if (a.printerConfigured()) {
            a.button(a.body, "Imprimir prueba", MainActivity.SUCCESS, a::printTest);
        }

        LinearLayout options = a.card(a.body);
        final CheckBox auto = new CheckBox(a);
        auto.setText("Imprimir el ticket automáticamente al cobrar");
        auto.setTextColor(MainActivity.BROWN);
        auto.setChecked("1".equals(a.db.setting("printer_auto", "0")));
        auto.setOnCheckedChangeListener((button, checked) ->
                a.db.setSetting("printer_auto", checked ? "1" : "0"));
        options.addView(auto);

        final CheckBox enabled = new CheckBox(a);
        enabled.setText("Usar la impresora Bluetooth");
        enabled.setTextColor(MainActivity.BROWN);
        enabled.setChecked(!"0".equals(a.db.setting("printer_bt_enabled", "1")));
        enabled.setOnCheckedChangeListener((button, checked) ->
                a.db.setSetting("printer_bt_enabled", checked ? "1" : "0"));
        options.addView(enabled);
        }

        // Tamaño del ticket
        LinearLayout widthCard = a.card(a.body);
        TextView widthTitle = a.text("Ancho del papel", 15, MainActivity.BROWN);
        widthTitle.setTypeface(null, Typeface.BOLD);
        widthCard.addView(widthTitle);
        final Spinner width = a.spinner(widthCard, new String[]{"58 mm", "80 mm"},
                "58".equals(a.db.setting("printer_width_mm", "80")) ? 0 : 1);
        a.button(widthCard, "Guardar ancho", MainActivity.OUTLINE, () -> {
            a.db.setSetting("printer_width_mm", width.getSelectedItemPosition() == 0 ? "58" : "80");
            a.toast("Ancho guardado.");
        });

        // Logo del ticket
        LinearLayout logoCard = a.card(a.body);
        TextView logoTitle = a.text("Logo para los tickets", 16, MainActivity.BROWN);
        logoTitle.setTypeface(null, Typeface.BOLD);
        logoCard.addView(logoTitle);
        logoCard.addView(a.hint(a.hasCustomLogo()
                ? "Se imprime tu logo arriba del ticket."
                : "Se imprime el logo de LONCHI. Si eliges un logo propio, se usará ese en su lugar."));
        android.widget.ImageView preview = a.logoView(a.dp(76));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-2, a.dp(76));
        previewParams.topMargin = a.dp(8);
        logoCard.addView(preview, previewParams);
        LinearLayout logoActions = a.row();
        a.inlineButton(logoActions, a.hasCustomLogo() ? "Cambiar mi logo" : "Elegir mi logo",
                MainActivity.OUTLINE, 1, a::pickLogo);
        if (a.hasCustomLogo()) {
            a.inlineButton(logoActions, "Quitar mi logo", MainActivity.DANGER, 1, () ->
                    a.confirm("Quitar logo", "¿Quitar tu logo? El ticket volverá a usar el logo de LONCHI.",
                            a::removeLogo));
        }
        logoCard.addView(logoActions);

        a.body.addView(a.hint("Consejo: usa una impresora térmica de 58 mm u 80 mm compatible con ESC/POS. " +
                "Las comandas y los cortes también se pueden imprimir desde sus pantallas."));
    }

    // ------------------------------------------------------------------
    // Guisos
    // ------------------------------------------------------------------

    private void guisos() {
        a.title("Guisos y salsas", "Los que puedes elegir al preparar tacos, tortas, panuchos y salbutes.");
        a.button(a.body, "＋ Agregar guiso", MainActivity.PRIMARY, () ->
                a.promptText("Nuevo guiso", "Ej. Asada, Pastor, Chicharrón", "", name -> {
                    if (name.trim().isEmpty()) {
                        throw new IllegalArgumentException("Escribe el nombre del guiso.");
                    }
                    a.promptMoney("Precio extra de «" + name.trim() + "» (0 si está incluido)", 0, cents -> {
                        try {
                            Services.createGuiso(a.db, name, cents);
                            a.toast("Guiso agregado");
                            a.render();
                        } catch (Exception e) {
                            a.showError(e);
                        }
                    });
                }));

        List<LonchiDb.Row> guisos = a.db.guisos(false);
        if (guisos.isEmpty()) {
            a.card(a.body).addView(a.hint("Todavía no hay guisos. Agrega los que manejas: asada, pastor, carnitas…"));
        }
        for (LonchiDb.Row guiso : guisos) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            TextView nameText = a.text(guiso.s("name"), 15, MainActivity.BROWN);
            nameText.setTypeface(null, Typeface.BOLD);
            info.addView(nameText);
            info.addView(a.hint(guiso.l("price_cents") > 0
                    ? "+" + Money.fmt(guiso.l("price_cents")) + " por platillo"
                    : "Sin costo extra"));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            if (!guiso.b("active")) head.addView(a.badge("Pausado", MainActivity.RED));
            card.addView(head);
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Editar", MainActivity.OUTLINE, 1, () ->
                    a.promptText("Guiso", "Nombre", guiso.s("name"), newName ->
                            a.promptMoney("Precio extra de «" + newName.trim() + "»",
                                    guiso.l("price_cents"), price -> {
                                        try {
                                            Services.saveGuiso(a.db, guiso.l("id"), newName, price, guiso.b("active"));
                                            a.render();
                                        } catch (Exception e) {
                                            a.showError(e);
                                        }
                                    })));
            a.inlineButton(actions, guiso.b("active") ? "Pausar" : "Activar", MainActivity.OUTLINE, 1, () -> {
                a.db.setGuisoActive(guiso.l("id"), !guiso.b("active"));
                a.render();
            });
            a.inlineButton(actions, "Borrar", MainActivity.DANGER, 1, () ->
                    a.confirm("Borrar guiso", "¿Borrar «" + guiso.s("name") + "»? Las ventas anteriores se conservan.",
                            () -> { a.db.deleteGuiso(guiso.l("id")); a.render(); }));
            card.addView(actions);
        }

        a.divider(a.body);
        a.label(a.body, "Platillos que piden guiso");
        a.body.addView(a.hint("Marca los platillos que, al pedirlos, preguntan qué guiso lleva el cliente."));
        List<LonchiDb.Row> products = a.db.products(null, "", false);
        for (LonchiDb.Row product : products) {
            CheckBox box = new CheckBox(a);
            String label = product.s("name");
            if (!product.b("active")) label += " (dado de baja)";
            box.setText(label);
            box.setTextColor(MainActivity.BROWN);
            box.setChecked(product.b("needs_guiso"));
            final long productId = product.l("id");
            box.setOnCheckedChangeListener((button, checked) -> a.db.setProductNeedsGuiso(productId, checked));
            a.body.addView(box);
        }
    }

    // ------------------------------------------------------------------
    // Respaldos
    // ------------------------------------------------------------------

    private void backupsTab() {
        a.body.addView(a.hint("Guarda una copia y llévala a otro teléfono si hace falta."));
        a.button(a.body, "💾 Crear respaldo ahora", MainActivity.PRIMARY, () -> a.safe(() -> {
            try {
                BackupService.Info info = BackupService.create(a.db, a, "manual");
                a.render();
                a.toast("Respaldo creado: " + info.name);
            } catch (Exception e) {
                a.showError("No se pudo crear el respaldo: " + e.getMessage());
            }
        }));

        List<BackupService.Info> list = BackupService.list(a);
        if (list.isEmpty()) a.body.addView(a.hint("Todavía no hay respaldos."));
        for (BackupService.Info info : list) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = a.column();
            TextView title = a.text(info.name, 13, MainActivity.BROWN);
            title.setTypeface(null, Typeface.BOLD);
            texts.addView(title);
            texts.addView(a.hint(info.created + " · " + humanSize(info.size)));
            head.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(head);
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Compartir", MainActivity.OUTLINE, 1, () ->
                    a.shareFile(info.file, "application/zip", "Compartir respaldo"));
            a.inlineButton(actions, "Restaurar", MainActivity.DANGER, 1, () ->
                    a.confirm("Restaurar respaldo", "Se reemplazarán los datos actuales por los del respaldo. " +
                            "Se guarda una copia de seguridad antes. ¿Continuar?", () -> a.safe(() -> {
                        try {
                            File safety = BackupService.restore(a.db, a, info.file);
                            a.db = new LonchiDb(a);
                            a.toast("Respaldo restaurado. Copia previa: " + safety.getName());
                            a.go("more");
                        } catch (Exception e) {
                            a.showError("No se pudo restaurar: " + e.getMessage());
                        }
                    })));
            card.addView(actions);
        }

        LinearLayout infoCard = a.card(a.body);
        infoCard.addView(a.text("Consejo", 14, MainActivity.BROWN));
        infoCard.addView(a.hint("Comparte el respaldo por correo, WhatsApp o Drive. " +
                "El archivo contiene toda la base de datos de la lonchería."));
        a.body.addView(a.hint("Archivo de datos: " + a.db.file().getAbsolutePath()));
    }

    // ------------------------------------------------------------------
    // Cuentas del software (apartado protegido con la clave maestra)
    // ------------------------------------------------------------------

    private void accountsTab() {
        if (!a.accountsUnlocked) {
            LinearLayout locked = a.card(a.body);
            TextView title = a.text("Apartado protegido", 16, MainActivity.BROWN);
            title.setTypeface(null, Typeface.BOLD);
            locked.addView(title);
            locked.addView(a.hint("Aquí se administran las cuentas del software. Escribe la clave maestra para entrar."));
            a.button(locked, "Desbloquear", MainActivity.PRIMARY, () ->
                    a.promptPin("Clave maestra", "Escribe la clave maestra", key -> {
                        if (!Master.authorized(a.db, key)) {
                            throw new IllegalArgumentException("La clave maestra no es correcta.");
                        }
                        a.accountsUnlocked = true;
                        a.render();
                    }));
            return;
        }

        LinearLayout base = a.card(a.body);
        TextView baseTitle = a.text("Cuenta predeterminada", 16, MainActivity.BROWN);
        baseTitle.setTypeface(null, Typeface.BOLD);
        base.addView(baseTitle);
        base.addView(a.hint("Siempre está activa y no se puede borrar. Sirve para entrar y desbloquear el equipo cuando nadie más puede."));
        String custom = Master.customUser(a.db);
        base.addView(a.hint(custom.isEmpty()
                ? "Usa el usuario predeterminado de fábrica."
                : "Usuario predeterminado actual: " + custom));
        a.button(base, "Cambiar usuario predeterminado", MainActivity.OUTLINE, () ->
                a.promptPin("Clave maestra", "Escribe la clave maestra", key -> {
                    if (!Master.authorized(a.db, key)) {
                        throw new IllegalArgumentException("La clave maestra no es correcta.");
                    }
                    a.promptText("Usuario predeterminado", "Nuevo usuario; deja vacío para restaurar el de fábrica",
                            Master.customUser(a.db), value -> {
                                if (value == null || value.trim().isEmpty()) {
                                    Master.setUsername(a.db, "");
                                    a.toast("Volvió el usuario predeterminado de fábrica.");
                                } else {
                                    Master.setUsername(a.db, value);
                                    a.toast("Usuario del software actualizado.");
                                }
                                a.render();
                            });
                }));
        base.addView(a.hint("Si abres los datos en otro teléfono, la app pedirá esta cuenta antes de dejarte entrar."));

        LinearLayout clients = a.card(a.body);
        TextView clientsTitle = a.text("Cuentas para tus clientes", 16, MainActivity.BROWN);
        clientsTitle.setTypeface(null, Typeface.BOLD);
        clients.addView(clientsTitle);
        clients.addView(a.hint("Cada cliente del software recibe su propio usuario y contraseña. Le sirven " +
                "para entrar y desbloquear la app si cambia de equipo."));
        a.button(clients, "＋ Crear cuenta", MainActivity.PRIMARY, this::newSoftwareAccountDialog);
        List<LonchiDb.Row> accounts = Services.softwareAccounts(a.db);
        if (accounts.isEmpty()) {
            clients.addView(a.hint("Todavía no hay cuentas de clientes."));
        }
        for (LonchiDb.Row account : accounts) {
            LinearLayout row = a.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            TextView nameText = a.text(account.s("username"), 15, MainActivity.BROWN);
            nameText.setTypeface(null, Typeface.BOLD);
            info.addView(nameText);
            info.addView(a.hint("Creada " + a.dateText(account.s("created_at"))));
            row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            boolean active = account.b("active");
            row.addView(a.badge(active ? "Activa" : "Revocada", active ? MainActivity.GREEN : MainActivity.RED));
            clients.addView(row);
            LinearLayout actions = a.row();
            a.inlineButton(actions, active ? "Revocar" : "Reactivar", MainActivity.OUTLINE, 1, () -> {
                try {
                    Services.setSoftwareAccountActive(a.db, account.l("id"), !active);
                    a.render();
                } catch (Exception e) {
                    a.showError(e);
                }
            });
            a.inlineButton(actions, "Borrar", MainActivity.DANGER, 1, () ->
                    a.confirm("Borrar cuenta", "¿Borrar la cuenta «" + account.s("username")
                                    + "»? Ya no podrá entrar ni desbloquear la app.",
                            () -> {
                                try {
                                    Services.deleteSoftwareAccount(a.db, account.l("id"));
                                    a.render();
                                } catch (Exception e) {
                                    a.showError(e);
                                }
                            }));
            clients.addView(actions);
        }
        a.button(a.body, "Bloquear apartado", MainActivity.OUTLINE, () -> {
            a.accountsUnlocked = false;
            a.render();
        });
    }

    private void newSoftwareAccountDialog() {
        LinearLayout box = a.column();
        box.setPadding(a.dp(20), a.dp(4), a.dp(20), 0);
        final EditText user = a.input(box, "Usuario (sin espacios)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final EditText pass = a.input(box, "Contraseña (mínimo 6 caracteres)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText repeat = a.input(box, "Repite la contraseña", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("Nueva cuenta de cliente")
                .setMessage("El cliente usará este usuario y contraseña para entrar y para desbloquear la app en otro equipo.")
                .setView(box)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Crear", null)
                .create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(vv -> {
            try {
                String username = user.getText().toString().trim();
                String password = pass.getText().toString();
                String repeated = repeat.getText().toString();
                if (!password.equals(repeated)) {
                    throw new IllegalArgumentException("Las contraseñas no coinciden. Escríbelas otra vez.");
                }
                Services.createSoftwareAccount(a.db, username, password);
                a.toast("Cuenta creada. Entrega el usuario y la contraseña al cliente.");
                dialog.dismiss();
                a.render();
            } catch (Exception e) {
                a.showError(e);
            }
        }));
        dialog.show();
    }

    // ------------------------------------------------------------------
    // Ayuda
    // ------------------------------------------------------------------

    private void help() {
        a.title("Ayuda", "Guía rápida de LONCHI.");
        String[][] topics = {
                {"Vender", "Elige el tipo de pedido, toca los platillos y luego «Ver la cuenta» para cobrar. " +
                        "Puedes cobrar en efectivo, tarjeta, transferencia, fiado o mixto. Con tarjeta o transferencia " +
                        "puedes anotar el folio de la operación."},
                {"Mesas", "Abre una mesa, agrega platillos y cobra. Desde la cuenta puedes moverla, unirla con otra " +
                        "o separar platillos en una cuenta nueva."},
                {"Caja", "Abre la caja con tu fondo. Registra entradas y salidas. Al final haz el corte y cuenta " +
                        "el efectivo: la app calcula la diferencia."},
                {"Guisos y presentaciones", "En Guisos defines qué platillos piden guiso (tacos, tortas, panuchos, " +
                        "salbutes…). Al venderlos, toca el platillo y elige uno o varios guisos, o una presentación " +
                        "como «Coca-Cola 1 L». Todo queda escrito en la cuenta, la comanda y el ticket."},
                {"Platillos y menú", "Crea platillos con precio y categoría. Marca agotados y define precios " +
                        "especiales para el menú de hoy."},
                {"Inventario", "Agrega insumos y recetas. Al cobrar una cuenta se descuentan automáticamente " +
                        "si el descuento está activo."},
                {"Fiado", "Registra clientes y sus cargos. Los abonos reducen el saldo. El cliente no puede " +
                        "abonar más de lo que debe."},
                {"Respaldos", "En Configuración → Respaldos. Crea un respaldo y compártelo. Puedes restaurarlo en este u otro teléfono. " +
                        "Los datos nunca salen a internet por sí solos."},
                {"Configuración", "En Configuración tienes pestañas: General (datos del negocio), Impresora " +
                        "(vincular, ancho del papel, logo), Respaldos y Cuentas del software."}
        };
        for (String[] topic : topics) {
            LinearLayout card = a.card(a.body);
            TextView title = a.text(topic[0], 15, MainActivity.BROWN);
            title.setTypeface(null, Typeface.BOLD);
            card.addView(title);
            card.addView(a.hint(topic[1]));
        }
        LinearLayout card = a.card(a.body);
        card.addView(a.text("Privacidad", 15, MainActivity.BROWN));
        card.addView(a.hint("LONCHI funciona sin internet y sin nube. Los datos viven solo en este teléfono. " +
                "El acceso es por empleado con su PIN."));
        a.body.addView(a.text("Versión " + a.appVersion() + " · LONCHI para Android", 12, MainActivity.MUTED));
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private String validDate(String value) {
        String clean = value == null ? "" : value.trim();
        if (!clean.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new IllegalArgumentException("Escribe la fecha como 2026-12-09.");
        }
        return clean;
    }

    private static String dayOffset(int days) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_MONTH, days);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(calendar.getTime());
    }

    private double parseDouble(String raw, String label) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) throw new IllegalArgumentException("Escribe " + label + ".");
        try {
            double parsed = Double.parseDouble(value);
            if (!Double.isFinite(parsed) || parsed < 0) {
                throw new IllegalArgumentException("Escribe " + label + " con un número válido.");
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Escribe " + label + " con un número válido, por ejemplo 2.5.");
        }
    }

    private static String trim(double value) {
        if (value == Math.rint(value)) return String.valueOf((long) value);
        return String.valueOf(Math.round(value * 100) / 100.0);
    }

    private static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
