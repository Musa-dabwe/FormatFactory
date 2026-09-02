package com.musadabwe.formatfactory.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.ui.components.FfCard
import com.musadabwe.formatfactory.ui.components.FfDropdownRow
import com.musadabwe.formatfactory.ui.components.FfOutputChip
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfSegmentedTabs
import com.musadabwe.formatfactory.ui.components.FfSlider
import com.musadabwe.formatfactory.ui.components.FfToggle
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.ConvertMode
import com.musadabwe.formatfactory.ui.viewmodel.ConvertUiState
import com.musadabwe.formatfactory.ui.viewmodel.ConvertViewModel
import com.musadabwe.formatfactory.ui.viewmodel.Resolution
import com.musadabwe.formatfactory.ui.viewmodel.display

private val VIDEO_FORMATS = listOf("MP4", "MKV", "AVI", "MOV", "WEBM")
private val AUDIO_FORMATS = listOf("MP3", "AAC", "M4A", "OGG", "FLAC", "WAV")
private val INPUT_MIME_TYPES = arrayOf("video/*", "audio/*", "image/*")

@Composable
fun ConvertScreen(viewModel: ConvertViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::pickFile)
    }
    val dirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::pickOutputDir)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            FfScreenTitle("Format Factory")
            Row {
                Text("PRESETS", fontSize = 11.sp, letterSpacing = 1.sp, color = FfTextSecondary, modifier = Modifier.padding(end = 12.dp))
                Text("SETTINGS", fontSize = 11.sp, letterSpacing = 1.sp, color = FfTextSecondary)
            }
        }
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(FfElevated)
                .border(1.dp, FfBorder)
                .clickable { filePicker.launch(INPUT_MIME_TYPES) }
                .padding(16.dp),
        ) {
            Text(
                text = if (uiState.inputName != null) uiState.inputName!!.uppercase() else "TAP TO SELECT FILE OR DROP MEDIA HERE",
                fontSize = 12.sp,
                color = if (uiState.inputName != null) FfTextPrimary else FfTextSecondary,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
            )
        }

        Spacer(Modifier.height(16.dp))

        FfSegmentedTabs(
            tabs = listOf("VIDEO", "AUDIO"),
            selectedIndex = uiState.mode.ordinal,
            onSelect = { viewModel.setMode(ConvertMode.entries[it]) }
        )

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Output Format")
        Spacer(Modifier.height(8.dp))
        val formats = if (uiState.mode == ConvertMode.VIDEO) VIDEO_FORMATS else AUDIO_FORMATS
        Row(modifier = Modifier.fillMaxWidth()) {
            formats.forEach { fmt ->
                FfOutputChip(
                    text = fmt,
                    selected = uiState.outputFormat == fmt,
                    onClick = { viewModel.setOutputFormat(fmt) },
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Video Settings")
        Spacer(Modifier.height(8.dp))
        FfCard(modifier = Modifier.fillMaxWidth()) {
            CodecDropdown(viewModel, uiState)
            Spacer(Modifier.height(10.dp))
            ResolutionDropdown(viewModel, uiState)
            FfSlider(
                label = "CRF Quality",
                value = uiState.crf / 51f,
                valueText = uiState.crf.toString(),
                onValueChange = { viewModel.setCrf((it * 51).toInt()) }
            )
            FfSlider(
                label = "Bitrate (kbps)",
                value = ((uiState.bitrateKbps - 0) / 20_000f).coerceIn(0f, 1f),
                valueText = uiState.bitrateKbps.toString(),
                onValueChange = { viewModel.setBitrate((it * 20_000).toInt()) }
            )
            FfToggle(
                label = "Two-Pass Encoding",
                checked = uiState.twoPass,
                onCheckedChange = viewModel::setTwoPass
            )
            FfToggle(
                label = "Hardware Acceleration",
                checked = uiState.hardwareAccel,
                onCheckedChange = viewModel::setHardwareAccel
            )
        }

        uiState.message?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                fontSize = 12.sp,
                color = if (message.startsWith("ERROR")) FfError else FfTextSecondary
            )
        }
        if (uiState.jobState is FfJobState.Running) {
            Spacer(Modifier.height(12.dp))
            Text("CONVERTING...", fontSize = 12.sp, color = FfTextPrimary)
        }

        Spacer(Modifier.height(24.dp))
        if (uiState.jobState is FfJobState.Running) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Convert Now") { viewModel.convert() }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CodecDropdown(viewModel: ConvertViewModel, uiState: ConvertUiState) {
    var open by remember { mutableStateOf(false) }
    FfDropdownRow(
        label = "Codec",
        value = uiState.videoCodec.display,
        onClick = { open = !open }
    )
    if (open) {
        listOf(VideoCodec.H264, VideoCodec.H265, VideoCodec.VP9).forEach { option ->
            Text(
                text = option.display,
                fontSize = 13.sp,
                color = if (uiState.videoCodec == option) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setVideoCodec(option); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun ResolutionDropdown(viewModel: ConvertViewModel, uiState: ConvertUiState) {
    var open by remember { mutableStateOf(false) }
    FfDropdownRow(
        label = "Resolution",
        value = uiState.resolution.display,
        onClick = { open = !open }
    )
    if (open) {
        Resolution.entries.forEach { option ->
            Text(
                text = option.display,
                fontSize = 13.sp,
                color = if (uiState.resolution == option) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setResolution(option); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}