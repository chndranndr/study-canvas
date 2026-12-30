package dev.studycanvas.app.ui

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import dev.studycanvas.app.ink.LocalFingerWriting
import dev.studycanvas.app.ink.LocalSetFingerWriting
import dev.studycanvas.app.ink.EraserLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import dev.studycanvas.app.data.AppDatabase
import dev.studycanvas.app.data.DEFAULT_LEARNER_ID
import dev.studycanvas.app.data.LessonEntity
import dev.studycanvas.app.data.ExerciseAttemptEntity
import dev.studycanvas.app.ink.DEFAULT_INK_COLOR
import dev.studycanvas.app.ink.InkBrushSpec
import dev.studycanvas.app.ink.InkRepository
import dev.studycanvas.app.ink.InkStroke
import dev.studycanvas.app.ink.InkTool
import dev.studycanvas.app.ink.InkWritingArea
import dev.studycanvas.app.ink.JapaneseHandwritingRecognizer
import dev.studycanvas.app.ink.JetpackInkAuthoringLayer
import dev.studycanvas.app.ink.LocalInkRepository
import dev.studycanvas.app.ink.RecognitionRequest
import dev.studycanvas.app.ink.createJetpackBrush
import dev.studycanvas.app.ink.findStrokesTouched
import dev.studycanvas.app.ink.toJetpackStroke
import dev.studycanvas.app.ink.toPersistedStroke
import dev.studycanvas.app.writing.CharacterWritingEvaluation
import dev.studycanvas.app.writing.ParsedStrokeGuide
import dev.studycanvas.app.writing.KanjiTraceChecker
import dev.studycanvas.app.writing.StrokeOrderValidator
import dev.studycanvas.app.writing.StrokePathParser
import dev.studycanvas.app.writing.StrokePoint2D
import dev.studycanvas.app.writing.WritingCharacter
import dev.studycanvas.app.writing.WritingGroup
import dev.studycanvas.app.writing.WritingScript
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray

enum class WritingPracticeMode(val label: String) {
    TRACE("Trace"),
    FAINT("Faint"),
    FREEHAND("Freehand"),
    RECALL("Recall"),
}

private const val CharacterEraserRadius = 22f
private val GuideAccentColor = Color(0xFF2E6BE6)
private val GridLineColor = Color(0xFFD0D5DD)
private val GridBorderColor = Color(0xFF98A2B3)

