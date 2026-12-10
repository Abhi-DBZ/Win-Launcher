package com.winlauncher.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TileLayoutTest {
    @Test
    fun mediumTilesSitSideBySide() {
        val p = TileLayout.pack(listOf(TileSize.Medium, TileSize.Medium), 4)
        assertEquals(Placed(0, 0, 2, 2), p.placed[0])
        assertEquals(Placed(0, 2, 2, 2), p.placed[1])
        assertEquals(2, p.rows)
    }

    @Test
    fun smallTilesFillTheGapNextToAMediumTile() {
        val p = TileLayout.pack(
            listOf(TileSize.Medium, TileSize.Small, TileSize.Small, TileSize.Small, TileSize.Small), 4
        )
        assertEquals(Placed(0, 2, 1, 1), p.placed[1])
        assertEquals(Placed(0, 3, 1, 1), p.placed[2])
        assertEquals(Placed(1, 2, 1, 1), p.placed[3])
        assertEquals(Placed(1, 3, 1, 1), p.placed[4])
        assertEquals(2, p.rows)
    }

    @Test
    fun wideTileStartsANewRowWhenTheCurrentOneIsPartlyUsed() {
        val p = TileLayout.pack(listOf(TileSize.Small, TileSize.Wide), 4)
        assertEquals(Placed(1, 0, 4, 2), p.placed[1])
        assertEquals(3, p.rows)
    }

    @Test
    fun sixColumnsHoldThreeMediumTilesInARow() {
        val p = TileLayout.pack(List(3) { TileSize.Medium }, 6)
        assertEquals(listOf(0, 2, 4), p.placed.map { it.col })
        assertEquals(2, p.rows)
    }

    @Test
    fun largeTileOnANarrowGridIsNarrowed() {
        val p = TileLayout.pack(listOf(TileSize.Large), 2)
        assertEquals(Placed(0, 0, 2, 2), p.placed[0])
    }

    @Test
    fun resizeCycleVisitsEverySize() {
        var s = TileSize.Small
        val seen = mutableSetOf<TileSize>()
        repeat(TileSize.entries.size) { seen.add(s); s = s.next() }
        assertEquals(TileSize.entries.toSet(), seen)
        assertEquals(TileSize.Small, s)
    }

    @Test
    fun indexAtFindsTheTileUnderAPoint() {
        val p = TileLayout.pack(listOf(TileSize.Wide, TileSize.Medium, TileSize.Small), 4)
        assertEquals(0, TileLayout.indexAt(p, 1.5f, 3.2f))
        assertEquals(1, TileLayout.indexAt(p, 2.5f, 1.0f))
        assertEquals(2, TileLayout.indexAt(p, 2.2f, 2.5f))
        assertEquals(-1, TileLayout.indexAt(p, 3.5f, 3.5f))
    }
}
