package com.gamecollection.games.vocab

import android.net.Uri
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
import com.gamecollection.ui.DeepBlueEnd
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VocabScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val manager = remember { VocabManager() }
    var state by remember { mutableStateOf(VocabState()) }
    var isListView by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 文件选择器
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    val content = stream.bufferedReader().readText()
                    val newWords = if (it.toString().endsWith(".json")) {
                        manager.parseJsonContent(content, "自定义")
                    } else {
                        manager.parseTxtContent(content, "自定义")
                    }
                    if (newWords.isNotEmpty()) {
                        state = manager.generateQuiz(newWords).copy(
                            category = "CUSTOM",
                            score = state.score
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val words = manager.loadWordsFromAssets(context, "CET4")
        state = manager.generateQuiz(words).copy(category = "CET4")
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
                onCategoryChange = { cat ->
                    scope.launch {
                        val words = manager.loadWordsFromAssets(context, cat)
                        state = manager.generateQuiz(words).copy(category = cat, score = state.score)
                    }
                }
            )

            AnimatedContent(
                targetState = isListView,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f)
            ) { showList ->
                if (showList) {
                    WordListSection(words = state.words)
                } else {
                    QuizSection(
                        state = state,
                        onAnswer = { option ->
                            val correct = option == state.currentQuizWord?.definition
                            state = state.copy(
                                isAnswered = true,
                                selectedOption = option,
                                isCorrect = correct,
                                score = if (correct) state.score + 10 else state.score
                            )
                            scope.launch {
                                delay(1200)
                                state = manager.generateQuiz(state.words).copy(
                                    score = state.score,
                                    category = state.category
                                )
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
        QuizCard(word = state.currentQuizWord)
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
