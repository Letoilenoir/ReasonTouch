package com.reasontouch.core.data

enum class PadPreset(val displayName: String, val archetype: PadArchetype, val description: String) {
    SUSTAINED_SWELL("Sustained Swell", PadArchetype.SUSTAINED_SWELL, "Legato long sweeping holds"),
    SLOW_PULSE("Slow Pulse", PadArchetype.HARMONIC_PULSE, "Pulsed 8th-note volume gating"),
    SPARSE_FIFTHS("Sparse Fifths", PadArchetype.SUSTAINED_SWELL, "Open root-5th atmospheric voicing"),
    HARMONIC_BLOOM("Harmonic Bloom", PadArchetype.COMPING_STABS, "Syncopated off-beat chord stabs"),
    DARK_TENSION("Dark Tension", PadArchetype.RHYTHMIC_MOTION, "Staggered arpeggiated motion")
}
