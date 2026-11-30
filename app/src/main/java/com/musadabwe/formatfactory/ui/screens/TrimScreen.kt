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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.Timecode
import com.musadabwe.formatfactory.ui.components.FfJobProgress
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfSegmentedTabs
import com.musadabwe.formatfactory.ui.components.FfTextField
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.TrimUiState
import com.musadabwe.formatfactory.ui.viewmodel.TrimViewModel

@Composable
fun TrimScreen(viewModel: TrimViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::pickFile)
    }

    var startText by remember { mutableStateOf("00:00:00") }
    var endText by remember { mutableStateOf("00:00:00") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Trim & Cut")
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(FfElevated)
                .border(1.dp, FfBorder)
                .clickable {
                    filePicker.launch(arrayOf("video/*", "audio/*"))
                },
            contentAlignment = Alignment.Center
        ) {
            val duration = Timecode.format(uiState.durationSec)
            val name = uiState.inputName?.uppercase() ?: "TAP TO SELECT A FILE"
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, fontSize = 12.sp, color = FfTextPrimary)
                Spacer(Modifier.height(8.dp))
                Text("PREVIEW STREAM [$duration]", fontSize = 12.sp, color = FfTextSecondary)
            }
        }

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Trim Range")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FfTextField(
                value = startText,
                onValueChange = { raw ->
                    startText = raw
                    Timecode.parse(raw)?.let {
                        viewModel.setStartSec(it)
                        endText = Timecode.format(uiState.endSec)
                    }
                },
                placeholder = "START",
                modifier = Modifier.weight(1f)
            )
            FfTextField(
                value = endText,
                onValueChange = { raw ->
                    endText = raw
                    Timecode.parse(raw)?.let {
                        viewModel.setEndSec(it)
                        startText = Timecode.format(uiState.startSec)
                    }
                },
                placeholder = "END",
                modifier = Modifier.weight(1f)
            )
            FfTextField(
                value = Timecode.format(uiState.endSec - uiState.startSec),
                onValueChange = {},
                placeholder = "DURATION",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(16.dp))
        FfSegmentedTabs(
            tabs = listOf("FAST (STREAM COPY)", "PRECISE (RE-ENCODE)"),
            selectedIndex = if (uiState.precise) 1 else 0,
            onSelect = { viewModel.setPrecise(it == 1) }
        )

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
        Box {
            FfSecondaryButton(text = "Preview") { }
        }
        Spacer(Modifier.height(8.dp))
        if (uiState.jobState is FfJobState.Running) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Trim File") { viewModel.trim() }
        }
        Spacer(Modifier.height(16.dp))
    }
}