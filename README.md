# LONCHI · Lonchería para Android

Administrador de loncherías y puntos de venta **offline-first** para Android. Es la versión móvil de LONCHI de escritorio: misma lógica de negocio, mismos datos y mismo estilo visual, pero pensada para usarse en una tablet o teléfono en el mostrador.

- **Sin internet y sin nube.** Todo vive en el teléfono; la única red que usa es el Bluetooth de la impresora, si configuras una.
- **Dinero en centavos.** Los importes se guardan como enteros (MXN) y nunca con decimales flotantes.
- **Interfaz 100 % en español**, con botones grandes y pantallas programáticas (sin XML de layouts).
- **Copia de datos atada al equipo.** Si abres los datos en otro teléfono, la app pide la cuenta maestra antes de entrar.

Versión actual: **1.2.0** (`Lonchi Móvil V1.2.0`).

## Funciones

| Sección | Qué hace |
| --- | --- |
| **Vender** | Mostrador, para llevar, a domicilio y mesas. Carrito con cantidades, notas, agregar/quitar platillos y total en vivo. Al tocar un platillo con **presentaciones** (p. ej. «Coca-Cola 1 L») se elige cuál; si el platillo **pide guiso** se abre un buscador para marcar uno o varios (Asada, Pastor, Chicharrón…). En el mismo diálogo se elige cuántas unidades se agregan. |
| **Cobro** | Efectivo con cambio calculado, tarjeta, transferencia, fiado y pago mixto (efectivo + tarjeta). Propina libre, 10 % o 15 %. En tarjeta y transferencia el **folio de la operación** es opcional y sale impreso en el ticket. |
| **Mesas** | Abrir, mover, unir y separar cuentas. Estado libre/ocupada/por cobrar. |
| **Guisos** | Catálogo de guisos con precio extra (o sin costo), activar/pausar/borrar, y marcado de los platillos que piden guiso (tacos, tortas, panuchos, salbutes…). Se administran desde la pestaña **Guisos**. |
| **Caja** | Fondo inicial, entradas y salidas de efectivo, corte con efectivo contado, diferencia y resumen por forma de pago. |
| **Ventas del día** | Historial de cuentas cobradas, tickets, propinas y totales por método. |
| **Platillos y menú** | Altas, cambios, bajas, agotados, paquetes/combos, presentaciones con precio propio y precios especiales del menú de hoy. |
| **Inventario** | Insumos con unidad, costo, mínimo y movimientos (entrada, salida, ajuste). Recetas por platillo con descuento automático al vender. |
| **Gastos** | Registro por categoría y total del día. |
| **Reportes** | Ventas, cobrado, propinas, gastos, utilidad aproximada, formas de pago, platillos más vendidos, ventas por día y fiado. Exportación CSV. |
| **Fiado** | Clientes, cargos, abonos y saldo pendiente. Nunca permite abonar más de lo que se debe. |
| **Empleados** | Roles Dueño / Cajero / Cocina, permisos por sección, PIN de 4 a 6 dígitos y baja lógica. |
| **Configuración** | Un solo lugar con pestañas: **General** (datos del negocio, propina, inventario), **Impresora** (vinculación Bluetooth, ancho del papel, logo), **Respaldos** y **Cuentas del software** (protegida con la clave maestra). |
| **Cuentas del software** | En Configuración → Cuentas del software (pide la clave maestra). El vendedor del software puede crear usuarios y contraseñas para cada cliente que compra la app; cada cuenta puede entrar y desbloquear la app si cambia de equipo. Se pueden revocar o borrar. La cuenta predeterminada siempre funciona. |
| **Logo del ticket** | Por defecto se imprime el logotipo de LONCHI. Si el cliente elige un logo propio en Configuración → Impresora, se usa ese; al quitarlo, vuelve el de LONCHI. |
| **Respaldos** | Copia comprimida de la base de datos, restauración verificada y copia de seguridad previa a restaurar. |

## Acceso y seguridad

- **Recordar usuarios:** la pantalla de entrada guarda en este teléfono los últimos usuarios y puede mantener la sesión abierta si lo activas («Mantener la sesión abierta»). También puedes entrar con un toque desde los accesos recientes.
- **Cuenta maestra:** existe una cuenta de recuperación del software que no aparece en la lista de empleados ni en los reportes. La clave se pide para dos cosas: desbloquear la app si los datos se abren en otro equipo y autorizar los cambios en **Configuración → Cuentas del software** (crear, revocar o borrar cuentas de clientes, o cambiar el usuario predeterminado).
- **Cambio de equipo:** la base de datos guarda la huella del teléfono. Si el archivo se abre en otro equipo, la app no arranca y exige la cuenta maestra.
- **PIN de empleados:** PBKDF2-HMAC-SHA256 con 120 000 iteraciones y sal aleatoria. Nunca se guarda el PIN en claro.
- **Empleados:** Dueño (todo), Cajero (vender, mesas, caja, fiado, gastos, reportes) y Cocina (solo el catálogo de guisos).

## Compilar

Requisitos:

- JDK 17
- Android SDK con plataforma 35 y build-tools 35
- Gradle 8.9 (incluido en el wrapper)

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

El APK queda en `app\build\outputs\apk\debug\app-debug.apk`.

Para una versión de producción se puede firmar con variables de entorno (`SIGNING_STORE_FILE`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`); el keystore nunca se sube al repositorio.

## Estructura

```
app/src/main/java/com/lonchi/movil/
├── MainActivity.java     Una sola actividad, tema y navegación
├── PosScreens.java       Vender, cuenta, cobro y mesas
├── AdminScreens.java     Caja, menú, guisos, inventario, reportes, personal y respaldos
├── LonchiDb.java         Esquema SQLite, semillas y consultas
├── Services.java         Reglas de negocio y transacciones
├── Master.java           Cuenta maestra y vínculo del equipo
├── BtPrinter.java        Impresora térmica Bluetooth (ESC/POS)
├── Money.java            Centavos ↔ pesos MXN
├── Sales.java            Totales, cambio y división de cuentas
├── Auth.java             PIN con PBKDF2 y usuarios
├── Models.java           Roles, permisos y catálogos
├── Receipt.java          Ticket, comanda y corte en texto
└── BackupService.java    Respaldos ZIP y restauración
```

## Datos

La base SQLite (`lonchi.db`) se crea en el primer arranque con:

- Configuración, empleados, platillos, paquetes y menú del día.
- Guisos, presentaciones (p. ej. tamaño o sabor de refresco) y las opciones elegidas en cada partida.
- Mesas, cuentas, partidas, pagos (con folio opcional para tarjeta/transferencia), movimientos de caja, gastos y fiado.
- Insumos, recetas y movimientos de inventario.

Los importes se almacenan en **centavos** (`8500` = $85.00). Las fechas usan hora local del dispositivo.

## Privacidad

LONCHI no solicita permiso de internet ni de contactos. El único permiso sensible es Bluetooth, usado únicamente para la impresora térmica que elijas. Los respaldos solo salen del teléfono cuando el usuario decide compartirlos. No hay telemetría, cuentas en la nube ni anuncios.
