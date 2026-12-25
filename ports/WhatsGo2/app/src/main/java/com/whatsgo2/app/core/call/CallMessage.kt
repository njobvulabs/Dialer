package com.whatsgo2.app.core.call

sealed interface CallMessage {
    data class Notice(val text: String) : CallMessage
}
