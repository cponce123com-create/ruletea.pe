package pe.ruletea.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*

internal fun SetupStep.label(): String=when(this) {
    SetupStep.MODE -> "Modalidad"
    SetupStep.PRIZES -> "Premios"
    SetupStep.PEOPLE -> "Participantes"
    SetupStep.REVIEW -> "Revisar"
}
internal fun SetupIssue.message(): String=when(this) {
    SetupIssue.CLOSED -> "El evento está cerrado. Consulta sus registros o crea otro evento."
    SetupIssue.PENDING -> "Hay una ronda pendiente. Regresa al inicio para recuperar el registro."
    SetupIssue.ARCHIVE_FULL -> "Se alcanzó el límite de resultados de este evento. Consulta los ganadores o crea otro evento."
    SetupIssue.FIXED_PRIZE -> "El premio establecido está agotado, retirado o no existe. Aumenta su cantidad, reactívalo o elige otro en Modalidad."
    SetupIssue.PRIZE_SLOTS -> "Se necesitan al menos dos casillas elegibles. Repón premios agotados, reactiva obsequios o edita las casillas."
    SetupIssue.NO_PEOPLE -> "Registra o reactiva participantes, o revisa la exclusión de ganadores."
    SetupIssue.ONE_PERSON -> "Solo queda un participante elegible. Registra o reactiva otro para poder girar."
    SetupIssue.TOO_MANY -> "Reduce los elegibles a 60. Retira temporalmente personas; no se borrarán sus números."
    SetupIssue.PLAN_UNAVAILABLE -> "No hay una ronda disponible. Revisa la modalidad y los límites del evento."
}
@Composable
internal fun SetupProgress(step: SetupStep) {
    Column(verticalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.fillMaxWidth()) {
        Text("Paso "+(step.ordinal+1)+" de 4 · "+step.label(),style=MaterialTheme.typography.titleMedium,
            modifier=Modifier.semantics { heading() }.testTag("setup-step"))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            SetupStep.entries.forEach { item ->
                Box(Modifier.weight(1f).height(5.dp).background(if(item.ordinal<=step.ordinal) StudioGold else StudioLine,StudioTokens.smallShape))
            }
        }
    }
}
@Composable
internal fun SetupNext(step: SetupStep,issue: SetupIssue?,busy: Boolean,next: ()->Unit,unsaved: Boolean=false) {
    Surface(color=StudioPanel) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(if(unsaved) "Guarda la modalidad elegida o descarta el cambio para continuar." else issue?.message() ?: if(step==SetupStep.PEOPLE) "Participantes preparados" else "Paso listo",
                color=if(issue==null && !unsaved) StudioTeal else StudioGold,style=MaterialTheme.typography.bodySmall,
                modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite }.testTag("setup-step-status"))
            Button(onClick=next,enabled=issue==null && !busy && !unsaved,modifier=Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("setup-next")) {
                Text(if(step==SetupStep.PEOPLE) "Revisar evento" else "Continuar")
            }
        }
    }
}
@Composable
internal fun SetupReview(settings: ShowSettings,ops: EventOperations,journalStatus: String,busy: Boolean,back: ()->Unit,
    edit: (SetupStep)->Unit,appearance: ()->Unit,launch: ()->Unit,draftPending: Boolean=false,saveStatus: String="") {
    val issue=ops.setupIssue(SetupStep.REVIEW,settings.wheel)
    val ready=issue==null && journalStatus.isBlank() && !draftPending
    val eligible=ops.eligibleParticipants().size
    BackHandler { if(!busy) back() }
    Surface(Modifier.fillMaxSize(),color=StudioBackground) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=back,enabled=!busy,modifier=Modifier.heightIn(min=48.dp)) { Text("Atrás") }
                StudioBrand(Modifier.weight(1f))
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                SetupProgress(SetupStep.REVIEW)
                Text(if(ready) "Todo listo para tu evento" else "Revisa lo que falta",style=MaterialTheme.typography.headlineSmall,
                    modifier=Modifier.semantics { heading() })
                Text(settings.wheel.title,color=StudioMuted)
                StudioFlowAction("01","Modalidad",ops.drawRules.mode.displayName(),"setup-review-mode",!busy) { edit(SetupStep.MODE) }
                StudioFlowAction("02","Premios",ops.fixedPrizeFor(settings.wheel) ?: (ops.prizeSegments(settings.wheel).size.toString()+" casillas activas"),
                    "setup-review-prizes",!busy) { edit(SetupStep.PRIZES) }
                StudioFlowAction("03","Participantes",eligible.toString()+" elegibles · "+ops.participants.size+" registrados","setup-review-people",!busy) { edit(SetupStep.PEOPLE) }
                StudioFlowAction("04","Presentación",settings.theme.display+" · "+settings.wheel.durationSeconds+" segundos","setup-review-appearance",!busy,appearance)
                if(saveStatus.startsWith("No se pudo")) Text(saveStatus,color=MaterialTheme.colorScheme.error,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                if(!ready) Text(journalStatus.ifBlank { if(draftPending) "Hay cambios sin guardar. Abre Presentación para guardarlos o descartarlos." else issue?.message().orEmpty() },color=StudioGold,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
            }
            Button(onClick=launch,enabled=ready && !busy,modifier=Modifier.fillMaxWidth().padding(16.dp).heightIn(min=56.dp).testTag("setup-launch")) { Text("Abrir escenario") }
        }
    }
}
