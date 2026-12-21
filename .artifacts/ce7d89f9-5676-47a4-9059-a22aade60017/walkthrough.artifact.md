# Walkthrough - ChordInspectorDialog Layout Fix

Successfully fixed the layout regression in the Chords inspector (`ChordInspectorDialog.kt`) where the `CANCEL` / `APPLY` footer was missing and vertical scrolling was blocked.

## Changes

### [feature-chords]

#### [ChordInspectorDialog.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-chords/src/main/kotlin/com/reasontouch/feature/chords/components/ChordInspectorDialog.kt)
- Restructured `ChordInspectorDialog` to match the working inspector shell pattern: bounded outer height (`heightIn(max = 640.dp)`), pinned header row at top, scrollable body (`Modifier.weight(1f).verticalScroll()`), and pinned `CANCEL` / `APPLY` footer row anchored at the bottom outside the scroll area.
- Verified that Lead, Bass, and Pad inspector files were left untouched.

## Verification Results

### Automated Tests
- Executed `gradle_build("app:assembleDebug")` — **Build finished successfully.**
