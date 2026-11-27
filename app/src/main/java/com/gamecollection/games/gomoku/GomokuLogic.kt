package com.gamecollection.games.gomoku

import kotlin.random.Random

enum class Piece { NONE, BLACK, WHITE }

enum class Difficulty(val label: String, val depth: Int) {
    EASY("简单", 2),
    MEDIUM("中等", 4),
    HARD("困难", 6)
}

data class GomokuState(
    val board: List<List<Piece>> = List(15) { List(15) { Piece.NONE } },
    val currentPlayer: Piece = Piece.BLACK,
    val winner: Piece? = null,
    val lastMove: Pair<Int, Int>? = null,
    val pendingMove: Pair<Int, Int>? = null,
    val isDraw: Boolean = false,
    val isVsAI: Boolean = true,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val aiPiece: Piece = Piece.WHITE,
    val history: List<List<List<Piece>>> = emptyList(),
    val moveHistory: List<Pair<Int, Int>> = emptyList()
)


class GomokuEngine {
    private val boardSize = 15
    private val count = boardSize * boardSize
    private val win = 1_000_000
    private val directions = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
    private val neighbors = Array(count) { point ->
        val row = point / boardSize
        val col = point % boardSize
        buildList {
            for (r in maxOf(0, row - 1)..minOf(boardSize - 1, row + 1)) {
                for (c in maxOf(0, col - 1)..minOf(boardSize - 1, col + 1)) {
                    if (r != row || c != col) add(r * boardSize + c)
                }
            }
        }.toIntArray()
    }
    private val rays = Array(count) { point ->
        Array(8) { index ->
            val (dr, dc) = directions[index / 2]
            val sign = if (index % 2 == 0) 1 else -1
            var r = point / boardSize + dr * sign
            var c = point % boardSize + dc * sign
            buildList {
                while (r in 0 until boardSize && c in 0 until boardSize) {
                    add(r * boardSize + c)
                    r += dr * sign
                    c += dc * sign
                }
            }.toIntArray()
        }
    }
    private val keys = Random(41).let { random -> Array(count) { LongArray(3) { random.nextLong() } } }
    private val side = Random(42).nextLong()
    private class SearchStopped : RuntimeException()
    private data class Candidate(val point: Int, val score: Int)
    private data class Choices(val points: List<Int>, val win: Boolean = false, val forced: Boolean = false)
    private data class Entry(val depth: Int, val value: Int, val bound: Int, val point: Int)

    fun checkWin(board: List<List<Piece>>, row: Int, col: Int, piece: Piece): Boolean {
        if (piece == Piece.NONE || row !in 0 until boardSize || col !in 0 until boardSize || board[row][col] != piece) return false
        for (ray in 0..3) {
            var length = 1
            for (i in 2 * ray..2 * ray + 1) {
                for (p in rays[row * boardSize + col][i]) {
                    if (board[p / boardSize][p % boardSize] != piece) break
                    length++
                }
            }
            if (length >= 5) return true
        }
        return false
    }

    fun playMove(state: GomokuState, row: Int, col: Int): GomokuState {
        if (state.winner != null || state.isDraw || row !in 0 until boardSize || col !in 0 until boardSize ||
            state.board[row][col] != Piece.NONE) return state
        val active = state.currentPlayer
        val board = state.board.toMutableList()
        board[row] = board[row].toMutableList().apply { this[col] = active }
        val winner = active.takeIf { checkWin(board, row, col, active) }
        return state.copy(
            board = board,
            currentPlayer = if (active == Piece.BLACK) Piece.WHITE else Piece.BLACK,
            winner = winner,
            isDraw = winner == null && board.none { Piece.NONE in it },
            lastMove = row to col,
            pendingMove = null,
            history = state.history + listOf(state.board),
            moveHistory = state.moveHistory + (row to col)
        )
    }

    fun getBestMove(board: List<List<Piece>>, aiPiece: Piece, difficulty: Difficulty, checkCancelled: () -> Unit = {}): Pair<Int, Int>? {
        if (aiPiece == Piece.NONE) return null
        checkCancelled()
        val cells = IntArray(count) { board[it / boardSize][it % boardSize].ordinal }
        val occupied = cells.count { it != 0 }
        if (occupied == 0) return 7 to 7
        if (occupied == count) return null
        return Search(cells, occupied, checkCancelled, difficulty).best(aiPiece.ordinal).let { it / boardSize to it % boardSize }
    }

