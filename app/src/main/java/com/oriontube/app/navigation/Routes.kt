package com.oriontube.app.navigation

object Routes {
    // Pestañas principales
    const val HOME = "home"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"

    // Búsqueda comparte la barra inferior con las pestañas principales
    const val SEARCH = "search"
    const val CHANNEL = "channel/{channelUrl}"
    const val PLAYLIST = "playlist/{playlistId}"

    fun playlist(id: Long): String = "playlist/$id"

    // Subpantallas de Configuración
    const val SETTINGS_STREAMING = "settings/streaming"
    const val SETTINGS_DOWNLOAD = "settings/download"
    const val SETTINGS_CACHE = "settings/cache"
    const val SETTINGS_MODES = "settings/modes"
    const val SETTINGS_PERSONALIZATION = "settings/personalization"
    const val SETTINGS_ACCOUNT = "settings/account"
    const val SETTINGS_REPORT = "settings/report"
}

/** La búsqueda pertenece visualmente a Inicio; las subpantallas de ajustes conservan su diseño. */
fun bottomTabForRoute(route: String?): String? = when (route) {
    Routes.HOME, Routes.SEARCH -> Routes.HOME
    Routes.LIBRARY -> Routes.LIBRARY
    Routes.DOWNLOADS -> Routes.DOWNLOADS
    Routes.SETTINGS -> Routes.SETTINGS
    else -> null
}
