package com.rate.calculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rate.calculator.ui.day.DayEditScreen
import com.rate.calculator.ui.day.DayEditViewModel
import com.rate.calculator.ui.month.MonthDetailScreen
import com.rate.calculator.ui.month.MonthDetailViewModel
import com.rate.calculator.ui.months.MonthsScreen
import com.rate.calculator.ui.months.MonthsViewModel
import com.rate.calculator.data.GistClient
import com.rate.calculator.ui.settings.SettingsScreen
import com.rate.calculator.ui.settings.SettingsViewModel
import com.rate.calculator.ui.theme.RateTheme
import com.rate.calculator.ui.worktypes.WorkTypesScreen
import com.rate.calculator.ui.worktypes.WorkTypesViewModel
import java.time.LocalDate
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as RateApp
        val repo = app.repository

        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle()
            val dark = settings.themeMode.isDark(isSystemInDarkTheme())

            // Keep status/navigation bar icons readable when the app theme differs from the system theme
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF),
                        android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b),
                    ) { dark },
                )
                onDispose {}
            }

            RateTheme(settings) {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = Routes.MONTHS) {
                    composable(Routes.MONTHS) {
                        MonthsScreen(
                            vm = viewModel { MonthsViewModel(repo) },
                            onMonthClick = { nav.navigate(Routes.month(it)) },
                            onWorkTypes = { nav.navigate(Routes.WORK_TYPES) },
                            onSettings = { nav.navigate(Routes.SETTINGS) },
                            onAddEntry = { nav.navigate(Routes.day(LocalDate.now())) },
                        )
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            vm = viewModel { SettingsViewModel(repo, app.settings, GistClient()) },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable(Routes.WORK_TYPES) {
                        WorkTypesScreen(
                            vm = viewModel { WorkTypesViewModel(repo) },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable(
                        Routes.MONTH,
                        arguments = listOf(navArgument("ym") { type = NavType.StringType }),
                    ) { entry ->
                        val month = YearMonth.parse(requireNotNull(entry.arguments?.getString("ym")))
                        MonthDetailScreen(
                            vm = viewModel(key = month.toString()) { MonthDetailViewModel(repo, month) },
                            onBack = { nav.popBackStack() },
                            onAddEntry = { nav.navigate(Routes.day(it)) },
                            onDayClick = { nav.navigate(Routes.day(it)) },
                        )
                    }
                    composable(
                        Routes.DAY,
                        arguments = listOf(navArgument("date") { type = NavType.StringType }),
                    ) { entry ->
                        val date = LocalDate.parse(requireNotNull(entry.arguments?.getString("date")))
                        DayEditScreen(
                            vm = viewModel(key = "day-$date") { DayEditViewModel(repo, date) },
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}

object Routes {
    const val MONTHS = "months"
    const val MONTH = "month/{ym}"
    const val WORK_TYPES = "work-types"
    const val SETTINGS = "settings"
    const val DAY = "day/{date}"
    fun month(ym: YearMonth) = "month/$ym" // e.g. month/2026-10
    fun day(date: LocalDate) = "day/$date" // e.g. day/2026-10-01
}
