package com.cqc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.cqc.ui.theme.GameCollectionTheme
import com.gamecollection.games.chess.ChessScreen
import com.gamecollection.games.gomoku.GomokuScreen
import com.gamecollection.games.numpuzzle.NumPuzzleScreen
import com.gamecollection.games.schulte.SchulteScreen
import com.gamecollection.games.sudoku.SudokuScreen
import com.gamecollection.games.tetris.TetrisScreen
import com.gamecollection.games.vocab.MizuFirebaseClient
import com.gamecollection.games.vocab.MizuFirebaseSessionStore
import com.gamecollection.games.vocab.MizuVocabSync
import com.gamecollection.games.vocab.VocabScreen
import com.gamecollection.ui.GameMenu
import com.gamecollection.ui.GameType
import com.gamecollection.ui.GlassConfirmDialog

class MainActivity : ComponentActivity() {
    private val vocabSync by lazy { MizuVocabSync(MizuFirebaseClient(), MizuFirebaseSessionStore(applicationContext)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        
        setContent {
            GameCollectionTheme {
                var currentGame by remember { mutableStateOf<GameType?>(null) }

                if (currentGame != null) {
                    BackHandler {
                        currentGame = null
                    }
                }

                Box(modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                ) {
                    AnimatedContent(
                        targetState = currentGame,
                        transitionSpec = {
                            if (targetState != null) {
                                (slideInHorizontally(animationSpec = tween(400)) { it } + fadeIn(animationSpec = tween(400)) + scaleIn(initialScale = 0.92f))
                                    .togetherWith(fadeOut(animationSpec = tween(300)))
                            } else {
                                fadeIn(animationSpec = tween(400))
                                    .togetherWith(slideOutHorizontally(animationSpec = tween(400)) { it } + fadeOut(animationSpec = tween(400)) + scaleOut(targetScale = 0.92f))
                            }
                        },
                        label = "screen_transition"
                    ) { targetGame ->
                        when (targetGame) {
                            null -> GameMenu(onGameSelected = { currentGame = it })
                            GameType.GOMOKU -> GomokuScreen(onBack = { currentGame = null })
                            GameType.NUM_PUZZLE -> NumPuzzleScreen(onBack = { currentGame = null })
                            GameType.CHESS -> ChessScreen(onBack = { currentGame = null })
                            GameType.SCHULTE -> SchulteScreen(onBack = { currentGame = null })
                            GameType.SUDOKU -> SudokuScreen(onBack = { currentGame = null })
                            GameType.VOCAB -> VocabScreen(onBack = { currentGame = null }, sync = vocabSync)
                            GameType.TETRIS -> TetrisScreen(onBack = { currentGame = null })
                        }
                    }
                }
            }
        }
    }
}
