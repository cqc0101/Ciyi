@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.cqc

import com.gamecollection.games.vocab.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import kotlin.io.encoding.Base64

class MizuFirebaseTest {
    private val config = MizuFirebaseConfig("demo-mizu-gamecollection", "web-api-key")
    private val uid = "word-account"
    private val firstRevision = "2026-11-27T03:00:00.123456Z"
    private val nextRevision = "2026-11-27T03:00:01.123456Z"
    private val sample = """{
      "Appearance":{"Theme":"pink","Scale":0.9,"FutureValue":true},
      "Display":{"Visible":[0,7],"WordRows":4},
      "Todos":[{"Id":"task","Text":"保留待办","Completed":false}],
      "Words":[{"Word":"Apple","Meaning":"原释义","sourceId":"legacy"}],
      "Future":{"Field":7}
    }"""

    @Test fun acceptsTheWebAndDesktopFirebaseConfig() {
        val pasted = """const firebaseConfig = {
          apiKey: 'web-api-key',
          authDomain: 'demo-mizu-gamecollection.firebaseapp.com',
          projectId: 'demo-mizu-gamecollection',
          appId: '1:123:web:456'
        };"""
        val parsed = MizuFirebaseConfig.parse(pasted)
        assertEquals(config.projectId, parsed.projectId)
        assertEquals(config.apiKey, MizuFirebaseConfig.parse(parsed.asJson().toString()).apiKey)
        assertThrows(MizuSyncException::class.java) {
            MizuFirebaseConfig.parse("""{"projectId":"demo-mizu-gamecollection","apiKey":"web-api-key","private_key":"example"}""")
        }
        assertThrows(MizuSyncException::class.java) {
            MizuFirebaseConfig.parse(pasted + """const other = {projectId:'another-project',apiKey:'different-key'};""")
        }
    }

    @Test fun importsMizuExportsAndPreservesNonWordFields() {
        val imported = VocabManager().parseImportedContent(
            """{"Words":[{"Word":"apple","Meaning":"新释义"},{"Word":"梨","Meaning":""},{"Word":"PEAR","Meaning":"梨"},{"Word":"pear","Meaning":"重复"}]}""",
            "words.JSON", null
        )
        assertEquals(4, imported.size)
        val merged = MizuFirebaseProtocol.mergePersonal(sample, imported)
        assertEquals(2, merged.added)
        val payload = checkNotNull(merged.payload)
        val result = JSONObject(payload)
        val before = JSONObject(sample)
        for (field in listOf("Appearance", "Display", "Todos", "Future")) {
            assertEquals(before.get(field).toString(), result.get(field).toString())
        }
        assertEquals("legacy", result.getJSONArray("Words").getJSONObject(0).getString("sourceId"))
        assertEquals(listOf("原释义", "", "梨"), merged.book.words.map { it.definition })
        assertEquals(payload, MizuFirebaseProtocol.decodePayload(MizuFirebaseProtocol.encodeFields(payload)))
        assertEquals(0, MizuFirebaseProtocol.mergePersonal(payload, imported).added)
    }

    @Test fun editsOnlyTheSelectedWebCustomBook() {
        val input = """[{"id":"custom-first","name":"旅行","words":[{"Word":"rail","Meaning":"铁路"}],"meta":"preserve"},
          {"id":"custom-second","name":"阅读","words":[{"Word":"book","Meaning":"书"}]}]"""
        val result = MizuFirebaseProtocol.mergeCustom(input, "custom-second", listOf(Word("novel", "小说")))
        val output = JSONArray(result.payload)
        assertEquals(JSONArray(input).getJSONObject(0).toString(), output.getJSONObject(0).toString())
        assertEquals(listOf("book", "novel"), result.book.words.map { it.word })
        assertThrows(MizuSyncException::class.java) { MizuFirebaseProtocol.mergeCustom(input, "custom-missing", emptyList()) }
        assertThrows(MizuSyncException::class.java) {
            MizuFirebaseProtocol.mergePersonal(sample, listOf(Word("tree", "a".repeat(201))))
        }
        assertThrows(MizuSyncException::class.java) {
            MizuFirebaseProtocol.mergePersonal(sample, List(1_501) { Word("tree" + it, "树") })
        }
        assertThrows(MizuSyncException::class.java) {
            MizuFirebaseProtocol.decodePayload(MizuFirebaseProtocol.encodeFields(sample)
                .put("schemaVersion", JSONObject().put("integerValue", "2")))
        }
    }

