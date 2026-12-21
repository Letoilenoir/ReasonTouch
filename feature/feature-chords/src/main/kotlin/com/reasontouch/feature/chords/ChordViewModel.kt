package com.reasontouch.feature.chords

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reasontouch.core.data.*
import com.reasontouch.core.composition.SectionMarker
import com.reasontouch.core.composition.SectionType
import com.reasontouch.core.audio.Sf2Player
import com.reasontouch.core.audio.SynthEngine
import com.reasontouch.core.midi.StepState
import com.reasontouch.feature.chords.PadPatternGenerator
import com.reasontouch.feature.chords.TempoSubdivision
import com.reasontouch.feature.chords.model

.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay

// ------------------------------------------------------------
// UI STATE
// ------------------------------------------------------------

data class ChordUiState(
    val compositionMode: CompositionMode = CompositionMode.ASSISTED,
    val selectedChord: String = "E",
    val selectedPosition: String = "Open",
    val selectedCategory: String = "All",
    val barDuration: Double = 4.0,
    val strumSpeed: Double = 0.02,
    val strumEnabled: Boolean = true,
    val instrument: GmInstrument = GM_GUITARS[1],
    val statusMessage: String? = null,
    val harmony: HarmonyState = HarmonyState(),
    val bassGenerating: Boolean = false
)

