package com.example.update

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

sealed interface ReleaseCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : ReleaseCheckResult
    data class UpToDate(val latestTag: String?) : ReleaseCheckResult
    data class Failure(val stage: UpdateErrorStage, val message: String) : ReleaseCheckResult
}

sealed interface DownloadVerifyResult {
    data class Ready(val apkFile: File, val sha256Hex: String) : DownloadVerifyResult
    data class Failure(val stage: UpdateErrorStage, val message: String) : DownloadVerifyResult
}

/**
 * Cliente HTTP público para GitHub Releases.
 * - No utiliza tokens privados.
 * - Solo acepta HTTPS y rechaza redirecciones a HTTP o dominios externos no permitidos.
 * - Verifica tamaño esperado y hash SHA-256 antes de habilitar la instalación.
 */
class GitHubReleaseService {

    suspend fun checkLatestRelease(
        owner: String = UpdateConfig.githubOwner,
        repo: String = UpdateConfig.githubRepo,
        installedVersionName: String = UpdateConfig.currentVersionName,
    ): ReleaseCheckResult = withContext(Dispatchers.IO) {
        val apiUrl = UpdateConfig.latestReleaseApiUrl(owner, repo)
        if (!ReleaseAssetRules.isAllowedHttpsUrl(apiUrl)) {
            return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.DOWNLOAD,
                message = "La URL del repositorio de GitHub no es válida.",
            )
        }

