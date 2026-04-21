package com.gamecollection.games.gomoku

import kotlin.math.max
import kotlin.math.min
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
    val isVsAI: Boolean = true,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val aiPiece: Piece = Piece.WHITE,
    val history: List<List<List<Piece>>> = emptyList(),
    val moveHistory: List<Pair<Int, Int>> = emptyList()
)

class GomokuEngine {
    private val BOARD_SIZE = 15
    private val WIN_SCORE = 100000000
    
    private val random = Random(System.currentTimeMillis())
    private val zobristTable = Array(BOARD_SIZE * BOARD_SIZE) { LongArray(3) { random.nextLong() } }
    private val sideToMoveHash = random.nextLong()
    private var currentHash: Long = 0L

    private val TT_SIZE = 1 shl 20 
    private val ttKeys = LongArray(TT_SIZE)
    private val ttScores = IntArray(TT_SIZE)
    private val ttDepths = IntArray(TT_SIZE)
    private val ttFlags = IntArray(TT_SIZE) 

    private var startTime = 0L
    private val TIME_LIMIT = 4000L 
    private var isTimeOut = false

    fun checkWin(board: List<List<Piece>>, row: Int, col: Int, piece: Piece): Boolean {
        val pVal = if (piece == Piece.BLACK) 1 else 2
        val b = IntArray(BOARD_SIZE * BOARD_SIZE)
        for (r in 0 until BOARD_SIZE) for (c in 0 until BOARD_SIZE) {
            b[r * BOARD_SIZE + c] = when (board[r][c]) {
                Piece.NONE -> 0
                Piece.BLACK -> 1
                Piece.WHITE -> 2
            }
        }
        return checkWinArray(b, row * BOARD_SIZE + col, pVal)
    }

