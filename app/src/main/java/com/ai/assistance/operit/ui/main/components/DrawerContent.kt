package com.ai.assistance.operit.ui.main.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import coil.compose.rememberAsyncImagePainter
import com.ai.assistance.operit.data.preferences.DisplayPreferencesManager
import com.ai.assistance.operit.data.preferences.MemorySpaceProfileDocumentRepository
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai.assistance.operit.R
import com.ai.assistance.operit.core.tools.AIToolHandler
import com.ai.assistance.operit.core.tools.packTool.PackageManager
import com.ai.assistance.operit.core.tools.system.AndroidPermissionLevel
import com.ai.assistance.operit.core.tools.system.ShizukuAuthorizer
import com.ai.assistance.operit.core.tools.system.action.ActionListenerFactory
import com.ai.assistance.operit.data.preferences.UserPreferencesManager
import com.ai.assistance.operit.data.preferences.androidPermissionPreferences
import com.ai.assistance.operit.data.repository.WorkflowRepository
import com.ai.assistance.operit.ui.common.NavItem
import com.ai.assistance.operit.ui.features.annualreport.AnnualReportEdition
import com.ai.assistance.operit.ui.features.annualreport.entry.AnnualReportEntryBadge
import com.ai.assistance.operit.ui.features.annualreport.entry.isAnnualReportDark
import com.ai.assistance.operit.ui.main.screens.ScreenRouteRegistry
import com.ai.assistance.operit.ui.main.navigation.NavigationEntrySpec
import com.ai.assistance.operit.ui.main.screens.Screen
import com.ai.assistance.operit.ui.theme.liquidGlass
import com.ai.assistance.operit.util.FileUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SidebarPermissionStatus(
        val badgeTextResId: Int
)

private suspend fun resolveSidebarPermissionStatus(
        context: android.content.Context,
        preferredPermissionLevel: AndroidPermissionLevel?
): SidebarPermissionStatus {
        return when (preferredPermissionLevel) {
                null,
                AndroidPermissionLevel.STANDARD ->
                        SidebarPermissionStatus(
                                badgeTextResId = R.string.sidebar_status_normal
                        )
                AndroidPermissionLevel.DEBUGGER ->
                        when {
                                !ShizukuAuthorizer.isShizukuInstalled(context) ->
                                        SidebarPermissionStatus(
                                                badgeTextResId = R.string.status_not_installed
                                        )
                                !ShizukuAuthorizer.isShizukuServiceRunning() ->
                                        SidebarPermissionStatus(
                                                badgeTextResId = R.string.status_not_running
                                        )
                                ShizukuAuthorizer.hasShizukuPermission() ->
                                        SidebarPermissionStatus(
                                                badgeTextResId = R.string.sidebar_status_normal
                                        )
                                else ->
                                        SidebarPermissionStatus(
                                                badgeTextResId = R.string.unauthorized
                                        )
                        }
                AndroidPermissionLevel.ACCESSIBILITY,
                AndroidPermissionLevel.ADMIN,
                AndroidPermissionLevel.ROOT -> {
                        val permissionStatus =
                                ActionListenerFactory.getListener(context, preferredPermissionLevel)
                                        .hasPermission()
                        SidebarPermissionStatus(
                                badgeTextResId =
                                        if (permissionStatus.granted) {
                                                R.string.sidebar_status_normal
                                        } else {
                                                R.string.unauthorized
                                        }
                        )
                }
        }
}

