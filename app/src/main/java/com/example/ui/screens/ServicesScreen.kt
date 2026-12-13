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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.ModeComment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.data.model.CommentMode
import com.example.data.model.IgMediaInfo
import com.example.data.model.IgUserItem
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.model.formatSom
import com.example.ui.components.AvatarImage
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatCompactCount
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSecondary
import com.example.ui.viewmodel.ServiceOrderRunnerUiState
import com.example.ui.viewmodel.TopUpDialogUiState

@Composable
fun ServicesScreen(
    packages: List<ServicePackage>,
    balanceSom: Long,
    activePoolCount: Int,
    orderState: ServiceOrderRunnerUiState,
    onSelectService: (ServiceType) -> Unit,
    onBackToCatalog: () -> Unit,
    onSelectPackage: (ServicePackage) -> Unit,
    onClearPackage: () -> Unit,
    onTargetInputChange: (String) -> Unit,
    onSearchVideoClick: () -> Unit,
    onSelectFollowerSuggestion: (IgUserItem) -> Unit,
    onSelectCommentMode: (CommentMode) -> Unit,
    onManualCommentChange: (Int, String) -> Unit,
    onStartOrder: () -> Unit,
    onCancelOrder: () -> Unit,
    onOpenTopUp: () -> Unit,
) {
    when {
        orderState.selectedPackage != null -> {
            BackHandler(enabled = !orderState.isOrderRunning) { onClearPackage() }
            ServiceOrderExecutionView(
                state = orderState,
                balanceSom = balanceSom,
                onBack = onClearPackage,
                onTargetInputChange = onTargetInputChange,
                onSearchVideoClick = onSearchVideoClick,
                onSelectFollowerSuggestion = onSelectFollowerSuggestion,
                onSelectCommentMode = onSelectCommentMode,
                onManualCommentChange = onManualCommentChange,
                onStartOrder = onStartOrder,
                onCancelOrder = onCancelOrder,
            )
        }
        orderState.selectedService != null -> {
            BackHandler { onBackToCatalog() }
            ServicePackagesView(
                service = orderState.selectedService,
                packages = packages.filter { it.serviceType == orderState.selectedService.code },
                balanceSom = balanceSom,
                errorBanner = orderState.errorBanner,
                onBack = onBackToCatalog,
                onSelectPackage = onSelectPackage,
                onOpenTopUp = onOpenTopUp,
            )
        }
        else -> {
            ServiceCatalogListView(
                packages = packages,
                activePoolCount = activePoolCount,
                onSelectService = onSelectService,
            )
        }
    }
}

