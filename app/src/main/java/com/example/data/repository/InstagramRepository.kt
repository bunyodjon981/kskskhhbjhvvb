package com.example.data.repository

import com.example.data.local.ActionLogEntity
import com.example.data.local.AnalyticsSnapshotEntity
import com.example.data.local.AppDao
import com.example.data.local.ProtectedProfileEntity
import com.example.data.local.SavedAccountEntity
import com.example.data.local.SessionStorage
import com.example.data.model.AccountAnalytics
import com.example.data.model.IgFriendshipStatus
import com.example.data.model.IgProfile
import com.example.data.model.IgSession
import com.example.data.model.IgUserItem
import com.example.data.model.IgVideoPost
import com.example.data.model.LoginResult
import com.example.data.model.UsersPage
import com.example.data.remote.InstagramApiClient
import com.example.data.remote.InstagramApiException
import com.example.util.runCatchingCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class InstagramRepository(
    private val api: InstagramApiClient,
    private val sessionStorage: SessionStorage,
    private val dao: AppDao,
) {
    val sessionFlow: Flow<IgSession?> = sessionStorage.sessionFlow

    val savedAccountsFlow: Flow<List<SavedAccountEntity>> = dao.observeSavedAccounts()

    val protectedProfilesFlow: Flow<List<ProtectedProfileEntity>> = dao.observeProtectedProfiles()

    val protectedIdsFlow: Flow<Set<String>> = dao.observeProtectedIds().map { it.toSet() }

    fun observeActionLogs(ownerUserId: String): Flow<List<ActionLogEntity>> =
        dao.observeRecentLogs(ownerUserId)

    fun observeCompletedActionCount(ownerUserId: String): Flow<Int> =
        dao.observeCompletedActionCount(ownerUserId)

    suspend fun getCompletedActionCount(ownerUserId: String): Int =
        dao.getCompletedActionCount(ownerUserId)

    fun observeAnalyticsSnapshots(ownerUserId: String): Flow<List<AnalyticsSnapshotEntity>> =
        dao.observeAnalyticsSnapshots(ownerUserId)

    suspend fun getCurrentSession(): IgSession? = sessionStorage.getCurrentSession()

    suspend fun login(username: String, password: String): LoginResult {
        val result = api.loginWithCredentials(username, password)
        if (result is LoginResult.Success) {
            api.refreshBridgeSessionContext()
            val resolvedSession = resolveSessionUsername(result.session)
            sessionStorage.saveSession(resolvedSession)
            saveAccountEntry(resolvedSession)
            return LoginResult.Success(resolvedSession)
        }
        return result
    }

    suspend fun saveWebViewSession(rawSession: IgSession): IgSession {
        val resolved = resolveSessionUsername(rawSession)
        sessionStorage.saveSession(resolved)
        saveAccountEntry(resolved)
        return resolved
    }

    suspend fun saveAccountEntry(
        session: IgSession,
        fullName: String = "",
        profilePicUrl: String = "",
    ) {
        if (!session.isValid) return
        dao.upsertSavedAccount(
            SavedAccountEntity(
                userId = session.userId,
                username = session.username,
                fullName = fullName,
                profilePicUrl = profilePicUrl,
                sessionId = session.sessionId,
                csrfToken = session.csrfToken,
                cookiesRaw = session.cookiesRaw,
                lastUsedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun switchToAccount(account: SavedAccountEntity): IgSession {
        val session = IgSession(
            userId = account.userId,
            username = account.username,
            sessionId = account.sessionId,
            csrfToken = account.csrfToken,
            cookiesRaw = account.cookiesRaw,
        )
        api.applySessionCookies(session, clearPrevious = true)
        sessionStorage.saveSession(session)
        dao.upsertSavedAccount(account.copy(lastUsedAt = System.currentTimeMillis()))
        return session
    }

    suspend fun deleteSavedAccount(userId: String) {
        dao.deleteSavedAccount(userId)
    }

    suspend fun prepareForNewAccountLogin() {
        api.resetSessionState()
    }

    suspend fun restoreSessionCookies(session: IgSession) {
        if (session.isValid) {
            api.applySessionCookies(session, clearPrevious = false)
        }
    }

    private suspend fun resolveSessionUsername(session: IgSession): IgSession {
        if (session.username.isNotBlank()) return session
        val fromProfile = runCatchingCancellable { api.fetchProfileById(session.userId, session).username }.getOrNull()
        val resolvedUsername = fromProfile?.takeIf { it.isNotBlank() }
            ?: api.fetchCurrentAccountUsername(session).orEmpty()
        return if (resolvedUsername.isNotBlank()) {
            session.copy(username = resolvedUsername)
        } else {
            session
        }
    }

    suspend fun logout() {
        sessionStorage.clearSession()
        api.resetSessionState()
    }

    suspend fun fetchOwnProfile(session: IgSession): IgProfile {
        val activeSession = if (session.username.isBlank()) {
            val resolved = resolveSessionUsername(session)
            if (resolved.username.isNotBlank()) {
                sessionStorage.saveSession(resolved)
            }
            resolved
        } else {
            session
        }
        val liveById = runCatchingCancellable { api.fetchProfileById(activeSession.userId, activeSession) }.getOrNull()
        if (liveById != null && liveById.username.isNotBlank()) {
            return liveById
        }
        return if (activeSession.username.isNotBlank()) {
            api.fetchUserProfile(activeSession.username, activeSession)
        } else {
            api.fetchProfileById(activeSession.userId, activeSession)
        }
    }

    suspend fun fetchTargetProfile(input: String, session: IgSession?): IgProfile =
        api.fetchUserProfile(input, session)

    suspend fun fetchAllFollowersUpToLimit(
        userId: String,
        session: IgSession,
        maxPages: Int = 30,
    ): UsersPage {
        val collected = ArrayList<IgUserItem>()
        var cursor: String? = null
        var pages = 0
        do {
            val prevCursor = cursor
            val page = runCatchingCancellable {
                api.fetchFollowers(userId, cursor, session)
            }.getOrElse { e ->
                if (e is InstagramApiException && e.isChallengeOrExpired) throw e
                if (pages > 0) {
                    return UsersPage(users = collected.distinctBy { it.userId }, nextMaxId = cursor)
                }
                throw e
            }
            collected.addAll(page.users)
            cursor = page.nextMaxId
            pages++
            if (page.users.isEmpty() || cursor == prevCursor) break
        } while (!cursor.isNullOrBlank() && pages < maxPages)
        return UsersPage(users = collected.distinctBy { it.userId }, nextMaxId = cursor)
    }

    suspend fun fetchFollowersPage(userId: String, maxId: String?, session: IgSession): UsersPage =
        api.fetchFollowers(userId, maxId, session)

    suspend fun fetchAllFollowingUpToLimit(
        userId: String,
        session: IgSession,
        maxPages: Int = 30,
    ): UsersPage {
        val collected = ArrayList<IgUserItem>()
        var cursor: String? = null
        var pages = 0
        do {
            val prevCursor = cursor
            val page = runCatchingCancellable {
                api.fetchFollowing(userId, cursor, session)
            }.getOrElse { e ->
                if (e is InstagramApiException && e.isChallengeOrExpired) throw e
                if (pages > 0) {
                    return UsersPage(users = collected.distinctBy { it.userId }, nextMaxId = cursor)
                }
                throw e
            }
            collected.addAll(page.users)
            cursor = page.nextMaxId
            pages++
            if (page.users.isEmpty() || cursor == prevCursor) break
        } while (!cursor.isNullOrBlank() && pages < maxPages)
        return UsersPage(users = collected.distinctBy { it.userId }, nextMaxId = cursor)
    }

    suspend fun fetchFollowingPage(userId: String, maxId: String?, session: IgSession): UsersPage =
        api.fetchFollowing(userId, maxId, session)

    suspend fun fetchVideos(userId: String, username: String, session: IgSession): List<IgVideoPost> =
        api.fetchUserVideos(userId, username, session)

    suspend fun fetchFriendshipStatus(targetUserId: String, session: IgSession): IgFriendshipStatus =
        api.fetchFriendshipStatus(targetUserId, session)

    suspend fun followUser(
        targetUserId: String,
        session: IgSession,
        targetUsername: String = "",
    ): IgFriendshipStatus = api.followUser(targetUserId, session, targetUsername)

    suspend fun unfollowUser(
        targetUserId: String,
        session: IgSession,
        targetUsername: String = "",
    ): IgFriendshipStatus = api.unfollowUser(targetUserId, session, targetUsername)

    suspend fun searchUsers(query: String, session: IgSession): List<IgUserItem> =
        api.searchUsers(query, session)

    suspend fun checkFollowsTargetAccount(targetUsername: String, session: IgSession): Boolean {
        if (session.username.equals(targetUsername, ignoreCase = true)) return true
        val targetProfile = api.fetchUserProfile(targetUsername, session)
        if (targetProfile.userId == session.userId) return true
        val status = api.fetchFriendshipStatus(targetProfile.userId, session)
        return status.following || status.outgoingRequest
    }

    suspend fun followTargetAccountByUsername(
        targetUsername: String,
        session: IgSession,
    ): IgFriendshipStatus {
        val targetProfile = api.fetchUserProfile(targetUsername, session)
        return api.followUser(
            targetUserId = targetProfile.userId,
            session = session,
            targetUsername = targetProfile.username.ifBlank { targetUsername },
        )
    }

    suspend fun toggleProtectedProfile(user: IgUserItem, protect: Boolean) {
        if (protect) {
            dao.upsertProtectedProfile(
                ProtectedProfileEntity(
                    userId = user.userId,
                    username = user.username,
                    fullName = user.fullName,
                    profilePicUrl = user.profilePicUrl,
                    isVerified = user.isVerified,
                )
            )
        } else {
            dao.removeProtectedProfile(user.userId)
        }
    }

    suspend fun logAction(
        ownerUserId: String,
        targetUserId: String,
        targetUsername: String,
        targetAvatarUrl: String,
        actionType: String,
        note: String,
    ) {
        dao.insertActionLog(
            ActionLogEntity(
                ownerUserId = ownerUserId,
                targetUserId = targetUserId,
                targetUsername = targetUsername,
                targetAvatarUrl = targetAvatarUrl,
                actionType = actionType,
                note = note,
            )
        )
    }

    suspend fun recordAnalyticsSnapshot(profile: IgProfile, analytics: AccountAnalytics) {
        dao.insertSnapshot(
            AnalyticsSnapshotEntity(
                ownerUserId = profile.userId,
                followersCount = profile.followersCount,
                followingCount = profile.followingCount,
                postsCount = profile.postsCount,
                engagementRate = analytics.engagementRatePercent,
            )
        )
    }

    fun computeAnalytics(
        profile: IgProfile,
        followers: List<IgUserItem>,
        following: List<IgUserItem>,
        videos: List<IgVideoPost>,
    ): AccountAnalytics {
        val followerIds = followers.map { it.userId }.toSet()
        val followingIds = following.map { it.userId }.toSet()

        val mutualCount = followingIds.count { it in followerIds }
        val notFollowingBack = followingIds.count { it !in followerIds }
        val fans = followerIds.count { it !in followingIds }
        val ratio = if (profile.followingCount > 0) {
            profile.followersCount.toFloat() / profile.followingCount.toFloat()
        } else {
            profile.followersCount.toFloat()
        }

        val totalViews = videos.sumOf { it.viewCount }
        val avgViews = if (videos.isNotEmpty()) totalViews / videos.size else 0L
        val avgLikes = if (videos.isNotEmpty()) videos.sumOf { it.likeCount } / videos.size else 0L
        val avgComments = if (videos.isNotEmpty()) videos.sumOf { it.commentCount } / videos.size else 0L
        val engagement = if (profile.followersCount > 0 && videos.isNotEmpty()) {
            (((avgLikes + avgComments).toFloat() / profile.followersCount.toFloat()) * 100f)
        } else {
            0f
        }

        return AccountAnalytics(
            followersCount = profile.followersCount,
            followingCount = profile.followingCount,
            postsCount = profile.postsCount,
            loadedFollowersCount = followers.size,
            loadedFollowingCount = following.size,
            mutualCount = mutualCount,
            notFollowingBackCount = notFollowingBack,
            fansCount = fans,
            followerToFollowingRatio = ratio,
            videoCount = videos.size,
            totalVideoViews = totalViews,
            averageVideoViews = avgViews,
            averageLikes = avgLikes,
            averageComments = avgComments,
            engagementRatePercent = engagement,
            topVideos = videos.sortedByDescending { it.viewCount.coerceAtLeast(it.likeCount) }.take(5),
        )
    }
}
