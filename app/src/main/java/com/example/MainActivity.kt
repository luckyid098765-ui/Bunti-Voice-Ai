package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SttScreen
import com.example.ui.screens.TtsScreen
import com.example.ui.theme.BuntyAiVoiceTheme
import com.example.viewmodel.SttViewModel
import com.example.viewmodel.TtsViewModel

object Routes {
    const val HOME = "home"
    const val TTS = "tts"
    const val STT = "stt"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            BuntyAiVoiceTheme {
                BuntyAiVoiceApp()
            }
        }
    }
}

@Composable
private fun BuntyAiVoiceApp() {
    val navController = rememberNavController()
    val ttsViewModel: TtsViewModel = viewModel()
    val sttViewModel: SttViewModel = viewModel()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
        exitTransition = { slideOutHorizontally { -it / 6 } + fadeOut() },
        popEnterTransition = { slideInHorizontally { -it / 6 } + fadeIn() },
        popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenTts = { navController.navigate(Routes.TTS) },
                onOpenStt = { navController.navigate(Routes.STT) },
            )
        }
        composable(Routes.TTS) {
            TtsScreen(
                viewModel = ttsViewModel,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.STT) {
            SttScreen(
                viewModel = sttViewModel,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
