package com.whatsgo2.app.di

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import com.whatsgo2.app.WhatsGoBootstrap
import com.whatsgo2.app.data.ProfileRepository
import com.whatsgo2.app.ui.call.CallViewModel
import com.whatsgo2.app.ui.calls.CallsViewModel
import com.whatsgo2.app.ui.chat.ConversationViewModel
import com.whatsgo2.app.ui.group.GroupInfoViewModel
import com.whatsgo2.app.ui.home.ChatListViewModel
import com.whatsgo2.app.ui.home.ProfileInfoViewModel
import com.whatsgo2.app.ui.home.ProfilePhotoViewModel
import com.whatsgo2.app.ui.login.LoginViewModel
import com.whatsgo2.app.ui.settings.SettingsViewModel
import com.whatsgo2.app.ui.settings.SupportPromptViewModel
import com.whatsgo2.app.ui.theme.ThemeViewModel
import com.whatsgo2.app.ui.updates.UpdateViewModel
import com.whatsgo2.app.ui.updates.UpdatesViewModel
import com.whatsgo2.app.ui.user.ProfileViewModel

/** Builds every screen ViewModel from the [AppContainer]; no ViewModel looks dependencies up itself. */
object AppViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = checkNotNull(extras[APPLICATION_KEY]) as Application
        val c = WhatsGoBootstrap.container(app)
        val vm: ViewModel = when (modelClass) {
            ConversationViewModel::class.java -> ConversationViewModel(app, c.database, c.session(), c.settingsRepository, c.voicePlayer)
            ChatListViewModel::class.java -> ChatListViewModel(app, c.database, c.session(), c.settingsRepository)
            LoginViewModel::class.java -> LoginViewModel(app, c.session())
            ProfileViewModel::class.java -> ProfileViewModel(app, c.session(), ProfileRepository(c.database, c.session(), app))
            ProfileInfoViewModel::class.java -> ProfileInfoViewModel(app, c.session())
            ProfilePhotoViewModel::class.java -> ProfilePhotoViewModel(c.session())
            SettingsViewModel::class.java -> SettingsViewModel(c.settingsRepository, c::session)
            UpdatesViewModel::class.java -> UpdatesViewModel(c.session())
            SupportPromptViewModel::class.java -> SupportPromptViewModel(app)
            UpdateViewModel::class.java -> UpdateViewModel(app, c.settingsRepository)
            ThemeViewModel::class.java -> ThemeViewModel(c.themePreferences)
            CallViewModel::class.java -> CallViewModel()
            CallsViewModel::class.java -> CallsViewModel(app, c.session())
            GroupInfoViewModel::class.java -> GroupInfoViewModel(app, c.database, c.session())
            else -> throw IllegalArgumentException("Unknown ViewModel ${modelClass.name}")
        }
        return vm as T
    }
}

/** `viewModel()` backed by [AppViewModelFactory], scoped to the current nav entry or activity. */
@Composable
inline fun <reified T : ViewModel> appViewModel(key: String? = null): T =
    viewModel(key = key, factory = AppViewModelFactory)
