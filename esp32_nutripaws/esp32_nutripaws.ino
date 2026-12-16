/*
  =====================================================================
  Nutri Paws v2 - Firmware del dispensador (ESP32 + servo SG90)
  TI3042 Aplicaciones Moviles IoT - INACAP
  Autor: Pipe (firmware). Calza con la app Nutri Paws v2 y las reglas
  firebase/database.rules.json (version 3).
  =====================================================================

  QUE HACE
    - Bluetooth: aparece en el telefono como DISP-01 (o el codigo de config.h).
      Recibe porciones, ping, estado y la red WiFi que manda la app.
    - WiFi + Firebase: inicia sesion con la cuenta del dispensador, revisa
      cada segundo si alguien de la familia mando una orden, cumple los
      horarios, guarda cada racion en el historial y avisa que sigue en linea.
    - Horarios: los lee de Firebase y los cumple solo, a la hora de Chile.
      Si se cae el WiFi, sigue cumpliendo los horarios que ya tenia.

  CONEXIONES (igual que la version 1)
    Servo cafe/negro    -> GND (comun con la fuente)
    Servo rojo          -> 5 V (VIN del ESP32 o fuente de 5 V 2 A)
    Servo naranjo/amar. -> GPIO 13
    Condensador 470-1000 uF entre 5 V y GND si el ESP32 se reinicia al mover el servo.
    LED de la placa (GPIO 2): parpadeo rapido = sin WiFi, lento = WiFi sin
    Firebase, encendido fijo = todo conectado.

  COMANDOS (por Bluetooth o por el Monitor Serie a 115200, uno por linea)
    C, M, L        porcion corta, media o larga (G tambien sirve como L, como en la v1)
                   responde DISPENSANDO:x y luego OK:x
    P              responde PONG
    S              responde ESTADO:wifi=..;ip=..;firebase=..;hora=..;horarios=..;memoria=..;version=..
    WIFI:red;clave guarda la red y se conecta; responde OK:WIFI al tiro
    WIFI_BORRAR    olvida la red guardada; responde OK:WIFI_BORRADO

  ANTES DE CARGAR
    1. Gestor de tarjetas: "esp32" de Espressif (version 2.x o 3.x).
    2. Gestor de bibliotecas: "ESP32Servo" (Kevin Harrington) y "ArduinoJson" (Benoit Blanchon, v7).
    3. Herramientas > Placa: "ESP32 Dev Module".
       Herramientas > Partition Scheme: "Huge APP (3MB No OTA/1MB SPIFFS)".
    4. Completa config.h (API key, URL de la base y cuenta del dispensador).

  Bluetooth Classic solo existe en el ESP32 original (WROOM-32), NO en C3, S3 ni C6.
*/

#include <Arduino.h>
#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <HTTPClient.h>
#include <Preferences.h>
#include <BluetoothSerial.h>
#include <ESP32Servo.h>
#include <sys/time.h>
#include <time.h>

#define ARDUINOJSON_USE_LONG_LONG 1
#include <ArduinoJson.h>

#include "config.h"
#include "certificados.h"

#if !defined(CONFIG_BT_ENABLED) || !defined(CONFIG_BLUEDROID_ENABLED)
#error "Bluetooth no esta habilitado. Elige la placa 'ESP32 Dev Module' (ESP32 original)."
#endif

#if ARDUINOJSON_VERSION_MAJOR < 7
#error "Instala ArduinoJson version 7 o mas nueva desde el Gestor de bibliotecas."
#endif

// ---------------------------------------------------------------------
// Tipos
// ---------------------------------------------------------------------
enum Origen : uint8_t { ORIGEN_WIFI = 0, ORIGEN_BLUETOOTH, ORIGEN_HORARIO, ORIGEN_SERIAL };
const char* const NOMBRE_ORIGEN[] = { "wifi", "bluetooth", "horario", "serial" };

// Una racion por cumplir o por anotar en el historial.
struct Racion {
  char porcion;     // 'C', 'M' o 'L'
  uint8_t origen;   // Origen
  char uid[48];     // quien la pidio (solo ordenes por WiFi)
};

struct Horario {
  char id[24];
  uint8_t hora;
  uint8_t minuto;
  char porcion;
  char dias[8];     // 7 caracteres, lunes primero: "1111100" = lunes a viernes
  bool activo;
};

const int MAX_HORARIOS = 24;

// ---------------------------------------------------------------------
// Variables compartidas
// ---------------------------------------------------------------------
BluetoothSerial SerialBT;
Servo servo;
Preferences prefs;

QueueHandle_t colaDispensar;   // ordenes WiFi que la tarea de red pasa al loop
QueueHandle_t colaReportar;    // raciones ya cumplidas que hay que anotar en Firebase
SemaphoreHandle_t mtxHorarios;
SemaphoreHandle_t mtxWifi;

