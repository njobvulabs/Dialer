package com.whatsgo.app.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.height
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.whatsgo.app.ui.chat.models.ChatProfile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadReceiptTopBarTest {
    @get:Rule val rule = createComposeRule()

    @Test fun narrowBarWithLargeTextKeepsItsHeightTitleAndMenu() {
        var pending by mutableStateOf(false)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Box(Modifier.width(320.dp).testTag("bar")) {
                    ConversationTopBar(
                        profile = ChatProfile("Weekend hiking group", "W", "Asha, Ben, Chen", false),
                        chatJid = "test@g.us", isGroup = true, onBack = {}, onProfileClick = {},
                        receiptsPending = pending
                    )
                }
            }
        }
        val before = rule.onNodeWithTag("bar").getBoundsInRoot().height
        rule.runOnIdle { pending = true }
        rule.onNodeWithContentDescription("Send read receipt").assertIsDisplayed()
        rule.onNodeWithContentDescription("More options").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        rule.onNodeWithText("Weekend hiking group", useUnmergedTree = true).assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        assertEquals(before, rule.onNodeWithTag("bar").getBoundsInRoot().height)
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        File(dir, "receipt_bar.png").outputStream().use {
            rule.onNodeWithTag("bar").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
