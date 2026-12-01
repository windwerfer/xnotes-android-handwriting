package com.xnotes.ailasso.core

/** The ordered item list a swap works on (a page's items, or the infinite canvas), by identity; z-order = index. */
interface ItemSpace<T> {
    fun indexOf(item: T): Int

    fun insert(at: Int, item: T)

    fun removeAll(items: List<T>)

    val size: Int
}

/** [ItemSpace] over a plain list, compared by identity (items are never `equals`-compared in xnotes). */
class ListSpace<T>(val list: MutableList<T>) : ItemSpace<T> {
    override fun indexOf(item: T): Int = list.indexOfFirst { it === item }

    override fun insert(at: Int, item: T) = list.add(at.coerceIn(0, list.size), item)

    override fun removeAll(items: List<T>) {
        list.removeAll { e -> items.any { it === e } }
    }

    override val size: Int get() = list.size
}

/**
 * Exchanges one group of items for another at the same z position: [out] leaves [space], [into] takes its place.
 * Used both ways (D22): Replace is `Exchange(ink -> [formula])`, Restore is `Exchange([formula] -> ink)`.
 *
 * "Hidden" ink is simply ink that is not in the space: rendering, hit-testing, export, thumbnails and search read the
 * space, so they cannot see it, and the formula object (which owns the strokes) is what keeps them alive and saved.
 *
 * [forward] and [backward] are idempotent and exact inverses of each other as long as the history is linear (what
 * xnotes' stack guarantees): [backward] puts every [out] item back at the slot it had.
 */
class Exchange<T>(private val space: ItemSpace<T>, private val out: List<T>, private val into: List<T>) {
    private var slots: List<Pair<Int, T>> = emptyList()
    private var anchor = 0
    var applied: Boolean = false
        private set

    /** Take [out] out and put [into] in where the topmost of them was. False (and nothing changes) if none of [out] is present. */
    fun forward(): Boolean {
        if (applied) return true
        slots = out.map { space.indexOf(it) to it }.filter { it.first >= 0 }.sortedBy { it.first }
        if (slots.isEmpty()) return false
        space.removeAll(slots.map { it.second })
        // Everything else removed sat below the topmost slot, so the item that followed it now sits at top - (n - 1).
        anchor = slots.last().first - (slots.size - 1)
        into.forEachIndexed { k, item -> space.insert(anchor + k, item) }
        applied = true
        return true
    }

    /** Undo [forward]: [into] leaves, [out] returns to its recorded slots. */
    fun backward(): Boolean {
        if (!applied) return false
        space.removeAll(into)
        for ((at, item) in slots) space.insert(at, item)
        applied = false
        return true
    }
}
