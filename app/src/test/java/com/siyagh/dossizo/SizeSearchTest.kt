package com.siyagh.dossizo

import com.siyagh.dossizo.engine.photo.SizeSearch
import com.siyagh.dossizo.engine.photo.SizeSearch.Outcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class SizeSearchTest {
    /** Modèle de poids : proportionnel à la surface et croissant avec la qualité. */
    private fun model(base: Double) = { step: Int, quality: Int ->
        (base * 0.81.pow(step) * (quality / 40.0).pow(1.5)).toLong() + 600
    }

    @Test
    fun `retient exactement la recherche exhaustive`() = runTest {
        for (base in listOf(1_000.0, 20_000.0, 49_300.0, 99_000.0, 130_000.0, 900_000.0, 4_000_000.0)) {
            for (limit in listOf(10_000L, 50_000L, 100_000L, 200_000L)) {
                val size = model(base)
                val maxStep = SizeSearch.maxStep(4000)
                val step = (0..maxStep).firstOrNull { size(it, 40) <= limit }
                val expected = if (step == null) {
                    Outcome.Unreachable(size(maxStep, 40))
                } else {
                    Outcome.Found(step, (40..95).last { size(step, it) <= limit })
                }
                var lastFitting: Pair<Int, Int>? = null
                var calls = 0
                val actual = SizeSearch.run(limit, maxStep) { s, q ->
                    calls++
                    size(s, q).also { if (it <= limit) lastFitting = s to q }
                }
                assertEquals("base=$base limit=$limit", expected, actual)
                if (actual is Outcome.Found) assertEquals(actual.step to actual.quality, lastFitting)
                assertTrue("$calls encodages", calls <= 14)
            }
        }
    }

    @Test
    fun `une image qui passe a la qualite maximale n'est pas reduite`() = runTest {
        assertEquals(Outcome.Found(0, 95), SizeSearch.run(100_000, 10) { _, _ -> 5_000 })
    }

    @Test
    fun `le grand cote ne passe jamais sous 200 pixels`() {
        for (side in listOf(50, 199, 200, 222, 223, 640, 4000, 12000)) {
            val step = SizeSearch.maxStep(side)
            if (step > 0) assertTrue(SizeSearch.scaled(side, step) >= 200)
            assertTrue(SizeSearch.scaled(side, step + 1) < 200)
        }
        assertEquals(0, SizeSearch.maxStep(150))
    }

    @Test
    fun `une limite impossible renvoie la plus petite taille atteignable`() = runTest {
        val outcome = SizeSearch.run(10_000, 5) { step, _ -> 50_000L - step * 1_000 }
        assertEquals(Outcome.Unreachable(45_000), outcome)
    }

    @Test
    fun `qualite seule`() = runTest {
        assertEquals(63, SizeSearch.bestQuality(63, 20, 95) { it.toLong() })
        assertEquals(20, SizeSearch.bestQuality(20, 20, 95) { it.toLong() })
        assertNull(SizeSearch.bestQuality(19, 20, 95) { it.toLong() })
    }
}
