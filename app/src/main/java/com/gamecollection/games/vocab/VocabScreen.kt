package com.gamecollection.games.vocab

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    val manager = remember { VocabManager() }
    var state by remember { mutableStateOf(VocabState()) }
    val scope = rememberCoroutineScope()

    // Initialize with CET4
    LaunchedEffect(Unit) {
        state = manager.generateQuiz(manager.getBuiltInCET4())
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepBlueStart, DeepBlueEnd, Color.Black)))
    ) {
        // Background Decorative Circles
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
                onBack = onBack,
                onCategoryChange = { cat ->
                    val words = if (cat == "CET4") manager.getBuiltInCET4() else manager.getBuiltInCET6()
                    state = manager.generateQuiz(words).copy(category = cat, score = state.score)
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(20.dp))
                
                // Score and Progress
                ScoreCard(score = state.score)
                
                Spacer(modifier = Modifier.height(30.dp))

                // Question Card
                QuizCard(word = state.currentQuizWord)

                Spacer(modifier = Modifier.height(40.dp))

                // Options
                state.options.forEach { option ->
                    val isCorrect = option == state.currentQuizWord?.definition
                    val isSelected = state.selectedOption == option
                    
                    OptionButton(
                        text = option,
                        isAnswered = state.isAnswered,
                        isSelected = isSelected,
                        isCorrect = isCorrect,
                        onClick = {
                            if (!state.isAnswered) {
                                val correct = option == state.currentQuizWord?.definition
                                state = state.copy(
                                    isAnswered = true,
                                    selectedOption = option,
                                    isCorrect = correct,
                                    score = if (correct) state.score + 10 else state.score
                                )
                                
                                scope.launch {
                                    delay(1200)
                                    val nextWords = if (state.category == "CET4") manager.getBuiltInCET4() else manager.getBuiltInCET6()
                                    state = manager.generateQuiz(nextWords).copy(
                                        score = state.score,
                                        category = state.category
                                    )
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
fun VocabHeader(
    category: String,
    onBack: () -> Unit,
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
                listOf("CET4", "CET6").forEach { cat ->
                    val isSelected = category == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) Color.White.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { onCategoryChange(cat) }
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = cat,
                            color = if (isSelected) Color.Cyan else Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            
            Box(modifier = Modifier.size(48.dp)) // Placeholder for symmetry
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
            .background(
                Brush.linearGradient(listOf(Color.White.copy(0.1f), Color.Transparent)),
                RoundedCornerShape(28.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = word?.word ?: "",
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "请选择正确的中文释义",
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.4f)
            )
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
            .clickable { onClick() },
        color = backgroundColor,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier.padding(20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
