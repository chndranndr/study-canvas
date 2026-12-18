package dev.studycanvas.app.ink

import android.graphics.Matrix
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.studycanvas.app.canvas.CanvasElementContent
import dev.studycanvas.app.canvas.ExerciseStage
import dev.studycanvas.app.canvas.ExerciseState
import dev.studycanvas.app.data.AppDatabase
import dev.studycanvas.app.data.DEFAULT_LEARNER_ID
import dev.studycanvas.app.checker.AnswerChecker
import dev.studycanvas.app.checker.DeterministicAnswerChecker
import dev.studycanvas.app.data.ExerciseAttemptEntity
import dev.studycanvas.app.tutor.GradeResult
import dev.studycanvas.app.ui.FantasyTheme
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray

private const val WritingAreaWidth = 820f
private const val WritingAreaHeight = 220f
private const val EraserRadius = 24f

@Composable
fun HandwritingSurface(
    lessonId: String,
    exerciseElementId: String,
    viewportScale: Float,
    exerciseContent: CanvasElementContent.Exercise,
    tool: InkTool = InkTool.PEN,
    inkColor: Int = DEFAULT_INK_COLOR,
    persistenceScope: CoroutineScope? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val db = remember(context) { AppDatabase.getInstance(context) }
    val repository: InkRepository = remember(db) { LocalInkRepository(db.inkDao()) }

    val recognizer = remember { JapaneseHandwritingRecognizer() }
    val renderer = remember { CanvasStrokeRenderer.create() }
    val answerChecker: AnswerChecker = remember { DeterministicAnswerChecker() }
    val brushSpec = InkBrushSpec(colorArgb = inkColor)
    val brush = remember(brushSpec) { createJetpackBrush(brushSpec) }
    val scope = rememberCoroutineScope()
    val inkPersistenceScope = persistenceScope ?: scope


    var strokes by remember(lessonId, exerciseElementId) { mutableStateOf<List<InkStroke>>(emptyList()) }
    var isHydrated by remember(lessonId, exerciseElementId) { mutableStateOf(false) }
    var exerciseState by remember(lessonId, exerciseElementId) { mutableStateOf(ExerciseState()) }
    var statusText by remember(lessonId, exerciseElementId) { mutableStateOf("") }

    DisposableEffect(recognizer) {
        onDispose { recognizer.close() }
    }

    LaunchedEffect(lessonId, exerciseElementId) {
        isHydrated = false

        val loaded = try {
            repository.loadStrokes(lessonId, exerciseElementId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
        strokes = loaded.sortedBy(InkStroke::sequence)
        exerciseState = exerciseState.copy(strokeCount = loaded.size)

        val latest = try {
            db.attemptEvidenceDao().getLatestAttempt(DEFAULT_LEARNER_ID, lessonId, exerciseElementId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        if (latest != null) {
            val grade = GradeResult(
                correct = latest.correct,
                meaningScore = latest.meaningScore ?: 1f,
                grammarScore = latest.grammarScore ?: 1f,
                naturalnessScore = latest.naturalnessScore ?: 1f,
                explanation = if (latest.correct) "Tepat sekali! Sudah diselesaikan sebelumnya." else "Coba tulis kembali dengan pola yang benar.",
            )
            exerciseState = exerciseState.copy(
                recognizedText = latest.recognizedText,
                gradeResult = grade,
                isAnswerRevealed = latest.hintLevel >= 4,
                isCompleted = latest.correct,
                hintLevel = latest.hintLevel,
                stage = ExerciseStage.FEEDBACK,
            )
        }

        isHydrated = true
    }
    LaunchedEffect(strokes, isHydrated) {
        if (!isHydrated) return@LaunchedEffect
        if (strokes.isEmpty()) {
            if (!exerciseState.isCompleted) {
                exerciseState = exerciseState.copy(recognizedText = null)
            }
            return@LaunchedEffect
        }
        if (exerciseState.isCompleted || exerciseState.stage == ExerciseStage.GRADING) return@LaunchedEffect

        delay(1000L)

        val recResult = try {
            recognizer.recognize(
                RecognitionRequest(
                    strokes = strokes,
                    writingArea = InkWritingArea(
                        width = WritingAreaWidth * density,
                        height = WritingAreaHeight * density,
                    ),
                ),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }

        val recognized = recResult?.candidates?.firstOrNull()?.text?.trim().orEmpty()
        exerciseState = exerciseState.copy(
            recognizedText = recognized.ifBlank { null },
            stage = if (exerciseState.stage == ExerciseStage.WRITING || exerciseState.stage == ExerciseStage.READY) {
                ExerciseStage.READY_TO_CHECK
            } else {
                exerciseState.stage
            },
        )
    }


    fun commitFinished(finished: List<androidx.ink.strokes.Stroke>) {
        if (!isHydrated) return
        val firstSequence = (strokes.maxOfOrNull(InkStroke::sequence) ?: -1) + 1
        val committed = finished.mapIndexed { index, stroke ->
            stroke.toPersistedStroke(sequence = firstSequence + index).copy(brush = brushSpec)
        }
        if (committed.isEmpty()) return

        strokes = (strokes + committed).sortedBy(InkStroke::sequence)
        exerciseState = exerciseState.onStrokeAdded(strokes.size)
        inkPersistenceScope.launch {
            runCatching {
                repository.saveStrokes(lessonId, exerciseElementId, committed)
            }
        }
    }

    val currentStrokes = rememberUpdatedState(strokes)
    val currentExerciseState = rememberUpdatedState(exerciseState)
    val eraseSegment = rememberUpdatedState<(Offset, Offset, MutableSet<String>) -> Unit> {
        segmentStart, segmentEnd, erasedIds ->
        val touched = findStrokesTouched(
            strokes = currentStrokes.value,
            segmentStart = segmentStart,
            segmentEnd = segmentEnd,
            radius = EraserRadius * density,
        )
        val newlyErasedIds = touched.map(InkStroke::id).filter { erasedIds.add(it) }
        if (newlyErasedIds.isNotEmpty()) {
            val remaining = currentStrokes.value.filterNot { it.id in erasedIds }
            strokes = remaining
            exerciseState = currentExerciseState.value.copy(
                strokeCount = remaining.size,
                recognizedText = if (remaining.isEmpty()) null else currentExerciseState.value.recognizedText,
            )
            inkPersistenceScope.launch {
                runCatching {
                    repository.deleteStrokes(lessonId, exerciseElementId, newlyErasedIds)
                }
            }
        }
    }

    fun clearAllStrokes() {
        if (!isHydrated) return
        strokes = emptyList()
        exerciseState = exerciseState.onRetry()
        inkPersistenceScope.launch {
            runCatching {
                repository.deleteStrokesForExercise(lessonId, exerciseElementId)
            }
        }
    }

    fun checkAnswer() {
        if (!isHydrated || strokes.isEmpty()) return
        exerciseState = exerciseState.onRecognizing()
        statusText = "Mengenali tulisan tangan…"

        scope.launch {
            val recResult = try {
                recognizer.recognize(
                    RecognitionRequest(
                        strokes = strokes,
                        writingArea = InkWritingArea(
                            width = WritingAreaWidth * density,
                            height = WritingAreaHeight * density,
                        ),
                    ),
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }

            val candidates = recResult?.candidates?.map { it.text.trim() }?.filter { it.isNotBlank() } ?: emptyList()
            if (candidates.isEmpty()) {
                statusText = "Tulisan belum terdeteksi jelas. Coba tulis kembali."
                exerciseState = exerciseState.copy(stage = ExerciseStage.WRITING)
                return@launch
            }

            val recognized = candidates.first()
            exerciseState = exerciseState.onRecognized(recognized)
            exerciseState = exerciseState.onGrading()
            statusText = "Memeriksa jawaban secara lokal…"

            val accepted = exerciseContent.acceptedAnswers.ifEmpty {
                if (exerciseContent.solution.isNotBlank()) listOf(exerciseContent.solution) else emptyList()
            }
            val checkResult = answerChecker.check(
                recognizedCandidates = candidates,
                acceptedAnswers = accepted,
            )

            val grade = if (checkResult.correct) {
                GradeResult(
                    correct = true,
                    meaningScore = 1f,
                    grammarScore = 1f,
                    naturalnessScore = 1f,
                    explanation = "Jawaban cocok dengan kunci: ${checkResult.matchedAcceptedAnswer ?: recognized}",
                )
            } else {
                GradeResult(
                    correct = false,
                    meaningScore = 0f,
                    grammarScore = 0f,
                    naturalnessScore = 0f,
                    explanation = "Belum sesuai dengan kunci jawaban. Coba periksa petunjuk atau perbaiki tulisan.",
                    errors = listOf("mismatch"),
                )
            }

            val attempt = ExerciseAttemptEntity(
                id = UUID.randomUUID().toString(),
                lessonId = lessonId,
                exerciseElementId = exerciseElementId,
                recognizedText = checkResult.matchedCandidate ?: recognized,
                correct = checkResult.correct,
                matchedAcceptedAnswer = checkResult.matchedAcceptedAnswer,
                grammarScore = grade.grammarScore,
                meaningScore = grade.meaningScore,
                naturalnessScore = grade.naturalnessScore,
                hintLevel = exerciseState.hintLevel,
                errorsJson = JSONArray(grade.errors).toString(),
            )
            exerciseState = exerciseState.onGraded(grade)
            statusText = ""
            inkPersistenceScope.launch {
                runCatching { db.attemptDao().insertAttempt(attempt) }
            }
        }
    }

    Column(modifier = modifier) {
        // Open practice writing area
        Box(
            modifier = Modifier
                .width(WritingAreaWidth.dp)
                .height(WritingAreaHeight.dp)
                .then(if (tool == InkTool.PEN && (!isHydrated || !exerciseState.canWrite)) {
                    Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } }
                } else Modifier)
                .drawBehind {
                    drawLine(
                        androidx.compose.ui.graphics.Color(0xFFBFC4CB),
                        Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx(),
                    )
                }
        ) {
            val renderedStrokes = remember(strokes) {
                strokes.mapNotNull { stroke -> runCatching { stroke.toJetpackStroke() }.getOrNull() }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeToScreen = Matrix()
                drawIntoCanvas { composeCanvas ->
                    val native = composeCanvas.nativeCanvas
                    renderedStrokes.forEach { stroke ->
                        renderer.draw(native, stroke, strokeToScreen)
                    }
                }
            }

            if (exerciseState.canWrite && tool == InkTool.PEN && isHydrated) {
                JetpackInkAuthoringLayer(
                    enabled = true,
                    brush = brush,
                    viewportScale = viewportScale,
                    onStrokesFinished = ::commitFinished,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (exerciseState.canWrite && tool == InkTool.ERASER && isHydrated) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(lessonId, exerciseElementId) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var activePointerId: PointerId? = if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) {
                                    down.id
                                } else {
                                    null
                                }

                                val erasedIds = mutableSetOf<String>()
                                var previousPosition = if (activePointerId != null) down.position else Offset.Zero
                                if (activePointerId != null) {
                                    eraseSegment.value(previousPosition, previousPosition, erasedIds)
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    // Consume non-stylus/palm events inside writing area only while actively erasing
                                    if (activePointerId != null) {
                                        event.changes.forEach {
                                            if (it.type != PointerType.Stylus && it.type != PointerType.Eraser) {
                                                it.consume()
                                            }
                                        }
                                    }
                                    // If active pointer exists, process its movement or final lift
                                    if (activePointerId != null) {
                                        val change = event.changes.firstOrNull { it.id == activePointerId }
                                        if (change != null) {
                                            val currentPosition = change.position
                                            eraseSegment.value(previousPosition, currentPosition, erasedIds)
                                            previousPosition = currentPosition
                                            if (!change.pressed) {
                                                activePointerId = null
                                            }
                                        }
                                    } else {
                                        // If palm touched down first, start eraser when stylus/eraser contacts surface
                                        val stylusDown = event.changes.firstOrNull {
                                            it.pressed && (it.type == PointerType.Stylus || it.type == PointerType.Eraser)
                                        }
                                        if (stylusDown != null) {
                                            activePointerId = stylusDown.id
                                            previousPosition = stylusDown.position
                                            eraseSegment.value(previousPosition, previousPosition, erasedIds)
                                        }
                                    }

                                    if (event.changes.none { it.pressed }) break
                                }
                            }
                        },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.width(WritingAreaWidth.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Progressive hint button
            TextButton(
                onClick = {
                    if (exerciseState.hintLevel < 3) {
                        exerciseState = exerciseState.onAdvanceHint(3)
                    } else if (!exerciseState.isAnswerRevealed) {
                        exerciseState = exerciseState.onRevealAnswer()
                    }
                },
                content = {
                    val label = when (exerciseState.hintLevel) {
                        0 -> "Hint"
                        1 -> "Petunjuk 2"
                        2 -> "Petunjuk 3"
                        3 -> if (exerciseState.isAnswerRevealed) "Jawaban Terbuka" else "Buka Jawaban"
                        else -> "Jawaban Terbuka"
                    }
                    Text(label, fontSize = 23.sp)
                },
                shape = FantasyTheme.shapes.control,
                enabled = isHydrated,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (strokes.isNotEmpty()) TextButton(
                    onClick = { clearAllStrokes() },
                    shape = FantasyTheme.shapes.control,
                    enabled = isHydrated && strokes.isNotEmpty() && exerciseState.canWrite,
                ) {
                    Text("Clear", fontSize = 17.sp)
                }
                // Check or retry button
                if (exerciseState.isCompleted) {
                    Button(
                        onClick = {},
                        enabled = false,
                        shape = FantasyTheme.shapes.control,
                        colors = ButtonDefaults.buttonColors(containerColor = FantasyTheme.colors.success),
                    ) {
                        Text("Selesai", color = FantasyTheme.colors.parchmentLight)
                    }
                } else if (exerciseState.canRetry) {
                    Button(
                        onClick = { clearAllStrokes() },
                        enabled = isHydrated,
                        shape = FantasyTheme.shapes.control,
                        colors = ButtonDefaults.buttonColors(containerColor = FantasyTheme.colors.warning),
                    ) {
                        Text("Ulangi", color = FantasyTheme.colors.parchmentLight)
                    }
                } else {
                    Button(
                        onClick = { checkAnswer() },
                        modifier = Modifier.height(60.dp).width(152.dp),
                        enabled = isHydrated && exerciseState.canCheck,
                        shape = FantasyTheme.shapes.control,
                    ) {
                        val text = when (exerciseState.stage) {
                            ExerciseStage.RECOGNIZING -> "Mengenali"
                            ExerciseStage.GRADING -> "Memeriksa"
                            else -> "Check"
                        }
                        Text(text, fontSize = 23.sp)
                    }
                }
            }
        }

        // Progressive hints banner (compact, low-chrome)
        if (exerciseState.hintLevel > 0) {
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .width(WritingAreaWidth.dp)
                    .background(FantasyTheme.colors.parchmentDeep.copy(alpha = 0.28f), FantasyTheme.shapes.panel)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                if (exerciseState.hintLevel >= 1 && exerciseContent.hint1Kosakata.isNotBlank()) {
                    Text(
                        text = "Kosakata: ${exerciseContent.hint1Kosakata.removePrefix("kosakata: ")}",
                        fontSize = 19.sp, lineHeight = 25.sp,
                        color = FantasyTheme.colors.inkSoft,
                    )
                }
                if (exerciseState.hintLevel >= 2 && exerciseContent.hint2Pola.isNotBlank()) {
                    Text(
                        text = "Pola: ${exerciseContent.hint2Pola}",
                        fontSize = 19.sp, lineHeight = 25.sp,
                        color = FantasyTheme.colors.inkSoft,
                    )
                }
                if (exerciseState.hintLevel >= 3 && exerciseContent.hint3Romaji.isNotBlank()) {
                    Text(
                        text = "Bacaan: ${exerciseContent.hint3Romaji.removePrefix("Romaji: ")}",
                        fontSize = 19.sp, lineHeight = 25.sp,
                        color = FantasyTheme.colors.inkSoft,
                    )
                }
                if (exerciseState.isAnswerRevealed && exerciseContent.solution.isNotBlank()) {
                    Text(
                        text = "Kunci: ${exerciseContent.solution}",
                        fontSize = 19.sp, lineHeight = 25.sp,
                        color = FantasyTheme.colors.success,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Inline recognition & concise feedback (clean, not wrapped in heavy cards)
        if (statusText.isNotBlank()) {
            Text(
                text = statusText,
                modifier = Modifier.padding(top = 4.dp),
                fontSize = 19.sp, lineHeight = 25.sp,
                color = FantasyTheme.colors.inkSoft,
            )
        }

        if (!exerciseState.recognizedText.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .width(WritingAreaWidth.dp)
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Terbaca: ${exerciseState.recognizedText}",
                    style = MaterialTheme.typography.titleMedium,
                    color = FantasyTheme.colors.ink,
                )
                if (exerciseState.isCompleted) {
                    Text(
                        text = "Benar",
                        style = MaterialTheme.typography.labelLarge,
                        color = FantasyTheme.colors.success,
                    )
                }
            }
        }

        exerciseState.gradeResult?.let { feedback ->
            if (!feedback.correct) {
                Text(
                    text = "Feedback: ${feedback.explanation}",
                    modifier = Modifier
                        .width(WritingAreaWidth.dp)
                        .padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FantasyTheme.colors.wine,
                )
            }
        }
    }
}
