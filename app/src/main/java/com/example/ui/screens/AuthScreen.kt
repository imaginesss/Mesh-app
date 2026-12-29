package com.example.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.example.R
import com.example.core.findActivity
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshWordmark
import com.example.ui.theme.MeshAccent
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.MeshBorder
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSurfaceElevated
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale

internal const val AUTH_LOG_TAG = "MeshAuth"

private fun resolveWebClientId(context: Context): Result<String> = runCatching {
    context.getString(R.string.default_web_client_id).trim()
}.mapCatching { clientId ->
    require(clientId.isNotBlank()) { "default_web_client_id está vacío" }
    require(clientId.endsWith(".apps.googleusercontent.com")) { "default_web_client_id no tiene formato OAuth Web válido" }
    clientId
}

@Suppress("DEPRECATION")
private fun logDebugSigningDiagnostics(context: Context) {
    if (!BuildConfig.DEBUG) return
    runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
        }
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val sInfo = info.signingInfo
            if (sInfo == null) null
            else if (sInfo.hasMultipleSigners()) sInfo.apkContentsSigners
            else sInfo.signingCertificateHistory
        } else {
            info.signatures
        }
        val sha1 = sigs?.firstOrNull()?.let { sig ->
            MessageDigest.getInstance("SHA-1")
                .digest(sig.toByteArray())
                .joinToString(":") { String.format(Locale.ROOT, "%02X", it) }
        } ?: "NO_DISPONIBLE"
        Log.d(AUTH_LOG_TAG, "[Config] package=$pkgName, certSha1=$sha1")
    }.onFailure { err ->
        Log.w(AUTH_LOG_TAG, "[Config] No se pudo leer SHA-1 de firma: ${err.javaClass.simpleName}")
    }
}

private fun isLikelyProviderFailure(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    val lower = message.lowercase(Locale.ROOT)
    return lower.contains("reauth") ||
        lower.contains("28444") ||
        lower.contains("developer console") ||
        lower.contains("whitelisted") ||
        lower.contains("signature") ||
        lower.contains("sha") ||
        lower.contains("[16]") ||
        lower.contains("[10]") ||
        lower.contains("16:") ||
        lower.contains("10:") ||
        lower.contains("api_not_connected") ||
        lower.contains("not configured") ||
        lower.contains("invalid")
}

private fun isLikelyUserDismissal(message: String?): Boolean {
    if (message.isNullOrBlank()) return true
    val lower = message.lowercase(Locale.ROOT)
    return (lower.contains("cancel") || lower.contains("dismiss")) && !isLikelyProviderFailure(lower)
}

private fun mapCredentialExceptionMessage(e: GetCredentialException): String = when (e) {
    is NoCredentialException -> "No se encontraron cuentas de Google disponibles en este dispositivo."
    is GetCredentialProviderConfigurationException -> "Los servicios de Google Play no están configurados correctamente en este dispositivo."
    is GetCredentialUnsupportedException -> "Este dispositivo no admite el inicio de sesión con Google."
    is GetCredentialInterruptedException -> "El inicio de sesión se interrumpió. Intenta nuevamente."
    is GetCredentialCustomException -> "Error de Google Sign-In (${e.type}). Verifica SHA-1 y configuración OAuth en Firebase."
    else -> e.message?.takeIf { it.isNotBlank() }?.let { "No se pudo completar Google Sign-In: $it" }
        ?: "No se pudo iniciar sesión con Google (${e.type})."
}

