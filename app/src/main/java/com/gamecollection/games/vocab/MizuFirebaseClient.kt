@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.gamecollection.games.vocab

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.io.encoding.Base64

internal class MizuFirebaseSession(
    val config: MizuFirebaseConfig,
    val email: String,
    val userId: String,
    val refreshToken: String
) {
    init {
        if (email.isBlank() || email.length > 320 || !userIdPattern.matches(userId) ||
            (userId.startsWith("__") && userId.endsWith("__")) ||
            refreshToken.isBlank() || refreshToken.length > 8192) {
            throw MizuSyncException("Firebase 登录响应无效，请重新登录。")
        }
    }

    fun asJson(): JSONObject = config.asJson().put("email", email).put("userId", userId)
        .put("refreshToken", refreshToken)

    companion object {
        private val userIdPattern = Regex("[A-Za-z0-9_-]{1,128}")

        fun decode(json: JSONObject) = MizuFirebaseSession(
            MizuFirebaseConfig.fromJson(json), json.getString("email"), json.getString("userId"),
            json.getString("refreshToken")
        )
    }
}

internal class MizuFirebaseAccess(
    val session: MizuFirebaseSession,
    val token: String,
    private val expiresAtNanos: Long
) {
    fun needsRefresh(nowNanos: Long = System.nanoTime()): Boolean = expiresAtNanos - nowNanos <= 30_000_000_000L
}

internal data class FirebaseResponse(val status: Int, val content: String) {
    val successful: Boolean get() = status in 200..299
}

internal fun interface FirebaseTransport {
    fun request(method: String, url: String, content: String?, contentType: String, idToken: String?): FirebaseResponse
}

internal class MizuFirebaseClient(private val transport: FirebaseTransport = FirebaseHttpsTransport) {
    private companion object {
        const val AUTH_ROOT = "https://identitytoolkit.googleapis.com/v1/"
        const val TOKEN_ROOT = "https://securetoken.googleapis.com/v1/token"
        const val FIRESTORE_ROOT = "https://firestore.googleapis.com/v1/"
        const val JSON = "application/json; charset=UTF-8"
        const val FORM = "application/x-www-form-urlencoded; charset=UTF-8"
        const val MAX_WRITE_ATTEMPTS = 3
    }

    private data class Document(val payload: String, val revision: String)

    fun signIn(config: MizuFirebaseConfig, email: String, password: String): MizuFirebaseAccess {
        val address = email.trim()
        if (address.isEmpty() || address.length > 320 || password.isEmpty()) {
            throw MizuSyncException("请填写 Firebase Auth 的邮箱和密码。")
        }
        val data = JSONObject().put("email", address).put("password", password).put("returnSecureToken", true)
        val response = transport.request("POST", AUTH_ROOT + "accounts:signInWithPassword?key=" + config.apiKey,
            data.toString(), JSON, null)
        val json = response.json()
        if (!response.successful) throw authError(json)
        val session = MizuFirebaseSession(config, address, json.optString("localId"), json.optString("refreshToken"))
        return access(session, json.optString("idToken"), json.optString("expiresIn"))
    }

    fun refresh(session: MizuFirebaseSession): MizuFirebaseAccess {
        val input = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(session.refreshToken, "UTF-8")
        val response = transport.request("POST", "$TOKEN_ROOT?key=" + session.config.apiKey, input, FORM, null)
        val json = response.json()
        if (!response.successful) throw authError(json)
        if (json.optString("user_id") != session.userId) invalidIdentity()
        val renewed = MizuFirebaseSession(session.config, session.email, session.userId, json.optString("refresh_token"))
        return access(renewed, json.optString("id_token"), json.optString("expires_in"))
    }

    fun readLibrary(access: MizuFirebaseAccess): MizuCloudLibrary {
        val personal = MizuFirebaseProtocol.personal(read(access, MizuFirebaseProtocol.SHARED_PATH)?.payload)
        return try {
            MizuCloudLibrary(listOf(personal) + MizuFirebaseProtocol.custom(read(access, MizuFirebaseProtocol.BOOKS_PATH)?.payload))
        } catch (error: MizuSyncException) {
            MizuCloudLibrary(listOf(personal), error.message)
        }
    }

    fun mergeWords(access: MizuFirebaseAccess, bookId: String, incoming: List<Word>, checkActive: () -> Unit = {}): MizuFirebaseProtocol.Merge {
        val personal = bookId == MizuFirebaseProtocol.PERSONAL
        val collection = if (personal) MizuFirebaseProtocol.SHARED_PATH else MizuFirebaseProtocol.BOOKS_PATH
        repeat(MAX_WRITE_ATTEMPTS) {
            checkActive()
            val document = read(access, collection)
            val merge = if (personal) MizuFirebaseProtocol.mergePersonal(document?.payload, incoming)
                else MizuFirebaseProtocol.mergeCustom(document?.payload, bookId, incoming)
            if (merge.added == 0) return merge

            val fields = MizuFirebaseProtocol.encodeFields(checkNotNull(merge.payload))
            val database = database(access.session)
            val guard = if (document == null) JSONObject().put("exists", false)
                else JSONObject().put("updateTime", document.revision)
            val update = JSONObject().put("name", "$database/documents/$collection/" + access.session.userId).put("fields", fields)
            val write = JSONObject().put("update", update).put("currentDocument", guard)
            val input = JSONObject().put("writes", JSONArray().put(write))
            checkActive()
            val response = transport.request("POST", "$FIRESTORE_ROOT$database/documents:commit", input.toString(), JSON, access.token)
            if (response.successful) return merge
            val error = response.json().optJSONObject("error")
            val code = error?.optString("status")
            if (response.status !in listOf(409, 412) &&
                code !in listOf("FAILED_PRECONDITION", "ALREADY_EXISTS", "ABORTED")) {
                throw firestoreError(response, error)
            }
        }
        throw MizuSyncException("云端词本正在更新，请稍后重新同步导入。")
    }

