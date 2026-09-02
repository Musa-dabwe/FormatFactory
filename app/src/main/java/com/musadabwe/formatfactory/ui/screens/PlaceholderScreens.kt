package com.musadabwe.formatfactory.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary

@Composable
fun MergeScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Merge")
        Spacer(Modifier.height(16.dp))
        Text("CONCAT / MIX — COMING IN V0.2", fontSize = 12.sp, color = FfTextSecondary)
    }
}

@Composable
fun BatchScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Batch Queue")
        Spacer(Modifier.height(16.dp))
        Text("NO JOBS IN QUEUE", fontSize = 12.sp, color = FfTextSecondary)
    }
}

@Composable
fun MoreScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("More")
        Spacer(Modifier.height(16.dp))
        Text("PRESETS / HISTORY / SETTINGS", fontSize = 12.sp, color = FfTextSecondary)
    }
}