package com.example.update

import android.content.Context
import com.example.BuildConfig
import java.io.File

/**
 * Configuración centralizada para las actualizaciones vía GitHub Releases.
 * No almacena ningún token privado: utiliza exclusivamente la API pública de GitHub.
 */
object UpdateConfig {
    /** Propietario u organización del repositorio en GitHub (definido en app/build.gradle.kts). */
    val githubOwner: String
        get() = BuildConfig.GITHUB_OWNER.trim()

    /** Nombre del repositorio en GitHub (definido en app/build.gradle.kts). */
    val githubRepo: String
        get() = BuildConfig.GITHUB_REPO.trim()

    /** Identificador exacto esperado para permitir actualización sobre la app instalada. */
    val expectedPackageId: String
        get() = BuildConfig.APPLICATION_ID

    val currentVersionName: String
        get() = BuildConfig.VERSION_NAME

    val currentVersionCode: Long
        get() = BuildConfig.VERSION_CODE.toLong()

    /** Nombre preferido del APK publicado en GitHub Releases. */
    const val EXPECTED_APK_NAME: String = "Mesh.apk"

    /** Nombre preferido del archivo de hash SHA-256 adjunto al release. */
    const val EXPECTED_SHA256_NAME: String = "Mesh.apk.sha256"

    /** Nombre del archivo temporal descargado dentro del caché privado de la app. */
    const val DOWNLOADED_APK_FILENAME: String = "Mesh-update.apk"

    /** Límite de tamaño de archivo APK descargable (250 MB) como protección contra respuestas anómalas. */
    const val MAX_APK_SIZE_BYTES: Long = 250L * 1024L * 1024L

    /** Límite del archivo de texto .sha256 (16 KB). */
    const val MAX_CHECKSUM_SIZE_BYTES: Long = 16L * 1024L

    private val repoSegmentRegex = Regex("^[A-Za-z0-9._-]+$")

    val isConfigured: Boolean
        get() = githubOwner.isNotBlank() &&
            githubRepo.isNotBlank() &&
            repoSegmentRegex.matches(githubOwner) &&
            repoSegmentRegex.matches(githubRepo)

    fun latestReleaseApiUrl(owner: String = githubOwner, repo: String = githubRepo): String {
        return "https://api.github.com/repos/$owner/$repo/releases/latest"
    }

    /** Directorio privado temporal expuesto únicamente mediante FileProvider (cache-path "updates"). */
    fun updatesDir(context: Context): File {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun downloadedApkFile(context: Context): File {
        return File(updatesDir(context), DOWNLOADED_APK_FILENAME)
    }

    fun partialDownloadFile(context: Context): File {
        return File(updatesDir(context), "$DOWNLOADED_APK_FILENAME.part")
    }

    fun cleanupUpdateFiles(context: Context) {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }
}
