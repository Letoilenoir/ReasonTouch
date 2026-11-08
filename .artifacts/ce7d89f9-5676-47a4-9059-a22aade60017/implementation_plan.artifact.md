# Implementation Plan: Mood-Weighted Intent Scoring in PairingEngine

Update `PairingEngine.kt` to apply baseline mood flavor multipliers (`Melancholy` / `Dark` vs. `Energetic` / `Uplifting` vs. `null`/unrecognized) within `scoreIntent()`, leveraging `ProgressionAnalysis.mood`.

## User Review Required

> [!IMPORTANT]
> **Mood Multiplier Specifications:**
> 1. **`scoreIntent()` Refactor:**
   - Compute base score per intent type.
   - Apply `moodMultiplier` based on `analysis.mood`:
     - `"Melancholy"` / `"Dark"`: boost tense/minor-leaning intents (`CONTRAST`, `SURPRISE`, `RESOLVE`).
     - `"Energetic"` / `"Uplifting"`: boost major-leaning/resolved intents (`LIFT`, `CONTINUE`, `RESOLVE`).
     - `null` / unrecognized: `1.0f` neutral multiplier.
   - Clamp final score between `0.0f` and `1.0f`.
2. **Integration:**
   - `rankIntents()`, `suggestNextMulti()`, and `suggestNext()` pass `ProgressionAnalysis` containing `mood` into `scoreIntent()`.

## Proposed Changes

### [feature-chords]

#### [PairingEngine.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/PairingEngine.kt)
- Update `scoreIntent()` to incorporate mood modifiers based on `analysis.mood`.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
