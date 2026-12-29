package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.taste.MusicGenreCatalog
import com.example.engine.taste.RecommendationEngine
import com.example.online.OnlineViewModel
import com.example.ui.theme.LocalGalaAtmosphere
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * "Your Music Taste" & Manage Music Preferences screen.
 * Allows permanent editing of selected genres, subgenres, moods, languages, excluded genres,
 * configurable 70/20/10 feed ratios, personalization/history toggles, listening history cleanup,
 * and zero-permission SAF JSON export/import.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicTasteScreen(
    onlineViewModel: OnlineViewModel,
    onBack: () -> Unit,
    onMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val atm = LocalGalaAtmosphere.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by onlineViewModel.uiState.collectAsStateWithLifecycle()
    val prefs = uiState.tastePrefs

    var selRatio by remember(prefs.selectedGenreRatio) { mutableFloatStateOf(prefs.selectedGenreRatio) }
    var relRatio by remember(prefs.relatedBehaviorRatio) { mutableFloatStateOf(prefs.relatedBehaviorRatio) }
    var discRatio by remember(prefs.discoveryRatio) { mutableFloatStateOf(prefs.discoveryRatio) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val json = onlineViewModel.exportTastePrefsJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }
            }
            val msg = if (res.isSuccess) "Preferences exported successfully." else "Export failed: ${res.exceptionOrNull()?.message}"
            statusText = msg
            onMessage(msg)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readRes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to read selected file.")
                }
            }
            val msg = readRes.fold(
                onSuccess = { json ->
                    onlineViewModel.importTastePrefsJson(json).fold(
                        onSuccess = { "Preferences restored! Refreshing your Home feed." },
                        onFailure = { "Invalid backup file: ${it.message}" }
                    )
                },
                onFailure = { "Import failed: ${it.message}" }
            )
            statusText = msg
            onMessage(msg)
        }
    }

    val recentHistory = remember(uiState.recentlyPlayedFromDb, uiState.recentTracks) {
        (uiState.recentlyPlayedFromDb.ifEmpty { uiState.recentTracks }).take(20)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(atm.backgroundTop, atm.backgroundBase)))
            .testTag("music_taste_screen")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "taste_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("music_taste_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = atm.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Your Music Taste",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary
                        )
                        Text(
                            text = "Saved permanently on this device",
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary
                        )
                    }
                }
            }

            if (statusText != null) {
                item(key = "taste_status_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF00E5FF).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE2F9FF),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // 1. Selected Genres (highest priority in feed)
            item(key = "taste_selected_genres") {
                TasteSectionCard(title = "Selected Genres", subtitle = "Always prioritized first on Home & in chips") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MusicGenreCatalog.ALL_GENRES.forEach { genre ->
                            val selected = prefs.selectedGenres.any { it.equals(genre, ignoreCase = true) }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = prefs.selectedGenres.toMutableSet()
                                    val match = next.firstOrNull { it.equals(genre, ignoreCase = true) }
                                    if (match != null) next.remove(match) else next.add(genre)
                                    onlineViewModel.updateSelectedGenres(next)
                                },
                                label = { Text(genre) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF00E5FF).copy(alpha = 0.22f),
                                    selectedLabelColor = Color(0xFFEAFBFF),
                                    selectedLeadingIconColor = Color(0xFF00E5FF)
                                ),
                                modifier = Modifier.testTag("taste_genre_${genre.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                            )
                        }
                    }
                }
            }

            // 2. Subgenres
            item(key = "taste_subgenres") {
                TasteSectionCard(title = "Preferred Subgenres", subtitle = "Fine-tune your genre mixes") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MusicGenreCatalog.SUBGENRES.forEach { sub ->
                            val selected = prefs.preferredSubgenres.any { it.equals(sub, ignoreCase = true) }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = prefs.preferredSubgenres.toMutableSet()
                                    val match = next.firstOrNull { it.equals(sub, ignoreCase = true) }
                                    if (match != null) next.remove(match) else next.add(sub)
                                    onlineViewModel.updatePreferredSubgenres(next)
                                },
                                label = { Text(sub) }
                            )
                        }
                    }
                }
            }

            // 3. Moods & Languages
            item(key = "taste_moods_langs") {
                TasteSectionCard(title = "Moods & Languages", subtitle = "Lightly boosts matching tracks without locking out favorites") {
                    Text("Moods", style = MaterialTheme.typography.labelLarge, color = atm.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MusicGenreCatalog.MOODS.forEach { mood ->
                            val selected = mood in prefs.preferredMoods
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = prefs.preferredMoods.toMutableSet()
                                    if (!next.add(mood)) next.remove(mood)
                                    onlineViewModel.updatePreferredMoods(next)
                                },
                                label = { Text(mood) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Languages", style = MaterialTheme.typography.labelLarge, color = atm.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MusicGenreCatalog.LANGUAGES.forEach { lang ->
                            val selected = lang in prefs.preferredLanguages
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = prefs.preferredLanguages.toMutableSet()
                                    if (!next.add(lang)) next.remove(lang)
                                    onlineViewModel.updatePreferredLanguages(next)
                                },
                                label = { Text(lang) }
                            )
                        }
                    }
                }
            }

            // 4. Excluded Genres
            item(key = "taste_excluded") {
                TasteSectionCard(title = "Excluded Genres", subtitle = "Genres you don't want appearing in For You") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MusicGenreCatalog.ALL_GENRES.take(14).forEach { genre ->
                            val excluded = prefs.excludedGenres.any { it.equals(genre, ignoreCase = true) }
                            FilterChip(
                                selected = excluded,
                                onClick = {
                                    val next = prefs.excludedGenres.toMutableSet()
                                    val match = next.firstOrNull { it.equals(genre, ignoreCase = true) }
                                    if (match != null) next.remove(match) else next.add(genre)
                                    onlineViewModel.updateExcludedGenres(next)
                                },
                                label = { Text(genre) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
                                    selectedLabelColor = Color(0xFFFFDAD6)
                                )
                            )
                        }
                    }
                }
            }

            // 5. Configurable 70 / 20 / 10 Balance Ratios
            item(key = "taste_balance_ratios") {
                val sum = (selRatio + relRatio + discRatio).takeIf { it > 0.01f } ?: 1f
                val pSel = ((selRatio / sum) * 100).roundToInt()
                val pRel = ((relRatio / sum) * 100).roundToInt()
                val pDisc = (100 - pSel - pRel).coerceAtLeast(0)
                TasteSectionCard(
                    title = "Recommendation Balance",
                    subtitle = "Default: 70% Selected · 20% Related · 10% Discovery"
                ) {
                    Text("Selected genres: $pSel%", style = MaterialTheme.typography.labelMedium, color = atm.textPrimary)
                    Slider(
                        value = selRatio,
                        onValueChange = { selRatio = it },
                        onValueChangeFinished = { onlineViewModel.updateTasteRatios(selRatio, relRatio, discRatio) },
                        valueRange = 0.20f..0.95f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                    )
                    Text("Related behavior: $pRel%", style = MaterialTheme.typography.labelMedium, color = atm.textPrimary)
                    Slider(
                        value = relRatio,
                        onValueChange = { relRatio = it },
                        onValueChangeFinished = { onlineViewModel.updateTasteRatios(selRatio, relRatio, discRatio) },
                        valueRange = 0.05f..0.60f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF53D6C0), activeTrackColor = Color(0xFF53D6C0))
                    )
                    Text("Discovery outside taste: $pDisc%", style = MaterialTheme.typography.labelMedium, color = atm.textPrimary)
                    Slider(
                        value = discRatio,
                        onValueChange = { discRatio = it },
                        onValueChangeFinished = { onlineViewModel.updateTasteRatios(selRatio, relRatio, discRatio) },
                        valueRange = 0.00f..0.40f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFB39DDB), activeTrackColor = Color(0xFFB39DDB))
                    )
                    OutlinedButton(
                        onClick = {
                            selRatio = 0.70f; relRatio = 0.20f; discRatio = 0.10f
                            onlineViewModel.updateTasteRatios(0.70f, 0.20f, 0.10f)
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset 70 / 20 / 10")
                    }
                }
            }

            // 6. Controls (Personalization ON/OFF, Pause History, Backup/Restore)
            item(key = "taste_controls") {
                TasteSectionCard(title = "Personalization & Privacy", subtitle = "Full local control — no cloud sync") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Personalized recommendations", style = MaterialTheme.typography.bodyLarge, color = atm.textPrimary)
                            Text("Prioritize your selected genres and likes", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                        }
                        Switch(
                            checked = prefs.personalizationEnabled,
                            onCheckedChange = onlineViewModel::setPersonalizationEnabled,
                            modifier = Modifier.testTag("taste_personalization_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pause listening history", style = MaterialTheme.typography.bodyLarge, color = atm.textPrimary)
                            Text("Temporarily stop recording plays & skips", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                        }
                        Switch(
                            checked = prefs.historyPaused,
                            onCheckedChange = onlineViewModel::setHistoryPaused,
                            modifier = Modifier.testTag("taste_pause_history_switch")
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { exportLauncher.launch("gala_music_taste.json") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color(0xFF061117)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("taste_export_btn")
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("taste_import_btn")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                onlineViewModel.clearListeningHistoryOnly()
                                statusText = "Listening history cleared."
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("taste_clear_history_btn")
                        ) {
                            Text("Clear history", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                onlineViewModel.resetRecommendationLearning()
                                statusText = "Learned signals reset (selected genres kept)."
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("taste_reset_learning_btn")
                        ) {
                            Text("Reset learning", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // 7. Recent Listening History (individual removal supported)
            if (recentHistory.isNotEmpty()) {
                item(key = "taste_recent_header") {
                    Text(
                        text = "Recent Listening History (${recentHistory.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = atm.textPrimary
                    )
                }
                items(
                    items = recentHistory,
                    key = { "hist_${RecommendationEngine.stableTrackKey(it)}" }
                ) { track ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = atm.surfaceCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.bodyMedium, color = atm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(track.artist.takeIf { it.isNotBlank() }, track.genre.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onlineViewModel.removeTrackFromRecommendationHistory(track) },
                                modifier = Modifier.testTag("taste_remove_hist_${RecommendationEngine.stableTrackKey(track)}")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove ${track.title} from history",
                                    tint = atm.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasteSectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = atm.surfaceCard.copy(alpha = 0.90f),
        border = BorderStroke(0.8.dp, atm.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = atm.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}