        val jsonText = try {
            val response = openSecureGet(apiUrl, acceptHeader = "application/vnd.github+json")
            try {
                when (response.responseCode) {
                    HttpURLConnection.HTTP_OK -> readBoundedText(response, maxBytes = 1024L * 1024L)
                    HttpURLConnection.HTTP_NOT_FOUND -> {
                        return@withContext ReleaseCheckResult.Failure(
                            stage = UpdateErrorStage.DOWNLOAD,
                            message = "No se encontró el repositorio o aún no hay versiones publicadas.",
                        )
                    }
                    HttpURLConnection.HTTP_FORBIDDEN -> {
                        return@withContext ReleaseCheckResult.Failure(
                            stage = UpdateErrorStage.DOWNLOAD,
                            message = "GitHub limitó temporalmente las consultas públicas. Intenta más tarde.",
                        )
                    }
                    else -> {
                        return@withContext ReleaseCheckResult.Failure(
                            stage = UpdateErrorStage.DOWNLOAD,
                            message = "Error al consultar GitHub Releases (HTTP ${response.responseCode}).",
                        )
                    }
                }
            } finally {
                response.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.DOWNLOAD,
                message = "No se pudo conectar con GitHub. Revisa tu conexión a internet.",
            )
        } catch (e: Exception) {
            return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.DOWNLOAD,
                message = "Error inesperado al buscar actualizaciones.",
            )
        }

        val root = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.VERIFICATION,
                message = "La respuesta de GitHub Releases no tiene un formato válido.",
            )

        val isDraft = root.optBoolean("draft", false)
        val isPrerelease = root.optBoolean("prerelease", false)
        if (!ReleaseAssetRules.isStableRelease(isDraft, isPrerelease)) {
            return@withContext ReleaseCheckResult.UpToDate(latestTag = null)
        }

        val tagName = root.optString("tag_name", "").trim()
        if (tagName.isEmpty()) {
            return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.VERIFICATION,
                message = "La publicación de GitHub no indica un número de versión.",
            )
        }

        val normalizedVersion = SemVer.normalizeTag(tagName)
        if (!SemVer.isNewer(normalizedVersion, installedVersionName)) {
            return@withContext ReleaseCheckResult.UpToDate(latestTag = tagName)
        }

        val assetsJson = root.optJSONArray("assets")
        val assets = buildList {
            if (assetsJson != null) {
                for (i in 0 until assetsJson.length()) {
                    val obj = assetsJson.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val url = obj.optString("browser_download_url", "").trim()
                    val size = obj.optLong("size", -1L)
                    val contentType = obj.optString("content_type", "").trim()
                    if (name.isNotEmpty() && ReleaseAssetRules.isAllowedHttpsUrl(url)) {
                        add(ReleaseAsset(name, url, size, contentType))
                    }
                }
            }
        }

        val apkAsset = ReleaseAssetRules.selectMeshApkAsset(assets)
            ?: return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.VERIFICATION,
                message = "La nueva versión $tagName no incluye un archivo APK válido de Mesh.",
            )

        if (apkAsset.sizeBytes > UpdateConfig.MAX_APK_SIZE_BYTES) {
            return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.VERIFICATION,
                message = "El tamaño del APK publicado supera el límite permitido.",
            )
        }

        val sha256Asset = ReleaseAssetRules.selectChecksumAsset(assets, apkAsset)
            ?: return@withContext ReleaseCheckResult.Failure(
                stage = UpdateErrorStage.VERIFICATION,
                message = "La versión $tagName no incluye el archivo de verificación SHA-256 (${apkAsset.name}.sha256).",
            )

        val notes = root.optString("body", "").trim()
            .ifBlank { "Mejoras de rendimiento, estabilidad y correcciones generales." }

        val release = ReleaseInfo(
            tagName = tagName,
            versionName = normalizedVersion,
            title = root.optString("name", "").trim().ifBlank { "Mesh $tagName" },
            releaseNotes = notes,
            publishedAt = root.optString("published_at", "").trim(),
            htmlUrl = root.optString("html_url", "").trim(),
            apkAsset = apkAsset,
            sha256Asset = sha256Asset,
        )

        ReleaseCheckResult.UpdateAvailable(release)
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: suspend (downloadedBytes: Long, totalBytes: Long, progress: Float?) -> Unit,
    ): DownloadVerifyResult = withContext(Dispatchers.IO) {
        UpdateConfig.cleanupUpdateFiles(context)
        val partFile = UpdateConfig.partialDownloadFile(context)
        val finalFile = UpdateConfig.downloadedApkFile(context)

        try {
            // 1. Descargar hash SHA-256 publicado junto al release.
            val expectedSha256 = fetchExpectedSha256(release.sha256Asset)
                ?: return@withContext DownloadVerifyResult.Failure(
                    stage = UpdateErrorStage.VERIFICATION,
                    message = "No se encontró un hash SHA-256 válido en el release.",
                )

            // 2. Descargar APK al almacenamiento privado temporal (.part).
            val apkConn = openSecureGet(
                url = release.apkAsset.downloadUrl,
                acceptHeader = "application/octet-stream",
            )
            var downloadedBytes = 0L
            try {
                if (apkConn.responseCode != HttpURLConnection.HTTP_OK) {
                    return@withContext DownloadVerifyResult.Failure(
                        stage = UpdateErrorStage.DOWNLOAD,
                        message = "No se pudo descargar el APK (HTTP ${apkConn.responseCode}).",
                    )
                }

                val headerLength = apkConn.contentLengthLong
                val totalBytes = when {
                    release.apkAsset.sizeBytes > 0L -> release.apkAsset.sizeBytes
                    headerLength > 0L -> headerLength
                    else -> -1L
                }
                if (totalBytes > UpdateConfig.MAX_APK_SIZE_BYTES) {
                    return@withContext DownloadVerifyResult.Failure(
                        stage = UpdateErrorStage.VERIFICATION,
                        message = "El archivo de actualización excede el tamaño máximo permitido.",
                    )
                }

                onProgress(0L, totalBytes, if (totalBytes > 0L) 0f else null)

                apkConn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                        var lastEmitTime = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            downloadedBytes += read
                            if (downloadedBytes > UpdateConfig.MAX_APK_SIZE_BYTES) {
                                throw SecurityException("Tamaño excedido durante la descarga.")
                            }
                            output.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 80L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                lastEmitTime = now
                                val progress = if (totalBytes > 0L) {
                                    (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else null
                                onProgress(downloadedBytes, totalBytes, progress)
                            }
                        }
                        output.fd.sync()
                    }
                }
            } finally {
                apkConn.disconnect()
            }

            // 3. Verificar integridad de tamaño.
            if (downloadedBytes <= 0L) {
                partFile.delete()
                return@withContext DownloadVerifyResult.Failure(
                    stage = UpdateErrorStage.VERIFICATION,
                    message = "La descarga del APK terminó vacía.",
                )
            }
            if (release.apkAsset.sizeBytes > 0L && downloadedBytes != release.apkAsset.sizeBytes) {
                partFile.delete()
                return@withContext DownloadVerifyResult.Failure(
                    stage = UpdateErrorStage.VERIFICATION,
                    message = "El tamaño descargado no coincide con el archivo publicado en GitHub.",
                )
            }

            // 4. Calcular y verificar SHA-256.
            val computedSha256 = computeSha256(partFile)
            if (!computedSha256.equals(expectedSha256, ignoreCase = true)) {
                partFile.delete()
                return@withContext DownloadVerifyResult.Failure(
                    stage = UpdateErrorStage.VERIFICATION,
                    message = "La verificación de seguridad SHA-256 falló. El archivo fue descartado.",
                )
            }

            // 5. Promover archivo verificado.
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            DownloadVerifyResult.Ready(finalFile, computedSha256)
        } catch (e: CancellationException) {
            partFile.delete()
            throw e
        } catch (e: SecurityException) {
            partFile.delete()
            finalFile.delete()
            DownloadVerifyResult.Failure(
                stage = UpdateErrorStage.VERIFICATION,
                message = e.message ?: "El archivo descargado no superó la verificación de seguridad.",
            )
        } catch (e: IOException) {
            partFile.delete()
            DownloadVerifyResult.Failure(
                stage = UpdateErrorStage.DOWNLOAD,
                message = "La descarga se interrumpió. Verifica tu conexión e intenta nuevamente.",
            )
        } catch (e: Exception) {
            partFile.delete()
            DownloadVerifyResult.Failure(
                stage = UpdateErrorStage.DOWNLOAD,
                message = "Ocurrió un error al descargar la actualización.",
            )
        }
    }

    private fun fetchExpectedSha256(asset: ReleaseAsset): String? {
        if (!ReleaseAssetRules.isAllowedHttpsUrl(asset.downloadUrl)) return null
        val conn = openSecureGet(asset.downloadUrl, acceptHeader = "text/plain, application/octet-stream")
        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val text = readBoundedText(conn, maxBytes = UpdateConfig.MAX_CHECKSUM_SIZE_BYTES)
            ReleaseAssetRules.parseSha256FromText(text)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Abre una conexión HTTPS siguiendo redirecciones de forma explícita y bloqueando
     * cualquier redirección hacia HTTP o dominios externos no confiables.
     */
    private fun openSecureGet(
        url: String,
        acceptHeader: String,
        maxRedirects: Int = 5,
    ): HttpsURLConnection {
        var currentUrl = url
        repeat(maxRedirects + 1) {
            if (!ReleaseAssetRules.isAllowedHttpsUrl(currentUrl)) {
                throw SecurityException("Se bloqueó una conexión o redirección no segura.")
            }
            val conn = (URL(currentUrl).openConnection() as? HttpsURLConnection)
                ?: throw SecurityException("La conexión no utiliza HTTPS.")
            conn.instanceFollowRedirects = false
            conn.requestMethod = "GET"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Accept", acceptHeader)
            conn.setRequestProperty("User-Agent", "Mesh-Android-Updater/${UpdateConfig.currentVersionName}")
            conn.connect()

            val code = conn.responseCode
            val isRedirect = code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 || code == 308
            if (!isRedirect) {
                return conn
            }

            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location.isNullOrBlank()) {
                throw IOException("Redirección incompleta desde GitHub.")
            }
            currentUrl = runCatching { URI(currentUrl).resolve(location).toString() }
                .getOrElse { throw SecurityException("URL de redirección inválida.") }
        }
        throw IOException("Demasiadas redirecciones al conectar con GitHub.")
    }

    private fun readBoundedText(conn: HttpsURLConnection, maxBytes: Long): String {
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(4096)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                total += n
                if (total > maxBytes) {
                    throw SecurityException("La respuesta supera el tamaño permitido.")
                }
                out.write(buf, 0, n)
            }
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }

    private suspend fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString(separator = "") { byte ->
            String.format(Locale.ROOT, "%02x", byte)
        }
    }
}
