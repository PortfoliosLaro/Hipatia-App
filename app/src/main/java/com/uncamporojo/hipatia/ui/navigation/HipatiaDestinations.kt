package com.uncamporojo.hipatia.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.graphics.vector.ImageVector

object HipatiaRoutes {
    const val HOME = "home"
    const val CLUB = "club"
    const val CALENDAR = "calendar"
    const val LIBRARY = "library"
    const val POLL_CATALOG_PICKER = "poll_catalog_picker"
    const val PROFILE = "profile"
    const val ACHIEVEMENTS = "achievements"
    const val SETTINGS = "settings"
    const val CLUB_MANAGEMENT = "club_management"
}

/**
 * Pestañas principales de la barra inferior en el orden acordado:
 * 1. Inicio, 2. Club, 3. Calendario, 4. Biblioteca.
 */
enum class HipatiaTopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(
        route = HipatiaRoutes.HOME,
        label = "Inicio",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    CLUB(
        route = HipatiaRoutes.CLUB,
        label = "Club",
        selectedIcon = Icons.Filled.Forum,
        unselectedIcon = Icons.Outlined.Forum
    ),
    CALENDAR(
        route = HipatiaRoutes.CALENDAR,
        label = "Calendario",
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth
    ),
    LIBRARY(
        route = HipatiaRoutes.LIBRARY,
        label = "Biblioteca",
        selectedIcon = Icons.AutoMirrored.Filled.LibraryBooks,
        unselectedIcon = Icons.AutoMirrored.Outlined.LibraryBooks
    )
}
