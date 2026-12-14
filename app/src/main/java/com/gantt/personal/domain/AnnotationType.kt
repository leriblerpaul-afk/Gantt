package com.gantt.personal.domain

/** Catégories facultatives d'annotation. Le code est stocké en base (stable). */
enum class AnnotationType(val code: String, val label: String) {
    MEETING_PERSON("rencontre", "Rencontre"),
    MEETING("reunion", "Réunion"),
    CALL("appel", "Appel téléphonique"),
    EMAIL("courriel", "Courriel"),
    FIELD_VISIT("terrain", "Visite de terrain"),
    DOCUMENT("document", "Document"),
    DECISION("decision", "Décision"),
    WARNING("vigilance", "Point de vigilance"),
    OTHER("autre", "Autre");

    companion object {
        fun fromCode(code: String?): AnnotationType? = entries.firstOrNull { it.code == code }
    }
}
