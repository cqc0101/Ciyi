package com.gamecollection.games.vocab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Called on Main. Firebase and Keystore operations run on IO. */
internal class MizuVocabSync(
    private val client: MizuFirebaseClient,
    private val store: MizuFirebaseSessionStore
) {
    var session by mutableStateOf<MizuFirebaseSession?>(null)
        private set
    var library by mutableStateOf<MizuCloudLibrary?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    private var access: MizuFirebaseAccess? = null
    private var rememberLogin = false

    suspend fun restoreOrRefresh() = runOperation(keepNotice = true) {
        if (session != null) {
            refreshLibrary()
            return@runOperation
        }
        val saved = withContext(Dispatchers.IO) {
            try {
                store.read()
            } catch (_: Exception) {
                store.clear()
                throw MizuSyncException("本机登录记录无法读取，请重新登录。")
            }
        } ?: return@runOperation
        session = saved
        rememberLogin = true
        refreshLibrary()
    }

    suspend fun signIn(config: String, email: String, password: String, keep: Boolean) = runOperation {
        val identity = withContext(Dispatchers.IO) { client.signIn(MizuFirebaseConfig.parse(config), email, password) }
        access = identity
        session = identity.session
        library = null
        rememberLogin = keep
        val storeWarning = saveSession()
        refreshLibrary()
        notice = storeWarning ?: "已连接 Firebase 并读取云端词本。"
    }

    suspend fun signOut() = runOperation {
        withContext(Dispatchers.IO) { store.clear() }
        rememberLogin = false
        session = null
        access = null
        library = null
        notice = "已退出 Firebase。"
    }

    suspend fun refresh(announce: Boolean = true) = runOperation(keepNotice = !announce) {
        if (session == null) return@runOperation
        refreshLibrary()
        if (announce) notice = "已读取最新云端词本。"
    }

    suspend fun import(bookId: String, words: List<Word>): Boolean = runOperation {
        if (words.isEmpty()) return@runOperation
        val identity = currentAccess()
        val result = withContext(Dispatchers.IO) {
            val context = coroutineContext
            client.mergeWords(identity, bookId, words) { context.ensureActive() }
        }
        val previous = library
        val existing = previous?.books.orEmpty()
        val books = if (existing.any { it.id == result.book.id }) {
            existing.map { if (it.id == result.book.id) result.book else it }
        } else existing + result.book
        library = MizuCloudLibrary(books, previous?.customBooksMessage)
        notice = if (result.added == 0) "云端已有这些词条。"
            else "已合并 " + result.added + " 条词条到「" + result.book.name + "」。"
    }

    private suspend fun refreshLibrary() {
        val identity = currentAccess()
        library = withContext(Dispatchers.IO) { client.readLibrary(identity) }
    }

    private suspend fun currentAccess(): MizuFirebaseAccess {
        val current = access
        if (current != null && !current.needsRefresh()) return current
        val saved = session ?: throw MizuSyncException("请先登录 Firebase。")
        val renewed = withContext(Dispatchers.IO) { client.refresh(saved) }
        access = renewed
        session = renewed.session
        if (rememberLogin) saveSession()?.let { notice = it }
        return renewed
    }

    private suspend fun saveSession(): String? {
        val current = session ?: return null
        val keep = rememberLogin
        return withContext(Dispatchers.IO) {
            try {
                if (keep) store.write(current) else store.clear()
                null
            } catch (_: Exception) {
                "本次登录仍可使用，设备未能更新登录记录。"
            }
        }
    }

    private suspend fun runOperation(keepNotice: Boolean = false, block: suspend () -> Unit): Boolean {
        if (busy) return false
        busy = true
        error = null
        if (!keepNotice) notice = null
        return try {
            block()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: MizuSyncException) {
            error = failure.message
            false
        } catch (_: Exception) {
            error = "Firebase 同步暂时不可用，请重试。"
            false
        } finally {
            busy = false
        }
    }
}
