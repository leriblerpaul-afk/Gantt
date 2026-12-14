package com.gantt.personal.domain

/** Palette prédéfinie des groupes (ARGB). Couleurs harmonieuses, contrastées, non agressives. */
object GroupPalette {
    val colors: List<Long> = listOf(
        0xFF6366F1, // indigo
        0xFF334FBC, // bleu profond
        0xFF14B8A6, // turquoise
        0xFF22C55E, // vert
        0xFFF59E0B, // ambre
        0xFFEC4899, // rose
        0xFF8B5CF6, // violet
        0xFF0EA5E9, // ciel
        0xFF64748B, // ardoise
        0xFFEF4444, // rouge doux
    )

    fun forIndex(i: Int): Long = colors[((i % colors.size) + colors.size) % colors.size]
}
