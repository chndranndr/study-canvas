package dev.studycanvas.app.writing

import kotlin.math.hypot

data class StrokePoint2D(
    val x: Float,
    val y: Float,
)

data class ParsedStrokeGuide(
    val index: Int,
    val points: List<StrokePoint2D>,
) {
    val start: StrokePoint2D get() = points.first()
    val end: StrokePoint2D get() = points.last()

    /**
     * Normalized direction vector from start to end of the stroke.
     */
    fun directionVector(): StrokePoint2D {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx, dy)
        return if (len < 1e-5f) StrokePoint2D(0f, 0f) else StrokePoint2D(dx / len, dy / len)
    }

    /**
     * Returns points truncated to [fraction] (0f..1f) along the stroke's arc length.
     */
    fun sliceToProgress(fraction: Float): List<StrokePoint2D> {
        val clamped = fraction.coerceIn(0f, 1f)
        if (points.size <= 1 || clamped >= 1f) return points
        if (clamped <= 0f) return listOf(points.first())

        val cumulative = FloatArray(points.size)
        var total = 0f
        for (i in 1 until points.size) {
            total += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
            cumulative[i] = total
        }
        if (total < 1e-5f) return listOf(points.first())

        val target = total * clamped
        val out = mutableListOf(points.first())
        for (i in 1 until points.size) {
            if (cumulative[i] <= target) {
                out.add(points[i])
            } else {
                val segLen = cumulative[i] - cumulative[i - 1]
                val t = if (segLen > 1e-5f) (target - cumulative[i - 1]) / segLen else 0f
                val prev = points[i - 1]
                val curr = points[i]
                out.add(
                    StrokePoint2D(
                        x = prev.x + (curr.x - prev.x) * t,
                        y = prev.y + (curr.y - prev.y) * t,
                    ),
                )
                break
            }
        }
        return out
    }
}

/**
 * Pure-Kotlin SVG path parser tailored to KanjiVG strokes (viewBox 0..109).
 * Emits normalized 0f..1f polylines for Compose rendering, animation, and direction validation.
 */
object StrokePathParser {
    private const val KANJIVG_VIEWBOX = 109f
    private const val CURVE_STEPS = 14

    fun parseComponentGuides(
        components: List<WritingGlyphComponent>,
    ): List<ParsedStrokeGuide> {
        if (components.isEmpty()) return emptyList()
        if (components.size == 1) {
            return components.first().strokes.mapIndexedNotNull { idx, d ->
                val pts = parseSvgPath(d)
                if (pts.size >= 2) ParsedStrokeGuide(index = idx, points = pts) else null
            }
        }
        // Multi-component glyph (e.g. Yōon digraph きゃ = [き, ゃ]):
        // Layout primary glyph on the left half (0.00..0.56) and small glyph on the lower-right (0.48..0.98).
        val guides = mutableListOf<ParsedStrokeGuide>()
        var strokeIndex = 0
        components.forEachIndexed { compIdx, comp ->
            comp.strokes.forEach { d ->
                val pts = parseSvgPath(d)
                if (pts.size >= 2) {
                    val transformed = if (compIdx == 0) {
                        pts.map { p -> StrokePoint2D(x = p.x * 0.58f, y = p.y * 0.92f + 0.04f) }
                    } else {
                        pts.map { p -> StrokePoint2D(x = 0.48f + p.x * 0.50f, y = 0.24f + p.y * 0.72f) }
                    }
                    guides.add(ParsedStrokeGuide(index = strokeIndex++, points = transformed))
                }
            }
        }
        return guides
    }

