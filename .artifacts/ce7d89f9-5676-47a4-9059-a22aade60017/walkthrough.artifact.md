# Walkthrough - Suppress COMPOSE Pill on Active Inspector Open

Successfully fixed the z-order overlap where the floating `COMPOSE ▲` pill obscured the `CANCEL` and `APPLY` footer buttons at the bottom of Piano Roll channel inspectors.

## Changes

### [feature-pianoroll]

#### [PianoRollScreen.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/PianoRollScreen.kt)
- Wrapped `CompositionTray` invocation in `if (activeBarToInspect == null) { ... }`, ensuring the floating `COMPOSE ▲` pill is completely hidden whenever any bar inspector is active and open.

## Verification Results

### Automated Tests
- Executed `gradle_build("app:assembleDebug")` — **Build finished successfully.**
