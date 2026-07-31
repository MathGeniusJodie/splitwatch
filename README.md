# Splitwatch

A speedrun split timer for Android. Tap anywhere to split; deltas are coloured against your
personal best, LiveSplit style.

## What it does

- **Routes** — an ordered list of named splits per game and category, with its own personal best,
  gold segments, and attempt history.
- **Full-screen tap to split** — everything above the button bar is the split target, so there is
  nothing to aim at mid-run. A haptic tick confirms each split; there is deliberately no ripple.
- **LiveSplit-style comparison** — each split shows its delta against your PB, coloured by the
  four-way ahead/behind × gaining/losing scheme, with gold for a best-ever segment. The current
  split counts its loss up live once the clock passes your PB's time for it.
- **Segment and total times side by side** — every split lists how long that segment alone took
  next to the clock reading it ended on. Splits not yet run preview your PB for both, so the
  segment column doubles as the pace to keep.
- **Undo and skip** — undo reopens the last split; skip leaves one untimed so its time folds into
  the next. The final split ends the run and so cannot be skipped.
- **Sum of Best** — the theoretical best run, shown once every segment has a gold.

## Behaviour worth knowing

- A finished run is banked **the moment the clock stops**, so a personal best never depends on a
  follow-up tap. The tradeoff is that undo reaches back only as far as the final split.
- **Resetting an unfinished run still banks the attempt**, including any gold segments it set, as
  in LiveSplit. Backing out of the timer instead discards the run, with a confirmation.
- A brand-new route lights up **entirely gold** on its first completed run: a segment with no
  recorded gold is being run for the first time, so it is its own best. Deltas and colours only
  become meaningful from the second completed run.
- **Editing a route keeps your times.** Every time is recorded against the split it belongs to, so
  renaming, reordering, adding and removing splits all leave the other splits' times alone. A
  removed split's time is not lost either: the split that now measures across its ground takes it
  on, the way a skipped split's time does, so the PB still adds up to a run that happened.
- The screen is kept awake the whole time the timer screen is open. A run lives in memory only, so
  it does not survive the process being killed.

## Building

Requires JDK 17+ and the Android SDK (compileSdk 37).

```
./gradlew :app:assembleDebug        # APK at app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest    # unit tests
```

`local.properties` is not committed; point it at your SDK:

```
sdk.dir=/path/to/Android/Sdk
```

## Design notes

The stopwatch is a sealed `TimerState` (`Ready` / `Running` / `Paused` / `Finished`) with
transitions written as pure functions of the state and the clock, so the whole state machine —
including pause accounting — is tested without a device or an emulator. `TimerViewModel` takes its
clock as a parameter and is otherwise just persistence around those transitions.

Timing uses `SystemClock.elapsedRealtime()`, so a run is immune to the wall clock being changed or
to a time sync landing mid-attempt.

Deltas are measured against a snapshot of the route taken when the run started, not the live
record. Because finishing banks the run immediately, comparing against stored data would report
every split of a just-finished PB as dead even.

Skipped splits are represented as a distinct `SplitOutcome`, so a skip cannot carry a time. A
segment's duration is only well defined when both it and the split before it were timed; elsewhere
it is `null` rather than a misleading number.

Times are stored as the span each split measured, on the segment itself, rather than as clock
readings in a run beside the segments. A duration means the same thing wherever its split ends up,
so the route can be edited without any time needing to be recomputed or thrown away, and there is
no second list left to fall out of step with the segments. The PB total is not stored at all: it is
the spans added up, which is why removing the last split shortens it and adding a split at the
finish leaves it unknown until something completes the new route.
