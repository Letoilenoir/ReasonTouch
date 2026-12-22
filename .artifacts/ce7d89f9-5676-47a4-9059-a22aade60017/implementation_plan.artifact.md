# Implementation Plan: Live Instrument / GM Program Switching During Playback

Implement live instrument / GM program switching during playback (e.g., switching the Chords track from `Steel Guitar GM 25` to `Nylon Guitar GM 24` while playing) without interrupting playback or tearing down the audio engine.

## User Review Required

> [!IMPORTANT]
> **Specifications:**
> 1. **Audit Sound Picker & `Sequencer.kt`:**
   - Sound picker updates track GM program via `setTrackGmProgram()` -> `repository.updateTrack()`.
   - `Sequencer.kt` previously evaluated `program = gmProgram(track)` once statically at scheduling time (`schedulePass`).
2. **Emit Live Channel-Scoped Program Change (`Sequencer.kt`):**
   - Evaluate `program` live inside the note execution coroutine using the live track fetched from `repository.getTracksForSession(sessionId).first()`.
   - Tapping an instrument card in the sound picker updates Room immediately, and the next scheduled note picks up the new GM program / patch dynamically.
3. **Invariants:**
   - Keep `muteTrack()` live muting, Room schema, `ProgressionAnalyzer`, and `PairingEngine` untouched.

## Proposed Changes

### [core-playback]

#### [Sequencer.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/core/core-playback/src/main/java/com/reasontouch/core/playback/Sequencer.kt)
- Update the pass coroutine to compute `liveProgram = gmProgram(liveTrack)` live right before calling `sf2Player.playNote()`.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
