# YapeVoz

YapeVoz es una app Android que **escucha las notificaciones de Yape** y dice en voz alta el
nombre de la persona y el monto de cada yapeo recibido, en tiempo real y en español.

Todo el procesamiento ocurre en el teléfono. La app **no pide permiso de Internet** y no envía
datos a ningún servidor.

---

## Qué hace

- Detecta únicamente **yapeos recibidos**. Ignora pagos enviados, avisos de error, pagos
  pendientes y notificaciones sin monto.
- Lee el texto de la notificación con `NotificationListenerService` (no existe una API pública
  de Yape para esto).
- Dice una frase natural, por ejemplo:
  > “Llegó un yapeo de Juan Pérez por veinticinco soles con cincuenta céntimos.”
- Si Yape no incluye el nombre, puede avisar solo el monto (configurable).
- Funciona con la pantalla apagada y en segundo plano mediante un servicio en primer plano.
- Guarda un historial local de pagos y un registro de diagnóstico con el texto original de las
  notificaciones.
- Incluye un probador que ejecuta el mismo analizador en tiempo real sobre un texto de ejemplo.

## Requisitos

- Android 8.0 (API 26) o superior.
- Yape instalado y con notificaciones activadas.
- Un motor de texto a voz (TTS) con voz en español. La mayoría de teléfonos ya lo trae.

> YapeVoz no está afiliado a Yape ni a BCP. Es una herramienta personal que depende de que
> Android entregue la notificación de Yape al teléfono.

---

## Descarga

Descarga el APK desde la última release:

**[Descargar YapeVoz.apk](https://github.com/JairoCas27/yapevoz-android/releases/latest/download/YapeVoz.apk)**

También puedes ver todas las versiones en
[Releases](https://github.com/JairoCas27/yapevoz-android/releases).

## Instalación

1. Descarga `YapeVoz.apk`, cópialo al teléfono e instálalo (debes permitir “Instalar apps
   desconocidas” para la app de archivos o el navegador que uses).
2. Abre **YapeVoz**.
3. Pulsa **Activar acceso** y habilita **YapeVoz** en la lista de acceso a notificaciones.
4. Vuelve a la app: el estado debe pasar a **Escuchando yapeos en tiempo real**.
5. Pulsa **Quitar restricción de batería** y elige **Sin restricciones** o **Permitir**.
6. Deja activado **Mantener activo en segundo plano**.
7. Haz una prueba desde el botón **Probar con un texto de ejemplo**.

### Ajustes importantes

| Ajuste | Para qué sirve |
| --- | --- |
| Voz activada | Activa o desactiva los avisos hablados. |
| Volumen de la voz | Volumen propio de la voz (no cambia el volumen general del teléfono). |
| Velocidad de la voz | Entre 0.70x y 1.30x. |
| Pitido antes de la voz | Tono corto de aviso antes de hablar. |
| Repetir el aviso | Dice la frase dos veces. |
| Avisar aunque no haya nombre | Si Yape no trae el nombre, igual dice el monto. |
| Mantener activo en segundo plano | Servicio en primer plano para que Android no detenga la app. |

### Modo negocio

Para negocios con muchos yapeos seguidos, activa **Modo negocio (avisos rápidos)**. Usa frases
cortas del tipo *“Yape de Juan Pérez, veinticinco con cincuenta”*, desactiva el pitido y la
repetición, y pone la voz a 1.3x. Así la cola de voz puede seguir el ritmo de pagos frecuentes.

La voz se reproduce de una en una. Si el volumen de pagos supera lo que el teléfono puede hablar
(por ejemplo, decenas por minuto), ningún aviso de voz puede decirlos todos a la vez; en ese caso
conviene usar el historial y el último pago en pantalla como respaldo.

### Fabricantes que cierran apps en segundo plano

Además de quitar la restricción de batería, revisa:

- **Xiaomi / Redmi / POCO:** activa *Autostart* y pon el ahorro de batería en
  *Sin restricciones* para YapeVoz.
- **Huawei / Honor:** permite la ejecución en segundo plano en
  *Ajustes → Batería → Inicio de apps*.
- **Samsung:** quita YapeVoz de *Apps en suspensión*.
- **Oppo / Realme / OnePlus:** permite la actividad en segundo plano y el autoarranque.

---

## Cómo funciona

```
Notificación de Yape
        │
        ▼
YapeNotificationListenerService   (Android entrega el texto)
        │
        ▼
YapeParser                        (detecta “Recibiste S/ …” e ignora lo demás)
        │
        ├── PaymentHistoryStore     (historial local)
        ├── RawNotificationStore    (diagnóstico local)
        └── SpeechPhraseBuilder
                │
                ▼
        SpeechController            (TextToSpeech en español + pitido)
```

- El paquete oficial de Yape es `com.bcp.innovacxion.yapeapp`. La app también vigila
  `com.bcp.yape` y `pe.com.bcp.yape`, y permite editar la lista desde **Paquetes vigilados**.
- Las notificaciones de grupo, las notificaciones fijas (ongoing) y las que tienen más de
  5 minutos se descartan.
- Se evita repetir el mismo nombre y monto dentro de una ventana de 10 segundos.
- El historial guarda hasta 300 pagos y el diagnóstico hasta 50 notificaciones.

## Privacidad

- No hay permiso `INTERNET` en el manifiesto.
- No se usan analytics, cuentas ni servidores.
- El historial y el diagnóstico se guardan en `SharedPreferences` locales y se pueden borrar
  desde la propia app.

---

## Compilar desde el código fuente

Requisitos:

- JDK 17.
- Android SDK con `platforms;android-34` y `build-tools;34.0.0`.
- Gradle 8.7 (el wrapper incluido se encarga).

En Windows:

```bat
gradlew.bat assembleDebug
```

En macOS/Linux:

```bash
./gradlew assembleDebug
```

El APK queda en:

```
app/build/outputs/apk/debug/app-debug.apk
```

Para ejecutar las pruebas unitarias del analizador y de la conversión de números:

```bat
gradlew.bat testDebugUnitTest
```

Si el SDK está en otra ruta, crea `local.properties`:

```properties
sdk.dir=C:/ruta/a/Android/Sdk
```

## Estructura del proyecto

```
app/src/main/java/com/yapevoz/app/
├── MainActivity.kt                  Pantalla principal, permisos y ajustes
├── AppConfig.kt                     Acciones de broadcast y etiqueta de log
├── data/                            Ajustes, historial y registro de diagnóstico
├── domain/                          Parser, formatos y conversión de números a español
├── service/                         Listener de notificaciones, TTS y servicio en primer plano
├── ui/                              Historial y diagnóstico
└── util/                            Comprobación de permisos

app/src/test/java/com/yapevoz/app/domain/
└── …                                Pruebas unitarias con JUnit 4
```

## Limitaciones

- Solo funciona si el teléfono recibe la notificación de Yape. Si Yape está silenciado o el
  sistema bloquea sus notificaciones, no hay nada que leer.
- El formato del texto depende de Yape. Si una actualización cambia el mensaje, revisa el
  **Diagnóstico** y ajusta el analizador (`YapeParser.kt`).
- No se puede probar el flujo real sin un teléfono con Yape y acceso a notificaciones.
- Si publicas la app en Google Play, revisa las políticas sobre acceso a notificaciones y
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; normalmente se requiere justificar el uso.
