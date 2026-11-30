package com.musadabwe.formatfactory.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.musadabwe.formatfactory.data.ffmpeg.Timecode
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
import com.musadabwe.formatfactory.ui.viewmodel.MergeItem
import com.musadabwe.formatfactory.ui.viewmodel.MergeMode
import com.musadabwe.formatfactory.ui.viewmodel.MergeViewModel

@Composable
fun MergeScreen(viewModel: MergeViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    val concatPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::addFile)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::setVideoSlot)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::setAudioSlot)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Merge & Combine")
        Spacer(Modifier.height(16.dp))

        FfSegmentedTabs(
            tabs = listOf("CONCAT", "ADD AUDIO"),
            selectedIndex = if (uiState.mode == MergeMode.CONCAT) 0 else 1,
            onSelect = { viewModel.setMode(if (it == 0) MergeMode.CONCAT else MergeMode.ADD_AUDIO) }
        )
        Spacer(Modifier.height(16.dp))

        if (uiState.mode == MergeMode.CONCAT) {
            FfSectionHeader("Files")
            Spacer(Modifier.height(8.dp))
            uiState.items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FfElevated)
                        .border(1.dp, FfBorder)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name.uppercase(), fontSize = 12.sp, color = FfTextPrimary)
                        Text(Timecode.format(item.durationSec), fontSize = 11.sp, color = FfTextSecondary)
                    }
                    Text(
                        "MOVE UP",
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = if (index == 0) FfTextSecondary else FfTextPrimary,
                        modifier = Modifier
                            .clickable(enabled = index > 0) { viewModel.moveUp(item.itemId) }
                            .padding(6.dp)
                    )
                    Text(
                        "MOVE DOWN",
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = if (index == uiState.items.lastIndex) FfTextSecondary else FfTextPrimary,
                        modifier = Modifier
                            .clickable(enabled = index != uiState.items.lastIndex) { viewModel.moveDown(item.itemId) }
                            .padding(6.dp)
                    )
                    Text(
                        "REMOVE",
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = FfError,
                        modifier = Modifier
                            .clickable { viewModel.removeItem(item.itemId) }
                            .padding(6.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FfOutputChip(text = "+ ADD FILE", selected = false, onClick = { concatPicker.launch(arrayOf("video/*", "audio/*")) })
                Text(
                    uiState.activePath ?: "AUTO DETECT AT MERGE",
                    fontSize = 11.sp,
                    color = FfTextSecondary
                )
            }

            Spacer(Modifier.height(12.dp))
            val total = uiState.items.sumOf { it.durationSec }
            Text(
                "${uiState.items.size} CLIPS · TOTAL ${Timecode.format(total)}",
                fontSize = 11.sp,
                color = FfTextSecondary
            )
            Spacer(Modifier.height(16.dp))
        } else {
            SlotCard(
                label = "VIDEO",
                item = uiState.videoSlot,
                onPick = { videoPicker.launch(arrayOf("video/*")) },
                onClear = { viewModel.clearVideoSlot() }
            )
            Spacer(Modifier.height(12.dp))
            SlotCard(
                label = "AUDIO",
                item = uiState.audioSlot,
                onPick = { audioPicker.launch(arrayOf("audio/*")) },
                onClear = { viewModel.clearAudioSlot() }
            )
            Spacer(Modifier.height(12.dp))
            FfSegmentedTabs(
                tabs = listOf("REPLACE", "MIX"),
                selectedIndex = if (uiState.mix) 1 else 0,
                onSelect = { viewModel.setMix(it == 1) }
            )
            Spacer(Modifier.height(16.dp))
        }

        uiState.message?.let { message ->
            Text(
                text = message,
                fontSize = 12.sp,
                color = if (message.startsWith("ERROR")) FfError else FfTextSecondary
            )
            Spacer(Modifier.height(8.dp))
        }

        (uiState.jobState as? FfJobState.Running)?.let { running ->
            FfJobProgress(running)
            Spacer(Modifier.height(12.dp))
        }

        if (uiState.jobState is FfJobState.Running) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Merge") { viewModel.merge() }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SlotCard(
    label: String,
    item: MergeItem?,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FfElevated)
            .border(1.dp, FfBorder)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, color = FfTextPrimary)
            if (item != null) {
                Text(
                    "CLEAR",
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = FfError,
                    modifier = Modifier.clickable(onClick = onClear).padding(4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (item == null) {
            FfOutputChip(text = "+ ADD FILE", selected = false, onClick = onPick)
        } else {
            Text(item.name.uppercase(), fontSize = 12.sp, color = FfTextPrimary)
            Text(Timecode.format(item.durationSec), fontSize = 11.sp, color = FfTextSecondary)
        }
    }
}