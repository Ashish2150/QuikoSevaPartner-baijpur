package com.quikoseva.quikosevapartner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.BookingModel
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import com.quikoseva.quikosevapartner.ui.components.AppBottomActionBar
import com.quikoseva.quikosevapartner.ui.components.AppButton
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppConfirmationDialog
import com.quikoseva.quikosevapartner.ui.components.AppDivider
import com.quikoseva.quikosevapartner.ui.components.AppEmptyState
import com.quikoseva.quikosevapartner.ui.components.AppFilterChip
import com.quikoseva.quikosevapartner.ui.components.AppImageGallery
import com.quikoseva.quikosevapartner.ui.components.AppOutlinedButton
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppStatusBadge
import com.quikoseva.quikosevapartner.ui.components.AppSwitchRow
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.components.BadgeTone
import com.quikoseva.quikosevapartner.ui.components.Money
import com.quikoseva.quikosevapartner.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceDetailScreen(
    service: PartnerService?,
    category: ServiceCategory?,
    serviceRadiusKm: Int,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onActiveChange: (Boolean) -> Unit,
) {
    if (service == null) {
        AppScreen(topBar = { AppTopBar("Service", onBack = onBack) }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Center) {
                AppEmptyState(
                    title = "Service not found",
                    message = "This service may have been deleted.",
                    icon = Icons.Rounded.Delete,
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
        }
        return
    }
    var confirmDelete by remember { mutableStateOf(false) }

    AppScreen(
        topBar = { AppTopBar(service.name, onBack = onBack, subtitle = category?.name) },
        bottomBar = {
            AppBottomActionBar {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppOutlinedButton(
                        "Delete",
                        { confirmDelete = true },
                        Modifier.weight(1f),
                        icon = Icons.Rounded.Delete,
                        destructive = true,
                    )
                    AppButton("Edit", onEdit, Modifier.weight(1f), icon = Icons.Rounded.Edit)
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppImageGallery(service.images)
            Column(
                Modifier.padding(horizontal = Spacing.screenH).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppStatusBadge(service.bookingModel.label, BadgeTone.Brand)
                        AppStatusBadge(if (service.active) "Active" else "Hidden from customers", if (service.active) BadgeTone.Success else BadgeTone.Neutral)
                        if (service.urgentAvailable) AppStatusBadge("Urgent", BadgeTone.Warning)
                    }
                    Text(service.name, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "From ${Money.format(service.startingPrice)} / ${service.priceUnit}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        service.shortDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    AppSwitchRow(
                        label = "Visible to customers",
                        checked = service.active,
                        onChange = onActiveChange,
                        supporting = "Hidden services cannot be booked.",
                    )
                }

                DetailBlock("About this service") {
                    Text(service.description, style = MaterialTheme.typography.bodyMedium)
                }

                DetailBlock("Pricing") {
                    InfoLine("Booking type", service.bookingModel.label)
                    InfoLine("Starting price", "${Money.format(service.startingPrice)} / ${service.priceUnit}")
                    if (service.visitingCharge > 0) InfoLine("Visiting charge", Money.format(service.visitingCharge))
                    if (service.travelCharge > 0) InfoLine("Travel charge", Money.format(service.travelCharge))
                    if (service.materialCharge > 0) InfoLine("Material charge", Money.format(service.materialCharge))
                    if (service.durationLabel.isNotBlank()) InfoLine("Typical duration", service.durationLabel)
                    if (service.experienceYears > 0) InfoLine("Experience", "${service.experienceYears} years")
                }

                if (service.bookingModel == BookingModel.PACKAGE && service.packages.isNotEmpty()) {
                    DetailBlock("Packages") {
                        service.packages.forEachIndexed { index, item ->
                            if (index > 0) AppDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text(Money.format(item.price), style = MaterialTheme.typography.titleSmall)
                                }
                                if (item.description.isNotBlank()) {
                                    Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                if (service.inclusions.isNotEmpty()) DetailBlock("What's included") { BulletList(service.inclusions) }
                if (service.exclusions.isNotEmpty()) DetailBlock("What's not included") { BulletList(service.exclusions) }

                DetailBlock("Booking availability") {
                    if (service.bookingModel.needsTimeSlot) {
                        Text(
                            "Customers can pick from these start times, on your working days and when you are available.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            service.timeSlots.sortedBy { com.quikoseva.quikosevapartner.domain.TimeSlots.all.indexOf(it) }.forEach { slot ->
                                AppFilterChip(slot, selected = true, onClick = {}, enabled = false)
                            }
                        }
                    } else {
                        Text(
                            "This service is booked by date. Customers do not choose a time slot.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    InfoLine("Service area", "Within $serviceRadiusKm km (applies to all services)")
                }

                if (service.cancellationPolicy.isNotBlank()) {
                    DetailBlock("Cancellation policy") {
                        Text(service.cancellationPolicy, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AppConfirmationDialog(
            title = "Delete service?",
            message = "\"${service.name}\" will be removed for everyone. Existing bookings will stay in place.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DetailBlock(title: String, content: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1.2f))
    }
}

@Composable
private fun BulletList(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
    }
}
