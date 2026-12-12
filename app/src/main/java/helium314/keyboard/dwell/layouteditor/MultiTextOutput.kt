// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

// KeySpecParser treats these prefixes as codes and unescapes the output after splitting on '|'.
internal fun multiTextOutput(points: IntArray): String {
    val text = String(points, 0, points.size)
    val escaped = text.replace("\\", "\\\\").replace("|", "\\|")
    return if (text.startsWith("!code/") || text.startsWith("0x")) "\\$escaped" else escaped
}
