# Implementation Plan: Trailing Ghost / Blank Bar Chip & Inspector Flow

Enhance the Piano Roll bar-inspector strip (`INSPECT:` row) across all pitched tone channels to render a trailing ghost/blank bar chip (`+ Bar N+1`), allowing users to open and populate the next empty bar directly from the strip.

## User Review Required

> [!IMPORTANT]
> **Specifications:**
> 1. **Trailing Ghost Bar Chip (`INSPECT:` row in `PianoRollScreen.kt`):**
   - Rendered only when `inspectorState.isPitched` is true (`activeTrackName != "DRUMS"`).
   - Appended as an extra item (`items(totalBars + 1)` where `barIdx == totalBars` is the ghost bar).
   - Styled distinctly with a subtle outlined/dashed border (`Color(0xFF38BDF8)` / `TEXT_DIM`) reading `Bar ${totalBars + 1}: +`.
2. **Blank Bar Inspector Flow:**
   - Tapping the ghost bar sets `activeBarToInspect = totalBars`.
   - When inspecting an unpopulated bar (`chordEvent == null`), inspector dialogs show header `(NEW)` or `(EMPTY)` and empty/default state.
   - Selecting a chord/voicing/style atomically commits the new bar via `addBar()` or saving a new `ChordEvent` at `barIndex = totalBars`, updating session `totalBars` and leaving existing bars untouched.
   - Closing without selection leaves the session untouched.

## Proposed Changes

### [feature-pianoroll] & [feature-chords]

#### [PianoRollScreen.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/PianoRollScreen.kt)
- Render trailing ghost bar chip in the `INSPECT:` row for pitched channels.
- Handle unpopulated bar inspection (`chordEvent == null`) and commit actions.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
