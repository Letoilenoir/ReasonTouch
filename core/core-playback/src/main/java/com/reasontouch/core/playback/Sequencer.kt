package com.reasontouch.core.playback

import com.reasontouch.core.audio.DrumSamplePlayer
import com.reasontouch.core.audio.Sf2Player
import com.reasontouch.core.data.MidiTrack
import com.reasontouch.core.data.NoteEvent
import com.reasontouch.core.data.SessionRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.ceil
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Sequencer @Inject constructor(
    private val repository: SessionRepository,
    private val sf2Player: Sf2Player,
    private val drumPlayer: DrumSamplePlayer
) {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var job: Job? = null
    private var passJob: Job? = null

    private val CHORD_AUDITION_DUR_SEC = 0.5f

    suspend fun playSession(sessionId: String, transport: MutableStateFlow<TransportState>) {
        if (transport.value.isPlaying) return

        val session = repository.getSession(sessionId).first()
        val packId = session?.packId ?: "default"

        val tracks = repository.getTracksForSession(sessionId).first()
        val allNotes = tracks.associate { it.id to repository.getNotesForTrackOnce(it.id) }

        val bpm = transport.value.bpm
        val beatDurMs = 60000.0 / bpm
        val loopMode = transport.value.loopEnabled
        val loopS = transport.value.loopStart
        val loopE = transport.value.loopEnd
        val endBeat = if (loopMode) loopE else computeEndBeat(allNotes)

        transport.update { it.copy(isPlaying = true) }

        passJob?.cancel()
        passJob = SupervisorJob()
        var passScope = CoroutineScope(Dispatchers.IO + passJob!!)

        fun isDrumTrack(track: MidiTrack) =
            track.midiChannel == 9 || track.name.uppercase() in listOf("DRUM", "DRUMS")

        fun gmProgram(track: MidiTrack) = track.gmProgram

        fun buildClusters(notes: List<NoteEvent>): List<Float> {
            val sorted = notes.sortedBy { it.beat }
            val clusters = mutableListOf<Float>()
            var last = Float.MIN_VALUE
            sorted.forEach { n ->
                if (n.beat - last > 0.5f) {
                    last = n.beat
                    clusters.add(last)
                }
            }
            return clusters
        }

        fun ringDur(note: NoteEvent, clusters: List<Float>): Float {
            val myCluster = clusters.lastOrNull { it <= note.beat + 0.001f } ?: note.beat
            val next = clusters.firstOrNull { it > myCluster + 0.001f }
            return if (next != null) {
                val gapSec = ((next - myCluster) * beatDurMs / 1000.0).toFloat()
                minOf(CHORD_AUDITION_DUR_SEC, gapSec).coerceAtLeast(0.1f)
            } else CHORD_AUDITION_DUR_SEC
        }

        fun schedulePass(fromBeat: Float, originMs: Long) {
            tracks.forEach { track ->
                if (track.muted) return@forEach
                val notes = allNotes[track.id] ?: emptyList()
                val clusters = buildClusters(notes)
                val program = gmProgram(track)
                val isDrum = isDrumTrack(track)
                val supportsPitch = track.supportsPitchControls

                notes.filter { it.beat >= fromBeat && it.beat < endBeat }
                    .forEachIndexed { index, note ->
                        val rawTranspose = if (supportsPitch) track.transpose else 0
                        val transposedPitch = (note.pitch + rawTranspose).coerceIn(0, 127)

                        var finalPitch = transposedPitch
                        var velocityFactor = 1.0f
                        val groove = track.grooveModifier.uppercase()
                        val paradiddle = track.grooveType.uppercase()

                        val activeModifier = when {
                            groove.contains("ACCENT") || paradiddle.contains("ACCENT") -> "ACCENT"
                            groove.contains("OCTAVE") || paradiddle.contains("OCTAVE") -> "OCTAVE"
                            groove.contains("ROOT_FIFTH") || paradiddle.contains("ROOT_FIFTH") -> "ROOT_FIFTH"
                            else -> "OFF"
                        }

                        if (isDrum) {
                            when (activeModifier) {
                                "ACCENT" -> {
                                    if (abs(note.beat % 1f) < 0.001f) velocityFactor = 1.3f
                                    else if (index % 2 == 1) velocityFactor = 0.85f
                                }
                                "OCTAVE" -> {
                                    if (index % 4 in 2..3) velocityFactor = 1.2f
                                }
                                else -> {
                                    if (abs(note.beat % 1f) < 0.001f) velocityFactor = 1.15f
                                }
                            }
                        } else {
                            when (activeModifier) {
                                "ACCENT" -> {
                                    if (abs(note.beat % 1f) < 0.001f) velocityFactor = 1.25f
                                }
                                "OCTAVE" -> {
                                    if (index % 2 == 1) finalPitch = (transposedPitch + 12).coerceIn(0, 127)
                                }
                                "ROOT_FIFTH" -> {
                                    if (index % 2 == 1) finalPitch = (transposedPitch + 7).coerceIn(0, 127)
                                }
                                "OFF" -> {}
                            }
                        }

                        val grooveOffset = when {
                            (groove.contains("SWING") || paradiddle.contains("SWING")) && (abs(note.beat % 1f) > 0.001f) -> 0.04f
                            else -> 0f
                        }
                        val scheduledBeat = note.beat + grooveOffset
                        val delayMs = ((scheduledBeat - fromBeat) * beatDurMs).toLong()
                        val dur = ringDur(note, clusters)
                        val trackId = track.id

                        passScope.launch {
                            val wait = originMs + delayMs - System.currentTimeMillis()
                            if (wait > 0) delay(wait)
                            if (!transport.value.isPlaying) return@launch

                            val liveTracks = repository.getTracksForSession(sessionId).first()
                            val liveTrack = liveTracks.firstOrNull { it.id == trackId }
                            if (liveTrack == null || liveTrack.muted) return@launch

                            val vol = liveTrack.volume
                            val liveProgram = gmProgram(liveTrack)
                            val vel = (note.velocity * vol * velocityFactor).toInt().coerceIn(1, 127)
                            val midi = (108 - finalPitch).coerceIn(0, 127)

                            if (isDrum) drumPlayer.play(midi, vel, packId, track.name)
                            else sf2Player.playNote(midi, dur, vel, liveProgram, packId, track.name)
                        }
                    }
            }
        }

        job?.cancel()
        job = scope.launch(Dispatchers.Main) {
            var origin = System.currentTimeMillis()
            var passStart = transport.value.playheadBeat

            schedulePass(passStart, origin)

            while (transport.value.isPlaying) {
                val elapsed = System.currentTimeMillis() - origin
                val beat = passStart + (elapsed / beatDurMs).toFloat()

                when {
                    beat >= endBeat && loopMode -> {
                        origin = System.currentTimeMillis()
                        passStart = loopS
                        transport.update { it.copy(playheadBeat = loopS) }
                        passJob?.cancel()
                        passJob = SupervisorJob()
                        passScope = CoroutineScope(Dispatchers.IO + passJob!!)
                        schedulePass(loopS, origin)
                    }

                    beat >= endBeat -> {
                        transport.update { it.copy(playheadBeat = endBeat, isPlaying = false) }
                        break
                    }

                    else -> transport.update { it.copy(playheadBeat = beat) }
                }

                delay(16)
            }
        }
    }

    fun stop(transport: MutableStateFlow<TransportState>) {
        job?.cancel()
        job = null
        passJob?.cancel()
        passJob = null
        transport.update { it.copy(isPlaying = false, playheadBeat = 0f) }
    }

    fun rewind(transport: MutableStateFlow<TransportState>) {
        stop(transport)
        transport.update { it.copy(playheadBeat = 0f) }
    }

    private fun computeEndBeat(allNotes: Map<String, List<NoteEvent>>): Float {
        var maxB = 4f
        allNotes.values.flatten().forEach { n ->
            if (n.beat + n.duration > maxB) maxB = n.beat + n.duration
        }
        return ceil(maxB / 4f) * 4f
    }
}
