package com.gamecollection.games.tetris

import androidx.compose.ui.graphics.Color

enum class TetrisPieceType(val shape: List<Pair<Int, Int>>, val color: Color) {
    I(listOf(0 to -1, 0 to 0, 0 to 1, 0 to 2), Color(0xFF00ACC1)),
    J(listOf(-1 to -1, 0 to -1, 0 to 0, 0 to 1), Color(0xFF3949AB)),
    L(listOf(1 to -1, 0 to -1, 0 to 0, 0 to 1), Color(0xFFFB8C00)),
    O(listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), Color(0xFFFDD835)),
    S(listOf(0 to -1, 0 to 0, 1 to 0, 1 to 1), Color(0xFF43A047)),
    T(listOf(0 to -1, 0 to 0, 1 to 0, 0 to 1), Color(0xFF8E24AA)),
    Z(listOf(1 to -1, 1 to 0, 0 to 0, 0 to 1), Color(0xFFE53935))
}

data class Tetromino(
    val type: TetrisPieceType,
    val position: Pair<Int, Int>, // (row, col)
    val rotation: Int = 0
) {
    val blocks: List<Pair<Int, Int>>
        get() = type.shape.map { (dr, dc) ->
            when (rotation % 4) {
                0 -> position.first + dr to position.second + dc
                1 -> position.first + dc to position.second - dr
                2 -> position.first - dr to position.second - dc
                3 -> position.first - dc to position.second + dr
                else -> position.first + dr to position.second + dc
            }
        }
}

data class TetrisState(
    val grid: Map<Pair<Int, Int>, Color> = emptyMap(),
    val currentPiece: Tetromino? = null,
    val nextPiece: TetrisPieceType = TetrisPieceType.values().random(),
    val score: Int = 0,
    val isGameOver: Boolean = false,
    val isPaused: Boolean = false,
    val clearingLines: List<Int> = emptyList(),
    val level: Int = 1
)

class TetrisLogic {
    val ROWS = 20
    val COLS = 10

    fun startNewGame(): TetrisState {
        return spawnPiece(TetrisState())
    }

    fun spawnPiece(state: TetrisState): TetrisState {
        val type = state.nextPiece
        val newPiece = Tetromino(type, position = 0 to COLS / 2)
        
        // Check if game over immediately
        if (isCollision(state.grid, newPiece)) {
            return state.copy(isGameOver = true)
        }
        
        return state.copy(
            currentPiece = newPiece,
            nextPiece = TetrisPieceType.values().random()
        )
    }

    private fun isCollision(grid: Map<Pair<Int, Int>, Color>, piece: Tetromino): Boolean {
        return piece.blocks.any { (r, c) ->
            r >= ROWS || c !in 0 until COLS || grid.containsKey(r to c)
        }
    }

    fun getGhostPiece(state: TetrisState): Tetromino? {
        var ghost = state.currentPiece ?: return null
        while (!isCollision(state.grid, ghost.copy(position = ghost.position.first + 1 to ghost.position.second))) {
            ghost = ghost.copy(position = ghost.position.first + 1 to ghost.position.second)
        }
        return ghost
    }

    fun moveLeft(state: TetrisState): TetrisState {
        if (state.isGameOver || state.isPaused || state.currentPiece == null) return state
        val next = state.currentPiece.copy(position = state.currentPiece.position.first to state.currentPiece.position.second - 1)
        return if (!isCollision(state.grid, next)) state.copy(currentPiece = next) else state
    }

    fun moveRight(state: TetrisState): TetrisState {
        if (state.isGameOver || state.isPaused || state.currentPiece == null) return state
        val next = state.currentPiece.copy(position = state.currentPiece.position.first to state.currentPiece.position.second + 1)
        return if (!isCollision(state.grid, next)) state.copy(currentPiece = next) else state
    }

    fun rotate(state: TetrisState): TetrisState {
        if (state.isGameOver || state.isPaused || state.currentPiece == null) return state
        val next = state.currentPiece.copy(rotation = state.currentPiece.rotation + 1)
        return if (!isCollision(state.grid, next)) state.copy(currentPiece = next) else state
    }

    fun moveDown(state: TetrisState): TetrisState {
        if (state.isGameOver || state.isPaused || state.currentPiece == null || state.clearingLines.isNotEmpty()) return state
        val next = state.currentPiece.copy(position = state.currentPiece.position.first + 1 to state.currentPiece.position.second)
        
        if (!isCollision(state.grid, next)) {
            return state.copy(currentPiece = next)
        } else {
            // Place piece
            val newGrid = state.grid.toMutableMap()
            state.currentPiece.blocks.forEach { newGrid[it] = state.currentPiece.type.color }
            
            // Detect full lines
            val fullLines = (0 until ROWS).filter { r -> (0 until COLS).all { c -> newGrid.containsKey(r to c) } }
            
            return if (fullLines.isNotEmpty()) {
                state.copy(grid = newGrid, clearingLines = fullLines, currentPiece = null)
            } else {
                spawnPiece(state.copy(grid = newGrid))
            }
        }
    }

    fun finalizeClear(state: TetrisState): TetrisState {
        val newGrid = mutableMapOf<Pair<Int, Int>, Color>()
        var currentRow = ROWS - 1
        
        for (r in ROWS - 1 downTo 0) {
            if (state.clearingLines.contains(r)) continue
            
            for (c in 0 until COLS) {
                state.grid[r to c]?.let { newGrid[currentRow to c] = it }
            }
            currentRow--
        }

        val lines = state.clearingLines.size
        val newScore = state.score + when(lines) {
            1 -> 100 * state.level
            2 -> 300 * state.level
            3 -> 700 * state.level
            4 -> 1500 * state.level
            else -> 0
        }
        val newLevel = (newScore / 1000) + 1
        
        return spawnPiece(state.copy(
            grid = newGrid, 
            score = newScore, 
            clearingLines = emptyList(),
            level = newLevel
        ))
    }

}
