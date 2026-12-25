package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.ui.common.ToastNoticeHost
import com.alananasss.kittytune.ui.musicimport.MusicApiAuthScreen
import com.alananasss.kittytune.ui.musicimport.MusicImportScreen
import com.alananasss.kittytune.ui.musicimport.MusicImportSelectionScreen
import com.alananasss.kittytune.ui.musicimport.MusicImportTransferScreen

/** Where someone is in moving their music over. [provider] is the service it comes from, once chosen. */
private data class ImportPlace(val at: At, val provider: String = "") {
    enum class At { SERVICES, SIGN_IN, SELECTION, TRANSFER }
}

/**
 * The app's own transfer, screen after screen, over the setup: it needs nothing of the main window but its navigation,
 * which is four places and is kept here.
 */
@Composable
internal fun SetupImport(onClose: () -> Unit, onImported: () -> Unit) {
    var place by remember { mutableStateOf(ImportPlace(ImportPlace.At.SERVICES)) }
    val toServices = { place = ImportPlace(ImportPlace.At.SERVICES) }
    BackHandler(enabled = place.at != ImportPlace.At.TRANSFER) { if (place.at == ImportPlace.At.SERVICES) onClose() else toServices() }
    Surface(Modifier.fillMaxSize().testTag("setupImport"), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
            AnimatedContent(place, Modifier.fillMaxSize(), transitionSpec = { swapInPlace() }, label = "setupImport") { shown ->
                OwnViewModels {
                    when (shown.at) {
                        ImportPlace.At.SERVICES -> MusicImportScreen(
                            onBackClick = onClose,
                            onPlatformSelected = { place = ImportPlace(ImportPlace.At.SELECTION, it) },
                            onAuthRequested = { place = ImportPlace(ImportPlace.At.SIGN_IN, it) },
                            onLoginClick = onClose,
                            onOpenPlaylist = { onImported(); onClose() },
                        )
                        ImportPlace.At.SIGN_IN -> MusicApi.fromProviderName(shown.provider)?.let { platform ->
                            MusicApiAuthScreen(platform, onAuthSuccess = { place = ImportPlace(ImportPlace.At.SELECTION, it) }, onBackClick = toServices)
                        }
                        ImportPlace.At.SELECTION -> MusicImportSelectionScreen(shown.provider, onBackClick = toServices, onStartTransfer = { place = ImportPlace(ImportPlace.At.TRANSFER, shown.provider) })
                        ImportPlace.At.TRANSFER -> MusicImportTransferScreen(onBackClick = toServices, onDone = { DownloadManager.notifyLibraryUpdated(); onImported(); toServices() })
                    }
                }
            }
            ToastNoticeHost()
        }
    }
}

/** Gives [content] view models of its own, which end with it, as a page of the main window would have. */
@Composable
private fun OwnViewModels(content: @Composable () -> Unit) {
    val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
