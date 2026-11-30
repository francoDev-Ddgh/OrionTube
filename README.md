# OrionTube

Cliente Android en desarrollo con Kotlin, Compose, NewPipe Extractor y Media3.

## Licencia

OrionTube se distribuye bajo la GNU General Public License, versión 3 (GPL-3.0-only); véase [LICENSE](LICENSE). Utiliza NewPipe Extractor y otras dependencias con sus respectivas licencias y avisos, que deben revisarse antes de distribuir binarios.

## Compilación release en GitHub Actions

El flujo `Android Release` se ejecuta en cada push a `main` o manualmente. Usa JDK 17, Gradle 8.9 y genera una clave de firma **temporal nueva en cada ejecución**. El artefacto contiene solamente el APK release, con compresión máxima. Conserva el mapping de R8 por separado para diagnosticar fallos en publicaciones futuras. La clave se descarta: ese APK es únicamente para pruebas, no puede actualizarse sobre un APK firmado con otra clave y no debe usarse para publicar una versión estable. Para publicar se necesita una clave propia persistente y protegida.

La variante release usa optimización R8 y reducción de recursos. No se garantiza que el optimizador ni la reproducción funcionen hasta que se prueben en un dispositivo; consúltese [STREAMING_NOTAS.md](STREAMING_NOTAS.md).