@Composable
private fun ServiceCatalogListView(
    packages: List<ServicePackage>,
    activePoolCount: Int,
    onSelectService: (ServiceType) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Xizmatlar bo'limi",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Haqiqiy jonli O'zbek foydalanuvchilar tarmog'i (${activePoolCount} ta faol hisob tayyor). Ban xavfisiz, har 5 soniyada bajariladi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(ServiceType.entries, key = { it.code }) { service ->
            val servicePackages = packages.filter { it.serviceType == service.code }
            val minPrice = servicePackages.minOfOrNull { it.priceSom }
            val icon: ImageVector = when (service) {
                ServiceType.VIDEO_LIKE -> Icons.Filled.Favorite
                ServiceType.FOLLOWERS -> Icons.Filled.GroupAdd
                ServiceType.COMMENT -> Icons.Filled.ModeComment
            }
            val accent = when (service) {
                ServiceType.VIDEO_LIKE -> CoralPrimary
                ServiceType.FOLLOWERS -> VioletSecondary
                ServiceType.COMMENT -> MintSuccess
            }
            val container = when (service) {
                ServiceType.VIDEO_LIKE -> CoralContainer
                ServiceType.FOLLOWERS -> VioletContainer
                ServiceType.COMMENT -> MintContainer
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onSelectService(service) }
                    .testTag("service_card_${service.code.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(container),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = service.title,
                            tint = accent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = service.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = service.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(
                                text = "${servicePackages.size} ta tarif",
                                containerColor = container,
                                contentColor = accent,
                            )
                            if (minPrice != null) {
                                StatusBadge(
                                    text = "${formatSom(minPrice)} dan",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = AmberTertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServicePackagesView(
    service: ServiceType,
    packages: List<ServicePackage>,
    balanceSom: Long,
    errorBanner: String?,
    onBack: () -> Unit,
    onSelectPackage: (ServicePackage) -> Unit,
    onOpenTopUp: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("service_detail_back_button")) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga")
            }
            Text(
                text = service.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Xizmat haqida ma'lumot",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CoralPrimary,
                        )
                        Text(
                            text = service.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(text = "Jonli O'zbek odamlar", containerColor = MintContainer, contentColor = MintSuccess)
                            StatusBadge(text = "Ban xavfi yo'q", containerColor = VioletContainer, contentColor = VioletSecondary)
                        }
                    }
                }
            }

            if (!errorBanner.isNullOrBlank()) {
                item {
                    Surface(
                        color = ErrorContainerDark,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ErrorRed.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(text = errorBanner, style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                            Button(
                                onClick = onOpenTopUp,
                                colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Hisob to'ldirish")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Tayyor paketni tanlang (Balans: ${formatSom(balanceSom)})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (packages.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Hozircha bu xizmat uchun paketlar mavjud emas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(packages, key = { it.id }) { pkg ->
                    val canAfford = balanceSom >= pkg.priceSom
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (canAfford) MaterialTheme.colorScheme.outlineVariant else ErrorRed.copy(alpha = 0.35f),
                                RoundedCornerShape(18.dp),
                            )
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectPackage(pkg) }
                            .testTag("package_item_${pkg.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pkg.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (service == ServiceType.VIDEO_LIKE) {
                                        "${pkg.quantity} ta like + ${pkg.quantity} ta prosmotr"
                                    } else {
                                        "${pkg.quantity} ta ${service.unitLabel}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                color = if (canAfford) CoralContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = formatSom(pkg.priceSom),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (canAfford) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceOrderExecutionView(
    state: ServiceOrderRunnerUiState,
    balanceSom: Long,
    onBack: () -> Unit,
    onTargetInputChange: (String) -> Unit,
    onSearchVideoClick: () -> Unit,
    onSelectFollowerSuggestion: (IgUserItem) -> Unit,
    onSelectCommentMode: (CommentMode) -> Unit,
    onManualCommentChange: (Int, String) -> Unit,
    onStartOrder: () -> Unit,
    onCancelOrder: () -> Unit,
) {
    val service = state.selectedService ?: return
    val pkg = state.selectedPackage ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                enabled = !state.isOrderRunning,
                modifier = Modifier.testTag("order_back_button"),
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pkg.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Narxi: ${formatSom(pkg.priceSom)} • Balans: ${formatSom(balanceSom)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberTertiary,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top Media / Target Preview Card
            if (state.foundMedia != null) {
                MediaFoundPreviewCard(media = state.foundMedia)
            } else if (state.selectedTargetProfile != null) {
                val prof = state.selectedTargetProfile
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MintSuccess.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AvatarImage(url = prof.profilePicUrl, username = prof.username, size = 54.dp, showGradientRing = true)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("@${prof.username}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (prof.isVerified) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Filled.Verified, contentDescription = null, tint = VioletSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = "${formatCompactCount(prof.followersCount)} obunachi • ${formatCompactCount(prof.followingCount)} obuna",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusBadge(text = "Tanlandi", containerColor = MintContainer, contentColor = MintSuccess)
                    }
                }
            }

            // Target Input
            OutlinedTextField(
                value = state.targetInput,
                onValueChange = onTargetInputChange,
                enabled = !state.isOrderRunning,
                label = {
                    Text(
                        if (service == ServiceType.FOLLOWERS) {
                            "Instagram username yoki Instagram havolangizni kiriting"
                        } else {
                            "Video havolasini kiriting"
                        }
                    )
                },
                placeholder = {
                    Text(
                        if (service == ServiceType.FOLLOWERS) "masalan: my_account yoki havola"
                        else "https://www.instagram.com/reel/..."
                    )
                },
                trailingIcon = {
                    if (state.isSearchingTarget) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else if (service != ServiceType.FOLLOWERS) {
                        IconButton(onClick = onSearchVideoClick, enabled = !state.isOrderRunning) {
                            Icon(Icons.Filled.Search, contentDescription = "Videoni qidirish")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_target_input"),
            )

            if (state.isSearchingTarget) {
                Text(
                    text = if (service == ServiceType.FOLLOWERS) "Profil qidirilmoqda..." else "Video qidirilmoqda...",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberTertiary,
                )
            }

            if (!state.targetError.isNullOrBlank()) {
                Text(
                    text = state.targetError,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorRed,
                )
            }

            // Live Follower Auto-Search Suggestions
            if (service == ServiceType.FOLLOWERS && state.followerSuggestions.isNotEmpty() && !state.isOrderRunning) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.followerSuggestions.forEach { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectFollowerSuggestion(suggestion) }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AvatarImage(url = suggestion.profilePicUrl, username = suggestion.username, size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("@${suggestion.username}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (suggestion.fullName.isNotBlank()) {
                                        Text(
                                            text = suggestion.fullName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Comment Mode Selection (Avto vs Qo'lda)
            if (service == ServiceType.COMMENT) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Izoh qanday yuborilsin?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CommentMode.entries.forEach { mode ->
                                val selected = state.commentMode == mode
                                FilterChip(
                                    selected = selected,
                                    onClick = { if (!state.isOrderRunning) onSelectCommentMode(mode) },
                                    label = { Text(mode.title) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (mode == CommentMode.AUTO) Icons.Filled.AutoAwesome else Icons.Filled.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CoralContainer,
                                        selectedLabelColor = CoralPrimary,
                                    ),
                                )
                            }
                        }
                        if (state.commentMode == CommentMode.AUTO) {
                            Text(
                                text = "Avto rejim: ${pkg.quantity} ta hisobdan har biriga 3 tadan 8 tagacha chiroyli emoji izoh yuboriladi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = "Qo'lda rejim: har bir (${pkg.quantity} ta) izoh matnini pastga yozing:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            state.manualCommentInputs.take(pkg.quantity).forEachIndexed { idx, value ->
                                OutlinedTextField(
                                    value = value,
                                    onValueChange = { onManualCommentChange(idx, it) },
                                    enabled = !state.isOrderRunning,
                                    label = { Text("${idx + 1}-izoh matni") },
                                    placeholder = { Text("Masalan: Zo'r video! 🔥") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            // Running Progress Card
            if (state.isOrderRunning) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CoralPrimary.copy(alpha = 0.5f), RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when (service) {
                                    ServiceType.VIDEO_LIKE -> "Like bosilmoqda"
                                    ServiceType.FOLLOWERS -> "Obuna bo'linmoqda"
                                    ServiceType.COMMENT -> "Izoh yozilmoqda"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            StatusBadge(
                                text = "${state.progressCount}/${state.targetCount}",
                                containerColor = CoralContainer,
                                contentColor = CoralPrimary,
                            )
                        }

                        val frac = if (state.targetCount > 0) state.progressCount.toFloat() / state.targetCount else 0f
                        LinearProgressIndicator(
                            progress = { frac.coerceIn(0f, 1f) },
                            color = CoralPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )

                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Button(
                            onClick = onCancelOrder,
                            enabled = !state.isCancelling,
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("order_cancel_button"),
                        ) {
                            Text(if (state.isCancelling) "Bekor qilinmoqda..." else "Buyurtmani bekor qilish")
                        }
                    }
                }
            }

            if (!state.resultBanner.isNullOrBlank()) {
                Surface(
                    color = MintContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MintSuccess.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MintSuccess)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = state.resultBanner, style = MaterialTheme.typography.bodyMedium, color = MintSuccess)
                    }
                }
            }

            if (!state.errorBanner.isNullOrBlank()) {
                Surface(
                    color = ErrorContainerDark,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ErrorRed.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        text = state.errorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            if (!state.isOrderRunning) {
                Button(
                    onClick = onStartOrder,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary, contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("order_start_button"),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buyurtma berish (${formatSom(pkg.priceSom)})", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun MediaFoundPreviewCard(media: IgMediaInfo) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MintSuccess.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (media.thumbnailUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = media.thumbnailUrl,
                        contentDescription = "Topilgan video rasmi",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusBadge(text = "Video topildi", containerColor = MintContainer, contentColor = MintSuccess)
                if (media.ownerUsername.isNotBlank()) {
                    Text(
                        text = "@${media.ownerUsername}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (media.caption.isNotBlank()) {
                    Text(
                        text = media.caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun TopUpBalanceDialog(
    state: TopUpDialogUiState,
    currentBalanceSom: Long,
    onAmountChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.isVisible) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 440.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(CoralContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = CoralPrimary)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Hisob to'ldirish",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Yopish")
                    }
                }

                Text(
                    text = "Joriy balans: ${formatSom(currentBalanceSom)}. Eng kam to'ldirish summasi 1 000 so'm. Tugmani bossangiz Telegram (@bunyodjon09) ga tayyor xabar bilan o'tiladi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = state.amountInput,
                    onValueChange = onAmountChange,
                    label = { Text("Summa (so'm)") },
                    placeholder = { Text("masalan: 5000") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topup_amount_input"),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1000", "5000", "10000", "20000").forEach { preset ->
                        OutlinedButton(
                            onClick = { onAmountChange(preset) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("${preset.toInt() / 1000}k", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Text(text = state.errorMessage, style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                }

                Button(
                    onClick = onSubmit,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("topup_submit_button"),
                ) {
                    Text("Hisob to'ldirish (Telegram)", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
