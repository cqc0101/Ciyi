package com.gamecollection.core

/**
 * 联机功能预留接口
 */
interface NetworkBridge {
    fun sendMove(move: String)
    fun onMoveReceived(callback: (String) -> Unit)
    fun isOnline(): Boolean
}

/**
 * 默认离线实现
 */
class OfflineBridge : NetworkBridge {
    override fun sendMove(move: String) {}
    override fun onMoveReceived(callback: (String) -> Unit) {}
    override fun isOnline(): Boolean = false
}
