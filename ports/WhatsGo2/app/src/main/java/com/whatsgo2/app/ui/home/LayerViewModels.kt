package com.whatsgo2.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

internal class LayerStores : ViewModel() {
    private val stores = HashMap<String, ViewModelStore>()

    fun store(key: String): ViewModelStore = stores.getOrPut(key) { ViewModelStore() }

    fun clear(key: String) {
        stores.remove(key)?.clear()
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}

/**
 * Gives a layer its own ViewModels, as a navigation page would have: they survive rotation and a
 * page opened above, and are cleared once the layer has closed, which cancels their pending work.
 */
@Composable
internal fun LayerViewModels(key: String, isStillOpen: () -> Boolean, content: @Composable () -> Unit) {
    val stores = viewModel { LayerStores() }
    val parent = checkNotNull(LocalViewModelStoreOwner.current) as HasDefaultViewModelProviderFactory
    val owner = remember(stores, key, parent) {
        object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory by parent {
            override val viewModelStore: ViewModelStore get() = stores.store(key)
        }
    }
    DisposableEffect(stores, key) {
        onDispose { if (!isStillOpen()) stores.clear(key) }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
