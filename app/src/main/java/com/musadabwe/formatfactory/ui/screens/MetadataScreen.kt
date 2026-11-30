package com.musadabwe.formatfactory.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.ui.components.FfCard
import com.musadabwe.formatfactory.ui.components.FfJobProgress
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfTextField
import com.musadabwe.formatfactory.ui.components.FfToggle
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.MetadataViewModel

private val MEDIA_MIME = arrayOf("video/*", "audio/*")
private val IMAGE_MIME = arrayOf("image/*")

@Composable
fun MetadataScreen(viewModel: MetadataViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::pickFile)
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::pickCoverArt)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Metadata")
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(FfElevated)
                .border(1.dp, FfBorder)
                .clickable { filePicker.launch(MEDIA_MIME) }
                .padding(16.dp)
        ) {
            Text(
                text = if (uiState.inputName != null) uiState.inputName!!.uppercase() else "TAP TO SELECT FILE",
                fontSize = 12.sp,
                color = if (uiState.inputName != null) FfTextPrimary else FfTextSecondary,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
            )
        }

        uiState.fileInfo?.let { info ->
            Spacer(Modifier.height(16.dp))
            FfSectionHeader("File Info")
            Spacer(Modifier.height(8.dp))
            FfCard(modifier = Modifier.fillMaxWidth()) {
                InfoRow("Format", info.format ?: "UNKNOWN")
                InfoRow("Bitrate", info.bitrate ?: "UNKNOWN")
                InfoRow("Duration", info.durationSec?.let { formatSeconds(it) } ?: "UNKNOWN")
            }
        }

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Editable Tags")
        Spacer(Modifier.height(8.dp))
        FfCard(modifier = Modifier.fillMaxWidth()) {
            FfTextField(uiState.title, viewModel::setTitle, "Title", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.artist, viewModel::setArtist, "Artist", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.album, viewModel::setAlbum, "Album", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.year, viewModel::setYear, "Year", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.genre, viewModel::setGenre, "Genre", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.comment, viewModel::setComment, "Comment", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.track, viewModel::setTrack, "Track Number", Modifier)
        }

        if (uiState.isAudioFile) {
            Spacer(Modifier.height(16.dp))
            FfSectionHeader("Cover Art")
            Spacer(Modifier.height(8.dp))
            FfCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        uiState.coverArtName?.uppercase() ?: "NO COVER ART",
                        fontSize = 12.sp,
                        color = if (uiState.coverArtName != null) FfTextPrimary else FfTextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "CHANGE",
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = FfTextPrimary,
                        modifier = Modifier
                            .clickable { coverPicker.launch(IMAGE_MIME) }
                            .background(FfElevated)
                            .border(1.dp, FfBorder)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    if (uiState.coverArtUri != null) {
                        Text(
                            "REMOVE",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = FfError,
                            modifier = Modifier
                                .clickable { viewModel.removeCoverArt() }
                                .padding(start = 12.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        FfToggle(label = "Strip all metadata on export", checked = uiState.stripAll, onCheckedChange = viewModel::setStripAll)

        uiState.message?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                fontSize = 12.sp,
                color = if (message.startsWith("ERROR")) FfError else FfTextSecondary
            )
        }

        (uiState.jobState as? FfJobState.Running)?.let { running ->
            FfJobProgress(running)
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(24.dp))
        if (uiState.jobState is FfJobState.Running) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Save Metadata") { viewModel.save() }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label.uppercase(), fontSize = 12.sp, color = FfTextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = FfTextPrimary)
    }
}

private fun formatSeconds(sec: Double): String {
    val total = sec.toLong()
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    return "%02d:%02d:%02d".format(h, m, s)
}
