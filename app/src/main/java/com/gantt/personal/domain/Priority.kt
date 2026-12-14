package com.gantt.personal.domain

enum class Priority(val value: Int, val label: String) {
    NONE(0, "Aucune"),
    LOW(1, "Basse"),
    NORMAL(2, "Normale"),
    HIGH(3, "Haute");

    companion object {
        fun of(v: Int) = entries.firstOrNull { it.value == v } ?: NONE
    }
}
