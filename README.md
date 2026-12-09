# Mis Cuentas

App Android nativa (Kotlin + Jetpack Compose) para seguir las cuentas a pagar del mes.

## Funciones

- **Cuentas fijas** (nombre, día de vencimiento, monto estimado) que se generan solas cada mes.
  Si el mes es más corto que el día elegido (ej. día 31 en febrero) vence el último día.
- **Cuentas sueltas** de un solo mes.
- **Vista del mes**: días restantes, monto y estado de cada cuenta. Un toque en el círculo la marca
  como pagada (con "Deshacer"); tocando la tarjeta se edita el monto real, el día o se quita del mes.
- **Resaltado**: rojo = vencida, ámbar = vence en los próximos 3 días.
- **Totales**: a reservar en el mes (suma de todas, con el monto real si se corrigió) y lo que falta pagar.
- **Notificaciones locales** configurables: X días antes (1 a 15) y el día del vencimiento, a la hora
  elegida. Nunca se avisan cuentas pagadas. Desde la notificación se puede "Marcar pagada".
  Usa WorkManager (chequeo cada hora) y pide `POST_NOTIFICATIONS` en Android 13+. Si el teléfono estuvo
  apagado o en ahorro de batería, avisa al ponerse al día (hasta 3 días de atraso), una sola vez por aviso.
- **Widget** (Glance): total a reservar, lo que falta pagar y la lista con scroll de todas las cuentas
  impagas, agrupadas en Vencidas / Hoy / Mañana / Próximos 7 días / Resto del mes. El círculo de cada una
  la marca como pagada sin abrir la app. Se actualiza solo al cambiar algo en la app, cada hora
  (con el chequeo de vencimientos) y cada 2 horas por el sistema. Usa los colores del tema elegido.
- **Gastos por mes**: gráfico de barras de los últimos 12 meses (con el mes siguiente proyectado),
  filtrable por cuenta para ver cómo aumentó cada una, variación % mes a mes, promedio y mes más alto.
- **Temas** (Ajustes → Apariencia): colores del fondo de pantalla (Android 12+), Bosque, Océano, Menta,
  Lavanda, Frutilla, Atardecer, Miel y Grafito; modo Sistema / Claro / Oscuro y "Negro puro" para AMOLED.
- **Datos locales** con Room. **Exportar / importar CSV** (Ajustes → Datos).
- Interfaz en español y montos en formato argentino (`$ 12.345,67`).
- minSdk 26, targetSdk 35. Pensada para Samsung con Android 13+.

## Instalar la APK

Cada push a `main` compila con GitHub Actions y publica la APK en la release **"ultima"**
(Releases → Última versión → `MisCuentas-x.y.z.apk`). También queda como artifact de la corrida.
Crear un tag `v1.0` (o similar) genera una release versionada.

En el Samsung: abrir el `.apk` descargado y permitir "Instalar apps desconocidas" para el navegador o
Mis Archivos cuando lo pida.

### Firma

Para poder actualizar la app sin desinstalarla (y sin perder los datos) todas las APK tienen que estar
firmadas con la misma clave:

- Por defecto se usa `keystore/shared-debug.keystore` del repo (contraseña `android`). Funciona, pero
  cualquiera con acceso al repo puede firmar una APK que se instale encima. Para uso personal alcanza.
- Para usar una clave propia, crear estos *secrets* en el repo (Settings → Secrets and variables → Actions):
  `SIGNING_KEYSTORE_BASE64` (el `.jks` en base64), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`,
  `SIGNING_KEY_PASSWORD`. Ojo: al cambiar de clave hay que desinstalar la versión anterior una vez
  (exportá el CSV antes).

```bash
keytool -genkeypair -v -keystore mis-cuentas.jks -alias miscuentas -keyalg RSA -keysize 2048 -validity 10000
```

```bash
base64 -w0 mis-cuentas.jks
```

## Samsung: que las notificaciones lleguen a tiempo

One UI puede dormir las apps en segundo plano. En Ajustes → Aplicaciones → Mis Cuentas → Batería,
elegir **Sin restricciones**, y verificar que no esté en "Aplicaciones en suspensión"
(Cuidado del dispositivo → Batería → Límites de uso en segundo plano). La app tiene un acceso directo
en Ajustes.

## Formato CSV

Separado por `;` con BOM UTF-8 (abre directo en Excel en español). Ver `docs/plantilla-cuentas.csv`.

| columna | FIJA | MES |
|---|---|---|
| `tipo` | `FIJA` | `MES` |
| `nombre` | ✔ | ✔ |
| `dia_vencimiento` | 1–31 | |
| `monto` | estimado | monto del mes |
| `activa` | si/no | |
| `vencimiento` | | `dd/mm/aaaa` |
| `pagada`, `fecha_pago` | | si/no, `dd/mm/aaaa` |
| `monto_estimado` | | opcional |
| `fija` | | si/no (si es la instancia de una fija) |

Al importar se **combinan** los datos: las fijas se actualizan por nombre y las del mes por nombre + mes,
así que reimportar el mismo archivo no duplica. Las columnas se buscan por encabezado, por lo que un CSV
mínimo `nombre;dia;monto` ya sirve para precargar cuentas fijas. Los montos aceptan `$ 12.345,67`,
`12345,67`, `12345.67` o `12.345`.

## Desarrollo

```bash
./gradlew testDebugUnitTest assembleDebug
```

Los tests (JUnit + Robolectric) cubren montos, CSV, estados, la base Room, la generación mensual de
fijas, las notificaciones, el widget y flujos de la UI. Las capturas quedan en `app/build/screenshots`.

Estructura:

- `data/` Room (entidades, DAOs), repositorio y ajustes.
- `domain/` formato de montos, estados y CSV (Kotlin puro).
- `notify/` WorkManager, notificaciones y acción "Marcar pagada".
- `widget/` widget Glance.
- `ui/` pantallas Compose.