private fun mapFirebaseAuthErrorMessage(e: FirebaseAuthException): String {
    return when (e.errorCode) {
        "ERROR_INVALID_CREDENTIAL" -> "Credencial de Google inválida o expirada. Verifica SHA-1 y OAuth en Firebase."
        "ERROR_OPERATION_NOT_ALLOWED" -> "El inicio de sesión con Google no está habilitado en Firebase Authentication."
        "ERROR_USER_DISABLED" -> "Esta cuenta ha sido deshabilitada en Firebase."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "Ya existe una cuenta con este correo usando otro método de inicio de sesión."
        "ERROR_NETWORK_REQUEST_FAILED" -> "Error de red al conectar con Firebase. Verifica tu conexión a internet."
        else -> "Error de Firebase Authentication (${e.errorCode})."
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    Log.d(AUTH_LOG_TAG, "[AutoSignIn] Inicio de verificación automática de sesión")
    logDebugSigningDiagnostics(context)
    if (Firebase.auth.currentUser != null) {
        Log.d(AUTH_LOG_TAG, "[AutoSignIn] Sesión Firebase ya activa; navegando al panel")
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        Log.w(AUTH_LOG_TAG, "[AutoSignIn] Sin Activity disponible")
        onUnauthenticated()
        return
    }
    if (activity.isFinishing || activity.isDestroyed) {
        Log.w(AUTH_LOG_TAG, "[AutoSignIn] Activity finalizando o destruida")
        onUnauthenticated()
        return
    }
    val clientId = resolveWebClientId(context).getOrElse { err ->
        Log.w(AUTH_LOG_TAG, "[AutoSignIn] default_web_client_id no válido: ${err.message}")
        onUnauthenticated()
        return
    }
    Log.d(AUTH_LOG_TAG, "[AutoSignIn] default_web_client_id presente (len=${clientId.length})")
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            Log.d(AUTH_LOG_TAG, "[AutoSignIn] Solicitando credencial autorizada a CredentialManager")
            val response = credentialManager.getCredential(activity, request)
            val cred = response.credential
            Log.d(AUTH_LOG_TAG, "[AutoSignIn] Credencial recibida: class=${cred.javaClass.simpleName}, type=${cred.type}")
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val token = googleCred.idToken
                if (token.isBlank()) {
                    Log.e(AUTH_LOG_TAG, "[AutoSignIn] ID token vacío recibido del proveedor")
                    onUnauthenticated()
                    return@launch
                }
                Log.d(AUTH_LOG_TAG, "[AutoSignIn] ID token obtenido (len=${token.length}); autenticando en Firebase")
                val authResult = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val signedIn = authResult.user != null && Firebase.auth.currentUser != null
                Log.d(AUTH_LOG_TAG, "[AutoSignIn] Resultado FirebaseAuth: success=$signedIn")
                if (signedIn) {
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } else {
                Log.w(AUTH_LOG_TAG, "[AutoSignIn] Tipo de credencial no esperado: ${cred.type}")
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            Log.w(AUTH_LOG_TAG, "[AutoSignIn] Corrutina cancelada")
            throw e
        } catch (e: NoCredentialException) {
            Log.d(AUTH_LOG_TAG, "[AutoSignIn] Sin sesión previa autorizada")
            onUnauthenticated()
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_LOG_TAG, "[AutoSignIn] FirebaseAuthException code=${e.errorCode}", e)
            onUnauthenticated()
        } catch (e: Exception) {
            Log.w(AUTH_LOG_TAG, "[AutoSignIn] No completado: ${e.javaClass.simpleName}: ${e.message}")
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    Log.d(AUTH_LOG_TAG, "[Inicio] Usuario pulsó 'Continuar con Google'")
    logDebugSigningDiagnostics(context)
    val activity = context.findActivity() ?: run {
        Log.e(AUTH_LOG_TAG, "[Inicio] context.findActivity() devolvió null")
        onAuthError("No se pudo iniciar sesión sin una pantalla activa.")
        return
    }
    if (activity.isFinishing || activity.isDestroyed) {
        Log.e(AUTH_LOG_TAG, "[Inicio] Activity en estado inválido (finishing=${activity.isFinishing}, destroyed=${activity.isDestroyed})")
        onAuthError("La pantalla no está activa. Intenta nuevamente.")
        return
    }
    val clientId = resolveWebClientId(context).getOrElse { err ->
        Log.e(AUTH_LOG_TAG, "[Config] Error leyendo default_web_client_id: ${err.message}", err)
        onAuthError("Falta o es inválida la configuración de Google Sign-In (default_web_client_id).")
        return
    }
    Log.d(AUTH_LOG_TAG, "[Config] default_web_client_id cargado correctamente (len=${clientId.length})")

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            Log.d(AUTH_LOG_TAG, "[Selector] Abriendo selector de cuentas de Google")
            val response = credentialManager.getCredential(activity, request)
            val cred = response.credential
            Log.d(AUTH_LOG_TAG, "[Credencial] Resultado recibido: class=${cred.javaClass.simpleName}, type=${cred.type}")

            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = try {
                    GoogleIdTokenCredential.createFrom(cred.data)
                } catch (e: GoogleIdTokenParsingException) {
                    Log.e(AUTH_LOG_TAG, "[Token] Error al interpretar GoogleIdTokenCredential", e)
                    onAuthError("No se pudo leer la credencial de Google recibida.")
                    return@launch
                }

                val token = googleCred.idToken
                if (token.isBlank()) {
                    Log.e(AUTH_LOG_TAG, "[Token] Google devolvió un ID token vacío")
                    onAuthError("Google no entregó un token de identidad válido.")
                    return@launch
                }
                Log.d(AUTH_LOG_TAG, "[Token] ID token obtenido correctamente (len=${token.length})")

                Log.d(AUTH_LOG_TAG, "[FirebaseAuth] Ejecutando signInWithCredential")
                val authResult = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val hasUser = authResult.user != null && Firebase.auth.currentUser != null
                Log.d(AUTH_LOG_TAG, "[FirebaseAuth] signInWithCredential completado: authenticated=$hasUser")

                if (hasUser) {
                    Log.d(AUTH_LOG_TAG, "[Sesión] Notificando éxito a la pantalla principal")
                    onAuthSuccess()
                } else {
                    Log.e(AUTH_LOG_TAG, "[FirebaseAuth] signInWithCredential terminó sin usuario activo")
                    onAuthError("Firebase no confirmó el inicio de sesión. Intenta nuevamente.")
                }
            } else {
                Log.e(AUTH_LOG_TAG, "[Credencial] Tipo inesperado recibido: class=${cred.javaClass.simpleName}, type=${cred.type}")
                onAuthError("Tipo de credencial inesperado (${cred.type}).")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_LOG_TAG, "[Selector] GetCredentialCancellationException type=${e.type}, message=${e.message}", e)
            if (!isLikelyUserDismissal(e.message)) {
                val detail = e.message?.takeIf { it.isNotBlank() } ?: e.type
                onAuthError("Google canceló o rechazó el inicio de sesión ($detail). Verifica SHA-1, paquete y cliente OAuth en Firebase.")
            } else {
                Log.d(AUTH_LOG_TAG, "[Selector] Selector cerrado/cancelado")
                onAuthCancelled()
            }
        } catch (e: GetCredentialException) {
            Log.e(AUTH_LOG_TAG, "[Selector] GetCredentialException class=${e.javaClass.simpleName}, type=${e.type}, message=${e.message}", e)
            onAuthError(mapCredentialExceptionMessage(e))
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_LOG_TAG, "[FirebaseAuth] Fallo en autenticación code=${e.errorCode}, message=${e.message}", e)
            onAuthError(mapFirebaseAuthErrorMessage(e))
        } catch (e: CancellationException) {
            Log.w(AUTH_LOG_TAG, "[Selector] Corrutina cancelada antes de finalizar")
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_LOG_TAG, "[Error] Error inesperado en Google Sign-In: ${e.javaClass.simpleName}", e)
            onAuthError(e.localizedMessage?.takeIf { it.isNotBlank() } ?: "No se pudo iniciar sesión con Google.")
        }
    }
}

