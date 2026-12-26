package com.example.glimpse.navigation

import androidx.navigation.NavController
import com.example.glimpse.ui.designsystem.MainTab

/** Switch between root tabs without stacking duplicates, restoring each tab's state. */
fun NavController.navigateToTab(tab: MainTab) {
    navigate(tab.route) {
        popUpTo(MainTab.Map.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
