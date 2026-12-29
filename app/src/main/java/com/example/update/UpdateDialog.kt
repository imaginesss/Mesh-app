package com.example.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshStatusPill
import com.example.ui.components.MeshWordmark
import com.example.ui.theme.MeshBorder
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshErrorContainer
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSuccessContainer
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshSurfaceElevated
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshWarning
import com.example.ui.theme.MeshWarningContainer
import java.util.Locale

@Composable
fun UpdateDialog(
    status: UpdateStatus,
    onDismiss: () -> Unit,
    onCheckAgain: () -> Unit,
    onUpdateNow: (ReleaseInfo) -> Unit,
    onRequestPermission: () -> Unit,
    onRetryInstall: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = status !is UpdateStatus.Downloading &&
                status !is UpdateStatus.PreparingInstall,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(22.dp),
            color = MeshSurface,
            border = BorderStroke(1.dp, MeshBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Logo Mesh exclusivamente tipográfico sin iconos adjuntos.
                MeshWordmark(fontSize = 24.sp)

                when (status) {
                    UpdateStatus.Idle, UpdateStatus.Checking -> {
                        Text(
                            text = "Buscando actualizaciones",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = MeshHighlight,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "Consultando la última versión estable en GitHub Releases...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MeshTextSecondary,
                            )
                        }
                        MeshSecondaryButton(
                            text = "Cerrar",
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "update_close_button",
                        )
                    }

                    UpdateStatus.NotConfigured -> {
                        Text(
                            text = "Actualizaciones no configuradas",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        MeshStatusPill(
                            text = "Versión instalada: v${UpdateConfig.currentVersionName}",
                            textColor = MeshHighlight,
                            backgroundColor = MeshPrimaryContainer,
                            icon = Icons.Outlined.Info,
                        )
                        Text(
                            text = "Configura GITHUB_OWNER y GITHUB_REPO en app/build.gradle.kts para habilitar la búsqueda automática de versiones en GitHub Releases.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeshTextSecondary,
                        )
                        MeshSecondaryButton(
                            text = "Entendido",
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "update_close_button",
                        )
                    }

                    is UpdateStatus.UpToDate -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Mesh actualizada",
                                tint = MeshSuccess,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = "Mesh está actualizada",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MeshTextPrimary,
                            )
                        }
                        Text(
                            text = "Tienes instalada la versión estable más reciente (v${status.currentVersion}).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeshTextSecondary,
                        )
                        MeshPrimaryButton(
                            text = "Aceptar",
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "update_ok_button",
                        )
                    }

                    is UpdateStatus.Available -> {
                        Text(
                            text = "Nueva actualización disponible",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        VersionComparisonRow(
                            currentVersion = status.currentVersion,
                            newVersion = status.release.versionName,
                        )
                        ReleaseNotesBox(notes = status.release.releaseNotes)
                        Text(
                            text = "Tus cuentas, negocios, ventas, clientes, deudas y configuración local se conservan al actualizar sobre la versión instalada.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MeshTextSecondary,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeshPrimaryButton(
                                text = "Actualizar ahora",
                                icon = Icons.Outlined.Download,
                                onClick = { onUpdateNow(status.release) },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "update_now_button",
                            )
                            MeshSecondaryButton(
                                text = "Más tarde",
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "update_later_button",
                            )
                        }
                    }

                    is UpdateStatus.Downloading -> {
                        Text(
                            text = "Descargando actualización",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        VersionComparisonRow(
                            currentVersion = UpdateConfig.currentVersionName,
                            newVersion = status.release.versionName,
                        )
                        val pct = status.progress?.let { (it * 100f).toInt().coerceIn(0, 100) }
                        if (status.progress != null) {
                            LinearProgressIndicator(
                                progress = { status.progress },
                                color = MeshHighlight,
                                trackColor = MeshPrimaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(100.dp)),
                            )
                        } else {
                            LinearProgressIndicator(
                                color = MeshHighlight,
                                trackColor = MeshPrimaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(100.dp)),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatProgressBytes(status.downloadedBytes, status.totalBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshTextSecondary,
                            )
                            if (pct != null) {
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MeshHighlight,
                                )
                            }
                        }
                        Text(
                            text = "El archivo se guarda en almacenamiento privado y se verificará con SHA-256 antes de instalar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MeshTextSecondary,
                        )
                    }

                    is UpdateStatus.PreparingInstall -> {
                        Text(
                            text = "Preparando instalación",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = MeshHighlight,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "Verificando integridad SHA-256, paquete y firma digital...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MeshTextSecondary,
                            )
                        }
                    }

                    is UpdateStatus.NeedsInstallPermission -> {
                        Text(
                            text = "Permiso necesario",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        MeshStatusPill(
                            text = "SHA-256 y firma verificados",
                            textColor = MeshSuccess,
                            backgroundColor = MeshSuccessContainer,
                            icon = Icons.Outlined.Security,
                        )
                        Text(
                            text = "Para abrir el instalador oficial de Android, permite que Mesh instale actualizaciones desde esta fuente. Al regresar, continuará automáticamente.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeshTextSecondary,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeshPrimaryButton(
                                text = "Permitir instalación",
                                onClick = onRequestPermission,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "update_grant_permission_button",
                            )
                            MeshSecondaryButton(
                                text = "Más tarde",
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "update_later_button",
                            )
                        }
                    }

                    is UpdateStatus.InstallerLaunched -> {
                        Text(
                            text = "Preparando instalación",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        MeshStatusPill(
                            text = "Versión v${status.release.versionName} lista",
                            textColor = MeshSuccess,
                            backgroundColor = MeshSuccessContainer,
                            icon = Icons.Outlined.CheckCircle,
                        )
                        Text(
                            text = "Se abrió el instalador de Android. Confirma la actualización para instalar Mesh v${status.release.versionName} sobre la versión actual sin perder tus datos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeshTextSecondary,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeshPrimaryButton(
                                text = "Abrir instalador de nuevo",
                                onClick = onRetryInstall,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "update_reopen_installer_button",
                            )
                            MeshSecondaryButton(
                                text = "Cerrar",
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "update_close_button",
                            )
                        }
                    }

                    is UpdateStatus.Error -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = status.stage.title,
                                tint = MeshError,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = status.stage.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MeshTextPrimary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MeshErrorContainer)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = status.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshError,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val release = status.release
                            if (release != null) {
                                MeshPrimaryButton(
                                    text = if (status.stage == UpdateErrorStage.INSTALL) {
                                        "Reintentar instalación"
                                    } else {
                                        "Reintentar descarga"
                                    },
                                    onClick = {
                                        if (status.stage == UpdateErrorStage.INSTALL) {
                                            onRetryInstall()
                                        } else {
                                            onUpdateNow(release)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "update_retry_button",
                                )
                            } else {
                                MeshPrimaryButton(
                                    text = "Buscar de nuevo",
                                    onClick = onCheckAgain,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "update_retry_check_button",
                                )
                            }
                            MeshSecondaryButton(
                                text = "Cerrar",
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "update_close_button",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionComparisonRow(
    currentVersion: String,
    newVersion: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MeshSurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text("Versión actual", style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "v$currentVersion",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MeshTextPrimary,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MeshPrimaryContainer)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text("Nueva versión", style = MaterialTheme.typography.labelSmall, color = MeshHighlight)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "v$newVersion",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MeshHighlight,
            )
        }
    }
}

