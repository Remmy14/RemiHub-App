package com.alex.remihub

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Package imports
import com.alex.remihub.poolmonitor.SwimmingPoolScreen
import com.alex.remihub.race.RaceDayApp
import com.alex.remihub.plex.PlexDownloaderScreen
import com.alex.remihub.fieldwatch.FieldWatchScreen

@Composable
fun RemiHubApp() {
    val navController: NavHostController = rememberNavController()

    NavHost(navController = navController, startDestination = Screen.Main.route) {
        composable(Screen.Main.route) { MainScreen(navController) }
        composable(Screen.RaceDay.route) { RaceDayApp() }
        composable(Screen.Pool.route) { SwimmingPoolScreen() }
        composable(Screen.Plex.route) { PlexDownloaderScreen() }
        composable(Screen.FieldWatch.route) { FieldWatchScreen() }
    }
}

@Composable
fun MainScreen(navController: NavController) {
    val modules = listOf(
        ModuleTile("RaceDay", R.drawable.race_day_icon_162x162) {
            navController.navigate(Screen.RaceDay.route)
        },
        ModuleTile("Pool Monitor", R.drawable.pool_monitor_icon_162x162) {
            navController.navigate(Screen.Pool.route)
        },
        ModuleTile("Plex Downloader", R.drawable.plex) {
            navController.navigate(Screen.Plex.route)
        },
        ModuleTile("Field Watcher", R.drawable.field_watch_icon) {
            navController.navigate(Screen.FieldWatch.route)
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Bump down the logo a bit
        Spacer(modifier = Modifier.height(64.dp))

        // Logo Row
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.remihub_icon_162x162),
                contentDescription = "RemiHub Logo",
                modifier = Modifier
                    .size(96.dp)
                    .padding(end = 16.dp)
            )
            Text("RemiHub",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Tile Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(modules) { module ->
                // Image Tile
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .clickable { module.onClick() }
                        // .shadow(8.dp, RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = painterResource(id = module.imageRes),
                        contentDescription = module.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Bottom Layered Module Name
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0x99000000))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = module.title,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

data class ModuleTile(
    val title: String,
    val imageRes: Int,
    val onClick: () -> Unit
)

