package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PoolIgAccount
import com.example.data.model.ServiceOrder
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.model.UserWalletProfile
import com.example.data.model.formatSom
import com.example.data.repository.MarketplaceRepository
import com.example.ui.components.AvatarImage
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSecondary
import com.example.ui.viewmodel.AdminPortalUiState

@Composable
fun AdminPanelScreen(
    adminState: AdminPortalUiState,
    hasFirestoreAdminRights: Boolean,
    allPackages: List<ServicePackage>,
    allUsers: List<UserWalletProfile>,
    allPoolAccounts: List<PoolIgAccount>,
    allOrders: List<ServiceOrder>,
    onUserSearchChange: (String) -> Unit,
    onSavePackage: (String?, ServiceType, String, Int, Long) -> Unit,
    onDeletePackage: (String) -> Unit,
    onAdjustUserBalance: (UserWalletProfile, Long, Boolean) -> Unit,
    onAddPoolAccountClick: () -> Unit,
    onCreateNewIgAccountClick: () -> Unit,
    onSwitchGoogleAccount: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Statistika", "Xizmatlar", "Foydalanuvchilar", "Hisoblar")

    var showPackageEditor by remember { mutableStateOf(false) }
    var editingPackage by remember { mutableStateOf<ServicePackage?>(null) }
    var selectedUserForBalance by remember { mutableStateOf<UserWalletProfile?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Admin Panel",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Xizmatlar, foydalanuvchilar balansi va IG hisoblar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = {
                        editingPackage = null
                        showPackageEditor = true
                    },
                    containerColor = CoralPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("admin_add_package_fab"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Yangi paket qo'shish")
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
            if (!hasFirestoreAdminRights) {
                Surface(
                    color = ErrorContainerDark,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Bulutdagi balans va tariflarni o'zgartirish uchun ${MarketplaceRepository.ADMIN_EMAIL} Google hisobi bilan kirish talab qilinadi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRed,
                        )
                        OutlinedButton(onClick = onSwitchGoogleAccount, shape = RoundedCornerShape(10.dp)) {
                            Text("Admin Google hisobiga o'tish")
                        }
                    }
                }
            }

            if (adminState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CoralPrimary)
            }

            if (!adminState.statusMessage.isNullOrBlank()) {
                Surface(
                    color = MintContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = adminState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MintSuccess,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (!adminState.errorMessage.isNullOrBlank()) {
                Surface(
                    color = ErrorContainerDark,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = adminState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background,
                edgePadding = 12.dp,
                divider = {},
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = title,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                    )
                }
            }

            when (selectedTab) {
                0 -> AdminStatsTab(
                    totalUsers = allUsers.size,
                    activePoolCount = allPoolAccounts.count { it.active },
                    totalPoolCount = allPoolAccounts.size,
                    totalOrders = allOrders.size,
                    totalRevenue = allOrders.sumOf { it.totalPriceSom - it.refundedSom },
                    onAddPoolAccountClick = onAddPoolAccountClick,
                    onCreateNewIgAccountClick = onCreateNewIgAccountClick,
                )
                1 -> AdminPackagesTab(
                    packages = allPackages,
                    onAddClick = {
                        editingPackage = null
                        showPackageEditor = true
                    },
                    onEditClick = { pkg ->
                        editingPackage = pkg
                        showPackageEditor = true
                    },
                    onDeleteClick = { pkg -> onDeletePackage(pkg.id) },
                )
                2 -> AdminUsersTab(
                    users = allUsers,
                    searchQuery = adminState.userSearchQuery,
                    onSearchChange = onUserSearchChange,
                    onUserClick = { user -> selectedUserForBalance = user },
                )
                3 -> AdminPoolAccountsTab(
                    accounts = allPoolAccounts,
                    onAddPoolAccountClick = onAddPoolAccountClick,
                    onCreateNewIgAccountClick = onCreateNewIgAccountClick,
                )
            }
        }
    }

    if (showPackageEditor) {
        AdminPackageEditorDialog(
            initial = editingPackage,
            onSave = { serviceType, title, qty, price ->
                onSavePackage(editingPackage?.id, serviceType, title, qty, price)
                showPackageEditor = false
            },
            onDismiss = { showPackageEditor = false },
        )
    }

    selectedUserForBalance?.let { targetUser ->
        AdminBalanceDialog(
            user = targetUser,
            onAdjust = { amount, isAdd ->
                onAdjustUserBalance(targetUser, amount, isAdd)
                selectedUserForBalance = null
            },
            onDismiss = { selectedUserForBalance = null },
        )
    }
}

@Composable
private fun AdminStatsTab(
    totalUsers: Int,
    activePoolCount: Int,
    totalPoolCount: Int,
    totalOrders: Int,
    totalRevenue: Long,
    onAddPoolAccountClick: () -> Unit,
    onCreateNewIgAccountClick: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AdminStatBox("Foydalanuvchilar", "$totalUsers ta", VioletSecondary, Modifier.weight(1f))
                AdminStatBox("Faol IG hisoblar", "$activePoolCount / $totalPoolCount", MintSuccess, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AdminStatBox("Buyurtmalar", "$totalOrders ta", AmberTertiary, Modifier.weight(1f))
                AdminStatBox("Jami aylanma", formatSom(totalRevenue), CoralPrimary, Modifier.weight(1f))
            }
        }
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAddPoolAccountClick,
                colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Instagram hisob qo'shish")
            }
        }
        item {
            OutlinedButton(
                onClick = onCreateNewIgAccountClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Yangi Instagram hisob ochish")
            }
        }
    }
}

