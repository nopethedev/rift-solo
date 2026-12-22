package com.nopethedev.riftsolo

import com.nopethedev.riftsolo.core.updater.ReleaseParser
import com.nopethedev.riftsolo.core.updater.VersionCompare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private val fixture = """
        {
          "tag_name": "v1.2.0-build.42",
          "name": "Rift Solo 1.2.0 (build 42)",
          "body": "## What's Changed\n- Native VidRift fixes and faster start\n- TV focus polish\n",
          "draft": false,
          "prerelease": false,
          "html_url": "https://github.com/nopethedev/rift-solo/releases/tag/v1.2.0-build.42",
          "assets": [
            {"name": "RiftSolo-v1.2.0-build.42-windows.msi", "browser_download_url": "https://example.com/RiftSolo.msi", "size": 1000},
            {"name": "RiftSolo-v1.2.0-build.42-android.apk", "browser_download_url": "https://example.com/RiftSolo-v1.2.0-build.42-android.apk", "size": 27000000},
            {"name": "RiftSolo-v1.2.0-build.42-linux.deb", "browser_download_url": "https://example.com/RiftSolo.deb", "size": 2000}
          ]
        }
    """.trimIndent()

    private val preFixture = fixture.replace("\"v1.2.0-build.42\"", "\"v1.1-beta-build.12\"").replace("\"prerelease\": false", "\"prerelease\": true")

    @Test fun `strips v and compares versions numerically`() {
        assertTrue(VersionCompare.isNewer("v1.2.0", "1.1-beta"))
        assertTrue(VersionCompare.isNewer("1.10.0", "1.9.9"))
        assertTrue(VersionCompare.isNewer("1.2", "1.1.9"))
        assertFalse(VersionCompare.isNewer("1.1", "1.1.0"))
        assertFalse(VersionCompare.isNewer("1.1.0", "1.1"))
        assertFalse(VersionCompare.isNewer("1.0.9", "1.1-beta"))
        assertFalse(VersionCompare.isNewer("v1.1-beta", "1.1-beta"))
    }

    @Test fun `pre-release builds order after their base and by build number`() {
        assertTrue(VersionCompare.isNewer("1.1-beta-build.12", "1.1-beta"))
        assertTrue(VersionCompare.isNewer("1.1-beta-build.13", "1.1-beta-build.12"))
        assertFalse(VersionCompare.isNewer("1.1-beta-build.12", "1.1-beta-build.12"))
        assertTrue(VersionCompare.isNewer("1.1", "1.1-beta-build.12"))
        assertFalse(VersionCompare.isNewer("1.1-beta-build.12", "1.1"))
        assertTrue(VersionCompare.parse("v1.1-beta-build.12").isPrerelease)
        assertFalse(VersionCompare.parse("1.2.0").isPrerelease)
    }

    @Test fun `1_2_0-beta is newer than 1_1-beta and its build tags are newer still`() {
        assertTrue(VersionCompare.isNewer("1.2.0-beta", "1.1-beta"))
        assertTrue(VersionCompare.isNewer("v1.2.0-beta", "1.1-beta"))
        assertTrue(VersionCompare.isNewer("1.2.0-beta-build.1", "1.2.0-beta"))
        assertTrue(VersionCompare.isNewer("1.2.0-beta-build.15", "1.2.0-beta"))
        assertTrue(VersionCompare.isNewer("1.2.0-beta-build.16", "1.2.0-beta-build.15"))
        assertFalse(VersionCompare.isNewer("1.2.0-beta", "1.2.0-beta-build.15"))
        assertFalse(VersionCompare.isNewer("1.2.0-beta", "1.2.0-beta"))
        assertFalse(VersionCompare.isNewer("1.2.0-beta", "1.2.0"))
        assertTrue(VersionCompare.isNewer("1.1-beta-build.20", "1.2.0-beta") == false)
        assertTrue(VersionCompare.parse("1.2.0-beta").isPrerelease)
        assertTrue(VersionCompare.parse("v1.2.0-beta-build.15").isPrerelease)

        val newFixture = fixture.replace("\"v1.2.0-build.42\"", "\"v1.2.0-beta-build.15\"")
            .replace("\"prerelease\": false", "\"prerelease\": true")
        assertNotNull(ReleaseParser.candidateFromJson("1.2.0-beta", newFixture))
        assertNull(ReleaseParser.candidateFromJson("1.2.0-beta-build.15", newFixture))
        assertNull(ReleaseParser.candidateFromJson("1.2.0-beta-build.16", newFixture))
        val stableNew = fixture.replace("\"v1.2.0-build.42\"", "\"v1.2.0-build.15\"")
        assertNotNull(ReleaseParser.candidateFromJson("1.2.0-beta", stableNew))
    }

    @Test fun `picks the -android apk asset from release payload`() {
        val release = ReleaseParser.parseRelease(fixture)
        assertNotNull(release)
        release!!
        assertEquals("1.2.0-build.42", release.version)
        assertEquals("Rift Solo 1.2.0 (build 42)", release.name)
        val apk = ReleaseParser.pickApk(release.assets)
        assertNotNull(apk)
        assertEquals("RiftSolo-v1.2.0-build.42-android.apk", apk!!.name)
        assertEquals("https://example.com/RiftSolo-v1.2.0-build.42-android.apk", apk.url)
        assertEquals(27000000L, apk.size)
        assertEquals("What's Changed", ReleaseParser.shortNotes(release.notes))
    }

    @Test fun `offers a newer stable release to a pre-release app with asset and short notes`() {
        val c = ReleaseParser.candidateFromJson("1.1-beta", fixture)
        assertNotNull(c)
        assertEquals("1.2.0-build.42", c!!.version)
        assertTrue(c.apk.name.endsWith("-android.apk"))
        assertFalse(c.notes.contains("\n"))
        assertTrue(c.notes.isNotBlank())
        assertFalse(c.notes.startsWith("#"))
        assertNull(ReleaseParser.candidateFromJson("1.2.0", fixture))
        assertNull(ReleaseParser.candidateFromJson("1.3.0", fixture))
    }

    @Test fun `ignores prereleases and drafts for stable apps but accepts them for beta apps`() {
        val preTagStableFlag = preFixture.replace("\"prerelease\": true", "\"prerelease\": false")
        assertNotNull(ReleaseParser.candidateFromJson("1.1-beta", preFixture))
        assertNotNull(ReleaseParser.candidateFromJson("1.1-beta", preTagStableFlag))
        assertNull(ReleaseParser.candidateFromJson("1.1", preFixture))
        assertNull(ReleaseParser.candidateFromJson("1.0.0", preFixture))
        val draft = fixture.replace("\"draft\": false", "\"draft\": true")
        assertNull(ReleaseParser.candidateFromJson("1.1-beta", draft))
    }

    @Test fun `release without an android apk asset or bad JSON is ignored`() {
        val noApk = fixture.replace("-android.apk", "-windows.exe")
        assertNull(ReleaseParser.candidateFromJson("1.1-beta", noApk))
        assertNull(ReleaseParser.candidateFromJson("1.1-beta", "<html>not json</html>"))
        assertNull(ReleaseParser.parseRelease("""{"message":"Not Found"}"""))
        assertNull(ReleaseParser.parseRelease("[]"))
    }
}
