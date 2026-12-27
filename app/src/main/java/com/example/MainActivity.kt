package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.gallery.GalleryScreen
import com.example.ui.studio.StudioScreen
import com.example.ui.theme.TrazoLibreTheme
import com.example.viewmodel.GalleryViewModel
import com.example.viewmodel.StudioViewModel

const val ROUTE_GALLERY = "gallery"
const val ROUTE_STUDIO = "studio/{projectId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TrazoLibreTheme(darkTheme = true) {
                val navController = rememberNavController()

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_GALLERY
                ) {
                    composable(ROUTE_GALLERY) {
                        val galleryViewModel: GalleryViewModel = viewModel()
                        GalleryScreen(
                            viewModel = galleryViewModel,
                            onOpenProject = { projectId ->
                                navController.navigate("studio/$projectId") {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(
                        route = ROUTE_STUDIO,
                        arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
                        val studioViewModel: StudioViewModel = viewModel()
                        StudioScreen(
                            projectId = projectId,
                            viewModel = studioViewModel,
                            onNavigateBack = {
                                if (navController.currentBackStackEntry?.destination?.route == ROUTE_STUDIO) {
                                    navController.popBackStack()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