@Composable
private fun AdminStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun AdminPackagesTab(
    packages: List<ServicePackage>,
    onAddClick: () -> Unit,
    onEditClick: (ServicePackage) -> Unit,
    onDeleteClick: (ServicePackage) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            OutlinedButton(onClick = onAddClick, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Yangi paket qo'shish (+)")
            }
        }
        items(packages, key = { it.id }) { pkg ->
            val service = ServiceType.fromCode(pkg.serviceType)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = pkg.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${service.title} • ${pkg.quantity} dona • ${formatSom(pkg.priceSom)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onEditClick(pkg) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Tahrirlash", tint = VioletSecondary)
                    }
                    IconButton(onClick = { onDeleteClick(pkg) }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "O'chirish", tint = ErrorRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUsersTab(
    users: List<UserWalletProfile>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onUserClick: (UserWalletProfile) -> Unit,
) {
    val filtered = remember(users, searchQuery) {
        val q = searchQuery.trim().removePrefix("@").lowercase()
        if (q.isBlank()) users
        else users.filter {
            it.activeIgUsername.lowercase().contains(q) ||
                it.email.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Instagram username yoki email bo'yicha qidirish...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(filtered, key = { it.userId }) { user ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onUserClick(user) },
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AvatarImage(
                            url = user.activeIgProfilePic,
                            username = user.activeIgUsername.ifBlank { user.displayName.ifBlank { "u" } },
                            size = 44.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (user.activeIgUsername.isNotBlank()) "@${user.activeIgUsername}" else user.displayName.ifBlank { "Hisob" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        StatusBadge(
                            text = formatSom(user.balanceSom),
                            containerColor = MintContainer,
                            contentColor = MintSuccess,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPoolAccountsTab(
    accounts: List<PoolIgAccount>,
    onAddPoolAccountClick: () -> Unit,
    onCreateNewIgAccountClick: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAddPoolAccountClick,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Hisob qo'shish")
                }
                OutlinedButton(
                    onClick = onCreateNewIgAccountClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Yangi IG ochish")
                }
            }
        }
        items(accounts, key = { it.igUserId }) { acc ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AvatarImage(url = acc.profilePicUrl, username = acc.username.ifBlank { "ig" }, size = 40.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (acc.username.isNotBlank()) "@${acc.username}" else "ID: ${acc.igUserId}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        if (acc.fullName.isNotBlank()) {
                            Text(acc.fullName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    StatusBadge(
                        text = if (acc.active) "Faol" else "Uzilgan",
                        containerColor = if (acc.active) MintContainer else ErrorContainerDark,
                        contentColor = if (acc.active) MintSuccess else ErrorRed,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminPackageEditorDialog(
    initial: ServicePackage?,
    onSave: (ServiceType, String, Int, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedService by remember {
        mutableStateOf(ServiceType.fromCode(initial?.serviceType ?: ServiceType.VIDEO_LIKE.code))
    }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var quantityInput by remember { mutableStateOf((initial?.quantity ?: 5).toString()) }
    var priceInput by remember { mutableStateOf((initial?.priceSom ?: 1000L).toString()) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(20.dp).widthIn(max = 440.dp),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (initial == null) "Yangi paket qo'shish" else "Paketni tahrirlash",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Yopish") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ServiceType.entries.forEach { svc ->
                        FilterChip(
                            selected = selectedService == svc,
                            onClick = { selectedService = svc },
                            label = {
                                Text(
                                    when (svc) {
                                        ServiceType.VIDEO_LIKE -> "Like"
                                        ServiceType.FOLLOWERS -> "Obuna"
                                        ServiceType.COMMENT -> "Izoh"
                                    }
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CoralContainer,
                                selectedLabelColor = CoralPrimary,
                            ),
                        )
                    }
                }

                OutlinedTextField(
                    value = quantityInput,
                    onValueChange = { quantityInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Soni (masalan: 5 yoki 10)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Narxi (so'm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nomi (ixtiyoriy, masalan: 20 ta like)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        val qty = quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 5
                        val price = priceInput.toLongOrNull()?.coerceAtLeast(100L) ?: 1000L
                        val finalTitle = title.trim().ifBlank { "$qty ta ${selectedService.unitLabel}" }
                        onSave(selectedService, finalTitle, qty, price)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Saqlash va joylash")
                }
            }
        }
    }
}

@Composable
private fun AdminBalanceDialog(
    user: UserWalletProfile,
    onAdjust: (Long, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var amountInput by remember { mutableStateOf("5000") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(20.dp).widthIn(max = 440.dp),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "@${user.activeIgUsername.ifBlank { user.email }}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Yopish") }
                }
                Text(
                    text = "Joriy balans: ${formatSom(user.balanceSom)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MintSuccess,
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Summa (so'm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onAdjust(amountInput.toLongOrNull() ?: 0L, true) },
                        colors = ButtonDefaults.buttonColors(containerColor = MintSuccess, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Pul qo'shish")
                    }
                    Button(
                        onClick = { onAdjust(amountInput.toLongOrNull() ?: 0L, false) },
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Pul ayirish")
                    }
                }
            }
        }
    }
}