/** Content for the expanded navigation drawer */
@Composable
fun DrawerContent(
        navItems: List<NavItem>,
        pluginEntries: List<NavigationEntrySpec>,
        selectedItem: NavItem?,
        selectedRouteId: String,
        isNetworkAvailable: Boolean,
        networkType: String,
        appearance: NavigationDrawerAppearance,
        topContentPadding: Dp? = null,
        scope: CoroutineScope,
        drawerState: androidx.compose.material3.DrawerState,
        onScreenSelected: (Screen) -> Unit,
        onNavigationEntrySelected: (NavigationEntrySpec) -> Unit
) {
        val context = LocalContext.current
        val userPreferencesManager = remember(context) { UserPreferencesManager.getInstance(context) }
        val displayPreferencesManager =
                remember(context) { DisplayPreferencesManager.getInstance(context) }
        val globalUserAvatarUri by
                displayPreferencesManager.globalUserAvatarUri.collectAsState(initial = null)
        val globalUserName by
                displayPreferencesManager.globalUserName.collectAsState(initial = null)
        val profileDocumentRepository =
                remember(context) { MemorySpaceProfileDocumentRepository.getInstance(context) }
        val activeMemorySpaceId by
                userPreferencesManager.activeMemorySpaceIdFlow.collectAsState(initial = "default")
        val softwareIdentity by
                userPreferencesManager.softwareIdentity.collectAsState(
                        initial = UserPreferencesManager.SOFTWARE_IDENTITY_OPERIT
                )
        val preferredPermissionLevel by
                androidPermissionPreferences.preferredPermissionLevelFlow.collectAsState(initial = null)
        val drawerBrandName =
                if (softwareIdentity == UserPreferencesManager.SOFTWARE_IDENTITY_LINGSHU) {
                        context.getString(R.string.software_identity_option_lingshu)
                } else {
                        context.getString(R.string.software_identity_option_operit)
                }
        val bottomInset =
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val resolvedTopContentPadding =
                topContentPadding ?:
                WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val fixedBottomItems = remember {
                setOf(NavItem.Settings, NavItem.Help, NavItem.About)
        }
        val quickActionItems = remember {
                setOf(NavItem.Packages, NavItem.Workflow)
        }
        val packageManager = remember(context) {
                PackageManager.getInstance(context, AIToolHandler.getInstance(context))
        }
        val workflowRepository = remember(context) { WorkflowRepository(context) }
        val activePackageCount by
                produceState(initialValue = 0, selectedRouteId) {
                        value =
                                withContext(Dispatchers.IO) {
                                        packageManager.getEnabledPackageNames().size
                                }
                }
        val workflowCount by
                produceState(initialValue = 0, selectedRouteId) {
                        value =
                                withContext(Dispatchers.IO) {
                                        workflowRepository.getAllWorkflows().getOrDefault(emptyList()).size
                                }
                }
        val permissionStatus by
                produceState(
                        initialValue =
                                SidebarPermissionStatus(
                                        badgeTextResId = R.string.sidebar_status_normal
                                ),
                        selectedRouteId,
                        preferredPermissionLevel
                ) {
                        value =
                                withContext(Dispatchers.IO) {
                                        resolveSidebarPermissionStatus(
                                                context = context,
                                                preferredPermissionLevel = preferredPermissionLevel
                                        )
                                }
                }
        val primaryNavItems =
                remember(navItems) {
                        navItems.filterNot {
                                it in fixedBottomItems ||
                                        it in quickActionItems ||
                                        it == NavItem.ShizukuCommands
                        }
                }
        val handleScreenSelection: (Screen) -> Unit = { screen ->
                val shouldCloseBeforeNavigate =
                        drawerState.currentValue == DrawerValue.Open ||
                                drawerState.targetValue == DrawerValue.Open

                scope.launch {
                        if (shouldCloseBeforeNavigate) {
                                drawerState.close()
                        }
                        onScreenSelected(screen)
                }
        }
        val handleNavItemClick: (NavItem) -> Unit = { item ->
                handleScreenSelection(ScreenRouteRegistry.defaultScreenForNavItem(item))
        }
        val handleOpenUserProfile: () -> Unit = {
                handleScreenSelection(Screen.UserPreferencesSettings)
        }
        val handleNavigationEntryClick: (NavigationEntrySpec) -> Unit = { entry ->
                val shouldCloseBeforeNavigate =
                        drawerState.currentValue == DrawerValue.Open ||
                                drawerState.targetValue == DrawerValue.Open
                scope.launch {
                        if (shouldCloseBeforeNavigate) {
                                drawerState.close()
                        }
                        onNavigationEntrySelected(entry)
                }
        }
        // 年度报告徽章只在抽屉打开时播放动画；报告页跟随应用当前的深浅色。
        val isDrawerVisible =
                drawerState.currentValue == DrawerValue.Open ||
                        drawerState.targetValue == DrawerValue.Open
        val isDarkTheme = isAnnualReportDark()

        Column(
                modifier =
                        Modifier.fillMaxHeight()
                                .padding(
                                        top = resolvedTopContentPadding,
                                        end = 8.dp,
                                        bottom = bottomInset
                                )
        ) {
                Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                ) {
                        NewSidebarTopContent(
                                selectedItem = selectedItem,
                                pluginEntries = pluginEntries,
                                selectedRouteId = selectedRouteId,
                                brandName = drawerBrandName,
                                isNetworkAvailable = isNetworkAvailable,
                                networkType = networkType,
                                appearance = appearance,
                                isDrawerVisible = isDrawerVisible,
                                isDarkTheme = isDarkTheme,
                                navItems = primaryNavItems,
                                activePackageCount = activePackageCount,
                                workflowCount = workflowCount,
                                permissionStatus = permissionStatus,
                                activeMemorySpaceId = activeMemorySpaceId,
                                globalUserAvatarUri = globalUserAvatarUri,
                                globalUserName = globalUserName,
                                displayPreferencesManager = displayPreferencesManager,
                                profileDocumentRepository = profileDocumentRepository,
                                scope = scope,
                                onNavItemClick = handleNavItemClick,
                                onNavigationEntryClick = handleNavigationEntryClick,
                                onOpenUserProfile = handleOpenUserProfile
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                }

                HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        thickness = 0.5.dp,
                        color = appearance.dividerColor.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(8.dp))

                DrawerBottomShortcutRow(
                        selectedItem = selectedItem,
                        appearance = appearance,
                        onNavItemClick = handleNavItemClick
                )
        }
}

