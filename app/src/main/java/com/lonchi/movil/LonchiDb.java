package com.lonchi.movil;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Esquema y consultas de LONCHI para Android. Todo el dinero se guarda en centavos. */
public final class LonchiDb extends SQLiteOpenHelper {
    public static final String NAME = "lonchi.db";
    public static final int VERSION = 3;

    private final Context context;

    public LonchiDb(Context context) {
        super(context, NAME, null, VERSION);
        this.context = context;
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        exec(db, "CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        exec(db, "CREATE TABLE staff(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL," +
                "role TEXT NOT NULL CHECK(role IN ('dueno','cajero','cocina'))," +
                "pin_hash TEXT NOT NULL, pin_salt TEXT NOT NULL," +
                "active INTEGER NOT NULL DEFAULT 1, username TEXT," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE TABLE products(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL," +
                "category TEXT NOT NULL DEFAULT 'Comida'," +
                "price_cents INTEGER NOT NULL CHECK(price_cents >= 0)," +
                "active INTEGER NOT NULL DEFAULT 1, sold_out INTEGER NOT NULL DEFAULT 0," +
                "is_package INTEGER NOT NULL DEFAULT 0, photo_path TEXT, sku TEXT," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE INDEX idx_products_category ON products(category)");
        exec(db, "CREATE INDEX idx_products_active ON products(active, sold_out)");

        exec(db, "CREATE TABLE package_items(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "package_id INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE," +
                "product_id INTEGER REFERENCES products(id) ON DELETE SET NULL," +
                "name TEXT NOT NULL, qty INTEGER NOT NULL DEFAULT 1 CHECK(qty > 0))");

        exec(db, "CREATE TABLE daily_menu(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, menu_date TEXT NOT NULL," +
                "product_id INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE," +
                "price_cents INTEGER NOT NULL CHECK(price_cents >= 0)," +
                "available INTEGER NOT NULL DEFAULT 1, UNIQUE(menu_date, product_id))");

        exec(db, "CREATE TABLE dining_tables(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, area TEXT," +
                "status TEXT NOT NULL DEFAULT 'libre' CHECK(status IN ('libre','ocupada','por_cobrar')))");

        exec(db, "CREATE TABLE cash_sessions(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "opened_at TEXT NOT NULL DEFAULT (datetime('now','localtime')), closed_at TEXT," +
                "opening_cents INTEGER NOT NULL DEFAULT 0 CHECK(opening_cents >= 0)," +
                "counted_cents INTEGER, expected_cents INTEGER, difference_cents INTEGER, note TEXT," +
                "opened_by INTEGER REFERENCES staff(id) ON DELETE SET NULL," +
                "closed_by INTEGER REFERENCES staff(id) ON DELETE SET NULL)");

        exec(db, "CREATE TABLE customers(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, phone TEXT, notes TEXT," +
                "balance_cents INTEGER NOT NULL DEFAULT 0," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");

        exec(db, "CREATE TABLE orders(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "kind TEXT NOT NULL DEFAULT 'mostrador' CHECK(kind IN ('mostrador','llevar','domicilio','mesa'))," +
                "table_id INTEGER REFERENCES dining_tables(id) ON DELETE SET NULL," +
                "status TEXT NOT NULL DEFAULT 'abierta' CHECK(status IN ('abierta','cobrada','cancelada'))," +
                "customer_id INTEGER REFERENCES customers(id) ON DELETE SET NULL," +
                "customer_name TEXT, address TEXT, phone TEXT, notes TEXT," +
                "tip_cents INTEGER NOT NULL DEFAULT 0," +
                "cash_session_id INTEGER REFERENCES cash_sessions(id) ON DELETE SET NULL," +
                "opened_by INTEGER REFERENCES staff(id) ON DELETE SET NULL," +
                "opened_at TEXT NOT NULL DEFAULT (datetime('now','localtime')), closed_at TEXT)");
        exec(db, "CREATE INDEX idx_orders_status ON orders(status)");
        exec(db, "CREATE INDEX idx_orders_opened_at ON orders(opened_at)");
        exec(db, "CREATE INDEX idx_orders_table ON orders(table_id, status)");

        exec(db, "CREATE TABLE order_items(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "order_id INTEGER NOT NULL REFERENCES orders(id) ON DELETE CASCADE," +
                "product_id INTEGER REFERENCES products(id) ON DELETE SET NULL," +
                "name TEXT NOT NULL, qty INTEGER NOT NULL CHECK(qty > 0)," +
                "unit_price_cents INTEGER NOT NULL CHECK(unit_price_cents >= 0)," +
                "notes TEXT NOT NULL DEFAULT ''," +
                "kitchen_status TEXT NOT NULL DEFAULT 'pendiente' " +
                "CHECK(kitchen_status IN ('pendiente','preparando','lista','entregada'))," +
                "printed_at TEXT," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE INDEX idx_items_order ON order_items(order_id)");
        exec(db, "CREATE INDEX idx_items_kitchen ON order_items(kitchen_status)");

        exec(db, "CREATE TABLE payments(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "order_id INTEGER NOT NULL REFERENCES orders(id) ON DELETE CASCADE," +
                "method TEXT NOT NULL CHECK(method IN ('efectivo','tarjeta','transferencia','fiado'))," +
                "amount_cents INTEGER NOT NULL CHECK(amount_cents >= 0)," +
                "tip_cents INTEGER NOT NULL DEFAULT 0, received_cents INTEGER," +
                "change_cents INTEGER NOT NULL DEFAULT 0, reference TEXT," +
                "customer_id INTEGER REFERENCES customers(id) ON DELETE SET NULL," +
                "cash_session_id INTEGER REFERENCES cash_sessions(id) ON DELETE SET NULL," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE INDEX idx_payments_order ON payments(order_id)");
        exec(db, "CREATE INDEX idx_payments_date ON payments(created_at)");

        exec(db, "CREATE TABLE cash_movements(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "session_id INTEGER NOT NULL REFERENCES cash_sessions(id) ON DELETE CASCADE," +
                "kind TEXT NOT NULL CHECK(kind IN ('entrada','salida'))," +
                "amount_cents INTEGER NOT NULL CHECK(amount_cents > 0)," +
                "reason TEXT NOT NULL DEFAULT ''," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE INDEX idx_cash_movements_session ON cash_movements(session_id)");

        exec(db, "CREATE TABLE expenses(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, description TEXT NOT NULL," +
                "amount_cents INTEGER NOT NULL CHECK(amount_cents > 0)," +
                "category TEXT NOT NULL DEFAULT 'General'," +
                "cash_session_id INTEGER REFERENCES cash_sessions(id) ON DELETE SET NULL," +
                "created_by INTEGER REFERENCES staff(id) ON DELETE SET NULL," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE INDEX idx_expenses_date ON expenses(created_at)");

        exec(db, "CREATE TABLE credit_entries(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "customer_id INTEGER NOT NULL REFERENCES customers(id) ON DELETE CASCADE," +
                "kind TEXT NOT NULL CHECK(kind IN ('cargo','abono'))," +
                "amount_cents INTEGER NOT NULL CHECK(amount_cents > 0)," +
                "order_id INTEGER REFERENCES orders(id) ON DELETE SET NULL, note TEXT," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE INDEX idx_credit_customer ON credit_entries(customer_id)");

        exec(db, "CREATE TABLE inventory_items(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE," +
                "unit TEXT NOT NULL DEFAULT 'pieza', stock REAL NOT NULL DEFAULT 0," +
                "min_stock REAL NOT NULL DEFAULT 0, cost_cents INTEGER NOT NULL DEFAULT 0," +
                "active INTEGER NOT NULL DEFAULT 1)");

        exec(db, "CREATE TABLE product_ingredients(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "product_id INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE," +
                "item_id INTEGER NOT NULL REFERENCES inventory_items(id) ON DELETE CASCADE," +
                "qty REAL NOT NULL CHECK(qty > 0), UNIQUE(product_id, item_id))");

        exec(db, "CREATE TABLE inventory_movements(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "item_id INTEGER NOT NULL REFERENCES inventory_items(id) ON DELETE CASCADE," +
                "qty REAL NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('entrada','salida','venta','ajuste'))," +
                "note TEXT, created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
        exec(db, "CREATE INDEX idx_inventory_movements ON inventory_movements(item_id, created_at)");

        createV2(db);
        createV3(db);
        seed(db);
        seedV2(db);
    }

    /** Cuentas del software que el dueño vende: acceso maestro por cliente. */
    private void createV3(SQLiteDatabase db) {
        exec(db, "CREATE TABLE IF NOT EXISTS software_accounts(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "username TEXT NOT NULL UNIQUE COLLATE NOCASE," +
                "password_hash TEXT NOT NULL, password_salt TEXT NOT NULL," +
                "active INTEGER NOT NULL DEFAULT 1," +
                "created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')))");
    }

    /** Tablas nuevas de la versión 2: guisos, presentaciones y opciones por platillo. */
    private void createV2(SQLiteDatabase db) {
        exec(db, "CREATE TABLE IF NOT EXISTS guisos(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE," +
                "price_cents INTEGER NOT NULL DEFAULT 0 CHECK(price_cents >= 0)," +
                "active INTEGER NOT NULL DEFAULT 1)");
        exec(db, "CREATE TABLE IF NOT EXISTS product_variants(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "product_id INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE," +
                "name TEXT NOT NULL, price_cents INTEGER NOT NULL CHECK(price_cents >= 0)," +
                "active INTEGER NOT NULL DEFAULT 1, UNIQUE(product_id, name))");
        exec(db, "CREATE TABLE IF NOT EXISTS order_item_options(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "item_id INTEGER NOT NULL REFERENCES order_items(id) ON DELETE CASCADE," +
                "kind TEXT NOT NULL CHECK(kind IN ('guiso','variante'))," +
                "name TEXT NOT NULL, price_cents INTEGER NOT NULL DEFAULT 0)");
        exec(db, "CREATE INDEX IF NOT EXISTS idx_item_options ON order_item_options(item_id)");
        try {
            exec(db, "ALTER TABLE products ADD COLUMN needs_guiso INTEGER NOT NULL DEFAULT 0");
        } catch (android.database.SQLException ignored) {
            // La columna ya existe.
        }
    }

    private void exec(SQLiteDatabase db, String sql, Object... args) {
        db.execSQL(sql, stringArgs(args));
    }

    private void seedV2(SQLiteDatabase db) {
        if (settingValue(db, "features_v2") != null) return;
        String[] guisos = {"Asada", "Pastor", "Adobada", "Carnitas", "Chicharrón", "Pollo"};
        for (String guiso : guisos) {
            exec(db, "INSERT OR IGNORE INTO guisos(name, price_cents) VALUES (?, 0)", guiso);
        }
        String[][] dishes = {{"Panucho", "2200"}, {"Salbute", "2200"}};
        for (String[] dish : dishes) {
            exec(db, "INSERT INTO products(name, category, price_cents) " +
                    "SELECT ?, 'Antojitos', ? WHERE NOT EXISTS (SELECT 1 FROM products WHERE name=?)",
                    dish[0], Long.parseLong(dish[1]), dish[0]);
        }
        exec(db, "UPDATE products SET needs_guiso=1 WHERE name IN ('Tacos','Torta','Panucho','Salbute')");

        Row refresco = rowOn(db, "SELECT id FROM products WHERE name='Refresco' LIMIT 1");
        if (refresco != null && rowOn(db,
                "SELECT COUNT(*) AS c FROM product_variants WHERE product_id=?", refresco.l("id")).l("c") == 0) {
            long productId = refresco.l("id");
            String[][] variants = {
                    {"Coca-Cola 600 ml", "2500"},
                    {"Fanta 600 ml", "2500"},
                    {"Sprite 600 ml", "2500"},
                    {"Manzana 600 ml", "2500"},
                    {"Coca-Cola 1 L", "3500"},
            };
            for (String[] variant : variants) {
                exec(db, "INSERT OR IGNORE INTO product_variants(product_id, name, price_cents) VALUES (?,?,?)",
                        productId, variant[0], Long.parseLong(variant[1]));
            }
        }
        setSettingValue(db, "features_v2", "1");
    }

    private Row rowOn(SQLiteDatabase db, String sql, Object... args) {
        try (Cursor c = db.rawQuery(sql, stringArgs(args))) {
            if (!c.moveToFirst()) return null;
            Row row = new Row();
            for (int i = 0; i < c.getColumnCount(); i++) {
                switch (c.getType(i)) {
                    case Cursor.FIELD_TYPE_NULL: row.put(c.getColumnName(i), null); break;
                    case Cursor.FIELD_TYPE_INTEGER: row.put(c.getColumnName(i), c.getLong(i)); break;
                    case Cursor.FIELD_TYPE_FLOAT: row.put(c.getColumnName(i), c.getDouble(i)); break;
                    default: row.put(c.getColumnName(i), c.getString(i));
                }
            }
            return row;
        }
    }

    private String settingValue(SQLiteDatabase db, String key) {
        Row row = rowOn(db, "SELECT value FROM settings WHERE key=?", key);
        return row == null ? null : row.s("value");
    }

    private void setSettingValue(SQLiteDatabase db, String key, String value) {
        ContentValues v = new ContentValues();
        v.put("key", key);
        v.put("value", value);
        db.insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private void seed(SQLiteDatabase db) {
        String[][] settings = {
                {"business_name", "Mi lonchería"}, {"business_address", ""}, {"business_phone", ""},
                {"ticket_footer", "¡Gracias por su visita!"}, {"printer_width_mm", "80"},
                {"inventory_enabled", "1"}, {"tip_suggested_percent", "10"}
        };
        for (String[] pair : settings) {
            ContentValues v = new ContentValues();
            v.put("key", pair[0]);
            v.put("value", pair[1]);
            db.insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        }
        String[][] products = {
                {"Comida corrida", "Comida", "8500"}, {"Enchiladas", "Comida", "7500"},
                {"Pollo asado", "Comida", "9500"}, {"Sopes", "Antojitos", "4500"},
                {"Tacos", "Antojitos", "1800"}, {"Quesadilla", "Antojitos", "3500"},
                {"Torta", "Antojitos", "5500"}, {"Agua fresca", "Bebidas", "2200"},
                {"Refresco", "Bebidas", "2500"}, {"Café", "Bebidas", "2000"},
                {"Agua", "Bebidas", "1500"}, {"Arroz", "Extras", "2500"},
                {"Frijoles", "Extras", "2500"}, {"Flan", "Postres", "3000"},
                {"Gelatina", "Postres", "2000"}
        };
        for (String[] p : products) {
            ContentValues v = new ContentValues();
            v.put("name", p[0]);
            v.put("category", p[1]);
            v.put("price_cents", Long.parseLong(p[2]));
            db.insert("products", null, v);
        }
        String[][] tables = {
                {"Mesa 1", "Salón"}, {"Mesa 2", "Salón"}, {"Mesa 3", "Salón"}, {"Mesa 4", "Salón"},
                {"Mesa 5", "Salón"}, {"Mesa 6", "Terraza"}, {"Mesa 7", "Terraza"}, {"Mesa 8", "Terraza"}
        };
        for (String[] t : tables) {
            ContentValues v = new ContentValues();
            v.put("name", t[0]);
            v.put("area", t[1]);
            db.insert("dining_tables", null, v);
        }
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createV2(db);
            seedV2(db);
        }
        if (oldVersion < 3) {
            createV3(db);
        }
    }

    private static void exec(SQLiteDatabase db, String sql) {
        db.execSQL(sql);
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    public static final class Row extends HashMap<String, Object> {
        public String s(String key) {
            Object value = get(key);
            return value == null ? "" : String.valueOf(value);
        }
        public long l(String key) {
            Object value = get(key);
            if (value instanceof Number) return ((Number) value).longValue();
            if (value == null) return 0;
            try { return Long.parseLong(String.valueOf(value)); } catch (NumberFormatException e) { return 0; }
        }
        public int i(String key) { return (int) l(key); }
        public double d(String key) {
            Object value = get(key);
            if (value instanceof Number) return ((Number) value).doubleValue();
            if (value == null) return 0;
            try { return Double.parseDouble(String.valueOf(value)); } catch (NumberFormatException e) { return 0; }
        }
        public boolean b(String key) { return l(key) != 0; }
    }

    private static String[] stringArgs(Object... args) {
        if (args == null) return null;
        String[] out = new String[args.length];
        for (int i = 0; i < args.length; i++) out[i] = args[i] == null ? null : String.valueOf(args[i]);
        return out;
    }

    public List<Row> rows(String sql, Object... args) {
        List<Row> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sql, stringArgs(args))) {
            while (c.moveToNext()) {
                Row row = new Row();
                for (int i = 0; i < c.getColumnCount(); i++) {
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_NULL: row.put(c.getColumnName(i), null); break;
                        case Cursor.FIELD_TYPE_INTEGER: row.put(c.getColumnName(i), c.getLong(i)); break;
                        case Cursor.FIELD_TYPE_FLOAT: row.put(c.getColumnName(i), c.getDouble(i)); break;
                        default: row.put(c.getColumnName(i), c.getString(i));
                    }
                }
                result.add(row);
            }
        }
        return result;
    }

    public Row row(String sql, Object... args) {
        List<Row> result = rows(sql, args);
        return result.isEmpty() ? null : result.get(0);
    }

    public long scalar(String sql, Object... args) {
        Row row = row(sql, args);
        if (row == null || row.isEmpty()) return 0;
        Object value = row.values().iterator().next();
        if (value instanceof Number) return ((Number) value).longValue();
        if (value == null) return 0;
        try { return Long.parseLong(String.valueOf(value)); } catch (NumberFormatException e) { return 0; }
    }

    public void exec(String sql, Object... args) {
        getWritableDatabase().execSQL(sql, args);
    }

    public long insert(String table, ContentValues values) {
        return getWritableDatabase().insertOrThrow(table, null, values);
    }

    public void update(String table, ContentValues values, String where, Object... args) {
        getWritableDatabase().update(table, values, where, stringArgs(args));
    }

    public interface Work { void run(); }

    public void tx(Work work) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            work.run();
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public File file() {
        return context.getDatabasePath(NAME);
    }

    // ------------------------------------------------------------------
    // Configuración
    // ------------------------------------------------------------------

    public String setting(String key, String fallback) {
        Row row = row("SELECT value FROM settings WHERE key=?", key);
        return row == null ? fallback : row.s("value");
    }

    public void setSetting(String key, String value) {
        ContentValues v = new ContentValues();
        v.put("key", key);
        v.put("value", value);
        getWritableDatabase().insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public boolean inventoryEnabled() {
        return "1".equals(setting("inventory_enabled", "1"));
    }

    // ------------------------------------------------------------------
    // Platillos, paquetes y menú del día
    // ------------------------------------------------------------------

    public List<Row> products(String category, String search, boolean onlyActive) {
        StringBuilder sql = new StringBuilder("SELECT * FROM products");
        List<Object> args = new ArrayList<>();
        List<String> where = new ArrayList<>();
        if (onlyActive) where.add("active=1");
        if (category != null && !category.isEmpty() && !"Todos".equals(category)) {
            where.add("category=?");
            args.add(category);
        }
        if (search != null && !search.trim().isEmpty()) {
            where.add("name LIKE ?");
            args.add("%" + search.trim() + "%");
        }
        if (!where.isEmpty()) sql.append(" WHERE ").append(String.join(" AND ", where));
        sql.append(" ORDER BY sold_out, category, name");
        return rows(sql.toString(), args.toArray());
    }

    public Row product(long id) {
        return row("SELECT * FROM products WHERE id=?", id);
    }

    public long createProduct(String name, String category, long priceCents, boolean isPackage) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("category", category);
        v.put("price_cents", priceCents);
        v.put("is_package", isPackage ? 1 : 0);
        return insert("products", v);
    }

    public void updateProduct(long id, String name, String category, long priceCents, boolean isPackage) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("category", category);
        v.put("price_cents", priceCents);
        v.put("is_package", isPackage ? 1 : 0);
        update("products", v, "id=?", id);
    }

    public void setSoldOut(long id, boolean soldOut) {
        ContentValues v = new ContentValues();
        v.put("sold_out", soldOut ? 1 : 0);
        update("products", v, "id=?", id);
    }

    public void deleteProduct(long id) {
        exec("DELETE FROM products WHERE id=?", id);
    }

    public boolean productUsed(long id) {
        return scalar("SELECT COUNT(*) FROM order_items WHERE product_id=?", id) > 0;
    }

    public List<String> categories() {
        List<String> result = new ArrayList<>();
        for (Row row : rows("SELECT DISTINCT category FROM products WHERE active=1 ORDER BY category")) {
            result.add(row.s("category"));
        }
        return result;
    }

    public List<Row> packageItems(long packageId) {
        return rows("SELECT * FROM package_items WHERE package_id=? ORDER BY id", packageId);
    }

    public void replacePackageItems(long packageId, List<String[]> items) {
        getWritableDatabase().delete("package_items", "package_id=?", stringArgs(packageId));
        for (String[] item : items) {
            ContentValues v = new ContentValues();
            v.put("package_id", packageId);
            v.put("name", item[0]);
            v.put("qty", Integer.parseInt(item[1]));
            if (item.length > 2 && item[2] != null && !item[2].isEmpty()) v.put("product_id", Long.parseLong(item[2]));
            else v.putNull("product_id");
            insert("package_items", v);
        }
    }

    public List<Row> dailyMenu(String date) {
        return rows("SELECT m.*, p.name, p.category, p.sold_out FROM daily_menu m " +
                "JOIN products p ON p.id=m.product_id WHERE m.menu_date=? ORDER BY p.category, p.name", date);
    }

    public void upsertDailyMenu(String date, long productId, long priceCents, boolean available) {
        ContentValues v = new ContentValues();
        v.put("menu_date", date);
        v.put("product_id", productId);
        v.put("price_cents", priceCents);
        v.put("available", available ? 1 : 0);
        getWritableDatabase().insertWithOnConflict("daily_menu", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void removeDailyMenu(String date, long productId) {
        exec("DELETE FROM daily_menu WHERE menu_date=? AND product_id=?", date, productId);
    }

    public Long dailyMenuPrice(long productId, String date) {
        Row row = row("SELECT price_cents FROM daily_menu WHERE menu_date=? AND product_id=? AND available=1",
                date, productId);
        return row == null ? null : row.l("price_cents");
    }

    public long priceFor(long productId) {
        Long menu = dailyMenuPrice(productId, Models.today());
        if (menu != null) return menu;
        Row product = product(productId);
        if (product == null) throw new IllegalArgumentException("Ese platillo ya no existe. Actualiza la pantalla.");
        return product.l("price_cents");
    }

    public void setProductNeedsGuiso(long productId, boolean needs) {
        ContentValues v = new ContentValues();
        v.put("needs_guiso", needs ? 1 : 0);
        update("products", v, "id=?", productId);
    }

    // ------------------------------------------------------------------
    // Guisos
    // ------------------------------------------------------------------

    public List<Row> guisos(boolean onlyActive) {
        String sql = "SELECT * FROM guisos" + (onlyActive ? " WHERE active=1" : "") + " ORDER BY active DESC, name";
        return rows(sql);
    }

    public Row guisoByName(String name) {
        return row("SELECT * FROM guisos WHERE name=? COLLATE NOCASE", name);
    }

    public long createGuiso(String name, long priceCents) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("price_cents", priceCents);
        return insert("guisos", v);
    }

    public void updateGuiso(long id, String name, long priceCents, boolean active) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("price_cents", priceCents);
        v.put("active", active ? 1 : 0);
        update("guisos", v, "id=?", id);
    }

    public void setGuisoActive(long id, boolean active) {
        ContentValues v = new ContentValues();
        v.put("active", active ? 1 : 0);
        update("guisos", v, "id=?", id);
    }

    public void deleteGuiso(long id) {
        exec("DELETE FROM guisos WHERE id=?", id);
    }

    // ------------------------------------------------------------------
    // Presentaciones (variantes)
    // ------------------------------------------------------------------

    public List<Row> variants(long productId) {
        return rows("SELECT * FROM product_variants WHERE product_id=? ORDER BY active DESC, name", productId);
    }

    public Row variantByName(long productId, String name) {
        return row("SELECT * FROM product_variants WHERE product_id=? AND name=? COLLATE NOCASE", productId, name);
    }

    public long createVariant(long productId, String name, long priceCents) {
        ContentValues v = new ContentValues();
        v.put("product_id", productId);
        v.put("name", name);
        v.put("price_cents", priceCents);
        return insert("product_variants", v);
    }

    public void updateVariant(long id, String name, long priceCents, boolean active) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("price_cents", priceCents);
        v.put("active", active ? 1 : 0);
        update("product_variants", v, "id=?", id);
    }

    public void deleteVariant(long id) {
        exec("DELETE FROM product_variants WHERE id=?", id);
    }

    // ------------------------------------------------------------------
    // Opciones elegidas en cada platillo de la cuenta
    // ------------------------------------------------------------------

    public long addItemOption(long itemId, String kind, String name, long priceCents) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("kind", kind);
        v.put("name", name);
        v.put("price_cents", priceCents);
        return insert("order_item_options", v);
    }

    public List<Row> itemOptions(long itemId) {
        return rows("SELECT * FROM order_item_options WHERE item_id=? ORDER BY id", itemId);
    }

    public List<Row> orderItemOptions(long orderId) {
        return rows("SELECT o.* FROM order_item_options o JOIN order_items i ON i.id=o.item_id " +
                "WHERE i.order_id=? ORDER BY o.id", orderId);
    }

    // ------------------------------------------------------------------
    // Mesas
    // ------------------------------------------------------------------

    public List<Row> tables() {
        return rows("SELECT t.*, o.id AS order_id, " +
                "(SELECT COALESCE(SUM(i.qty*i.unit_price_cents),0) FROM order_items i WHERE i.order_id=o.id) AS total_cents " +
                "FROM dining_tables t LEFT JOIN orders o ON o.table_id=t.id AND o.status='abierta' ORDER BY t.id");
    }

    public Row table(long id) {
        return row("SELECT * FROM dining_tables WHERE id=?", id);
    }

    public long createTable(String name, String area) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("area", area);
        return insert("dining_tables", v);
    }

    public void renameTable(long id, String name, String area) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("area", area);
        update("dining_tables", v, "id=?", id);
    }

    public void setTableStatus(long id, String status) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        update("dining_tables", v, "id=?", id);
    }

    public void deleteTable(long id) {
        exec("DELETE FROM dining_tables WHERE id=?", id);
    }

    // ------------------------------------------------------------------
    // Pedidos y cuentas
    // ------------------------------------------------------------------

    public long createOrder(String kind, Long tableId, String customerName, String address,
                            String phone, String notes, Long staffId) {
        ContentValues v = new ContentValues();
        v.put("kind", kind);
        if (tableId == null) v.putNull("table_id"); else v.put("table_id", tableId);
        v.put("customer_name", emptyToNull(customerName));
        v.put("address", emptyToNull(address));
        v.put("phone", emptyToNull(phone));
        v.put("notes", emptyToNull(notes));
        if (staffId == null) v.putNull("opened_by"); else v.put("opened_by", staffId);
        long id = insert("orders", v);
        if (tableId != null) setTableStatus(tableId, "ocupada");
        return id;
    }

    public Row order(long id) {
        return row("SELECT * FROM orders WHERE id=?", id);
    }

    public List<Row> orderItems(long orderId) {
        return rows("SELECT * FROM order_items WHERE order_id=? ORDER BY id", orderId);
    }

    public List<Row> openOrders(String kind) {
        String sql = "SELECT o.*, t.name AS table_name, " +
                "(SELECT COALESCE(SUM(i.qty*i.unit_price_cents),0) FROM order_items i WHERE i.order_id=o.id) AS subtotal_cents, " +
                "(SELECT COUNT(*) FROM order_items i WHERE i.order_id=o.id) AS items_count " +
                "FROM orders o LEFT JOIN dining_tables t ON t.id=o.table_id WHERE o.status='abierta'";
        if (kind != null && !kind.isEmpty()) sql += " AND o.kind=?";
        sql += " ORDER BY o.id";
        return kind == null || kind.isEmpty() ? rows(sql) : rows(sql, kind);
    }

    public List<Row> paidOrders(String day) {
        return rows("SELECT o.*, t.name AS table_name, " +
                "(SELECT COALESCE(SUM(i.qty*i.unit_price_cents),0) FROM order_items i WHERE i.order_id=o.id) AS subtotal_cents, " +
                "(SELECT GROUP_CONCAT(DISTINCT p.method) FROM payments p WHERE p.order_id=o.id) AS methods " +
                "FROM orders o LEFT JOIN dining_tables t ON t.id=o.table_id " +
                "WHERE o.status='cobrada' AND date(o.closed_at)=date(?) ORDER BY o.id DESC", day);
    }

    public Row openOrderForTable(long tableId) {
        return row("SELECT * FROM orders WHERE table_id=? AND status='abierta' ORDER BY id DESC LIMIT 1", tableId);
    }

    public long addOrderItem(long orderId, Long productId, String name, int qty, long unitPriceCents,
                             String notes, String kitchenStatus) {
        ContentValues v = new ContentValues();
        v.put("order_id", orderId);
        if (productId == null) v.putNull("product_id"); else v.put("product_id", productId);
        v.put("name", name);
        v.put("qty", qty);
        v.put("unit_price_cents", unitPriceCents);
        v.put("notes", notes == null ? "" : notes);
        v.put("kitchen_status", kitchenStatus == null ? "pendiente" : kitchenStatus);
        return insert("order_items", v);
    }

    public void updateItemQty(long itemId, int qty) {
        ContentValues v = new ContentValues();
        v.put("qty", qty);
        update("order_items", v, "id=?", itemId);
    }

    public void updateItemNotes(long itemId, String notes) {
        ContentValues v = new ContentValues();
        v.put("notes", notes);
        update("order_items", v, "id=?", itemId);
    }

    public void deleteOrderItem(long itemId) {
        exec("DELETE FROM order_items WHERE id=?", itemId);
    }

    public Row orderItem(long itemId) {
        return row("SELECT * FROM order_items WHERE id=?", itemId);
    }

    public void markPrinted(List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) return;
        for (Long id : itemIds) exec("UPDATE order_items SET printed_at=datetime('now','localtime') WHERE id=?", id);
    }

    public long orderSubtotal(long orderId) {
        return scalar("SELECT COALESCE(SUM(qty*unit_price_cents),0) FROM order_items WHERE order_id=?", orderId);
    }

    public void setOrderTip(long orderId, long tipCents) {
        ContentValues v = new ContentValues();
        v.put("tip_cents", tipCents);
        update("orders", v, "id=?", orderId);
    }

    public void setOrderTable(long orderId, Long tableId) {
        ContentValues v = new ContentValues();
        if (tableId == null) v.putNull("table_id"); else v.put("table_id", tableId);
        update("orders", v, "id=?", orderId);
        if (tableId != null) setTableStatus(tableId, "ocupada");
    }

    public void closeOrder(long orderId, String status, Long cashSessionId) {
        Row order = order(orderId);
        ContentValues v = new ContentValues();
        v.put("status", status);
        if (cashSessionId == null) v.putNull("cash_session_id"); else v.put("cash_session_id", cashSessionId);
        update("orders", v, "id=?", orderId);
        exec("UPDATE orders SET closed_at=datetime('now','localtime') WHERE id=?", orderId);
        if (order != null && order.l("table_id") > 0) setTableStatus(order.l("table_id"), "libre");
    }

    public void addOrderNote(long orderId, String note) {
        ContentValues v = new ContentValues();
        v.put("notes", note);
        update("orders", v, "id=?", orderId);
    }

    public void moveItems(List<Long> itemIds, long targetOrderId) {
        if (itemIds == null) return;
        for (Long id : itemIds) exec("UPDATE order_items SET order_id=? WHERE id=?", targetOrderId, id);
    }

    public void copyItems(List<Long> itemIds, long targetOrderId) {
        if (itemIds == null) return;
        for (Long id : itemIds) {
            Row item = orderItem(id);
            if (item == null) continue;
            Object productId = item.get("product_id");
            ContentValues v = new ContentValues();
            v.put("order_id", targetOrderId);
            if (productId == null) v.putNull("product_id"); else v.put("product_id", ((Number) productId).longValue());
            v.put("name", item.s("name"));
            v.put("qty", item.i("qty"));
            v.put("unit_price_cents", item.l("unit_price_cents"));
            v.put("notes", item.s("notes"));
            v.put("kitchen_status", item.s("kitchen_status"));
            long newId = getWritableDatabase().insert("order_items", null, v);
            for (Row option : itemOptions(id)) {
                addItemOption(newId, option.s("kind"), option.s("name"), option.l("price_cents"));
            }
        }
    }

    public Row orderSummary(long orderId) {
        return row("SELECT o.*, t.name AS table_name FROM orders o LEFT JOIN dining_tables t ON t.id=o.table_id WHERE o.id=?",
                orderId);
    }

    // ------------------------------------------------------------------
    // Pagos
    // ------------------------------------------------------------------

    public long addPayment(long orderId, String method, long amountCents, long tipCents, Long receivedCents,
                           long changeCents, String reference, Long customerId, Long cashSessionId) {
        ContentValues v = new ContentValues();
        v.put("order_id", orderId);
        v.put("method", method);
        v.put("amount_cents", amountCents);
        v.put("tip_cents", tipCents);
        if (receivedCents == null) v.putNull("received_cents"); else v.put("received_cents", receivedCents);
        v.put("change_cents", changeCents);
        v.put("reference", reference == null ? "" : reference);
        if (customerId == null) v.putNull("customer_id"); else v.put("customer_id", customerId);
        if (cashSessionId == null) v.putNull("cash_session_id"); else v.put("cash_session_id", cashSessionId);
        return insert("payments", v);
    }

    public List<Row> orderPayments(long orderId) {
        return rows("SELECT * FROM payments WHERE order_id=? ORDER BY id", orderId);
    }

    public long[] cashInSession(long sessionId) {
        Row row = row("SELECT COALESCE(SUM(amount_cents - tip_cents),0) AS cash, COALESCE(SUM(tip_cents),0) AS tips " +
                "FROM payments WHERE cash_session_id=? AND method='efectivo'", sessionId);
        return new long[]{row == null ? 0 : row.l("cash"), row == null ? 0 : row.l("tips")};
    }

    public List<Row> totalsByMethod(String start, String end) {
        return rows("SELECT method, COUNT(DISTINCT order_id) AS tickets, COALESCE(SUM(amount_cents),0) AS amount_cents, " +
                "COALESCE(SUM(tip_cents),0) AS tip_cents FROM payments " +
                "WHERE date(created_at) BETWEEN date(?) AND date(?) GROUP BY method ORDER BY amount_cents DESC", start, end);
    }

    public long tipTotal(String start, String end) {
        return scalar("SELECT COALESCE(SUM(tip_cents),0) FROM payments WHERE date(created_at) BETWEEN date(?) AND date(?)",
                start, end);
    }

    public List<Row> sessionTotals(long sessionId) {
        return rows("SELECT method, COUNT(DISTINCT order_id) AS tickets, COALESCE(SUM(amount_cents),0) AS amount_cents, " +
                "COALESCE(SUM(tip_cents),0) AS tip_cents FROM payments WHERE cash_session_id=? " +
                "GROUP BY method ORDER BY amount_cents DESC", sessionId);
    }

    public long sessionTicketCount(long sessionId) {
        return scalar("SELECT COUNT(DISTINCT order_id) FROM payments WHERE cash_session_id=?", sessionId);
    }

    // ------------------------------------------------------------------
    // Caja
    // ------------------------------------------------------------------

    public Row currentCash() {
        return row("SELECT * FROM cash_sessions WHERE closed_at IS NULL ORDER BY id DESC LIMIT 1");
    }

    public Row cashSession(long id) {
        return row("SELECT * FROM cash_sessions WHERE id=?", id);
    }

    public long openCash(long openingCents, Long staffId) {
        ContentValues v = new ContentValues();
        v.put("opening_cents", openingCents);
        if (staffId == null) v.putNull("opened_by"); else v.put("opened_by", staffId);
        return insert("cash_sessions", v);
    }

    public void closeCash(long sessionId, long counted, long expected, long difference, Long staffId, String note) {
        ContentValues v = new ContentValues();
        v.put("counted_cents", counted);
        v.put("expected_cents", expected);
        v.put("difference_cents", difference);
        if (staffId == null) v.putNull("closed_by"); else v.put("closed_by", staffId);
        v.put("note", note == null ? "" : note);
        update("cash_sessions", v, "id=?", sessionId);
        exec("UPDATE cash_sessions SET closed_at=datetime('now','localtime') WHERE id=?", sessionId);
    }

    public long addCashMovement(long sessionId, String kind, long amountCents, String reason) {
        ContentValues v = new ContentValues();
        v.put("session_id", sessionId);
        v.put("kind", kind);
        v.put("amount_cents", amountCents);
        v.put("reason", reason);
        return insert("cash_movements", v);
    }

    public List<Row> cashMovements(long sessionId) {
        return rows("SELECT * FROM cash_movements WHERE session_id=? ORDER BY id", sessionId);
    }

    public long[] cashMovementTotals(long sessionId) {
        Row row = row("SELECT COALESCE(SUM(CASE WHEN kind='entrada' THEN amount_cents ELSE 0 END),0) AS entries, " +
                "COALESCE(SUM(CASE WHEN kind='salida' THEN amount_cents ELSE 0 END),0) AS withdrawals " +
                "FROM cash_movements WHERE session_id=?", sessionId);
        return new long[]{row == null ? 0 : row.l("entries"), row == null ? 0 : row.l("withdrawals")};
    }

    public List<Row> cashSessions(int limit) {
        return rows("SELECT * FROM cash_sessions ORDER BY id DESC LIMIT ?", limit);
    }

    // ------------------------------------------------------------------
    // Gastos
    // ------------------------------------------------------------------

    public long addExpense(String description, long amountCents, String category, Long sessionId, Long staffId) {
        ContentValues v = new ContentValues();
        v.put("description", description);
        v.put("amount_cents", amountCents);
        v.put("category", category);
        if (sessionId == null) v.putNull("cash_session_id"); else v.put("cash_session_id", sessionId);
        if (staffId == null) v.putNull("created_by"); else v.put("created_by", staffId);
        return insert("expenses", v);
    }

    public List<Row> expenses(String start, String end, int limit) {
        if (start != null && end != null) {
            return rows("SELECT * FROM expenses WHERE date(created_at) BETWEEN date(?) AND date(?) ORDER BY id DESC LIMIT ?",
                    start, end, limit);
        }
        return rows("SELECT * FROM expenses ORDER BY id DESC LIMIT ?", limit);
    }

    public long expenseTotal(String start, String end) {
        return scalar("SELECT COALESCE(SUM(amount_cents),0) FROM expenses WHERE date(created_at) BETWEEN date(?) AND date(?)",
                start, end);
    }

    public void deleteExpense(long id) {
        exec("DELETE FROM expenses WHERE id=?", id);
    }

    // ------------------------------------------------------------------
    // Clientes y fiado
    // ------------------------------------------------------------------

    public long createCustomer(String name, String phone, String notes) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("phone", phone);
        v.put("notes", notes);
        return insert("customers", v);
    }

