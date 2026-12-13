package com.samartha.synai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import com.samartha.synai.ads.Ads
import com.samartha.synai.ads.ConsentGate
import com.samartha.synai.ui.*

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private lateinit var consent: ConsentGate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consent = ConsentGate(this)
        consent.gather { Ads.init(this) }
        vm.onReplyDone = { Ads.onReplyFinished(this) }
        setContent { SynAITheme { Root(vm, consent) } }
    }

    override fun onDestroy() {
        vm.onReplyDone = null
        super.onDestroy()
    }
}

@Composable
private fun Root(vm: AppViewModel, consent: ConsentGate) {
    BackHandler(enabled = vm.screen != Screen.Chat && vm.screen != Screen.Onboarding) { vm.back() }
    when (vm.screen) {
        Screen.Onboarding -> OnboardingScreen(onDone = vm::finishOnboarding)
        Screen.Chat -> ChatScreen(vm)
        Screen.Settings -> SettingsScreen(vm, consent)
        Screen.Connections -> ConnectionsScreen(vm)
        Screen.OnDevice -> OnDeviceScreen(vm)
    }
}
