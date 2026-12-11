// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.fillwidth

import kotlin.test.Test
import kotlin.test.assertEquals

class FillWidthTest {
    private fun assertWidths(expected: List<Float>, actual: List<Float>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertEquals(e, a, 0.0001f) }
    }

    @Test fun `short row grows shift and delete past their floor`() =
        // English: 7 letters at 0.1
        assertWidths(listOf(0.15f, 0.15f), FillWidth.widths(listOf(-0.12f, -0.12f), 0.7f, 0.1f))

    @Test fun `long row keeps the floor and leaves the overflow to rescaling`() =
        // Russian: 9 letters at 1/11
        assertWidths(listOf(0.12f, 0.12f), FillWidth.widths(listOf(-0.12f, -0.12f), 9f / 11, 1f / 11))

    @Test fun `minus one alone splits the leftover evenly like upstream`() =
        assertWidths(listOf(0.25f, 0.25f), FillWidth.widths(listOf(-1f, -1f), 0.5f, 0.1f))

    @Test fun `minus one alone never goes below the default width like upstream`() =
        assertWidths(listOf(0.1f), FillWidth.widths(listOf(-1f), 0.95f, 0.1f))

    @Test fun `mixed floors each keep their own floor`() =
        assertWidths(listOf(0.15f, 0.25f), FillWidth.widths(listOf(-1f, -0.2f), 0.6f, 0.1f))
}
