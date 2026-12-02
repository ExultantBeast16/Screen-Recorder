# ScreenRecorder 🎥

Aplicación nativa para Android de grabación de pantalla de alto rendimiento, diseñada con **Jetpack Compose (Material 3 Expressive)**, arquitectura multi-proceso resiliente y el motor dinámico de selección de códecs **CodecCompat**.

---

## 🚀 Requisitos del Sistema y Desarrollo

* **minSdk:** 29 (Android 10)
* **targetSdk:** 36 (Android 16 / HyperOS / Android 16 QPR)
* **compileSdk:** 37.2
* **Entorno IDE:** Android Studio (Ladybug / Meerkat 2024.2+ o superior)
* **JDK:** Java Development Kit (JDK) 17 / 21
* **Lenguaje:** Kotlin 2.1.0+ / Jetpack Compose BOM 2026.11.01

---

## 🛠️ Cómo Compilar

Desde la terminal o la consola de comandos de Android Studio en la raíz del proyecto:

### Compilación Debug (Desarrollo)
```bash
# Windows
gradlew.bat :app:assembleDebug

# Linux / macOS
./gradlew :app:assembleDebug
```

### Compilación Release (Optimizado)
```bash
# Windows
gradlew.bat :app:assembleDebug

# Linux / macOS
./gradlew :app:assembleRelease
```

El APK generado se encontrará en la ruta:
`app/build/outputs/apk/debug/app-debug.apk` o `app/build/outputs/apk/release/app-release.apk`.

---

## 🏗️ Arquitectura del Proyecto

El proyecto está diseñado bajo una arquitectura de proceso aislado para evitar pérdidas de grabación ante cierres del sistema:

1. **Proceso Principal UI (`com.exul.screenrecorder`):**
   - Interfaz gráfica moderna desarrollada 100% en Jetpack Compose Material 3 Expressive.
   - Estado de UI administrado mediante `MainViewModel`, respaldado por `SavedStateHandle` y `StateFlow`.
   - Navegación ligera por enum `Screen` (`MAIN`, `SETTINGS`, `COMPATIBILITY`) libre de sobrecarga.

2. **Proceso del Grabador Aislado (`:recorder` / `RecordingService`):**
   - Servicio en primer plano (*Foreground Service*) que ejecuta el proceso de grabación en un proceso de sistema independiente (`android:process=":recorder"`).
   - Garantiza la continuidad de la grabación incluso si la interfaz gráfica del usuario se cierra o es destruida por el sistema.
   - Sincronización IPC bidireccional mediante `BroadcastReceiver`s de bajo consumo y un monitor de pulso cardíaco de archivo (`rec.lock`) a 1 Hz.

3. **Motor de Selección de Códecs (`CodecCompat`):**
   - Detección inteligente del fabricante de SoC (`MediaTek`, `Snapdragon`, `Exynos`, `Google Tensor`, `Unisoc`, `Kirin`, `Xiaomi XRING`).
   - Ejecución de sondeo en vivo (*probe*) sobre `MediaCodecList.ALL_CODECS` que evalúa resoluciones, tasas de fotogramas (hasta 120 FPS) y rangos de bitrate soportados por el hardware.
   - Exportación ultra rápida mediante transferencias Kernel Zero-Copy (`FileChannel.transferTo`) guardando en `MediaStore.Video` (`Movies/ScreenRecorder`) sin dejar archivos temporales corruptos `.pending`.

---

## 🛡️ Permisos Requeridos y Justificación

| Permiso | Tipo | Justificación |
| :--- | :--- | :--- |
| `RECORD_AUDIO` | Peligroso (Runtime) | Necesario para capturar audio del micrófono y combinarlo con la mezcla del sistema. |
| `POST_NOTIFICATIONS` | Peligroso (Android 13+) | Permite mostrar la notificación persistente del servicio de grabación en primer plano. |
| `READ_MEDIA_VIDEO` | Peligroso (Android 13+) | Permite listar y visualizar las últimas grabaciones en la sección de recientes de la app. |
| `SYSTEM_ALERT_WINDOW` | Especial (Ajustes) | Requerido únicamente cuando la **cuenta regresiva** está activada (>0s) para superponer el contador flotante sobre otras apps. |
| `MANAGE_EXTERNAL_STORAGE` / `MediaStore` | Almacenamiento | Permite la escritura y exportación inmediata de archivos de video pesados en la carpeta pública `Movies/ScreenRecorder`. |

---

## ⚠️ Limitaciones Conocidas

- **Restricciones DRM / Contenido Protegido:** Aplicaciones bancarias, plataformas de streaming (Netflix, Disney+) o pantallas con la marca `FLAG_SECURE` se mostrarán en negro por políticas de protección del sistema Android.
- **Límites de Bitrate en Chips de Gama Entrada:** Dispositivos con procesadores Unisoc (como Spreadtrum T606) tienen un límite de codificación por hardware de 40 Mbps en AVC y 25 Mbps en HEVC. `CodecCompat` limita y ajusta automáticamente la tasa para prevenir cierres.

---

## 📸 Capturas de Pantalla

| Pantalla Principal | Ajustes de Grabación | Compatibilidad de Códecs |
| :---: | :---: | :---: |
| ![Pantalla Principal](docs/screenshots/main.png) | ![Ajustes de Grabación](docs/screenshots/settings.png) | ![Informe de Compatibilidad](docs/screenshots/compatibility.png) |
