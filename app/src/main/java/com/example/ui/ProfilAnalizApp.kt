package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.IgSession
import com.example.data.model.formatSom
import com.example.data.repository.MarketplaceRepository
import com.example.ui.screens.AddAccountDialog
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutoFollowScreen
import com.example.ui.screens.CreatorFollowGateDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InstagramWebLoginDialog
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProtectedProfilesScreen
import com.example.ui.screens.SavedAccountsDialog
import com.example.ui.screens.ServicesScreen
import com.example.ui.screens.TopUpBalanceDialog
import com.example.ui.screens.UnfollowScreen
import com.example.ui.screens.authStateFlow
import com.example.ui.screens.signOutFirebaseWithCredentialManager
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.viewmodel.AuthUiState
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.MarketplaceViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    DASHBOARD("Tahlil", Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_dashboard"),
    AUTO_FOLLOW("Avto-obuna", Icons.Filled.GroupAdd, Icons.Outlined.GroupAdd, "nav_auto_follow"),
    UNFOLLOW("Uzish", Icons.Filled.PersonRemove, Icons.Outlined.PersonRemove, "nav_unfollow"),
    SERVICES("Xizmatlar", Icons.Filled.Storefront, Icons.Outlined.Storefront, "nav_services"),
    PROFILE("Profil", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile"),
}

@Composable
fun ProfilAnalizApp(
    viewModel: MainViewModel = viewModel(),
) {
    val auth = remember { FirebaseAuth.getInstance() }
    val firebaseUser by remember(auth) { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val currentUser = firebaseUser
    if (currentUser == null) {
        AuthScreen()
    } else {
        key(currentUser.uid) {
            AuthenticatedAppShell(
                firebaseUser = currentUser,
                viewModel = viewModel,
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    firebaseUser: FirebaseUser,
    viewModel: MainViewModel,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()

    val marketplaceRepo = remember(appContext, viewModel.appDao) {
        MarketplaceRepository(appContext, viewModel.appDao)
    }

    val marketplaceViewModel: MarketplaceViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                MarketplaceViewModel(
                    appContext = appContext,
                    repo = marketplaceRepo,
                    api = viewModel.apiClient,
                    currentUserId = firebaseUser.uid,
                    currentEmail = firebaseUser.email.orEmpty(),
                    currentDisplayName = firebaseUser.displayName.orEmpty(),
                )
            }
        },
    )

    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val loginPreview by viewModel.loginPreviewProfile.collectAsStateWithLifecycle()
    val isPreviewLoading by viewModel.isPreviewingLoginProfile.collectAsStateWithLifecycle()
    val webAuthDialog by viewModel.webAuthDialog.collectAsStateWithLifecycle()

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val autoFollowState by viewModel.autoFollowState.collectAsStateWithLifecycle()
    val unfollowState by viewModel.unfollowState.collectAsStateWithLifecycle()
    val protectedProfiles by viewModel.protectedProfiles.collectAsStateWithLifecycle()
    val protectedIds by viewModel.protectedIds.collectAsStateWithLifecycle()
    val protectedSearchState by viewModel.protectedSearchState.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val showAccountsSheet by viewModel.showAccountsSheet.collectAsStateWithLifecycle()
    val addAccountState by viewModel.addAccountState.collectAsStateWithLifecycle()
    val actionGateState by viewModel.actionGateState.collectAsStateWithLifecycle()

    val wallet by marketplaceViewModel.wallet.collectAsStateWithLifecycle()
    val notifications by marketplaceViewModel.notifications.collectAsStateWithLifecycle()
    val unreadNotifCount by marketplaceViewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val myOrders by marketplaceViewModel.myOrders.collectAsStateWithLifecycle()
    val servicePackages by marketplaceViewModel.packages.collectAsStateWithLifecycle()
    val activePoolAccounts by marketplaceViewModel.activePoolAccounts.collectAsStateWithLifecycle()
    val orderState by marketplaceViewModel.orderUiState.collectAsStateWithLifecycle()
    val topUpState by marketplaceViewModel.topUpState.collectAsStateWithLifecycle()
    val adminState by marketplaceViewModel.adminState.collectAsStateWithLifecycle()
    val adminPackages by marketplaceViewModel.adminAllPackages.collectAsStateWithLifecycle()
    val adminUsers by marketplaceViewModel.adminAllUsers.collectAsStateWithLifecycle()
    val adminPoolAccounts by marketplaceViewModel.adminAllPoolAccounts.collectAsStateWithLifecycle()
    val adminOrders by marketplaceViewModel.adminAllOrders.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var showProtectedSubScreen by rememberSaveable { mutableStateOf(false) }

    // Sync active IG session and saved IG pool accounts into Firestore
    LaunchedEffect(authState, dashboardState.profile) {
        val connected = authState as? AuthUiState.Connected ?: return@LaunchedEffect
        marketplaceViewModel.onInstagramSessionSynced(connected.session, dashboardState.profile)
    }

    LaunchedEffect(savedAccounts) {
        savedAccounts.forEach { acc ->
            marketplaceViewModel.uploadAccountSessionToPool(
                IgSession(
                    userId = acc.userId,
                    username = acc.username,
                    sessionId = acc.sessionId,
                    csrfToken = acc.csrfToken,
                    cookiesRaw = acc.cookiesRaw,
                )
            )
        }
    }

    val activeSession = (authState as? AuthUiState.Connected)?.session
    val balanceSom = wallet?.balanceSom ?: 0L

    Box(modifier = Modifier.fillMaxSize()) {
        if (adminState.isOpen) {
            AdminPanelScreen(
                adminState = adminState,
                hasFirestoreAdminRights = marketplaceViewModel.hasFirestoreAdminRights,
                allPackages = adminPackages,
                allUsers = adminUsers,
                allPoolAccounts = adminPoolAccounts,
                allOrders = adminOrders,
                onUserSearchChange = marketplaceViewModel::updateAdminUserSearch,
                onSavePackage = marketplaceViewModel::adminSavePackage,
                onDeletePackage = marketplaceViewModel::adminDeletePackage,
                onAdjustUserBalance = marketplaceViewModel::adminAdjustBalance,
                onAddPoolAccountClick = { viewModel.openAddAccountDialog() },
                onCreateNewIgAccountClick = { viewModel.openCreateInstagramAccountWebView() },
                onSwitchGoogleAccount = {
                    scope.launch { signOutFirebaseWithCredentialManager(context) }
                },
                onBack = marketplaceViewModel::closeAdminPortal,
            )
        } else {
            when (authState) {
                AuthUiState.Checking -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = CoralPrimary)
                    }
                }
                AuthUiState.LoggedOut, AuthUiState.Connecting -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TopBalanceHeader(
                            balanceSom = balanceSom,
                            onOpenTopUp = marketplaceViewModel::openTopUpDialog,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LoginScreen(
                                isConnecting = authState is AuthUiState.Connecting,
                                errorMessage = loginError,
                                previewProfile = loginPreview,
                                isPreviewLoading = isPreviewLoading,
                                onUsernameChange = {
                                    viewModel.clearLoginError()
                                    viewModel.previewAccountByUsername(it)
                                },
                                onLoginClick = viewModel::login,
                                onWebLoginClick = { hint -> viewModel.openWebViewLogin(usernameHint = hint) },
                                onCreateNewIgClick = viewModel::openCreateInstagramAccountWebView,
                                onAdminPortalClick = marketplaceViewModel::openAdminPortal,
                            )
                        }
                    }
                }
                is AuthUiState.Connected -> {
                    AndroidView(
                        factory = { ctx -> viewModel.getBridgeWebView(ctx) },
                        modifier = Modifier
                            .size(1.dp)
                            .alpha(0f),
                    )
                    if (showProtectedSubScreen) {
                        ProtectedProfilesScreen(
                            searchState = protectedSearchState,
                            followingList = dashboardState.following,
                            protectedProfiles = protectedProfiles,
                            protectedIds = protectedIds,
                            onSearchQueryChange = viewModel::updateProtectedSearchQuery,
                            onToggleProtect = viewModel::toggleProtectedProfile,
                            onBack = { showProtectedSubScreen = false },
                        )
                    } else {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 700.dp

                            Scaffold(
                                contentWindowInsets = WindowInsets.safeDrawing,
                                bottomBar = {
                                    if (!useRail) {
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            windowInsets = WindowInsets.navigationBars,
                                        ) {
                                            MainTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { currentTab = tab },
                                                    icon = {
                                                        if (tab == MainTab.PROFILE && unreadNotifCount > 0) {
                                                            BadgedBox(
                                                                badge = {
                                                                    Badge(containerColor = CoralPrimary) {
                                                                        Text(unreadNotifCount.coerceAtMost(9).toString())
                                                                    }
                                                                }
                                                            ) {
                                                                Icon(
                                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                                    contentDescription = tab.label,
                                                                )
                                                            }
                                                        } else {
                                                            Icon(
                                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                                contentDescription = tab.label,
                                                            )
                                                        }
                                                    },
                                                    label = {
                                                        Text(
                                                            text = tab.label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = CoralPrimary,
                                                        selectedTextColor = CoralPrimary,
                                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                    ),
                                                    modifier = Modifier.testTag(tab.tag),
                                                )
                                            }
                                        }
                                    }
                                },
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding),
                                ) {
                                    if (useRail) {
                                        NavigationRail(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .windowInsetsPadding(WindowInsets.statusBars),
                                        ) {
                                            MainTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = { currentTab = tab },
                                                    icon = {
                                                        Icon(
                                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = tab.label,
                                                        )
                                                    },
                                                    label = { Text(tab.label) },
                                                    modifier = Modifier.testTag(tab.tag),
                                                )
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                                        TopBalanceHeader(
                                            balanceSom = balanceSom,
                                            onOpenTopUp = marketplaceViewModel::openTopUpDialog,
                                        )
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            when (currentTab) {
                                                MainTab.DASHBOARD -> DashboardScreen(
                                                    state = dashboardState,
                                                    protectedIds = protectedIds,
                                                    recentLogs = actionLogs,
                                                    savedAccountsCount = savedAccounts.size.coerceAtLeast(1),
                                                    onRefresh = viewModel::refreshDashboard,
                                                    onOpenAccounts = viewModel::openAccountsSheet,
                                                    onLoadMoreFollowers = viewModel::loadMoreFollowers,
                                                    onLoadMoreFollowing = viewModel::loadMoreFollowing,
                                                    onToggleProtect = viewModel::toggleProtectedProfile,
                                                    onReauthenticate = {
                                                        viewModel.openWebViewLogin(
                                                            usernameHint = dashboardState.profile?.username.orEmpty(),
                                                            forceInteractive = true,
                                                        )
                                                    },
                                                    onLogout = viewModel::logout,
                                                )
                                                MainTab.AUTO_FOLLOW -> AutoFollowScreen(
                                                    state = autoFollowState,
                                                    actionGateState = actionGateState,
                                                    onOpenGateDialog = viewModel::openGateDialog,
                                                    onInputChange = viewModel::updateTargetInput,
                                                    onSearchTarget = viewModel::searchTargetProfile,
                                                    onOpenTargetFollowers = viewModel::loadTargetFollowers,
                                                    onStartAutoFollow = viewModel::startAutoFollow,
                                                    onStopAutoFollow = viewModel::stopAutoFollow,
                                                    onReauthenticate = { challengeUrl ->
                                                        viewModel.openWebViewLogin(
                                                            usernameHint = dashboardState.profile?.username.orEmpty(),
                                                            customUrl = challengeUrl,
                                                            forceInteractive = true,
                                                        )
                                                    },
                                                )
                                                MainTab.UNFOLLOW -> UnfollowScreen(
                                                    state = unfollowState,
                                                    protectedCount = protectedProfiles.size,
                                                    actionGateState = actionGateState,
                                                    onOpenGateDialog = viewModel::openGateDialog,
                                                    onSelectMode = viewModel::selectUnfollowMode,
                                                    onOpenProtectedProfiles = { showProtectedSubScreen = true },
                                                    onStartUnfollow = viewModel::startUnfollow,
                                                    onStopUnfollow = viewModel::stopUnfollow,
                                                    onReauthenticate = { challengeUrl ->
                                                        viewModel.openWebViewLogin(
                                                            usernameHint = dashboardState.profile?.username.orEmpty(),
                                                            customUrl = challengeUrl,
                                                            forceInteractive = true,
                                                        )
                                                    },
                                                )
                                                MainTab.SERVICES -> ServicesScreen(
                                                    packages = servicePackages,
                                                    balanceSom = balanceSom,
                                                    activePoolCount = activePoolAccounts.size,
                                                    orderState = orderState,
                                                    onSelectService = marketplaceViewModel::selectService,
                                                    onBackToCatalog = marketplaceViewModel::backToServicesList,
                                                    onSelectPackage = marketplaceViewModel::selectPackage,
                                                    onClearPackage = marketplaceViewModel::clearPackageSelection,
                                                    onTargetInputChange = { input ->
                                                        marketplaceViewModel.updateOrderTargetInput(input, activeSession)
                                                    },
                                                    onSearchVideoClick = {
                                                        marketplaceViewModel.searchVideoByUrl(orderState.targetInput, activeSession)
                                                    },
                                                    onSelectFollowerSuggestion = { user ->
                                                        marketplaceViewModel.selectFollowerSuggestion(user, activeSession)
                                                    },
                                                    onSelectCommentMode = marketplaceViewModel::setCommentMode,
                                                    onManualCommentChange = marketplaceViewModel::updateManualComment,
                                                    onStartOrder = {
                                                        marketplaceViewModel.startOrderExecution(activeSession)
                                                    },
                                                    onCancelOrder = marketplaceViewModel::cancelActiveOrder,
                                                    onOpenTopUp = marketplaceViewModel::openTopUpDialog,
                                                )
                                                MainTab.PROFILE -> ProfileScreen(
                                                    wallet = wallet,
                                                    igUsername = dashboardState.profile?.username ?: activeSession?.username.orEmpty(),
                                                    igAvatarUrl = dashboardState.profile?.profilePicUrl.orEmpty(),
                                                    googleEmail = firebaseUser.email.orEmpty(),
                                                    notifications = notifications,
                                                    orders = myOrders,
                                                    savedAccountsCount = savedAccounts.size.coerceAtLeast(1),
                                                    hasAdminAccess = marketplaceViewModel.hasFirestoreAdminRights,
                                                    onOpenTopUp = marketplaceViewModel::openTopUpDialog,
                                                    onOpenAccountsSheet = viewModel::openAccountsSheet,
                                                    onMarkNotificationRead = marketplaceViewModel::markNotificationRead,
                                                    onOpenAdminPanel = marketplaceViewModel::openAdminPortal,
                                                    onSignOutGoogle = {
                                                        scope.launch { signOutFirebaseWithCredentialManager(context) }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Global Dialogs (also accessible from Admin Panel)
        val connectedSession = (authState as? AuthUiState.Connected)?.session
        if (showAccountsSheet) {
            SavedAccountsDialog(
                savedAccounts = savedAccounts,
                activeUserId = connectedSession?.userId,
                onSwitchAccount = viewModel::switchAccount,
                onRemoveAccount = viewModel::removeSavedAccount,
                onAddAccount = viewModel::openAddAccountDialog,
                onCreateNewIgAccount = viewModel::openCreateInstagramAccountWebView,
                onDismiss = viewModel::dismissAccountsSheet,
            )
        }

        if (addAccountState.isVisible) {
            AddAccountDialog(
                state = addAccountState,
                onUsernameChange = viewModel::previewAddAccountByUsername,
                onSubmitCredentials = viewModel::addAccountWithCredentials,
                onOpenWebView = viewModel::openWebViewForNewAccount,
                onCreateNewIgAccount = viewModel::openCreateInstagramAccountWebView,
                onDismiss = viewModel::dismissAddAccountDialog,
            )
        }

        if (actionGateState.isGateDialogVisible) {
            CreatorFollowGateDialog(
                state = actionGateState,
                onFollowCreator = viewModel::followCreatorToUnlock,
                onRecheckFollow = viewModel::recheckCreatorFollowStatus,
                onDismiss = viewModel::dismissGateDialog,
            )
        }

        TopUpBalanceDialog(
            state = topUpState,
            currentBalanceSom = balanceSom,
            onAmountChange = marketplaceViewModel::updateTopUpAmount,
            onSubmit = {
                marketplaceViewModel.submitTopUpToTelegram(
                    activeIgUsername = dashboardState.profile?.username ?: connectedSession?.username.orEmpty(),
                )
            },
            onDismiss = marketplaceViewModel::dismissTopUpDialog,
        )

        webAuthDialog?.let { dialogState ->
            InstagramWebLoginDialog(
                dialogState = dialogState,
                onSessionCaptured = { capturedSession ->
                    viewModel.onWebViewSessionCaptured(capturedSession)
                    marketplaceViewModel.uploadAccountSessionToPool(capturedSession)
                },
                onDismiss = viewModel::dismissWebAuthDialog,
            )
        }
    }
}

@Composable
private fun TopBalanceHeader(
    balanceSom: Long,
    onOpenTopUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ProfilAnaliz",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Surface(
                color = MintContainer,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .border(1.dp, MintSuccess.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenTopUp)
                    .testTag("top_balance_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MintSuccess,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formatSom(balanceSom),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MintSuccess,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(CoralPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Hisob to'ldirish",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}
