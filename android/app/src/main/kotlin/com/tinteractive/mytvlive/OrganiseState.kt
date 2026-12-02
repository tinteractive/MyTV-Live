// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tinteractive.mytvlive.data.Lineup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The "Organise channels" screen, as in the design: on the left all channels, the countries (and "Choose countries…"),
 * your groups (favourites, own groups, "+ New group"), the provider's groups and the switched-off channels; on the
 * right one bar with the search field, the selection count and the actions, then the view's channels.
 *
 * OK selects a channel; OK on a view on the left selects all of it (again: none), OK held everything in the list; an
 * action works on the selection, or on the channel under the cursor when nothing is selected. Moving lifts the block,
 * Up/Down (CH+/- a page, digits a position) carry it, OK puts it down. Like the guide, one focus target with the state
 * here, so it stays quick with thousands of channels.
 */
class OrganiseState(private val w: WatchState, private val scope: CoroutineScope) {
    enum class Area { GROUPS, ACTIONS, LIST }
    enum class Action { SEARCH, MOVE, TO_GROUP, FAVOURITE, OFF, OUT_OF_GROUP, CLEAR }
    enum class Key { UP, DOWN, LEFT, RIGHT, OK, OK_HELD, PAGE_UP, PAGE_DOWN }

    /**
     * The view: null = all channels, [WatchState.FAVOURITES], a country ([COUNTRY] + region key), a group key, or
     * [WatchState.OFF]. The left column also holds two actions ([CHOOSE_COUNTRIES], [NEW_GROUP]) that are never a view.
     */
    var view by mutableStateOf<String?>(null)
        private set
    var area by mutableStateOf(Area.LIST)
        private set
    var cursor by mutableIntStateOf(0)
        private set
    var groupIndex by mutableIntStateOf(0)
        private set
    var actionIndex by mutableIntStateOf(0)
        private set
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Moving: the block (ids, in the view's order) and its place among the other channels of the view. */
    var moving by mutableStateOf<List<String>?>(null)
        private set
    var moveAt by mutableIntStateOf(0)
        private set
    /** Where the block was: Back puts the cursor there again. */
    private var moveFrom = 0
    /** "To group…": the list of own groups (and "New group…" at the end) is open. */
    var picking by mutableStateOf(false)
        private set
    var pickIndex by mutableIntStateOf(0)
        private set
    /** "New group…": the name is being typed (the screen's text field has the focus then). */
    var naming by mutableStateOf(false)
        private set
    var newName by mutableStateOf("")
    /** The group is made from the left column ("+ New group"): with the selection only, then shown. */
    private var namingFromLeft = false
    /** The search filter on channel names (every view), and its draft while it is typed. */
    var filter by mutableStateOf("")
        private set
    var filtering by mutableStateOf(false)
        private set
    var filterDraft by mutableStateOf("")
    /** Digits typed (a channel number, or a position while moving). */
    var typed by mutableStateOf("")
        private set
    private var typing: Job? = null
    /** "Choose countries…": set by the screen (the countries step belongs to the app, not to watching). */
    var chooseCountries: () -> Unit = {}

    fun open(focus: Lineup.Entry?) {
        view = null
        groupIndex = 0
        area = Area.LIST
        selected = emptySet()
        moving = null
        picking = false
        naming = false
        filtering = false
        filter = ""
        actionIndex = 0
        cursor = w.entries.indexOf(focus ?: w.current).coerceAtLeast(0)
    }

    /** Back: closes what is open in the screen first; false = nothing was, the screen closes. */
    fun back(): Boolean = when {
        naming -> { naming = false; true }
        filtering -> { filtering = false; true }
        picking -> { picking = false; true }
        moving != null -> {
            moving = null
            cursor = moveFrom
            true
        }
        else -> false
    }

    /** The left column, top to bottom (see [view]); headings are the screen's business. */
    val views: List<String?> get() = buildList {
        add(null)
        w.regions.forEach { add(COUNTRY + it.key) }
        add(CHOOSE_COUNTRIES)
        if (w.favourites.isNotEmpty()) add(WatchState.FAVOURITES)
        w.arrangement.own.forEach { add(WatchState.OWN + it.name) }
        add(NEW_GROUP)
        addAll(w.groups.filter { !w.isOwnGroup(it) })
        if (w.offEntries.isNotEmpty()) add(WatchState.OFF)
    }

    /** The channels of a view, before the search filter. */
    fun channelsOf(v: String?): List<Lineup.Entry> = when {
        v == WatchState.OFF -> w.offEntries
        v != null && v.startsWith(COUNTRY) -> v.removePrefix(COUNTRY).let { key -> w.entries.filter { it.region == key } }
        isAction(v) -> emptyList()
        else -> w.channelsIn(v)
    }

    /**
     * The channels of the view (before a move), searched when there is a filter. Worked out once per change of view,
     * filter or list and kept: keys ask for it many times, and a large list filtered on every key press lags.
     */
    fun channels(): List<Lineup.Entry> {
        val key = arrayOf<Any?>(view, filter, w.entries, w.offEntries, w.arrangement, w.favourites)
        val kept = cacheKey
        if (kept != null && key.indices.all { i -> key[i] === kept[i] || key[i] is String && key[i] == kept[i] }) return cache
        val list = channelsOf(view)
        val result = if (filter.isBlank()) {
            list
        } else {
            val f = fold(filter)
            if (foldedFor !== w.entries) {
                folded = HashMap<String, String>(w.entries.size * 2).also { m -> (w.entries + w.offEntries).forEach { m[it.id] = fold(it.name) } }
                foldedFor = w.entries
            }
            list.filter { (folded[it.id] ?: fold(it.name)).contains(f) }
        }
        cacheKey = key
        cache = result
        return result
    }

    private var cacheKey: Array<Any?>? = null
    private var cache: List<Lineup.Entry> = emptyList()
    /** Channel names without case and accents, worked out once per list. */
    private var folded: Map<String, String> = emptyMap()
    private var foldedFor: List<Lineup.Entry>? = null

    /** What the list shows: while moving, the block at its new place. */
    fun rows(): List<Lineup.Entry> {
        val list = channels()
        val block = moving ?: return list
        val set = block.toHashSet()
        val (inBlock, rest) = list.partition { it.id in set }
        val at = moveAt.coerceIn(0, rest.size)
        return rest.take(at) + inBlock + rest.drop(at)
    }

    /** Moving needs an order of the viewer's own (all channels, the favourites or an own group), unfiltered. */
    val canMove: Boolean get() = filter.isBlank() && (view == null || view == WatchState.FAVOURITES || w.isOwnGroup(view))

    val actions: List<Action> get() = buildList {
        add(Action.SEARCH)
        if (canMove) add(Action.MOVE)
        add(Action.TO_GROUP)
        add(Action.FAVOURITE)
        add(Action.OFF)
        if (w.isOwnGroup(view)) add(Action.OUT_OF_GROUP)
        if (selected.isNotEmpty()) add(Action.CLEAR)
    }

    /** The selection, in channel order (from any view). */
    private fun selectedIds(): List<String> = (w.entries + w.offEntries).map { it.id }.filter { it in selected }

    /** What an action works on: the selection, else the channel under the cursor. */
    private fun targets(): List<String> =
        if (selected.isNotEmpty()) selectedIds() else listOfNotNull(channels().getOrNull(cursor)?.id)

    fun key(k: Key, page: Int, repeat: Boolean) {
        when {
            naming || filtering -> Unit
            picking -> pickKey(k, page)
            moving != null -> moveKey(k, page)
            area == Area.GROUPS -> groupKey(k, page)
            area == Area.ACTIONS -> actionKey(k)
            else -> listKey(k, page, repeat)
        }
    }

    private fun listKey(k: Key, page: Int, repeat: Boolean) {
        val last = (channels().size - 1).coerceAtLeast(0)
        when (k) {
            Key.UP -> if (cursor > 0) cursor-- else if (!repeat) area = Area.ACTIONS
            Key.DOWN -> if (cursor < last) cursor++
            Key.PAGE_UP -> cursor = (cursor - page).coerceAtLeast(0)
            Key.PAGE_DOWN -> cursor = (cursor + page).coerceAtMost(last)
            Key.LEFT -> area = Area.GROUPS
            Key.OK -> channels().getOrNull(cursor)?.let { toggle(it.id) }
            Key.OK_HELD -> selectAllToggle()
            Key.RIGHT -> Unit
        }
    }

    private fun groupKey(k: Key, page: Int) {
        when (k) {
            Key.UP -> showView(groupIndex - 1)
            Key.DOWN -> showView(groupIndex + 1)
            Key.PAGE_UP -> showView(groupIndex - page)
            Key.PAGE_DOWN -> showView(groupIndex + page)
            Key.RIGHT -> area = Area.LIST
            // OK on a view chooses all of it (again: none); on an action, does it.
            Key.OK, Key.OK_HELD -> when (views.getOrNull(groupIndex)) {
                CHOOSE_COUNTRIES -> chooseCountries()
                NEW_GROUP -> {
                    newName = ""
                    namingFromLeft = true
                    naming = true
                }
                else -> selectAllToggle()
            }
            Key.LEFT -> Unit
        }
    }

    /** Focusing a view shows it; the two actions in the column only take the focus. */
    private fun showView(i: Int) {
        val vs = views
        groupIndex = i.coerceIn(0, vs.size - 1)
        val v = vs[groupIndex]
        if (isAction(v)) return
        view = v
        cursor = 0
    }

    private fun actionKey(k: Key) {
        val list = actions
        when (k) {
            Key.LEFT -> if (actionIndex > 0) actionIndex-- else area = Area.GROUPS
            Key.RIGHT -> actionIndex = (actionIndex + 1).coerceAtMost(list.size - 1)
            Key.DOWN -> area = Area.LIST
            Key.OK -> perform(list[actionIndex.coerceIn(0, list.size - 1)])
            else -> Unit
        }
    }

    private fun perform(a: Action) {
        when (a) {
            Action.SEARCH -> {
                filterDraft = filter
                filtering = true
            }
            Action.MOVE -> startMove()
            Action.TO_GROUP -> if (targets().isNotEmpty()) {
                pickIndex = 0
                picking = true
            }
            Action.FAVOURITE -> {
                val t = targets()
                w.setFavourites(t, on = !t.all { it in w.favourites })
                done()
            }
            Action.OFF -> {
                w.setOff(targets(), off = view != WatchState.OFF)
                done()
            }
            Action.OUT_OF_GROUP -> view?.let {
                w.removeFromGroup(it, targets())
                done()
            }
            Action.CLEAR -> {
                selected = emptySet()
                actionIndex = actionIndex.coerceIn(0, actions.size - 1)
            }
        }
    }

    /** After an action: selection cleared, back in the list, the cursor and view still valid. */
    private fun done() {
        selected = emptySet()
        area = Area.LIST
        val vs = views
        if (view !in vs) showView(0) else groupIndex = vs.indexOf(view)
        cursor = cursor.coerceIn(0, (channels().size - 1).coerceAtLeast(0))
        actionIndex = actionIndex.coerceIn(0, actions.size - 1)
    }

    private fun startMove() {
        if (!canMove) return
        val list = channels()
        val block = list.filter { it.id in selected }.ifEmpty { listOfNotNull(list.getOrNull(cursor)) }
        if (block.isEmpty()) return
        moveAt = list.indexOf(block.first())
        moveFrom = moveAt
        moving = block.map { it.id }
        cursor = moveAt
        area = Area.LIST
    }

    private fun moveKey(k: Key, page: Int) {
        val block = moving ?: return
        val max = (channels().size - block.size).coerceAtLeast(0)
        when (k) {
            Key.UP -> moveAt = (moveAt - 1).coerceAtLeast(0)
            Key.DOWN -> moveAt = (moveAt + 1).coerceAtMost(max)
            Key.PAGE_UP -> moveAt = (moveAt - page).coerceAtLeast(0)
            Key.PAGE_DOWN -> moveAt = (moveAt + page).coerceAtMost(max)
            Key.OK, Key.OK_HELD -> {
                w.moveChannels(view, block, moveAt)
                moving = null
                selected = emptySet()
            }
            else -> Unit
        }
        cursor = moveAt
    }

    private fun pickKey(k: Key, page: Int) {
        val last = w.arrangement.own.size
        when (k) {
            Key.UP -> pickIndex = (pickIndex - 1).coerceAtLeast(0)
            Key.DOWN -> pickIndex = (pickIndex + 1).coerceAtMost(last)
            Key.PAGE_UP -> pickIndex = (pickIndex - page).coerceAtLeast(0)
            Key.PAGE_DOWN -> pickIndex = (pickIndex + page).coerceAtMost(last)
            Key.OK -> {
                picking = false
                val g = w.arrangement.own.getOrNull(pickIndex)
                if (g != null) {
                    w.addToGroup(g.name, targets())
                    done()
                } else {
                    newName = ""
                    namingFromLeft = false
                    naming = true
                }
            }
            else -> Unit
        }
    }

    /**
     * The new group's name is in (an empty name changes nothing). From "To group…" the targets go in it; from
     * "+ New group" on the left only the selection (it may start empty: it then waits for "To group…") and the new
     * group is shown.
     */
    fun finishNaming() {
        naming = false
        val name = newName.trim().take(MAX_NAME)
        if (name.isEmpty()) return
        if (!namingFromLeft) {
            w.addToGroup(name, targets())
            done()
            return
        }
        w.addToGroup(name, selectedIds())
        selected = emptySet()
        val key = WatchState.OWN + name
        view = key
        groupIndex = views.indexOf(key).coerceAtLeast(0)
        cursor = 0
        area = Area.GROUPS
    }

    fun cancelNaming() { naming = false }

    /** The search is typed: the list shows the channels whose name has it (in every view). */
    fun finishFilter() {
        filtering = false
        filter = filterDraft.trim()
        cursor = 0
        area = Area.LIST
    }

    fun clearFilter() {
        filtering = false
        filter = ""
        cursor = 0
    }

    private fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }

