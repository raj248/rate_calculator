package com.rate.calculator.data

object WorkTypeOrder {
    /**
     * Moves type [id] one place up (-1) or down (+1), swapping it with the nearest
     * type in the same group (active or archived), so hidden archived types never
     * make a move look like it did nothing. Returns the list with sortOrder renumbered.
     */
    fun move(types: List<WorkType>, id: Int, delta: Int): List<WorkType> {
        val sorted = types.sortedWith(compareBy({ it.sortOrder }, { it.id })).toMutableList()
        val from = sorted.indexOfFirst { it.id == id }
        if (from < 0) return types
        val group = sorted[from].archived
        val peers = sorted.indices.filter { sorted[it].archived == group }
        val to = peers.getOrNull(peers.indexOf(from) + delta) ?: return types
        sorted[from] = sorted[to].also { sorted[to] = sorted[from] }
        return sorted.mapIndexed { i, t -> t.copy(sortOrder = i) }
    }
}
