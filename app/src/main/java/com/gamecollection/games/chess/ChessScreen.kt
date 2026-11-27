package com.gamecollection.games.chess

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecollection.ui.DeepBlueEnd
import com.cqc.ui.theme.CiyiColors
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassConfirmDialog
import com.gamecollection.ui.GlassWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun ChessScreen(onBack: () -> Unit) {
    val engine = remember { ChessEngine() }
    var state by remember { mutableStateOf(ChessState()) }
    var showResetDialog by remember { mutableStateOf(false) }

    var gameVersion by remember { mutableIntStateOf(0) }
    var promotion by remember { mutableStateOf<ChessMove?>(null) }
    var drawMove by remember { mutableStateOf<ChessMove?>(null) }
    val aiTurn = state.winner == null && !state.isDraw && state.isVsAI && state.currentPlayer == state.aiColor
    LaunchedEffect(gameVersion, state.board, aiTurn, state.difficulty) {
        if (!aiTurn) {
            state = state.copy(isThinking = false)
            return@LaunchedEffect
        }
        val position = state
        val version = gameVersion
        state = state.copy(isThinking = true)
        delay(600)
        val move = withContext(Dispatchers.Default) {
            val context = coroutineContext
            engine.getBestChessMove(position) { context.ensureActive() }
        }
        if (gameVersion == version && state.board === position.board && state.isVsAI &&
            state.currentPlayer == state.aiColor && state.difficulty == position.difficulty) {
            val active = state.copy(isThinking = false)
            state = if (move != null) engine.makeMove(active, move) else active
        }
    }

    promotion?.let { move ->
        AlertDialog(
            onDismissRequest = { promotion = null },
            title = { Text("选择升变棋子") },
            confirmButton = {
                for ((type, label) in listOf(ChessPieceType.QUEEN to "后", ChessPieceType.ROOK to "车",
                    ChessPieceType.BISHOP to "象", ChessPieceType.KNIGHT to "马")) {
                    TextButton(onClick = {
                        state = engine.makeMove(state, move.copy(promotion = type))
                        promotion = null
                    }) { Text(label) }
                }
            }
        )
    }

    drawMove?.let { move ->
        AlertDialog(
            onDismissRequest = { drawMove = null },
            title = { Text("这一步可用于申请和棋") },
            confirmButton = {
                TextButton(onClick = {
                    state = engine.claimDrawWith(state, move)
                    drawMove = null
                }) { Text("申请和棋") }
            },
            dismissButton = {
                TextButton(onClick = {
                    state = engine.makeMove(state, move)
                    drawMove = null
                }) { Text("继续走棋") }
            }
        )
    }

    if (showResetDialog) {
        GlassConfirmDialog(
            title = "重新开始",
            message = "确定要重置当前棋局吗？",
            onConfirm = {
                gameVersion++
                promotion = null
                drawMove = null
                state = ChessState(isVsAI = state.isVsAI, aiColor = state.aiColor, difficulty = state.difficulty)
            },
            onDismiss = { showResetDialog = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepBlueStart, DeepBlueEnd)))
    ) {
        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(200.dp, 100.dp)
                .background(Brush.radialGradient(listOf(Color(0x1A6A5ACD), Color.Transparent)), CircleShape)
                .blur(80.dp)
        )

        Column(modifier = Modifier.fillMaxSize()) {
            ChessHeader(onBack = onBack, onReset = { showResetDialog = true })

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ChessStatusCard(state)
                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(GlassWhite)
                        .padding(8.dp)
                ) {
                    Column {
                        for (row in 0..7) {
                            Row(modifier = Modifier.weight(1f)) {
                                for (col in 0..7) {
                                    val pos = ChessPosition(row, col)
                                    ChessCell(
                                        position = pos,
                                        piece = state.board[pos],
                                        isSelected = state.selectedPosition == pos,
                                        isValidMove = state.validMoves.contains(pos),
                                        onClick = {
                                            if (state.winner != null || state.isDraw) return@ChessCell
                                            if (state.isVsAI && state.currentPlayer == state.aiColor) return@ChessCell

                                            if (state.selectedPosition == null) {
                                                val piece = state.board[pos]
                                                if (piece?.color == state.currentPlayer) {
                                                    val moves = engine.getValidMoves(state, pos)
                                                    state = state.copy(selectedPosition = pos, validMoves = moves)
                                                }
                                            } else {
                                                if (state.validMoves.contains(pos)) {
                                                    val from = state.selectedPosition!!
                                                    if (state.board[from]?.type == ChessPieceType.PAWN && (pos.row == 0 || pos.row == 7)) {
                                                        promotion = ChessMove(from, pos)
                                                    } else {
                                                        val move = ChessMove(from, pos)
                                                        if (!state.canClaimDraw && engine.canClaimDrawWith(state, move)) {
                                                            drawMove = move
                                                        } else {
                                                            state = engine.makeMove(state, move)
                                                        }
                                                    }
                                                } else {
                                                    state = state.copy(selectedPosition = null, validMoves = emptyList())
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                
                if (state.canClaimDraw && !aiTurn) {
                    TextButton(onClick = { state = engine.claimDraw(state) }) { Text("申请和棋") }
                }
                ChessControlPanel(
                    state = state,
                    onStateChange = { state = it.copy(selectedPosition = null, validMoves = emptyList()) }
                )
            }
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun RowScope.ChessCell(
    position: ChessPosition,
    piece: ChessPiece?,
    isSelected: Boolean,
    isValidMove: Boolean,
    onClick: () -> Unit
) {
    val isDark = (position.row + position.col) % 2 != 0
    val baseColor = if (isDark) CiyiColors.line else CiyiColors.card

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(if (isSelected) CiyiColors.accent.copy(alpha = 0.2f) else baseColor)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (isValidMove) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(CiyiColors.accent.copy(alpha = 0.4f), CircleShape)
            )
        }
        
        if (piece != null) {
            Text(
                text = getPieceSymbol(piece),
                fontSize = 34.sp,
                color = if (piece.color == ChessPieceColor.WHITE) Color.White else Color.Black,
                style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(
                    if (piece.color == ChessPieceColor.WHITE) Color.Black else Color.White,
                    blurRadius = 3f
                ))
            )
        }
    }
}

private fun getPieceSymbol(piece: ChessPiece): String {
    return when (piece.color) {
        ChessPieceColor.WHITE -> when (piece.type) {
            ChessPieceType.KING -> "♔"
            ChessPieceType.QUEEN -> "♕"
            ChessPieceType.ROOK -> "♖"
            ChessPieceType.BISHOP -> "♗"
            ChessPieceType.KNIGHT -> "♘"
            ChessPieceType.PAWN -> "♙"
        }
        ChessPieceColor.BLACK -> when (piece.type) {
            ChessPieceType.KING -> "♚"
            ChessPieceType.QUEEN -> "♛"
            ChessPieceType.ROOK -> "♜"
            ChessPieceType.BISHOP -> "♝"
            ChessPieceType.KNIGHT -> "♞"
            ChessPieceType.PAWN -> "♟"
        }
    }
}

@Composable
fun ChessHeader(onBack: () -> Unit, onReset: () -> Unit) {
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
            IconButton(onClick = onBack, modifier = Modifier.background(GlassWhite, CircleShape)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = CiyiColors.ink)
            }
            Text("国际象棋", color = CiyiColors.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onReset, modifier = Modifier.background(GlassWhite, CircleShape)) {
                Icon(Icons.Default.Refresh, null, tint = CiyiColors.ink)
            }
        }
        HorizontalDivider(color = CiyiColors.ink.copy(alpha = 0.1f))
    }
}

@Composable
fun ChessStatusCard(state: ChessState) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GlassWhite)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val statusColor = when {
                state.winner != null -> Color.Yellow
                state.isDraw -> Color.Gray
                state.isCheck -> CiyiColors.danger
                state.currentPlayer == ChessPieceColor.WHITE -> CiyiColors.ink
                else -> Color.Gray
            }
            Box(modifier = Modifier.size(12.dp).background(statusColor, CircleShape))
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = when {
                    state.winner != null -> if (state.winner == ChessPieceColor.WHITE) "白方获胜！" else "黑方获胜！"
                    state.isDraw -> "和棋"
                    state.isThinking -> "AI 思考中..."
                    state.isCheck -> "将军！"
                    state.currentPlayer == ChessPieceColor.WHITE -> "白方回合"
                    else -> "黑方回合"
                },
                color = CiyiColors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ChessControlPanel(state: ChessState, onStateChange: (ChessState) -> Unit) {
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
                Text("AI 对战", color = CiyiColors.ink, fontWeight = FontWeight.Bold)
            }
            Switch(
                checked = state.isVsAI,
                onCheckedChange = { onStateChange(state.copy(isVsAI = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = CiyiColors.accent)
            )
        }

        if (state.isVsAI) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = CiyiColors.ink.copy(alpha = 0.1f))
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
                        border = androidx.compose.foundation.BorderStroke(0.5.dp, CiyiColors.line)
                    ) {
                        Text(
                            "难度: ${state.difficulty.label}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = CiyiColors.ink,
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(CiyiColors.surface)
                    ) {
                        ChessDifficulty.values().forEach { diff ->
                            DropdownMenuItem(
                                text = { Text(diff.label, color = if (state.difficulty == diff) CiyiColors.accent else CiyiColors.ink) },
                                onClick = { onStateChange(state.copy(difficulty = diff)); showMenu = false }
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.clickable {
                        onStateChange(state.copy(aiColor = if (state.aiColor == ChessPieceColor.WHITE) ChessPieceColor.BLACK else ChessPieceColor.WHITE))
                    },
                    color = GlassWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, CiyiColors.line)
                ) {
                    Text(
                        "AI执: ${if (state.aiColor == ChessPieceColor.BLACK) "黑" else "白"}",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = CiyiColors.ink,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
