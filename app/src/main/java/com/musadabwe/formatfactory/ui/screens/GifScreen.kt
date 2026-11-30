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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.ui.components.FfDropdownRow
import com.musadabwe.formatfactory.ui.components.FfJobProgress
import com.musadabwe.formatfactory.ui.components.FfOutputChip
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfSegmentedTabs
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.GifFps
import com.musadabwe.formatfactory.ui.viewmodel.GifLoopMode
import com.musadabwe.formatfactory.ui.viewmodel.GifViewModel
import com.musadabwe.formatfactory.ui.viewmodel.GifWidth

private val GIF_INPUT_MIME = arrayOf("video/*", "image/gif")

@Composable
fun GifScreen(viewModel: GifViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::pickFile)
    }

    var loopOpen by remember { mutableStateOf(false) }
    var countText by remember { mutableStateOf("3") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("GIF (Create)")
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(FfElevated)
                .border(1.dp, FfBorder)
                .clickable { filePicker.launch(GIF_INPUT_MIME) }
                .padding(16.dp)
        ) {
            Text(
                text = if (uiState.inputName != null) uiState.inputName!!.uppercase() else "TAP TO SELECT VIDEO OR GIF SOURCE",
                fontSize = 12.sp,
                color = if (uiState.inputName != null) FfTextPrimary else FfTextSecondary,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
            )
        }

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Output Width")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GifWidth.entries.forEach { option ->
                FfOutputChip(
                    text = option.display,
                    selected = uiState.width == option,
                    onClick = { viewModel.setWidth(option) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Frame Rate")
        Spacer(Modifier.height(8.dp))
        FfSegmentedTabs(
            tabs = GifFps.entries.map { it.display },
            selectedIndex = uiState.fps.ordinal,
            onSelect = { viewModel.setFps(GifFps.entries[it]) }
        )

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Loop")
        Spacer(Modifier.height(8.dp))
        FfDropdownRow(
            label = "Loop Mode",
            value = uiState.loopMode.display,
            onClick = { loopOpen = !loopOpen }
        )
        if (loopOpen) {
            GifLoopMode.entries.forEach { option ->
                Text(
                    text = option.display,
                    fontSize = 13.sp,
                    color = if (uiState.loopMode == option) FfTextPrimary else FfTextSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setLoopMode(option); loopOpen = false }
                        .background(FfElevated)
                        .border(1.dp, FfBorder)
                        .padding(vertical = 10.dp)
                )
            }
        }

        if (uiState.loopMode == GifLoopMode.COUNT) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("LOOP COUNT", fontSize = 12.sp, color = FfTextSecondary, modifier = Modifier.width(120.dp))
                BasicTextField(
                    value = countText,
                    onValueChange = { raw ->
                        countText = raw
                        raw.toIntOrNull()?.let(viewModel::setLoopCount)
                    },
                    textStyle = TextStyle(color = FfTextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(FfTextPrimary),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .background(FfElevated)
                        .border(1.dp, FfBorder)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
        }

        (uiState.jobState as? FfJobState.Running)?.let { running ->
            Spacer(Modifier.height(12.dp))
            FfJobProgress(running)
        }
        uiState.message?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                fontSize = 12.sp,
                color = if (message.startsWith("ERROR")) FfError else FfTextSecondary
            )
        }

        Spacer(Modifier.height(24.dp))
        if (uiState.jobState is FfJobState.Running) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Create Gif") { viewModel.convert() }
        }
        Spacer(Modifier.height(16.dp))
    }
}
