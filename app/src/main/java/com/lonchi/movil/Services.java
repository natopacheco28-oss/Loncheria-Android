package com.lonchi.movil;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Reglas de negocio portadas de LONCHI: cuentas, cobro, caja, fiado e inventario. */
public final class Services {
    private Services() {}

    public static final class Session {
        public long id;
        public String name = "";
        public String role = "dueno";
        public String username = "";
        public boolean can(String permission) { return Models.can(role, permission); }
        public String roleLabel() { return Models.ROLE_LABELS.getOrDefault(role, role); }
    }

    public static final class PaymentLine {
        public final String method;
        public final long amountCents;
        public final String reference;
        public PaymentLine(String method, long amountCents, String reference) {
            if (!Models.PAYMENT_METHODS.containsKey(method)) throw new IllegalArgumentException("Forma de pago desconocida.");
            if (amountCents < 0) throw new IllegalArgumentException("El importe no puede ser negativo.");
            this.method = method;
            this.amountCents = amountCents;
            this.reference = reference == null ? "" : reference;
        }
    }

    public static final class PaidOrder {
        public long orderId;
        public long subtotalCents;
        public long tipCents;
        public long totalCents;
        public long changeCents;
        public long creditCents;
        public Long customerId;
        public final List<String> methods = new ArrayList<>();
    }

    public static final class CashBreakdown {
        public long sessionId;
        public String openedAt = "";
        public long openingCents;
        public long cashSalesCents;
        public long cashTipsCents;
        public long entriesCents;
        public long withdrawalsCents;
        public long expectedCents;
        public long tickets;
        public List<LonchiDb.Row> byMethod = new ArrayList<>();
    }

    public static final class CutResult {
        public long sessionId;
        public long openingCents;
        public long cashSalesCents;
        public long cashTipsCents;
        public long entriesCents;
        public long withdrawalsCents;
        public long expectedCents;
        public long countedCents;
        public long differenceCents;
        public long tickets;
        public List<LonchiDb.Row> byMethod = new ArrayList<>();
    }

    // ------------------------------------------------------------------
    // Cuentas
    // ------------------------------------------------------------------

    public static long startOrder(LonchiDb db, String kind, Long tableId, String customerName,
                                  String address, String phone, Long staffId) {
        if (!Models.ORDER_KINDS.containsKey(kind)) throw new IllegalArgumentException("Elige el tipo de pedido.");
        if ("mesa".equals(kind) && tableId == null) throw new IllegalArgumentException("Elige una mesa para abrir la cuenta.");
        if ("domicilio".equals(kind) && (customerName == null || customerName.trim().isEmpty())) {
            throw new IllegalArgumentException("Escribe el nombre de quien pide el domicilio.");
        }
        if (tableId != null) {
            LonchiDb.Row existing = db.openOrderForTable(tableId);
            if (existing != null) return existing.l("id");
        }
        return db.createOrder(kind, tableId, customerName, address, phone, null, staffRef(staffId));
    }

    /** La cuenta maestra usa un id virtual (-1); para la base de datos equivale a «sin empleado». */
    private static Long staffRef(Long staffId) {
        return staffId == null || staffId <= 0 ? null : staffId;
    }

