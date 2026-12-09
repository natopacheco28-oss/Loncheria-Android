# LONCHI · Lonchería para Android

Administrador de loncherías y puntos de venta **offline-first** para Android. Es la versión móvil de LONCHI de escritorio: misma lógica de negocio, mismos datos y mismo estilo visual, pero pensada para usarse en una tablet o teléfono en el mostrador.

- **Sin internet, sin nube y sin cuentas externas.** Todo vive en el teléfono.
- **Dinero en centavos.** Los importes se guardan como enteros (MXN) y nunca con decimales flotantes.
- **Interfaz 100 % en español**, con botones grandes y pantallas programáticas (sin XML de layouts).
- **Sin backdoors.** No existe usuario maestro, contraseña oculta ni acceso remoto. Cada empleado entra con su propio usuario y PIN.

## Funciones

| Sección | Qué hace |
| --- | --- |
| **Vender** | Mostrador, para llevar, a domicilio y mesas. Carrito con cantidades, notas, agregar/quitar platillos y total en vivo. |
| **Cobro** | Efectivo con cambio calculado, tarjeta, transferencia, fiado y pago mixto (efectivo + tarjeta). Propina libre, 10 % o 15 %. |
| **Mesas** | Abrir, mover, unir y separar cuentas. Estado libre/ocupada/por cobrar. |
| **Cocina** | Comandas pendientes y en preparación; estados Pendiente → Preparando → Lista → Entregada. |
| **Caja** | Fondo inicial, entradas y salidas de efectivo, corte con efectivo contado, diferencia y resumen por forma de pago. |
| **Ventas del día** | Historial de cuentas cobradas, tickets, propinas y totales por método. |
| **Platillos y menú** | Altas, cambios, bajas, agotados, paquetes/combos y precios especiales del menú de hoy. |
| **Inventario** | Insumos con unidad, costo, mínimo y movimientos (entrada, salida, ajuste). Recetas por platillo con descuento automático al vender. |
| **Gastos** | Registro por categoría y total del día. |
| **Reportes** | Ventas, cobrado, propinas, gastos, utilidad aproximada, formas de pago, platillos más vendidos, ventas por día y fiado. Exportación CSV. |
| **Fiado** | Clientes, cargos, abonos y saldo pendiente. Nunca permite abonar más de lo que se debe. |
| **Empleados** | Roles Dueño / Cajero / Cocina, permisos por sección, PIN de 4 a 6 dígitos y baja lógica. |
| **Configuraciones** | Nombre, dirección y teléfono del negocio, pie de ticket, ancho de impresora, propina sugerida e inventario automático. |
| **Respaldos** | Copia comprimida de la base de datos, restauración verificada y copia de seguridad previa a restaurar. |

## Acceso y roles

- **Dueño:** todo.
- **Cajero:** vender, mesas, cocina, pedidos, caja, fiado, gastos y reportes.
- **Cocina:** solo comandas.

El PIN se guarda con **PBKDF2-HMAC-SHA256, 120 000 iteraciones y sal aleatoria**. Nunca se guarda el PIN en claro.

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
├── PosScreens.java       Vender, cuenta, cobro, mesas y cocina
├── AdminScreens.java     Caja, menú, inventario, reportes, personal y respaldos
├── LonchiDb.java         Esquema SQLite, semillas y consultas
├── Services.java         Reglas de negocio y transacciones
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
- Mesas, cuentas, partidas, pagos, movimientos de caja, gastos y fiado.
- Insumos, recetas y movimientos de inventario.

Los importes se almacenan en **centavos** (`8500` = $85.00). Las fechas usan hora local del dispositivo.

## Privacidad

LONCHI no solicita permisos de internet ni de contactos. Los respaldos solo salen del teléfono cuando el usuario decide compartirlos. No hay telemetría, cuentas ni servidores.
