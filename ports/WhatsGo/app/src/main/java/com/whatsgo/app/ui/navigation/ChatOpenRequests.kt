package com.whatsgo.app.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow

object ChatOpenRequests {
    val chat = MutableStateFlow<String?>(null)
}