    /**
     * Agrega un platillo a la cuenta.
     * Las opciones son arreglos {tipo, nombre, precioCentavos} con tipo "variante" o "guiso":
     * la variante reemplaza el precio base y los guisos suman su precio extra.
     */
    public static long addProduct(LonchiDb db, long orderId, long productId, int qty, String notes,
                                  List<String[]> options) {
        if (qty <= 0) throw new IllegalArgumentException("La cantidad debe ser 1 o más.");
        LonchiDb.Row product = db.product(productId);
        if (product == null) throw new IllegalArgumentException("Ese platillo ya no existe. Actualiza la pantalla.");
        if (!product.b("active")) throw new IllegalArgumentException("Ese platillo está dado de baja.");
        if (product.b("sold_out")) throw new IllegalArgumentException("Hoy se agotó «" + product.s("name") + "». Elige otro platillo.");
        long price = db.priceFor(productId);
        long extra = 0;
        List<String[]> cleanOptions = new ArrayList<>();
        if (options != null) {
            for (String[] option : options) {
                if (option == null || option.length < 3) continue;
                long cents;
                try { cents = Long.parseLong(option[2].trim()); } catch (NumberFormatException e) { cents = 0; }
                String name = option[1] == null ? "" : option[1].trim();
                if (name.isEmpty()) continue;
                cleanOptions.add(new String[]{option[0], name, String.valueOf(cents)});
                if ("variante".equals(option[0])) price = cents; else extra += cents;
            }
        }
        long unitPrice = price + extra;
        String notesText = notes == null ? "" : notes.trim();
        if (product.b("is_package")) {
            List<LonchiDb.Row> parts = db.packageItems(productId);
            if (!parts.isEmpty()) {
                StringBuilder included = new StringBuilder();
                for (LonchiDb.Row part : parts) {
                    if (included.length() > 0) included.append(", ");
                    included.append(part.i("qty")).append(" ").append(part.s("name"));
                }
                notesText = (notesText + " Incluye: " + included).trim();
            }
        }
        long itemId = db.addOrderItem(orderId, productId, product.s("name"), qty, unitPrice, notesText, "pendiente");
        for (String[] option : cleanOptions) {
            db.addItemOption(itemId, option[0], option[1], Long.parseLong(option[2]));
        }
        return itemId;
    }

    public static long addProduct(LonchiDb db, long orderId, long productId, int qty, String notes) {
        return addProduct(db, orderId, productId, qty, notes, null);
    }

    public static void addCustomItem(LonchiDb db, long orderId, String name, int qty, long unitPriceCents, String notes) {
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Escribe qué se está vendiendo.");
        if (qty <= 0 || unitPriceCents < 0) throw new IllegalArgumentException("Revisa la cantidad y el precio.");
        db.addOrderItem(orderId, null, name.trim(), qty, unitPriceCents, notes == null ? "" : notes.trim(), "pendiente");
    }

    public static void setQty(LonchiDb db, long itemId, int qty) {
        if (qty <= 0) { db.deleteOrderItem(itemId); return; }
        db.updateItemQty(itemId, qty);
    }

    public static void changeQty(LonchiDb db, long itemId, int delta) {
        LonchiDb.Row item = db.orderItem(itemId);
        if (item == null) throw new IllegalArgumentException("Ese platillo ya no está en la cuenta.");
        setQty(db, itemId, item.i("qty") + delta);
    }

    public static void setNote(LonchiDb db, long itemId, String note) {
        db.updateItemNotes(itemId, note == null ? "" : note.trim());
    }

    public static void removeItem(LonchiDb db, long itemId) {
        db.deleteOrderItem(itemId);
    }

    public static void moveOrder(LonchiDb db, long orderId, Long tableId) {
        LonchiDb.Row order = db.order(orderId);
        if (order == null) throw new IllegalArgumentException("Esa cuenta ya no existe.");
        if (!"abierta".equals(order.s("status"))) throw new IllegalArgumentException("Solo se pueden mover cuentas abiertas.");
        long previous = order.l("table_id");
        db.tx(() -> {
            db.setOrderTable(orderId, tableId);
            if (previous > 0 && (tableId == null || previous != tableId)) db.setTableStatus(previous, "libre");
            if (tableId != null) db.addOrderNote(orderId, "Cambiada de mesa el " + Models.today());
        });
    }

