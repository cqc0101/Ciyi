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
    val isDraw: Boolean = false,
    val halfmoveClock: Int = 0,
    val positionHistory: List<Long> = emptyList(),
    val canClaimDraw: Boolean = false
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

data class ChessMove(
    val from: ChessPosition,
    val to: ChessPosition,
    val promotion: ChessPieceType? = null
)

private object PositionKeys {
    private val random = Random(42)
    val pieces = Array(64) { LongArray(13) { random.nextLong() } }
    val side = random.nextLong()
    val castling = LongArray(16) { random.nextLong() }
    val enPassantFile = LongArray(8) { random.nextLong() }
}

class ChessEngine {
    private class Position(
        val board: IntArray,
        var white: Boolean,
        var rights: Int,
        var enPassant: Int,
        var halfmoves: Int
    )

    private data class Move(val from: Int, val to: Int, val promotion: Int = 0)
    private data class Undo(val piece: Int, val captured: Int, val rights: Int, val enPassant: Int, val halfmoves: Int)
    private class SearchStopped : RuntimeException()
    private val pawnFiles = intArrayOf(-1, 1)
    private val knightOffsets = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
    private val rookDirections = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val bishopDirections = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val queenDirections = rookDirections + bishopDirections
    private val cornerRights = IntArray(64).apply { this[63] = 1; this[56] = 2; this[7] = 4; this[0] = 8 }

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


    fun getBestMove(state: ChessState): Pair<ChessPosition, ChessPosition>? =
        getBestChessMove(state)?.let { it.from to it.to }

    fun getBestChessMove(state: ChessState, checkCancelled: () -> Unit = {}): ChessMove? {
        if (state.isDraw || state.winner != null) return null
        checkCancelled()
        val position = toPosition(state)
        val deadline = System.nanoTime() + when (state.difficulty) {
            ChessDifficulty.EASY -> 400_000_000L
            ChessDifficulty.MEDIUM -> 1_500_000_000L
            ChessDifficulty.HARD -> 4_000_000_000L
        }
        val moves = legalMoves(position)
        if (moves.size <= 1) return moves.firstOrNull()?.toChessMove()
        val repetitions = (state.positionHistory.ifEmpty { listOf(positionKey(position)) }).groupingBy { it }.eachCount().toMutableMap()
        return Search(deadline, checkCancelled, repetitions).best(position, moves, state.difficulty.depth).toChessMove()
    }

    fun getLegalMoves(state: ChessState): List<ChessMove> =
        legalMoves(toPosition(state)).map { it.toChessMove() }

    fun getValidMoves(state: ChessState, from: ChessPosition): List<ChessPosition> {
        if (from.row !in 0..7 || from.col !in 0..7 || state.isDraw || state.winner != null) return emptyList()
        return legalMoves(toPosition(state), from.index()).map { it.to.position() }.distinct()
    }

    fun makeMove(state: ChessState, from: ChessPosition, to: ChessPosition): ChessState =
        makeMove(state, ChessMove(from, to))

