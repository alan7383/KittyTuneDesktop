package com.alananasss.kittytune.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.openUrl
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.translation.AiModelInfo
import com.alananasss.kittytune.data.translation.AiProtocol
import com.alananasss.kittytune.data.translation.Formality
import com.alananasss.kittytune.data.translation.ProviderGroup
import com.alananasss.kittytune.data.translation.TranslationConfig
import com.alananasss.kittytune.data.translation.TranslationFailure
import com.alananasss.kittytune.data.translation.TranslationLanguages
import com.alananasss.kittytune.data.translation.TranslationOutcome
import com.alananasss.kittytune.data.translation.TranslationProvider
import com.alananasss.kittytune.data.translation.TranslationSettings
import com.alananasss.kittytune.data.translation.TranslationStyle
import com.alananasss.kittytune.data.translation.TranslationTrigger
import com.alananasss.kittytune.data.translation.Translator
import com.alananasss.kittytune.data.translation.TranslationException
import com.alananasss.kittytune.ui.common.LocalIsInPanel
import com.alananasss.kittytune.ui.common.PanelDialog
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

internal enum class TranslationDialog { PROVIDER, ADD, KEY, SIGN_IN, ENDPOINT, MODEL, LANGUAGE, FORMALITY, PROMPT }

/**
 * Settings › Player and lyrics › Translation: who translates lyrics and comments, and how. One page for all of it.
 *
 * Inside a panel ([LocalIsInPanel]) what it opens takes its place, and [header] is only over the page itself.
 */
