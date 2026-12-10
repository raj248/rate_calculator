package com.rate.calculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rate.calculator.ui.months.MonthsScreen
import com.rate.calculator.ui.months.MonthsViewModel
import com.rate.calculator.ui.theme.RateTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as RateApp).repository

        setContent {
            RateTheme {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = "months") {
                    composable("months") {
                        MonthsScreen(
                            vm = viewModel { MonthsViewModel(repo) },
                            onMonthClick = { /* month detail screen comes in step 4 */ },
                        )
                    }
                }
            }
        }
    }
}
