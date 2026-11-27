package com.gamecollection.games.numpuzzle

import kotlin.math.abs
import kotlin.random.Random

data class NumPuzzleState(
    val board: List<Int> = (1..15).toList() + listOf(0),
    val size: Int = 4,
    val moves: Int = 0,
    val isSolved: Boolean = false,
    val startTime: Long = 0,
    val currentTime: Long = 0,
    val solution: List<Int> = emptyList(),
    val searched: Boolean = false,
    val hintIndex: Int? = null
)


class NumPuzzleEngine {
    fun shuffle(size: Int): List<Int> = newPuzzle(size).board

    fun newPuzzle(size: Int, random: Random = Random.Default): NumPuzzleState {
        require(size in 3..5)
        val target = List(size * size) { (it + 1) % (size * size) }
        if (size == 3) {
            var board: List<Int>
            do {
                board = target.shuffled(random)
            } while (!isSolvable(board, size) || isComplete(board))
            return NumPuzzleState(board = board, size = size)
        }
        val graph = neighbors(size)
        val steps = if (size == 4) 35 else 55
        var best = NumPuzzleState(board = target, size = size)
        var bestDistance = -1
        repeat(8) {
            val board = target.toMutableList()
            val visited = hashSetOf(target)
            val path = ArrayList<Int>(steps)
            var blank = board.lastIndex
            for (step in 0 until steps) {
                val choices = graph[blank].filter { next ->
                    swap(board, blank, next)
                    val unseen = board !in visited
                    swap(board, blank, next)
                    unseen
                }
                if (choices.isEmpty()) break
                val next = choices.random(random)
                path.add(blank)
                swap(board, blank, next)
                visited.add(board.toList())
                blank = next
            }
            val distance = board.indices.sumOf { i ->
                if (board[i] == 0) 0 else distance(i, board[i] - 1, size)
            }
            if (distance > bestDistance) {
                best = NumPuzzleState(board = board, size = size, solution = path.asReversed().toList())
                bestDistance = distance
                if (distance >= if (size == 4) 18 else 28) return best
            }
        }
        return best
    }

    private fun isSolvable(board: List<Int>, size: Int): Boolean {
        var inversions = 0
        for (i in board.indices) {
            if (board[i] == 0) continue
            for (j in i + 1 until board.size) if (board[j] != 0 && board[i] > board[j]) inversions++
        }
        return if (size % 2 != 0) inversions % 2 == 0
        else (inversions + size - board.indexOf(0) / size) % 2 == 1
    }

    fun isComplete(board: List<Int>): Boolean =
        board.isNotEmpty() && board.last() == 0 && (0 until board.lastIndex).all { board[it] == it + 1 }

    fun move(board: List<Int>, index: Int, size: Int): List<Int>? {
        if (size !in 3..5 || board.size != size * size) return null
        val empty = board.indexOf(0)
        if (empty < 0 || index !in board.indices || distance(empty, index, size) != 1) return null
        return board.toMutableList().apply { swap(this, empty, index) }
    }

    fun getHint(board: List<Int>, size: Int): Int? =
        if (size == 3 && valid(board, size)) exactHint(board) else findPlan(board, size).firstOrNull()

    fun findPlan(board: List<Int>, size: Int, known: List<Int> = emptyList(), checkCancelled: () -> Unit = {}): List<Int> {
        if (!valid(board, size) || isComplete(board)) return emptyList()
        checkCancelled()
        if (size == 3) return listOfNotNull(exactHint(board, checkCancelled))
        if (known.isEmpty() && !isSolvable(board, size)) return emptyList()
        return IdaSearch(board.toIntArray(), size, checkCancelled).find(known.size.takeIf { it > 0 }?.coerceAtMost(81) ?: 81) ?: known
    }

    private fun valid(board: List<Int>, size: Int): Boolean {
        if (size !in 3..5 || board.size != size * size) return false
        var seen = 0
        for (tile in board) {
            if (tile !in board.indices || seen and (1 shl tile) != 0) return false
            seen = seen or (1 shl tile)
        }
        return true
    }

    private fun exactHint(board: List<Int>, checkCancelled: () -> Unit = {}): Int? {
        val table = exactDistances
        checkCancelled()
        var packed = 0L
        for (i in board.indices) packed = packed or (board[i].toLong() shl (4 * i))
        val current = table[rank(packed)].toInt()
        if (current <= 0) return null
        val zero = board.indexOf(0)
        return smallGraph[zero].first { table[rank(swapPacked(packed, zero, it))].toInt() == current - 1 }
    }