    public static long mergeOrders(LonchiDb db, long sourceOrderId, long targetOrderId) {
        if (sourceOrderId == targetOrderId) throw new IllegalArgumentException("Elige dos cuentas diferentes para unir.");
        LonchiDb.Row source = db.order(sourceOrderId);
        LonchiDb.Row target = db.order(targetOrderId);
        if (source == null || target == null) throw new IllegalArgumentException("Esa cuenta ya no existe.");
        if (!"abierta".equals(source.s("status")) || !"abierta".equals(target.s("status"))) {
            throw new IllegalArgumentException("Solo se pueden unir cuentas abiertas.");
        }
        List<LonchiDb.Row> items = db.orderItems(sourceOrderId);
        if (items.isEmpty()) throw new IllegalArgumentException("La cuenta que quieres unir está vacía.");
        List<Long> ids = new ArrayList<>();
        for (LonchiDb.Row item : items) ids.add(item.l("id"));
        db.tx(() -> {
            db.moveItems(ids, targetOrderId);
            db.closeOrder(sourceOrderId, "cancelada", null);
            db.addOrderNote(targetOrderId, "Unida de la cuenta #" + sourceOrderId);
        });
        return targetOrderId;
    }

    public static long splitItems(LonchiDb db, long orderId, List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) throw new IllegalArgumentException("Elige los platillos que se van a separar.");
        LonchiDb.Row order = db.order(orderId);
        if (order == null) throw new IllegalArgumentException("Esa cuenta ya no existe.");
        if (!"abierta".equals(order.s("status"))) throw new IllegalArgumentException("Solo se pueden dividir cuentas abiertas.");
        List<LonchiDb.Row> current = db.orderItems(orderId);
        if (itemIds.size() >= current.size()) throw new IllegalArgumentException("Deja al menos un platillo en la cuenta original.");
        long newId = db.createOrder("llevar", null, "División de la cuenta #" + orderId, null, null, null, null);
        db.tx(() -> {
            db.moveItems(itemIds, newId);
            db.addOrderNote(orderId, "Se separó la cuenta #" + newId);
        });
        return newId;
    }

    public static void cancelOrder(LonchiDb db, long orderId) {
        LonchiDb.Row order = db.order(orderId);
        if (order == null) throw new IllegalArgumentException("Esa cuenta ya no existe.");
        if (!"abierta".equals(order.s("status"))) throw new IllegalArgumentException("Solo se pueden cancelar cuentas abiertas.");
        db.closeOrder(orderId, "cancelada", null);
    }

    // ------------------------------------------------------------------
    // Cobro
    // ------------------------------------------------------------------

    public static PaidOrder payOrder(LonchiDb db, long orderId, List<PaymentLine> payments, long tipCents,
                                     Long cashReceivedCents, Long customerId, Long staffId) {
        LonchiDb.Row order = db.order(orderId);
        if (order == null) throw new IllegalArgumentException("Esa cuenta ya no existe. Actualiza la pantalla.");
        if (!"abierta".equals(order.s("status"))) throw new IllegalArgumentException("Esta cuenta ya se cobró o se canceló.");
        if (db.orderItems(orderId).isEmpty()) throw new IllegalArgumentException("La cuenta no tiene platillos. Agrega uno antes de cobrar.");
        if (tipCents < 0) throw new IllegalArgumentException("La propina no puede ser negativa.");

        long subtotal = db.orderSubtotal(orderId);
        long total = subtotal + tipCents;
        List<PaymentLine> entries = new ArrayList<>();
        for (PaymentLine line : payments) if (line.amountCents > 0) entries.add(line);
        if (entries.isEmpty()) throw new IllegalArgumentException("Elige cómo va a pagar el cliente.");
        long[] amounts = new long[entries.size()];
        for (int i = 0; i < entries.size(); i++) amounts[i] = entries.get(i).amountCents;
        Sales.validatePaymentSplit(total, amounts);

        PaymentLine cashEntry = null;
        for (PaymentLine line : entries) {
            if ("efectivo".equals(line.method)) {
                if (cashEntry != null) throw new IllegalArgumentException("Solo puede haber un pago en efectivo por cuenta.");
                cashEntry = line;
            }
        }
        long cashAmount = cashEntry == null ? 0 : cashEntry.amountCents;
        LonchiDb.Row session = db.currentCash();
        if (cashAmount > 0 && session == null) {
            throw new IllegalArgumentException("La caja está cerrada. Ábrela antes de cobrar en efectivo.");
        }
        long received = cashReceivedCents == null ? cashAmount : cashReceivedCents;
        if (cashAmount == 0 && received > 0) throw new IllegalArgumentException("Solo el efectivo lleva cambio.");
        long change = cashAmount > 0 ? Sales.changeFor(received, cashAmount) : 0;

        long fiadoAmount = 0;
        for (PaymentLine line : entries) if ("fiado".equals(line.method)) fiadoAmount += line.amountCents;
        if (fiadoAmount > 0) {
            if (customerId == null) throw new IllegalArgumentException("Para fiar, elige al cliente de la lista.");
            if (db.customer(customerId) == null) throw new IllegalArgumentException("Elige un cliente que ya esté registrado.");
        }

        long cashTip = cashAmount > 0 ? tipCents : 0;
        Long sessionId = session == null ? null : session.l("id");
        PaidOrder result = new PaidOrder();
        result.orderId = orderId;
        result.subtotalCents = subtotal;
        result.tipCents = tipCents;
        result.totalCents = total;
        result.changeCents = change;
        result.creditCents = fiadoAmount;
        result.customerId = customerId;
        Set<String> methods = new LinkedHashSet<>();
        final long creditAmount = fiadoAmount;
        final Long creditCustomer = customerId;
        final long tipValue = tipCents;

        db.tx(() -> {
            for (PaymentLine line : entries) {
                methods.add(line.method);
                db.addPayment(orderId, line.method, line.amountCents,
                        "efectivo".equals(line.method) ? cashTip : 0,
                        "efectivo".equals(line.method) ? received : null,
                        "efectivo".equals(line.method) ? change : 0,
                        line.reference,
                        "fiado".equals(line.method) ? creditCustomer : null,
                        sessionId);
            }
            if (creditAmount > 0) {
                db.addCreditEntry(creditCustomer, "cargo", creditAmount, "Cuenta #" + orderId, orderId);
                recalculateCustomer(db, creditCustomer);
            }
            db.setOrderTip(orderId, tipValue);
            db.closeOrder(orderId, "cobrada", sessionId);
            deductForOrder(db, orderId);
        });
        result.methods.addAll(methods);
        return result;
    }

    // ------------------------------------------------------------------
    // Caja
    // ------------------------------------------------------------------

    public static long openSession(LonchiDb db, long openingCents, Long staffId) {
        if (openingCents < 0) throw new IllegalArgumentException("El fondo de caja no puede ser negativo.");
        if (db.currentCash() != null) throw new IllegalArgumentException("Ya hay una caja abierta. Haz el corte antes de abrir otra.");
        return db.openCash(openingCents, staffRef(staffId));
    }

    public static long addMovement(LonchiDb db, String kind, long amountCents, String reason) {
        if (!"entrada".equals(kind) && !"salida".equals(kind)) throw new IllegalArgumentException("Elige si es entrada o salida de dinero.");
        if (amountCents <= 0) throw new IllegalArgumentException("Escribe un importe mayor que cero.");
        if (reason == null || reason.trim().isEmpty()) throw new IllegalArgumentException("Escribe para qué fue el movimiento.");
        LonchiDb.Row session = db.currentCash();
        if (session == null) throw new IllegalArgumentException("La caja está cerrada. Ábrela primero.");
        return db.addCashMovement(session.l("id"), kind, amountCents, reason.trim());
    }

    public static CashBreakdown breakdown(LonchiDb db, long sessionId) {
        LonchiDb.Row session = db.cashSession(sessionId);
        if (session == null) throw new IllegalArgumentException("No encontramos esa caja.");
        long[] cash = db.cashInSession(sessionId);
        long[] mov = db.cashMovementTotals(sessionId);
        CashBreakdown out = new CashBreakdown();
        out.sessionId = sessionId;
        out.openedAt = session.s("opened_at");
        out.openingCents = session.l("opening_cents");
        out.cashSalesCents = cash[0];
        out.cashTipsCents = cash[1];
        out.entriesCents = mov[0];
        out.withdrawalsCents = mov[1];
        out.expectedCents = out.openingCents + out.cashSalesCents + out.cashTipsCents + out.entriesCents - out.withdrawalsCents;
        out.tickets = db.sessionTicketCount(sessionId);
        out.byMethod = db.sessionTotals(sessionId);
        return out;
    }

    public static CutResult closeSession(LonchiDb db, long countedCents, Long staffId, String note) {
        if (countedCents < 0) throw new IllegalArgumentException("El efectivo contado no puede ser negativo.");
        LonchiDb.Row session = db.currentCash();
        if (session == null) throw new IllegalArgumentException("La caja está cerrada. Ábrela primero.");
        long sessionId = session.l("id");
        CashBreakdown data = breakdown(db, sessionId);
        long difference = countedCents - data.expectedCents;
        db.closeCash(sessionId, countedCents, data.expectedCents, difference, staffRef(staffId), note == null ? "" : note.trim());
        CutResult result = new CutResult();
        result.sessionId = sessionId;
        result.openingCents = data.openingCents;
        result.cashSalesCents = data.cashSalesCents;
        result.cashTipsCents = data.cashTipsCents;
        result.entriesCents = data.entriesCents;
        result.withdrawalsCents = data.withdrawalsCents;
        result.expectedCents = data.expectedCents;
        result.countedCents = countedCents;
        result.differenceCents = difference;
        result.tickets = data.tickets;
        result.byMethod = data.byMethod;
        return result;
    }

    // ------------------------------------------------------------------
    // Fiado
    // ------------------------------------------------------------------

    public static long createCustomer(LonchiDb db, String name, String phone, String notes) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del cliente.");
        if (db.customerByName(clean) != null) throw new IllegalArgumentException("Ya hay un cliente con ese nombre. Búscalo en la lista.");
        return db.createCustomer(clean, phone == null ? "" : phone.trim(), notes == null ? "" : notes.trim());
    }

    public static long findOrCreateCustomer(LonchiDb db, String name, String phone) {
        LonchiDb.Row existing = db.customerByName(name == null ? "" : name.trim());
        if (existing != null) return existing.l("id");
        return createCustomer(db, name, phone, "");
    }

    public static void addCharge(LonchiDb db, long customerId, long amountCents, String note, Long orderId) {
        if (amountCents <= 0) throw new IllegalArgumentException("El cargo debe ser mayor que cero.");
        if (db.customer(customerId) == null) throw new IllegalArgumentException("Ese cliente no existe. Actualiza la pantalla.");
        db.tx(() -> {
            db.addCreditEntry(customerId, "cargo", amountCents, note == null ? "" : note.trim(), orderId);
            recalculateCustomer(db, customerId);
        });
    }

    public static void addCreditPayment(LonchiDb db, long customerId, long amountCents, String note) {
        if (amountCents <= 0) throw new IllegalArgumentException("El abono debe ser mayor que cero.");
        LonchiDb.Row customer = db.customer(customerId);
        if (customer == null) throw new IllegalArgumentException("Ese cliente no existe. Actualiza la pantalla.");
        if (amountCents > customer.l("balance_cents")) {
            throw new IllegalArgumentException("El abono es mayor que lo que debe (" + Money.fmt(customer.l("balance_cents")) + "). Revisa el importe.");
        }
        db.tx(() -> {
            db.addCreditEntry(customerId, "abono", amountCents, note == null ? "" : note.trim(), null);
            recalculateCustomer(db, customerId);
        });
    }

    private static void recalculateCustomer(LonchiDb db, long customerId) {
        db.setCustomerBalance(customerId, db.creditCharges(customerId) - db.creditPayments(customerId));
    }

    // ------------------------------------------------------------------
    // Inventario
    // ------------------------------------------------------------------

    public static long addInventoryMovement(LonchiDb db, long itemId, double qty, String kind, String note) {
        if (!"entrada".equals(kind) && !"salida".equals(kind) && !"ajuste".equals(kind)) {
            throw new IllegalArgumentException("Elige el tipo de movimiento.");
        }
        if (qty <= 0) throw new IllegalArgumentException("La cantidad debe ser mayor que cero.");
        LonchiDb.Row item = db.inventoryItem(itemId);
        if (item == null) throw new IllegalArgumentException("Ese insumo no existe. Actualiza la pantalla.");
        double stock = item.d("stock");
        double delta;
        if ("entrada".equals(kind)) {
            delta = qty;
        } else if ("salida".equals(kind)) {
            if (qty > stock) throw new IllegalArgumentException("No hay suficiente " + item.s("name") + " en existencia.");
            delta = -qty;
        } else {
            delta = qty - stock;
        }
        if (stock + delta < 0) throw new IllegalArgumentException("El inventario no puede quedar en números negativos.");
        return db.addInventoryMovement(itemId, delta, kind, note == null ? "" : note.trim());
    }

    public static void setRecipe(LonchiDb db, long productId, List<double[]> rows) {
        for (double[] pair : rows) {
            if (pair[1] <= 0) throw new IllegalArgumentException("Las cantidades de la receta deben ser mayores que cero.");
            if (db.inventoryItem((long) pair[0]) == null) throw new IllegalArgumentException("Ese insumo no existe.");
        }
        db.setProductIngredients(productId, rows);
    }

    public static void deductForOrder(LonchiDb db, long orderId) {
        if (!db.inventoryEnabled()) return;
        java.util.LinkedHashMap<Long, Double> consumed = new java.util.LinkedHashMap<>();
        for (LonchiDb.Row line : db.orderItems(orderId)) {
            if (line.l("product_id") <= 0) continue;
            for (LonchiDb.Row ingredient : db.productIngredients(line.l("product_id"))) {
                long itemId = ingredient.l("item_id");
                double total = ingredient.d("qty") * line.i("qty");
                consumed.put(itemId, consumed.getOrDefault(itemId, 0.0) + total);
            }
        }
        for (java.util.Map.Entry<Long, Double> entry : consumed.entrySet()) {
            db.addInventoryMovement(entry.getKey(), -entry.getValue(), "venta", "Venta de la cuenta #" + orderId);
        }
    }

    public static long inventoryValue(LonchiDb db) {
        long total = 0;
        for (LonchiDb.Row row : db.inventoryItems(true)) {
            total += row.l("cost_cents") * Math.round(row.d("stock"));
        }
        return total;
    }

    // ------------------------------------------------------------------
    // Cuentas del software (clientes del desarrollador)
    // ------------------------------------------------------------------

    public static List<LonchiDb.Row> softwareAccounts(LonchiDb db) {
        return db.softwareAccounts();
    }

    public static long createSoftwareAccount(LonchiDb db, String username, String password) {
        String clean = Auth.validateUsername(username);
        if (Master.isDefaultUsername(clean)) {
            throw new IllegalArgumentException("Ese usuario está reservado. Elige otro.");
        }
        if (!Master.customUser(db).isEmpty() && Master.customUser(db).equals(clean)) {
            throw new IllegalArgumentException("Ese usuario ya lo usa la cuenta predeterminada. Elige otro.");
        }
        if (db.staffByUsername(clean) != null) {
            throw new IllegalArgumentException("Ese usuario ya lo usa un empleado. Elige otro.");
        }
        if (db.softwareAccountByUsername(clean) != null) {
            throw new IllegalArgumentException("Ya existe una cuenta con ese usuario.");
        }
        String pass = password == null ? "" : password.trim();
        if (pass.length() < 6) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres.");
        }
        String[] hash = Auth.hashPin(pass, null);
        return db.createSoftwareAccount(clean, hash[0], hash[1]);
    }

    public static void setSoftwareAccountActive(LonchiDb db, long accountId, boolean active) {
        if (db.softwareAccount(accountId) == null) {
            throw new IllegalArgumentException("Esa cuenta ya no existe.");
        }
        db.setSoftwareAccountActive(accountId, active);
    }

    public static void deleteSoftwareAccount(LonchiDb db, long accountId) {
        if (db.softwareAccount(accountId) == null) {
            throw new IllegalArgumentException("Esa cuenta ya no existe.");
        }
        db.deleteSoftwareAccount(accountId);
    }

    // ------------------------------------------------------------------
    // Catálogo
    // ------------------------------------------------------------------

    public static long saveProduct(LonchiDb db, Long productId, String name, String category, long priceCents,
                                   boolean isPackage, List<String[]> components, boolean needsGuiso) {
        String clean = name == null ? "" : name.trim();
        String cat = category == null || category.trim().isEmpty() ? "Comida" : category.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del platillo.");
        if (priceCents < 0) throw new IllegalArgumentException("El precio no puede ser negativo.");
        long id;
        if (productId == null) id = db.createProduct(clean, cat, priceCents, isPackage);
        else {
            db.updateProduct(productId, clean, cat, priceCents, isPackage);
            id = productId;
        }
        db.setProductNeedsGuiso(id, needsGuiso);
        if (isPackage) {
            if (components != null) db.replacePackageItems(id, components);
        } else {
            db.replacePackageItems(id, new ArrayList<>());
        }
        return id;
    }

    public static long saveProduct(LonchiDb db, Long productId, String name, String category, long priceCents,
                                   boolean isPackage, List<String[]> components) {
        return saveProduct(db, productId, name, category, priceCents, isPackage, components,
                productId != null && db.product(productId) != null && db.product(productId).b("needs_guiso"));
    }

    // ------------------------------------------------------------------
    // Guisos y presentaciones
    // ------------------------------------------------------------------

    public static long createGuiso(LonchiDb db, String name, long priceCents) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del guiso.");
        if (priceCents < 0) throw new IllegalArgumentException("El precio extra no puede ser negativo.");
        if (db.guisoByName(clean) != null) {
            throw new IllegalArgumentException("Ya existe el guiso «" + clean + "».");
        }
        return db.createGuiso(clean, priceCents);
    }

    public static void saveGuiso(LonchiDb db, long id, String name, long priceCents, boolean active) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del guiso.");
        if (priceCents < 0) throw new IllegalArgumentException("El precio extra no puede ser negativo.");
        LonchiDb.Row other = db.guisoByName(clean);
        if (other != null && other.l("id") != id) {
            throw new IllegalArgumentException("Ya existe el guiso «" + clean + "».");
        }
        db.updateGuiso(id, clean, priceCents, active);
    }

    public static void deleteGuiso(LonchiDb db, long id) {
        if (db.row("SELECT id FROM guisos WHERE id=?", id) == null) {
            throw new IllegalArgumentException("Ese guiso ya no existe.");
        }
        db.deleteGuiso(id);
    }

    public static long createVariant(LonchiDb db, long productId, String name, long priceCents) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escribe la presentación, por ejemplo «Coca-Cola 1 L».");
        if (priceCents < 0) throw new IllegalArgumentException("El precio no puede ser negativo.");
        if (db.product(productId) == null) throw new IllegalArgumentException("Primero guarda el platillo.");
        if (db.variantByName(productId, clean) != null) {
            throw new IllegalArgumentException("Ya existe la presentación «" + clean + "» para este platillo.");
        }
        return db.createVariant(productId, clean, priceCents);
    }

    public static void saveVariant(LonchiDb db, long variantId, long productId, String name,
                                   long priceCents, boolean active) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escribe la presentación.");
        if (priceCents < 0) throw new IllegalArgumentException("El precio no puede ser negativo.");
        LonchiDb.Row other = db.variantByName(productId, clean);
        if (other != null && other.l("id") != variantId) {
            throw new IllegalArgumentException("Ya existe la presentación «" + clean + "».");
        }
        db.updateVariant(variantId, clean, priceCents, active);
    }

    public static boolean deleteProduct(LonchiDb db, long productId) {
        if (db.productUsed(productId)) {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put("active", 0);
            db.update("products", v, "id=?", productId);
            return false;
        }
        db.deleteProduct(productId);
        return true;
    }

    public static void setDailyMenu(LonchiDb db, long productId, long priceCents, String date, boolean available) {
        if (priceCents < 0) throw new IllegalArgumentException("El precio no puede ser negativo.");
        db.upsertDailyMenu(date, productId, priceCents, available);
    }

    // ------------------------------------------------------------------
    // Empleados
    // ------------------------------------------------------------------

    public static long createStaff(LonchiDb db, String name, String role, String pin, String username) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del empleado.");
        if (!Models.ROLE_LABELS.containsKey(role)) throw new IllegalArgumentException("Elige un puesto: Dueño, Cajero o Cocina.");
        String safePin = Auth.validatePin(pin);
        String user = username == null || username.trim().isEmpty()
                ? Auth.usernameFrom(clean) : username.trim().toLowerCase(java.util.Locale.ROOT);
        if (user.length() < 3) user = user + "lonchi";
        user = Auth.validateUsername(user);
        if (Master.matchesUsername(db, user)) {
            throw new IllegalArgumentException("Ese usuario está reservado por el sistema. Elige otro.");
        }
        String base = user;
        int counter = 2;
        while (db.countStaffWithUsername(base) > 0) base = user + counter++;
        String[] hash = Auth.hashPin(safePin, null);
        return db.createStaff(clean, role, hash[0], hash[1], base);
    }

    public static Session loginUser(LonchiDb db, String username, String pin) {
        if (username == null || username.trim().isEmpty() || pin == null || pin.trim().isEmpty()) return null;
        LonchiDb.Row row = db.staffByUsername(username.trim());
        if (row != null && Auth.checkPin(pin.trim(), row.s("pin_hash"), row.s("pin_salt"))) {
            return sessionFrom(row);
        }
        if (Master.verify(db, username, pin)) return Master.session(db, username);
        return null;
    }

    public static Session sessionFrom(LonchiDb.Row row) {
        Session session = new Session();
        session.id = row.l("id");
        session.name = row.s("name");
        session.role = row.s("role");
        session.username = row.s("username");
        return session;
    }

    public static void changePin(LonchiDb db, long staffId, String pin) {
        String safe = Auth.validatePin(pin);
        if (db.staff(staffId) == null) throw new IllegalArgumentException("No encontramos a ese empleado.");
        String[] hash = Auth.hashPin(safe, null);
        db.setStaffPin(staffId, hash[0], hash[1]);
    }

    public static void setStaffActive(LonchiDb db, long staffId, boolean active) {
        if (!active && db.countActiveStaff() <= 1) throw new IllegalArgumentException("Debe quedar al menos un empleado activo.");
        db.setStaffActive(staffId, active);
    }

    public static void deleteStaff(LonchiDb db, long staffId) {
        if (db.countActiveStaff() <= 1) throw new IllegalArgumentException("Debe quedar al menos un usuario. Agrega otro antes de borrar este.");
        if (db.staff(staffId) == null) throw new IllegalArgumentException("No encontramos a ese usuario.");
        db.deleteStaff(staffId);
    }

    public static long addExpense(LonchiDb db, String description, long amountCents, String category, Long staffId) {
        if (description == null || description.trim().isEmpty()) throw new IllegalArgumentException("Escribe qué se compró o pagó.");
        if (amountCents <= 0) throw new IllegalArgumentException("El gasto debe ser mayor que cero.");
        return db.addExpense(description.trim(), amountCents,
                category == null || category.trim().isEmpty() ? "General" : category.trim(), null, staffRef(staffId));
    }
}
