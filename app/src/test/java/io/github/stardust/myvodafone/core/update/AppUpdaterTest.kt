package io.github.stardust.myvodafone.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Version ordering and the release document: the two parts of the updater that need no network. */
class AppUpdaterTest {

    private fun release(tag: String, assets: String, body: String = "notes") = """
        {
          "tag_name": "$tag",
          "body": "$body",
          "html_url": "https://github.com/Star-Dust-0/MyVodafone/releases/tag/$tag",
          "assets": [ $assets ]
        }
    """.trimIndent()

    private fun asset(name: String, url: String, size: Long = 9_400_000L) =
        """{"name":"$name","browser_download_url":"$url","size":$size}"""

    private val goodUrl = AppUpdater.ALLOWED_APK_PREFIX + "v2.1.0/MyVodafone-2.1.0.apk"

    @Test
    fun aNewerReleaseSortsAboveThisBuild() {
        assertEquals(1, AppUpdater.compareVersions("v2.1.0", "2.0.2"))
        assertEquals(0, AppUpdater.compareVersions("2.0.2", "2.0.2"))
        assertEquals(1, AppUpdater.compareVersions("2.0.10", "2.0.2"))
        assertEquals(1, AppUpdater.compareVersions("2.1.0-beta", "2.0.2"))
        assertEquals(-1, AppUpdater.compareVersions("1.9.9", "2.0.2"))
    }

    @Test
    fun aReleaseWithASignedApkIsRead() {
        val info = AppUpdater.parseRelease(release("v2.1.0", asset("MyVodafone-2.1.0.apk", goodUrl)))
        assertNotNull(info)
        assertEquals("2.1.0", info!!.latestVersion)
        assertEquals("MyVodafone-2.1.0.apk", info.apkName)
        assertEquals(goodUrl, info.apkUrl)
        assertEquals(9_400_000L, info.apkSizeBytes)
        assertEquals("notes", info.releaseNotes)
        assertEquals("https://github.com/Star-Dust-0/MyVodafone/releases/tag/v2.1.0", info.releasePageUrl)
    }

    @Test
    fun aDebugApkIsNeverTheUpdate() {
        val assets = asset("MyVodafone-2.1.0-debug.apk", goodUrl) + "," +
            asset("MyVodafone-2.1.0.apk", goodUrl)
        val info = AppUpdater.parseRelease(release("v2.1.0", assets))
        assertEquals("MyVodafone-2.1.0.apk", info!!.apkName)
    }

    @Test
    fun anApkFromAnywhereElseIsRefused() {
        val elsewhere = asset("MyVodafone-2.1.0.apk", "https://example.com/MyVodafone-2.1.0.apk")
        assertNull(AppUpdater.parseRelease(release("v2.1.0", elsewhere)))
        val lookAlike = asset(
            "MyVodafone-2.1.0.apk",
            "https://github.com/Someone-Else/MyVodafone/releases/download/v2.1.0/MyVodafone-2.1.0.apk"
        )
        assertNull(AppUpdater.parseRelease(release("v2.1.0", lookAlike)))
    }

    @Test
    fun aReleaseWithoutAnApkIsNotAnUpdate() {
        assertNull(AppUpdater.parseRelease(release("v2.1.0", asset("source.zip", goodUrl))))
        assertNull(AppUpdater.parseRelease(release("v2.1.0", "")))
        assertNull(AppUpdater.parseRelease("not json"))
    }
}
