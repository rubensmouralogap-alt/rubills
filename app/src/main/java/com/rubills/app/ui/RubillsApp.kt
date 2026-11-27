package com.rubills.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rubills.app.domain.Finance
import java.time.LocalDate

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Início", Icons.Filled.Home),
    Tab("history", "Extrato", Icons.AutoMirrored.Filled.List),
    Tab("goals", "Metas", Icons.Filled.Star),
    Tab("cards", "Cartões", Icons.Filled.ShoppingCart),
    Tab("more", "Mais", Icons.Filled.Menu),
)

/** Navega para uma aba principal sem empilhar telas. */
fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo("home") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun RubillsApp(vm: AppViewModel) {
    val data by vm.data.collectAsState()
    val d = data
    if (d == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (!d.settings.onboarded) {
        OnboardingScreen(vm)
        return
    }
    val today = LocalDate.now()
    val f = remember(d, today) { Finance(d, today) }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route?.substringBefore("?")
    val showBar = tabs.any { it.route == current }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = current == t.route,
                            onClick = { nav.goTab(t.route) },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        val mod = Modifier.padding(padding).imePadding().let { if (showBar) it else it.navigationBarsPadding() }
        NavHost(nav, startDestination = "home", modifier = mod) {
            composable("home") { HomeScreen(vm, f, nav) }
            composable(
                "history?filter={filter}",
                arguments = listOf(navArgument("filter") { type = NavType.StringType; defaultValue = "all" }),
            ) { HistoryScreen(vm, f, nav, it.arguments?.getString("filter") ?: "all") }
            composable("goals") { GoalsScreen(f, nav) }
            composable("cards") { CardsScreen(f, nav) }
            composable("more") { MoreScreen(nav) }
            composable("entry") { EntryScreen(vm, f, nav) }
            composable("goal/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                GoalDetailScreen(vm, f, nav, it.arguments?.getLong("id") ?: 0)
            }
            composable("goalEdit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                GoalEditScreen(vm, f, nav, it.arguments?.getLong("id") ?: 0)
            }
            composable("card/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                CardDetailScreen(f, nav, it.arguments?.getLong("id") ?: 0)
            }
            composable("cardEdit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                CardEditScreen(vm, f, nav, it.arguments?.getLong("id") ?: 0)
            }
            composable(
                "invoice/{id}?confirm={confirm}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("confirm") { type = NavType.BoolType; defaultValue = false },
                ),
            ) {
                InvoiceScreen(vm, f, nav, it.arguments?.getLong("id") ?: 0, it.arguments?.getBoolean("confirm") ?: false)
            }
            composable("plan") { PlanScreen(vm, f, nav) }
            composable("fixed") { FixedScreen(vm, f, nav) }
            composable("categories") { CategoriesScreen(vm, f, nav) }
            composable("check") { CheckBalanceScreen(vm, f, nav) }
            composable("settings") { SettingsScreen(vm, f, nav) }
            composable("backup") { BackupScreen(vm, nav) }
        }
    }
}
