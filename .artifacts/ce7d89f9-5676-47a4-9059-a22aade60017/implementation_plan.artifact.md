# Implementation Plan: Top-Right Close ("✕") Button & No-Mutation Dismissal

Add a top-right Close ("✕") button with a `>= 48.dp` touch target to all Piano Roll channel inspector dialogs (`Chord`, `Bass`, `Lead`, `Pad`, `Drum`), ensuring zero state or database mutations upon dismissal, including reverting temporary uncommitted new-bar bar count expansions.

## User Review Required

> [!IMPORTANT]
> **Specifications:**
> 1. **Header Close Button (Top Right):**
   - In each inspector header row (`ChordInspectorDialog`, `BassInspectorDialog`, `LeadInspectorDialog`, `PadInspectorDialog`, `DrumInspectorDialog`), wrap the title in a `Row` with `SpaceBetween` and place a tappable `✕` button on the right with `Modifier.size(48.dp).clickable(onClick = onDismiss)` and `contentDescription = "Close inspector without saving"`.
2. **No-Mutation Dismissal Semantics:**
   - Tapping `✕` invokes `onDismiss()` immediately without writing pending changes.
   - If dismissed on a blank/uncommitted new bar (where no chord/notes exist), automatically clean up any temporary `totalBars` expansion so the Room database remains pristine.

## Proposed Changes

### [feature-chords] & [feature-pianoroll]

#### [ChordInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/ChordInspectorDialog.kt), [BassInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/BassInspectorDialog.kt), [LeadInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/LeadInspectorDialog.kt), [PadInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/PadInspectorDialog.kt), [DrumInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/components/DrumInspectorDialog.kt)
- Add header Row with title and ✕ close button (`Modifier.size(48.dp)`).

#### [PianoRollScreen.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/PianoRollScreen.kt)
- Handle clean dismissal of uncommitted new bars (reverting totalBars if no chord exists for the inspected bar).

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