    fun makeMove(state: ChessState, move: ChessMove): ChessState {
        if (state.isDraw || state.winner != null || move.from.row !in 0..7 || move.from.col !in 0..7 ||
            move.to.row !in 0..7 || move.to.col !in 0..7) return state
        val position = toPosition(state)
        val requestedPromotion = move.promotion?.let { it.ordinal + 1 }
        val legal = legalMoves(position, move.from.index()).firstOrNull {
            it.to == move.to.index() && it.promotion == (requestedPromotion ?: if (it.promotion == 0) 0 else 5)
        } ?: return state
        val history = state.positionHistory.ifEmpty { listOf(positionKey(position)) }
        apply(position, legal)
        val key = positionKey(position)
        val newHistory = history + key
        val repetitions = newHistory.count { it == key }
        val check = isInCheck(position.board, position.white)
        val noMoves = !hasLegalMove(position)
        val winner = state.currentPlayer.takeIf { noMoves && check }
        val draw = winner == null && (noMoves || deadMaterial(position.board) || repetitions >= 5 || position.halfmoves >= 150)
        val newBoard = buildMap {
            position.board.forEachIndexed { index, value ->
                if (value != 0) put(index.position(), ChessPiece(ChessPieceType.entries[(value - 1) % 6],
                    if (value <= 6) ChessPieceColor.WHITE else ChessPieceColor.BLACK))
            }
        }
        return state.copy(
            board = newBoard, currentPlayer = if (position.white) ChessPieceColor.WHITE else ChessPieceColor.BLACK,
            canCastleKingsideWhite = position.rights and 1 != 0, canCastleQueensideWhite = position.rights and 2 != 0,
            canCastleKingsideBlack = position.rights and 4 != 0, canCastleQueensideBlack = position.rights and 8 != 0,
            enPassantTarget = position.enPassant.takeIf { it >= 0 }?.position(), halfmoveClock = position.halfmoves,
            selectedPosition = null, validMoves = emptyList(), moveHistory = state.moveHistory + (move.from to move.to),
            winner = winner, isCheck = check, isDraw = draw, positionHistory = newHistory,
            canClaimDraw = winner == null && !draw && (repetitions >= 3 || position.halfmoves >= 100)
        )
    }

    fun claimDraw(state: ChessState): ChessState =
        if (state.canClaimDraw) state.copy(isDraw = true, canClaimDraw = false, isThinking = false) else state

    fun canClaimDrawWith(state: ChessState, move: ChessMove): Boolean {
        if (state.isDraw || state.winner != null) return false
        if (state.halfmoveClock < 99 && !hasRepeatedPosition(state.positionHistory)) return false
        val after = makeMove(state, move)
        return after !== state && (after.canClaimDraw || (after.isDraw &&
            (after.halfmoveClock >= 100 || after.positionHistory.count { it == after.positionHistory.last() } >= 3)))
    }

    fun claimDrawWith(state: ChessState, move: ChessMove): ChessState =
        if (canClaimDrawWith(state, move)) {
            state.copy(isDraw = true, canClaimDraw = false, isThinking = false,
                selectedPosition = null, validMoves = emptyList())
        } else state

    private fun hasRepeatedPosition(history: List<Long>): Boolean {
        val seen = HashSet<Long>()
        for (key in history) if (!seen.add(key)) return true
        return false
    }

    private fun ChessPosition.index() = row * 8 + col
    private fun Int.position() = ChessPosition(this / 8, this % 8)
    private fun Move.toChessMove() = ChessMove(from.position(), to.position(),
        if (promotion == 0) null else ChessPieceType.entries[promotion - 1])

    private fun toPosition(state: ChessState): Position {
        val board = IntArray(64)
        for ((square, piece) in state.board) {
            board[square.index()] = piece.type.ordinal + if (piece.color == ChessPieceColor.WHITE) 1 else 7
        }
        var rights = 0
        if (state.canCastleKingsideWhite) rights = rights or 1
        if (state.canCastleQueensideWhite) rights = rights or 2
        if (state.canCastleKingsideBlack) rights = rights or 4
        if (state.canCastleQueensideBlack) rights = rights or 8
        return Position(board, state.currentPlayer == ChessPieceColor.WHITE, rights, state.enPassantTarget?.index() ?: -1, state.halfmoveClock)
    }

