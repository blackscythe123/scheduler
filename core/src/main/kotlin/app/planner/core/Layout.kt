@file:UseSerializers(LocalDateSer::class, LocalTimeSer::class)

package app.planner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
/** Where a card sits, in cells. */
@Serializable
data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right get() = x + w
    val bottom get() = y + h
    fun overlaps(o: Rect) = x < o.right && o.x < right && y < o.bottom && o.y < bottom
}

/**
 * Grid mode: an ordered list on 2 columns. Each card is half or full width, normal or tall.
 * Cards always pack neatly; the order is what the user arranges.
 */
@Serializable
data class GridCard(val id: String, val wide: Boolean = false, val tall: Boolean = false)

@Serializable

data class GridLayout(val cards: List<GridCard>) {
    init { require(cards.map { it.id }.toSet().size == cards.size) { "A card can be on the page once" } }

    private fun idx(id: String) = cards.indexOfFirst { it.id == id }.also { require(it >= 0) { "No card $id" } }
    private fun with(id: String, f: (GridCard) -> GridCard) = copy(cards = cards.map { if (it.id == id) f(it) else it })

    fun move(id: String, to: Int): GridLayout {
        val from = idx(id)
        val list = cards.toMutableList()
        val c = list.removeAt(from)
        list.add(to.coerceIn(0, list.size), c)
        return copy(cards = list)
    }

    /** Non-drag alternatives for TalkBack and switch access. */
    fun moveUp(id: String) = move(id, idx(id) - 1)
    fun moveDown(id: String) = move(id, idx(id) + 1)

    fun toggleWide(id: String) = with(id) { it.copy(wide = !it.wide) }
    fun toggleTall(id: String) = with(id) { it.copy(tall = !it.tall) }
    fun remove(id: String) = copy(cards = cards.filterNot { it.id == id })
    fun add(card: GridCard) = if (cards.any { it.id == card.id }) this else copy(cards = cards + card)

    /** Positions on a 2-column board, in order, each card at the first free spot after the previous one. */
    fun placements(): Map<String, Rect> {
        val taken = mutableListOf<Rect>()
        val out = LinkedHashMap<String, Rect>()
        var cursor = 0
        for (c in cards) {
            val w = if (c.wide) 2 else 1
            val h = if (c.tall) 2 else 1
            var pos = cursor
            while (true) {
                val r = Rect(pos % 2, pos / 2, w, h)
                if (r.right <= 2 && taken.none { it.overlaps(r) }) {
                    taken += r; out[c.id] = r; cursor = pos; break
                }
                pos++
            }
        }
        return out
    }

    fun toFree(): FreeLayout = FreeLayout(placements().map { (id, r) -> FreeCard(id, Rect(r.x * 2, r.y, r.w * 2, r.h)) })

    /**
     * The grid cut into rows a home screen widget list can show, top to bottom: a full-width card,
     * or a left and a right column of half cards (tall ones included) that sit side by side.
     */
    fun bands(): List<Band> {
        val byId = cards.associateBy { it.id }
        val out = mutableListOf<Band>()
        val left = mutableListOf<GridCard>()
        val right = mutableListOf<GridCard>()
        var bottom = -1
        fun flush() { if (left.isNotEmpty() || right.isNotEmpty()) out += Band.Columns(left.toList(), right.toList()); left.clear(); right.clear() }
        for ((id, r) in placements().entries.sortedWith(compareBy({ it.value.y }, { it.value.x }))) {
            val c = byId.getValue(id)
            if (r.w == 2) { flush(); out += Band.Full(c); bottom = r.bottom; continue }
            if (r.y >= bottom) flush()
            (if (r.x == 0) left else right) += c
            bottom = maxOf(bottom, r.bottom)
        }
        flush()
        return out
    }
}

/** One row of the home screen page widget. */
sealed interface Band {
    data class Full(val card: GridCard) : Band
    data class Columns(val left: List<GridCard>, val right: List<GridCard>) : Band
}

/**
 * Free mode: a 4-column board. Cards are any size from 1x1 to 4 wide, placed at any cell, gaps allowed.
 * Dropping a card on others pushes them down; nothing ever overlaps.
 */
@Serializable
data class FreeCard(val id: String, val rect: Rect)

@Serializable

data class FreeLayout(val cards: List<FreeCard>, val columns: Int = COLUMNS) {
    init {
        require(cards.map { it.id }.toSet().size == cards.size) { "A card can be on the page once" }
        cards.forEach { require(it.rect.x >= 0 && it.rect.y >= 0 && it.rect.right <= columns) { "${it.id} is off the board" } }
        for (i in cards.indices) for (j in i + 1 until cards.size)
            require(!cards[i].rect.overlaps(cards[j].rect)) { "${cards[i].id} overlaps ${cards[j].id}" }
    }

    operator fun get(id: String) = cards.first { it.id == id }.rect

    /** Put a card at (x, y), clamped to the board. Cards in the way move down. */
    fun place(id: String, x: Int, y: Int): FreeLayout = set(id) { r ->
        Rect(x.coerceIn(0, columns - r.w), y.coerceAtLeast(0), r.w, r.h)
    }

    /** Resize a card, keeping its top-left corner where possible. */
    fun resize(id: String, w: Int, h: Int): FreeLayout = set(id) { r ->
        val nw = w.coerceIn(1, columns)
        Rect(r.x.coerceAtMost(columns - nw), r.y, nw, h.coerceIn(1, MAX_HEIGHT))
    }

    /** Non-drag alternative: move by one cell. */
    fun nudge(id: String, dx: Int, dy: Int): FreeLayout { val r = get(id); return place(id, r.x + dx, r.y + dy) }

    fun remove(id: String) = copy(cards = cards.filterNot { it.id == id })

    /** Adds a card at the first free spot from the top. */
    fun add(id: String, w: Int, h: Int): FreeLayout {
        if (cards.any { it.id == id }) return this
        val nw = w.coerceIn(1, columns)
        var y = 0
        while (true) {
            for (x in 0..columns - nw) {
                val r = Rect(x, y, nw, h)
                if (cards.none { it.rect.overlaps(r) }) return copy(cards = cards + FreeCard(id, r))
            }
            y++
        }
    }

    fun toGrid(): GridLayout = GridLayout(
        cards.sortedWith(compareBy({ it.rect.y }, { it.rect.x })).map { GridCard(it.id, wide = it.rect.w >= 3, tall = it.rect.h >= 2) },
    )

    private fun set(id: String, f: (Rect) -> Rect): FreeLayout {
        val moved = f(get(id))
        val placed = mutableMapOf(id to moved)
        // Cards are settled top to bottom; each one sinks below anything already settled that it overlaps.
        val others = cards.filter { it.id != id }.sortedWith(compareBy({ it.rect.y }, { it.rect.x }))
        for (c in others) {
            var r = c.rect
            while (true) {
                val hit = placed.values.filter { it.overlaps(r) }.maxOfOrNull { it.bottom } ?: break
                r = r.copy(y = hit)
            }
            placed[c.id] = r
        }
        return copy(cards = cards.map { FreeCard(it.id, placed.getValue(it.id)) })
    }

    companion object {
        const val COLUMNS = 4
        const val MAX_HEIGHT = 6
    }
}

/** The page remembers both arrangements; the user switches between them in edit mode. */
@Serializable
enum class LayoutMode { GRID, FREE }

@Serializable

data class FeedPage(val mode: LayoutMode, val grid: GridLayout, val free: FreeLayout) {
    companion object {
        fun of(grid: GridLayout) = FeedPage(LayoutMode.GRID, grid, grid.toFree())
    }
}