Horario horarios[MAX_HORARIOS];
int nHorarios = 0;

char redWifi[33] = "";
char claveWifi[65] = "";
volatile bool wifiCambiado = false;
volatile bool firebaseOk = false;

// El Bluetooth clasico usa tanta RAM que no deja espacio para la conexion
// segura con Firebase. Por eso solo se enciende cuando hace falta:
// sin WiFi guardado, o si Firebase no responde durante BT_TRAS_FALLA_MS.
#define BT_TRAS_FALLA_MS 60000UL
bool btActivo = false;
unsigned long reiniciarEnMs = 0;          // tras recibir WiFi por Bluetooth se reinicia para apagarlo

// Solo los usa la tarea de red
WiFiClientSecure clienteDb;
WiFiClientSecure clienteAuth;
HTTPClient httpDb;
String idToken;
String refreshToken;
String uidDispositivo;
unsigned long tokenVenceMs = 0;
int64_t ultimaOrdenTs = 0;

// ---------------------------------------------------------------------
// Utilidades
// ---------------------------------------------------------------------
const char* nombrePorcion(char letra) {
  switch (letra) {
    case 'C': return "corto";
    case 'M': return "medio";
    default:  return "largo";
  }
}

char letraDesdeNombre(const char* nombre) {
  if (strcmp(nombre, "corto") == 0) return 'C';
  if (strcmp(nombre, "medio") == 0) return 'M';
  if (strcmp(nombre, "largo") == 0) return 'L';
  return 0;
}

int msPorcion(char letra) {
  switch (letra) {
    case 'C': return MS_CORTO;
    case 'M': return MS_MEDIO;
    default:  return MS_LARGO;
  }
}

// Hora actual en milisegundos (UTC), o 0 si todavia no llega la hora por internet.
int64_t ahoraMs() {
  struct timeval tv;
  gettimeofday(&tv, nullptr);
  if (tv.tv_sec < 1700000000) return 0;
  return (int64_t)tv.tv_sec * 1000LL + tv.tv_usec / 1000;
}

bool horaLocal(struct tm& t) {
  time_t ahora = time(nullptr);
  if (ahora < 1700000000) return false;
  localtime_r(&ahora, &t);
  return true;
}

// ---------------------------------------------------------------------
// Servo
// ---------------------------------------------------------------------
// El SG90 no informa su posicion, asi que no sabemos si un grano quedo
// trabado en la compuerta. Por eso, despues de cada cierre:
//   1) "sacude": abre unos grados y vuelve a cerrar (SACUDIDAS_CIERRE veces)
//      para soltar un grano que haya quedado apretado;
//   2) suelta el servo (detach). Sin senal el servo deja de forzarse, asi no
//      hace "du du du", no se calienta y no se quema si algo quedo trabado.
// Antes de cada movimiento se vuelve a conectar (attach).
// Si la compuerta se abriera sola por el peso de la comida, pon
// SOLTAR_SERVO en 0 en config.h y el servo queda sujetando como antes.
#ifndef SACUDIDAS_CIERRE
#define SACUDIDAS_CIERRE    2       // veces que abre un poco y vuelve a cerrar
#endif
#ifndef GRADOS_SACUDIDA
#define GRADOS_SACUDIDA     25      // cuanto abre en cada sacudida (grados)
#endif
#ifndef MS_SACUDIDA
#define MS_SACUDIDA         150     // cuanto espera en cada movimiento de la sacudida
#endif
#ifndef MS_LLEGAR_CIERRE
#define MS_LLEGAR_CIERRE    400     // tiempo para que la compuerta alcance a cerrar
#endif
#ifndef SOLTAR_SERVO
#define SOLTAR_SERVO        1       // 1 = soltar el servo al terminar; 0 = dejarlo sujetando
#endif

// Angulo "un poco abierto", hacia el lado en que abre (sirve aunque el servo este invertido).
int anguloSacudida() {
  int dir = (ANGULO_ABIERTO > ANGULO_CERRADO) ? 1 : -1;
  int a = ANGULO_CERRADO + dir * GRADOS_SACUDIDA;
  return constrain(a, 0, 180);
}

void conectarServo() {
  if (!servo.attached()) {
    servo.setPeriodHertz(50);
    servo.attach(PIN_SERVO, 500, 2400);
  }
}

void soltarServo() {
#if SOLTAR_SERVO
  servo.detach();
#endif
}

// Cierra, sacude para soltar un grano y suelta el servo.
void cerrarCompuerta() {
  servo.write(ANGULO_CERRADO);
  delay(MS_LLEGAR_CIERRE);
  for (int i = 0; i < SACUDIDAS_CIERRE; i++) {
    servo.write(anguloSacudida());
    delay(MS_SACUDIDA);
    servo.write(ANGULO_CERRADO);
    delay(MS_SACUDIDA + 100);
  }
  soltarServo();
}

