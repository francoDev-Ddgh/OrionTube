# Streaming: implementación inicial (sin validar en dispositivo)

La búsqueda usa NewPipe Extractor y abre resultados en Media3. Se selecciona vídeo y audio HTTP progresivos separados hasta 720p; si no están disponibles se intenta un stream combinado y, después, HLS. Las URL se extraen al abrir cada vídeo. La interfaz muestra errores y permite reintentar con el botón de reproducción. Inicio y recomendaciones no contienen datos reales todavía. No hay cola, selector de calidad, subtítulos, PiP ni servicio de reproducción en segundo plano.

## Verificación necesaria

Este entorno no dispone de Android SDK, JDK 17 ni Gradle wrapper, por lo que no se compiló ni se probó la aplicación. Configura JDK 17 y Android SDK 35 y genera el wrapper compatible con AGP 8.7.3 (Gradle 8.9), sincroniza y ejecuta la variante debug. Comprueba búsqueda, reproducción, sonido, controles, navegación, cierre, errores, red y reproducción de directos en dispositivo. Los cambios de YouTube y la antigüedad de NewPipe Extractor v0.27.1 pueden impedir extraer o reproducir; actualizar y probar el extractor puede ser necesario. Las fuentes separadas pueden no estar disponibles o ser incompatibles en algunos dispositivos. Las versiones release/R8 no están verificadas.

El repositorio ya es público y utiliza NewPipe Extractor bajo GPL; revisa y cumple las obligaciones de licencia aplicables, incluida la licencia del proyecto, antes de continuar la distribución. No se ha subido ningún cambio al repositorio remoto.
