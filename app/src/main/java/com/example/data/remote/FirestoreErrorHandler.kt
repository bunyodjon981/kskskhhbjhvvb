package com.example.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    error: Exception,
    operationType: OperationType,
    path: String?,
): Nothing {
    val auth = FirebaseAuth.getInstance()
    val user = auth.currentUser
    val errInfo = JSONObject().apply {
        put("error", error.message ?: "Unknown Firestore error")
        put("operationType", operationType.value)
        put("path", path ?: "")
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid ?: "")
                put("email", user?.email ?: "")
                put("emailVerified", user?.isEmailVerified ?: false)
            },
        )
    }
    val msg = errInfo.toString()
    Log.e("FirestoreError", "Firestore Error: $msg", error)
    throw IllegalStateException(msg, error)
}
