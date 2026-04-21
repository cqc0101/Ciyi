package com.gamecollection.games.chess

import kotlin.math.abs
import kotlin.random.Random

enum class ChessPieceColor { WHITE, BLACK }
enum class ChessPieceType(val value: Int) { 
    PAWN(100), KNIGHT(320), BISHOP(330), ROOK(500), QUEEN(900), KING(20000) 
}

enum class ChessDifficulty(val label: String, val depth: Int) {
    EASY("简单", 2),
    MEDIUM("普通", 4),
    HARD("顶尖", 6)
}

data class ChessPiece(val type: ChessPieceType, val color: ChessPieceColor)
data class ChessPosition(val row: Int, val col: Int)

data class ChessState(
    val board: Map<ChessPosition, ChessPiece> = initialBoard(),
    val currentPlayer: ChessPieceColor = ChessPieceColor.WHITE,
    val selectedPosition: ChessPosition? = null,
    val validMoves: List<ChessPosition> = emptyList(),
    val moveHistory: List<Pair<ChessPosition, ChessPosition>> = emptyList(),
    val isVsAI: Boolean = true,
    val aiColor: ChessPieceColor = ChessPieceColor.BLACK,
    val difficulty: ChessDifficulty = ChessDifficulty.MEDIUM,
    val winner: ChessPieceColor? = null,
    val isCheck: Boolean = false,
    val isThinking: Boolean = false,
    val canCastleKingsideWhite: Boolean = true,
    val canCastleQueensideWhite: Boolean = true,
    val canCastleKingsideBlack: Boolean = true,
    val canCastleQueensideBlack: Boolean = true,
    val enPassantTarget: ChessPosition? = null,
    val isDraw: Boolean = false
)

fun initialBoard(): Map<ChessPosition, ChessPiece> {
    val board = mutableMapOf<ChessPosition, ChessPiece>()
    fun addPieces(row: Int, color: ChessPieceColor) {
        val types = listOf(ChessPieceType.ROOK, ChessPieceType.KNIGHT, ChessPieceType.BISHOP, ChessPieceType.QUEEN, ChessPieceType.KING, ChessPieceType.BISHOP, ChessPieceType.KNIGHT, ChessPieceType.ROOK)
        types.forEachIndexed { col, type -> board[ChessPosition(row, col)] = ChessPiece(type, color) }
    }
    addPieces(0, ChessPieceColor.BLACK); for (col in 0..7) board[ChessPosition(1, col)] = ChessPiece(ChessPieceType.PAWN, ChessPieceColor.BLACK)
    addPieces(7, ChessPieceColor.WHITE); for (col in 0..7) board[ChessPosition(6, col)] = ChessPiece(ChessPieceType.PAWN, ChessPieceColor.WHITE)
    return board
}

object Zobrist {
    private val random = Random(42)
    val table = Array(64) { LongArray(13) { random.nextLong() } }
    val sideToMove = random.nextLong()

    fun computeHash(board: IntArray, isWhiteTurn: Boolean): Long {
        var h = if (isWhiteTurn) sideToMove else 0L
        for (i in 0..63) {
            val p = board[i]
            if (p != 0) h = h xor table[i][p]
        }
        return h
    }
}

class ChessEngine {
    private val TT_SIZE = 1 shl 19 // 512K entries
    private val ttKeys = LongArray(TT_SIZE)
    private val ttScores = IntArray(TT_SIZE)
    private val ttDepths = IntArray(TT_SIZE)
    private val ttFlags = IntArray(TT_SIZE)
    private val ttBestMoves = IntArray(TT_SIZE)

    // Killer moves for heuristic
    private val killerMoves = IntArray(128) // (ply * 2) and (ply * 2 + 1)

    private val PIECE_VALS = intArrayOf(0, 100, 320, 330, 500, 900, 20000, 100, 320, 330, 500, 900, 20000)

