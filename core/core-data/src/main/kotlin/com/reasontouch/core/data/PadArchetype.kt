package com.reasontouch.core.data

enum class PadArchetype(val displayName: String, val description: String) {
    SUSTAINED_SWELL("Sustained Swell", "Legato / Pad Baseline: long sweeping holds, minimal movement"),
    HARMONIC_PULSE("Harmonic Pulse", "Pulsed / Gated: 8th or 16th-note volume/note gating in sync with tempo"),
    COMPING_STABS("Comping Stabs", "Syncopated Accents: short rhythmic chord strikes on off-beats, leaving downbeats open"),
    RHYTHMIC_MOTION("Rhythmic Motion", "Arpeggiated / Floating: staggered chord voicing entries across subdivisions")
}
