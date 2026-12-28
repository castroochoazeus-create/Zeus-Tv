# Directrices de Desarrollo - Zeus TV

Este archivo contiene las directrices técnicas, de arquitectura y de calidad profesional que deben seguirse estrictamente en todas las modificaciones y adiciones de código en el proyecto Zeus TV.

## 1. Estándar de Código y Profesionalismo
- **Sin rastros de IA:** Todo el código debe ser limpio, idiomático (Kotlin moderno), bien documentado con KDoc cuando sea necesario, sin comentarios redundantes de IA, explicaciones superfluas en el código o bloques de código a medias.
- **Archivos completos:** Siempre que se modifique o cree un archivo, se debe proveer el archivo completo con todas sus implementaciones, imports y estructuras correctas.
- **Cero Regresiones / Errores:** Nunca se deben introducir nuevos errores, warnings de compilación, memory leaks o problemas de ciclo de vida. El código debe ser robusto y testeado mentalmente antes de entregarse.
- **Corrección técnica:** Si una petición del usuario u otro componente arquitectónico no es óptima, se debe corregir y proponer la solución profesional adecuada basada en estándares de la industria.

## 2. Reproducción de Video IPTV (Streaming de Alta Calidad)
Para garantizar una experiencia fluida, de alta calidad de imagen y excelente control de volumen en la preproducción y reproducción de listas y streams IPTV:
- **Motor de Reproducción:** Utilizar exclusivamente **Jetpack Media3 (ExoPlayer)** como reproductor multimedia estándar por su excelente rendimiento, soporte de streaming adaptativo (HLS, DASH, SmoothStreaming, RTSP) y optimización de hardware.
- **Optimización de Fluidez y Buffering:**
  - Configurar correctamente el `DefaultLoadControl` con tamaños de búfer óptimos para evitar cortes en transmisiones en vivo (Live Streams / IPTV).
  - Implementar aceleración por hardware (`MediaCodecVideoRenderer`) habilitada por defecto.
  - Gestionar adecuadamente el ciclo de vida del reproductor (`Player.release()`, pausa en `onStop`, reanudación en `onStart`) para evitar fugas de memoria y consumo innecesario de recursos.
- **Calidad de Imagen:**
  - Habilitar el escalado automático de video y manejo de relaciones de aspecto (`AspectRatioFrameLayout.RESIZE_MODE_ZOOM` o `FIT` según corresponda al contenido).
  - Soporte para decodificación HDR y optimizaciones de color cuando el hardware del dispositivo (Android TV / Box) lo soporte.
- **Control de Volumen y Audio:**
  - Integración nativa con `AudioManager` y gestión del volumen de flujo multimedia (`AudioManager.STREAM_MUSIC`).
  - Implementación opcional de normalización de audio o refuerzo de volumen si el stream de IPTV original presenta niveles muy bajos.
- **Navegación y Enfoque (D-pad / Android TV):**
  - Asegurar que los controles de reproducción (Play, Pause, Fast Forward, Rewind, Selector de Canales/Audio/Subtítulos) sean completamente accesibles mediante control remoto (D-pad) con estados de enfoque claros (`Modifier.focusable()` / `focusable(true)`).
