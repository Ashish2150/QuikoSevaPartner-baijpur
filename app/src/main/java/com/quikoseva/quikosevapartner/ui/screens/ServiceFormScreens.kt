package com.quikoseva.quikosevapartner.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.BookingModel
import com.quikoseva.quikosevapartner.domain.CatalogLimits
import com.quikoseva.quikosevapartner.domain.CategoryDraft
import com.quikoseva.quikosevapartner.domain.CategoryIcons
import com.quikoseva.quikosevapartner.domain.FormKeys
import com.quikoseva.quikosevapartner.domain.PackageDraft
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import com.quikoseva.quikosevapartner.domain.ServiceDraft
import com.quikoseva.quikosevapartner.domain.ServicePackage
import com.quikoseva.quikosevapartner.ui.components.AppAmountField
import com.quikoseva.quikosevapartner.ui.components.AppBottomActionBar
import com.quikoseva.quikosevapartner.ui.components.AppBottomSheet
import com.quikoseva.quikosevapartner.ui.components.AppButton
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppChoiceChips
import com.quikoseva.quikosevapartner.ui.components.AppFilterChip
import com.quikoseva.quikosevapartner.ui.components.AppIconButton
import com.quikoseva.quikosevapartner.ui.components.AppImagePicker
import com.quikoseva.quikosevapartner.ui.components.AppOutlinedButton
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppSlotPicker
import com.quikoseva.quikosevapartner.ui.components.AppSwitchRow
import com.quikoseva.quikosevapartner.ui.components.AppTextField
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.components.FormSection
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import com.quikoseva.quikosevapartner.ui.components.Money
import com.quikoseva.quikosevapartner.ui.components.categoryIcon
import com.quikoseva.quikosevapartner.ui.theme.Spacing
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Category form
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryFormScreen(
    category: ServiceCategory?,
    onSave: suspend (CategoryDraft) -> Map<String, String>,
    onBack: () -> Unit,
) {
    var draft by rememberSaveable(category?.id) { mutableStateOf(category?.let(CategoryDraft::from) ?: CategoryDraft()) }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var saved by remember { mutableStateOf(false) }
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    fun update(change: (CategoryDraft) -> CategoryDraft) {
        draft = change(draft)
        errors = emptyMap()
    }

    AppScreen(
        topBar = { AppTopBar(if (category == null) "Add category" else "Edit category", onBack = onBack) },
        bottomBar = {
            AppBottomActionBar {
                AppButton(
                    text = if (category == null) "Save category" else "Save changes",
                    onClick = {
                        if (!saved) {
                            // Busy until the server has answered; a refusal re-enables the button.
                            saved = true
                            scope.launch {
                                errors = onSave(draft)
                                if (errors.isEmpty()) {
                                    snackbar.show(if (category == null) "Category added." else "Category updated.")
                                    onBack()
                                } else {
                                    saved = false
                                }
                            }
                        }
                    },
                    enabled = !saved,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                when (category?.status) {
                    null -> "New categories become active as soon as you save them."
                    "active" -> "Changes take effect immediately for all partners."
                    "disabled" -> "This category will stay disabled after saving."
                    else -> "Saving this category will activate it for all partners."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FormSection(
                title = "Category image",
                hint = "Shown to customers on the category list.",
                error = errors[FormKeys.IMAGES],
            ) {
                AppImagePicker(
                    uris = listOfNotNull(draft.imageUri.takeIf { it.isNotBlank() }),
                    onChange = { update { d -> d.copy(imageUri = it.lastOrNull().orEmpty()) } },
                    max = 1,
                )
            }
            AppTextField(
                value = draft.name,
                onValueChange = { v -> update { it.copy(name = v) } },
                label = "Category name",
                placeholder = "For example, Electrical Services",
                error = errors[FormKeys.NAME],
                maxLength = CatalogLimits.CATEGORY_NAME_MAX,
            )
            AppTextField(
                value = draft.shortName,
                onValueChange = { v -> update { it.copy(shortName = v) } },
                label = "Short label",
                placeholder = "For example, Electrician",
                error = errors[FormKeys.SHORT_NAME],
                supportingText = "Used on the customer home grid.",
                maxLength = CatalogLimits.CATEGORY_SHORT_NAME_MAX,
            )
            AppTextField(
                value = draft.description,
                onValueChange = { v -> update { it.copy(description = v) } },
                label = "Description (optional)",
                error = errors[FormKeys.DESCRIPTION],
                singleLine = false,
                minLines = 3,
                maxLength = CatalogLimits.CATEGORY_DESCRIPTION_MAX,
            )
            FormSection(title = "Icon", hint = "Pick the icon customers see for this category.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryIcons.all.forEach { (key, label) ->
                        AppFilterChip(
                            label = label,
                            selected = draft.iconKey == key,
                            onClick = { update { it.copy(iconKey = key) } },
                            leadingIcon = categoryIcon(key),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Service form
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceFormScreen(
    service: PartnerService?,
    categories: List<ServiceCategory>,
    initialCategoryId: String?,
    serviceRadiusKm: Int,
    onSave: suspend (ServiceDraft) -> Map<String, String>,
    onBack: () -> Unit,
) {
    var draft by rememberSaveable(service?.id) {
        mutableStateOf(
            service?.let(ServiceDraft::from)
                ?: ServiceDraft(categoryId = initialCategoryId ?: categories.singleOrNull()?.id.orEmpty()),
        )
    }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var saved by remember { mutableStateOf(false) }
    var editingPackage by remember { mutableStateOf<PackageDraft?>(null) }
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    fun update(change: (ServiceDraft) -> ServiceDraft) {
        draft = change(draft)
        errors = emptyMap()
    }

    AppScreen(
        topBar = { AppTopBar(if (service == null) "Add service" else "Edit service", onBack = onBack) },
        bottomBar = {
            AppBottomActionBar {
                AppButton(
                    text = if (service == null) "Save service" else "Save changes",
                    onClick = {
                        if (!saved) {
                            // Busy until the server has answered; a refusal re-enables the button.
                            saved = true
                            scope.launch {
                                errors = onSave(draft)
                                if (errors.isEmpty()) {
                                    snackbar.show(if (service == null) "Service added." else "Service updated.")
                                    onBack()
                                } else {
                                    saved = false
                                }
                            }
                        }
                    },
                    enabled = !saved,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            FormSection(
                title = "Service images",
                hint = "Add up to ${CatalogLimits.MAX_IMAGES} photos. The first one is the cover.",
                error = errors[FormKeys.IMAGES],
            ) {
                AppImagePicker(
                    uris = draft.images,
                    onChange = { list -> update { it.copy(images = list) } },
                    max = CatalogLimits.MAX_IMAGES,
                )
            }

            FormSection(title = "Basics") {
                AppTextField(
                    value = draft.name,
                    onValueChange = { v -> update { it.copy(name = v) } },
                    label = "Service name",
                    placeholder = "For example, Fan Installation",
                    error = errors[FormKeys.NAME],
                    maxLength = CatalogLimits.NAME_MAX,
                )
            }

            FormSection(title = "Category", error = errors[FormKeys.CATEGORY]) {
                AppChoiceChips(
                    options = categories,
                    selected = categories.firstOrNull { it.id == draft.categoryId },
                    label = { it.name },
                    onSelect = { c -> update { it.copy(categoryId = c.id) } },
                )
            }

            FormSection(title = "Description") {
                AppTextField(
                    value = draft.shortDescription,
                    onValueChange = { v -> update { it.copy(shortDescription = v) } },
                    label = "Short description",
                    placeholder = "One line shown on the service card",
                    error = errors[FormKeys.SHORT_DESCRIPTION],
                    maxLength = CatalogLimits.SHORT_DESCRIPTION_MAX,
                )
                AppTextField(
                    value = draft.description,
                    onValueChange = { v -> update { it.copy(description = v) } },
                    label = "Detailed description",
                    placeholder = "What you do, how you work and what customers can expect",
                    error = errors[FormKeys.DESCRIPTION],
                    supportingText = "${draft.description.trim().length}/${CatalogLimits.DESCRIPTION_MAX}",
                    singleLine = false,
                    minLines = 5,
                    maxLength = CatalogLimits.DESCRIPTION_MAX,
                )
            }

            FormSection(title = "Booking type", hint = draft.bookingModel.hint) {
                AppChoiceChips(
                    options = BookingModel.entries,
                    selected = draft.bookingModel,
                    label = { it.label },
                    onSelect = { model ->
                        update {
                            it.copy(
                                bookingModel = model,
                                priceUnit = if (it.priceUnit == it.bookingModel.defaultUnit) model.defaultUnit else it.priceUnit,
                            )
                        }
                    },
                )
            }

            FormSection(title = "Pricing") {
                AppAmountField(
                    value = draft.startingPrice,
                    onValueChange = { v -> update { it.copy(startingPrice = v) } },
                    label = "Starting price",
                    error = errors[FormKeys.PRICE],
                )
                AppTextField(
                    value = draft.priceUnit,
                    onValueChange = { v -> update { it.copy(priceUnit = v) } },
                    label = "Price per",
                    placeholder = "visit, hour, day, job",
                    error = errors[FormKeys.PRICE_UNIT],
                    maxLength = 24,
                )
                AppAmountField(
                    value = draft.visitingCharge,
                    onValueChange = { v -> update { it.copy(visitingCharge = v) } },
                    label = "Visiting charge (optional)",
                    error = errors[FormKeys.VISITING_CHARGE],
                )
                AppAmountField(
                    value = draft.travelCharge,
                    onValueChange = { v -> update { it.copy(travelCharge = v) } },
                    label = "Travel charge (optional)",
                    error = errors[FormKeys.TRAVEL_CHARGE],
                )
                AppAmountField(
                    value = draft.materialCharge,
                    onValueChange = { v -> update { it.copy(materialCharge = v) } },
                    label = "Material charge (optional)",
                    error = errors[FormKeys.MATERIAL_CHARGE],
                )
            }

            if (draft.bookingModel == BookingModel.PACKAGE) {
                FormSection(
                    title = "Packages",
                    hint = "Customers choose one of these when they book.",
                    error = errors[FormKeys.PACKAGES],
                ) {
                    draft.packages.forEach { item ->
                        PackageRow(
                            item = item,
                            onEdit = { editingPackage = PackageDraft.from(item) },
                            onRemove = { update { d -> d.copy(packages = d.packages - item) } },
                        )
                    }
                    if (draft.packages.size < CatalogLimits.MAX_PACKAGES) {
                        AppOutlinedButton(
                            "Add package",
                            { editingPackage = PackageDraft(id = "pkg-${System.nanoTime()}") },
                            Modifier.fillMaxWidth(),
                            icon = Icons.Rounded.Add,
                            small = true,
                        )
                    }
                }
            }

            FormSection(title = "Details") {
                AppTextField(
                    value = draft.durationLabel,
                    onValueChange = { v -> update { it.copy(durationLabel = v) } },
                    label = "Typical duration (optional)",
                    placeholder = "For example, 1 hour",
                    maxLength = 30,
                )
                AppTextField(
                    value = draft.experienceYears,
                    onValueChange = { v -> update { it.copy(experienceYears = v.filter(Char::isDigit)) } },
                    label = "Years of experience (optional)",
                    error = errors[FormKeys.EXPERIENCE],
                    keyboardType = KeyboardType.Number,
                    maxLength = 2,
                )
                AppTextField(
                    value = draft.inclusions,
                    onValueChange = { v -> update { it.copy(inclusions = v) } },
                    label = "What's included (optional)",
                    supportingText = "One item per line.",
                    singleLine = false,
                    minLines = 3,
                    maxLength = 600,
                )
                AppTextField(
                    value = draft.exclusions,
                    onValueChange = { v -> update { it.copy(exclusions = v) } },
                    label = "What's not included (optional)",
                    supportingText = "One item per line.",
                    singleLine = false,
                    minLines = 3,
                    maxLength = 600,
                )
                AppTextField(
                    value = draft.cancellationPolicy,
                    onValueChange = { v -> update { it.copy(cancellationPolicy = v) } },
                    label = "Cancellation policy",
                    singleLine = false,
                    minLines = 3,
                    maxLength = 400,
                )
                AppSwitchRow(
                    label = "Available for urgent requests",
                    checked = draft.urgentAvailable,
                    onChange = { v -> update { it.copy(urgentAvailable = v) } },
                )
            }

            if (draft.bookingModel.needsTimeSlot) {
                FormSection(
                    title = "Time slots for this service",
                    hint = "Customers can book only the start times you select. Your working days and unavailable dates also apply.",
                    error = errors[FormKeys.SLOTS],
                ) {
                    AppSlotPicker(
                        selected = draft.timeSlots,
                        onToggle = { slot ->
                            update {
                                it.copy(timeSlots = if (slot in it.timeSlots) it.timeSlots - slot else it.timeSlots + slot)
                            }
                        },
                    )
                }
            } else {
                FormSection(title = "Booking dates", hint = "This service is booked by date, so customers do not choose a time slot.") {}
            }

            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Service area", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Within $serviceRadiusKm km. This radius applies to all of your services and is changed from Profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AppSwitchRow(
                label = "Visible to customers",
                checked = draft.active,
                onChange = { v -> update { it.copy(active = v) } },
                supporting = "Turn off to hide this service without deleting it.",
            )
        }
    }

    editingPackage?.let { pkg ->
        PackageSheet(
            initial = pkg,
            onDismiss = { editingPackage = null },
            onSave = { saved ->
                update { d ->
                    val exists = d.packages.any { it.id == saved.id }
                    val item = saved.toPackage()
                    d.copy(packages = if (exists) d.packages.map { if (it.id == saved.id) item else it } else d.packages + item)
                }
                editingPackage = null
            },
        )
    }
}

@Composable
private fun PackageRow(item: ServicePackage, onEdit: () -> Unit, onRemove: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onEdit, contentPadding = PaddingValues(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    Money.format(item.price) + if (item.description.isNotBlank()) " · ${item.description}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            AppIconButton(Icons.Rounded.Close, "Remove ${item.name}", onRemove)
        }
    }
}

@Composable
private fun PackageSheet(initial: PackageDraft, onDismiss: () -> Unit, onSave: (PackageDraft) -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    AppBottomSheet(onDismiss = onDismiss, title = if (initial.name.isBlank()) "Add package" else "Edit package") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppTextField(
                value = draft.name,
                onValueChange = { draft = draft.copy(name = it) },
                label = "Package name",
                error = errors[FormKeys.NAME],
                maxLength = 40,
            )
            AppAmountField(
                value = draft.price,
                onValueChange = { draft = draft.copy(price = it) },
                label = "Price",
                error = errors[FormKeys.PRICE],
            )
            AppTextField(
                value = draft.description,
                onValueChange = { draft = draft.copy(description = it) },
                label = "What the package covers (optional)",
                singleLine = false,
                minLines = 2,
                maxLength = 200,
            )
            AppButton(
                "Save package",
                {
                    errors = draft.validate()
                    if (errors.isEmpty()) onSave(draft)
                },
                Modifier.fillMaxWidth(),
            )
        }
    }
}
