package com.example.update

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Orquesta la comprobación, descarga, verificación criptográfica e instalación
 * de actualizaciones de Mesh vía GitHub Releases.
 * No toca Room, DataStore ni la sesión de Firebase.
 */
class UpdateManager(
    context: Context,
    private val service: GitHubReleaseService = GitHubReleaseService(),
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    private val _showDialog = MutableStateFlow(false)
    val showDialog: StateFlow<Boolean> = _showDialog.asStateFlow()

    private var activeJob: Job? = null
    private var dismissedTagInSession: String? = null
    private var verifiedApkFile: File? = null
    private var pendingPermissionRelease: ReleaseInfo? = null

    fun checkForUpdates(manual: Boolean) {
        if (activeJob?.isActive == true) {
            if (manual) _showDialog.value = true
            return
        }

        if (!UpdateConfig.isConfigured) {
            _status.value = UpdateStatus.NotConfigured
            if (manual) _showDialog.value = true
            return
        }

        activeJob = scope.launch {
            _status.value = UpdateStatus.Checking
            if (manual) _showDialog.value = true

            when (val result = service.checkLatestRelease()) {
                is ReleaseCheckResult.UpdateAvailable -> {
                    val release = result.release
                    _status.value = UpdateStatus.Available(
                        release = release,
                        currentVersion = UpdateConfig.currentVersionName,
                    )
                    if (manual || dismissedTagInSession != release.tagName) {
                        _showDialog.value = true
                    }
                }
                is ReleaseCheckResult.UpToDate -> {
                    _status.value = UpdateStatus.UpToDate(UpdateConfig.currentVersionName)
                }
                is ReleaseCheckResult.Failure -> {
                    _status.value = UpdateStatus.Error(
                        stage = result.stage,
                        message = result.message,
                        release = null,
                    )
                }
            }
        }
    }

    fun openDialog() {
        _showDialog.value = true
    }

    fun dismissDialog() {
        val current = _status.value
        if (current is UpdateStatus.Available) {
            dismissedTagInSession = current.release.tagName
        }
        if (current is UpdateStatus.Downloading) {
            // Permitir ocultar mientras continúa en primer plano o mantener estado sin cancelar.
            _showDialog.value = false
            return
        }
        _showDialog.value = false
    }

    fun startDownloadAndInstall(release: ReleaseInfo) {
        if (activeJob?.isActive == true) return

        verifiedApkFile = null
        pendingPermissionRelease = null
        _showDialog.value = true

        activeJob = scope.launch {
            _status.value = UpdateStatus.Downloading(
                release = release,
                downloadedBytes = 0L,
                totalBytes = release.apkAsset.sizeBytes,
                progress = if (release.apkAsset.sizeBytes > 0L) 0f else null,
            )

            when (
                val dlResult = service.downloadAndVerifyApk(
                    context = appContext,
                    release = release,
                ) { downloaded, total, progress ->
                    _status.value = UpdateStatus.Downloading(
                        release = release,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        progress = progress,
                    )
                }
            ) {
                is DownloadVerifyResult.Failure -> {
                    _status.value = UpdateStatus.Error(
                        stage = dlResult.stage,
                        message = dlResult.message,
                        release = release,
                    )
                }
                is DownloadVerifyResult.Ready -> {
                    _status.value = UpdateStatus.PreparingInstall(release)
                    when (val validation = ApkInstaller.validateApkForInPlaceUpdate(appContext, dlResult.apkFile)) {
                        is ApkValidationResult.Invalid -> {
                            UpdateConfig.cleanupUpdateFiles(appContext)
                            _status.value = UpdateStatus.Error(
                                stage = UpdateErrorStage.VERIFICATION,
                                message = validation.reason,
                                release = release,
                            )
                        }
                        is ApkValidationResult.Valid -> {
                            verifiedApkFile = dlResult.apkFile
                            proceedToInstall(release, dlResult.apkFile)
                        }
                    }
                }
            }
        }
    }

    fun requestInstallPermission() {
        val current = _status.value
        if (current is UpdateStatus.NeedsInstallPermission) {
            pendingPermissionRelease = current.release
        }
        runCatching {
            appContext.startActivity(ApkInstaller.buildInstallPermissionIntent(appContext))
        }.onFailure {
            _status.value = UpdateStatus.Error(
                stage = UpdateErrorStage.INSTALL,
                message = "No se pudo abrir la configuración de permisos de instalación.",
                release = pendingPermissionRelease,
            )
        }
    }

    fun onHostResumed() {
        val release = pendingPermissionRelease ?: return
        val apk = verifiedApkFile ?: return
        if (_status.value is UpdateStatus.NeedsInstallPermission && ApkInstaller.canInstallPackages(appContext)) {
            pendingPermissionRelease = null
            proceedToInstall(release, apk)
        }
    }

    fun retryLaunchInstaller() {
        val apk = verifiedApkFile
        val release = when (val s = _status.value) {
            is UpdateStatus.NeedsInstallPermission -> s.release
            is UpdateStatus.InstallerLaunched -> s.release
            is UpdateStatus.Error -> s.release
            else -> null
        } ?: return

        if (apk == null || !apk.exists()) {
            startDownloadAndInstall(release)
        } else {
            proceedToInstall(release, apk)
        }
    }

    private fun proceedToInstall(release: ReleaseInfo, apkFile: File) {
        if (!ApkInstaller.canInstallPackages(appContext)) {
            pendingPermissionRelease = release
            _status.value = UpdateStatus.NeedsInstallPermission(release)
            return
        }

        val launchResult = ApkInstaller.launchSystemInstaller(appContext, apkFile)
        launchResult.onSuccess {
            _status.value = UpdateStatus.InstallerLaunched(release)
        }.onFailure { err ->
            _status.value = UpdateStatus.Error(
                stage = UpdateErrorStage.INSTALL,
                message = err.message ?: "No se pudo iniciar el instalador de paquetes de Android.",
                release = release,
            )
        }
    }
}
