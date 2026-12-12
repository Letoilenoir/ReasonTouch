# Walkthrough - Fix Strum Pattern Dual-Highlight Bug

Successfully resolved the dual-highlight bug in `STRUM PATTERN` inside `CHORD & STRUM INSPECTOR` where selecting either `Folk` or `Rock D-DU-UDU` caused both to highlight simultaneously.

## Root Cause & Fix

1. **Root Cause:** `Folk` and `Rock D-DU-UDU` in `StrumPatterns` share identical underlying step arrays (`steps`), and `ChordInspectorDialog.kt` previously checked selection by comparing `selectedStrum.steps == pattern.steps`, which evaluated to `true` for both whenever either was selected.
2. **Fix:**
   - Updated `StrumData.kt` to assign explicit, unique `id`s to every strum pattern (`p("folk", ...)`, `p("rock_d_du_udu", ...)`).
   - Updated `ChordInspectorDialog.kt` to compare pattern selection using `selectedStrum.id == pattern.id`.

## Verification Results

### Automated Tests
- Executed `gradle_build("app:assembleDebug")` — **Build finished successfully.**
