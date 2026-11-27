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
    private val allDigits = 0x3FE
    private val groups = Array(27) { group ->
        IntArray(9) { offset ->
            when {
                group < 9 -> group * 9 + offset
                group < 18 -> offset * 9 + group - 9
                else -> ((group - 18) / 3 * 3 + offset / 3) * 9 + (group - 18) % 3 * 3 + offset % 3
            }
        }
    }

    fun generateGame(
        difficulty: SudokuDifficulty,
        random: Random = Random.Default,
        checkCancelled: () -> Unit = {}
    ): SudokuState {
        repeat(16) {
            checkCancelled()
            val solution = IntArray(81)
            check(countSolutions(IntArray(81), 1, random, solution) == 1)
            val clues = solution.copyOf()
            var blanks = 0
            for (i in clues.indices.shuffled(random)) {
                checkCancelled()
                clues[i] = 0
                if (countSolutions(clues, 2) != 1) {
                    clues[i] = solution[i]
                    continue
                }
                if (++blanks == difficulty.emptyCells) break
            }
            if (blanks == difficulty.emptyCells && strategyTier(clues) == difficulty.ordinal) {
                return game(clues, solution, difficulty)
            }
        }
        return templateGame(difficulty, random)
    }

    private fun templateGame(difficulty: SudokuDifficulty, random: Random): SudokuState {
        // These puzzles each have one solution and the expected number of clues and strategy tier.
        val (cluesText, solutionText) = when (difficulty) {
            SudokuDifficulty.EASY ->
                "050070000004001258901008074082096017397005846410783529800547063705019082040802795" to
                    "258674931674931258931258674582496317397125846416783529829547163765319482143862795"
            SudokuDifficulty.MEDIUM ->
                "013070000479605000000210400000964807060001000004008106000007000740856032590042760" to
                    "213479685479685213685213479132964857867521394954738126326197548741856932598342761"
            SudokuDifficulty.HARD ->
                "908040670005070900000008000009500000700200003000400000090104000030006580207030400" to
                    "918345672345672918672918345189563724764291853523487196896154237431726589257839461"
        }
        fun permuteLines(): List<Int> = (0..2).shuffled(random).flatMap { band ->
            (0..2).shuffled(random).map { band * 3 + it }
        }
        val rows = permuteLines()
        val columns = permuteLines()
        val digits = listOf(0) + (1..9).shuffled(random)
        val transpose = random.nextBoolean()
        fun transform(text: String): IntArray = IntArray(81) { index ->
            val row = rows[index / 9]
            val col = columns[index % 9]
            val original = if (transpose) col * 9 + row else row * 9 + col
            digits[text[original].digitToInt()]
        }
        return game(transform(cluesText), transform(solutionText), difficulty)
    }

    private fun game(clues: IntArray, solution: IntArray, difficulty: SudokuDifficulty) = SudokuState(
        grid = List(9) { row ->
            List(9) { col ->
                val index = row * 9 + col
                SudokuCell(row, col, solution[index], isFixed = clues[index] != 0, userInput = clues[index])
            }
        },
        difficulty = difficulty,
        startTime = now()
    )

    private fun box(index: Int): Int = index / 27 * 3 + index % 9 / 3

    private inner class Board(values: IntArray) {
        val cells = values.copyOf()
        private val rows = IntArray(9)
        private val columns = IntArray(9)
        private val boxes = IntArray(9)

        init {
            values.forEachIndexed { index, value -> if (value != 0) set(index, value) }
        }

        fun options(index: Int): Int = allDigits and (rows[index / 9] or columns[index % 9] or boxes[box(index)]).inv()

        fun set(index: Int, value: Int) {
            val bit = 1 shl (if (value == 0) cells[index] else value)
            cells[index] = value
            rows[index / 9] = rows[index / 9] xor bit
            columns[index % 9] = columns[index % 9] xor bit
            boxes[box(index)] = boxes[box(index)] xor bit
        }
    }

    private fun countSolutions(values: IntArray, limit: Int, random: Random? = null, output: IntArray? = null): Int {
        val board = Board(values)
        fun search(remaining: Int): Int {
            var cell = -1
            var mask = 0
            var fewest = 10
            for (i in board.cells.indices) {
                if (board.cells[i] != 0) continue
                val options = board.options(i)
                val count = Integer.bitCount(options)
                if (count == 0) return 0
                if (count < fewest) {
                    fewest = count
                    mask = options
                    cell = i
                    if (count == 1) break
                }
            }
            if (cell < 0) {
                if (output != null) board.cells.copyInto(output)
                return 1
            }
            var total = 0
            fun tryDigit(digit: Int) {
                board.set(cell, digit)
                total += search(remaining - total)
                board.set(cell, 0)
            }
            while (mask != 0 && total < remaining) {
                var choices = mask
                if (random != null) repeat(random.nextInt(Integer.bitCount(choices))) {
                    choices = choices and (choices - 1)
                }
                val bit = choices and -choices
                tryDigit(Integer.numberOfTrailingZeros(bit))
                mask = mask xor bit
            }
            return total
        }
        return search(limit)
    }

    // 0: naked singles, 1: hidden singles also needed, 2: singles alone stall.
    internal fun strategyTier(values: IntArray): Int {
        val board = Board(values)
        var tier = 0
        while (true) {
            val empty = board.cells.indices.filter { board.cells[it] == 0 }
            if (empty.isEmpty()) return tier
            val single = empty.firstOrNull { Integer.bitCount(board.options(it)) == 1 }
            if (single != null) {
                board.set(single, Integer.numberOfTrailingZeros(board.options(single)))
                continue
            }
            var placed = false
            groupSearch@ for (group in groups) {
                var used = 0
                for (i in group) used = used or (1 shl board.cells[i])
                for (digit in 1..9) {
                    val bit = 1 shl digit
                    if (used and bit != 0) continue
                    var square = -1
                    for (i in group) {
                        if (board.cells[i] != 0 || board.options(i) and bit == 0) continue
                        if (square >= 0) {
                            square = -1
                            break
                        }
                        square = i
                    }
                    if (square >= 0) {
                        board.set(square, digit)
                        placed = true
                        tier = 1
                        break@groupSearch
                    }
                }
            }
            if (!placed) return 2
        }
    }

    private fun now() = System.nanoTime() / 1_000_000

    fun handleInput(state: SudokuState, number: Int): SudokuState {
        if (number !in 0..9 || state.selectedRow !in state.grid.indices || state.selectedCol !in 0..8 || state.isGameOver || state.isComplete) return state
        val cell = state.grid[state.selectedRow][state.selectedCol]
        if (cell.isFixed) return state

        val newGrid = state.grid.map { row -> row.toMutableList() }.toMutableList()
        
        if (state.isNoteMode && number != 0) {
            if (cell.userInput != 0) return state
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

        if (number == cell.userInput && cell.notes.isEmpty()) return state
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
            endTime = if (isComplete || isGameOver) now() else 0
        ), state.selectedRow, state.selectedCol)
    }

    fun toggleNoteMode(state: SudokuState): SudokuState {
        return state.copy(isNoteMode = !state.isNoteMode)
    }

    fun selectCell(state: SudokuState, row: Int, col: Int): SudokuState {
        if (row !in state.grid.indices || col !in state.grid[row].indices) return state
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
