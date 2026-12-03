// Versión SOLO para simular en Wokwi (sin Wi-Fi/Firebase). Muestra la lógica del modo automático.
// En Wokwi el sensor disponible es DHT22 (mismos pines que el DHT11 físico).
#include <DHT.h>
#define DHTPIN 4
#define DHTTYPE DHT22   // en el circuito físico se usa DHT11
#define PIN_ROJO 26
#define PIN_VERDE 27
const int UMBRAL = 60;
DHT dht(DHTPIN, DHTTYPE);

void setup() {
  Serial.begin(115200);
  pinMode(PIN_ROJO, OUTPUT);
  pinMode(PIN_VERDE, OUTPUT);
  dht.begin();
}

void loop() {
  float t = dht.readTemperature();
  float h = dht.readHumidity();
  if (isnan(t) || isnan(h)) { Serial.println("Error DHT"); delay(2000); return; }
  bool seco = h < UMBRAL;
  digitalWrite(PIN_ROJO, seco);
  digitalWrite(PIN_VERDE, seco);
  Serial.printf("T=%.1f C  H=%.0f %%  -> %s\n", t, h, seco ? "SECO: rojo+verde ON" : "OK: LED apagados");
  delay(2000);
}
