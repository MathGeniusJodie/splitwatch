package dev.jodie.splitwatch.timer

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jodie.splitwatch.data.Route
import dev.jodie.splitwatch.data.RouteId
import dev.jodie.splitwatch.ui.SplitColors
import dev.jodie.splitwatch.ui.color
import dev.jodie.splitwatch.ui.formatClock
import dev.jodie.splitwatch.ui.formatDelta
import dev.jodie.splitwatch.ui.formatSplitTime

private const val NO_TIME = "–"

// The three numeric columns line up between the header and every split row, so their widths live
// in one place. Each is sized to its longest realistic reading in the monospace body style —
// "+12:05.3", "1:02:03" — since whatever they take is taken from the split name beside them.
private val DELTA_WIDTH = 66.dp
private val SEGMENT_WIDTH = 62.dp
private val TOTAL_WIDTH = 72.dp
private val COLUMN_GAP = 6.dp

@Composable
fun TimerScreen(
    routeId: RouteId,
    onBack: () -> Unit,
) {
    val viewModel: TimerViewModel = viewModel(
        factory = remember(routeId) { TimerViewModel.factory(routeId) },
    )
    val route by viewModel.route.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val comparison by viewModel.comparison.collectAsStateWithLifecycle()

    KeepScreenOn()

    val loadedRoute = route
    if (loadedRoute == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    var confirmingExit by remember { mutableStateOf(false) }
    // A finished run is already banked, so only an unfinished one is at risk of being lost.
    val unfinishedRun = state.isActive

    BackHandler(enabled = unfinishedRun) { confirmingExit = true }

    RunningTimer(
        route = loadedRoute,
        // Until a run starts there is no snapshot, so the live record is the thing to beat.
        comparison = comparison ?: loadedRoute,
        state = state,
        onBack = { if (unfinishedRun) confirmingExit = true else onBack() },
        onSplit = viewModel::startOrSplit,
        onSkip = viewModel::skip,
        onUndo = viewModel::undo,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onReset = viewModel::resetAndBank,
        onDone = viewModel::clearFinished,
    )

    if (confirmingExit) {
        AlertDialog(
            onDismissRequest = { confirmingExit = false },
            title = { Text("Leave this run?") },
            text = {
                Text(
                    "The attempt in progress will be thrown away, including any gold segments " +
                        "it has set.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingExit = false
                    viewModel.discard()
                    onBack()
                }) { Text("Discard run") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingExit = false }) { Text("Keep running") }
            },
        )
    }
}

@Composable
private fun RunningTimer(
    route: Route,
    comparison: Route,
    state: TimerState,
    onBack: () -> Unit,
    onSplit: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
) {
    val elapsedMs = liveElapsedMs(state)
    val outcomes = state.outcomes
    val rows = remember(comparison, outcomes, elapsedMs / 100, state) {
        buildSplitRows(comparison, outcomes, elapsedMs, isActive = state.isActive)
    }
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    // Follow the run down the list so the current split stays on screen without manual scrolling.
    LaunchedEffect(outcomes.size) {
        listState.animateScrollToItem((outcomes.size - 2).coerceAtLeast(0))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    // The attempt number names the run on screen, so it comes from the snapshot
                    // and stays put when finishing banks the attempt. The finished tally is a
                    // running total and ticks up as soon as it is earned.
                    text = "Attempt ${comparison.attempts + 1}  ·  ${route.completed} finished",
                    style = MaterialTheme.typography.labelMedium,
                    color = SplitColors.Muted,
                )
            }
        }

        // Everything above the control bar is one big split button.
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    // No ripple: a flash across the whole screen mid-run is a distraction. The
                    // split landing on the list, plus the haptic tick, is the confirmation.
                    indication = null,
                    enabled = state !is TimerState.Finished,
                    onClickLabel = if (state == TimerState.Ready) "Start run" else "Split",
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSplit()
                    },
                ),
        ) {
            SplitListHeader()
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                // Taps belong to the split button while a run is live; scrolling is for reviewing.
                userScrollEnabled = !state.isActive,
            ) {
                itemsIndexed(rows) { _, row -> SplitRowView(row) }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            ClockPanel(route = route, state = state, elapsedMs = elapsedMs, rows = rows)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        ControlBar(
            state = state,
            canSkip = outcomes.size < route.segments.lastIndex,
            onSkip = onSkip,
            onUndo = onUndo,
            onPause = onPause,
            onResume = onResume,
            onReset = onReset,
            onDone = onDone,
        )
    }
}

@Composable
private fun ClockPanel(route: Route, state: TimerState, elapsedMs: Long, rows: List<SplitRow>) {
    val lastComparable = rows.lastOrNull { it.isDone && it.deltaMs != null }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = formatClock(elapsedMs),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 56.sp,
            color = when {
                state is TimerState.Finished -> SplitColors.PersonalBest
                state is TimerState.Paused -> SplitColors.Muted
                else -> MaterialTheme.colorScheme.onBackground
            },
        )
        Text(
            text = lastComparable?.deltaMs?.let(::formatDelta) ?: " ",
            fontFamily = FontFamily.Monospace,
            fontSize = 20.sp,
            color = lastComparable?.comparison?.color() ?: SplitColors.Muted,
        )
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SummaryStat("Personal best", route.personalBest?.totalMs?.let(::formatClock))
            SummaryStat("Sum of best", route.sumOfBestMs?.let(::formatClock))
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String?) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = SplitColors.Muted)
        Text(
            text = value ?: NO_TIME,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ControlBar(
    state: TimerState,
    canSkip: Boolean,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            TimerState.Ready -> Text(
                text = "Tap anywhere to start",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                color = SplitColors.Muted,
                style = MaterialTheme.typography.bodyMedium,
            )

            is TimerState.Running -> {
                BarButton("Undo", Modifier.weight(1f), onUndo)
                BarButton("Skip", Modifier.weight(1f), onSkip, enabled = canSkip)
                BarButton("Pause", Modifier.weight(1f), onPause)
            }

            is TimerState.Paused -> {
                BarButton("Undo", Modifier.weight(1f), onUndo)
                BarButton("Reset", Modifier.weight(1f), onReset)
                BarButton("Resume", Modifier.weight(1f), onResume)
            }

            // The run was banked the moment it finished; this only clears it off the screen.
            is TimerState.Finished -> BarButton("Done", Modifier.weight(1f), onDone)
        }
    }
}

