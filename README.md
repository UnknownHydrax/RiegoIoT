# Riego IoT — ESP32 + Firebase + App Android (Kotlin)

Evaluación sumativa 2 · Aplicaciones Móviles para IoT (TI3V42) · INACAP
Autores: Laura Soto · Caciano Higueras

```
ESP32 + DHT11 + 2 LED ──(Wi-Fi · HTTPS/TLS)──► Firebase (Auth + Realtime Database) ◄── App Android (2+ teléfonos)
```

## Estructura del repositorio

| Carpeta | Contenido |
|---|---|
| `app/` | Código de la app Android (Kotlin, vistas XML) |
| `firmware/riego_esp32/` | Sketch del ESP32 (Arduino IDE) |
| `firebase/` | Reglas de seguridad de la base de datos |
| `docs/` | Informe, mockup y diagrama de conexiones |

## Funcionamiento

- El ESP32 lee temperatura y humedad (DHT11) y las publica en `riego/sensor` cada 5 s y en `riego/historial` cada 20 s.
- La app (cualquier cantidad de teléfonos) muestra los datos en tiempo real y escribe comandos en `riego/control`.
- **Modo automático:** humedad < umbral → LED rojo (alerta de sequedad) + LED verde (riego activo). Si no, ambos apagados.
- **Modo manual:** los interruptores de la app encienden/apagan cada LED.

## Seguridad (ISO 27400)

| Medida | Cómo se aplica |
|---|---|
| Autenticación | Firebase Authentication (correo + contraseña); el ESP32 usa su propia cuenta |
| Protección de credenciales | La contraseña no se guarda en el teléfono; Firebase la almacena con hash. En el firmware, las claves están en `secrets.h` (fuera del repositorio) |
| Control de acceso | Reglas de la base de datos: solo usuarios autenticados leen; solo el ESP32 escribe sensores e historial; el control valida tipo y rango |
| Cifrado en tránsito | Todo por HTTPS/TLS; la app bloquea tráfico sin cifrar; el ESP32 valida el certificado y sincroniza la hora por NTP |
| Anti fuerza bruta | Bloqueo de 30 s tras 3 intentos fallidos en la app |
| Mínima exposición | `allowBackup=false`, mensajes de error genéricos en el login |

## Puesta en marcha

Ver `docs/GUIA_PASO_A_PASO.md`.
