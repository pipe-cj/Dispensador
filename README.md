# Nutri Paws v2 — App Android del dispensador de comida

Proyecto de Aplicaciones Móviles IoT (TI3042), INACAP.
Equipo: Felipe Carvajal (Pipe), Tomás, Jorge y Luis.

La app controla el dispensador (ESP32 + servo SG90) por WiFi (Firebase) o por Bluetooth.
Varias cuentas pueden compartir un mismo dispensador, y una cuenta puede tener varios.

## Antes de abrir el proyecto

1. Copien `google-services.json` de la app v1 a la carpeta `app/`.
   Es el mismo proyecto de Firebase y el mismo paquete (`com.example.dispensador`).
   Este zip **no** lo trae, a propósito.
2. Abran la carpeta en Android Studio (la misma versión con la que compila la v1).
   Usa AGP 9.4.1, Gradle 9.6.0, compileSdk 37 y minSdk 26 (Android 8.0 o más).
3. Sincronicen Gradle y ejecuten en un teléfono real (el emulador no tiene Bluetooth).

## Firebase (lo hace quien administra el proyecto, una sola vez)

1. **Reglas:** en Realtime Database → Reglas, peguen `firebase/database.rules.json` (v3) y publiquen.
   Reemplazan a las v2: ahora un dispensador tiene *miembros* en vez de un solo dueño.
2. **PIN de cada dispensador:** en la consola creen a mano `claves/DISP-01/pin` con 6 números (ej. `482915`).
   Impriman el código y el PIN en una etiqueta pegada al dispensador.
   La app nunca lee ese nodo: las reglas comparan el PIN que escribe el usuario.
3. **Cuenta del ESP32:** en Authentication → Users → Add user, creen un correo y clave solo para el
   dispensador (ej. `disp01@example.com`). Copien su *User UID* y en la base creen
   `dispositivos/<ese UID>/dispensadorId = "DISP-01"`. Sin eso, las reglas no dejan escribir al ESP32.
4. En Authentication, dejen activo el acceso con correo y contraseña.

## Primer uso (lo que verán en el teléfono)

1. **Crear cuenta:** nombre, nombre de la mascota, correo y contraseña.
2. **Enlazar dispensador:** código (DISP-01) y PIN de la etiqueta.
   La segunda persona usa el mismo código y PIN y ve lo mismo.
3. **WiFi del dispensador** (solo si está sin conexión): eligen el ESP32 vinculado por Bluetooth
   y escriben la red de 2,4 GHz. Antes deben vincularlo en *Ajustes de Android → Bluetooth* (DISP-01).
4. **Inicio:** botón Dispensar con porción corta, media o larga. La app elige sola el camino:
   Bluetooth si está conectado a ese dispensador; si no, WiFi.

## Firmware del ESP32 (`esp32_nutripaws/`)

1. Arduino IDE: placa **esp32** de Espressif; bibliotecas **ESP32Servo** y **ArduinoJson** (v7).
2. Herramientas → Placa *ESP32 Dev Module*; Partition Scheme *Huge APP*.
3. Copien `config.example.h` como `config.h` (en la misma carpeta) y complétenlo: API key y URL de la base (de `google-services.json`), correo y clave de la
   cuenta del dispensador, y el código `DISP-01`. `config.h` y `app/google-services.json` están en `.gitignore`: cada uno los guarda en su PC y no se suben.
4. Carguen y abran el Monitor Serie a 115200. Deben ver `Sesion iniciada` y luego `Horarios cargados`.

**Códigos que no hay que confundir:**
- *Vincular por Bluetooth* no lleva PIN: el ESP32 acepta solo. Si Android muestra un número, es para
  comparar y basta con tocar Vincular. Si un teléfono antiguo pidiera PIN, es `1234`.
- *Código y PIN de la app* (DISP-01 + 6 números): el código está en `config.h`; el PIN lo inventa quien
  administra y lo escribe en `claves/DISP-01/pin`. El ESP32 no lo genera ni lo conoce.

