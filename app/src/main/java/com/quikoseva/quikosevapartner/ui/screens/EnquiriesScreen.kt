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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.EnquiryActionResult
import com.quikoseva.quikosevapartner.domain.EnquiryListFilter
import com.quikoseva.quikosevapartner.domain.EnquiryStatus
import com.quikoseva.quikosevapartner.domain.EnquiryTab
import com.quikoseva.quikosevapartner.domain.FormKeys
import com.quikoseva.quikosevapartner.domain.PartnerEnquiry
import com.quikoseva.quikosevapartner.domain.QuoteDraft
import com.quikoseva.quikosevapartner.domain.QuoteLimits
import com.quikoseva.quikosevapartner.domain.QuoteResult
import com.quikoseva.quikosevapartner.ui.components.AppAmountField
import com.quikoseva.quikosevapartner.ui.components.AppBottomActionBar
import com.quikoseva.quikosevapartner.ui.components.AppButton
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppConfirmationDialog
import com.quikoseva.quikosevapartner.ui.components.AppDateField
import com.quikoseva.quikosevapartner.ui.components.AppEmptyState
import com.quikoseva.quikosevapartner.ui.components.AppImage
import com.quikoseva.quikosevapartner.ui.components.AppLoading
import com.quikoseva.quikosevapartner.ui.components.AppNotFoundScreen
import com.quikoseva.quikosevapartner.ui.components.AppOutlinedButton
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppStatusBadge
import com.quikoseva.quikosevapartner.ui.components.AppTextField
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.components.BadgeTone
import com.quikoseva.quikosevapartner.ui.components.DateFormats
import com.quikoseva.quikosevapartner.ui.components.FormSection
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import com.quikoseva.quikosevapartner.ui.components.Money
import com.quikoseva.quikosevapartner.ui.theme.Spacing
import java.time.LocalDate

private fun EnquiryStatus.tone(): BadgeTone = when (this) {
    EnquiryStatus.NEW -> BadgeTone.Warning
    EnquiryStatus.QUOTE_SENT -> BadgeTone.Info
    EnquiryStatus.ACCEPTED -> BadgeTone.Success
    EnquiryStatus.DECLINED -> BadgeTone.Error
    EnquiryStatus.CLOSED -> BadgeTone.Neutral
}

private fun budgetText(enquiry: PartnerEnquiry): String =
    "${Money.format(enquiry.minBudget)} - ${Money.format(enquiry.maxBudget)}"

private fun dateText(enquiry: PartnerEnquiry): String = when {
    enquiry.startDate == null -> "Flexible dates"
    enquiry.endDate == null || enquiry.endDate == enquiry.startDate -> DateFormats.short(enquiry.startDate)
    else -> "${DateFormats.short(enquiry.startDate)} - ${DateFormats.short(enquiry.endDate)}"
}

