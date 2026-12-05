# Cómo instalar y usar YapeVoz en tu teléfono

> YapeVoz es solo para **Android** (iPhone no permite que una app lea las notificaciones de otra).
> El APK que se genera es de prueba (debug), sirve para instalarlo y usarlo en tu teléfono.

---

## 1. Consigue el APK

Cuando termine la compilación, el archivo estará en:

```
app/build/outputs/apk/debug/app-debug.apk
```

También se copiará una versión con nombre fácil de encontrar en la raíz del proyecto:

```
YapeVoz.apk
```

Si quieres compilarlo tú mismo, en la carpeta del proyecto ejecuta:

```bat
gradlew.bat assembleDebug
```

---

## 2. Pasa el APK al teléfono

Elige una opción:

### Opción A: cable USB (recomendada)

1. Conecta el teléfono a la PC con el cable USB.
2. En el teléfono, baja la pantalla de notificaciones y elige **Transferir archivos** (MTP).
3. En la PC abre el teléfono y entra a **Descargas** (o `Download`).
4. Copia `YapeVoz.apk` dentro de **Descargas**.

### Opción B: sin cable

1. Sube `YapeVoz.apk` a Google Drive, Telegram o WhatsApp (envíalo a ti mismo).
2. En el teléfono descarga el archivo y guárdalo en **Descargas**.

### Opción C: con ADB (si tienes Android SDK)

```bat
adb install -r YapeVoz.apk
```

---

## 3. Instala el APK

1. En el teléfono abre **Archivos** o **Administrador de archivos** y entra a **Descargas**.
2. Toca `YapeVoz.apk`.
3. Si Android avisa que no puede instalar apps desconocidas:
   - Toca **Ajustes** o **Permitir**.
   - Activa **Permitir desde esta fuente** para la app de archivos o el navegador que estés usando.
   - Vuelve y toca **Instalar**.
4. Si Google Play Protect muestra un aviso, elige **Instalar de todos modos**. Es normal porque el
   APK no viene de Play Store.
5. Toca **Abrir**.

---

## 4. Primer inicio: activa el acceso a notificaciones

Esto es lo más importante. Sin este permiso, Android no deja leer las notificaciones de Yape.

1. Abre **YapeVoz**.
2. Toca el botón **Activar acceso**.
3. Se abrirá la pantalla de **Acceso a notificaciones** de Android.
4. Busca **YapeVoz** en la lista y activa el interruptor.
5. Confirma con **Permitir**.
6. Vuelve a YapeVoz con la flecha de atrás.

El estado debe cambiar a:

> **Escuchando yapeos en tiempo real** — insignia **ACTIVO**

Si sigue diciendo “Falta activar el acceso”, revisa que el interruptor de YapeVoz esté encendido
y vuelve a entrar a la app.

---

## 5. Quita la restricción de batería

Android puede dormir la app cuando apagas la pantalla. Para evitarlo:

1. En YapeVoz toca **Quitar restricción de batería**.
2. Toca **Abrir ajustes**.
3. Elige **Sin restricciones** o **Permitir**.
4. Vuelve a YapeVoz.

---

## 6. Mantén activo el servicio

1. Deja encendido **Mantener activo en segundo plano**.
2. Acepta el permiso de notificaciones si Android lo pide (Android 13 o superior).
3. Verás una notificación fija que dice **“YapeVoz está activo”**. No la borres: es la que mantiene
   el servicio funcionando con la pantalla apagada.

---

## 7. Prueba la voz

1. En YapeVoz baja hasta **Avisos de voz**.
2. Toca **Probar con un texto de ejemplo**.
3. Debe aparecer el texto:

   > **Recibiste S/ 25.50 de Juan Pérez**

4. Toca **Probar**.
5. Debe sonar un pitido y luego la voz:

   > “Llegó un yapeo de Juan Pérez por veinticinco soles con cincuenta céntimos.”

Si no suena:

