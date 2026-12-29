package com.example.update

import java.net.URI
import java.util.Locale

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val contentType: String,
)

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkAsset: ReleaseAsset,
    val sha256Asset: ReleaseAsset,
)

enum class UpdateErrorStage(val title: String) {
    DOWNLOAD("Error al descargar"),
    VERIFICATION("Error de verificación"),
    INSTALL("No se pudo instalar"),
}

sealed interface UpdateStatus {
    data object Idle : UpdateStatus

    data object NotConfigured : UpdateStatus

    data object Checking : UpdateStatus

    data class UpToDate(val currentVersion: String) : UpdateStatus

    data class Available(
        val release: ReleaseInfo,
        val currentVersion: String,
    ) : UpdateStatus

    data class Downloading(
        val release: ReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progress: Float?,
    ) : UpdateStatus

    data class PreparingInstall(val release: ReleaseInfo) : UpdateStatus

    data class NeedsInstallPermission(val release: ReleaseInfo) : UpdateStatus

    data class InstallerLaunched(val release: ReleaseInfo) : UpdateStatus

    data class Error(
        val stage: UpdateErrorStage,
        val message: String,
        val release: ReleaseInfo? = null,
    ) : UpdateStatus
}

sealed interface ApkValidationResult {
    data class Valid(
        val versionName: String,
        val versionCode: Long,
        val signerSha256Hex: String,
    ) : ApkValidationResult

    data class Invalid(val reason: String) : ApkValidationResult
}

/**
 * Comparador semántico tolerante para tags como "v1.0.1", "1.2", "V2.0.0-mesh".
 * Compara los segmentos numéricos principales (major.minor.patch...) de izquierda a derecha.
 */
object SemVer {
    private val leadingVersionRegex = Regex("^[vV]?([0-9]+(?:\\.[0-9]+)*)")

    fun normalizeTag(rawTag: String): String {
        val trimmed = rawTag.trim()
        return trimmed.removePrefix("v").removePrefix("V").trim()
    }

    fun parseParts(rawVersion: String): List<Int>? {
        val match = leadingVersionRegex.find(rawVersion.trim()) ?: return null
        val numeric = match.groupValues[1]
        val parts = numeric.split('.')
        val parsed = parts.mapNotNull { it.toIntOrNull() }
        return if (parsed.size == parts.size && parsed.isNotEmpty()) parsed else null
    }

    /**
     * Devuelve > 0 si [candidate] es más reciente que [current],
     * 0 si son equivalentes, < 0 si [candidate] es anterior.
     * Devuelve null si alguna versión no puede interpretarse numéricamente.
     */
    fun compare(candidate: String, current: String): Int? {
        val a = parseParts(candidate) ?: return null
        val b = parseParts(current) ?: return null
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val cmp = compare(candidate, current) ?: return false
        return cmp > 0
    }
}

/**
 * Utilidades puras de validación y selección de archivos del release (probables en JVM).
 */
object ReleaseAssetRules {
    private val sha256HexRegex = Regex("\\b([a-fA-F0-9]{64})\\b")

    private val allowedDownloadHosts = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    )

    fun isAllowedHttpsUrl(rawUrl: String, enforceAllowedHost: Boolean = true): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (!enforceAllowedHost) return true
        return host in allowedDownloadHosts || host.endsWith(".githubusercontent.com")
    }

    /**
     * Selecciona el APK correspondiente a Mesh dentro de los assets del release.
     * Prioridad:
     * 1. Exactamente "Mesh.apk"
     * 2. Cualquier ".apk" cuyo nombre contenga "mesh"
     * 3. Si solo existe un único ".apk", lo selecciona como respaldo.
     */
    fun selectMeshApkAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
        val apks = assets.filter { it.name.lowercase(Locale.ROOT).endsWith(".apk") }
        if (apks.isEmpty()) return null
        apks.firstOrNull { it.name.equals(UpdateConfig.EXPECTED_APK_NAME, ignoreCase = true) }
            ?.let { return it }
        apks.firstOrNull { it.name.lowercase(Locale.ROOT).contains("mesh") }
            ?.let { return it }
        return if (apks.size == 1) apks.first() else null
    }

    /**
     * Selecciona el archivo de checksum SHA-256 asociado al APK.
     */
    fun selectChecksumAsset(assets: List<ReleaseAsset>, apkAsset: ReleaseAsset): ReleaseAsset? {
        val exactForApk = "${apkAsset.name}.sha256"
        assets.firstOrNull { it.name.equals(exactForApk, ignoreCase = true) }?.let { return it }
        assets.firstOrNull { it.name.equals(UpdateConfig.EXPECTED_SHA256_NAME, ignoreCase = true) }
            ?.let { return it }
        return assets.firstOrNull {
            val lower = it.name.lowercase(Locale.ROOT)
            lower.endsWith(".sha256") || lower.endsWith(".sha256sum")
        }
    }

    /**
     * Extrae el primer hash SHA-256 hexadecimal de 64 caracteres de un archivo generado con `sha256sum`
     * o que contenga únicamente el hash.
     */
    fun parseSha256FromText(content: String): String? {
        val match = sha256HexRegex.find(content.trim()) ?: return null
        return match.groupValues[1].lowercase(Locale.ROOT)
    }

    /**
     * Evalúa si el JSON de release corresponde a una versión estable publicable.
     */
    fun isStableRelease(isDraft: Boolean, isPrerelease: Boolean): Boolean {
        return !isDraft && !isPrerelease
    }
}
