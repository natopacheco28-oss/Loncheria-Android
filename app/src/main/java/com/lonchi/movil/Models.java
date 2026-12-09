package com.lonchi.movil;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Modelos y catálogos fijos del negocio (mismos valores que LONCHI de escritorio). */
public final class Models {
    private Models() {}

    public static final LinkedHashMap<String, String> ORDER_KINDS = new LinkedHashMap<>();
    public static final LinkedHashMap<String, String> PAYMENT_METHODS = new LinkedHashMap<>();
    public static final LinkedHashMap<String, String> KITCHEN_STATUS = new LinkedHashMap<>();
    public static final LinkedHashMap<String, String> TABLE_STATUS = new LinkedHashMap<>();
    public static final LinkedHashMap<String, String> ROLE_LABELS = new LinkedHashMap<>();
    public static final LinkedHashMap<String, String> PERMISSION_LABELS = new LinkedHashMap<>();
    private static final Map<String, Set<String>> PERMISSIONS = new LinkedHashMap<>();

    static {
        ORDER_KINDS.put("mostrador", "Mostrador");
        ORDER_KINDS.put("llevar", "Para llevar");
        ORDER_KINDS.put("domicilio", "A domicilio");
        ORDER_KINDS.put("mesa", "Mesa");

        PAYMENT_METHODS.put("efectivo", "Efectivo");
        PAYMENT_METHODS.put("tarjeta", "Tarjeta");
        PAYMENT_METHODS.put("transferencia", "Transferencia");
        PAYMENT_METHODS.put("fiado", "Fiado");

        KITCHEN_STATUS.put("pendiente", "Pendiente");
        KITCHEN_STATUS.put("preparando", "Preparando");
        KITCHEN_STATUS.put("lista", "Lista");
        KITCHEN_STATUS.put("entregada", "Entregada");

        TABLE_STATUS.put("libre", "Libre");
        TABLE_STATUS.put("ocupada", "Ocupada");
        TABLE_STATUS.put("por_cobrar", "Por cobrar");

        ROLE_LABELS.put("dueno", "Dueño");
        ROLE_LABELS.put("cajero", "Cajero");
        ROLE_LABELS.put("cocina", "Cocina");

        PERMISSION_LABELS.put("pos", "Vender");
        PERMISSION_LABELS.put("tables", "Mesas");
        PERMISSION_LABELS.put("kitchen", "Cocina");
        PERMISSION_LABELS.put("orders", "Pedidos");
        PERMISSION_LABELS.put("menu", "Platillos y menú");
        PERMISSION_LABELS.put("cash", "Caja");
        PERMISSION_LABELS.put("credit", "Fiado");
        PERMISSION_LABELS.put("inventory", "Inventario");
        PERMISSION_LABELS.put("expenses", "Gastos");
        PERMISSION_LABELS.put("reports", "Reportes");
        PERMISSION_LABELS.put("staff", "Empleados");
        PERMISSION_LABELS.put("backups", "Respaldos");

        PERMISSIONS.put("dueno", set("pos", "tables", "kitchen", "orders", "menu", "cash", "credit",
                "inventory", "expenses", "reports", "staff", "backups"));
        PERMISSIONS.put("cajero", set("pos", "tables", "kitchen", "orders", "cash", "credit", "expenses", "reports"));
        PERMISSIONS.put("cocina", set("kitchen"));
    }

    private static Set<String> set(String... values) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(values)));
    }

    public static boolean can(String role, String permission) {
        Set<String> allowed = PERMISSIONS.get(role);
        return allowed != null && allowed.contains(permission);
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
    }

    public static String nowText() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date());
    }

    public static String label(Map<String, String> map, String key) {
        String value = map.get(key);
        return value == null ? key : value;
    }
}
