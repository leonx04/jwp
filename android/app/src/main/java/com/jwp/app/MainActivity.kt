package com.jwp.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.di.LocalAppContainer
import com.jwp.app.feature.onboarding.OnboardingGateViewModel
import com.jwp.app.feature.onboarding.OnboardingScreen
import com.jwp.app.feature.security.lock.LockRepository
import com.jwp.app.feature.security.lock.LockScreen
import com.jwp.app.feature.security.lock.LockViewModel
import com.jwp.app.feature.settings.preferences.PreferencesRepository
import com.jwp.app.feature.settings.preferences.PreferencesViewModel
import com.jwp.app.feature.shell.AppShell
import com.jwp.app.ui.components.formatters.ProvideFormatters
import com.jwp.app.ui.splash.intro.SplashGate
import com.jwp.app.ui.splash.intro.SplashIntro
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.palette.parseHexColor

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        (application as JwpApplication).container.launchRequests.accept(intent, packageName)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as JwpApplication).container
        // Dựng lại từ trạng thái đã lưu: intent này đã được xử lý ở lần trước
        if (savedInstanceState == null) container.launchRequests.accept(intent, packageName)

        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                val preferencesViewModel = appViewModel { PreferencesViewModel(PreferencesRepository(it.gateway)) }
                val preferences by preferencesViewModel.state.collectAsStateWithLifecycle()

                val lockViewModel = appViewModel { LockViewModel(LockRepository(it.gateway)) }
                val lock by lockViewModel.state.collectAsStateWithLifecycle()
                val onboardingGate = appViewModel { OnboardingGateViewModel(it.gateway) }
                val gate by onboardingGate.state.collectAsStateWithLifecycle()
                LifecycleEventEffect(Lifecycle.Event.ON_STOP) { lockViewModel.onBackground() }
                LifecycleEventEffect(Lifecycle.Event.ON_START) { lockViewModel.onForeground() }
                // Bật khoá thì ẩn ảnh chụp ở màn hình đa nhiệm
                LaunchedEffect(lock.enabled) { setRecentsScreenshotEnabled(!lock.enabled) }

                JwpTheme(mode = preferences.theme, accent = parseHexColor(preferences.accent)) {
                    Box(Modifier.fillMaxSize()) {
                        var splashDone by remember { mutableStateOf(SplashGate.played) }
                        if (preferences.loaded && lock.loaded && gate.loaded) {
                            ProvideFormatters(
                                hideBalance = preferences.hideBalance,
                                currencySymbol = preferences.currency.symbol,
                            ) {
                                // Đang khoá thì không dựng nội dung: không lộ dữ liệu cả với trình đọc màn hình
                                when {
                                lock.locked -> LockScreen(lock, lockViewModel)
                                gate.needed -> OnboardingScreen(onFinish = onboardingGate::finish)
                                else -> AppShell(preferencesViewModel)
                            }
                            }
                        } else {
                            // Chờ đọc chủ đề (vài mili-giây) để không nháy sai màu lúc mở app
                            Box(Modifier.fillMaxSize().background(JwpTheme.colors.background))
                        }
                        // Phủ lên cả app (kể cả màn khoá) để logo không phải chạy hai lần
                        if (!splashDone && preferences.loaded && lock.loaded) {
                            SplashIntro(onFinished = { SplashGate.played = true; splashDone = true })
                        }
                    }
                }
            }
        }
    }
}
