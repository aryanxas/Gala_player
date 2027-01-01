package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.TrackUtils
import com.example.share.ResolvedShareMedia
import com.example.share.ShareDownloadProgress
import com.example.share.ShareDownloadUiState
import com.example.share.ShareFormatOption
import com.example.share.ShareMediaLinkParser
import com.example.share.ShareMediaRepository
import com.example.share.SharePlatform
import com.example.share.ShareSubtitleOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val FormatOverlayBg = Color(0xFF121214)
private val FormatCardBg = Color(0xFF1A1A1E)
private val FormatBadgeBg = Color(0xFF2B2B30)
private val FormatMutedText = Color(0xFF94949C)
private val FormatAccentYellow = Color(0xFFFFD21E)
private val FormatUncheckedRing = Color(0xFF5D5D66)

@Composable
fun ShareDownloadOverlay(
    sharedUrl: String,
    onDismiss: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onDownloadFinished: (ShareDownloadProgress.Success) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember(context) { ShareMediaRepository(context) }
    val scope = rememberCoroutineScope()

    var uiState by remember(sharedUrl) {
        mutableStateOf<ShareDownloadUiState>(
            ShareDownloadUiState.Loading(sharedUrl, ShareMediaLinkParser.detectPlatform(sharedUrl))
        )
    }
    var selectedOptionId by remember(sharedUrl) { mutableStateOf<String?>(null) }
    var showSubtitlePicker by remember(sharedUrl) { mutableStateOf(false) }
    var selectedSubtitle by remember(sharedUrl) { mutableStateOf<ShareSubtitleOption?>(null) }
    var progressState by remember(sharedUrl) { mutableStateOf<ShareDownloadProgress>(ShareDownloadProgress.Idle) }
    var activeDownloadJob by remember { mutableStateOf<Job?>(null) }

    fun loadLink() {
        val platform = ShareMediaLinkParser.detectPlatform(sharedUrl)
        uiState = ShareDownloadUiState.Loading(sharedUrl, platform)
        progressState = ShareDownloadProgress.Idle
        scope.launch {
            val res = repository.resolveMedia(sharedUrl)
            uiState = res.fold(
                onSuccess = { media ->
                    selectedOptionId = media.defaultSelection()?.id
                    ShareDownloadUiState.Ready(media)
                },
                onFailure = { err ->
                    ShareDownloadUiState.Error(
                        url = sharedUrl,
                        platform = platform,
                        message = err.message ?: "Unable to fetch media formats for this link."
                    )
                }
            )
        }
    }

    LaunchedEffect(sharedUrl) {
        loadLink()
    }

    BackHandler {
        if (showSubtitlePicker) {
            showSubtitlePicker = false
        } else {
            activeDownloadJob?.cancel()
            onDismiss()
        }
    }

    val readyMedia = (uiState as? ShareDownloadUiState.Ready)?.media
    val selectedOption = remember(readyMedia, selectedOptionId) {
        readyMedia?.allDownloadableOptions?.firstOrNull { it.id == selectedOptionId }
    }
    val isDownloading = progressState is ShareDownloadProgress.Running

    Surface(
        color = FormatOverlayBg,
        modifier = modifier
            .fillMaxSize()
            .testTag("share_download_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar matching screenshot: Back arrow + "More formats"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (showSubtitlePicker) {
                            showSubtitlePicker = false
                        } else {
                            activeDownloadJob?.cancel()
                            onDismiss()
                        }
                    },
                    modifier = Modifier.testTag("share_overlay_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showSubtitlePicker) "Subtitles/CC" else "More formats",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = {
                        activeDownloadJob?.cancel()
                        onOpenInBrowser(sharedUrl)
                    },
                    modifier = Modifier.testTag("share_overlay_open_browser")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = "Open in Gala Browser",
                        tint = FormatMutedText
                    )
                }
            }

            // Body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (val state = uiState) {
                    is ShareDownloadUiState.Loading -> {
                        ShareLoadingBody(url = state.url, platform = state.platform)
                    }

                    is ShareDownloadUiState.Error -> {
                        ShareErrorBody(
                            platform = state.platform,
                            message = state.message,
                            onRetry = { loadLink() },
                            onOpenInBrowser = { onOpenInBrowser(state.url) }
                        )
                    }

                    is ShareDownloadUiState.Ready -> {
                        if (showSubtitlePicker) {
                            SubtitlePickerList(
                                subtitles = state.media.subtitleOptions,
                                selected = selectedSubtitle,
                                onSelect = { sub ->
                                    selectedSubtitle = sub
                                    showSubtitlePicker = false
                                    activeDownloadJob?.cancel()
                                    activeDownloadJob = scope.launch {
                                        progressState = ShareDownloadProgress.Running("Downloading subtitles…", 0.1f)
                                        val res = repository.downloadSubtitle(state.media, sub) { prog ->
                                            progressState = prog
                                        }
                                        progressState = res.fold(
                                            onSuccess = { done ->
                                                onDownloadFinished(done)
                                                done
                                            },
                                            onFailure = { err ->
                                                ShareDownloadProgress.Failure(err.message ?: "Subtitle download failed")
                                            }
                                        )
                                    }
                                }
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 18.dp)
                            ) {
                                item(key = "preview_header") {
                                    ShareMediaPreviewHeader(media = state.media)
                                }

                                state.media.noticeMessage?.let { notice ->
                                    item(key = "notice_banner") {
                                        NoticeBanner(
                                            message = notice,
                                            showOpenBrowser = state.media.isLoginOrRestrictionLikely || state.media.videoOptions.isEmpty(),
                                            onOpenInBrowser = { onOpenInBrowser(state.media.sourceUrl) }
                                        )
                                    }
                                }

                                // Music section
                                if (state.media.musicOptions.isNotEmpty()) {
                                    item(key = "sec_music") {
                                        FormatSectionHeader("Music")
                                    }
                                    items(
                                        items = state.media.musicOptions,
                                        key = { it.id }
                                    ) { opt ->
                                        FormatOptionRow(
                                            option = opt,
                                            icon = Icons.Rounded.MusicNote,
                                            selected = opt.id == selectedOptionId,
                                            onClick = { if (!isDownloading) selectedOptionId = opt.id }
                                        )
                                    }
                                }

                                // Video section
                                if (state.media.videoOptions.isNotEmpty()) {
                                    item(key = "sec_video") {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        FormatSectionHeader("Video")
                                    }
                                    items(
                                        items = state.media.videoOptions,
                                        key = { it.id }
                                    ) { opt ->
                                        FormatOptionRow(
                                            option = opt,
                                            icon = Icons.Rounded.SmartDisplay,
                                            selected = opt.id == selectedOptionId,
                                            onClick = { if (!isDownloading) selectedOptionId = opt.id }
                                        )
                                    }
                                }

                                // Image section
                                if (state.media.imageOptions.isNotEmpty()) {
                                    item(key = "sec_image") {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        FormatSectionHeader("Image")
                                    }
                                    items(
                                        items = state.media.imageOptions,
                                        key = { it.id }
                                    ) { opt ->
                                        FormatOptionRow(
                                            option = opt,
                                            icon = Icons.Rounded.Image,
                                            selected = opt.id == selectedOptionId,
                                            onClick = { if (!isDownloading) selectedOptionId = opt.id }
                                        )
                                    }
                                }

                                // Subtitles/CC row (matches screenshot footer row)
                                item(key = "subtitles_cc_row") {
                                    val subCount = state.media.subtitleOptions.size
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .clickable(enabled = subCount > 0 && !isDownloading) {
                                                showSubtitlePicker = true
                                            }
                                            .padding(horizontal = 20.dp)
                                            .testTag("share_subtitles_row"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ClosedCaption,
                                            contentDescription = null,
                                            tint = if (subCount > 0) Color.White.copy(alpha = 0.85f) else FormatMutedText.copy(alpha = 0.45f),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Subtitles/CC",
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 15.5.sp
                                                ),
                                                color = if (subCount > 0) Color.White.copy(alpha = 0.88f) else FormatMutedText.copy(alpha = 0.45f)
                                            )
                                            if (subCount > 0) {
                                                Text(
                                                    text = selectedSubtitle?.languageName ?: "$subCount available · tap to save",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = FormatMutedText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = if (subCount > 0) FormatMutedText else FormatMutedText.copy(alpha = 0.3f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ShareDownloadUiState.Idle -> Unit
                }
            }

            // Bottom sticky action bar with yellow pill download button
            HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FormatOverlayBg)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (val prog = progressState) {
                    is ShareDownloadProgress.Running -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = prog.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(prog.progress * 100).toInt().coerceIn(0, 100)}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = FormatAccentYellow
                            )
                        }
                        LinearProgressIndicator(
                            progress = { prog.progress.coerceIn(0.02f, 1f) },
                            color = FormatAccentYellow,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }

                    is ShareDownloadProgress.Success -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1D2D21))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Saved to ${prog.displayPath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is ShareDownloadProgress.Failure -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF331C1E))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = prog.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    ShareDownloadProgress.Idle -> Unit
                }

                val canStart = readyMedia != null && selectedOption != null && !isDownloading && !showSubtitlePicker
                Button(
                    onClick = {
                        val media = readyMedia ?: return@Button
                        val opt = selectedOption ?: return@Button
                        activeDownloadJob?.cancel()
                        activeDownloadJob = scope.launch {
                            progressState = ShareDownloadProgress.Running("Starting download…", 0.02f)
                            val res = repository.downloadFormat(media, opt) { prog ->
                                progressState = prog
                            }
                            progressState = res.fold(
                                onSuccess = { done ->
                                    onDownloadFinished(done)
                                    done
                                },
                                onFailure = { err ->
                                    ShareDownloadProgress.Failure(err.message ?: "Download failed.")
                                }
                            )
                        }
                    },
                    enabled = canStart,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FormatAccentYellow,
                        contentColor = Color(0xFF141414),
                        disabledContainerColor = FormatAccentYellow.copy(alpha = 0.35f),
                        disabledContentColor = Color(0xFF141414).copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("share_download_confirm_button")
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            color = Color(0xFF141414),
                            strokeWidth = 2.4.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "downloading...",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "download",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareMediaPreviewHeader(media: ResolvedShareMedia) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(FormatCardBg)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 76.dp, height = 54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (media.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = media.thumbnailUrl,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.SmartDisplay,
                    contentDescription = null,
                    tint = FormatMutedText
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(media.platform.badgeColorHex).copy(alpha = 0.22f)
                ) {
                    Text(
                        text = media.platform.displayName,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = Color(media.platform.badgeColorHex),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (media.durationSeconds > 0L) {
                    Text(
                        text = TrackUtils.formatDuration(media.durationSeconds * 1000L),
                        style = MaterialTheme.typography.labelSmall,
                        color = FormatMutedText
                    )
                }
            }
            Text(
                text = media.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (media.author.isNotBlank()) {
                Text(
                    text = media.author,
                    style = MaterialTheme.typography.labelSmall,
                    color = FormatMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FormatSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp
        ),
        color = FormatMutedText,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    )
}

@Composable
private fun FormatOptionRow(
    option: ShareFormatOption,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val sizeText = ShareMediaLinkParser.formatFileSize(option.estimatedBytes)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp)
            .testTag("share_format_option_${option.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else FormatMutedText,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!option.badge.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = FormatBadgeBg
                    ) {
                        Text(
                            text = option.badge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (option.subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = option.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = FormatMutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (sizeText.isNotBlank()) {
            Text(
                text = sizeText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                ),
                color = Color.White.copy(alpha = 0.82f)
            )
            Spacer(modifier = Modifier.width(14.dp))
        }
        // Circular radio selector matching the screenshot (yellow filled checkmark when selected)
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) FormatAccentYellow else Color.Transparent)
                .border(
                    width = if (selected) 0.dp else 1.5.dp,
                    color = if (selected) Color.Transparent else FormatUncheckedRing,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = Color(0xFF141414),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun NoticeBanner(
    message: String,
    showOpenBrowser: Boolean,
    onOpenInBrowser: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF232118))
            .border(1.dp, FormatAccentYellow.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f)
        )
        if (showOpenBrowser) {
            OutlinedButton(
                onClick = onOpenInBrowser,
                border = BorderStroke(1.dp, FormatAccentYellow.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(50),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, tint = FormatAccentYellow, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open in Gala Browser", color = FormatAccentYellow, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ShareLoadingBody(url: String, platform: SharePlatform) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(color = FormatAccentYellow, strokeWidth = 3.dp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Fetching ${platform.displayName} formats…",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = url,
            style = MaterialTheme.typography.labelSmall,
            color = FormatMutedText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShareErrorBody(
    platform: SharePlatform,
    message: String,
    onRetry: () -> Unit,
    onOpenInBrowser: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = Color(0xFFFF6B6B),
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Couldn't load ${platform.displayName} link",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = FormatMutedText
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(50),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry")
            }
            Button(
                onClick = onOpenInBrowser,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FormatAccentYellow,
                    contentColor = Color(0xFF141414)
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open in Browser", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SubtitlePickerList(
    subtitles: List<ShareSubtitleOption>,
    selected: ShareSubtitleOption?,
    onSelect: (ShareSubtitleOption) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        items(items = subtitles, key = { it.id }) { sub ->
            val isChosen = selected?.id == sub.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(sub) }
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .testTag("share_subtitle_item_${sub.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.ClosedCaption,
                    contentDescription = null,
                    tint = if (isChosen) FormatAccentYellow else FormatMutedText,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sub.languageName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = Color.White
                    )
                    Text(
                        text = sub.formatExtension.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = FormatMutedText
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download subtitle",
                    tint = FormatAccentYellow,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
