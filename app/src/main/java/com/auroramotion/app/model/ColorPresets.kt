package com.auroramotion.app.model

object ColorPresets {
    const val DEFAULT_ID = "aurora_borealis"

    val all: List<AuroraPalette> = listOf(
        // Default: Mint Cyan + Lavender + Soft Pearl (calm, readable over content)
        AuroraPalette(
            id = "aurora_borealis",
            name = "Aurora Borealis",
            colors = intArrayOf(0xFF5CF2D6.toInt(), 0xFFB794F6.toInt(), 0xFFEAF8FF.toInt())
        ),
        AuroraPalette(
            id = "galaxy_nebula",
            name = "Galaxy Nebula",
            colors = intArrayOf(0xFF6B7BFF.toInt(), 0xFFC07BFF.toInt(), 0xFF5EE7DF.toInt())
        ),
        AuroraPalette(
            id = "apple_intelligence_inspired",
            name = "Apple Intelligence Inspired",
            colors = intArrayOf(0xFF8AB4FF.toInt(), 0xFFD08BFF.toInt(), 0xFFFF96B6.toInt(), 0xFFFFC07A.toInt())
        ),
        AuroraPalette(
            id = "holographic_rainbow",
            name = "Holographic Rainbow",
            colors = intArrayOf(0xFF7CF4E2.toInt(), 0xFF8CB8FF.toInt(), 0xFFE29BFF.toInt(), 0xFFFFB7C5.toInt())
        ),
        AuroraPalette(
            id = "ocean_cyan",
            name = "Ocean Cyan",
            colors = intArrayOf(0xFF39D5FF.toInt(), 0xFF5CE1E6.toInt(), 0xFFC8F6FF.toInt())
        ),
        AuroraPalette(
            id = "cosmic_purple",
            name = "Cosmic Purple",
            colors = intArrayOf(0xFF7B61FF.toInt(), 0xFFB76EFB.toInt(), 0xFFE6C8FF.toInt())
        ),
        AuroraPalette(
            id = "sunset_gradient",
            name = "Sunset Gradient",
            colors = intArrayOf(0xFFFF8F70.toInt(), 0xFFFFB28A.toInt(), 0xFFE58CFF.toInt())
        ),
        AuroraPalette(
            id = "emerald_energy",
            name = "Emerald Energy",
            colors = intArrayOf(0xFF3CE3A2.toInt(), 0xFF74F2CE.toInt(), 0xFFD9FFF1.toInt())
        ),
        AuroraPalette(
            id = "pearl_white",
            name = "Pearl White",
            colors = intArrayOf(0xFFEAF3FF.toInt(), 0xFFDCE7FF.toInt(), 0xFFFDFBFF.toInt())
        ),
        AuroraPalette(
            id = "electric_blue",
            name = "Electric Blue",
            colors = intArrayOf(0xFF4C8DFF.toInt(), 0xFF5BE2FF.toInt(), 0xFFD6EEFF.toInt())
        ),
        AuroraPalette(
            id = "amoled_minimal",
            name = "AMOLED Minimal",
            colors = intArrayOf(0xFFA8C5DA.toInt(), 0xFF6B859C.toInt(), 0xFFDCEAF5.toInt())
        )
    )

    val defaultPreset: AuroraPalette
        get() = all.first()

    fun findById(id: String): AuroraPalette? = all.firstOrNull { it.id == id }
}