@Composable
fun TranslationSettingsPage(playerViewModel: PlayerViewModel, horizontalPadding: Dp = 16.dp, header: @Composable () -> Unit = {}) {
    val config by TranslationSettings.config.collectAsState()
    val provider = config.provider
    var dialog by remember { mutableStateOf<TranslationDialog?>(null) }
    // The service the open dialog is about, when it is one of the list and not the only one.
    var editedId by remember { mutableStateOf<String?>(null) }
    val steps by TranslationSettings.steps.collectAsState()
    val edited = remember(config, steps, editedId) { editedId?.let { TranslationSettings.configOf(TranslationProvider.find(it)) } ?: config }
    val services = config.services.map { it.provider }
    fun open(which: TranslationDialog, about: TranslationProvider? = null) {
        editedId = about?.id
        dialog = which
    }
    var testing by remember(config) { mutableStateOf(false) }
    var tested by remember(config) { mutableStateOf<TranslationOutcome?>(null) }
    val scope = rememberCoroutineScope()

    val showDialog: @Composable (TranslationDialog?) -> Unit = { shown -> when (shown) {
        TranslationDialog.PROVIDER -> TranslationProviderDialog(str("translation_provider"), TranslationProvider.all, config.providerId, { dialog = null }) {
            TranslationSettings.selectProvider(it)
            dialog = null
        }
        TranslationDialog.ADD -> TranslationProviderDialog(
            str("translation_smart_add"), TranslationProvider.all.filter { provider -> steps.none { it.provider == provider } }, null, { dialog = null },
        ) { added ->
            TranslationSettings.addStep(added)
            // Straight on to what it still needs, or it would sit in the list and never be asked.
            when {
                TranslationSettings.configOf(added).isReady -> dialog = null
                added.editableEndpoint -> open(TranslationDialog.ENDPOINT, added)
                added.supportsSignIn -> open(TranslationDialog.SIGN_IN, added)
                else -> open(TranslationDialog.KEY, added)
            }
        }
        TranslationDialog.KEY -> ApiKeyDialog(edited) { dialog = null }
        TranslationDialog.SIGN_IN -> OpenRouterDialog { dialog = null }
        TranslationDialog.ENDPOINT -> EndpointDialog(edited) { dialog = null }
        TranslationDialog.MODEL -> ModelDialog(edited) { dialog = null }
        TranslationDialog.LANGUAGE -> TranslationLanguagePicker(playerViewModel) { dialog = null }
        TranslationDialog.FORMALITY -> FormalityDialog(config) { dialog = null }
        TranslationDialog.PROMPT -> PromptDialog(config) { dialog = null }
        null -> Unit
    } }
    val page: @Composable () -> Unit = {
        header()
        TranslationAutomaticSection(config.isAutomatic, steps, playerViewModel.lyricsTranslationLang, horizontalPadding, ::open)

        if (!config.isAutomatic) SettingsGroup(
            horizontalPadding = horizontalPadding,
            items = buildList {
                add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_provider"),
                        subtitle = "${provider.label} · ${providerNote(provider)}",
                        icon = Icons.Rounded.Translate,
                        onClick = { open(TranslationDialog.PROVIDER) },
                        highlightKey = "translation_provider",
                    )
                }
                if (provider.supportsSignIn) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_signin"),
                        subtitle = str("translation_signin_sub"),
                        icon = Icons.Rounded.Login,
                        onClick = { open(TranslationDialog.SIGN_IN) },
                    )
                }
                if (provider.takesKey) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_key"),
                        subtitle = when {
                            config.apiKey.isNotBlank() -> str("translation_key_saved", config.apiKey.takeLast(4))
                            provider.canTranslate("", config.model) -> str("translation_key_optional")
                            else -> str("translation_key_missing")
                        },
                        icon = Icons.Rounded.Key,
                        onClick = { open(TranslationDialog.KEY) },
                        titleColor = if (config.isReady || provider.editableEndpoint) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    )
                }
                if (provider.editableEndpoint) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_endpoint"),
                        subtitle = config.endpoint.ifBlank { str("translation_endpoint_missing") },
                        icon = Icons.Rounded.Dns,
                        onClick = { open(TranslationDialog.ENDPOINT) },
                        titleColor = if (config.endpoint.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    )
                }
                if (provider.isAi) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_model"),
                        subtitle = config.effectiveModel.ifBlank { str("translation_endpoint_missing") }.let { id ->
                            provider.curatedModel(id)?.info?.name ?: id
                        },
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = { open(TranslationDialog.MODEL) },
                    )
                }
                add { shape ->
                    val result = tested
                    SettingsItem(
                        shape = shape,
                        title = str("translation_test"),
                        subtitle = when {
                            testing -> str("translation_test_running")
                            result == null -> str("translation_test_sub")
                            result.failure != null -> str(result.failure.messageKey, provider.label)
                            else -> str("translation_test_ok", result.lines.values.firstOrNull().orEmpty())
                        },
                        icon = Icons.Rounded.NetworkCheck,
                        onClick = {
                            if (!testing) {
                                testing = true
                                scope.launch {
                                    tested = Translator.test(playerViewModel.lyricsTranslationLang)
                                    testing = false
                                }
                            }
                        },
                        highlightKey = "translation_test",
                    )
                }
            },
        )

        SettingsGroup(
            horizontalPadding = horizontalPadding,
            title = str("translation_group_options"),
            items = buildList {
                add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_language"),
                        subtitle = TranslationLanguages.nameOf(playerViewModel.lyricsTranslationLang),
                        icon = Icons.Rounded.Language,
                        onClick = { open(TranslationDialog.LANGUAGE) },
                        highlightKey = "translation_language",
                    )
                }
                add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_auto"),
                        subtitle = str("translation_auto_sub"),
                        icon = Icons.Rounded.Bolt,
                        hasSwitch = true,
                        switchState = config.trigger == TranslationTrigger.AUTOMATIC,
                        onSwitchChange = { TranslationSettings.setTrigger(if (it) TranslationTrigger.AUTOMATIC else TranslationTrigger.MANUAL) },
                        highlightKey = "translation_auto",
                    )
                }
                add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_prefer_source"),
                        subtitle = str("translation_prefer_source_sub"),
                        icon = Icons.Rounded.Lyrics,
                        hasSwitch = true,
                        switchState = config.preferSource,
                        onSwitchChange = { TranslationSettings.setPreferSource(it) },
                        highlightKey = "translation_prefer_source",
                    )
                }
                if (services.any { it.id == TranslationProvider.DEEPL || it.id == TranslationProvider.DEEPL_FREE }) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_formality"),
                        subtitle = formalityLabel(config.formality),
                        icon = Icons.Rounded.Tune,
                        onClick = { open(TranslationDialog.FORMALITY) },
                    )
                }
                if (services.any { it.isAi }) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_pronunciation"),
                        subtitle = str("translation_pronunciation_sub"),
                        icon = Icons.Rounded.RecordVoiceOver,
                        hasSwitch = true,
                        switchState = config.style == TranslationStyle.PRONUNCIATION,
                        onSwitchChange = { TranslationSettings.setStyle(if (it) TranslationStyle.PRONUNCIATION else TranslationStyle.MEANING) },
                    )
                }
                if (services.any { it.isAi }) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("translation_prompt"),
                        subtitle = str(if (config.prompt.isBlank()) "translation_prompt_default" else "translation_prompt_custom"),
                        icon = Icons.Rounded.EditNote,
                        onClick = { open(TranslationDialog.PROMPT) },
                    )
                }
            },
        )
    }
    if (LocalIsInPanel.current) {
        AnimatedContent(dialog, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "translationPage") { shown ->
            Column { if (shown != null) showDialog(shown) else page() }
        }
    } else {
        showDialog(dialog)
        page()
    }
}

