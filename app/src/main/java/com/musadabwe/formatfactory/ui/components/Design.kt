package com.musadabwe.formatfactory.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musadabwe.formatfactory.data.ffmpeg.CopyProgress
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.ProgressEstimator
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfLogBackground
import com.musadabwe.formatfactory.ui.theme.FfSurface
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary

@Composable
fun FfSectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.Normal,
        color = FfTextSecondary
    )
}

@Composable
fun FfScreenTitle(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = FfTextPrimary
    )
}

@Composable
fun FfCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .background(FfSurface)
            .border(1.dp, FfBorder)
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
fun FfPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(FfTextPrimary)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = Color.Black
        )
    }
}

@Composable
fun FfSecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(FfElevated)
            .border(1.dp, FfBorder)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = FfTextPrimary
        )
    }
}

@Composable
fun FfDestructiveButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(FfElevated)
            .border(1.dp, FfError)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = FfError
        )
    }
}

@Composable
fun FfSmallTextButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .border(1.dp, FfBorder)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text.uppercase(),
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            color = FfTextSecondary
        )
    }
}

@Composable
fun FfTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    var focused by remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(color = FfTextPrimary, fontSize = 14.sp),
            cursorBrush = SolidColor(FfTextPrimary),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .background(FfElevated)
                .padding(horizontal = 12.dp, vertical = 14.dp)
        )
        Spacer(Modifier.height(1.dp))
        if (focused) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(FfTextPrimary))
        } else {
            Box(Modifier.fillMaxWidth().height(1.dp).background(FfBorder))
        }
    }
}

@Composable
fun FfDropdownRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hint: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(FfSurface)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .border(1.dp, FfBorder)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label.uppercase(), fontSize = 12.sp, color = FfTextSecondary)
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = value.uppercase(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) FfTextPrimary else FfTextSecondary
                )
                if (enabled) {
                    Spacer(Modifier.width(8.dp))
                    Text(text = "v", fontSize = 12.sp, color = FfTextSecondary)
                }
            }
            hint?.let { text ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = text.uppercase(),
                    fontSize = 10.sp,
                    letterSpacing = 0.5.sp,
                    color = FfTextSecondary
                )
            }
        }
    }
}

@Composable
fun FfSlider(
    label: String,
    value: Float,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0
) {
    val density = LocalDensity.current
    val semanticValue = snapSliderProgress(value, steps)
    var trackWidthPx by remember { mutableIntStateOf(0) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label.uppercase(), fontSize = 12.sp, color = FfTextSecondary)
            Text(text = valueText, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = FfTextPrimary)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width }
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(semanticValue, 0f..1f, steps)
                    setProgress { requestedValue ->
                        onValueChange(snapSliderProgress(requestedValue, steps))
                        true
                    }
                }
                .pointerInput(trackWidthPx) {
                    detectTapGestures { offset ->
                        if (trackWidthPx > 0) {
                            onValueChange((offset.x / trackWidthPx).coerceIn(0f, 1f))
                        }
                    }
                }
                .pointerInput(trackWidthPx) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        if (trackWidthPx > 0) {
                            onValueChange((change.position.x / trackWidthPx).coerceIn(0f, 1f))
                        }
                    }
                }
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(FfBorder)
            )
            val fillDp = with(density) { (trackWidthPx * value).toDp() }
            val thumbXDp = with(density) { (trackWidthPx * value).toDp() } - 6.dp
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(fillDp)
                    .height(2.dp)
                    .background(FfTextPrimary)
            )
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbXDp)
                    .size(12.dp)
                    .background(FfTextPrimary)
            )
        }
    }
}

@Composable
fun FfToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label.uppercase(), fontSize = 12.sp, color = FfTextSecondary)
        Box(
            Modifier
                .width(42.dp)
                .height(20.dp)
                .background(if (checked) FfTextPrimary else FfBorder)
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                Modifier
                    .size(14.dp)
                    .background(if (checked) Color(0xFF1B1B1B) else FfTextSecondary)
            )
        }
    }
}

@Composable
fun FfSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    disabledIndices: Set<Int> = emptySet(),
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            val disabled = index in disabledIndices
            val clickable = if (disabled) Modifier else Modifier.clickable { onSelect(index) }
            Column(
                clickable
                    .weight(1f)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = tab.uppercase(),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        disabled -> FfBorder
                        selected -> FfTextPrimary
                        else -> FfTextSecondary
                    }
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .width(24.dp)
                        .height(2.dp)
                        .background(if (selected) FfTextPrimary else Color.Transparent)
                )
            }
        }
    }
}

