package com.example.ui.viewmodel

import android.content.Context
import com.example.data.model.CommentMode
import com.example.data.model.IgMediaInfo
import com.example.data.model.IgProfile
import com.example.data.model.IgSession
import com.example.data.model.IgUserItem
import com.example.data.model.OrderStatus
import com.example.data.model.PoolIgAccount
import com.example.data.model.ServiceOrder
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.model.UserNotification
import com.example.data.model.UserWalletProfile
import com.example.data.model.defaultSeedPackages
import com.example.data.model.formatSom
import com.example.data.remote.InstagramApiClient
import com.example.data.remote.InstagramApiException
import com.example.data.remote.InstagramUrlParser
import com.example.data.repository.InsufficientBalanceException
import com.example.data.repository.MarketplaceRepository
import com.example.util.NotificationHelper
import com.example.util.runCatchingCancellable
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.random.Random

data class ServiceOrderRunnerUiState(
    val selectedService: ServiceType? = null,
    val selectedPackage: ServicePackage? = null,
    val targetInput: String = "",
    val isSearchingTarget: Boolean = false,
    val targetError: String? = null,
    val foundMedia: IgMediaInfo? = null,
    val followerSuggestions: List<IgUserItem> = emptyList(),
    val selectedTargetProfile: IgProfile? = null,
    val commentMode: CommentMode = CommentMode.AUTO,
    val manualCommentInputs: List<String> = emptyList(),
    val activeOrder: ServiceOrder? = null,
    val isOrderRunning: Boolean = false,
    val isCancelling: Boolean = false,
    val progressCount: Int = 0,
    val targetCount: Int = 0,
    val countdownSeconds: Int = 0,
    val statusMessage: String = "",
    val resultBanner: String? = null,
    val isSuccessResult: Boolean = false,
    val errorBanner: String? = null,
)

data class TopUpDialogUiState(
    val isVisible: Boolean = false,
    val amountInput: String = "5000",
    val errorMessage: String? = null,
)

