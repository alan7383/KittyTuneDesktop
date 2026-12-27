package com.alananasss.kittytune.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.str

/** True inside a panel that is a dialog itself: what would open over it takes its place instead, with a way back. */
val LocalIsInPanel = staticCompositionLocalOf { false }

/** An alert dialog, or a page of the panel it is opened from (see [LocalIsInPanel]). */
@Composable
fun PanelDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    if (!LocalIsInPanel.current) {
        EscapableAlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(title) },
            text = text,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
        )
        return
    }
    BackHandler(onBack = onDismissRequest)
    Column(Modifier.fillMaxWidth()) {
        PanelPageTitle(title, onDismissRequest)
        ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
            dismissButton?.invoke()
            confirmButton()
        }
    }
}

/** The title of a page inside a page, and the way back out of it. */
@Composable
fun PanelPageTitle(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, str("btn_back"))
        }
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(4.dp))
}