    private fun legalMoves(position: Position, onlyFrom: Int? = null, capturesOnly: Boolean = false, firstOnly: Boolean = false): List<Move> {
        val board = position.board
        val white = position.white
        val pairs = ArrayList<Pair<Int, Int>>(40)
        for (from in if (onlyFrom == null) 0..63 else onlyFrom..onlyFrom) {
            val piece = board[from]
            if (piece == 0 || (piece <= 6) != white) continue
            generatePseudoMovesForPiece(board, from, pairs)
            if (canEnPassant(position, from)) pairs.add(from to position.enPassant)
        }
        val home = if (white) 60 else 4
        val king = if (white) 6 else 12
        val rook = king - 2
        val rights = if (white) position.rights else position.rights shr 2
        if (!capturesOnly && (onlyFrom == null || onlyFrom == home) && rights and 3 != 0 &&
            board[home] == king && !isAttacked(board, home, white)) {
            if (rights and 1 != 0 && board[home + 3] == rook && board[home + 1] == 0 && board[home + 2] == 0 &&
                !isAttacked(board, home + 1, white)) pairs.add(home to home + 2)
            if (rights and 2 != 0 && board[home - 4] == rook && board[home - 1] == 0 && board[home - 2] == 0 &&
                board[home - 3] == 0 && !isAttacked(board, home - 1, white)) pairs.add(home to home - 2)
        }
        val result = ArrayList<Move>(pairs.size)
        val enemyKing = if (white) 12 else 6
        for ((from, to) in pairs) {
            if (board[to] == enemyKing) continue
            val pawn = board[from] == 1 || board[from] == 7
            val promotes = pawn && (to < 8 || to >= 56)
            if (capturesOnly && board[to] == 0 && !(pawn && to == position.enPassant) && !promotes) continue
            val move = Move(from, to, if (promotes) 5 else 0)
            val undo = apply(position, move)
            val legal = !isInCheck(board, white)
            unapply(position, move, undo)
            if (!legal) continue
            result.add(move)
            if (firstOnly) return result
            if (promotes) for (type in 2..4) result.add(move.copy(promotion = type))
        }
        return result
    }

    private fun hasLegalMove(position: Position): Boolean {
        for (square in position.board.indices) {
            val piece = position.board[square]
            if (piece != 0 && (piece <= 6) == position.white && legalMoves(position, square, firstOnly = true).isNotEmpty()) {
                return true
            }
        }
        return false
    }

    private fun canEnPassant(position: Position, from: Int): Boolean {
        val board = position.board
        val to = position.enPassant
        if (to !in board.indices || board[to] != 0) return false
        val white = position.white
        return board[from] == (if (white) 1 else 7) && from / 8 == (if (white) 3 else 4) &&
            to / 8 == (if (white) 2 else 5) && abs(from % 8 - to % 8) == 1 &&
            board[(from / 8) * 8 + to % 8] == (if (white) 7 else 1)
    }

    private fun captureSquare(position: Position, move: Move, piece: Int): Int =
        if ((piece == 1 || piece == 7) && move.to == position.enPassant && position.board[move.to] == 0)
            move.from / 8 * 8 + move.to % 8 else move.to

    private fun apply(position: Position, move: Move): Undo {
        val board = position.board
        val piece = board[move.from]
        val capturedAt = captureSquare(position, move, piece)
        val captured = board[capturedAt]
        val undo = Undo(piece, captured, position.rights, position.enPassant, position.halfmoves)
        board[capturedAt] = 0
        board[move.from] = 0
        board[move.to] = if (move.promotion == 0) piece else move.promotion + if (position.white) 0 else 6
        if (piece == 6 || piece == 12) {
            position.rights = position.rights and (if (position.white) 12 else 3)
            if (abs(move.from - move.to) == 2) {
                val kingSide = move.to > move.from
                val rookAt = move.from + if (kingSide) 3 else -4
                val rookTo = move.from + if (kingSide) 1 else -1
                board[rookTo] = board[rookAt]
                board[rookAt] = 0
            }
        }
        position.rights = position.rights and (cornerRights[move.from] or cornerRights[move.to]).inv()
        val pawn = piece == 1 || piece == 7
        position.enPassant = if (pawn && abs(move.from - move.to) == 16) (move.from + move.to) / 2 else -1
        position.halfmoves = if (pawn || captured != 0) 0 else position.halfmoves + 1
        position.white = !position.white
        return undo
    }

