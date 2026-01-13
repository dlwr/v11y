package com.v11n

import androidx.compose.ui.window.ComposeUIViewController
import com.v11n.shared.App
import com.v11n.shared.core.di.initKoin

fun MainViewController() = ComposeUIViewController(
    configure = {
        initKoin()
    }
) {
    App()
}
