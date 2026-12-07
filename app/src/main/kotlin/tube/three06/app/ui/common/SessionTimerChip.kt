package tube.three06.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tube.three06.app.data.SessionTimerSize

/** [overVideo] draws it for the player, where the theme's surface colours don't apply. */
@Composable
fun SessionTimerChip(modifier: Modifier = Modifier, overVideo: Boolean = false) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    if (!settings.sessionTimer) return
    val elapsed by graph.sessionTimer.elapsedMs.collectAsStateWithLifecycle()
    Text(
        formatMillis(elapsed),
        modifier
            .background(
                if (overVideo) Color(0x99000000) else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(50),
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        color = if (overVideo) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = when (settings.sessionTimerSize) {
            SessionTimerSize.SMALL -> 11.sp
            SessionTimerSize.MEDIUM -> 14.sp
            SessionTimerSize.LARGE -> 18.sp
        },
        maxLines = 1,
    )
}
