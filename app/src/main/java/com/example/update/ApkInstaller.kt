package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Valida la integridad y compatibilidad del APK descargado antes de abrir
 * el instalador oficial de Android mediante FileProvider.
 * Nunca intenta instalar en silencio ni omitir los diálogos de seguridad del sistema.
 */
object ApkInstaller {

    fun validateApkForInPlaceUpdate(
        context: Context,
        apkFile: File,
        installedVersionCode: Long = UpdateConfig.currentVersionCode,
    ): ApkValidationResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkValidationResult.Invalid("No se encontró el archivo APK descargado.")
        }

        val pm = context.packageManager
        val flags = signingQueryFlags()
        val archiveInfo = try {
            getArchivePackageInfo(pm, apkFile.absolutePath, flags)
        } catch (e: Exception) {
            null
        } ?: return ApkValidationResult.Invalid(
            "El archivo descargado no es un paquete APK válido de Android.",
        )

        val archivePackageName = archiveInfo.packageName.orEmpty()
        if (archivePackageName != UpdateConfig.expectedPackageId ||
            archivePackageName != context.packageName
        ) {
            return ApkValidationResult.Invalid(
                "El APK no corresponde a Mesh (paquete encontrado: $archivePackageName).",
            )
        }

        val archiveVersionCode = extractVersionCode(archiveInfo)
        if (archiveVersionCode <= installedVersionCode) {
            return ApkValidationResult.Invalid(
                "La versión descargada ($archiveVersionCode) no es superior a la instalada ($installedVersionCode). Se canceló la instalación para proteger tus datos.",
            )
        }

        val installedInfo = try {
            getInstalledPackageInfo(pm, context.packageName, flags)
        } catch (e: Exception) {
            null
        } ?: return ApkValidationResult.Invalid(
            "No se pudo leer el certificado de firma de la app instalada.",
        )

        val archiveSigners = extractSignerDigests(archiveInfo)
        val installedSigners = extractSignerDigests(installedInfo)

        if (archiveSigners.isEmpty() || installedSigners.isEmpty()) {
            return ApkValidationResult.Invalid(
                "No se pudo verificar la firma digital del APK descargado.",
            )
        }

        val sharesValidSigner = archiveSigners.intersect(installedSigners).isNotEmpty()
        if (!sharesValidSigner) {
            return ApkValidationResult.Invalid(
                "La firma digital del APK no coincide con la versión instalada de Mesh. No es posible actualizar sin desinstalar; ambos APK deben firmarse con el mismo certificado.",
            )
        }

        return ApkValidationResult.Valid(
            versionName = archiveInfo.versionName.orEmpty(),
            versionCode = archiveVersionCode,
            signerSha256Hex = archiveSigners.first(),
        )
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun launchSystemInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (!apkFile.exists()) {
            error("El archivo APK ya no está disponible. Descarga la actualización nuevamente.")
        }
        val authority = "${context.packageName}.fileprovider"
        val apkUri = FileProvider.getUriForFile(context, authority, apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolved = intent.resolveActivity(context.packageManager)
            ?: error("No se encontró el instalador de paquetes del sistema.")
        context.startActivity(intent)
    }

    @Suppress("DEPRECATION")
    private fun signingQueryFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(
        pm: PackageManager,
        apkPath: String,
        flags: Int,
    ): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkPath, flags)
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfo(
        pm: PackageManager,
        packageName: String,
        flags: Int,
    ): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(packageName, flags)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractVersionCode(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignerDigests(info: PackageInfo): Set<String> {
        val rawSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures
        } ?: return emptySet()

        return rawSignatures.mapNotNull { signature ->
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                digest.joinToString(separator = "") { String.format(Locale.ROOT, "%02x", it) }
            }.getOrNull()
        }.toSet()
    }
}
