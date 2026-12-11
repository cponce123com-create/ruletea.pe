package pe.ruletea.app

import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import kotlin.math.*

@Composable
internal fun StagePanel(settings: ShowSettings,phaseText: String,phase: ShowPhase,running: Boolean,countdown: Int,
    result: String?,imageId: String?,compact: Boolean,progress: ()->Float,error: String?,wheelReady: Boolean,
    externalConnected: Boolean,narrationReady: Boolean,start: ()->Unit,exit: ()->Unit,modifier: Modifier=Modifier,branding: pe.ruletea.engine.EventBranding=pe.ruletea.engine.EventBranding(),
    startsPaused: Boolean=false,openRemote: (()->Unit)?=null,remoteLabel: String?=null,
    choosePerson: (()->Unit)?=null,nextAlias: String?=null,clearPerson: ()->Unit={},
    chooseWinner: (()->Unit)?=null,winnerAlias: String?=null,operationsBusy: Boolean=false,operationsStatus: String="",archiveFull: Boolean=false,
    modeLabel: String="RULETA DE PREMIOS",prizeNote: String?=null,nextStep: (()->Unit)?=null,
    nextStepLabel: String="Preparar siguiente rueda",startBlocked: Boolean=false,blockedReason: String?=null,startLabel: String="Girar ruleta") {
    val accent=Color(settings.theme.accent)
    val text=Color(0xFFF4F5F7)
    var controlsExpanded by remember { mutableStateOf(false) }
    Surface(modifier,shape=RoundedCornerShape(20.dp),color=Color(0xD90C1119),border=BorderStroke(1.dp,accent.copy(alpha=.25f))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewport=maxHeight
            val pad=if(compact) 8.dp else 14.dp
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min=viewport).padding(pad),
                verticalArrangement=Arrangement.spacedBy(if(compact) 5.dp else 9.dp,Alignment.CenterVertically),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Text("RULETEA.PE  /  EN VIVO",color=accent,style=MaterialTheme.typography.labelMedium)
                if(branding.logoId!=null) AssetThumbnail(branding.logoId,Modifier.fillMaxWidth().height(if(compact) 30.dp else 48.dp))
                if(branding.organizer.isNotBlank()) Text(branding.organizer,color=text,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(branding.sponsor.isNotBlank()) Text("Patrocina: "+branding.sponsor,color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(settings.wheel.title,color=text,style=if(compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis,modifier=Modifier.semantics { heading() })
                Text(modeLabel,color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall)
                if(prizeNote!=null) Text("Premio: "+prizeNote,color=accent,textAlign=TextAlign.Center,style=MaterialTheme.typography.bodySmall)
                HorizontalDivider(color=accent.copy(alpha=.20f))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    repeat(6) { step ->
                        val completed=(running || result!=null) && phase.ordinal>=step
                        Box(Modifier.weight(1f).height(3.dp).background(if(completed) accent else accent.copy(alpha=.17f),RoundedCornerShape(3.dp)))
                    }
                }
                Text(phaseText,color=accent,style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center,
                    modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                if(!running && result==null && branding.welcome.isNotBlank()) Text(branding.welcome,color=text,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.Center)
                if(countdown>0) Text(countdown.toString().padStart(2,'0'),color=accent,
                    style=if(compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium)
                if(result!=null) ResultPresentation(settings,result,imageId,compact,progress)
                if(running && openRemote!=null && remoteLabel!=null) TextButton(onClick=openRemote,modifier=Modifier.heightIn(min=48.dp).testTag("stage-remote-running")) { Text(remoteLabel) }
                if(!running) {
                    if(winnerAlias!=null) Text("Ganador: "+winnerAlias,color=text,style=MaterialTheme.typography.bodyMedium)
                    if(chooseWinner!=null) OutlinedButton(onClick=chooseWinner,enabled=!operationsBusy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-assign-winner")) { Text("Registrar ganador") }
                    if(archiveFull) Text("Límite de resultados alcanzado. Consulta el resumen.",color=accent)
                    if(operationsStatus.isNotBlank()) Text(operationsStatus,color=text,style=MaterialTheme.typography.bodySmall)
                    if(startsPaused) Text("Nuevos giros en pausa",color=accent,style=MaterialTheme.typography.bodySmall)
                    error?.let { Text(it,color=Color(0xFFFFB4AB),style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center) }
                    if(settings.externalDisplay) Text(if(externalConnected) "Pantalla externa conectada" else "Sin pantalla externa compatible",
                        color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)
                    if(settings.mix.narration && !narrationReady) Text("Voz local española no disponible o en preparación",
                        color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)
                    if(blockedReason!=null) Text(blockedReason,color=accent,style=MaterialTheme.typography.bodySmall)
                    if(nextAlias!=null) Text("Próximo participante: "+nextAlias,color=text,style=MaterialTheme.typography.bodyMedium)
                    if(nextStep!=null) Button(onClick=nextStep,enabled=!operationsBusy,modifier=Modifier.fillMaxWidth().heightIn(min=60.dp).testTag("stage-next-wheel")) { Text(nextStepLabel,textAlign=TextAlign.Center) }
                    else Button(onClick=start,enabled=error==null && wheelReady && !startsPaused && !operationsBusy && !archiveFull && !startBlocked,modifier=Modifier.fillMaxWidth().heightIn(min=60.dp).testTag("stage-start"),
                        contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)) { Text(startLabel,textAlign=TextAlign.Center,style=MaterialTheme.typography.titleMedium) }
                    if(openRemote!=null || choosePerson!=null || nextAlias!=null) {
                        TextButton(onClick={controlsExpanded=!controlsExpanded},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-admin-tools")) {
                            Text(if(controlsExpanded) "Ocultar controles" else "Controles del evento")
                        }
                        if(controlsExpanded) {
                            if(openRemote!=null) OutlinedButton(onClick=openRemote,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-remote")) { Text(remoteLabel ?: "Control remoto local") }
                            if(choosePerson!=null) {
                                OutlinedButton(onClick=choosePerson,enabled=!operationsBusy && !archiveFull,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-choose-person")) { Text(nextAlias?.let { "Próximo giro: "+it } ?: "Elegir participante (opcional)") }
                                if(nextAlias!=null) TextButton(onClick=clearPerson,modifier=Modifier.heightIn(min=48.dp)) { Text("Quitar participante") }
                            }
                        }
                    }
                    OutlinedButton(onClick=exit,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-exit"),
                        contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)) { Text("Volver al administrador",textAlign=TextAlign.Center) }
                }
            }
        }
    }
}