void moverCompuerta(char letra) {
  digitalWrite(PIN_LED, HIGH);
  conectarServo();
  servo.write(ANGULO_ABIERTO);
  delay(msPorcion(letra));
  cerrarCompuerta();
}

// Cumple una racion, responde por donde llego y la deja lista para el historial.
void hacerRacion(const Racion& r, Stream* respuesta) {
  if (respuesta) {
    respuesta->print("DISPENSANDO:");
    respuesta->println(r.porcion);
  }
  Serial.printf("[Racion] %s (%s)\n", nombrePorcion(r.porcion), NOMBRE_ORIGEN[r.origen]);
  moverCompuerta(r.porcion);
  if (respuesta) {
    respuesta->print("OK:");
    respuesta->println(r.porcion);
  }
  if (xQueueSend(colaReportar, &r, 0) != pdTRUE) {
    Serial.println("[Historial] Cola llena: esta racion no quedara en el historial.");
  }
}

// ---------------------------------------------------------------------
// WiFi guardado en la memoria del ESP32 (sobrevive a apagarlo)
// ---------------------------------------------------------------------
void cargarWifi() {
  prefs.begin("nutripaws", false);
  String red = prefs.getString("red", "");
  String clave = prefs.getString("clave", "");
  if (red.length() == 0) {
    red = WIFI_RED_INICIAL;
    clave = WIFI_CLAVE_INICIAL;
  }
  strlcpy(redWifi, red.c_str(), sizeof(redWifi));
  strlcpy(claveWifi, clave.c_str(), sizeof(claveWifi));
}

void guardarWifi(const String& red, const String& clave) {
  xSemaphoreTake(mtxWifi, portMAX_DELAY);
  strlcpy(redWifi, red.c_str(), sizeof(redWifi));
  strlcpy(claveWifi, clave.c_str(), sizeof(claveWifi));
  xSemaphoreGive(mtxWifi);
  prefs.putString("red", red);
  prefs.putString("clave", clave);
  wifiCambiado = true;
}

// ---------------------------------------------------------------------
// Comandos por Bluetooth y Monitor Serie
// ---------------------------------------------------------------------
String lineaEstado() {
  struct tm t;
  char hora[6] = "--:--";
  if (horaLocal(t)) snprintf(hora, sizeof(hora), "%02d:%02d", t.tm_hour, t.tm_min);
  bool conectado = WiFi.status() == WL_CONNECTED;
  String s = "ESTADO:wifi=";
  s += conectado ? "si" : "no";
  s += ";ip=";
  s += conectado ? WiFi.localIP().toString() : String("-");
  s += ";firebase=";
  s += firebaseOk ? "si" : "no";
  s += ";hora=";
  s += hora;
  s += ";horarios=";
  s += nHorarios;
  s += ";memoria=";
  s += ESP.getFreeHeap();
  s += ";version=";
  s += VERSION_FIRMWARE;
  return s;
}

void procesarLinea(String linea, Stream& out, uint8_t origen) {
  // WIFI:red;clave va primero y sin recortar, porque la clave puede terminar en espacio.
  if (linea.startsWith("WIFI:")) {
    String resto = linea.substring(5);
    int sep = resto.indexOf(';');           // la app no deja ';' en el nombre de la red
    String red = sep < 0 ? resto : resto.substring(0, sep);
    String clave = sep < 0 ? String() : resto.substring(sep + 1);
    red.trim();
    if (red.length() == 0 || red.length() > 32 || clave.length() > 63 ||
        (clave.length() > 0 && clave.length() < 8)) {
      out.println("ERR:WIFI_DATOS");
      return;
    }
    out.println("OK:WIFI");                 // la app espera esta respuesta primero
    guardarWifi(red, clave);
    Serial.printf("[WiFi] Red nueva recibida: %s\n", red.c_str());
    if (origen == ORIGEN_BLUETOOTH) {
      Serial.println("[BT] Reinicio en 3 s para apagar el Bluetooth y dejar memoria a Firebase.");
      reiniciarEnMs = millis() + 3000;
    }
    return;
  }

  linea.trim();
  if (linea.length() == 0) return;
  String cmd = linea;
  cmd.toUpperCase();

  if (cmd == "C" || cmd == "M" || cmd == "L" || cmd == "G") {
    Racion r = {};
    r.porcion = (cmd == "G") ? 'L' : cmd[0];
    r.origen = origen;
    hacerRacion(r, &out);
  } else if (cmd == "P") {
    out.println("PONG");
  } else if (cmd == "S") {
    out.println(lineaEstado());
  } else if (cmd == "WIFI_BORRAR") {
    guardarWifi("", "");
    out.println("OK:WIFI_BORRADO");
  } else {
    out.print("ERR:COMANDO_INVALIDO:");
    out.println(linea.substring(0, 20));
  }
}

