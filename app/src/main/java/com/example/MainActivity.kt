package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.editor.EditorScreen
import com.example.ui.editor.EditorViewModel
import com.example.ui.export.ExportScreen
import com.example.ui.export.ExportViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.theme.FrameForgeTheme
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class EditorRoute(val projectId: String)

@Serializable
data class ExportRoute(val projectId: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FrameForgeTheme(darkTheme = true) {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute
                ) {
                    composable<HomeRoute> {
                        val homeViewModel: HomeViewModel = viewModel()
                        HomeScreen(
                            viewModel = homeViewModel,
                            onOpenEditor = { projectId ->
                                navController.navigate(EditorRoute(projectId))
                            }
                        )
                    }

                    composable<EditorRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<EditorRoute>()
                        val editorViewModel: EditorViewModel = viewModel()
                        EditorScreen(
                            projectId = route.projectId,
                            viewModel = editorViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onNavigateToExport = { projectId ->
                                navController.navigate(ExportRoute(projectId))
                            }
                        )
                    }

                    composable<ExportRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ExportRoute>()
                        val exportViewModel: ExportViewModel = viewModel()
                        ExportScreen(
                            projectId = route.projectId,
                            viewModel = exportViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
