package dev.studycanvas.app.ui

import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.studycanvas.app.data.AppDatabase
import dev.studycanvas.app.ink.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal enum class Glyph(val path: String) {
    Back("M15 4 L7 12 L15 20"),
    Down("M5 9 L12 16 L19 9"),
    Undo("M8 4 L3 9 L8 14 M3 9 H14 C23 9 23 20 14 20 H12"),
    Redo("M16 4 L21 9 L16 14 M21 9 H10 C1 9 1 20 10 20 H12"),
    More("M4 12 h1 M11.5 12 h1 M19 12 h1"),
    Fit("M3 9 V4 H8 M16 4 H21 V9 M21 15 V20 H16 M8 20 H3 V15"),
    Pan("M7 12 V5 a1.5 1.5 0 0 1 3 0 V10 V3 a1.5 1.5 0 0 1 3 0 V10 V4 a1.5 1.5 0 0 1 3 0 V11 V7 a1.5 1.5 0 0 1 3 0 V15 Q19 22 13 22 Q9 22 7 19 L2 12 Q2 9 5 11 L7 13"),
    Pen("M3 21 L6 9 L19 2 L22 5 L15 18 Z M3 21 L10 14 M12 10 a2 2 0 1 0 0.01 4 a2 2 0 1 0 -0.01 -4 M15 5 L19 9"),
    Marker("M5 14 L16 3 Q17 2 18 3 L22 7 L10 19 Z M6 15 L3 19 L6 21 L9 18"),
    Eraser("M3 16 Q2 15 3 14 L14 3 Q15 2 16 3 L22 9 L10 21 H8 Z M8 9 L16 16 M10 21 H21"),
}

@Composable
internal fun GlyphIcon(glyph: Glyph, label: String, tint: Color = FantasyTheme.colors.ink) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    Canvas(Modifier.size(24.dp).semantics { contentDescription = label }) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(if (glyph == Glyph.More) 3f else 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (glyph == Glyph.Marker) drawLine(Color(0xFFFFD000), Offset(1f, 22f), Offset(6f, 22f), 3f)
        }
    }
}

internal class Notebook {
    var tool by mutableStateOf(InkTool.PEN)
    var color by mutableIntStateOf(DEFAULT_INK_COLOR)
    var strokes by mutableStateOf(emptyList<InkStroke>())
    var ready by mutableStateOf(false)
    val undo = mutableStateListOf<List<InkStroke>>()
    val redo = mutableStateListOf<List<InkStroke>>()
    var save: (List<InkStroke>, List<InkStroke>) -> Unit = { _, _ -> }

    fun edit(next: List<InkStroke>, history: MutableList<List<InkStroke>> = undo) {
        if (next == strokes) return
        if (history.size >= 50) history.removeAt(0)
        history.add(strokes)
        save(strokes, next)
        strokes = next
    }

    fun undoNote() {
        if (undo.isNotEmpty()) edit(undo.removeAt(undo.lastIndex), redo)
    }

    fun redoNote() {
        if (redo.isNotEmpty()) edit(redo.removeAt(redo.lastIndex))
    }
}

@Composable
internal fun NotebookTools(book: Notebook, modifier: Modifier) {
    Surface(modifier, shape = CircleShape, color = Color.White, shadowElevation = 5.dp) {
        Row(Modifier.padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                Glyph.Pan to InkTool.PAN,
                Glyph.Pen to InkTool.PEN,
                Glyph.Marker to InkTool.MARKER,
                Glyph.Eraser to InkTool.ERASER,
            ).forEach { (glyph, tool) ->
                val active = book.tool == tool
                IconButton(onClick = { book.tool = tool }) {
                    Box(Modifier.size(42.dp).background(if (active) Color(0xFFE1EEFF) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                        GlyphIcon(glyph, glyph.name, if (active) Color(DEFAULT_INK_COLOR) else FantasyTheme.colors.ink)
                    }
                }
            }
            Spacer(Modifier.padding(horizontal = 6.dp).width(1.dp).height(24.dp).background(Color(0xFFDEE1E5)))
            IconButton(onClick = {
                val colors = listOf(DEFAULT_INK_COLOR, 0xFF202226.toInt(), 0xFFCA3349.toInt(), 0xFF138365.toInt())
                book.color = colors[(colors.indexOf(book.color) + 1) % colors.size]
                book.tool = InkTool.PEN
            }) {
                Box(Modifier.size(23.dp).background(Color(book.color), CircleShape).semantics { contentDescription = "Change ink color" })
            }
        }
    }
}