    fun parseSvgPath(d: String, viewBoxSize: Float = KANJIVG_VIEWBOX): List<StrokePoint2D> {
        val tokens = tokenize(d)
        if (tokens.isEmpty()) return emptyList()

        val rawPoints = mutableListOf<StrokePoint2D>()
        var idx = 0
        var cmd = ' '
        var curX = 0f
        var curY = 0f
        var startX = 0f
        var startY = 0f
        var lastCtrlX = 0f
        var lastCtrlY = 0f
        var prevCmd = ' '

        fun hasNumber(): Boolean = idx < tokens.size && !isCommand(tokens[idx])
        fun nextFloat(): Float = tokens[idx++].toFloat()

        while (idx < tokens.size) {
            if (isCommand(tokens[idx])) {
                cmd = tokens[idx++][0]
            }
            when (cmd) {
                'M', 'm' -> {
                    val x = nextFloat()
                    val y = nextFloat()
                    if (cmd == 'm' && rawPoints.isNotEmpty()) {
                        curX += x
                        curY += y
                    } else {
                        curX = x
                        curY = y
                    }
                    startX = curX
                    startY = curY
                    rawPoints.add(StrokePoint2D(curX, curY))
                    prevCmd = cmd
                    cmd = if (cmd == 'm') 'l' else 'L'
                }

                'L', 'l' -> {
                    while (hasNumber()) {
                        val x = nextFloat()
                        val y = nextFloat()
                        if (cmd == 'l') {
                            curX += x
                            curY += y
                        } else {
                            curX = x
                            curY = y
                        }
                        rawPoints.add(StrokePoint2D(curX, curY))
                        prevCmd = cmd
                    }
                }

                'H', 'h' -> {
                    while (hasNumber()) {
                        val x = nextFloat()
                        curX = if (cmd == 'h') curX + x else x
                        rawPoints.add(StrokePoint2D(curX, curY))
                        prevCmd = cmd
                    }
                }

                'V', 'v' -> {
                    while (hasNumber()) {
                        val y = nextFloat()
                        curY = if (cmd == 'v') curY + y else y
                        rawPoints.add(StrokePoint2D(curX, curY))
                        prevCmd = cmd
                    }
                }

                'C', 'c' -> {
                    while (hasNumber()) {
                        val x1 = nextFloat()
                        val y1 = nextFloat()
                        val x2 = nextFloat()
                        val y2 = nextFloat()
                        val x = nextFloat()
                        val y = nextFloat()
                        val c1x = if (cmd == 'c') curX + x1 else x1
                        val c1y = if (cmd == 'c') curY + y1 else y1
                        val c2x = if (cmd == 'c') curX + x2 else x2
                        val c2y = if (cmd == 'c') curY + y2 else y2
                        val ex = if (cmd == 'c') curX + x else x
                        val ey = if (cmd == 'c') curY + y else y
                        sampleCubic(curX, curY, c1x, c1y, c2x, c2y, ex, ey, rawPoints)
                        lastCtrlX = c2x
                        lastCtrlY = c2y
                        curX = ex
                        curY = ey
                        prevCmd = cmd
                    }
                }

                'S', 's' -> {
                    while (hasNumber()) {
                        val x2 = nextFloat()
                        val y2 = nextFloat()
                        val x = nextFloat()
                        val y = nextFloat()
                        val c1x = if (prevCmd in setOf('C', 'c', 'S', 's')) 2f * curX - lastCtrlX else curX
                        val c1y = if (prevCmd in setOf('C', 'c', 'S', 's')) 2f * curY - lastCtrlY else curY
                        val c2x = if (cmd == 's') curX + x2 else x2
                        val c2y = if (cmd == 's') curY + y2 else y2
                        val ex = if (cmd == 's') curX + x else x
                        val ey = if (cmd == 's') curY + y else y
                        sampleCubic(curX, curY, c1x, c1y, c2x, c2y, ex, ey, rawPoints)
                        lastCtrlX = c2x
                        lastCtrlY = c2y
                        curX = ex
                        curY = ey
                        prevCmd = cmd
                    }
                }

                'Q', 'q' -> {
                    while (hasNumber()) {
                        val x1 = nextFloat()
                        val y1 = nextFloat()
                        val x = nextFloat()
                        val y = nextFloat()
                        val cx = if (cmd == 'q') curX + x1 else x1
                        val cy = if (cmd == 'q') curY + y1 else y1
                        val ex = if (cmd == 'q') curX + x else x
                        val ey = if (cmd == 'q') curY + y else y
                        sampleQuadratic(curX, curY, cx, cy, ex, ey, rawPoints)
                        lastCtrlX = cx
                        lastCtrlY = cy
                        curX = ex
                        curY = ey
                        prevCmd = cmd
                    }
                }

                'Z', 'z' -> {
                    rawPoints.add(StrokePoint2D(startX, startY))
                    curX = startX
                    curY = startY
                    prevCmd = cmd
                }

                else -> {
                    // Skip unrecognized token safely
                    if (idx < tokens.size) idx++
                }
            }
        }

        val scale = if (viewBoxSize > 0f) 1f / viewBoxSize else 1f
        return rawPoints.map { p ->
            StrokePoint2D(
                x = (p.x * scale).coerceIn(0f, 1f),
                y = (p.y * scale).coerceIn(0f, 1f),
            )
        }
    }

    private fun sampleCubic(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        x3: Float,
        y3: Float,
        out: MutableList<StrokePoint2D>,
    ) {
        for (step in 1..CURVE_STEPS) {
            val t = step.toFloat() / CURVE_STEPS
            val mt = 1f - t
            val mt2 = mt * mt
            val t2 = t * t
            val x = mt2 * mt * x0 + 3f * mt2 * t * x1 + 3f * mt * t2 * x2 + t2 * t * x3
            val y = mt2 * mt * y0 + 3f * mt2 * t * y1 + 3f * mt * t2 * y2 + t2 * t * y3
            out.add(StrokePoint2D(x, y))
        }
    }

    private fun sampleQuadratic(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        out: MutableList<StrokePoint2D>,
    ) {
        for (step in 1..CURVE_STEPS) {
            val t = step.toFloat() / CURVE_STEPS
            val mt = 1f - t
            val x = mt * mt * x0 + 2f * mt * t * x1 + t * t * x2
            val y = mt * mt * y0 + 2f * mt * t * y1 + t * t * y2
            out.add(StrokePoint2D(x, y))
        }
    }

    private fun isCommand(token: String): Boolean =
        token.length == 1 && token[0].isLetter()

    private val tokenRegex = Regex("""[MmLlHhVvCcSsQqZz]|[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?""")

    private fun tokenize(d: String): List<String> =
        tokenRegex.findAll(d).map { it.value }.toList()
}
