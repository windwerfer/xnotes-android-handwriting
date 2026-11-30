package com.xnotes.ailasso

/** The three behaviours of the AI tool. [id] is the persistence key; never rename it. */
enum class AiMode(val id: String, val implemented: Boolean) {
    /** After a short writing pause, recent strokes are recognised and offered as a tap-to-accept suggestion. */
    CONTINUOUS("continuous", false),

    /** Lassoed ink to LaTeX, plus the PDF text layer under the lasso area. */
    LASSO_BACKGROUND("lasso_background", false),

    /** Lassoed ink to LaTeX. */
    LASSO_INK("lasso_ink", true),
    ;

    companion object {
        val DEFAULT = LASSO_INK

        /** The stored mode, or [DEFAULT] when absent, unknown, or not implemented yet. */
        fun fromId(id: String?): AiMode = entries.firstOrNull { it.id == id && it.implemented } ?: DEFAULT
    }
}
