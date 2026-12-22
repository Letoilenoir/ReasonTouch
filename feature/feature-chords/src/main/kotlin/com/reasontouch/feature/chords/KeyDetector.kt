package com.reasontouch.feature.chords

/**
 * Detects likely keys from a list of chord names.
 *
 * Scoring weights:
 *   matchCount        * 1.0   — each diatonic chord match
 *   rootScaleWeight   * 0.6   — chord root in scale (for extended/chromatic/borrowed chords)
 *   chordToneWeight   * 0.3   — chord tones overlapping scale pitch classes
 *   tonicBonus        * 1.5   — I or i present
 *   dominantBonus     * 1.2   — V present
 *   lastChordBonus    * 1.3   — last chord is tonic of this key
 *
 * moodBias: -1.0 = strongly prefer minor (dark)
 *            0.0 = neutral
 *           +1.0 = strongly prefer major (bright)
 *
 * Returns top 3 ranked KeyCandidates.
 */
object KeyDetector {

    private const val MATCH_WEIGHT      = 1.0f
    private const val ROOT_SCALE_WEIGHT = 0.6f
    private const val CHORD_TONE_WEIGHT = 0.3f
    private const val TONIC_WEIGHT      = 1.5f
    private const val DOMINANT_WEIGHT   = 1.2f
    private const val LAST_CHORD_WEIGHT = 1.3f
    private const val MOOD_MAX_BONUS    = 1.8f  // max multiplier from mood bias
    private const val TOP_N             = 3

    fun detect(
        chordNames: List<String>,
        moodBias:   Float = 0f    // -1.0 dark/minor .. 0 neutral .. +1.0 bright/major
    ): List<KeyCandidate> {
        if (chordNames.isEmpty()) return emptyList()

        val parsed = chordNames.mapNotNull { MusicTheory.parseChordName(it) }
        if (parsed.isEmpty()) return emptyList()

        val lastChord  = parsed.last()
        val clampedBias = moodBias.coerceIn(-1f, 1f)

        val candidates = MusicTheory.ALL_KEYS.mapNotNull { (root, isMinor) ->
            val scalePcs = MusicTheory.scaleSemitones(root, isMinor).toSet()

            var score      = 0f
            var matchCount = 0

            parsed.forEach { chord ->
                val degree = MusicTheory.degreeOf(chord, root, isMinor)
                if (degree != null) {
                    score += MATCH_WEIGHT
                    matchCount++
                    if (degree == 1) score += TONIC_WEIGHT
                    if (degree == 5) score += DOMINANT_WEIGHT
                } else {
                    // Relaxed pitch-class / root scoring for extended or chromatic chords (maj7, sus2, borrowed)
                    if (chord.root.semitone in scalePcs) {
                        score += ROOT_SCALE_WEIGHT
                        matchCount++
                    }
                    val chordTones = chord.midiNotes.map { it % 12 }
                    val overlapCount = chordTones.count { it in scalePcs }
                    if (overlapCount > 0) {
                        score += CHORD_TONE_WEIGHT * (overlapCount.toFloat() / chordTones.size)
                        if (matchCount == 0) matchCount++
                    }
                }
            }

            if (MusicTheory.degreeOf(lastChord, root, isMinor) == 1 || lastChord.root.semitone == root.semitone) {
                score += LAST_CHORD_WEIGHT
            }

            if (matchCount == 0) return@mapNotNull null

            // Apply mood bias — positive bias boosts major, negative boosts minor
            val moodMultiplier = when {
                clampedBias > 0f && !isMinor ->
                    1f + clampedBias * (MOOD_MAX_BONUS - 1f)
                clampedBias < 0f && isMinor  ->
                    1f + (-clampedBias) * (MOOD_MAX_BONUS - 1f)
                clampedBias > 0f && isMinor  ->
                    1f - clampedBias * 0.4f   // slight penalty for opposing mode
                clampedBias < 0f && !isMinor ->
                    1f - (-clampedBias) * 0.4f
                else -> 1f
            }.coerceAtLeast(0.1f)

            score *= moodMultiplier

            val confidence = (matchCount.toFloat() / parsed.size.toFloat()).coerceIn(0.1f, 1.0f)

            KeyCandidate(
                root       = root,
                isMinor    = isMinor,
                score      = score,
                confidence = confidence,
                label      = MusicTheory.keyLabel(root, isMinor)
            )
        }

        return candidates
            .sortedByDescending { it.score }
            .take(TOP_N)
    }
}
