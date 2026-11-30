package com.oriontube.app.data

data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val subscribers: String,
    val views: String,
    val published: String,
    val durationMs: Long,
    val colorA: Long,
    val colorB: Long,
    val thumbnailUrl: String? = null,
    val channelUrl: String? = null,
    val viewCount: Long = -1,
    val publishedAt: Long = 0,
    val channelAvatarUrl: String? = null,
)

/** Datos de ejemplo. Se reemplazan por los resultados reales de NewPipe Extractor. */
object DemoVideos {
    val all = listOf(
        VideoItem("demo1", "Cómo construir un cliente de streaming sin anuncios", "OrionDev", "120 K suscriptores", "1,2 M de vistas", "hace 3 días", 754_000, 0xFF1A73E8, 0xFF0B2A57),
        VideoItem("demo2", "Jetpack Compose: animaciones avanzadas en 15 minutos", "Código Claro", "48 K suscriptores", "320 K vistas", "hace 1 semana", 912_000, 0xFF00897B, 0xFF004D40),
        VideoItem("demo3", "Lo-fi para programar toda la noche", "Estudio Nocturno", "2,4 M suscriptores", "8,9 M de vistas", "hace 2 meses", 3_600_000, 0xFF5E35B1, 0xFF311B92),
        VideoItem("demo4", "Media3 vs reproductor propio: ¿qué conviene?", "OrionDev", "120 K suscriptores", "86 K vistas", "hace 5 días", 628_000, 0xFFF4511E, 0xFFBF360C),
        VideoItem("demo5", "Documental: la historia de las redes de streaming", "Archivo Digital", "910 K suscriptores", "2,1 M de vistas", "hace 1 año", 2_745_000, 0xFF3949AB, 0xFF1A237E),
        VideoItem("demo6", "Cinco trucos de Android que no conocías", "TecnoMinuto", "530 K suscriptores", "640 K vistas", "hace 12 horas", 421_000, 0xFF039BE5, 0xFF01579B),
    )
}
