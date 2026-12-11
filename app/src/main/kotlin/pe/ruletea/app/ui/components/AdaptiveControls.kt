package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Never squeeze two long actions/metrics into unreadable columns. */
@Composable
internal fun StudioPair(first: @Composable (Modifier)->Unit,second: @Composable (Modifier)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth<280.dp || LocalDensity.current.fontScale>=1.4f) Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
            first(Modifier.fillMaxWidth());second(Modifier.fillMaxWidth())
        } else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            first(Modifier.weight(1f));second(Modifier.weight(1f))
        }
    }
}