// Junta caracteres hasta el salto de linea. Acepta \n, \r o ambos.
void leerLineas(Stream& entrada, String& buffer, uint8_t origen) {
  while (entrada.available()) {
    char c = (char)entrada.read();
    if (c == '\n' || c == '\r') {
      if (buffer.length() > 0) {
        String linea = buffer;
        buffer = "";
        procesarLinea(linea, entrada, origen);
      }
    } else if (buffer.length() < 120) {
      buffer += c;
    }
  }
}

// ---------------------------------------------------------------------
// Horarios (los cumple el loop principal con la hora del ESP32)
// ---------------------------------------------------------------------
void revisarHorarios() {
  static unsigned long ultimaRevision = 0;
  static int minutoAnterior = -1;
  static char yaCumplidos[MAX_HORARIOS][24];
  static int nCumplidos = 0;

  if (millis() - ultimaRevision < 1000) return;
  ultimaRevision = millis();

  struct tm t;
  if (!horaLocal(t)) return;
  int minutoDelDia = t.tm_hour * 60 + t.tm_min;
  if (minutoDelDia != minutoAnterior) {     // minuto nuevo: se puede volver a disparar
    minutoAnterior = minutoDelDia;
    nCumplidos = 0;
  }
  int dia = (t.tm_wday + 6) % 7;            // 0 = lunes ... 6 = domingo

  Racion pendientes[MAX_HORARIOS];
  int n = 0;
  xSemaphoreTake(mtxHorarios, portMAX_DELAY);
  for (int i = 0; i < nHorarios; i++) {
    const Horario& h = horarios[i];
    if (!h.activo || h.dias[dia] != '1') continue;
    if (h.hora != t.tm_hour || h.minuto != t.tm_min) continue;
    bool repetido = false;
    for (int k = 0; k < nCumplidos; k++) {
      if (strcmp(yaCumplidos[k], h.id) == 0) { repetido = true; break; }
    }
    if (repetido || nCumplidos >= MAX_HORARIOS) continue;
    strlcpy(yaCumplidos[nCumplidos++], h.id, sizeof(yaCumplidos[0]));
    Racion r = {};
    r.porcion = h.porcion;
    r.origen = ORIGEN_HORARIO;
    pendientes[n++] = r;
  }
  xSemaphoreGive(mtxHorarios);

  for (int k = 0; k < n; k++) hacerRacion(pendientes[k], nullptr);
}

// ---------------------------------------------------------------------
// LED de estado
// ---------------------------------------------------------------------
void actualizarLed() {
  static unsigned long ultimo = 0;
  static bool encendido = false;
  if (firebaseOk) {
    digitalWrite(PIN_LED, HIGH);
    return;
  }
  unsigned long periodo = (WiFi.status() == WL_CONNECTED) ? 1000 : 250;
  if (millis() - ultimo >= periodo) {
    ultimo = millis();
    encendido = !encendido;
    digitalWrite(PIN_LED, encendido ? HIGH : LOW);
  }
}

// ---------------------------------------------------------------------
// Red: WiFi
// ---------------------------------------------------------------------
bool conectarWifi() {
  static unsigned long ultimoIntento = 0;
  if (wifiCambiado) {
    wifiCambiado = false;
    WiFi.disconnect();
    vTaskDelay(pdMS_TO_TICKS(300));
    ultimoIntento = 0;
    idToken = "";                          // la sesion se rehace en la red nueva
    tokenVenceMs = 0;
  }
  if (WiFi.status() == WL_CONNECTED) return true;

  char red[33];
  char clave[65];
  xSemaphoreTake(mtxWifi, portMAX_DELAY);
  strlcpy(red, redWifi, sizeof(red));
  strlcpy(clave, claveWifi, sizeof(clave));
  xSemaphoreGive(mtxWifi);
  if (red[0] == 0) return false;            // todavia no hay red: se manda desde la app
  if (ultimoIntento != 0 && millis() - ultimoIntento < 20000) return false;
  ultimoIntento = millis();

  Serial.printf("[WiFi] Conectando a %s ...\n", red);
  if (clave[0]) WiFi.begin(red, clave);
  else WiFi.begin(red);
  for (int i = 0; i < 60; i++) {            // hasta 15 segundos
    if (WiFi.status() == WL_CONNECTED) {
      Serial.printf("[WiFi] Conectado. IP %s, senal %d dBm\n",
                    WiFi.localIP().toString().c_str(), WiFi.RSSI());
      return true;
    }
    if (wifiCambiado) return false;
    vTaskDelay(pdMS_TO_TICKS(250));
  }
  Serial.println("[WiFi] No conecto. Revisa que la red sea de 2,4 GHz y la clave este bien.");
  return false;
}

