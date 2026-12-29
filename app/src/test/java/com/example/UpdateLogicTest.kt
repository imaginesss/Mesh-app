package com.example

import com.example.update.ReleaseAsset
import com.example.update.ReleaseAssetRules
import com.example.update.SemVer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {

    @Test
    fun semVer_comparesNumericSegmentsCorrectly() {
        assertTrue(SemVer.isNewer("v1.0.1", "1.0"))
        assertTrue(SemVer.isNewer("v1.10.0", "v1.2.0"))
        assertTrue(SemVer.isNewer("2.0", "1.9.9"))
        assertFalse(SemVer.isNewer("v1.0.0", "1.0"))
        assertFalse(SemVer.isNewer("v0.9.9", "1.0"))
        assertFalse(SemVer.isNewer("invalid", "1.0"))
    }

    @Test
    fun stableRelease_rejectsDraftAndPrerelease() {
        assertTrue(ReleaseAssetRules.isStableRelease(isDraft = false, isPrerelease = false))
        assertFalse(ReleaseAssetRules.isStableRelease(isDraft = true, isPrerelease = false))
        assertFalse(ReleaseAssetRules.isStableRelease(isDraft = false, isPrerelease = true))
        assertFalse(ReleaseAssetRules.isStableRelease(isDraft = true, isPrerelease = true))
    }

    @Test
    fun selectMeshApkAsset_prefersExactMeshApkAndChecksum() {
        val otherApk = ReleaseAsset("otra-app.apk", "https://github.com/o/r/releases/download/v2/otra.apk", 100, "application/vnd.android.package-archive")
        val meshApk = ReleaseAsset("Mesh.apk", "https://github.com/o/r/releases/download/v2/Mesh.apk", 200, "application/vnd.android.package-archive")
        val shaFile = ReleaseAsset("Mesh.apk.sha256", "https://github.com/o/r/releases/download/v2/Mesh.apk.sha256", 75, "text/plain")

        val selectedApk = ReleaseAssetRules.selectMeshApkAsset(listOf(otherApk, meshApk, shaFile))
        assertNotNull(selectedApk)
        assertEquals("Mesh.apk", selectedApk?.name)

        val selectedSha = ReleaseAssetRules.selectChecksumAsset(listOf(otherApk, meshApk, shaFile), selectedApk!!)
        assertNotNull(selectedSha)
        assertEquals("Mesh.apk.sha256", selectedSha?.name)
    }

    @Test
    fun parseSha256FromText_extractsHashFromSha256SumFormatAndPlainHash() {
        val expected = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        assertEquals(expected, ReleaseAssetRules.parseSha256FromText("$expected  Mesh.apk\n"))
        assertEquals(expected, ReleaseAssetRules.parseSha256FromText("  ${expected.uppercase()}  "))
        assertNull(ReleaseAssetRules.parseSha256FromText("hash-invalido"))
    }

    @Test
    fun isAllowedHttpsUrl_enforcesHttpsAndGitHubHosts() {
        assertTrue(ReleaseAssetRules.isAllowedHttpsUrl("https://api.github.com/repos/foo/bar/releases/latest"))
        assertTrue(ReleaseAssetRules.isAllowedHttpsUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse(ReleaseAssetRules.isAllowedHttpsUrl("http://github.com/foo/bar/releases/download/v1/Mesh.apk"))
        assertFalse(ReleaseAssetRules.isAllowedHttpsUrl("https://evil.example.com/Mesh.apk"))
    }
}
