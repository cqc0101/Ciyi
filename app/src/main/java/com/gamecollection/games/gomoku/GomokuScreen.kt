package com.gamecollection.games.gomoku

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecollection.ui.DeepBlueEnd
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassWhite
import com.gamecollection.ui.GlassConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun GomokuScreen(onBack: () -> Unit) {
    var state by remember { mutableStateOf(GomokuState()) }
    var showResetDialog by remember { mutableStateOf(false) }
    val engine = remember { GomokuEngine() }

    fun undoMove() {
        if (state.history.isEmpty()) return

        val actualUndo = (if (state.isVsAI) {
            if (state.currentPlayer == state.aiPiece) 1 else 2
        } else 1).coerceAtMost(state.history.size)

        var currentBoard = state.board
        var currentMoveHistory = state.moveHistory
        var currentHistory = state.history

        repeat(actualUndo) {
            if (currentHistory.isNotEmpty()) {
                currentBoard = currentHistory.last()
                currentHistory = currentHistory.dropLast(1)
                currentMoveHistory = currentMoveHistory.dropLast(1)
            }
        }

        val count = currentBoard.flatten().count { it != Piece.NONE }
        val nextPlayer = if (count % 2 == 0) Piece.BLACK else Piece.WHITE

        state = state.copy(
            board = currentBoard,
            history = currentHistory,
            moveHistory = currentMoveHistory,
            lastMove = currentMoveHistory.lastOrNull(),
            pendingMove = null,
            currentPlayer = nextPlayer,
            winner = null
        )
    }

    fun commitMove(row: Int, col: Int) {
        if (state.winner != null) return
        if (row !in 0..14 || col !in 0..14) return
        if (state.board[row][col] != Piece.NONE) return

        val activePiece = state.currentPlayer

        val newBoard = state.board.mapIndexed { r, rowList ->
            if (r == row) {
                rowList.mapIndexed { c, p ->
                    if (c == col) activePiece else p
                }
            } else rowList
        }

        val isWin = engine.checkWin(newBoard, row, col, activePiece)

        state = state.copy(
            board = newBoard,
            history = state.history + listOf(state.board),
            moveHistory = state.moveHistory + listOf(row to col),
            currentPlayer = if (activePiece == Piece.BLACK) Piece.WHITE else Piece.BLACK,
            winner = if (isWin) activePiece else null,
            lastMove = row to col,
            pendingMove = null
        )
    }

    LaunchedEffect(state.currentPlayer, state.winner, state.isVsAI, state.aiPiece, state.difficulty) {
        if (state.winner == null && state.isVsAI && state.currentPlayer == state.aiPiece) {
            delay(600)
            val move = withContext(Dispatchers.Default) {
                engine.getBestMove(state.board, state.aiPiece, state.difficulty)
            }
            move?.let { commitMove(it.first, it.second) }
        }
    }

    if (showResetDialog) {
        GlassConfirmDialog(
            title = "重新开始",
            message = "确定要清空当前棋盘并重新开始吗？",
            onConfirm = {
                state = GomokuState(
                    isVsAI = state.isVsAI,
                    aiPiece = state.aiPiece,
                    difficulty = state.difficulty
                )
            },
            onDismiss = { showResetDialog = false }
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
                .offset(200.dp, (-50).dp)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0x1A6A5ACD), Color.Transparent)
                    ),
                    CircleShape
                )
                .blur(80.dp)
        )

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            GomokuHeader(
                onBack = onBack,
                onReset = { showResetDialog = true },
                onUndo = { undoMove() },
                canUndo = state.history.isNotEmpty()
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StatusCard(state)
                Spacer(modifier = Modifier.height(10.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(GlassWhite)
                        .padding(8.dp)
                        .background(Color(0xCC1A1A1A), RoundedCornerShape(16.dp))
                ) {
                    val boardWidth = this.maxWidth
                    val stepDp = boardWidth / 15f

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(state.winner, state.currentPlayer, state.isVsAI, state.pendingMove) {
                                if (state.winner != null) return@pointerInput
                                if (state.isVsAI && state.currentPlayer == state.aiPiece) return@pointerInput

                                detectTapGestures { offset ->
                                    val stepPx = size.width / 15f
                                    val c = (offset.x / stepPx).toInt().coerceIn(0, 14)
                                    val r = (offset.y / stepPx).toInt().coerceIn(0, 14)

                                    if (state.board[r][c] == Piece.NONE) {
                                        if (state.pendingMove == r to c) {
                                            commitMove(r, c)
                                        } else {
                                            state = state.copy(pendingMove = r to c)
                                        }
                                    }
                                }
                            }
                    ) {
                        drawGomokuBoard(state, size.width / 15f)
                    }

                    val pending = state.pendingMove
                    if (pending != null) {
                        val (r, c) = pending

                        val canClick =
                            state.winner == null && !(state.isVsAI && state.currentPlayer == state.aiPiece)

                        Box(
                            modifier = Modifier
                                .offset(
                                    x = stepDp * c + stepDp * 0.05f,
                                    y = stepDp * r + stepDp * 0.05f
                                )
                                .size(stepDp * 0.9f)
                                .background(Color.Cyan.copy(alpha = 0.2f), CircleShape)
                                .clickable(enabled = canClick) {
                                    commitMove(r, c)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.Cyan,
                                modifier = Modifier.size(stepDp * 0.6f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                ControlPanel(
                    state = state,
                    onStateChange = { state = it.copy(pendingMove = null) }
                )
            }
            
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGomokuBoard(
    state: GomokuState,
    stepPx: Float
) {
    for (i in 0 until 15) {
        val pos = i * stepPx + stepPx / 2f

        drawLine(
            Color.White.copy(alpha = 0.35f),
            Offset(pos, stepPx / 2f),
            Offset(pos, size.width - stepPx / 2f)
        )

        drawLine(
            Color.White.copy(alpha = 0.35f),
            Offset(stepPx / 2f, pos),
            Offset(size.width - stepPx / 2f, pos)
        )
    }

    state.board.forEachIndexed { r, rowList ->
        rowList.forEachIndexed { c, p ->
            if (p != Piece.NONE) {
                drawPiece(
                    piece = p,
                    center = Offset(
                        c * stepPx + stepPx / 2f,
                        r * stepPx + stepPx / 2f
                    ),
                    stepPx = stepPx
                )
            }
        }
    }

    state.pendingMove?.let { (r, c) ->
        val center = Offset(
            c * stepPx + stepPx / 2f,
            r * stepPx + stepPx / 2f
        )

        drawPiece(state.currentPlayer, center, stepPx, 0.5f)

        drawCircle(
            Color.Cyan.copy(alpha = 0.5f),
            radius = stepPx * 0.48f,
            center = center,
            style = Stroke(1.dp.toPx())
        )
    }

    state.lastMove?.let { (r, c) ->
        drawCircle(
            Color.Cyan.copy(alpha = 0.8f),
            radius = stepPx * 0.48f,
            center = Offset(
                c * stepPx + stepPx / 2f,
                r * stepPx + stepPx / 2f
            ),
            style = Stroke(2.dp.toPx())
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPiece(
    piece: Piece,
    center: Offset,
    stepPx: Float,
    alpha: Float = 1f
) {
    if (piece == Piece.BLACK) {
        drawCircle(
            Color.White.copy(alpha = 0.45f * alpha),
            stepPx * 0.44f,
            center,
            style = Stroke(1.dp.toPx())
        )

        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF666666), Color(0xFF222222), Color.Black),
                center = center - Offset(stepPx * 0.1f, stepPx * 0.1f),
                radius = stepPx * 0.42f
            ),
            radius = stepPx * 0.42f,
            center = center,
            alpha = alpha
        )

        drawCircle(
            Color.White.copy(alpha = 0.8f * alpha),
            stepPx * 0.08f,
            center - Offset(stepPx * 0.15f, stepPx * 0.15f)
        )
    } else {
        drawCircle(
            Color.Black.copy(alpha = 0.2f * alpha),
            stepPx * 0.45f,
            center + Offset(2f, 2f)
        )

        drawCircle(
            Brush.radialGradient(
                listOf(Color.White, Color(0xFFCCCCCC)),
                center = center - Offset(stepPx * 0.08f, stepPx * 0.08f),
                radius = stepPx * 0.42f
            ),
            radius = stepPx * 0.42f,
            center = center,
            alpha = alpha
        )
    }
}

@Composable
fun GomokuHeader(
    onBack: () -> Unit,
    onReset: () -> Unit,
    onUndo: () -> Unit,
    canUndo: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding() // 系统安全边距
                .padding(top = 16.dp, bottom = 12.dp) // 额外手动下移 16dp，双重保险
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.background(GlassWhite, CircleShape)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = Color.White
                )
            }

            Text(
                "五子棋对弈",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.background(
                        if (canUndo) GlassWhite else Color.Transparent,
                        CircleShape
                    )
                ) {
                    Text(
                        "悔",
                        color = if (canUndo) Color.White else Color.White.copy(alpha = 0.2f),
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = onReset,
                    modifier = Modifier.background(GlassWhite, CircleShape)
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .align(Alignment.BottomCenter)
                .background(Color.White.copy(alpha = 0.1f))
        )
    }
}

@Composable
fun StatusCard(state: GomokuState) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GlassWhite)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        val text = when {
            state.winner == Piece.BLACK -> "黑棋 胜出!"
            state.winner == Piece.WHITE -> "白棋 胜出!"
            state.currentPlayer == Piece.BLACK -> "黑棋回合"
            else -> "白棋回合"
        }

        val dotColor = if (state.winner != null) {
            if (state.winner == Piece.BLACK) Color.Black else Color.White
        } else {
            if (state.currentPlayer == Piece.BLACK) Color(0xFF444444) else Color.White
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text,
                color = if (state.winner != null) Color(0xFFFFD700) else Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
fun ControlPanel(state: GomokuState, onStateChange: (GomokuState) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(GlassWhite)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("AI 对战", color = Color.White, fontWeight = FontWeight.Bold)
                Text("挑战智能算法", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            }

            Switch(
                checked = state.isVsAI,
                onCheckedChange = { onStateChange(state.copy(isVsAI = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.Cyan)
            )
        }

        if (state.isVsAI) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = Color.White.copy(alpha = 0.1f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                var showMenu by remember { mutableStateOf(false) }

                Box {
                    Surface(
                        modifier = Modifier.clickable { showMenu = true },
                        color = GlassWhite,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            0.5.dp,
                            Color.White.copy(alpha = 0.1f)
                        )
                    ) {
                        Text(
                            "难度: ${state.difficulty.label}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(Color(0xE61A1A1A))
                    ) {
                        Difficulty.entries.forEach { diff ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        diff.label,
                                        color = if (state.difficulty == diff) Color.Cyan else Color.White
                                    )
                                },
                                onClick = {
                                    onStateChange(state.copy(difficulty = diff))
                                    showMenu = false
                                }
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.clickable {
                        onStateChange(
                            state.copy(aiPiece = if (state.aiPiece == Piece.WHITE) Piece.BLACK else Piece.WHITE)
                        )
                    },
                    color = GlassWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        0.5.dp,
                        Color.White.copy(alpha = 0.1f)
                    )
                ) {
                    Text(
                        "AI执: ${if (state.aiPiece == Piece.BLACK) "黑" else "白"}",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
