package com.gamecollection.games.numpuzzle

import java.util.PriorityQueue

data class NumPuzzleState(
    val board: List<Int> = (1..15).toList() + listOf(0),
    val size: Int = 4,
    val moves: Int = 0,
    val isSolved: Boolean = false,
    val startTime: Long = 0,
    val currentTime: Long = 0,
    val history: List<List<Int>> = emptyList(),
    val hintIndex: Int? = null
)

class NumPuzzleEngine {
    fun shuffle(size: Int): List<Int> {
        var board: List<Int>
        do {
            board = (0 until size * size).shuffled()
        } while (!isSolvable(board, size) || isComplete(board))
        return board
    }

    private fun isSolvable(board: List<Int>, size: Int): Boolean {
        val flatBoard = board.filter { it != 0 }
        var inversions = 0
        for (i in flatBoard.indices) {
            for (j in i + 1 until flatBoard.size) {
                if (flatBoard[i] > flatBoard[j]) inversions++
            }
        }

        return if (size % 2 != 0) {
            inversions % 2 == 0
        } else {
            val emptyRowFromBottom = size - (board.indexOf(0) / size)
            if (emptyRowFromBottom % 2 == 0) {
                inversions % 2 != 0
            } else {
                inversions % 2 == 0
            }
        }
    }

    fun isComplete(board: List<Int>): Boolean {
        for (i in 0 until board.size - 1) {
            if (board[i] != i + 1) return false
        }
        return board.last() == 0
    }

    fun move(board: List<Int>, index: Int, size: Int): List<Int>? {
        val emptyIndex = board.indexOf(0)
        val r1 = index / size
        val c1 = index % size
        val r2 = emptyIndex / size
        val c2 = emptyIndex % size

        val isAdjacent = (Math.abs(r1 - r2) == 1 && c1 == c2) || (Math.abs(c1 - c2) == 1 && r1 == r2)
        if (!isAdjacent) return null

        val newBoard = board.toMutableList()
        newBoard[emptyIndex] = board[index]
        newBoard[index] = 0
        return newBoard
    }

    fun getHint(board: List<Int>, size: Int): Int? {
        val target = (1 until size * size).toList() + listOf(0)
        if (board == target) return null

        // Weighted A* to find a solution faster
        val weight = if (size > 3) 2.5 else 1.5
        val queue = PriorityQueue<Node>(compareBy { it.f })
        val visited = mutableSetOf<List<Int>>()
        
        val startH = manhattanDistance(board, size)
        val root = Node(board, 0, startH, null, -1)
        queue.add(root)
        visited.add(board)
        
        var bestNodeSoFar = root
        var count = 0
        val maxNodes = if (size > 3) 8000 else 15000
        
        while (queue.isNotEmpty() && count < maxNodes) {
            val current = queue.poll() ?: break
            
            if (current.board == target) {
                return findFirstMove(current)
            }
            
            if (current.h < bestNodeSoFar.h) {
                bestNodeSoFar = current
            }
            
            count++

            val emptyIndex = current.board.indexOf(0)
            val r = emptyIndex / size
            val c = emptyIndex % size
            
            val moves = mutableListOf<Int>()
            if (r > 0) moves.add(emptyIndex - size)
            if (r < size - 1) moves.add(emptyIndex + size)
            if (c > 0) moves.add(emptyIndex - 1)
            if (c < size - 1) moves.add(emptyIndex + 1)
            
            for (nextMoveIndex in moves) {
                val nextBoard = current.board.toMutableList()
                nextBoard[emptyIndex] = current.board[nextMoveIndex]
                nextBoard[nextMoveIndex] = 0
                
                if (nextBoard !in visited) {
                    visited.add(nextBoard)
                    val h = manhattanDistance(nextBoard, size)
                    queue.add(Node(nextBoard, current.g + 1, h, current, nextMoveIndex, weight))
                }
            }
        }
        
        // If no solution found within limits, return move towards the best state found
        return findFirstMove(bestNodeSoFar)
    }

    private fun findFirstMove(targetNode: Node): Int? {
        var node = targetNode
        if (node.parent == null) return null
        while (node.parent?.parent != null) {
            node = node.parent!!
        }
        return node.moveIndex
    }

    private fun manhattanDistance(board: List<Int>, size: Int): Int {
        var distance = 0
        for (i in board.indices) {
            val value = board[i]
            if (value != 0) {
                val targetR = (value - 1) / size
                val targetC = (value - 1) % size
                val currentR = i / size
                val currentC = i % size
                distance += Math.abs(targetR - currentR) + Math.abs(targetC - currentC)
                
                // Linear Conflict Row
                val row = i / size
                for (nextC in (i % size + 1) until size) {
                    val nextVal = board[row * size + nextC]
                    if (nextVal != 0 && (nextVal - 1) / size == row && (value - 1) / size == row) {
                        if (value > nextVal) distance += 2
                    }
                }
                
                // Linear Conflict Column
                val col = i % size
                for (nextR in (i / size + 1) until size) {
                    val nextVal = board[nextR * size + col]
                    if (nextVal != 0 && (nextVal - 1) % size == col && (value - 1) % size == col) {
                        if (value > nextVal) distance += 2
                    }
                }
            }
        }
        return distance
    }

    private class Node(
        val board: List<Int>,
        val g: Int,
        val h: Int,
        val parent: Node?,
        val moveIndex: Int,
        val weight: Double = 1.0
    ) {
        val f get() = g + (h * weight)
    }
}
