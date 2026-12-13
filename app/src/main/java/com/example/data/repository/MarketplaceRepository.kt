package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.R
import com.example.data.local.AppDao
import com.example.data.local.ServicePackageEntity
import com.example.data.model.CatalogMeta
import com.example.data.model.IgProfile
import com.example.data.model.IgSession
import com.example.data.model.OrderStatus
import com.example.data.model.PoolIgAccount
import com.example.data.model.ServiceOrder
import com.example.data.model.ServicePackage
import com.example.data.model.UserNotification
import com.example.data.model.UserWalletProfile
import com.example.data.model.defaultSeedPackages
import com.example.data.model.formatSom
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.util.runCatchingCancellable
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.net.URLEncoder
import java.util.UUID

class InsufficientBalanceException(message: String) : Exception(message)

class MarketplaceRepository(
    private val context: Context,
    private val dao: AppDao,
) {
    private val db: FirebaseFirestore by lazy {
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }

    companion object {
        const val ADMIN_EMAIL = "bunyodjon370@gmail.com"
        const val TELEGRAM_TOPUP_USERNAME = "bunyodjon09"
        const val MIN_TOPUP_SOM = 1000L
    }

    // --- Offline Room Package Cache ---

    fun observeCachedActivePackages(): Flow<List<ServicePackage>> =
        dao.observeActiveServicePackages().map { list ->
            list.map {
                ServicePackage(
                    id = it.id,
                    serviceType = it.serviceType,
                    title = it.title,
                    quantity = it.quantity,
                    priceSom = it.priceSom.toLong(),
                    active = it.active,
                )
            }
        }

    // --- User Wallet & Profile ---

    suspend fun ensureUserWalletExists(
        uid: String,
        email: String,
        displayName: String,
    ) {
        val docRef = db.collection("users").document(uid)
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "email" to email.take(200),
                    "displayName" to displayName.take(120),
                    "activeIgUserId" to "",
                    "activeIgUsername" to "",
                    "activeIgProfilePic" to "",
                    "balanceSom" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                val curEmail = snap.getString("email").orEmpty()
                val curName = snap.getString("displayName").orEmpty()
                if ((email.isNotBlank() && email != curEmail) || (displayName.isNotBlank() && displayName != curName)) {
                    docRef.update(
                        mapOf(
                            "email" to email.ifBlank { curEmail }.take(200),
                            "displayName" to displayName.ifBlank { curName }.take(120),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
        }
    }

    suspend fun syncActiveInstagramProfile(
        uid: String,
        igUserId: String,
        igUsername: String,
        igProfilePic: String,
    ) {
        val docRef = db.collection("users").document(uid)
        try {
            docRef.update(
                mapOf(
                    "activeIgUserId" to igUserId.take(64),
                    "activeIgUsername" to igUsername.take(64),
                    "activeIgProfilePic" to igProfilePic.take(1024),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best-effort sync; wallet creation may still be initializing
            runCatchingCancellable {
                ensureUserWalletExists(uid, "", "")
                docRef.update(
                    mapOf(
                        "activeIgUserId" to igUserId.take(64),
                        "activeIgUsername" to igUsername.take(64),
                        "activeIgProfilePic" to igProfilePic.take(1024),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }
    }

    fun observeUserWallet(uid: String): Flow<UserWalletProfile?> = callbackFlow {
        val reg = db.collection("users").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val item = snap?.toObject(
                    UserWalletProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                trySend(item)
            }
        awaitClose { reg.remove() }
    }

    // --- Notifications ---

    fun observeUserNotifications(uid: String): Flow<List<UserNotification>> = callbackFlow {
        val reg = db.collection("users").document(uid)
            .collection("notifications")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        UserNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun markNotificationRead(uid: String, notificationId: String) {
        if (notificationId.isBlank()) return
        try {
            db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
                .update(mapOf("read" to true))
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications/$notificationId")
        }
    }

    // --- Service Packages (Firestore + Room Cache) ---

    fun observeActiveServicePackagesFromFirestore(): Flow<List<ServicePackage>> = callbackFlow {
        val reg = db.collection("service_packages")
            .whereEqualTo("active", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        ServicePackage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty().sortedWith(compareBy({ it.serviceType }, { it.quantity }, { it.priceSom }))

                // Persist active packages into Room cache and remove deleted ones automatically
                val entities = list.map {
                    ServicePackageEntity(
                        id = it.id,
                        serviceType = it.serviceType,
                        title = it.title,
                        quantity = it.quantity,
                        priceSom = it.priceSom.toInt(),
                        active = it.active,
                    )
                }
                launch {
                    runCatching { dao.replaceAllServicePackages(entities) }
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeCatalogSeeded(): Flow<Boolean> = callbackFlow {
        val reg = db.collection("catalog_meta").document("defaults")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(false)
                    return@addSnapshotListener
                }
                val meta = snap?.toObject(
                    CatalogMeta::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                trySend(meta?.seeded == true)
            }
        awaitClose { reg.remove() }
    }

    suspend fun adminSeedDefaultPackagesIfNeeded() {
        val metaRef = db.collection("catalog_meta").document("defaults")
        try {
            val snap = metaRef.get().await()
            if (snap.exists() && snap.getBoolean("seeded") == true) return

            val batch = db.batch()
            defaultSeedPackages().forEach { pkg ->
                val ref = db.collection("service_packages").document(pkg.id)
                batch.set(
                    ref,
                    hashMapOf(
                        "serviceType" to pkg.serviceType,
                        "title" to pkg.title,
                        "quantity" to pkg.quantity,
                        "priceSom" to pkg.priceSom,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.set(
                metaRef,
                hashMapOf(
                    "seeded" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "catalog_meta/defaults")
        }
    }

    // --- Shared IG Pool Accounts ---

    fun observeActivePoolAccounts(): Flow<List<PoolIgAccount>> = callbackFlow {
        val reg = db.collection("ig_pool_accounts")
            .whereEqualTo("active", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        PoolIgAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun getActivePoolAccountsOnce(): List<PoolIgAccount> {
        return try {
            val snap = db.collection("ig_pool_accounts")
                .whereEqualTo("active", true)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                doc.toObject(
                    PoolIgAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "ig_pool_accounts")
        }
    }

    suspend fun uploadPoolAccount(
        uid: String,
        session: IgSession,
        profile: IgProfile? = null,
    ) {
        if (!session.isValid) return
        val igId = session.userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        if (igId.isBlank()) return
        val docRef = db.collection("ig_pool_accounts").document(igId)
        try {
            val existing = docRef.get().await()
            val resolvedUsername = (profile?.username?.takeIf { it.isNotBlank() } ?: session.username).take(64)
            val resolvedFullName = (profile?.fullName.orEmpty()).take(120)
            val resolvedPic = (profile?.profilePicUrl.orEmpty()).take(1024)

            if (!existing.exists()) {
                docRef.set(
                    hashMapOf(
                        "igUserId" to igId,
                        "username" to resolvedUsername,
                        "fullName" to resolvedFullName,
                        "profilePicUrl" to resolvedPic,
                        "sessionId" to session.sessionId.take(1024),
                        "csrfToken" to session.csrfToken.take(256),
                        "cookiesRaw" to session.cookiesRaw.take(4096),
                        "addedByUid" to uid,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val addedBy = existing.getString("addedByUid").orEmpty()
                if (addedBy == uid) {
                    docRef.update(
                        mapOf(
                            "username" to resolvedUsername,
                            "fullName" to resolvedFullName,
                            "profilePicUrl" to resolvedPic,
                            "sessionId" to session.sessionId.take(1024),
                            "csrfToken" to session.csrfToken.take(256),
                            "cookiesRaw" to session.cookiesRaw.take(4096),
                            "active" to true,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-blocking upload if rules deny overwrite of another owner's pool record
        }
    }

    suspend fun markPoolAccountInactive(igUserId: String) {
        if (igUserId.isBlank()) return
        runCatchingCancellable {
            db.collection("ig_pool_accounts").document(igUserId)
                .update(
                    mapOf(
                        "active" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
        }
    }

    // --- Orders & Atomic Wallet Deduction / Refund ---

    fun observeMyOrders(uid: String): Flow<List<ServiceOrder>> = callbackFlow {
        val reg = db.collection("orders")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        ServiceOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty().sortedByDescending { it.createdAt?.seconds ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createOrderAndDeductBalance(
        uid: String,
        pkg: ServicePackage,
        targetInput: String,
        targetId: String,
        targetTitle: String,
        targetPreviewUrl: String,
        commentMode: String,
    ): ServiceOrder {
        val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val userRef = db.collection("users").document(uid)
        val orderRef = db.collection("orders").document(orderId)

        try {
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val currentBalance = userSnap.getLong("balanceSom") ?: 0L
                if (currentBalance < pkg.priceSom) {
                    throw InsufficientBalanceException(
                        "Mablag' yetarli emas. Kerak: ${formatSom(pkg.priceSom)}, balansingiz: ${formatSom(currentBalance)}"
                    )
                }
                val nextBalance = currentBalance - pkg.priceSom
                tx.update(
                    userRef,
                    mapOf(
                        "balanceSom" to nextBalance,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    orderRef,
                    hashMapOf(
                        "userId" to uid,
                        "serviceType" to pkg.serviceType,
                        "packageId" to pkg.id.ifBlank { "custom" },
                        "packageTitle" to pkg.title.take(120),
                        "quantity" to pkg.quantity,
                        "completedCount" to 0,
                        "totalPriceSom" to pkg.priceSom,
                        "refundedSom" to 0L,
                        "targetInput" to targetInput.take(500),
                        "targetId" to targetId.take(128),
                        "targetTitle" to targetTitle.take(200),
                        "targetPreviewUrl" to targetPreviewUrl.take(1024),
                        "commentMode" to commentMode,
                        "status" to OrderStatus.RUNNING.code,
                        "actorAccountIds" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()

            return ServiceOrder(
                id = orderId,
                userId = uid,
                serviceType = pkg.serviceType,
                packageId = pkg.id,
                packageTitle = pkg.title,
                quantity = pkg.quantity,
                completedCount = 0,
                totalPriceSom = pkg.priceSom,
                refundedSom = 0L,
                targetInput = targetInput,
                targetId = targetId,
                targetTitle = targetTitle,
                targetPreviewUrl = targetPreviewUrl,
                commentMode = commentMode,
                status = OrderStatus.RUNNING.code,
                actorAccountIds = emptyList(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: InsufficientBalanceException) {
            throw e
        } catch (e: Exception) {
            if (e.cause is InsufficientBalanceException) throw (e.cause as InsufficientBalanceException)
            handleFirestoreError(e, OperationType.WRITE, "orders/$orderId")
        }
    }

    suspend fun updateOrderProgress(
        orderId: String,
        completedCount: Int,
        actorAccountIds: List<String>,
        targetId: String? = null,
        targetTitle: String? = null,
        targetPreviewUrl: String? = null,
    ) {
        val updates = hashMapOf<String, Any>(
            "completedCount" to completedCount,
            "actorAccountIds" to actorAccountIds.take(100),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (targetId != null) updates["targetId"] = targetId.take(128)
        if (targetTitle != null) updates["targetTitle"] = targetTitle.take(200)
        if (targetPreviewUrl != null) updates["targetPreviewUrl"] = targetPreviewUrl.take(1024)

        runCatchingCancellable {
            db.collection("orders").document(orderId).update(updates).await()
        }
    }

    suspend fun completeOrder(
        orderId: String,
        completedCount: Int,
        actorAccountIds: List<String>,
    ) {
        try {
            db.collection("orders").document(orderId).update(
                mapOf(
                    "completedCount" to completedCount,
                    "actorAccountIds" to actorAccountIds.take(100),
                    "status" to OrderStatus.COMPLETED.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "orders/$orderId")
        }
    }

    suspend fun cancelOrRefundOrder(
        uid: String,
        orderId: String,
        refundSom: Long,
        finalStatus: OrderStatus,
        completedCount: Int,
        actorAccountIds: List<String>,
    ) {
        val userRef = db.collection("users").document(uid)
        val orderRef = db.collection("orders").document(orderId)

        try {
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val orderSnap = tx.get(orderRef)
                val orderStatus = orderSnap.getString("status").orEmpty()
                if (orderStatus != OrderStatus.RUNNING.code) return@runTransaction

                val totalPrice = orderSnap.getLong("totalPriceSom") ?: 0L
                val safeRefund = refundSom.coerceIn(0L, totalPrice)
                val curBalance = userSnap.getLong("balanceSom") ?: 0L

                tx.update(
                    orderRef,
                    mapOf(
                        "completedCount" to completedCount,
                        "refundedSom" to safeRefund,
                        "status" to finalStatus.code,
                        "actorAccountIds" to actorAccountIds.take(100),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.update(
                    userRef,
                    mapOf(
                        "balanceSom" to (curBalance + safeRefund),
                        "lastRefundOrderId" to orderId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "orders/$orderId")
        }
    }

    // --- Admin Operations ---

    fun adminObserveAllPackages(): Flow<List<ServicePackage>> = callbackFlow {
        val reg = db.collection("service_packages")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        ServicePackage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty().sortedWith(compareBy({ it.serviceType }, { it.quantity }, { it.priceSom }))
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun adminObserveAllPoolAccounts(): Flow<List<PoolIgAccount>> = callbackFlow {
        val reg = db.collection("ig_pool_accounts")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        PoolIgAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty().sortedByDescending { it.active }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun adminObserveAllUsers(): Flow<List<UserWalletProfile>> = callbackFlow {
        val reg = db.collection("users")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        UserWalletProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty().sortedByDescending { it.updatedAt?.seconds ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun adminObserveAllOrders(): Flow<List<ServiceOrder>> = callbackFlow {
        val reg = db.collection("orders")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        ServiceOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.orEmpty().sortedByDescending { it.createdAt?.seconds ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun adminSaveServicePackage(
        packageId: String?,
        serviceType: String,
        title: String,
        quantity: Int,
        priceSom: Long,
        active: Boolean = true,
    ) {
        val docId = packageId?.takeIf { it.isNotBlank() }
            ?: "pkg_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val docRef = db.collection("service_packages").document(docId)
        val metaRef = db.collection("catalog_meta").document("defaults")
        try {
            val exists = docRef.get().await().exists()
            val batch = db.batch()
            if (exists) {
                batch.update(
                    docRef,
                    mapOf(
                        "serviceType" to serviceType,
                        "title" to title.trim().take(100),
                        "quantity" to quantity.coerceIn(1, 10000),
                        "priceSom" to priceSom.coerceIn(100L, 100_000_000L),
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                batch.set(
                    docRef,
                    hashMapOf(
                        "serviceType" to serviceType,
                        "title" to title.trim().take(100),
                        "quantity" to quantity.coerceIn(1, 10000),
                        "priceSom" to priceSom.coerceIn(100L, 100_000_000L),
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.set(
                metaRef,
                hashMapOf(
                    "seeded" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "service_packages/$docId")
        }
    }

    suspend fun adminDeleteServicePackage(packageId: String) {
        val metaRef = db.collection("catalog_meta").document("defaults")
        try {
            val batch = db.batch()
            batch.delete(db.collection("service_packages").document(packageId))
            batch.set(
                metaRef,
                hashMapOf(
                    "seeded" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "service_packages/$packageId")
        }
    }

    suspend fun adminAdjustUserBalance(
        targetUid: String,
        amountDelta: Long,
        title: String,
        message: String,
    ) {
        val userRef = db.collection("users").document(targetUid)
        val notifId = "ntf_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val notifRef = userRef.collection("notifications").document(notifId)
        try {
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val curBalance = userSnap.getLong("balanceSom") ?: 0L
                val nextBalance = (curBalance + amountDelta).coerceIn(0L, 1_000_000_000L)
                tx.update(
                    userRef,
                    mapOf(
                        "balanceSom" to nextBalance,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    notifRef,
                    hashMapOf(
                        "userId" to targetUid,
                        "title" to title.take(120),
                        "message" to message.take(500),
                        "amountDelta" to amountDelta,
                        "newBalance" to nextBalance,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$targetUid")
        }
    }

    fun openTelegramTopUp(
        amountSom: Long,
        igUsername: String,
        email: String,
    ) {
        val igLabel = if (igUsername.isNotBlank()) "@${igUsername.removePrefix("@")}" else "hali ulanmagan"
        val rawMsg = buildString {
            append("Assalomu aleykum! ProfilAnaliz ilovasida balansimni to'ldirmoqchiman.\n")
            append("Summa: ${formatSom(amountSom)}\n")
            append("Instagram: $igLabel\n")
            if (email.isNotBlank()) append("Email: $email")
        }
        val encoded = runCatching { URLEncoder.encode(rawMsg, "UTF-8") }.getOrDefault(rawMsg)
        val url = "https://t.me/$TELEGRAM_TOPUP_USERNAME?text=$encoded"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
