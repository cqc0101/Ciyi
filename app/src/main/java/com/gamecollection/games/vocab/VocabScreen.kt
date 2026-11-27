package com.gamecollection.games.vocab

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.invisibleToUser
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Offset
import com.cqc.ui.theme.CiyiColors
import com.gamecollection.ui.GameType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

private const val MAX_IMPORT_CHARS = 4 * 1024 * 1024
private const val CLOUD_REFRESH_INTERVAL = 60_000L
private const val CLOUD_CATEGORY = "FIREBASE"

internal suspend fun readVocabText(context: Context, uri: Uri, limit: Int): String =
    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
        val buffer = CharArray(8192)
        val text = StringBuilder()
        while (true) {
            coroutineContext.ensureActive()
            val count = reader.read(buffer)
            if (count == -1) break
            require(text.length + count <= limit)
            text.append(buffer, 0, count)
        }
        text.toString()
    } ?: throw MizuSyncException("无法读取选中的文件。")

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun VocabScreen(sync: MizuVocabSync, onGameSelected: (GameType) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val manager = remember { VocabManager() }
    var state by remember { mutableStateOf(VocabState()) }
    var isListView by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var showSync by remember { mutableStateOf(false) }
    var selectedCloudBook by remember { mutableStateOf<String?>(null) }
    var pendingWords by remember { mutableStateOf<List<Word>>(emptyList()) }
    var importedForLookup by remember { mutableStateOf<List<Word>>(emptyList()) }
    var fileLoading by remember { mutableStateOf(false) }
    var fileError by remember { mutableStateOf<String?>(null) }

    var bank by remember { mutableStateOf<QuizBank?>(null) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var advanceJob by remember { mutableStateOf<Job?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load(category: String, uri: Uri? = null, cloudWords: List<Word>? = null) {
        if (category != CLOUD_CATEGORY) selectedCloudBook = null
        loadJob?.cancel()
        advanceJob?.cancel()
        isLoading = true
        fileLoading = uri != null
        if (uri != null) {
            pendingWords = emptyList()
            fileError = null
        }
        error = null
        loadJob = scope.launch {
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val words = when {
                        cloudWords != null -> cloudWords
                        uri == null -> manager.loadWordsFromAssets(context, category)
                        else -> {
                            val resolver = context.contentResolver
                            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                                if (it.moveToFirst()) it.getString(0) else null
                            }
                            manager.parseImportedContent(readVocabText(context, uri, MAX_IMPORT_CHARS), name, resolver.getType(uri))
                        }
                    }
                    if (uri != null) require(words.isNotEmpty())
                    manager.prepareQuiz(words)
                }
                if (uri != null) {
                    pendingWords = prepared.words
                    importedForLookup = prepared.words
                }
                bank = prepared
                state = manager.generateQuiz(prepared).copy(category = category, score = state.score)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = when {
                    category == CLOUD_CATEGORY -> "无法打开云端词本。"
                    uri != null -> "无法导入词库，请检查文件格式和大小。"
                    else -> "读取词库失败。"
                }
                if (uri != null) fileError = error
                val currentBank = bank
                if (state.isAnswered && currentBank != null) {
                    state = manager.generateQuiz(currentBank, state.currentQuizWord)
                        .copy(category = state.category, score = state.score)
                }
            } finally {
                if (coroutineContext[Job]?.isCancelled != true) {
                    isLoading = false
                    fileLoading = false
                }
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) load("CUSTOM", uri)
    }
    val cloudLibrary = sync.library
    val activeBook = cloudLibrary?.books?.firstOrNull { it.id == selectedCloudBook }
    val cloudInUse = showSync || selectedCloudBook != null
    LaunchedEffect(Unit) { load("CET4") }
    LaunchedEffect(sync) { sync.restoreOrRefresh() }
    LaunchedEffect(lifecycle, sync, cloudInUse) {
        if (cloudInUse) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (sync.session != null) sync.refresh(announce = false)
                delay(CLOUD_REFRESH_INTERVAL)
            }
        }
    }
    LaunchedEffect(cloudLibrary, selectedCloudBook) {
        if (selectedCloudBook != null) {
            if (activeBook == null) {
                load("CET4")
            } else if (state.category != CLOUD_CATEGORY || state.words != activeBook.words) {
                load(CLOUD_CATEGORY, cloudWords = activeBook.words)
            }
        }
    }

    if (showSync) {
        MizuSyncDialog(
            sync = sync,
            selectedBookId = selectedCloudBook,
            pendingWords = pendingWords.size,
            fileLoading = fileLoading,
            fileError = fileError,
            onSignIn = { config, email, password, keep ->
                scope.launch { sync.signIn(config, email, password, keep) }
            },
            onRefresh = { scope.launch { sync.refresh() } },
            onSignOut = {
                scope.launch {
                    if (sync.signOut() && state.category == CLOUD_CATEGORY) load("CET4")
                }
            },
            onOpenBook = { book ->
                selectedCloudBook = book.id
                showSync = false
            },
            onImportFile = { launcher.launch("*/*") },
            onMerge = { book ->
                val batch = pendingWords
                scope.launch {
                    if (sync.import(book.id, batch) && pendingWords === batch) pendingWords = emptyList()
                }
            },
            onDismiss = { showSync = false }
        )
    }



    var menu by remember { mutableStateOf(WordbookMenu.BOOKS) }
    var menuOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var allBooks by remember { mutableStateOf(false) }
    var builtInWords by remember { mutableStateOf<List<Word>?>(null) }
    var lookupFailure by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var toolbarVisible by remember { mutableStateOf(true) }
    var toolbarHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollReaction = remember(density) { WordbookScrollReaction(with(density) { 23.dp.toPx() }, with(density) { 15.dp.toPx() }) }
    val scroll = remember(scrollReaction) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    scrollReaction.move(consumed.y, toolbarVisible)?.let { toolbarVisible = it }
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
            .collect { atStart -> if (atStart) toolbarVisible = true }
    }
    LaunchedEffect(state.category, selectedCloudBook, searchOpen, query, allBooks, isListView) {
        listState.scrollToItem(0)
        toolbarVisible = true
    }
    LaunchedEffect(searchOpen, allBooks) {
        if (!searchOpen || !allBooks || builtInWords != null) return@LaunchedEffect
        lookupFailure = false
        try {
            builtInWords = withContext(Dispatchers.IO) {
                listOf("CET4", "CET6", "KAOYAN").flatMap { manager.loadWordsFromAssets(context, it) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            lookupFailure = true
        }
    }
    val terms = query.trim()
    val filter = searchOpen && terms.isNotEmpty()
    val baseWords = if (allBooks && builtInWords != null) {
        // Active and personal definitions keep priority where the same word appears in several books.
        remember(state.words, cloudLibrary, importedForLookup, builtInWords) {
            state.words + cloudLibrary?.books.orEmpty().flatMap { it.words } + importedForLookup + builtInWords.orEmpty()
        }
    } else state.words
    var matches by remember(terms, baseWords, allBooks) { mutableStateOf<List<Word>?>(null) }
    LaunchedEffect(terms, baseWords, allBooks, filter) {
        if (!filter) return@LaunchedEffect
        delay(75)
        matches = withContext(Dispatchers.Default) { searchWordbook(baseWords, terms, allBooks) }
    }
    val shown = if (filter) matches.orEmpty() else state.words
    val builtInBooks = remember { listOf("CET4" to "四级", "CET6" to "六级", "KAOYAN" to "考研") }
    val books = builtInBooks + (if (importedForLookup.isNotEmpty()) listOf("CUSTOM" to "本机导入") else emptyList()) +
        cloudLibrary?.books.orEmpty().map { it.id to it.name }
    val selectedBook = selectedCloudBook ?: state.category
    val bookName = books.firstOrNull { it.first == selectedBook }?.second ?: "四级"
    val colors = CiyiColors
    val blurRadius by animateDpAsState(if (menuOpen) 7.dp else 0.dp,
        tween(220, easing = FastOutSlowInEasing), label = "menu backdrop")

    fun hideKeyboard() {
        focus.clearFocus()
        keyboard?.hide()
    }

    fun closeSearch() {
        hideKeyboard()
        searchOpen = false
        query = ""
    }

    BackHandler(searchOpen && !menuOpen, onBack = ::closeSearch)
    val canvas = Brush.verticalGradient(0f to colors.wash, 0.16f to colors.wash, 1f to colors.page)
    Box(Modifier.fillMaxSize().background(canvas).windowInsetsPadding(WindowInsets.safeDrawing)) {
        @Suppress("DEPRECATION")
        val home = if (menuOpen) Modifier.clearAndSetSemantics { invisibleToUser() } else Modifier
        Column(home.fillMaxSize().blur(blurRadius)) {
            WordbookTopBar(
                onSearch = { if (searchOpen) closeSearch() else { searchOpen = true; isListView = true } },
                onGames = {
                    hideKeyboard()
                    menu = WordbookMenu.GAMES
                    menuOpen = true
                },
                onSettings = { hideKeyboard(); onSettings() }
            )
            AnimatedVisibility(searchOpen, enter = fadeIn(tween(150)) + expandVertically(spring(0.91f, 430f)),
                exit = fadeOut(tween(100)) + shrinkVertically(tween(200))) {
                Column(Modifier.fillMaxWidth().padding(start = 17.dp, end = 17.dp, top = 2.dp, bottom = 6.dp)) {
                    LookupBar(query, allBooks, { query = it.take(120) }, { allBooks = it }, ::closeSearch)
                    val hint = when {
                        lookupFailure && allBooks -> "内置词库暂不可用，仍可查当前词本。"
                        allBooks && builtInWords == null -> "正在读取词库…"
                        filter && matches != null -> "找到 " + shown.size + " 条"
                        else -> null
                    }
                    hint?.let { Text(it, color = colors.quiet, modifier = Modifier.padding(start = 8.dp, top = 8.dp),
                        style = MaterialTheme.typography.labelSmall) }
                }
            }
            val toolbarInset = if (toolbarHeight == 0) 98.dp else with(density) { toolbarHeight.toDp() } + 10.dp
            val inset = if (searchOpen) 10.dp else toolbarInset
            val toolbarOn = !searchOpen && (toolbarVisible || !isListView)
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                val message = error ?: sync.error.takeIf { selectedCloudBook != null && !showSync }
                if (isListView) {
                    if (shown.isNotEmpty()) {
                        WordRows(shown, listState, inset, Modifier.fillMaxSize().nestedScroll(scroll), showSource = filter && allBooks)
                    } else {
                        val empty = when {
                            filter && matches == null -> null
                            filter -> "没有找到匹配的词条"
                            isLoading -> null
                            else -> "当前词本为空"
                        }
                        empty?.let { Text(it, Modifier.padding(start = 30.dp, top = inset + 15.dp), color = colors.quiet) }
                    }
                } else {
                    val question = state
                    QuizSection(question, inset, answer@{ option ->
                        if (isLoading || state !== question || question.isAnswered || option !in question.options) return@answer
                        val currentBank = bank ?: return@answer
                        val correct = option == question.currentQuizWord?.definition
                        val answered = question.copy(isAnswered = true, selectedOption = option, isCorrect = correct,
                            score = if (correct) question.score + 10 else question.score)
                        state = answered
                        advanceJob = scope.launch {
                            delay(650)
                            if (bank === currentBank && state === answered) {
                                state = manager.generateQuiz(currentBank, answered.currentQuizWord)
                                    .copy(score = answered.score, category = answered.category)
                            }
                        }
                    })
                }
                val topFade = Brush.verticalGradient(listOf(colors.wash, colors.wash.copy(alpha = 0.70f),
                    colors.wash.copy(alpha = 0f)))
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(22.dp).background(topFade))
                if (isListView) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp)
                        .background(Brush.verticalGradient(listOf(colors.page.copy(alpha = 0f), colors.page))))
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = toolbarOn,
                    modifier = Modifier.align(Alignment.TopCenter),
                    enter = slideInVertically(spring(dampingRatio = 0.84f, stiffness = 420f)) { -it / 2 } + fadeIn(tween(190)),
                    exit = slideOutVertically(tween(210, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(150))
                ) {
                    Column(Modifier.fillMaxWidth().padding(start = 17.dp, end = 17.dp, top = 2.dp)
                        .onSizeChanged { toolbarHeight = it.height }) {
                        BookToolbar(
                            bookName, !isListView,
                            if (sync.busy) "正在同步…" else if (isListView) state.words.size.toString() + " 词" else "得分 " + state.score,
                            onBooks = { menu = WordbookMenu.BOOKS; menuOpen = true },
                            onPractice = { practice -> isListView = !practice },
                            onImport = { launcher.launch("*/*") },
                            onSync = { showSync = true }
                        )
                        if (message != null) Text(message, color = colors.danger, modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (isLoading) {
                    LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp))
                }
            }
        }
        WordbookOverlay(menu, menuOpen, books, selectedBook,
            onDismiss = { menuOpen = false },
            onBook = { id ->
                menuOpen = false
                when {
                    id == "CUSTOM" -> load("CUSTOM", cloudWords = importedForLookup)
                    builtInBooks.any { it.first == id } -> load(id)
                    else -> selectedCloudBook = id
                }
            },
            onGame = { menuOpen = false; onGameSelected(it) })
    }
}


