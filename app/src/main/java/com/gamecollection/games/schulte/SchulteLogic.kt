package com.gamecollection.games.schulte

import androidx.compose.runtime.Immutable

enum class SchulteGameState {
    READY, RUNNING, FINISHED
}

@Immutable
data class SchulteState(
    val size: Int = 5,
    val numbers: List<Int> = emptyList(),
    val nextNumber: Int = 1,
    val gameState: SchulteGameState = SchulteGameState.READY,
    val startTime: Long = 0,
    val endTime: Long = 0,
    val lastClickCorrect: Boolean? = null,
    val bestTime: Long = 0
)

class SchulteLogic(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    fun elapsed(state: SchulteState): Long = when (state.gameState) {
        SchulteGameState.READY -> 0
        SchulteGameState.RUNNING -> now() - state.startTime
        SchulteGameState.FINISHED -> state.endTime - state.startTime
    }

    fun generateGrid(size: Int): List<Int> {
        require(size in 3..6)
        val count = size * size
        return (1..count).toList().shuffled()
    }

    fun startNewGame(size: Int, bestTime: Long = 0): SchulteState {
        return SchulteState(
            size = size,
            numbers = generateGrid(size),
            nextNumber = 1,
            gameState = SchulteGameState.RUNNING,
            startTime = now(),
            bestTime = bestTime
        )
    }

    fun handleNumberClick(state: SchulteState, number: Int): SchulteState {
        if (state.gameState != SchulteGameState.RUNNING) return state

        return if (number == state.nextNumber) {
            val next = state.nextNumber + 1
            val maxNumber = state.size * state.size
            if (next > maxNumber) {
                val endTime = now()
                val finalTime = endTime - state.startTime
                val newBest = if (state.bestTime == 0L || finalTime < state.bestTime) finalTime else state.bestTime
                state.copy(
                    nextNumber = next,
                    gameState = SchulteGameState.FINISHED,
                    endTime = endTime,
                    lastClickCorrect = true,
                    bestTime = newBest
                )
            } else {
                state.copy(
                    nextNumber = next,
                    lastClickCorrect = true
                )
            }
        } else {
            state.copy(lastClickCorrect = false)
        }
    }
}
