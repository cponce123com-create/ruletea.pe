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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.saveable.rememberSaveable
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
    nextStepLabel: String="Preparar siguiente rueda",startBlocked: Boolean=false,blockedReason: String?=null,startLabel: String="Girar ruleta",
    resultReference: String?=null,openWeb: (()->Unit)?=null,webLabel: String?=null) {
    val accent=Color(settings.theme.accent)
    val text=Color(0xFFF4F5F7)
    var controlsExpanded by rememberSaveable { mutableStateOf(false) }
    val fontScale=LocalDensity.current.fontScale
    val stageScroll=rememberScrollState()
    LaunchedEffect(running,result) { if(running || result!=null) stageScroll.scrollTo(0) }
    Surface(modifier,shape=RoundedCornerShape(20.dp),color=Color(0xD90C1119),border=BorderStroke(1.dp,accent.copy(alpha=.25f))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val pinAction=maxHeight>=(if(fontScale>=1.4f) 220.dp else 156.dp)
            val pad=if(compact) 8.dp else 14.dp
            val mainAction: @Composable ()->Unit = {
                if(nextStep!=null) Button(onClick=nextStep,enabled=!operationsBusy,modifier=Modifier.fillMaxWidth().heightIn(min=60.dp).testTag("stage-next-wheel")) { Text(nextStepLabel,textAlign=TextAlign.Center) }
                else Button(onClick=start,enabled=error==null && wheelReady && !startsPaused && !operationsBusy && !archiveFull && !startBlocked,modifier=Modifier.fillMaxWidth().heightIn(min=60.dp).testTag("stage-start"),
                    contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)) { Text(startLabel,textAlign=TextAlign.Center,style=MaterialTheme.typography.titleMedium) }
            }
            Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(stageScroll).padding(pad).testTag("stage-scroll"),
                verticalArrangement=Arrangement.spacedBy(if(compact) 5.dp else 9.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                if(!running && !pinAction) mainAction()
                if(result!=null) ResultPresentation(settings,result,imageId,compact,progress,resultReference=resultReference,prizeNote=prizeNote)
                if(result!=null && !running && winnerAlias!=null) Text("Ganador: "+winnerAlias,color=text,style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center)
                HorizontalDivider(color=accent.copy(alpha=.20f))
                Row(Modifier.fillMaxWidth().semantics { stateDescription=if(running) phaseText else if(result!=null) "Resultado confirmado" else "Preparado" },horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    repeat(6) { step ->
                        val completed=(running || result!=null) && phase.ordinal>=step
                        Box(Modifier.weight(1f).height(3.dp).background(if(completed) accent else accent.copy(alpha=.17f),RoundedCornerShape(3.dp)))
                    }
                }
                Text(phaseText,color=accent,style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center,
                    modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                if(countdown>0) Text(countdown.toString().padStart(2,'0'),color=accent,
                    style=if(compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium)
                Text("RULETEA.PE  /  EN VIVO",color=accent,style=MaterialTheme.typography.labelMedium)
                if(branding.logoId!=null && !running) AssetThumbnail(branding.logoId,Modifier.fillMaxWidth().height(if(compact) 30.dp else 48.dp),description="Logotipo del evento")
                if(branding.organizer.isNotBlank()) Text(branding.organizer,color=text,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(branding.sponsor.isNotBlank()) Text("Patrocina: "+branding.sponsor,color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(settings.wheel.title,color=text,style=if(compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis,modifier=Modifier.semantics { heading() })
                Text(modeLabel,color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall)
                if(prizeNote!=null && result==null) Text("Premio: "+prizeNote,color=accent,textAlign=TextAlign.Center,style=MaterialTheme.typography.bodyMedium)
                if(!running && result==null && branding.welcome.isNotBlank()) Text(branding.welcome,color=text,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.Center)
                if(!running) WheelLegendButton(settings.wheel)
                if(running && openRemote!=null && remoteLabel!=null) TextButton(onClick=openRemote,modifier=Modifier.heightIn(min=48.dp).testTag("stage-remote-running")) { Text(remoteLabel) }
                if(!running) {
                    if(chooseWinner!=null) OutlinedButton(onClick=chooseWinner,enabled=!operationsBusy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-assign-winner")) { Text("Registrar ganador") }
                    if(archiveFull) Text("Límite de resultados alcanzado. Consulta el resumen.",color=accent)
                    if(operationsStatus.isNotBlank()) Text(operationsStatus,color=text,style=MaterialTheme.typography.bodySmall,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                    if(startsPaused) Text("Nuevos giros en pausa",color=accent,style=MaterialTheme.typography.bodySmall)
                    error?.let { Text(it,color=Color(0xFFFFB4AB),style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite }) }
                    if(!wheelReady && error==null) Text("Preparando la rueda. El giro se habilitará cuando esté lista.",color=accent,style=MaterialTheme.typography.bodySmall)
                    if(settings.externalDisplay) Text(if(externalConnected) "Pantalla externa conectada" else "Sin pantalla externa compatible",
                        color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)
                    if(settings.mix.narration && !narrationReady) Text("Voz local española no disponible o en preparación",
                        color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)
                    if(blockedReason!=null) Text(blockedReason,color=accent,style=MaterialTheme.typography.bodySmall)
                    if(nextAlias!=null) Text("Próximo participante: "+nextAlias,color=text,style=MaterialTheme.typography.bodyMedium)
                    if(openRemote!=null || openWeb!=null || choosePerson!=null || nextAlias!=null) {
                        TextButton(onClick={controlsExpanded=!controlsExpanded},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics { stateDescription=if(controlsExpanded) "Expandidos" else "Contraídos" }.testTag("stage-admin-tools")) {
                            Text(if(controlsExpanded) "Ocultar controles" else "Controles del evento")
                        }
                        if(controlsExpanded) {
                            if(openRemote!=null) OutlinedButton(onClick=openRemote,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-remote")) { Text(remoteLabel ?: "Control remoto local") }
                            if(openWeb!=null) OutlinedButton(onClick=openWeb,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-web")) { Text(webLabel ?: "Pantalla web en vivo") }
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
            if(!running && pinAction) Surface(color=Color(0xFF121923),modifier=Modifier.fillMaxWidth().testTag("stage-pinned-actions")) {
                Column(Modifier.padding(horizontal=pad,vertical=6.dp)) { mainAction() }
            }
            }
        }
    }
}
