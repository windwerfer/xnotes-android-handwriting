package com.xnotes.ailasso

import com.xnotes.ailasso.core.Exchange
import com.xnotes.ailasso.core.FormulaAlternative
import com.xnotes.ailasso.core.ItemSpace
import com.xnotes.ailasso.core.ListSpace
import com.xnotes.canvas.CanvasState
import com.xnotes.canvas.Selected
import com.xnotes.core.geometry.Rect
import com.xnotes.core.history.Command
import com.xnotes.core.history.History
import com.xnotes.core.infinite.InfiniteDocument
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The thin glue between the editors and the AI lasso (the editors call these one-liners; D23). It owns no state: a
 * lasso builds a [ReplaceTarget] that remembers the strokes and where they live, and "Restore ink" is a plain function
 * of the selected formula. Paged pages and the infinite canvas differ only in their [ItemSpace] and how they repaint.
 */
object AiHooks {
    /** The renderer used for every formula; swapped in tests of the builder, never here. */
    private val renderer: FormulaRenderer by lazy { MathFormulaRenderer() }

    // --- paged notebook ---

    /** A lasso in a paged note: recognise, and offer Replace on the page that holds most of the ink. */
    fun pagedLasso(members: List<Selected>, state: CanvasState, history: History, onChanged: () -> Unit) {
        val pick = XnotesInk.pagedPick(members, state.document.pages)
        val ink = pick?.strokes?.mapNotNull { XnotesInk.toInk(it) }.orEmpty()
        val target = pick?.takeIf { it.strokes.isNotEmpty() }?.let { p ->
            ReplaceTarget { latex, confidence, alts ->
                val repaint: (Rect) -> Unit = { r -> if (!state.repairRegion(p.page, r)) state.invalidatePage(p.page) }
                replace(p.strokes, ListSpace(p.page.items), p.page, latex, confidence, alts, history) { region ->
                    state.document.dirty = true
                    repaint(region)
                    onChanged()
                }
            }
        }
        com.xnotes.ailasso.AiLasso.onLasso(ink, target)
    }

    /** "Restore ink" on a formula of a paged note; false when [formula] is not on any page. */
    fun pagedRestore(formula: ImageItem, state: CanvasState, history: History, onChanged: () -> Unit): Boolean {
        val page = state.document.pages.firstOrNull { p -> p.items.any { it === formula } } ?: return false
        return restore(formula, ListSpace(page.items), page, history) { region ->
            state.document.dirty = true
            if (!state.repairRegion(page, region)) state.invalidatePage(page)
            onChanged()
        }
    }

    // --- infinite canvas ---

    /** A lasso on the infinite canvas; [candidates] is the back-to-front item list the lasso was matched against. */
    fun canvasLasso(
        members: List<CanvasItem>,
        candidates: List<CanvasItem>,
        document: () -> InfiniteDocument,
        history: History,
        onChanged: () -> Unit,
    ) {
        val strokes = XnotesInk.canvasStrokes(members, candidates)
        val ink = strokes.mapNotNull { XnotesInk.toInk(it) }
        val target = strokes.takeIf { it.isNotEmpty() }?.let { s ->
            ReplaceTarget { latex, confidence, alts ->
                replace(s, CanvasSpace(document()), null, latex, confidence, alts, history) { onChanged() }
            }
        }
        com.xnotes.ailasso.AiLasso.onLasso(ink, target)
    }

    /** "Restore ink" on a formula of the infinite canvas. */
    fun canvasRestore(formula: ImageItem, document: InfiniteDocument, history: History, onChanged: () -> Unit): Boolean =
        restore(formula, CanvasSpace(document), null, history) { onChanged() }

    // --- shared ---

    /** The formula picture of a selection of exactly one replaced formula, else null (what the selection menu asks). */
    fun selectedFormula(selected: List<CanvasItem>): ImageItem? =
        (selected.singleOrNull() as? ImageItem)?.takeIf { it.formula?.ink?.isNotEmpty() == true }

    private suspend fun replace(
        strokes: List<Stroke>,
        space: ItemSpace<CanvasItem>,
        page: Page?,
        latex: String,
        confidence: Double,
        alternatives: List<FormulaAlternative>,
        history: History,
        committed: (Rect) -> Unit,
    ): Boolean {
        // Setting the formula and writing its picture take a moment: off the main thread. The swap itself is quick.
        val dir: File = com.xnotes.ailasso.AiLasso.formulaDir
        val item = withContext(Dispatchers.Default) {
            FormulaReplacer.build(strokes, latex, confidence, alternatives, renderer, dir)
        } ?: return false
        val swap = Exchange(space, strokes, listOf<CanvasItem>(item))
        if (!swap.forward()) return false
        history.push(ReplaceInk(swap, page, strokes + item))
        committed(regionOf(strokes + item))
        return true
    }

    private fun restore(formula: ImageItem, space: ItemSpace<CanvasItem>, page: Page?, history: History, committed: (Rect) -> Unit): Boolean {
        val link = formula.formula ?: return false
        if (link.ink.isEmpty()) return false
        val swap = Exchange(space, listOf<CanvasItem>(formula), link.ink)
        val command: Command = RestoreInk(swap, page, formula, link.ink)
        command.redo()
        if (!swap.applied) return false
        history.push(command)
        committed(regionOf(link.ink + formula))
        return true
    }

    private fun regionOf(items: List<CanvasItem>): Rect = items.map { it.paintBounds() }.reduce { a, b -> a.union(b) }
}
