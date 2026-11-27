package com.cqc

import com.cqc.ui.theme.MizuTheme
import com.cqc.update.CiyiUpdater
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CiyiUpdateTest {
    private val digest = "sha256:" + "ab".repeat(32)

    @Test fun usesMizuThemeKeysAndDefaultsToLight() {
        assertEquals(listOf("light", "dark", "navy", "pink", "lavender"), MizuTheme.entries.map { it.key })
        assertEquals(MizuTheme.LIGHT, MizuTheme.fromKey(null))
        assertEquals(MizuTheme.LIGHT, MizuTheme.fromKey("unknown"))
        for (theme in MizuTheme.entries) assertEquals(theme, MizuTheme.fromKey(theme.key))
    }

    @Test fun ignoresDraftsOldTagsAndUnverifiedAssets() {
        val feed = JSONArray()
            .put(release("v1.0-preview.1"))
            .put(release("v2.0", draft = true))
            .put(release("v1.9", hash = ""))
            .put(release("v1.8", owner = "another"))
            .put(release("v1.7", status = "starter"))
            .put(release("v1.1.0-preview.2"))
        val update = CiyiUpdater.selectRelease(feed.toString(), "1.1.0-preview.1")
        assertEquals("v1.1.0-preview.2", update?.tag)
        assertEquals(digest.removePrefix("sha256:"), update?.sha256)
    }

    @Test fun stableAndReleaseCandidateSortAbovePreviewOfSameVersion() {
        val feed = JSONArray().put(release("v1.1.0-preview.9")).put(release("v1.1.0"))
            .put(release("v1.1.0-rc.1"))
        assertEquals("v1.1.0", CiyiUpdater.selectRelease(feed.toString(), "1.1.0-beta.1")?.tag)
        assertNull(CiyiUpdater.selectRelease(feed.toString(), "1.1.0"))
        assertNull(CiyiUpdater.selectRelease(feed.toString(), "1.2.0"))
    }

    private fun release(tag: String, draft: Boolean = false, hash: String = digest,
        owner: String = "cqc0101", status: String = "uploaded"): JSONObject {
        val url = "https://github.com/" + owner + "/Ciyi/releases/download/" + tag + "/Ciyi.apk"
        return JSONObject().put("tag_name", tag).put("draft", draft).put("assets", JSONArray().put(
            JSONObject().put("browser_download_url", url).put("digest", hash).put("size", 42).put("state", status)
        ))
    }
}

