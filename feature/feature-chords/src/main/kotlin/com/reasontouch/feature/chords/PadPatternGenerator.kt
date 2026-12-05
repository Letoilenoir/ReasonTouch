package com.reasontouch.feature.chords

import com.reasontouch.core.data.ChordEvent
import com.reasontouch.core.data.NoteEvent
import com.reasontouch.core.data.PadArchetype
import java.util.UUID

enum class TempoSubdivision {
    STRAIGHT_16,
    STRAIGHT_8,
    TRIPLET_8T,
    TRIPLET_16T
}

object PadPatternGenerator {

    private const val PAD_MIN_MIDI = 48 // C3
    private const val PAD_MAX_MIDI = 72 // C5

    fun transformChordsToNotes(
        chords: List<ChordEvent>,
        archetype: PadArchetype = PadArchetype.SUSTAINED_SWELL,
        subdivision: TempoSubdivision = TempoSubdivision.STRAIGHT_16,
        targetTrackId: String = "",
        beatsPerBar: Float = 4f,
        appendOffset: Float = 0f
    ): List<NoteEvent> {
        if (chords.isEmpty()) return emptyList()

        val notes = mutableListOf<NoteEvent>()

        chords.forEachIndexed { barIdx, chord ->
            val barStart = appendOffset + (barIdx * beatsPerBar)
            val chordTones = chord.midiNotes
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .map { padRegister(it) }
                .distinct()
                .sorted()

            if (chordTones.isEmpty()) return@forEachIndexed

            val stepDuration = when (subdivision) {
                TempoSubdivision.STRAIGHT_16 -> 0.25f
                TempoSubdivision.STRAIGHT_8 -> 0.5f
                TempoSubdivision.TRIPLET_8T -> 0.3333f
                TempoSubdivision.TRIPLET_16T -> 0.1666f
            }

            when (archetype) {
                PadArchetype.SUSTAINED_SWELL -> {
                    // Timing: beat 1 (offset = 0)
                    // Length: 98-100% of chord duration
                    // Velocity: bass/root slightly stronger (+6), upper extensions softer (-4)
                    chordTones.forEachIndexed { idx, tone ->
                        val vel = if (idx == 0) 69 else 59 // Base ~63
                        notes.add(
                            NoteEvent(
                                id = UUID.randomUUID().toString(),
                                trackId = targetTrackId,
                                pitch = (108 - tone).coerceIn(0, 87),
                                beat = barStart,
                                duration = beatsPerBar * 0.99f,
                                velocity = vel.coerceIn(1, 127)
                            )
                        )
                    }
                }
                PadArchetype.HARMONIC_PULSE -> {
                    // Timing: every 8th or 16th subdivision
                    // Length: 55% gate of step duration
                    // Velocity: downbeat 88, off-beat 8th 66, 16th subdivision 52
                    val interval = if (subdivision == TempoSubdivision.STRAIGHT_16) 0.25f else 0.5f
                    var b = 0f
                    while (b < beatsPerBar) {
                        val isDownbeat = (b % 1f) < 0.001f
                        val isOffbeat8th = (b % 0.5f) < 0.001f
                        val vel = when {
                            isDownbeat -> 88
                            isOffbeat8th -> 66
                            else -> 52
                        }
                        chordTones.forEach { tone ->
                            notes.add(
                                NoteEvent(
                                    id = UUID.randomUUID().toString(),
                                    trackId = targetTrackId,
                                    pitch = (108 - tone).coerceIn(0, 87),
                                    beat = barStart + b,
                                    duration = interval * 0.55f,
                                    velocity = vel
                                )
                            )
                        }
                        b += interval
                    }
                }
                PadArchetype.COMPING_STABS -> {
                    // Timing: off-beats (+0.5, +1.0 ghost, +2.5)
                    // Length: staccato bursts (20-25% of quarter note)
                    // Velocity: primary off-beats 95, ghost stab 64
                    val stabs = listOf(
                        0.5f to 95,
                        1.0f to 64,
                        2.5f to 95
                    )
                    stabs.forEach { (offset, vel) ->
                        if (offset < beatsPerBar) {
                            chordTones.forEach { tone ->
                                notes.add(
                                    NoteEvent(
                                        id = UUID.randomUUID().toString(),
                                        trackId = targetTrackId,
                                        pitch = (108 - tone).coerceIn(0, 87),
                                        beat = barStart + offset,
                                        duration = 0.22f,
                                        velocity = vel
                                    )
                                )
                            }
                        }
                    }
                }
                PadArchetype.RHYTHMIC_MOTION -> {
                    // Timing: sorted low-to-high, staggered across 8th-note steps (toneIdx * 0.5f)
                    // Length: sustained from entry to end of bar (remainingDuration * 0.95f)
                    // Velocity: ascending dynamic contour starting at 62 + 6 per higher voice (clamped to 96)
                    chordTones.forEachIndexed { toneIdx, tone ->
                        val staggeredOffset = toneIdx * 0.5f
                        if (staggeredOffset < beatsPerBar) {
                            val remainingDuration = (beatsPerBar - staggeredOffset).coerceAtLeast(0.5f)
                            val vel = (62 + (toneIdx * 6)).coerceIn(1, 96)
                            notes.add(
                                NoteEvent(
                                    id = UUID.randomUUID().toString(),
                                    trackId = targetTrackId,
                                    pitch = (108 - tone).coerceIn(0, 87),
                                    beat = barStart + staggeredOffset,
                                    duration = remainingDuration * 0.95f,
                                    velocity = vel
                                )
                            )
                        }
                    }
                }
            }
        }
        return notes
    }

    private fun padRegister(midiNote: Int): Int {
        var n = midiNote % 12
        n += 48 // C3 range
        while (n < PAD_MIN_MIDI) n += 12
        while (n > PAD_MAX_MIDI) n -= 12
        return n.coerceIn(PAD_MIN_MIDI, PAD_MAX_MIDI)
    }
}
