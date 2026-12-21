# Implementation Plan: Natively Embed Section Tag Selector Inside Inspectors

Integrate the song section tag selector directly into `InspectorControlPanel` (alongside Bar Transpose, Rhythm/Subdivision, and Paradiddle/Modifier) rather than using a separate overlay dialog layer (`SectionPickerDialog`).

## User Review Required

> [!IMPORTANT]
> **Specifications:**
> 1. **Native Inspector Integration (`InspectorControlPanel.kt`):**
   - Add a "SONG SECTION" parameter row inside `InspectorControlPanel` displaying the current section tag (e.g., `Verse`, `Chorus`, `Bridge`, or `None`).
   - Render a compact horizontal scrollable chip row or dropdown selector of available `SectionType` options (`INTRO`, `VERSE`, `PRE_CHORUS`, `CHORUS`, `BRIDGE`, `SOLO`, `OUTRO`, plus `CLEAR / NONE`) directly inside the inspector control panel.
2. **Cleanup Separate Layer:**
   - Remove `SectionPickerDialog.kt` and simplify `PianoRollScreen.kt` bar strip click handlers (tapping `+TAG` or section badge can simply open the channel inspector where section tagging is now natively housed).

## Proposed Changes

### [core-ui] & [feature-pianoroll]

#### [InspectorControlPanel.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/core/core-ui/src/main/kotlin/com/reasontouch/core/ui/components/InspectorControlPanel.kt)
- Add section marker state (`currentSection: SectionMarker?`, `onSectionSelected: (SectionType?) -> Unit`) and render native section selection chips.

#### [PianoRollScreen.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/PianoRollScreen.kt)
- Pass section marker callbacks into `InspectorControlPanel` across all channel inspectors.
- Remove `SectionPickerDialog` invocation.

## Verification Plan

### Automated Tests
- Gradle build verification via `gradle_build("app:assembleDebug")`.
