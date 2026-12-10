package com.winlauncher.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun noTileCrossesABlockedRow() {
        // Medium, then a medium beside it that started a row lower would cross row 2
        val sizes = listOf(TileSize.Medium, TileSize.Small, TileSize.Small, TileSize.Medium, TileSize.Small)
        val p = TileLayout.pack(sizes, 4, blockedRow = 2)
        p.placed.forEach { t -> assertTrue("$t crosses row 2", t.row + t.h <= 2 || t.row > 2) }
        // The first medium tile keeps its place above the blocked row
        assertEquals(Placed(0, 0, 2, 2), p.placed[0])
    }

    @Test
    fun fiveColumnsFitTwoMediumTilesAndASmallOne() {
        val p = TileLayout.pack(listOf(TileSize.Medium, TileSize.Medium, TileSize.Small), 5)
        assertEquals(listOf(0, 2, 4), p.placed.map { it.col })
        assertEquals(2, p.rows)
    }

    @Test
    fun everySizeMapsToAClassicLook() {
        assertEquals(TileSize.Small, TileSize.Bar.look)
        assertEquals(TileSize.Small, TileSize.Tall.look)
        assertEquals(TileSize.Wide, TileSize.Wide3.look)
        assertEquals(TileSize.Large, TileSize.Big.look)
        assertEquals(TileSize.Large, TileSize.Wide43.look)
        assertEquals("2\u00D71", TileSize.Bar.label)
        assertEquals(TileSize.entries.toSet(), TileSize.picker.toSet())
    }

    @Test
    fun sixWideSizesShrinkToFitFourColumns() {
        val p = TileLayout.pack(listOf(TileSize.W6x6, TileSize.W5x2, TileSize.Small), 4)
        assertEquals(Placed(0, 0, 4, 4), p.placed[0])
        assertEquals(Placed(4, 0, 4, 2), p.placed[1])
        assertEquals(Placed(6, 0, 1, 1), p.placed[2])
        // On six columns they keep their real width
        assertEquals(6, TileLayout.pack(listOf(TileSize.W6x3), 6).placed[0].w)
    }
}
