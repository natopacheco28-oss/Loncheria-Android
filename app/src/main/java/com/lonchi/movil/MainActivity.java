package com.lonchi.movil;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** LONCHI para Android: una sola actividad, interfaz programática y datos 100 % locales. */
public final class MainActivity extends Activity {
    public static final int CREAM = 0xFFFFF8EF, ORANGE = 0xFFE8590C, GREEN = 0xFF2F9E44,
            RED = 0xFFE03131, BLUE = 0xFF1C7ED6, BROWN = 0xFF3B2A20, WHITE = 0xFFFFFFFF,
            BORDER = 0xFFEAD9CA, MUTED = 0xFF7A6A5D, SOFT_ORANGE = 0xFFFDEBDD,
            SOFT_GREEN = 0xFFE7F5E9, SOFT_RED = 0xFFFDE8E8, SOFT_BLUE = 0xFFE7F0FB;

    public static final int OUTLINE = 0, PRIMARY = 1, SUCCESS = 2, DANGER = 3, GHOST = 4;
    private static final int REQ_LOGO = 9101;
    private static final int REQ_BLUETOOTH = 7101;

    public LonchiDb db;
    public Services.Session session;
    public PosScreens pos;
    public AdminScreens admin;

    public String screen = "login";
    public String saleKind = "mostrador";
    public String saleCategory = "Todos";
    public String saleSearch = "";
    public String menuSearch = "";
    public String creditSearch = "";
    public String ordersFilter = "";
    public String historyDay = Models.today();
    public String reportStart = Models.today();
    public String reportEnd = Models.today();
    public String payMethod = "efectivo";
    public String payReceived = "";
    public String payMixedCash = "";
    public String payReference = "";
    public String saleCustomer = "";
    public String saleAddress = "";
    public String salePhone = "";
    public String settingsTab = "general";
    public boolean accountsUnlocked = false;
    public long payTip = 0;
    public Long payCustomerId = null;
    public String loginUser = "";
    public String loginPin = "";

    public long orderId, tableId, productId, customerId, itemId, staffId, inventoryId, expenseId;
    public boolean staffNew = false;

    public LinearLayout root, body, productsHost;
    private TextView changeLabel;

    public interface TextAction { void run(String value); }
    public interface MoneyAction { void run(long cents); }
    public interface NumberAction { void run(double value); }
    public interface PickAction { void run(int index); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db = new LonchiDb(this);
        pos = new PosScreens(this);
        admin = new AdminScreens(this);
        if (state != null) {
            screen = state.getString("screen", screen);
            orderId = state.getLong("orderId", 0);
            tableId = state.getLong("tableId", 0);
            productId = state.getLong("productId", 0);
            customerId = state.getLong("customerId", 0);
            staffId = state.getLong("staffId", 0);
            inventoryId = state.getLong("inventoryId", 0);
            saleKind = state.getString("saleKind", saleKind);
            payMethod = state.getString("payMethod", payMethod);
            historyDay = state.getString("historyDay", historyDay);
            reportStart = state.getString("reportStart", reportStart);
            reportEnd = state.getString("reportEnd", reportEnd);
            session = new Services.Session();
            session.id = state.getLong("sessionId", 0);
            session.name = state.getString("sessionName", "");
            session.role = state.getString("sessionRole", "dueno");
            session.username = state.getString("sessionUser", "");
            if (session.id == 0) session = null;
        }
        if (!Master.deviceMatches(db, this)) {
            session = null;
            screen = "deviceGate";
        } else if (session == null && !"deviceGate".equals(screen)) {
            if (getPreferences().getBoolean("remember.session", false)) {
                session = restoreSession();
            }
        }
        if (session == null && !"deviceGate".equals(screen) && !"setup".equals(screen)) screen = "login";
        if (session != null && ("login".equals(screen) || "setup".equals(screen) || "deviceGate".equals(screen))) {
            screen = startScreen();
        }
        loginUser = getPreferences().getString("username", "");
        render();
    }

    /** Recupera la sesión recordada si el equipo sigue siendo el mismo y el usuario está activo. */
    private Services.Session restoreSession() {
        if (!Master.deviceMatches(db, this)) return null;
        SharedPreferences preferences = getPreferences();
        long id = preferences.getLong("session.id", 0);
        String user = preferences.getString("session.user", "");
        if (id > 0) {
            LonchiDb.Row row = db.staff(id);
            if (row != null && row.b("active")) return Services.sessionFrom(row);
        }
        if (preferences.getBoolean("session.master", false) && Master.matchesUsername(db, user)) {
            return Master.session(db, user);
        }
        if (preferences.getBoolean("session.master", false) && user.isEmpty()) {
            return Master.session(db, "");
        }
        return null;
    }