data class AdminPortalUiState(
    val isOpen: Boolean = false,
    val userSearchQuery: String = "",
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class MarketplaceViewModel(
    private val appContext: Context,
    private val repo: MarketplaceRepository,
    private val api: InstagramApiClient,
    private val currentUserId: String,
    private val currentEmail: String,
    private val currentDisplayName: String,
) : ViewModel() {

    val hasFirestoreAdminRights: Boolean =
        currentEmail.equals(MarketplaceRepository.ADMIN_EMAIL, ignoreCase = true)

    private val _cloudError = MutableStateFlow<String?>(null)
    val cloudError: StateFlow<String?> = _cloudError.asStateFlow()

    val wallet: StateFlow<UserWalletProfile?> = repo.observeUserWallet(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            val fs = unwrapFirestoreException(e)
            _cloudError.value = fs?.localizedMessage ?: e.localizedMessage
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val notifications: StateFlow<List<UserNotification>> = repo.observeUserNotifications(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationCount: StateFlow<Int> = notifications
        .map { list -> list.count { !it.read } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val myOrders: StateFlow<List<ServiceOrder>> = repo.observeMyOrders(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val firestorePackages = repo.observeActiveServicePackagesFromFirestore()
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }

    private val cachedRoomPackages = repo.observeCachedActivePackages()

    private val catalogSeeded = repo.observeCatalogSeeded()
        .catch { e ->
            if (e is CancellationException) throw e
            emit(false)
        }

    val packages: StateFlow<List<ServicePackage>> = combine(
        firestorePackages,
        cachedRoomPackages,
        catalogSeeded,
    ) { remote, cached, seeded ->
        when {
            remote.isNotEmpty() -> remote
            cached.isNotEmpty() -> cached
            !seeded -> defaultSeedPackages()
            else -> emptyList()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), defaultSeedPackages())

    val activePoolAccounts: StateFlow<List<PoolIgAccount>> = repo.observeActivePoolAccounts()
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Admin streams (active only when admin Google email is signed in)
    val adminAllPackages: StateFlow<List<ServicePackage>> =
        (if (hasFirestoreAdminRights) repo.adminObserveAllPackages() else kotlinx.coroutines.flow.flowOf(emptyList()))
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminAllPoolAccounts: StateFlow<List<PoolIgAccount>> =
        (if (hasFirestoreAdminRights) repo.adminObserveAllPoolAccounts() else kotlinx.coroutines.flow.flowOf(emptyList()))
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminAllUsers: StateFlow<List<UserWalletProfile>> =
        (if (hasFirestoreAdminRights) repo.adminObserveAllUsers() else kotlinx.coroutines.flow.flowOf(emptyList()))
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminAllOrders: StateFlow<List<ServiceOrder>> =
        (if (hasFirestoreAdminRights) repo.adminObserveAllOrders() else kotlinx.coroutines.flow.flowOf(emptyList()))
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _orderUiState = MutableStateFlow(ServiceOrderRunnerUiState())
    val orderUiState: StateFlow<ServiceOrderRunnerUiState> = _orderUiState.asStateFlow()

    private val _topUpState = MutableStateFlow(TopUpDialogUiState())
    val topUpState: StateFlow<TopUpDialogUiState> = _topUpState.asStateFlow()

    private val _adminState = MutableStateFlow(AdminPortalUiState())
    val adminState: StateFlow<AdminPortalUiState> = _adminState.asStateFlow()

    private var orderJob: Job? = null
    private var searchJob: Job? = null

    private var usedLikePoolAccounts: MutableList<Pair<PoolIgAccount, IgSession>> = mutableListOf()
    private var usedFollowPoolAccounts: MutableList<Pair<PoolIgAccount, IgSession>> = mutableListOf()
    private var usedPostedComments: MutableList<Triple<PoolIgAccount, IgSession, String>> = mutableListOf()
    private var currentOrderMediaId: String = ""
    private var currentOrderTargetUserId: String = ""

    private val seenNotificationIds = HashSet<String>()
    private var initialNotifSyncDone = false

    private val emojiPool = listOf(
        "🔥", "❤️", "😍", "👏", "✨", "💯", "🙌", "🤩",
        "🥳", "👌", "💎", "🚀", "🌟", "😊", "💖", "🫶",
    )

    init {
        NotificationHelper.ensureChannel(appContext)
        viewModelScope.launch {
            runCatchingCancellable {
                repo.ensureUserWalletExists(currentUserId, currentEmail, currentDisplayName)
                if (hasFirestoreAdminRights) {
                    repo.adminSeedDefaultPackagesIfNeeded()
                }
            }
        }
        viewModelScope.launch {
            notifications.collect { list ->
                if (!initialNotifSyncDone) {
                    list.forEach { seenNotificationIds.add(it.id) }
                    initialNotifSyncDone = true
                } else {
                    list.filter { !it.read && it.id.isNotBlank() && seenNotificationIds.add(it.id) }
                        .forEach { notif ->
                            NotificationHelper.showBalanceNotification(
                                context = appContext,
                                notificationIdHash = notif.id.hashCode(),
                                title = notif.title.ifBlank { "Hisob to'ldirildi" },
                                message = notif.message,
                            )
                        }
                }
            }
        }
    }

    private fun unwrapFirestoreException(t: Throwable?): FirebaseFirestoreException? {
        return generateSequence(t) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    // --- Instagram Sync into Wallet & Shared Pool ---

    fun onInstagramSessionSynced(session: IgSession, profile: IgProfile?) {
        if (!session.isValid) return
        viewModelScope.launch {
            runCatchingCancellable {
                repo.syncActiveInstagramProfile(
                    uid = currentUserId,
                    igUserId = session.userId,
                    igUsername = profile?.username?.ifBlank { session.username } ?: session.username,
                    igProfilePic = profile?.profilePicUrl.orEmpty(),
                )
                repo.uploadPoolAccount(currentUserId, session, profile)
            }
        }
    }

    fun uploadAccountSessionToPool(session: IgSession) {
        if (!session.isValid) return
        viewModelScope.launch {
            runCatchingCancellable {
                repo.uploadPoolAccount(currentUserId, session, null)
            }
        }
    }

    // --- Top-Up Dialog & Telegram ---

    fun openTopUpDialog() {
        _topUpState.value = TopUpDialogUiState(isVisible = true, amountInput = "5000")
    }

    fun dismissTopUpDialog() {
        _topUpState.value = TopUpDialogUiState(isVisible = false)
    }

    fun updateTopUpAmount(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }
        _topUpState.update { it.copy(amountInput = digitsOnly, errorMessage = null) }
    }

    fun submitTopUpToTelegram(activeIgUsername: String) {
        val amount = _topUpState.value.amountInput.toLongOrNull() ?: 0L
        if (amount < MarketplaceRepository.MIN_TOPUP_SOM) {
            _topUpState.update {
                it.copy(errorMessage = "Eng kam to'ldirish summasi ${formatSom(MarketplaceRepository.MIN_TOPUP_SOM)}")
            }
            return
        }
        val effectiveIg = activeIgUsername.ifBlank { wallet.value?.activeIgUsername.orEmpty() }
        repo.openTelegramTopUp(
            amountSom = amount,
            igUsername = effectiveIg,
            email = currentEmail,
        )
        _topUpState.value = TopUpDialogUiState(isVisible = false)
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            runCatchingCancellable { repo.markNotificationRead(currentUserId, notificationId) }
        }
    }

    // --- Services Selection & Order Flow ---

    fun selectService(service: ServiceType) {
        if (_orderUiState.value.isOrderRunning) return
        _orderUiState.value = ServiceOrderRunnerUiState(selectedService = service)
    }

    fun backToServicesList() {
        if (_orderUiState.value.isOrderRunning) return
        _orderUiState.value = ServiceOrderRunnerUiState()
    }

    fun selectPackage(pkg: ServicePackage) {
        if (_orderUiState.value.isOrderRunning) return
        val currentBalance = wallet.value?.balanceSom ?: 0L
        if (currentBalance < pkg.priceSom) {
            _orderUiState.update {
                it.copy(
                    errorBanner = "Mablag' yetarli emas! Sizda ${formatSom(currentBalance)} bor, bu paket uchun ${formatSom(pkg.priceSom)} kerak.",
                )
            }
            return
        }
        val service = ServiceType.fromCode(pkg.serviceType)
        _orderUiState.value = ServiceOrderRunnerUiState(
            selectedService = service,
            selectedPackage = pkg,
            commentMode = CommentMode.AUTO,
            manualCommentInputs = List(pkg.quantity.coerceIn(1, 50)) { "" },
            targetCount = pkg.quantity,
        )
    }

    fun clearPackageSelection() {
        if (_orderUiState.value.isOrderRunning) return
        val service = _orderUiState.value.selectedService
        _orderUiState.value = ServiceOrderRunnerUiState(selectedService = service)
    }

    fun clearBanners() {
        _orderUiState.update { it.copy(errorBanner = null, resultBanner = null, targetError = null) }
    }

    fun updateOrderTargetInput(input: String, activeIgSession: IgSession?) {
        _orderUiState.update {
            it.copy(
                targetInput = input,
                targetError = null,
                errorBanner = null,
                resultBanner = null,
            )
        }
        val service = _orderUiState.value.selectedService ?: return
        searchJob?.cancel()

        when (service) {
            ServiceType.FOLLOWERS -> {
                val cleanQuery = InstagramUrlParser.extractUsername(input) ?: input.trim().removePrefix("@")
                if (cleanQuery.length < 2) {
                    _orderUiState.update {
                        it.copy(followerSuggestions = emptyList(), isSearchingTarget = false, selectedTargetProfile = null)
                    }
                    return
                }
                searchJob = viewModelScope.launch {
                    delay(350)
                    _orderUiState.update { it.copy(isSearchingTarget = true, targetError = null) }
                    val session = activeIgSession ?: activePoolAccounts.value.firstOrNull()?.toIgSession()
                    if (session == null) {
                        _orderUiState.update {
                            it.copy(isSearchingTarget = false, targetError = "Qidirish uchun Instagram hisob ulangan bo'lishi kerak")
                        }
                        return@launch
                    }
                    runCatchingCancellable {
                        if (input.contains("instagram.com", ignoreCase = true)) {
                            val prof = api.fetchUserProfile(cleanQuery, session)
                            listOf(
                                IgUserItem(
                                    userId = prof.userId,
                                    username = prof.username,
                                    fullName = prof.fullName,
                                    profilePicUrl = prof.profilePicUrl,
                                    isVerified = prof.isVerified,
                                    isPrivate = prof.isPrivate,
                                )
                            )
                        } else {
                            api.searchUsers(cleanQuery, session)
                        }
                    }.onSuccess { results ->
                        _orderUiState.update {
                            it.copy(
                                isSearchingTarget = false,
                                followerSuggestions = results.take(8),
                                targetError = if (results.isEmpty()) "Profil topilmadi" else null,
                            )
                        }
                    }.onFailure { e ->
                        _orderUiState.update {
                            it.copy(
                                isSearchingTarget = false,
                                targetError = e.localizedMessage ?: "Profil qidirishda xatolik",
                            )
                        }
                    }
                }
            }
            ServiceType.VIDEO_LIKE, ServiceType.COMMENT -> {
                val shortCode = InstagramUrlParser.extractMediaShortCode(input)
                if (shortCode.isNullOrBlank()) {
                    _orderUiState.update {
                        it.copy(foundMedia = null, isSearchingTarget = false)
                    }
                    return
                }
                searchJob = viewModelScope.launch {
                    delay(450)
                    searchVideoByUrl(input, activeIgSession)
                }
            }
        }
    }

    fun searchVideoByUrl(rawUrl: String, activeIgSession: IgSession?) {
        viewModelScope.launch {
            _orderUiState.update {
                it.copy(
                    isSearchingTarget = true,
                    targetError = null,
                    foundMedia = null,
                )
            }
            val session = activeIgSession ?: activePoolAccounts.value.firstOrNull()?.toIgSession()
            runCatchingCancellable {
                api.fetchMediaByUrl(rawUrl, session)
            }.onSuccess { media ->
                _orderUiState.update {
                    it.copy(
                        isSearchingTarget = false,
                        foundMedia = media,
                        targetError = null,
                    )
                }
            }.onFailure { e ->
                _orderUiState.update {
                    it.copy(
                        isSearchingTarget = false,
                        foundMedia = null,
                        targetError = e.localizedMessage ?: "Video topilmadi",
                    )
                }
            }
        }
    }

    fun selectFollowerSuggestion(user: IgUserItem, activeIgSession: IgSession?) {
        _orderUiState.update {
            it.copy(
                targetInput = "@${user.username}",
                followerSuggestions = emptyList(),
                isSearchingTarget = true,
                targetError = null,
            )
        }
        viewModelScope.launch {
            val session = activeIgSession ?: activePoolAccounts.value.firstOrNull()?.toIgSession()
            val full = runCatchingCancellable {
                api.fetchUserProfile(user.username, session)
            }.getOrNull()
            _orderUiState.update {
                it.copy(
                    isSearchingTarget = false,
                    selectedTargetProfile = full ?: IgProfile(
                        userId = user.userId,
                        username = user.username,
                        fullName = user.fullName,
                        biography = "",
                        profilePicUrl = user.profilePicUrl,
                        isVerified = user.isVerified,
                        isPrivate = user.isPrivate,
                        followersCount = 0,
                        followingCount = 0,
                        postsCount = 0,
                    ),
                )
            }
        }
    }

    fun setCommentMode(mode: CommentMode) {
        if (_orderUiState.value.isOrderRunning) return
        _orderUiState.update { it.copy(commentMode = mode, errorBanner = null) }
    }

    fun updateManualComment(index: Int, text: String) {
        _orderUiState.update { cur ->
            val updated = cur.manualCommentInputs.toMutableList()
            if (index in updated.indices) {
                updated[index] = text
            }
            cur.copy(manualCommentInputs = updated, errorBanner = null)
        }
    }

    fun startOrderExecution(activeIgSession: IgSession?) {
        val cur = _orderUiState.value
        val pkg = cur.selectedPackage ?: return
        val service = cur.selectedService ?: return
        if (cur.isOrderRunning || orderJob?.isActive == true) return

        // Validate inputs before charging balance
        when (service) {
            ServiceType.VIDEO_LIKE -> {
                if (cur.foundMedia == null) {
                    _orderUiState.update { it.copy(errorBanner = "Avval to'g'ri Instagram video havolasini kiriting va video topilishini kuting.") }
                    return
                }
            }
            ServiceType.FOLLOWERS -> {
                val cleanName = InstagramUrlParser.extractUsername(cur.targetInput)
                if (cur.selectedTargetProfile == null && cleanName.isNullOrBlank()) {
                    _orderUiState.update { it.copy(errorBanner = "Instagram username yoki profil havolasini kiriting.") }
                    return
                }
            }
            ServiceType.COMMENT -> {
                if (cur.foundMedia == null) {
                    _orderUiState.update { it.copy(errorBanner = "Avval to'g'ri Instagram video havolasini kiriting.") }
                    return
                }
                if (cur.commentMode == CommentMode.MANUAL) {
                    val missing = cur.manualCommentInputs.take(pkg.quantity).any { it.isBlank() }
                    if (missing) {
                        _orderUiState.update { it.copy(errorBanner = "Qo'lda rejimida barcha ${pkg.quantity} ta izoh maydonini to'ldiring.") }
                        return
                    }
                }
            }
        }

        val currentBalance = wallet.value?.balanceSom ?: 0L
        if (currentBalance < pkg.priceSom) {
            _orderUiState.update {
                it.copy(errorBanner = "Mablag' yetarli emas! Balansingiz: ${formatSom(currentBalance)}")
            }
            return
        }

        orderJob = viewModelScope.launch {
            usedLikePoolAccounts.clear()
            usedFollowPoolAccounts.clear()
            usedPostedComments.clear()
            currentOrderMediaId = ""
            currentOrderTargetUserId = ""

            _orderUiState.update {
                it.copy(
                    isOrderRunning = true,
                    isCancelling = false,
                    progressCount = 0,
                    targetCount = pkg.quantity,
                    countdownSeconds = 0,
                    statusMessage = "Buyurtma tayyorlanmoqda...",
                    errorBanner = null,
                    resultBanner = null,
                )
            }

            try {
                // Resolve follower target if user typed username directly without tapping suggestion
                val resolvedTargetProfile: IgProfile? = if (service == ServiceType.FOLLOWERS) {
                    cur.selectedTargetProfile ?: run {
                        val session = activeIgSession ?: activePoolAccounts.value.firstOrNull()?.toIgSession()
                        api.fetchUserProfile(cur.targetInput, session)
                    }
                } else {
                    null
                }

                val targetId = when (service) {
                    ServiceType.FOLLOWERS -> resolvedTargetProfile?.userId.orEmpty()
                    else -> cur.foundMedia?.mediaId.orEmpty()
                }
                val targetTitle = when (service) {
                    ServiceType.FOLLOWERS -> "@${resolvedTargetProfile?.username.orEmpty()}"
                    else -> cur.foundMedia?.ownerUsername?.let { "@$it" }.orEmpty()
                        .ifBlank { cur.foundMedia?.caption?.take(60).orEmpty() }
                        .ifBlank { "Instagram video" }
                }
                val targetPreview = when (service) {
                    ServiceType.FOLLOWERS -> resolvedTargetProfile?.profilePicUrl.orEmpty()
                    else -> cur.foundMedia?.thumbnailUrl.orEmpty()
                }

                currentOrderMediaId = if (service != ServiceType.FOLLOWERS) targetId else ""
                currentOrderTargetUserId = if (service == ServiceType.FOLLOWERS) targetId else ""

                // Ensure we have pool accounts available before deducting
                val poolList = repo.getActivePoolAccountsOnce().filter { it.sessionId.isNotBlank() }
                if (poolList.isEmpty()) {
                    _orderUiState.update {
                        it.copy(
                            isOrderRunning = false,
                            errorBanner = "Hozircha faol hisoblar mavjud emas. Keyinroq urinib ko'ring.",
                        )
                    }
                    return@launch
                }

                val order = repo.createOrderAndDeductBalance(
                    uid = currentUserId,
                    pkg = pkg,
                    targetInput = cur.targetInput,
                    targetId = targetId,
                    targetTitle = targetTitle,
                    targetPreviewUrl = targetPreview,
                    commentMode = if (service == ServiceType.COMMENT) cur.commentMode.code else "",
                )

                _orderUiState.update {
                    it.copy(
                        activeOrder = order,
                        selectedTargetProfile = resolvedTargetProfile ?: it.selectedTargetProfile,
                    )
                }

                when (service) {
                    ServiceType.VIDEO_LIKE -> runVideoLikesOrder(order, cur.foundMedia!!, poolList)
                    ServiceType.FOLLOWERS -> runFollowersOrder(order, resolvedTargetProfile!!, poolList)
                    ServiceType.COMMENT -> {
                        val texts = if (cur.commentMode == CommentMode.AUTO) {
                            List(pkg.quantity) { generateRandomEmojiComment() }
                        } else {
                            cur.manualCommentInputs.take(pkg.quantity)
                        }
                        runCommentsOrder(order, cur.foundMedia!!, texts, poolList)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InsufficientBalanceException) {
                _orderUiState.update {
                    it.copy(isOrderRunning = false, errorBanner = e.message, statusMessage = "")
                }
            } catch (e: Exception) {
                _orderUiState.update {
                    it.copy(
                        isOrderRunning = false,
                        errorBanner = e.localizedMessage ?: "Buyurtmani boshlashda xatolik",
                        statusMessage = "",
                    )
                }
            }
        }
    }

    private suspend fun runVideoLikesOrder(
        order: ServiceOrder,
        media: IgMediaInfo,
        poolAccounts: List<PoolIgAccount>,
    ) {
        var completed = 0
        val actorIds = mutableListOf<String>()

        for (pool in poolAccounts) {
            if (!coroutineScopeActive()) return
            if (completed >= order.quantity) break
            val poolSession = pool.toIgSession()

            _orderUiState.update {
                it.copy(statusMessage = "@${pool.username} hisobi tekshirilmoqda...")
            }

            val alreadyLiked = try {
                api.hasMediaLikedBySession(media.mediaId, poolSession)
            } catch (e: InstagramApiException) {
                if (e.isChallengeOrExpired) {
                    repo.markPoolAccountInactive(pool.igUserId)
                }
                continue
            } catch (_: Exception) {
                false
            }

            if (alreadyLiked) {
                _orderUiState.update {
                    it.copy(statusMessage = "@${pool.username} allaqachon like bosgan — keyingisiga o'tildi")
                }
                delay(300)
                continue
            }

            if (!waitCountdownSeconds(5) { sec ->
                    "Like bosilmoqda ($completed/${order.quantity}) • $sec soniya..."
                }
            ) return

            try {
                api.likeMediaWithPool(media.mediaId, media.shortCode, poolSession)
                completed++
                actorIds.add(pool.igUserId)
                usedLikePoolAccounts.add(pool to poolSession)
                repo.updateOrderProgress(order.id, completed, actorIds)
                _orderUiState.update {
                    it.copy(
                        progressCount = completed,
                        statusMessage = "Like va prosmotr qo'shildi: $completed/${order.quantity}",
                    )
                }
            } catch (e: InstagramApiException) {
                if (e.isChallengeOrExpired) {
                    repo.markPoolAccountInactive(pool.igUserId)
                }
            } catch (_: Exception) {
            }
        }

        if (completed >= order.quantity) {
            repo.completeOrder(order.id, completed, actorIds)
            _orderUiState.update {
                it.copy(
                    isOrderRunning = false,
                    progressCount = completed,
                    countdownSeconds = 0,
                    statusMessage = "Buyurtma bajarildi",
                    resultBanner = "Like bosilib tayyor! Buyurtma muvaffaqiyatli bajarildi ($completed/${order.quantity}).",
                    isSuccessResult = true,
                )
            }
        } else {
            // Undo partial likes and refund user atomically if insufficient pool accounts
            rollbackLikes()
            repo.cancelOrRefundOrder(
                uid = currentUserId,
                orderId = order.id,
                refundSom = order.totalPriceSom,
                finalStatus = OrderStatus.REFUNDED,
                completedCount = 0,
                actorAccountIds = emptyList(),
            )
            _orderUiState.update {
                it.copy(
                    isOrderRunning = false,
                    progressCount = 0,
                    countdownSeconds = 0,
                    statusMessage = "",
                    errorBanner = "Bu videoga hali like bosmagan faol hisoblar yetarli bo'lmadi. Mablag'ingiz qaytarildi.",
                )
            }
        }
    }

    private suspend fun runFollowersOrder(
        order: ServiceOrder,
        target: IgProfile,
        poolAccounts: List<PoolIgAccount>,
    ) {
        var completed = 0
        val actorIds = mutableListOf<String>()

        for (pool in poolAccounts) {
            if (!coroutineScopeActive()) return
            if (completed >= order.quantity) break
            if (pool.igUserId == target.userId) continue

            val poolSession = pool.toIgSession()
            _orderUiState.update {
                it.copy(statusMessage = "@${pool.username} obuna holati tekshirilmoqda...")
            }

            val status = try {
                api.fetchFriendshipStatusIsolated(target.userId, poolSession)
            } catch (e: InstagramApiException) {
                if (e.isChallengeOrExpired) {
                    repo.markPoolAccountInactive(pool.igUserId)
                }
                continue
            } catch (_: Exception) {
                null
            }

            if (status != null && (status.following || status.outgoingRequest)) {
                _orderUiState.update {
                    it.copy(statusMessage = "@${pool.username} allaqachon obuna ekan — boshqa hisob qidirilmoqda")
                }
                delay(300)
                continue
            }

            if (!waitCountdownSeconds(5) { sec ->
                    "Obuna qo'shilmoqda ($completed/${order.quantity}) • $sec soniya..."
                }
            ) return

            try {
                api.followUserIsolated(target.userId, poolSession)
                completed++
                actorIds.add(pool.igUserId)
                usedFollowPoolAccounts.add(pool to poolSession)
                repo.updateOrderProgress(order.id, completed, actorIds)
                _orderUiState.update {
                    it.copy(
                        progressCount = completed,
                        statusMessage = "Obuna bo'lindi: $completed/${order.quantity}",
                    )
                }
            } catch (e: InstagramApiException) {
                if (e.isChallengeOrExpired) {
                    repo.markPoolAccountInactive(pool.igUserId)
                }
            } catch (_: Exception) {
            }
        }

        if (completed >= order.quantity) {
            repo.completeOrder(order.id, completed, actorIds)
            _orderUiState.update {
                it.copy(
                    isOrderRunning = false,
                    progressCount = completed,
                    countdownSeconds = 0,
                    statusMessage = "Buyurtma bajarildi",
                    resultBanner = "Obunachilar qo'shildi! Buyurtma muvaffaqiyatli bajarildi ($completed/${order.quantity}).",
                    isSuccessResult = true,
                )
            }
        } else {
            // Undo any partial follows and refund full amount with 24h message
            rollbackFollows()
            repo.cancelOrRefundOrder(
                uid = currentUserId,
                orderId = order.id,
                refundSom = order.totalPriceSom,
                finalStatus = OrderStatus.REFUNDED,
                completedCount = 0,
                actorAccountIds = emptyList(),
            )
            _orderUiState.update {
                it.copy(
                    isOrderRunning = false,
                    progressCount = 0,
                    countdownSeconds = 0,
                    statusMessage = "",
                    errorBanner = "Obuna yig'ib bo'lmadi, 24 soatdan keyin urinib ko'ring. Mablag'ingiz qaytarildi.",
                )
            }
        }
    }

    private suspend fun runCommentsOrder(
        order: ServiceOrder,
        media: IgMediaInfo,
        commentTexts: List<String>,
        poolAccounts: List<PoolIgAccount>,
    ) {
        var completed = 0
        val actorIds = mutableListOf<String>()
        val candidates = poolAccounts.toMutableList()
        var cursorIdx = 0

        while (completed < order.quantity && candidates.isNotEmpty()) {
            if (!coroutineScopeActive()) return
            val idx = cursorIdx % candidates.size
            val pool = candidates[idx]
            val poolSession = pool.toIgSession()
            val text = commentTexts[completed]

            if (!waitCountdownSeconds(5) { sec ->
                    "Izoh yozilmoqda ($completed/${order.quantity}) • $sec soniya..."
                }
            ) return

            try {
                val commentId = api.commentMediaWithPool(media.mediaId, text, poolSession)
                completed++
                cursorIdx++
                actorIds.add(pool.igUserId)
                usedPostedComments.add(Triple(pool, poolSession, commentId))
                repo.updateOrderProgress(order.id, completed, actorIds)
                _orderUiState.update {
                    it.copy(
                        progressCount = completed,
                        statusMessage = "Izoh yuborildi ($completed/${order.quantity}): $text",
                    )
                }
            } catch (e: InstagramApiException) {
                if (e.isChallengeOrExpired) {
                    repo.markPoolAccountInactive(pool.igUserId)
                    candidates.removeAt(idx)
                } else {
                    cursorIdx++
                    if (cursorIdx > candidates.size * 3) break
                }
            } catch (_: Exception) {
                cursorIdx++
                if (cursorIdx > candidates.size * 3) break
            }
        }

        if (completed >= order.quantity) {
            repo.completeOrder(order.id, completed, actorIds)
            _orderUiState.update {
                it.copy(
                    isOrderRunning = false,
                    progressCount = completed,
                    countdownSeconds = 0,
                    statusMessage = "Buyurtma bajarildi",
                    resultBanner = "Izohlar yuborilib tayyor! Buyurtma muvaffaqiyatli bajarildi ($completed/${order.quantity}).",
                    isSuccessResult = true,
                )
            }
        } else {
            rollbackComments()
            repo.cancelOrRefundOrder(
                uid = currentUserId,
                orderId = order.id,
                refundSom = order.totalPriceSom,
                finalStatus = OrderStatus.REFUNDED,
                completedCount = 0,
                actorAccountIds = emptyList(),
            )
            _orderUiState.update {
                it.copy(
                    isOrderRunning = false,
                    progressCount = 0,
                    countdownSeconds = 0,
                    statusMessage = "",
                    errorBanner = "Izoh yuborish uchun faol hisoblar yetarli bo'lmadi. Mablag'ingiz qaytarildi.",
                )
            }
        }
    }

    fun cancelActiveOrder() {
        val activeOrder = _orderUiState.value.activeOrder ?: return
        if (_orderUiState.value.isCancelling) return

        orderJob?.cancel()
        viewModelScope.launch {
            _orderUiState.update {
                it.copy(
                    isCancelling = true,
                    countdownSeconds = 0,
                    statusMessage = "Buyurtma bekor qilinmoqda va qilingan amallar qaytarilmoqda...",
                )
            }
            withContext(NonCancellable) {
                when (ServiceType.fromCode(activeOrder.serviceType)) {
                    ServiceType.VIDEO_LIKE -> rollbackLikes()
                    ServiceType.FOLLOWERS -> rollbackFollows()
                    ServiceType.COMMENT -> rollbackComments()
                }
                runCatchingCancellable {
                    repo.cancelOrRefundOrder(
                        uid = currentUserId,
                        orderId = activeOrder.id,
                        refundSom = activeOrder.totalPriceSom,
                        finalStatus = OrderStatus.CANCELLED,
                        completedCount = 0,
                        actorAccountIds = emptyList(),
                    )
                }
            }
            _orderUiState.update {
                it.copy(
                    isOrderRunning = false,
                    isCancelling = false,
                    progressCount = 0,
                    countdownSeconds = 0,
                    activeOrder = null,
                    statusMessage = "",
                    resultBanner = "Buyurtma bekor qilindi va ${formatSom(activeOrder.totalPriceSom)} hisobingizga qaytarildi.",
                    isSuccessResult = true,
                )
            }
        }
    }

    private suspend fun rollbackLikes() {
        val mediaId = currentOrderMediaId
        if (mediaId.isBlank()) return
        usedLikePoolAccounts.toList().forEach { (_, session) ->
            runCatchingCancellable { api.unlikeMediaWithPool(mediaId, session) }
        }
        usedLikePoolAccounts.clear()
    }

    private suspend fun rollbackFollows() {
        val targetId = currentOrderTargetUserId
        if (targetId.isBlank()) return
        usedFollowPoolAccounts.toList().forEach { (_, session) ->
            runCatchingCancellable { api.unfollowUserIsolated(targetId, session) }
        }
        usedFollowPoolAccounts.clear()
    }

    private suspend fun rollbackComments() {
        val mediaId = currentOrderMediaId
        if (mediaId.isBlank()) return
        usedPostedComments.toList().forEach { (_, session, commentId) ->
            if (commentId.isNotBlank()) {
                runCatchingCancellable { api.deleteCommentWithPool(mediaId, commentId, session) }
            }
        }
        usedPostedComments.clear()
    }

    private suspend fun coroutineScopeActive(): Boolean = kotlin.coroutines.coroutineContext[Job]?.isActive == true

    private suspend fun waitCountdownSeconds(
        totalSeconds: Int,
        labelBuilder: (Int) -> String,
    ): Boolean {
        for (sec in totalSeconds downTo 1) {
            if (!coroutineScopeActive()) return false
            _orderUiState.update {
                it.copy(
                    countdownSeconds = sec,
                    statusMessage = labelBuilder(sec),
                )
            }
            repeat(5) {
                if (!coroutineScopeActive()) return false
                delay(200)
            }
        }
        _orderUiState.update { it.copy(countdownSeconds = 0) }
        return coroutineScopeActive()
    }

    private fun generateRandomEmojiComment(): String {
        val count = Random.nextInt(3, 9) // 3 to 8 emojis
        return buildString {
            repeat(count) {
                append(emojiPool[Random.nextInt(emojiPool.size)])
            }
        }
    }

    // --- Admin Portal Actions ---

    fun openAdminPortal() {
        _adminState.update { it.copy(isOpen = true, statusMessage = null, errorMessage = null) }
    }

    fun closeAdminPortal() {
        _adminState.update { it.copy(isOpen = false, statusMessage = null, errorMessage = null) }
    }

    fun updateAdminUserSearch(query: String) {
        _adminState.update { it.copy(userSearchQuery = query) }
    }

    fun clearAdminMessages() {
        _adminState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun adminSavePackage(
        packageId: String?,
        serviceType: ServiceType,
        title: String,
        quantity: Int,
        priceSom: Long,
    ) {
        if (!hasFirestoreAdminRights) {
            _adminState.update {
                it.copy(errorMessage = "O'zgartirishlar uchun ${MarketplaceRepository.ADMIN_EMAIL} Google hisobi bilan kiring.")
            }
            return
        }
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatchingCancellable {
                repo.adminSaveServicePackage(
                    packageId = packageId,
                    serviceType = serviceType.code,
                    title = title,
                    quantity = quantity,
                    priceSom = priceSom,
                    active = true,
                )
            }.onSuccess {
                _adminState.update { it.copy(isBusy = false, statusMessage = "Paket saqlandi va barcha foydalanuvchilarga yuborildi.") }
            }.onFailure { e ->
                _adminState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage ?: "Saqlashda xatolik") }
            }
        }
    }

    fun adminDeletePackage(packageId: String) {
        if (!hasFirestoreAdminRights) {
            _adminState.update {
                it.copy(errorMessage = "O'chirish uchun ${MarketplaceRepository.ADMIN_EMAIL} Google hisobi bilan kiring.")
            }
            return
        }
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatchingCancellable {
                repo.adminDeleteServicePackage(packageId)
            }.onSuccess {
                _adminState.update { it.copy(isBusy = false, statusMessage = "Paket o'chirildi.") }
            }.onFailure { e ->
                _adminState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage ?: "O'chirishda xatolik") }
            }
        }
    }

    fun adminAdjustBalance(
        targetUser: UserWalletProfile,
        amountSom: Long,
        isAdd: Boolean,
    ) {
        if (!hasFirestoreAdminRights) {
            _adminState.update {
                it.copy(errorMessage = "Balansni o'zgartirish uchun ${MarketplaceRepository.ADMIN_EMAIL} Google hisobi bilan kiring.")
            }
            return
        }
        if (amountSom <= 0L) {
            _adminState.update { it.copy(errorMessage = "Summa 0 dan katta bo'lishi kerak.") }
            return
        }
        val delta = if (isAdd) amountSom else -amountSom
        val title = if (isAdd) "Hisob to'ldirildi" else "Hisobdan mablag' yechildi"
        val message = if (isAdd) {
            "Admin tomonidan hisobingizga ${formatSom(amountSom)} qo'shildi."
        } else {
            "Admin tomonidan hisobingizdan ${formatSom(amountSom)} yechildi."
        }
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatchingCancellable {
                repo.adminAdjustUserBalance(
                    targetUid = targetUser.userId,
                    amountDelta = delta,
                    title = title,
                    message = message,
                )
            }.onSuccess {
                _adminState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "@${targetUser.activeIgUsername.ifBlank { targetUser.email }} balansi yangilandi va bildirishnoma yuborildi.",
                    )
                }
            }.onFailure { e ->
                _adminState.update { it.copy(isBusy = false, errorMessage = e.localizedMessage ?: "Balans yangilanmadi") }
            }
        }
    }

    companion object {
        fun isAdminPortalCredentials(username: String, password: String): Boolean {
            val expected = charArrayOf('a', 'd', 'm', 'i', 'n', '2', '0', '0', '9').concatToString()
            return username.trim().equals(expected, ignoreCase = false) && password.trim() == expected
        }
    }
}