/** Enquiries tab: custom quotation requests from customers. Free home visits are bookings, not enquiries. */
@Composable
fun EnquiriesScreen(
    enquiries: List<PartnerEnquiry>,
    loading: Boolean,
    onOpenEnquiry: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(EnquiryTab.NEW) }

    AppScreen(
        topBar = {
            val open = EnquiryListFilter.count(enquiries, EnquiryTab.NEW)
            AppTopBar(title = "Enquiries", subtitle = if (open == 1) "1 new enquiry" else "$open new enquiries")
        },
    ) { padding ->
        if (loading) {
            AppLoading(Modifier.padding(padding), "Loading enquiries")
            return@AppScreen
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryScrollableTabRow(
                selectedTabIndex = tab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = Spacing.screenH,
            ) {
                EnquiryTab.entries.forEach { entry ->
                    Tab(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        text = {
                            Text(
                                "${entry.label} (${EnquiryListFilter.count(enquiries, entry)})",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val visible = EnquiryListFilter.apply(enquiries, tab)
            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AppEmptyState(
                        title = when (tab) {
                            EnquiryTab.NEW -> "No new enquiries"
                            EnquiryTab.QUOTED -> "No quotes waiting"
                            EnquiryTab.CLOSED -> "Nothing closed yet"
                        },
                        message = when (tab) {
                            EnquiryTab.NEW -> "When a customer asks for a custom quotation, it appears here so you can send a price."
                            EnquiryTab.QUOTED -> "Quotes you have sent stay here until the customer accepts or the quote expires."
                            EnquiryTab.CLOSED -> "Accepted, declined and expired enquiries are listed here."
                        },
                        icon = Icons.Rounded.Inbox,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Spacing.screenH, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(visible, key = PartnerEnquiry::id) { enquiry ->
                        EnquiryCard(enquiry) { onOpenEnquiry(enquiry.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnquiryCard(enquiry: PartnerEnquiry, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    enquiry.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                AppStatusBadge(
                    if (enquiry.isQuoteExpired()) "Quote expired" else enquiry.status.label,
                    if (enquiry.isQuoteExpired()) BadgeTone.Neutral else enquiry.status.tone(),
                )
            }
            InfoLine(Icons.Rounded.Person, enquiry.customerName)
            InfoLine(Icons.Rounded.CurrencyRupee, "Budget ${budgetText(enquiry)}")
            InfoLine(Icons.Rounded.CalendarMonth, dateText(enquiry))
            InfoLine(Icons.Rounded.LocationOn, enquiry.area, muted = true, maxLines = 1)
            enquiry.quote?.let {
                Text("Your quote: ${Money.format(it.price)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** Everything the customer asked for, plus the actions open to the partner for the enquiry's current status. */
@Composable
fun EnquiryDetailScreen(
    enquiry: PartnerEnquiry?,
    loading: Boolean,
    onBack: () -> Unit,
    onSendQuote: () -> Unit,
    onWithdraw: () -> EnquiryActionResult,
    onDecline: () -> EnquiryActionResult,
    onOpenBooking: (String) -> Unit,
) {
    val snackbar = LocalSnackbar.current
    var confirm by rememberSaveable { mutableStateOf<EnquiryConfirm?>(null) }

    if (loading) {
        AppScreen(topBar = { AppTopBar("Enquiry", onBack = onBack) }) { padding ->
            AppLoading(Modifier.padding(padding), "Loading enquiry")
        }
        return
    }
    if (enquiry == null) {
        AppNotFoundScreen(
            title = "Enquiry not found",
            message = "This enquiry does not exist or is not addressed to you.",
            icon = Icons.Rounded.Inbox,
            onBack = onBack,
            screenTitle = "Enquiry",
        )
        return
    }

    AppScreen(
        topBar = { AppTopBar("Enquiry", onBack = onBack) },
        bottomBar = {
            if (enquiry.canQuote || enquiry.bookingId != null) {
                AppBottomActionBar {
                    if (enquiry.bookingId != null) {
                        AppButton("View booking", { onOpenBooking(enquiry.bookingId) }, Modifier.fillMaxWidth())
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (enquiry.canDecline) {
                                AppOutlinedButton(
                                    "Decline",
                                    { confirm = EnquiryConfirm.DECLINE },
                                    Modifier.weight(1f),
                                    destructive = true,
                                )
                            }
                            AppButton(
                                if (enquiry.quote == null) "Send quote" else "Edit quote",
                                onSendQuote,
                                Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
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
                    AppStatusBadge(
                        if (enquiry.isQuoteExpired()) "Quote expired" else enquiry.status.label,
                        if (enquiry.isQuoteExpired()) BadgeTone.Neutral else enquiry.status.tone(),
                    )
                    Text(enquiry.title, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${enquiry.categoryName} · ${enquiry.serviceName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Requested ${DateFormats.short(enquiry.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            DetailCard("Customer") {
                InfoLine(Icons.Rounded.Person, enquiry.customerName)
                InfoLine(Icons.Rounded.Mail, enquiry.customerEmail)
                Text(
                    "The exact address and phone number are shared only if the customer accepts your quote.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DetailCard("Requirement") {
                Text(enquiry.description, style = MaterialTheme.typography.bodyMedium)
                enquiry.eventName?.let {
                    Text("For event: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            DetailCard("Budget and timing") {
                InfoLine(Icons.Rounded.CurrencyRupee, "Budget ${budgetText(enquiry)}")
                InfoLine(Icons.Rounded.CalendarMonth, dateText(enquiry))
                InfoLine(Icons.Rounded.LocationOn, enquiry.area)
                if (enquiry.quantity > 1) {
                    Text("Quantity: ${enquiry.quantity}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (enquiry.attachments.isNotEmpty()) {
                DetailCard("Photos from the customer") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        enquiry.attachments.take(3).forEach { uri ->
                            AppImage(uri, "Customer photo", Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)))
                        }
                    }
                }
            }
            enquiry.quote?.let { quote ->
                DetailCard("Your quote") {
                    Text(Money.format(quote.price), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                    Text("Duration: ${quote.durationLabel}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (enquiry.isQuoteExpired()) "Expired on ${DateFormats.full(quote.validUntil)}"
                        else "Valid until ${DateFormats.full(quote.validUntil)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enquiry.isQuoteExpired()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (quote.included.isNotEmpty()) {
                        Text("Included", style = MaterialTheme.typography.titleSmall)
                        quote.included.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                    if (quote.excluded.isNotEmpty()) {
                        Text("Not included", style = MaterialTheme.typography.titleSmall)
                        quote.excluded.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                    if (enquiry.canWithdraw) {
                        AppOutlinedButton("Withdraw quote", { confirm = EnquiryConfirm.WITHDRAW }, Modifier.fillMaxWidth(), small = true)
                    }
                }
            }
        }
    }

    when (confirm) {
        EnquiryConfirm.DECLINE -> AppConfirmationDialog(
            title = "Decline this enquiry?",
            message = "The customer will be told you cannot take this job. You cannot undo this.",
            confirmLabel = "Decline",
            destructive = true,
            onConfirm = {
                confirm = null
                when (onDecline()) {
                    EnquiryActionResult.DONE -> snackbar.show("Enquiry declined.")
                    EnquiryActionResult.INVALID_STATE -> snackbar.show("The customer has already responded.")
                    EnquiryActionResult.NOT_AVAILABLE -> snackbar.show("This enquiry is no longer available.")
                }
            },
            onDismiss = { confirm = null },
        )
        EnquiryConfirm.WITHDRAW -> AppConfirmationDialog(
            title = "Withdraw your quote?",
            message = "The customer will no longer see this price. You can send a new quote afterwards.",
            confirmLabel = "Withdraw",
            destructive = true,
            onConfirm = {
                confirm = null
                when (onWithdraw()) {
                    EnquiryActionResult.DONE -> snackbar.show("Quote withdrawn.")
                    EnquiryActionResult.INVALID_STATE -> snackbar.show("The customer has already responded.")
                    EnquiryActionResult.NOT_AVAILABLE -> snackbar.show("This enquiry is no longer available.")
                }
            },
            onDismiss = { confirm = null },
        )
        null -> Unit
    }
}

private enum class EnquiryConfirm { DECLINE, WITHDRAW }

/** Form for sending a quote, or editing the one already sent. */
@Composable
fun QuoteFormScreen(
    enquiry: PartnerEnquiry?,
    loading: Boolean,
    onSend: (QuoteDraft) -> QuoteResult,
    onBack: () -> Unit,
) {
    val snackbar = LocalSnackbar.current
    if (loading) {
        AppScreen(topBar = { AppTopBar("Send quote", onBack = onBack) }) { padding ->
            AppLoading(Modifier.padding(padding), "Loading enquiry")
        }
        return
    }
    if (enquiry == null) {
        AppNotFoundScreen(
            title = "Enquiry not found",
            message = "This enquiry does not exist or is not addressed to you.",
            icon = Icons.Rounded.Inbox,
            onBack = onBack,
            screenTitle = "Send quote",
        )
        return
    }

    var draft by rememberSaveable(enquiry.id) {
        mutableStateOf(enquiry.quote?.let(QuoteDraft::from) ?: QuoteDraft.suggested())
    }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var sending by remember { mutableStateOf(false) }

    fun update(change: (QuoteDraft) -> QuoteDraft) {
        draft = change(draft)
        errors = emptyMap()
    }

    AppScreen(
        topBar = { AppTopBar(if (enquiry.quote == null) "Send quote" else "Edit quote", onBack = onBack, subtitle = enquiry.title) },
        bottomBar = {
            AppBottomActionBar {
                AppButton(
                    text = if (enquiry.quote == null) "Send quote" else "Update quote",
                    loading = sending,
                    onClick = {
                        if (sending) return@AppButton
                        sending = true
                        when (val result = onSend(draft)) {
                            QuoteResult.Sent -> {
                                snackbar.show(if (enquiry.quote == null) "Quote sent to ${enquiry.customerName}." else "Quote updated.")
                                onBack()
                            }
                            is QuoteResult.Invalid -> {
                                errors = result.errors
                                sending = false
                            }
                            QuoteResult.NotOpen -> {
                                snackbar.show("The customer has already responded to this enquiry.")
                                onBack()
                            }
                            QuoteResult.Unavailable -> {
                                snackbar.show("This enquiry is no longer available.")
                                onBack()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Customer budget", style = MaterialTheme.typography.titleSmall)
                    Text(budgetText(enquiry), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "A quote is a fixed price for the whole job. The customer can accept it to create a booking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AppAmountField(
                value = draft.price,
                onValueChange = { v -> update { it.copy(price = v) } },
                label = "Total price",
                error = errors[FormKeys.PRICE],
            )
            AppTextField(
                value = draft.durationLabel,
                onValueChange = { v -> update { it.copy(durationLabel = v) } },
                label = "How long will it take?",
                placeholder = "For example, 2 days",
                error = errors[FormKeys.DURATION],
                maxLength = QuoteLimits.DURATION_MAX,
            )
            AppDateField(
                label = "Quote valid until",
                value = draft.validUntil,
                onSelect = { date -> update { it.copy(validUntil = date) } },
                error = errors[FormKeys.VALID_UNTIL],
                minDate = LocalDate.now(),
            )
            FormSection(title = "What the price includes", error = errors[FormKeys.INCLUDED]) {
                AppTextField(
                    value = draft.included,
                    onValueChange = { v -> update { it.copy(included = v) } },
                    label = "Included",
                    supportingText = "One item per line.",
                    singleLine = false,
                    minLines = 3,
                    maxLength = QuoteLimits.LIST_MAX,
                )
            }
            AppTextField(
                value = draft.excluded,
                onValueChange = { v -> update { it.copy(excluded = v) } },
                label = "Not included (optional)",
                supportingText = "One item per line.",
                singleLine = false,
                minLines = 3,
                maxLength = QuoteLimits.LIST_MAX,
            )
        }
    }
}
