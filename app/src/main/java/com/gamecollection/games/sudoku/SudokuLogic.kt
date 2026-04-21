package com.gamecollection.games.sudoku

import kotlin.random.Random

enum class SudokuDifficulty(val label: String, val emptyCells: Int) {
    EASY("简单", 30),
    MEDIUM("中等", 45),
    HARD("困难", 55)
}

data class SudokuCell(
    val row: Int,
    val col: Int,
    val value: Int,
    val isFixed: Boolean = false,
    val userInput: Int = 0,
    val notes: Set<Int> = emptySet(),
    val isError: Boolean = false,
    val isSelected: Boolean = false,
    val isSameNumber: Boolean = false
)

data class SudokuState(
    val grid: List<List<SudokuCell>> = emptyList(),
    val selectedRow: Int = -1,
    val selectedCol: Int = -1,
    val difficulty: SudokuDifficulty = SudokuDifficulty.EASY,
    val isComplete: Boolean = false,
    val isGameOver: Boolean = false,
    val isNoteMode: Boolean = false,
    val errors: Int = 0,
    val startTime: Long = 0,
    val endTime: Long = 0
)

class SudokuLogic {
    fun generateGame(difficulty: SudokuDifficulty): SudokuState {
        val board = Array(9) { IntArray(9) { 0 } }
        fillBoard(board)
        
        val grid = mutableListOf<MutableList<SudokuCell>>()
        for (r in 0..8) {
            val row = mutableListOf<SudokuCell>()
            for (c in 0..8) {
                row.add(SudokuCell(r, c, board[r][c], isFixed = true, userInput = board[r][c]))
            }
            grid.add(row)
        }

        // Remove numbers based on difficulty
        val random = Random(System.currentTimeMillis())
        var cellsToRemove = difficulty.emptyCells
        while (cellsToRemove > 0) {
            val r = random.nextInt(9)
            val c = random.nextInt(9)
            if (grid[r][c].isFixed) {
                grid[r][c] = grid[r][c].copy(isFixed = false, userInput = 0)
                cellsToRemove--
            }
        }

        return SudokuState(
            grid = grid,
            difficulty = difficulty,
            startTime = System.currentTimeMillis()
        )
    }

    private fun fillBoard(board: Array<IntArray>): Boolean {
        for (row in 0..8) {
            for (col in 0..8) {
                if (board[row][col] == 0) {
                    val nums = (1..9).shuffled()
                    for (num in nums) {
                        if (isValid(board, row, col, num)) {
                            board[row][col] = num
                            if (fillBoard(board)) return true
                            board[row][col] = 0
                        }
                    }
                    return false
                }
            }
        }
        return true
    }

    private fun isValid(board: Array<IntArray>, row: Int, col: Int, num: Int): Boolean {
        for (i in 0..8) {
            if (board[row][i] == num || board[i][col] == num) return false
        }
        val startRow = (row / 3) * 3
        val startCol = (col / 3) * 3
        for (r in startRow until startRow + 3) {
            for (c in startCol until startCol + 3) {
                if (board[r][c] == num) return false
            }
        }
        return true
    }

    fun handleInput(state: SudokuState, number: Int): SudokuState {
        if (state.selectedRow == -1 || state.selectedCol == -1 || state.isGameOver || state.isComplete) return state
        val cell = state.grid[state.selectedRow][state.selectedCol]
        if (cell.isFixed) return state

        val newGrid = state.grid.map { row -> row.toMutableList() }.toMutableList()
        
        if (state.isNoteMode && number != 0) {
            val currentNotes = cell.notes.toMutableSet()
            if (currentNotes.contains(number)) {
                currentNotes.remove(number)
            } else {
                currentNotes.add(number)
            }
            newGrid[state.selectedRow][state.selectedCol] = cell.copy(
                notes = currentNotes,
                userInput = 0,
                isError = false
            )
            return updateHighlights(state.copy(grid = newGrid), state.selectedRow, state.selectedCol)
        }

        val isCorrect = number == cell.value
        newGrid[state.selectedRow][state.selectedCol] = cell.copy(
            userInput = number,
            notes = emptySet(),
            isError = !isCorrect && number != 0
        )

        var errors = state.errors
        var isGameOver = state.isGameOver
        if (!isCorrect && number != 0) {
            errors++
            if (errors >= 5) isGameOver = true
        }

        // Check if complete
        var isComplete = true
        if (!isGameOver) {
            for (r in 0..8) {
                for (c in 0..8) {
                    if (newGrid[r][c].userInput != newGrid[r][c].value) {
                        isComplete = false
                        break
                    }
                }
            }
        } else {
            isComplete = false
        }

        return updateHighlights(state.copy(
            grid = newGrid,
            errors = errors,
            isComplete = isComplete,
            isGameOver = isGameOver,
            endTime = if (isComplete || isGameOver) System.currentTimeMillis() else 0
        ), state.selectedRow, state.selectedCol)
    }

    fun toggleNoteMode(state: SudokuState): SudokuState {
        return state.copy(isNoteMode = !state.isNoteMode)
    }

    fun selectCell(state: SudokuState, row: Int, col: Int): SudokuState {
        return updateHighlights(state.copy(selectedRow = row, selectedCol = col), row, col)
    }

    private fun updateHighlights(state: SudokuState, row: Int, col: Int): SudokuState {
        val selectedValue = state.grid[row][col].userInput
        val newGrid = state.grid.mapIndexed { r, rowList ->
            rowList.mapIndexed { c, cell ->
                cell.copy(
                    isSelected = r == row && c == col,
                    isSameNumber = selectedValue != 0 && cell.userInput == selectedValue
                )
            }
        }
        return state.copy(grid = newGrid)
    }
}
