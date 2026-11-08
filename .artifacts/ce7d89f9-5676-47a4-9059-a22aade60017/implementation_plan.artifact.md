# Implementation Plan: Integrate PadPatternGenerator into Phrase Generation Pipeline

Integrate `PadPatternGenerator` into `ChordViewModel.generatePad()` and `substitutePad()`, persisting `padArchetype` in session settings (`Session.kt`) and dynamically mapping session mood to select the optimal `PadArchetype`.

## User Review Required

> [!IMPORTANT]
> **Pipeline & Persistence Integration:**
> 1. **Session Persistence (`Session.kt`):**
   - Add `padArchetype: String = "SUSTAINED_SWELL"` to `Session` entity.
2. **Mood-Based Archetype Bias:**
   - Map mood strings (`"Ambient"`, `"Melancholy"`, `"Dark"` → `SUSTAINED_SWELL` / `RHYTHMIC_MOTION`; `"Energetic"`, `"Uplifting"` → `HARMONIC_PULSE` / `COMPING_STABS`).
3. **Pad Generation Wiring (`ChordViewModel.kt`):**
   - Update `generatePad()` and `substitutePad()` to call `PadPatternGenerator.transformChordsToNotes(...)` with the resolved `PadArchetype` and subdivision.

## Proposed Changes

### [core-data] & [feature-chords]

#### [Session.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/core/core-data/src/main/kotlin/com/reasontouch/core/data/Session.kt)
- Add `padArchetype: String = "SUSTAINED_SWELL"` field to `Session` entity.

#### [ChordViewModel.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/ChordViewModel.kt)
- Resolve session mood to select `PadArchetype` and invoke `PadPatternGenerator.transformChordsToNotes()`.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
