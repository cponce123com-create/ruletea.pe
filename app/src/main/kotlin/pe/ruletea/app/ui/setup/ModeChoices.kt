package pe.ruletea.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*

internal data class GuidedModeDraft(val mode: DrawMode,val fixed: String,val exclude: Boolean) {
    val needsPrize get()=mode==DrawMode.PARTICIPANTS || mode==DrawMode.NUMBERS
    fun rules(labels: List<String>): DrawRules? =
        if(!needsPrize || fixed in labels) DrawRules(mode,if(needsPrize) fixed else null,exclude) else null
}
internal fun EventOperations.modeDraft(settings: ShowSettings): GuidedModeDraft =
    GuidedModeDraft(drawRules.mode,drawRules.fixedPrize?.let(::resolvedPrizeLabel)
        ?: prizeSegments(settings.wheel).firstOrNull()?.label.orEmpty(),drawRules.excludeWinners)

/** Keep the saved modality authoritative. The parent owns the draft even if this item is scrolled away. */
@Composable
internal fun ModeChoices(settings: ShowSettings,ops: EventOperations,editable: Boolean,draft: GuidedModeDraft,
    change: (GuidedModeDraft)->Unit,save: (DrawRules)->Unit) {
    val labels=ops.prizeSegments(settings.wheel).map { it.label }.distinct().filter {
        it.isNotBlank() && it==it.trim() && it.none(Char::isISOControl)
    }
    val mode=draft.mode
    val needsPrize=draft.needsPrize
    val candidate=draft.rules(labels)
    val saved=ops.modeDraft(settings)
    val dirty=draft!=saved
    StudioCard("¿Qué deseas sortear?","Selecciona una modalidad gratuita.") {
        Column(Modifier.selectableGroup(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            DrawMode.entries.forEach { item ->
                Surface(shape=StudioTokens.mediumShape,color=StudioBackground,border=BorderStroke(1.dp,if(mode==item) StudioGold else StudioLine),
                    modifier=Modifier.fillMaxWidth().selectable(selected=mode==item,enabled=editable,role=Role.RadioButton,onClick={change(draft.copy(mode=item,fixed=draft.fixed.takeIf { it in labels } ?: labels.firstOrNull().orEmpty()))}).testTag("guide-mode-"+item.name)) {
                    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        RadioButton(selected=mode==item,onClick=null,enabled=editable)
                        Column(Modifier.weight(1f)) {
                            Text(item.displayName(),style=MaterialTheme.typography.titleSmall)
                            Text(item.description(),color=StudioMuted,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        if(needsPrize && labels.isNotEmpty()) StudioChoice("Premio establecido",draft.fixed,labels,{it},{change(draft.copy(fixed=it))},editable)
        if(mode!=DrawMode.PRIZES) Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(draft.exclude,enabled=editable,role=Role.Checkbox,onValueChange={change(draft.copy(exclude=it))}),verticalAlignment=Alignment.CenterVertically) {
            Checkbox(draft.exclude,onCheckedChange=null,enabled=editable)
            Text("Excluir ganadores",Modifier.weight(1f))
        }
        if(candidate==null) Text("Selecciona un premio activo o prepara las casillas primero.",color=StudioGold)
        if(!editable && ops.awaitingMixedPrize()!=null) Text("Completa el premio pendiente antes de cambiar la modalidad.",color=StudioGold)
        Button(onClick={candidate?.let(save)},enabled=editable && candidate!=null && dirty,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("guide-mode-save")) { Text("Guardar modalidad") }
        if(dirty) OutlinedButton(onClick={change(saved)},enabled=editable,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("guide-mode-discard")) { Text("Mantener modalidad guardada") }
        Text("Modalidad guardada: "+ops.drawRules.mode.displayName()+". Guarda cualquier cambio antes de continuar.",color=StudioMuted,style=MaterialTheme.typography.bodySmall)
    }
}
