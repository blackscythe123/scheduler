package app.planner.ui.theme

/**
 * Glass colour tokens as plain ARGB values, so a JVM test can check contrast without Android.
 *
 * Rule (design doc, "Anti-goals"): every text token meets WCAG AAA (7:1) on [bg] and [card];
 * [hint] meets 4.5:1. Fill tokens ([accent], [ok], [warn], [bad], subject colours) are for rings,
 * dots and bars; when a colour is used as words, use its *Text token. Guarded by GlassContrastTest.
 */
data class GlassPalette(
    val dark: Boolean,
    val bg: Long,
    val card: Long,
    val text: Long,
    val secondary: Long,
    val hint: Long,
    val line: Long,
    val fill: Long,
    /** Filled buttons and selected pills. [onAccent] is the label colour on it. */
    val accent: Long,
    val onAccent: Long,
    /** Links, "Change", "Edit": accent used as words. */
    val accentText: Long,
    val ok: Long, val okText: Long,
    val warn: Long, val warnText: Long,
    val bad: Long, val badText: Long,
    val glass: Long,
    /** The selected segment of a segmented control; text on it uses [text]. */
    val segment: Long,
    val subjects: List<Long>,
)

object Glass {
    val Light = GlassPalette(
        dark = false,
        bg = 0xFFF2F2F7, card = 0xFFFFFFFF,
        text = 0xFF1C1C1E, secondary = 0xFF46464B, hint = 0xFF6B6B71,
        line = 0x1F3C3C43, fill = 0x1F767680,
        accent = 0xFF004BBF, onAccent = 0xFFFFFFFF, accentText = 0xFF0039B0,
        ok = 0xFF34C759, okText = 0xFF0A5A24,
        warn = 0xFFFF9500, warnText = 0xFF7A3E00,
        bad = 0xFFFF3B30, badText = 0xFF9E1209,
        glass = 0xB8FFFFFF,
        segment = 0xFFFFFFFF,
        subjects = listOf(0xFF5856D6, 0xFF007AFF, 0xFFFF9500, 0xFF30B0C7, 0xFFFF2D55, 0xFFAF52DE, 0xFF34C759, 0xFFA2845E),
    )

    val Dark = GlassPalette(
        dark = true,
        bg = 0xFF000000, card = 0xFF1C1C1E,
        text = 0xFFFFFFFF, secondary = 0xFFC4C4CC, hint = 0xFF9A9AA2,
        line = 0x6B545458, fill = 0x3D767680,
        accent = 0xFF7DBBFF, onAccent = 0xFF000000, accentText = 0xFF7DBBFF,
        ok = 0xFF30D158, okText = 0xFF63E28A,
        warn = 0xFFFF9F0A, warnText = 0xFFFFC266,
        bad = 0xFFFF453A, badText = 0xFFFF9C94,
        glass = 0xB3252528,
        segment = 0xFF48484C,
        subjects = listOf(0xFF5E5CE6, 0xFF0A84FF, 0xFFFF9F0A, 0xFF40C8E0, 0xFFFF375F, 0xFFBF5AF2, 0xFF30D158, 0xFFAC8E68),
    )
}

object Contrast {
    private fun ch(c: Long, shift: Int) = ((c shr shift) and 0xFF).toDouble()

    /** Composites a possibly translucent colour over an opaque background. */
    fun over(fg: Long, bg: Long): Long {
        val a = ch(fg, 24) / 255.0
        fun mix(s: Int) = (ch(fg, s) * a + ch(bg, s) * (1 - a)).toLong().coerceIn(0, 255)
        return (0xFFL shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    fun luminance(c: Long): Double {
        fun lin(v: Double) = (v / 255).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(ch(c, 16)) + 0.7152 * lin(ch(c, 8)) + 0.0722 * lin(ch(c, 0))
    }

    fun ratio(fg: Long, bg: Long): Double {
        val a = luminance(over(fg, bg)); val b = luminance(bg)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }
}
