package pe.ruletea.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*

@Composable
internal fun HomeEventCard(title: String,preview: ShowSettings?,ops: EventOperations?,dirty: Boolean,closed: Boolean,journal: String,block: String?) {
    StudioCard {
        StudioStatus(if(journal.isNotBlank()) "REGISTRO POR REVISAR" else if(closed) "EVENTO CERRADO" else if(dirty) "BORRADOR" else "EVENTO ACTIVO",warning=closed || dirty || journal.isNotBlank())
        Text(title.ifBlank { "Sin nombre" },style=MaterialTheme.typography.headlineSmall)
        if(preview!=null) {
            val actualPlan=ops?.drawPlan(preview.wheel)
            val visible=if(actualPlan!=null) preview.copy(wheel=actualPlan.wheel) else preview
            Text(preview.theme.display+" · "+visible.wheel.segments.size+(if(actualPlan!=null) " casillas del próximo giro" else " casillas configuradas")+" · "+preview.wheel.durationSeconds+" s",color=StudioMuted)
            Box(Modifier.fillMaxWidth().background(Brush.radialGradient(listOf(StudioRaised,StudioBackground)),StudioTokens.mediumShape)) {
                WheelArtwork(visible,{0f},{false},Modifier.fillMaxWidth().height(176.dp))
            }
            if(visible.wheel.segments.size>36) WheelLegendButton(visible.wheel)
        }
        Text("Modalidad: "+(ops?.drawRules?.mode ?: DrawMode.PRIZES).displayName(),style=MaterialTheme.typography.labelLarge,color=StudioGold)
        if(journal.isNotBlank()) Text(journal,color=MaterialTheme.colorScheme.error)
        else if(block!=null && !closed) Text(block,color=StudioGold,style=MaterialTheme.typography.bodySmall)
        else if(!closed && !dirty && preview!=null) Text("Listo para girar",color=StudioTeal,style=MaterialTheme.typography.bodyMedium)
        if(ops!=null) {
            val winners=ops.confirmedWinnerIds().size
            if(LocalDensity.current.fontScale>=1.4f) {
                StudioMetric(ops.eligibleParticipants().size.toString(),"Elegibles",Modifier.fillMaxWidth())
                StudioMetric(winners.toString(),"Ganadores",Modifier.fillMaxWidth())
            } else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                StudioMetric(ops.eligibleParticipants().size.toString(),"Elegibles",Modifier.weight(1f))
                StudioMetric(winners.toString(),"Ganadores",Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun AdminNavigation(page: StudioPage,eventsOnly: Boolean,winnersEnabled: Boolean,
    home: ()->Unit,events: ()->Unit,winners: ()->Unit,more: ()->Unit) {
    val tabs=listOf(
        Triple("Inicio",StudioPage.HOME,home),Triple("Eventos",StudioPage.WHEEL,events),
        Triple("Ganadores",StudioPage.HISTORY,winners),Triple("Más",StudioPage.SETTINGS,more))
    fun selected(index: Int)=when(index) {
        0 -> page==StudioPage.HOME && !eventsOnly
        1 -> page==StudioPage.HOME && eventsOnly || page==StudioPage.WHEEL
        2 -> page==StudioPage.HISTORY
        else -> page==StudioPage.SETTINGS
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth<340.dp || LocalDensity.current.fontScale>=1.4f) {
            Surface(color=StudioPanel) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    tabs.forEachIndexed { index,(label,glyph,action) ->
                        val active=selected(index)
                        TextButton(onClick=action,enabled=index!=2 || winnersEnabled,modifier=Modifier.widthIn(min=100.dp).heightIn(min=48.dp).semantics { this.selected=active }.testTag("studio-nav-"+index)) {
                            StudioGlyph(glyph,if(selected(index)) StudioGold else StudioMuted)
                            Spacer(Modifier.width(6.dp))
                            Text(label,color=if(selected(index)) StudioGold else StudioMuted)
                        }
                    }
                }
            }
        } else NavigationBar(containerColor=StudioPanel,windowInsets=WindowInsets(0,0,0,0),modifier=Modifier.heightIn(min=64.dp)) {
            tabs.forEachIndexed { index,(label,glyph,action) ->
                val active=selected(index)
                NavigationBarItem(selected=active,onClick=action,enabled=index!=2 || winnersEnabled,
                    modifier=Modifier.testTag("studio-nav-"+index),
                    icon={StudioGlyph(glyph,if(active) StudioGold else StudioMuted)},
                    label={Text(label,style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center,maxLines=2)},
                    alwaysShowLabel=true,colors=NavigationBarItemDefaults.colors(selectedIconColor=StudioGold,selectedTextColor=StudioGold,indicatorColor=Color(0xFF403322),unselectedIconColor=StudioMuted,unselectedTextColor=StudioMuted))
            }
        }
    }
}