@Composable
private fun BarButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled) { Text(label) }
}

/** Names the two time columns, which are otherwise hard to tell apart at a glance. */
@Composable
private fun SplitListHeader() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.weight(1f))
        ColumnLabel("+/−", DELTA_WIDTH)
        ColumnLabel("Segment", SEGMENT_WIDTH)
        ColumnLabel("Time", TOTAL_WIDTH)
    }
}

@Composable
private fun ColumnLabel(text: String, width: Dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = SplitColors.Muted,
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun SplitRowView(row: SplitRow) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (row.isCurrent) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.name,
            style = MaterialTheme.typography.bodyLarge,
            color = when {
                row.isCurrent -> MaterialTheme.colorScheme.onSurface
                row.isDone -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> SplitColors.Muted
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TimeCell(
            text = row.deltaMs?.let(::formatDelta).orEmpty(),
            width = DELTA_WIDTH,
            color = row.comparison?.color() ?: SplitColors.Muted,
        )
        // How long this split took, kept a shade quieter than the total it feeds into.
        TimeCell(
            text = row.segmentLabel,
            width = SEGMENT_WIDTH,
            color = if (row.isDone) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                SplitColors.Muted
            },
        )
        TimeCell(
            text = row.timeLabel,
            width = TOTAL_WIDTH,
            color = if (row.isDone) {
                MaterialTheme.colorScheme.onSurface
            } else {
                SplitColors.Muted
            },
        )
    }
}

@Composable
private fun TimeCell(text: String, width: Dp, color: Color) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

/** One rendered line of the split list, with every comparison already resolved. */
private data class SplitRow(
    val name: String,
    val deltaMs: Long?,
    /** How long this split alone took, or the time to beat on a split not yet run. */
    val segmentLabel: String,
    /** Elapsed time from the start of the route to the end of this split. */
    val timeLabel: String,
    val comparison: SplitComparison?,
    val isCurrent: Boolean,
    val isDone: Boolean,
)

private val TimerState.isActive: Boolean
    get() = this is TimerState.Running || this is TimerState.Paused

private fun buildSplitRows(
    route: Route,
    outcomes: List<SplitOutcome>,
    elapsedMs: Long,
    isActive: Boolean,
): List<SplitRow> {
    val durations = outcomes.segmentDurations()
    return route.segments.mapIndexed { index, segment ->
        val pbSplit = route.pbSplitAt(index)
        when (val outcome = outcomes.getOrNull(index)) {
            is SplitOutcome.Timed -> {
                val delta = pbSplit?.let { outcome.cumulativeMs - it }
                val segmentMs = durations.getOrNull(index)
                SplitRow(
                    name = segment.name,
                    deltaMs = delta,
                    // A skip upstream leaves this split covering two segments, so its own
                    // duration is unknowable even though it was timed.
                    segmentLabel = segmentMs?.let(::formatSplitTime) ?: NO_TIME,
                    timeLabel = formatSplitTime(outcome.cumulativeMs),
                    comparison = classifySplit(
                        deltaMs = delta,
                        segmentMs = segmentMs,
                        pbSegmentMs = route.pbSegmentAt(index),
                        goldMs = segment.goldMs,
                    ),
                    isCurrent = false,
                    isDone = true,
                )
            }

            SplitOutcome.Skipped -> SplitRow(
                name = segment.name,
                deltaMs = null,
                segmentLabel = NO_TIME,
                timeLabel = NO_TIME,
                comparison = null,
                isCurrent = false,
                isDone = true,
            )

            null -> {
                val isCurrent = isActive && index == outcomes.size
                // Once the clock passes the PB's time for this split, show the loss as it grows.
                val liveLoss = pbSplit
                    ?.takeIf { isCurrent && elapsedMs > it }
                    ?.let { elapsedMs - it }
                SplitRow(
                    name = segment.name,
                    deltaMs = liveLoss,
                    // Both time columns preview the PB on a split not yet run: the pace to keep
                    // for this segment, and the clock reading it should end on.
                    segmentLabel = route.pbSegmentAt(index)?.let(::formatSplitTime) ?: NO_TIME,
                    timeLabel = pbSplit?.let(::formatSplitTime) ?: NO_TIME,
                    comparison = liveLoss?.let { SplitComparison.BehindLosing },
                    isCurrent = isCurrent,
                    isDone = false,
                )
            }
        }
    }
}

/** The clock reading, repainted every frame while the run is live. */
@Composable
private fun liveElapsedMs(state: TimerState): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state) {
        while (state is TimerState.Running) {
            withFrameMillis { now = SystemClock.elapsedRealtime() }
        }
    }
    return state.elapsedMs(now)
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
