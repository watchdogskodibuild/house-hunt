package com.househunt.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.househunt.app.ui.HouseDetailScreen
import com.househunt.app.ui.HouseEditScreen
import com.househunt.app.ui.HouseHuntTheme
import com.househunt.app.ui.HouseListScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HouseHuntTheme {
                App()
            }
        }
    }
}

@Composable
private fun App() {
    val vm: HouseViewModel = viewModel()
    val nav = rememberNavController()
    // Guard against double taps popping the last screen.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }

    NavHost(navController = nav, startDestination = "list") {
        composable("list") {
            HouseListScreen(
                vm = vm,
                onOpen = { id -> nav.navigate("detail/$id") },
                onAdd = { nav.navigate("edit/new") },
            )
        }
        composable("detail/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            HouseDetailScreen(
                vm = vm,
                id = id,
                onBack = back,
                onEdit = { nav.navigate("edit/$id") },
            )
        }
        composable("edit/{id}") { entry ->
            val id = entry.arguments?.getString("id")?.takeIf { it != "new" }
            HouseEditScreen(
                vm = vm,
                id = id,
                onDone = back,
            )
        }
    }
}
