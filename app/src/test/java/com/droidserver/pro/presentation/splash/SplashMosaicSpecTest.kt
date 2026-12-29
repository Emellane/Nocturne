// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.splash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashMosaicSpecTest {

    @Test
    fun `mosaic has 136 cubes split into two 68-cube arrows on the 20x20 grid`() {
        val cubes = SplashMosaicSpec.cubes
        assertEquals(136, cubes.size)
        assertEquals(68, cubes.count { it.arrow == SplashArrow.Up })
        assertEquals(68, cubes.count { it.arrow == SplashArrow.Down })
        assertEquals(136, cubes.map { it.column to it.row }.distinct().size)
        assertTrue(cubes.all { it.tone in 0..4 })
        assertTrue(cubes.all { it.column in 0 until SplashMosaicSpec.GridSize && it.row in 0 until SplashMosaicSpec.GridSize })

        val up = cubes.filter { it.arrow == SplashArrow.Up }
        val down = cubes.filter { it.arrow == SplashArrow.Down }
        assertEquals(1, up.minOf { it.column })
        assertEquals(8, up.maxOf { it.column })
        assertEquals(1, up.minOf { it.row })
        assertEquals(16, up.maxOf { it.row })
        assertEquals(11, down.minOf { it.column })
        assertEquals(18, down.maxOf { it.column })
        assertEquals(3, down.minOf { it.row })
        assertEquals(18, down.maxOf { it.row })
    }

    @Test
    fun `mosaic geometry matches the launcher icon arrows and deterministic tones`() {
        fun cube(column: Int, row: Int): SplashCube? =
            SplashMosaicSpec.cubes.firstOrNull { it.column == column && it.row == row }

        // Flèche montante : pointe fine en haut, large à la rangée 4, hampe de 4 colonnes.
        assertNotNull(cube(4, 1))
        assertNotNull(cube(5, 1))
        assertTrue(listOf(1, 2, 3, 6, 7, 8).all { cube(it, 1) == null })
        assertTrue((1..8).all { cube(it, 4) != null })
        assertTrue((3..6).all { cube(it, 5) != null && cube(it, 16) != null })
        assertEquals(1, cube(4, 1)!!.tone) // (4*7 + 1*13) % 5

        // Flèche descendante : hampe en haut, pointe fine en bas.
        assertTrue((13..16).all { cube(it, 3) != null })
        assertTrue((11..18).all { cube(it, 15) != null })
        assertNotNull(cube(14, 18))
        assertNotNull(cube(15, 18))
        assertTrue(listOf(11, 12, 13, 16, 17, 18).all { cube(it, 18) == null })
    }

    @Test
    fun `appearance follows diagonal waves on the mint arrow then the blue arrow`() {
        val cubes = SplashMosaicSpec.cubes
        for (arrow in SplashArrow.entries) {
            val arrowCubes = cubes.filter { it.arrow == arrow }
            val delays = arrowCubes.map { SplashMosaicSpec.cubeAppearDelayMs(it) }
            val minDelay = delays.min()
            val expectedBase = SplashMosaicSpec.AssemblyStartMs +
                if (arrow == SplashArrow.Up) 0f else SplashMosaicSpec.ArrowStaggerMs
            assertEquals(expectedBase, minDelay, 0.001f)

            // Un cube d'une vague plus avancée n'apparaît jamais avant un cube d'une vague précédente.
            val maxWave = arrowCubes.maxOf { SplashMosaicSpec.waveIndex(it) }
            val last = arrowCubes.first { SplashMosaicSpec.waveIndex(it) == maxWave }
            assertEquals(expectedBase + maxWave * SplashMosaicSpec.WaveStepMs, SplashMosaicSpec.cubeAppearDelayMs(last), 0.001f)
            assertTrue(SplashMosaicSpec.cubeAppearProgress(minDelay, last) == 0f)
            val lastEnd = SplashMosaicSpec.cubeAppearDelayMs(last) + SplashMosaicSpec.CubeAppearMs
            assertTrue("apparition terminée avant la sortie", lastEnd <= SplashMosaicSpec.ExitStartMs)
        }
        val firstUp = cubes.filter { it.arrow == SplashArrow.Up }.minBy { SplashMosaicSpec.cubeAppearDelayMs(it) }
        val firstDown = cubes.filter { it.arrow == SplashArrow.Down }.minBy { SplashMosaicSpec.cubeAppearDelayMs(it) }
        assertTrue(SplashMosaicSpec.cubeAppearDelayMs(firstDown) > SplashMosaicSpec.cubeAppearDelayMs(firstUp))
    }

    @Test
    fun `flux pulse climbs the mint arrow and descends the blue arrow`() {
        val up = SplashMosaicSpec.cubes.filter { it.arrow == SplashArrow.Up }
        val down = SplashMosaicSpec.cubes.filter { it.arrow == SplashArrow.Down }
        assertEquals(0f, SplashMosaicSpec.pulseTravelFraction(up.maxBy { it.row }), 0.001f)
        assertEquals(1f, SplashMosaicSpec.pulseTravelFraction(up.minBy { it.row }), 0.001f)
        assertEquals(0f, SplashMosaicSpec.pulseTravelFraction(down.minBy { it.row }), 0.001f)
        assertEquals(1f, SplashMosaicSpec.pulseTravelFraction(down.maxBy { it.row }), 0.001f)

        val cube = up.minBy { it.row }
        val peak = SplashMosaicSpec.PulseStartMs + SplashMosaicSpec.pulseTravelFraction(cube) * SplashMosaicSpec.PulseTravelMs +
            SplashMosaicSpec.PulseCubeMs / 2f
        assertEquals(1f, SplashMosaicSpec.pulseAlpha(peak, cube), 0.001f)
        assertEquals(0f, SplashMosaicSpec.pulseAlpha(SplashMosaicSpec.PulseStartMs, cube), 0.001f)
        assertEquals(
            0f,
            SplashMosaicSpec.pulseAlpha(SplashMosaicSpec.PulseStartMs + SplashMosaicSpec.PulseTravelMs + SplashMosaicSpec.PulseCubeMs, cube),
            0.001f
        )
        val maxPulseEnd = SplashMosaicSpec.PulseStartMs + SplashMosaicSpec.PulseTravelMs + SplashMosaicSpec.PulseCubeMs
        assertTrue("flux terminé avant la sortie", maxPulseEnd <= SplashMosaicSpec.ExitStartMs)
    }

    @Test
    fun `halo, title and final fade share a timeline strictly under 1_1 seconds`() {
        assertEquals(0f, SplashMosaicSpec.haloAlpha(0f), 0.001f)
        assertEquals(1f, SplashMosaicSpec.haloAlpha(SplashMosaicSpec.HaloFadeInMs), 0.001f)
        assertTrue(SplashMosaicSpec.haloAlpha(100f) > 0f && SplashMosaicSpec.haloAlpha(100f) < 1f)
        assertTrue(SplashMosaicSpec.HaloFadeInMs <= SplashMosaicSpec.ExitStartMs)

        assertEquals(0f, SplashMosaicSpec.titleProgress(SplashMosaicSpec.TitleStartMs - 1f), 0.001f)
        assertEquals(1f, SplashMosaicSpec.titleProgress(SplashMosaicSpec.TitleStartMs + SplashMosaicSpec.TitleFadeMs), 0.001f)
        assertTrue(SplashMosaicSpec.TitleStartMs + SplashMosaicSpec.TitleFadeMs <= SplashMosaicSpec.ExitStartMs)

        val early = SplashMosaicSpec.cubes.first()
        assertEquals(0f, SplashMosaicSpec.cubeAppearProgress(SplashMosaicSpec.cubeAppearDelayMs(early) - 1f, early), 0.001f)
        assertEquals(
            1f,
            SplashMosaicSpec.cubeAppearProgress(SplashMosaicSpec.cubeAppearDelayMs(early) + SplashMosaicSpec.CubeAppearMs, early),
            0.001f
        )

        assertEquals(1f, SplashMosaicSpec.overlayAlpha(SplashMosaicSpec.ExitStartMs), 0.001f)
        assertEquals(0f, SplashMosaicSpec.overlayAlpha(SplashMosaicSpec.TotalDurationMs.toFloat()), 0.001f)
        assertEquals(SplashMosaicSpec.ExitStartMs + SplashMosaicSpec.ExitFadeMs, SplashMosaicSpec.TotalDurationMs.toFloat(), 0.001f)
        assertTrue(SplashMosaicSpec.TotalDurationMs in 900L..1100L)
    }
}