// ---------------------------------------------------------------------
// Red: Firebase (REST)
// ---------------------------------------------------------------------
String mensajeDeError(const String& resp) {
  JsonDocument d;
  if (deserializeJson(d, resp)) return resp.substring(0, 120);
  if (d["error"].is<const char*>()) return String(d["error"].as<const char*>());
  const char* m = d["error"]["message"] | "";
  return String(m);
}

int pedirAuth(const String& url, const String& cuerpo, const char* tipo, String& resp) {
  clienteDb.stop();                         // libera memoria antes de abrir otra conexion segura
  HTTPClient http;
  http.setReuse(false);
  http.setTimeout(8000);
  http.setConnectTimeout(8000);
  if (!http.begin(clienteAuth, url)) return -100;
  http.addHeader("Content-Type", tipo);
  int codigo = http.POST(cuerpo);
  resp = codigo > 0 ? http.getString() : String();
  http.end();
  clienteAuth.stop();
  return codigo;
}

bool iniciarSesion() {
  String url = String("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=") + FIREBASE_API_KEY;
  JsonDocument d;
  d["email"] = DISPOSITIVO_CORREO;
  d["password"] = DISPOSITIVO_CLAVE;
  d["returnSecureToken"] = true;
  String cuerpo;
  serializeJson(d, cuerpo);

  String resp;
  int codigo = pedirAuth(url, cuerpo, "application/json", resp);
  if (codigo != 200) {
    Serial.printf("[Firebase] No pude iniciar sesion (HTTP %d): %s\n", codigo,
                  codigo > 0 ? mensajeDeError(resp).c_str() : HTTPClient::errorToString(codigo).c_str());
    Serial.println("[Firebase] Revisa FIREBASE_API_KEY, DISPOSITIVO_CORREO y DISPOSITIVO_CLAVE en config.h.");
    return false;
  }
  JsonDocument r;
  if (deserializeJson(r, resp)) return false;
  idToken = (const char*)(r["idToken"] | "");
  refreshToken = (const char*)(r["refreshToken"] | "");
  uidDispositivo = (const char*)(r["localId"] | "");
  long segundos = atol(r["expiresIn"] | "3600");
  tokenVenceMs = millis() + (unsigned long)(max(segundos - 300L, 60L)) * 1000UL;
  Serial.printf("[Firebase] Sesion iniciada. UID del dispensador: %s\n", uidDispositivo.c_str());
  return idToken.length() > 0;
}

bool refrescarSesion() {
  String url = String("https://securetoken.googleapis.com/v1/token?key=") + FIREBASE_API_KEY;
  String cuerpo = "grant_type=refresh_token&refresh_token=" + refreshToken;
  String resp;
  int codigo = pedirAuth(url, cuerpo, "application/x-www-form-urlencoded", resp);
  if (codigo != 200) return false;
  JsonDocument r;
  if (deserializeJson(r, resp)) return false;
  idToken = (const char*)(r["id_token"] | "");
  refreshToken = (const char*)(r["refresh_token"] | "");
  long segundos = atol(r["expires_in"] | "3600");
  tokenVenceMs = millis() + (unsigned long)(max(segundos - 300L, 60L)) * 1000UL;
  return idToken.length() > 0;
}

bool asegurarSesion() {
  if (idToken.length() > 0 && (long)(tokenVenceMs - millis()) > 0) return true;
  bool ok = false;
  if (refreshToken.length() > 0) ok = refrescarSesion();
  if (!ok) ok = iniciarSesion();
  if (!ok) firebaseOk = false;
  return ok;
}

// Pide algo a /dispensadores/<ID><ruta>.json. Reusa la conexion para ir rapido.
int pedirDb(const char* metodo, const char* ruta, const String& cuerpo, String& resp) {
  String url = String(FIREBASE_DB_URL) + "/dispensadores/" + DISPENSADOR_ID + ruta + ".json?auth=" + idToken;
  httpDb.setReuse(true);
  httpDb.setTimeout(5000);
  httpDb.setConnectTimeout(6000);
  if (!httpDb.begin(clienteDb, url)) return -100;
  if (cuerpo.length() > 0) httpDb.addHeader("Content-Type", "application/json");
  int codigo = httpDb.sendRequest(metodo, cuerpo);
  resp = codigo > 0 ? httpDb.getString() : String();
  httpDb.end();
  if (codigo < 0) clienteDb.stop();        // conexion rota: la proxima vez se abre otra
  return codigo;
}