    public Row customer(long id) {
        return row("SELECT * FROM customers WHERE id=?", id);
    }

    public Row customerByName(String name) {
        return row("SELECT * FROM customers WHERE name=? COLLATE NOCASE", name.trim());
    }

    public List<Row> customers(String search) {
        if (search != null && !search.trim().isEmpty()) {
            return rows("SELECT * FROM customers WHERE name LIKE ? ORDER BY balance_cents DESC, name",
                    "%" + search.trim() + "%");
        }
        return rows("SELECT * FROM customers ORDER BY balance_cents DESC, name");
    }

    public void updateCustomer(long id, String name, String phone, String notes) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("phone", phone);
        v.put("notes", notes);
        update("customers", v, "id=?", id);
    }

    public void setCustomerBalance(long id, long balanceCents) {
        ContentValues v = new ContentValues();
        v.put("balance_cents", balanceCents);
        update("customers", v, "id=?", id);
    }

    public long addCreditEntry(long customerId, String kind, long amountCents, String note, Long orderId) {
        ContentValues v = new ContentValues();
        v.put("customer_id", customerId);
        v.put("kind", kind);
        v.put("amount_cents", amountCents);
        v.put("note", note == null ? "" : note);
        if (orderId == null) v.putNull("order_id"); else v.put("order_id", orderId);
        return insert("credit_entries", v);
    }

    public List<Row> creditEntries(long customerId, int limit) {
        return rows("SELECT * FROM credit_entries WHERE customer_id=? ORDER BY id DESC LIMIT ?", customerId, limit);
    }

    public long creditCharges(long customerId) {
        return scalar("SELECT COALESCE(SUM(amount_cents),0) FROM credit_entries WHERE customer_id=? AND kind='cargo'", customerId);
    }

    public long creditPayments(long customerId) {
        return scalar("SELECT COALESCE(SUM(amount_cents),0) FROM credit_entries WHERE customer_id=? AND kind='abono'", customerId);
    }

    // ------------------------------------------------------------------
    // Inventario
    // ------------------------------------------------------------------

    public List<Row> inventoryItems(boolean activeOnly) {
        return rows("SELECT * FROM inventory_items" + (activeOnly ? " WHERE active=1" : "") + " ORDER BY name");
    }

    public Row inventoryItem(long id) {
        return row("SELECT * FROM inventory_items WHERE id=?", id);
    }

    public long createInventoryItem(String name, String unit, double stock, double minStock, long costCents) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("unit", unit);
        v.put("stock", stock);
        v.put("min_stock", minStock);
        v.put("cost_cents", costCents);
        return insert("inventory_items", v);
    }

    public void updateInventoryItem(long id, String name, String unit, double minStock, long costCents) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("unit", unit);
        v.put("min_stock", minStock);
        v.put("cost_cents", costCents);
        update("inventory_items", v, "id=?", id);
    }

    public void setStock(long id, double stock) {
        ContentValues v = new ContentValues();
        v.put("stock", stock);
        update("inventory_items", v, "id=?", id);
    }

    public long addInventoryMovement(long itemId, double qty, String kind, String note) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("qty", qty);
        v.put("kind", kind);
        v.put("note", note);
        long id = insert("inventory_movements", v);
        exec("UPDATE inventory_items SET stock=stock+? WHERE id=?", qty, itemId);
        return id;
    }

    public List<Row> inventoryMovements(long itemId, int limit) {
        return rows("SELECT * FROM inventory_movements WHERE item_id=? ORDER BY id DESC LIMIT ?", itemId, limit);
    }

    public List<Row> lowStock() {
        return rows("SELECT * FROM inventory_items WHERE active=1 AND stock <= min_stock ORDER BY name");
    }

    public List<Row> productIngredients(long productId) {
        return rows("SELECT r.*, i.name, i.unit FROM product_ingredients r " +
                "JOIN inventory_items i ON i.id=r.item_id WHERE r.product_id=?", productId);
    }

    public void setProductIngredients(long productId, List<double[]> rows) {
        getWritableDatabase().delete("product_ingredients", "product_id=?", stringArgs(productId));
        for (double[] pair : rows) {
            ContentValues v = new ContentValues();
            v.put("product_id", productId);
            v.put("item_id", (long) pair[0]);
            v.put("qty", pair[1]);
            insert("product_ingredients", v);
        }
    }

    // ------------------------------------------------------------------
    // Empleados
    // ------------------------------------------------------------------

    public List<Row> staffList() {
        return rows("SELECT * FROM staff ORDER BY active DESC, name");
    }

    public Row staff(long id) {
        return row("SELECT * FROM staff WHERE id=?", id);
    }

    public Row staffByUsername(String username) {
        return row("SELECT * FROM staff WHERE username=? COLLATE NOCASE AND active=1", username);
    }

    public long createStaff(String name, String role, String pinHash, String pinSalt, String username) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("role", role);
        v.put("pin_hash", pinHash);
        v.put("pin_salt", pinSalt);
        v.put("username", username);
        return insert("staff", v);
    }

    public void setStaffPin(long id, String pinHash, String pinSalt) {
        ContentValues v = new ContentValues();
        v.put("pin_hash", pinHash);
        v.put("pin_salt", pinSalt);
        update("staff", v, "id=?", id);
    }

    public void setStaffActive(long id, boolean active) {
        ContentValues v = new ContentValues();
        v.put("active", active ? 1 : 0);
        update("staff", v, "id=?", id);
    }

    public void setStaffRole(long id, String role) {
        ContentValues v = new ContentValues();
        v.put("role", role);
        update("staff", v, "id=?", id);
    }

    public void renameStaff(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        update("staff", v, "id=?", id);
    }

    public void deleteStaff(long id) {
        exec("DELETE FROM staff WHERE id=?", id);
    }

    public long countActiveStaff() {
        return scalar("SELECT COUNT(*) FROM staff WHERE active=1");
    }

    public long countStaffWithUsername(String username) {
        return scalar("SELECT COUNT(*) FROM staff WHERE username=? COLLATE NOCASE", username);
    }

    // ------------------------------------------------------------------
    // Cuentas del software (clientes del desarrollador)
    // ------------------------------------------------------------------

    public List<Row> softwareAccounts() {
        return rows("SELECT id, username, active, created_at FROM software_accounts ORDER BY created_at DESC, id DESC");
    }

    public Row softwareAccount(long id) {
        return row("SELECT id, username, active, created_at FROM software_accounts WHERE id=?", id);
    }

    public Row softwareAccountByUsername(String username) {
        return row("SELECT * FROM software_accounts WHERE username=? COLLATE NOCASE", username);
    }

    public long createSoftwareAccount(String username, String passwordHash, String passwordSalt) {
        ContentValues v = new ContentValues();
        v.put("username", username);
        v.put("password_hash", passwordHash);
        v.put("password_salt", passwordSalt);
        return insert("software_accounts", v);
    }

    public void setSoftwareAccountActive(long id, boolean active) {
        ContentValues v = new ContentValues();
        v.put("active", active ? 1 : 0);
        update("software_accounts", v, "id=?", id);
    }

    public void deleteSoftwareAccount(long id) {
        exec("DELETE FROM software_accounts WHERE id=?", id);
    }

    // ------------------------------------------------------------------
    // Reportes
    // ------------------------------------------------------------------

    public Row salesSummary(String start, String end) {
        return row("SELECT COUNT(*) AS tickets, " +
                "COALESCE((SELECT SUM(i.qty*i.unit_price_cents) FROM order_items i " +
                "JOIN orders o2 ON o2.id=i.order_id WHERE o2.status='cobrada' " +
                "AND date(o2.closed_at) BETWEEN date(?) AND date(?)),0) AS subtotal, " +
                "COALESCE(SUM(o.tip_cents),0) AS tips FROM orders o " +
                "WHERE o.status='cobrada' AND date(o.closed_at) BETWEEN date(?) AND date(?)",
                start, end, start, end);
    }

    public long paidTotal(String start, String end) {
        return scalar("SELECT COALESCE(SUM(amount_cents),0) FROM payments WHERE date(created_at) BETWEEN date(?) AND date(?)",
                start, end);
    }

    public List<Row> topProducts(String start, String end, int limit) {
        return rows("SELECT i.name, SUM(i.qty) AS qty, SUM(i.qty*i.unit_price_cents) AS total_cents " +
                "FROM order_items i JOIN orders o ON o.id=i.order_id " +
                "WHERE o.status='cobrada' AND date(o.closed_at) BETWEEN date(?) AND date(?) " +
                "GROUP BY i.name ORDER BY qty DESC LIMIT ?", start, end, limit);
    }

    public List<Row> salesByDay(String start, String end) {
        return rows("SELECT date(o.closed_at) AS day, COUNT(DISTINCT o.id) AS tickets, " +
                "COALESCE(SUM(x.subtotal),0) AS subtotal_cents, COALESCE(SUM(o.tip_cents),0) AS tips " +
                "FROM orders o LEFT JOIN (SELECT order_id, SUM(qty*unit_price_cents) AS subtotal " +
                "FROM order_items GROUP BY order_id) x ON x.order_id=o.id " +
                "WHERE o.status='cobrada' AND date(o.closed_at) BETWEEN date(?) AND date(?) " +
                "GROUP BY day ORDER BY day", start, end);
    }

    public Row creditSummary() {
        return row("SELECT COALESCE(SUM(balance_cents),0) AS total, " +
                "SUM(CASE WHEN balance_cents>0 THEN 1 ELSE 0 END) AS debtors FROM customers");
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
