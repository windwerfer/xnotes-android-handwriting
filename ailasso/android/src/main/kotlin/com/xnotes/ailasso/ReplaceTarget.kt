package com.xnotes.ailasso

import com.xnotes.ailasso.core.FormulaAlternative

/**
 * What the host does when the user taps "Replace" on the result sheet: hide the lassoed ink behind the recognised
 * formula, in whatever document mode the lasso happened in. Created by the host at lasso time (it knows the page or
 * canvas and its undo history); the library only hands the result over.
 */
fun interface ReplaceTarget {
    /** True when the formula was put in place; false when it could not be drawn (the sheet then says so and stays open). */
    suspend fun replace(latex: String, confidence: Double, alternatives: List<FormulaAlternative>): Boolean
}