void avisarErrorDb(int codigo, const String& resp) {
  static unsigned long ultimoAviso = 0;
  if (codigo == 401 && resp.indexOf("expired") >= 0) {   // token vencido: se renueva solo
    idToken = "";
    tokenVenceMs = 0;
    return;
  }
  if (codigo == 401 || codigo == 403) firebaseOk = false;
  if (ultimoAviso != 0 && millis() - ultimoAviso < 15000) return;  // no llenar el monitor
  ultimoAviso = millis();
  if (codigo == 401 || codigo == 403) {
    Serial.printf("[Firebase] Permiso denegado. En la base debe existir dispositivos/%s/dispensadorId = \"%s\"\n",
                  uidDispositivo.c_str(), DISPENSADOR_ID);
  } else if (codigo < 0) {
    Serial.printf("[Firebase] Error de conexion: %s\n", HTTPClient::errorToString(codigo).c_str());
  } else {
    Serial.printf("[Firebase] HTTP %d: %s\n", codigo, mensajeDeError(resp).c_str());
  }
}

void borrarComando() {
  String resp;
  int codigo = pedirDb("DELETE", "/comando", String(), resp);
  if (codigo != 200) avisarErrorDb(codigo, resp);
}

// Mira si alguien mando una orden desde la app por WiFi.
void revisarComando() {
  String resp;
  int codigo = pedirDb("GET", "/comando", String(), resp);
  if (codigo != 200) { avisarErrorDb(codigo, resp); return; }
  firebaseOk = true;
  resp.trim();
  if (resp == "null") return;

  JsonDocument d;
  if (deserializeJson(d, resp)) return;
  char letra = letraDesdeNombre(d["porcion"] | "");
  int64_t ts = d["timestamp"].as<int64_t>();
  const char* uid = d["uid"] | "";

  if (ts == ultimaOrdenTs) { borrarComando(); return; }   // ya la cumpli; solo faltaba borrarla
  int64_t ahora = ahoraMs();
  if (ahora == 0) return;                   // sin hora todavia: la reviso en un rato
  ultimaOrdenTs = ts;
  borrarComando();                          // primero se borra, para que nunca se repita

  if (letra == 0) {
    Serial.println("[Orden] Porcion desconocida, descartada.");
    return;
  }
  if (ahora - ts > (int64_t)MAX_EDAD_ORDEN_MS) {
    Serial.println("[Orden] Llego una orden de hace mas de 5 minutos. Se descarta para no dar comida a destiempo.");
    return;
  }
  Racion r = {};
  r.porcion = letra;
  r.origen = ORIGEN_WIFI;
  strlcpy(r.uid, uid, sizeof(r.uid));
  xQueueSend(colaDispensar, &r, 0);
}

// Anota en Firebase las raciones ya cumplidas (historial + estado).
void reportarRaciones() {
  Racion r;
  while (xQueueReceive(colaReportar, &r, 0) == pdTRUE) {
    JsonDocument h;
    h["fecha"][".sv"] = "timestamp";
    h["porcion"] = nombrePorcion(r.porcion);
    h["origen"] = NOMBRE_ORIGEN[r.origen];
    if (r.uid[0]) h["uid"] = r.uid;
    String cuerpo;
    serializeJson(h, cuerpo);
    String resp;
    int codigo = pedirDb("POST", "/historial", cuerpo, resp);
    if (codigo < 0) {                       // sin conexion: se reintenta despues
      xQueueSendToFront(colaReportar, &r, 0);
      avisarErrorDb(codigo, resp);
      return;
    }
    if (codigo != 200) avisarErrorDb(codigo, resp);

    JsonDocument e;
    e["ultimaRacion"][".sv"] = "timestamp";
    e["ultimaPorcion"] = nombrePorcion(r.porcion);
    e["enLinea"] = true;
    e["ultimaConexion"][".sv"] = "timestamp";
    cuerpo = "";
    serializeJson(e, cuerpo);
    codigo = pedirDb("PATCH", "/estado", cuerpo, resp);
    if (codigo != 200) avisarErrorDb(codigo, resp);
  }
}

