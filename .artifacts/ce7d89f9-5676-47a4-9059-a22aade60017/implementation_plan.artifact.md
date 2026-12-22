# Implementation Plan: Real-Time Channel Muting During Active Playback

Fix live channel muting during active playback so toggling `M` takes effect immediately (matching the real-time behavior of channel volume sliders) and cleans up active audio voices.

## User Review Required

> [!IMPORTANT]
> **Specifications:**
> 1. **Trace Volume vs. Mute Paths:**
   - Volume changes fetch `liveTrack.volume` live inside the playback coroutine just before triggering audio notes.
   - Mute checks previously only checked `track.muted` once at scheduling time and lacked immediate audio release.
2. **Wire Live Mute + Clean Release (`Sequencer.kt` & `PianoRollViewModel.kt`):**
   - Check `liveTrack.muted` live inside the scheduled note coroutine just before playing.
   - When `muteTrack()` is toggled to muted (`true`), immediately invoke `sf2Player.release()` and `drumSamplePlayer.release()` to instantly silence any sustaining notes or pads.
3. **Invariants:**
   - Zero Room schema changes.
   - `ProgressionAnalyzer` and `PairingEngine` untouched.

## Proposed Changes

### [core-playback] & [feature-pianoroll]

#### [Sequencer.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/core/core-playback/src/main/java/com/reasontouch/core/playback/Sequencer.kt)
- Query `repository.getTracksForSession(sessionId).first()` live inside the note execution coroutine to check `liveTrack.muted` before playing.

#### [PianoRollViewModel.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/PianoRollViewModel.kt)
- In `muteTrack()`, when a track is muted (`true`), immediately invoke `sf2Player.release()` and `drumSamplePlayer.release()` to clean up active audio voices.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
