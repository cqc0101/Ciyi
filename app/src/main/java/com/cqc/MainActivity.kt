package com.cqc

import android.app.NotificationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.invisibleToUser
import androidx.core.view.WindowCompat
import com.cqc.ui.CiyiSettings
import com.cqc.ui.theme.GameCollectionTheme
import com.cqc.ui.theme.MizuTheme
import com.cqc.ui.theme.CiyiColors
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
import com.gamecollection.ui.GameType

class MainActivity : ComponentActivity() {
    private val vocabSync by lazy { MizuVocabSync(MizuFirebaseClient(), MizuFirebaseSessionStore(applicationContext)) }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("ciyi_settings", MODE_PRIVATE)
        setContent {
            var theme by remember { mutableStateOf(MizuTheme.fromKey(prefs.getString("theme", null))) }
            var currentGame by rememberSaveable { mutableStateOf<GameType?>(null) }
            var settings by rememberSaveable { mutableStateOf(false) }
            val overlay = settings || currentGame != null
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !theme.dark
                    isAppearanceLightNavigationBars = !theme.dark
                }
            }
            GameCollectionTheme(theme) {
                BackHandler(overlay) { if (settings) settings = false else currentGame = null }
                Box(Modifier.fillMaxSize()) {
                    @Suppress("DEPRECATION")
                    val homeModifier = if (overlay) Modifier.clearAndSetSemantics { invisibleToUser() } else Modifier
                    Box(homeModifier) {
                        VocabScreen(sync = vocabSync, onGameSelected = { currentGame = it }, onSettings = { settings = true })
                    }
                    if (overlay) {
                        Box(Modifier.fillMaxSize().background(CiyiColors.page).pointerInput(Unit) {
                            awaitPointerEventScope { while (true) awaitPointerEvent() }
                        }) {
                            val back = { currentGame = null }
                            if (settings) {
                                CiyiSettings(theme, onTheme = {
                                    theme = it
                                    prefs.edit().putString("theme", it.key).apply()
                                }, onBack = { settings = false })
                            } else when (currentGame) {
                                GameType.GOMOKU -> GomokuScreen(back)
                                GameType.NUM_PUZZLE -> NumPuzzleScreen(back)
                                GameType.CHESS -> ChessScreen(back)
                                GameType.SCHULTE -> SchulteScreen(back)
                                GameType.SUDOKU -> SudokuScreen(back)
                                GameType.TETRIS -> TetrisScreen(back)
                                GameType.VOCAB, null -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        getSystemService(NotificationManager::class.java).cancel(42)
    }
}

