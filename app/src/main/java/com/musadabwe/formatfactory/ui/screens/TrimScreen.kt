package com.musadabwe.formatfactory.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSegmentedTabs
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border

@Composable
fun TrimScreen() {
    var mode by remember { mutableStateOf(0) }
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
                .border(1.dp, FfBorder),
            contentAlignment = Alignment.Center
        ) {
            Text("PREVIEW STREAM [00:00:00 / 00:00:00]", fontSize = 12.sp, color = FfTextSecondary)
        }
        Spacer(Modifier.height(16.dp))
        FfSegmentedTabs(
            tabs = listOf("FAST (STREAM COPY)", "PRECISE (RE-ENCODE)"),
            selectedIndex = mode,
            onSelect = { mode = it }
        )
        Spacer(Modifier.height(16.dp))
        Text("START:", fontSize = 11.sp, letterSpacing = 2.sp, color = FfTextSecondary)
    }
}