# Walkthrough - Trailing Ghost / Blank Bar Chip & Inspector Flow

Successfully implemented the trailing ghost / blank bar chip (`+ Bar N+1`) in the Piano Roll `INSPECT:` row and the blank bar inspector flow for all pitched channels.

## Changes

### [feature-pianoroll]

#### [PianoRollScreen.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/PianoRollScreen.kt)
- Rendered trailing ghost bar chip (`Bar N+1: +`) in the `INSPECT:` row exclusively for pitched channels (`isPitched == true`), styling it distinctly with outlined borders and blue highlight.
- Wired ghost bar tap to invoke `viewModel.updateTotalBars(barIdx + 1)` and open the inspector in a blank/staged state for that new bar.

#### [PianoRollViewModel.kt](file:///C:/Users/andym/StudioProjects/ReasonTouch/feature/feature-pianoroll/src/main/kotlin/com/reasontouch/feature/pianoroll/PianoRollViewModel.kt)
- Added `updateTotalBars(totalBars: Int)` helper to update session total bars in Room.

## Verification Results

### Automated Tests
- Executed `gradle_build("app:assembleDebug")` — **Build finished successfully.**