## Avisos de raciones programadas

Cada vez que el dispensador entrega una ración **por horario**, el teléfono muestra
"Comida servida a (mascota) · Ración programada de las 08:00 · porción Medio". Al tocarlo se abre el Historial.

- **Gratis:** no usa Cloud Functions ni push desde un servidor (el plan Spark no los tiene). El ESP32 ya anota
  cada ración en `historial` con `origen = "horario"`; un servicio de la app (`aviso/ServicioAvisos.kt`)
  escucha las últimas raciones de cada dispensador enlazado y lanza la notificación desde el mismo teléfono.
  No hubo que cambiar el firmware ni las reglas.
- **Con la app cerrada:** el servicio sigue corriendo y deja un aviso fijo y silencioso, "Nutri Paws está atento".
  Android lo exige. Se vuelve a encender solo al reiniciar el teléfono.
- **Permiso:** Android 13 o más nuevo pregunta una vez si se permiten notificaciones. Se puede encender o apagar en
  Ajustes → *Avisos de raciones programadas*.
- **Límites:** si se fuerza el cierre de la app, o el teléfono tiene un ahorro de batería muy agresivo (Xiaomi,
  Huawei, Oppo), Android puede cortar el servicio. En esos teléfonos conviene poner Nutri Paws como
  "Sin restricciones" en Ajustes del teléfono → Batería. Si el ESP32 estaba sin internet, el aviso llega cuando se reconecta.
  No se avisa de raciones de hace más de 30 minutos (por ejemplo, tras tener el teléfono apagado).

**Cómo probarlo:** creen un horario para dentro de 2 minutos en la pestaña Horarios, cierren la app y esperen.

## Pruebas automáticas

En Android Studio: clic derecho en `app/src/test` → *Run tests*, o `./gradlew test`.
Son 45 pruebas de la lógica (validaciones, días y horarios, comandos Bluetooth, rutas de Firebase,
próxima comida, historial, perfil, estado y avisos de raciones). Pasaron 45 de 45 fuera de Android Studio.

## Estructura

```
app/src/main/java/com/example/dispensador/
  logica/      Kotlin puro, con pruebas (no depende de Android)
  data/        Repo (Firebase Auth y Database), EstadoApp (datos en vivo), Prefs
  bluetooth/   Conexión SPP con el ESP32 y permisos
  aviso/       Avisos de raciones programadas: servicio en primer plano y arranque al reiniciar
  ui/          Splash, auth/, setup/ (enlazar, WiFi), inicio/, horarios/, historial/, ajustes/
app/src/main/res/  Tema, colores, íconos y pantallas XML
firebase/database.rules.json  Reglas v3
```

## Quién hizo qué

| Integrante | Parte |
|---|---|
| Pipe | Firmware ESP32, maqueta 3D, cuenta del dispositivo, integración (MainActivity, EstadoApp, app de inicio, Mis dispensadores, Enlazar junto con Tomás), README |
| Tomás | Splash, Login, Registro, recuperar contraseña, Validaciones, reglas de Firebase v3, perfil y cambio de contraseña, documento ISO/IEC 27400 |
| Jorge | Sistema de diseño (tema, colores, íconos), Figma, Inicio, porciones, próxima comida, bordes de pantalla |
| Luis | Horarios, Historial, Bluetooth, pantalla de WiFi, Ajustes, preferencias locales |

## Cosas que hay que revisar el lunes

- El orden de los días en `horarios/dias`: app y firmware usan lunes primero (`DiasSemana.LUNES_PRIMERO`).
- "En línea": el ESP32 avisa cada 30 s (`estado/ultimaConexion`); la app lo muestra en línea si el
  último aviso tiene menos de 90 s.
- El firmware no se pudo compilar fuera de Arduino IDE: si da un error al verificar, revisen la línea indicada.
- Los comandos Bluetooth terminan en salto de línea (`\n`).