/** Content for the collapsed navigation drawer (for tablet mode) */
@Composable
fun CollapsedDrawerContent(
        navItems: List<NavItem>,
        pluginEntries: List<NavigationEntrySpec>,
        selectedItem: NavItem?,
        selectedRouteId: String,
        isNetworkAvailable: Boolean,
        appearance: NavigationDrawerAppearance,
        onScreenSelected: (Screen) -> Unit,
        onNavigationEntrySelected: (NavigationEntrySpec) -> Unit
) {
        Column(
                modifier =
                        Modifier.fillMaxHeight()
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                        modifier =
                                Modifier.size(44.dp)
                                        .liquidGlass(
                                                enabled = appearance.buttonLiquidGlassEnabled,
                                                shape = CircleShape,
                                                containerColor = appearance.buttonContainerColor,
                                                shadowElevation = 5.dp,
                                                borderWidth = 0.5.dp,
                                                blurRadius = 14.dp,
                                                overlayAlphaBoost = 0.05f,
                                                enableLens = false
                                        )
                                        .clip(CircleShape),
                        color = Color.Transparent,
                        shape = CircleShape
                ) {
                        IconButton(onClick = { }) {
                                Icon(
                                        imageVector =
                                                if (isNetworkAvailable) Icons.Default.Wifi
                                                else Icons.Default.WifiOff,
                                        contentDescription = stringResource(id = R.string.network_status_label),
                                        tint = appearance.statusAvailableColor,
                                        modifier = Modifier.size(24.dp)
                                )
                        }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(0.6f),
                        color = appearance.dividerColor
                )
                Spacer(modifier = Modifier.height(16.dp))

                for (item in navItems) {
                        val selectedGlassOverlayColor =
                                if (selectedItem == item) {
                                        appearance.selectedContainerColor.copy(alpha = 0.18f)
                                } else {
                                        Color.Transparent
                                }
                        Surface(
                                modifier =
                                        Modifier.padding(vertical = 8.dp)
                                                .size(44.dp)
                                                .liquidGlass(
                                                        enabled = appearance.buttonLiquidGlassEnabled,
                                                        shape = CircleShape,
                                                        containerColor =
                                                                appearance.buttonContainerColor,
                                                        shadowElevation =
                                                                if (selectedItem == item) 6.dp else 5.dp,
                                                        borderWidth = 0.5.dp,
                                                        blurRadius = 14.dp,
                                                        overlayAlphaBoost = 0.05f,
                                                        enableLens = false
                                                )
                                                .clip(CircleShape)
                                                .background(selectedGlassOverlayColor),
                                color = Color.Transparent,
                                shape = CircleShape
                        ) {
                                IconButton(
                                        onClick = {
                                                onScreenSelected(
                                                        ScreenRouteRegistry.defaultScreenForNavItem(item)
                                                )
                                        }
                                ) {
                                        Icon(
                                                imageVector = item.icon,
                                                contentDescription = stringResource(id = item.titleResId),
                                                tint =
                                                        if (selectedItem == item) {
                                                                if (appearance.buttonLiquidGlassEnabled) {
                                                                        appearance.selectedContentColor
                                                                } else {
                                                                        appearance.titleColor
                                                                }
                                                        } else {
                                                                appearance.itemColor
                                                        },
                                                modifier = Modifier.size(24.dp)
                                        )
                                }
                        }
                }

                if (pluginEntries.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(
                                modifier = Modifier.fillMaxWidth(0.45f),
                                color = appearance.dividerColor
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        pluginEntries.forEach { entry ->
                                val selectedGlassOverlayColor =
                                        if (selectedRouteId == entry.routeId) {
                                                appearance.selectedContainerColor.copy(alpha = 0.18f)
                                        } else {
                                                Color.Transparent
                                        }
                                Surface(
                                        modifier =
                                                Modifier.padding(vertical = 8.dp)
                                                        .size(44.dp)
                                                        .liquidGlass(
                                                                enabled = appearance.buttonLiquidGlassEnabled,
                                                                shape = CircleShape,
                                                                containerColor = appearance.buttonContainerColor,
                                                                shadowElevation =
                                                                        if (selectedRouteId == entry.routeId) 6.dp else 5.dp,
                                                                borderWidth = 0.5.dp,
                                                                blurRadius = 14.dp,
                                                                overlayAlphaBoost = 0.05f,
                                                                enableLens = false
                                                        )
                                                        .clip(CircleShape)
                                                        .background(selectedGlassOverlayColor),
                                        color = Color.Transparent,
                                        shape = CircleShape
                                ) {
                                        IconButton(onClick = { onNavigationEntrySelected(entry) }) {
                                                Icon(
                                                        imageVector = entry.icon,
                                                        contentDescription = entry.title,
                                                        tint =
                                                                if (selectedRouteId == entry.routeId) {
                                                                        if (appearance.buttonLiquidGlassEnabled) {
                                                                                appearance.selectedContentColor
                                                                        } else {
                                                                                appearance.titleColor
                                                                        }
                                                                } else {
                                                                        appearance.itemColor
                                                                },
                                                        modifier = Modifier.size(24.dp)
                                                )
                                        }
                                }
                        }
                }

                Spacer(modifier = Modifier.height(16.dp))
        }
}

