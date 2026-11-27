package com.gamecollection.games.tetris

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecollection.ui.DeepBlueEnd
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassWhite
import com.gamecollection.ui.GlassConfirmDialog
import kotlinx.coroutines.delay
import kotlin.math.max

@Composable
fun TetrisScreen(onBack: () -> Unit) {
    val logic = remember { TetrisLogic() }
    var state by remember { mutableStateOf(logic.startNewGame()) }
    var showResetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.isGameOver, state.isPaused, state.clearingLines, state.level) {
        if (state.clearingLines.isNotEmpty()) {
            delay(500)
            state = logic.finalizeClear(state)
            return@LaunchedEffect
        }

        while (!state.isGameOver && !state.isPaused) {
            val tickDelay = max(100L, 800L - (state.level - 1) * 100L)
            delay(tickDelay)
            state = logic.moveDown(state)
        }
    }

    if (showResetDialog) {
        GlassConfirmDialog(
            title = "重置游戏",
            message = "确定要重新开始吗？",
            onConfirm = { 
                state = logic.startNewGame()
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false }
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
            TetrisHeader(onBack = onBack, onReset = { showResetDialog = true })

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Game Board
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassWhite)
                        .padding(4.dp)
                ) {
                    TetrisBoard(state, logic.ROWS, logic.COLS, logic)
                }

                // Info Panel
                Column(
                    modifier = Modifier.width(100.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    TetrisInfoCard(title = "得分", value = state.score.toString())
                    TetrisInfoCard(title = "等级", value = state.level.toString())
                    TetrisNextPieceCard(state.nextPiece)
                    
                    Spacer(modifier = Modifier.weight(1f))
                    
                    // Pause/Resume
                    IconButton(
                        onClick = { state = state.copy(isPaused = !state.isPaused) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .background(GlassWhite, RoundedCornerShape(16.dp))
                    ) {
                        Icon(
                            if (state.isPaused) Icons.Default.PlayArrow else Icons.Default.Info,
                            null, 
                            tint = Color.White
                        )
                    }
                }
            }

            // Controls
            TetrisControls(
                onLeft = { state = logic.moveLeft(state) },
                onRight = { state = logic.moveRight(state) },
                onRotate = { state = logic.rotate(state) },
                onDown = { state = logic.moveDown(state) }
            )
            
            Spacer(modifier = Modifier.navigationBarsPadding())
        }

        if (state.isGameOver) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable { state = logic.startNewGame() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("游戏结束", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text("最终得分: ${state.score}", color = Color.Cyan, fontSize = 24.sp)
                    Spacer(modifier = Modifier.height(24.dp))
                    Text("点击屏幕重新开始", color = Color.White.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
fun TetrisBoard(state: TetrisState, rows: Int, cols: Int, logic: TetrisLogic) {
    val ghostPiece = remember(state) { logic.getGhostPiece(state) }
    
    Column {
        for (r in 0 until rows) {
            val isClearing = state.clearingLines.contains(r)
            val flashAlpha by animateFloatAsState(
                targetValue = if (isClearing) 0.2f else 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(150, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "flash"
            )

            Row(modifier = Modifier.weight(1f)) {
                for (c in 0 until cols) {
                    val pieceColor = state.grid[r to c]
                    val currentPieceColor = if (state.currentPiece?.blocks?.contains(r to c) == true) {
                        state.currentPiece.type.color
                    } else null
                    
                    val isGhost = ghostPiece?.blocks?.contains(r to c) == true && currentPieceColor == null

                    val cellColor = when {
                        pieceColor != null -> pieceColor
                        currentPieceColor != null -> currentPieceColor
                        isGhost && ghostPiece != null -> ghostPiece.type.color.copy(alpha = 0.2f)
                        else -> Color.White.copy(alpha = 0.05f)
                    }
                    
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(1.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (isClearing) cellColor.copy(alpha = flashAlpha) else cellColor
                            )
                            .then(
                                if (pieceColor != null || currentPieceColor != null) {
                                    Modifier.border(0.5.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
                                } else if (isGhost && ghostPiece != null) {
                                    Modifier.border(0.5.dp, ghostPiece.type.color.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                                } else Modifier
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun TetrisControls(onLeft: () -> Unit, onRight: () -> Unit, onRotate: () -> Unit, onDown: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ControlBtn(Icons.AutoMirrored.Filled.KeyboardArrowLeft, onLeft)
            ControlBtn(Icons.Default.KeyboardArrowDown, onDown)
            ControlBtn(Icons.AutoMirrored.Filled.KeyboardArrowRight, onRight)
        }
        
        Surface(
            modifier = Modifier
                .size(70.dp)
                .clickable { onRotate() },
            color = Color.Cyan.copy(alpha = 0.2f),
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(2.dp, Color.Cyan)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Refresh, null, tint = Color.Cyan, modifier = Modifier.size(32.dp))
            }
        }
    }
}

@Composable
fun ControlBtn(icon: ImageVector, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .size(60.dp)
            .clickable { onClick() },
        color = GlassWhite,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
fun TetrisInfoCard(title: String, value: String) {
    Surface(
        color = GlassWhite,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun TetrisNextPieceCard(type: TetrisPieceType) {
    Surface(
        color = GlassWhite,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("下一块", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    for (r in -1..1) {
                        Row(horizontalArrangement = Arrangement.Center) {
                            for (c in -1..2) {
                                val isBlock = type.shape.contains(r to c)
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .padding(0.5.dp)
                                        .clip(RoundedCornerShape(1.dp))
                                        .background(if (isBlock) type.color else Color.Transparent)
                                        .then(
                                            if (isBlock) Modifier.border(0.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(1.dp))
                                            else Modifier
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TetrisHeader(onBack: () -> Unit, onReset: () -> Unit) {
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
            Text("俄罗斯方块", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onReset, modifier = Modifier.background(GlassWhite, CircleShape)) {
                Icon(Icons.Default.Refresh, null, tint = Color.White)
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
    }
}
