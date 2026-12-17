package com.mishjar.familytree.data

/**
 * Immutable undo/redo snapshot history for edits inside a family tree.
 */
data class TreeHistory(
    val undoStack: List<FamilyTree> = emptyList(),
    val redoStack: List<FamilyTree> = emptyList(),
    val maxEntries: Int = 50,
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(previous: FamilyTree): TreeHistory =
        copy(
            undoStack = (undoStack + previous).takeLast(maxEntries),
            redoStack = emptyList(),
        )

    fun undo(current: FamilyTree): Pair<FamilyTree, TreeHistory>? {
        val previous = undoStack.lastOrNull() ?: return null
        return previous to copy(
            undoStack = undoStack.dropLast(1),
            redoStack = (redoStack + current).takeLast(maxEntries),
        )
    }

    fun redo(current: FamilyTree): Pair<FamilyTree, TreeHistory>? {
        val restored = redoStack.lastOrNull() ?: return null
        return restored to copy(
            undoStack = (undoStack + current).takeLast(maxEntries),
            redoStack = redoStack.dropLast(1),
        )
    }
}