/** Who translates, for the rows that lead here. */
@Composable
fun translationServiceLabel(config: TranslationConfig): String =
    if (config.isAutomatic) "${str("translation_smart_short")} · ${config.provider.label}" else config.provider.label

/** What a service asks of the user, in a few words. */
@Composable
internal fun providerNote(provider: TranslationProvider): String = str(
    when {
        provider.id == TranslationProvider.GOOGLE || provider.id == TranslationProvider.DEEPL_FREE || provider.id == TranslationProvider.YANDEX || provider.id == TranslationProvider.MICROSOFT -> "translation_note_unofficial"
        provider.editableEndpoint -> "translation_note_custom"
        provider.keyless -> "translation_note_free_models"
        provider.supportsSignIn -> "translation_note_signin"
        else -> "translation_note_key"
    },
)

@Composable
private fun formalityLabel(formality: Formality): String = str(
    when (formality) {
        Formality.DEFAULT -> "translation_formality_default"
        Formality.MORE -> "translation_formality_more"
        Formality.LESS -> "translation_formality_less"
    },
)

@Composable
private fun CancelButton(onClick: () -> Unit) {
    // A page of a panel has its way back at the top.
    if (!LocalIsInPanel.current) TextButton(onClick = onClick) { Text(str("btn_cancel")) }
}