    private fun selectAllToggle() {
        val ids = channels().map { it.id }
        selected = if (selected.containsAll(ids)) selected - ids.toSet() else selected + ids
    }

    /** A digit: after a short pause to that channel number, or while moving to that place in the view. */
    fun digit(d: Int) {
        typed = (if (typed.length >= MAX_DIGITS) "" else typed) + d
        typing?.cancel()
        typing = scope.launch {
            delay(DIGIT_PAUSE_MS)
            val n = typed.toIntOrNull() ?: 0
            typed = ""
            val block = moving
            if (block != null) {
                moveAt = (n - 1).coerceIn(0, (channels().size - block.size).coerceAtLeast(0))
                cursor = moveAt
            } else if (n > 0) {
                val i = channels().indexOfFirst { w.numberOf(it) == n }
                if (i >= 0) {
                    cursor = i
                    area = Area.LIST
                }
            }
        }
    }

    companion object {
        /** A country (or region, or theme) as a view: this before its region key. */
        const val COUNTRY = "\u0002"
        /** The two actions in the left column. */
        const val CHOOSE_COUNTRIES = "\u0003countries"
        const val NEW_GROUP = "\u0003new"
        private const val MAX_DIGITS = 5
        private const val DIGIT_PAUSE_MS = 1_200L
        private const val MAX_NAME = 40
        private val DIACRITICS = Regex("\\p{Mn}+")

        fun isAction(v: String?) = v == CHOOSE_COUNTRIES || v == NEW_GROUP

        /** Letters without case or accents, for the search. */
        fun fold(s: String): String =
            java.text.Normalizer.normalize(s.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(DIACRITICS, "")
    }
}