@Composable
private fun NewSidebarTopContent(
        selectedItem: NavItem?,
        pluginEntries: List<NavigationEntrySpec>,
        selectedRouteId: String,
        brandName: String,
        isNetworkAvailable: Boolean,
        networkType: String,
        appearance: NavigationDrawerAppearance,
        isDrawerVisible: Boolean,
        isDarkTheme: Boolean,
        navItems: List<NavItem>,
        activePackageCount: Int,
        workflowCount: Int,
        permissionStatus: SidebarPermissionStatus,
        activeMemorySpaceId: String,
        globalUserAvatarUri: String?,
        globalUserName: String?,
        displayPreferencesManager: DisplayPreferencesManager,
        profileDocumentRepository: MemorySpaceProfileDocumentRepository,
        scope: CoroutineScope,
        onNavItemClick: (NavItem) -> Unit,
        onNavigationEntryClick: (NavigationEntrySpec) -> Unit,
        onOpenUserProfile: () -> Unit
) {
        val context = LocalContext.current
        var profileMarkdown by remember { mutableStateOf("") }
        var showNameDialog by remember { mutableStateOf(false) }
        var nameDraft by remember { mutableStateOf("") }

        LaunchedEffect(activeMemorySpaceId) {
                profileMarkdown =
                        runCatching { profileDocumentRepository.load(activeMemorySpaceId) }
                                .getOrDefault("")
        }

        val emptySignature = stringResource(id = R.string.user_md_preview_empty)
        val signature =
                remember(profileMarkdown, emptySignature) {
                        profileMarkdown
                                .lineSequence()
                                .map { it.trim() }
                                .firstOrNull {
                                        it.isNotBlank() &&
                                                !it.startsWith("#") &&
                                                !it.startsWith(">") &&
                                                !it.startsWith("-") &&
                                                !it.startsWith("*")
                                }
                                ?: emptySignature
                }
        val displayName = globalUserName?.trim().takeUnless { it.isNullOrBlank() } ?: brandName

        val avatarLauncher =
                rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                        if (uri != null) {
                                scope.launch {
                                        val internalUri =
                                                FileUtils.copyFileToInternalStorage(
                                                        context,
                                                        uri,
                                                        "global_user_avatar"
                                                )
                                        if (internalUri != null) {
                                                displayPreferencesManager.saveDisplaySettings(
                                                        globalUserAvatarUri = internalUri.toString()
                                                )
                                        }
                                }
                        }
                }

        Spacer(modifier = Modifier.height(8.dp))

        SidebarProfileCard(
                brandName = brandName,
                displayName = displayName,
                avatarUri = globalUserAvatarUri,
                signature = signature,
                appearance = appearance,
                isDrawerVisible = isDrawerVisible,
                isDarkTheme = isDarkTheme,
                onAvatarClick = { avatarLauncher.launch("image/*") },
                onNameClick = {
                        nameDraft = displayName
                        showNameDialog = true
                },
                onSignatureClick = onOpenUserProfile
        )

        Spacer(modifier = Modifier.height(12.dp))

        SidebarQuickActionRow(
                icon = NavItem.Packages.icon,
                label = stringResource(id = NavItem.Packages.titleResId),
                badgeText = activePackageCount.toString(),
                selected = selectedItem == NavItem.Packages,
                appearance = appearance,
                onClick = { onNavItemClick(NavItem.Packages) }
        )
        SidebarQuickActionRow(
                icon = NavItem.ShizukuCommands.icon,
                label = stringResource(id = R.string.sidebar_permission_short),
                badgeText = stringResource(id = permissionStatus.badgeTextResId),
                selected = selectedItem == NavItem.ShizukuCommands,
                appearance = appearance,
                onClick = { onNavItemClick(NavItem.ShizukuCommands) }
        )
        SidebarQuickActionRow(
                icon = NavItem.Workflow.icon,
                label = stringResource(id = NavItem.Workflow.titleResId),
                badgeText = workflowCount.toString(),
                selected = selectedItem == NavItem.Workflow,
                appearance = appearance,
                onClick = { onNavItemClick(NavItem.Workflow) }
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
                text = stringResource(id = R.string.nav_group_ai_features),
                style = MaterialTheme.typography.titleSmall,
                color = appearance.titleColor.copy(alpha = 0.82f),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 28.dp, end = 20.dp, bottom = 2.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        navItems.forEach { item ->
                CompactNavigationDrawerItem(
                        icon = item.icon,
                        label = stringResource(id = item.titleResId),
                        selected = selectedItem == item,
                        appearance = appearance,
                        onClick = { onNavItemClick(item) }
                )
        }
        if (pluginEntries.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                        text = stringResource(id = R.string.nav_group_plugins),
                        style = MaterialTheme.typography.titleSmall,
                        color = appearance.titleColor.copy(alpha = 0.82f),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 28.dp, end = 20.dp, bottom = 2.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                pluginEntries.forEach { entry ->
                        CompactNavigationDrawerItem(
                                icon = entry.icon,
                                label = entry.title,
                                selected = selectedRouteId == entry.routeId,
                                appearance = appearance,
                                onClick = { onNavigationEntryClick(entry) }
                        )
                }
        }

        if (showNameDialog) {
                AlertDialog(
                        onDismissRequest = { showNameDialog = false },
                        title = { Text(text = stringResource(R.string.sidebar_profile_edit_name)) },
                        text = {
                                OutlinedTextField(
                                        value = nameDraft,
                                        onValueChange = { nameDraft = it },
                                        label = { Text(stringResource(R.string.global_user_name)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                )
                        },
                        confirmButton = {
                                TextButton(
                                        onClick = {
                                                scope.launch {
                                                        displayPreferencesManager.saveDisplaySettings(
                                                                globalUserName = nameDraft.trim()
                                                        )
                                                }
                                                showNameDialog = false
                                        }
                                ) {
                                        Text(stringResource(R.string.save_action))
                                }
                        },
                        dismissButton = {
                                TextButton(onClick = { showNameDialog = false }) {
                                        Text(stringResource(android.R.string.cancel))
                                }
                        }
                )
        }
}

@Composable
private fun SidebarProfileCard(
        brandName: String,
        displayName: String,
        avatarUri: String?,
        signature: String,
        appearance: NavigationDrawerAppearance,
        isDrawerVisible: Boolean,
        isDarkTheme: Boolean,
        onAvatarClick: () -> Unit,
        onNameClick: () -> Unit,
        onSignatureClick: () -> Unit
) {
        val annualReportUnlocked = remember(isDrawerVisible) { AnnualReportEdition.isUnlocked() }
        val cardShape = RoundedCornerShape(18.dp)

        Surface(
                modifier =
                        Modifier.fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .liquidGlass(
                                        enabled = appearance.buttonLiquidGlassEnabled,
                                        shape = cardShape,
                                        containerColor = appearance.buttonContainerColor,
                                        shadowElevation = 4.dp,
                                        borderWidth = 0.5.dp,
                                        blurRadius = 16.dp,
                                        overlayAlphaBoost = 0.04f,
                                        enableLens = false
                                ),
                shape = cardShape,
                color =
                        if (appearance.buttonLiquidGlassEnabled) {
                                Color.Transparent
                        } else {
                                appearance.buttonContainerColor
                        }
        ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(60.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                                appearance.selectedContainerColor
                                                                        .copy(alpha = 0.16f)
                                                        )
                                                        .clickable(onClick = onAvatarClick),
                                        contentAlignment = Alignment.Center
                                ) {
                                        if (!avatarUri.isNullOrBlank()) {
                                                Image(
                                                        painter =
                                                                rememberAsyncImagePainter(
                                                                        model =
                                                                                android.net.Uri
                                                                                        .parse(
                                                                                                avatarUri
                                                                                        )
                                                                ),
                                                        contentDescription =
                                                                stringResource(
                                                                        R.string.sidebar_profile_avatar
                                                                ),
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                )
                                        } else {
                                                Text(
                                                        text =
                                                                displayName.trim().take(1).ifEmpty {
                                                                        brandName.trim().take(1)
                                                                },
                                                        style = MaterialTheme.typography.titleLarge,
                                                        color = appearance.titleColor
                                                )
                                        }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                                text = displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = appearance.titleColor,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                                text =
                                                        stringResource(
                                                                R.string.sidebar_profile_subtitle
                                                        ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color =
                                                        appearance.titleColor.copy(
                                                                alpha = 0.62f
                                                        ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                        )
                                }
                                if (annualReportUnlocked) {
                                        AnnualReportEntryBadge(
                                                active = isDrawerVisible,
                                                dark = isDarkTheme,
                                                modifier = Modifier.size(46.dp)
                                        )
                                }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(
                                color = appearance.dividerColor.copy(alpha = 0.55f),
                                thickness = 0.5.dp
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        SidebarProfileRow(
                                icon = Icons.Default.Person,
                                label = stringResource(R.string.global_user_name),
                                value = displayName,
                                appearance = appearance,
                                onClick = onNameClick
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        SidebarProfileRow(
                                icon = Icons.Default.Edit,
                                label = stringResource(R.string.sidebar_user_profile_signature),
                                value = signature,
                                appearance = appearance,
                                onClick = onSignatureClick
                        )
                }
        }
}

@Composable
private fun SidebarProfileRow(
        icon: ImageVector,
        label: String,
        value: String,
        appearance: NavigationDrawerAppearance,
        onClick: () -> Unit
) {
        Surface(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                onClick = onClick,
                shape = RoundedCornerShape(10.dp),
                color = Color.Transparent
        ) {
                Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = appearance.itemColor,
                                modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                                Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = appearance.titleColor.copy(alpha = 0.62f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = appearance.itemColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                        }
                        Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = appearance.itemColor.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                        )
                }
        }
}

@Composable
private fun SidebarQuickActionRow(
        icon: ImageVector,
        label: String,
        badgeText: String,
        selected: Boolean,
        appearance: NavigationDrawerAppearance,
        onClick: () -> Unit
) {
        val rowShape = RoundedCornerShape(12.dp)
        val containerColor =
                if (selected) {
                        appearance.selectedContainerColor.copy(alpha = 0.18f)
                } else {
                        Color.Transparent
                }

        Surface(
                modifier =
                        Modifier.fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 3.dp)
                                .height(44.dp),
                onClick = onClick,
                shape = rowShape,
                color = containerColor
        ) {
                Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint =
                                        if (selected) appearance.selectedContentColor
                                        else appearance.itemColor,
                                modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight =
                                        if (selected) FontWeight.Medium else FontWeight.Normal,
                                color =
                                        if (selected) appearance.selectedContentColor
                                        else appearance.itemColor,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                        )
                        SidebarQuickActionBadge(
                                text = badgeText,
                                appearance = appearance,
                                selected = selected
                        )
                }
        }
}