private const val NotesId = "canvas-notes"

@Composable
internal fun NoteLayer(lessonId: String, book: Notebook, scope: CoroutineScope, modifier: Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { LocalInkRepository(AppDatabase.getInstance(context).inkDao()) }
    LaunchedEffect(book, lessonId) {
        try {
            book.strokes = repository.loadStrokes(lessonId, NotesId)
            book.save = { old, next ->
                val removed = old - next.toSet()
                val added = next - old.toSet()
                scope.launch {
                    try {
                        if (removed.isNotEmpty()) repository.deleteStrokes(lessonId, NotesId, removed.map { it.id })
                        if (added.isNotEmpty()) repository.saveStrokes(lessonId, NotesId, added)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, "Could not save notes", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            book.ready = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Toast.makeText(context, "Could not load notes", Toast.LENGTH_SHORT).show()
        }
    }
    var preview by remember(book) { mutableStateOf<InkStroke?>(null) }
    val fingers = LocalFingerWriting.current
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            scale(density, pivot = Offset.Zero) {
                for (stroke in book.strokes + listOfNotNull(preview)) {
                    val path = Path()
                    stroke.points.forEachIndexed { index, point ->
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    val color = Color(stroke.brush.colorArgb)
                    stroke.points.singleOrNull()?.let { drawCircle(color, stroke.brush.size / 2, Offset(it.x, it.y)) }
                    drawPath(path, color, style = Stroke(stroke.brush.size, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        if (book.ready && book.tool != InkTool.PAN) key(book, book.tool, book.color, fingers, density) {
            DisposableEffect(Unit) { onDispose { preview = null } }
            AndroidView(modifier = Modifier.matchParentSize(), factory = { ctx ->
                View(ctx).apply {
                    val points = mutableListOf<InkPoint>()
                    val removed = mutableSetOf<String>()
                    var stroke: InkStroke? = null
                    var startedAt = 0L
                    var erase = false
                    var last = Offset.Zero
                    fun append(e: MotionEvent, id: Int) {
                        val i = e.findPointerIndex(id)
                        if (i < 0) return
                        fun add(x: Float, y: Float, time: Long) {
                            val pos = Offset(x, y) / density
                            if (erase) findStrokesTouched(book.strokes, last, pos, 14f).forEach { removed.add(it.id) }
                            else points.add(InkPoint(pos.x, pos.y, time - startedAt))
                            last = pos
                        }
                        for (h in 0 until e.historySize) add(e.getHistoricalX(i, h), e.getHistoricalY(i, h), e.getHistoricalEventTime(h))
                        add(e.getX(i), e.getY(i), e.eventTime)
                        preview = if (erase) null else stroke?.copy(points = points.toList())
                    }
                    captureWriting({ fingers }, {},
                        start = { e, id ->
                            val i = e.findPointerIndex(id)
                            erase = book.tool == InkTool.ERASER || e.getToolType(i) == MotionEvent.TOOL_TYPE_ERASER
                            startedAt = e.eventTime
                            last = Offset(e.getX(i), e.getY(i)) / density
                            points.clear(); removed.clear()
                            val brush = if (book.tool == InkTool.MARKER) InkBrushSpec(colorArgb = 0x80FFEA39.toInt(), size = 28f)
                                else InkBrushSpec(colorArgb = book.color, size = 3f)
                            stroke = InkStroke(sequence = (book.strokes.maxOfOrNull { it.sequence } ?: -1) + 1, brush = brush,
                                toolType = if (e.getToolType(i) == MotionEvent.TOOL_TYPE_FINGER) "touch" else "stylus", points = emptyList())
                            append(e, id)
                        }, move = ::append,
                        finish = { e, id ->
                            append(e, id)
                            if (!erase || removed.isNotEmpty()) {
                                book.redo.clear()
                                book.edit(if (erase) book.strokes.filterNot { it.id in removed }
                                    else book.strokes + checkNotNull(stroke).copy(points = points.toList()))
                            }
                            preview = null
                        },
                        cancel = { _, _ -> preview = null; points.clear(); removed.clear() },
                        passNonPenDown = !fingers,
                    )
                }
            })
        }
    }
}