@HiltViewModel
class ChordViewModel @Inject constructor(
    private val repository: SessionRepository,
    private val synthEngine: SynthEngine,
    private val sf2Player: Sf2Player,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val sessionId: String = checkNotNull(savedStateHandle["sessionId"])

    // ------------------------------------------------------------
    // DOMAIN FLOWS (Session, Tracks, Progression)
    // ------------------------------------------------------------

    val session = repository.getSession(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val tracks = repository.getTracksForSession(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val progression = repository.getChordsForSession(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bpm: StateFlow<Int> = session
        .map { it?.bpm ?: 120 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 120)

    // ------------------------------------------------------------
    // UI STATE (Single Source of Truth)
    // ------------------------------------------------------------

    private val _ui = MutableStateFlow(ChordUiState())
    val ui = _ui.asStateFlow()

    private fun update(reducer: ChordUiState.() -> ChordUiState) {
        _ui.value = _ui.value.reducer()
    }

    // ------------------------------------------------------------
    // DERIVED UI FLOWS
    // ------------------------------------------------------------

    val availablePositions: StateFlow<List<String>> =
        ui.map { state ->
            GuitarVoicings.voicings[state.selectedChord]?.keys?.toList() ?: emptyList()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, listOf("Open"))

    val filteredChords: StateFlow<List<String>> =
        ui.map { state ->
            GuitarVoicings.categories[state.selectedCategory]
                ?: GuitarVoicings.voicings.keys.toList()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, GuitarVoicings.voicings.keys.toList())

    private val _stepStates = MutableStateFlow(List(16) { StepState.OFF })
    val stepStates = _stepStates.asStateFlow()

    /// ------------------------------------------------------------
    // USER ACTIONS -> UI STATE
    // ------------------------------------------------------------

    fun setCompositionMode(mode: CompositionMode) {
        update { copy(compositionMode = mode) }
        viewModelScope.launch {
            val currentSession = repository.getSession(sessionId).first() ?: return@launch
            val updated = currentSession.copy(compositionMode = mode.toSessionValue())
            repository.updateSession(updated)
        }
    }

    fun selectCategory(cat: String) =
        update { copy(selectedCategory = cat) }

    fun selectChord(name: String) {
        val positions = GuitarVoicings.voicings[name]?.keys?.toList().orEmpty()
        val firstPos = positions.firstOrNull() ?: "Open"

        update {
            copy(
                selectedChord = name,
                selectedPosition = firstPos
            )
        }

        auditionChord(name, firstPos)
    }

    fun selectPosition(pos: String) =
        update { copy(selectedPosition = pos) }

    fun setBarDuration(v: Double) =
        update { copy(barDuration = v.coerceIn(0.5, 32.0)) }

    fun setStrumSpeed(v: Double) =
        update { copy(strumSpeed = v.coerceAtLeast(0.0)) }

    fun setStrumEnabled(v: Boolean) =
        update { copy(strumEnabled = v) }

    fun setInstrument(v: GmInstrument) =
        update { copy(instrument = v) }

    fun setBpm(value: Int) {
        viewModelScope.launch {
            val currentSession = session.value ?: return@launch
            val updated = currentSession.copy(bpm = value.coerceIn(20, 300))
            repository.updateSession(updated)
        }
    }

    fun clearStatus() =
        update { copy(statusMessage = null) }

    // ------------------------------------------------------------
    // STEP SEQUENCER
    // ------------------------------------------------------------

    fun cycleStep(index: Int) {
        _stepStates.value = _stepStates.value.toMutableList().also {
            it[index] = when (it[index]) {
                StepState.OFF -> StepState.DOWN
                StepState.DOWN -> StepState.UP
                StepState.UP -> StepState.OFF
            }
        }
    }

    fun applyPreset(pattern: StepPattern) {
        _stepStates.value = pattern.steps
    }

    // ------------------------------------------------------------
    // CHORD ADD / REMOVE
    // ------------------------------------------------------------

    fun addBar() {
        val chord = ui.value.selectedChord
        val pos = ui.value.selectedPosition
        val notes = GuitarVoicings.voicings[chord]?.get(pos) ?: return

        viewModelScope.launch {
            val barIndex = progression.value.size
            val chordEvent = ChordEvent(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                barIndex = barIndex,
                chordName = "$chord $pos",
                rootMidi = notes.firstOrNull { it != null } ?: 0,
                midiNotes = notes.filterNotNull().joinToString(","),
                voicing = pos,
                strumPatternId = StepPattern(_stepStates.value).toChordEventString(),
                strumSpeedValue = ui.value.strumSpeed
            )
            repository.saveChord(chordEvent)
            val updatedSession = session.value?.copy(totalBars = progression.value.size + 1)
            if (updatedSession != null) {
                repository.updateSession(updatedSession)
            }

            update { copy(statusMessage = null) }
        }
    }

    fun removeBar(chordEvent: ChordEvent) {
        viewModelScope.launch { repository.deleteChord(chordEvent) }
    }

    fun clearProgression() {
        viewModelScope.launch {
            repository.deleteChordsForSession(sessionId)
            _stepStates.value = List(16) { StepState.OFF }
            update {
                copy(
                    statusMessage = null,
                    harmony = HarmonyState()
                )
            }
        }
    }

    // ------------------------------------------------------------
    // AUDITION
    // ------------------------------------------------------------

    fun auditionChord(
        chordName: String,
        position: String,
        strumDelayMs: Long = 0L  // ms delay between strummed notes; 0 = simultaneous
    ) {
        val state = ui.value
        val notes = GuitarVoicings.voicings[chordName]?.get(position) ?: return
        val midiNotes = notes.filterNotNull()
        val gmProgram = state.instrument.program

        val beatDurSec = 60f / bpm.value.coerceAtLeast(20).toFloat()
        val ringDur = (beatDurSec * 2f).coerceIn(0.3f, 1.2f)

        android.util.Log.d("CHORD_AUDIO", "auditionChord: $chordName, strumDelayMs=$strumDelayMs")
        sf2Player.playChord(midiNotes, ringDur, 90, gmProgram, strumDelayMs)
    }
    /**
     * Generate progression based on mood + harmonic bias
     *
     * Bias range: -1.0 (dark/minor) to +1.0 (bright/major)
     * Returns 4 chords filtered to only include "Open" position variants
     */
    fun generateProgressionForMood(moodName: String, bias: Float): List<String> {
        // Chord pool: Only chords with "Open" position available
        val availableChords = GuitarVoicings.voicings
            .filter { it.value.containsKey("Open") }
            .keys
            .toList()

        // Major-leaning chords (for positive bias)
        val majorChords = listOf("C", "D", "E", "G", "A", "Cmaj7", "Dmaj7", "Emaj7", "Gmaj7", "Amaj7")
            .filter { it in availableChords }

        // Minor-leaning chords (for negative bias)
        val minorChords = listOf("Am", "Dm", "Em", "Gm", "Em7", "Am7", "Dm7")
            .filter { it in availableChords }

        // Dominant 7 chords (neutral/energetic)
        val dominantChords = listOf("G7", "D7", "A7", "E7", "C7")
            .filter { it in availableChords }

        // Mood-specific base progressions
        val baseProgression = when (moodName) {
            "Dark" -> listOf("Am", "Em", "Dm", "Am")
            "Uplifting" -> listOf("Cmaj7", "Am7", "G7", "Gmaj7")
            "Cinematic" -> listOf("Gmaj7", "Em7", "Asus2", "D")
            "Ambient" -> listOf("Gmaj7", "Asus2", "Emaj7", "Amaj7")
            "Energetic" -> listOf("G7", "D7", "A7", "E7")
            "Melancholic" -> listOf("Em", "Am", "Em", "B7")
            else -> listOf("C", "Am", "F", "G")
        }

        // Filter base progression to available chords
        val filteredBase = baseProgression.filter { it in availableChords }

        // If bias is neutral, return base progression
        if (Math.abs(bias) < 0.15f) {
            return filteredBase.takeIf { it.size >= 3 } ?: baseProgression.take(4)
        }

        // Generate bias-influenced progression
        return when {
            // Bright/Major bias (positive)
            bias > 0.15f -> {
                val intensity = (bias * 100).toInt() // 15-100
                val majorCount = (4 * bias).coerceIn(1f, 3f).toInt()
                val major = majorChords.take(majorCount)
                val minor = minorChords.take(4 - majorCount)
                (major + minor).take(4)
            }

            // Dark/Minor bias (negative)
            else -> {
                val intensity = (Math.abs(bias) * 100).toInt()
                val minorCount = (4 * Math.abs(bias)).coerceIn(1f, 3f).toInt()
                val minor = minorChords.take(minorCount)
                val major = majorChords.take(4 - minorCount)
                (minor + major).take(4)
            }
        }
    }
    /**
    * Play a progression of chords sequentially
    * Automatically uses first available position if specified position not found
    */
    fun playProgression(chords: List<String>, strumPattern: StepPattern? = null) {
        viewModelScope.launch {
            chords.forEach { chord ->
                val voicing = GuitarVoicings.voicings[chord]
                val positionToUse = if (voicing?.containsKey("Open") == true) {
                    "Open"
                } else {
                    voicing?.keys?.firstOrNull() ?: "Open"
                }

                val strumDelay = if (strumPattern != null && strumPattern != StepPattern.EMPTY) {
                    (ui.value.strumSpeed * 1000).toLong()
                } else {
                    0L
                }

                auditionChord(chord, positionToUse, strumDelay)
                delay(1200)
            }
        }
    }

    fun auditionSuggestion(suggestion: ChordSuggestion) {
        val state = ui.value
        val gmProgram = state.instrument.program
        val strumDelay = if (state.strumEnabled) (state.strumSpeed * 1000).toLong() else 0L
        sf2Player.playChord(suggestion.chord.midiNotes, 0.5f, 90, gmProgram, strumDelay)
    }

    fun addSuggestedChord(suggestion: ChordSuggestion) {
        viewModelScope.launch {
            val barIndex = progression.value.size
            val chordEvent = ChordEvent(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                barIndex = barIndex,
                chordName = suggestion.chord.label,
                rootMidi = suggestion.chord.midiNotes.firstOrNull() ?: 0,
                midiNotes = suggestion.chord.midiNotes.joinToString(","),
                voicing = "Open",
                strumPatternId = StepPattern(_stepStates.value).toChordEventString(),
                strumSpeedValue = ui.value.strumSpeed
            )
            repository.saveChord(chordEvent)
        }
    }

    fun addBorrowedChord(borrowed: BorrowedChord) {
        viewModelScope.launch {
            val barIndex = progression.value.size
            val chordEvent = ChordEvent(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                barIndex = barIndex,
                chordName = borrowed.chord.label,
                rootMidi = borrowed.chord.midiNotes.firstOrNull() ?: 0,
                midiNotes = borrowed.chord.midiNotes.joinToString(","),
                voicing = "Open",
                strumPatternId = StepPattern(_stepStates.value).toChordEventString(),
                strumSpeedValue = ui.value.strumSpeed
            )
            repository.saveChord(chordEvent)
        }
    }

    fun auditionBorrowed(borrowed: BorrowedChord) {
        val state = ui.value
        val gmProgram = state.instrument.program
        val strumDelay = if (state.strumEnabled) (state.strumSpeed * 1000).toLong() else 0L
        sf2Player.playChord(borrowed.chord.midiNotes, 0.5f, 90, gmProgram, strumDelay)
    }

    // ------------------------------------------------------------
    // HARMONY ANALYSIS
    // ------------------------------------------------------------

    fun analyseProgression() {
        val bars = progression.value
        if (bars.isEmpty()) {
            update { copy(statusMessage = "Add at least one bar before analysing") }
            return
        }

        update {
            copy(
                harmony = harmony.copy(
                    isAnalysing = true,
                    showPanel = true,
                    keyCandidates = emptyList(),
                    selectedKey = null,
                    suggestions = emptyList()
                )
            )
        }

        viewModelScope.launch {
            val chordNames = bars.map { it.chordName.trim().split(" ").first() }
            val candidates = KeyDetector.detect(chordNames, ui.value.harmony.moodBias)

            update {
                copy(
                    harmony = harmony.copy(
                        isAnalysing = false,
                        keyCandidates = candidates,
                        selectedKey = null,
                        suggestions = emptyList()
                    )
                )
            }
        }
    }

    fun selectKey(candidate: KeyCandidate) {
        val lastChordName = progression.value.lastOrNull()
            ?.chordName?.trim()?.split(" ")?.first()

        val suggestions = if (lastChordName != null) {
            ChordSuggestionEngine.suggest(candidate, lastChordName)
        } else {
            ChordSuggestionEngine.suggestAll(candidate)
        }

        val borrowed = ChordSuggestionEngine.borrowedChords(candidate)

        viewModelScope.launch {
            val sessionObj = repository.getSession(sessionId).first()
            if (sessionObj != null) {
                val qualityStr = if (candidate.isMinor) "MINOR" else "MAJOR"
                repository.updateSession(
                    sessionObj.copy(
                        keyRoot = candidate.root.label,
                        keyQuality = qualityStr,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

        update {
            copy(
                harmony = harmony.copy(
                    selectedKey = candidate,
                    suggestions = suggestions,
                    borrowedChords = borrowed
                )
            )
        }
    }

    fun setMoodBias(bias: Float) {
        val bars = progression.value
        if (bars.isEmpty()) return

        update {
            copy(
                harmony = harmony.copy(
                    moodBias = bias,
                    isAnalysing = true,
                    selectedKey = null,
                    suggestions = emptyList(),
                    borrowedChords = emptyList()
                )
            )
        }

        viewModelScope.launch {
            val chordNames = bars.map { it.chordName.trim().split(" ").first() }
            val candidates = KeyDetector.detect(chordNames, bias)

            update {
                copy(
                    harmony = harmony.copy(
                        isAnalysing = false,
                        keyCandidates = candidates
                    )
                )
            }
        }
    }

    fun dismissHarmonyPanel() =
        update { copy(harmony = HarmonyState()) }

    // ------------------------------------------------------------
    // BASS GENERATION
    // ------------------------------------------------------------

    fun generateBass(
        style: BassStyle,
        appendMode: Boolean,
        motown: Boolean = true,
        jaco: Boolean = true,
        dart: Boolean = true,
        variation: Boolean = true,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val bars = repository.getChordsForSessionOnce(sessionId)
            if (bars.isEmpty()) {
                update { copy(statusMessage = "Add bars to the progression first") }
                onComplete()
                return@launch
            }

            val trackList = repository.getTracksForSession(sessionId).first()
            val bassTrack = trackList.firstOrNull { it.name.uppercase() == "BASS" }
                ?: trackList.firstOrNull()
                ?: run { onComplete(); return@launch }

            update { copy(bassGenerating = true) }

            val appendOffset = if (appendMode) {
                val lastBeat = getLastBeatOnTrack(bassTrack.id)
                val beatsPerBar = ui.value.barDuration.toFloat()
                if (lastBeat <= 0f) 0f else {
                    val barsUsed = kotlin.math.ceil(lastBeat / beatsPerBar).toInt()
                    barsUsed * beatsPerBar
                }
            } else {
                repository.deleteNotesForTrack(bassTrack.id)
                0f
            }

            val context = CompositionContextBuilder.buildContext(session.value, bars, ui.value.barDuration.toFloat())
            val notes = BassGenerator.generate(
                chords = bars,
                style = style,
                targetTrackId = bassTrack.id,
                beatsPerBar = ui.value.barDuration.toFloat(),
                appendOffset = appendOffset,
                snapValue = 0.25f,
                context = context,
                useMotownWalk = motown,
                useJacoExtensions = jaco,
                useDartGhostNotes = dart,
                useMotifVariation = variation
            )

            repository.saveNotes(notes)

            update {
                copy(
                    bassGenerating = false,
                    statusMessage = "Bass generated: ${style.label} (${notes.size} notes)"
                )
            }

            onComplete()
        }
    }

    fun generateLead(patternName: String, appendMode: Boolean, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val bars = repository.getChordsForSessionOnce(sessionId)
            if (bars.isEmpty()) {
                update { copy(statusMessage = "Add bars to the progression first") }
                onComplete()
                return@launch
            }

            val trackList = repository.getTracksForSession(sessionId).first()
            val leadTrack = trackList.firstOrNull { it.name.uppercase() == "LEAD" }
                ?: trackList.firstOrNull()
                ?: run { onComplete(); return@launch }

            val appendOffset = if (appendMode) {
                val lastBeat = getLastBeatOnTrack(leadTrack.id)
                val beatsPerBar = ui.value.barDuration.toFloat()
                if (lastBeat <= 0f) 0f else {
                    val barsUsed = kotlin.math.ceil(lastBeat / beatsPerBar).toInt()
                    barsUsed * beatsPerBar
                }
            } else {
                repository.deleteNotesForTrack(leadTrack.id)
                0f
            }

            val pattern = LeadPresets.all[patternName] ?: LeadPresets.ANTHEM
            val chordNames = bars.map { it.chordName.substringBefore(" ") }
            val key = KeyDetector.detect(chordNames).firstOrNull()

            val notes = LeadGenerator.generate(
                chords = bars,
                key = key,
                pattern = pattern,
                targetTrackId = leadTrack.id,
                beatsPerBar = ui.value.barDuration.toFloat(),
                appendOffset = appendOffset
            )

            repository.saveNotes(notes)
            onComplete()
        }
    }

    private fun resolvePadArchetype(session: Session?): PadArchetype {
        val bias = ui.value.harmony.moodBias
        val sessionArchetype = session?.padArchetype ?: PadArchetype.SUSTAINED_SWELL
        return when {
            bias < -0.4f -> PadArchetype.RHYTHMIC_MOTION
            bias > 0.4f -> PadArchetype.HARMONIC_PULSE
            else -> sessionArchetype
        }
    }

    fun updatePadArchetype(archetype: PadArchetype) {
        viewModelScope.launch {
            val currentSession = session.value ?: repository.getSession(sessionId).first()
            if (currentSession != null) {
                repository.updateSession(currentSession.copy(padArchetype = archetype, updatedAt = System.currentTimeMillis()))
                generatePad(appendMode = false) {
                    update { copy(statusMessage = "Pad archetype updated to ${archetype.displayName}") }
                }
            }
        }
    }

    fun generatePad(appendMode: Boolean, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val bars = repository.getChordsForSessionOnce(sessionId)
            if (bars.isEmpty()) {
                update { copy(statusMessage = "Add bars to the progression first") }
                onComplete()
                return@launch
            }

            val trackList = repository.getTracksForSession(sessionId).first()
            val padTrack = trackList.firstOrNull { it.name.uppercase() == "PAD" }
                ?: trackList.firstOrNull()
                ?: run { onComplete(); return@launch }

            val appendOffset = if (appendMode) {
                val lastBeat = getLastBeatOnTrack(padTrack.id)
                val beatsPerBar = ui.value.barDuration.toFloat()
                if (lastBeat <= 0f) 0f else {
                    val barsUsed = kotlin.math.ceil(lastBeat / beatsPerBar).toInt()
                    barsUsed * beatsPerBar
                }
            } else {
                repository.deleteNotesForTrack(padTrack.id)
                0f
            }

            val sessionObj = session.value ?: repository.getSession(sessionId).first()
            val archetype = resolvePadArchetype(sessionObj)

            val notes = PadPatternGenerator.transformChordsToNotes(
                chords = bars,
                archetype = archetype,
                subdivision = TempoSubdivision.STRAIGHT_16,
                targetTrackId = padTrack.id,
                beatsPerBar = ui.value.barDuration.toFloat(),
                appendOffset = appendOffset
            )

            repository.saveNotes(notes)
            onComplete()
        }
    }

    suspend fun getLastBeatOnTrack(trackId: String): Float {
        val notes = repository.getNotesForTrackOnce(trackId)
        return notes.maxOfOrNull { it.beat + it.duration } ?: 0f
    }
    // Convert mood-generated chord names to NoteEvents and send directly to piano roll
    fun sendProgressionToPianoRoll(
        chordNames: List<String>,
        strumPattern: StepPattern,
        trackIndex: Int,
        appendMode: Boolean,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            if (chordNames.isEmpty()) {
                update { copy(statusMessage = "No chords to send") }
                onComplete()
                return@launch
            }

            val trackList = repository.getTracksForSession(sessionId).first()
            if (trackIndex !in trackList.indices) {
                update { copy(statusMessage = "Invalid track selected") }
                onComplete()
                return@launch
            }

            val targetTrack = trackList[trackIndex]
            val beatsPerBar = ui.value.barDuration.toFloat()

            if (!appendMode) {
                repository.deleteNotesForTrack(targetTrack.id)
            }

            // Fixed 2026-09-XX: Mood/Inspire/Progression workspaces call this
            // function as their ONLY write path -- it previously only ever
            // rendered NoteEvents, never persisted ChordEvents, silently
            // leaving chord_events empty for any session seeded that way.
            // Manual pre-populates chord_events via addBar() before calling
            // this purely to render notes -- existingBarIndices distinguishes
            // the two cases so Manual's already-correct bars are never
            // duplicated, while Mood/Inspire/Progression's bars now get
            // persisted for the first time.
            val currentProgression = repository.getChordsForSessionOnce(sessionId)
            val existingBarIndices = currentProgression.map { it.barIndex }.toSet()
            val startBarIndex = if (appendMode) currentProgression.size else 0

            val appendOffset = if (appendMode) {
                (currentProgression.size * beatsPerBar)
            } else {
                0f
            }

            val notes = mutableListOf<NoteEvent>()

            chordNames.forEachIndexed { index, chordName ->
                val barIndex = startBarIndex + index
                val beatStart = (index * beatsPerBar) + appendOffset

                // Try "Open" first, fallback to first available voicing
                val voicing = GuitarVoicings.voicings[chordName]?.get("Open")
                    ?: GuitarVoicings.voicings[chordName]?.values?.firstOrNull()

                val midiNotes = voicing?.filterNotNull() ?: emptyList()

                if (barIndex !in existingBarIndices) {
                    val chordEvent = ChordEvent(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        barIndex = barIndex,
                        chordName = chordName,
                        rootMidi = midiNotes.firstOrNull() ?: 0,
                        midiNotes = midiNotes.joinToString(","),
                        voicing = "Open",
                        strumPatternId = strumPattern.toChordEventString(),
                        strumSpeedValue = ui.value.strumSpeed
                    )
                    repository.saveChord(chordEvent)
                }

                notes.addAll(
                    generateStrumNotes(
                        midiNotes = midiNotes,
                        pattern = strumPattern,
                        useStrum = true,
                        strumSpeedSeconds = ui.value.strumSpeed,
                        bpm = bpm.value,
                        beatStart = beatStart,
                        beatsPerBar = beatsPerBar,
                        trackId = targetTrack.id
                    )
                )
            }

            repository.saveNotes(notes)
            update { copy(statusMessage = "Sent ${notes.size} notes to ${targetTrack.name}") }

            val updatedSession = repository.getSession(sessionId).first()?.copy(
                totalBars = maxOf(startBarIndex + chordNames.size, currentProgression.size)
            )
            if (updatedSession != null) {
                repository.updateSession(updatedSession)
            }

            onComplete()
        }
    }

    // ------------------------------------------------------------
    // SEND TO PIANO ROLL
    // ------------------------------------------------------------

    fun sendToPianoRoll(
        trackIndex: Int,
        useStrum: Boolean,
        strumPattern: StepPattern?,
        appendMode: Boolean,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            val bars = progression.value
            android.util.Log.d("SendToPianoRoll", "ENTRY: trackIndex=$trackIndex, useStrum=$useStrum, bars.size=${bars.size}, tracks.size=${tracks.value.size}")
            if (bars.isEmpty()) {
                update { copy(statusMessage = "Add bars to the progression first") }
                onComplete()
                return@launch
            }

            val trackList = tracks.value
            if (trackIndex !in trackList.indices) {
                update { copy(statusMessage = "Invalid track selected") }
                onComplete()
                return@launch

            }

            val targetTrack = trackList[trackIndex]
            val beatsPerBar = ui.value.barDuration.toFloat()

            // Delete existing notes if not appending
            if (!appendMode) {
                repository.deleteNotesForTrack(targetTrack.id)
            }

            // Generate notes from progression
            val appendOffset = if (appendMode) {
                val lastBeat = getLastBeatOnTrack(targetTrack.id)
                if (lastBeat <= 0f) 0f else {
                    val barsUsed = kotlin.math.ceil(lastBeat / beatsPerBar).toInt()
                    barsUsed * beatsPerBar
                }
            } else {
                0f
            }

            val notes = mutableListOf<NoteEvent>()
            bars.forEachIndexed { barIndex, chordEvent ->
                val beatStart = (barIndex * beatsPerBar) + appendOffset
                val midiNotes = chordEvent.midiNotes.split(",").mapNotNull { it.toIntOrNull() }

                notes.addAll(
                    generateStrumNotes(
                        midiNotes = midiNotes,
                        pattern = strumPattern,
                        useStrum = useStrum,
                        strumSpeedSeconds = ui.value.strumSpeed,
                        bpm = bpm.value,
                        beatStart = beatStart,
                        beatsPerBar = beatsPerBar,
                        trackId = targetTrack.id
                    )
                )
            }

            android.util.Log.d("SendToPianoRoll", "Saving ${notes.size} notes to track ${targetTrack.id} (${targetTrack.name})")
            repository.saveNotes(notes)
            update { copy(statusMessage = "Sent ${notes.size} notes to ${targetTrack.name}") }
            android.util.Log.d("SendToPianoRoll", "DONE - statusMessage updated")
            onComplete()
        }
    }

    // STAGE 4: Pairing Engine Integration
    // Delegates to SuggestionWorkflow -- see that file for the shared logic
    // and Task_List.md for why this was consolidated.

    private fun getActiveMood(): String? {
        val bias = ui.value.harmony.moodBias
        return when {
            bias > 0.2f -> "Uplifting"
            bias < -0.2f -> "Melancholy"
            else -> null
        }
    }

    fun suggestNextSection(): PairingDecision =
        SuggestionWorkflow.suggestNextSection(progression.value, getActiveMood())

    /**
     * Generates phrase candidates using the planning layer.
     * Returns List<GeneratedProgression> with actual TheoryChord data.
     */
    fun suggestNextPhrases(): List<GeneratedProgression> =
        SuggestionWorkflow.suggestNextPhrases(progression.value, getActiveMood())

    /**
     * Multi-option entry point for the SUGGEST NEXT dialog -- returns every ranked intent
     * paired with its generated phrases, rather than collapsing to a single top pick.
     * See SuggestionWorkflow.suggestNextOptionsWithPhrases().
     */
    fun suggestNextOptions(): List<SuggestionWorkflow.SuggestionOption> =
        SuggestionWorkflow.suggestNextOptionsWithPhrases(progression.value, getActiveMood())



    /**
     * Adds a generated phrase to the progression.
     * Converts List<TheoryChord> to List<ChordEvent> and adds bars.
     */
    fun addPhrase(
        generatedProgression: GeneratedProgression,
        pairingType: PairingType? = null,
        customStrumPattern: StepPattern? = null,
        customStrumSpeed: Double? = null,
        sourceBarRange: IntRange? = null,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val currentProgression = repository.getChordsForSessionOnce(sessionId)
            if (currentProgression.isEmpty()) {
                onComplete()
                return@launch
            }

            val startBarIndex = currentProgression.size
            val currentSession = repository.getSession(sessionId).first()
            val beatsPerBar = ui.value.barDuration.toFloat()
            val tracks = repository.getTracksForSession(sessionId).first()
            val chordTrack = tracks.firstOrNull { it.name.uppercase().contains("CHORD") }
                ?: tracks.firstOrNull { it.name.uppercase() != "DRUMS" }

            val newNotes = mutableListOf<NoteEvent>()

            val phraseId = UUID.randomUUID().toString()
            val phraseLength = generatedProgression.chords.size

            if (pairingType == PairingType.REPEAT) {
                val sourceBars = if (sourceBarRange != null) {
                    currentProgression.filter { it.barIndex in sourceBarRange }
                } else {
                    currentProgression.takeLast(generatedProgression.chords.size)
                }

                if (sourceBars.isNotEmpty()) {
                    val actualPhraseLength = sourceBars.size

                    val sourceStartBar = sourceBars.first().barIndex
                    val existingMarkers = repository.getMarkersForSessionOnce(sessionId)
                    val sourceMarker = existingMarkers.firstOrNull { it.startBar == sourceStartBar }
                    if (sourceMarker != null) {
                        val newMarker = SectionMarker.create(
                            sessionId = sessionId,
                            startBar = startBarIndex,
                            type = SectionType.fromString(sourceMarker.type),
                            customLabel = sourceMarker.customLabel
                        )
                        repository.insertMarker(newMarker)
                    }

                    sourceBars.forEachIndexed { index, sourceChord ->
                        val barIndex = startBarIndex + index
                        val effectivePattern = customStrumPattern ?: sourceChord.strumPatternId.toStepPattern()
                        val effectiveSpeed = customStrumSpeed ?: sourceChord.strumSpeedValue ?: ui.value.strumSpeed

                        val chordEvent = sourceChord.copy(
                            id = UUID.randomUUID().toString(),
                            barIndex = barIndex,
                            strumPatternId = effectivePattern.toChordEventString(),
                            strumSpeedValue = effectiveSpeed,
                            phraseId = phraseId,
                            phraseLength = actualPhraseLength
                        )
                        repository.saveChord(chordEvent)

                        if (chordTrack != null) {
                            val beatStart = barIndex * beatsPerBar
                            val notesList = sourceChord.midiNotes.split(",").mapNotNull { it.trim().toIntOrNull() }
                            newNotes.addAll(
                                generateStrumNotes(
                                    midiNotes = notesList,
                                    pattern = effectivePattern,
                                    useStrum = true,
                                    strumSpeedSeconds = effectiveSpeed,
                                    bpm = currentSession?.bpm ?: 120,
                                    beatStart = beatStart,
                                    beatsPerBar = beatsPerBar,
                                    trackId = chordTrack.id
                                )
                            )
                        }
                    }

                    if (customStrumPattern == null && customStrumSpeed == null) {
                        val sourceStartBeat = sourceBars.first().barIndex * beatsPerBar
                        val destStartBeat = startBarIndex * beatsPerBar
                        val beatOffset = destStartBeat - sourceStartBeat
                        val allTracks = repository.getTracksForSession(sessionId).first()
                        allTracks.filter { it.id != chordTrack?.id }.forEach { track ->
                            val trackNotes = repository.getNotesForTrackOnce(track.id)
                            val sourceNotes = trackNotes.filter { n ->
                                n.beat >= sourceStartBeat && n.beat < sourceStartBeat + (sourceBars.size * beatsPerBar)
                            }
                            sourceNotes.forEach { note ->
                                newNotes.add(
                                    note.copy(
                                        id = UUID.randomUUID().toString(),
                                        beat = note.beat + beatOffset
                                    )
                                )
                            }
                        }
                    }
                }
            } else {
                var inheritedPattern = customStrumPattern
                    ?: currentProgression.last().strumPatternId.toStepPattern()
                var inheritedSpeed = customStrumSpeed
                    ?: currentProgression.last().strumSpeedValue
                    ?: ui.value.strumSpeed

                // Intent-driven strum variation (applied only if no custom override specified):
                if (customStrumSpeed == null && pairingType == PairingType.LIFT) {
                    inheritedSpeed = (inheritedSpeed * 0.85).coerceAtLeast(0.005)
                } else if (customStrumSpeed == null && pairingType == PairingType.RESOLVE) {
                    inheritedSpeed = (inheritedSpeed * 1.2).coerceAtMost(0.05)
                }

                generatedProgression.chords.forEachIndexed { index, theoryChord ->
                    val barIndex = startBarIndex + index
                    val chordEvent = ChordEvent(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        barIndex = barIndex,
                        chordName = theoryChord.guitarLabel(),
                        rootMidi = theoryChord.midiNotes.firstOrNull() ?: 60,
                        midiNotes = theoryChord.midiNotes.joinToString(","),
                        voicing = "Open",
                        strumPatternId = inheritedPattern.toChordEventString(),
                        strumSpeedValue = inheritedSpeed,
                        phraseId = phraseId,
                        phraseLength = phraseLength
                    )
                    repository.saveChord(chordEvent)

                    if (chordTrack != null) {
                        val beatStart = barIndex * beatsPerBar
                        newNotes.addAll(
                            generateStrumNotes(
                                midiNotes = theoryChord.midiNotes,
                                pattern = inheritedPattern,
                                useStrum = true,
                                strumSpeedSeconds = inheritedSpeed,
                                bpm = currentSession?.bpm ?: 120,
                                beatStart = beatStart,
                                beatsPerBar = beatsPerBar,
                                trackId = chordTrack.id
                            )
                        )
                    }
                }
            }

            if (newNotes.isNotEmpty()) {
                repository.saveNotes(newNotes)
            }

            val addedCount = if (pairingType == PairingType.REPEAT) {
                sourceBarRange?.let { it.last - it.first + 1 } ?: generatedProgression.chords.size
            } else {
                generatedProgression.chords.size
            }

            val updatedSession = currentSession?.copy(
                totalBars = startBarIndex + addedCount
            )
            if (updatedSession != null) {
                repository.updateSession(updatedSession)
            }

            update { copy(statusMessage = null) }

            onComplete()
        }
    }

    fun substituteChord(barIndex: Int, newTheoryChord: TheoryChord, customStrumPattern: StepPattern? = null, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val bars = repository.getChordsForSessionOnce(sessionId)
            val targetBar = bars.getOrNull(barIndex)

            val beatsPerBar = ui.value.barDuration.toFloat()
            val barStart = barIndex * beatsPerBar
            val barEnd = barStart + beatsPerBar

            // 1. Update or create ChordEvent
            val pattern = customStrumPattern ?: targetBar?.strumPatternId?.toStepPattern() ?: StepPattern.EMPTY
            val speed = targetBar?.strumSpeedValue ?: ui.value.strumSpeed

            val updatedChord = targetBar?.copy(
                chordName = newTheoryChord.guitarLabel(),
                rootMidi = newTheoryChord.midiNotes.firstOrNull() ?: 60,
                midiNotes = newTheoryChord.midiNotes.joinToString(","),
                strumPatternId = pattern.toChordEventString()
            ) ?: ChordEvent(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                barIndex = barIndex,
                chordName = newTheoryChord.guitarLabel(),
                rootMidi = newTheoryChord.midiNotes.firstOrNull() ?: 60,
                midiNotes = newTheoryChord.midiNotes.joinToString(","),
                voicing = "Open",
                strumPatternId = pattern.toChordEventString(),
                strumSpeedValue = speed
            )
            repository.saveChord(updatedChord)

            // 2. Clear old notes on CHORD track in this bar time window
            val trackList = repository.getTracksForSession(sessionId).first()
            val chordTrack = trackList.firstOrNull { it.name.uppercase() == "CHORD" }
            if (chordTrack != null) {
                val existingNotes = repository.getNotesForTrackOnce(chordTrack.id)
                val filteredNotes = existingNotes.filter { it.beat < barStart || it.beat >= barEnd }
                repository.deleteNotesForTrack(chordTrack.id)

                val bpm = repository.getSession(sessionId).first()?.bpm ?: 120

                val newNotes = generateStrumNotes(
                    midiNotes = newTheoryChord.midiNotes,
                    pattern = pattern,
                    useStrum = true,
                    strumSpeedSeconds = speed,
                    bpm = bpm,
                    beatStart = barStart,
                    beatsPerBar = beatsPerBar,
                    trackId = chordTrack.id
                )

                repository.saveNotes(filteredNotes + newNotes)
            }

            val currentSession = repository.getSession(sessionId).first()
            if (currentSession != null && barIndex >= currentSession.totalBars) {
                repository.updateSession(currentSession.copy(totalBars = barIndex + 1))
            }

            update { copy(statusMessage = "Substituted bar ${barIndex + 1} with ${newTheoryChord.label}") }
            onComplete()
        }
    }

    private suspend fun getOrCreateChordForBar(sessionId: String, barIndex: Int): ChordEvent {
        val bars = repository.getChordsForSessionOnce(sessionId)
        bars.getOrNull(barIndex)?.let { return it }

        val defaultChord = TheoryChord(NoteClass.C, ChordQuality.MAJ)
        val chordEvent = ChordEvent(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            barIndex = barIndex,
            chordName = defaultChord.guitarLabel(),
            rootMidi = defaultChord.midiNotes.firstOrNull() ?: 60,
            midiNotes = defaultChord.midiNotes.joinToString(","),
            voicing = "Open",
            strumPatternId = StepPattern.EMPTY.toChordEventString(),
            strumSpeedValue = 0.02
        )
        repository.saveChord(chordEvent)
        return chordEvent
    }

    fun substituteBass(
        barIndex: Int,
        style: BassStyle,
        motown: Boolean = true,
        jaco: Boolean = true,
        dart: Boolean = true,
        variation: Boolean = true,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val targetChord = getOrCreateChordForBar(sessionId, barIndex)
            val trackList = repository.getTracksForSession(sessionId).first()
            val bassTrack = trackList.firstOrNull { it.name.uppercase() == "BASS" } ?: return@launch

            val beatsPerBar = ui.value.barDuration.toFloat()
            val barStart = barIndex * beatsPerBar
            val barEnd = barStart + beatsPerBar

            val existingNotes = repository.getNotesForTrackOnce(bassTrack.id)
            val filteredNotes = existingNotes.filter { it.beat < barStart || it.beat >= barEnd }
            repository.deleteNotesForTrack(bassTrack.id)

            val newNotes = BassGenerator.generate(
                chords = listOf(targetChord),
                style = style,
                targetTrackId = bassTrack.id,
                beatsPerBar = beatsPerBar,
                appendOffset = barStart,
                snapValue = 0.25f,
                useMotownWalk = motown,
                useJacoExtensions = jaco,
                useDartGhostNotes = dart,
                useMotifVariation = variation
            )

            repository.saveNotes(filteredNotes + newNotes)
            update { copy(statusMessage = "Substituted Bass bar ${barIndex + 1} with ${style.label}") }
            onComplete()
        }
    }

    fun substituteLead(barIndex: Int, patternName: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val targetChord = getOrCreateChordForBar(sessionId, barIndex)
            val bars = repository.getChordsForSessionOnce(sessionId)
            val trackList = repository.getTracksForSession(sessionId).first()
            val leadTrack = trackList.firstOrNull { it.name.uppercase() == "LEAD" } ?: return@launch

            val beatsPerBar = ui.value.barDuration.toFloat()
            val barStart = barIndex * beatsPerBar
            val barEnd = barStart + beatsPerBar

            val existingNotes = repository.getNotesForTrackOnce(leadTrack.id)
            val filteredNotes = existingNotes.filter { it.beat < barStart || it.beat >= barEnd }
            repository.deleteNotesForTrack(leadTrack.id)

            val pattern = LeadPresets.all[patternName] ?: LeadPresets.ANTHEM
            val chordNames = bars.map { it.chordName.substringBefore(" ") }
            val key = KeyDetector.detect(chordNames).firstOrNull()

            val newNotes = LeadGenerator.generate(
                chords = listOf(targetChord),
                key = key,
                pattern = pattern,
                targetTrackId = leadTrack.id,
                beatsPerBar = beatsPerBar,
                appendOffset = barStart
            )

            repository.saveNotes(filteredNotes + newNotes)
            update { copy(statusMessage = "Substituted Lead bar ${barIndex + 1} with $patternName") }
            onComplete()
        }
    }

    fun substitutePad(barIndex: Int, newTheoryChord: TheoryChord, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val targetChord = getOrCreateChordForBar(sessionId, barIndex)
            val trackList = repository.getTracksForSession(sessionId).first()
            val padTrack = trackList.firstOrNull { it.name.uppercase() == "PAD" } ?: return@launch

            val beatsPerBar = ui.value.barDuration.toFloat()
            val barStart = barIndex * beatsPerBar
            val barEnd = barStart + beatsPerBar

            val existingNotes = repository.getNotesForTrackOnce(padTrack.id)
            val filteredNotes = existingNotes.filter { it.beat < barStart || it.beat >= barEnd }
            repository.deleteNotesForTrack(padTrack.id)

            val sessionObj = session.value ?: repository.getSession(sessionId).first()
            val archetype = resolvePadArchetype(sessionObj)

            val newNotes = PadPatternGenerator.transformChordsToNotes(
                chords = listOf(targetChord.copy(midiNotes = newTheoryChord.midiNotes.joinToString(","))),
                archetype = archetype,
                subdivision = TempoSubdivision.STRAIGHT_16,
                targetTrackId = padTrack.id,
                beatsPerBar = beatsPerBar,
                appendOffset = barStart
            )

            repository.saveNotes(filteredNotes + newNotes)
            update { copy(statusMessage = "Substituted Pad bar ${barIndex + 1} with ${newTheoryChord.label}") }
            onComplete()
        }
    }

    fun addBar(onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val currentBars = repository.getChordsForSessionOnce(sessionId)
            val newBarIndex = currentBars.size
            val precedingChord = currentBars.lastOrNull()

            val defaultChordName = precedingChord?.chordName ?: "C"
            val defaultRootMidi = precedingChord?.rootMidi ?: 60
            val defaultMidiNotes = precedingChord?.midiNotes ?: "60,64,67"
            val defaultVoicing = precedingChord?.voicing ?: "OPEN"
            val defaultStrumPatternId = precedingChord?.strumPatternId

            val newChord = ChordEvent(
                sessionId = sessionId,
                barIndex = newBarIndex,
                chordName = defaultChordName,
                rootMidi = defaultRootMidi,
                midiNotes = defaultMidiNotes,
                voicing = defaultVoicing,
                strumPatternId = defaultStrumPatternId
            )

            repository.saveChord(newChord)

            val currentSession = session.value ?: repository.getSession(sessionId).first()
            if (currentSession != null && newBarIndex >= currentSession.totalBars) {
                repository.updateSession(currentSession.copy(totalBars = newBarIndex + 1, updatedAt = System.currentTimeMillis()))
            }

            update { copy(statusMessage = "Added Bar ${newBarIndex + 1}") }
            onComplete(newBarIndex)
        }
    }

    fun transposeBar(barIndex: Int, delta: Int, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val beatsPerBar = ui.value.barDuration.toFloat()
            val barStart = barIndex * beatsPerBar
            val barEnd = barStart + beatsPerBar

            val trackList = repository.getTracksForSession(sessionId).first()
            trackList.forEach { track ->
                val notes = repository.getNotesForTrackOnce(track.id)
                val updatedNotes = notes.map { note ->
                    if (note.beat >= barStart && note.beat < barEnd) {
                        note.copy(pitch = (note.pitch + delta).coerceIn(0, 87))
                    } else note
                }
                repository.deleteNotesForTrack(track.id)
                repository.saveNotes(updatedNotes)
            }
            val bars = repository.getChordsForSessionOnce(sessionId)
            val chord = bars.getOrNull(barIndex)
            if (chord != null) {
                val newRoot = (chord.rootMidi + delta).coerceIn(0, 127)
                val newMidiNotes = chord.midiNotes.split(",").mapNotNull { it.trim().toIntOrNull() }
                    .map { (it + delta).coerceIn(0, 127) }.joinToString(",")
                repository.saveChord(chord.copy(rootMidi = newRoot, midiNotes = newMidiNotes))
            }
            update { copy(statusMessage = "Transposed bar ${barIndex + 1} by $delta semitones") }
            onComplete()
        }
    }

    fun invertBar(barIndex: Int, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val beatsPerBar = ui.value.barDuration.toFloat()
            val barStart = barIndex * beatsPerBar
            val barEnd = barStart + beatsPerBar

            val trackList = repository.getTracksForSession(sessionId).first()
            trackList.forEach { track ->
                val notes = repository.getNotesForTrackOnce(track.id)
                val barNotes = notes.filter { it.beat >= barStart && it.beat < barEnd }
                if (barNotes.isNotEmpty()) {
                    val avgPitch = barNotes.map { it.pitch }.average().toInt()
                    val updatedNotes = notes.map { note ->
                        if (note.beat >= barStart && note.beat < barEnd) {
                            val reflected = (2 * avgPitch - note.pitch).coerceIn(0, 87)
                            note.copy(pitch = reflected)
                        } else note
                    }
                    repository.deleteNotesForTrack(track.id)
                    repository.saveNotes(updatedNotes)
                }
            }
            update { copy(statusMessage = "Inverted notes in bar ${barIndex + 1}") }
            onComplete()
        }
    }

    fun harmonizeFromBassTrack(onComplete: () -> Unit = {}) {
        harmonizeFromTrack("BASS", onComplete)
    }

    fun harmonizeFromLeadTrack(onComplete: () -> Unit = {}) {
        harmonizeFromTrack("LEAD", onComplete)
    }

    fun harmonizeFromPadTrack(onComplete: () -> Unit = {}) {
        harmonizeFromTrack("PAD", onComplete)
    }

    private fun harmonizeFromTrack(trackName: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val trackList = repository.getTracksForSession(sessionId).first()
            val targetTrack = trackList.firstOrNull { it.name.uppercase() == trackName } ?: return@launch
            val chordTrack = trackList.firstOrNull { it.name.uppercase() == "CHORD" }

            val trackNotes = repository.getNotesForTrackOnce(targetTrack.id)
            if (trackNotes.isEmpty()) {
                update { copy(statusMessage = "Draw notes on the $trackName track first") }
                onComplete()
                return@launch
            }

            val beatsPerBar = ui.value.barDuration.toFloat()
            val maxBeat = trackNotes.maxOf { it.beat + it.duration }
            val totalBars = kotlin.math.ceil(maxBeat / beatsPerBar).toInt().coerceAtLeast(4)

            val currentSession = repository.getSession(sessionId).first()
            if (currentSession != null) {
                repository.updateSession(currentSession.copy(totalBars = totalBars))
            }

            repository.deleteChordsForSession(sessionId)
            if (chordTrack != null) {
                repository.deleteNotesForTrack(chordTrack.id)
            }

            val newChords = mutableListOf<ChordEvent>()
            val newChordNotes = mutableListOf<NoteEvent>()
            val phraseId = UUID.randomUUID().toString()

            for (barIndex in 0 until totalBars) {
                val barStart = barIndex * beatsPerBar
                val barEnd = barStart + beatsPerBar
                val barNotes = trackNotes.filter { it.beat >= barStart && it.beat < barEnd }

                val rootPitch = barNotes.minByOrNull { it.beat }?.pitch ?: 40
                val midiNote = 108 - rootPitch
                val semitone = midiNote % 12
                val rootNote = NoteClass.fromSemitone(semitone) ?: NoteClass.C
                val theoryChord = TheoryChord(rootNote, ChordQuality.MAJ)

                val chordEvent = ChordEvent(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    barIndex = barIndex,
                    chordName = theoryChord.guitarLabel(),
                    rootMidi = theoryChord.midiNotes.firstOrNull() ?: 60,
                    midiNotes = theoryChord.midiNotes.joinToString(","),
                    voicing = "Open",
                    strumPatternId = StepPattern.EMPTY.toChordEventString(),
                    strumSpeedValue = ui.value.strumSpeed,
                    phraseId = phraseId,
                    phraseLength = totalBars
                )
                newChords.add(chordEvent)
                repository.saveChord(chordEvent)

                if (chordTrack != null) {
                    newChordNotes.addAll(
                        generateStrumNotes(
                            midiNotes = theoryChord.midiNotes,
                            pattern = StepPattern.EMPTY,
                            useStrum = true,
                            strumSpeedSeconds = ui.value.strumSpeed,
                            bpm = currentSession?.bpm ?: 120,
                            beatStart = barStart,
                            beatsPerBar = beatsPerBar,
                            trackId = chordTrack.id
                        )
                    )
                }
            }

            if (newChordNotes.isNotEmpty()) {
                repository.saveNotes(newChordNotes)
            }

            update { copy(statusMessage = "Harmonized $totalBars bars from $trackName track") }
            onComplete()
        }
    }
}