@Composable
private fun QuizSection(question: VocabState, inset: androidx.compose.ui.unit.Dp, onAnswer: (String) -> Unit) {
    val p = CiyiColors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 17.dp, end = 17.dp, top = inset, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val word = question.currentQuizWord
        if (word == null) {
            Text(if (question.words.isEmpty()) "当前词本为空" else "词本需要至少四种不同的释义才能练习", color = p.quiet)
            return
        }
        Surface(color = p.card, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, p.line)) {
            Text(word.word, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 26.dp),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Medium)
        }
        question.options.forEach { option ->
            val right = question.isAnswered && option == word.definition
            val wrong = !right && question.isAnswered && option == question.selectedOption
            val accent = if (wrong) p.danger else p.accent
            Surface(shape = RoundedCornerShape(14.dp), color = if (right || wrong) p.subtle else p.card,
                border = BorderStroke(1.dp, if (right || wrong) accent else p.line), modifier = Modifier.fillMaxWidth()
            ) {
                Box(Modifier.fillMaxWidth().softPress(enabled = !question.isAnswered) { onAnswer(option) }) {
                    Text(when { right -> "✓  " + option; wrong -> "×  " + option; else -> option },
                        Modifier.padding(14.dp), color = if (right || wrong) accent else p.ink)
                }
            }
        }
    }
}

