package com.reasontouch.feature.chords

import com.reasontouch.core.data.ChordEvent
import com.reasontouch.core.data.NoteEvent
import com.reasontouch.core.data.PadArchetype
import java.util.UUID

object PadGenerator {

    private const val PAD_MIN_MIDI = 48 // C3
    private const val PAD_MAX_MIDI = 72 // C5

    fun generate(
        chords: List<ChordEvent>,
        targetTrackId: String,
        beatsPerBar: Float = 4f,
        appendOffset: Float = 0f,
        archetype: PadArchetype = PadArchetype.SUSTAINED_SWELL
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

            when (archetype) {
                PadArchetype.SUSTAINED_SWELL -> {
                    chordTones.forEach { tone ->
                        notes.add(
                            NoteEvent(
                                id = UUID.randomUUID().toString(),
                                trackId = targetTrackId,
                                pitch = (108 - tone).coerceIn(0, 87),
                                beat = barStart,
                                duration = beatsPerBar * 0.98f,
                                velocity = 70
                            )
                        )
                    }
                }
                PadArchetype.HARMONIC_PULSE -> {
                    val pulseInterval = 0.5f
                    var b = 0f
                    while (b < beatsPerBar) {
                        chordTones.forEach { tone ->
                            notes.add(
                                NoteEvent(
                                    id = UUID.randomUUID().toString(),
                                    trackId = targetTrackId,
                                    pitch = (108 - tone).coerceIn(0, 87),
                                    beat = barStart + b,
                                    duration = pulseInterval * 0.8f,
                                    velocity = if (b % 1f == 0f) 85 else 60
                                )
                            )
                        }
                        b += pulseInterval
                    }
                }
                PadArchetype.COMPING_STABS -> {
                    val stabs = listOf(0.5f, 1.5f, 2.5f, 3.5f)
                    stabs.forEach { offset ->
                        if (offset < beatsPerBar) {
                            chordTones.forEach { tone ->
                                notes.add(
                                    NoteEvent(
                                        id = UUID.randomUUID().toString(),
                                        trackId = targetTrackId,
                                        pitch = (108 - tone).coerceIn(0, 87),
                                        beat = barStart + offset,
                                        duration = 0.35f,
                                        velocity = 90
                                    )
                                )
                            }
                        }
                    }
                }
                PadArchetype.RHYTHMIC_MOTION -> {
                    chordTones.forEachIndexed { toneIdx, tone ->
                        val staggeredOffset = (toneIdx * 0.25f) % beatsPerBar
                        notes.add(
                            NoteEvent(
                                id = UUID.randomUUID().toString(),
                                trackId = targetTrackId,
                                pitch = (108 - tone).coerceIn(0, 87),
                                beat = barStart + staggeredOffset,
                                duration = 0.8f,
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
