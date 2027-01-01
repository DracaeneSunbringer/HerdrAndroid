package dev.herdr.android.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class AppUpdateManagerTest {

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(AppUpdateManager.isNewerVersion("v0.2.0", "0.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("0.1.1", "v0.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.0", "0.9.9"))
        assertFalse(AppUpdateManager.isNewerVersion("v0.1.0", "0.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v0.0.9", "0.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v0.2.0-beta1", "0.1.0"))
    }

    @Test
    fun parsesGitHubReleaseJsonAndFindsApkAsset() {
        val sampleJson = """
            {
              "tag_name": "v0.2.0",
              "name": "HerdrAndroid v0.2.0",
              "body": "- Added in-app GitHub Release auto update\n- Preserved existing user config",
              "html_url": "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/tag/v0.2.0",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 128,
                  "content_type": "text/plain",
                  "browser_download_url": "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/checksums.txt"
                },
                {
                  "name": "HerdrAndroid-v0.2.0.apk",
                  "size": 10485760,
                  "content_type": "application/vnd.android.package-archive",
                  "browser_download_url": "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/HerdrAndroid-v0.2.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateManager.parseReleaseJson(sampleJson)
        assertEquals("v0.2.0", info.tagName)
        assertEquals("0.2.0", info.versionName)
        assertEquals("HerdrAndroid v0.2.0", info.releaseTitle)
        assertEquals("HerdrAndroid-v0.2.0.apk", info.apkAssetName)
        assertEquals(10485760L, info.apkSizeBytes)
        assertEquals(
            "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/HerdrAndroid-v0.2.0.apk",
            info.apkDownloadUrl
        )
        assertEquals(
            "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/checksums.txt",
            info.checksumsDownloadUrl
        )
    }

    @Test
    fun buildsCandidateDownloadUrlsWithDirectGitHubPriority() {
        val raw = "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.1.1/HerdrAndroid-v0.1.1.apk"
        val candidates = AppUpdateManager.buildCandidateDownloadUrls(raw)
        assertEquals(4, candidates.size)
        assertEquals(raw, candidates.first())
        assertTrue(candidates.all { it.startsWith("https://") })
        assertTrue(candidates.drop(1).any { it.startsWith("https://gh-proxy.com/") })

        assertTrue(AppUpdateManager.buildCandidateDownloadUrls("http://github.com/foo/bar.apk").isEmpty())
    }

    @Test
    fun parsesSha256FromChecksumsFormats() {
        val expectedHash = "a".repeat(64)
        val otherHash = "b".repeat(64)
        val multiLine = """
            $otherHash  other-file.zip
            $expectedHash  *HerdrAndroid-v0.2.0.apk
        """.trimIndent()

        assertEquals(expectedHash, AppUpdateManager.parseSha256ForAsset(multiLine, "HerdrAndroid-v0.2.0.apk"))
        assertNull(AppUpdateManager.parseSha256ForAsset(multiLine, "missing.apk"))
        assertEquals(expectedHash, AppUpdateManager.parseSha256ForAsset(expectedHash.uppercase(), "HerdrAndroid-v0.2.0.apk"))
    }

    @Test
    fun rejectsNonHttpsRedirectTargets() {
        val tempFile = File.createTempFile("apk-redirect-test", ".part")
        try {
            try {
                AppUpdateManager.downloadFromSingleUrl(
                    initialUrl = "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/app.apk",
                    expectedSizeBytes = 10L,
                    expectedSha256 = null,
                    tempFile = tempFile,
                    onProgress = {},
                    openConnection = { url ->
                        FakeHttpURLConnection(
                            url = url,
                            statusCode = 302,
                            headers = mapOf("Location" to "http://insecure.example.com/app.apk")
                        )
                    }
                )
                fail("Expected IOException for non-HTTPS redirect")
            } catch (expected: IOException) {
                assertTrue(expected.message.orEmpty().contains("HTTPS"))
            }
            assertFalse(tempFile.exists())
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun rejectsSizeMismatchAndSha256MismatchAndAcceptsValidDownload() {
        val payload = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x11, 0x22, 0x33, 0x44)
        val validSha256 = AppUpdateManager.sha256Hex(payload)
        val tempFile = File.createTempFile("apk-verify-test", ".part")
        try {
            // 1. Valid size + valid SHA-256 succeeds
            AppUpdateManager.downloadFromSingleUrl(
                initialUrl = "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/app.apk",
                expectedSizeBytes = payload.size.toLong(),
                expectedSha256 = validSha256,
                tempFile = tempFile,
                onProgress = {},
                openConnection = { url -> FakeHttpURLConnection(url, 200, payload) }
            )
            assertTrue(tempFile.isFile)
            assertEquals(payload.size.toLong(), tempFile.length())

            // 2. Size mismatch fails and deletes tempFile
            try {
                AppUpdateManager.downloadFromSingleUrl(
                    initialUrl = "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/app.apk",
                    expectedSizeBytes = payload.size.toLong() + 10L,
                    expectedSha256 = validSha256,
                    tempFile = tempFile,
                    onProgress = {},
                    openConnection = { url -> FakeHttpURLConnection(url, 200, payload) }
                )
                fail("Expected IOException for size mismatch")
            } catch (_: IOException) {
                // expected
            }
            assertFalse(tempFile.exists())

            // 3. SHA-256 mismatch fails and deletes tempFile
            try {
                AppUpdateManager.downloadFromSingleUrl(
                    initialUrl = "https://github.com/DracaeneSunbringer/HerdrAndroid/releases/download/v0.2.0/app.apk",
                    expectedSizeBytes = payload.size.toLong(),
                    expectedSha256 = "0".repeat(64),
                    tempFile = tempFile,
                    onProgress = {},
                    openConnection = { url -> FakeHttpURLConnection(url, 200, payload) }
                )
                fail("Expected SecurityException for SHA-256 mismatch")
            } catch (_: SecurityException) {
                // expected
            }
            assertFalse(tempFile.exists())
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun verifiesApkPackageNameAndSigningCertificate() {
        val installed = ApkIdentity(
            packageName = "dev.herdr.android",
            signingCertSha256Digests = setOf("11".repeat(32))
        )
        val matchingCandidate = ApkIdentity(
            packageName = "dev.herdr.android",
            signingCertSha256Digests = setOf("11".repeat(32))
        )
        AppUpdateManager.verifyApkIdentity(installed, matchingCandidate)

        val rotatedCandidate = ApkIdentity(
            packageName = "dev.herdr.android",
            signingCertSha256Digests = setOf("22".repeat(32)),
            pastSigningCertSha256Digests = setOf("11".repeat(32), "22".repeat(32))
        )
        AppUpdateManager.verifyApkIdentity(installed, rotatedCandidate)

        val wrongPackage = ApkIdentity(
            packageName = "com.evil.impostor",
            signingCertSha256Digests = setOf("11".repeat(32))
        )
        try {
            AppUpdateManager.verifyApkIdentity(installed, wrongPackage)
            fail("Expected SecurityException for mismatched package name")
        } catch (_: SecurityException) {
            // expected
        }

        val wrongCert = ApkIdentity(
            packageName = "dev.herdr.android",
            signingCertSha256Digests = setOf("ff".repeat(32))
        )
        try {
            AppUpdateManager.verifyApkIdentity(installed, wrongCert)
            fail("Expected SecurityException for mismatched signing certificate")
        } catch (_: SecurityException) {
            // expected
        }
    }

    private class FakeHttpURLConnection(
        url: URL,
        private val statusCode: Int,
        private val body: ByteArray = ByteArray(0),
        private val headers: Map<String, String> = emptyMap()
    ) : HttpURLConnection(url) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = statusCode
        override fun getHeaderField(name: String?): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        override fun getContentLengthLong(): Long = body.size.toLong()
        override fun getInputStream(): InputStream = ByteArrayInputStream(body)
    }
}
