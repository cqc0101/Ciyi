package com.gamecollection.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class GameType(val title: String, val description: String) {
    NUM_PUZZLE("数字华容道", "逻辑与速度的挑战"),
    SUDOKU("数独", "数学与逻辑的解谜"),
    VOCAB("单词本", "四六级词汇练习"),
    SCHULTE("舒尔特方块", "专注力训练神器"),
    CHESS("国际象棋", "智慧与博弈的巅峰"),
    GOMOKU("五子棋", "经典的策略博弈"),
    TETRIS("俄罗斯方块", "消除压力的经典")
}

val DeepBlueStart = Color(0xFF000F26)
val DeepBlueEnd = Color(0xFF001A3D)
val GlassWhite = Color(0x12FFFFFF) 
val GlassBorder = Color(0x26FFFFFF)
val AccentPurple = Color(0x1A6A5ACD)

@Composable
fun GameMenu(onGameSelected: (GameType) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(DeepBlueStart, DeepBlueEnd, Color.Black)
                )
            )
    ) {

        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(x = (-100).dp, y = 100.dp)
                .background(Brush.radialGradient(listOf(AccentPurple, Color.Transparent)), CircleShape)
                .blur(80.dp)
        )
        Box(
            modifier = Modifier
                .size(250.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 50.dp, y = (-150).dp)
                .background(Brush.radialGradient(listOf(Color(0x1200FFFF), Color.Transparent)), CircleShape)
                .blur(60.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 145.dp, 
                bottom = 120.dp,
                start = 24.dp,
                end = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(GameType.entries) { game ->
                GlassCard(game, onGameSelected)
            }
        }

        // 顶部 Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .graphicsLayer { clip = true }
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .blur(20.dp)
            )
            
            Column(
                modifier = Modifier
                    .statusBarsPadding() 
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = "“愿得月圆花不谢，和花和月度流年”",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "天天开心，事事顺利",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color.White.copy(alpha = 0.15f))
            )
        }


        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .blur(20.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .align(Alignment.TopCenter)
                    .background(Color.White.copy(alpha = 0.15f))
            )
            
            Column(
                modifier = Modifier
                    .navigationBarsPadding() 
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Designed by 小程",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.8f)
                )
                Text(
                    text = "Email: chengshaozhe1@gmail.com",
                    fontSize = 8.sp,
                    color = Color.White.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
fun GlassCard(game: GameType, onGameSelected: (GameType) -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "scale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(32.dp))
            .background(GlassWhite)
            .clickable(
                interactionSource = interactionSource, 
                indication = null
            ) { onGameSelected(game) }
            .padding(1.dp)
            .background(
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.2f),
                        Color.Transparent, 
                        GlassBorder.copy(alpha = 0.1f)
                    )
                ),
                shape = RoundedCornerShape(32.dp)
            )
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.1f))
                    .padding(1.dp)
                    .background(Brush.linearGradient(listOf(Color.White.copy(0.2f), Color.Transparent)), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Spacer(modifier = Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(game.title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(game.description, fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f), lineHeight = 18.sp)
            }
        }
    }
}