    private fun unapply(position: Position, move: Move, undo: Undo) {
        val board = position.board
        position.white = !position.white
        position.rights = undo.rights
        position.enPassant = undo.enPassant
        position.halfmoves = undo.halfmoves
        board[move.from] = undo.piece
        board[move.to] = 0
        board[captureSquare(position, move, undo.piece)] = undo.captured
        if ((undo.piece == 6 || undo.piece == 12) && abs(move.from - move.to) == 2) {
            val kingSide = move.to > move.from
            val rookAt = move.from + if (kingSide) 3 else -4
            val rookTo = move.from + if (kingSide) 1 else -1
            board[rookAt] = board[rookTo]
            board[rookTo] = 0
        }
    }

    private fun positionKey(position: Position): Long {
        var key = PositionKeys.castling[position.rights] xor if (position.white) PositionKeys.side else 0L
        val board = position.board
        for (i in board.indices) if (board[i] != 0) key = key xor PositionKeys.pieces[i][board[i]]
        val target = position.enPassant
        if (target >= 0) {
            val white = position.white
            val row = if (white) 3 else 4
            for (offset in pawnFiles) {
                val col = target % 8 + offset
                val from = row * 8 + col
                if (col !in 0..7 || !canEnPassant(position, from)) continue
                val move = Move(from, target)
                val undo = apply(position, move)
                val legal = !isInCheck(board, white)
                unapply(position, move, undo)
                if (legal) return key xor PositionKeys.enPassantFile[target % 8]
            }
        }
        return key
    }

    private fun deadMaterial(board: IntArray): Boolean {
        var knights = 0
        var bishops = 0
        var bishopColors = 0
        for (square in board.indices) {
            when (board[square]) {
                0, 6, 12 -> Unit
                2, 8 -> knights++
                3, 9 -> {
                    bishops++
                    bishopColors = bishopColors or (1 shl ((square / 8 + square % 8) and 1))
                }
                else -> return false
            }
        }
        return knights + bishops <= 1 || (knights == 0 && bishopColors != 3)
    }

    private fun evaluate(position: Position): Int {
        var score = 0
        var material = 0
        for (p in position.board) if (p != 6 && p != 12) material += PIECE_VALS[p]
        for ((i, p) in position.board.withIndex()) {
            if (p == 0) continue
            val white = p <= 6
            val idx = if (white) i else i xor 56
            val positional = when ((p - 1) % 6) {
                0 -> PAWN_PST[idx]
                1 -> KNIGHT_PST[idx]
                2 -> BISHOP_PST[idx]
                3 -> ROOK_PST[idx]
                4 -> QUEEN_PST[idx]
                else -> if (material > 2600) KING_PST[idx] else 28 -
                    4 * (abs(2 * (i / 8) - 7) + abs(2 * (i % 8) - 7))
            }
            val value = PIECE_VALS[p] + positional
            score += if (white) value else -value
        }
        return if (position.white) score else -score
    }

