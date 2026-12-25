package com.whatsgo2.app.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R

/** The phone number form, replaced by the code once WhatsApp has sent one. */
@Composable
internal fun PairingPanel(
    code: String?,
    countryCode: String,
    onCountryCode: (String) -> Unit,
    phone: String,
    onPhone: (String) -> Unit,
    enabled: Boolean,
    error: String?
) {
    if (code != null) CodeCard(code)
    else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.link_phone_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CountryCodePicker(selected = countryCode, onSelected = onCountryCode, modifier = Modifier.width(100.dp))
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = { input -> onPhone(input.filter { it.isDigit() }.take(15)) },
                placeholder = { Text(stringResource(R.string.ui_phone_number)) },
                singleLine = true,
                enabled = enabled,
                isError = error != null,
                textStyle = MaterialTheme.typography.titleLarge,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).heightIn(min = 64.dp)
            )
        }
        if (error != null) Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ErrorOutline, null)
                Text(error, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The code on one line, as WhatsApp shows it: four tiles, a dash, four tiles. */
@Composable
private fun CodeCard(code: String) {
    val cs = MaterialTheme.colorScheme
    val characters = code.filter { it.isLetterOrDigit() }
    val spoken = characters.toList().joinToString(" ")
    Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.link_your_code),
                style = MaterialTheme.typography.titleMedium,
                color = cs.onPrimaryContainer
            )
            Spacer(Modifier.height(16.dp))
            // a code reads left to right in every language
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val half = (characters.length + 1) / 2
                    CodeGroup(characters.take(half))
                    Box(
                        Modifier.padding(horizontal = 4.dp).size(width = 10.dp, height = 3.dp)
                            .background(cs.onPrimaryContainer, CircleShape)
                    )
                    CodeGroup(characters.drop(half))
                }
            }
        }
    }
}

/** Tiles that sit together: big outer corners, small corners where they meet. */
@Composable
private fun RowScope.CodeGroup(characters: String) {
    val cs = MaterialTheme.colorScheme
    characters.forEachIndexed { index, character ->
        val start = if (index == 0) 16.dp else 4.dp
        val end = if (index == characters.lastIndex) 16.dp else 4.dp
        Surface(
            shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
            color = cs.surface,
            modifier = Modifier.weight(1f).heightIn(min = 56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                // shrinks to stay on one line in a floating window or with large text
                Text(
                    character.toString(),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 28.sp),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified
                    ),
                    color = cs.onSurface
                )
            }
        }
    }
}
