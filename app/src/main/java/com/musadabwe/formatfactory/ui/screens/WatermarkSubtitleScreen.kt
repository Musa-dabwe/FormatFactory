package com.musadabwe.formatfactory.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkColor
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkPosition
import com.musadabwe.formatfactory.ui.components.FfCard
import com.musadabwe.formatfactory.ui.components.FfDropdownRow
import com.musadabwe.formatfactory.ui.components.FfJobProgress
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfSegmentedTabs
import com.musadabwe.formatfactory.ui.components.FfSlider
import com.musadabwe.formatfactory.ui.components.FfTextField
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.SubtitleMode
import com.musadabwe.formatfactory.ui.viewmodel.SubtitleViewModel
import com.musadabwe.formatfactory.ui.viewmodel.WatermarkMode
import com.musadabwe.formatfactory.ui.viewmodel.WatermarkViewModel

private val VIDEO_INPUT_MIME = arrayOf("video/*")
private val IMAGE_INPUT_MIME = arrayOf("image/*")
private val SUBTITLE_MIME = arrayOf("application/x-subrip", "text/vtt", "application/x-ass")

@Composable
fun WatermarkSubtitleScreen(
    watermarkViewModel: WatermarkViewModel = viewModel(),
    subtitleViewModel: SubtitleViewModel = viewModel()
) {
    val wm by watermarkViewModel.uiState.collectAsState()
    val sub by subtitleViewModel.uiState.collectAsState()

    val wmFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            watermarkViewModel.pickFile(it)
            subtitleViewModel.pickFile(it)
        }
    }
    val wmImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(watermarkViewModel::pickImage)
    }
    val subFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(subtitleViewModel::pickFile)
    }
    val subSrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(subtitleViewModel::pickSubtitle)
    }

    Column(
        modifier = Modifier
    ) {
        FfScreenTitle("WATERMARK & SUBTITLES")
        Spacer(Modifier.height(16.dp))

        FileDropZone(label = "SOURCE VIDEO", name = wm.inputName, picker = { wmFilePicker.launch(VIDEO_INPUT_MIME) })
        Spacer(Modifier.height(16.dp))

        // ---------- Watermark ----------
        FfSectionHeader("Watermark")
        Spacer(Modifier.height(8.dp))
        FfSegmentedTabs(
            tabs = listOf("IMAGE", "TEXT", "TIMESTAMP"),
            selectedIndex = wm.mode.ordinal,
            onSelect = { watermarkViewModel.setMode(WatermarkMode.entries[it]) }
        )
        Spacer(Modifier.height(8.dp))
        FfCard(modifier = Modifier.fillMaxWidth()) {
            when (wm.mode) {
                WatermarkMode.IMAGE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (wm.imageName != null) wm.imageName!!.uppercase() else "NO IMAGE SELECTED",
                            fontSize = 12.sp,
                            color = if (wm.imageName != null) FfTextPrimary else FfTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "SELECT",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = FfTextPrimary,
                            modifier = Modifier
                                .clickable { wmImagePicker.launch(IMAGE_INPUT_MIME) }
                                .background(FfElevated)
                                .border(1.dp, FfBorder)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                WatermarkMode.TEXT -> {
                    FfTextField(
                        value = wm.text,
                        onValueChange = watermarkViewModel::setText,
                        placeholder = "WATERMARK TEXT"
                    )
                    Spacer(Modifier.height(12.dp))
                    FfSlider(
                        label = "Font Size",
                        value = ((wm.fontSize - 12) / 60f).coerceIn(0f, 1f),
                        valueText = wm.fontSize.toString(),
                        onValueChange = { watermarkViewModel.setFontSize((it * 60 + 12).toInt()) },
                        steps = 59
                    )
                    Spacer(Modifier.height(8.dp))
                    ColorDropdown(selected = wm.textColor, onSelect = watermarkViewModel::setTextColor)
                }

                WatermarkMode.TIMESTAMP -> {
                    Spacer(Modifier.height(4.dp))
                    TimestampFormatDropdown(fmt = wm.timeFormat, onSelect = watermarkViewModel::setTimeFormat)
                    Spacer(Modifier.height(8.dp))
                    FfSlider(
                        label = "Font Size",
                        value = ((wm.timestampFontSize - 12) / 60f).coerceIn(0f, 1f),
                        valueText = wm.timestampFontSize.toString(),
                        onValueChange = { watermarkViewModel.setTimestampFontSize((it * 60 + 12).toInt()) },
                        steps = 59
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            PositionDropdown(position = wm.position, onSelect = watermarkViewModel::setPosition)
            Spacer(Modifier.height(8.dp))
            FfSlider(
                label = "Opacity",
                value = wm.opacity,
                valueText = "${(wm.opacity * 100).toInt()}%",
                onValueChange = watermarkViewModel::setOpacity
            )
        }
        Spacer(Modifier.height(16.dp))

        // ---------- Subtitles ----------
        FfSectionHeader("Subtitles")
        Spacer(Modifier.height(8.dp))
        FfSegmentedTabs(
            tabs = listOf("SOFT", "HARD", "EXTRACT", "REMOVE"),
            selectedIndex = sub.mode.ordinal,
            onSelect = { subtitleViewModel.setMode(SubtitleMode.entries[it]) }
        )
        Spacer(Modifier.height(8.dp))
        FfCard(modifier = Modifier.fillMaxWidth()) {
            when (sub.mode) {
                SubtitleMode.SOFT, SubtitleMode.HARD -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (sub.subtitleName != null) sub.subtitleName!!.uppercase() else "NO SUBTITLE FILE",
                            fontSize = 12.sp,
                            color = if (sub.subtitleName != null) FfTextPrimary else FfTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "SELECT",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = FfTextPrimary,
                            modifier = Modifier
                                .clickable { subSrcPicker.launch(SUBTITLE_MIME) }
                                .background(FfElevated)
                                .border(1.dp, FfBorder)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        if (sub.subtitleName != null) {
                            Text(
                                "REMOVE",
                                fontSize = 11.sp,
                                letterSpacing = 1.sp,
                                color = FfError,
                                modifier = Modifier
                                    .clickable { subtitleViewModel.removeSubtitle() }
                                    .padding(start = 12.dp)
                            )
                        }
                    }
                }

                SubtitleMode.EXTRACT, SubtitleMode.REMOVE -> {
                    Text(
                        "OPERATES ON THE EMBEDDED SUBS OF THE SOURCE VIDEO",
                        fontSize = 11.sp,
                        color = FfTextSecondary
                    )
                }
            }
        }

        val message = wm.message ?: sub.message
        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                text = it,
                fontSize = 12.sp,
                color = if (it.startsWith("ERROR")) FfError else FfTextSecondary
            )
        }

        val runningJob = (sub.jobState as? FfJobState.Running) ?: (wm.jobState as? FfJobState.Running)
        runningJob?.let {
            FfJobProgress(it)
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(24.dp))
        val running = wm.jobState is FfJobState.Running || sub.jobState is FfJobState.Running
        if (running) {
            FfSecondaryButton(text = "Cancel") { watermarkViewModel.cancel(); subtitleViewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Apply & Export") {
                if (sub.subtitleUri != null) subtitleViewModel.apply() else watermarkViewModel.apply()
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun FileDropZone(label: String, name: String?, picker: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(FfElevated)
            .border(1.dp, FfBorder)
            .clickable(onClick = picker)
            .padding(16.dp)
    ) {
        Column(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 11.sp, letterSpacing = 1.sp, color = FfTextSecondary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (name != null) name.uppercase() else "TAP TO SELECT FILE",
                fontSize = 12.sp,
                color = if (name != null) FfTextPrimary else FfTextSecondary
            )
        }
    }
}

@Composable
private fun PositionDropdown(position: WatermarkPosition, onSelect: (WatermarkPosition) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FfDropdownRow(label = "Position", value = position.name, onClick = { open = !open })
    if (open) {
        WatermarkPosition.entries.forEach { option ->
            Text(
                text = option.name,
                fontSize = 13.sp,
                color = if (position == option) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(option); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun ColorDropdown(selected: WatermarkColor, onSelect: (WatermarkColor) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FfDropdownRow(label = "Color", value = selected.name, onClick = { open = !open })
    if (open) {
        WatermarkColor.entries.forEach { option ->
            Text(
                text = option.name,
                fontSize = 13.sp,
                color = if (selected == option) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(option); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun TimestampFormatDropdown(fmt: String, onSelect: (String) -> Unit) {
    val options = listOf("HH:MM:SS" to "hms", "MM:SS" to "hms\\:ms", "SS" to "hh\\:mm\\:ss")
    var open by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.second == fmt }?.first ?: "HH:MM:SS"
    FfDropdownRow(label = "Time Format", value = label, onClick = { open = !open })
    if (open) {
        options.forEach { (display, body) ->
            Text(
                text = display,
                fontSize = 13.sp,
                color = if (body == fmt) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(body); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}
