package com.whatsgo2.app.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow

object ChatOpenRequests {
    val chat = MutableStateFlow<String?>(null)
}
