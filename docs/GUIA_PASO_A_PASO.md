# Guía paso a paso (orden recomendado)

## A. Instalar herramientas (hacerlo primero, demora)

1. **Android Studio**: https://developer.android.com/studio → instalar con opciones por defecto. Kotlin viene incluido. En el primer arranque descarga el SDK (varios GB).
2. **Arduino IDE 2**: https://www.arduino.cc/en/software
3. **Driver USB del ESP32** (solo si Windows no reconoce el puerto COM): CP210x o CH340, según el chip de la placa.
4. Cuenta de **GitHub** y de **Google** (para Firebase).

## B. Firebase (10 min)

1. https://console.firebase.google.com → *Agregar proyecto* → nombre `riego-iot` → sin Analytics.
2. **Authentication** → *Comenzar* → habilitar **Correo electrónico/Contraseña**.
3. Pestaña *Users* → *Add user*: crear la cuenta del ESP32 (ej. `esp32@riego.local` + clave larga). **Copiar su UID** (columna "User UID").
4. **Realtime Database** → *Crear base de datos* → ubicación por defecto → **modo bloqueado**.
   - Pestaña *Reglas*: pegar el contenido de `firebase/database.rules.json`, reemplazar las dos veces `REEMPLAZAR_POR_UID_DEL_ESP32` por el UID del paso 3 → *Publicar*.
   - Copiar la URL de la pestaña *Datos* (`https://...firebaseio.com` o `...firebasedatabase.app`).
5. **Configuración del proyecto** (engranaje) → *General*:
   - Copiar la **Clave de API web** (para el ESP32).
   - *Agregar app* → Android → nombre de paquete `cl.inacap.riegoiot` → descargar **google-services.json**.

## C. App Android

1. Android Studio → *New Project* → **Empty Views Activity** (no "Empty Activity", que usa Compose).
   - Name: `RiegoIoT` (exacto) · Package: `cl.inacap.riegoiot` · Language: Kotlin · Minimum SDK: API 24.
2. Cerrar el proyecto o dejarlo abierto y copiar desde este repositorio, **sobrescribiendo**:
   - `app/src/main/AndroidManifest.xml`
   - `app/src/main/java/cl/inacap/riegoiot/*.kt` (borrar el `MainActivity.kt` original si queda duplicado)
   - `app/src/main/res/layout/activity_main.xml` y `activity_login.xml`
3. Copiar `google-services.json` dentro de la carpeta `app/`.
4. **Gradle** (en la vista "Project"; si abre una versión *Android*, usar los archivos `build.gradle.kts`):
   - `build.gradle.kts` (raíz), dentro de `plugins { ... }`, agregar:
     ```kotlin
     id("com.google.gms.google-services") version "4.4.2" apply false
     ```
   - `app/build.gradle.kts`, dentro de `plugins { ... }`, agregar:
     ```kotlin
     id("com.google.gms.google-services")
     ```
     y dentro de `dependencies { ... }`:
     ```kotlin
     implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
     implementation("com.google.firebase:firebase-auth")
     implementation("com.google.firebase:firebase-database")
     ```
5. *Sync Now*. Luego ejecutar con ▶ en un teléfono (depuración USB) o en el emulador.
6. En la app: *Crear cuenta* con tu correo (dos cuentas: una por persona).

## D. ESP32

1. Arduino IDE → *Administrador de placas* → instalar **esp32 by Espressif Systems** (3.x).
2. *Administrador de bibliotecas*: **DHT sensor library** (Adafruit), **Adafruit Unified Sensor**, **ArduinoJson** (7.x).
3. Abrir `firmware/riego_esp32/riego_esp32.ino`. Copiar `secrets.example.h` como `secrets.h` y completar Wi-Fi, clave API, URL de la base y la cuenta del ESP32.
4. Placa **ESP32 Dev Module**, puerto COM correcto → *Subir* (si se queda en "Connecting...", mantener presionado el botón BOOT).
5. Monitor serie a **115200**: debe mostrar "Sesion Firebase iniciada" y líneas `T=.. H=.. -> HTTP 200`.

## E. Circuito (protoboard)

| Componente | Conexión |
|---|---|
| DHT11 (+) / VCC | 3V3 |
| DHT11 (−) / GND | GND |
| DHT11 DATA / OUT | GPIO 4 |
| LED rojo | GPIO 26 → resistencia 220 Ω → pata larga (ánodo); pata corta (cátodo) → GND |
| LED verde | GPIO 27 → resistencia 220 Ω → pata larga (ánodo); pata corta (cátodo) → GND |

Si el DHT11 es un módulo de 3 pines, ya trae la resistencia pull-up. Si es el de 4 pines suelto, poner 10 kΩ entre DATA y 3V3.

## F. Demo en clase (guion)

1. Mostrar login: contraseña incorrecta 3 veces (bloqueo) y luego ingreso correcto.
2. Dos teléfonos (o teléfono + emulador) con cuentas distintas: ambos muestran los mismos datos.
3. Soplar el sensor (sube la humedad) o taparlo con la mano: ver cambios en la app.
4. Modo automático: bajar el umbral/subirlo para forzar sequedad → se encienden LED rojo y verde.
5. Modo manual: encender/apagar LED desde un teléfono y ver el otro teléfono reflejarlo.
6. Mostrar historial y las reglas de Firebase (seguridad).

## G. GitHub y entrega

1. Carpeta raíz del proyecto = proyecto de Android Studio + carpetas `firmware/`, `firebase/`, `docs/`, `README.md`, `.gitignore`.
2. Android Studio → *Git* → *Create Git Repository* → *Commit* → *Push* (inicia sesión con GitHub). O usar GitHub Desktop.
3. Verificar en github.com que **no** aparezca `secrets.h`.
4. Crear `entrega.txt` con el link del repositorio y subirlo al AAI **antes de que termine la clase**.

## Problemas típicos

| Síntoma | Causa / solución |
|---|---|
| ESP32: `Login Firebase fallo. HTTP 400` | Correo/clave del ESP32 mal escritos o clave API incorrecta |
| ESP32: `HTTP -1` o error SSL | Hora sin sincronizar o Wi-Fi sin internet (portal cautivo). Usar hotspot del teléfono. Último recurso: `USE_INSECURE 1` solo para depurar |
| ESP32: `HTTP 401` o `403` | UID mal pegado en las reglas |
| App: "Sin permisos" | Reglas no publicadas o usuario no autenticado |
| Gradle: "google-services.json is missing" | El archivo debe estar en `app/`, con paquete `cl.inacap.riegoiot` |
| `Error leyendo DHT11` | Revisar cableado del DATA al GPIO 4 y alimentación a 3V3 |
