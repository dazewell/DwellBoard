// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.fillwidth

import helium314.keyboard.keyboard.Key

/**
 * Sizes the keys that fill whatever a row leaves over. Upstream knows only
 * width -1: fill, but never narrower than the layout's default key width.
 * Any other negative width -x fills the same way with x as its floor, so
 * shift and delete can grow on a short row (English zxcv) without starving
 * the letters on a long one (Russian ячсм), which then shrink to fit instead.
 */
object FillWidth {
    fun distribute(keys: List<Key.KeyParams>, usedWidth: Float, defaultWidth: Float) {
        val widths = widths(keys.map { it.mWidth }, usedWidth, defaultWidth)
        keys.forEachIndexed { i, key -> key.mWidth = widths[i] }
    }

    /** Each key gets its floor plus an equal share of the space left; with -1 only, that is upstream's even split. */
    fun widths(requested: List<Float>, usedWidth: Float, defaultWidth: Float): List<Float> {
        val floors = requested.map { if (it == -1f) defaultWidth else -it }
        val extra = (1f - usedWidth - floors.sum()) / floors.size
        return if (extra > 0f) floors.map { it + extra } else floors
    }
}
