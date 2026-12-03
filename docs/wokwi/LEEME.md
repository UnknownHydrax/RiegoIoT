# Simulación en Wokwi (Tinkercad no tiene ESP32)

1. Entra a https://wokwi.com → *New Project* → **ESP32** (Arduino).
2. Pestaña `diagram.json`: borra todo y pega el contenido de este `diagram.json`.
3. Pestaña `sketch.ino`: pega el contenido de `sketch.ino`.
4. Pestaña `libraries.txt` (o *Library Manager* → +): agrega `DHT sensor library for ESPx`.
5. ▶ Start. Haz clic en el sensor DHT22 y mueve el deslizador de humedad: bajo 60 % se encienden ambos LED.
6. Inicia sesión y presiona *Save* para guardar el proyecto en tu cuenta.

Nota: Wokwi no trae DHT11, por eso se usa el DHT22 (mismos 3 pines útiles: VCC, SDA, GND). Las conexiones son idénticas a las del circuito físico.
Si algún cable queda mal dibujado, arrástralo: lo importante son las conexiones de pines, no la ruta.
