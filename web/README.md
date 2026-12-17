# Nutri Paws web (para iPhone)

Versión web de la app del dispensador, pensada para usarla en iPhone y iPad desde Safari
y dejarla como un ícono en la pantalla de inicio. Hace lo mismo que la app Android por WiFi:

- iniciar sesión y crear cuenta (las mismas cuentas de la app Android),
- enlazar un dispensador con su código y PIN,
- Inicio: estado en línea, dispensar ahora (corta, media, larga), próxima comida y última ración,
- horarios: crear, editar, activar/desactivar y borrar,
- historial agrupado por día,
- ajustes: nombre, mascota, mis dispensadores, personas con acceso, cambiar contraseña.

Usa las mismas rutas de Firebase y las mismas reglas (`firebase/database.rules.json`).
No cambia el firmware del ESP32 ni la app Android.

**Lo que no puede hacer:** el iPhone no tiene Bluetooth clásico, así que la configuración
del WiFi del dispensador sigue haciéndose con la app Android. Una vez que el dispensador
está en WiFi, todo lo demás funciona desde el iPhone.

## Verla sin Firebase (modo de prueba)

Abre `index.html?demo` desde cualquier servidor local, por ejemplo:

```
cd web
python3 -m http.server 8000
```

y entra a `http://localhost:8000/?demo`. Usa datos de mentira (Michi y Pelusa); el PIN de prueba es `123456`.

## Paso 1: crear `firebase-config.js`

1. Copia `firebase-config.example.js` como `firebase-config.js` en esta carpeta.
2. Completa `apiKey` y `databaseURL` con los mismos valores de `esp32_nutripaws/config.h`
   (`FIREBASE_API_KEY` y `FIREBASE_DB_URL`). `projectId` es lo que va antes de
   `-default-rtdb`, y `authDomain` es ese mismo id + `.firebaseapp.com`.

`firebase-config.js` está en `.gitignore`, igual que `config.h` y `google-services.json`,
porque este repositorio es público.

## Paso 2: publicarla gratis en Firebase Hosting

Desde tu PC, en la carpeta raíz del repositorio (necesitas Node.js):

```
npx firebase-tools login
npx firebase-tools deploy --only hosting --project TU-PROYECTO
```

Queda en `https://TU-PROYECTO.web.app`. El `firebase.json` de la raíz ya publica la carpeta `web/`.
`--only hosting` no toca las reglas de la base de datos.

GitHub Pages no sirve aquí: publica lo que está en el repositorio, y `firebase-config.js` no se sube.

## Paso 3: agregarla al iPhone

1. Abre el link en **Safari**.
2. Toca **Compartir** y luego **Agregar a inicio**.
3. Abre Nutri Paws desde el ícono e inicia sesión (el ícono guarda su propia sesión, aparte de Safari).

## Pruebas

```
node --test web/tests/*.test.mjs
```