    /** Guarda el usuario para el próximo arranque y, si se pidió, mantiene la sesión abierta. */
    private void recordLogin(Services.Session found, boolean master) {
        SharedPreferences preferences = getPreferences();
        SharedPreferences.Editor editor = preferences.edit();
        editor.putString("username", found.username);
        if (preferences.getBoolean("remember.user", true) && !found.username.isEmpty()) {
            LinkedHashSet<String> unique = new LinkedHashSet<>(recentUsers());
            unique.remove(found.username);
            unique.add(found.username);
            List<String> list = new ArrayList<>(unique);
            while (list.size() > 5) list.remove(0);
            editor.putString("users.recent", String.join("\n", list));
        }
        editor.putBoolean("session.master", master);
        if (preferences.getBoolean("remember.session", false) && (master || !found.username.isEmpty())) {
            editor.putLong("session.id", found.id);
            editor.putString("session.name", found.name);
            editor.putString("session.role", found.role);
            editor.putString("session.user", found.username);
        } else {
            editor.remove("session.id");
            editor.remove("session.name");
            editor.remove("session.role");
            editor.remove("session.user");
            editor.remove("session.master");
        }
        editor.apply();
    }

    private List<String> recentUsers() {
        List<String> out = new ArrayList<>();
        String raw = getPreferences().getString("users.recent", "");
        for (String part : raw.split("\n")) {
            if (!part.trim().isEmpty()) out.add(part.trim());
        }
        return out;
    }

