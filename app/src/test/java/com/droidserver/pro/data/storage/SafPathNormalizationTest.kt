// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.data.storage

import android.content.Context
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class SafPathNormalizationTest {

    private val resolver = SafTreeResolver(mockk<Context>(relaxed = true))

    @Test
    fun `prevents directory traversal above virtual root`() {
        val segs = resolver.normalizeSegments("/../../etc/passwd")
        assertEquals(listOf("etc", "passwd"), segs)
        assertEquals("/etc/passwd", resolver.toNormalizedString(segs))
    }

    @Test
    fun `normalizes windows backslashes and dot segments`() {
        val segs = resolver.normalizeSegments("\\Photos\\.\\2026\\..\\Vacances\\img.jpg")
        assertEquals(listOf("Photos", "Vacances", "img.jpg"), segs)
    }

    @Test
    fun `empty or root traversal resolves to virtual root`() {
        val segs = resolver.normalizeSegments("/../../../")
        assertEquals(emptyList<String>(), segs)
        assertEquals("/", resolver.toNormalizedString(segs))
    }
}
