# Implementation Plan: Transactional Draft State & Explicit "Apply" Button Across Inspectors

Add a transactional draft + explicit "Apply" button across Piano Roll channel inspectors (`ChordInspectorDialog`, `BassInspectorDialog`, `LeadInspectorDialog`, `PadInspectorDialog`) so edits are only committed upon explicit confirmation.

## User Review Required

> [!IMPORTANT]
> **Specifications:**
> 1. **Local Draft State:**
   - Initialize mutable local draft states on inspector open.
   - Route all in-inspector modifications (chord, voicing, strum, transpose, groove, pad preset/archetype) to update local draft state without immediate database mutations.
2. **Footer "Apply" Button:**
   - Anchor a sticky/non-scrolling bottom footer row with a primary "Apply" button (and Cancel / Close).
   - Atomically commit the draft upon clicking "Apply".
3. **Pure Cancel / "✕":**
   - Tapping "✕" or "CANCEL" discards local draft state entirely with zero database or state mutations.

## Proposed Changes

### [feature-chords]

#### [ChordInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/ChordInspectorDialog.kt), [BassInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/BassInspectorDialog.kt), [LeadInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/LeadInspectorDialog.kt), [PadInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/PadInspectorDialog.kt)
- Introduce transactional draft state and sticky bottom footer with explicit "APPLY" action.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
