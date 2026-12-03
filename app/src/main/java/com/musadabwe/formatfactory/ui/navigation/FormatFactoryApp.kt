package com.musadabwe.formatfactory.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.musadabwe.formatfactory.ui.screens.BatchScreen
import com.musadabwe.formatfactory.ui.screens.ConvertScreen
import com.musadabwe.formatfactory.ui.screens.GifScreen
import com.musadabwe.formatfactory.ui.screens.MergeScreen
import com.musadabwe.formatfactory.ui.screens.MetadataScreen
import com.musadabwe.formatfactory.ui.screens.MoreScreen
import com.musadabwe.formatfactory.ui.screens.TrimScreen
import com.musadabwe.formatfactory.ui.theme.FfBackground
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfSurface
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary

enum class FfDestination(
    val route: String,
    val label: String
) {
    CONVERT("convert", "CONVERT"),
    TRIM("trim", "TRIM"),
    MERGE("merge", "MERGE"),
    BATCH("batch", "BATCH"),
    MORE("more", "MORE")
}

@Composable
fun FormatFactoryApp() {
    val navController = rememberNavController()
    Scaffold(
        containerColor = FfBackground,
        bottomBar = { FfBottomBar(navController) }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = FfDestination.CONVERT.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(FfDestination.CONVERT.route) {
                ConvertScreen(onOpenGif = { navController.navigate("gif") })
            }
            composable(FfDestination.TRIM.route) { TrimScreen() }
            composable(FfDestination.MERGE.route) { MergeScreen() }
            composable(FfDestination.BATCH.route) { BatchScreen() }
            composable(FfDestination.MORE.route) {
                MoreScreen(onOpenMetadata = { navController.navigate("metadata") })
            }
            composable("gif") { GifScreen() }
            composable("metadata") { MetadataScreen() }
        }
    }
}

@Composable
fun FfBottomBar(navController: NavHostController, modifier: Modifier = Modifier) {
    val backStack by navController.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Surface first, then inset padding: the background extends behind
            // the system navigation bar while the tabs sit fully above it in
            // both button and gesture modes.
            .background(FfSurface)
            .navigationBarsPadding()
            .border(width = 1.dp, color = FfBorder)
            .padding(vertical = 8.dp)
    ) {
        FfDestination.entries.forEach { destination ->
            val selected = current == destination.route
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        navController.navigate(destination.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = destination.label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) FfTextPrimary else FfTextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .width(20.dp)
                        .height(2.dp)
                        .background(if (selected) FfTextPrimary else Color.Transparent)
                )
            }
        }
    }
}