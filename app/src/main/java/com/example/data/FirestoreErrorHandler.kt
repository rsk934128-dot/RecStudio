package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

object FirestoreErrorHandler {

    fun buildErrorJson(
        exception: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth?
    ): String {
        val currentUser = auth?.currentUser
        val providerArray = JSONArray()
        currentUser?.providerData?.forEach { info ->
            providerArray.put(
                JSONObject().apply {
                    put("providerId", info.providerId)
                    put("displayName", info.displayName ?: JSONObject.NULL)
                    put("email", info.email ?: JSONObject.NULL)
                    put("photoUrl", info.photoUrl?.toString() ?: JSONObject.NULL)
                }
            )
        }

        val authInfo = JSONObject().apply {
            put("userId", currentUser?.uid ?: JSONObject.NULL)
            put("email", currentUser?.email ?: JSONObject.NULL)
            put("emailVerified", currentUser?.isEmailVerified ?: false)
            put("isAnonymous", currentUser?.isAnonymous ?: false)
            put("tenantId", currentUser?.tenantId ?: JSONObject.NULL)
            put("providerInfo", providerArray)
        }

        return JSONObject().apply {
            put("error", exception.message ?: exception::class.java.simpleName)
            put("operationType", operationType.name.lowercase())
            put("path", path ?: JSONObject.NULL)
            put("authInfo", authInfo)
        }.toString()
    }

    fun logError(
        exception: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth?
    ): String {
        val json = buildErrorJson(exception, operationType, path, auth)
        Log.e("FirestoreError", json, exception)
        return json
    }

    fun handleFirestoreError(
        exception: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth?
    ): Nothing {
        val json = logError(exception, operationType, path, auth)
        throw IllegalStateException("Firestore Error: $json", exception)
    }
}
