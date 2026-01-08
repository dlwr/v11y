package com.voithenticity

import androidx.compose.ui.window.ComposeUIViewController
import com.voithenticity.shared.App
import com.voithenticity.shared.core.di.initKoin

fun MainViewController() = ComposeUIViewController(
    configure = {
        initKoin()
    }
) {
    App()
}
