package com.lonchi.movil;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pantallas de venta: mostrador, cuentas, mesas y cobro. */
public final class PosScreens {
    private final MainActivity a;

    public PosScreens(MainActivity a) {
        this.a = a;
    }

    public boolean handles(String screen) {
        return "sale".equals(screen) || "cart".equals(screen) || "payment".equals(screen)
                || "tables".equals(screen) || "tablesManage".equals(screen);
    }

    public void build(String screen) {
        switch (screen) {
            case "sale": sale(); break;
            case "cart": cart(); break;
            case "payment": payment(); break;
            case "tables": tables(); break;
            case "tablesManage": tablesManage(); break;
            default: a.go("sale");
        }
    }

    // ------------------------------------------------------------------
    // Vender
    // ------------------------------------------------------------------

    private void sale() {
        LonchiDb.Row openOrder = a.orderId > 0 ? a.db.order(a.orderId) : null;
        if (openOrder != null && !"abierta".equals(openOrder.s("status"))) a.orderId = 0;

        a.title("Vender", "Toca un platillo para agregarlo a la cuenta.");

        if (a.orderId > 0) accountBanner(openOrder);

        LinearLayout kinds = a.chips(a.body);
        for (Map.Entry<String, String> entry : Models.ORDER_KINDS.entrySet()) {
            String key = entry.getKey();
            boolean selected = key.equals(a.saleKind);
            a.chip(kinds, entry.getValue(), selected, () -> {
                if ("mesa".equals(key)) {
                    a.go("tables");
                    return;
                }
                a.saleKind = key;
                a.render();
            });
        }

        LinearLayout categories = a.chips(a.body);
        a.chip(categories, "Todos", "Todos".equals(a.saleCategory), () -> {
            a.saleCategory = "Todos";
            a.render();
        });
        for (String category : a.db.categories()) {
            a.chip(categories, category, category.equals(a.saleCategory), () -> {
                a.saleCategory = category;
                a.render();
            });
        }

        LinearLayout searchRow = a.row();
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText search = a.bareInput("Buscar platillo", a.saleSearch, InputType.TYPE_CLASS_TEXT);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        a.body.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));

        GridLayout grid = a.grid(a.body, 2);
        fillProducts(grid);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                a.saleSearch = s.toString();
                fillProducts(grid);
            }
        });

        if (a.orderId == 0 && a.session.can("tables")) {
            a.button(a.body, "Abrir una mesa", MainActivity.OUTLINE, () -> a.go("tables"));
        }
    }

    private void accountBanner(LonchiDb.Row order) {
        LinearLayout card = a.card(a.body);
        card.setBackground(a.shape(MainActivity.SOFT_ORANGE, 0, 14));
        LinearLayout head = a.row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = a.text("Cuenta #" + a.orderId + " · " +
                Models.label(Models.ORDER_KINDS, order.s("kind")), 14, MainActivity.BROWN);
        title.setTypeface(null, Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(a.badge(Money.fmt(a.db.orderSubtotal(a.orderId)), MainActivity.ORANGE));
        card.addView(head);
        String table = a.db.orderSummary(a.orderId) == null ? "" : a.db.orderSummary(a.orderId).s("table_name");
        if (!table.isEmpty()) card.addView(a.hint(table));
        a.button(card, "Ver la cuenta y cobrar", MainActivity.PRIMARY, () -> a.go("cart"));
    }

    private void fillProducts(GridLayout grid) {
        grid.removeAllViews();
        List<LonchiDb.Row> products = a.db.products(a.saleCategory, a.saleSearch, true);
        int index = 0;
        int columns = grid.getColumnCount();
        for (LonchiDb.Row product : products) {
            if (product.b("sold_out")) continue;
            Long menuPrice = a.db.dailyMenuPrice(product.l("id"), Models.today());
            long price = menuPrice == null ? product.l("price_cents") : menuPrice;
            final long id = product.l("id");
            Button tile = a.makeButton(product.s("name") + "\n" + Money.fmt(price), MainActivity.OUTLINE);
            tile.setTextSize(14);
            tile.setMinHeight(a.dp(84));
            tile.setGravity(Gravity.CENTER);
            tile.setOnClickListener(v -> a.safe(() -> addProduct(id)));
            a.gridAdd(grid, tile, index++);
        }
        if (index == 0) {
            TextView empty = a.hint("No hay platillos con ese filtro. Cambia la categoría o la búsqueda.");
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.columnSpec = GridLayout.spec(0, columns, 1f);
            params.width = 0;
            params.topMargin = a.dp(8);
            grid.addView(empty, params);
        }
    }

    private void addProduct(long productId) {
        if (a.orderId == 0 && "domicilio".equals(a.saleKind)) {
            a.promptText("Pedido a domicilio", "Nombre de quien pide", a.saleCustomer, name -> {
                if (name == null || name.trim().isEmpty()) {
                    throw new IllegalArgumentException("Escribe el nombre de quien pide.");
                }
                a.saleCustomer = name.trim();
                a.promptText("Dirección de entrega", "Calle y número", a.saleAddress, address -> {
                    a.saleAddress = address == null ? "" : address.trim();
                    a.promptText("Teléfono de contacto", "Teléfono (opcional)", a.salePhone, phone -> {
                        a.salePhone = phone == null ? "" : phone.trim();
                        a.orderId = Services.startOrder(a.db, "domicilio", null, a.saleCustomer,
                                a.saleAddress, a.salePhone, a.session.id);
                        completeAdd(productId);
                    });
                });
            });
            return;
        }
        ensureOrder();
        completeAdd(productId);
    }

    private void ensureOrder() {
        if (a.orderId == 0) {
            a.orderId = Services.startOrder(a.db, a.saleKind, null, null, null, null, a.session.id);
        }
        LonchiDb.Row order = a.db.order(a.orderId);
        if (order == null || !"abierta".equals(order.s("status"))) {
            a.orderId = Services.startOrder(a.db, a.saleKind, null, null, null, null, a.session.id);
        }
    }

    private void completeAdd(long productId) {
        LonchiDb.Row product = a.db.product(productId);
        if (product == null) {
            a.showError("Ese platillo ya no existe. Actualiza la pantalla.");
            return;
        }
        List<LonchiDb.Row> variants = new ArrayList<>();
        for (LonchiDb.Row variant : a.db.variants(productId)) {
            if (variant.b("active")) variants.add(variant);
        }
        final int[] quantity = {1};
        if (!variants.isEmpty()) {
            showVariantPicker(product, productId, variants, quantity);
            return;
        }
        continueAdd(product, productId, null, quantity);
    }

    private void continueAdd(LonchiDb.Row product, long productId, String[] variantOption, int[] quantity) {
        if (!product.b("needs_guiso")) {
            finishAdd(productId, mergeOptions(variantOption, null), quantity[0]);
            return;
        }
        List<LonchiDb.Row> guisos = a.db.guisos(true);
        if (guisos.isEmpty()) {
            finishAdd(productId, mergeOptions(variantOption, null), quantity[0]);
            return;
        }
        showGuisoPicker(product, productId, variantOption, guisos, quantity);
    }

    /** Diálogo con lista de presentaciones contratadas para el platillo. */
    private void showVariantPicker(LonchiDb.Row product, long productId, List<LonchiDb.Row> variants, int[] quantity) {
        String[] labels = new String[variants.size()];
        for (int i = 0; i < variants.size(); i++) {
            labels[i] = variants.get(i).s("name") + " · " + Money.fmt(variants.get(i).l("price_cents"));
        }
        LinearLayout box = a.column();
        box.setPadding(a.dp(4), a.dp(4), a.dp(4), 0);
        final Spinner spinner = a.spinner(box, labels, 0);
        LinearLayout.LayoutParams qtyParams = new LinearLayout.LayoutParams(-1, -2);
        qtyParams.topMargin = a.dp(10);
        box.addView(quantityRow(quantity), qtyParams);
        new AlertDialog.Builder(a)
                .setTitle("Presentación de «" + product.s("name") + "»")
                .setView(box)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Agregar", (dialog, which) -> {
                    LonchiDb.Row chosen = variants.get(spinner.getSelectedItemPosition());
                    continueAdd(product, productId, new String[]{"variante", chosen.s("name"),
                            String.valueOf(chosen.l("price_cents"))}, quantity);
                })
                .show();
    }

    /** Fila «−  cantidad  +» para elegir cuántas unidades se agregan. */
    private LinearLayout quantityRow(int[] quantity) {
        LinearLayout row = a.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = a.text("Cantidad", 13, MainActivity.BROWN);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        Button minus = a.makeButton("−", MainActivity.OUTLINE);
        final TextView count = a.text(String.valueOf(quantity[0]), 17, MainActivity.BROWN);
        count.setTypeface(null, Typeface.BOLD);
        count.setGravity(Gravity.CENTER);
        Button plus = a.makeButton("+", MainActivity.OUTLINE);
        minus.setOnClickListener(v -> {
            if (quantity[0] > 1) {
                quantity[0]--;
                count.setText(String.valueOf(quantity[0]));
            }
        });
        plus.setOnClickListener(v -> {
            if (quantity[0] < 99) {
                quantity[0]++;
                count.setText(String.valueOf(quantity[0]));
            }
        });
        row.addView(minus, new LinearLayout.LayoutParams(a.dp(46), -2));
        row.addView(count, new LinearLayout.LayoutParams(a.dp(48), -2));
        row.addView(plus, new LinearLayout.LayoutParams(a.dp(46), -2));
        return row;
    }

    private List<String[]> mergeOptions(String[] variantOption, List<String[]> guisoOptions) {
        List<String[]> options = new ArrayList<>();
        if (variantOption != null) options.add(variantOption);
        if (guisoOptions != null) options.addAll(guisoOptions);
        return options;
    }

    /** Diálogo con buscador para elegir los guisos del platillo; se pueden elegir varios. */
    private void showGuisoPicker(LonchiDb.Row product, long productId, String[] variantOption,
                                 List<LonchiDb.Row> guisos, int[] quantity) {
        LinearLayout box = a.column();
        box.setPadding(a.dp(4), a.dp(4), a.dp(4), 0);
        final EditText search = a.bareInput("Buscar guiso…", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        box.addView(search);

        ScrollView scroll = new ScrollView(a);
        LinearLayout list = a.column();
        scroll.addView(list);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, a.dp(220));
        scrollParams.topMargin = a.dp(8);
        box.addView(scroll, scrollParams);
        LinearLayout.LayoutParams qtyParams = new LinearLayout.LayoutParams(-1, -2);
        qtyParams.topMargin = a.dp(10);
        box.addView(quantityRow(quantity), qtyParams);

        final Map<Long, Boolean> checked = new LinkedHashMap<>();
        final Map<Long, LonchiDb.Row> byId = new LinkedHashMap<>();
        for (LonchiDb.Row guiso : guisos) {
            checked.put(guiso.l("id"), false);
            byId.put(guiso.l("id"), guiso);
        }

        final Runnable rebuild = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                String filter = search.getText().toString().trim().toLowerCase(Locale.ROOT);
                int shown = 0;
                for (LonchiDb.Row guiso : guisos) {
                    String name = guiso.s("name");
                    if (!filter.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(filter)) continue;
                    CheckBox check = new CheckBox(a);
                    check.setText(name + (guiso.l("price_cents") > 0
                            ? "  (+" + Money.fmt(guiso.l("price_cents")) + ")" : ""));
                    check.setTextColor(MainActivity.BROWN);
                    check.setChecked(Boolean.TRUE.equals(checked.get(guiso.l("id"))));
                    check.setOnCheckedChangeListener((button, value) -> checked.put(guiso.l("id"), value));
                    list.addView(check);
                    shown++;
                }
                if (shown == 0) list.addView(a.hint("Ningún guiso coincide con «" + filter + "»."));
            }
        };
        rebuild.run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { rebuild.run(); }
        });

        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("Guisos para «" + product.s("name") + "»")
                .setMessage("Toca para elegir uno o varios. Si no lleva guiso, deja todo sin marcar.")
                .setView(box)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Agregar", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<String[]> guisoOptions = new ArrayList<>();
            for (Map.Entry<Long, Boolean> entry : checked.entrySet()) {
                if (!Boolean.TRUE.equals(entry.getValue())) continue;
                LonchiDb.Row guiso = byId.get(entry.getKey());
                guisoOptions.add(new String[]{"guiso", guiso.s("name"), String.valueOf(guiso.l("price_cents"))});
            }
            dialog.dismiss();
            finishAdd(productId, mergeOptions(variantOption, guisoOptions), quantity[0]);
        }));
        dialog.show();
    }

    private void finishAdd(long productId, List<String[]> options, int quantity) {
        try {
            Services.addProduct(a.db, a.orderId, productId, quantity, "", options);
            a.toast(quantity > 1 ? quantity + " platillos agregados" : "Agregado a la cuenta");
            a.render();
        } catch (Exception e) {
            a.showError(e);
        }
    }

    // ------------------------------------------------------------------
    // Cuenta
    // ------------------------------------------------------------------

    private void cart() {
        lonchiCheck();
        LonchiDb.Row order = a.db.order(a.orderId);
        if (order == null) {
            a.go("sale");
            return;
        }
        a.title("Cuenta #" + a.orderId, Models.label(Models.ORDER_KINDS, order.s("kind"))
                + tableSuffix(order) + " · " + a.dateText(order.s("opened_at")));

        if (!"abierta".equals(order.s("status"))) {
            a.info("Cuenta cerrada", "Esta cuenta ya se cobró o se canceló. Abre una nueva venta.");
            a.go("sale");
            return;
        }

        List<LonchiDb.Row> items = a.db.orderItems(a.orderId);
        if (items.isEmpty()) {
            a.card(a.body).addView(a.hint("Todavía no hay platillos. Elige uno del menú."));
        }
        for (LonchiDb.Row item : items) itemRow(item);

        LinearLayout actions = a.row();
        a.inlineButton(actions, "＋ Agregar", PrimarySlots.primary(), 1, () -> a.go("sale"));
        a.inlineButton(actions, "📝 Comanda", MainActivity.OUTLINE, 1, () -> {
            try {
                a.shareText(Receipt.comanda(a.db, a.orderId));
            } catch (Exception e) {
                a.showError(e);
            }
        });
        a.body.addView(actions);

        LinearLayout totalCard = a.card(a.body);
        totalCard.addView(a.text("Total de platillos", 12, MainActivity.MUTED));
        TextView total = a.text(Money.fmt(a.db.orderSubtotal(a.orderId)), 30, MainActivity.BROWN);
        total.setTypeface(null, Typeface.BOLD);
        totalCard.addView(total);
        if (!order.s("notes").isEmpty()) totalCard.addView(a.hint(order.s("notes")));

        a.button(a.body, "Cobrar la cuenta", MainActivity.SUCCESS, () -> {
            if (a.db.orderItems(a.orderId).isEmpty()) {
                a.showError("La cuenta no tiene platillos. Agrega uno antes de cobrar.");
                return;
            }
            a.payTip = 0;
            a.payMethod = "efectivo";
            a.payReceived = "";
            a.payMixedCash = "";
            a.payReference = "";
            a.payCustomerId = null;
            a.go("payment");
        });

        LinearLayout manage = a.row();
        a.inlineButton(manage, "Mover", MainActivity.OUTLINE, 1, this::moveDialog);
        a.inlineButton(manage, "Unir", MainActivity.OUTLINE, 1, this::mergeDialog);
        a.inlineButton(manage, "Separar", MainActivity.OUTLINE, 1, this::splitDialog);
        a.body.addView(manage);
        a.inlineButton(manage, "Cambiar nota", MainActivity.GHOST, 1, () -> a.promptText("Nota de la cuenta",
                "Ej. sin cebolla, cliente frecuente", order.s("notes"), value -> {
                    a.db.addOrderNote(a.orderId, value.trim());
                    a.render();
                }));

        a.button(a.body, "Cancelar la cuenta", MainActivity.DANGER, () ->
                a.confirm("Cancelar cuenta", "Se cancelará la cuenta #" + a.orderId + " y sus platillos. ¿Continuar?",
                        () -> {
                            Services.cancelOrder(a.db, a.orderId);
                            a.orderId = 0;
                            a.go("sale");
                            a.toast("Cuenta cancelada");
                        }));
    }

    private String tableSuffix(LonchiDb.Row order) {
        LonchiDb.Row summary = a.db.orderSummary(a.orderId);
        String table = summary == null ? "" : summary.s("table_name");
        return table.isEmpty() ? "" : " · " + table;
    }

    private void itemRow(LonchiDb.Row item) {
        LinearLayout card = a.card(a.body);
        LinearLayout head = a.row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout info = a.column();
        TextView name = a.text(item.s("name"), 15, MainActivity.BROWN);
        name.setTypeface(null, Typeface.BOLD);
        info.addView(name);
        info.addView(a.hint(item.i("qty") + " × " + Money.fmt(item.l("unit_price_cents")) +
                "  =  " + Money.fmt(item.i("qty") * item.l("unit_price_cents"))));
        for (LonchiDb.Row option : a.db.itemOptions(item.l("id"))) {
            String line = "· " + option.s("name");
            if ("guiso".equals(option.s("kind")) && option.l("price_cents") > 0) {
                line += "  (+" + Money.fmt(option.l("price_cents")) + ")";
            }
            info.addView(a.hint(line));
        }
        if (!item.s("notes").isEmpty()) info.addView(a.hint("📝 " + item.s("notes")));
        head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(head);

        LinearLayout controls = a.row();
        a.inlineButton(controls, "−", MainActivity.GHOST, 1, () -> {
            Services.changeQty(a.db, item.l("id"), -1);
            a.render();
        });
        a.inlineButton(controls, "＋", MainActivity.GHOST, 1, () -> {
            Services.changeQty(a.db, item.l("id"), 1);
            a.render();
        });
        a.inlineButton(controls, "Nota", MainActivity.OUTLINE, 1, () -> a.promptText("Nota del platillo",
                "Ej. sin salsa", item.s("notes"), value -> {
                    Services.setNote(a.db, item.l("id"), value);
                    a.render();
                }));
        a.inlineButton(controls, "Quitar", MainActivity.DANGER, 1, () ->
                a.confirm("Quitar platillo", "¿Quitar «" + item.s("name") + "» de la cuenta?", () -> {
                    Services.removeItem(a.db, item.l("id"));
                    a.render();
                }));
        card.addView(controls);
    }

    private void moveDialog() {
        List<LonchiDb.Row> tables = a.db.tables();
        List<String> labels = new ArrayList<>();
        final List<Long> ids = new ArrayList<>();
        for (LonchiDb.Row table : tables) {
            long id = table.l("id");
            if (table.l("order_id") == a.orderId) continue;
            if (table.l("order_id") > 0) continue;
            labels.add(table.s("name") + (table.s("area").isEmpty() ? "" : " · " + table.s("area")));
            ids.add(id);
        }
        if (labels.isEmpty()) {
            a.showError("No hay otra mesa libre para mover la cuenta.");
            return;
        }
        a.choose("Mover a la mesa", labels.toArray(new String[0]), index -> {
            Services.moveOrder(a.db, a.orderId, ids.get(index));
            a.render();
            a.toast("Cuenta movida");
        });
    }

    private void mergeDialog() {
        List<LonchiDb.Row> orders = a.db.openOrders(null);
        List<String> labels = new ArrayList<>();
        final List<Long> ids = new ArrayList<>();
        for (LonchiDb.Row order : orders) {
            if (order.l("id") == a.orderId) continue;
            if ("mesa".equals(order.s("kind")) && order.l("id") == 0) continue;
            labels.add("Cuenta #" + order.l("id") + " · " +
                    Models.label(Models.ORDER_KINDS, order.s("kind")) +
                    (order.s("table_name").isEmpty() ? "" : " · " + order.s("table_name")) +
                    " · " + Money.fmt(order.l("subtotal_cents")));
            ids.add(order.l("id"));
        }
        if (labels.isEmpty()) {
            a.showError("No hay otra cuenta abierta para unir.");
            return;
        }
        a.choose("Unir con la cuenta", labels.toArray(new String[0]), index -> {
            long target = Services.mergeOrders(a.db, a.orderId, ids.get(index));
            a.orderId = target;
            a.render();
            a.toast("Cuentas unidas en la #" + target);
        });
    }

    private void splitDialog() {
        List<LonchiDb.Row> items = a.db.orderItems(a.orderId);
        if (items.size() < 2) {
            a.showError("Necesitas al menos dos platillos para separar una cuenta.");
            return;
        }
        final String[] labels = new String[items.size()];
        final boolean[] checked = new boolean[items.size()];
        for (int i = 0; i < items.size(); i++) {
            LonchiDb.Row item = items.get(i);
            labels[i] = item.i("qty") + " × " + item.s("name") + " · " +
                    Money.fmt(item.i("qty") * item.l("unit_price_cents"));
        }
        new AlertDialog.Builder(a)
                .setTitle("Separar platillos")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Separar", (dialog, which) -> a.safe(() -> {
                    List<Long> ids = new ArrayList<>();
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) ids.add(items.get(i).l("id"));
                    }
                    long newId = Services.splitItems(a.db, a.orderId, ids);
                    a.orderId = newId;
                    a.render();
                    a.toast("Se creó la cuenta #" + newId);
                })).show();
    }

    // ------------------------------------------------------------------
    // Cobro
    // ------------------------------------------------------------------

    private void payment() {
        lonchiCheck();
        LonchiDb.Row order = a.db.order(a.orderId);
        if (order == null || !"abierta".equals(order.s("status"))) {
            a.go("sale");
            return;
        }
        long subtotal = a.db.orderSubtotal(a.orderId);
        long total = subtotal + a.payTip;
        a.title("Cobrar", "Cuenta #" + a.orderId + " · " + Models.label(Models.ORDER_KINDS, order.s("kind"))
                + tableSuffix(order));

        LinearLayout resume = a.card(a.body);
        resume.addView(rowLine("Platillos", Money.fmt(subtotal)));
        if (a.payTip > 0) resume.addView(rowLine("Propina", Money.fmt(a.payTip)));
        resume.addView(rowLine("Total a cobrar", Money.fmt(total)));

        a.label(a.body, "Propina");
        LinearLayout tips = a.chips(a.body);
        a.chip(tips, "Sin propina", a.payTip == 0, () -> { a.payTip = 0; a.render(); });
        final long suggested = Money.percentOf(subtotal, 10);
        a.chip(tips, "10% (" + Money.fmt(suggested) + ")", a.payTip == suggested && suggested > 0,
                () -> { a.payTip = suggested; a.render(); });
        final long suggested15 = Money.percentOf(subtotal, 15);
        a.chip(tips, "15% (" + Money.fmt(suggested15) + ")", a.payTip == suggested15 && suggested15 > 0,
                () -> { a.payTip = suggested15; a.render(); });
        a.chip(tips, "Otra", false, () -> a.promptMoney("Propina", a.payTip, cents -> {
            a.payTip = cents;
            a.render();
        }));

        a.label(a.body, "Forma de pago");
        LinearLayout methods = a.chips(a.body);
        for (Map.Entry<String, String> entry : Models.PAYMENT_METHODS.entrySet()) {
            String key = entry.getKey();
            a.chip(methods, entry.getValue(), key.equals(a.payMethod), () -> {
                a.payMethod = key;
                a.render();
            });
        }
        a.chip(methods, "Mixto", "mixto".equals(a.payMethod), () -> {
            a.payMethod = "mixto";
            a.render();
        });

        final EditText[] receivedField = new EditText[1];
        final TextView changeView = a.text("", 13, MainActivity.MUTED);
        a.setChangeLabel(changeView);

        if ("efectivo".equals(a.payMethod)) {
            LinearLayout cashCard = a.card(a.body);
            cashCard.addView(a.text("¿Con cuánto paga el cliente?", 13, MainActivity.BROWN));
            receivedField[0] = a.input(cashCard, "Recibido, por ejemplo " + Money.plain(total),
                    a.payReceived, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            cashCard.addView(changeView);
            updateChange(changeView, total);
            receivedField[0].addTextChangedListener(watcher(() -> {
                a.payReceived = receivedField[0].getText().toString();
                updateChange(changeView, total);
            }));
        } else if ("mixto".equals(a.payMethod)) {
            LinearLayout mixCard = a.card(a.body);
            mixCard.addView(a.text("Parte en efectivo y el resto con tarjeta", 13, MainActivity.BROWN));
            receivedField[0] = a.input(mixCard, "Efectivo, por ejemplo " + Money.plain(total / 2),
                    a.payMixedCash, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            final TextView rest = a.text("", 13, MainActivity.MUTED);
            mixCard.addView(rest);
            updateRest(rest, total);
            receivedField[0].addTextChangedListener(watcher(() -> {
                a.payMixedCash = receivedField[0].getText().toString();
                updateRest(rest, total);
            }));
            final EditText refMixed = a.input(mixCard, "Folio del voucher de la tarjeta (opcional)",
                    a.payReference, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            refMixed.addTextChangedListener(watcher(() -> a.payReference = refMixed.getText().toString()));
        } else if ("tarjeta".equals(a.payMethod) || "transferencia".equals(a.payMethod)) {
            boolean card = "tarjeta".equals(a.payMethod);
            LinearLayout refCard = a.card(a.body);
            refCard.addView(a.text(card ? "Folio de la operación / voucher (opcional)"
                    : "Folio de la transferencia (opcional)", 13, MainActivity.BROWN));
            final EditText ref = a.input(refCard,
                    card ? "Ej. 123456, el número del voucher de la terminal"
                            : "Ej. referencia SPEI de 12 dígitos",
                    a.payReference, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            ref.addTextChangedListener(watcher(() -> a.payReference = ref.getText().toString()));
        } else if ("fiado".equals(a.payMethod)) {
            LinearLayout creditCard = a.card(a.body);
            creditCard.addView(a.text("Cliente que queda a deber", 13, MainActivity.BROWN));
            LonchiDb.Row customer = a.payCustomerId == null ? null : a.db.customer(a.payCustomerId);
            creditCard.addView(a.text(customer == null ? "Sin cliente elegido" : customer.s("name") +
                    " · debe " + Money.fmt(customer.l("balance_cents")), 14,
                    customer == null ? MainActivity.RED : MainActivity.BROWN));
            a.button(creditCard, customer == null ? "Elegir cliente" : "Cambiar cliente", MainActivity.OUTLINE,
                    () -> chooseCustomer());
            if (a.db.customers("").isEmpty()) {
                creditCard.addView(a.hint("Todavía no hay clientes registrados. Créalos en «Fiado» desde Más."));
            }
        }

        a.button(a.body, "Confirmar cobro de " + Money.fmt(total), MainActivity.SUCCESS, () -> {
            try {
                List<Services.PaymentLine> lines = new ArrayList<>();
                Long received = null;
                long mixed = 0;
                if ("efectivo".equals(a.payMethod)) {
                    lines.add(new Services.PaymentLine("efectivo", total, ""));
                    String raw = a.payReceived == null ? "" : a.payReceived.trim();
                    received = raw.isEmpty() ? total : Money.parse(raw);
                    Sales.changeFor(received, total);
                } else if ("mixto".equals(a.payMethod)) {
                    mixed = a.payMixedCash.trim().isEmpty() ? 0 : Money.parse(a.payMixedCash);
                    if (mixed <= 0) throw new IllegalArgumentException("Escribe cuánto se paga en efectivo.");
                    if (mixed >= total) throw new IllegalArgumentException(
                            "El efectivo debe ser menor al total. Si paga todo en efectivo, elige «Efectivo».");
                    lines.add(new Services.PaymentLine("efectivo", mixed, ""));
                    lines.add(new Services.PaymentLine("tarjeta", total - mixed, a.payReference));
                    received = mixed;
                } else if ("fiado".equals(a.payMethod)) {
                    if (a.payCustomerId == null) throw new IllegalArgumentException("Elige al cliente que queda a deber.");
                    lines.add(new Services.PaymentLine("fiado", total, ""));
                } else {
                    lines.add(new Services.PaymentLine(a.payMethod, total, a.payReference));
                }
                Services.PaidOrder paid = Services.payOrder(a.db, a.orderId, lines, a.payTip, received,
                        a.payCustomerId, a.session.id);
                String ticket = Receipt.ticket(a.db, a.orderId);
                String message = "Total " + Money.fmt(paid.totalCents);
                if (paid.changeCents > 0) message += " · Cambio " + Money.fmt(paid.changeCents);
                if (paid.creditCents > 0) message += " · Fiado " + Money.fmt(paid.creditCents);
                a.toast("Cuenta cobrada: " + message);
                a.orderId = 0;
                a.payTip = 0;
                a.payCustomerId = null;
                a.payReceived = "";
                a.payMixedCash = "";
                a.payReference = "";
                a.payMethod = "efectivo";
                a.screen = "sale";
                a.render();
                a.showReceipt("Ticket #" + paid.orderId, ticket);
                if (a.printerConfigured() && "1".equals(a.db.setting("printer_auto", "0"))) {
                    a.printText(ticket, "Ticket");
                }
            } catch (Exception e) {
                a.showError(e);
            }
        });

        a.button(a.body, "Regresar a la cuenta", MainActivity.OUTLINE, () -> a.go("cart"));
    }

    private LinearLayout rowLine(String left, String right) {
        LinearLayout row = a.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(a.text(left, 13, MainActivity.MUTED), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = a.text(right, 15, MainActivity.BROWN);
        value.setTypeface(null, Typeface.BOLD);
        row.addView(value);
        return row;
    }

    private TextWatcher watcher(Runnable action) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                try { action.run(); } catch (Exception ignored) {}
            }
        };
    }

    private void updateChange(TextView view, long total) {
        String raw = a.payReceived == null ? "" : a.payReceived.trim();
        if (raw.isEmpty()) {
            view.setText("Escribe el efectivo recibido. Se sugiere el total.");
            view.setTextColor(MainActivity.MUTED);
            return;
        }
        try {
            long received = Money.parse(raw);
            if (received < total) {
                view.setText("Faltan " + Money.fmt(total - received));
                view.setTextColor(MainActivity.RED);
            } else {
                view.setText("Cambio: " + Money.fmt(received - total));
                view.setTextColor(MainActivity.GREEN);
            }
        } catch (Exception e) {
            view.setText("Escribe un importe válido, por ejemplo 100.00");
            view.setTextColor(MainActivity.MUTED);
        }
    }

    private void updateRest(TextView view, long total) {
        String raw = a.payMixedCash == null ? "" : a.payMixedCash.trim();
        if (raw.isEmpty()) {
            view.setText("El resto se cobra con tarjeta.");
            view.setTextColor(MainActivity.MUTED);
            return;
        }
        try {
            long cash = Money.parse(raw);
            if (cash >= total) {
                view.setText("El efectivo debe ser menor al total.");
                view.setTextColor(MainActivity.RED);
            } else {
                view.setText("Tarjeta: " + Money.fmt(total - cash));
                view.setTextColor(MainActivity.BLUE);
            }
        } catch (Exception e) {
            view.setText("Escribe un importe válido.");
            view.setTextColor(MainActivity.MUTED);
        }
    }

    private void chooseCustomer() {
        List<LonchiDb.Row> customers = a.db.customers("");
        if (customers.isEmpty()) {
            a.promptText("Nuevo cliente", "Nombre completo", "", name -> {
                a.payCustomerId = Services.createCustomer(a.db, name, "", "");
                a.render();
            });
            return;
        }
        String[] labels = new String[customers.size()];
        for (int i = 0; i < customers.size(); i++) {
            LonchiDb.Row customer = customers.get(i);
            labels[i] = customer.s("name") + " · debe " + Money.fmt(customer.l("balance_cents"));
        }
        a.choose("Elegir cliente", labels, index -> {
            a.payCustomerId = customers.get(index).l("id");
            a.render();
        });
    }

    // ------------------------------------------------------------------
    // Mesas
    // ------------------------------------------------------------------

    private void tables() {
        a.title("Mesas", "Toca una mesa para abrir o continuar su cuenta.");
        LinearLayout areas = a.chips(a.body);
        a.chip(areas, "Administrar mesas", false, () -> a.go("tablesManage"));

        List<LonchiDb.Row> tables = a.db.tables();
        GridLayout grid = a.grid(a.body, 2);
        int index = 0;
        for (LonchiDb.Row table : tables) {
            boolean busy = table.l("order_id") > 0;
            long total = table.l("total_cents");
            String label = table.s("name") + "\n" +
                    (busy ? Money.fmt(total) : "Libre") +
                    (table.s("area").isEmpty() ? "" : "\n" + table.s("area"));
            Button tile = a.makeButton(label, busy ? MainActivity.PRIMARY : MainActivity.OUTLINE);
            if (busy) {
                tile.setBackground(a.shape(MainActivity.SOFT_ORANGE, MainActivity.ORANGE, 14));
                tile.setTextColor(MainActivity.BROWN);
            }
            tile.setMinHeight(a.dp(96));
            tile.setTextSize(14);
            tile.setGravity(Gravity.CENTER);
            final long tableId = table.l("id");
            final long orderId = table.l("order_id");
            tile.setOnClickListener(v -> a.safe(() -> {
                if (orderId > 0) {
                    a.orderId = orderId;
                    a.go("cart");
                    return;
                }
                a.confirm("Abrir " + table.s("name"),
                        "¿Empezar una cuenta nueva en " + table.s("name") + "?",
                        () -> {
                            a.orderId = Services.startOrder(a.db, "mesa", tableId, null, null, null, a.session.id);
                            a.saleKind = "mesa";
                            a.go("cart");
                        });
            }));
            a.gridAdd(grid, tile, index++);
        }
        if (index == 0) {
            a.body.addView(a.hint("No hay mesas. Agrégalas en «Administrar mesas»."));
        }
    }

    private void tablesManage() {
        a.title("Administrar mesas", "Agrega, renombra o borra las mesas del local.");
        a.button(a.body, "Agregar mesa", MainActivity.PRIMARY, () -> {
            a.promptText("Nueva mesa", "Nombre, por ejemplo Mesa 9", "", name ->
                    a.promptText("Área", "Salón, Terraza, Barra…", "Salón", area -> {
                        if (name.trim().isEmpty()) throw new IllegalArgumentException("Escribe el nombre de la mesa.");
                        a.db.createTable(name.trim(), area.trim());
                        a.render();
                    }));
        });
        for (LonchiDb.Row table : a.db.tables()) {
            LinearLayout card = a.card(a.body);
            LinearLayout head = a.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = a.column();
            info.addView(a.text(table.s("name"), 15, MainActivity.BROWN));
            info.addView(a.hint(table.s("area") + " · " + Models.label(Models.TABLE_STATUS, table.s("status"))));
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(head);
            LinearLayout actions = a.row();
            a.inlineButton(actions, "Renombrar", MainActivity.OUTLINE, 1, () ->
                    a.promptText("Renombrar mesa", "Nombre", table.s("name"), name ->
                            a.promptText("Área", "Área", table.s("area"), area -> {
                                if (name.trim().isEmpty()) throw new IllegalArgumentException("Escribe el nombre.");
                                a.db.renameTable(table.l("id"), name.trim(), area.trim());
                                a.render();
                            })));
            a.inlineButton(actions, "Borrar", MainActivity.DANGER, 1, () -> {
                if (table.l("order_id") > 0) {
                    a.showError("Esa mesa tiene una cuenta abierta. Cóbrala o cancélala antes de borrarla.");
                    return;
                }
                a.confirm("Borrar mesa", "¿Borrar «" + table.s("name") + "»? No se puede deshacer.",
                        () -> { a.db.deleteTable(table.l("id")); a.render(); });
            });
            card.addView(actions);
        }
    }

    private void lonchiCheck() {
        if (a.orderId == 0) {
            a.showError("Primero elige o abre una cuenta.");
            a.screen = "sale";
        }
    }

    /** Pequeño atajo para no repetir constantes en las llamadas. */
    private static final class PrimarySlots {
        static int primary() { return MainActivity.PRIMARY; }
    }
}
