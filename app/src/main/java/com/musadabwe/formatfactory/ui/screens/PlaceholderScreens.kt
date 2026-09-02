package com.musadabwe.formatfactory.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary

@Composable
fun MoreScreen(onOpenMetadata: () -> Unit = {}) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("More")
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FfElevated)
                .border(1.dp, FfBorder)
                .clickable(onClick = onOpenMetadata)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("METADATA EDITOR", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = FfTextPrimary)
            Spacer(Modifier.weight(1f))
            Text(">", fontSize = 13.sp, color = FfTextSecondary)
        }
        Spacer(Modifier.height(12.dp))
        Text("PRESETS / HISTORY / SETTINGS", fontSize = 12.sp, color = FfTextSecondary)
    }
}
