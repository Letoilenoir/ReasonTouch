# Implementation Plan: PadArchetypeSelector Composable & Composition UI Integration

Create the `PadArchetypeSelector` Jetpack Compose component, expose `padArchetype` in session/ViewModel state, and integrate `PadArchetypeSelector` into the Pad composition tray panel (`CompositionTray.kt`).

## User Review Required

> [!IMPORTANT]
> **Specifications:**
> 1. **`PadArchetypeSelector.kt` (in `core-ui` or `feature-chords/components`):**
   - Displays all 4 `PadArchetype` options (`SUSTAINED_SWELL`, `HARMONIC_PULSE`, `COMPING_STABS`, `RHYTHMIC_MOTION`) with display names and descriptions.
   - 2x2 grid compact layout highlighting selected archetype with preview support.
2. **ViewModel Integration (`ChordViewModel.kt`):**
   - Expose `padArchetype` state flow.
   - Wire `updatePadArchetype(archetype)` to persist and trigger immediate pad note regeneration.
3. **UI Integration (`CompositionTray.kt` / `PadPanel`):**
   - Add `PadArchetypeSelector` into `PadPanel`.

## Proposed Changes

### [core-ui] & [feature-chords]

#### [PadArchetypeSelector.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/core/core-ui/src/main/kotlin/com/reasontouch/core/ui/components/PadArchetypeSelector.kt) [NEW]
- Create reusable `PadArchetypeSelector` composable with preview.

#### [CompositionTray.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/CompositionTray.kt)
- Integrate `PadArchetypeSelector` into `PadPanel`.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
