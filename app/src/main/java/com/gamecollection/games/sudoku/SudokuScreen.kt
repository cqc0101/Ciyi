package com.gamecollection.games.sudoku

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamecollection.ui.DeepBlueEnd
import com.cqc.ui.theme.CiyiColors
import com.gamecollection.ui.DeepBlueStart
import com.gamecollection.ui.GlassWhite
import com.gamecollection.ui.GlassConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
fun SudokuScreen(onBack: () -> Unit) {
    val logic = remember { SudokuLogic() }
    var state by remember { mutableStateOf(SudokuState()) }
    var difficulty by remember { mutableStateOf(SudokuDifficulty.EASY) }
    var generation by remember { mutableIntStateOf(0) }
    var isGenerating by remember { mutableStateOf(true) }
    var pendingDifficulty by remember { mutableStateOf<SudokuDifficulty?>(null) }

    fun changeDifficulty(next: SudokuDifficulty) {
        isGenerating = true
        difficulty = next
    }

    LaunchedEffect(difficulty, generation) {
        val requested = difficulty
        val request = generation
        isGenerating = true
        val game = withContext(Dispatchers.Default) {
            val context = coroutineContext
            logic.generateGame(requested) { context.ensureActive() }
        }
        if (request == generation && requested == difficulty) {
            state = game
            isGenerating = false
        }
    }
    var showResetDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
        GlassConfirmDialog(
            title = "重置游戏",
            message = "确定要放弃当前进度并开始新游戏吗？",
            onConfirm = { 
                isGenerating = true
                generation++
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false }
        )
    }

    pendingDifficulty?.let { next ->
        GlassConfirmDialog(
            title = "切换难度",
            message = "确定要重新开始并切换到 ${next.label} 难度吗？当前进度将丢失。",
            onConfirm = { changeDifficulty(next); pendingDifficulty = null },
            onDismiss = { pendingDifficulty = null }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepBlueStart, DeepBlueEnd)))
    ) {
        // Decorative background
        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(200.dp, 100.dp)
                .background(Brush.radialGradient(listOf(Color(0x1A6A5ACD), Color.Transparent)), CircleShape)
                .blur(80.dp)
        )

        Column(modifier = Modifier.fillMaxSize()) {
            SudokuHeader(
                onBack = onBack, 
                onReset = { showResetDialog = true },
                isNoteMode = state.isNoteMode,
                onToggleNoteMode = { state = logic.toggleNoteMode(state) }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(modifier = Modifier.padding(24.dp), color = CiyiColors.accent)
                } else {
                    SudokuStatusCard(state)
                    Spacer(modifier = Modifier.height(10.dp))
                    SudokuBoard(state, onCellClick = { r, c -> state = logic.selectCell(state, r, c) })
                    Spacer(modifier = Modifier.height(24.dp))
                    SudokuNumPad(onNumberClick = { state = logic.handleInput(state, it) }, isNoteMode = state.isNoteMode)
                    Spacer(modifier = Modifier.height(10.dp))
                }

                SudokuDifficultySelector(
                    selected = difficulty,
                    onSelect = { next ->
                        if (difficulty != next) {
                            if (!isGenerating && !state.isComplete && !state.isGameOver) {
                                pendingDifficulty = next
                            } else {
                                changeDifficulty(next)
                            }
                        }
                    }
                )

                if (!isGenerating && (state.isComplete || state.isGameOver)) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = { isGenerating = true; generation++ },
                        colors = ButtonDefaults.buttonColors(containerColor = CiyiColors.accent.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (state.isComplete) "再来一局" else "重新挑战", color = CiyiColors.ink)
                    }
                }
            }
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun SudokuBoard(state: SudokuState, onCellClick: (Int, Int) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(24.dp))
            .background(GlassWhite)
            .padding(4.dp)
    ) {
        Column {
            for (r in 0..8) {
                Row(modifier = Modifier.weight(1f)) {
                    for (c in 0..8) {
                        val cell = state.grid[r][c]
                        SudokuCellView(
                            cell = cell,
                            isSelected = cell.isSelected,
                            isSameNumber = cell.isSameNumber,
                            isHighlighted = state.selectedRow == r || state.selectedCol == c || 
                                (r / 3 == state.selectedRow / 3 && c / 3 == state.selectedCol / 3),
                            onClick = { onCellClick(r, c) }
                        )
                    }
                }
            }
        }
        
        val gridLine = CiyiColors.ink.copy(alpha = 0.3f)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val boardSize = size.width
            val step = boardSize / 9f
            for (i in 1..2) {
                val pos = i * 3 * step
                drawLine(
                    color = gridLine,
                    start = Offset(pos, 0f),
                    end = Offset(pos, size.height),
                    strokeWidth = 2.dp.toPx()
                )
                drawLine(
                    color = gridLine,
                    start = Offset(0f, pos),
                    end = Offset(size.width, pos),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
    }
}

@Composable
fun RowScope.SudokuCellView(
    cell: SudokuCell,
    isSelected: Boolean,
    isSameNumber: Boolean,
    isHighlighted: Boolean,
    onClick: () -> Unit
) {
    val bgColor = when {
        isSelected -> CiyiColors.accent.copy(alpha = 0.3f)
        isSameNumber -> CiyiColors.accent.copy(alpha = 0.15f)
        isHighlighted -> CiyiColors.line
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(bgColor)
            .border(0.2.dp, CiyiColors.line)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (cell.userInput != 0) {
            Text(
                text = cell.userInput.toString(),
                color = when {
                    cell.isFixed -> CiyiColors.ink
                    cell.isError -> CiyiColors.danger
                    else -> CiyiColors.accent
                },
                fontSize = 22.sp,
                fontWeight = if (cell.isFixed) FontWeight.Bold else FontWeight.Normal
            )
        } else if (cell.notes.isNotEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(2.dp)
            ) {
                for (n in cell.notes) {
                    val r = (n - 1) / 3
                    val c = (n - 1) % 3
                    Text(
                        text = n.toString(),
                        color = CiyiColors.quiet,
                        fontSize = 9.sp,
                        modifier = Modifier.align(
                            when {
                                r == 0 && c == 0 -> Alignment.TopStart
                                r == 0 && c == 1 -> Alignment.TopCenter
                                r == 0 && c == 2 -> Alignment.TopEnd
                                r == 1 && c == 0 -> Alignment.CenterStart
                                r == 1 && c == 1 -> Alignment.Center
                                r == 1 && c == 2 -> Alignment.CenterEnd
                                r == 2 && c == 0 -> Alignment.BottomStart
                                r == 2 && c == 1 -> Alignment.BottomCenter
                                else -> Alignment.BottomEnd
                            }
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun SudokuNumPad(onNumberClick: (Int) -> Unit, isNoteMode: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Numbers 1-5
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            (1..5).forEach { num ->
                NumPadButton(
                    text = num.toString(),
                    onClick = { onNumberClick(num) },
                    modifier = Modifier.weight(1f),
                    isNoteMode = isNoteMode
                )
            }
        }
        // Numbers 6-9 + Eraser
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            (6..9).forEach { num ->
                NumPadButton(
                    text = num.toString(),
                    onClick = { onNumberClick(num) },
                    modifier = Modifier.weight(1f),
                    isNoteMode = isNoteMode
                )
            }
            // Eraser
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .clickable { onNumberClick(0) },
                color = CiyiColors.danger.copy(alpha = 0.15f),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CiyiColors.danger.copy(alpha = 0.3f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("清除", color = CiyiColors.danger, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun NumPadButton(text: String, onClick: () -> Unit, modifier: Modifier, isNoteMode: Boolean) {
    Surface(
        modifier = modifier
            .height(54.dp)
            .clickable { onClick() },
        color = if (isNoteMode) CiyiColors.accent.copy(alpha = 0.2f) else GlassWhite,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, 
            if (isNoteMode) CiyiColors.accent.copy(alpha = 0.4f) else CiyiColors.line
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text, 
                color = if (isNoteMode) CiyiColors.accent else CiyiColors.ink, 
                fontSize = 20.sp, 
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SudokuDifficultySelector(selected: SudokuDifficulty, onSelect: (SudokuDifficulty) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassWhite)
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        SudokuDifficulty.entries.forEach { diff ->
            val isSelected = diff == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) CiyiColors.accent.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelect(diff) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = diff.label,
                    color = if (isSelected) CiyiColors.accent else CiyiColors.ink,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun SudokuHeader(onBack: () -> Unit, onReset: () -> Unit, isNoteMode: Boolean, onToggleNoteMode: () -> Unit) {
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
            Text("数独解谜", color = CiyiColors.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            
            Row {
                IconButton(
                    onClick = onToggleNoteMode, 
                    modifier = Modifier.background(if (isNoteMode) CiyiColors.accent.copy(alpha = 0.2f) else GlassWhite, CircleShape)
                ) {
                    Icon(Icons.Default.Edit, null, tint = if (isNoteMode) CiyiColors.accent else CiyiColors.ink)
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onReset, modifier = Modifier.background(GlassWhite, CircleShape)) {
                    Icon(Icons.Default.Refresh, null, tint = CiyiColors.ink)
                }
            }
        }
        HorizontalDivider(color = CiyiColors.ink.copy(alpha = 0.1f))
    }
}

@Composable
fun SudokuStatusCard(state: SudokuState) {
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
                Text("错误次数", color = CiyiColors.quiet, fontSize = 12.sp)
                Text(
                    text = "${state.errors}/5",
                    color = if (state.errors >= 5) CiyiColors.danger else CiyiColors.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = when {
                        state.isComplete -> "挑战成功！"
                        state.isGameOver -> "游戏结束"
                        else -> "正在挑战"
                    },
                    color = when {
                        state.isComplete -> CiyiColors.accent
                        state.isGameOver -> CiyiColors.danger
                        else -> CiyiColors.quiet
                    },
                    fontSize = 12.sp
                )
                Text(
                    text = state.difficulty.label,
                    color = CiyiColors.accent,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
