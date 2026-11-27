package com.gamecollection.games.vocab

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cqc.ui.theme.CiyiColors
import com.gamecollection.R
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
                if (uri != null) pendingWords = prepared.words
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


    val colors = CiyiColors
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.wash, colors.page)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        VocabToolbar(onGameSelected, onSettings)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Surface(color = colors.surface, shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, colors.line)) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        var showBooks by remember { mutableStateOf(false) }
                        val bookName = activeBook?.name ?: when (state.category) {
                            "CET6" -> "六级"
                            "KAOYAN" -> "考研"
                            "CUSTOM" -> "本机导入"
                            else -> "四级"
                        }
                        Box(Modifier.weight(1f)) {
                            TextButton(onClick = { showBooks = true }) {
                                Text(bookName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "切换词库")
                            }
                            DropdownMenu(expanded = showBooks, onDismissRequest = { showBooks = false }) {
                                listOf("CET4" to "四级", "CET6" to "六级", "KAOYAN" to "考研").forEach { (id, name) ->
                                    DropdownMenuItem(text = { Text(name) }, onClick = { showBooks = false; load(id) })
                                }
                                sync.library?.books.orEmpty().forEach { book ->
                                    DropdownMenuItem(text = { Text(book.name) }, onClick = {
                                        showBooks = false
                                        selectedCloudBook = book.id
                                    })
                                }
                            }
                        }
                        IconButton(onClick = { launcher.launch("*/*") }) {
                            Icon(Icons.Default.Add, contentDescription = "导入词库")
                        }
                        TextButton(onClick = { showSync = true }) { Text("云同步") }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = isListView, onClick = { isListView = true }, label = { Text("词条") })
                        Spacer(Modifier.width(8.dp))
                        FilterChip(selected = !isListView, onClick = { isListView = false }, label = { Text("练习") })
                        Spacer(Modifier.weight(1f))
                        Text(if (sync.busy) "正在同步…" else if (isListView) "共 " + state.words.size + " 词" else "得分 " + state.score,
                            color = colors.quiet, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
            val message = error ?: sync.error.takeIf { selectedCloudBook != null && !showSync }
            message?.let { Text(it, color = colors.danger, modifier = Modifier.padding(vertical = 8.dp)) }
        }
        if (isListView) {
            WordListSection(state.words)
        } else {
            val question = state
            QuizSection(question, answer@{ option ->
                if (isLoading || state !== question || question.isAnswered || option !in question.options) return@answer
                val currentBank = bank ?: return@answer
                val correct = option == question.currentQuizWord?.definition
                val answered = question.copy(
                    isAnswered = true, selectedOption = option, isCorrect = correct,
                    score = if (correct) question.score + 10 else question.score
                )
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
    }
}

@Composable
private fun VocabToolbar(onGameSelected: (GameType) -> Unit, onSettings: () -> Unit) {
    val gameIconColor = CiyiColors.accent
    var gamesOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.mizu_fish), contentDescription = null, modifier = Modifier.size(34.dp))
        Spacer(Modifier.width(10.dp))
        Text("单词本", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Box {
            IconButton(onClick = { gamesOpen = true }) {
                androidx.compose.foundation.Canvas(Modifier.size(23.dp).semantics { contentDescription = "游戏" }) {
                    val w = size.width / 2.35f
                    val gap = size.width - w
                    for (row in 0..1) for (col in 0..1) {
                        drawRoundRect(color = gameIconColor, topLeft = Offset(col * gap, row * gap),
                            size = Size(w, w), cornerRadius = CornerRadius(w * 0.27f))
                    }
                }
            }
            DropdownMenu(expanded = gamesOpen, onDismissRequest = { gamesOpen = false }) {
                GameType.entries.filter { it != GameType.VOCAB }.forEach { game ->
                    DropdownMenuItem(text = { Text(game.title) }, onClick = { gamesOpen = false; onGameSelected(game) })
                }
            }
        }
        IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "设置") }
    }
}

@Composable
private fun WordListSection(words: List<Word>) {
    val p = CiyiColors
    if (words.isEmpty()) {
        Text("当前词本为空", color = p.quiet, modifier = Modifier.padding(24.dp))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(words) { word ->
            Surface(shape = RoundedCornerShape(14.dp), color = p.card, border = BorderStroke(1.dp, p.line)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(word.word, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    if (word.definition.isNotBlank()) Text(word.definition, color = p.quiet, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun QuizSection(question: VocabState, onAnswer: (String) -> Unit) {
    val p = CiyiColors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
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
            Surface(
                onClick = { onAnswer(option) }, enabled = !question.isAnswered,
                shape = RoundedCornerShape(14.dp), color = if (right || wrong) p.subtle else p.card,
                border = BorderStroke(1.dp, if (right || wrong) accent else p.line), modifier = Modifier.fillMaxWidth()
            ) {
                Text(when { right -> "✓  " + option; wrong -> "×  " + option; else -> option },
                    Modifier.padding(14.dp), color = if (right || wrong) accent else p.ink)
            }
        }
    }
}

