package com.quikoseva.quikosevapartner.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.HomeRepairService
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.quikoseva.quikosevapartner.PartnerViewModel
import com.quikoseva.quikosevapartner.domain.CustomerAccessPolicy
import com.quikoseva.quikosevapartner.domain.SessionState
import com.quikoseva.quikosevapartner.ui.components.AppLoading
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import com.quikoseva.quikosevapartner.ui.components.ProvideSnackbar
import com.quikoseva.quikosevapartner.ui.components.rememberSnackbarController
import com.quikoseva.quikosevapartner.ui.screens.BookingDetailScreen
import com.quikoseva.quikosevapartner.ui.screens.BookingsScreen
import com.quikoseva.quikosevapartner.ui.screens.CategoryFormScreen
import com.quikoseva.quikosevapartner.ui.screens.EnquiriesScreen
import com.quikoseva.quikosevapartner.ui.screens.EnquiryDetailScreen
import com.quikoseva.quikosevapartner.ui.screens.LoginScreen
import com.quikoseva.quikosevapartner.ui.screens.NotificationsScreen
import com.quikoseva.quikosevapartner.ui.screens.ProfileScreen
import com.quikoseva.quikosevapartner.ui.screens.QuoteFormScreen
import com.quikoseva.quikosevapartner.ui.screens.ScheduleScreen
import com.quikoseva.quikosevapartner.ui.screens.ServiceDetailScreen
import com.quikoseva.quikosevapartner.ui.screens.ServiceFormScreen
import com.quikoseva.quikosevapartner.ui.screens.ServicesScreen
import com.quikoseva.quikosevapartner.ui.theme.QuikoSevaPartnerTheme
import kotlinx.coroutines.launch

private object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val BOOKINGS = "bookings"
    const val ENQUIRIES = "enquiries"
    const val SERVICES = "services"
    const val SCHEDULE = "schedule"
    const val PROFILE = "profile"
    const val NOTIFICATIONS = "notifications"
    const val BOOKING = "booking/{bookingId}"
    const val ENQUIRY = "enquiry/{enquiryId}"
    const val QUOTE_FORM = "quote/{enquiryId}"
    const val SERVICE = "service/{serviceId}"
    const val SERVICE_FORM = "service-form?serviceId={serviceId}&categoryId={categoryId}"
    const val CATEGORY_FORM = "category-form?categoryId={categoryId}"

    fun booking(id: String) = "booking/${Uri.encode(id)}"
    fun enquiry(id: String) = "enquiry/${Uri.encode(id)}"
    fun quoteForm(id: String) = "quote/${Uri.encode(id)}"
    fun service(id: String) = "service/${Uri.encode(id)}"
    fun serviceForm(serviceId: String? = null, categoryId: String? = null): String {
        val query = listOfNotNull(
            serviceId?.let { "serviceId=${Uri.encode(it)}" },
            categoryId?.let { "categoryId=${Uri.encode(it)}" },
        ).joinToString("&")
        return if (query.isEmpty()) "service-form" else "service-form?$query"
    }
    fun categoryForm(categoryId: String? = null): String =
        if (categoryId == null) "category-form" else "category-form?categoryId=${Uri.encode(categoryId)}"
}

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val Tabs = listOf(
    TabItem(Routes.BOOKINGS, "Bookings", Icons.AutoMirrored.Rounded.EventNote),
    TabItem(Routes.ENQUIRIES, "Enquiries", Icons.Rounded.RequestQuote),
    TabItem(Routes.SERVICES, "Services", Icons.Rounded.HomeRepairService),
    TabItem(Routes.SCHEDULE, "Availability", Icons.Rounded.CalendarMonth),
    TabItem(Routes.PROFILE, "Profile", Icons.Rounded.Person),
)

private val NoInsets = WindowInsets(0, 0, 0, 0)

/** Booking ids are UUIDs; anything else in a notification target is ignored. */
private val BOOKING_ID = Regex("^[A-Za-z0-9-]{1,64}$")

/** Navigates only while [entry] is the visible destination, so repeated taps cannot push duplicates. */
private fun NavController.go(entry: NavBackStackEntry, route: String) {
    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) navigate(route)
}

/** Pops only while [entry] is the visible destination, so a double tap on Back cannot pop two screens. */
private fun NavController.back(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) popBackStack()
}

