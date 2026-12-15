@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.network.EditProfileLimits
import com.alananasss.kittytune.domain.CountryCatalog
import com.alananasss.kittytune.domain.ProfileCountry
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn
import org.jetbrains.skia.Image as SkiaImage

private enum class EditImageTarget {
    AVATAR,
    BANNER,
}

@Composable
fun EditProfileDialog(
    user: User,
    profileViewModel: ProfileViewModel,
    onDismiss: () -> Unit,
) {
    val locale = remember { Strings.locale() }
    val initialName = remember(user.id, user.username) { user.username.orEmpty() }
    val initialCity = remember(user.id, user.city) { user.city.orEmpty() }
    val initialBio = remember(user.id, user.description) { user.description.orEmpty() }
    val initialCountryCode = remember(user.id, user.countryCode, user.country, locale) {
        CountryCatalog.findByNameOrCode(user.countryCode, user.country, locale)?.code
    }

    var name by remember(user.id) { mutableStateOf(initialName) }
    var city by remember(user.id) { mutableStateOf(initialCity) }
    var bio by remember(user.id) { mutableStateOf(initialBio) }
    var selectedCountryCode by remember(user.id) { mutableStateOf(initialCountryCode) }
    var nameTouched by remember { mutableStateOf(false) }

    var pendingAvatarBitmap by remember { mutableStateOf<SkiaImage?>(null) }
    var pendingDeleteAvatar by remember { mutableStateOf(false) }
    var pendingBannerBitmap by remember { mutableStateOf<SkiaImage?>(null) }
    var pendingDeleteBanner by remember { mutableStateOf(false) }

    var avatarToCrop by remember { mutableStateOf<SkiaImage?>(null) }
    var bannerToCrop by remember { mutableStateOf<SkiaImage?>(null) }

    var activeImageOptions by remember { mutableStateOf<EditImageTarget?>(null) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var showExpandedBio by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasOriginalAvatar = remember(user.avatarUrl) { !user.avatarUrl.isDefaultAvatar() }
    val hasOriginalBanner = remember(user.bannerUrl) { !user.bannerUrl.isNullOrBlank() }

    val effectiveHasAvatar = pendingAvatarBitmap != null || (hasOriginalAvatar && !pendingDeleteAvatar)
    val effectiveHasBanner = pendingBannerBitmap != null || (hasOriginalBanner && !pendingDeleteBanner)
    val avatarModified = pendingAvatarBitmap != null || pendingDeleteAvatar
    val bannerModified = pendingBannerBitmap != null || pendingDeleteBanner

    val hasChanges = name.trim() != initialName.trim() ||
        city.trim() != initialCity.trim() ||
        bio != initialBio ||
        selectedCountryCode != initialCountryCode ||
        avatarModified ||
        bannerModified

    val isNameEmpty = name.trim().isEmpty()
    val isBioTooLong = bio.length > EditProfileLimits.BIO_MAX_LENGTH
    val isSaving = profileViewModel.isSavingProfile
    val canSave = hasChanges && !isNameEmpty && !isBioTooLong && !isSaving

    val selectedCountry = remember(selectedCountryCode, locale) {
        CountryCatalog.findByCode(selectedCountryCode, locale)
    }

    val requestClose: () -> Unit = {
        if (!isSaving) {
            if (hasChanges) {
                showDiscardDialog = true
            } else {
                onDismiss()
            }
        }
    }

    if (showDiscardDialog) {
        EscapableAlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(str("profile_discard_title"), fontWeight = FontWeight.Bold) },
            text = { Text(str("profile_discard_msg")) },
            confirmButton = {
                TextButton(
                    shapes = ButtonDefaults.shapes(),
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(str("profile_discard_confirm"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    shapes = ButtonDefaults.shapes(),
                    onClick = { showDiscardDialog = false },
                ) {
                    Text(str("profile_discard_keep"))
                }
            },
        )
    }

    avatarToCrop?.let { raw ->
        AvatarCropDialog(
            bitmap = raw,
            username = name.ifBlank { user.username.orEmpty() },
            onDismiss = { avatarToCrop = null },
            onSave = { cropped ->
                avatarToCrop = null
                pendingAvatarBitmap = cropped
                pendingDeleteAvatar = false
            },
        )
    }

    bannerToCrop?.let { raw ->
        BannerCropDialog(
            bitmap = raw,
            onDismiss = { bannerToCrop = null },
            onSave = { cropped ->
                bannerToCrop = null
                pendingBannerBitmap = cropped
                pendingDeleteBanner = false
            },
        )
    }

    activeImageOptions?.let { target ->
        val isAvatar = target == EditImageTarget.AVATAR
        EditProfileImageOptionsDialog(
            title = if (isAvatar) str("profile_avatar_options_title") else str("profile_banner_options_title"),
            canDelete = if (isAvatar) effectiveHasAvatar else effectiveHasBanner,
            canReset = if (isAvatar) avatarModified else bannerModified,
            deleteLabel = if (isAvatar) str("profile_image_delete_avatar") else str("profile_image_delete_banner"),
            onDismiss = { activeImageOptions = null },
            onUpload = {
                activeImageOptions = null
                profileViewModel.pickLocalImage { picked ->
                    if (isAvatar) avatarToCrop = picked else bannerToCrop = picked
                }
            },
            onDelete = {
                activeImageOptions = null
                if (isAvatar) {
                    pendingAvatarBitmap = null
                    pendingDeleteAvatar = hasOriginalAvatar
                } else {
                    pendingBannerBitmap = null
                    pendingDeleteBanner = hasOriginalBanner
                }
            },
            onReset = {
                activeImageOptions = null
                if (isAvatar) {
                    pendingAvatarBitmap = null
                    pendingDeleteAvatar = false
                } else {
                    pendingBannerBitmap = null
                    pendingDeleteBanner = false
                }
            },
        )
    }

    if (showCountryPicker) {
        CountryPickerDialog(
            selectedCode = selectedCountryCode,
            onSelect = { code ->
                selectedCountryCode = code
                showCountryPicker = false
            },
            onDismiss = { showCountryPicker = false },
        )
    }

    if (showExpandedBio) {
        BioExpandedDialog(
            initialBio = bio,
            onConfirm = { updated ->
                bio = updated
                showExpandedBio = false
            },
            onDismiss = { showExpandedBio = false },
        )
    }

    BackHandler(onBack = requestClose)
    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val scheme = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = scheme.surfaceContainer,
            tonalElevation = 2.dp,
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 440.dp, max = 580.dp)
                .heightIn(max = 780.dp)
                .fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 20.dp, top = 20.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = str("profile_your_profile").uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                            letterSpacing = 1.6.sp,
                        )
                        Text(
                            text = str("profile_edit_title"),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                            color = scheme.onSurface,
                        )
                    }
                    FilledTonalIconButton(
                        shapes = IconButtonDefaults.shapes(),
                        onClick = requestClose,
                        enabled = !isSaving,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Expressive Visuals Hero Card (matches OwnProfileHero language)
                    EditProfileVisualsCard(
                        user = user,
                        displayNamePreview = name.trim().ifBlank { user.username.orEmpty() },
                        locationPreview = CountryCatalog.formatLocation(
                            city = city,
                            countryCode = selectedCountryCode,
                            countryName = null,
                            displayLocale = locale,
                        ),
                        pendingAvatarBitmap = pendingAvatarBitmap,
                        pendingDeleteAvatar = pendingDeleteAvatar,
                        pendingBannerBitmap = pendingBannerBitmap,
                        pendingDeleteBanner = pendingDeleteBanner,
                        avatarModified = avatarModified,
                        bannerModified = bannerModified,
                        onBannerClick = { if (!isSaving) activeImageOptions = EditImageTarget.BANNER },
                        onAvatarClick = { if (!isSaving) activeImageOptions = EditImageTarget.AVATAR },
                    )

                    // Section 1: Identity
                    EditProfileSectionCard(
                        icon = Icons.Rounded.Badge,
                        title = str("profile_section_identity"),
                    ) {
                        val showNameError = nameTouched && isNameEmpty
                        OutlinedTextField(
                            value = name,
                            onValueChange = { incoming ->
                                nameTouched = true
                                name = incoming.take(EditProfileLimits.USERNAME_MAX_LENGTH)
                            },
                            label = { Text(str("profile_display_name")) },
                            singleLine = true,
                            enabled = !isSaving,
                            isError = showNameError,
                            shape = RoundedCornerShape(16.dp),
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (showNameError) str("profile_error_empty_name") else "",
                                        color = scheme.error,
                                    )
                                    Text(
                                        text = "${name.length} / ${EditProfileLimits.USERNAME_MAX_LENGTH}",
                                        color = if (name.length >= EditProfileLimits.USERNAME_MAX_LENGTH) scheme.primary else scheme.onSurfaceVariant,
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = scheme.surfaceContainer,
                                focusedContainerColor = scheme.surfaceContainer,
                            ),
                            modifier = Modifier.fillMaxWidth().trackTextInput(),
                        )
                    }

                    // Section 2: Location (City + Official 249-Country Picker)
                    EditProfileSectionCard(
                        icon = Icons.Rounded.Place,
                        title = str("profile_section_location"),
                    ) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it.take(EditProfileLimits.CITY_MAX_LENGTH) },
                            label = { Text(str("profile_city_hint")) },
                            singleLine = true,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(16.dp),
                            trailingIcon = if (city.isNotEmpty() && !isSaving) {
                                {
                                    IconButton(
                                        shapes = IconButtonDefaults.shapes(),
                                        onClick = { city = "" },
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = str("btn_clear"),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            } else null,
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    Text(
                                        text = "${city.length} / ${EditProfileLimits.CITY_MAX_LENGTH}",
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = scheme.surfaceContainer,
                                focusedContainerColor = scheme.surfaceContainer,
                            ),
                            modifier = Modifier.fillMaxWidth().trackTextInput(),
                        )

                        Spacer(Modifier.height(4.dp))

                        CountrySelectorRow(
                            selectedCountry = selectedCountry,
                            enabled = !isSaving,
                            onClick = { showCountryPicker = true },
                            onClear = { selectedCountryCode = null },
                        )
                    }

                    // Section 3: Bio / About (4000-char limit + Expandable editor)
                    EditProfileSectionCard(
                        icon = Icons.Rounded.Description,
                        title = str("profile_section_about"),
                        trailing = {
                            TextButton(
                                shapes = ButtonDefaults.shapes(),
                                onClick = { showExpandedBio = true },
                                enabled = !isSaving,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.OpenInFull,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    str("profile_bio_expand"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        },
                    ) {
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            placeholder = { Text(str("profile_bio_hint")) },
                            enabled = !isSaving,
                            isError = isBioTooLong,
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(16.dp),
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (isBioTooLong) str("profile_error_bio_too_long") else "",
                                        color = scheme.error,
                                    )
                                    Text(
                                        text = "${bio.length} / ${EditProfileLimits.BIO_MAX_LENGTH}",
                                        color = if (isBioTooLong) scheme.error else scheme.onSurfaceVariant,
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = scheme.surfaceContainer,
                                focusedContainerColor = scheme.surfaceContainer,
                            ),
                            modifier = Modifier.fillMaxWidth().trackTextInput(),
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                }

                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))

                // Sticky Expressive Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        shapes = ButtonDefaults.shapes(),
                        onClick = requestClose,
                        enabled = !isSaving,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text(str("btn_cancel"), fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        shapes = ButtonDefaults.shapes(),
                        enabled = canSave,
                        onClick = {
                            nameTouched = true
                            if (isNameEmpty || isBioTooLong) return@Button
                            profileViewModel.saveProfileChanges(
                                username = name,
                                bio = bio,
                                city = city,
                                countryCode = selectedCountryCode,
                                newAvatarBitmap = pendingAvatarBitmap,
                                deleteAvatar = pendingDeleteAvatar,
                                newBannerBitmap = pendingBannerBitmap,
                                deleteBanner = pendingDeleteBanner,
                                onSuccess = onDismiss,
                            )
                        },
                        modifier = Modifier.height(48.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.2.dp,
                                color = scheme.onPrimary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(str("profile_saving"), fontWeight = FontWeight.Bold)
                        } else {
                            Text(str("btn_save_changes"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditProfileVisualsCard(
    user: User,
    displayNamePreview: String,
    locationPreview: String?,
    pendingAvatarBitmap: SkiaImage?,
    pendingDeleteAvatar: Boolean,
    pendingBannerBitmap: SkiaImage?,
    pendingDeleteBanner: Boolean,
    avatarModified: Boolean,
    bannerModified: Boolean,
    onBannerClick: () -> Unit,
    onAvatarClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val pendingBannerCompose = remember(pendingBannerBitmap) { pendingBannerBitmap?.toComposeImageBitmap() }
    val pendingAvatarCompose = remember(pendingAvatarBitmap) { pendingAvatarBitmap?.toComposeImageBitmap() }
    val cookieShape = MaterialShapes.Cookie12Sided.toShape()
    val badgeShape = MaterialShapes.Cookie9Sided.toShape()

    Box(modifier = Modifier.fillMaxWidth().height(210.dp)) {
        // Expressive Banner Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.surfaceContainerHigh)
                .clickable(onClick = onBannerClick)
                .pointerHoverIcon(PointerIcon.Hand),
        ) {
            when {
                pendingBannerCompose != null -> {
                    Image(
                        bitmap = pendingBannerCompose,
                        contentDescription = str("profile_banner"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                !pendingDeleteBanner && !user.bannerUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = user.bannerUrl,
                        contentDescription = str("profile_banner"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    // Signature KittyTune Material 3 Expressive geometric field when no banner is set
                    Box(
                        Modifier
                            .offset(x = (-30).dp, y = (-60).dp)
                            .size(210.dp)
                            .rotate(-12f)
                            .clip(MaterialShapes.Cookie12Sided.toShape())
                            .background(scheme.primaryContainer),
                    )
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 40.dp, y = (-35).dp)
                            .size(220.dp)
                            .rotate(14f)
                            .clip(MaterialShapes.Sunny.toShape())
                            .background(scheme.tertiaryContainer),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = 55.dp)
                            .size(140.dp)
                            .rotate(20f)
                            .clip(MaterialShapes.Clover4Leaf.toShape())
                            .background(scheme.secondaryContainer),
                    )
                }
            }

            // Subtle bottom gradient scrim for contrast
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.25f)),
                        ),
                    ),
            )

            // Floating expressive Header pill
            Surface(
                onClick = onBannerClick,
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = str("profile_header_action"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    if (bannerModified) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                        )
                    }
                }
            }
        }

        // Overlapping Cookie12Sided Avatar + Live Preview Info
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(modifier = Modifier.size(116.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(cookieShape)
                        .background(scheme.surfaceContainer)
                        .padding(5.dp)
                        .clip(cookieShape)
                        .clickable(onClick = onAvatarClick)
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    when {
                        pendingAvatarCompose != null -> {
                            Image(
                                bitmap = pendingAvatarCompose,
                                contentDescription = str("profile_avatar"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        pendingDeleteAvatar -> {
                            ArtistAvatar(avatarUrl = null, modifier = Modifier.fillMaxSize())
                        }
                        else -> {
                            ArtistAvatar(avatarUrl = user.avatarUrl, modifier = Modifier.fillMaxSize())
                        }
                    }
                }

                // Expressive Cookie9Sided Camera Badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(38.dp)
                        .clip(badgeShape)
                        .background(scheme.surfaceContainer)
                        .padding(3.dp)
                        .clip(badgeShape)
                        .background(if (avatarModified) scheme.tertiary else scheme.primary)
                        .clickable(onClick = onAvatarClick)
                        .pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PhotoCamera,
                        contentDescription = str("profile_avatar_options_title"),
                        tint = if (avatarModified) scheme.onTertiary else scheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 8.dp),
            ) {
                Text(
                    text = displayNamePreview.ifBlank { str("profile_display_name") },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = locationPreview
                    ?: user.permalink?.takeIf { it.isNotBlank() }?.let { "@${it.removePrefix("@")}" }
                if (!subtitle.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (locationPreview != null) {
                            Icon(
                                Icons.Rounded.Place,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditProfileSectionCard(
    icon: ImageVector,
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        letterSpacing = 1.1.sp,
                    )
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun CountrySelectorRow(
    selectedCountry: ProfileCountry?,
    enabled: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainer,
        border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selectedCountry != null) {
                CountryFlagBadge(
                    code = selectedCountry.code,
                    width = 28.dp,
                    height = 21.dp,
                )
            } else {
                Icon(
                    Icons.Rounded.Public,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = str("profile_country"),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = selectedCountry?.displayName ?: str("profile_country_select"),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selectedCountry != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selectedCountry != null) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AnimatedVisibility(visible = selectedCountry != null && enabled) {
                IconButton(
                    shapes = IconButtonDefaults.shapes(),
                    onClick = onClear,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = str("btn_clear"),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EditProfileImageOptionsDialog(
    title: String,
    canDelete: Boolean,
    canReset: Boolean,
    deleteLabel: String,
    onDismiss: () -> Unit,
    onUpload: () -> Unit,
    onDelete: () -> Unit,
    onReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(min = 320.dp, max = 400.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onSurface,
                    )
                    IconButton(
                        shapes = IconButtonDefaults.shapes(),
                        onClick = onDismiss,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }

                ImageOptionTile(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = str("profile_image_upload"),
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                    onClick = onUpload,
                )

                if (canDelete) {
                    ImageOptionTile(
                        icon = Icons.Rounded.DeleteOutline,
                        label = deleteLabel,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onDelete,
                    )
                }

                if (canReset) {
                    ImageOptionTile(
                        icon = Icons.Rounded.RestartAlt,
                        label = str("profile_image_reset"),
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        onClick = onReset,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageOptionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun CountryPickerDialog(
    selectedCode: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = remember { Strings.locale() }
    val allCountries = remember(locale) { CountryCatalog.all(locale) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(allCountries, query, locale) { CountryCatalog.filter(allCountries, query, locale) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = scheme.surfaceContainer,
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 380.dp, max = 480.dp)
                .heightIn(max = 600.dp)
                .fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = str("profile_country"),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    )
                    FilledTonalIconButton(
                        shapes = IconButtonDefaults.shapes(),
                        onClick = onDismiss,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(str("profile_country_search")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(
                                shapes = IconButtonDefaults.shapes(),
                                onClick = { query = "" },
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = str("btn_clear"))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = scheme.surfaceContainerHigh,
                        focusedContainerColor = scheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                )

                Spacer(Modifier.height(12.dp))

                ScrollableLazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (query.isBlank() && selectedCode != null) {
                        item(key = "__none__") {
                            Surface(
                                onClick = { onSelect(null) },
                                shape = RoundedCornerShape(16.dp),
                                color = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = str("profile_country_none"),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(key = "__empty__") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = str("profile_country_empty"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.code }) { option ->
                            val isSelected = option.code.equals(selectedCode, ignoreCase = true)
                            Surface(
                                onClick = { onSelect(option.code) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) scheme.primaryContainer else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CountryFlagBadge(
                                        code = option.code,
                                        width = 26.dp,
                                        height = 20.dp,
                                    )
                                    Text(
                                        text = option.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = option.code,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                    )
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = scheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BioExpandedDialog(
    initialBio: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var draft by remember(initialBio) { mutableStateOf(initialBio) }
    val tooLong = draft.length > EditProfileLimits.BIO_MAX_LENGTH

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = scheme.surfaceContainer,
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 420.dp, max = 560.dp)
                .heightIn(max = 620.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = str("profile_section_about"),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    )
                    FilledTonalIconButton(
                        shapes = IconButtonDefaults.shapes(),
                        onClick = onDismiss,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(str("profile_bio_hint")) },
                    isError = tooLong,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = scheme.surfaceContainerLow,
                        focusedContainerColor = scheme.surfaceContainerLow,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = 240.dp)
                        .trackTextInput(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (tooLong) {
                            "${str("profile_error_bio_too_long")} (${draft.length} / ${EditProfileLimits.BIO_MAX_LENGTH})"
                        } else {
                            "${draft.length} / ${EditProfileLimits.BIO_MAX_LENGTH}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (tooLong) scheme.error else scheme.onSurfaceVariant,
                    )

                    Button(
                        shapes = ButtonDefaults.shapes(),
                        enabled = !tooLong,
                        onClick = { onConfirm(draft) },
                    ) {
                        Text(str("profile_bio_done"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