    @Test fun usesAccountPathAndRetriesAConcurrentUpdateAgainstTheLatestDocument() {
        var reads = 0
        var writes = 0
        val concurrent = MizuFirebaseProtocol.mergePersonal(sample, listOf(Word("web", "网页"))).payload!!
        val access = directAccess()
        val client = MizuFirebaseClient { method, url, body, _, auth ->
            assertEquals(access.token, auth)
            assertTrue(url.contains("projects/" + config.projectId + "/databases/(default)/documents"))
            if (method == "GET") {
                assertTrue(url.endsWith("/mizuSync/$uid"))
                if (reads++ == 0) document(sample, firstRevision) else document(concurrent, nextRevision)
            } else {
                assertTrue(url.endsWith("documents:commit"))
                val write = JSONObject(body).getJSONArray("writes").getJSONObject(0)
                val guard = write.getJSONObject("currentDocument")
                val update = write.getJSONObject("update")
                assertTrue(update.getString("name").endsWith("/mizuSync/$uid"))
                val staged = MizuFirebaseProtocol.decodePayload(update.getJSONObject("fields"))
                if (writes++ == 0) {
                    assertEquals(firstRevision, guard.getString("updateTime"))
                    FirebaseResponse(409, """{"error":{"status":"ABORTED"}}""")
                } else {
                    assertEquals(nextRevision, guard.getString("updateTime"))
                    assertEquals(listOf("Apple", "web", "android"), MizuFirebaseProtocol.personal(staged).words.map { it.word })
                    assertEquals("保留待办", JSONObject(staged).getJSONArray("Todos").getJSONObject(0).getString("Text"))
                    FirebaseResponse(200, "{}")
                }
            }
        }
        assertEquals(1, client.mergeWords(access, "personal", listOf(Word("android", "安卓"))).added)
        assertEquals(2, reads)
        assertEquals(2, writes)
    }

    @Test fun createsAnEmptyAccountWithAnExplicitPreconditionAndSupportsOlderRules() {
        var pendingWrite = true
        val client = MizuFirebaseClient { method, url, body, _, _ ->
            when {
                method == "POST" -> {
                    val write = JSONObject(body).getJSONArray("writes").getJSONObject(0)
                    assertFalse(write.getJSONObject("currentDocument").getBoolean("exists"))
                    val update = write.getJSONObject("update")
                    val payload = MizuFirebaseProtocol.decodePayload(update.getJSONObject("fields"))
                    assertEquals("light", JSONObject(payload).getJSONObject("Appearance").getString("Theme"))
                    pendingWrite = false
                    FirebaseResponse(200, "{}")
                }
                url.contains("/mizuWebBooks/") -> FirebaseResponse(403, """{"error":{"status":"PERMISSION_DENIED"}}""")
                pendingWrite -> FirebaseResponse(404, """{"error":{"message":"Document projects/demo/documents/mizuSync/user not found."}}""")
                else -> document(sample, firstRevision)
            }
        }
        val access = directAccess()
        assertTrue(client.readLibrary(access).books.single().words.isEmpty())
        assertNotNull(client.readLibrary(access).customBooksMessage)
        assertEquals(1, client.mergeWords(access, "personal", listOf(Word("tree", "树"))).added)
    }

    @Test fun emailLoginAndRefreshAreBoundToTheSameFirebaseIdentity() {
        val token = token(config.projectId, uid)
        val client = MizuFirebaseClient { _, url, body, contentType, auth ->
            assertNull(auth)
            if (url.contains("signInWithPassword")) {
                assertEquals("test@example.com", JSONObject(body).getString("email"))
                FirebaseResponse(200, JSONObject().put("localId", uid).put("idToken", token)
                    .put("refreshToken", "refresh+first").put("expiresIn", "3600").toString())
            } else {
                assertTrue(url.startsWith("https://securetoken.googleapis.com/"))
                assertTrue(contentType.startsWith("application/x-www-form-urlencoded"))
                assertTrue(body!!.contains("refresh_token=refresh%2Bfirst"))
                FirebaseResponse(200, JSONObject().put("user_id", uid).put("id_token", token)
                    .put("refresh_token", "refresh-second").put("expires_in", "3600").toString())
            }
        }
        val initial = client.signIn(config, " test@example.com ", "sample-password")
        assertFalse(initial.needsRefresh())
        assertEquals("refresh-second", client.refresh(initial.session).session.refreshToken)
        assertThrows(MizuSyncException::class.java) {
            client.signIn(MizuFirebaseConfig("wrong-project", config.apiKey), "test@example.com", "sample-password")
        }
    }

    private fun directAccess() =
        MizuFirebaseAccess(MizuFirebaseSession(config, "test@example.com", uid, "refresh"), "sample-id-token", Long.MAX_VALUE)

    private fun document(payload: String, revision: String) = FirebaseResponse(200, JSONObject()
        .put("updateTime", revision).put("fields", MizuFirebaseProtocol.encodeFields(payload)).toString())

    private fun token(project: String, userId: String): String {
        val body = JSONObject().put("aud", project).put("iss", "https://securetoken.google.com/$project")
            .put("sub", userId).toString().toByteArray(Charsets.UTF_8)
        return "header." + Base64.UrlSafe.encode(body).trimEnd('=') + ".signature"
    }
}
