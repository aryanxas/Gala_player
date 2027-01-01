package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feedback.LocalUiFeedback
import com.example.ui.theme.BuiltInFontPreset
import com.example.ui.theme.CustomFontEntry
import com.example.ui.theme.CustomFontStore
import com.example.ui.theme.FontScope
import com.example.ui.theme.GalaFontResolver
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.ResolvedFontOption
import com.example.ui.theme.TextWeightLevel
import com.example.ui.theme.buildGalaTypography

@Composable
fun FontSelectorScreen(
    appliedFontId: String,
    appliedScope: FontScope,
    appliedTextWeight: TextWeightLevel = TextWeightLevel.REGULAR,
    customFonts: List<CustomFontEntry>,
    fontStore: CustomFontStore,
    onApplyFont: (String, FontScope, TextWeightLevel) -> Unit,
    onResetDefault: () -> Unit,
    onPreviewOnHome: (ResolvedFontOption, FontScope, TextWeightLevel) -> Unit,
    onImportFont: (Uri, String, String?, (CustomFontEntry) -> Unit) -> Unit,
    onDeleteCustomFont: (CustomFontEntry) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current

    var previewFontId by remember(appliedFontId) { mutableStateOf(appliedFontId) }
    var previewScope by remember(appliedScope) { mutableStateOf(appliedScope) }
    var previewTextWeight by remember(appliedTextWeight) { mutableStateOf(appliedTextWeight) }

    val options = remember(customFonts) {
        GalaFontResolver.allOptions(context, customFonts, fontStore)
    }
    val previewOption = remember(options, previewFontId) {
        options.firstOrNull { it.id == previewFontId } ?: options.first()
    }
    val previewTypography = remember(previewOption, previewScope, previewTextWeight) {
        buildGalaTypography(previewOption, previewScope, previewTextWeight)
    }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingOriginalName by remember { mutableStateOf<String?>(null) }
    var pendingDisplayName by remember { mutableStateOf("") }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst() && nameIdx >= 0) cursor.getString(nameIdx) else null
                }
            }.getOrNull()
            pendingImportUri = uri
            pendingOriginalName = fileName
            pendingDisplayName = fileName
                ?.substringBeforeLast('.')
                ?.replace('_', ' ')
                ?.replace('-', ' ')
                ?.trim()
                ?.take(28)
                .orEmpty()
                .ifBlank { "My Font" }
        }
    }

    val hasUnappliedChanges =
        previewFontId != appliedFontId ||
            previewScope != appliedScope ||
            previewTextWeight != appliedTextWeight

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(atm.backgroundBase)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("font_selector_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = atm.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fonts",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = atm.textPrimary
                    )
                    Text(
                        text = "Appearance · Live Preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.textTertiary
                    )
                }
                TextButton(
                    onClick = {
                        feedback?.buttonTap()
                        previewFontId = BuiltInFontPreset.SYSTEM_DEFAULT.id
                        previewScope = FontScope.WHOLE_APP
                        previewTextWeight = TextWeightLevel.REGULAR
                        onResetDefault()
                    },
                    modifier = Modifier.testTag("font_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = atm.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", color = atm.primary, style = MaterialTheme.typography.labelLarge)
                }
            }

            // PINNED Live Gala Preview Card at the top!
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme,
                    typography = previewTypography
                ) {
                    LiveGalaFontPreviewCard(
                        option = previewOption,
                        scope = previewScope
                    )
                }
            }

            // Scrollable controls & font picker list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Text Weight selector
                item(key = "text_weight_toggle") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Text Weight",
                                style = MaterialTheme.typography.labelLarge,
                                color = atm.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = previewTextWeight.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = atm.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextWeightLevel.entries.forEach { level ->
                                val selected = previewTextWeight == level
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) atm.primary else Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            feedback?.tabSwitch()
                                            previewTextWeight = level
                                        }
                                        .testTag("font_weight_${level.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = level.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = level.previewSampleWeight
                                            ),
                                            color = if (selected) Color(0xFF04080C) else atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Target Scope toggle
                item(key = "scope_toggle") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Target Scope",
                            style = MaterialTheme.typography.labelLarge,
                            color = atm.textSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FontScope.entries.forEach { scope ->
                                val selected = previewScope == scope
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) atm.primary else Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            feedback?.tabSwitch()
                                            previewScope = scope
                                        }
                                        .testTag("font_scope_${scope.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = scope.shortLabel,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) Color(0xFF04080C) else atm.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Preview on Home action
                item(key = "preview_home_action") {
                    OutlinedButton(
                        onClick = {
                            feedback?.buttonTap()
                            onPreviewOnHome(previewOption, previewScope, previewTextWeight)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.22f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = atm.textPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("font_preview_on_home")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Preview on Home Screen",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                item(key = "fonts_list_header") {
                    Text(
                        text = "Choose Font",
                        style = MaterialTheme.typography.labelLarge,
                        color = atm.textSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(options, key = { it.id }) { option ->
                    val isSelected = option.id == previewFontId
                    val isApplied = option.id == appliedFontId
                    FontOptionRow(
                        option = option,
                        isSelected = isSelected,
                        isApplied = isApplied,
                        onSelect = {
                            feedback?.tabSwitch()
                            previewFontId = option.id
                        },
                        onDelete = option.customEntry?.let { entry ->
                            {
                                feedback?.buttonTap()
                                onDeleteCustomFont(entry)
                                if (previewFontId == option.id) {
                                    previewFontId = BuiltInFontPreset.SYSTEM_DEFAULT.id
                                }
                            }
                        }
                    )
                }

                // + Import Custom Font (.ttf / .otf)
                item(key = "import_custom_font") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                feedback?.buttonTap()
                                fontPickerLauncher.launch(
                                    arrayOf(
                                        "font/ttf",
                                        "font/otf",
                                        "application/x-font-ttf",
                                        "application/x-font-opentype",
                                        "application/octet-stream",
                                        "*/*"
                                    )
                                )
                            }
                            .testTag("font_import_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = atm.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Import Custom Font (.ttf / .otf)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = atm.primary
                            )
                        }
                    }
                }

                // Drop-in original font binaries guidance
                item(key = "font_assets_note") {
                    Text(
                        text = "Original font drop-in folder: app/src/main/assets/fonts/ (agency_fb.ttf, comic_sans.ttf, ndot.ttf). Until then, bundled offline fallbacks are used automatically.",
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.textTertiary,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                }
            }

            // Bottom Apply bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(atm.backgroundBase)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        feedback?.buttonTap()
                        onApplyFont(previewFontId, previewScope, previewTextWeight)
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasUnappliedChanges) atm.primary else Color.White.copy(alpha = 0.16f),
                        contentColor = if (hasUnappliedChanges) Color(0xFF04080C) else atm.textPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("font_apply_button")
                ) {
                    Text(
                        text = if (hasUnappliedChanges) "Apply Font" else "Applied",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }

    // Display name dialog after picking a .ttf / .otf file
    val importUri = pendingImportUri
    if (importUri != null) {
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Name your font", color = atm.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = pendingOriginalName ?: "Selected font file",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = pendingDisplayName,
                        onValueChange = { pendingDisplayName = it.take(28) },
                        label = { Text("Display name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("font_import_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uriToImport = importUri
                        val orig = pendingOriginalName
                        val label = pendingDisplayName
                        pendingImportUri = null
                        onImportFont(uriToImport, label, orig) { entry ->
                            previewFontId = entry.selectionId
                        }
                    },
                    modifier = Modifier.testTag("font_import_confirm")
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LiveGalaFontPreviewCard(
    option: ResolvedFontOption,
    scope: FontScope
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(14.dp)
            .testTag("font_live_preview_card"),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Mini header sample: Gala Player & Song mixes
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Gala Player",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = atm.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = atm.primary.copy(alpha = 0.22f)
            ) {
                Text(
                    text = option.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = atm.primary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        // Chip + section title + timestamp sample
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White
            ) {
                Text(
                    text = "Calm",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFF0A0A0A),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(
                text = "Song mixes",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = atm.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Speed dial",
                style = MaterialTheme.typography.labelLarge,
                color = atm.textSecondary
            )
        }

        // Track row sample: Vazio Funk / Prey, SXID · 133 BPM · 1:45
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(atm.primary.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = atm.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Vazio Funk",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = atm.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Prey, SXID · 133 BPM · 1:45",
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "02:14",
                style = MaterialTheme.typography.labelMedium,
                color = atm.primary
            )
        }

        // Mini-player sample bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = atm.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Now playing · ${option.displayName}",
                style = MaterialTheme.typography.labelMedium,
                color = atm.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }

        // Font Weight / Contrast + Digits/Uppercase sample line
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Regular",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                color = atm.textSecondary
            )
            Text(
                text = "Medium",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = atm.textPrimary
            )
            Text(
                text = "Bold",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = atm.textPrimary
            )
            Text(
                text = "PLAYLISTS · 0123456789",
                style = MaterialTheme.typography.labelSmall,
                color = atm.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FontOptionRow(
    option: ResolvedFontOption,
    isSelected: Boolean,
    isApplied: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) atm.primary.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f),
        border = if (isSelected) BorderStroke(1.dp, atm.primary.copy(alpha = 0.6f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .testTag("font_option_${option.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Self-rendered font name IN ITS OWN TYPEFACE!
                    Text(
                        text = option.displayName,
                        fontFamily = option.fontFamily,
                        fontSize = (18f * option.sizeMultiplier).sp,
                        letterSpacing = option.letterSpacingOffsetSp.sp,
                        fontWeight = FontWeight.Bold,
                        color = atm.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = option.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (option.badge == "Fallback") atm.primary else atm.textSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = option.subtitle + if (isApplied) " · Active" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isApplied) atm.primary else atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("font_delete_${option.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${option.displayName}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = atm.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(12.dp))
            }
        }
    }
}
