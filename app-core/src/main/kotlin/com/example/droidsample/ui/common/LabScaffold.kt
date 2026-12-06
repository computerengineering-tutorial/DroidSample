package com.example.droidsample.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Descriptor for a single tab rendered by [DroidLabScaffold].
 *
 * @property title Short tab label shown in the tab strip.
 * @property icon Optional leading/top icon for the tab.
 * @property badge Optional compact count or status badge text.
 */
data class LabTab(
    val title: String,
    val icon: ImageVector? = null,
    val badge: String? = null,
)

/**
 * Unified top-level screen shell for every DroidSample lab module.
 *
 * Provides a consistent Material 3 [TopAppBar] with back navigation, optional subtitle and
 * actions, a built-in [SnackbarHost], an optional top banner slot (e.g., runtime permissions),
 * and an automatic fixed (`<= 3` tabs) or scrollable (`4+` tabs) tab strip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DroidLabScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tabs: List<LabTab> = emptyList(),
    selectedTabIndex: Int = 0,
    onSelectTab: (Int) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    actions: @Composable RowScope.() -> Unit = {},
    topBanner: (@Composable () -> Unit)? = null,
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = floatingActionButton,
        bottomBar = bottomBar,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Navigate Back",
                            )
                        }
                    },
                    actions = actions,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (topBanner != null) {
                topBanner()
            }

            if (tabs.isNotEmpty()) {
                LabTabBar(
                    tabs = tabs,
                    selectedTabIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex),
                    onSelectTab = onSelectTab,
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

/**
 * Standardized Material 3 tab strip using [PrimaryTabRow] for up to 3 tabs and
 * [PrimaryScrollableTabRow] for 4 or more tabs.
 */
@Composable
fun LabTabBar(
    tabs: List<LabTab>,
    selectedTabIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val clampedIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex)

    if (tabs.size <= 3) {
        PrimaryTabRow(
            selectedTabIndex = clampedIndex,
            modifier = modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            tabs.forEachIndexed { index, tab ->
                LabTabItem(
                    tab = tab,
                    selected = clampedIndex == index,
                    onClick = { onSelectTab(index) },
                )
            }
        }
    } else {
        PrimaryScrollableTabRow(
            selectedTabIndex = clampedIndex,
            modifier = modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            edgePadding = 16.dp,
        ) {
            tabs.forEachIndexed { index, tab ->
                LabTabItem(
                    tab = tab,
                    selected = clampedIndex == index,
                    onClick = { onSelectTab(index) },
                )
            }
        }
    }
}

/** Single tab entry inside [LabTabBar] with optional icon and compact badge. */
@Composable
private fun LabTabItem(
    tab: LabTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Tab(
        selected = selected,
        onClick = onClick,
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (tab.icon != null) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = tab.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!tab.badge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    LabStatusBadge(
                        text = tab.badge,
                        tone = if (selected) LabTone.PRIMARY else LabTone.NEUTRAL,
                    )
                }
            }
        },
    )
}
