package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.local.MeshDao
import com.example.data.local.PendingSyncOpEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            _isOnline.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    fun start() {
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            _isOnline.value = checkCurrentConnectivity()
        }
    }

    fun stop() {
        try {
            connectivityManager.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
        }
    }

    private fun checkCurrentConnectivity(): Boolean = try {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        false
    }
}

class MeshSyncEngine(
    private val dao: MeshDao,
    private val db: FirebaseFirestore,
) {
    private val syncMutex = Mutex()
    private val auth = Firebase.auth

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncMillis = MutableStateFlow<Long?>(null)
    val lastSyncMillis: StateFlow<Long?> = _lastSyncMillis.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    suspend fun flushPendingOps(): Result<Int> = syncMutex.withLock {
        val uid = auth.currentUser?.uid ?: return Result.success(0)
        val pending = dao.getPendingOpsSnapshot()
        if (pending.isEmpty()) {
            _lastSyncError.value = null
            _lastSyncMillis.value = System.currentTimeMillis()
            return Result.success(0)
        }

        _isSyncing.value = true
        var syncedCount = 0
        var firstError: String? = null
        try {
            for (op in pending) {
                if (auth.currentUser?.uid != uid) break
                val path = resolvePath(op)
                try {
                    executeOp(op, path)
                    dao.deletePendingOp(op.opId)
                    syncedCount++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val opType = when (op.operation) {
                        "CREATE" -> OperationType.CREATE
                        "DELETE" -> OperationType.DELETE
                        else -> OperationType.UPDATE
                    }
                    handleFirestoreError(e, opType, path)
                    val msg = e.localizedMessage ?: "Error al sincronizar"
                    dao.markOpFailed(op.opId, msg)
                    if (firstError == null) firstError = msg
                }
            }
            _lastSyncError.value = firstError
            if (syncedCount > 0 || firstError == null) {
                _lastSyncMillis.value = System.currentTimeMillis()
            }
            Result.success(syncedCount)
        } finally {
            _isSyncing.value = false
        }
    }

    private fun resolvePath(op: PendingSyncOpEntity): String = when (op.entityType) {
        "business" -> "businesses/${op.entityId}"
        "invitation" -> "invitations/${op.entityId}"
        else -> "businesses/${op.businessId}/${op.entityType}/${op.entityId}"
    }

    private suspend fun executeOp(op: PendingSyncOpEntity, path: String) {
        val docRef = db.document(path)
        when (op.operation) {
            "DELETE" -> {
                docRef.delete().await()
            }
            "CREATE" -> {
                val map = jsonToFirestoreMap(JSONObject(op.payloadJson)).toMutableMap()
                map["createdAt"] = FieldValue.serverTimestamp()
                if (op.entityType != "audit_logs") {
                    map["updatedAt"] = FieldValue.serverTimestamp()
                }
                docRef.set(map).await()
            }
            "UPDATE" -> {
                val map = jsonToFirestoreMap(JSONObject(op.payloadJson)).toMutableMap()
                map["updatedAt"] = FieldValue.serverTimestamp()
                docRef.update(map).await()
            }
        }
    }

    private fun jsonToFirestoreMap(obj: JSONObject): Map<String, Any> {
        val out = linkedMapOf<String, Any>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) {
                out[k] = convertJsonValue(v)
            }
        }
        return out
    }

    private fun convertJsonValue(value: Any): Any = when (value) {
        is JSONObject -> jsonToFirestoreMap(value)
        is JSONArray -> buildList {
            for (i in 0 until value.length()) {
                val item = value.opt(i)
                if (item != null && item != JSONObject.NULL) {
                    add(convertJsonValue(item))
                }
            }
        }
        is Int -> value.toLong()
        else -> value
    }
}