- Sube el volumen multimedia del teléfono.
- Revisa que **Voz activada** esté encendido.
- Instala una voz en español: **Ajustes → Accesibilidad → Salida de texto a voz → Motor de voz**,
  y descarga el idioma español.
- Verifica que el teléfono no esté en silencio.

---

## 8. Prueba con un Yape real

1. Pide a alguien que te yapee **S/ 0.10** (o haz una compra pequeña).
2. Puedes bloquear la pantalla.
3. Debe sonar el pitido y la voz con el nombre y el monto.

La primera vez puede tardar un segundo más porque Android inicia el motor de voz.

---

## 9. Ajustes que puedes cambiar

| Ajuste | Qué hace |
| --- | --- |
| Voz activada | Apaga o enciende los avisos hablados. |
| Volumen de la voz | Volumen solo para YapeVoz. |
| Velocidad de la voz | De 0.70x a 1.30x. |
| Pitido antes de la voz | Tono corto para llamar tu atención. |
| Repetir el aviso | Dice la frase dos veces. |
| Avisar aunque no haya nombre | Si Yape no manda el nombre, igual dice el monto. |
| Mantener activo en segundo plano | Evita que Android detenga el servicio. |

---

## 10. Si el teléfono es Xiaomi, Redmi, POCO, Samsung, Huawei u Oppo

Además de quitar la restricción de batería:

- **Xiaomi / Redmi / POCO:** Ajustes → Apps → YapeVoz → **Autostart** activado y **Ahorro de
  batería** en **Sin restricciones**.
- **Samsung:** Ajustes → Batería → **Apps en suspensión** → quita YapeVoz.
- **Huawei / Honor:** Ajustes → Batería → **Inicio de apps** → YapeVoz en **Administrar
  manualmente**, con las tres opciones activadas.
- **Oppo / Realme / OnePlus:** Ajustes → Batería → **Optimización de batería** → YapeVoz →
  **No optimizar**, y permite el autoarranque.

---

## 11. Cómo saber si está funcionando

En YapeVoz:

- La tarjeta de estado debe decir **Escuchando yapeos en tiempo real** con la insignia **ACTIVO**.
- La notificación **“YapeVoz está activo”** debe seguir en la barra de notificaciones.
- En **Diagnóstico** aparecerá el texto original de cada notificación de Yape. Si aparece
  “No interpretado”, copia ese texto y revisa el formato.
- En **Historial** aparecerán los pagos detectados.

---

## 12. Problemas comunes

### No aparece nada en Diagnóstico

- El acceso a notificaciones no está activo. Vuelve a **Activar acceso**.
- Las notificaciones de Yape están bloqueadas. Revisa Ajustes → Apps → Yape → Notificaciones.
- El paquete de Yape cambió. En YapeVoz toca **Paquetes vigilados** y verifica que esté
  `com.bcp.innovacxion.yapeapp`.

### Llega la notificación pero dice “No interpretado”

Yape cambió el texto. Abre **Diagnóstico**, toca **Copiar todo** y revisa el texto. El analizador
está en:

```
app/src/main/java/com/yapevoz/app/domain/YapeParser.kt
```

Con el texto exacto se puede ajustar el formato.

### Habla pero se detiene cuando apagas la pantalla

- Vuelve a quitar la restricción de batería.
- Activa el autoarranque del fabricante (ver punto 10).
- Deja la notificación fija de YapeVoz.
- Revisa que **Mantener activo en segundo plano** siga encendido.

### No suena la voz

- Sube el volumen multimedia, no el volumen de llamadas.
- Revisa que el motor de texto a voz tenga español instalado.
- Desactiva el modo silencio y No molestar para YapeVoz.

### Quiero borrar los datos

- **Historial:** botón **Borrar historial**.
- **Diagnóstico:** botón **Limpiar registro**.
- Todo se guarda solo en el teléfono. La app no tiene permiso de Internet.

---

## 13. Desinstalar

Mantén presionado el icono de **YapeVoz** → **Información de la app** → **Desinstalar**.

Antes de desinstalar, apaga **Mantener activo en segundo plano** para que se detenga el servicio.
