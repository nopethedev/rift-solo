package com.nopethedev.riftsolo.core.theme

/** Accent colours the user can pick (Settings → Appearance). ARGB, shared by the phone and desktop palettes. */
data class AccentPreset(
    val id: String, val label: String,
    /** Buttons, switches, highlights. */
    val accent: Long,
    val dark: Long,
    val light: Long,
    val pale: Long,
    /** Deep tint behind headers and the now playing screen. */
    val deep: Long,
)

/** Background styles: the usual near-black, or true black for OLED screens. */
data class BackgroundPreset(val id: String, val label: String, val bg: Long, val surface: Long, val surface2: Long, val line: Long, val side: Long)

object Themes {
    val accents = listOf(
        AccentPreset("violet", "Violet", 0xFF8B5CF6, 0xFF6D28D9, 0xFFA78BFA, 0xFFC4B5FD, 0xFF4C1D95),
        AccentPreset("blue", "Blue", 0xFF3B82F6, 0xFF1D4ED8, 0xFF60A5FA, 0xFFBFDBFE, 0xFF1E3A8A),
        AccentPreset("cyan", "Cyan", 0xFF06B6D4, 0xFF0E7490, 0xFF22D3EE, 0xFFA5F3FC, 0xFF164E63),
        AccentPreset("green", "Green", 0xFF22C55E, 0xFF15803D, 0xFF4ADE80, 0xFFBBF7D0, 0xFF14532D),
        AccentPreset("amber", "Amber", 0xFFF59E0B, 0xFFB45309, 0xFFFBBF24, 0xFFFDE68A, 0xFF78350F),
        AccentPreset("orange", "Orange", 0xFFF97316, 0xFFC2410C, 0xFFFB923C, 0xFFFED7AA, 0xFF7C2D12),
        AccentPreset("red", "Red", 0xFFEF4444, 0xFFB91C1C, 0xFFF87171, 0xFFFECACA, 0xFF7F1D1D),
        AccentPreset("pink", "Pink", 0xFFEC4899, 0xFFBE185D, 0xFFF472B6, 0xFFFBCFE8, 0xFF831843),
    )
    val backgrounds = listOf(
        BackgroundPreset("dark", "Dark", 0xFF0B0B12, 0xFF181824, 0xFF212133, 0xFF2A2A3D, 0xFF000000),
        BackgroundPreset("black", "Black (OLED)", 0xFF000000, 0xFF101014, 0xFF1A1A20, 0xFF25252D, 0xFF000000),
        BackgroundPreset("dim", "Dim", 0xFF16161D, 0xFF22222C, 0xFF2C2C38, 0xFF383846, 0xFF0C0C10),
    )
    fun accent(id: String) = accents.firstOrNull { it.id == id } ?: accents[0]
    fun background(id: String) = backgrounds.firstOrNull { it.id == id } ?: backgrounds[0]
}
