package com.abdullah.glasstodo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * نموذج الغبار: نفس المدخلات لازم تدي نفس الشكل (مفيش عشوائية وقت التشغيل)،
 * وكل خلية لازم تختفي في الآخر، والشوادر تخلص شفافة.
 */
class DustModelTest {

    private val w = 320f
    private val h = 84f

    @Test
    fun gridCoversTheCard() {
        val cells = DustModel.cells(w, h, 9f, seed = 42)
        assertEquals(36 * 10, cells.size) // 320/9 -> 36 عمود، 84/9 -> 10 صفوف
        assertTrue(cells.all { it.left >= 0f && it.top >= 0f })
        assertTrue(cells.all { it.left + it.w <= w + 0.001f && it.top + it.h <= h + 0.001f })
    }

    @Test
    fun nothingIsEatenBeforeTheAnimationStarts() {
        val cells = DustModel.cells(w, h, 9f, seed = 7)
        assertTrue(cells.all { DustModel.eaten(it, 0f) == 0f })
    }

    @Test
    fun everyCellIsGoneByTheEnd() {
        val cells = DustModel.cells(w, h, 9f, seed = 7)
        assertTrue(cells.all { DustModel.eaten(it, 1f) >= 1f })
    }

    @Test
    fun erosionOnlyGrows() {
        val cells = DustModel.cells(w, h, 9f, seed = 11)
        var last = cells.map { DustModel.eaten(it, 0f) }
        for (step in 1..20) {
            val p = step / 20f
            val now = cells.map { DustModel.eaten(it, p) }
            now.indices.forEach { i -> assertTrue(now[i] >= last[i]) }
            last = now
        }
    }

    @Test
    fun erosionIsSpreadOverTimeNotAllAtOnce() {
        val cells = DustModel.cells(w, h, 9f, seed = 3)
        val atHalf = cells.count { DustModel.eaten(it, 0.5f) >= 1f }
        assertTrue("most cells should still be there at 0.5", atHalf < cells.size / 2)
        assertTrue("some cells should already be gone at 0.5", atHalf > 0)
    }

    @Test
    fun sameSeedGivesTheSameDissolve() {
        val a = DustModel.cells(w, h, 9f, seed = 99).map { it.at }
        val b = DustModel.cells(w, h, 9f, seed = 99).map { it.at }
        val c = DustModel.cells(w, h, 9f, seed = 100).map { it.at }
        assertEquals(a, b)
        assertTrue(a != c)
    }

    @Test
    fun specksFlyUpAndFadeOut() {
        val specks = DustModel.specks(w, h, seed = 5)
        assertTrue(specks.isNotEmpty())
        assertNull(DustModel.speckAt(specks.first(), 0f))
        val mid = DustModel.speckAt(specks.first(), 0.6f)
        assertNotNull(mid)
        assertTrue(mid!![2] in 0f..1f)
        val end = DustModel.speckAt(specks.first(), 1f)
        assertTrue(end == null || end[2] <= 0.001f)
        // الشوادر بتطلع لفوق مش لتحت
        assertTrue(specks.all { it.vy < 0f })
    }

    @Test
    fun wideCardDissolvesTheSameWay() {
        // كارت عريض زي بانل التابلت: نفس السلوك، ومفيش خلية بتطلع بره حدود الكارت
        val wide = 900f
        val cells = DustModel.cells(wide, h, 9f, seed = 21)
        assertEquals(100 * 10, cells.size)
        assertTrue(cells.all { it.left >= 0f && it.left + it.w <= wide + 0.001f })
        assertTrue(cells.all { DustModel.eaten(it, 0f) == 0f })
        assertTrue(cells.all { DustModel.eaten(it, 1f) >= 1f })
        val atHalf = cells.count { DustModel.eaten(it, 0.5f) >= 1f }
        assertTrue(atHalf < cells.size / 2)
        assertTrue(atHalf > 0)
        val specks = DustModel.specks(wide, h, seed = 21)
        assertTrue(specks.isNotEmpty())
        assertTrue(specks.all { it.x0 in 0f..wide })
    }
}
