package com.quikoseva.quikosevapartner.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.quikoseva.quikosevapartner.ui.components.AppFilterChip
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.HomeRepairService
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.PartnerUiState
import com.quikoseva.quikosevapartner.domain.CategoryDeleteResult
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import com.quikoseva.quikosevapartner.ui.components.AppTextButton
import com.quikoseva.quikosevapartner.ui.components.AppButton
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppConfirmationDialog
import com.quikoseva.quikosevapartner.ui.components.AppEmptyState
import com.quikoseva.quikosevapartner.ui.components.AppImage
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppStatusBadge
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.components.BadgeTone
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import com.quikoseva.quikosevapartner.ui.components.Money
import com.quikoseva.quikosevapartner.ui.components.categoryIcon
import com.quikoseva.quikosevapartner.ui.theme.Spacing
import kotlinx.coroutines.launch

private enum class ServicesTab(val label: String) { SERVICES("Services"), CATEGORIES("Categories") }

/** Services tab: every service and category the partner offers, with create / open / edit / delete. */
@Composable
fun ServicesScreen(
    state: PartnerUiState,
    onAddService: () -> Unit,
    onOpenService: (String) -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (String) -> Unit,
    onSetCategoryActive: suspend (String, Boolean) -> Boolean,
    onPauseServices: suspend (String) -> Boolean,
    onDeleteCategory: suspend (String) -> CategoryDeleteResult,
) {
    var tab by rememberSaveable { mutableStateOf(ServicesTab.SERVICES) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = selectedId?.let { state.category(it) }
    val categoryListState = rememberLazyListState()
    var visibilityTarget by remember { mutableStateOf<ServiceCategory?>(null) }
    var pauseOnly by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var categoryToDelete by remember { mutableStateOf<ServiceCategory?>(null) }
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    val closeDetails: () -> Unit = { if (!busy) selectedId = null }
    BackHandler(enabled = selected != null, onBack = closeDetails)

    AppScreen(
        topBar = {
            if (selected != null) {
                AppTopBar("Category details", onBack = closeDetails)
            } else AppTopBar(
                title = "Services",
                subtitle = "${state.services.size} services · ${state.categories.size} categories",
            )
        },
    ) { padding ->
        if (selected != null) {
            CategoryDetails(
                modifier = Modifier.fillMaxSize().padding(padding),
                category = selected,
                services = state.servicesIn(selected.id),
                busy = busy,
                onOpenService = onOpenService,
                onEdit = { onEditCategory(selected.id) },
                onVisibility = { pauseOnly = false; visibilityTarget = selected },
                onPause = { pauseOnly = true; visibilityTarget = selected },
                onDelete = { categoryToDelete = selected },
            )
        } else Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(
                selectedTabIndex = tab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                ServicesTab.entries.forEach { entry ->
                    Tab(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        text = { Text(entry.label, style = MaterialTheme.typography.titleSmall) },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (tab) {
                ServicesTab.SERVICES -> ServiceList(state, onAddService, onOpenService, onAddCategory)
                ServicesTab.CATEGORIES -> CategoryList(
                    state = state,
                    onAdd = onAddCategory,
                    listState = categoryListState,
                    onOpen = { selectedId = it },
                )
            }
        }
    }

    visibilityTarget?.let { category ->
        val personal = pauseOnly
        val enable = category.status == "disabled"
        val action = when {
            personal -> "Pause my services"
            enable -> "Enable"
            else -> "Disable"
        }
        AppConfirmationDialog(
            title = "$action?",
            message = when {
                personal -> "Pause all your active services in ${category.name}? Other partners are unaffected. You can enable each service again from Services."
                enable -> "Submit ${category.name} for approval? It will become visible after admin approval."
                else -> "Hide ${category.name} and all partners’ services in it from customers? Existing bookings will stay in place. Enabling it again requires admin approval."
            },
            confirmLabel = action,
            onConfirm = {
                visibilityTarget = null
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            val success = if (personal) onPauseServices(category.id) else onSetCategoryActive(category.id, enable)
                            if (success) snackbar.show(when {
                                personal -> "Your services are paused."
                                enable -> "Category submitted for approval."
                                else -> "Category disabled."
                            })
                        } finally {
                            busy = false
                        }
                    }
                }
            },
            onDismiss = { visibilityTarget = null },
        )
    }

    categoryToDelete?.let { category ->
        AppConfirmationDialog(
            title = "Delete category?",
            message = "\"${category.name}\" will be removed for all partners. Deletion is blocked if any partner has services in this category.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                categoryToDelete = null
                scope.launch {
                    busy = true
                    val result = try { onDeleteCategory(category.id) } finally { busy = false }
                    when (result) {
                        CategoryDeleteResult.DELETED -> {
                            selectedId = null
                            snackbar.show("Category deleted.")
                        }
                        CategoryDeleteResult.HAS_SERVICES ->
                            snackbar.show("This category still has services. All partners must move or remove them first.")
                        CategoryDeleteResult.NOT_FOUND -> {
                            selectedId = null
                            snackbar.show("This category no longer exists.")
                        }
                        CategoryDeleteResult.FAILED -> Unit // the reason was already shown
                    }
                }
            },
            onDismiss = { categoryToDelete = null },
        )
    }
}

