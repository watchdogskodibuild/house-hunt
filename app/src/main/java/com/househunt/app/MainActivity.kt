package com.househunt.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.househunt.app.ui.HouseDetailScreen
import com.househunt.app.ui.HouseEditScreen
import com.househunt.app.ui.HouseHuntTheme
import com.househunt.app.ui.HouseListScreen
import com.househunt.app.ui.normalizeUrl

class MainActivity : ComponentActivity() {

    /** A listing link shared into the app, waiting to be opened. */
    private var sharedUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            HouseHuntTheme {
                App(sharedUrl = sharedUrl, onSharedHandled = { sharedUrl = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        sharedUrl = normalizeUrl(text)
    }
}

@Composable
private fun App(sharedUrl: String?, onSharedHandled: () -> Unit) {
    val vm: HouseViewModel = viewModel()
    val nav = rememberNavController()
    // Guard against double taps popping the last screen.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }

    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            nav.navigate("edit/new?url=${Uri.encode(sharedUrl)}")
            onSharedHandled()
        }
    }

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
        composable(
            "edit/{id}?url={url}",
            arguments = listOf(
                navArgument("url") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val id = entry.arguments?.getString("id")?.takeIf { it != "new" }
            HouseEditScreen(
                vm = vm,
                id = id,
                importUrl = entry.arguments?.getString("url"),
                onDone = back,
            )
        }
    }
}
