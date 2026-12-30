package com.netpress.nextcaltrain

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.netpress.nextcaltrain.ui.theme.AppStyle
import com.netpress.nextcaltrain.ui.theme.LocalAppColors

private val scrollPerSecond = 80.dp

// A train's alert, scrolling across the home screen above the circle.
@Composable
fun AlertStrip(text: String, modifier: Modifier = Modifier) {
    val color = LocalAppColors.current.appText

    // Off when the phone is set to remove animations.
    if (!ValueAnimator.areAnimatorsEnabled()) {
        Text(
            text,
            fontSize = AppStyle.fontOrigin,
            color = color,
            textAlign = TextAlign.Center,
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        return
    }

    val pixelsPerSecond = with(LocalDensity.current) { scrollPerSecond.toPx() }
    var traveled by remember(text) { mutableFloatStateOf(0f) }
    var textWidth by remember { mutableIntStateOf(0) }

    LaunchedEffect(text) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { traveled = (it - start) / 1_000_000_000f * pixelsPerSecond }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth().clipToBounds()) {
        val stripWidth = constraints.maxWidth
        Text(
            text,
            fontSize = AppStyle.fontOrigin,
            color = color,
            softWrap = false,
            maxLines = 1,
            // Enters at the right edge, leaves at the left, and starts over.
            modifier = Modifier
                .offset { IntOffset(stripWidth - (traveled % (stripWidth + textWidth)).toInt(), 0) }
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .onSizeChanged { textWidth = it.width },
        )
    }
}