@Composable
fun FfOutputChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) FfTextPrimary else FfTextSecondary,
        modifier = modifier
            .background(FfElevated)
            .then(if (selected) Modifier.border(1.dp, FfTextPrimary) else Modifier.border(1.dp, FfBorder))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    )
}

enum class FfBadgeState { DONE, QUEUE, RUNNING, ERROR }

@Composable
fun FfProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(4.dp).background(FfBorder)) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(FfTextPrimary)
        )
    }
}

/**
 * The standard job readout: stage label, 4dp bar, percentage and a detail line.
 * Renders the PREPARING cache-copy phase (bytes copied / total) and RUNNING
 * FFmpeg jobs (ETA). Unknown duration or size shows an empty bar and
 * "ESTIMATING..."/"COPYING INPUT..." instead of a misleading number.
 */
@Composable
fun FfJobProgress(state: FfJobState, modifier: Modifier = Modifier) {
    when (state) {
        is FfJobState.Preparing -> {
            Column(modifier = modifier.fillMaxWidth()) {
                Text(text = "PREPARING", fontSize = 12.sp, color = FfTextPrimary)
                Spacer(Modifier.height(8.dp))
                FfProgressBar(if (state.indeterminate) 0f else state.progress)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (state.indeterminate) {
                        "COPYING INPUT..."
                    } else {
                        "${(state.progress * 100).toInt()}% COMPLETE"
                    },
                    fontSize = 11.sp,
                    color = FfTextSecondary
                )
                Text(
                    text = CopyProgress.readout(state.bytesCopied, state.totalBytes),
                    fontSize = 11.sp,
                    color = FfTextSecondary
                )
            }
        }

        is FfJobState.Running -> {
            Column(modifier = modifier.fillMaxWidth()) {
                Text(text = state.stage.uppercase(), fontSize = 12.sp, color = FfTextPrimary)
                Spacer(Modifier.height(8.dp))
                FfProgressBar(if (state.indeterminate) 0f else state.progress)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (state.indeterminate) {
                        "ESTIMATING..."
                    } else {
                        "${(state.progress * 100).toInt()}% COMPLETE"
                    },
                    fontSize = 11.sp,
                    color = FfTextSecondary
                )
                if (!state.indeterminate) {
                    Text(
                        text = ProgressEstimator.formatRemainingTime(state.etaSeconds),
                        fontSize = 11.sp,
                        color = FfTextSecondary
                    )
                }
            }
        }

        else -> Unit
    }
}

@Composable
fun FfStatusBadge(state: FfBadgeState, modifier: Modifier = Modifier) {
    val (text, color) = when (state) {
        FfBadgeState.DONE -> "DONE" to FfTextPrimary
        FfBadgeState.QUEUE -> "QUEUE" to FfTextSecondary
        FfBadgeState.RUNNING -> "RUNNING" to FfTextPrimary
        FfBadgeState.ERROR -> "ERROR" to FfError
    }
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = color,
        modifier = modifier
            .background(FfElevated)
            .border(1.dp, if (state == FfBadgeState.ERROR) FfError else FfBorder)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun FfLogBox(
    text: String,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val bottomTolerancePx = with(density) { 8.dp.toPx() }.toInt()
    var autoFollow by remember { mutableStateOf(true) }

    // Content grows -> maxValue changes after layout -> re-pin if following.
    LaunchedEffect(scrollState.maxValue) {
        if (autoFollow && scrollState.maxValue != Int.MAX_VALUE) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    // Only value changes flip auto-follow. Programmatic scrollTo lands exactly on
    // maxValue, so it keeps autoFollow true; user scroll-up makes it false.
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value }.collect { value ->
            val max = scrollState.maxValue
            if (max in 1 until Int.MAX_VALUE) {
                autoFollow = value >= max - bottomTolerancePx
            }
        }
    }

    val lines = remember(text) { FfLogLines.split(text).takeLast(200) }
    val displayLines = if (lines.isEmpty()) listOf(" ") else lines
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(FfLogBackground)
            .border(1.dp, FfBorder)
            .padding(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
            displayLines.forEachIndexed { index, line ->
                if (index > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(FfElevated)
                    )
                }
                Text(
                    text = line,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    fontSize = 11.sp,
                    letterSpacing = 0.sp,
                    color = FfTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}