    private class IdaSearch(private val board: IntArray, private val size: Int, private val checkCancelled: () -> Unit) {
        private val graph = neighbors(size)
        private val manhattan = Array(board.size) { tile ->
            IntArray(board.size) { square -> if (tile == 0) 0 else distance(square, tile - 1, size) }
        }
        private val path = IntArray(81)
        private val line = IntArray(size)
        private val lis = IntArray(size)
        private val infinity = Int.MAX_VALUE
        private var visited = 0
        private var exhausted = false
        private var found = 0

        fun find(upper: Int): List<Int>? {
            val zero = board.indexOf(0)
            val base = board.indices.sumOf { manhattan[board[it]][it] }
            var bound = base + conflicts()
            while (bound < upper && !exhausted) {
                val next = visit(zero, -1, 0, base, bound)
                if (next == 0) return path.take(found)
                bound = next
            }
            return null
        }

        private fun visit(zero: Int, previous: Int, depth: Int, base: Int, bound: Int): Int {
            visited++
            if (visited and 255 == 0) checkCancelled()
            if (visited >= if (size == 4) 40_000 else 12_000) {
                exhausted = true
                return infinity
            }
            if (base == 0) {
                if (depth > bound) return depth
                found = depth
                return 0
            }
            val estimate = depth + base + conflicts()
            if (estimate > bound) return estimate
            var nextBound = infinity
            for (next in graph[zero]) {
                if (next == previous) continue
                val tile = board[next]
                board[zero] = tile
                board[next] = 0
                path[depth] = next
                val result = visit(next, zero, depth + 1, base + manhattan[tile][zero] - manhattan[tile][next], bound)
                board[next] = tile
                board[zero] = 0
                if (result == 0 || exhausted) return result
                nextBound = minOf(nextBound, result)
            }
            return nextBound
        }

        private fun conflicts(): Int {
            var count = 0
            for (axis in 0..1) for (fixed in 0 until size) {
                var length = 0
                for (i in 0 until size) {
                    val tile = board[if (axis == 0) fixed * size + i else i * size + fixed] - 1
                    if (tile < 0) continue
                    val targetLine = if (axis == 0) tile / size else tile % size
                    if (targetLine == fixed) line[length++] = if (axis == 0) tile % size else tile / size
                }
                var longest = 0
                for (i in 0 until length) {
                    var best = 1
                    for (j in 0 until i) if (line[j] < line[i]) best = maxOf(best, lis[j] + 1)
                    lis[i] = best
                    longest = maxOf(longest, best)
                }
                count += length - longest
            }
            return 2 * count
        }
    }

    private companion object {
        private val smallGraph = neighbors(3)
        private val exactDistances by lazy {
            val distances = ByteArray(362_880) { -1 }
            val queue = LongArray(181_440)
            var goal = 0L
            for (i in 0..7) goal = goal or ((i + 1L) shl (4 * i))
            queue[0] = goal
            distances[rank(goal)] = 0
            var head = 0
            var tail = 1
            while (head < tail) {
                val board = queue[head++]
                val nextDistance = (distances[rank(board)] + 1).toByte()
                var zero = 0
                while (board ushr (4 * zero) and 15L != 0L) zero++
                for (next in smallGraph[zero]) {
                    val child = swapPacked(board, zero, next)
                    val key = rank(child)
                    if (distances[key] >= 0) continue
                    distances[key] = nextDistance
                    queue[tail++] = child
                }
            }
            distances
        }

        private fun rank(board: Long): Int {
            var result = 0
            var used = 0
            for (i in 0..8) {
                val tile = (board ushr (i * 4) and 15L).toInt()
                val smaller = Integer.bitCount(((1 shl tile) - 1) and used.inv())
                result = result * (9 - i) + smaller
                used = used or (1 shl tile)
            }
            return result
        }

        private fun swapPacked(board: Long, zero: Int, next: Int): Long {
            val tile = board ushr (next * 4) and 15L
            return board xor (tile shl (next * 4)) xor (tile shl (zero * 4))
        }

        private fun neighbors(size: Int): Array<IntArray> = Array(size * size) { i ->
            listOf(i - size, i + size, i - 1, i + 1)
                .filter { it in 0 until size * size && distance(i, it, size) == 1 }.toIntArray()
        }

        private fun distance(first: Int, second: Int, size: Int): Int =
            abs(first / size - second / size) + abs(first % size - second % size)

        private fun swap(board: MutableList<Int>, first: Int, second: Int) {
            val value = board[first]
            board[first] = board[second]
            board[second] = value
        }
    }
}
