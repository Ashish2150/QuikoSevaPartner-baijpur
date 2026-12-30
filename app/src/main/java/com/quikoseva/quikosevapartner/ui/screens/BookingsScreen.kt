package com.quikoseva.quikosevapartner.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.BookingKind
import com.quikoseva.quikosevapartner.domain.BookingListFilter
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.BookingStatusRules
import com.quikoseva.quikosevapartner.domain.BookingTab
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import com.quikoseva.quikosevapartner.ui.components.AppButton
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppEmptyState
import com.quikoseva.quikosevapartner.ui.components.AppFilterChip
import com.quikoseva.quikosevapartner.ui.components.AppImage
import com.quikoseva.quikosevapartner.ui.components.AppLoading
import com.quikoseva.quikosevapartner.ui.components.AppNotFoundScreen
import com.quikoseva.quikosevapartner.ui.components.AppOutlinedButton
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppStatusBadge
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.components.BadgeTone
import com.quikoseva.quikosevapartner.ui.components.DateFormats
import com.quikoseva.quikosevapartner.ui.components.ExternalActions
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import com.quikoseva.quikosevapartner.ui.components.Money
import com.quikoseva.quikosevapartner.ui.theme.Spacing
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip

internal fun BookingStatus.tone(): BadgeTone = when (this) {
    BookingStatus.REQUESTED, BookingStatus.AWAITING_CONFIRMATION -> BadgeTone.Warning
    BookingStatus.CONFIRMED, BookingStatus.ON_THE_WAY, BookingStatus.ARRIVED, BookingStatus.IN_PROGRESS -> BadgeTone.Info
    BookingStatus.COMPLETED -> BadgeTone.Success
    BookingStatus.CANCELLED, BookingStatus.REJECTED -> BadgeTone.Error
}

private fun BookingKind.tone(): BadgeTone = when (this) {
    BookingKind.FREE_VISIT -> BadgeTone.Success
    BookingKind.SERVICE -> BadgeTone.Brand
    BookingKind.QUOTATION -> BadgeTone.Info
}

