package com.reasontouch.feature.chords

import com.reasontouch.core.data.ChordEvent
import com.reasontouch.core.data.NoteEvent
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
                    chordTones.forEach { tone ->
                        notes.add(
                            NoteEvent(
                                id = UUID.randomUUID().toString(),
                                trackId = targetTrackId,
                                pitch = (108 - tone).coerceIn(0, 87),
                                beat = barStart,
                                duration = beatsPerBar * 1.05f,
                                velocity = 65
                            )
                        )
                    }
                }
                PadArchetype.HARMONIC_PULSE -> {
                    var b = 0f
                    while (b < beatsPerBar) {
                        val isDownbeat = (b % 1f) < 0.001f
                        val vel = if (isDownbeat) 85 else 60
                        chordTones.forEach { tone ->
                            notes.add(
                                NoteEvent(
                                    id = UUID.randomUUID().toString(),
                                    trackId = targetTrackId,
                                    pitch = (108 - tone).coerceIn(0, 87),
                                    beat = barStart + b,
                                    duration = stepDuration * 0.85f,
                                    velocity = vel
                                )
                            )
                        }
                        b += stepDuration
                    }
                }
                PadArchetype.COMPING_STABS -> {
                    val offBeats = listOf(1.5f, 3.5f, 0.5f, 2.5f)
                    offBeats.forEach { offset ->
                        if (offset < beatsPerBar) {
                            chordTones.forEach { tone ->
                                notes.add(
                                    NoteEvent(
                                        id = UUID.randomUUID().toString(),
                                        trackId = targetTrackId,
                                        pitch = (108 - tone).coerceIn(0, 87),
                                        beat = barStart + offset,
                                        duration = 0.2f, // staccato <= 16th note duration
                                        velocity = 88
                                    )
                                )
                            }
                        }
                    }
                }
                PadArchetype.RHYTHMIC_MOTION -> {
                    chordTones.forEachIndexed { toneIdx, tone ->
                        val staggeredOffset = (toneIdx * stepDuration) % beatsPerBar
                        notes.add(
                            NoteEvent(
                                id = UUID.randomUUID().toString(),
                                trackId = targetTrackId,
                                pitch = (108 - tone).coerceIn(0, 87),
                                beat = barStart + staggeredOffset,
                                duration = stepDuration * 1.5f,
                                velocity = 75
                            )
                        )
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
