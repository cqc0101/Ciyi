
package com.cqc

import com.gamecollection.games.chess.*
import com.gamecollection.games.gomoku.*
import com.gamecollection.games.numpuzzle.NumPuzzleEngine
import com.gamecollection.games.schulte.*
import com.gamecollection.games.sudoku.*
import com.gamecollection.games.vocab.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class GameAlgorithmsTest {
    private fun square(name: String) = ChessPosition(8 - name[1].digitToInt(), name[0] - 'a')

    private fun chessPosition(fen: String): ChessState {
        val (layout, turn, castle, enPassant) = fen.split(' ')
        val pieces = buildMap {
            layout.split('/').forEachIndexed { row, rank ->
                var column = 0
                for (piece in rank) {
                    if (piece.isDigit()) {
                        column += piece.digitToInt()
                    } else {
                        val type = ChessPieceType.entries["pnbrqk".indexOf(piece.lowercaseChar())]
                        val color = if (piece.isUpperCase()) ChessPieceColor.WHITE else ChessPieceColor.BLACK
                        put(ChessPosition(row, column++), ChessPiece(type, color))
                    }
                }
            }
        }
        return ChessState(
            board = pieces,
            currentPlayer = if (turn == "w") ChessPieceColor.WHITE else ChessPieceColor.BLACK,
            canCastleKingsideWhite = 'K' in castle,
            canCastleQueensideWhite = 'Q' in castle,
            canCastleKingsideBlack = 'k' in castle,
            canCastleQueensideBlack = 'q' in castle,
            enPassantTarget = enPassant.takeIf { it != "-" }?.let(::square),
            difficulty = ChessDifficulty.EASY
        )
    }

    private fun perft(engine: ChessEngine, state: ChessState, depth: Int): Int {
        val moves = engine.getLegalMoves(state)
        return if (depth == 1) moves.size else moves.sumOf { perft(engine, engine.makeMove(state, it), depth - 1) }
    }

    @Test fun chessMatchesReferenceMoveCounts() {
        val engine = ChessEngine()
        for ((i, expected) in listOf(20, 400, 8902, 197281).withIndex()) {
            assertEquals(expected, perft(engine, ChessState(), i + 1))
        }
        val position = chessPosition("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq -")
        assertEquals(48, perft(engine, position, 1))
        assertEquals(2039, perft(engine, position, 2))
        assertEquals(97862, perft(engine, position, 3))
    }

    @Test fun chessSpecialMovesAndTerminalRules() {
        val engine = ChessEngine()
        fun play(state: ChessState, from: String, to: String) = engine.makeMove(state, square(from), square(to))
        var state = ChessState()
        for ((from, to) in listOf("e2" to "e4", "a7" to "a6", "e4" to "e5", "d7" to "d5")) {
            state = play(state, from, to)
        }
        assertEquals(listOf(square("c3"), square("c4")), engine.getValidMoves(state, square("c2")))
        assertSame(state, play(state, "c2", "d6"))
        val after = play(state, "e5", "d6")
        assertNull(after.board[square("d5")])
        assertNotNull(after.board[square("d2")])

        val enPassant = chessPosition("7k/5K2/6B1/8/pP6/R7/8/8 b - b3")
        val onlyMove = ChessMove(square("a4"), square("b3"))
        assertEquals(listOf(onlyMove), engine.getLegalMoves(enPassant))
        assertEquals(onlyMove, engine.getBestChessMove(enPassant))
        assertNull(engine.makeMove(enPassant, onlyMove).board[square("b4")])
        val pinned = chessPosition("4r2k/8/8/3pP3/8/8/8/4K3 w - d6")
        assertFalse(square("d6") in engine.getValidMoves(pinned, square("e5")))
        assertFalse(square("g1") in engine.getValidMoves(chessPosition("4k3/8/8/8/8/8/8/4K3 w K -"), square("e1")))
        val castle = play(chessPosition("4k3/8/8/8/8/8/8/R3K2R w KQ -"), "e1", "c1")
        assertEquals(ChessPieceType.ROOK, castle.board[square("d1")]?.type)
        assertFalse(castle.canCastleQueensideWhite)
        val promotion = chessPosition("7k/P7/8/8/8/8/8/7K w - -")
        assertEquals(setOf(ChessPieceType.QUEEN, ChessPieceType.ROOK, ChessPieceType.BISHOP, ChessPieceType.KNIGHT),
            engine.getLegalMoves(promotion).filter { it.from == square("a7") }.map { it.promotion }.toSet())
        val promoted = engine.makeMove(promotion, ChessMove(square("a7"), square("a8"), ChessPieceType.KNIGHT))
        assertEquals(ChessPieceType.KNIGHT, promoted.board[square("a8")]?.type)
        assertTrue(promoted.isDraw)

        state = ChessState()
        repeat(4) { round ->
            for ((from, to) in listOf("g1" to "f3", "g8" to "f6", "f3" to "g1", "f6" to "g8")) state = play(state, from, to)
            if (round == 1) {
                assertTrue(state.canClaimDraw)
                assertTrue(engine.claimDraw(state).isDraw)
            }
        }
        assertTrue(state.isDraw)
        assertNull(engine.getBestChessMove(state))
        val quiet = chessPosition("7k/8/8/8/8/8/8/R6K w - -")
        val prospective = quiet.copy(halfmoveClock = 99)
        val intent = ChessMove(square("a1"), square("a2"))
        assertTrue(engine.canClaimDrawWith(prospective, intent))
        assertTrue(engine.claimDrawWith(prospective, intent).isDraw)
        assertEquals(prospective.board, engine.claimDrawWith(prospective, intent).board)
        assertTrue(play(prospective, "a1", "a2").canClaimDraw)
        assertTrue(play(quiet.copy(halfmoveClock = 149), "a1", "a2").isDraw)
        val mate = chessPosition("7k/8/5KQ1/8/8/8/8/8 w - -")
        val matingMove = engine.getBestChessMove(mate.copy(halfmoveClock = 149))!!
        assertEquals(ChessPieceColor.WHITE, engine.makeMove(mate.copy(halfmoveClock = 149), matingMove).winner)
    }

    @Test fun gomokuKeepsImmediateWinsAndBlocks() {
        val engine = GomokuEngine()
        val black = listOf(3, 4, 5, 7, 8).map { 7 to it }
        val white = listOf(2 to 2, 2 to 4, 2 to 6, 4 to 2, 4 to 4)
        val board = List(15) { row -> List(15) { col ->
            when (row to col) { in black -> Piece.BLACK; in white -> Piece.WHITE; else -> Piece.NONE }
        } }
        for (difficulty in Difficulty.entries) {
            assertEquals(7 to 6, engine.getBestMove(board, Piece.BLACK, difficulty))
            assertEquals(7 to 6, engine.getBestMove(board, Piece.WHITE, difficulty))
        }
        val draw = List(15) { r -> List(15) { c -> if ((r + 2 * c) % 4 < 2) Piece.BLACK else Piece.WHITE } }
        assertTrue((0..224).none { engine.checkWin(draw, it / 15, it % 15, draw[it / 15][it % 15]) })
        assertNull(engine.getBestMove(draw, Piece.WHITE, Difficulty.EASY))
        val almostFull = draw.mapIndexed { r, row -> row.mapIndexed { c, piece -> if (r == 0 && c == 0) Piece.NONE else piece } }
        val finish = engine.playMove(GomokuState(board = almostFull), 0, 0)
        assertTrue(finish.isDraw)
        assertSame(finish, engine.playMove(finish, 0, 1))
        val opening = engine.playMove(GomokuState(), 7, 7)
        val reply = engine.getBestMove(opening.board, Piece.WHITE, Difficulty.EASY)!!
        assertEquals(Piece.NONE, opening.board[reply.first][reply.second])
    }

    @Test fun puzzleHintsHaveCompleteRoutes() {
        val engine = NumPuzzleEngine()
        var board = listOf(7, 1, 3, 2, 4, 8, 6, 5, 0)
        repeat(16) {
            val hint = engine.getHint(board, 3)!!
            board = engine.move(board, hint, 3)!!
        }
        assertTrue(engine.isComplete(board))
        assertNull(engine.getHint(board, 3))
        assertNull(engine.getHint(listOf(2, 1, 3, 4, 5, 6, 7, 8, 0), 3))
        val random = Random(111)
        for (size in 4..5) repeat(32) {
            val puzzle = engine.newPuzzle(size, random)
            val original = puzzle.board
            assertFalse(engine.isComplete(original))
            val plan = engine.findPlan(original, size, puzzle.solution)
            assertTrue(plan.isNotEmpty() && plan.size <= puzzle.solution.size)
            assertTrue(engine.isComplete(plan.fold(original) { current, move -> engine.move(current, move, size)!! }))
            assertTrue(engine.isComplete(puzzle.solution.fold(original) { current, move -> engine.move(current, move, size)!! }))
        }
    }

    @Test fun sudokuGeneratesUniquePuzzles() {
        val random = Random(113)
        val logic = SudokuLogic()
        for (difficulty in SudokuDifficulty.entries) repeat(25) {
            val state = logic.generateGame(difficulty, random)
            val flat = state.grid.flatten()
            val clues = flat.map { it.userInput }.toIntArray()
            assertEquals(1, countSolutions(clues))
            assertEquals(difficulty.emptyCells, clues.count { it == 0 })
            assertEquals(difficulty.ordinal, logic.strategyTier(clues))
            for (line in 0..8) {
                val digits = (1..9).toSet()
                assertEquals(digits, (0..8).map { flat[line * 9 + it].value }.toSet())
                assertEquals(digits, (0..8).map { flat[it * 9 + line].value }.toSet())
                assertEquals(digits, (0..8).map { flat[(line / 3 * 3 + it / 3) * 9 + line % 3 * 3 + it % 3].value }.toSet())
            }
            val i = flat.indexOfFirst { !it.isFixed }
            val cell = logic.selectCell(state, i / 9, i % 9)
            assertEquals(0, logic.handleInput(cell, flat[i].value).errors)
        }
    }

    private fun countSolutions(board: IntArray): Int {
        val index = board.indexOf(0)
        if (index < 0) return 1
        val row = index / 9
        val col = index % 9
        val top = row / 3 * 3
        val left = col / 3 * 3
        var count = 0
        for (digit in 1..9) {
            if ((0..8).any { board[row * 9 + it] == digit || board[it * 9 + col] == digit ||
                    board[(top + it / 3) * 9 + left + it % 3] == digit }) continue
            board[index] = digit
            count += countSolutions(board)
            board[index] = 0
            if (count >= 2) break
        }
        return count
    }

    @Test fun vocabDoesNotRepeatEquivalentChoices() {
        val manager = VocabManager()
        val words = listOf(Word(" apple ", "苹果"), Word("APPLE", "苹果树"), Word("pear", "梨"),
            Word("plum", "李子"), Word("peach", "桃"), Word("another", "梨"))
        val bank = manager.prepareQuiz(words)
        val random = Random(115)
        repeat(300) {
            val quiz = manager.generateQuiz(bank, random = random)
            assertEquals(4, quiz.options.toSet().size)
            assertTrue(quiz.currentQuizWord!!.definition in quiz.options)
            if (quiz.currentQuizWord.word.trim().equals("apple", true)) {
                assertEquals(1, quiz.options.count { it in listOf("苹果", "苹果树") })
            }
        }
        assertTrue(manager.generateQuiz(List(4) { Word("w" + it, "same") }).options.isEmpty())
        assertEquals("apple", manager.parseTxtContent("apple | n.  苹果", "test").single().word)
    }

    @Test fun schulteUsesTheSameFinishTimeForDisplayAndRecord() {
        var clock = 100L
        val logic = SchulteLogic { clock }
        for (size in 3..6) {
            val start = logic.startNewGame(size, 400L)
            assertEquals((1..size * size).toList(), start.numbers.sorted())
            assertEquals(1, logic.handleNumberClick(start, 2).nextNumber)
            clock += 150
            val finish = (1..size * size).fold(start, logic::handleNumberClick)
            assertEquals(SchulteGameState.FINISHED, finish.gameState)
            assertEquals(150L, finish.bestTime)
            assertEquals(finish.bestTime, logic.elapsed(finish))
            assertSame(finish, logic.handleNumberClick(finish, 1))
        }
    }
}
