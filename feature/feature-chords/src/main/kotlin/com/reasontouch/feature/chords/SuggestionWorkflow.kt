package com.reasontouch.feature.chords

import com.reasontouch.core.data.ChordEvent

/**
 * SuggestionWorkflow: single source of truth for the SUGGEST NEXT flow
 * (key detection -> analysis -> pairing decision -> phrase generation).
 *
 * Consolidates what were previously two independently-maintained copies in
 * ChordViewModel and PianoRollViewModel, which had drifted out of sync
 * (ChordViewModel hardcoded preferredLength = 4; PianoRollViewModel correctly
 * used pairingDecision.suggestedBars). See Task_List.md, "Consolidate
 * duplicated suggestNextSection() logic", confirmed 2026-08-02.
 *
 * Deliberately synchronous / non-suspend: callers are responsible for
 * supplying the progression (e.g. a StateFlow's .value, or a repository
 * fetch) so this object has no opinion on where the data comes from.
 */
object SuggestionWorkflow {

    /**
     * Returns the top-ranked PairingDecision for the given progression.
     * Fallback rationale/confidence distinguishes "no progression yet" from
     * "progression present but key couldn't be detected" -- these are
     * different situations and shouldn't share a message.
     */
    fun suggestNextSection(progression: List<ChordEvent>, mood: String? = null): PairingDecision {
        if (progression.isEmpty()) {
            return PairingDecision(
                type = PairingType.CONTINUE,
                suggestedBars = 4,
                confidence = 0.5f,
                rationale = "No progression yet - start with any 4-bar section"
            )
        }

        val chordNames = progression.map { it.chordName.substringBefore(" ") }
        val detectedKey = KeyDetector.detect(chordNames).firstOrNull()
            ?: return PairingDecision(
                type = PairingType.CONTINUE,
                suggestedBars = 4,
                confidence = 0.3f,
                rationale = "Could not detect key"
            )

        val analysis = ProgressionAnalyzer.analyze(progression, detectedKey, mood)
        return PairingEngine.suggestNext(analysis)
    }

    /**
     * Generates phrase candidates for the given progression, using
     * PairingEngine's top-ranked decision to drive both intent and bar
     * count. Returns an empty list if the progression is empty or key
     * detection fails -- callers already handle the empty-result case via
     * their existing "pathway not yet implemented" fallback UI.
     */
    fun suggestNextPhrases(progression: List<ChordEvent>, mood: String? = null): List<GeneratedProgression> {
        if (progression.isEmpty()) return emptyList()

        val chordNames = progression.map { it.chordName.substringBefore(" ") }
        val detectedKey = KeyDetector.detect(chordNames).firstOrNull() ?: return emptyList()

        val analysis = ProgressionAnalyzer.analyze(progression, detectedKey, mood)
        val decision = PairingEngine.suggestNext(analysis)

        val request = ProgressionGenerationRequest(
            sourceAnalysis = analysis,
            sourceProgression = progression,
            primaryIntent = decision.type.toCompositionIntent(),
            targetSection = null,
            targetEnergy = null,
            preferredLength = decision.suggestedBars
        )

        return ProgressionGenerator.generate(request)
    }

    private fun PairingType.toCompositionIntent(): CompositionIntent = when (this) {
        PairingType.CONTINUE, PairingType.REPEAT -> CompositionIntent.CONTINUE
        PairingType.LIFT      -> CompositionIntent.LIFT
        PairingType.CONTRAST  -> CompositionIntent.CONTRAST
        PairingType.RESOLVE   -> CompositionIntent.RESOLVE
        PairingType.SURPRISE  -> CompositionIntent.SURPRISE
    }

    /**
     * One ranked intent paired with its generated phrase candidates.
     */
    data class SuggestionOption(
        val option: IntentOption,
        val phrases: List<GeneratedProgression>
    )

