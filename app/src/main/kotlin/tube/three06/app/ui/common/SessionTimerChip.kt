package tube.three06.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tube.three06.app.data.SessionTimerTracker

@Composable
fun SessionTimerChip(modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val watching by graph.overlay.expanded.collectAsState()
    val elapsed by SessionTimerTracker.get(graph).elapsed.collectAsState()
    if (!settings.sessionTimer) return
    val seconds = elapsed / 1_000
    val text =
        if (seconds >= 3_600) {
            "%d:%02d:%02d".format(seconds / 3_600, (seconds / 60) % 60, seconds % 60)
        } else {
            "%d:%02d".format(seconds / 60, seconds % 60)
        }
    Text(
        text,
        modifier =
            modifier
                .semantics { contentDescription = "Session time: $text" }
                .then(if (watching) Modifier else Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50)))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .alpha(if (watching) 0.75f else 1f),
        color = if (watching) Color.White else MaterialTheme.colorScheme.onSurface,
        style =
            MaterialTheme.typography.labelMedium.copy(
                shadow = if (watching) Shadow(color = Color.Black, blurRadius = 4f) else null,
                fontSize =
                    when (settings.sessionTimerSize) {
                        tube.three06.app.data.SessionTimerSize.SMALL -> 11.sp
                        tube.three06.app.data.SessionTimerSize.MEDIUM -> 14.sp
                        tube.three06.app.data.SessionTimerSize.LARGE -> 18.sp
                    },
            ),
        softWrap = false,
    )
}
