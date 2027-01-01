package dev.studycanvas.app.canvas

import dev.studycanvas.app.data.GeneratedLessonDao
import dev.studycanvas.app.data.GeneratedLessonEntity
import dev.studycanvas.app.data.LessonDao
import dev.studycanvas.app.data.LessonElementEntity
import dev.studycanvas.app.data.LessonEntity
import dev.studycanvas.app.grammar.GrammarContentRepository
import dev.studycanvas.app.grammar.GrammarEntry
import dev.studycanvas.app.grammar.GrammarQuiz
import dev.studycanvas.app.tutor.GeneratedGrammarLesson
import dev.studycanvas.app.tutor.GeneratedGrammarExercise
import dev.studycanvas.app.tutor.GeneratedExerciseHints
import dev.studycanvas.app.tutor.GeneratedEnrichment
import dev.studycanvas.app.tutor.GrammarLessonGenerator
import dev.studycanvas.app.tutor.GeneratedLessonValidator
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

const val CURRENT_GENERATOR_VERSION = "v3-lexicon-deterministic"
private val generationLock = Mutex()

class LocalCanvasRepository(
    private val lessonDao: LessonDao,
    private val grammarRepository: GrammarContentRepository? = null,
    private val generatedLessonDao: GeneratedLessonDao? = null,
) : CanvasRepository {
    suspend fun reconcileCanonicalLessonElements() = withContext(Dispatchers.IO) {
        val source = grammarRepository ?: return@withContext
        lessonDao.getLessonIdsWithExerciseElements()
            .filter { source.getLesson(it) != null }
            .forEach { loadLesson(it) }
    }

    override suspend fun loadLesson(lessonId: String): LessonCanvas = withContext(Dispatchers.IO) {
        val grammar = grammarRepository?.getLesson(lessonId)
        if (grammar != null) {
            val generatedEntity = generatedLessonDao?.getGeneratedLesson(lessonId)
            val generatedExercises = parseGeneratedExercises(generatedEntity, grammar)
            val enrichmentNotes = if (generatedExercises.isNotEmpty()) parseEnrichmentNotes(generatedEntity) else emptyList()
            // If a snapshot existed in DB but contained stale or invalid content, purge the generated snapshot
            // while preserving user's customized positions for canonical lesson elements.
            if (generatedEntity != null && generatedExercises.isEmpty()) {
                generatedLessonDao?.deleteGeneratedLesson(lessonId)
            }
            val baseCanvas = createGrammarLessonCanvas(
                grammar = grammar,
                generatedExercises = generatedExercises,
                enrichmentNotes = enrichmentNotes,
            )

            val savedElements = lessonDao.getElementsForLesson(lessonId)
            if (savedElements.isEmpty()) {
                seedLesson(baseCanvas)
                return@withContext baseCanvas
            }

            val baseElementIds = baseCanvas.elements.map(CanvasElement::id).toSet()
            val savedElementIds = savedElements.map(LessonElementEntity::id).toSet()
            val positionMap = savedElements.associateBy({ it.id }, { WorldPoint(it.x, it.y) })
            val mergedElements = baseCanvas.elements.map { element ->
                val savedPos = positionMap[element.id]
                if (savedPos != null && element.movable) {
                    element.copy(position = savedPos)
                } else {
                    element
                }
            }
            val mergedCanvas = baseCanvas.copy(elements = mergedElements)

            if (savedElementIds != baseElementIds) {
                lessonDao.deleteElementsForLesson(lessonId)
                seedLesson(mergedCanvas)
            }

            return@withContext mergedCanvas
        }

        // Fallback for legacy demo lessons (e.g., "tai-desu-demo")
        val existing = lessonDao.getLesson(lessonId)
        val fallback = phaseOneFallbackLesson()
        if (existing == null) {
            seedLesson(fallback)
            return@withContext fallback
        }

        val elementEntities = lessonDao.getElementsForLesson(lessonId)
        if (elementEntities.size < fallback.elements.size) {
            seedLesson(fallback)
            return@withContext fallback
        }

        val elements = elementEntities.mapNotNull { it.toCanvasElement() }
        LessonCanvas(
            id = existing.id,
            title = existing.title,
            worldSize = WorldSize(existing.worldWidth, existing.worldHeight),
            elements = elements,
        )
    }

    override suspend fun saveLayout(
        lessonId: String,
        layouts: List<CanvasElementLayout>,
    ) = withContext(Dispatchers.IO) {
        for (layout in layouts) {
            lessonDao.updateElementPosition(layout.id, layout.position.x, layout.position.y)
        }
    }

    suspend fun generateAndSaveLesson(
        grammarId: String,
        generator: GrammarLessonGenerator,
    ): Result<LessonCanvas> = withContext(Dispatchers.IO) {
        generationLock.withLock {
            runCatching {
                val grammar = grammarRepository?.getLesson(grammarId)
                    ?: throw IllegalArgumentException("Grammar entry '$grammarId' not found")

                require(grammar.level == "N5") { "${grammar.level} uses the bundled curated quizzes instead of N5 templates" }
                val previous = generatedLessonDao?.getGeneratedLesson(grammarId)
                val ordinal = if (previous?.generatorVersion == CURRENT_GENERATOR_VERSION) {
                    JSONArray(previous.exercisesJson).getJSONObject(0).getLong("generationOrdinal") + 1L
                } else 0L
                val generated = generator.generate(grammar, 10, ordinal).getOrThrow()
                GeneratedLessonValidator.validate(grammar, generated).getOrThrow()
                saveGeneratedSnapshot(grammar, generated, ordinal)
                loadLesson(grammarId)
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
    }

    private suspend fun saveGeneratedSnapshot(grammar: GrammarEntry, generated: GeneratedGrammarLesson, ordinal: Long) {
        val snapshotDao = requireNotNull(generatedLessonDao)
        val previousGeneratedAt = snapshotDao.getGeneratedLesson(generated.grammarId)?.generatedAt
        val nextGeneratedAt = previousGeneratedAt
            ?.takeIf { it < Long.MAX_VALUE }
            ?.plus(1)
        val generatedAt = maxOf(generated.generatedAt, nextGeneratedAt ?: Long.MIN_VALUE)

        val exercisesJson = JSONArray().apply {
            generated.exercises.forEach { ex ->
                put(
                    JSONObject().apply {
                        put("id", ex.id)
                        put("generationOrdinal", ordinal)
                        put("promptEn", ex.promptEn)
                        put("hint1Kosakata", ex.hints.vocabulary)
                        put("hint2Pola", ex.hints.pattern)
                        put("hint3Romaji", ex.hints.readingFallback)
                        put("acceptedAnswers", JSONArray(ex.acceptedAnswers))
                    },
                )
            }
        }.toString()

        val snapshot = GeneratedLessonEntity(
            grammarId = generated.grammarId,
            generatorVersion = CURRENT_GENERATOR_VERSION,
            summary = generated.enrichment.summary,
            formation = generated.enrichment.formation,
            commonMistakesJson = JSONArray(generated.enrichment.commonMistakes).toString(),
            notesJson = JSONArray(generated.enrichment.notes).toString(),
            exercisesJson = exercisesJson,
            generatedAt = generatedAt,
        )
        require(parseGeneratedExercises(snapshot, grammar).size == 10)
        snapshotDao.insertGeneratedLesson(snapshot)
    }

    private fun parseGeneratedExercises(
        entity: GeneratedLessonEntity?,
        grammar: GrammarEntry,
    ): List<CanvasElementContent.Exercise> {
        if (entity == null || entity.exercisesJson.isBlank()) return emptyList()
        if (entity.generatorVersion != CURRENT_GENERATOR_VERSION) return emptyList()

        return runCatching {
            val array = JSONArray(entity.exercisesJson)
            if (array.length() != 10) return emptyList()
            val ordinal = array.getJSONObject(0).getLong("generationOrdinal")
            require(ordinal >= 0)
            val exercises = List(array.length()) { index ->
                val row = array.getJSONObject(index)
                require(row.getLong("generationOrdinal") == ordinal)
                GeneratedGrammarExercise(
                    row.getString("id"),
                    row.getString("promptEn"),
                    GeneratedExerciseHints(
                        row.getString("hint1Kosakata"),
                        row.getString("hint2Pola"),
                        row.getString("hint3Romaji"),
                    ),
                    row.getJSONArray("acceptedAnswers").toStringList(),
                )
            }
            val lesson = GeneratedGrammarLesson(
                entity.grammarId, GeneratedEnrichment(entity.summary, entity.formation), exercises, entity.generatedAt,
            )
            GeneratedLessonValidator.validate(grammar, lesson).getOrThrow()
            exercises.mapIndexed { i, exercise ->
                CanvasElementContent.Exercise(
                    title = "Practice ${i + 1} / ${exercises.size}",
                    prompt = exercise.promptEn,
                    hint1Kosakata = exercise.hints.vocabulary,
                    hint2Pola = exercise.hints.pattern,
                    hint3Romaji = exercise.hints.readingFallback,
                    acceptedAnswers = exercise.acceptedAnswers,
                    revealAnswer = exercise.acceptedAnswers.first(),
                    targetConceptId = entity.grammarId,
                    exerciseInstanceId = "grammar-${entity.grammarId}-generated-${entity.generatedAt}-${i + 1}",
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun parseEnrichmentNotes(entity: GeneratedLessonEntity?): List<String> {
        if (entity == null) return emptyList()
        val notes = mutableListOf<String>()
        if (entity.summary.isNotBlank()) notes.add(entity.summary)
        if (entity.formation.isNotBlank()) notes.add("Pembentukan: ${entity.formation}")
        runCatching {
            val mistakes = JSONArray(entity.commonMistakesJson).toStringList()
            mistakes.forEach { notes.add("Perhatian: $it") }
            val extraNotes = JSONArray(entity.notesJson).toStringList()
            notes.addAll(extraNotes)
        }
        return notes
    }

    private suspend fun seedLesson(lesson: LessonCanvas) {
        lessonDao.insertLesson(
            LessonEntity(
                id = lesson.id,
                title = lesson.title,
                worldWidth = lesson.worldSize.width,
                worldHeight = lesson.worldSize.height,
            ),
        )
        val entities = lesson.elements.map { element ->
            val payload = JSONObject()
            when (val c = element.content) {
                is CanvasElementContent.LessonText -> {
                    payload.put("title", c.title)
                    payload.put("body", c.body)
                }
                is CanvasElementContent.Exercise -> {
                    payload.put("title", c.title)
                    payload.put("prompt", c.prompt)
                    payload.put("hint1Kosakata", c.hint1Kosakata)
                    payload.put("hint2Pola", c.hint2Pola)
                    payload.put("hint3Romaji", c.hint3Romaji)
                    payload.put("solution", c.solution)
                    payload.put("acceptedAnswers", JSONArray(c.acceptedAnswers))
                    payload.put("targetConceptId", c.targetConceptId)
                }
                is CanvasElementContent.CuratedQuiz -> {
                    payload.put("quizId", c.quiz.id)
                    payload.put("type", c.quiz.type)
                    payload.put("questionEn", c.quiz.questionEn)
                    c.quiz.questionJp?.let { payload.put("questionJp", it) }
                    c.quiz.hintEn?.let { payload.put("hintEn", it) }
                    c.quiz.targetJp?.let { payload.put("targetJp", it) }
                    c.quiz.sentenceEn?.let { payload.put("sentenceEn", it) }
                    payload.put("choices", JSONArray(c.quiz.choices))
                    payload.put("answer", c.quiz.answer)
                    payload.put("choicesRaw", JSONArray(c.quiz.choicesRaw))
                    payload.put("answerRaw", c.quiz.answerRaw)
                    payload.put("lessonId", c.lessonId)
                }
            }
            LessonElementEntity(
                id = element.id,
                lessonId = lesson.id,
                kind = element.kind.name.lowercase(),
                x = element.position.x,
                y = element.position.y,
                width = element.size.width,
                height = element.size.height,
                zIndex = element.zIndex,
                readOnly = element.readOnly,
                movable = element.movable,
                payloadJson = payload.toString(),
            )
        }
        lessonDao.insertElements(entities)
    }

    private fun LessonElementEntity.toCanvasElement(): CanvasElement? {
        val kindEnum = when (kind) {
            "lesson_text" -> CanvasElementKind.LESSON_TEXT
            "exercise" -> CanvasElementKind.EXERCISE
            "curated_quiz" -> CanvasElementKind.CURATED_QUIZ
            else -> return null
        }
        val payload = runCatching { JSONObject(payloadJson) }.getOrDefault(JSONObject())
        val content = when (kindEnum) {
            CanvasElementKind.LESSON_TEXT -> CanvasElementContent.LessonText(
                title = payload.optString("title", ""),
                body = payload.optString("body", ""),
            )
            CanvasElementKind.EXERCISE -> {
                val accepted = payload.optJSONArray("acceptedAnswers")?.toStringList() ?: emptyList()
                val sol = payload.optString("solution", "")
                val finalAccepted = if (accepted.isEmpty() && sol.isNotBlank()) listOf(sol) else accepted
                CanvasElementContent.Exercise(
                    title = payload.optString("title", ""),
                    prompt = payload.optString("prompt", ""),
                    hint1Kosakata = payload.optString("hint1Kosakata", ""),
                    hint2Pola = payload.optString("hint2Pola", ""),
                    hint3Romaji = payload.optString("hint3Romaji", ""),
                    acceptedAnswers = finalAccepted,
                    revealAnswer = finalAccepted.firstOrNull().orEmpty(),
                    targetConceptId = payload.optString("targetConceptId", "tai-desu"),
                    solution = sol,
                )
            }
            CanvasElementKind.CURATED_QUIZ -> {
                val quiz = GrammarQuiz(
                    id = payload.optInt("quizId", 1),
                    type = payload.optString("type", "mc"),
                    questionEn = payload.optString("questionEn", ""),
                    questionJp = payload.optString("questionJp").takeIf { it.isNotBlank() },
                    hintEn = payload.optString("hintEn").takeIf { it.isNotBlank() },
                    targetJp = payload.optString("targetJp").takeIf { it.isNotBlank() },
                    sentenceEn = payload.optString("sentenceEn").takeIf { it.isNotBlank() },
                    choices = payload.optJSONArray("choices")?.toStringList() ?: emptyList(),
                    answer = payload.optString("answer", ""),
                    choicesRaw = payload.optJSONArray("choicesRaw")?.toStringList() ?: emptyList(),
                    answerRaw = payload.optString("answerRaw", ""),
                )
                CanvasElementContent.CuratedQuiz(
                    quiz = quiz,
                    lessonId = payload.optString("lessonId", lessonId),
                )
            }
        }
        return CanvasElement(
            id = id,
            kind = kindEnum,
            position = WorldPoint(x, y),
            size = WorldSize(width, height),
            zIndex = zIndex,
            readOnly = readOnly,
            movable = movable,
            content = content,
        )
    }

    private fun JSONArray.toStringList(): List<String> {
        val list = mutableListOf<String>()
        for (i in 0 until length()) {
            list.add(getString(i))
        }
        return list
    }
}