fun signOutUser(
    context: Context,
    scope: CoroutineScope,
    onBeforeSignOut: suspend () -> Unit = {},
    onComplete: () -> Unit = {},
) {
    val credentialManager = CredentialManager.create(context)
    scope.launch {
        withContext(NonCancellable) {
            try {
                onBeforeSignOut()
            } catch (e: Exception) {
                Log.w("Auth", "Cleanup before sign-out failed: ${e.message}")
            }
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MeshBackground)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(MeshAccent.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.18f),
                        radius = size.width * 0.85f,
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Wordmark: strictly "Mesh" in Plus Jakarta Sans with zero symbols/icons
            MeshWordmark(fontSize = 48.sp, color = MeshTextPrimary)

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Control comercial claro para tu negocio en Perú.",
                style = MaterialTheme.typography.titleMedium,
                color = MeshTextSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(36.dp))

            MeshCard(padding = 18.dp) {
                AuthFeatureRow(
                    icon = Icons.Outlined.PointOfSale,
                    title = "Ventas, deudas y caja en S/",
                    subtitle = "Separa efectivo, Yape y cuentas por cobrar sin contar doble.",
                )
                Spacer(modifier = Modifier.height(16.dp))
                AuthFeatureRow(
                    icon = Icons.Outlined.CloudSync,
                    title = "Funciona sin internet",
                    subtitle = "Guarda en SQLite local y sincroniza con tu equipo al reconectar.",
                )
                Spacer(modifier = Modifier.height(16.dp))
                AuthFeatureRow(
                    icon = Icons.Outlined.Security,
                    title = "Multinegocio y roles",
                    subtitle = "Propietario, Administrador y Cajero con auditoría de cada acción.",
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (errorMessage != null) {
                Text(
                    text = errorMessage ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MeshError,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2E191E))
                        .border(1.dp, MeshError.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Button(
                onClick = {
                    errorMessage = null
                    isLoading = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        scope = scope,
                        onAuthCancelled = {
                            isLoading = false
                        },
                    )
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("google_sign_in_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeshHighlight,
                    contentColor = MeshBackground,
                    disabledContainerColor = MeshPrimaryContainer,
                ),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MeshBackground,
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    Text(
                        text = "Continuar con Google",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Moneda: Soles peruanos (PEN) · Gratis sin límites de uso",
                style = MaterialTheme.typography.bodySmall,
                color = MeshTextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MeshSurfaceElevated)
                .border(1.dp, MeshBorder, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MeshHighlight,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MeshTextPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MeshTextSecondary,
            )
        }
    }
}
