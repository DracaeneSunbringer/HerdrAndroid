package dev.herdr.android.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.herdr.android.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR
}

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val checksumsDownloadUrl: String = ""
)

data class AppUpdateState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val status: UpdateStatus = UpdateStatus.IDLE,
    val latestRelease: ReleaseUpdateInfo? = null,
    val downloadProgressPercent: Int = 0,
    val downloadedFilePath: String? = null,
    val statusMessage: String = "当前版本 v${BuildConfig.VERSION_NAME} · 支持从 GitHub Release 检查更新"
)

internal data class ApkIdentity(
    val packageName: String,
    val signingCertSha256Digests: Set<String>,
    val pastSigningCertSha256Digests: Set<String> = emptySet()
)

object AppUpdateManager {
    const val GITHUB_OWNER = "DracaeneSunbringer"
    const val GITHUB_REPO = "HerdrAndroid"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    private const val MAX_CHECKSUM_BYTES = 64 * 1024
    private val SHA256_LINE_REGEX = Regex("^([0-9a-fA-F]{64})\\s+\\*?(.+)$")
    private val SHA256_BARE_REGEX = Regex("^([0-9a-fA-F]{64})$")

    suspend fun fetchLatestRelease(): Result<ReleaseUpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "HerdrAndroid/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext Result.success(null)
                }
                if (code !in 200..299) {
                    throw IOException("GitHub Release 查询失败 (HTTP $code)")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                Result.success(parseReleaseJson(body))
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    internal fun parseReleaseJson(jsonText: String): ReleaseUpdateInfo {
        val root = JSONObject(jsonText)
        val tagName = root.optString("tag_name", "").trim()
        require(tagName.isNotBlank()) { "Release 缺少 tag_name" }
        val normalizedVersion = normalizeVersionString(tagName)
        val releaseTitle = root.optString("name", "").trim().ifBlank { tagName }
        val releaseNotes = root.optString("body", "").trim()
        val htmlUrl = root.optString("html_url", "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases")

        var apkName = ""
        var apkUrl = ""
        var apkSize = 0L
        var checksumsUrl = ""
        var checksumsPriority = Int.MAX_VALUE
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "").trim()
                val contentType = asset.optString("content_type", "").trim()
                val downloadUrl = asset.optString("browser_download_url", "").trim()
                if (downloadUrl.isBlank()) continue

                if (apkUrl.isBlank() &&
                    (name.endsWith(".apk", ignoreCase = true) || contentType == "application/vnd.android.package-archive")
                ) {
                    apkName = name
                    apkUrl = downloadUrl
                    apkSize = asset.optLong("size", 0L)
                    continue
                }

                if (downloadUrl.startsWith("https://", ignoreCase = true)) {
                    val priority = checksumAssetPriority(name)
                    if (priority < checksumsPriority) {
                        checksumsPriority = priority
                        checksumsUrl = downloadUrl
                    }
                }
            }
        }
        return ReleaseUpdateInfo(
            tagName = tagName,
            versionName = normalizedVersion,
            releaseTitle = releaseTitle,
            releaseNotes = releaseNotes,
            apkAssetName = apkName,
            apkDownloadUrl = apkUrl,
            apkSizeBytes = apkSize,
            htmlUrl = htmlUrl,
            checksumsDownloadUrl = checksumsUrl
        )
    }

    private fun checksumAssetPriority(name: String): Int {
        val lower = name.lowercase()
        return when {
            lower == "checksums.txt" -> 0
            lower == "sha256sums.txt" || lower == "sha256sums" -> 1
            lower.endsWith(".apk.sha256") || lower.endsWith(".apk.sha256sum") -> 2
            lower.endsWith(".sha256") || lower.endsWith(".sha256sum") -> 3
            else -> Int.MAX_VALUE
        }
    }

    internal fun parseSha256ForAsset(checksumsText: String, assetName: String): String? {
        val normalizedAsset = assetName.trim().substringAfterLast('/').substringAfterLast('\\')
        val nonBlankLines = checksumsText.lineSequence().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("#") }.toList()
        for (line in nonBlankLines) {
            val match = SHA256_LINE_REGEX.matchEntire(line) ?: continue
            val digest = match.groupValues[1].lowercase()
            val targetName = match.groupValues[2].trim().substringAfterLast('/').substringAfterLast('\\')
            if (normalizedAsset.isNotBlank() && targetName.equals(normalizedAsset, ignoreCase = true)) {
                return digest
            }
        }
        if (nonBlankLines.size == 1) {
            val bareMatch = SHA256_BARE_REGEX.matchEntire(nonBlankLines[0])
            if (bareMatch != null) {
                return bareMatch.groupValues[1].lowercase()
            }
        }
        return null
    }

    internal fun normalizeVersionString(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").trim()
    }

    internal fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteClean = normalizeVersionString(remoteVersion).substringBefore('-').substringBefore('+')
        val currentClean = normalizeVersionString(currentVersion).substringBefore('-').substringBefore('+')
        if (remoteClean.isBlank() || currentClean.isBlank()) return false
        val remoteParts = remoteClean.split('.').map { it.toIntOrNull() ?: 0 }
        val currentParts = currentClean.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    internal fun requireHttpsUrl(rawUrl: String): URL {
        val url = URL(rawUrl.trim())
        if (!url.protocol.equals("https", ignoreCase = true) || url.host.isNullOrBlank()) {
            throw IOException("仅允许通过 HTTPS 下载更新资源，已拒绝不安全协议: ${url.protocol}")
        }
        return url
    }

    internal fun buildCandidateDownloadUrls(rawUrl: String): List<String> {
        val clean = rawUrl.trim()
        if (clean.isBlank() || !clean.startsWith("https://", ignoreCase = true)) return emptyList()
        if (!clean.startsWith("https://github.com/", ignoreCase = true)) {
            return listOf(clean)
        }
        return listOf(
            clean,
            "https://gh-proxy.com/$clean",
            "https://ghfast.top/$clean",
            "https://ghproxy.net/$clean"
        )
    }

    internal fun verifyApkIdentity(installed: ApkIdentity, candidate: ApkIdentity) {
        if (installed.packageName.isBlank() || candidate.packageName != installed.packageName) {
            throw SecurityException("更新包应用包名不匹配 (${candidate.packageName} != ${installed.packageName})")
        }
        if (installed.signingCertSha256Digests.isEmpty() || candidate.signingCertSha256Digests.isEmpty()) {
            throw SecurityException("无法提取 APK 签名证书信息，已拒绝安装")
        }
        val directMatch = candidate.signingCertSha256Digests == installed.signingCertSha256Digests
        val rotationMatch = candidate.pastSigningCertSha256Digests.isNotEmpty() &&
            installed.signingCertSha256Digests.all { it in candidate.pastSigningCertSha256Digests }
        if (!directMatch && !rotationMatch) {
            throw SecurityException("更新包签名证书与当前已安装应用不一致，已拒绝安装")
        }
    }

    internal fun verifyDownloadedApk(context: Context, apkFile: File) {
        val installed = extractInstalledApkIdentity(context)
        val candidate = extractArchiveApkIdentity(context, apkFile)
        verifyApkIdentity(installed, candidate)
    }

    private fun extractInstalledApkIdentity(context: Context): ApkIdentity {
        val pm = context.packageManager
        val pkgName = context.packageName
        val info = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                pkgName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
        }) ?: throw SecurityException("无法获取当前已安装应用的签名信息")
        return packageInfoToIdentity(info)
    }

    private fun extractArchiveApkIdentity(context: Context, apkFile: File): ApkIdentity {
        val pm = context.packageManager
        val info = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        }) ?: throw SecurityException("无法解析下载的 APK 包信息，文件可能已损坏或被篡改")
        return packageInfoToIdentity(info)
    }

    private fun packageInfoToIdentity(info: PackageInfo): ApkIdentity {
        val pkgName = info.packageName.orEmpty()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            val currentSigners = signingInfo?.apkContentsSigners.orEmpty()
                .map { sha256Hex(it.toByteArray()) }
                .toSet()
            val pastSigners = if (signingInfo != null && !signingInfo.hasMultipleSigners() && signingInfo.hasPastSigningCertificates()) {
                signingInfo.signingCertificateHistory.orEmpty()
                    .map { sha256Hex(it.toByteArray()) }
                    .toSet()
            } else {
                emptySet()
            }
            return ApkIdentity(
                packageName = pkgName,
                signingCertSha256Digests = currentSigners,
                pastSigningCertSha256Digests = pastSigners
            )
        } else {
            @Suppress("DEPRECATION")
            val signers = info.signatures.orEmpty()
                .map { sha256Hex(it.toByteArray()) }
                .toSet()
            return ApkIdentity(
                packageName = pkgName,
                signingCertSha256Digests = signers
            )
        }
    }

    internal fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    suspend fun downloadReleaseApk(
        context: Context,
        release: ReleaseUpdateInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val candidateUrls = buildCandidateDownloadUrls(release.apkDownloadUrl)
            require(candidateUrls.isNotEmpty()) { "该 Release 未附带可下载的 HTTPS APK 安装包" }
            val expectedSha256 = if (release.checksumsDownloadUrl.isNotBlank()) {
                fetchExpectedSha256(
                    checksumsUrl = release.checksumsDownloadUrl,
                    assetName = release.apkAssetName
                )
            } else {
                null
            }
            val updatesDir = File(context.cacheDir, "updates")
            if (!updatesDir.isDirectory && !updatesDir.mkdirs()) {
                throw IOException("无法创建更新缓存目录")
            }
            val safeFileName = release.apkAssetName
                .filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
                .ifBlank { "HerdrAndroid-${release.versionName}.apk" }
            val targetFile = File(updatesDir, safeFileName)
            val tempFile = File(updatesDir, "$safeFileName.part")

            var lastError: Throwable? = null
            for (candidateUrl in candidateUrls) {
                try {
                    if (tempFile.exists()) {
                        tempFile.delete()
                    }
                    downloadFromSingleUrl(
                        initialUrl = candidateUrl,
                        expectedSizeBytes = release.apkSizeBytes,
                        expectedSha256 = expectedSha256,
                        tempFile = tempFile,
                        onProgress = onProgress
                    )
                    verifyDownloadedApk(context, tempFile)
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    onProgress(100)
                    return@withContext Result.success(targetFile)
                } catch (e: CancellationException) {
                    tempFile.delete()
                    throw e
                } catch (e: Throwable) {
                    tempFile.delete()
                    lastError = e
                }
            }
            throw (lastError ?: IOException("所有下载通道均不可用"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    internal fun fetchExpectedSha256(
        checksumsUrl: String,
        assetName: String,
        openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
    ): String {
        var currentUrl = checksumsUrl
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            while (true) {
                val parsedUrl = requireHttpsUrl(currentUrl)
                conn = openConnection(parsedUrl).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "HerdrAndroid/${BuildConfig.VERSION_NAME}")
                }
                val status = conn.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IOException("校验文件重定向缺少 Location 头")
                    conn.disconnect()
                    val nextUrl = URL(parsedUrl, location).toString()
                    requireHttpsUrl(nextUrl)
                    currentUrl = nextUrl
                    if (++redirects > 6) throw IOException("校验文件重定向次数过多")
                    continue
                }
                if (status !in 200..299) {
                    throw IOException("获取 SHA-256 校验文件失败 (HTTP $status)")
                }
                break
            }
            val activeConn = conn ?: throw IOException("校验文件下载连接未建立")
            val out = ByteArrayOutputStream()
            activeConn.inputStream.use { input ->
                val buffer = ByteArray(4096)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > MAX_CHECKSUM_BYTES) {
                        throw IOException("SHA-256 校验文件过大")
                    }
                    out.write(buffer, 0, read)
                }
            }
            val body = out.toString(Charsets.UTF_8.name())
            return parseSha256ForAsset(body, assetName)
                ?: throw IOException("校验文件中未找到 $assetName 对应的 SHA-256 摘要")
        } finally {
            conn?.disconnect()
        }
    }

    internal fun downloadFromSingleUrl(
        initialUrl: String,
        expectedSizeBytes: Long,
        expectedSha256: String? = null,
        tempFile: File,
        onProgress: (Int) -> Unit,
        openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
    ) {
        var currentUrl = initialUrl
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            while (true) {
                val parsedUrl = requireHttpsUrl(currentUrl)
                conn = openConnection(parsedUrl).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 20_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "HerdrAndroid/${BuildConfig.VERSION_NAME}")
                }
                val status = conn.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IOException("下载重定向缺少 Location 头")
                    conn.disconnect()
                    val nextUrl = URL(parsedUrl, location).toString()
                    requireHttpsUrl(nextUrl)
                    currentUrl = nextUrl
                    if (++redirects > 6) throw IOException("下载重定向次数过多")
                    continue
                }
                if (status !in 200..299) {
                    throw IOException("APK 下载失败 (HTTP $status)")
                }
                break
            }

            val activeConn = conn ?: throw IOException("下载连接未建立")
            val totalBytes = activeConn.contentLengthLong.takeIf { it > 0L } ?: expectedSizeBytes
            var downloadedBytes = 0L
            var lastReportedPercent = -1
            val digest = MessageDigest.getInstance("SHA-256")

            activeConn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPercent) {
                                lastReportedPercent = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.fd.sync()
                }
            }

            if (tempFile.length() < 4L) {
                throw IOException("下载的 APK 文件不完整")
            }
            if (expectedSizeBytes > 0L && (downloadedBytes != expectedSizeBytes || tempFile.length() != expectedSizeBytes)) {
                throw IOException("下载的 APK 大小与声明不一致 (${tempFile.length()} != $expectedSizeBytes)")
            }
            val header = ByteArray(4)
            tempFile.inputStream().use { it.read(header) }
            if (header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) {
                throw IOException("下载的文件不是有效的 APK (ZIP) 包")
            }
            if (!expectedSha256.isNullOrBlank()) {
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha256.equals(expectedSha256.trim(), ignoreCase = true)) {
                    throw SecurityException("下载的 APK SHA-256 校验不匹配，已拒绝安装")
                }
            }
        } catch (e: Throwable) {
            tempFile.delete()
            throw e
        } finally {
            conn?.disconnect()
        }
    }

    fun installDownloadedApk(context: Context, apkFile: File): Result<Boolean> {
        return runCatching {
            require(apkFile.isFile && apkFile.length() > 0L) { "未找到已下载的更新包文件" }
            try {
                verifyDownloadedApk(context, apkFile)
            } catch (e: Throwable) {
                apkFile.delete()
                throw e
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
                return@runCatching false
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            true
        }
    }
}
