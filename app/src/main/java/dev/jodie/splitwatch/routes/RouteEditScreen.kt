package dev.jodie.splitwatch.routes

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.jodie.splitwatch.data.Route
import dev.jodie.splitwatch.data.RouteId
import dev.jodie.splitwatch.data.RouteRepository
import dev.jodie.splitwatch.data.Segment
import dev.jodie.splitwatch.data.withoutSegment
import dev.jodie.splitwatch.ui.SplitColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Collections

@Composable
fun RouteEditScreen(routeId: RouteId?, onDone: () -> Unit) {
    val viewModel: RouteEditViewModel = viewModel(
        factory = remember(routeId) { RouteEditViewModel.factory(routeId) },
    )
    var confirmingDelete by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDone) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = if (routeId == null) "New route" else "Edit route",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = { viewModel.save(onDone) },
                enabled = viewModel.canSave,
            ) { Text("Save") }
        }

        if (!viewModel.isLoaded) {
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Column
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = viewModel.name,
                onValueChange = { viewModel.name = it },
                label = { Text("Route name") },
                placeholder = { Text("Super Metroid Any%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Splits, in the order you hit them",
                style = MaterialTheme.typography.labelLarge,
                color = SplitColors.Muted,
            )

            viewModel.segments.forEachIndexed { index, segment ->
                SplitNameRow(
                    value = segment.name,
                    isFirst = index == 0,
                    isLast = index == viewModel.segments.lastIndex,
                    onValueChange = { viewModel.setSplitName(index, it) },
                    onMoveUp = { viewModel.move(index, -1) },
                    onMoveDown = { viewModel.move(index, 1) },
                    onRemove = { viewModel.removeSplit(index) },
                )
            }

            OutlinedButton(
                onClick = viewModel::addSplit,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Add split")
            }

            if (routeId != null) {
                TextButton(
                    onClick = { confirmingDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete route", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Delete this route?") },
            text = { Text("Its personal best, gold segments, and attempt history go with it.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    viewModel.delete(onDone)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SplitNameRow(
    value: String,
    isFirst: Boolean,
    isLast: Boolean,
    onValueChange: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.weight(1f),
        )
        Column {
            IconButton(onClick = onMoveUp, enabled = !isFirst, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
            }
            IconButton(onClick = onMoveDown, enabled = !isLast, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
            }
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Close, contentDescription = "Remove split")
        }
    }
}

class RouteEditViewModel(
    private val repository: RouteRepository,
    private val routeId: RouteId?,
) : ViewModel() {

    var name by mutableStateOf("")

    /**
     * The splits being edited, times and all.
     *
     * The editor moves whole segments around rather than a parallel list of names, so a split's
     * gold and personal-best time go wherever the split goes and cannot end up against the wrong
     * one.
     */
    var segments by mutableStateOf(listOf(Segment(name = "")))
        private set

    private var existing: Route? = null

    /**
     * False only while an existing route is still being read.
     *
     * Saving before the read lands would not find [existing] and would fork a duplicate route, so
     * the form stays hidden until there is something real to edit.
     */
    var isLoaded by mutableStateOf(routeId == null)
        private set

    val canSave: Boolean
        get() = isLoaded && name.isNotBlank() && segments.any { it.name.isNotBlank() }

    init {
        if (routeId != null) {
            viewModelScope.launch {
                repository.route(routeId).first()?.let { route ->
                    existing = route
                    name = route.name
                    segments = route.segments
                }
                isLoaded = true
            }
        }
    }

    fun setSplitName(index: Int, value: String) {
        segments = segments.toMutableList().also { it[index] = it[index].copy(name = value) }
    }

    fun addSplit() {
        segments = segments + Segment(name = "")
    }

    fun removeSplit(index: Int) {
        // A route must always offer at least one field to type into.
        segments = segments.withoutSegment(index).ifEmpty { listOf(Segment(name = "")) }
    }

    fun move(index: Int, offset: Int) {
        val target = index + offset
        if (target !in segments.indices) return
        segments = segments.toMutableList().also { Collections.swap(it, index, target) }
    }

    /**
     * Writes the route back.
     *
     * Every split keeps its gold and its personal-best time through a rename, a move, and the
     * addition or removal of any other split, because those times travel with the split itself.
     */
    fun save(onDone: () -> Unit) {
        var cleaned = segments.map { it.copy(name = it.name.trim()) }
        // An unnamed row is dropped rather than saved, and drops the same way the remove button
        // does, so a blank line left in the form costs no time either.
        for (index in cleaned.indices.reversed()) {
            if (cleaned[index].name.isEmpty()) cleaned = cleaned.withoutSegment(index)
        }
        if (name.isBlank() || cleaned.isEmpty()) return
        val previous = existing
        val route = Route(
            id = previous?.id ?: RouteId.random(),
            name = name.trim(),
            segments = cleaned,
            attempts = previous?.attempts ?: 0,
            completed = previous?.completed ?: 0,
        )
        viewModelScope.launch {
            repository.upsert(route)
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = routeId
        if (id == null) {
            onDone()
            return
        }
        viewModelScope.launch {
            repository.delete(id)
            onDone()
        }
    }

    companion object {
        fun factory(routeId: RouteId?) = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as Application
                RouteEditViewModel(RouteRepository(application), routeId)
            }
        }
    }
}
