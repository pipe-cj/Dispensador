// =====================================================================
//  Nutri Paws v2 - Configuracion del dispensador
//  Cambia SOLO este archivo antes de cargar el codigo al ESP32.
//  Autor: Pipe (firmware). Proyecto TI3042 Aplicaciones Moviles IoT.
// =====================================================================
#pragma once

// ---------------------------------------------------------------------
// 1) Identidad del dispensador
// ---------------------------------------------------------------------
// Codigo que la app pide al enlazar. Tambien es el nombre Bluetooth
// que veras en el telefono. Formato: DISP- y de 1 a 4 numeros.
#define DISPENSADOR_ID      "DISP-01"
#define NOMBRE_BLUETOOTH    DISPENSADOR_ID

// ---------------------------------------------------------------------
// 2) Firebase (copialo de app/google-services.json, NO lo subas a GitHub)
// ---------------------------------------------------------------------
// "current_key" dentro de "api_key" en google-services.json.
#define FIREBASE_API_KEY    "TU-API-KEY"
// "firebase_url" dentro de "project_info". Sin "/" al final. Ejemplos:
//   https://mi-proyecto-default-rtdb.firebaseio.com
//   https://mi-proyecto-default-rtdb.southamerica-east1.firebasedatabase.app
#define FIREBASE_DB_URL     "https://TU-PROYECTO-default-rtdb.firebaseio.com"

// Cuenta del dispensador en Firebase Authentication (correo y clave).
// La creas tu en la consola: Authentication > Users > Add user.
// No es la cuenta de ninguna persona; es la "cuenta" del aparato.
#define DISPOSITIVO_CORREO  "dispensador@ejemplo.com"
#define DISPOSITIVO_CLAVE   "CAMBIA-ESTA-CLAVE"

// ---------------------------------------------------------------------
// 3) WiFi inicial (opcional)
// ---------------------------------------------------------------------
// Puedes dejarlo vacio: la red se manda desde la app (Ajustes > WiFi
// del dispensador) y queda guardada en el ESP32 aunque se apague.
// Si escribes una red aqui, se usa solo mientras no haya una guardada.
#define WIFI_RED_INICIAL    ""
#define WIFI_CLAVE_INICIAL  ""

// ---------------------------------------------------------------------
// 4) Hardware (igual que la version 1)
// ---------------------------------------------------------------------
#define PIN_SERVO           13      // senal del servo SG90 (cable naranjo)
#define PIN_LED             2       // LED azul de la placa
#define ANGULO_CERRADO      180
#define ANGULO_ABIERTO      90

// Cuanto tiempo queda abierta la compuerta en cada porcion (milisegundos).
// Ajustalos midiendo cuanta comida cae con su croqueta real.
#define MS_CORTO            300
#define MS_MEDIO            600
#define MS_LARGO            1000

// Compuerta trabada: despues de cerrar, abre un poco y vuelve a cerrar
// para soltar un grano, y luego suelta el servo para que no se fuerce.
// Si no los pones, el programa usa estos mismos valores.
#define SACUDIDAS_CIERRE    2       // 0 = sin sacudida
#define GRADOS_SACUDIDA     25
#define SOLTAR_SERVO        1       // 0 = el servo queda sujetando la compuerta

// ---------------------------------------------------------------------
// 5) Ajustes finos (normalmente no se tocan)
// ---------------------------------------------------------------------
// Hora de Chile continental (cambia sola entre invierno y verano).
// Para Magallanes usa "<-03>3".
#define ZONA_HORARIA        "<-04>4<-03>,M9.1.6/24,M4.1.6/24"

// Una orden por WiFi mas vieja que esto se descarta, para no soltar
// comida a destiempo si el dispensador estuvo apagado. La app avisa lo mismo.
#define MAX_EDAD_ORDEN_MS   (5UL * 60UL * 1000UL)

#define CADA_COMANDO_MS     1000    // cada cuanto revisa si hay orden nueva
#define CADA_HORARIOS_MS    30000   // cada cuanto relee los horarios
#define CADA_LATIDO_MS      30000   // cada cuanto avisa "sigo en linea"

// Solo para diagnostico: 1 = no revisa los certificados de Google.
// Dejalo en 0. Usalo un rato si el Monitor Serie muestra errores de TLS.
#define TLS_SIN_VERIFICAR   0

#define VERSION_FIRMWARE    "2.0.0"
