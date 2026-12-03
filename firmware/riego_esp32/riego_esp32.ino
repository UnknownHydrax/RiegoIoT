/*
 * Sistema de riego automático IoT - ESP32 + DHT11 + 2 LED
 * Asignatura: Aplicaciones Móviles para IoT (TI3V42) - INACAP
 *
 * Qué hace:
 *  - Lee temperatura y humedad (DHT11) y las sube a Firebase Realtime Database por HTTPS (TLS).
 *  - Lee comandos de la app Android (LED rojo, LED verde, modo automático, umbral).
 *  - Modo automático: humedad < umbral  -> LED rojo (alerta de sequedad) + LED verde (riego activo).
 *
 * Seguridad:
 *  - Toda la comunicación va por HTTPS (TLS) con validación de certificado.
 *  - El ESP32 inicia sesión con SU PROPIA cuenta de Firebase Authentication (no hay claves en la base de datos).
 *  - Las credenciales están en secrets.h, que NO se sube a GitHub.
 *
 * Librerías (Administrador de bibliotecas del Arduino IDE):
 *  - "DHT sensor library" (Adafruit)  + "Adafruit Unified Sensor"
 *  - "ArduinoJson" (Benoit Blanchon) versión 7.x
 *  Placa: "ESP32 Dev Module" (paquete esp32 de Espressif, versión 3.x)
 *
 * Conexiones:
 *  DHT11  VCC -> 3V3 | GND -> GND | DATA -> GPIO 4
 *  LED rojo  : GPIO 26 -> resistencia 220 ohm -> ánodo (pata larga); cátodo -> GND
 *  LED verde : GPIO 27 -> resistencia 220 ohm -> ánodo (pata larga); cátodo -> GND
 */

#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <HTTPClient.h>
#include <ArduinoJson.h>
#include <DHT.h>
#include "secrets.h"

// ---- Pines ----
#define DHTPIN     4
#define DHTTYPE    DHT11
#define PIN_ROJO   26
#define PIN_VERDE  27

// Poner en 1 SOLO para depurar si falla el handshake TLS (desactiva validación de certificado).
#define USE_INSECURE 0

// ---- Intervalos (ms) ----
const unsigned long INTERVALO_COMANDOS  = 2000;
const unsigned long INTERVALO_SENSOR    = 5000;
const unsigned long INTERVALO_HISTORIAL = 20000;

DHT dht(DHTPIN, DHTTYPE);

String idToken = "";
unsigned long tokenExpiraMs = 0;

// Estado de control (viene de la app)
bool ctlAuto = true;
bool ctlRojo = false;
bool ctlVerde = false;
int  ctlUmbral = 60;

// Estado real de los LED y última lectura
bool ledRojo = false, ledVerde = false;
float ultTemp = NAN, ultHum = NAN;

unsigned long tComandos = 0, tSensor = 0, tHistorial = 0;

// ------------------------------------------------------------------
int httpRequest(const char* metodo, const String& url, const String& body, String& respuesta) {
  WiFiClientSecure client;
#if USE_INSECURE
  client.setInsecure();
#endif
  HTTPClient http;
  http.setTimeout(8000);
  if (!http.begin(client, url)) return -1;
  http.addHeader("Content-Type", "application/json");
  int code = http.sendRequest(metodo, body);
  respuesta = http.getString();
  http.end();
  return code;
}

String urlDB(const char* ruta) {
  return String(DB_URL) + ruta + ".json?auth=" + idToken;
}

// ------------------------------------------------------------------
void conectarWiFi() {
  if (WiFi.status() == WL_CONNECTED) return;
  Serial.printf("Conectando a WiFi %s ", WIFI_SSID);
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASS);
  unsigned long t0 = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - t0 < 20000) {
    delay(500);
    Serial.print(".");
  }
  Serial.println(WiFi.status() == WL_CONNECTED ? " OK" : " FALLO");
}

// La validación TLS necesita la hora correcta: se sincroniza por NTP.
void sincronizarHora() {
  configTime(-3 * 3600, 0, "pool.ntp.org", "time.google.com");
  Serial.print("Sincronizando hora");
  time_t ahora = time(nullptr);
  int intentos = 0;
  while (ahora < 1700000000 && intentos < 40) {
    delay(500);
    Serial.print(".");
    ahora = time(nullptr);
    intentos++;
  }
  Serial.println(ahora >= 1700000000 ? " OK" : " FALLO");
}

bool iniciarSesion() {
  String url = String("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=") + FIREBASE_API_KEY;
  JsonDocument doc;
  doc["email"] = FB_EMAIL;
  doc["password"] = FB_PASS;
  doc["returnSecureToken"] = true;
  String body;
  serializeJson(doc, body);

  String resp;
  int code = httpRequest("POST", url, body, resp);
  if (code != 200) {
    Serial.printf("Login Firebase fallo. HTTP %d\n%s\n", code, resp.c_str());
    return false;
  }
  JsonDocument r;
  if (deserializeJson(r, resp)) return false;
  idToken = r["idToken"].as<String>();
  long exp = String(r["expiresIn"].as<const char*>()).toInt();   // normalmente 3600 s
  tokenExpiraMs = millis() + (unsigned long)(exp - 300) * 1000UL; // renovar 5 min antes
  Serial.println("Sesion Firebase iniciada");
  return true;
}