    public String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.1.0";
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("screen", screen);
        out.putLong("orderId", orderId);
        out.putLong("tableId", tableId);
        out.putLong("productId", productId);
        out.putLong("customerId", customerId);
        out.putLong("staffId", staffId);
        out.putLong("inventoryId", inventoryId);
        out.putString("saleKind", saleKind);
        out.putString("payMethod", payMethod);
        out.putString("historyDay", historyDay);
        out.putString("reportStart", reportStart);
        out.putString("reportEnd", reportEnd);
        if (session != null) {
            out.putLong("sessionId", session.id);
            out.putString("sessionName", session.name);
            out.putString("sessionRole", session.role);
            out.putString("sessionUser", session.username);
        }
    }

    private SharedPreferences getPreferences() {
        return getSharedPreferences("lonchi", MODE_PRIVATE);
    }

    // ------------------------------------------------------------------
    // Construcción de la pantalla
    // ------------------------------------------------------------------

    public void render() {
        try {
            buildUi();
        } catch (Exception e) {
            showError(e);
        }
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(CREAM);
        root.setFitsSystemWindows(true);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(root);
        root.requestApplyInsets();

        if (!"login".equals(screen) && !"setup".equals(screen) && !"deviceGate".equals(screen)) header();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(8), dp(16), dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        if ("login".equals(screen)) loginScreen();
        else if ("setup".equals(screen)) setupScreen();
        else if ("deviceGate".equals(screen)) deviceGateScreen();
        else if (pos.handles(screen)) pos.build(screen);
        else admin.build(screen);

        if (!"login".equals(screen) && !"setup".equals(screen) && !"deviceGate".equals(screen)
                && !"payment".equals(screen)) navBar();
    }

    private void header() {
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(12), dp(8), dp(12), dp(8));
        head.setBackgroundColor(CREAM);

        if (!isMainTab(screen) && !"payment".equals(screen)) {
            TextView back = text("‹", 30, ORANGE);
            back.setTypeface(null, Typeface.BOLD);
            back.setGravity(Gravity.CENTER);
            back.setPadding(dp(8), 0, dp(8), dp(4));
            back.setOnClickListener(v -> back());
            head.addView(back, new LinearLayout.LayoutParams(dp(42), dp(44)));
        }
        LinearLayout brandBox = column();
        TextView brand = text("🥘 LONCHI", 19, BROWN);
        brand.setTypeface(null, Typeface.BOLD);
        brandBox.addView(brand);
        TextView business = text(db.setting("business_name", "Mi lonchería"), 11, MUTED);
        businessBox(business);
        brandBox.addView(business);
        head.addView(brandBox, new LinearLayout.LayoutParams(0, -2, 1));

        boolean open = db.currentCash() != null;
        TextView badge = badge(open ? "● Caja abierta" : "● Caja cerrada", open ? GREEN : RED);
        head.addView(badge);
        root.addView(head);

        View line = new View(this);
        line.setBackgroundColor(BORDER);
        root.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void businessBox(TextView view) {
        view.setMaxLines(1);
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    private void navBar() {
        LinearLayout nav = row();
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(dp(6), dp(6), dp(6), dp(8));
        nav.setBackgroundColor(WHITE);
        String[][] items = {
                {"sale", "Vender", "pos"}, {"tables", "Mesas", "tables"}, {"cash", "Caja", "cash"},
                {"guisos", "Guisos", "guisos"}, {"more", "Más", null}
        };
        List<String[]> visible = new ArrayList<>();
        for (String[] item : items) {
            if (item[2] == null || (session != null && session.can(item[2]))) visible.add(item);
        }
        for (String[] item : visible) {
            boolean active = isActive(item[0]);
            Button button = new Button(this);
            button.setText(item[1]);
            button.setAllCaps(false);
            button.setTextSize(12);
            button.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            button.setTextColor(active ? ORANGE : MUTED);
            button.setBackground(shape(active ? SOFT_ORANGE : WHITE, 0, 12));
            button.setMinHeight(dp(46));
            button.setMinimumHeight(0);
            button.setPadding(dp(2), dp(6), dp(2), dp(6));
            button.setOnClickListener(v -> { if (!item[0].equals(navParent(screen))) go(item[0]); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            nav.addView(button, lp);
        }
        root.addView(nav);
    }

    private boolean isActive(String tab) {
        String parent = navParent(screen);
        return tab.equals(parent);
    }

    private String navParent(String value) {
        if (value.startsWith("sale") || "cart".equals(value) || "payment".equals(value)) return "sale";
        if (value.startsWith("tables") || "tableForm".equals(value)) return "tables";
        if ("cash".equals(value) || "history".equals(value) || "cashCut".equals(value)) return "cash";
        if ("guisos".equals(value)) return "guisos";
        return "more";
    }

    private boolean isMainTab(String value) {
        return "sale".equals(value) || "tables".equals(value) || "cash".equals(value)
                || "guisos".equals(value) || "more".equals(value);
    }

    // ------------------------------------------------------------------
    // Navegación
    // ------------------------------------------------------------------

    public String startScreen() {
        if (session == null) return "login";
        if (session.can("pos")) return "sale";
        if (session.can("tables")) return "tables";
        if (session.can("cash")) return "cash";
        if (session.can("guisos")) return "guisos";
        return "more";
    }

    private String permissionFor(String value) {
        switch (value) {
            case "sale": case "cart": case "payment": return "pos";
            case "tables": case "tablesManage": return "tables";
            case "cash": case "history": return "cash";
            case "guisos": return "guisos";
            case "orders": return "orders";
            case "menu": case "productForm": case "recipe": return "menu";
            case "inventory": case "inventoryItem": return "inventory";
            case "expenses": return "expenses";
            case "reports": return "reports";
            case "staff": case "staffForm": return "staff";
            case "settings": return "backups";
            case "credit": case "customer": return "credit";
            default: return null;
        }
    }

    public void go(String next) {
        if (session == null) { screen = "login"; render(); return; }
        String permission = permissionFor(next);
        if (permission != null && !session.can(permission)) {
            toast("No tienes permiso para esta sección. Pide ayuda al dueño.");
            return;
        }
        screen = next;
        render();
    }

    public void back() {
        switch (screen) {
            case "cart": go(orderId > 0 && "mesa".equals(orderKind()) ? "tables" : "sale"); break;
            case "payment": go("cart"); break;
            case "tablesManage": go("tables"); break;
            case "orders": go("more"); break;
            case "guisos": go("more"); break;
            case "history": go("cash"); break;
            case "cash": case "cashCut": go("more"); break;
            case "credit": go("more"); break;
            case "customer": go("credit"); break;
            case "menu": case "inventory": case "expenses": case "reports":
            case "staff": case "settings": case "help": go("more"); break;
            case "productForm": case "recipe": go("menu"); break;
            case "inventoryItem": go("inventory"); break;
            case "staffForm": go("staff"); break;
            case "sale": case "tables": case "more": super.onBackPressed(); break;
            default: go("more");
        }
    }

    @Override public void onBackPressed() {
        if ("login".equals(screen) || "setup".equals(screen) || "deviceGate".equals(screen)) {
            super.onBackPressed();
            return;
        }
        if ("payment".equals(screen)) { go("cart"); return; }
        if (isMainTab(screen)) { super.onBackPressed(); return; }
        back();
    }

    public void logout() {
        confirm("Cerrar sesión", "¿Quieres salir de tu cuenta?", () -> {
            session = null;
            orderId = 0;
            payCustomerId = null;
            screen = "login";
            loginPin = "";
            getPreferences().edit().remove("session.id").remove("session.name")
                    .remove("session.role").remove("session.user").remove("session.master").apply();
            render();
        });
    }

    // ------------------------------------------------------------------
    // Acceso y configuración inicial
    // ------------------------------------------------------------------

    private void loginScreen() {
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout card = card(body);
        card.setPadding(dp(22), dp(24), dp(22), dp(24));
        TextView brand = text("🥘 LONCHI", 30, ORANGE);
        brand.setTypeface(null, Typeface.BOLD);
        card.addView(brand);
        card.addView(text("Tu lonchería, más fácil", 14, MUTED));
        card.addView(text("Entra con tu usuario y tu PIN. Funciona sin internet.", 13, MUTED));
        if (hasLogo()) {
            ImageView logo = logoView(dp(74));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(74));
            params.topMargin = dp(8);
            params.gravity = Gravity.CENTER_HORIZONTAL;
            card.addView(logo, params);
        }

        List<String> recent = recentUsers();
        if (getPreferences().getBoolean("remember.user", true) && !recent.isEmpty()) {
            card.addView(text("Usuarios recordados", 12, MUTED));
            LinearLayout quick = chips(card);
            for (String name : recent) {
                chip(quick, "@" + name, name.equals(loginUser), () -> {
                    loginUser = name;
                    render();
                });
            }
        }

        final EditText user = input(card, "Usuario", loginUser, InputType.TYPE_CLASS_TEXT);
        final EditText pin = input(card, "PIN de 4 a 6 números", loginPin,
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        CheckBox rememberUser = new CheckBox(this);
        rememberUser.setText("Recordar usuarios en este equipo");
        rememberUser.setTextColor(BROWN);
        rememberUser.setChecked(getPreferences().getBoolean("remember.user", true));
        rememberUser.setOnCheckedChangeListener((button, checked) ->
                getPreferences().edit().putBoolean("remember.user", checked).apply());
        card.addView(rememberUser);

        CheckBox keepSession = new CheckBox(this);
        keepSession.setText("Mantener la sesión abierta (no pedir PIN al abrir)");
        keepSession.setTextColor(BROWN);
        keepSession.setChecked(getPreferences().getBoolean("remember.session", false));
        keepSession.setOnCheckedChangeListener((button, checked) -> {
            SharedPreferences.Editor editor = getPreferences().edit();
            editor.putBoolean("remember.session", checked);
            if (!checked) {
                editor.remove("session.id").remove("session.name")
                        .remove("session.role").remove("session.user").remove("session.master");
            }
            editor.apply();
        });
        card.addView(keepSession);

        Button enter = button(card, "Entrar", PRIMARY, () -> {
            String u = user.getText().toString().trim();
            String p = pin.getText().toString().trim();
            Services.Session found = Services.loginUser(db, u, p);
            if (found == null) {
                toast("Usuario o PIN incorrecto. Revisa tus datos.");
                return;
            }
            boolean master = found.id == Master.SESSION_ID;
            session = found;
            loginPin = "";
            Master.bindDevice(db, this);
            recordLogin(found, master);
            screen = startScreen();
            render();
        });
        enter.setMinHeight(dp(52));

        if (db.countActiveStaff() == 0) {
            card.addView(space(6));
            card.addView(text("¿Es la primera vez en este teléfono?", 13, BROWN));
            button(card, "Preparar mi lonchería", OUTLINE, () -> {
                screen = "setup";
                render();
            });
        }
        card.addView(text("¿Olvidaste tu PIN? Pide al dueño que lo cambie en Empleados.", 12, MUTED));
        body.addView(text("Datos guardados solo en este dispositivo · sin nube ni internet", 11, MUTED));
    }

    /** Bloquea la app cuando la base de datos se abrió en un equipo distinto. */
    private void deviceGateScreen() {
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout card = card(body);
        card.setPadding(dp(22), dp(24), dp(22), dp(24));
        TextView title = text("🔒 Equipo no autorizado", 22, RED);
        title.setTypeface(null, Typeface.BOLD);
        card.addView(title);
        card.addView(text("Esta copia de LONCHI se abrió en un equipo diferente al que está vinculada. " +
                "Para continuar, confirma la cuenta maestra del software.", 13, MUTED));
        final EditText user = input(card, "Usuario", "", InputType.TYPE_CLASS_TEXT);
        final EditText pin = input(card, "Clave maestra", "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        button(card, "Desbloquear este equipo", PRIMARY, () -> {
            String u = user.getText().toString().trim();
            String p = pin.getText().toString().trim();
            if (!Master.verify(db, u, p)) {
                toast("Los datos de la cuenta maestra no son correctos.");
                return;
            }
            Master.bindDevice(db, this);
            session = Master.session(db, u);
            loginPin = "";
            recordLogin(session, true);
            toast("Equipo vinculado. Ya puedes usar LONCHI.");
            screen = startScreen();
            render();
        });
        body.addView(text("Si no reconoces este equipo, cierra la app y revisa quién tiene tu respaldo.", 11, MUTED));
    }

    private void setupScreen() {
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout card = card(body);
        card.setPadding(dp(22), dp(22), dp(22), dp(22));
        TextView brand = text("🥘 Bienvenido a LONCHI", 26, BROWN);
        brand.setTypeface(null, Typeface.BOLD);
        card.addView(brand);
        card.addView(text("Vamos a preparar tu lonchería. Solo se pide una vez.", 13, MUTED));

        final EditText business = input(card, "Nombre de tu negocio", "Mi lonchería", InputType.TYPE_CLASS_TEXT);
        final EditText owner = input(card, "Tu nombre", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        final EditText username = input(card, "Usuario para entrar", "", InputType.TYPE_CLASS_TEXT);
        final EditText pin = input(card, "PIN de 4 a 6 números", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        final EditText repeat = input(card, "Repite el PIN", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        card.addView(text("Ejemplo de usuario: ana, caja1, dueno.", 12, MUTED));

        button(card, "Crear mi lonchería", PRIMARY, () -> {
            try {
                String name = business.getText().toString().trim();
                if (name.isEmpty()) throw new IllegalArgumentException("Escribe el nombre de tu negocio.");
                String ownerName = owner.getText().toString().trim();
                if (ownerName.isEmpty()) throw new IllegalArgumentException("Escribe tu nombre.");
                String one = pin.getText().toString().trim();
                String two = repeat.getText().toString().trim();
                if (!one.equals(two)) throw new IllegalArgumentException("Los dos PIN no coinciden. Vuelve a escribirlos.");
                String user = username.getText().toString().trim();
                if (user.isEmpty()) user = Auth.usernameFrom(ownerName);
                long id = Services.createStaff(db, ownerName, "dueno", one, user);
                db.setSetting("business_name", name);
                LonchiDb.Row row = db.staff(id);
                session = new Services.Session();
                session.id = id;
                session.name = ownerName;
                session.role = "dueno";
                session.username = row == null ? user : row.s("username");
                Master.bindDevice(db, this);
                recordLogin(session, false);
                screen = "sale";
                render();
                toast("Listo. Ya puedes empezar a vender.");
            } catch (Exception e) { showError(e); }
        });
        button(card, "Ya tengo cuenta", GHOST, () -> {
            screen = "login";
            render();
        });
        body.addView(text("Todo se guarda en este teléfono. Puedes hacer respaldos desde «Más».", 11, MUTED));
    }

    // ------------------------------------------------------------------
    // Utilidades de interfaz
    // ------------------------------------------------------------------

    public int dp(float value) {
        return (int) (getResources().getDisplayMetrics().density * value + 0.5f);
    }

    public GradientDrawable shape(int fill, int stroke, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    public LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        return layout;
    }

    public TextView text(String value, float size, int color) {
        TextView view = new TextView(this);
        view.setText(value == null ? "" : value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, dp(3), 0, dp(3));
        view.setTextIsSelectable(false);
        return view;
    }

    public TextView h1(String value) {
        TextView view = text(value, 25, BROWN);
        view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    public TextView h2(String value) {
        TextView view = text(value, 18, BROWN);
        view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    public TextView hint(String value) {
        return text(value, 13, MUTED);
    }

    public void title(String value, String subtitle) {
        body.addView(h1(value));
        if (subtitle != null && !subtitle.isEmpty()) body.addView(hint(subtitle));
        body.addView(space(4));
    }

    public View space(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(heightDp)));
        return view;
    }

    public void label(LinearLayout parent, String value) {
        TextView view = text(value.toUpperCase(Locale.ROOT), 11, MUTED);
        view.setTypeface(null, Typeface.BOLD);
        view.setLetterSpacing(0.08f);
        view.setPadding(0, dp(16), 0, dp(6));
        parent.addView(view);
    }

    public LinearLayout card(LinearLayout parent) {
        LinearLayout card = column();
        card.setPadding(dp(15), dp(13), dp(15), dp(13));
        card.setBackground(shape(WHITE, BORDER, 16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(10);
        parent.addView(card, params);
        return card;
    }

    public Button button(LinearLayout parent, String value, int kind, Runnable action) {
        Button button = makeButton(value, kind);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(10);
        parent.addView(button, params);
        button.setOnClickListener(v -> safe(action));
        return button;
    }

    public Button inlineButton(LinearLayout parent, String value, int kind, int weight, Runnable action) {
        Button button = makeButton(value, kind);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, weight);
        params.setMargins(dp(3), dp(4), dp(3), dp(4));
        parent.addView(button, params);
        button.setOnClickListener(v -> safe(action));
        return button;
    }

    public Button makeButton(String value, int kind) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(kind == GHOST ? 12 : 15);
        button.setTypeface(null, Typeface.BOLD);
        button.setMinHeight(dp(kind == GHOST ? 34 : 50));
        button.setMinimumHeight(0);
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        if (kind == PRIMARY) {
            button.setTextColor(WHITE);
            button.setBackground(shape(ORANGE, 0, 12));
        } else if (kind == SUCCESS) {
            button.setTextColor(WHITE);
            button.setBackground(shape(GREEN, 0, 12));
        } else if (kind == DANGER) {
            button.setTextColor(RED);
            button.setBackground(shape(WHITE, RED, 12));
        } else if (kind == GHOST) {
            button.setTextColor(MUTED);
            button.setBackground(shape(CREAM, 0, 10));
        } else {
            button.setTextColor(BROWN);
            button.setBackground(shape(WHITE, BORDER, 12));
        }
        return button;
    }

    public Button chip(LinearLayout row, String value, boolean selected, Runnable action) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        button.setTextColor(selected ? WHITE : BROWN);
        button.setBackground(shape(selected ? ORANGE : WHITE, selected ? 0 : BORDER, 18));
        button.setMinHeight(dp(36));
        button.setMinimumHeight(0);
        button.setPadding(dp(14), dp(6), dp(14), dp(6));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(button, params);
        button.setOnClickListener(v -> safe(action));
        return button;
    }

    /** Devuelve el contenedor de chips asociado a una barra horizontal. */
    public LinearLayout chips(LinearLayout parent) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = row();
        scroll.addView(row);
        parent.addView(scroll);
        return row;
    }

    public GridLayout grid(LinearLayout parent, int columns) {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(columns);
        grid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(6);
        parent.addView(grid, params);
        return grid;
    }

    public void gridAdd(GridLayout grid, View view, int index) {
        int columns = grid.getColumnCount();
        int row = index / columns;
        int col = index % columns;
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(row), GridLayout.spec(col, 1f));
        params.width = 0;
        params.height = GridLayout.LayoutParams.WRAP_CONTENT;
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        grid.addView(view, params);
    }

    public EditText input(LinearLayout parent, String hintText, String value, int inputType) {
        EditText input = bareInput(hintText, value, inputType);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        parent.addView(input, params);
        return input;
    }

    public EditText bareInput(String hintText, String value, int inputType) {
        EditText input = new EditText(this);
        input.setHint(hintText);
        input.setText(value == null ? "" : value);
        input.setTextSize(16);
        input.setTextColor(BROWN);
        input.setHintTextColor(MUTED);
        input.setInputType(inputType);
        input.setPadding(dp(13), dp(10), dp(13), dp(10));
        input.setBackground(shape(WHITE, BORDER, 10));
        input.setMinHeight(dp(48));
        return input;
    }

    public Spinner spinner(LinearLayout parent, String[] options, int selected) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        if (selected >= 0 && selected < options.length) spinner.setSelection(selected);
        spinner.setBackground(shape(WHITE, BORDER, 10));
        spinner.setPadding(dp(8), 0, dp(8), 0);
        spinner.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        parent.addView(spinner, params);
        return spinner;
    }

    public void field(LinearLayout parent, String label, View view) {
        TextView text = text(label, 13, BROWN);
        text.setTypeface(null, Typeface.BOLD);
        text.setPadding(0, dp(10), 0, 0);
        parent.addView(text);
        parent.addView(view);
    }

    public TextView badge(String value, int color) {
        TextView view = text(value, 11, color);
        view.setTypeface(null, Typeface.BOLD);
        view.setPadding(dp(9), dp(3), dp(9), dp(3));
        view.setBackground(shape(color == GREEN ? SOFT_GREEN : color == RED ? SOFT_RED : SOFT_ORANGE, 0, 10));
        return view;
    }

    public void metric(LinearLayout parent, String name, String value, String detail) {
        LinearLayout card = column();
        card.setPadding(dp(14), dp(11), dp(14), dp(11));
        card.setBackground(shape(WHITE, BORDER, 14));
        card.addView(text(name, 12, MUTED));
        TextView number = text(value, 20, BROWN);
        number.setTypeface(null, Typeface.BOLD);
        card.addView(number);
        if (detail != null && !detail.isEmpty()) card.addView(text(detail, 11, MUTED));
        LinearLayout.LayoutParams params;
        if (parent.getOrientation() == LinearLayout.HORIZONTAL) {
            params = new LinearLayout.LayoutParams(0, -2, 1);
        } else {
            params = new LinearLayout.LayoutParams(-1, -2);
        }
        params.setMargins(dp(4), dp(6), dp(4), dp(6));
        parent.addView(card, params);
    }

    public void divider(LinearLayout parent) {
        View view = new View(this);
        view.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(1));
        params.topMargin = dp(8);
        params.bottomMargin = dp(4);
        parent.addView(view, params);
    }

    public void safe(Runnable action) {
        try { action.run(); } catch (Exception e) { showError(e); }
    }

    public void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    public void showError(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = "No se pudo completar la operación. Los cambios no confirmados no se guardaron.";
        }
        info("Revisa los datos", message);
    }

    public void showError(String message) {
        info("Revisa los datos", message);
    }

    public void info(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton("Entendido", null).show();
    }

    public void confirm(String title, String message, Runnable onYes) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setNegativeButton("No", null)
                .setPositiveButton("Sí", (dialog, which) -> safe(onYes)).show();
    }

    public void promptText(String title, String hintText, String initial, TextAction action) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(4), dp(20), 0);
        EditText input = input(box, hintText, initial, InputType.TYPE_CLASS_TEXT);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setNegativeButton("Cancelar", null).setPositiveButton("Guardar", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString();
            dialog.dismiss();
            safe(() -> action.run(value));
        }));
        dialog.show();
        input.requestFocus();
    }

    /** Pide un PIN o clave sin mostrarlo en pantalla. */
    public void promptPin(String title, String hintText, TextAction action) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(4), dp(20), 0);
        EditText input = input(box, hintText, "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setNegativeButton("Cancelar", null).setPositiveButton("Aceptar", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (value.isEmpty()) {
                showError("Escribe la clave.");
                return;
            }
            dialog.dismiss();
            safe(() -> action.run(value));
        }));
        dialog.show();
        input.requestFocus();
    }

    public void promptMoney(String title, long initialCents, MoneyAction action) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(4), dp(20), 0);
        EditText input = input(box, "Importe en pesos, por ejemplo 85.50",
                initialCents == 0 ? "" : Money.plain(initialCents), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setNegativeButton("Cancelar", null).setPositiveButton("Aceptar", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                long cents = Money.parse(input.getText().toString());
                dialog.dismiss();
                safe(() -> action.run(cents));
            } catch (Exception e) { showError(e); }
        }));
        dialog.show();
        input.requestFocus();
    }

    public void promptNumber(String title, String hintText, double initial, NumberAction action) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(4), dp(20), 0);
        EditText input = input(box, hintText, initial == 0 ? "" : String.valueOf(initial),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setNegativeButton("Cancelar", null).setPositiveButton("Aceptar", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String raw = input.getText().toString().trim();
                if (raw.isEmpty()) throw new IllegalArgumentException("Escribe una cantidad.");
                double value = Double.parseDouble(raw);
                if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Escribe una cantidad válida.");
                dialog.dismiss();
                safe(() -> action.run(value));
            } catch (NumberFormatException e) { showError("Escribe una cantidad válida, por ejemplo 2.5."); }
        }));
        dialog.show();
        input.requestFocus();
    }

    public void choose(String title, String[] options, PickAction action) {
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(options, (dialog, which) -> safe(() -> action.run(which)))
                .setNegativeButton("Cancelar", null).show();
    }

    public void hideKeyboard(View view) {
        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null && view != null) manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    public void afterText(EditText input, Runnable action) {
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { safe(action); }
        });
    }

    public void setChangeLabel(TextView view) { changeLabel = view; }
    public TextView getChangeLabel() { return changeLabel; }

    public String orderKind() {
        LonchiDb.Row order = db.order(orderId);
        return order == null ? "" : order.s("kind");
    }

    public String money(long cents) { return Money.fmt(cents); }

    // ------------------------------------------------------------------
    // Tickets, archivos y respaldos
    // ------------------------------------------------------------------

    public File writeTextFile(String folder, String name, String content) {
        try {
            File dir = new File(getFilesDir(), folder);
            if (!dir.exists()) dir.mkdirs();
            File file = new File(dir, name);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(content.getBytes(StandardCharsets.UTF_8));
            }
            return file;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo guardar el archivo.", e);
        }
    }

    public void shareText(String text) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(intent, "Compartir"));
    }

    public void shareFile(File file, String mime, String title) {
        try {
            Uri uri = saveToDownloads(file, mime);
            if (uri == null) {
                toast("El archivo quedó guardado en " + file.getAbsolutePath());
                return;
            }
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(mime);
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, title));
        } catch (Exception e) {
            showError("No se pudo compartir el archivo.");
        }
    }

    /** Copia el archivo a Descargas/LONCHI y devuelve un enlace seguro para compartirlo. */
    private Uri saveToDownloads(File file, String mime) throws Exception {
        if (android.os.Build.VERSION.SDK_INT < 29) return null;
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, file.getName());
        values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                android.os.Environment.DIRECTORY_DOWNLOADS + "/LONCHI");
        Uri uri = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) return null;
        try (java.io.InputStream in = new java.io.FileInputStream(file);
             java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) return null;
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
        return uri;
    }

    public void showReceipt(String title, String text) {
        LinearLayout box = column();
        box.setPadding(dp(18), dp(4), dp(18), 0);
        if (hasLogo()) {
            ImageView logo = logoView(dp(72));
            LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(-2, dp(72));
            logoParams.gravity = Gravity.CENTER_HORIZONTAL;
            logoParams.bottomMargin = dp(6);
            box.addView(logo, logoParams);
        }
        TextView view = text(text, 12, BROWN);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, dp(300)));

        final AlertDialog[] dialogHolder = new AlertDialog[1];
        LinearLayout actions = row();
        if (printerConfigured()) {
            inlineButton(actions, "🖨 Imprimir", PRIMARY, 1, () -> {
                printText(text, title);
                if (dialogHolder[0] != null) dialogHolder[0].dismiss();
            });
        }
        inlineButton(actions, "Guardar", OUTLINE, 1, () -> {
            File file = writeTextFile("tickets", title.replaceAll("[^A-Za-z0-9_-]", "-") + "-" +
                    stamp() + ".txt", text);
            toast("Guardado en " + file.getName());
            if (dialogHolder[0] != null) dialogHolder[0].dismiss();
        });
        inlineButton(actions, "Compartir", OUTLINE, 1, () -> {
            File file = writeTextFile("tickets", title.replaceAll("[^A-Za-z0-9_-]", "-") + "-" +
                    stamp() + ".txt", text);
            shareFile(file, "text/plain", "Compartir ticket");
            if (dialogHolder[0] != null) dialogHolder[0].dismiss();
        });
        box.addView(actions);

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setNegativeButton("Cerrar", null).create();
        dialogHolder[0] = dialog;
        dialog.show();
    }

    // ------------------------------------------------------------------
    // Logo del negocio
    // ------------------------------------------------------------------

    public File logoFile() {
        return new File(getFilesDir(), "logo.png");
    }

    /** Hay un logo propio configurado por el cliente (si no, se usa el de LONCHI). */
    public boolean hasCustomLogo() {
        return logoFile().isFile();
    }

    public boolean hasLogo() {
        // Siempre hay un logo: el del cliente o, por defecto, el de LONCHI.
        return true;
    }

    public Bitmap logoBitmap() {
        if (hasCustomLogo()) {
            try {
                Bitmap custom = BitmapFactory.decodeFile(logoFile().getAbsolutePath());
                if (custom != null) return custom;
            } catch (Exception ignored) {
                // Si el logo del cliente está dañado, se usa el de LONCHI.
            }
        }
        try {
            return BitmapFactory.decodeResource(getResources(), R.drawable.logo_lonchi);
        } catch (Exception e) {
            return null;
        }
    }

    public ImageView logoView(int height) {
        ImageView view = new ImageView(this);
        view.setAdjustViewBounds(true);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Bitmap bitmap = logoBitmap();
        if (bitmap != null) view.setImageBitmap(bitmap);
        return view;
    }

    public void pickLogo() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        startActivityForResult(intent, REQ_LOGO);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_LOGO || result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            saveLogo(data.getData());
            toast("Logo guardado. Se imprimirá en tus tickets.");
            render();
        } catch (Exception e) {
            showError("No se pudo usar esa imagen. Prueba con otra foto o un PNG.");
        }
    }

    private void saveLogo(Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalArgumentException("La imagen está dañada.");
        }
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= 720) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap source;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            source = BitmapFactory.decodeStream(in, null, options);
        }
        if (source == null) throw new IllegalArgumentException("No se pudo leer la imagen.");

        float scale = Math.min(1f, 720f / source.getWidth());
        int width = Math.max(1, Math.round(source.getWidth() * scale));
        int height = Math.max(1, Math.round(source.getHeight() * scale));
        Bitmap flat = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(flat);
        canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(source, null, new android.graphics.Rect(0, 0, width, height), new Paint(Paint.FILTER_BITMAP_FLAG));
        if (source != flat) source.recycle();
        try (FileOutputStream out = new FileOutputStream(logoFile())) {
            flat.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        flat.recycle();
    }

    public void removeLogo() {
        File file = logoFile();
        if (file.exists()) file.delete();
        toast("Se quitó el logo propio; se usará el logo de LONCHI.");
        render();
    }

    // ------------------------------------------------------------------
    // Impresora Bluetooth
    // ------------------------------------------------------------------

    public boolean printerConfigured() {
        return !db.setting("printer_bt_mac", "").isEmpty()
                && !"0".equals(db.setting("printer_bt_enabled", "1"));
    }

    public String printerName() {
        String name = db.setting("printer_bt_name", "");
        return name.isEmpty() ? "impresora Bluetooth" : name;
    }

    public boolean hasBluetoothPermission() {
        return BtPrinter.permitted(this);
    }

    public void requestBluetoothPermission() {
        BtPrinter.requestPermission(this, REQ_BLUETOOTH);
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != REQ_BLUETOOTH) return;
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        toast(granted ? "Bluetooth autorizado." : "Sin permiso de Bluetooth no se puede imprimir.");
        render();
    }

    public void printText(String text, String label) {
        if (!printerConfigured()) {
            info("Sin impresora", "Configura una impresora Bluetooth en «Más → Impresora Bluetooth».");
            return;
        }
        if (!hasBluetoothPermission()) {
            toast("Autoriza el acceso a Bluetooth para imprimir.");
            requestBluetoothPermission();
            return;
        }
        toast("Enviando a " + printerName() + "…");
        BtPrinter.print(this, db, text, hasLogo() ? logoBitmap() : null, new BtPrinter.Callback() {
            @Override public void done() {
                toast(label + " enviado a la impresora.");
            }

            @Override public void fail(String message) {
                info("No se pudo imprimir", message);
            }
        });
    }

    public void printTest() {
        StringBuilder sample = new StringBuilder();
        sample.append("LONCHI\n");
        sample.append("Prueba de impresión\n");
        sample.append("------------------------\n");
        sample.append("Si lees este texto,\n");
        sample.append("la impresora ya funciona.\n");
        sample.append("Acentos: á é í ó ú ñ\n");
        sample.append("------------------------\n\n\n");
        printText(sample.toString(), "Prueba");
    }

    public String stamp() {
        return new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
    }

    public String dateText(String sqlDate) {
        if (sqlDate == null || sqlDate.length() < 16) return sqlDate == null ? "" : sqlDate;
        return sqlDate.substring(0, 16);
    }
}