// Lee los horarios que la familia configuro en la app.
void leerHorarios() {
  String resp;
  int codigo = pedirDb("GET", "/horarios", String(), resp);
  if (codigo != 200) { avisarErrorDb(codigo, resp); return; }

  JsonDocument d;
  if (deserializeJson(d, resp)) return;
  static Horario nuevos[MAX_HORARIOS];      // static: no ocupa la pila de la tarea
  int n = 0;
  if (d.is<JsonObject>()) {
    for (JsonPair kv : d.as<JsonObject>()) {
      if (n >= MAX_HORARIOS) break;
      JsonObject o = kv.value().as<JsonObject>();
      if (o.isNull()) continue;
      int hh = 0, mm = 0;
      if (sscanf(o["hora"] | "", "%d:%d", &hh, &mm) != 2) continue;
      char letra = letraDesdeNombre(o["porcion"] | "");
      const char* dias = o["dias"] | "";
      if (letra == 0 || strlen(dias) != 7 || hh < 0 || hh > 23 || mm < 0 || mm > 59) continue;
      Horario& h = nuevos[n++];
      memset(&h, 0, sizeof(h));
      strlcpy(h.id, kv.key().c_str(), sizeof(h.id));
      h.hora = hh;
      h.minuto = mm;
      h.porcion = letra;
      strlcpy(h.dias, dias, sizeof(h.dias));
      h.activo = o["activo"] | false;
    }
  }
  xSemaphoreTake(mtxHorarios, portMAX_DELAY);
  bool cambio = (n != nHorarios) || memcmp(horarios, nuevos, sizeof(Horario) * n) != 0;
  memcpy(horarios, nuevos, sizeof(Horario) * n);
  nHorarios = n;
  xSemaphoreGive(mtxHorarios);
  if (cambio) Serial.printf("[Horarios] %d horario(s) cargado(s)\n", n);
}

// "Sigo en linea": la app muestra el dispensador en linea solo si esto llego hace poco.
void enviarLatido() {
  JsonDocument e;
  e["enLinea"] = true;
  e["ultimaConexion"][".sv"] = "timestamp";
  e["rssi"] = WiFi.RSSI();
  e["ip"] = WiFi.localIP().toString();
  e["version"] = VERSION_FIRMWARE;
  String cuerpo;
  serializeJson(e, cuerpo);
  String resp;
  int codigo = pedirDb("PATCH", "/estado", cuerpo, resp);
  if (codigo != 200) avisarErrorDb(codigo, resp);
}

// Tarea que corre en el nucleo 0: todo lo que usa internet.
// Asi el Bluetooth sigue respondiendo rapido aunque Firebase se demore.
void tareaRed(void*) {
#if TLS_SIN_VERIFICAR
  clienteDb.setInsecure();
  clienteAuth.setInsecure();
#else
  clienteDb.setCACert(CERTIFICADOS_GOOGLE);
  clienteAuth.setCACert(CERTIFICADOS_GOOGLE);
#endif
  bool horaPedida = false;
  unsigned long tComando = 0, tHorarios = 0, tLatido = 0;
  bool primeraVuelta = true;

  for (;;) {
    if (!conectarWifi()) {
      firebaseOk = false;
      vTaskDelay(pdMS_TO_TICKS(500));
      continue;
    }
    if (!horaPedida) {                      // se pide despues de conectar (evita un error del core 3.x)
      configTzTime(ZONA_HORARIA, "pool.ntp.org", "time.google.com", "time.cloudflare.com");
      horaPedida = true;
    }
    // Sin la hora correcta, los certificados de Google parecen invalidos y
    // Firebase rechaza la conexion. Por eso no se inicia sesion hasta tener hora.
    if (time(nullptr) < 1700000000) {
      Serial.println("[Hora] Sincronizando la hora por internet...");
      unsigned long t0 = millis();
      while (time(nullptr) < 1700000000 && millis() - t0 < 20000) {
        vTaskDelay(pdMS_TO_TICKS(500));
      }
      if (time(nullptr) < 1700000000) {
        Serial.println("[Hora] No llego la hora (NTP). Revisa que la red tenga internet. Reintento...");
        configTzTime(ZONA_HORARIA, "pool.ntp.org", "time.google.com", "time.cloudflare.com");
        vTaskDelay(pdMS_TO_TICKS(5000));
        continue;
      }
      struct tm t;
      horaLocal(t);
      Serial.printf("[Hora] Hora sincronizada: %02d/%02d/%04d %02d:%02d:%02d\n",
                    t.tm_mday, t.tm_mon + 1, t.tm_year + 1900, t.tm_hour, t.tm_min, t.tm_sec);
    }
    if (!asegurarSesion()) {
      vTaskDelay(pdMS_TO_TICKS(15000));     // no insistir de mas si la clave esta mala
      continue;
    }

    unsigned long ahora = millis();
    if (primeraVuelta) {
      primeraVuelta = false;
      enviarLatido();
      leerHorarios();
      tLatido = tHorarios = ahora;
    }
    reportarRaciones();
    if (ahora - tComando >= CADA_COMANDO_MS) { tComando = ahora; revisarComando(); }
    if (ahora - tHorarios >= CADA_HORARIOS_MS) { tHorarios = ahora; leerHorarios(); }
    if (ahora - tLatido >= CADA_LATIDO_MS) { tLatido = ahora; enviarLatido(); }
    vTaskDelay(pdMS_TO_TICKS(100));
  }
}

