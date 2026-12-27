package com.quikoseva.quikosevapartner.ui

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.quikoseva.quikosevapartner.PartnerViewModel
import com.quikoseva.quikosevapartner.ui.screens.BookingDetailScreen
import com.quikoseva.quikosevapartner.ui.screens.PartnerInboxScreen
import com.quikoseva.quikosevapartner.ui.screens.PartnerProfileScreen
import com.quikoseva.quikosevapartner.ui.screens.WelcomeScreen
import com.quikoseva.quikosevapartner.ui.theme.QuikoSevaPartnerTheme

private const val WELCOME_ROUTE = "welcome"
private const val INBOX_ROUTE = "inbox"
private const val PROFILE_ROUTE = "profile"
private const val BOOKING_ROUTE = "booking/{bookingId}"

@Composable
fun PartnerApp(viewModel: PartnerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    QuikoSevaPartnerTheme(themeMode = state.themeMode) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (currentRoute == INBOX_ROUTE || currentRoute == PROFILE_ROUTE) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = currentRoute == INBOX_ROUTE,
                            onClick = {
                                navController.navigate(INBOX_ROUTE) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Outlined.Home, contentDescription = null) },
                            label = { Text("Visits") },
                        )
                        NavigationBarItem(
                            selected = currentRoute == PROFILE_ROUTE,
                            onClick = {
                                navController.navigate(PROFILE_ROUTE) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Outlined.PersonOutline, contentDescription = null) },
                            label = { Text("Profile") },
                        )
                    }
                }
            },
        ) { contentPadding ->
            NavHost(
                navController = navController,
                startDestination = WELCOME_ROUTE,
                modifier = Modifier.padding(contentPadding),
            ) {
                composable(WELCOME_ROUTE) {
                    WelcomeScreen(
                        onOpenDemo = {
                            viewModel.openDemoWorkspace()
                            navController.navigate(INBOX_ROUTE) {
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(INBOX_ROUTE) {
                    PartnerInboxScreen(
                        bookings = state.bookings,
                        onOpenBooking = { id -> navController.navigate("booking/${Uri.encode(id)}") },
                    )
                }
                composable(PROFILE_ROUTE) {
                    PartnerProfileScreen(
                        themeMode = state.themeMode,
                        onThemeModeChange = viewModel::setThemeMode,
                        onSignOut = {
                            viewModel.signOutOfDemo()
                            navController.navigate(WELCOME_ROUTE) {
                                popUpTo(WELCOME_ROUTE) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = BOOKING_ROUTE,
                    arguments = listOf(navArgument("bookingId") { type = NavType.StringType }),
                ) { entry ->
                    val bookingId = entry.arguments?.getString("bookingId").orEmpty()
                    BookingDetailScreen(
                        booking = state.bookings.firstOrNull { it.id == bookingId },
                        onStatusChange = { status -> viewModel.changeBookingStatus(bookingId, status) },
                        onBack = navController::popBackStack,
                    )
                }
            }
        }
    }
}