    fun getBestMove(board: List<List<Piece>>, aiPiece: Piece, difficulty: Difficulty): Pair<Int, Int>? {
        val boardArray = IntArray(BOARD_SIZE * BOARD_SIZE)
        currentHash = 0L
        var piecesCount = 0
        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                val p = when (board[r][c]) {
                    Piece.NONE -> 0
                    Piece.BLACK -> 1
                    Piece.WHITE -> 2
                }
                boardArray[r * BOARD_SIZE + c] = p
                if (p != 0) {
                    piecesCount++
                    currentHash = currentHash xor zobristTable[r * BOARD_SIZE + c][p]
                }
            }
        }
        
        val aiVal = if (aiPiece == Piece.BLACK) 1 else 2
        val playerVal = if (aiPiece == Piece.BLACK) 2 else 1
        
        if (piecesCount == 0) return 7 to 7
        
        startTime = System.currentTimeMillis()
        isTimeOut = false
        
        var bestMove = -1
        val moveScores = mutableMapOf<Int, Int>()

        for (d in 1..difficulty.depth) {
            val candidates = getCandidates(boardArray, aiVal, playerVal)
            if (candidates.isEmpty()) break
            
            var alpha = -WIN_SCORE * 10
            val beta = WIN_SCORE * 10
            var currentBest = -1

            for (move in candidates) {
                boardArray[move] = aiVal
                currentHash = currentHash xor zobristTable[move][aiVal] xor sideToMoveHash
                
                val score = if (checkWinArray(boardArray, move, aiVal)) {
                    WIN_SCORE + d
                } else {
                    -minimax(boardArray, d - 1, -beta, -alpha, playerVal, aiVal)
                }
                
                boardArray[move] = 0
                currentHash = currentHash xor zobristTable[move][aiVal] xor sideToMoveHash
                
                moveScores[move] = score
                if (score > alpha) {
                    alpha = score
                    currentBest = move
                }
                if (System.currentTimeMillis() - startTime > TIME_LIMIT) {
                    isTimeOut = true; break
                }
            }
            if (isTimeOut && bestMove != -1) break
            if (currentBest != -1) bestMove = currentBest
            if (alpha >= WIN_SCORE) break 
        }

        if (bestMove == -1) {
            val fallback = getCandidates(boardArray, aiVal, playerVal)
            return if (fallback.isNotEmpty()) (fallback[0] / BOARD_SIZE) to (fallback[0] % BOARD_SIZE) else null
        }
        
        return (bestMove / BOARD_SIZE) to (bestMove % BOARD_SIZE)
    }

    private fun minimax(board: IntArray, depth: Int, alpha: Int, beta: Int, turn: Int, other: Int): Int {
        if (System.currentTimeMillis() - startTime > TIME_LIMIT) { isTimeOut = true; return 0 }

        val ttIdx = (currentHash and (TT_SIZE - 1).toLong()).toInt()
        if (ttKeys[ttIdx] == currentHash && ttDepths[ttIdx] >= depth) {
            val flag = ttFlags[ttIdx]; val score = ttScores[ttIdx]
            if (flag == 0) return score
            if (flag == 1 && score <= alpha) return alpha
            if (flag == 2 && score >= beta) return beta
        }

        if (depth == 0) return evaluateBoard(board, turn, other)

        val candidates = getCandidates(board, turn, other)
        if (candidates.isEmpty()) return 0

        var curAlpha = alpha
        var bestScore = -WIN_SCORE * 10
        var ttFlag = 1

        for (move in candidates) {
            board[move] = turn
            currentHash = currentHash xor zobristTable[move][turn] xor sideToMoveHash
            
            val score = if (checkWinArray(board, move, turn)) {
                WIN_SCORE + depth
            } else {
                -minimax(board, depth - 1, -beta, -curAlpha, other, turn)
            }
            
            board[move] = 0
            currentHash = currentHash xor zobristTable[move][turn] xor sideToMoveHash

            if (score >= beta) {
                ttKeys[ttIdx] = currentHash; ttScores[ttIdx] = score; ttDepths[ttIdx] = depth; ttFlags[ttIdx] = 2
                return score
            }
            if (score > bestScore) {
                bestScore = score
                if (score > curAlpha) {
                    curAlpha = score
                    ttFlag = 0
                }
            }
        }

        ttKeys[ttIdx] = currentHash; ttScores[ttIdx] = bestScore; ttDepths[ttIdx] = depth; ttFlags[ttIdx] = ttFlag
        return bestScore
    }

    private fun getCandidates(board: IntArray, turn: Int, other: Int): List<Int> {
        val moves = mutableListOf<Int>()
        for (i in board.indices) {
            if (board[i] == 0 && hasNeighbor(board, i)) {
                moves.add(i)
            }
        }
        
        return moves.map { pos ->
            // Heuristic: weight opponent threat much higher to ensure blocking
            val myScore = scorePoint(board, pos, turn)
            val oppScore = scorePoint(board, pos, other)
            
            // If opponent has a huge threat, this point MUST be considered
            pos to (myScore + oppScore * 1.5)
        }.sortedByDescending { it.second }.take(15).map { it.first }
    }

    private fun hasNeighbor(board: IntArray, pos: Int): Boolean {
        val r = pos / BOARD_SIZE; val c = pos % BOARD_SIZE
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val nr = r + dr; val nc = c + dc
            if (nr in 0 until BOARD_SIZE && nc in 0 until BOARD_SIZE && board[nr * BOARD_SIZE + nc] != 0) return true
        }
        return false
    }

    private fun checkWinArray(board: IntArray, pos: Int, p: Int): Boolean {
        val r = pos / BOARD_SIZE; val c = pos % BOARD_SIZE
        val dirs = arrayOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
        for ((dr, dc) in dirs) {
            var count = 1
            var nr = r + dr; var nc = c + dc
            while (nr in 0 until BOARD_SIZE && nc in 0 until BOARD_SIZE && board[nr * BOARD_SIZE + nc] == p) {
                count++; nr += dr; nc += dc
            }
            nr = r - dr; nc = c - dc
            while (nr in 0 until BOARD_SIZE && nc in 0 until BOARD_SIZE && board[nr * BOARD_SIZE + nc] == p) {
                count++; nr -= dr; nc -= dc
            }
            if (count >= 5) return true
        }
        return false
    }

    private fun evaluateBoard(board: IntArray, turn: Int, other: Int): Int {
        return evaluatePlayer(board, turn) - (evaluatePlayer(board, other) * 2.0).toInt()
    }

    private fun evaluatePlayer(board: IntArray, p: Int): Int {
        var score = 0
        val dirs = arrayOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                if (board[r * BOARD_SIZE + c] != p) continue
                for ((dr, dc) in dirs) {
                    // Start of sequence
                    val pr = r - dr; val pc = c - dc
                    if (pr in 0 until BOARD_SIZE && pc in 0 until BOARD_SIZE && board[pr * BOARD_SIZE + pc] == p) continue
                    
                    var count = 0; var nr = r; var nc = c
                    while (nr in 0 until BOARD_SIZE && nc in 0 until BOARD_SIZE && board[nr * BOARD_SIZE + nc] == p) {
                        count++; nr += dr; nc += dc
                    }
                    
                    var blocked = 0
                    if (pr !in 0 until BOARD_SIZE || pc !in 0 until BOARD_SIZE || board[pr * BOARD_SIZE + pc] != 0) blocked++
                    if (nr !in 0 until BOARD_SIZE || nc !in 0 until BOARD_SIZE || board[nr * BOARD_SIZE + nc] != 0) blocked++
                    
                    if (blocked == 2 && count < 5) continue
                    
                    score += when (count) {
                        5 -> 10000000
                        4 -> if (blocked == 0) 1000000 else 50000
                        3 -> if (blocked == 0) 50000 else 5000
                        2 -> if (blocked == 0) 5000 else 500
                        else -> 10
                    }
                }
            }
        }
        return score
    }

    private fun scorePoint(board: IntArray, pos: Int, p: Int): Int {
        val r = pos / BOARD_SIZE; val c = pos % BOARD_SIZE
        var total = 0
        val dirs = arrayOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
        for ((dr, dc) in dirs) {
            var count = 1; var blocked = 0
            
            var nr = r + dr; var nc = c + dc
            while (nr in 0 until BOARD_SIZE && nc in 0 until BOARD_SIZE && board[nr * BOARD_SIZE + nc] == p) {
                count++; nr += dr; nc += dc
            }
            if (nr !in 0 until BOARD_SIZE || nc !in 0 until BOARD_SIZE || board[nr * BOARD_SIZE + nc] != 0) blocked++
            
            nr = r - dr; nc = c - dc
            while (nr in 0 until BOARD_SIZE && nc in 0 until BOARD_SIZE && board[nr * BOARD_SIZE + nc] == p) {
                count++; nr -= dr; nc -= dc
            }
            if (nr !in 0 until BOARD_SIZE || nc !in 0 until BOARD_SIZE || board[nr * BOARD_SIZE + nc] != 0) blocked++
            
            total += when (count) {
                5 -> 10000000
                4 -> if (blocked == 0) 1000000 else 100000
                3 -> if (blocked == 0) 100000 else 10000
                2 -> if (blocked == 0) 10000 else 1000
                else -> 10
            }
        }
        return total
    }
}
