# ==============================================================================
# Reglas de R8 / ProGuard para ScreenRecorder
# ==============================================================================

# 1. Conservar clases de datos y enums de configuración para la serialización JSON
# (Previene que R8 renombre valores de enums como VideoCodec, Resolution, BitrateMode, H264Profile, etc.)
-keep class com.exul.screenrecorder.data.** { *; }
-keepclassmembers enum com.exul.screenrecorder.data.** { *; }

# 2. Conservar modelos de datos del selector de códecs CodecCompat
# (Garantiza que la caché JSON en SharedPreferences conserve nombres de claves exactos)
-keep class com.exul.screenrecorder.codec.EncoderChoice { *; }
-keep class com.exul.screenrecorder.codec.CompatRequest { *; }
-keep class com.exul.screenrecorder.codec.CompatReport { *; }

# 3. Conservar componentes del Manifest (Servicios, Receivers y Actividades)
-keep public class com.exul.screenrecorder.service.RecordingService
-keep public class com.exul.screenrecorder.service.RecordingTileService
-keep public class com.exul.screenrecorder.MainActivity
-keep public class com.exul.screenrecorder.ProjectionRequestActivity

# 4. Conservar bibliotecas de Compose y Kotlin Coroutines
-dontwarn androidx.compose.**
-dontwarn kotlinx.coroutines.**
