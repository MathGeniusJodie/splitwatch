package dev.jodie.splitwatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dev.jodie.splitwatch.data.RouteId
import dev.jodie.splitwatch.routes.RouteEditScreen
import dev.jodie.splitwatch.routes.RouteListScreen
import dev.jodie.splitwatch.timer.TimerScreen
import dev.jodie.splitwatch.ui.SplitwatchTheme
import kotlinx.serialization.Serializable

@Serializable
private data object RouteList

@Serializable
private data class Timer(val routeId: String)

@Serializable
private data class RouteEditor(val routeId: String? = null)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SplitwatchTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SplitwatchApp()
                }
            }
        }
    }
}

@Composable
private fun SplitwatchApp() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = RouteList) {
        composable<RouteList> {
            RouteListScreen(
                onOpenRoute = { navController.navigate(Timer(it.value)) },
                onCreateRoute = { navController.navigate(RouteEditor()) },
                onEditRoute = { navController.navigate(RouteEditor(it.value)) },
            )
        }
        composable<Timer> { entry ->
            TimerScreen(
                routeId = RouteId(entry.toRoute<Timer>().routeId),
                onBack = { navController.popBackStack() },
            )
        }
        composable<RouteEditor> { entry ->
            RouteEditScreen(
                routeId = entry.toRoute<RouteEditor>().routeId?.let(::RouteId),
                onDone = { navController.popBackStack() },
            )
        }
    }
}