@Composable
private fun SidebarQuickActionBadge(
        text: String,
        appearance: NavigationDrawerAppearance,
        selected: Boolean,
        modifier: Modifier = Modifier
) {
        Surface(
                modifier = modifier,
                shape = RoundedCornerShape(50),
                color =
                        if (selected) {
                                appearance.selectedContentColor.copy(alpha = 0.16f)
                        } else {
                                appearance.selectedContainerColor.copy(alpha = 0.18f)
                        }
        ) {
                Text(
                        text = text,
                        style =
                                MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 0.3.sp
                                ),
                        color =
                                if (selected) appearance.selectedContentColor
                                else appearance.titleColor.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                )
        }
}

@Composable
private fun DrawerBottomShortcutRow(
        selectedItem: NavItem?,
        appearance: NavigationDrawerAppearance,
        onNavItemClick: (NavItem) -> Unit
) {
        Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                BottomShortcutDrawerItem(
                        modifier = Modifier.weight(1f),
                        item = NavItem.About,
                        selected = selectedItem == NavItem.About,
                        appearance = appearance,
                        onClick = { onNavItemClick(NavItem.About) }
                )
                BottomShortcutDrawerItem(
                        modifier = Modifier.weight(1f),
                        item = NavItem.Help,
                        selected = selectedItem == NavItem.Help,
                        appearance = appearance,
                        onClick = { onNavItemClick(NavItem.Help) }
                )
                BottomShortcutDrawerItem(
                        modifier = Modifier.weight(1f),
                        item = NavItem.Settings,
                        selected = selectedItem == NavItem.Settings,
                        appearance = appearance,
                        onClick = { onNavItemClick(NavItem.Settings) }
                )
        }
}

@Composable
private fun BottomShortcutDrawerItem(
        modifier: Modifier = Modifier,
        item: NavItem,
        selected: Boolean,
        appearance: NavigationDrawerAppearance,
        onClick: () -> Unit
) {
        Column(
                modifier = modifier.clickable(onClick = onClick).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint =
                                if (selected) appearance.selectedContentColor
                                else appearance.itemColor,
                        modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                        text = stringResource(id = item.titleResId),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        color =
                                if (selected) appearance.selectedContentColor
                                else appearance.itemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                )
        }
}
