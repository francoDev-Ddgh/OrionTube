# Avisos de terceros

## NewPipe

OrionTube utiliza NewPipe Extractor como dependencia y ha adaptado los muxers de
contenedores de NewPipe (`Mp4FromDashWriter`, `Mp4DashReader`, `WebMWriter`,
`WebMReader`, `OggFromWebMWriter`, `DataReader` y `SharpStream`) para unir las
pistas de vídeo y audio descargadas de YouTube.

- Proyecto: https://github.com/TeamNewPipe/NewPipe
- Autor original de los muxers: kapodamy
- Licencia: GNU General Public License, versión 3 (GPL-3.0)
- Cambios locales: adaptación de paquetes, eliminación de metadatos Ogg que
  dependían de `StreamInfo`, y uso de un flujo de archivo local.

OrionTube se distribuye bajo GPL-3.0-only. Los archivos adaptados conservan su
origen y se distribuyen bajo los términos de la GPL versión 3.