    private val PAWN_PST = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
         5,  5, 10, 25, 25, 10,  5,  5,
         0,  0,  0, 20, 20,  0,  0,  0,
         5, -5,-10,  0,  0,-10, -5,  5,
         5, 10, 10,-20,-20, 10, 10,  5,
         0,  0,  0,  0,  0,  0,  0,  0
    )
    private val KNIGHT_PST = intArrayOf(
        -50,-40,-30,-30,-30,-30,-40,-50,
        -40,-20,  0,  0,  0,  0,-20,-40,
        -30,  0, 10, 15, 15, 10,  0,-30,
        -30,  5, 15, 20, 20, 15,  5,-30,
        -30,  0, 15, 20, 20, 15,  0,-30,
        -30,  5, 10, 15, 15, 10,  5,-30,
        -40,-20,  0,  5,  5,  0,-20,-40,
        -50,-40,-30,-30,-30,-30,-40,-50
    )
    private val BISHOP_PST = intArrayOf(
        -20,-10,-10,-10,-10,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  5, 10, 10,  5,  0,-10,
        -10,  5,  5, 10, 10,  5,  5,-10,
        -10,  0, 10, 10, 10, 10,  0,-10,
        -10, 10, 10, 10, 10, 10, 10,-10,
        -10,  5,  0,  0,  0,  0,  5,-10,
        -20,-10,-10,-10,-10,-10,-10,-20
    )
    private val ROOK_PST = intArrayOf(
          0,  0,  0,  0,  0,  0,  0,  0,
          5, 10, 10, 10, 10, 10, 10,  5,
         -5,  0,  0,  0,  0,  0,  0, -5,
         -5,  0,  0,  0,  0,  0,  0, -5,
         -5,  0,  0,  0,  0,  0,  0, -5,
         -5,  0,  0,  0,  0,  0,  0, -5,
         -5,  0,  0,  0,  0,  0,  0, -5,
          0,  0,  0,  5,  5,  0,  0,  0
    )
    private val QUEEN_PST = intArrayOf(
        -20,-10,-10, -5, -5,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  5,  5,  5,  5,  0,-10,
         -5,  0,  5,  5,  5,  5,  0, -5,
          0,  0,  5,  5,  5,  5,  0, -5,
        -10,  5,  5,  5,  5,  5,  0,-10,
        -10,  0,  5,  0,  0,  0,  0,-10,
        -20,-10,-10, -5, -5,-10,-10,-20
    )
    private val KING_PST = intArrayOf(
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -20,-30,-30,-40,-40,-30,-30,-20,
        -10,-20,-20,-20,-20,-20,-20,-10,
         20, 20,  0,  0,  0,  0, 20, 20,
         20, 30, 10,  0,  0, 10, 30, 20
    )

    private var nodesEvaluated = 0
    private var stopSearch = false
    private var startTime: Long = 0
    private var timeLimit: Long = 4000
    private val randomGen = Random(System.currentTimeMillis())

    private val HISTORY_SIZE = 64 * 64
    private val historyHeuristic = IntArray(HISTORY_SIZE)

    private fun moveScore(board: IntArray, m: Pair<Int, Int>, ply: Int): Int {
        val v = board[m.second]
        if (v != 0) return PIECE_VALS[v] * 10 - PIECE_VALS[board[m.first]] / 10 + 100000
        return historyHeuristic[(m.first shl 6) or m.second]
    }

    fun getBestMove(state: ChessState): Pair<ChessPosition, ChessPosition>? {
        val board = boardToIntArray(state.board)
        val isWhite = state.currentPlayer == ChessPieceColor.WHITE
        val maxDepth = state.difficulty.depth
        
        nodesEvaluated = 0; stopSearch = false; startTime = System.currentTimeMillis()
        timeLimit = when(state.difficulty) {
            ChessDifficulty.HARD -> 4000
            ChessDifficulty.MEDIUM -> 1500
            else -> 400
        }

        killerMoves.fill(-1)
        historyHeuristic.fill(0)

        val rootHash = Zobrist.computeHash(board, isWhite)
        var lastScore = 0

        // Iterative Deepening
        for (d in 1..maxDepth) {
            // Aspiration Windows
            var alpha = -2000000
            var beta = 2000000
            if (d >= 3) {
                alpha = lastScore - 30
                beta = lastScore + 30
            }

            while (true) {
                val score = search(board, d, alpha, beta, isWhite, rootHash, 0)
                if (stopSearch) break
                
                if (score <= alpha) {
                    alpha = -2000000
                } else if (score >= beta) {
                    beta = 2000000
                } else {
                    lastScore = score
                    break
                }
            }
            if (stopSearch && d > 1) break
        }

        val ttIdx = (rootHash and (TT_SIZE - 1).toLong()).toInt()
        val bestMovePacked = if (ttKeys[ttIdx] == rootHash) ttBestMoves[ttIdx] else -1
        
        if (bestMovePacked != -1) {
            val from = bestMovePacked shr 6
            val to = bestMovePacked and 0x3F
            return ChessPosition(from / 8, from % 8) to ChessPosition(to / 8, to % 8)
        }

        // Fallback
        val rootMoves = generateLegalMoves(board, isWhite)
        if (rootMoves.isEmpty()) return null
        val chosenMove = rootMoves.random(randomGen)
        return ChessPosition(chosenMove.first / 8, chosenMove.first % 8) to ChessPosition(chosenMove.second / 8, chosenMove.second % 8)
    }

    private fun search(board: IntArray, depth: Int, alpha: Int, beta: Int, isWhite: Boolean, hash: Long, ply: Int): Int {
        if (nodesEvaluated % 1024 == 0 && System.currentTimeMillis() - startTime > timeLimit) stopSearch = true
        if (stopSearch) return 0

        val inCheck = isInCheck(board, isWhite)
        
        // Check Extension
        var d = depth
        if (inCheck) d++

        val ttIdx = (hash and (TT_SIZE - 1).toLong()).toInt()
        var ttMove = -1
        if (ttKeys[ttIdx] == hash && ttDepths[ttIdx] >= d) {
            val score = ttScores[ttIdx]
            val flag = ttFlags[ttIdx]
            if (flag == 0) return score
            if (flag == 1 && score <= alpha) return alpha
            if (flag == 2 && score >= beta) return beta
            ttMove = ttBestMoves[ttIdx]
        }

        if (d <= 0) return quiescence(board, alpha, beta, isWhite, hash)

        // Null Move Pruning
        if (d >= 3 && !inCheck && ply > 0) {
            val score = -search(board, d - 1 - 2, -beta, -beta + 1, !isWhite, hash xor Zobrist.sideToMove, ply + 1)
            if (score >= beta) return beta
        }

        nodesEvaluated++
        val moves = mutableListOf<Pair<Int, Int>>()
        for (i in 0..63) if (board[i] != 0 && (board[i] <= 6) == isWhite) generatePseudoMovesForPiece(board, i, moves)

        val sortedMoves = moves.sortedByDescending { move ->
            val packed = (move.first shl 6) or move.second
            when {
                packed == ttMove -> 2000000
                packed == killerMoves[ply * 2] -> 900000
                packed == killerMoves[ply * 2 + 1] -> 800000
                else -> moveScore(board, move, ply)
            }
        }

        var curAlpha = alpha; var bestScore = -2000000; var bestMoveNode = -1; var legalCount = 0
        for (i in sortedMoves.indices) {
            val m = sortedMoves[i]; val p = board[m.first]; val cap = board[m.second]
            board[m.second] = p; board[m.first] = 0
            if (isInCheck(board, isWhite)) { board[m.first] = p; board[m.second] = cap; continue }
            legalCount++
            
            val nHash = hash xor Zobrist.table[m.first][p] xor Zobrist.table[m.second][p] xor (if (cap != 0) Zobrist.table[m.second][cap] else 0L) xor Zobrist.sideToMove
            
            val score = if (i == 0) {
                -search(board, d - 1, -beta, -curAlpha, !isWhite, nHash, ply + 1)
            } else {
                // Late Move Reductions (LMR)
                val reduction = if (d >= 3 && i >= 4 && cap == 0 && !inCheck) 1 else 0
                var s = -search(board, d - 1 - reduction, -curAlpha - 1, -curAlpha, !isWhite, nHash, ply + 1)
                if (s > curAlpha && reduction > 0) s = -search(board, d - 1, -curAlpha - 1, -curAlpha, !isWhite, nHash, ply + 1)
                if (s > curAlpha && s < beta) s = -search(board, d - 1, -beta, -curAlpha, !isWhite, nHash, ply + 1)
                s
            }
            
            board[m.first] = p; board[m.second] = cap

            if (score > bestScore) {
                bestScore = score
                bestMoveNode = (m.first shl 6) or m.second
            }
            if (score > curAlpha) {
                curAlpha = score
                // History Heuristic update
                if (cap == 0) historyHeuristic[(m.first shl 6) or m.second] += d * d
            }
            if (curAlpha >= beta) {
                if (cap == 0) {
                    killerMoves[ply * 2 + 1] = killerMoves[ply * 2]
                    killerMoves[ply * 2] = (m.first shl 6) or m.second
                }
                break
            }
        }

        if (legalCount == 0) return if (inCheck) -100000 + ply else 0
        
        if (!stopSearch) {
            ttKeys[ttIdx] = hash; ttScores[ttIdx] = bestScore; ttDepths[ttIdx] = d
            ttFlags[ttIdx] = if (bestScore <= alpha) 1 else if (bestScore >= beta) 2 else 0
            ttBestMoves[ttIdx] = bestMoveNode
        }
        return bestScore
    }

    private fun quiescence(board: IntArray, alpha: Int, beta: Int, isWhite: Boolean, hash: Long): Int {
        val standPat = evaluate(board, isWhite)
        if (standPat >= beta) return beta
        var curAlpha = if (standPat > alpha) standPat else alpha

        val moves = mutableListOf<Pair<Int, Int>>()
        for (i in 0..63) if (board[i] != 0 && (board[i] <= 6) == isWhite) generatePseudoMovesForPiece(board, i, moves)
        val captures = moves.filter { board[it.second] != 0 }.sortedByDescending { moveScore(board, it, 0) }

        for (m in captures) {
            val p = board[m.first]; val cap = board[m.second]
            board[m.second] = p; board[m.first] = 0
            if (isInCheck(board, isWhite)) { board[m.first] = p; board[m.second] = cap; continue }
            val nHash = hash xor Zobrist.table[m.first][p] xor Zobrist.table[m.second][p] xor Zobrist.table[m.second][cap] xor Zobrist.sideToMove
            val score = -quiescence(board, -beta, -curAlpha, !isWhite, nHash)
            board[m.first] = p; board[m.second] = cap
            if (score >= beta) return beta
            if (score > curAlpha) curAlpha = score
        }
        return curAlpha
    }

    private fun evaluate(board: IntArray, isWhite: Boolean): Int {
        var score = 0
        var whiteMaterial = 0
        var blackMaterial = 0
        var whiteMobility = 0
        var blackMobility = 0
        
        for (i in 0..63) {
            val p = board[i]; if (p == 0) continue
            val white = p <= 6; val type = (if (white) p else p - 6) - 1
            var v = PIECE_VALS[p]
            
            if (white) whiteMaterial += v else blackMaterial += v
            
            val r = i / 8; val c = i % 8
            val idx = if (white) i else (7 - r) * 8 + c
            v += when (type) { 
                0 -> PAWN_PST[idx] 
                1 -> KNIGHT_PST[idx] 
                2 -> BISHOP_PST[idx] 
                3 -> ROOK_PST[idx]
                4 -> QUEEN_PST[idx]
                5 -> KING_PST[idx] 
                else -> 0 
            }
            if (white) score += v else score -= v

            // Simple mobility
            val m = mutableListOf<Pair<Int, Int>>()
            generatePseudoMovesForPiece(board, i, m)
            if (white) whiteMobility += m.size else blackMobility += m.size
        }
        
        score += (whiteMobility - blackMobility) * 2

        // Endgame King PST adjustment (Kings should go to center)
        if (whiteMaterial + blackMaterial < 3000) {
            // Simplified: just reduce king safety penalty or use different PST
            // For now, let's just use the current score
        }

        return (if (isWhite) score else -score) + randomGen.nextInt(10)
    }

    private fun boardToIntArray(map: Map<ChessPosition, ChessPiece>): IntArray {
        val b = IntArray(64)
        map.forEach { (pos, piece) -> b[pos.row * 8 + pos.col] = piece.type.ordinal + 1 + if (piece.color == ChessPieceColor.WHITE) 0 else 6 }
        return b
    }

    private fun generateLegalMoves(board: IntArray, isWhite: Boolean): List<Pair<Int, Int>> {
        val pMoves = mutableListOf<Pair<Int, Int>>()
        for (i in 0..63) if (board[i] != 0 && (board[i] <= 6) == isWhite) generatePseudoMovesForPiece(board, i, pMoves)
        return pMoves.filter { m ->
            val p = board[m.first]; val cap = board[m.second]
            board[m.second] = p; board[m.first] = 0
            val ok = !isInCheck(board, isWhite)
            board[m.first] = p; board[m.second] = cap; ok
        }
    }

    private fun generatePseudoMovesForPiece(board: IntArray, from: Int, moves: MutableList<Pair<Int, Int>>) {
        val p = board[from]; val white = p <= 6; val type = (if (white) p else p - 6) - 1
        val r = from / 8; val c = from % 8
        when (type) {
            0 -> {
                val d = if (white) -1 else 1; val nr = r + d
                if (nr in 0..7) {
                    if (board[nr * 8 + c] == 0) {
                        moves.add(from to (nr * 8 + c))
                        if (r == (if (white) 6 else 1) && board[(r + d + d) * 8 + c] == 0 && board[(r + d) * 8 + c] == 0) moves.add(from to ((r + d + d) * 8 + c))
                    }
                    for (dc in listOf(-1, 1)) {
                        val nc = c + dc
                        if (nc in 0..7 && board[nr * 8 + nc] != 0 && (board[nr * 8 + nc] <= 6) != white) moves.add(from to (nr * 8 + nc))
                    }
                }
            }
            1 -> {
                val off = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                for (o in off) {
                    val nr = r + o.first; val nc = c + o.second
                    if (nr in 0..7 && nc in 0..7 && (board[nr * 8 + nc] == 0 || (board[nr * 8 + nc] <= 6) != white)) moves.add(from to (nr * 8 + nc))
                }
            }
            2 -> addSliding(board, from, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1), moves)
            3 -> addSliding(board, from, listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1), moves)
            4 -> addSliding(board, from, listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, -1 to -1, -1 to 1, 1 to -1, 1 to 1), moves)
            5 -> for (dr in -1..1) for (dc in -1..1) if (dr != 0 || dc != 0) {
                val nr = r + dr; val nc = c + dc
                if (nr in 0..7 && nc in 0..7 && (board[nr * 8 + nc] == 0 || (board[nr * 8 + nc] <= 6) != white)) moves.add(from to (nr * 8 + nc))
            }
        }
    }

    private fun addSliding(board: IntArray, from: Int, dirs: List<Pair<Int, Int>>, moves: MutableList<Pair<Int, Int>>) {
        val white = board[from] <= 6; val r = from / 8; val c = from % 8
        for (d in dirs) {
            var nr = r + d.first; var nc = c + d.second
            while (nr in 0..7 && nc in 0..7) {
                val t = board[nr * 8 + nc]
                if (t == 0) moves.add(from to (nr * 8 + nc)) else { if ((t <= 6) != white) moves.add(from to (nr * 8 + nc)); break }
                nr += d.first; nc += d.second
            }
        }
    }

    private fun isInCheck(board: IntArray, white: Boolean): Boolean {
        val k = if (white) 6 else 12; var kp = -1
        for (i in 0..63) if (board[i] == k) { kp = i; break }
        if (kp == -1) return true
        val r = kp / 8; val c = kp % 8
        val knOff = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        for (o in knOff) {
            val nr = r + o.first; val nc = c + o.second
            if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == (if (white) 8 else 2)) return true
        }
        val pr = r + (if (white) -1 else 1)
        if (pr in 0..7) for (dc in listOf(-1, 1)) {
            val nc = c + dc
            if (nc in 0..7 && board[pr * 8 + nc] == (if (white) 7 else 1)) return true
        }
        val dirs = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, -1 to -1, -1 to 1, 1 to -1, 1 to 1)
        for (i in 0..7) {
            val d = dirs[i]; var nr = r + d.first; var nc = c + d.second; var dist = 1
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr * 8 + nc]
                if (p != 0) {
                    if ((p <= 6) != white) {
                        val t = (if (white) p - 6 else p) - 1
                        if (i < 4 && (t == 3 || t == 4)) return true
                        if (i >= 4 && (t == 2 || t == 4)) return true
                        if (dist == 1 && t == 5) return true
                    }
                    break
                }
                nr += d.first; nc += d.second; dist++
            }
        }
        return false
    }

    fun makeMove(state: ChessState, from: ChessPosition, to: ChessPosition): ChessState {
        val piece = state.board[from] ?: return state
        val newBoard = state.board.toMutableMap()
        
        var canCastleKSW = state.canCastleKingsideWhite
        var canCastleQSW = state.canCastleQueensideWhite
        var canCastleKSB = state.canCastleKingsideBlack
        var canCastleQSB = state.canCastleQueensideBlack
        var enPassantTarget: ChessPosition? = null

        // Handle Castling
        if (piece.type == ChessPieceType.KING) {
            if (piece.color == ChessPieceColor.WHITE) {
                canCastleKSW = false; canCastleQSW = false
                if (from == ChessPosition(7, 4) && to == ChessPosition(7, 6)) {
                    newBoard.remove(ChessPosition(7, 7))?.let { newBoard[ChessPosition(7, 5)] = it }
                } else if (from == ChessPosition(7, 4) && to == ChessPosition(7, 2)) {
                    newBoard.remove(ChessPosition(7, 0))?.let { newBoard[ChessPosition(7, 3)] = it }
                }
            } else {
                canCastleKSB = false; canCastleQSB = false
                if (from == ChessPosition(0, 4) && to == ChessPosition(0, 6)) {
                    newBoard.remove(ChessPosition(0, 7))?.let { newBoard[ChessPosition(0, 5)] = it }
                } else if (from == ChessPosition(0, 4) && to == ChessPosition(0, 2)) {
                    newBoard.remove(ChessPosition(0, 0))?.let { newBoard[ChessPosition(0, 3)] = it }
                }
            }
        }

        // Handle Rook moves (lose castling rights)
        if (piece.type == ChessPieceType.ROOK) {
            if (from == ChessPosition(7, 7)) canCastleKSW = false
            if (from == ChessPosition(7, 0)) canCastleQSW = false
            if (from == ChessPosition(0, 7)) canCastleKSB = false
            if (from == ChessPosition(0, 0)) canCastleQSB = false
        }
        
        // Handle captured Rooks
        if (to == ChessPosition(0, 0)) canCastleQSB = false
        if (to == ChessPosition(0, 7)) canCastleKSB = false
        if (to == ChessPosition(7, 0)) canCastleQSW = false
        if (to == ChessPosition(7, 7)) canCastleKSW = false

        // Handle En Passant capture
        if (piece.type == ChessPieceType.PAWN && to == state.enPassantTarget) {
            newBoard.remove(ChessPosition(from.row, to.col))
        }

        // Handle Pawn double move (set en passant target)
        if (piece.type == ChessPieceType.PAWN && abs(to.row - from.row) == 2) {
            enPassantTarget = ChessPosition((from.row + to.row) / 2, from.col)
        }

        // Move the piece
        newBoard[to] = piece
        newBoard.remove(from)

        // Handle Pawn Promotion (auto-promote to Queen for simplicity or add UI later)
        if (piece.type == ChessPieceType.PAWN && (to.row == 0 || to.row == 7)) {
            newBoard[to] = ChessPiece(ChessPieceType.QUEEN, piece.color)
        }

        val nextPlayer = if (state.currentPlayer == ChessPieceColor.WHITE) ChessPieceColor.BLACK else ChessPieceColor.WHITE
        val boardArr = boardToIntArray(newBoard)
        val isCheck = isInCheck(boardArr, nextPlayer == ChessPieceColor.WHITE)
        
        // Check for checkmate or stalemate
        var hasLegalMoves = false
        val nextState = state.copy(
            board = newBoard,
            currentPlayer = nextPlayer,
            enPassantTarget = enPassantTarget,
            canCastleKingsideWhite = canCastleKSW,
            canCastleQueensideWhite = canCastleQSW,
            canCastleKingsideBlack = canCastleKSB,
            canCastleQueensideBlack = canCastleQSB
        )
        
        outer@for (r in 0..7) {
            for (c in 0..7) {
                val p = newBoard[ChessPosition(r, c)]
                if (p?.color == nextPlayer) {
                    if (getValidMoves(nextState, ChessPosition(r, c)).isNotEmpty()) {
                        hasLegalMoves = true
                        break@outer
                    }
                }
            }
        }

        var winner: ChessPieceColor? = null
        var isDraw = false
        if (!hasLegalMoves) {
            if (isCheck) {
                winner = state.currentPlayer
            } else {
                isDraw = true
            }
        } else {
            // Check for insufficient material (Draw)
            val pieces = newBoard.values
            val whitePieces = pieces.filter { it.color == ChessPieceColor.WHITE }
            val blackPieces = pieces.filter { it.color == ChessPieceColor.BLACK }
            
            isDraw = when {
                whitePieces.size == 1 && blackPieces.size == 1 -> true // King vs King
                whitePieces.size == 1 && blackPieces.size == 2 && blackPieces.any { it.type == ChessPieceType.KNIGHT || it.type == ChessPieceType.BISHOP } -> true
                blackPieces.size == 1 && whitePieces.size == 2 && whitePieces.any { it.type == ChessPieceType.KNIGHT || it.type == ChessPieceType.BISHOP } -> true
                else -> false
            }
        }

        return nextState.copy(
            selectedPosition = null,
            validMoves = emptyList(),
            moveHistory = state.moveHistory + (from to to),
            isCheck = isCheck,
            winner = winner,
            isDraw = isDraw
        )
    }

    fun getValidMoves(state: ChessState, from: ChessPosition): List<ChessPosition> {
        val b = boardToIntArray(state.board)
        val idx = from.row * 8 + from.col
        if (idx !in 0..63) return emptyList()
        val white = b[idx] <= 6
        val moves = mutableListOf<Pair<Int, Int>>()
        
        // Basic moves
        generatePseudoMovesForPiece(b, idx, moves)
        
        // Add Castling
        if (state.board[from]?.type == ChessPieceType.KING) {
            if (white) {
                if (state.canCastleKingsideWhite && b[61] == 0 && b[62] == 0 && !isInCheck(b, true)) {
                    val b1 = b.copyOf(); b1[61] = 6; b1[60] = 0
                    if (!isInCheck(b1, true)) moves.add(idx to 62)
                }
                if (state.canCastleQueensideWhite && b[59] == 0 && b[58] == 0 && b[57] == 0 && !isInCheck(b, true)) {
                    val b1 = b.copyOf(); b1[59] = 6; b1[60] = 0
                    if (!isInCheck(b1, true)) moves.add(idx to 58)
                }
            } else {
                if (state.canCastleKingsideBlack && b[5] == 0 && b[6] == 0 && !isInCheck(b, false)) {
                    val b1 = b.copyOf(); b1[5] = 12; b1[4] = 0
                    if (!isInCheck(b1, false)) moves.add(idx to 6)
                }
                if (state.canCastleQueensideBlack && b[3] == 0 && b[2] == 0 && b[1] == 0 && !isInCheck(b, false)) {
                    val b1 = b.copyOf(); b1[3] = 12; b1[4] = 0
                    if (!isInCheck(b1, false)) moves.add(idx to 2)
                }
            }
        }
        
        // Add En Passant
        if (state.board[from]?.type == ChessPieceType.PAWN) {
            state.enPassantTarget?.let { target ->
                if (abs(target.col - from.col) == 1 && target.row == (if (white) 2 else 5)) {
                    moves.add(idx to (target.row * 8 + target.col))
                }
            }
        }

        return moves.filter { m ->
            val p = b[m.first]; val cap = b[m.second]
            b[m.second] = p; b[m.first] = 0
            
            var enPassantCapture: Int? = null
            if (p == 1 && m.second == state.enPassantTarget?.let { it.row * 8 + it.col } && m.first / 8 == 3) {
                enPassantCapture = 3 * 8 + m.second % 8
            } else if (p == 7 && m.second == state.enPassantTarget?.let { it.row * 8 + it.col } && m.first / 8 == 4) {
                enPassantCapture = 4 * 8 + m.second % 8
            }
            
            val originalCap = if (enPassantCapture != null) b[enPassantCapture] else null
            if (enPassantCapture != null) b[enPassantCapture] = 0
            
            val ok = !isInCheck(b, white)
            
            if (enPassantCapture != null) b[enPassantCapture] = originalCap!!
            b[m.first] = p; b[m.second] = cap; ok
        }.map { ChessPosition(it.second / 8, it.second % 8) }
    }
}
