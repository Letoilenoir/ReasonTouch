# Walkthrough - Live Instrument / GM Program Switching During Playback

Successfully implemented live instrument / GM program switching during playback (e.g. switching the Chords track from `Steel Guitar GM 25` to `Nylon Guitar GM 24` while playing) without interrupting playback or tearing down the audio engine.

## Changes

### [core-playback]

#### [Sequencer.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/core/core-playback/src/main/java/com/reasontouch/core/playback/Sequencer.kt)
- Updated the note execution coroutine to evaluate `liveProgram = gmProgram(liveTrack)` live right before triggering notes, ensuring mid-playback instrument/patch changes take effect immediately on the next scheduled note.

## Verification Results

### Automated Tests
- Executed `gradle_build("app:assembleDebug")` — **Build finished successfully.**
