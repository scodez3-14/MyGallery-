package com.fastgallery.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fastgallery.app.model.TimelineEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun GridFastScroller(
    gridState: LazyGridState,
    entries: List<TimelineEntry>,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    if (entries.size < 30) return

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var isDragging by remember { mutableStateOf(false) }
    var isVisible by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val isScrolling = gridState.isScrollInProgress

    LaunchedEffect(isScrolling, isDragging) {
        if (isScrolling || isDragging) {
            isVisible = true
        } else {
            delay(1100L)
            isVisible = false
        }
    }

    val currentProgress by remember(entries.size) {
        derivedStateOf {
            if (isDragging) {
                dragProgress
            } else {
                val layoutInfo = gridState.layoutInfo
                val total = layoutInfo.totalItemsCount.coerceAtLeast(1)
                val visibleCount = layoutInfo.visibleItemsInfo.size
                val maxFirst = (total - visibleCount).coerceAtLeast(1)
                (gridState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val currentMonthLabel by remember(entries) {
        derivedStateOf {
            val idx = gridState.firstVisibleItemIndex.coerceIn(0, entries.lastIndex)
            entries[idx].monthLabel
        }
    }

    LaunchedEffect(isDragging, currentMonthLabel) {
        if (isDragging) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val topPad = contentPadding.calculateTopPadding()
    val bottomPad = contentPadding.calculateBottomPadding()

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(140)),
        exit = fadeOut(animationSpec = tween(260)),
        modifier = modifier
            .fillMaxSize()
            .padding(top = topPad + 8.dp, bottom = bottomPad + 8.dp, end = 4.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val trackHeightPx = with(density) { maxHeight.toPx() }
            val thumbHeightDp = 46.dp
            val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
            val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
            val thumbOffsetY = (currentProgress * usableTrackPx).roundToInt()

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxHeight()
                    .width(44.dp)
                    .pointerInput(entries.size, usableTrackPx) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                val p = ((offset.y - thumbHeightPx / 2f) / usableTrackPx).coerceIn(0f, 1f)
                                dragProgress = p
                                val targetIdx = (p * entries.lastIndex).roundToInt().coerceIn(0, entries.lastIndex)
                                scope.launch { gridState.scrollToItem(targetIdx) }
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val p = ((change.position.y - thumbHeightPx / 2f) / usableTrackPx).coerceIn(0f, 1f)
                                dragProgress = p
                                val targetIdx = (p * entries.lastIndex).roundToInt().coerceIn(0, entries.lastIndex)
                                scope.launch { gridState.scrollToItem(targetIdx) }
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false }
                        )
                    }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(x = 0, y = thumbOffsetY) }
            ) {
                if (isDragging) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = currentMonthLabel,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(if (isDragging) 14.dp else 6.dp)
                        .height(thumbHeightDp)
                        .clip(CircleShape)
                        .background(
                            if (isDragging) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                )
            }
        }
    }
}
