package com.example.droidsample.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
 * Provides a consistent Material 3 [TopAppBar] with back navigation, optional animated subtitle
 * and actions, a built-in [SnackbarHost], an optional top banner slot (e.g., runtime permissions),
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
    showThemeButton: Boolean = true,
    topBanner: (@Composable () -> Unit)? = null,
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    var showThemeSheet by rememberSaveable { mutableStateOf(false) }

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
                        Column(
                            modifier = Modifier.animateContentSize(
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            ),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!subtitle.isNullOrBlank()) {
                                AnimatedContent(
                                    targetState = subtitle,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 4 })
                                            .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 4 })
                                    },
                                    label = "scaffoldSubtitle",
                                ) { targetSubtitle ->
                                    Text(
                                        text = targetSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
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
                    actions = {
                        actions()
                        if (showThemeButton) {
                            IconButton(onClick = { showThemeSheet = true }) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = "Theme Config",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                if (tabs.isEmpty()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (tabs.isNotEmpty()) {
                LabTabBar(
                    tabs = tabs,
                    selectedTabIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex),
                    onSelectTab = onSelectTab,
                )
            }

            if (topBanner != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                ) {
                    topBanner()
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .themeScreenBackground(),
            ) {
                if (tabs.isNotEmpty()) {
                    AnimatedContent(
                        targetState = selectedTabIndex.coerceIn(0, tabs.lastIndex),
                        transitionSpec = {
                            val forward = targetState > initialState
                            val enterOffset: (Int) -> Int = { if (forward) it / 8 else -it / 8 }
                            val exitOffset: (Int) -> Int = { if (forward) -it / 8 else it / 8 }
                            (fadeIn(tween(200)) + slideInHorizontally(tween(220), enterOffset))
                                .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(tween(180), exitOffset))
                        },
                        label = "labTabContent",
                    ) { _ ->
                        content()
                    }
                } else {
                    content()
                }
            }
        }
    }

    if (showThemeSheet) {
        ThemeConfigSheet(onDismiss = { showThemeSheet = false })
    }
}

/**
 * Standardized Material 3 tab strip using [PrimaryTabRow] for up to 3 tabs and
 * [PrimaryScrollableTabRow] for 4 or more tabs, with smooth animated indicator and colors.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
            indicator = {
                TabRowDefaults.PrimaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(clampedIndex, matchContentSize = true),
                    width = Dp.Unspecified,
                    height = 3.dp,
                    shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            divider = {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
            },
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
            indicator = {
                TabRowDefaults.PrimaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(clampedIndex, matchContentSize = true),
                    width = Dp.Unspecified,
                    height = 3.dp,
                    shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            divider = {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
            },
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

/** Single tab entry inside [LabTabBar] with animated icon/text color and optional compact badge. */
@Composable
private fun LabTabItem(
    tab: LabTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "tabContentColor",
    )

    Tab(
        selected = selected,
        onClick = onClick,
        selectedContentColor = MaterialTheme.colorScheme.primary,
        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (tab.icon != null) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = tab.title,
                    color = contentColor,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
