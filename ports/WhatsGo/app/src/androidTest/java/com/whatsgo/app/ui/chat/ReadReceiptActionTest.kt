package com.whatsgo.app.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadReceiptActionTest {
    @get:Rule val rule = createComposeRule()

    @Test fun sendsOnlyOnTapAndLocksWhileSending() {
        var visible by mutableStateOf(true)
        var sending by mutableStateOf(false)
        var taps = 0
        rule.setContent { ReadReceiptAction(visible, sending) { taps++; sending = true } }
        val button = rule.onNodeWithContentDescription("Send read receipt")
        rule.runOnIdle { assertEquals(0, taps) }
        button.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        button.assertIsNotEnabled().performClick()
        rule.runOnIdle { assertEquals(1, taps); visible = false }
        button.assertDoesNotExist()
    }
}
