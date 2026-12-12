package com.reasontouch.feature.chords

import com.reasontouch.core.midi.StepState
import java.util.UUID

data class StepPattern(
    val steps: List<StepState>,
    val id: String = UUID.randomUUID().toString()
) {
    init { require(steps.size == 16) { "Pattern must have exactly 16 steps" } }
    
    companion object {
        val EMPTY = StepPattern(List(16) { StepState.OFF }, id = "EMPTY")
    }
    
    override fun equals(other: Any?): Boolean = 
        this === other || (other is StepPattern && this.id == other.id)
    
    override fun hashCode(): Int = id.hashCode()
}

object StrumPatterns {
    private fun p(id: String, vararg s: String) = StepPattern(
        steps = s.map {
            when (it) { "D" -> StepState.DOWN; "U" -> StepState.UP; else -> StepState.OFF }
        },
        id = id
    )

    val groups: Map<String, Map<String, StepPattern>> = mapOf(
        "Core" to mapOf(
            "All Down"           to p("all_down", "D","D","D","D","D","D","D","D","D","D","D","D","D","D","D","D"),
            "Down/Up 8ths"       to p("down_up_8ths", "D","_","U","_","D","_","U","_","D","_","U","_","D","_","U","_"),
            "Folk"               to p("folk", "D","_","D","U","_","U","D","U","D","_","D","U","_","U","D","U"),
            "Rock D-DU-UDU"      to p("rock_d_du_udu", "D","_","D","U","_","U","D","U","D","_","D","U","_","U","D","U"),
            "Reggae Skank"       to p("reggae_skank", "_","_","U","_","_","_","U","_","_","_","U","_","_","_","U","_"),
            "Bossa Nova"         to p("bossa_nova", "D","_","_","D","_","U","_","D","D","_","_","D","_","U","_","D"),
            "Ballad"             to p("ballad", "D","_","_","_","D","_","_","_","D","_","_","_","D","_","_","_"),
            "Clear"              to StepPattern.EMPTY
        ),
        "Guitar" to mapOf(
            "Ska Upstroke"       to p("ska_upstroke", "_","U","_","U","_","U","_","U","_","U","_","U","_","U","_","U"),
            "Ska w/ Lead-in"     to p("ska_leadin", "D","U","_","U","_","U","_","U","_","U","_","U","_","U","_","U"),
            "Funk 16ths"         to p("funk_16ths", "D","D","_","D","_","D","D","_","D","_","D","D","_","D","_","D"),
            "Funk Chop"          to p("funk_chop", "_","_","_","_","D","U","_","_","_","_","_","_","D","U","_","_"),
            "JB Groove"          to p("jb_groove", "D","_","_","U","_","_","D","U","D","_","_","U","_","_","D","U"),
            "Country Boom-Chick" to p("country_boom_chick", "D","_","_","_","U","_","_","_","D","_","_","_","U","_","_","_"),
            "Country Walkdown"   to p("country_walkdown", "D","_","_","_","U","_","D","_","D","_","_","_","U","_","D","_"),
            "Soul Ghost"         to p("soul_ghost", "D","U","_","U","D","U","_","U","D","U","_","U","D","U","_","U"),
            "Philly Soul"        to p("philly_soul", "D","_","U","_","_","U","D","U","D","_","U","_","_","U","D","U"),
            "Motown"             to p("motown", "D","_","_","U","D","_","_","U","D","_","_","U","D","_","_","U")
        )
    )

    val all: Map<String, StepPattern> = groups.values.fold(mutableMapOf()) { acc, group ->
        acc.also { it.putAll(group) }
    }
}

data class StrumSpeedPreset(
    val label: String,
    val beatsPerString: Double,
    val description: String
)

val STRUM_SPEED_PRESETS = listOf(
    StrumSpeedPreset("Instant",    0.00,  "All strings fire simultaneously"),
    StrumSpeedPreset("Flick",      0.005, "Near-instant snap"),
    StrumSpeedPreset("Fast Strum", 0.01,  "Quick but perceptible roll"),
    StrumSpeedPreset("Natural",    0.02,  "Default acoustic strum"),
    StrumSpeedPreset("Lazy",       0.03,  "Relaxed roll, laid-back feel"),
    StrumSpeedPreset("Slow Roll",  0.05,  "Wide arpeggio-like sweep"),
    StrumSpeedPreset("Harp Sweep", 0.08,  "Very wide roll, classical")
)

data class GmInstrument(val label: String, val program: Int)

val GM_GUITARS = listOf(
    GmInstrument("Acoustic Nylon", 24),
    GmInstrument("Acoustic Steel", 25),
    GmInstrument("Electric Jazz",  26),
    GmInstrument("Electric Clean", 27),
    GmInstrument("Overdriven",     29),
    GmInstrument("Distortion",      30)
)

data class ProgressionBar(
    val chordName: String,
    val positionName: String,
    val notes: Array<Int?>,
    val pattern: StepPattern,
    val durationBeats: Double,
    val tempoBpm: Int,
    val strumSpeed: Double,
    val instrument: GmInstrument
)
