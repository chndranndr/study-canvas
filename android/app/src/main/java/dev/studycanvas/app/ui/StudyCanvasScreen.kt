package dev.studycanvas.app.ui

import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextOverflow
import dev.studycanvas.app.ink.InkTool
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.studycanvas.app.canvas.CanvasElement
import dev.studycanvas.app.canvas.CanvasElementContent
import dev.studycanvas.app.canvas.CanvasElementKind
import dev.studycanvas.app.canvas.CanvasElementLayout
import dev.studycanvas.app.canvas.LocalCanvasRepository
import dev.studycanvas.app.canvas.ViewportState
import dev.studycanvas.app.canvas.LessonCanvas
import dev.studycanvas.app.data.AppDatabase
import dev.studycanvas.app.data.DEFAULT_LEARNER_ID
import dev.studycanvas.app.data.LearningEvidenceSnapshot
import dev.studycanvas.app.data.LessonProgressEvidence
import dev.studycanvas.app.data.RecentLessonEvidence
import dev.studycanvas.app.data.aggregateLearningEvidence
import dev.studycanvas.app.grammar.GrammarEntry
import dev.studycanvas.app.grammar.LevelPack
import dev.studycanvas.app.grammar.StudyLevels
import dev.studycanvas.app.grammar.matchesVocabulary
import dev.studycanvas.app.grammar.matchesWritingGroup
import dev.studycanvas.app.grammar.matchesChoice
import dev.studycanvas.app.checker.DeterministicAnswerChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.studycanvas.app.data.ExerciseAttemptEntity
import dev.studycanvas.app.writing.VocabularyReadingPolicy
import dev.studycanvas.app.writing.ReadingTask
import dev.studycanvas.app.writing.VocabularyEntry
import androidx.compose.runtime.saveable.rememberSaveable
import dev.studycanvas.app.ink.HandwritingSurface
import dev.studycanvas.app.tutor.ApiKeyStorage
import dev.studycanvas.app.tutor.selectGenerator
import dev.studycanvas.app.tutor.DeterministicGrammarLessonGenerator
import dev.studycanvas.app.generator.LexiconRepository
import dev.studycanvas.app.generator.TemplateSentenceEngine
import androidx.compose.material3.Switch
import dev.studycanvas.app.tutor.formatGenerationError
import dev.studycanvas.app.writing.JsonKanaWritingRepository
import dev.studycanvas.app.writing.KanaType
import dev.studycanvas.app.writing.WritingGroup
import java.util.Locale
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface AppSection {
    data object Home : AppSection
    data class Study(val page: StudyPage) : AppSection
    data object Progress : AppSection
    data object Settings : AppSection
}

sealed interface StudyPage {
    data object Library : StudyPage
    data class Canvas(val lessonId: String) : StudyPage
    data class WritingCanvas(val groupId: String) : StudyPage
}


data class AppNavigationState(
    val section: AppSection = AppSection.Home,
)

private sealed interface EvidenceState {
    data object Loading : EvidenceState
    data class Ready(val snapshot: LearningEvidenceSnapshot, val writing: LearningEvidenceSnapshot) : EvidenceState
    data object Unavailable : EvidenceState
}

private const val ExpandedWidthDp = 960

