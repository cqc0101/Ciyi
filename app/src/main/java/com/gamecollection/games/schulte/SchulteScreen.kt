package com.gamecollection.games.schulte

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecollection.ui.DeepBlueEnd
import com.cqc.ui.theme.CiyiColors
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassConfirmDialog
import com.gamecollection.ui.GlassWhite
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun SchulteScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val records = remember(context) { context.getSharedPreferences("schulte_records", 0) }
    val logic = remember { SchulteLogic() }
    fun bestTime(size: Int) = records.getLong("best_$size", 0L)
    var state by remember { mutableStateOf(SchulteState(bestTime = bestTime(5))) }

    fun reset() {
        state = SchulteState(size = state.size, bestTime = state.bestTime)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepBlueStart, DeepBlueEnd)))
    ) {
        // Decorative background elements
        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(x = (-100).dp, y = 100.dp)
                .background(Brush.radialGradient(listOf(Color(0x1A6A5ACD), Color.Transparent)), CircleShape)
                .blur(80.dp)
        )

        Column(modifier = Modifier.fillMaxSize()) {
            SchulteHeader(
                onBack = onBack,
                onReset = { reset() },
                isGameRunning = state.gameState == SchulteGameState.RUNNING
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SchulteStatusCard(state, logic)
                
                Spacer(modifier = Modifier.height(10.dp))

                if (state.gameState == SchulteGameState.READY) {
                    SchulteSizeSelector(
                        selectedSize = state.size,
                        onSizeSelected = { state = state.copy(size = it, bestTime = bestTime(it)) }
                    )
                    
                    Spacer(modifier = Modifier.height(20.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(GlassWhite)
                            .clickable { state = logic.startNewGame(state.size, state.bestTime) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "点击开始挑战",
                            color = CiyiColors.ink,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(GlassWhite)
                            .padding(12.dp)
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(state.size),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            userScrollEnabled = false
                        ) {
                            items(state.numbers) { number ->
                                SchulteCell(
                                    number = number,
                                    isDone = number < state.nextNumber,
                                    onClick = {
                                        val next = logic.handleNumberClick(state, number)
                                        if (next.bestTime != state.bestTime) {
                                            records.edit().putLong("best_${next.size}", next.bestTime).apply()
                                        }
                                        state = next
                                    }
                                )
                            }
                        }
                    }
                }

                if (state.gameState == SchulteGameState.FINISHED) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { reset() },
                        colors = ButtonDefaults.buttonColors(containerColor = CiyiColors.accent.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("再来一局", color = CiyiColors.ink)
                    }
                }
            }
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun SchulteSizeSelector(selectedSize: Int, onSizeSelected: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassWhite)
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        listOf(3, 4, 5, 6).forEach { size ->
            val isSelected = size == selectedSize
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) CiyiColors.accent.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSizeSelected(size) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${size}x${size}",
                    color = if (isSelected) CiyiColors.accent else CiyiColors.ink,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun SchulteCell(
    number: Int,
    isDone: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clickable { onClick() },
        color = when {
            isDone -> CiyiColors.line
            else -> GlassWhite
        },
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = number.toString(),
                color = if (isDone) CiyiColors.ink.copy(alpha = 0.3f) else CiyiColors.ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SchulteHeader(onBack: () -> Unit, onReset: () -> Unit, isGameRunning: Boolean) {
    var showBackConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    if (showBackConfirm) {
        GlassConfirmDialog(
            title = "退出游戏",
            message = "挑战正在进行中，确定要退出吗？",
            onConfirm = { onBack() },
            onDismiss = { showBackConfirm = false }
        )
    }

    if (showResetConfirm) {
        GlassConfirmDialog(
            title = "重新开始",
            message = "确定要重置当前挑战吗？",
            onConfirm = {
                onReset()
                showResetConfirm = false
            },
            onDismiss = { showResetConfirm = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CiyiColors.surface)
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
            IconButton(
                onClick = { if (isGameRunning) showBackConfirm = true else onBack() },
                modifier = Modifier.background(GlassWhite, CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = CiyiColors.ink)
            }
            Text("舒尔特方块", color = CiyiColors.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            IconButton(
                onClick = { if (isGameRunning) showResetConfirm = true else onReset() },
                modifier = Modifier.background(GlassWhite, CircleShape)
            ) {
                Icon(Icons.Default.Refresh, null, tint = CiyiColors.ink)
            }
        }
        HorizontalDivider(color = CiyiColors.ink.copy(alpha = 0.1f))
    }
}

@Composable
fun SchulteStatusCard(state: SchulteState, logic: SchulteLogic) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GlassWhite)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "当前数字",
                    color = CiyiColors.quiet,
                    fontSize = 12.sp
                )
                Text(
                    text = if (state.gameState == SchulteGameState.FINISHED) "完成！" else state.nextNumber.toString(),
                    color = CiyiColors.accent,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (state.bestTime > 0) "最高纪录: ${String.format(Locale.getDefault(), "%.2f s", state.bestTime / 1000f)}" else "计时",
                    color = CiyiColors.quiet,
                    fontSize = 12.sp
                )
                SchulteTimer(state, logic)
            }
        }
    }
}


@Composable
private fun SchulteTimer(state: SchulteState, logic: SchulteLogic) {
    var runningTime by remember(state.startTime) { mutableLongStateOf(0L) }
    LaunchedEffect(state.gameState, state.startTime) {
        if (state.gameState == SchulteGameState.RUNNING) {
            while (true) {
                runningTime = logic.elapsed(state)
                delay(16)
            }
        }
    }
    val elapsed = if (state.gameState == SchulteGameState.RUNNING) runningTime else logic.elapsed(state)
    Text(
        text = String.format(Locale.getDefault(), "%.2f s", elapsed / 1000f),
        color = CiyiColors.ink,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace
    )
}
