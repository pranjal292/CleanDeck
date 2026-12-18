package com.personal.cleandeck.ui.navigation

enum class TopTab(val route: String, val label: String) {
    MEDIA("media", "Media"),
    WHATSAPP("whatsapp", "WhatsApp"),
    SETTINGS("settings", "Settings")
}

object Routes {
    const val PERMISSIONS = "permissions"
}
