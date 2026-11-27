package com.gamecollection.games.numpuzzle

import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecollection.ui.DeepBlueEnd
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassWhite
import com.gamecollection.ui.GlassConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun NumPuzzleScreen(onBack: () -> Unit) {
    val engine = remember { NumPuzzleEngine() }
    var state by remember { mutableStateOf(engine.newPuzzle(4)) }
    var hintRequest by remember { mutableStateOf<NumPuzzleState?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var pendingSize by remember { mutableStateOf<Int?>(null) }

    fun startPuzzle(size: Int) {
        hintRequest = null
        state = engine.newPuzzle(size)
    }

    LaunchedEffect(state.isSolved, state.startTime) {
        if (!state.isSolved && state.startTime > 0) {
            while (true) {
                delay(1000)
                state = state.copy(currentTime = SystemClock.elapsedRealtime())
            }
        }
    }

    if (showResetDialog) {
        GlassConfirmDialog(
            title = "重新开始",
            message = "确定要重置当前进度并重新洗牌吗？",
            onConfirm = { startPuzzle(state.size) },
            onDismiss = { showResetDialog = false }
        )
    }

    pendingSize?.let { size ->
        GlassConfirmDialog(
            title = "切换难度",
            message = "确定要切换到 ${size}×$size 吗？当前进度将丢失。",
            onConfirm = { startPuzzle(size); pendingSize = null },
            onDismiss = { pendingSize = null }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(DeepBlueStart, DeepBlueEnd, Color.Black)
                )
            )
    ) {
        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(x = (-100).dp, y = 200.dp)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0x1A00FFFF), Color.Transparent)
                    ),
                    CircleShape
                )
                .blur(80.dp)
        )

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            NumPuzzleHeader(
                onBack = onBack,
                onReset = { showResetDialog = true },
                onHint = {
                    if (hintRequest == null && !state.isSolved) hintRequest = state
                },
                isHintEnabled = !state.isSolved && hintRequest == null
            )

            LaunchedEffect(hintRequest) {
                val request = hintRequest ?: return@LaunchedEffect
                val plan = if (request.searched && request.solution.isNotEmpty()) request.solution else {
                    withContext(Dispatchers.Default) {
                        val context = coroutineContext
                        engine.findPlan(request.board, request.size, request.solution) { context.ensureActive() }
                    }
                }
                if (state.board === request.board) {
                    state = state.copy(hintIndex = plan.firstOrNull(),
                        solution = if (state.size == 3) emptyList() else plan,
                        searched = state.size != 3)
                }
                hintRequest = null
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NumPuzzleStatusCard(state)
                
                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(GlassWhite)
                        .padding(12.dp)
                ) {
                    val size = state.size
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (r in 0 until size) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (c in 0 until size) {
                                    val index = r * size + c
                                    val value = state.board[index]
                                    val isHint = state.hintIndex == index
                                    
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    ) {
                                        if (value != 0) {
                                            NumberTile(
                                                value = value,
                                                isHint = isHint,
                                                onClick = {
                                                    if (!state.isSolved) {
                                                        val newBoard = engine.move(state.board, index, size)
                                                        if (newBoard != null) {
                                                            hintRequest = null
                                                            val solved = engine.isComplete(newBoard)
                                                            val now = SystemClock.elapsedRealtime()
                                                            val startTime = if (state.moves == 0) now else state.startTime
                                                            val followedPlan = state.solution.firstOrNull() == index
                                                            val plan = when {
                                                                size == 3 || solved -> emptyList()
                                                                followedPlan -> state.solution.drop(1)
                                                                else -> listOf(state.board.indexOf(0)) + state.solution
                                                            }
                                                            state = state.copy(
                                                                board = newBoard,
                                                                moves = state.moves + 1,
                                                                isSolved = solved,
                                                                startTime = startTime,
                                                                currentTime = now,
                                                                solution = plan,
                                                                searched = followedPlan && state.searched,
                                                                hintIndex = null
                                                            )
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                ControlPanel(
                    size = state.size,
                    onSizeChange = { newSize ->
                        if (newSize != state.size) {
                            if (state.moves > 0 && !state.isSolved) pendingSize = newSize
                            else startPuzzle(newSize)
                        }
                    }
                )
            }
            
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun NumberTile(value: Int, isHint: Boolean, onClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "hint")
    val hintAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hintAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .then(
                if (isHint) Modifier.border(2.dp, Color.Cyan.copy(alpha = hintAlpha), RoundedCornerShape(12.dp))
                else Modifier
            )
            .clickable { onClick() }
            .padding(1.dp)
            .background(
                brush = Brush.linearGradient(
                    listOf(
                        if (isHint) Color.Cyan.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.2f),
                        Color.Transparent
                    )
                ),
                shape = RoundedCornerShape(12.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = value.toString(),
            color = if (isHint) Color.Cyan else Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun NumPuzzleHeader(onBack: () -> Unit, onReset: () -> Unit, onHint: () -> Unit, isHintEnabled: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.4f))
    ) {
        // 强制占据 50dp 的空间作为状态栏避让（物理隔离）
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
                onClick = onBack,
                modifier = Modifier.background(GlassWhite, CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
            }

            Text("数字华容道", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            Row {
                IconButton(
                    onClick = onHint,
                    enabled = isHintEnabled,
                    modifier = Modifier.background(if (isHintEnabled) GlassWhite else Color.Transparent, CircleShape)
                ) {
                    Icon(Icons.Default.Info, null, tint = if (isHintEnabled) Color.Cyan else Color.White.copy(alpha = 0.2f))
                }
                
                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = onReset,
                    modifier = Modifier.background(GlassWhite, CircleShape)
                ) {
                    Icon(Icons.Default.Refresh, null, tint = Color.White)
                }
            }
        }
        
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
    }
}

@Composable
fun NumPuzzleStatusCard(state: NumPuzzleState) {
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
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("步数", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                Text("${state.moves}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            
            Box(modifier = Modifier.size(1.dp, 30.dp).background(Color.White.copy(alpha = 0.1f)))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("用时", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                val timeSec = if (state.startTime == 0L) 0 else (state.currentTime - state.startTime) / 1000
                Text("${timeSec}s", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }

            if (state.isSolved) {
                Box(modifier = Modifier.size(1.dp, 30.dp).background(Color.White.copy(alpha = 0.1f)))
                Text("已完成!", color = Color(0xFFFFD700), fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun ControlPanel(size: Int, onSizeChange: (Int) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(GlassWhite)
            .padding(16.dp)
    ) {
        Text("关卡难度", color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            listOf(3, 4, 5).forEach { s ->
                val selected = size == s
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSizeChange(s) },
                    color = if (selected) Color.White.copy(alpha = 0.2f) else GlassWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        0.5.dp,
                        if (selected) Color.Cyan else Color.White.copy(alpha = 0.1f)
                    )
                ) {
                    Text(
                        "${s}x${s}",
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = if (selected) Color.Cyan else Color.White,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
