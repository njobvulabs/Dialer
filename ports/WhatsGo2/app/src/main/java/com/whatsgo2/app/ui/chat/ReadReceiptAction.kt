package com.whatsgo2.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault

/** The chat top bar's button for read receipts held back while the setting was off. */
@Composable
internal fun ReadReceiptAction(visible: Boolean, sending: Boolean, onSend: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandHorizontally(spatialDefault()) + fadeIn(effectsDefault()),
        exit = shrinkHorizontally(spatialDefault()) + fadeOut(effectsFast())
    ) {
        val label = stringResource(R.string.ui_send_read_receipt)
        val busy = stringResource(R.string.ui_sending_read_receipt)
        FilledTonalIconButton(
            onClick = onSend,
            enabled = !sending,
            modifier = Modifier.size(48.dp).semantics {
                contentDescription = label
                if (sending) stateDescription = busy
            }
        ) {
            if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.DoneAll, contentDescription = null)
        }
    }
}