    private inner class Search(
        private val board: IntArray,
        private var occupied: Int,
        private val checkCancelled: () -> Unit,
        private val difficulty: Difficulty
    ) {
        private val limit = System.nanoTime() + when (difficulty) {
            Difficulty.EASY -> 400_000_000L
            Difficulty.MEDIUM -> 1_500_000_000L
            Difficulty.HARD -> 4_000_000_000L
        }
        private val near = IntArray(count)
        private var hash = 0L
        private var visits = 0
        private val table = HashMap<Long, Entry>()

        init {
            for (p in board.indices) {
                val color = board[p]
                if (color == 0) continue
                hash = hash xor keys[p][color]
                for (q in neighbors[p]) near[q]++
            }
        }

        fun best(turn: Int): Int {
            val root = choices(turn)
            var best = root.points.first()
            if (root.win || root.points.size == 1) return best
            try {
                for (depth in 1..difficulty.depth) {
                    var alpha = -win
                    var chosen = best
                    for (point in withFirst(root.points, best)) {
                        val score = play(point, turn) { -search(3 - turn, depth - 1, -win, -alpha, 1) }
                        if (score > alpha) {
                            chosen = point
                            alpha = score
                        }
                    }
                    best = chosen
                    if (alpha >= win - depth) break
                }
            } catch (_: SearchStopped) {
                // The last completed depth supplies the move.
            }
            return best
        }

        private fun search(turn: Int, depth: Int, alpha: Int, beta: Int, ply: Int): Int {
            if (visits++ and 15 == 0) {
                checkCancelled()
                if (System.nanoTime() - limit >= 0) throw SearchStopped()
            }
            if (occupied == count) return 0
            val key = hash xor if (turn == 1) side else 0L
            val entry = table[key]
            if (depth > 0 && entry != null && entry.depth >= depth) {
                val score = when {
                    entry.value >= win - 100 -> entry.value - ply
                    entry.value <= -win + 100 -> entry.value + ply
                    else -> entry.value
                }
                if (entry.bound == 0 || (entry.bound < 0 && score <= alpha) || (entry.bound > 0 && score >= beta)) return score
            }
            val candidates = choices(turn, tacticalOnly = depth <= 0)
            if (candidates.win) return win - ply
            if (candidates.forced && candidates.points.size > 1) return -win + ply + 1
            if (depth <= 0 && (!candidates.forced || ply >= 12)) return evaluate(turn)
            var best = -win
            var first = candidates.points.first()
            for (point in withFirst(candidates.points, entry?.point)) {
                val value = play(point, turn) { -search(3 - turn, depth - 1, -beta, -maxOf(best, alpha), ply + 1) }
                if (value > best) {
                    best = value
                    first = point
                }
                if (best >= beta) break
            }
            if (depth > 0 && (table.size < 32_768 || entry != null)) {
                val bound = if (best <= alpha) -1 else if (best >= beta) 1 else 0
                val stored = when {
                    best >= win - 100 -> best + ply
                    best <= -win + 100 -> best - ply
                    else -> best
                }
                if (entry == null || depth >= entry.depth) table[key] = Entry(depth, stored, bound, first)
            }
            return best
        }

        private inline fun play(point: Int, turn: Int, block: () -> Int): Int {
            board[point] = turn
            hash = hash xor keys[point][turn]
            occupied++
            for (other in neighbors[point]) near[other]++
            return try {
                block()
            } finally {
                for (other in neighbors[point]) near[other]--
                occupied--
                hash = hash xor keys[point][turn]
                board[point] = 0
            }
        }

        private fun choices(turn: Int, tacticalOnly: Boolean = false): Choices {
            val block = ArrayList<Int>(2)
            val ordinary = ArrayList<Candidate>()
            for (point in board.indices) {
                if (board[point] != 0 || near[point] == 0) continue
                val attack = pattern(point, turn)
                if (attack == win) return Choices(listOf(point), win = true)
                val defense = pattern(point, 3 - turn)
                if (defense == win) block.add(point)
                else if (!tacticalOnly && block.isEmpty()) ordinary.add(Candidate(point, 2 * attack + 3 * defense))
            }
            if (block.isNotEmpty()) return Choices(block, forced = true)
            if (tacticalOnly) return Choices(emptyList())
            return Choices(ordinary.sortedByDescending { it.score }.take(15).map { it.point })
        }

        private fun pattern(point: Int, color: Int): Int {
            var total = 0
            for (axis in 0..3) {
                val left = rays[point][axis * 2]
                val right = rays[point][axis * 2 + 1]
                var a = 0
                var b = 0
                while (a < left.size && board[left[a]] == color) a++
                while (b < right.size && board[right[b]] == color) b++
                val length = 1 + a + b
                if (length >= 5) return win
                val leftOpen = a < left.size && board[left[a]] == 0
                val rightOpen = b < right.size && board[right[b]] == 0
                val opens = (if (leftOpen) 1 else 0) + (if (rightOpen) 1 else 0)
                total += when (length) {
                    4 -> if (opens == 2) 16_000 else if (opens == 1) 2_000 else 0
                    3 -> if (opens == 2) 900 else if (opens == 1) 100 else 0
                    2 -> if (opens == 2) 70 else if (opens == 1) 12 else 0
                    else -> opens
                }
                if (leftOpen && a + 1 < left.size && board[left[a + 1]] == color) total += 30 * length
                if (rightOpen && b + 1 < right.size && board[right[b + 1]] == color) total += 30 * length
            }
            return total
        }

        private fun evaluate(turn: Int): Int {
            var score = 0
            var ownBest = 0
            var opponentBest = 0
            for (point in board.indices) {
                if (board[point] != 0 || near[point] == 0) continue
                val own = pattern(point, turn).coerceAtMost(20_000)
                val other = pattern(point, 3 - turn).coerceAtMost(20_000)
                score += own - other
                ownBest = maxOf(ownBest, own)
                opponentBest = maxOf(opponentBest, other)
            }
            return (score / 4 + 2 * (ownBest - opponentBest)).coerceIn(-win / 2, win / 2)
        }

        private fun withFirst(points: List<Int>, first: Int?): List<Int> =
            if (first == null || points.firstOrNull() == first || first !in points) points else listOf(first) + points.filter { it != first }
    }
}
