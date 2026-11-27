package com.gamecollection.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.cqc.ui.theme.CiyiColors

enum class GameType(val title: String, val description: String) {
    NUM_PUZZLE("数字华容道", "逻辑与速度的挑战"),
    SUDOKU("数独", "数学与逻辑的解谜"),
    VOCAB("单词本", "四六级词汇练习"),
    SCHULTE("舒尔特方块", "专注力训练神器"),
    CHESS("国际象棋", "智慧与博弈的巅峰"),
    GOMOKU("五子棋", "经典的策略博弈"),
    TETRIS("俄罗斯方块", "消除压力的经典")
}

val DeepBlueStart: Color @Composable get() = CiyiColors.wash
val DeepBlueEnd: Color @Composable get() = CiyiColors.page
val GlassWhite: Color @Composable get() = CiyiColors.card
val GlassBorder: Color @Composable get() = CiyiColors.line