@Composable
private fun ServiceList(
    state: PartnerUiState,
    onAddService: () -> Unit,
    onOpenService: (String) -> Unit,
    onAddCategory: () -> Unit,
) {
    if (state.categories.isEmpty()) {
        EmptyBox {
            AppEmptyState(
                title = "Start with a category",
                message = "Group your services into categories such as Electrician or Plumbing, then add services to them.",
                icon = Icons.Rounded.Category,
                actionLabel = "Add category",
                onAction = onAddCategory,
            )
        }
        return
    }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val filter = selected?.takeIf { state.category(it) != null }
    val visible = if (filter == null) state.services else state.servicesIn(filter)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screenH, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AppButton("Add service", onAddService, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
        }
        item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { AppFilterChip("All", filter == null, { selected = null }) }
                items(state.categories, key = { it.id }) { category ->
                    AppFilterChip(category.name, filter == category.id, { selected = category.id })
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                AppEmptyState(
                    title = "No services yet",
                    message = "Add your first service so customers can find and book you.",
                    icon = Icons.Rounded.HomeRepairService,
                )
            }
        } else {
            items(visible, key = PartnerService::id) { service ->
                ServiceCard(service, state.category(service.categoryId)?.name.orEmpty(), onClick = { onOpenService(service.id) })
            }
        }
    }
}

@Composable
private fun ServiceCard(service: PartnerService, categoryName: String, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppImage(
                service.thumbnail,
                service.name,
                Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(service.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(categoryName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    service.shortDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${Money.format(service.startingPrice)}/${service.priceUnit}",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AppStatusBadge(if (service.active) "Active" else "Hidden", if (service.active) BadgeTone.Success else BadgeTone.Neutral)
                }
            }
        }
    }
}

@Composable
private fun CategoryList(
    state: PartnerUiState,
    onAdd: () -> Unit,
    listState: LazyListState,
    onOpen: (String) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screenH, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AppButton("Add category", onAdd, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
        }
        if (state.categories.isEmpty()) {
            item {
                AppEmptyState(
                    title = "No categories yet",
                    message = "Categories organise your services and appear on the customer home screen.",
                    icon = Icons.Rounded.Category,
                )
            }
        } else {
            items(state.categories, key = ServiceCategory::id) { category ->
                CategoryCard(
                    category = category,
                    services = state.servicesIn(category.id),
                    onOpen = { onOpen(category.id) },
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: ServiceCategory,
    services: List<PartnerService>,
    onOpen: (() -> Unit)? = null,
) {
    val serviceCount = services.size
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen, contentPadding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppImage(category.imageUri, category.name, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(category.name, style = MaterialTheme.typography.titleMedium, maxLines = if (onOpen == null) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(22.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(categoryIcon(category.iconKey), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${category.shortName} · ${if (serviceCount == 1) "1 service" else "$serviceCount services"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val label = when {
                category.status == "active" -> "Active"
                category.status == "disabled" -> "Disabled"
                else -> "Pending"
            }
            AppStatusBadge(label, if (label == "Active") BadgeTone.Success else BadgeTone.Neutral)
        }
        if (onOpen != null) {
            Text("View details", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        } else if (category.description.isNotBlank()) {
            Text(category.description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CategoryDetails(
    modifier: Modifier,
    category: ServiceCategory,
    services: List<PartnerService>,
    busy: Boolean,
    onOpenService: (String) -> Unit,
    onEdit: () -> Unit,
    onVisibility: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit,
) {
    val activeCount = services.count { it.active }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Spacing.screenH, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CategoryCard(category, services) }
        if (category.canManage) {
            item {
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Text("Manage category", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Changes apply to all partners. Editing an active category hides it until an admin approves it again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppTextButton("Edit category", onEdit, enabled = !busy)
                    AppTextButton(
                        if (category.status == "disabled") "Submit for approval" else "Disable category",
                        onVisibility, enabled = !busy,
                    )
                    AppTextButton("Delete category", onDelete, enabled = !busy, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        item {
            Text("My services (${services.size})", style = MaterialTheme.typography.titleMedium)
            if (services.isEmpty()) {
                Text("You have no services in this category.", style = MaterialTheme.typography.bodyMedium)
            } else {
                AppTextButton(
                    if (activeCount == 0) "My services are paused" else "Pause my services ($activeCount)",
                    onPause, enabled = !busy && activeCount > 0,
                )
            }
        }
        items(services, key = PartnerService::id) { service ->
            ServiceCard(service, category.name, onClick = { if (!busy) onOpenService(service.id) })
        }
    }
}

@Composable
private fun EmptyBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