    private inner class Search(
        private val deadline: Long,
        private val checkCancelled: () -> Unit,
        private val repetitions: MutableMap<Long, Int>
    ) {
        private val mate = 100_000
        private val preferred = HashMap<Long, Move>()
        private var node = 0

        fun best(position: Position, moves: List<Move>, maxDepth: Int): Move {
            var best = moves.first()
            try {
                for (depth in 1..maxDepth) {
                    var alpha = -mate
                    var candidate = best
                    for (move in ordered(position, moves, best)) {
                        val value = descend(position, move) { key -> -search(position, key, depth - 1, -mate, -alpha, 1) }
                        if (value > alpha) {
                            alpha = value
                            candidate = move
                        }
                    }
                    best = candidate
                    if (alpha >= mate - depth) break
                }
            } catch (_: SearchStopped) {
                // Preserve the last completed root iteration.
            }
            return best
        }

        private fun search(position: Position, key: Long, depth: Int, alpha: Int, beta: Int, ply: Int): Int {
            if (node++ and 31 == 0) {
                checkCancelled()
                if (System.nanoTime() - deadline >= 0) throw SearchStopped()
            }
            val check = isInCheck(position.board, position.white)
            val repeats = repetitions[key] ?: 0
            if (repeats >= 5 || position.halfmoves >= 150 || deadMaterial(position.board)) {
                if (check && !hasLegalMove(position)) return -mate + ply
                return 0
            }
            val canClaim = repeats >= 3 || position.halfmoves >= 100
            val quiet = depth <= 0
            var best = if (canClaim) maxOf(alpha, 0) else alpha
            if (quiet && !check) {
                best = maxOf(best, evaluate(position))
                if (best >= beta) return if (hasLegalMove(position)) best else 0
            }
            val moves = legalMoves(position, capturesOnly = quiet && !check)
            if (moves.isEmpty()) {
                if (check) return -mate + ply
                if (!quiet || !hasLegalMove(position)) return 0
            }
            if (best >= beta) return best
            if (ply >= 24) return if (canClaim) maxOf(0, evaluate(position)) else evaluate(position)
            for ((index, move) in ordered(position, moves, preferred[key]).withIndex()) {
                val value = descend(position, move) { next ->
                    if (index == 0 || quiet) {
                        -search(position, next, depth - 1, -beta, -best, ply + 1)
                    } else {
                        val probe = -search(position, next, depth - 1, -best - 1, -best, ply + 1)
                        if (probe <= best || probe >= beta) probe
                        else -search(position, next, depth - 1, -beta, -best, ply + 1)
                    }
                }
                if (value > best) {
                    best = value
                    if (preferred.size < 32_768) preferred[key] = move
                }
                if (best >= beta) return best
            }
            return best
        }

        private inline fun descend(position: Position, move: Move, block: (Long) -> Int): Int {
            val undo = apply(position, move)
            val key = positionKey(position)
            val previous = repetitions[key] ?: 0
            repetitions[key] = previous + 1
            return try {
                block(key)
            } finally {
                if (previous == 0) repetitions.remove(key) else repetitions[key] = previous
                unapply(position, move, undo)
            }
        }

        private fun ordered(position: Position, moves: List<Move>, first: Move?): List<Move> =
            moves.sortedByDescending { move ->
                if (move == first) 1_000_000 else {
                    val attacker = position.board[move.from]
                    val captured = position.board[captureSquare(position, move, attacker)]
                    val gain = PIECE_VALS[captured] + PIECE_VALS[move.promotion]
                    if (gain == 0) 0 else gain * 16 - PIECE_VALS[attacker]
                }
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
                    for (dc in pawnFiles) {
                        val nc = c + dc
                        if (nc in 0..7 && board[nr * 8 + nc] != 0 && (board[nr * 8 + nc] <= 6) != white) moves.add(from to (nr * 8 + nc))
                    }
                }
            }
            1 -> {
                val off = knightOffsets
                for (o in off) {
                    val nr = r + o.first; val nc = c + o.second
                    if (nr in 0..7 && nc in 0..7 && (board[nr * 8 + nc] == 0 || (board[nr * 8 + nc] <= 6) != white)) moves.add(from to (nr * 8 + nc))
                }
            }
            2 -> addSliding(board, from, bishopDirections, moves)
            3 -> addSliding(board, from, rookDirections, moves)
            4 -> addSliding(board, from, queenDirections, moves)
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
        val kp = board.indexOf(if (white) 6 else 12)
        return kp < 0 || isAttacked(board, kp, white)
    }

    private fun isAttacked(board: IntArray, square: Int, white: Boolean): Boolean {
        val r = square / 8; val c = square % 8
        val knOff = knightOffsets
        for (o in knOff) {
            val nr = r + o.first; val nc = c + o.second
            if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == (if (white) 8 else 2)) return true
        }
        val pr = r + (if (white) -1 else 1)
        if (pr in 0..7) for (dc in pawnFiles) {
            val nc = c + dc
            if (nc in 0..7 && board[pr * 8 + nc] == (if (white) 7 else 1)) return true
        }
        val dirs = queenDirections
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

}
