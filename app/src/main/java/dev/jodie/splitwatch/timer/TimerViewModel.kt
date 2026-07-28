package dev.jodie.splitwatch.timer

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.jodie.splitwatch.data.CompletedRun
import dev.jodie.splitwatch.data.Route
import dev.jodie.splitwatch.data.RouteId
import dev.jodie.splitwatch.data.RouteRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Drives one route's stopwatch.
 *
 * A finished run is banked the instant the clock stops, so a personal best is never one forgotten
 * tap away from being lost. The cost is that undo only reaches back as far as the final split —
 * once that split lands, the attempt is committed. Resetting an unfinished run also banks it, so
 * gold segments set during an abandoned attempt still count, as they do in LiveSplit.
 */
class TimerViewModel(
    private val repository: RouteRepository,
    private val routeId: RouteId,
    /**
     * The monotonic clock the run is measured against.
     *
     * `elapsedRealtime` rather than wall time, so the run is immune to the clock being changed or
     * to a network time sync landing mid-attempt.
     */
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {

    val route: StateFlow<Route?> = repository.route(routeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _state = MutableStateFlow<TimerState>(TimerState.Ready)
    val state: StateFlow<TimerState> = _state.asStateFlow()

    private val _comparison = MutableStateFlow<Route?>(null)

    /**
     * The route as it stood when the current attempt began, or null when nothing is running.
     *
     * Deltas and gold segments are measured against this snapshot rather than the live record.
     * Finishing banks the run straight away, so by the time the final splits are on screen the
     * stored personal best *is* this run — comparing against it would report every split as dead
     * even and hide the very result the runner just earned.
     */
    val comparison: StateFlow<Route?> = _comparison.asStateFlow()

    /** The primary tap: starts the run, records a split, or resumes from a pause. */
    fun startOrSplit() {
        val segmentCount = route.value?.segments?.size ?: return
        val now = elapsedRealtime()
        val next = when (val current = _state.value) {
            TimerState.Ready -> {
                _comparison.value = route.value
                current.start(now)
            }
            is TimerState.Running -> current.split(now, segmentCount)
            is TimerState.Paused -> current.resume(now)
            is TimerState.Finished -> current
        }
        _state.value = next
        // Bank a completed run immediately, so a personal best never depends on a follow-up tap.
        if (next is TimerState.Finished) commit(next.progress, finalMs = next.totalMs)
    }

    /** Leaves the current split untimed and moves on. The final split cannot be skipped. */
    fun skip() {
        val segmentCount = route.value?.segments?.size ?: return
        _state.value = _state.value.skip(segmentCount)
    }

    /**
     * Reopens the most recent split.
     *
     * A finished run has already been banked, so there is nothing left to take back — undo is
     * available right up to the final split and no further.
     */
    fun undo() {
        _state.value = _state.value.undo()
    }

    fun pause() {
        _state.value = _state.value.pause(elapsedRealtime())
    }

    fun resume() {
        _state.value = _state.value.resume(elapsedRealtime())
    }

    /**
     * Abandons an unfinished run, banking the attempt and any gold segments it managed to set,
     * and returns the clock to zero.
     */
    fun resetAndBank() {
        when (val current = _state.value) {
            TimerState.Ready, is TimerState.Finished -> return
            is TimerState.Running -> commit(current.progress, finalMs = null)
            is TimerState.Paused -> commit(current.progress, finalMs = null)
        }
        backToReady()
    }

    /** Clears a finished run off the screen. It was banked the moment the clock stopped. */
    fun clearFinished() {
        if (_state.value is TimerState.Finished) backToReady()
    }

    /** Throws an unfinished attempt away without recording anything, including any golds it set. */
    fun discard() {
        backToReady()
    }

    private fun backToReady() {
        _state.value = TimerState.Ready
        // Drop the snapshot so the next attempt compares against the freshly banked record.
        _comparison.value = null
    }

    private fun commit(progress: RunProgress, finalMs: Long?) {
        val durations = progress.outcomes.segmentDurations()
        viewModelScope.launch {
            repository.update(routeId) { stored ->
                val segments = stored.segments.mapIndexed { index, segment ->
                    val duration = durations.getOrNull(index)
                    if (duration != null && (segment.goldMs == null || duration < segment.goldMs)) {
                        segment.copy(goldMs = duration)
                    } else {
                        segment
                    }
                }
                val previousBest = stored.personalBest
                val personalBest =
                    if (finalMs != null && (previousBest == null || finalMs < previousBest.totalMs)) {
                        CompletedRun(
                            splits = progress.outcomes.map {
                                (it as? SplitOutcome.Timed)?.cumulativeMs
                            },
                            totalMs = finalMs,
                        )
                    } else {
                        previousBest
                    }
                stored.copy(
                    segments = segments,
                    attempts = stored.attempts + 1,
                    completed = stored.completed + if (finalMs != null) 1 else 0,
                    personalBest = personalBest,
                )
            }
        }
    }

    companion object {
        fun factory(routeId: RouteId) = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as Application
                TimerViewModel(RouteRepository(application), routeId)
            }
        }
    }
}
