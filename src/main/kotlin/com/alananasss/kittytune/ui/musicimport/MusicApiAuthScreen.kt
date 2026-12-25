@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.musicimport

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.data.musicimport.MusicImportCoordinator
import com.alananasss.kittytune.ui.setup.Accent
import com.alananasss.kittytune.ui.setup.ScrollingPage
import com.alananasss.kittytune.ui.setup.arrive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The wait while a service is being connected in the browser: the two of them reach for each other, and the page can be
 * opened again if it was closed.
 */
@Composable
fun MusicApiAuthScreen(
    platform: MusicApi,
    onAuthSuccess: (provider: String) -> Unit,
    onBackClick: (() -> Unit)? = null,
    viewModel: MusicApiAuthViewModel = viewModel { MusicApiAuthViewModel(AppInstance.application) }
) {
    val scope = rememberCoroutineScope()
    val pendingAuth by MusicImportCoordinator.pendingAuth.collectAsState()
    var handledProvider by remember { mutableStateOf<String?>(null) }

    fun launchBrowser() {
        scope.launch {
            withContext(Dispatchers.IO) {
                MusicApiAuthLauncher.launch(platform)
            }
        }
    }

    LaunchedEffect(platform) {
        launchBrowser()
    }

    LaunchedEffect(pendingAuth) {
        val auth = pendingAuth
        if (auth != null) {
            val provider = auth.integration?.type
            if (provider != null && provider != handledProvider) {
                handledProvider = provider
                viewModel.persistAuth(auth)
                onAuthSuccess(provider)
            }
        }
    }

    SignInStage(platform, onBackClick) { launchBrowser() }
}

@Composable
internal fun SignInStage(platform: MusicApi, onBack: (() -> Unit)?, onReopen: () -> Unit) {
    val name = str(platform.labelRes())
    ImportPage(1, 3, Accent.TERTIARY, name, null, onBack, mark = { ServiceBadge(platform, 60.dp) }) {
        ScrollingPage(centered = true, spacing = 8.dp) {
            JourneyScene(platform, false, Modifier.fillMaxWidth().height(260.dp).arrive(0))
            Text(
                str("music_import_auth_connecting", name), Modifier.fillMaxWidth().arrive(1), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
            )
            Row(Modifier.fillMaxWidth().arrive(2), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(32.dp))
                Text(str("music_import_auth_waiting_browser"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
            }
            Box(Modifier.fillMaxWidth().padding(top = 20.dp).arrive(3), Alignment.Center) { ImportButton(str("music_import_auth_reopen_browser"), onReopen) }
        }
    }
}
