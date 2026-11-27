package com.gamecollection.games.vocab

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.gamecollection.ui.DeepBlueEnd
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassWhite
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
internal fun VocabScreen(onBack: () -> Unit, sync: MizuVocabSync) {
    val context = LocalContext.current
    val manager = remember { VocabManager() }
    var state by remember { mutableStateOf(VocabState()) }
    var isListView by remember { mutableStateOf(false) }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepBlueStart, DeepBlueEnd, Color.Black)))
    ) {
        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(200.dp, 100.dp)
                .background(Brush.radialGradient(listOf(Color(0x1A6A5ACD), Color.Transparent)), CircleShape)
                .blur(80.dp)
        )

        Column(modifier = Modifier.fillMaxSize()) {
            VocabHeader(
                category = state.category,
                isListView = isListView,
                onBack = { if (isListView) isListView = false else onBack() },
                onToggleView = { isListView = !isListView },
                onImport = { launcher.launch("*/*") },
                onCategoryChange = { load(it) }
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = { showSync = true }) {
                    Text("云同步", color = Color.Cyan)
                }
                val label = when {
                    activeBook != null -> activeBook.name
                    state.category == "CUSTOM" -> "本机导入"
                    else -> null
                }
                label?.let {
                    Text(it, color = Color.White, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                if (sync.busy) Text("正在同步…", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
            if (!showSync && selectedCloudBook != null) {
                sync.error?.let { Text(it, color = Color(0xFFFFAFAF), modifier = Modifier.padding(horizontal = 24.dp)) }
            }
            if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = Color(0xFFFFAFAF), modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }

            AnimatedContent(
                targetState = isListView,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f)
            ) { showList ->
                if (showList) {
                    WordListSection(words = state.words)
                } else {
                    val question = state
                    QuizSection(
                        state = question,
                        onAnswer = answer@{ option ->
                            if (isLoading || state !== question || question.isAnswered || option !in question.options) return@answer
                            val currentBank = bank ?: return@answer
                            val correct = option == state.currentQuizWord?.definition
                            val answered = state.copy(
                                isAnswered = true,
                                selectedOption = option,
                                isCorrect = correct,
                                score = if (correct) state.score + 10 else state.score
                            )
                            state = answered
                            advanceJob = scope.launch {
                                delay(1200)
                                if (bank === currentBank && state === answered) {
                                    state = manager.generateQuiz(currentBank, answered.currentQuizWord)
                                        .copy(score = answered.score, category = answered.category)
                                }
                            }
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun QuizSection(state: VocabState, onAnswer: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        ScoreCard(score = state.score)
        Spacer(modifier = Modifier.height(30.dp))
        if (state.category == CLOUD_CATEGORY && state.words.isEmpty()) {
            Text("云端词本为空", color = Color.White)
        } else if (state.currentQuizWord == null && state.words.isNotEmpty()) {
            Text("词库缺少足够的不同释义，暂时无法生成四选一题目", color = Color.White)
        } else {
            QuizCard(word = state.currentQuizWord)
        }
        Spacer(modifier = Modifier.height(40.dp))
        state.options.forEach { option ->
            OptionButton(
                text = option,
                isAnswered = state.isAnswered,
                isSelected = state.selectedOption == option,
                isCorrect = option == state.currentQuizWord?.definition,
                onClick = { onAnswer(option) }
            )
        }
    }
}

@Composable
fun WordListSection(words: List<Word>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "当前词库共 ${words.size} 个单词",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        items(words) { word ->
            Surface(
                color = GlassWhite,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.1f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(word.word, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(word.definition, color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun VocabHeader(
    category: String,
    isListView: Boolean,
    onBack: () -> Unit,
    onToggleView: () -> Unit,
    onImport: () -> Unit,
    onCategoryChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.4f))
    ) {
        Spacer(Modifier.height(50.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.background(GlassWhite, CircleShape)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
            }
            
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(GlassWhite)
                    .padding(4.dp)
            ) {
                listOf("CET4", "CET6", "KAOYAN").forEach { cat ->
                    val isSelected = category == cat
                    val label = when(cat) {
                        "CET4" -> "四级"
                        "CET6" -> "六级"
                        "KAOYAN" -> "考研"
                        else -> cat
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) Color.White.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { onCategoryChange(cat) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = if (isSelected) Color.Cyan else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row {
                IconButton(onClick = onImport, modifier = Modifier.background(GlassWhite, CircleShape)) {
                    Icon(Icons.Default.Add, contentDescription = "导入", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = onToggleView,
                    modifier = Modifier.background(if (isListView) Color.Cyan.copy(alpha = 0.2f) else GlassWhite, CircleShape)
                ) {
                    Icon(
                        if (isListView) Icons.Default.Menu else Icons.Default.List,
                        contentDescription = "切换视图",
                        tint = if (isListView) Color.Cyan else Color.White
                    )
                }
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
    }
}

@Composable
fun ScoreCard(score: Int) {
    Surface(
        color = GlassWhite,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CheckCircle, null, tint = Color.Cyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("得分: ", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
            Text(score.toString(), color = Color.Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun QuizCard(word: Word?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(GlassWhite)
            .padding(1.dp)
            .background(Brush.linearGradient(listOf(Color.White.copy(0.1f), Color.Transparent)), RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(word?.word ?: "请选择词库", fontSize = 42.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(8.dp))
            Text("请选择正确的中文释义", fontSize = 14.sp, color = Color.White.copy(alpha = 0.4f))
        }
    }
}

@Composable
fun OptionButton(
    text: String,
    isAnswered: Boolean,
    isSelected: Boolean,
    isCorrect: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor = when {
        isAnswered && isCorrect -> Color(0xFF2E7D32).copy(alpha = 0.4f)
        isAnswered && isSelected && !isCorrect -> Color(0xFFC62828).copy(alpha = 0.4f)
        isSelected -> Color.White.copy(alpha = 0.2f)
        else -> GlassWhite
    }
    val borderColor = when {
        isAnswered && isCorrect -> Color.Green.copy(alpha = 0.5f)
        isAnswered && isSelected && !isCorrect -> Color.Red.copy(alpha = 0.5f)
        else -> Color.White.copy(alpha = 0.1f)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clickable { if (!isAnswered) onClick() },
        color = backgroundColor,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Box(modifier = Modifier.padding(20.dp), contentAlignment = Alignment.CenterStart) {
            Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        }
    }
}