@Composable
private fun ReleaseNotesBox(notes: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MeshSurfaceElevated)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Novedades",
            style = MaterialTheme.typography.labelMedium,
            color = MeshTextSecondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = notes,
                style = MaterialTheme.typography.bodySmall,
                color = MeshTextPrimary,
            )
        }
    }
}

@Composable
fun UpdateSettingsCard(
    status: UpdateStatus,
    onCheckUpdates: () -> Unit,
    onOpenUpdateModal: () -> Unit,
) {
    val pillData = when (status) {
        UpdateStatus.Checking -> Triple("Buscando...", MeshHighlight, MeshPrimaryContainer)
        is UpdateStatus.UpToDate -> Triple("Actualizada", MeshSuccess, MeshSuccessContainer)
        is UpdateStatus.Available -> Triple("Disponible v${status.release.versionName}", MeshHighlight, MeshPrimaryContainer)
        is UpdateStatus.Downloading -> Triple("Descargando", MeshHighlight, MeshPrimaryContainer)
        is UpdateStatus.PreparingInstall -> Triple("Preparando", MeshHighlight, MeshPrimaryContainer)
        is UpdateStatus.NeedsInstallPermission -> Triple("Requiere permiso", MeshWarning, MeshWarningContainer)
        is UpdateStatus.InstallerLaunched -> Triple("Lista para instalar", MeshSuccess, MeshSuccessContainer)
        is UpdateStatus.Error -> Triple(status.stage.title, MeshError, MeshErrorContainer)
        UpdateStatus.NotConfigured -> Triple("Sin configurar", MeshWarning, MeshWarningContainer)
        UpdateStatus.Idle -> Triple("v${UpdateConfig.currentVersionName}", MeshTextSecondary, MeshSurfaceElevated)
    }

    val statusDescription = when (status) {
        UpdateStatus.Idle -> "Versión instalada: v${UpdateConfig.currentVersionName} (${UpdateConfig.currentVersionCode})"
        UpdateStatus.NotConfigured -> "Configura el repositorio de GitHub en app/build.gradle.kts para activar las actualizaciones."
        UpdateStatus.Checking -> "Buscando actualizaciones en GitHub Releases..."
        is UpdateStatus.UpToDate -> "Mesh está actualizada (v${status.currentVersion})."
        is UpdateStatus.Available -> "Nueva versión disponible: v${status.release.versionName}."
        is UpdateStatus.Downloading -> {
            val pct = status.progress?.let { " (${(it * 100f).toInt()}%)" }.orEmpty()
            "Descargando actualización v${status.release.versionName}$pct..."
        }
        is UpdateStatus.PreparingInstall -> "Preparando instalación y verificando firma digital..."
        is UpdateStatus.NeedsInstallPermission -> "Falta permitir la instalación desde esta fuente."
        is UpdateStatus.InstallerLaunched -> "Instalador abierto para v${status.release.versionName}."
        is UpdateStatus.Error -> status.message
    }

    val isActionableOpenModal = status is UpdateStatus.Available ||
        status is UpdateStatus.Downloading ||
        status is UpdateStatus.PreparingInstall ||
        status is UpdateStatus.NeedsInstallPermission ||
        status is UpdateStatus.InstallerLaunched

    MeshCard(padding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Actualizaciones",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MeshTextPrimary,
            )
            MeshStatusPill(
                text = pillData.first,
                textColor = pillData.second,
                backgroundColor = pillData.third,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = statusDescription,
            style = MaterialTheme.typography.bodySmall,
            color = MeshTextSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (isActionableOpenModal) {
            MeshPrimaryButton(
                text = when (status) {
                    is UpdateStatus.Available -> "Ver actualización"
                    is UpdateStatus.NeedsInstallPermission -> "Permitir instalación"
                    else -> "Ver progreso"
                },
                icon = Icons.Outlined.SystemUpdate,
                onClick = onOpenUpdateModal,
                modifier = Modifier.fillMaxWidth(),
                testTag = "open_update_modal_button",
            )
        } else {
            MeshSecondaryButton(
                text = if (status is UpdateStatus.Checking) "Buscando actualizaciones..." else "Buscar actualizaciones",
                icon = Icons.Outlined.SystemUpdate,
                enabled = status !is UpdateStatus.Checking,
                onClick = onCheckUpdates,
                modifier = Modifier.fillMaxWidth(),
                testTag = "check_updates_button",
            )
        }
    }
}

private fun formatProgressBytes(downloaded: Long, total: Long): String {
    val mbDown = downloaded / (1024.0 * 1024.0)
    return if (total > 0L) {
        val mbTotal = total / (1024.0 * 1024.0)
        String.format(Locale.ROOT, "%.1f MB / %.1f MB", mbDown, mbTotal)
    } else {
        String.format(Locale.ROOT, "%.1f MB descargados", mbDown)
    }
}
