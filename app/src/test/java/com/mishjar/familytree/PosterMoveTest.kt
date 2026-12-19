package com.mishjar.familytree

import com.mishjar.familytree.data.PosterMove
import com.mishjar.familytree.data.SampleData
import com.mishjar.familytree.data.TreeTransfer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards that dragged poster element positions survive export/import. */
class PosterMoveTest {

    @Test
    fun posterMovesSurviveTransferRoundTrip() {
        val moves = mapOf(
            "title" to PosterMove(12f, -8f),
            "verses" to PosterMove(3f, 9f),
            "tree" to PosterMove(0f, 34.5f),
            "signature" to PosterMove(-6f, 2f),
        )
        val tree = SampleData.heritageTree().copy(posterMoves = moves)
        val decoded = TreeTransfer.decode(TreeTransfer.encode(tree)).getOrThrow()
        assertEquals(moves, decoded.posterMoves)
    }
}
