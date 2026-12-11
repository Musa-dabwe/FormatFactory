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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.AudioFilterValues
import com.musadabwe.formatfactory.data.ffmpeg.ContainerPolicy
import com.musadabwe.formatfactory.data.ffmpeg.CopyProgress
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.Timecode
import com.musadabwe.formatfactory.ui.components.FfCard
import com.musadabwe.formatfactory.ui.components.FfDropdownRow
import com.musadabwe.formatfactory.ui.components.FfJobProgress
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
import com.musadabwe.formatfactory.ui.viewmodel.autoLabel
import com.musadabwe.formatfactory.ui.viewmodel.display
import kotlin.math.roundToInt

private val VIDEO_FORMATS = listOf("MP4", "MKV", "AVI", "MOV", "WEBM")
private val AUDIO_FORMATS = listOf("MP3", "AAC", "M4A", "OGG", "FLAC", "WAV")
private val INPUT_MIME_TYPES = arrayOf("video/*", "audio/*", "image/*")

@Composable
fun ConvertScreen(
    viewModel: ConvertViewModel = viewModel(),
    onOpenGif: () -> Unit = {}
) {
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
            if (uiState.inputName != null) {
                Column(
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                ) {
                    Text(
                        text = uiState.inputName!!.uppercase(),
                        fontSize = 12.sp,
                        color = FfTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    val readyParts = mutableListOf("READY")
                    uiState.inputSizeBytes?.let { readyParts += CopyProgress.formatBytes(it) }
                    (uiState.inputDurationSec ?: uiState.probeResult?.durationSec)?.let {
                        readyParts += Timecode.formatClock(it)
                    }
                    Text(
                        text = readyParts.joinToString(" · "),
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = FfTextSecondary
                    )
                }
                Text(
                    text = "CLEAR",
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = FfTextSecondary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clickable { viewModel.clearFile() }
                        .padding(4.dp)
                )
            } else {
                Text(
                    text = "TAP TO SELECT FILE OR DROP MEDIA HERE",
                    fontSize = 12.sp,
                    color = FfTextSecondary,
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                )
            }
        }

        uiState.probeResult?.let { probe ->
            Spacer(Modifier.height(6.dp))
            val parts = mutableListOf<String>()
            probe.video?.let { v ->
                val res = if (v.width != null && v.height != null) "${v.width}x${v.height}" else null
                val codec = v.codec?.uppercase() ?: null
                val rot = if (v.rotationDegrees != 0) "${v.rotationDegrees}deg" else null
                if (res != null || codec != null) parts += listOfNotNull(res, codec, rot).joinToString(" · ")
            }
            probe.audio?.let { a ->
                val sr = a.sampleRate?.let { "${it / 1000}KHZ" }
                if (sr != null) parts += sr
            }
            probe.bitrate?.let { bps ->
                val mbps = bps.toDoubleOrNull()?.let { "%.1f MBPS".format(it / 1_000_000) }
                if (mbps != null) parts += mbps
            }
            if (parts.isNotEmpty()) {
                Text(
                    text = "SOURCE: ${parts.joinToString(" · ")}",
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = FfTextSecondary
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // VIDEO/AUDIO selection is derived from the ViewModel mode, not kept in
        // local state, so clearing the input or recreating the screen cannot
        // leave the highlighted tab out of sync with the visible panel.
        var effectsSelected by rememberSaveable { mutableStateOf(false) }
        val selectedTab = when {
            uiState.mode == ConvertMode.AUDIO -> 1
            effectsSelected -> 2
            else -> 0
        }

        FfSegmentedTabs(
            tabs = listOf("VIDEO", "AUDIO", "EFFECTS", "GIF"),
            selectedIndex = selectedTab,
            disabledIndices = if (uiState.mode == ConvertMode.AUDIO) setOf(2) else emptySet(),
            onSelect = { index ->
                when (index) {
                    0 -> { viewModel.setMode(ConvertMode.VIDEO); effectsSelected = false }
                    1 -> { viewModel.setMode(ConvertMode.AUDIO); effectsSelected = false }
                    2 -> if (uiState.mode == ConvertMode.VIDEO) effectsSelected = true
                    3 -> onOpenGif()
                }
            }
        )
        Spacer(Modifier.height(16.dp))

        if (selectedTab == 2) {
            WatermarkSubtitleScreen()
        } else {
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

        if (uiState.mode == ConvertMode.VIDEO) {
            Spacer(Modifier.height(16.dp))
            FfSectionHeader("Video Settings")
            Spacer(Modifier.height(8.dp))
            FfCard(modifier = Modifier.fillMaxWidth()) {
                CodecDropdown(viewModel, uiState)
                Spacer(Modifier.height(10.dp))
                ResolutionDropdown(viewModel, uiState)
                FfToggle(
                    label = "Hardware Acceleration",
                    checked = uiState.hardwareAccel,
                    onCheckedChange = viewModel::setHardwareAccel
                )
            }
        }

        if (uiState.mode == ConvertMode.AUDIO) {
            Spacer(Modifier.height(16.dp))
            FfSectionHeader("Audio Filters")
            Spacer(Modifier.height(8.dp))
            FfCard(modifier = Modifier.fillMaxWidth()) {
                val filters = uiState.audioFilters
                val dbLimit = AudioFilterValues.DB_LIMIT.toFloat()
                val dbSpan = dbLimit * 2f
                val tempoSpan = AudioFilterValues.TEMPO_MAX - AudioFilterValues.TEMPO_MIN
                FfSlider(
                    label = "Volume (dB)",
                    value = ((filters.volumeDb + dbLimit) / dbSpan).coerceIn(0f, 1f),
                    valueText = "${signed(filters.volumeDb.toInt())} dB",
                    onValueChange = { viewModel.setFilterVolume(it * dbSpan - dbLimit) },
                    steps = 23
                )
                FfToggle(
                    label = "Normalize (EBU R128)",
                    checked = filters.normalize,
                    onCheckedChange = viewModel::setFilterNormalize
                )
                FfToggle(
                    label = "Noise Reduction",
                    checked = filters.noiseReduce,
                    onCheckedChange = viewModel::setFilterNoiseReduce
                )
                FfSlider(
                    label = "Tempo",
                    value = ((filters.tempo - AudioFilterValues.TEMPO_MIN) / tempoSpan).coerceIn(0f, 1f),
                    valueText = "${formatTempo(filters.tempo)}x",
                    onValueChange = { viewModel.setFilterTempo(it * tempoSpan + AudioFilterValues.TEMPO_MIN) },
                    steps = 5
                )
                FfSlider(
                    label = "Pitch Shift (st)",
                    value = ((filters.pitchSemitones + 12f) / 24f).coerceIn(0f, 1f),
                    valueText = signed(filters.pitchSemitones),
                    onValueChange = { viewModel.setFilterPitch((it * 24f - 12f).roundToInt()) },
                    steps = 23
                )
                FfSectionHeader("Equalizer")
                Spacer(Modifier.height(4.dp))
                FFmpegCommandBuilder.EQ_FREQUENCIES_HZ.forEachIndexed { index, freq ->
                    EqBandRow(
                        label = freqLabel(freq),
                        value = if (index < filters.eqGainsDb.size) filters.eqGainsDb[index] else 0f,
                        onValueChange = { viewModel.setFilterEqBand(index, it) }
                    )
                }
            }
        }

        uiState.message?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                fontSize = 12.sp,
                color = if (message.startsWith("ERROR")) FfError else FfTextSecondary
            )
        }
        when (val job = uiState.jobState) {
            is FfJobState.Preparing, is FfJobState.Running -> {
                Spacer(Modifier.height(12.dp))
                FfJobProgress(job)
            }
            else -> {}
        }

        Spacer(Modifier.height(24.dp))
        if (FfJobState.isBusy(uiState.jobState)) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Convert Now") { viewModel.convert() }
        }
        Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CodecDropdown(viewModel: ConvertViewModel, uiState: ConvertUiState) {
    var open by remember { mutableStateOf(false) }
    val effective = uiState.effectiveVideoCodec
    val value = if (uiState.videoCodecAuto) {
        effective?.autoLabel(uiState.codecEncoderMap) ?: "AUTO (NONE)"
    } else {
        uiState.videoCodec.display(uiState.codecEncoderMap)
    }
    FfDropdownRow(
        label = "Codec",
        value = value,
        onClick = { open = !open }
    )
    if (open) {
        // Only codecs this container can carry and this device can encode.
        // COPY is always offered because it keeps the source stream as-is.
        val available = uiState.availableVideoCodecs
        val manualOptions = ContainerPolicy.allowedVideo(uiState.outputFormat)
            .filter { it in available } + VideoCodec.COPY
        DropdownOption(
            text = effective?.autoLabel(uiState.codecEncoderMap) ?: "AUTO",
            selected = uiState.videoCodecAuto
        ) {
            viewModel.setAutoCodec()
            open = false
        }
        manualOptions.forEach { option ->
            DropdownOption(
                text = option.display(uiState.codecEncoderMap),
                selected = !uiState.videoCodecAuto && uiState.videoCodec == option
            ) {
                viewModel.setVideoCodec(option)
                open = false
            }
        }
    }
}

@Composable
private fun ResolutionDropdown(viewModel: ConvertViewModel, uiState: ConvertUiState) {
    var open by remember { mutableStateOf(false) }
    val source = uiState.sourceSize
    // COPY keeps the source frames, so the row is informational only.
    val locked = uiState.resolutionLocked
    FfDropdownRow(
        label = "Resolution",
        value = if (locked) "SOURCE" else uiState.resolution.label(source),
        hint = if (locked) "COPY KEEPS ORIGINAL SIZE" else null,
        enabled = !locked,
        onClick = { open = !open }
    )
    if (open && !locked) {
        Resolution.entries
            .filter { it == Resolution.SOURCE || it.targetSize(source) != null }
            .forEach { option ->
                DropdownOption(
                    text = option.label(source),
                    selected = uiState.resolution == option
                ) {
                    viewModel.setResolution(option)
                    open = false
                }
            }
    }
}

@Composable
private fun DropdownOption(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = if (selected) FfTextPrimary else FfTextSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(FfElevated)
            .border(1.dp, FfBorder)
            .padding(vertical = 10.dp)
    )
}

@Composable
private fun EqBandRow(label: String, value: Float, onValueChange: (Float) -> Unit) {
    val dbLimit = AudioFilterValues.DB_LIMIT.toFloat()
    val dbSpan = dbLimit * 2f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FfSlider(
            label = label,
            value = ((value + dbLimit) / dbSpan).coerceIn(0f, 1f),
            valueText = signed(value.toInt()),
            onValueChange = { onValueChange(it * dbSpan - dbLimit) },
            modifier = Modifier.weight(1f),
            steps = 23
        )
    }
}

private fun signed(value: Int): String =
    if (value > 0) "+$value" else value.toString()

private fun formatTempo(tempo: Float): String {
    val s = if (tempo == tempo.toInt().toFloat()) tempo.toInt().toString() else tempo.toString()
    return s
}

private fun freqLabel(freq: Long): String = when (freq) {
    1000L -> "1KHZ"
    12000L -> "12KHZ"
    16000L -> "16KHZ"
    20000L -> "20KHZ"
    else -> "${freq}HZ"
}