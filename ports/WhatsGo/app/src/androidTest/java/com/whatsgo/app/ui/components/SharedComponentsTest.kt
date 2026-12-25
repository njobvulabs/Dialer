package com.whatsgo.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.whatsgo.app.ui.home.ChatItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedComponentsTest {
    @get:Rule val rule = createComposeRule()

    private val chats = listOf(
        ChatItem(id = "1@s.whatsapp.net", name = "Alice", lastMessage = ""),
        ChatItem(id = "2@s.whatsapp.net", name = "Bob", lastMessage = ""),
        ChatItem(id = "3@s.whatsapp.net", name = "Carol", lastMessage = ""),
        ChatItem(id = "news@newsletter", name = "News", lastMessage = "", isChannel = true)
    )

    @Test fun chatPickerFiltersSearchesAndCapsSelection() {
        var picked = emptyList<ChatItem>()
        rule.setContent {
            Column {
                ChatPicker(
                    chats = chats, eligible = { !it.isChannel }, searchHint = "Search",
                    emptyText = "Nobody", listMaxHeight = 400.dp, maxSelection = 2
                ) { picked = it; Text("picked ${it.size}") }
            }
        }
        rule.onAllNodesWithText("News").assertCountEquals(0)        // ineligible rows are hidden
        rule.onNodeWithText("Alice").performClick()
        rule.onNodeWithText("Bob").performClick()
        rule.onNodeWithText("Carol").performClick()                 // over the cap: ignored
        rule.onNodeWithText("picked 2").assertExists()
        assertEquals(listOf("Alice", "Bob"), picked.map { it.name })
        rule.onNodeWithText("Search").performTextInput("car")
        rule.onAllNodesWithText("Alice").assertCountEquals(0)
        rule.onNodeWithText("Carol").assertExists()
    }

    @Test fun selectionBarExposesLabelledActions() {
        var deleted = false
        rule.setContent {
            SelectionBar(
                count = 3, onClose = {},
                actions = listOf(
                    SelectionAction(Icons.Filled.PushPin, "Pin", {}),
                    SelectionAction(Icons.Filled.Delete, "Delete", { deleted = true }, destructive = true)
                )
            )
        }
        rule.onNodeWithText("3").assertExists()
        rule.onNodeWithContentDescription("Pin").assertExists()
        rule.onNodeWithContentDescription("Delete").performClick()
        assertTrue(deleted)
    }

    @Test fun confirmDialogCallsConfirm() {
        var confirmed = false
        rule.setContent {
            ConfirmDialog(title = "Delete chat?", confirmLabel = "Delete", onConfirm = { confirmed = true }, onDismiss = {})
        }
        rule.onNodeWithText("Delete chat?").assertExists()
        rule.onNodeWithText("Delete").performClick()
        assertTrue(confirmed)
    }
}