    private fun read(access: MizuFirebaseAccess, collection: String): Document? {
        val path = database(access.session) + "/documents/$collection/" + access.session.userId
        val response = transport.request("GET", FIRESTORE_ROOT + path, null, JSON, access.token)
        val json = response.json()
        if (!response.successful) {
            val error = json.optJSONObject("error")
            if (response.status == 404 && error?.optString("message")?.startsWith("Document ", ignoreCase = true) == true) return null
            throw firestoreError(response, error)
        }
        val revision = json.optString("updateTime")
        val fields = json.optJSONObject("fields")
        if (revision.isEmpty() || fields == null) throw MizuSyncException("云端词本缺少有效的版本信息。")
        return Document(MizuFirebaseProtocol.decodePayload(fields), revision)
    }

    private fun database(session: MizuFirebaseSession) = "projects/" + session.config.projectId + "/databases/(default)"

    private fun access(session: MizuFirebaseSession, token: String, expires: String): MizuFirebaseAccess {
        val parts = token.split('.')
        val lifetime = expires.toLongOrNull()?.takeIf { it in 1..86_400 } ?: invalidIdentity()
        if (parts.size != 3 || token.length > 16_384) invalidIdentity()
        val claims = try {
            val middle = parts[1]
            val padded = middle.padEnd((middle.length + 3) / 4 * 4, '=')
            JSONObject(Base64.UrlSafe.decode(padded).toString(Charsets.UTF_8))
        } catch (_: IllegalArgumentException) {
            invalidIdentity()
        } catch (_: JSONException) {
            invalidIdentity()
        }
        if (claims.optString("aud") != session.config.projectId ||
            claims.optString("iss") != "https://securetoken.google.com/" + session.config.projectId ||
            claims.optString("sub") != session.userId) {
            throw MizuSyncException("Firebase 配置的项目 ID 与账号所属项目不匹配。")
        }
        return MizuFirebaseAccess(session, token, System.nanoTime() + lifetime * 1_000_000_000L)
    }

    private fun invalidIdentity(): Nothing = throw MizuSyncException("Firebase 登录响应无效，请重新登录。")

    private fun FirebaseResponse.json(): JSONObject = try {
        JSONObject(content)
    } catch (_: JSONException) {
        throw MizuSyncException("Firebase 返回了无法识别的响应，请稍后重试。")
    }

    private fun authError(data: JSONObject): MizuSyncException {
        val info = data.optJSONObject("error")
        val reason = (info?.optJSONArray("details")?.optJSONObject(0)?.opt("reason") as? String)
            ?: info?.optString("message")?.substringBefore(' ')
        return MizuSyncException(when (reason) {
            "EMAIL_NOT_FOUND", "INVALID_PASSWORD", "INVALID_LOGIN_CREDENTIALS", "INVALID_EMAIL" ->
                "请核对 Firebase Auth 的邮箱和密码。"
            "OPERATION_NOT_ALLOWED", "PASSWORD_LOGIN_DISABLED" ->
                "请在 Firebase Authentication 中启用电子邮件／密码登录。"
            "API_KEY_INVALID", "API_KEY_SERVICE_BLOCKED", "API_KEY_HTTP_REFERRER_BLOCKED", "PROJECT_NUMBER_MISMATCH" ->
                "请检查网页 Firebase API Key、项目 ID 和 API Key 的来源限制。"
            "INVALID_REFRESH_TOKEN", "TOKEN_EXPIRED", "USER_DISABLED", "USER_NOT_FOUND" ->
                "Firebase 登录已失效或账号不可用，请退出后重新登录。"
            "TOO_MANY_ATTEMPTS_TRY_LATER" -> "Firebase 暂时限制登录请求，请稍后重试。"
            else -> "Firebase 登录失败，请检查项目配置、API Key 限制和账号。"
        })
    }

    private fun firestoreError(response: FirebaseResponse, error: JSONObject?) = MizuSyncException(when {
        response.status == 401 -> "Firebase 登录已失效，请退出后重新登录。"
        response.status == 403 -> "Firestore 拒绝访问，请检查当前项目的 Mizu 词本安全规则。"
        response.status == 404 -> "找不到默认 Firestore 数据库，请检查项目配置。"
        response.status == 429 || error?.optString("status") == "RESOURCE_EXHAUSTED" ->
            "Firestore 请求达到限额，请稍后重试。"
        else -> "Firestore 同步失败，请稍后重试。"
    })
}

internal object FirebaseHttpsTransport : FirebaseTransport {
    private const val RESPONSE_LIMIT = 2 * 1024 * 1024

    override fun request(method: String, url: String, content: String?, contentType: String, idToken: String?): FirebaseResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            if (idToken != null) connection.setRequestProperty("Authorization", "Bearer $idToken")
            if (content != null) {
                val body = content.toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val data = stream?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > RESPONSE_LIMIT) throw MizuSyncException("Firebase 响应超过允许容量。")
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }.orEmpty()
            return FirebaseResponse(status, data)
        } catch (_: IOException) {
            throw MizuSyncException("连接 Firebase 失败，请检查网络后重试。")
        } finally {
            connection.disconnect()
        }
    }
}