@Composable
fun PartnerApp(viewModel: PartnerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbar = rememberSnackbarController()
    val scope = rememberCoroutineScope()
    val pendingTarget by viewModel.pendingTarget.collectAsStateWithLifecycle()

    // Server refusals and connection problems reported by the view model.
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.show(it) } }

    // Pick up changes made elsewhere (a customer's cancellation, the admin) whenever the app comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    // Keep the destination in step with the session, without resetting the stack on recreation.
    val sessionKey = when (state.session) {
        SessionState.Loading -> 0
        SessionState.SignedOut -> 1
        is SessionState.SignedIn -> 2
    }
    LaunchedEffect(sessionKey) {
        val current = navController.currentDestination?.route
        when (sessionKey) {
            1 -> if (current != Routes.LOGIN) navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
            2 -> if (current == Routes.LOGIN || current == Routes.SPLASH) {
                navController.navigate(Routes.BOOKINGS) { popUpTo(0) { inclusive = true } }
            }
        }
    }

    // A tapped push notification opens its booking once the partner is signed in and the stack is ready.
    LaunchedEffect(pendingTarget, sessionKey, currentRoute) {
        val bookingId = pendingTarget?.removePrefix("booking:")?.takeIf { BOOKING_ID.matches(it) } ?: run {
            if (pendingTarget != null) viewModel.targetHandled()
            return@LaunchedEffect
        }
        if (sessionKey == 2 && currentRoute != null && currentRoute != Routes.LOGIN && currentRoute != Routes.SPLASH) {
            navController.navigate(Routes.booking(bookingId)) { launchSingleTop = true }
            viewModel.targetHandled()
        }
    }

    val showTabs = Tabs.any { it.route == currentRoute }
    // The login screen manages its own insets; every other screen relies on this scaffold.
    val handlesOwnInsets = currentRoute == Routes.LOGIN || currentRoute == Routes.SPLASH || currentRoute == null

    QuikoSevaPartnerTheme(themeMode = state.themeMode) {
        ProvideSnackbar(snackbar) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = if (handlesOwnInsets) NoInsets else WindowInsets.safeDrawing,
                bottomBar = { if (showTabs) PartnerNavigationBar(currentRoute, navController) },
            ) { padding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.SPLASH,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .imePadding(),
                ) {
                    composable(Routes.SPLASH) { Box(Modifier.fillMaxSize()) }

                    composable(Routes.LOGIN) {
                        LoginScreen(
                            signingIn = state.signingIn,
                            error = state.signInError,
                            onGoogle = viewModel::signInWithGoogle,
                        )
                    }

                    composable(Routes.BOOKINGS) { entry ->
                        BookingsScreen(
                            bookings = state.bookings,
                            loading = state.loading,
                            onOpenBooking = { navController.go(entry, Routes.booking(it)) },
                            onStatusChange = viewModel::changeBookingStatus,
                        )
                    }

                    composable(Routes.ENQUIRIES) { entry ->
                        EnquiriesScreen(
                            enquiries = state.enquiries,
                            loading = state.loading,
                            onOpenEnquiry = { navController.go(entry, Routes.enquiry(it)) },
                        )
                    }

                    composable(Routes.SERVICES) { entry ->
                        ServicesScreen(
                            state = state,
                            onAddService = { navController.go(entry, Routes.serviceForm()) },
                            onOpenService = { navController.go(entry, Routes.service(it)) },
                            onAddCategory = { navController.go(entry, Routes.categoryForm()) },
                            onEditCategory = { navController.go(entry, Routes.categoryForm(it)) },
                            onDeleteCategory = viewModel::deleteCategory,
                        )
                    }

                    composable(Routes.SCHEDULE) {
                        ScheduleScreen(
                            schedule = state.schedule,
                            unavailable = state.unavailable,
                            onToggleDay = viewModel::toggleWorkingDay,
                            onToggleSlot = viewModel::toggleWorkingSlot,
                            onAddUnavailable = viewModel::addUnavailable,
                            onRemoveUnavailable = viewModel::removeUnavailable,
                        )
                    }

                    composable(Routes.PROFILE) { entry ->
                        val account = (state.session as? SessionState.SignedIn)?.account
                        if (account != null) {
                            ProfileScreen(
                                account = account,
                                settings = state.settings,
                                themeMode = state.themeMode,
                                onThemeModeChange = viewModel::setThemeMode,
                                onSaveServiceArea = viewModel::saveServiceArea,
                                onBlockEmail = viewModel::blockEmail,
                                onUnblockEmail = viewModel::unblockEmail,
                                onOpenNotifications = { navController.go(entry, Routes.NOTIFICATIONS) },
                                onSignOut = viewModel::signOut,
                            )
                        } else {
                            AppLoading(label = "Loading profile")
                        }
                    }

                    composable(Routes.NOTIFICATIONS) { entry ->
                        NotificationsScreen(
                            onBack = { navController.back(entry) },
                            onOpenTarget = { target ->
                                val id = target.removePrefix("booking:")
                                if (target.startsWith("booking:") && BOOKING_ID.matches(id)) navController.go(entry, Routes.booking(id))
                            },
                        )
                    }

                    composable(
                        route = Routes.BOOKING,
                        arguments = listOf(navArgument("bookingId") { type = NavType.StringType }),
                    ) { entry ->
                        val bookingId = entry.arguments?.getString("bookingId").orEmpty()
                        val booking = state.booking(bookingId)
                        BookingDetailScreen(
                            booking = booking,
                            loading = state.loading,
                            isCustomerBlocked = booking != null &&
                                CustomerAccessPolicy.isBlocked(booking.customerEmail, state.settings),
                            onStatusChange = { status, note, otp ->
                                viewModel.changeBookingStatus(bookingId, status, note, otp)
                            },
                            onBack = { navController.back(entry) },
                        )
                    }

                    composable(
                        route = Routes.ENQUIRY,
                        arguments = listOf(navArgument("enquiryId") { type = NavType.StringType }),
                    ) { entry ->
                        val enquiryId = entry.arguments?.getString("enquiryId").orEmpty()
                        EnquiryDetailScreen(
                            enquiry = state.enquiry(enquiryId),
                            loading = state.loading,
                            onBack = { navController.back(entry) },
                            onSendQuote = { navController.go(entry, Routes.quoteForm(enquiryId)) },
                            onWithdraw = { viewModel.withdrawQuote(enquiryId) },
                            onDecline = { viewModel.declineEnquiry(enquiryId) },
                            onOpenBooking = { navController.go(entry, Routes.booking(it)) },
                        )
                    }

                    composable(
                        route = Routes.QUOTE_FORM,
                        arguments = listOf(navArgument("enquiryId") { type = NavType.StringType }),
                    ) { entry ->
                        val enquiryId = entry.arguments?.getString("enquiryId").orEmpty()
                        QuoteFormScreen(
                            enquiry = state.enquiry(enquiryId),
                            loading = state.loading,
                            onSend = { draft -> viewModel.sendQuote(enquiryId, draft) },
                            onBack = { navController.back(entry) },
                        )
                    }

                    composable(
                        route = Routes.SERVICE,
                        arguments = listOf(navArgument("serviceId") { type = NavType.StringType }),
                    ) { entry ->
                        val serviceId = entry.arguments?.getString("serviceId").orEmpty()
                        val service = state.service(serviceId)
                        val toast = LocalSnackbar.current
                        ServiceDetailScreen(
                            service = service,
                            category = service?.let { state.category(it.categoryId) },
                            serviceRadiusKm = state.settings.serviceRadiusKm,
                            onBack = { navController.back(entry) },
                            onEdit = { navController.go(entry, Routes.serviceForm(serviceId = serviceId)) },
                            onDelete = {
                                scope.launch {
                                    if (viewModel.deleteService(serviceId)) {
                                        toast.show("Service deleted.")
                                        navController.back(entry)
                                    }
                                }
                            },
                            onActiveChange = { active -> scope.launch { viewModel.setServiceActive(serviceId, active) } },
                        )
                    }

                    composable(
                        route = Routes.SERVICE_FORM,
                        arguments = listOf(
                            navArgument("serviceId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("categoryId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) { entry ->
                        val serviceId = entry.arguments?.getString("serviceId")
                        ServiceFormScreen(
                            service = serviceId?.let(state::service),
                            categories = state.categories,
                            initialCategoryId = entry.arguments?.getString("categoryId"),
                            serviceRadiusKm = state.settings.serviceRadiusKm,
                            onSave = { draft -> viewModel.saveService(serviceId, draft) },
                            onBack = { navController.back(entry) },
                        )
                    }

                    composable(
                        route = Routes.CATEGORY_FORM,
                        arguments = listOf(
                            navArgument("categoryId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) { entry ->
                        val categoryId = entry.arguments?.getString("categoryId")
                        CategoryFormScreen(
                            category = categoryId?.let(state::category),
                            onSave = { draft -> viewModel.saveCategory(categoryId, draft) },
                            onBack = { navController.back(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PartnerNavigationBar(currentRoute: String?, navController: NavController) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        Tabs.forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.route,
                onClick = {
                    navController.navigate(tab.route) {
                        // The splash destination is popped after sign-in, so Bookings is the stack root.
                        popUpTo(Routes.BOOKINGS) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
