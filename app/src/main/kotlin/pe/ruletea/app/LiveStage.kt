package pe.ruletea.app

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlin.math.*

@Composable
internal fun LiveStage(settings: ShowSettings, record: (ResultEntry)->Unit, exit: ()->Unit) {
    val config=settings.wheel
    val theme=settings.theme
    val angle=remember { Animatable(0f) }
    val confetti=remember { Animatable(0f) }
    val engine=remember { WheelEngine() }
    val audio=remember(settings.sound) { if(settings.sound) runCatching { ToneGenerator(AudioManager.STREAM_MUSIC,28) }.getOrNull() else null }
    DisposableEffect(audio) { onDispose { audio?.release() } }
    var running by remember { mutableStateOf(false) }
    var spinning by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<String?>(null) }
    var phase by remember { mutableStateOf("ESCENARIO LISTO") }
    LaunchedEffect(spinning,audio) {
        if(spinning && audio!=null) {
            var last=-1
            var time=0L
            snapshotFlow { floor(angle.value/(360f/config.segments.size)).toInt() }.collect { index ->
                val now=android.os.SystemClock.elapsedRealtime()
                if(last>=0 && last!=index && now-time>=55) {
                    runCatching { audio.startTone(ToneGenerator.TONE_PROP_BEEP,18) }
                    time=now
                }
                last=index
            }
        }
    }
    LaunchedEffect(round) {
        if(round==0) return@LaunchedEffect
        val timing=ShowTiming.of(config.durationSeconds)
        val selected=engine.select(config)
        result=null
        confetti.snapTo(0f)
        phase="PRÓXIMO SORTEO"
        val start=android.os.SystemClock.elapsedRealtime()
        while(true) {
            val remaining=timing.intro-(android.os.SystemClock.elapsedRealtime()-start)
            if(remaining<=0) break
            countdown=ceil(remaining/1000.0).toInt()
            delay(minOf(remaining,100L))
        }
        countdown=0
        phase="GIRANDO"
        spinning=true
        val target=WheelEngine.targetAngle(angle.value,config.segments.size,selected)
        angle.animateTo(target,tween(timing.spin.toInt(),easing=Easing {
            SpinMotion.distance(it,timing.launch.toFloat()/timing.spin,timing.cruise.toFloat()/timing.spin)
        }))
        spinning=false
        angle.snapTo(target%360f)
        phase="REVELACIÓN"
        val winner=config.segments[selected].label
        record(ResultEntry(config.title,winner,System.currentTimeMillis()))
        result=winner
        runCatching { audio?.startTone(ToneGenerator.TONE_PROP_ACK,180) }
        delay(timing.reveal)
        phase="RESULTADO FINAL"
        if(settings.effects) confetti.animateTo(1f,tween(timing.celebration.toInt(),easing=LinearEasing))
        else delay(timing.celebration)
        running=false
    }
    BackHandler(true) { if(!running) exit() }
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(theme.light),Color(theme.dark))))) {
        if(settings.effects) StageLights(theme)
        Row(Modifier.fillMaxSize().padding(horizontal=18.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            WheelArtwork(settings,{angle.value},{spinning},Modifier.weight(1.65f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().padding(8.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                Text("RULETEA.PE",style=MaterialTheme.typography.labelLarge,color=Color(theme.accent))
                Text(config.title,style=MaterialTheme.typography.titleLarge,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text("DEMOSTRACIÓN GRATUITA",style=MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(10.dp))
                Text(phase,style=MaterialTheme.typography.labelLarge,color=Color(theme.accent),textAlign=TextAlign.Center)
                if(countdown>0) Text(countdown.toString().padStart(2,'0'),style=MaterialTheme.typography.displayMedium,color=Color(theme.accent))
                result?.let {
                    Text(it,style=MaterialTheme.typography.headlineMedium,color=Color(theme.accent),textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                if(!running) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick={running=true;round++}) { Text("Iniciar demostración") }
                    TextButton(onClick=exit) { Text("Volver al administrador") }
                }
            }
        }
        if(settings.effects && confetti.value>0f && confetti.value<1f) Confetti(theme,confetti.value)
    }
}

@Composable
private fun StageLights(theme: StageTheme) {
    Canvas(Modifier.fillMaxSize()) {
        for(i in 0..4) {
            val x=size.width*(i+0.5f)/5
            val path=Path().apply {
                moveTo(x,0f)
                lineTo(x-size.width*0.17f,size.height)
                lineTo(x+size.width*0.19f,size.height)
                close()
            }
            drawPath(path,Brush.verticalGradient(listOf(Color(theme.accent).copy(alpha=0.09f),Color.Transparent),endY=size.height))
        }
        repeat(38) { i ->
            drawCircle(Color(theme.accent).copy(alpha=0.22f),1.2f+(i%3),Offset(size.width*((i*71%101)/101f),size.height*((i*43%97)/97f)))
        }
    }
}

@Composable
private fun Confetti(theme: StageTheme, progress: Float) {
    Canvas(Modifier.fillMaxSize()) {
        repeat(64) { i ->
            val x=size.width*((i*43%97)/97f)
            val y=size.height*((progress*(1.2f+(i%7)*0.1f)+(i*19%100)/100f)%1f)
            val color=Color(theme.colors[i%theme.colors.size]).copy(alpha=(1f-progress).coerceAtLeast(0f))
            drawLine(color,Offset(x,y),Offset(x+6f,y+10f),strokeWidth=5f)
        }
    }
}
