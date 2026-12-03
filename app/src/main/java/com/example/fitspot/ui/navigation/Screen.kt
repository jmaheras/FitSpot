package com.example.fitspot.ui.navigation

import android.net.Uri

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Home : Screen("home")
    object Wardrobe : Screen("wardrobe")
    object Scan : Screen("scan")
    object Map : Screen("map?itemTitle={itemTitle}") {
        fun createRoute(itemTitle: String) = "map?itemTitle=${Uri.encode(itemTitle)}"
    }
    object Profile : Screen("profile")
    object Stores : Screen("stores")
    object Crop : Screen("crop")
}