@Composable
fun CharacterWritingScreen(
    group: WritingGroup,
    initialCharacterId: String? = null,
    onBackToLibrary: () -> Unit,
    persistenceScope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    var mode by rememberSaveable(group.id) { mutableStateOf(WritingPracticeMode.TRACE) }
    var tool by rememberSaveable(group.id) { mutableStateOf(InkTool.PEN) }
    val isKanji = group.script == WritingScript.KANJI
    var selected by rememberSaveable(group.id, initialCharacterId) {
        mutableIntStateOf(group.characters.indexOfFirst { it.id == initialCharacterId }.coerceAtLeast(0))
    }
    var lockedPad by remember { mutableStateOf<String?>(null) }
    val fingers = LocalFingerWriting.current
    val setFingerWriting = LocalSetFingerWriting.current
    val listState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()

    val context = LocalContext.current
    val db = remember(context) { AppDatabase.getInstance(context) }
    var groupReady by remember(group.id) { mutableStateOf(false) }
    var groupError by remember(group.id) { mutableStateOf(false) }
    var loadRequest by remember(group.id) { mutableIntStateOf(0) }
    LaunchedEffect(db, group.id, loadRequest) {
        groupError = false
        try {
            val dao = db.lessonDao()
            // ink_strokes.lessonId references lessons.id; writing groups are not grammar lessons.
            if (dao.getLesson(group.id) == null) dao.insertLesson(LessonEntity(id = group.id, title = group.title))
            groupReady = true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            groupError = true
        }
    }
    val inkRepository: InkRepository = remember(db) { LocalInkRepository(db.inkDao()) }
    val recognizer = remember { JapaneseHandwritingRecognizer() }
    val renderer = remember { CanvasStrokeRenderer.create() }

    DisposableEffect(recognizer) {
        onDispose { recognizer.close() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FantasyTheme.colors.parchment)
            .safeDrawingPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBackToLibrary, enabled = lockedPad == null) { Text("← Library") }
            Text(group.title, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.titleMedium)
            if (isKanji && group.characters.isNotEmpty()) {
                TextButton(onClick = { selected-- }, enabled = lockedPad == null && selected > 0,
                    modifier = Modifier.semantics { contentDescription = "Kanji sebelumnya" }) { Text("‹") }
                Text("${selected + 1}/${group.characters.size}")
                TextButton(onClick = { selected++ }, enabled = lockedPad == null && selected < group.characters.lastIndex,
                    modifier = Modifier.semantics { contentDescription = "Kanji berikutnya" }) { Text("›") }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = fingers, enabled = lockedPad == null, onClick = { setFingerWriting(!fingers) },
                label = { Text(if (fingers) "Jari aktif" else "Stylus saja") })
            WritingPracticeMode.entries.forEach { option ->
                FilterChip(selected = mode == option, enabled = lockedPad == null, onClick = { mode = option }, label = { Text(option.label) })
            }
            FilterChip(selected = tool == InkTool.ERASER, enabled = lockedPad == null,
                onClick = { tool = if (tool == InkTool.ERASER) InkTool.PEN else InkTool.ERASER },
                label = { Text("Penghapus") })
        }

        // Kana keeps its original multi-character notebook. Kanji opens only the selected pad.
        if (!isKanji) Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            group.characters.forEachIndexed { index, ch ->
                val chipText = if (mode == WritingPracticeMode.RECALL) {
                    ch.primaryPrompt.substringBefore(';')
                } else {
                    "${ch.character} (${ch.primaryPrompt.substringBefore(';')})"
                }
                Surface(
                    shape = FantasyTheme.shapes.control,
                    color = FantasyTheme.colors.parchmentDeep,
                    modifier = Modifier.clickable(enabled = lockedPad == null) {
                        uiScope.launch { listState.animateScrollToItem(index + 1) }
                    },
                ) {
                    Text(
                        text = chipText,
                        style = MaterialTheme.typography.labelLarge,
                        color = FantasyTheme.colors.ink,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (group.tip.isNotBlank()) {
            Text(
                text = "Tip: ${group.tip}",
                style = MaterialTheme.typography.bodyMedium,
                color = FantasyTheme.colors.warning,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }

        HorizontalDivider(color = FantasyTheme.colors.outline)

        if (!groupReady) {
            if (groupError) TextButton(onClick = { loadRequest++ }) { Text("Penyimpanan belum siap · coba lagi") }
            else Text("Menyiapkan latihan…")
            return@Column
        }
        // Ink areas own their whole gesture. Outside the pad the page is still scrollable.
        LazyColumn(
            state = listState,
            userScrollEnabled = lockedPad == null,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item { Spacer(Modifier.height(8.dp)) }
            val visible = if (isKanji) group.characters.drop(selected).take(1) else group.characters
            items(visible, key = { it.id }) { character ->
                key(mode) { CharacterPracticeRow(
                    groupId = group.id,
                    character = character,
                    mode = mode,
                    tool = tool,
                    db = db,
                    inkRepository = inkRepository,
                    recognizer = recognizer,
                    renderer = renderer,
                    persistenceScope = persistenceScope,
                    onLock = { locked -> if (locked) lockedPad = character.id else if (lockedPad == character.id) lockedPad = null },
                ) }
                HorizontalDivider(
                    color = FantasyTheme.colors.outline.copy(alpha = 0.5f),
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
            item { Spacer(Modifier.height(48.dp)) }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CharacterPracticeRow(
    groupId: String,
    character: WritingCharacter,
    mode: WritingPracticeMode,
    tool: InkTool,
    db: AppDatabase,
    inkRepository: InkRepository,
    recognizer: JapaneseHandwritingRecognizer,
    renderer: CanvasStrokeRenderer,
    persistenceScope: CoroutineScope,
    onLock: (Boolean) -> Unit,
) {
    val compact = LocalConfiguration.current.screenWidthDp < 600
    val fingers = LocalFingerWriting.current
    val guides = remember(character.id) { StrokePathParser.parseComponentGuides(character.components) }
    val isWide = character.components.size > 1
    val boxWidthDp: Dp = if (isWide) 320.dp else 240.dp
    val boxHeightDp: Dp = 240.dp
    val refBoxWidthDp: Dp = if (isWide) 200.dp else 160.dp
    val refBoxHeightDp: Dp = 160.dp

    var padSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    val exerciseElementId = "${character.id}:${mode.name.lowercase()}"
    val brushSpec = remember { InkBrushSpec(colorArgb = DEFAULT_INK_COLOR) }
    val brush = remember(brushSpec) { createJetpackBrush(brushSpec) }
    val scope = rememberCoroutineScope()

    var strokes by remember(groupId, exerciseElementId) { mutableStateOf<List<InkStroke>>(emptyList()) }
    var isHydrated by remember(groupId, exerciseElementId) { mutableStateOf(false) }
    var isChecking by remember(groupId, exerciseElementId) { mutableStateOf(false) }
    var evaluation by remember(groupId, exerciseElementId) { mutableStateOf<CharacterWritingEvaluation?>(null) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var showExample by rememberSaveable(character.id) { mutableStateOf(!compact) }
    var recallPeeking by remember(groupId, exerciseElementId) { mutableStateOf(false) }

    // Stroke-order animation state
    var isAnimating by remember(character.id) { mutableStateOf(false) }
    var animStrokeIndex by remember(character.id) { mutableIntStateOf(0) }
    var animStrokeProgress by remember(character.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(isAnimating, guides) {
        if (!isAnimating || guides.isEmpty()) return@LaunchedEffect
        for (i in guides.indices) {
            animStrokeIndex = i
            val steps = 18
            for (s in 0..steps) {
                animStrokeProgress = s.toFloat() / steps
                delay(24L)
            }
            delay(180L)
        }
        delay(350L)
        isAnimating = false
    }

    LaunchedEffect(groupId, exerciseElementId) {
        isHydrated = false
        val loaded = try {
            inkRepository.loadStrokes(groupId, exerciseElementId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            checkError = "Tulisan belum bisa dimuat. Buka kembali latihan untuk mencoba lagi."
            return@LaunchedEffect
        }
        strokes = loaded.sortedBy(InkStroke::sequence)

        val latest = try {
            db.attemptEvidenceDao().latestWritingAttempt(DEFAULT_LEARNER_ID, groupId, exerciseElementId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        if (latest != null && latest.correct) {
            evaluation = CharacterWritingEvaluation(
                correct = true,
                recognizedCharacter = latest.recognizedText,
                expectedCharacter = character.character,
                strokeCountMatches = true,
                expectedStrokeCount = character.strokeCount,
                actualStrokeCount = strokes.size,
                directionIssues = emptyList(),
                feedback = "Sudah diselesaikan sebelumnya (${character.character}).",
            )
        }
        isHydrated = true
    }

    fun persistInk(action: suspend () -> Unit) {
        persistenceScope.launch {
            try { action() } catch (error: CancellationException) { throw error }
            catch (_: Exception) { checkError = "Perubahan tinta belum tersimpan." }
        }
    }

    fun commitFinished(finished: List<androidx.ink.strokes.Stroke>) {
        if (!isHydrated) return
        val firstSeq = (strokes.maxOfOrNull(InkStroke::sequence) ?: -1) + 1
        val committed = finished.mapIndexed { index, stroke ->
            stroke.toPersistedStroke(sequence = firstSeq + index).copy(brush = brushSpec)
        }
        if (committed.isEmpty()) return
        evaluation = null
        checkError = null
        strokes = (strokes + committed).sortedBy(InkStroke::sequence)
        persistInk { inkRepository.saveStrokes(groupId, exerciseElementId, committed) }
    }

    val currentStrokes = rememberUpdatedState(strokes)
    val eraseSegment = rememberUpdatedState<(Offset, Offset, MutableSet<String>) -> Unit> {
        segmentStart, segmentEnd, erasedIds ->
        val touched = findStrokesTouched(
            strokes = currentStrokes.value,
            segmentStart = segmentStart,
            segmentEnd = segmentEnd,
            radius = CharacterEraserRadius * density,
        )
        val newlyErased = touched.map(InkStroke::id).filter { erasedIds.add(it) }
        if (newlyErased.isNotEmpty()) {
            strokes = currentStrokes.value.filterNot { it.id in erasedIds }
            evaluation = null
            persistInk { inkRepository.deleteStrokes(groupId, exerciseElementId, newlyErased) }
        }
    }

    fun clearBox() {
        strokes = emptyList()
        checkError = null
        evaluation = null
        persistInk { inkRepository.deleteStrokesForExercise(groupId, exerciseElementId) }
    }

    fun checkBox() {
        if (!isHydrated || strokes.isEmpty() || isChecking) return
        isChecking = true
        checkError = null
        scope.launch {
            val widthPx = padSize.width.toFloat()
            val heightPx = padSize.height.toFloat()
            val written = strokes
            val result = if (mode == WritingPracticeMode.TRACE && character.script == WritingScript.KANJI) {
                KanjiTraceChecker.evaluate(character, written, widthPx, heightPx)
            } else {
                val candidates = try {
                    recognizer.recognize(RecognitionRequest(strokes = written, writingArea = InkWritingArea(widthPx, heightPx)))
                        .candidates.map { it.text.trim() }.filter { it.isNotBlank() }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    checkError = "Pengenalan belum tersedia. Tulisan tetap tersimpan; sambungkan internet untuk unduhan model pertama."
                    isChecking = false
                    return@launch
                }
                StrokeOrderValidator.evaluate(character, written, candidates, widthPx, heightPx)
            }
            evaluation = result
            isChecking = false

            val attempt = ExerciseAttemptEntity(
                id = UUID.randomUUID().toString(),
                lessonId = groupId,
                exerciseElementId = exerciseElementId,
                recognizedText = result.recognizedCharacter ?: "",
                correct = result.correct,
                matchedAcceptedAnswer = if (result.correct) character.character else null,
                grammarScore = if (result.correct) 1f else 0f,
                meaningScore = if (result.correct) 1f else 0f,
                naturalnessScore = if (result.directionIssues.isEmpty()) 1f else 0.5f,
                hintLevel = if (mode == WritingPracticeMode.RECALL && !recallPeeking) 0 else 1,
                errorsJson = JSONArray(result.directionIssues.map { "stroke-$it-direction" }).toString(),
            )
            persistenceScope.launch {
                try {
                    db.attemptDao().insertAttempt(attempt)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    checkError = "Progres belum tersimpan. Cek ulang untuk mencoba lagi."
                }
            }
        }
    }

    val showReference = mode != WritingPracticeMode.RECALL || recallPeeking || evaluation?.correct == true
    val themeInkColor = FantasyTheme.colors.ink

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Left column: Character info + animated stroke-order reference box
        Column(
            modifier = if (compact) Modifier.fillMaxWidth() else Modifier.width(220.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val promptHeadline = when (character.script) {
                WritingScript.KANJI -> character.primaryPrompt
                else -> character.primaryPrompt.uppercase()
            }
            Text(
                text = promptHeadline,
                style = MaterialTheme.typography.headlineSmall,
                color = FantasyTheme.colors.ink,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = character.secondaryInfo,
                style = MaterialTheme.typography.bodySmall,
                color = FantasyTheme.colors.inkSoft,
            )

            if (compact && showReference) TextButton(onClick = { showExample = !showExample }) {
                Text(if (showExample) "Tutup contoh" else "Lihat urutan goresan")
            }
            if (showReference && (!compact || showExample)) {
                Box(
                    modifier = Modifier
                        .width(refBoxWidthDp)
                        .height(refBoxHeightDp)
                        .background(Color.White, FantasyTheme.shapes.surface)
                        .border(1.dp, GridBorderColor, FantasyTheme.shapes.surface),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawGenkoyoshiGrid(isWide = isWide)
                        if (isAnimating) {
                            guides.forEachIndexed { idx, guide ->
                                when {
                                    idx < animStrokeIndex -> drawGuideStroke(
                                        points = guide.points,
                                        color = themeInkColor.copy(alpha = 0.85f),
                                        strokeWidth = 6.dp.toPx(),
                                    )
                                    idx == animStrokeIndex -> drawGuideStroke(
                                        points = guide.sliceToProgress(animStrokeProgress),
                                        color = GuideAccentColor,
                                        strokeWidth = 7.dp.toPx(),
                                    )
                                    else -> drawGuideStroke(
                                        points = guide.points,
                                        color = themeInkColor.copy(alpha = 0.14f),
                                        strokeWidth = 5.dp.toPx(),
                                    )
                                }
                            }
                        } else {
                            guides.forEach { guide ->
                                drawGuideStroke(
                                    points = guide.points,
                                    color = themeInkColor.copy(alpha = 0.82f),
                                    strokeWidth = 5.5.dp.toPx(),
                                )
                                drawStrokeStartMarker(guide, GuideAccentColor)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { isAnimating = !isAnimating },
                        enabled = guides.isNotEmpty(),
                    ) {
                        Text(if (isAnimating) "Stop" else "▶ Urutan Goresan")
                    }
                }
            } else if (!showReference) {
                // Hidden reference in Recall mode
                Box(
                    modifier = Modifier
                        .width(refBoxWidthDp)
                        .height(refBoxHeightDp)
                        .background(FantasyTheme.colors.parchmentDeep, FantasyTheme.shapes.surface)
                        .border(1.dp, FantasyTheme.colors.outline, FantasyTheme.shapes.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "?",
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            color = FantasyTheme.colors.inkSoft,
                        )
                        Text(
                            text = "Tulis dari ingatan",
                            style = MaterialTheme.typography.labelMedium,
                            color = FantasyTheme.colors.inkSoft,
                        )
                    }
                }
                TextButton(onClick = { recallPeeking = true; showExample = true }) {
                    Text("Lihat Contoh")
                }
            }

            if (character.confusables.isNotEmpty() && showReference) {
                Text(
                    text = "Mirip: ${character.confusables.joinToString(" / ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = FantasyTheme.colors.warning,
                )
            }
        }

        // Right column: Large stylus genkōyōshi practice box + inline actions & feedback
        Column(
            modifier = Modifier.width(boxWidthDp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val nextStrokeIndex = strokes.size

            Box(
                modifier = Modifier
                    .width(boxWidthDp)
                    .height(boxHeightDp)
                    .onSizeChanged { padSize = it }
                    .testTag(if (isHydrated) "writing-pad" else "loading-pad")
                    .background(Color.White, FantasyTheme.shapes.surface)
                    .border(1.5.dp, GridBorderColor, FantasyTheme.shapes.surface),
            ) {
                val renderedStrokes = remember(strokes) {
                    strokes.mapNotNull { stroke -> runCatching { stroke.toJetpackStroke() }.getOrNull() }
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawGenkoyoshiGrid(isWide = isWide)

                    // Draw guide overlay depending on practice mode
                    when (mode) {
                        WritingPracticeMode.TRACE -> {
                            guides.forEachIndexed { idx, guide ->
                                val isNext = idx == nextStrokeIndex
                                val color = if (isNext) {
                                    GuideAccentColor.copy(alpha = 0.35f)
                                } else {
                                    themeInkColor.copy(alpha = 0.16f)
                                }
                                drawGuideStroke(
                                    points = guide.points,
                                    color = color,
                                    strokeWidth = if (isNext) 8.dp.toPx() else 6.dp.toPx(),
                                )
                                if (isNext) {
                                    drawStrokeStartMarker(guide, GuideAccentColor)
                                }
                            }
                        }

                        WritingPracticeMode.FAINT -> {
                            guides.forEach { guide ->
                                drawGuideStroke(
                                    points = guide.points,
                                    color = themeInkColor.copy(alpha = 0.08f),
                                    strokeWidth = 6.dp.toPx(),
                                )
                            }
                        }

                        WritingPracticeMode.FREEHAND,
                        WritingPracticeMode.RECALL,
                        -> Unit
                    }

                    // Render persisted user strokes
                    val strokeToScreen = Matrix()
                    drawIntoCanvas { composeCanvas ->
                        val native = composeCanvas.nativeCanvas
                        renderedStrokes.forEach { stroke ->
                            renderer.draw(native, stroke, strokeToScreen)
                        }
                    }
                }

                if (tool == InkTool.PEN && isHydrated) {
                    JetpackInkAuthoringLayer(
                        enabled = true,
                        brush = brush,
                        viewportScale = 1f,
                        fingers = fingers,
                        onLock = onLock,
                        onStrokesFinished = ::commitFinished,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (tool == InkTool.ERASER && isHydrated) {
                    EraserLayer(fingers, eraseSegment.value, Modifier.fillMaxSize(), onLock)
                }

                // Subtle stroke count badge in top-right corner of the box
                Surface(
                    shape = CircleShape,
                    color = FantasyTheme.colors.parchmentDeep.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "${strokes.size}/${character.strokeCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FantasyTheme.colors.inkSoft,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            // Action row
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = ::checkBox,
                    enabled = strokes.isNotEmpty() && !isChecking,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FantasyTheme.colors.wine,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(if (isChecking) "Memeriksa…" else "Cek Tulisan")
                }
                OutlinedButton(
                    onClick = ::clearBox,
                    enabled = strokes.isNotEmpty() || evaluation != null,
                ) {
                    Text("Hapus")
                }
            }

            checkError?.let { Text(it, color = FantasyTheme.colors.warning) }
            // Inline feedback
            evaluation?.let { eval ->
                val feedbackColor = if (eval.correct) {
                    FantasyTheme.colors.success
                } else {
                    FantasyTheme.colors.warning
                }
                Text(
                    text = eval.feedback,
                    style = MaterialTheme.typography.bodyMedium,
                    color = feedbackColor,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

private fun DrawScope.drawGenkoyoshiGrid(isWide: Boolean) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
    val strokePx = 1.dp.toPx()

    // Horizontal center line
    drawLine(
        color = GridLineColor,
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = strokePx,
        pathEffect = dash,
    )

    if (isWide) {
        // Two side-by-side character quadrants for Yōon digraphs
        val dividerX = size.width * 0.54f
        drawLine(
            color = GridLineColor,
            start = Offset(dividerX, 0f),
            end = Offset(dividerX, size.height),
            strokeWidth = strokePx,
        )
        drawLine(
            color = GridLineColor,
            start = Offset(dividerX / 2f, 0f),
            end = Offset(dividerX / 2f, size.height),
            strokeWidth = strokePx,
            pathEffect = dash,
        )
        val rightCenterX = dividerX + (size.width - dividerX) / 2f
        drawLine(
            color = GridLineColor,
            start = Offset(rightCenterX, 0f),
            end = Offset(rightCenterX, size.height),
            strokeWidth = strokePx,
            pathEffect = dash,
        )
    } else {
        // Standard 4-quadrant vertical center line
        drawLine(
            color = GridLineColor,
            start = Offset(size.width / 2f, 0f),
            end = Offset(size.width / 2f, size.height),
            strokeWidth = strokePx,
            pathEffect = dash,
        )
    }
}

private fun DrawScope.drawGuideStroke(
    points: List<StrokePoint2D>,
    color: Color,
    strokeWidth: Float,
) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x * size.width, points.first().y * size.height)
        for (i in 1 until points.size) {
            lineTo(points[i].x * size.width, points[i].y * size.height)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun DrawScope.drawStrokeStartMarker(
    guide: ParsedStrokeGuide,
    color: Color,
) {
    val startPx = Offset(guide.start.x * size.width, guide.start.y * size.height)
    drawCircle(
        color = color,
        radius = 4.5.dp.toPx(),
        center = startPx,
    )
    // Short direction chevron along the initial segment
    if (guide.points.size >= 2) {
        val next = guide.points[1]
        val nextPx = Offset(next.x * size.width, next.y * size.height)
        val angle = atan2(nextPx.y - startPx.y, nextPx.x - startPx.x)
        val arrowLen = 9.dp.toPx()
        val tip = Offset(
            startPx.x + cos(angle) * arrowLen,
            startPx.y + sin(angle) * arrowLen,
        )
        drawLine(
            color = color,
            start = startPx,
            end = tip,
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
