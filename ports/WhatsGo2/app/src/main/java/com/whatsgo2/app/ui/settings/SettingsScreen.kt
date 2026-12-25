package com.whatsgo2.app.ui.settings

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import com.whatsgo2.app.di.appViewModel

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.ui.settings.components.CategoryCard
import com.whatsgo2.app.ui.settings.components.ProfileCard
import com.whatsgo2.app.ui.theme.SettingsSectionLabel
import com.whatsgo2.app.ui.user.ProfileViewModel

/** Settings hub: profile hero, then a grouped list of categories. */
@Composable
fun SettingsScreen(
    onNavigateToCategory: (String) -> Unit,
    profileViewModel: ProfileViewModel = appViewModel()
) {
    val profile by profileViewModel.profile.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 120.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        ProfileCard(
            name = profile.name,
            about = profile.about,
            phone = profile.phone,
            avatarUri = profile.avatarUri,
            onEditClick = { SettingsRegistry.actionHandlers["edit_profile"]?.invoke() }
        )

        Spacer(Modifier.height(24.dp))
        SettingsSectionLabel(stringResource(R.string.ui_settings))

        val cats = SettingsRegistry.categories
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            cats.forEachIndexed { i, cat ->
                CategoryCard(
                    icon = cat.icon, title = stringResource(cat.title), subtitle = stringResource(cat.subtitle),
                    onClick = { onNavigateToCategory(cat.id) },
                    index = i, count = cats.size
                )
            }
        }

    }
}