    /**
     * Multi-option entry point for the SUGGEST NEXT dialog.
     */
    fun suggestNextOptionsWithPhrases(
        progression: List<ChordEvent>,
        mood: String? = null,
        sectionMarkers: List<com.reasontouch.core.composition.SectionMarker> = emptyList()
    ): List<SuggestionOption> {
        if (progression.isEmpty()) {
            val fallback = IntentOption(
                type = PairingType.CONTINUE,
                suggestedBars = 4,
                confidence = 0.5f,
                rationale = "No progression yet - start with any 4-bar section",
                isAboveThreshold = true
            )
            return listOf(SuggestionOption(fallback, emptyList()))
        }

        val chordNames = progression.map { it.chordName.substringBefore(" ") }
        val detectedKey = KeyDetector.detect(chordNames).firstOrNull()
        if (detectedKey == null) {
            val fallback = IntentOption(
                type = PairingType.CONTINUE,
                suggestedBars = 4,
                confidence = 0.3f,
                rationale = "Could not detect key",
                isAboveThreshold = false
            )
            return listOf(SuggestionOption(fallback, emptyList()))
        }

        val analysis = ProgressionAnalyzer.analyze(progression, detectedKey, mood)
        val decisionSet = PairingEngine.suggestNextMulti(analysis)

        val lastPhraseLength = progression.lastOrNull()?.phraseLength ?: 4

        return decisionSet.options.map { option ->
            val effectiveBars = if (option.type == PairingType.REPEAT) {
                if (sectionMarkers.isNotEmpty()) {
                    val totalBars = progression.maxOfOrNull { it.barIndex + 1 } ?: progression.size
                    val coalesced = coalesceSectionMarkers(sectionMarkers, totalBars)
                    val firstRange = coalesced.firstOrNull()?.second ?: BarRange(0, lastPhraseLength)
                    firstRange.length
                } else {
                    lastPhraseLength
                }
            } else {
                option.suggestedBars
            }

            val phrases = if (option.type == PairingType.REPEAT) {
                if (sectionMarkers.isNotEmpty()) {
                    val totalBars = progression.maxOfOrNull { it.barIndex + 1 } ?: progression.size
                    val coalesced = coalesceSectionMarkers(sectionMarkers, totalBars)
                    coalesced.mapIndexedNotNull { idx, (marker, barRange) ->
                        val sourceBars = progression.filter { it.barIndex in barRange }
                        val theoryChords = sourceBars.mapNotNull { MusicTheory.parseChordName(it.chordName) }
                        val label = marker.displayLabel()
                        if (theoryChords.isNotEmpty()) {
                            GeneratedProgression(
                                chords = theoryChords,
                                confidence = 0.95f - (idx * 0.05f),
                                explanation = "Repeat $label (Bars ${barRange.start + 1}–${barRange.end})"
                            )
                        } else null
                    }
                } else {
                    val phraseLen = progression.lastOrNull()?.phraseLength ?: 4
                    val chunks = progression.chunked(phraseLen)
                    chunks.mapIndexedNotNull { chunkIdx, chunk ->
                        val theoryChords = chunk.mapNotNull { MusicTheory.parseChordName(it.chordName) }
                        val labels = chunk.map { it.chordName }
                        if (theoryChords.isNotEmpty()) {
                            GeneratedProgression(
                                chords = theoryChords,
                                confidence = 0.90f - (chunkIdx * 0.05f),
                                explanation = "Repeat Phrase ${chunkIdx + 1} (${labels.joinToString(" – ")})"
                            )
                        } else null
                    }
                }
            } else {
                val request = ProgressionGenerationRequest(
                    sourceAnalysis = analysis,
                    sourceProgression = progression,
                    primaryIntent = option.type.toCompositionIntent(),
                    targetSection = null,
                    targetEnergy = null,
                    preferredLength = effectiveBars
                )
                ProgressionGenerator.generate(request)
            }
            SuggestionOption(option = option.copy(suggestedBars = effectiveBars), phrases = phrases)
        }
    }
}

data class BarRange(val start: Int, val end: Int) { // inclusive start, exclusive end
    val length: Int get() = end - start
    operator fun contains(barIndex: Int): Boolean = barIndex in start until end
}

fun coalesceSectionMarkers(markers: List<com.reasontouch.core.composition.SectionMarker>, totalBars: Int): List<Pair<com.reasontouch.core.composition.SectionMarker, BarRange>> {
    if (markers.isEmpty()) return emptyList()
    val sorted = markers.sortedBy { it.startBar }
    val coalesced = mutableListOf<Triple<com.reasontouch.core.composition.SectionMarker, Int, Int>>()

    for (marker in sorted) {
        val last = coalesced.lastOrNull()
        if (last != null && last.first.type == marker.type && last.first.customLabel == marker.customLabel) {
            coalesced[coalesced.size - 1] = Triple(last.first, last.second, marker.startBar)
        } else {
            coalesced.add(Triple(marker, marker.startBar, marker.startBar))
        }
    }

    val result = mutableListOf<Pair<com.reasontouch.core.composition.SectionMarker, BarRange>>()
    for (i in coalesced.indices) {
        val (marker, startBar, _) = coalesced[i]
        val endBar = if (i + 1 < coalesced.size) coalesced[i + 1].second else totalBars
        result.add(marker to BarRange(startBar, endBar))
    }
    return result
}