/** Bookings tab: customer requests to accept or reject, work in progress, and booking history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingsScreen(
    bookings: List<PartnerBooking>,
    loading: Boolean,
    onRefresh: () -> Unit = {},
    onOpenBooking: (String) -> Unit,
    onStatusChange: suspend (bookingId: String, status: BookingStatus, note: String, otp: String?) -> StatusUpdateResult,
) {
    var tab by rememberSaveable { mutableStateOf(BookingTab.REQUESTS) }
    val kind = BookingKind.FREE_VISIT
    val visits = bookings.filter { it.kind == kind }
    var pending by rememberSaveable { mutableStateOf<PendingBookingAction?>(null) }

    AppScreen(
        topBar = {
            val open = visits.count { !it.status.isClosed }
            AppTopBar(
                title = "Bookings",
                subtitle = if (open == 1) "1 open booking" else "$open open bookings",
            )
        },
    ) { padding ->
        if (loading) {
            AppLoading(Modifier.padding(padding), "Loading bookings")
            return@AppScreen
        }
        Column(Modifier.fillMaxSize().padding(padding).pointerInput(tab, onRefresh) {
            if (tab != BookingTab.REQUESTS) return@pointerInput
            // Observe without consuming so cards and list scrolling still work.
            val threshold = 64.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(false, PointerEventPass.Initial)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull() ?: break
                    if (change.id != down.id) break
                    val delta = change.position - down.position
                    if (-delta.y >= threshold && -delta.y > kotlin.math.abs(delta.x)) {
                        onRefresh()
                        break
                    }
                    if (!change.pressed) break
                }
            }
        }) {
            PrimaryScrollableTabRow(
                selectedTabIndex = tab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = Spacing.screenH,
            ) {
                BookingTab.entries.forEach { entry ->
                    val count = BookingListFilter.count(visits, entry)
                    Tab(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        text = { Text("${entry.label} ($count)", style = MaterialTheme.typography.titleSmall) },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.screenH, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AppFilterChip(kind.label, true, {})
            }

            val visible = BookingListFilter.apply(bookings, tab, kind)
            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AppEmptyState(
                        title = emptyTitle(tab, kind),
                        message = emptyMessage(tab),
                        icon = Icons.AutoMirrored.Rounded.EventNote,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Spacing.screenH, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(visible, key = PartnerBooking::id) { booking ->
                        BookingCard(
                            booking = booking,
                            onClick = { onOpenBooking(booking.id) },
                            onAction = { target -> pending = PendingBookingAction(booking.id, target) },
                        )
                    }
                }
            }
        }
    }

    val current = pending
    BookingActionFlow(
        booking = current?.let { p -> bookings.firstOrNull { it.id == p.bookingId } },
        target = current?.target,
        onDismiss = { pending = null },
        onSubmit = { note, otp -> onStatusChange(current?.bookingId.orEmpty(), current?.target ?: BookingStatus.REQUESTED, note, otp) },
    )
}

private fun emptyTitle(tab: BookingTab, kind: BookingKind?): String {
    val scope = kind?.label?.lowercase()?.let { " $it" }.orEmpty()
    return when (tab) {
        BookingTab.REQUESTS -> "No new$scope requests"
        BookingTab.ACTIVE -> "No active$scope bookings"
        BookingTab.HISTORY -> "No$scope history yet"
    }
}

private fun emptyMessage(tab: BookingTab): String = when (tab) {
    BookingTab.REQUESTS -> "New customer requests, including free home visits, will appear here for you to accept or reject."
    BookingTab.ACTIVE -> "Bookings you have accepted show up here until the work is completed."
    BookingTab.HISTORY -> "Completed, cancelled and rejected bookings are kept here."
}

@Composable
private fun BookingCard(booking: PartnerBooking, onClick: () -> Unit, onAction: (BookingStatus) -> Unit) {
    // The card offers the one forward step only; the detail screen offers the full set.
    val primary = BookingStatusRules.partnerActions(booking.status).firstOrNull { !it.destructive }
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        booking.serviceName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppStatusBadge(booking.kind.label, booking.kind.tone())
                    }
                }
                Spacer(Modifier.width(8.dp))
                AppStatusBadge(booking.status.label, booking.status.tone())
            }
            InfoLine(Icons.Rounded.Person, booking.customerName)
            InfoLine(Icons.Rounded.CalendarMonth, "${DateFormats.short(booking.visitDate)} · ${booking.timeWindow}")
            if (booking.status.isNew && booking.customerEmail.isNotBlank()) {
                InfoLine(Icons.Rounded.Mail, booking.customerEmail)
            }
            InfoLine(Icons.Rounded.LocationOn, booking.address, muted = true,
                maxLines = if (booking.status.isNew) Int.MAX_VALUE else 2)
            if (primary != null) {
                AppButton(primary.label, { onAction(primary.target) }, Modifier.fillMaxWidth(), small = true)
            }
        }
    }
}

@Composable
internal fun InfoLine(icon: ImageVector, text: String, muted: Boolean = false, maxLines: Int = Int.MAX_VALUE) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Booking details with the status actions the customer app's status graph allows next. */
@Composable
fun BookingDetailScreen(
    booking: PartnerBooking?,
    loading: Boolean,
    isCustomerBlocked: Boolean,
    onStatusChange: suspend (status: BookingStatus, note: String, otp: String?) -> StatusUpdateResult,
    onBack: () -> Unit,
) {
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<BookingStatus?>(null) }

    if (loading) {
        AppScreen(topBar = { AppTopBar(title = "Booking details", onBack = onBack) }) { padding ->
            AppLoading(Modifier.padding(padding), "Loading booking")
        }
        return
    }
    if (booking == null) {
        AppNotFoundScreen(
            title = "Booking not found",
            message = "This booking does not exist or is not assigned to your account.",
            icon = Icons.AutoMirrored.Rounded.EventNote,
            onBack = onBack,
            screenTitle = "Booking details",
        )
        return
    }

    AppScreen(topBar = { AppTopBar(title = "Booking details", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppStatusBadge(booking.status.label, booking.status.tone())
                        AppStatusBadge(booking.kind.label, booking.kind.tone())
                    }
                    Text(booking.serviceName, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Booking ${booking.reference}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (booking.kind == BookingKind.FREE_VISIT) {
                        Text(
                            "Free inspection visit. The customer pays nothing for the visit; any work is quoted separately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    booking.amount?.let {
                        Text(
                            "${if (booking.kind == BookingKind.QUOTATION) "Agreed quote" else "Listed price"}: ${Money.format(it)}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }

            DetailCard("Customer") {
                InfoLine(Icons.Rounded.Person, booking.customerName)
                InfoLine(Icons.Rounded.Mail, booking.customerEmail)
                if (booking.customerPhone.isNotBlank()) {
                    InfoLine(
                        Icons.Rounded.Call,
                        if (booking.status.isNew) "Phone shared after you accept" else booking.customerPhone,
                        muted = booking.status.isNew,
                    )
                }
                if (isCustomerBlocked) {
                    Text(
                        "This customer is on your blocked list. Existing bookings stay, but they cannot make new ones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (booking.canContactCustomer) {
                    AppOutlinedButton(
                        "Call customer",
                        {
                            if (!ExternalActions.dial(context, booking.customerPhone)) {
                                snackbar.show("No phone app is available on this device.")
                            }
                        },
                        Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Call,
                        small = true,
                    )
                }
            }
            DetailCard("Schedule") {
                InfoLine(Icons.Rounded.CalendarMonth, "${DateFormats.full(booking.visitDate)} · ${booking.timeWindow}")
            }
            val fullAddressAvailable = booking.status.isActive || booking.status == BookingStatus.COMPLETED
            val lat = booking.latitude
            val lng = booking.longitude
            val destination = if (fullAddressAvailable && lat != null && lng != null &&
                lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)
            ) "$lat,$lng" else null
            val addressText = if (fullAddressAvailable) serviceAddress(booking, destination != null)
                else booking.address.trim()
            DetailCard(if (fullAddressAvailable || booking.status.isNew) "Service address" else "Service area") {
                InfoLine(Icons.Rounded.LocationOn, addressText.ifBlank { destination ?: "Address unavailable" })
                if (booking.categoryName.isNotBlank()) {
                    Text(
                        "Category: ${booking.categoryName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (fullAddressAvailable && (destination != null || booking.address.isNotBlank())) {
                    AppOutlinedButton(
                        "Get directions",
                        {
                            if (!ExternalActions.directions(context, destination ?: addressText)) {
                                snackbar.show("No maps app is available on this device.")
                            }
                        },
                        Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Directions,
                        small = true,
                    )
                }
            }
            if (booking.visitNote.isNotBlank()) {
                DetailCard(if (booking.kind == BookingKind.FREE_VISIT) "What the customer needs" else "Customer note") {
                    Text(booking.visitNote, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (booking.attachments.isNotEmpty()) {
                DetailCard("Photos from the customer") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        booking.attachments.take(3).forEach { uri ->
                            AppImage(uri, "Customer photo", Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)))
                        }
                    }
                }
            }
            if (booking.closingNote.isNotBlank()) {
                DetailCard("Reason") { Text(booking.closingNote, style = MaterialTheme.typography.bodyMedium) }
            }

            val actions = BookingStatusRules.partnerActions(booking.status)
            DetailCard("Update status") {
                if (actions.isEmpty()) {
                    Text(
                        "This booking is ${booking.status.label.lowercase()}. No further updates are available.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    actions.forEach { action ->
                        if (action.destructive) {
                            AppOutlinedButton(action.label, { pending = action.target }, Modifier.fillMaxWidth(), destructive = true)
                        } else {
                            AppButton(action.label, { pending = action.target }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (booking.history.isNotEmpty()) {
                DetailCard("Timeline") { Timeline(booking) }
            }
        }
    }

    BookingActionFlow(
        booking = booking,
        target = pending,
        onDismiss = { pending = null },
        onSubmit = { note, otp -> onStatusChange(pending ?: BookingStatus.REQUESTED, note, otp) },
    )
}

@Composable
private fun Timeline(booking: PartnerBooking) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        booking.history.forEachIndexed { index, event ->
            val latest = index == booking.history.lastIndex
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    if (latest) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    null,
                    Modifier.size(18.dp),
                    tint = if (latest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(event.status.label, style = MaterialTheme.typography.titleSmall)
                    Text(
                        DateFormats.dateTime(event.at) + if (event.note.isNotBlank()) " · ${event.note}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
internal fun DetailCard(title: String, content: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

private val indiaPin = Regex("""(?<![0-9])[1-9][0-9]{5}(?![0-9])""")

/** Keep house numbers and landmarks entered by the customer. Look up only missing details. */
@Composable
private fun serviceAddress(booking: PartnerBooking, hasCoordinates: Boolean): String {
    val context = LocalContext.current.applicationContext
    val entered = booking.address.trim().trim(',', ' ')
    val savedPin = booking.pinCode.trim().takeIf { indiaPin.matches(it) }
    val embeddedPin = indiaPin.find(entered)?.value
    val lat = booking.latitude
    val lng = booking.longitude
    val needsLookup = entered.isBlank() || (savedPin == null && embeddedPin == null)
    val resolved = androidx.compose.runtime.key(booking.id, lat, lng, needsLookup) {
        androidx.compose.runtime.produceState<android.location.Address?>(initialValue = null) {
            if (needsLookup && hasCoordinates && lat != null && lng != null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    lookupAddress(context, lat, lng)
                }
            }
        }.value
    }
    val base = entered.ifBlank { resolved?.getAddressLine(0).orEmpty() }
    val pin = embeddedPin ?: savedPin ?: resolved?.postalCode?.takeIf { indiaPin.matches(it) }
    val details = mutableListOf<String>()
    if (base.isNotBlank()) details.add(base)
    if (entered.isNotBlank() && resolved != null) {
        for (part in listOfNotNull(resolved.locality, resolved.subAdminArea, resolved.adminArea)) {
            if (part.isNotBlank() && details.none { it.contains(part, ignoreCase = true) }) details.add(part)
        }
    }
    if (pin != null && !indiaPin.containsMatchIn(base)) details.add("PIN $pin")
    return details.joinToString(", ")
}

@Suppress("DEPRECATION")
private fun lookupAddress(context: android.content.Context, lat: Double, lng: Double): android.location.Address? {
    return try {
        if (!android.location.Geocoder.isPresent()) return null
        android.location.Geocoder(context, java.util.Locale("en", "IN"))
            .getFromLocation(lat, lng, 1)?.firstOrNull()
    } catch (_: java.io.IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }
}