@Composable
fun StudyCanvasApp() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("study_library", android.content.Context.MODE_PRIVATE) }
    var level by rememberSaveable { mutableStateOf(StudyLevels.defaultIfUnknown(prefs.getString("level", null))) }
    val selectLevel: (String) -> Unit = { next ->
        if (next in StudyLevels.all && next != level) {
            level = next
            prefs.edit().putString("level", next).apply()
        }
    }
    var navigation by remember { mutableStateOf(AppNavigationState()) }
    var libraryTab by rememberSaveable { mutableStateOf(LibraryTab.GRAMMAR) }
    var packResult by remember(level) { mutableStateOf<Result<LevelPack>?>(null) }
    var retry by remember(level) { mutableStateOf(0) }
    LaunchedEffect(level, retry) {
        packResult = try {
            Result.success(withContext(Dispatchers.IO) { LevelPack.load(context, level) })
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) {
            Log.e("StudyCanvas", "Could not load bundled $level curriculum", e)
            Result.failure(e)
        }
    }
    val pack = packResult?.getOrNull()
    if (pack == null) {
        PageScaffold(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (packResult == null) Text("Opening $level…") else {
                Text("The $level pack could not be opened.")
                TextButton(onClick = { packResult = null; retry++ }) { Text("Retry") }
                if (level != "N5") TextButton(onClick = { selectLevel("N5") }) { Text("Return to N5") }
            }
        }
        return
    }
    val grammarRepository = pack.grammar
    val kanaRepository = remember(context) { JsonKanaWritingRepository.fromAssets(context) }
    val allLessons = remember(grammarRepository) { grammarRepository.getLessons() }
    val categories = remember(grammarRepository) { grammarRepository.getCategories() }
    val hiraganaGroups = remember(kanaRepository) { kanaRepository.getWritingGroups(KanaType.HIRAGANA) }
    val katakanaGroups = remember(kanaRepository) { kanaRepository.getWritingGroups(KanaType.KATAKANA) }
    val kanjiGroups = pack.kanjiGroups
    val writingGroupsById = remember(hiraganaGroups, katakanaGroups, kanjiGroups) {
        (hiraganaGroups + katakanaGroups + kanjiGroups).associateBy(WritingGroup::id)
    }
    val canonicalLessonIds = remember(allLessons) { allLessons.map(GrammarEntry::id).toSet() }
    val db = remember(context) { AppDatabase.getInstance(context) }
    val canvasRepository = remember(context, grammarRepository) {
        LocalCanvasRepository(
            lessonDao = db.lessonDao(),
            grammarRepository = grammarRepository,
            generatedLessonDao = db.generatedLessonDao(),
        )
    }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val isExpanded = LocalConfiguration.current.screenWidthDp >= ExpandedWidthDp

    var evidenceState by remember(level) { mutableStateOf<EvidenceState>(EvidenceState.Loading) }
    var apiKey by remember { mutableStateOf(ApiKeyStorage.getApiKey(context)) }
    var modelName by remember { mutableStateOf(ApiKeyStorage.getModel(context)) }
    var showKeyDialog by remember { mutableStateOf(false) }
    val layoutSaveScope = rememberCoroutineScope()
    var rememberedViewports by remember { mutableStateOf<Map<String, ViewportState>>(emptyMap()) }

    LaunchedEffect(db, level, navigation.section) {
        evidenceState = runCatching {
            canvasRepository.reconcileCanonicalLessonElements()
            val rows = db.attemptEvidenceDao().getAttemptEvidence(DEFAULT_LEARNER_ID)
            val grammarEvidence = aggregateLearningEvidence(
                rows = rows,
                totalCanonicalLessons = allLessons.size,
                canonicalLessonIds = canonicalLessonIds,
                zoneId = ZoneId.systemDefault(),
            )
            val writingEvidence = aggregateLearningEvidence(rows, writingGroupsById.size, writingGroupsById.keys, ZoneId.systemDefault())
            EvidenceState.Ready(grammarEvidence, writingEvidence)
        }.fold(
            onSuccess = { it },
            onFailure = { EvidenceState.Unavailable },
        )
    }

    fun navigate(section: AppSection) {
        navigation = AppNavigationState(section = section)
        layoutSaveScope.launch { drawerState.close() }
    }

    val currentSection = navigation.section
    val isCanvasRoute = currentSection is AppSection.Study &&
        (currentSection.page is StudyPage.Canvas || currentSection.page is StudyPage.WritingCanvas)
    val drawerIsOpen = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open
    BackHandler(
        enabled = drawerIsOpen || currentSection != AppSection.Home,
    ) {
        if (drawerIsOpen) {
            layoutSaveScope.launch { drawerState.close() }
        } else {
            navigation = when {
                currentSection is AppSection.Study &&
                    (currentSection.page is StudyPage.Canvas || currentSection.page is StudyPage.WritingCanvas) ->
                    AppNavigationState(AppSection.Study(StudyPage.Library))
                else -> AppNavigationState(AppSection.Home)
            }
        }
    }
    if (isCanvasRoute) {
        when (val page = (currentSection as AppSection.Study).page) {
            is StudyPage.Canvas -> {
                StudyCanvasScreen(
                    pack = pack,
                    initialLessonId = page.lessonId,
                    apiKey = apiKey,
                    modelName = modelName,
                    onOpenKeyDialog = { showKeyDialog = true },
                    onBackToLibrary = { navigation = AppNavigationState(AppSection.Study(StudyPage.Library)) },
                    initialViewport = rememberedViewports[page.lessonId],
                    onViewportChanged = { lessonId, next ->
                        rememberedViewports = rememberedViewports + (lessonId to next)
                    },
                    layoutSaveScope = layoutSaveScope,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            is StudyPage.WritingCanvas -> {
                val selectedGroup = writingGroupsById[page.groupId]
                if (selectedGroup != null) {
                    CharacterWritingScreen(
                        group = selectedGroup,
                        onBackToLibrary = { navigation = AppNavigationState(AppSection.Study(StudyPage.Library)) },
                        persistenceScope = layoutSaveScope,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    navigation = AppNavigationState(AppSection.Study(StudyPage.Library))
                }
            }
            StudyPage.Library -> Unit
        }
    } else {
    val snapshot = (evidenceState as? EvidenceState.Ready)?.snapshot
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = false,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = FantasyTheme.colors.parchmentLight,
                drawerContentColor = FantasyTheme.colors.ink,
            ) {
                DrawerNavigation(
                    section = navigation.section,
                    onNavigate = ::navigate,
                )
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(FantasyTheme.colors.parchmentLight, FantasyTheme.colors.parchment),
                        radius = 1200f,
                    ),
                ),
        ) {
            if (isExpanded) {
                Row(modifier = Modifier.fillMaxSize()) {
                    RailNavigation(
                        section = navigation.section,
                        onNavigate = ::navigate,
                    )
                    AppRoute(
                        navigation = navigation,
                        pack = pack,
                        onSelectLevel = selectLevel,
                        libraryTab = libraryTab,
                        onLibraryTab = { libraryTab = it },
                        allLessons = allLessons,
                        categories = categories,
                        hiraganaGroups = hiraganaGroups,
                        katakanaGroups = katakanaGroups,
                        kanjiGroups = kanjiGroups,
                        evidenceState = evidenceState,
                        apiKey = apiKey,
                        modelName = modelName,
                        onNavigate = ::navigate,
                        onOpenKeyDialog = { showKeyDialog = true },
                        layoutSaveScope = layoutSaveScope,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        CompactNavigation(
                            section = navigation.section,
                            onNavigate = ::navigate,
                        )
                    },
                ) { paddingValues ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Study Canvas",
                                style = FantasyTheme.typography.titleMedium,
                                color = FantasyTheme.colors.wine,
                            )
                            TextButton(
                                onClick = { layoutSaveScope.launch { drawerState.open() } },
                                modifier = Modifier.height(FantasyTheme.dimensions.target),
                            ) {
                                Text("Sections")
                            }
                        }
                        AppRoute(
                            navigation = navigation,
                            pack = pack,
                            onSelectLevel = selectLevel,
                            libraryTab = libraryTab,
                            onLibraryTab = { libraryTab = it },
                            allLessons = allLessons,
                            categories = categories,
                            hiraganaGroups = hiraganaGroups,
                            katakanaGroups = katakanaGroups,
                            kanjiGroups = kanjiGroups,
                            evidenceState = evidenceState,
                            apiKey = apiKey,
                            modelName = modelName,
                            onNavigate = ::navigate,
                            onOpenKeyDialog = { showKeyDialog = true },
                            layoutSaveScope = layoutSaveScope,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
    }

    if (showKeyDialog) {
        ApiKeyDialog(
            currentKey = apiKey,
            currentModel = modelName,
            onDismiss = { showKeyDialog = false },
            onSave = { newKey, newModel ->
                ApiKeyStorage.setApiKey(context, newKey)
                ApiKeyStorage.setModel(context, newModel)
                apiKey = newKey
                modelName = newModel
                showKeyDialog = false
            },
            onClear = {
                ApiKeyStorage.clearApiKey(context)
                apiKey = ""
                showKeyDialog = false
            },
        )
    }
}

@Composable
private fun AppRoute(
    navigation: AppNavigationState,
    pack: LevelPack,
    onSelectLevel: (String) -> Unit,
    libraryTab: LibraryTab,
    onLibraryTab: (LibraryTab) -> Unit,
    allLessons: List<GrammarEntry>,
    categories: List<String>,
    hiraganaGroups: List<WritingGroup>,
    katakanaGroups: List<WritingGroup>,
    kanjiGroups: List<WritingGroup>,
    evidenceState: EvidenceState,
    apiKey: String,
    modelName: String,
    onNavigate: (AppSection) -> Unit,
    onOpenKeyDialog: () -> Unit,
    layoutSaveScope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    when (val section = navigation.section) {
        AppSection.Home -> HomeScreen(
            level = pack.level,
            lessons = allLessons,
            evidenceState = evidenceState,
            onContinue = { lessonId -> onNavigate(AppSection.Study(StudyPage.Canvas(lessonId))) },
            onOpenLibrary = { onNavigate(AppSection.Study(StudyPage.Library)) },
            modifier = modifier,
        )
        is AppSection.Study -> when (val page = section.page) {
            StudyPage.Library -> StudyLibraryScreen(
                pack = pack,
                onSelectLevel = onSelectLevel,
                activeTab = libraryTab,
                onSelectTab = onLibraryTab,
                lessons = allLessons,
                categories = categories,
                hiraganaGroups = hiraganaGroups,
                katakanaGroups = katakanaGroups,
                kanjiGroups = kanjiGroups,
                evidenceState = evidenceState,
                onSelectLesson = { lessonId -> onNavigate(AppSection.Study(StudyPage.Canvas(lessonId))) },
                onSelectWritingGroup = { groupId -> onNavigate(AppSection.Study(StudyPage.WritingCanvas(groupId))) },
                modifier = modifier,
            )
            is StudyPage.Canvas -> StudyCanvasScreen(
                pack = pack,
                initialLessonId = page.lessonId,
                apiKey = apiKey,
                modelName = modelName,
                onOpenKeyDialog = onOpenKeyDialog,
                onBackToLibrary = { onNavigate(AppSection.Study(StudyPage.Library)) },
                layoutSaveScope = layoutSaveScope,
                modifier = modifier,
            )
            is StudyPage.WritingCanvas -> {
                val selectedGroup = (hiraganaGroups + katakanaGroups + kanjiGroups)
                    .firstOrNull { it.id == page.groupId }
                if (selectedGroup != null) {
                    CharacterWritingScreen(
                        group = selectedGroup,
                        onBackToLibrary = { onNavigate(AppSection.Study(StudyPage.Library)) },
                        persistenceScope = layoutSaveScope,
                        modifier = modifier,
                    )
                }
            }
        }
        AppSection.Progress -> ProgressScreen(
            level = pack.level,
            lessons = allLessons,
            evidenceState = evidenceState,
            onOpenLibrary = { onNavigate(AppSection.Study(StudyPage.Library)) },
            modifier = modifier,
        )
        AppSection.Settings -> SettingsScreen(
            apiKey = apiKey,
            modelName = modelName,
            onOpenKeyDialog = onOpenKeyDialog,
            modifier = modifier,
        )
    }
}

@Composable
private fun DrawerNavigation(
    section: AppSection,
    onNavigate: (AppSection) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Study Canvas", style = FantasyTheme.typography.headlineMedium, color = FantasyTheme.colors.wine)
        Text("The Japanese atelier", style = FantasyTheme.typography.bodySmall, color = FantasyTheme.colors.inkSoft)
        Spacer(Modifier.height(12.dp))
        NavigationDrawerItem(
            label = { Text("Home") },
            selected = section is AppSection.Home,
            onClick = { onNavigate(AppSection.Home) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier.height(FantasyTheme.dimensions.target),
        )
        NavigationDrawerItem(
            label = { Text("Study") },
            selected = section is AppSection.Study,
            onClick = { onNavigate(AppSection.Study(StudyPage.Library)) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier.height(FantasyTheme.dimensions.target),
        )
        NavigationDrawerItem(
            label = { Text("Progress") },
            selected = section is AppSection.Progress,
            onClick = { onNavigate(AppSection.Progress) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier.height(FantasyTheme.dimensions.target),
        )
        NavigationDrawerItem(
            label = { Text("Settings") },
            selected = section is AppSection.Settings,
            onClick = { onNavigate(AppSection.Settings) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier.height(FantasyTheme.dimensions.target),
        )
    }
}

@Composable
private fun NavigationMark(selected: Boolean) {
    val color = if (selected) FantasyTheme.colors.wine else FantasyTheme.colors.outline
    Box(
        modifier = Modifier
            .size(18.dp)
            .background(
                if (selected) FantasyTheme.colors.wineWash else Color.Transparent,
                FantasyTheme.shapes.control,
            )
            .border(1.dp, color, FantasyTheme.shapes.control),
    )
}

@Composable
private fun RailNavigation(
    section: AppSection,
    onNavigate: (AppSection) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(240.dp)
            .background(FantasyTheme.colors.parchmentDeep.copy(alpha = 0.28f))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Atelier", style = FantasyTheme.typography.headlineMedium, color = FantasyTheme.colors.wine)
        Text("The Japanese atelier", style = FantasyTheme.typography.bodySmall, color = FantasyTheme.colors.inkSoft)
        Spacer(Modifier.height(12.dp))
        NavigationDrawerItem(
            label = { Text("Home") },
            selected = section is AppSection.Home,
            onClick = { onNavigate(AppSection.Home) },
            icon = { NavigationMark(section is AppSection.Home) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier
                .fillMaxWidth()
                .height(FantasyTheme.dimensions.target),
        )
        NavigationDrawerItem(
            label = { Text("Study") },
            selected = section is AppSection.Study,
            onClick = { onNavigate(AppSection.Study(StudyPage.Library)) },
            icon = { NavigationMark(section is AppSection.Study) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier
                .fillMaxWidth()
                .height(FantasyTheme.dimensions.target),
        )
        NavigationDrawerItem(
            label = { Text("Progress") },
            selected = section is AppSection.Progress,
            onClick = { onNavigate(AppSection.Progress) },
            icon = { NavigationMark(section is AppSection.Progress) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier
                .fillMaxWidth()
                .height(FantasyTheme.dimensions.target),
        )
        NavigationDrawerItem(
            label = { Text("Settings") },
            selected = section is AppSection.Settings,
            onClick = { onNavigate(AppSection.Settings) },
            icon = { NavigationMark(section is AppSection.Settings) },
            shape = FantasyTheme.shapes.control,
            modifier = Modifier
                .fillMaxWidth()
                .height(FantasyTheme.dimensions.target),
        )
    }
}

@Composable
private fun CompactNavigation(
    section: AppSection,
    onNavigate: (AppSection) -> Unit,
) {
    NavigationBar(
        containerColor = FantasyTheme.colors.parchmentLight,
        tonalElevation = FantasyTheme.elevation.surface,
        modifier = Modifier.navigationBarsPadding(),
    ) {
        NavigationBarItem(
            selected = section is AppSection.Home,
            onClick = { onNavigate(AppSection.Home) },
            icon = { NavigationMark(section is AppSection.Home) },
            label = { Text("Home") },
            alwaysShowLabel = true,
        )
        NavigationBarItem(
            selected = section is AppSection.Study,
            onClick = { onNavigate(AppSection.Study(StudyPage.Library)) },
            icon = { NavigationMark(section is AppSection.Study) },
            label = { Text("Study") },
            alwaysShowLabel = true,
        )
        NavigationBarItem(
            selected = section is AppSection.Progress,
            onClick = { onNavigate(AppSection.Progress) },
            icon = { NavigationMark(section is AppSection.Progress) },
            label = { Text("Progress") },
            alwaysShowLabel = true,
        )
        NavigationBarItem(
            selected = section is AppSection.Settings,
            onClick = { onNavigate(AppSection.Settings) },
            icon = { NavigationMark(section is AppSection.Settings) },
            label = { Text("Settings") },
            alwaysShowLabel = true,
        )
    }
}


@Composable
private fun HomeScreen(
    level: String,
    lessons: List<GrammarEntry>,
    evidenceState: EvidenceState,
    onContinue: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = (evidenceState as? EvidenceState.Ready)?.snapshot
    val firstLesson = lessons.firstOrNull()
    val activeLesson = snapshot?.activeLessonId?.let { id -> lessons.firstOrNull { it.id == id } } ?: firstLesson
    PageScaffold(modifier) {
        PageHeader(
            eyebrow = "The opening page",
            title = "One stroke at a time.",
            description = "Japanese practice arranged like an atelier. One useful sentence, one patient repetition, one mark you can keep.",
            mark = "Focus: $level",
        )
        FantasyPanel(
            modifier = Modifier.fillMaxWidth(),
            borderColor = FantasyTheme.colors.wine,
        ) {
            Text("Current study focus", style = FantasyTheme.typography.labelSmall, color = FantasyTheme.colors.wine)
            Text(
                text = activeLesson?.title ?: "Canonical lessons",
                modifier = Modifier.padding(top = 8.dp),
                style = FantasyTheme.typography.headlineMedium,
                color = FantasyTheme.colors.wine,
            )
            Text(
                text = if (snapshot?.activeLessonId != null) {
                    "Continue the lesson where your latest attempt was recorded."
                } else {
                    "Open a canonical lesson to begin recording practice evidence."
                },
                modifier = Modifier.padding(top = 8.dp),
                style = FantasyTheme.typography.bodyLarge,
                color = FantasyTheme.colors.inkSoft,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { activeLesson?.let { onContinue(it.id) } },
                    enabled = activeLesson != null,
                    shape = FantasyTheme.shapes.control,
                    modifier = Modifier.weight(1f).heightIn(min = FantasyTheme.dimensions.target),
                ) {
                    Text(if (snapshot?.activeLessonId != null) "Continue lesson" else "Open first lesson")
                }
                OutlinedButton(
                    onClick = onOpenLibrary,
                    shape = FantasyTheme.shapes.control,
                    modifier = Modifier.weight(1f).heightIn(min = FantasyTheme.dimensions.target),
                ) {
                    Text("Browse library")
                }
            }
        }
        Spacer(Modifier.height(FantasyTheme.dimensions.sectionGap))
        when (evidenceState) {
            EvidenceState.Loading -> EmptyPanel("Reading your local ledger.")
            EvidenceState.Unavailable -> EmptyPanel("Local practice evidence is unavailable right now.")
            is EvidenceState.Ready -> if (evidenceState.snapshot.attemptedExerciseCount == 0) {
                EmptyPanel("No grammar practice recorded yet. Your first checked quiz or sentence will appear here.")
            } else {
                EvidenceMetrics(evidenceState.snapshot)
            }
        }
    }
}

@Composable
private fun EvidenceMetrics(snapshot: LearningEvidenceSnapshot) {
    val configuration = LocalConfiguration.current
    val columns = if (configuration.screenWidthDp < 840 || configuration.fontScale > 1.15f) 2 else 4
    val metrics = listOf(
        "Exercises checked" to snapshot.attemptedExerciseCount.toString(),
        "Completed" to snapshot.completedExerciseCount.toString(),
        "Study days" to snapshot.studyDayCount.toString(),
        "Recall rate" to (snapshot.recallRatePercent?.let { "$it%" } ?: "Not yet available"),
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        metrics.chunked(columns).forEach { rowMetrics ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowMetrics.forEach { (label, value) ->
                    MetricPanel(label, value, Modifier.weight(1f))
                }
                repeat(columns - rowMetrics.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private enum class LibraryTab(val label: String) {
    HIRAGANA("Hiragana"),
    KATAKANA("Katakana"),
    KANJI("Kanji"),
    GRAMMAR("Grammar"),
    VOCABULARY("Vocabulary"),
}

@Composable
private fun StudyLibraryScreen(
    pack: LevelPack,
    onSelectLevel: (String) -> Unit,
    activeTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    lessons: List<GrammarEntry>,
    categories: List<String>,
    hiraganaGroups: List<WritingGroup>,
    katakanaGroups: List<WritingGroup>,
    kanjiGroups: List<WritingGroup>,
    evidenceState: EvidenceState,
    onSelectLesson: (String) -> Unit,
    onSelectWritingGroup: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showLevels by remember { mutableStateOf(false) }
    var selectedCategory by remember(pack.level) { mutableStateOf<String?>(null) }
    val snapshot = (evidenceState as? EvidenceState.Ready)?.snapshot

    var search by rememberSaveable(pack.level, activeTab) { mutableStateOf("") }
    var showSearch by rememberSaveable(pack.level, activeTab) { mutableStateOf(false) }
    val shortWindow = LocalConfiguration.current.screenHeightDp < 580
    val activeWritingGroups = when (activeTab) {
        LibraryTab.HIRAGANA -> hiraganaGroups
        LibraryTab.KATAKANA -> katakanaGroups
        LibraryTab.KANJI -> kanjiGroups
        LibraryTab.GRAMMAR, LibraryTab.VOCABULARY -> emptyList()
    }
    val activeCategories = when (activeTab) {
        LibraryTab.GRAMMAR -> categories
        else -> activeWritingGroups.map(WritingGroup::categoryLabel).distinct()
    }

    val headerSubtitle = when (activeTab) {
        LibraryTab.HIRAGANA -> "Gojūon, Dakuten, Handakuten, Yōon, dan pasangan mirip — lengkap dengan panduan urutan goresan KanjiVG."
        LibraryTab.KATAKANA -> "Gojūon, Dakuten, Handakuten, Yōon, serta latihan arah goresan untuk シ/ツ/ソ/ン."
        LibraryTab.KANJI -> "Stroke-order practice for the kanji included in this level."
        LibraryTab.GRAMMAR -> "Open a lesson for examples and offline quizzes. This is a study selection, not an exhaustive JLPT syllabus."
        LibraryTab.VOCABULARY -> "Try recalling each word, then reveal its reading and meaning."
    }
    val headerMark = when (activeTab) {
        LibraryTab.HIRAGANA -> "${hiraganaGroups.size} sets"
        LibraryTab.KATAKANA -> "${katakanaGroups.size} sets"
        LibraryTab.KANJI -> "${kanjiGroups.sumOf { it.characters.size }} kanji"
        LibraryTab.GRAMMAR -> "${lessons.size} lessons"
        LibraryTab.VOCABULARY -> "${pack.vocabulary.size} words"
    }

    PageScaffold(modifier, scrollable = false) {
        if (shortWindow) {
            Text("${activeTab.label} · $headerMark", style = FantasyTheme.typography.labelMedium)
        } else PageHeader(
            eyebrow = "Study · ${activeTab.label.lowercase()}",
            title = when (activeTab) {
                LibraryTab.GRAMMAR -> "Choose a grammar folio."
                LibraryTab.VOCABULARY -> "Review vocabulary."
                else -> "Practice ${activeTab.label} writing."
            },
            description = headerSubtitle,
            mark = headerMark,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                OutlinedButton(onClick = { showLevels = true }) { Text("JLPT ${pack.level} ▾") }
                DropdownMenu(expanded = showLevels, onDismissRequest = { showLevels = false }) {
                    StudyLevels.all.forEach { candidate ->
                        DropdownMenuItem(text = { Text(candidate) }, onClick = {
                            showLevels = false
                            onSelectLevel(candidate)
                            selectedCategory = null
                            // Kana is shared across levels; show this level's lessons after changing focus.
                            if (activeTab in listOf(LibraryTab.HIRAGANA, LibraryTab.KATAKANA)) onSelectTab(LibraryTab.GRAMMAR)
                        })
                    }
                }
            }
            LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(LibraryTab.GRAMMAR, LibraryTab.VOCABULARY, LibraryTab.KANJI, LibraryTab.HIRAGANA, LibraryTab.KATAKANA)) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = {
                            onSelectTab(tab)
                            selectedCategory = null
                        },
                        label = { Text(tab.label) },
                        shape = FantasyTheme.shapes.control,
                        modifier = Modifier.height(FantasyTheme.dimensions.target),
                    )
                }
            }
            if (activeTab in listOf(LibraryTab.GRAMMAR, LibraryTab.KANJI, LibraryTab.VOCABULARY)) {
                TextButton(onClick = {
                    showSearch = !showSearch
                    if (!showSearch) search = ""
                }) { Text(if (showSearch) "Close search" else "Search") }
            }
        }
        if (showSearch) {
            OutlinedTextField(
                value = search, onValueChange = { search = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(when (activeTab) {
                    LibraryTab.KANJI -> "Find a character, reading or meaning"
                    LibraryTab.VOCABULARY -> "Find a word, reading or meaning"
                    else -> "Find a lesson or pattern"
                }) },
            )
        }
        Spacer(Modifier.height(8.dp))
        if ((!shortWindow || !showSearch) && activeCategories.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") },
                    shape = FantasyTheme.shapes.control,
                    modifier = Modifier.height(FantasyTheme.dimensions.target),
                )
            }
            items(activeCategories) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = { Text(category) },
                    shape = FantasyTheme.shapes.control,
                    modifier = Modifier.height(FantasyTheme.dimensions.target),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (activeTab == LibraryTab.VOCABULARY) {
            val matches = remember(pack, search) { pack.vocabulary.filter { word -> matchesVocabulary(word, search) } }
            VocabularyReview(matches, pack.level, search, Modifier.weight(1f))
        } else if (activeTab == LibraryTab.GRAMMAR) {
            val filteredLessons = remember(lessons, selectedCategory, search) {
                lessons.filter { lesson -> (selectedCategory == null || lesson.category == selectedCategory) &&
                    listOf(lesson.title, lesson.pattern, lesson.category).any { it.contains(search.trim(), ignoreCase = true) } }
            }
            if (filteredLessons.isEmpty()) {
                EmptyPanel(if (lessons.isEmpty()) "No grammar bundled for ${pack.level}." else "No matching lessons.")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 260.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filteredLessons, key = { it.id }) { lesson ->
                        LessonLibraryItem(
                            lesson = lesson,
                            progress = snapshot?.lessonProgress?.get(lesson.id),
                            onClick = { onSelectLesson(lesson.id) },
                        )
                    }
                }
            }
        } else {
            val filteredGroups = remember(activeWritingGroups, selectedCategory, search) {
                activeWritingGroups.filter { group -> (selectedCategory == null || group.categoryLabel == selectedCategory) &&
                    matchesWritingGroup(group, search) }
            }
            if (filteredGroups.isEmpty()) {
                EmptyPanel(if (activeWritingGroups.isEmpty()) "No writing sets bundled for ${pack.level} yet." else "No matching writing sets.")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 260.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filteredGroups, key = { it.id }) { group ->
                        WritingGroupLibraryItem(
                            group = group,
                            progress = (evidenceState as? EvidenceState.Ready)?.writing?.lessonProgress?.get(group.id),
                            onClick = { onSelectWritingGroup(group.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VocabularyReview(words: List<VocabularyEntry>, level: String, search: String, modifier: Modifier = Modifier) {
    if (words.isEmpty()) {
        EmptyPanel(if (search.isBlank()) "No vocabulary bundled for $level yet." else "No matching words.")
        return
    }
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("study_library", android.content.Context.MODE_PRIVATE) }
    var index by rememberSaveable(level, search) {
        val bookmark = prefs.getString("vocab_$level", null)
        mutableStateOf(if (search.isBlank() && bookmark != null) words.indexOfFirst { it.id == bookmark }.coerceAtLeast(0) else 0)
    }
    fun go(i: Int) {
        index = i
        if (search.isBlank()) prefs.edit().putString("vocab_$level", words[i].id).apply()
    }
    val safeIndex = index.coerceIn(words.indices)
    val word = words[safeIndex]
    var revealed by rememberSaveable(level, word.id) { mutableStateOf(false) }
    var reading by rememberSaveable(level, word.id) { mutableStateOf("") }
    var checked by rememberSaveable(level, word.id) { mutableStateOf<Boolean?>(null) }
    val checker = remember { DeterministicAnswerChecker() }
    var policy by remember(context) { mutableStateOf<VocabularyReadingPolicy?>(null) }
    LaunchedEffect(context) {
        try { policy = withContext(Dispatchers.IO) { VocabularyReadingPolicy.fromBundled(context) } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { Log.w("StudyCanvas", "Vocabulary index unavailable; using ungraded recall", e) }
    }
    val task = policy?.task(word)
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FantasyPanel(modifier = Modifier.fillMaxWidth()) {
            Text("$level · Word ${safeIndex + 1} of ${words.size}", style = FantasyTheme.typography.labelMedium)
            Text(word.word, style = FantasyTheme.typography.headlineMedium)
            when (task) {
                is ReadingTask.Check -> {
                    Text("Meaning: ${task.sense}", style = FantasyTheme.typography.bodyLarge)
                    OutlinedTextField(value = reading, onValueChange = { reading = it; checked = null },
                        label = { Text("Kana reading for this meaning") }, singleLine = true)
                    TextButton(enabled = reading.isNotBlank(), onClick = {
                        checked = checker.check(listOf(reading), task.readings).correct
                    }) { Text("Check reading") }
                    checked?.let { Text(if (it) "Correct reading." else "Not a listed reading for this meaning. Try again or reveal.") }
                }
                is ReadingTask.Recall -> Text(if (task.kanaSpelling) "Recall the meaning, then reveal (ungraded)."
                    else "This spelling has several readings or meanings. Recall one, then reveal this entry (ungraded).")
                null -> Text("Recall a reading and meaning, then reveal (ungraded).")
            }
            if (revealed) {
                Text(((task as? ReadingTask.Check)?.readings ?: (listOf(word.reading) + word.kanaVariants).distinct()).joinToString(" · "), style = FantasyTheme.typography.titleMedium)
                Text(word.meaningEn, style = FantasyTheme.typography.bodyLarge)
            }
            TextButton(onClick = { revealed = !revealed }) { Text(if (revealed) "Hide answer" else "Show reading and meaning") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = safeIndex > 0, onClick = { go(safeIndex - 1) }) { Text("Previous") }
            OutlinedButton(enabled = safeIndex + 1 < words.size, onClick = { go(safeIndex + 1) }) { Text("Next word") }
        }
    }
}

@Composable
private fun WritingGroupLibraryItem(
    group: WritingGroup,
    progress: LessonProgressEvidence?,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        shape = FantasyTheme.shapes.panel,
        color = FantasyTheme.colors.parchmentLight.copy(alpha = 0.7f),
        tonalElevation = FantasyTheme.elevation.surface,
    ) {
        Column(modifier = Modifier.padding(FantasyTheme.dimensions.panelPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(group.categoryLabel, style = FantasyTheme.typography.labelSmall, color = FantasyTheme.colors.wine)
                    Text(
                        group.title,
                        modifier = Modifier.padding(top = 4.dp),
                        style = FantasyTheme.typography.titleLarge,
                        color = FantasyTheme.colors.ink,
                    )
                }
                Text(
                    "${group.characters.size} chars",
                    style = FantasyTheme.typography.labelSmall,
                    color = FantasyTheme.colors.inkSoft,
                )
            }
            Text(
                text = group.characters.joinToString("  ") { it.character },
                modifier = Modifier.padding(top = 10.dp),
                fontSize = 24.sp,
                color = FantasyTheme.colors.ink,
            )
            Text(
                text = group.subtitle,
                modifier = Modifier.padding(top = 6.dp),
                style = FantasyTheme.typography.bodySmall,
                color = FantasyTheme.colors.inkSoft,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = progress?.let { "${it.completedExercises} completed of ${it.attemptedExercises} checked" } ?: "Tap to start writing",
                modifier = Modifier.padding(top = 10.dp),
                style = FantasyTheme.typography.labelMedium,
                color = FantasyTheme.colors.wine,
            )
        }
    }
}

@Composable
private fun LessonLibraryItem(
    lesson: GrammarEntry,
    progress: LessonProgressEvidence?,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        shape = FantasyTheme.shapes.panel,
        color = FantasyTheme.colors.parchmentLight.copy(alpha = 0.7f),
        tonalElevation = FantasyTheme.elevation.surface,
    ) {
        Column(modifier = Modifier.padding(FantasyTheme.dimensions.panelPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${lesson.level} · Lesson ${lesson.id.substringAfterLast(':')}", style = FantasyTheme.typography.labelSmall, color = FantasyTheme.colors.wine)
                    Text(
                        lesson.title,
                        modifier = Modifier.padding(top = 6.dp),
                        style = FantasyTheme.typography.titleLarge,
                        color = FantasyTheme.colors.ink,
                    )
                }
                Text(lesson.category, style = FantasyTheme.typography.labelSmall, color = FantasyTheme.colors.wine)
            }
            Text(
                text = lesson.pattern,
                modifier = Modifier.padding(top = 12.dp),
                style = FantasyTheme.typography.bodyMedium,
                color = FantasyTheme.colors.inkSoft,
            )
            Text(
                text = progress?.let { "${it.completedExercises} completed of ${it.attemptedExercises} checked" } ?: "No attempts yet",
                modifier = Modifier.padding(top = 12.dp),
                style = FantasyTheme.typography.labelMedium,
                color = FantasyTheme.colors.wine,
            )
            Text(
                "Open lesson",
                modifier = Modifier.padding(top = 12.dp),
                style = FantasyTheme.typography.labelLarge,
                color = FantasyTheme.colors.wine,
            )
        }
    }
}

@Composable
private fun ProgressScreen(
    level: String,
    lessons: List<GrammarEntry>,
    evidenceState: EvidenceState,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PageScaffold(modifier, scrollable = false) {
        PageHeader(
            eyebrow = "Progress · the ledger",
            title = "Your constellation is forming.",
            description = "Progress is derived from the latest recorded attempt for each exercise. Nothing is counted before it exists in local Room evidence.",
            mark = "$level · ${lessons.size} lessons",
        )
        when (evidenceState) {
            EvidenceState.Loading -> EmptyPanel("Reading your local ledger.")
            EvidenceState.Unavailable -> EmptyPanel("Local practice evidence is unavailable right now.")
            is EvidenceState.Ready -> {
                val snapshot = evidenceState.snapshot
                val writing = evidenceState.writing
                if (writing.attemptedExerciseCount > 0) {
                    Text("Writing · $level kanji and shared kana", style = FantasyTheme.typography.labelMedium)
                    Text("${writing.completedExerciseCount} of ${writing.attemptedExerciseCount} checked activities correct · ${writing.attemptedLessonCount} sets practised")
                    Spacer(Modifier.height(8.dp))
                }
                if (snapshot.attemptedExerciseCount == 0) {
                    EmptyPanel(
                        message = "No grammar practice recorded yet. Open a lesson and answer a quiz to begin.",
                        actionLabel = "Open library",
                        onAction = onOpenLibrary,
                    )
                } else {
                    FantasyPanel(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = FantasyTheme.colors.wine,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$level lessons", style = FantasyTheme.typography.labelSmall, color = FantasyTheme.colors.wine)
                                Text(
                                    "${snapshot.attemptedLessonCount} of ${snapshot.totalCanonicalLessons} lessons practiced",
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = FantasyTheme.typography.headlineMedium,
                                )
                            }
                            Text(
                                snapshot.recallRatePercent?.let { "$it% recall" } ?: "Recall pending",
                                modifier = Modifier.padding(start = 12.dp),
                                style = FantasyTheme.typography.titleMedium,
                                color = FantasyTheme.colors.wine,
                            )
                        }
                        EvidenceMetrics(snapshot)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Recent returns", style = FantasyTheme.typography.titleLarge, color = FantasyTheme.colors.wine)
                    Spacer(Modifier.height(8.dp))
                    RecentEvidenceList(snapshot.recentLessons, lessons, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RecentEvidenceList(
    recentLessons: List<RecentLessonEvidence>,
    lessons: List<GrammarEntry>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(recentLessons, key = { it.lessonId }) { recent ->
            val title = lessons.firstOrNull { it.id == recent.lessonId }?.title ?: "Lesson ${recent.lessonId}"
            FantasyPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(title, style = FantasyTheme.typography.titleMedium)
                        Text(
                            "${recent.completedExercises} completed of ${recent.attemptedExercises} checked",
                            modifier = Modifier.padding(top = 4.dp),
                            style = FantasyTheme.typography.bodySmall,
                            color = FantasyTheme.colors.inkSoft,
                        )
                    }
                    Text("Lesson ${recent.lessonId}", style = FantasyTheme.typography.labelSmall, color = FantasyTheme.colors.wine)
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    apiKey: String,
    modelName: String,
    onOpenKeyDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PageScaffold(modifier) {
        PageHeader(
            eyebrow = "Settings",
            title = "Practice generation",
            description = "N5 supports generating ten sentence exercises. Higher levels use their bundled curated quizzes offline.",
            mark = "N5",
        )
        FantasyPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Gemini AI", style = FantasyTheme.typography.titleLarge)
                    Text(
                        text = if (apiKey.isBlank()) "Add an API key to enable Gemini" else "Configured model: $modelName",
                        modifier = Modifier.padding(top = 6.dp),
                        style = FantasyTheme.typography.bodyMedium,
                        color = FantasyTheme.colors.inkSoft,
                    )
                }
                OutlinedButton(
                    onClick = onOpenKeyDialog,
                    shape = FantasyTheme.shapes.control,
                    modifier = Modifier.height(FantasyTheme.dimensions.target),
                ) {
                    Text(if (apiKey.isBlank()) "Configure" else "Edit")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val context = LocalContext.current
        var enabled by remember(apiKey) { mutableStateOf(ApiKeyStorage.useGemini(context)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (enabled) "Gemini is on for regeneration" else "Use Gemini for regeneration (currently offline)",
                modifier = Modifier.weight(1f))
            Switch(
                checked = enabled,
                enabled = apiKey.isNotBlank(),
                onCheckedChange = {
                    ApiKeyStorage.setUseGemini(context, it)
                    enabled = it
                },
            )
        }
        FantasyPanel(modifier = Modifier.fillMaxWidth()) {
            Text("Local-first", style = FantasyTheme.typography.titleLarge, color = FantasyTheme.colors.wine)
            Text(
                "Practice stays on this device. If you opt into Gemini, the selected N5 lesson is sent for generation. Answers are always checked locally.",
                modifier = Modifier.padding(top = 8.dp),
                style = FantasyTheme.typography.bodyMedium,
                color = FantasyTheme.colors.inkSoft,
            )
        }
        KanjiSourceCredits()
        VocabularySourceCredits()
    }
}

@Composable
private fun PageScaffold(
    modifier: Modifier,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        content()
    }
}

@Composable
private fun PageHeader(
    eyebrow: String,
    title: String,
    description: String,
    mark: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(eyebrow.uppercase(Locale.getDefault()), style = FantasyTheme.typography.labelSmall, color = FantasyTheme.colors.wine)
            Text(title, modifier = Modifier.padding(top = 6.dp), style = FantasyTheme.typography.displayMedium)
            Text(
                description,
                modifier = Modifier.padding(top = 8.dp),
                style = FantasyTheme.typography.bodyLarge,
                color = FantasyTheme.colors.inkSoft,
            )
        }
        Text(mark, style = FantasyTheme.typography.labelMedium, color = FantasyTheme.colors.wine)
    }
}

@Composable
private fun FantasyPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = FantasyTheme.colors.outline,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.border(FantasyTheme.dimensions.borderWidth, borderColor, FantasyTheme.shapes.panel),
        shape = FantasyTheme.shapes.panel,
        color = FantasyTheme.colors.parchmentLight.copy(alpha = 0.64f),
        tonalElevation = FantasyTheme.elevation.surface,
    ) {
        Column(modifier = Modifier.padding(FantasyTheme.dimensions.panelPadding)) {
            content()
        }
    }
}

@Composable
private fun MetricPanel(label: String, value: String, modifier: Modifier = Modifier) {
    FantasyPanel(modifier = modifier) {
        Text(label, style = FantasyTheme.typography.bodySmall, color = FantasyTheme.colors.inkSoft)
        Text(value, modifier = Modifier.padding(top = 6.dp), style = FantasyTheme.typography.headlineMedium, color = FantasyTheme.colors.wine)
    }
}

@Composable
private fun EmptyPanel(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    FantasyPanel(modifier = Modifier.fillMaxWidth()) {
        Text(message, style = FantasyTheme.typography.bodyLarge, color = FantasyTheme.colors.inkSoft)
        if (actionLabel != null && onAction != null) {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .height(FantasyTheme.dimensions.target),
            ) {
                Text(actionLabel)
            }
        }
    }
}

private enum class SyncState {
    LOADING,
    SAVING,
    SAVED,
    OFFLINE,
    GENERATING,
}

private fun PointerInputChange.isExcludedTransformPointer(): Boolean =
    pressed && type != PointerType.Touch

private suspend fun PointerInputScope.detectTouchTransformGestures(
    onGesture: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
) {
    awaitEachGesture {
        var rotation = 0f
        var zoom = 1f
        var pan = Offset.Zero
        var pastTouchSlop = false
        val touchSlop = viewConfiguration.touchSlop
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.type != PointerType.Touch) {
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.none { it.pressed }) break
            }
            return@awaitEachGesture
        }
        do {
            var event = awaitPointerEvent()
            if (event.changes.any { it.isExcludedTransformPointer() }) {
                while (event.changes.any { it.pressed }) event = awaitPointerEvent()
                return@awaitEachGesture
            }
            val zoomChange = event.calculateZoom()
            val rotationChange = event.calculateRotation()
            val panChange = event.calculatePan()
            if (!pastTouchSlop) {
                zoom *= zoomChange
                rotation += rotationChange
                pan += panChange
                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                val zoomMotion = abs(1 - zoom) * centroidSize
                val rotationMotion = abs(rotation * PI.toFloat() * centroidSize / 180f)
                val panMotion = pan.getDistance()
                if (zoomMotion > touchSlop || rotationMotion > touchSlop || panMotion > touchSlop) {
                    pastTouchSlop = true
                }
            }
            if (pastTouchSlop) {
                val centroid = event.calculateCentroid(useCurrent = false)
                if (rotationChange != 0f || zoomChange != 1f || panChange != Offset.Zero) {
                    onGesture(centroid, panChange, zoomChange)
                }
                event.changes.forEach {
                    if (it.type == PointerType.Touch && it.positionChanged()) it.consume()
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
fun StudyCanvasScreen(
    pack: LevelPack,
    initialLessonId: String,
    apiKey: String,
    modelName: String,
    onOpenKeyDialog: () -> Unit,
    onBackToLibrary: () -> Unit,
    layoutSaveScope: CoroutineScope? = null,
    initialViewport: ViewportState? = null,
    onViewportChanged: ((lessonId: String, viewport: ViewportState) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val grammarRepository = pack.grammar
    val allLessons = remember(grammarRepository) { grammarRepository.getLessons() }
    val categories = remember(grammarRepository) { listOf("All") + grammarRepository.getCategories() }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedLessonId by remember(initialLessonId) { mutableStateOf(initialLessonId) }
    var showLessonPicker by remember { mutableStateOf(false) }
    BackHandler(enabled = showLessonPicker) { showLessonPicker = false }
    val repository = remember(context, grammarRepository) {
        val db = AppDatabase.getInstance(context)
        LocalCanvasRepository(
            lessonDao = db.lessonDao(),
            grammarRepository = grammarRepository,
            generatedLessonDao = db.generatedLessonDao(),
        )
    }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val persistenceScope = layoutSaveScope ?: scope
    val localGenerator = remember(context) {
        lazy { DeterministicGrammarLessonGenerator(TemplateSentenceEngine(LexiconRepository.fromAssets(context))) }
    }
    suspend fun offlineGenerator() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        localGenerator.value
    }
    var lessonState by remember(selectedLessonId) { mutableStateOf<LessonCanvas?>(null) }
    var loadAttempt by remember(selectedLessonId) { mutableIntStateOf(0) }
    var viewport by remember(initialLessonId) { mutableStateOf(initialViewport ?: ViewportState()) }
    var lessonViewports by remember(initialLessonId) {
        mutableStateOf<Map<String, ViewportState>>(
            initialViewport?.let { mapOf(initialLessonId to it) } ?: emptyMap(),
        )
    }
    var selectedElementId by remember { mutableStateOf<String?>(null) }
    var draggingElementId by remember { mutableStateOf<String?>(null) }
    var syncState by remember(selectedLessonId) { mutableStateOf(SyncState.LOADING) }
    fun homeViewport() = ViewportState(
        scale = (configuration.screenWidthDp / 1920f).coerceIn(0.5f, 1.1f),
        translationPx = Offset(0f, 62f * density),
    )
    fun updateViewport(next: ViewportState, lessonId: String = selectedLessonId) {
        viewport = next
        lessonViewports = lessonViewports + (lessonId to next)
        onViewportChanged?.invoke(lessonId, next)
    }

    LaunchedEffect(selectedLessonId, loadAttempt) {
        selectedElementId = null
        draggingElementId = null
        syncState = SyncState.LOADING
        try {
            val existing = repository.loadLesson(selectedLessonId)
            val loaded = if (existing.elements.none { it.kind == CanvasElementKind.EXERCISE } &&
                pack.level == "N5" && allLessons.any { it.id == selectedLessonId && it.examples.isNotEmpty() }
            ) {
                repository.generateAndSaveLesson(selectedLessonId, offlineGenerator())
                    .getOrElse { error ->
                        Log.e("StudyCanvas", "Offline generation failed", error)
                        Toast.makeText(context, "Practice unavailable. You can still review the lesson.", Toast.LENGTH_LONG).show()
                        existing
                    }
            } else existing
            require(loaded.id == selectedLessonId) { "Unexpected lesson loaded" }
            lessonState = loaded
            syncState = SyncState.SAVED
            val savedViewport = lessonViewports[selectedLessonId]
            if (savedViewport != null) {
                updateViewport(savedViewport)
            } else {
                updateViewport(homeViewport())
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (e: Exception) {
            Log.e("StudyCanvas", "Could not open selected lesson", e)
            lessonState = null
            syncState = SyncState.OFFLINE
        }
    }

    val lesson = lessonState
    if (lesson == null || lesson.id != selectedLessonId) {
        Column(modifier.safeDrawingPadding().padding(20.dp)) {
            Text(if (syncState == SyncState.OFFLINE) "Could not open this lesson." else "Opening lesson…")
            if (syncState == SyncState.OFFLINE) TextButton(onClick = { syncState = SyncState.LOADING; loadAttempt++ }) { Text("Retry") }
            TextButton(onClick = onBackToLibrary) { Text("Back to library") }
        }
        return
    }
    val book = remember(lesson.id) { Notebook() }
    fun moveElement(elementId: String, deltaPx: Offset) {
        val current = lessonState?.takeIf { it.id == selectedLessonId } ?: return
        val deltaWorld = viewport.screenDeltaToWorld(deltaPx, density)
        lessonState = current.copy(
            elements = current.elements.map { element ->
                if (element.id == elementId && element.movable) element.copy(position = element.position + deltaWorld) else element
            },
        )
    }

    fun persistElement(elementId: String) {
        val current = lessonState?.takeIf { it.id == selectedLessonId } ?: return
        val element = current.elements.firstOrNull { it.id == elementId } ?: return
        if (!element.movable) return
        syncState = SyncState.SAVING
        persistenceScope.launch {
            runCatching {
                repository.saveLayout(
                    lessonId = current.id,
                    layouts = listOf(CanvasElementLayout(element.id, element.position)),
                )
            }.onSuccess {
                syncState = SyncState.SAVED
            }.onFailure {
                syncState = SyncState.OFFLINE
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FantasyTheme.colors.parchment)
            .safeDrawingPadding()
            .pointerInput(book.tool) {
                if (book.tool == InkTool.PAN) awaitEachGesture {
                    val down = awaitFirstDown()
                    if (down.type != PointerType.Stylus) return@awaitEachGesture
                    do {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        updateViewport(viewport.copy(translationPx = viewport.translationPx + (change.position - change.previousPosition)))
                        change.consume()
                    } while (change.pressed)
                }
            }
            .pointerInput(draggingElementId) {
                detectTouchTransformGestures { centroid, pan, zoom ->
                    if (draggingElementId == null) {
                        updateViewport(viewport.zoomAndPan(centroid, pan, zoom))
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(width = lesson.worldSize.width.dp, height = lesson.worldSize.height.dp)
                .graphicsLayer {
                    scaleX = viewport.scale
                    scaleY = viewport.scale
                    translationX = viewport.translationPx.x
                    translationY = viewport.translationPx.y
                    transformOrigin = TransformOrigin(0f, 0f)
                },
        ) {
            if (lesson.id == selectedLessonId && syncState != SyncState.LOADING) NoteLayer(lesson.id, book, persistenceScope, Modifier.matchParentSize())
            lesson.elements.sortedBy { it.zIndex }.forEach { element ->
                key(element.id) {
                    CanvasElementView(
                        lessonId = lesson.id,
                        book = book,
                        element = element,
                        selected = element.id == selectedElementId,
                        viewportScale = viewport.scale,
                        density = density,
                        persistenceScope = persistenceScope,
                        onSelect = { selectedElementId = element.id },
                        onDragStarted = {
                            selectedElementId = element.id
                            draggingElementId = element.id
                        },
                        onDrag = { delta -> moveElement(element.id, delta) },
                        onDragFinished = {
                            draggingElementId = null
                            persistElement(element.id)
                        },
                    )
                }
            }
        }

        NotebookTools(book, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
        TextButton(onClick = { updateViewport(homeViewport()) }, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
            GlyphIcon(Glyph.Fit, "Reset view", FantasyTheme.colors.inkSoft)
            Text("  ${(viewport.scale * 100).roundToInt()}%", color = FantasyTheme.colors.inkSoft)
        }
        CanvasStatusOverlay(
            book = book,
            currentLessonId = selectedLessonId,
            currentLessonTitle = lesson.title,
            level = pack.level,
            allLessons = allLessons,
            categories = categories,
            selectedCategory = selectedCategory,
            showLessonPicker = showLessonPicker,
            onToggleLessonPicker = { showLessonPicker = !showLessonPicker },
            onSelectCategory = { selectedCategory = it },
            onSelectLesson = { newId ->
                if (newId != selectedLessonId) {
                    selectedElementId = null
                    draggingElementId = null
                    selectedLessonId = newId
                    if (newId in lessonViewports) {
                        updateViewport(lessonViewports.getValue(newId), newId)
                    } else {
                        viewport = ViewportState()
                    }
                }
                showLessonPicker = false
            },
            apiKey = apiKey,
            modelName = modelName,
            syncState = syncState,
            useGemini = remember(apiKey) { ApiKeyStorage.useGemini(context) },
            onOpenKeyDialog = onOpenKeyDialog,
            onRegenerate = {
                val generatingLessonId = selectedLessonId
                syncState = SyncState.GENERATING
                scope.launch {
                    val useGemini = ApiKeyStorage.useGemini(context)
                    val lessonGenerator = selectGenerator(
                        offlineGenerator(), useGemini, apiKey, modelName,
                    )
                    repository.generateAndSaveLesson(generatingLessonId, lessonGenerator)
                        .onSuccess {
                            if (selectedLessonId == generatingLessonId) {
                                lessonState = it
                                selectedElementId = null
                                draggingElementId = null
                                syncState = SyncState.SAVED
                                updateViewport(homeViewport())
                                Toast.makeText(context, "Created 10 exercises", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .onFailure { error ->
                            Log.e("StudyCanvasAI", "Generation failed", error)
                            if (selectedLessonId == generatingLessonId) {
                                syncState = SyncState.OFFLINE
                                val reason = if (useGemini) formatGenerationError(error) else "Could not create offline exercises."
                                Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
                            }
                        }
                }
            },
            onBackToLibrary = onBackToLibrary,
            onJumpToQuiz = lesson.elements.firstOrNull { it.kind == CanvasElementKind.CURATED_QUIZ }?.let { quiz ->
                {
                    val scale = viewport.scale.coerceAtLeast(0.8f)
                    updateViewport(ViewportState(scale, Offset(
                        (configuration.screenWidthDp / 2f - (quiz.position.x + quiz.size.width / 2f) * scale) * density,
                        (90f - quiz.position.y * scale) * density,
                    )))
                }
            },
        )
    }
}

@Composable
private fun CanvasElementView(
    lessonId: String,
    book: Notebook,
    element: CanvasElement,
    selected: Boolean,
    viewportScale: Float,
    density: Float,
    persistenceScope: CoroutineScope,
    onSelect: () -> Unit,
    onDragStarted: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragFinished: () -> Unit,
) {
    val baseModifier = Modifier
        .offset(x = element.position.x.dp, y = element.position.y.dp)
        .zIndex(element.zIndex.toFloat())
    val dragModifier = if (element.movable && book.tool == InkTool.PAN) {
        Modifier.pointerInput(element.id, viewportScale, density) {
            detectDragGestures(
                onDragStart = { onDragStarted() },
                onDragEnd = onDragFinished,
                onDragCancel = onDragFinished,
            ) { change, dragAmount ->
                change.consume()
                onDrag(dragAmount * viewportScale)
            }
        }
    } else Modifier
    when (element.kind) {
        CanvasElementKind.LESSON_TEXT -> LessonMaterialCard(element, selected, onSelect, baseModifier.then(dragModifier))
        CanvasElementKind.CURATED_QUIZ -> CuratedQuizCard(element, selected, onSelect, persistenceScope, baseModifier)
        CanvasElementKind.EXERCISE -> ExerciseCard(lessonId, book, element, selected, viewportScale, persistenceScope, onSelect, baseModifier)
    }
}

@Composable
private fun LessonMaterialCard(
    element: CanvasElement,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = element.content as CanvasElementContent.LessonText
    var expanded by remember(element.id) { mutableStateOf(false) }
    Column(modifier.width(element.size.width.dp).padding(20.dp)) {
        Text(content.category.ifBlank { content.title }, fontSize = 24.sp, color = FantasyTheme.colors.inkSoft)
        Spacer(Modifier.height(18.dp))
        val example = content.examples.getOrNull(1) ?: content.examples.firstOrNull()
        val sentence = example?.let { dev.studycanvas.app.grammar.FuriganaUtils.stripFurigana(it.jp) } ?: content.title
        val textSize = (610 / sentence.length.coerceAtLeast(1)).coerceIn(36, 60)
        Text(
            sentence,
            fontSize = textSize.sp, lineHeight = (textSize * 1.4).sp, color = FantasyTheme.colors.ink,
        )
        example?.let {
            Text(it.en, fontSize = 28.sp, lineHeight = 38.sp, color = FantasyTheme.colors.inkSoft)
        }
        Spacer(Modifier.height(18.dp))
        if (example != null) TextButton(onClick = { onSelect(); expanded = !expanded }) {
            Text(if (expanded) "Hide lesson" else "View lesson", fontSize = 20.sp,
                color = if (selected) Color(0xFF1249D9) else FantasyTheme.colors.inkSoft)
            GlyphIcon(Glyph.Down, "Lesson details")
        }
        if (expanded || example == null) {
            Text(content.body, fontSize = 22.sp, lineHeight = 33.sp, color = FantasyTheme.colors.ink)
        }
    }
}

@Composable
private fun ExerciseCard(
    lessonId: String,
    book: Notebook,
    element: CanvasElement,
    selected: Boolean,
    viewportScale: Float,
    persistenceScope: CoroutineScope,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = element.content as CanvasElementContent.Exercise
    Box(modifier.width(element.size.width.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                content.title,
                fontSize = 26.sp,
                color = if (selected) Color(0xFF1249D9) else FantasyTheme.colors.inkSoft,
                modifier = Modifier.clickable(onClick = onSelect),
            )
            Spacer(Modifier.height(6.dp))
            Text(content.prompt, fontSize = 38.sp, lineHeight = 50.sp, color = FantasyTheme.colors.ink)
            Spacer(Modifier.height(10.dp))
            HandwritingSurface(
                lessonId = lessonId,
                exerciseElementId = element.id,
                viewportScale = viewportScale,
                exerciseContent = content,
                tool = book.tool,
                inkColor = book.color,
                persistenceScope = persistenceScope,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CuratedQuizCard(
    element: CanvasElement,
    selected: Boolean,
    onSelect: () -> Unit,
    persistenceScope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val content = element.content as CanvasElementContent.CuratedQuiz
    val quiz = content.quiz
    var selectedChoice by remember(quiz.id, element.id) { mutableStateOf<String?>(null) }
    var isCorrect by remember(quiz.id, element.id) { mutableStateOf<Boolean?>(null) }
    val context = LocalContext.current
    val database = remember(context) { AppDatabase.getInstance(context) }
    var saving by remember(element.id) { mutableStateOf(false) }
    var ready by remember(element.id) { mutableStateOf(false) }
    LaunchedEffect(element.id) {
        try {
            database.attemptEvidenceDao().getLatestAttempt(DEFAULT_LEARNER_ID, content.lessonId, element.id)?.let {
                if (it.recognizedText in quiz.choices) {
                    selectedChoice = it.recognizedText
                    isCorrect = quiz.matchesChoice(it.recognizedText)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { Log.w("StudyCanvas", "Could not restore quiz answer", e) }
        finally { ready = true }
    }
    Box(modifier.width(element.size.width.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Quiz ${quiz.id}", fontSize = 23.sp, color = if (selected) Color(0xFF1249D9) else FantasyTheme.colors.inkSoft, modifier = Modifier.clickable(onClick = onSelect))

            }
            Spacer(Modifier.height(6.dp))
            Text(quiz.questionEn, fontSize = 28.sp, lineHeight = 36.sp, color = FantasyTheme.colors.ink)
            quiz.questionJp?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = FantasyTheme.typography.titleMedium, color = FantasyTheme.colors.wine)
            }
            quiz.targetJp?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = FantasyTheme.typography.titleMedium, color = FantasyTheme.colors.wine)
            }
            quiz.sentenceEn?.let { sentence -> Text(sentence, style = FantasyTheme.typography.bodySmall, color = FantasyTheme.colors.inkSoft) }
            quiz.hintEn?.let {
                Spacer(Modifier.height(4.dp))
                Text("Hint: $it", style = FantasyTheme.typography.bodySmall, color = FantasyTheme.colors.inkSoft)
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quiz.choices.forEach { choice ->
                    val isThisSelected = selectedChoice == choice
                    FilterChip(
                        selected = isThisSelected,
                        onClick = {
                            if (!saving && ready) {
                                saving = true
                                val correct = quiz.matchesChoice(choice)
                                persistenceScope.launch {
                                    try {
                                        database.attemptDao().insertAttempt(ExerciseAttemptEntity(
                                            id = java.util.UUID.randomUUID().toString(), lessonId = content.lessonId,
                                            exerciseElementId = element.id, recognizedText = choice, correct = correct,
                                            matchedAcceptedAnswer = if (correct) quiz.answer else null,
                                        ))
                                        selectedChoice = choice
                                        isCorrect = correct
                                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                    catch (e: Exception) {
                                        Toast.makeText(context, "Could not save quiz answer. Try again.", Toast.LENGTH_SHORT).show()
                                    } finally { saving = false }
                                }
                            }
                        },
                        enabled = ready && !saving,
                        label = { Text(choice, color = if (isThisSelected) FantasyTheme.colors.wine else FantasyTheme.colors.ink) },
                        shape = FantasyTheme.shapes.control,
                        modifier = Modifier.heightIn(min = FantasyTheme.dimensions.target),
                    )
                }
            }
            isCorrect?.let { correct ->
                Spacer(Modifier.height(6.dp))
                Text(
                    if (correct) "Correct. ${quiz.answerRaw}" else "Not yet. Try another choice.",
                    style = FantasyTheme.typography.labelMedium,
                    color = if (correct) FantasyTheme.colors.success else FantasyTheme.colors.wine,
                )
            }
        }
    }
}

@Composable
private fun CanvasStatusOverlay(
    book: Notebook,
    currentLessonId: String,
    currentLessonTitle: String,
    level: String,
    allLessons: List<GrammarEntry>,
    categories: List<String>,
    selectedCategory: String,
    showLessonPicker: Boolean,
    onToggleLessonPicker: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectLesson: (String) -> Unit,
    apiKey: String,
    modelName: String,
    syncState: SyncState,
    useGemini: Boolean,
    onOpenKeyDialog: () -> Unit,
    onRegenerate: () -> Unit,
    onBackToLibrary: () -> Unit,
    onJumpToQuiz: (() -> Unit)?,
) {
    val syncLabel = when (syncState) {
        SyncState.LOADING -> "Loading layout"
        SyncState.SAVING -> "Saving layout"
        SyncState.SAVED -> "Layout saved"
        SyncState.OFFLINE -> "Offline fallback"
        SyncState.GENERATING -> "Generating exercises"
    }
    var menu by remember { mutableStateOf(false) }
    Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackToLibrary) { GlyphIcon(Glyph.Back, "Library") }
                Row(Modifier.weight(1f).clickable(onClick = onToggleLessonPicker).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("$level   /   $currentLessonTitle", fontSize = 19.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    GlyphIcon(Glyph.Down, "Lessons")
                }
                if (syncState != SyncState.SAVED) Text(syncLabel, style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = book::undoNote, enabled = book.undo.isNotEmpty()) {
                    GlyphIcon(Glyph.Undo, "Undo note", if (book.undo.isEmpty()) Color.LightGray else FantasyTheme.colors.ink)
                }
                IconButton(onClick = book::redoNote, enabled = book.redo.isNotEmpty()) {
                    GlyphIcon(Glyph.Redo, "Redo note", if (book.redo.isEmpty()) Color.LightGray else FantasyTheme.colors.ink)
                }
                Box {
                    IconButton(onClick = { menu = true }) { GlyphIcon(Glyph.More, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (onJumpToQuiz != null) DropdownMenuItem(
                            text = { Text("Jump to quiz") },
                            onClick = { menu = false; onJumpToQuiz() },
                        )
                        if (level == "N5") DropdownMenuItem(text = { Text(if (useGemini) "Generate 10 with Gemini" else "Generate 10 offline") }, enabled = syncState == SyncState.SAVED || syncState == SyncState.OFFLINE,
                            onClick = { menu = false; onRegenerate() })
                        DropdownMenuItem(text = { Text(if (apiKey.isBlank()) "AI settings" else modelName) },
                            onClick = { menu = false; onOpenKeyDialog() })
                    }
                }
            }
            if (showLessonPicker && allLessons.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Categories", style = FantasyTheme.typography.labelMedium, color = FantasyTheme.colors.wine)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { onSelectCategory(category) },
                            label = { Text(category) },
                            shape = FantasyTheme.shapes.control,
                            modifier = Modifier.height(FantasyTheme.dimensions.target),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val filtered = if (selectedCategory == "All") allLessons else allLessons.filter { it.category == selectedCategory }
                Text("Canonical lessons", style = FantasyTheme.typography.labelMedium, color = FantasyTheme.colors.wine)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered) { entry ->
                        FilterChip(
                            selected = entry.id == currentLessonId,
                            onClick = { onSelectLesson(entry.id) },
                            label = { Text("${entry.level} · ${entry.title}") },
                            shape = FantasyTheme.shapes.control,
                            modifier = Modifier.height(FantasyTheme.dimensions.target),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApiKeyDialog(
    currentKey: String,
    currentModel: String,
    onDismiss: () -> Unit,
    onSave: (key: String, model: String) -> Unit,
    onClear: () -> Unit,
) {
    var inputKey by remember { mutableStateOf(currentKey) }
    var inputModel by remember { mutableStateOf(currentModel) }
    val commonModels = listOf("gemini-3.5-flash", "gemini-3.8-flash", "gemini-flash-latest")
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = FantasyTheme.shapes.control,
        containerColor = FantasyTheme.colors.parchmentLight,
        titleContentColor = FantasyTheme.colors.ink,
        textContentColor = FantasyTheme.colors.ink,
        title = { Text("AI generation settings", style = FantasyTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "The API key and model name are stored locally on this tablet. Generation is optional.",
                    style = FantasyTheme.typography.bodyMedium,
                )
                Text(
                    if (inputKey.isNotBlank()) "Status: configured ($inputModel)" else "Status: local evaluator only",
                    style = FantasyTheme.typography.labelMedium,
                    color = if (inputKey.isNotBlank()) FantasyTheme.colors.success else FantasyTheme.colors.inkSoft,
                )
                OutlinedTextField(
                    value = inputKey,
                    onValueChange = { inputKey = it },
                    label = { Text("Gemini API key") },
                    placeholder = { Text("Optional") },
                    shape = FantasyTheme.shapes.control,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Model", style = FantasyTheme.typography.labelMedium, color = FantasyTheme.colors.wine)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(commonModels) { model ->
                        FilterChip(
                            selected = inputModel == model,
                            onClick = { inputModel = model },
                            label = { Text(model.removePrefix("gemini-")) },
                            shape = FantasyTheme.shapes.control,
                            modifier = Modifier.height(FantasyTheme.dimensions.target),
                        )
                    }
                }
                OutlinedTextField(
                    value = inputModel,
                    onValueChange = { inputModel = it },
                    label = { Text("Custom model ID") },
                    singleLine = true,
                    shape = FantasyTheme.shapes.control,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(inputKey.trim(), inputModel.trim()) },
                shape = FantasyTheme.shapes.control,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentKey.isNotBlank()) {
                    TextButton(onClick = onClear) { Text("Clear key") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}
