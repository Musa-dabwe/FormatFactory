package com.musadabwe.formatfactory.ui.screens

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.HistoryOutputOpener
import com.musadabwe.formatfactory.ui.components.FfBadgeState
import com.musadabwe.formatfactory.ui.components.FfDestructiveButton
import com.musadabwe.formatfactory.ui.components.FfLogBox
import com.musadabwe.formatfactory.ui.components.FfJobProgress
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfSmallTextButton
import com.musadabwe.formatfactory.ui.components.FfStatusBadge
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.BatchUiState
import com.musadabwe.formatfactory.ui.viewmodel.BatchViewModel

@Composable
fun BatchScreen(viewModel: BatchViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Batch Queue")
        Spacer(Modifier.height(16.dp))

        val running = uiState.jobState as? FfJobState.Running
        if (running != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    uiState.currentLabel?.uppercase() ?: "RUNNING",
                    fontSize = 12.sp,
                    color = FfTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                FfStatusBadge(FfBadgeState.RUNNING)
            }
            Spacer(Modifier.height(8.dp))
            FfJobProgress(running)
            Spacer(Modifier.height(8.dp))
            FfLogBox(text = uiState.progressLog, modifier = Modifier.height(140.dp))
            Spacer(Modifier.height(8.dp))
            FfDestructiveButton(text = "Cancel") { viewModel.cancel() }
            Spacer(Modifier.height(16.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FfSectionHeader("Recent History")
            FfSmallTextButton(text = "Clear History") { viewModel.clearHistory() }
        }
        Spacer(Modifier.height(8.dp))
        if (uiState.recentHistory.isEmpty()) {
            Text("NO JOBS YET", fontSize = 12.sp, color = FfTextSecondary)
        } else {
            uiState.recentHistory.forEachIndexed { index, entry ->
                val badge = when (entry.status) {
                    "DONE" -> FfBadgeState.DONE
                    "ERROR" -> FfBadgeState.ERROR
                    else -> FfBadgeState.QUEUE
                }
                val openable = entry.status == "DONE" && entry.outputPath.isNotBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = openable) {
                            when (HistoryOutputOpener.open(context, entry.outputPath)) {
                                HistoryOutputOpener.Result.NOT_FOUND ->
                                    Toast.makeText(context, "FILE NOT FOUND", Toast.LENGTH_SHORT).show()
                                HistoryOutputOpener.Result.NO_APP ->
                                    Toast.makeText(context, "NO MEDIA APP", Toast.LENGTH_SHORT).show()
                                HistoryOutputOpener.Result.OPENED -> Unit
                            }
                        }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.inputPath.uppercase(), fontSize = 12.sp, color = FfTextPrimary)
                        Text(
                            entry.outputPath,
                            fontSize = 11.sp,
                            color = if (openable) FfTextPrimary else FfTextSecondary,
                            textDecoration = if (openable) TextDecoration.Underline else TextDecoration.None
                        )
                    }
                    FfStatusBadge(badge)
                }
                if (index != uiState.recentHistory.lastIndex) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(FfBorder))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}