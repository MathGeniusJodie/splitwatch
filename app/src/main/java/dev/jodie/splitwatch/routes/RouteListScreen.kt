package dev.jodie.splitwatch.routes

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.jodie.splitwatch.data.Route
import dev.jodie.splitwatch.data.RouteId
import dev.jodie.splitwatch.data.RouteRepository
import dev.jodie.splitwatch.ui.SplitColors
import dev.jodie.splitwatch.ui.formatClock
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class RouteListViewModel(private val repository: RouteRepository) : ViewModel() {
    val routes: StateFlow<List<Route>?> = repository.routes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as Application
                RouteListViewModel(RouteRepository(application))
            }
        }
    }
}

@Composable
fun RouteListScreen(
    onOpenRoute: (RouteId) -> Unit,
    onCreateRoute: () -> Unit,
    onEditRoute: (RouteId) -> Unit,
) {
    val viewModel: RouteListViewModel = viewModel(factory = RouteListViewModel.Factory)
    val routes by viewModel.routes.collectAsStateWithLifecycle()

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateRoute,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New route") },
            )
        },
    ) { padding ->
        val loaded = routes
        when {
            loaded == null -> Unit

            loaded.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No routes yet.\n\nCreate one with the splits for a run, then tap " +
                        "anywhere on the timer to start.",
                    textAlign = TextAlign.Center,
                    color = SplitColors.Muted,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 12.dp,
                    bottom = padding.calculateBottomPadding() + 88.dp,
                    start = 12.dp,
                    end = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(
                        text = "Routes",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
                items(loaded, key = { it.id.value }) { route ->
                    RouteCard(
                        route = route,
                        onOpen = { onOpenRoute(route.id) },
                        onEdit = { onEditRoute(route.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteCard(route: Route, onOpen: () -> Unit, onEdit: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${route.segments.size} splits  ·  ${route.attempts} attempts  ·  " +
                        "${route.completed} finished",
                    style = MaterialTheme.typography.labelMedium,
                    color = SplitColors.Muted,
                )
                route.personalBest?.let { best ->
                    Text(
                        text = "PB ${formatClock(best.totalMs)}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SplitColors.PersonalBest,
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Edit ${route.name}")
            }
        }
    }
}