// ---------------------------------------------------------------------
// setup y loop
// ---------------------------------------------------------------------
String bufferBt;
String bufferSerial;

// Vinculacion Bluetooth: el telefono muestra un numero y el ESP32 lo acepta solo.
volatile bool btConfirmar = false;
void btPideConfirmar(uint32_t numero) {
  Serial.printf("[BT] Telefono pide vincular (numero %06u). Aceptando...\n", (unsigned)numero);
  btConfirmar = true;
}
void btVinculado(boolean ok) {
  Serial.println(ok ? "[BT] Vinculado con el telefono." : "[BT] La vinculacion fallo. Olvida DISP-01 en el telefono y vuelve a vincular.");
}

// Enciende el Bluetooth una sola vez. Queda encendido hasta el proximo reinicio.
void encenderBluetooth() {
  if (btActivo) return;
  // Vinculacion segura sin PIN: el telefono solo pide tocar "Vincular".
  SerialBT.enableSSP();
  SerialBT.onConfirmRequest(btPideConfirmar);
  SerialBT.onAuthComplete(btVinculado);
  if (!SerialBT.begin(NOMBRE_BLUETOOTH)) {
    Serial.println("[BT] No se pudo iniciar el Bluetooth.");
    return;
  }
  btActivo = true;
  Serial.println("[BT] Bluetooth encendido: busca \"" NOMBRE_BLUETOOTH "\" y manda el WiFi desde la app.");
}

void setup() {
  Serial.begin(115200);
  delay(300);
  pinMode(PIN_LED, OUTPUT);
  digitalWrite(PIN_LED, LOW);

  conectarServo();
  servo.write(ANGULO_CERRADO);
  delay(MS_LLEGAR_CIERRE);
  soltarServo();  // en reposo el servo queda suelto y no se fuerza

  colaDispensar = xQueueCreate(8, sizeof(Racion));
  colaReportar = xQueueCreate(16, sizeof(Racion));
  mtxHorarios = xSemaphoreCreateMutex();
  mtxWifi = xSemaphoreCreateMutex();

  cargarWifi();

  // Bluetooth solo si todavia no hay WiFi guardado (ver encenderBluetooth).
  if (redWifi[0] == 0) encenderBluetooth();

  WiFi.persistent(false);                   // la red se guarda en Preferences, no dos veces
  WiFi.mode(WIFI_STA);
  WiFi.setSleep(true);                      // obligatorio cuando WiFi y Bluetooth funcionan juntos
  WiFi.setAutoReconnect(true);

  xTaskCreatePinnedToCore(tareaRed, "red", 16384, nullptr, 1, nullptr, 0);

  Serial.println();
  Serial.println("=== Nutri Paws v2 - dispensador " DISPENSADOR_ID " ===");
  if (btActivo) Serial.println("Bluetooth: busca \"" NOMBRE_BLUETOOTH "\" en el telefono y toca Vincular (no lleva PIN).");
  else Serial.println("Bluetooth apagado: se enciende solo si Firebase no conecta en 1 minuto.");
  if (redWifi[0]) Serial.printf("WiFi guardado: %s\n", redWifi);
  else Serial.println("Sin WiFi guardado: mandalo desde la app (Ajustes > WiFi del dispensador).");
  Serial.printf("Memoria libre: %u bytes\n", (unsigned)ESP.getFreeHeap());
  Serial.println("Comandos: C, M, L, P, S, WIFI:red;clave, WIFI_BORRAR");
}

void loop() {
  // Si Firebase no conecta durante un minuto, se enciende el Bluetooth
  // para poder mandar otra red WiFi o dispensar desde el telefono.
  static unsigned long ultimaVezOk = 0;
  if (firebaseOk) ultimaVezOk = millis();
  else if (!btActivo && millis() - ultimaVezOk >= BT_TRAS_FALLA_MS) {
    Serial.println("[BT] Firebase no conecta hace 1 minuto: enciendo el Bluetooth.");
    encenderBluetooth();
  }
  if (reiniciarEnMs != 0 && (long)(millis() - reiniciarEnMs) >= 0) {
    ESP.restart();
  }

  if (btActivo) {
    if (btConfirmar) {
      btConfirmar = false;
      SerialBT.confirmReply(true);
    }
    leerLineas(SerialBT, bufferBt, ORIGEN_BLUETOOTH);
  }
  leerLineas(Serial, bufferSerial, ORIGEN_SERIAL);

  Racion r;
  if (xQueueReceive(colaDispensar, &r, 0) == pdTRUE) hacerRacion(r, nullptr);

  revisarHorarios();
  actualizarLed();
  delay(10);
}
