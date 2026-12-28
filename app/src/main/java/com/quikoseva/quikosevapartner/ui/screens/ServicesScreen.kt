package com.quikoseva.quikosevapartner.ui.screens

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
    var visibilityTarget by remember { mutableStateOf<ServiceCategory?>(null) }
    var busy by remember { mutableStateOf(false) }
    var categoryToDelete by remember { mutableStateOf<ServiceCategory?>(null) }
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    AppScreen(
        topBar = {
            AppTopBar(
                title = "Services",
                subtitle = "${state.services.size} services · ${state.categories.size} categories",
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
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
                    onEdit = onEditCategory,
                    busy = busy,
                    onVisibility = { visibilityTarget = it },
                    onDelete = { categoryToDelete = it },
                )
            }
        }
    }

    visibilityTarget?.let { category ->
        val shared = !category.canManage
        val enable = category.status == "disabled"
        val action = when {
            shared -> "Pause my services"
            enable -> "Enable"
            else -> "Disable"
        }
        AppConfirmationDialog(
            title = "$action?",
            message = when {
                shared -> "Pause all your active services in ${category.name}? Other partners are unaffected. You can enable each service again from Services."
                enable -> "Submit ${category.name} for approval? It will become visible after admin approval."
                else -> "Hide ${category.name} and its services from customers? Existing bookings will stay in place. Enabling it again requires admin approval."
            },
            confirmLabel = action,
            onConfirm = {
                visibilityTarget = null
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            val success = if (shared) onPauseServices(category.id) else onSetCategoryActive(category.id, enable)
                            if (success) snackbar.show(when {
                                shared -> "Your services are paused."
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
            message = "\"${category.name}\" will be removed. Categories that still have services cannot be deleted.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                categoryToDelete = null
                scope.launch {
                    busy = true
                    val result = try { onDeleteCategory(category.id) } finally { busy = false }
                    when (result) {
                        CategoryDeleteResult.DELETED -> snackbar.show("Category deleted.")
                        CategoryDeleteResult.HAS_SERVICES ->
                            snackbar.show("Move or delete this category's services first.")
                        CategoryDeleteResult.NOT_FOUND -> snackbar.show("This category no longer exists.")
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
    onEdit: (String) -> Unit,
    busy: Boolean,
    onVisibility: (ServiceCategory) -> Unit,
    onDelete: (ServiceCategory) -> Unit,
) {
    LazyColumn(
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
                    busy = busy,
                    onVisibility = { onVisibility(category) },
                    onEdit = { onEdit(category.id) },
                    onDelete = { onDelete(category) },
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: ServiceCategory,
    services: List<PartnerService>,
    busy: Boolean,
    onVisibility: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val serviceCount = services.size
    val activeCount = services.count { it.active }
    AppCard(Modifier.fillMaxWidth(), onClick = if (category.canManage && !busy) onEdit else null, contentPadding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppImage(category.imageUri, category.name, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(category.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                !category.canManage -> "Shared"
                category.status == "active" -> "Active"
                category.status == "disabled" -> "Disabled"
                else -> "Pending"
            }
            AppStatusBadge(label, if (label == "Active") BadgeTone.Success else BadgeTone.Neutral)
        }
        if (category.canManage) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AppTextButton("Edit", onEdit, enabled = !busy)
                AppTextButton(if (category.status == "disabled") "Enable" else "Disable", onVisibility, enabled = !busy)
                AppTextButton("Delete", onDelete, enabled = !busy, color = MaterialTheme.colorScheme.error)
            }
        } else if (serviceCount > 0) {
            AppTextButton(
                if (activeCount == 0) "My services are paused" else "Pause my services ($activeCount)",
                onVisibility,
                enabled = !busy && activeCount > 0,
            )
        }
    }
}

@Composable
private fun EmptyBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
