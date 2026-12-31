package com.example.droidsample.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.droidsample.AppNavKey
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.DroidThemeConfig
import com.example.droidsample.theme.LabDensity
import com.example.droidsample.theme.droidSpec
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.ThemeConfigSheet
import com.example.droidsample.ui.common.themeCardDecoration
import com.example.droidsample.ui.common.themeScreenBackground
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Master catalog dashboard for DroidSample.
 * Groups all 36 native Android subsystem labs by category, displays live device telemetry,
 * and supports instant search filtering and compact/detailed density switching.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigate: (AppNavKey) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(FeatureCategory.ALL) }
    var compactMode by rememberSaveable { mutableStateOf(false) }
    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showScrollToTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
    val isCompact = compactMode || DroidThemeConfig.density == LabDensity.COMPACT

    val filteredModules = remember(searchQuery, selectedCategory) {
        FeatureCatalog.search(searchQuery, selectedCategory)
    }

    val groupedModules = remember(filteredModules, searchQuery, selectedCategory) {
        if (searchQuery.isBlank() && selectedCategory == FeatureCategory.ALL) {
            FeatureCategory.entries
                .filter { it != FeatureCategory.ALL }
                .mapNotNull { cat ->
                    val items = filteredModules.filter { it.category == cat }
                    if (items.isEmpty()) null else cat to items
                }
        } else {
            emptyList()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            AnimatedVisibility(
                visible = showScrollToTop,
                enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                FloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(MaterialTheme.droidSpec.buttonCorner),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Scroll to top",
                    )
                }
            }
        },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Android,
                                    contentDescription = "DroidSample",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "DroidSample",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${FeatureCatalog.modules.size} Native Labs • ${FeatureCatalog.totalApiCount()}+ APIs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showThemeSheet = true }) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Theme Config",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = { compactMode = !compactMode }) {
                            Icon(
                                imageVector = if (compactMode) Icons.Default.ViewAgenda else Icons.Default.ViewStream,
                                contentDescription = if (compactMode) "Detailed Cards" else "Compact Cards",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .themeScreenBackground(),
            contentPadding = PaddingValues(if (isCompact) DroidSpacing.md else DroidSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) DroidSpacing.sm else DroidSpacing.md),
        ) {
            item { CapabilitySummaryCard() }

            item {
                SearchFilterBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    selectedCategory = selectedCategory,
                    onCategoryChange = { selectedCategory = it },
                    resultCount = filteredModules.size,
                )
            }

            if (filteredModules.isEmpty()) {
                item {
                    LabEmptyState(
                        icon = Icons.Default.SearchOff,
                        title = "No matching labs found",
                        subtitle = "No native APIs or modules matched \"$searchQuery\".",
                        actionLabel = "Reset Filters",
                        onAction = {
                            searchQuery = ""
                            selectedCategory = FeatureCategory.ALL
                        },
                    )
                }
            } else if (groupedModules.isNotEmpty()) {
                groupedModules.forEach { (category, modules) ->
                    item(key = "header_${category.name}") {
                        CategorySectionHeader(category = category, count = modules.size)
                    }
                    items(items = modules, key = { it.id }) { module ->
                        ModuleCatalogCard(
                            module = module,
                            searchQuery = searchQuery,
                            compact = isCompact,
                            onClick = { onNavigate(module.navKey) },
                        )
                    }
                }
            } else {
                items(items = filteredModules, key = { it.id }) { module ->
                    ModuleCatalogCard(
                        module = module,
                        searchQuery = searchQuery,
                        compact = isCompact,
                        onClick = { onNavigate(module.navKey) },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(DroidSpacing.sm)) }
        }
    }

    if (showThemeSheet) {
        ThemeConfigSheet(onDismiss = { showThemeSheet = false })
    }
}

/** Category divider header displaying icon, category name, and lab count badge. */
@Composable
private fun CategorySectionHeader(
    category: FeatureCategory,
    count: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = DroidSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = category.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        LabStatusBadge(text = "$count labs", tone = LabTone.PRIMARY)
    }
}

/**
 * Interactive card displaying an individual module descriptor, key APIs, and navigation trigger.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModuleCatalogCard(
    module: ModuleDescriptor,
    searchQuery: String,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spec = MaterialTheme.droidSpec
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "catalogCardScale",
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .themeCardDecoration(spec.cardCorner)
            .clip(RoundedCornerShape(spec.cardCorner))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
        shape = RoundedCornerShape(spec.cardCorner),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = spec.cardElevation),
        border = BorderStroke(
            width = spec.cardBorderWidth,
            color = (if (spec.useStrongBorder) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant)
                .copy(alpha = spec.cardBorderAlpha),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) DroidSpacing.md else DroidSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 40.dp else 44.dp)
                        .clip(RoundedCornerShape(spec.tileCorner))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = module.icon,
                        contentDescription = module.name,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LabStatusBadge(
                            text = String.format(Locale.US, "#%02d", module.moduleNumber),
                            tone = LabTone.PRIMARY,
                        )
                        Text(
                            text = module.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Text(
                        text = module.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LabStatusBadge(text = "${module.apiCount} APIs", tone = LabTone.NEUTRAL)
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Open ${module.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!compact) {
                Text(
                    text = module.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    module.keyApis.take(3).forEach { api ->
                        val isMatched = searchQuery.isNotBlank() && (
                            api.name.contains(searchQuery, ignoreCase = true) ||
                                api.description.contains(searchQuery, ignoreCase = true)
                            )
                        LabStatusBadge(
                            text = if (api.minApi > 24) "${api.name} (API ${api.minApi}+)" else api.name,
                            tone = if (isMatched) LabTone.PRIMARY else LabTone.NEUTRAL,
                        )
                    }
                    if (module.keyApis.size > 3) {
                        LabStatusBadge(
                            text = "+${module.keyApis.size - 3} more",
                            tone = LabTone.INFO,
                        )
                    }
                }
            }
        }
    }
}
