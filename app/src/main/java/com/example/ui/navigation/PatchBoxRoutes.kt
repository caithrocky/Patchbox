package com.example.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

object PatchBoxRoutes {
    const val DASHBOARD = "dashboard"
    const val LIBRARY = "library"
    const val RELEASES = "releases"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{fullName}"

    fun detailRoute(fullName: String): String = "detail/${Uri.encode(fullName)}"
}

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    TODAY(
        route = PatchBoxRoutes.DASHBOARD,
        label = "Today",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_today"
    ),
    LIBRARY(
        route = PatchBoxRoutes.LIBRARY,
        label = "Library",
        selectedIcon = Icons.Rounded.Apps,
        unselectedIcon = Icons.Outlined.Apps,
        testTag = "nav_library"
    ),
    RELEASES(
        route = PatchBoxRoutes.RELEASES,
        label = "Releases",
        selectedIcon = Icons.Rounded.NewReleases,
        unselectedIcon = Icons.Outlined.NewReleases,
        testTag = "nav_releases"
    ),
    SETTINGS(
        route = PatchBoxRoutes.SETTINGS,
        label = "Settings",
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_settings"
    )
}
