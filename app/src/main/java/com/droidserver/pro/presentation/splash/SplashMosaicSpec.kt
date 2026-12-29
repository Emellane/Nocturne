// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.splash

import kotlin.math.PI
import kotlin.math.sin

/**
 * Données et chronologie pures de l'animation d'ouverture « Mosaïque qui s'assemble ».
 *
 * La mosaïque reprend exactement la géométrie de la marque pixelisée (voir [PixelLogo]) :
 * deux flèches de transfert sur une grille 20×20 — flèche menthe montante (68 cubes) à gauche,
 * flèche bleue descendante (68 cubes) à droite — soit 136 cubes de 5 teintes déterministes.
 *
 * Aucune dépendance Android/Compose ici : la timeline est testable en JVM.
 */
enum class SplashArrow { Up, Down }

data class SplashCube(
    val column: Int,
    val row: Int,
    val arrow: SplashArrow,
    val tone: Int
)

object SplashMosaicSpec {
    const val GridSize = 20
    const val CubeCount = 136

    // Chronologie (millisecondes), totale ≈ 1,06 s.
    const val HaloFadeInMs = 220f
    const val AssemblyStartMs = 80f
    const val ArrowStaggerMs = 130f
    const val WaveStepMs = 11f
    const val CubeAppearMs = 220f
    const val PulseStartMs = 570f
    const val PulseTravelMs = 140f
    const val PulseCubeMs = 150f
    const val TitleStartMs = 600f
    const val TitleFadeMs = 230f
    const val ExitStartMs = 870f
    const val ExitFadeMs = 190f
    const val TotalDurationMs = 1060L

    // Bornes de la grille 20×20 (colonnes/rangées 0-indexées) pour chaque flèche.
    const val UpOriginColumn = 1
    const val UpOriginRow = 1
    const val DownOriginColumn = 11
    const val DownOriginRow = 3
    const val ArrowSpan = 16 // 16 rangées, 8 colonnes de large.

    private fun toneFor(column: Int, row: Int): Int = (column * 7 + row * 13) % 5

    val cubes: List<SplashCube> = buildList {
        // Flèche montante (menthe) : tête en haut (colonnes 1..8, rangées 1..4), hampe 5..16.
        for (dr in 0..3) {
            for (dc in 0..7) {
                if (dc in (3 - dr)..(4 + dr)) {
                    val column = 1 + dc
                    val row = 1 + dr
                    add(SplashCube(column, row, SplashArrow.Up, toneFor(column, row)))
                }
            }
        }
        for (row in 5..16) {
            for (dc in 2..5) {
                val column = 1 + dc
                add(SplashCube(column, row, SplashArrow.Up, toneFor(column, row)))
            }
        }
        // Flèche descendante (bleu) : hampe 3..14, tête en bas (colonnes 11..18, rangées 15..18).
        for (row in 3..14) {
            for (dc in 2..5) {
                val column = 11 + dc
                add(SplashCube(column, row, SplashArrow.Down, toneFor(column, row)))
            }
        }
        for (dr in 0..3) {
            for (dc in 0..7) {
                if (dc in dr..(7 - dr)) {
                    val column = 11 + dc
                    val row = 15 + dr
                    add(SplashCube(column, row, SplashArrow.Down, toneFor(column, row)))
                }
            }
        }
    }

    private fun localColumn(cube: SplashCube): Int = when (cube.arrow) {
        SplashArrow.Up -> cube.column - UpOriginColumn
        SplashArrow.Down -> cube.column - DownOriginColumn
    }

    private fun localRow(cube: SplashCube): Int = when (cube.arrow) {
        SplashArrow.Up -> cube.row - UpOriginRow
        SplashArrow.Down -> cube.row - DownOriginRow
    }

    private val minWaveByArrow: Map<SplashArrow, Int> = SplashArrow.entries.associateWith { arrow ->
        cubes.filter { it.arrow == arrow }.minOf { localColumn(it) + localRow(it) }
    }

    /** Index de vague diagonale (haut-gauche → bas-droite) d'un cube, 0 = premier apparu. */
    fun waveIndex(cube: SplashCube): Int =
        localColumn(cube) + localRow(cube) - minWaveByArrow.getValue(cube.arrow)

    /** Délai d'apparition d'un cube : vague diagonale + décalage entre flèche menthe puis bleue. */
    fun cubeAppearDelayMs(cube: SplashCube): Float {
        val arrowOffset = if (cube.arrow == SplashArrow.Up) 0f else ArrowStaggerMs
        return AssemblyStartMs + arrowOffset + waveIndex(cube) * WaveStepMs
    }

    /** Progression brute 0..1 de l'apparition d'un cube (scale + alpha appliqués par le rendu). */
    fun cubeAppearProgress(elapsedMs: Float, cube: SplashCube): Float =
        ((elapsedMs - cubeAppearDelayMs(cube)) / CubeAppearMs).coerceIn(0f, 1f)

    /**
     * Position du cube sur le trajet du flux lumineux : la flèche menthe est remontée du bas vers
     * le haut (transfert sortant), la flèche bleue est descendue du haut vers le bas (entrant).
     */
    fun pulseTravelFraction(cube: SplashCube): Float {
        val localRow = localRow(cube).coerceIn(0, ArrowSpan - 1)
        return when (cube.arrow) {
            SplashArrow.Up -> (ArrowSpan - 1 - localRow) / (ArrowSpan - 1).toFloat()
            SplashArrow.Down -> localRow / (ArrowSpan - 1).toFloat()
        }
    }

    /** Intensité (0..1) de l'impulsion lumineuse qui traverse un cube à l'instant donné. */
    fun pulseAlpha(elapsedMs: Float, cube: SplashCube): Float {
        val start = PulseStartMs + pulseTravelFraction(cube) * PulseTravelMs
        val progress = (elapsedMs - start) / PulseCubeMs
        if (progress <= 0f || progress >= 1f) return 0f
        return sin(PI * progress).toFloat().coerceIn(0f, 1f)
    }

    /** Opacité du halo radial derrière la mosaïque. */
    fun haloAlpha(elapsedMs: Float): Float {
        val raw = (elapsedMs / HaloFadeInMs).coerceIn(0f, 1f)
        return 1f - (1f - raw) * (1f - raw)
    }

    /** Progression 0..1 du mot « Nocturne » (fondu + léger glissement vertical). */
    fun titleProgress(elapsedMs: Float): Float =
        ((elapsedMs - TitleStartMs) / TitleFadeMs).coerceIn(0f, 1f)

    /** Progression 0..1 de la sortie en fondu vers l'interface. */
    fun exitProgress(elapsedMs: Float): Float =
        ((elapsedMs - ExitStartMs) / ExitFadeMs).coerceIn(0f, 1f)

    /** Opacité globale de l'overlay : 1 pendant l'animation puis fondu final vers l'UI. */
    fun overlayAlpha(elapsedMs: Float): Float = 1f - exitProgress(elapsedMs)
}