@Composable
private fun ChoiceItem(title: String, selected: Boolean, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A dialog list that shows it can scroll: a soft fade and a ⌄ at the bottom while more is below, a fade at the top once scrolled. */
@Composable
private fun ScrollableDialogList(maxHeight: Dp, content: LazyListScope.() -> Unit) {
    val listState = rememberLazyListState()
    val isInPanel = LocalIsInPanel.current
    val container = if (isInPanel) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh
    val more by remember { derivedStateOf { listState.canScrollForward } }
    val up by remember { derivedStateOf { listState.canScrollBackward } }
    Box(Modifier.fillMaxWidth().heightIn(max = if (isInPanel) maxOf(maxHeight, 460.dp) else maxHeight)) {
        LazyColumn(Modifier.fillMaxWidth(), state = listState, content = content)
        AnimatedVisibility(up, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Box(Modifier.fillMaxWidth().height(20.dp).background(Brush.verticalGradient(listOf(container, Color.Transparent))))
        }
        AnimatedVisibility(more, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Box(
                Modifier.fillMaxWidth().height(40.dp).background(Brush.verticalGradient(listOf(Color.Transparent, container))),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TranslationProviderDialog(
    title: String,
    providers: List<TranslationProvider>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onPick: (TranslationProvider) -> Unit,
) {
    PanelDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = {
            ScrollableDialogList(460.dp) {
                ProviderGroup.entries.filter { group -> providers.any { it.group == group } }.forEach { group ->
                    item(key = group.name) {
                        Text(
                            str(
                                when (group) {
                                    ProviderGroup.SERVICE -> "translation_group_translators"
                                    ProviderGroup.GATEWAY -> "translation_group_gateways"
                                    ProviderGroup.DIRECT -> "translation_group_direct"
                                    ProviderGroup.CUSTOM -> "translation_group_custom"
                                },
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(providers.filter { it.group == group }, key = { it.id }) { provider ->
                        ChoiceItem(provider.label, provider.id == selectedId, providerNote(provider)) { onPick(provider) }
                    }
                }
            }
        },
        confirmButton = { CancelButton(onDismiss) },
    )
}

@Composable
private fun ApiKeyDialog(config: TranslationConfig, onDismiss: () -> Unit) {
    var key by remember { mutableStateOf(config.apiKey) }
    PanelDialog(
        onDismissRequest = onDismiss,
        title = "${str("translation_key")} · ${config.provider.label}",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(str("translation_key_note"), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                config.provider.keyUrl?.let { url ->
                    TextButton(onClick = { openUrl(url) }) { Text(str("translation_key_get")) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { TranslationSettings.setApiKey(config.providerId, key); onDismiss() }) { Text(str("btn_save")) }
        },
        dismissButton = {
            if (config.apiKey.isNotBlank()) {
                TextButton(onClick = { TranslationSettings.setApiKey(config.providerId, ""); onDismiss() }) { Text(str("translation_key_remove")) }
            }
            CancelButton(onDismiss)
        },
    )
}

@Composable
private fun OpenRouterDialog(onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<TranslationFailure?>(null) }
    val scope = rememberCoroutineScope()
    PanelDialog(
        onDismissRequest = onDismiss,
        title = str("translation_signin"),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(str("translation_signin_steps"))
                TextButton(onClick = {
                    val start = Translator.openRouter.start()
                    TranslationSettings.pendingSignIn = start.pending
                    openUrl(start.url)
                }) { Text(str("translation_signin_open")) }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(str("translation_signin_code")) },
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                    singleLine = true,
                )
                failure?.let { Text(str(it.messageKey, "OpenRouter"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = code.isNotBlank() && !working,
                onClick = {
                    working = true
                    failure = null
                    scope.launch {
                        try {
                            val key = Translator.openRouter.exchange(TranslationSettings.pendingSignIn, code)
                            TranslationSettings.pendingSignIn = null
                            TranslationSettings.setApiKey(TranslationProvider.OPENROUTER, key)
                            onDismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            failure = (error as? TranslationException)?.failure ?: TranslationFailure.NETWORK
                        } finally {
                            working = false
                        }
                    }
                },
            ) { Text(str("translation_signin_confirm")) }
        },
        dismissButton = { CancelButton(onDismiss) },
    )
}

@Composable
private fun EndpointDialog(config: TranslationConfig, onDismiss: () -> Unit) {
    var address by remember { mutableStateOf(config.endpoint) }
    val example = when (config.provider.protocol) {
        AiProtocol.OPENAI -> "https://example.com/v1/chat/completions"
        AiProtocol.ANTHROPIC -> "https://example.com/v1/messages"
        AiProtocol.GEMINI -> "https://example.com/v1beta/models/{model}:generateContent"
    }
    PanelDialog(
        onDismissRequest = onDismiss,
        title = str("translation_endpoint"),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(str("translation_endpoint_note", example), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth().trackTextInput(), singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { TranslationSettings.setEndpoint(config.providerId, address); onDismiss() }) { Text(str("btn_save")) } },
        dismissButton = { CancelButton(onDismiss) },
    )
}

@Composable
private fun ModelDialog(config: TranslationConfig, onDismiss: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var freeOnly by remember { mutableStateOf(false) }
    var refreshes by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<TranslationFailure?>(null) }
    var models by remember { mutableStateOf(config.provider.curatedModels.map { it.info }) }

    LaunchedEffect(refreshes) {
        loading = true
        failure = null
        try {
            models = Translator.models.models(config, refresh = refreshes > 0)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failure = (error as? TranslationException)?.failure ?: TranslationFailure.NETWORK
        }
        loading = false
    }

    val shown = remember(models, search, freeOnly) {
        val words = search.lowercase().split(' ').filter { it.isNotBlank() }
        models.filter { model -> (!freeOnly || model.free) && words.all { it in model.id.lowercase() || it in model.name.lowercase() } }
    }
    fun choose(id: String) {
        TranslationSettings.setModel(config.providerId, id)
        onDismiss()
    }

    PanelDialog(
        onDismissRequest = onDismiss,
        title = "${str("translation_model")} · ${config.provider.label}",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(str("translation_model_search")) },
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (models.any { it.free }) {
                        FilterChip(selected = freeOnly, onClick = { freeOnly = !freeOnly }, label = { Text(str("translation_model_free_only")) })
                    }
                    Spacer(Modifier.weight(1f))
                    if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else IconButton(onClick = { refreshes++ }) { Icon(Icons.Rounded.Refresh, str("translation_model_refresh")) }
                }
                failure?.let { Text(str(it.messageKey, config.provider.label), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                ScrollableDialogList(340.dp) {
                    val typed = search.trim()
                    // A model newer than the list, or one the service does not list, can still be used by its name.
                    if (typed.isNotEmpty() && models.none { it.id == typed }) item(key = "typed") {
                        ChoiceItem(str("translation_model_use", typed), selected = false) { choose(typed) }
                    }
                    items(shown, key = { it.id }) { model ->
                        ChoiceItem(model.name, model.id == config.effectiveModel, listOfNotNull(model.id.takeIf { it != model.name }, priceOf(model)).joinToString("\n").ifBlank { null }) {
                            choose(model.id)
                        }
                    }
                    if (shown.isEmpty() && !loading && failure == null) item(key = "none") { Text(str("translation_model_none")) }
                }
            }
        },
        confirmButton = { CancelButton(onDismiss) },
    )
}

@Composable
private fun priceOf(model: AiModelInfo): String? {
    if (model.free) return str("translation_model_free")
    val input = model.inputUsdPerMTok ?: return null
    val output = model.outputUsdPerMTok ?: return null
    return str("translation_model_price", String.format(Locale.US, "%.2f", input), String.format(Locale.US, "%.2f", output))
}

@Composable
private fun FormalityDialog(config: TranslationConfig, onDismiss: () -> Unit) {
    PanelDialog(
        onDismissRequest = onDismiss,
        title = str("translation_formality"),
        text = {
            Column {
                Formality.entries.forEach { formality ->
                    ChoiceItem(formalityLabel(formality), formality == config.formality) {
                        TranslationSettings.setFormality(formality)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = { CancelButton(onDismiss) },
    )
}

@Composable
private fun PromptDialog(config: TranslationConfig, onDismiss: () -> Unit) {
    var prompt by remember { mutableStateOf(config.prompt.ifBlank { Translator.DEFAULT_PROMPT }) }
    PanelDialog(
        onDismissRequest = onDismiss,
        title = str("translation_prompt"),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(str("translation_prompt_note"), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(prompt, { prompt = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 320.dp).trackTextInput())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // The default is not stored, so that a better one in a later version is used.
                TranslationSettings.setPrompt(prompt.takeIf { it.trim() != Translator.DEFAULT_PROMPT }.orEmpty())
                onDismiss()
            }) { Text(str("btn_save")) }
        },
        dismissButton = {
            TextButton(onClick = { prompt = Translator.DEFAULT_PROMPT }) { Text(str("translation_prompt_reset")) }
            CancelButton(onDismiss)
        },
    )
}

/** The language lyrics are translated into, from wherever it can be changed. */
@Composable
fun TranslationLanguagePicker(playerViewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val system = Locale.getDefault().language
    val languages = remember(system) { TranslationLanguages.choices(system) }
    var search by remember { mutableStateOf("") }
    PanelDialog(
        onDismissRequest = onDismiss,
        title = str("pref_lyrics_translation_lang"),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(str("translation_language_search")) },
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                    singleLine = true,
                )
                ScrollableDialogList(380.dp) {
                    items(languages.filter { (code, name) -> name.contains(search.trim(), ignoreCase = true) || code.equals(search.trim(), ignoreCase = true) }, key = { it.first }) { (code, name) ->
                        val label = if (TranslationLanguages.matches(code, system)) "$name (${str("theme_system")})" else name
                        ChoiceItem(label, TranslationLanguages.isSelected(code, playerViewModel.lyricsTranslationLang)) {
                            playerViewModel.setLyricsTranslationLanguage(code)
                            onDismiss()
                        }
                    }
                }
            }
        },
        confirmButton = { CancelButton(onDismiss) },
    )
}