bool asegurarSesion() {
  if (idToken.length() == 0 || (long)(millis() - tokenExpiraMs) > 0) {
    return iniciarSesion();
  }
  return true;
}

// ------------------------------------------------------------------
void aplicarLeds() {
  if (ctlAuto) {
    bool seco = !isnan(ultHum) && ultHum < ctlUmbral;
    ledRojo = seco;    // alerta: ambiente/tierra seca
    ledVerde = seco;   // riego activado
  } else {
    ledRojo = ctlRojo;
    ledVerde = ctlVerde;
  }
  digitalWrite(PIN_ROJO, ledRojo ? HIGH : LOW);
  digitalWrite(PIN_VERDE, ledVerde ? HIGH : LOW);
}

void crearControlInicial() {
  JsonDocument doc;
  doc["auto"] = true;
  doc["ledRojo"] = false;
  doc["ledVerde"] = false;
  doc["umbral"] = 60;
  String body, resp;
  serializeJson(doc, body);
  httpRequest("PUT", urlDB("/riego/control"), body, resp);
}

void leerComandos() {
  String resp;
  int code = httpRequest("GET", urlDB("/riego/control"), "", resp);
  if (code != 200) {
    Serial.printf("GET control fallo: %d\n", code);
    if (code == 401) idToken = "";   // token vencido: forzar nuevo login
    return;
  }
  if (resp == "null") { crearControlInicial(); return; }
  JsonDocument doc;
  if (deserializeJson(doc, resp)) return;
  ctlAuto   = doc["auto"] | true;
  ctlRojo   = doc["ledRojo"] | false;
  ctlVerde  = doc["ledVerde"] | false;
  ctlUmbral = doc["umbral"] | 60;
  aplicarLeds();
}

void publicarSensor() {
  float t = dht.readTemperature();
  float h = dht.readHumidity();
  if (isnan(t) || isnan(h)) {
    Serial.println("Error leyendo DHT11");
    return;
  }
  ultTemp = t;
  ultHum = h;
  aplicarLeds();

  JsonDocument doc;
  doc["temp"] = t;
  doc["hum"] = h;
  doc["ledRojo"] = ledRojo;
  doc["ledVerde"] = ledVerde;
  doc["auto"] = ctlAuto;
  doc["ts"][".sv"] = "timestamp";   // marca de tiempo puesta por el servidor
  String body, resp;
  serializeJson(doc, body);
  int code = httpRequest("PUT", urlDB("/riego/sensor"), body, resp);
  Serial.printf("T=%.1fC H=%.0f%% rojo=%d verde=%d auto=%d -> HTTP %d\n",
                t, h, ledRojo, ledVerde, ctlAuto, code);
  if (code == 401) idToken = "";
}

void guardarHistorial() {
  if (isnan(ultTemp) || isnan(ultHum)) return;
  JsonDocument doc;
  doc["temp"] = ultTemp;
  doc["hum"] = ultHum;
  doc["ts"][".sv"] = "timestamp";
  String body, resp;
  serializeJson(doc, body);
  int code = httpRequest("POST", urlDB("/riego/historial"), body, resp);
  if (code != 200) Serial.printf("POST historial fallo: %d\n", code);
}

// ------------------------------------------------------------------
void setup() {
  Serial.begin(115200);
  pinMode(PIN_ROJO, OUTPUT);
  pinMode(PIN_VERDE, OUTPUT);
  digitalWrite(PIN_ROJO, LOW);
  digitalWrite(PIN_VERDE, LOW);
  dht.begin();

  // Prueba de LEDs al encender
  digitalWrite(PIN_ROJO, HIGH); delay(300);
  digitalWrite(PIN_ROJO, LOW);
  digitalWrite(PIN_VERDE, HIGH); delay(300);
  digitalWrite(PIN_VERDE, LOW);

  conectarWiFi();
  sincronizarHora();
  asegurarSesion();
}

void loop() {
  if (WiFi.status() != WL_CONNECTED) {
    conectarWiFi();
    return;
  }
  if (!asegurarSesion()) {
    delay(5000);
    return;
  }

  unsigned long ahora = millis();

  if (ahora - tComandos >= INTERVALO_COMANDOS) {
    tComandos = ahora;
    leerComandos();
  }
  if (ahora - tSensor >= INTERVALO_SENSOR) {
    tSensor = ahora;
    publicarSensor();
  }
  if (ahora - tHistorial >= INTERVALO_HISTORIAL) {
    tHistorial = ahora;
    guardarHistorial();
  }
}
