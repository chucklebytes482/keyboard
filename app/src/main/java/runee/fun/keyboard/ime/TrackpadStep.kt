package runee.`fun`.keyboard.ime

/** Hasil satu event drag trackpad spasi: sisa jarak untuk event berikutnya dan jumlah langkah kursor. */
internal data class TrackpadStep(val remainder: Float, val steps: Int)

/**
 * Satu event drag menggeser kursor paling banyak satu karakter. Jarak berlebih (jari bergerak cepat
 * dalam satu event) dibuang sebagian, sisanya dibatasi setengah langkah, supaya kursor tidak mengejar
 * setelah jari berhenti dan tidak melompat banyak karakter sekaligus.
 */
internal fun takeTrackpadStep(accum: Float, stepPx: Float): TrackpadStep {
    if (stepPx <= 0f) return TrackpadStep(accum, 0)
    val half = stepPx / 2f
    return when {
        accum >= stepPx -> TrackpadStep((accum - stepPx).coerceIn(0f, half), 1)
        accum <= -stepPx -> TrackpadStep((accum + stepPx).coerceIn(-half, 0f), -1)
        else -> TrackpadStep(accum, 0)
    }
}
