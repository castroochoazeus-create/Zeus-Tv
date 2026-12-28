# Instrucciones del proyecto Zeus TV

Lee y aplica estas directrices en todo momento y antes de cada cambio en el proyecto.

## Enfoque de desarrollo
- Actúa como desarrollador Android senior: investiga el flujo existente, identifica la causa raíz y sigue los patrones del proyecto.
- Haz cambios pequeños y precisos, limitados a lo necesario para la petición. No modifiques otras funciones, pantallas o dependencias sin necesidad directa o indicación del usuario.
- Conserva los cambios existentes del usuario. Mantén el código Kotlin idiomático, completo y consistente con la arquitectura actual.
- No dejes rastros de IA, texto de planificación, comentarios redundantes, código provisional ni implementaciones a medias. Añade comentarios solo cuando aclaren una decisión no obvia.
- No introduzcas errores, advertencias nuevas, regresiones, fugas de recursos ni fallos de ciclo de vida. Ejecuta las comprobaciones Gradle pertinentes y comunica con claridad cualquier validación que no se haya podido completar.

## Reproducción de IPTV
- Usa Jetpack Media3 (ExoPlayer) como reproductor predeterminado. No incorpores ni sustituyas motores o dependencias de reproducción sin una necesidad técnica concreta.
- Prioriza reproducción fluida y estable de canales en vivo, incluidos canales deportivos. Ajusta el buffering al tipo de contenido y a la latencia esperada: evita cortes sin introducir demoras innecesarias al iniciar o cambiar canales.
- Aprovecha la decodificación por hardware y las capacidades de audio/vídeo disponibles en el dispositivo; no fuerces códecs ni funciones que el hardware no soporte.
- Conserva la proporción de imagen sin estirarla y elige el modo de ajuste adecuado al contenido. Maneja correctamente HLS, DASH y streams progresivos cuando estén disponibles.
- Gestiona el ciclo de vida del reproductor, el audio focus y los errores de reproducción; libera los recursos al cerrar el reproductor. Mantén los controles accesibles con D-pad/OK en Android TV, Google TV y proporciona estados de foco visibles.
- No escribas en logs URLs completas, credenciales ni otros datos sensibles del proveedor.

## Alcance y validación
- Antes de añadir una función, revisa las clases y utilidades existentes y reutilízalas cuando corresponda.
- Añade dependencias solo si son necesarias; evita cambios de arquitectura o refactorizaciones no solicitadas.
- Ejecuta el build y las pruebas específicas que cubran los cambios. No declares una reproducción o validación en dispositivo como verificada si no se probó realmente.
- Consulta también `app/src/main/assets/developer_guidelines.md` para las directrices técnicas existentes del proyecto.
