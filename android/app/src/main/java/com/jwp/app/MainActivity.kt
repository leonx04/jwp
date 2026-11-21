package com.jwp.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.di.LocalAppContainer
import com.jwp.app.feature.settings.preferences.PreferencesRepository
import com.jwp.app.feature.settings.preferences.PreferencesViewModel
import com.jwp.app.feature.shell.AppShell
import com.jwp.app.ui.components.formatters.ProvideFormatters
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.palette.parseHexColor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as JwpApplication).container

        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                val preferencesViewModel = appViewModel { PreferencesViewModel(PreferencesRepository(it.gateway)) }
                val preferences by preferencesViewModel.state.collectAsStateWithLifecycle()

                JwpTheme(mode = preferences.theme, accent = parseHexColor(preferences.accent)) {
                    if (preferences.loaded) {
                        ProvideFormatters(
                            hideBalance = preferences.hideBalance,
                            currencySymbol = preferences.currency.symbol,
                        ) {
                            AppShell(preferencesViewModel)
                        }
                    } else {
                        // Chờ đọc chủ đề (vài mili-giây) để không nháy sai màu lúc mở app
                        Box(Modifier.fillMaxSize().background(JwpTheme.colors.background))
                    }
                }
            }
        }
    }
}
