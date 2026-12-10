package pe.ruletea.app

import android.os.Bundle
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.ruletea.engine.*
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("wheel", MODE_PRIVATE) }
    private val defaults = WheelConfig("Chocolatada solidaria", List(24) { i ->
        Segment(listOf("Estrella","Regalo","Chocolate","Nieve","Sorpresa","Campana")[i%6],
            listOf(0xFF185C43L,0xFFB83140L,0xFF8B572AL,0xFF24678CL,0xFF794A9CL,0xFFB18335L)[i%6])
    },45)
    private fun load(): WheelConfig = runCatching {
        val obj = JSONObject(prefs.getString("config","") ?: "")
        val a = obj.getJSONArray("segments")
        WheelConfig(obj.getString("title"),List(a.length()) { i ->
            val item = a.getJSONObject(i)
            Segment(item.getString("label"),item.getLong("color"))
        },obj.getInt("seconds"))
    }.getOrDefault(defaults)
    private fun save(config: WheelConfig) {
        val a = JSONArray()
        config.segments.forEach { a.put(JSONObject().put("label",it.label).put("color",it.color)) }
        prefs.edit().putString("config",JSONObject().put("title",config.title).put("seconds",config.durationSeconds).put("segments",a).toString()).apply()
    }
    private fun immersive(active: Boolean) {
        requestedOrientation = if(active) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val controller = WindowCompat.getInsetsController(window,window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if(active) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFFFFD47A),background=Color(0xFF0A211B),surface=Color(0xFF15392E))) {
                var config by remember { mutableStateOf(load()) }
                var stage by remember { mutableStateOf(false) }
                BackHandler(stage) { /* exit is available only between rounds */ }
                LaunchedEffect(stage) { immersive(stage) }
                if(stage) Stage(config) { stage=false }
                else Admin(config,{ config=it; save(it) },{ stage=true })
            }
        }
    }
}

@Composable
private fun Admin(config: WheelConfig, update: (WheelConfig)->Unit, open: ()->Unit) {
    var title by remember(config.title) { mutableStateOf(config.title) }
    var seconds by remember(config.durationSeconds) { mutableFloatStateOf(config.durationSeconds.toFloat()) }
    var labels by remember(config.segments) { mutableStateOf(config.segments.joinToString("\n") { it.label }) }
    val entries = labels.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val valid = title.isNotBlank() && title.length<=80 && entries.size in 2..60 && entries.all { it.length<=40 }
    val palette = listOf(0xFF185C43L,0xFFB83140L,0xFF8B572AL,0xFF24678CL,0xFF794A9CL,0xFFB18335L)
    fun draft() = WheelConfig(title.trim(),entries.mapIndexed { i,s -> Segment(s,palette[i%palette.size]) },seconds.toInt())
    Surface(modifier=Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Text("RULETEA.PE",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary)
            Text("Administrador · Demostración gratuita")
            OutlinedTextField(title,{ title=it },label={Text("Nombre del evento")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            Text("Duración de ronda: "+seconds.toInt()+" segundos")
            Slider(seconds,{seconds=it},valueRange=10f..90f,steps=79)
            OutlinedTextField(labels,{labels=it},label={Text("Casillas · una por línea")},modifier=Modifier.fillMaxWidth().heightIn(min=160.dp,max=320.dp))
            Text("Casillas: "+entries.size+" / 60")
            if(!valid) Text("Ingresa un título válido y entre 2 y 60 casillas de hasta 40 caracteres.")
            Button(onClick={update(draft())},enabled=valid,modifier=Modifier.fillMaxWidth()) { Text("Guardar configuración") }
            Button(onClick={update(draft());open()},enabled=valid,modifier=Modifier.fillMaxWidth()) { Text("Abrir escenario") }
        }
    }
}

@Composable
private fun Stage(config: WheelConfig, exit: ()->Unit) {
    val angle = remember { Animatable(0f) }
    val engine = remember { WheelEngine() }
    var running by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<String?>(null) }
    var phase by remember { mutableStateOf("LISTO") }
    LaunchedEffect(round) {
        if(round==0) return@LaunchedEffect
        running=true
        result=null
        val selected=engine.select(config)
        val intro=(config.durationSeconds*0.25f).toInt().coerceAtLeast(2)
        val hold=3
        val spin=config.durationSeconds-intro-hold
        phase="COMIENZA EN"
        for(i in intro downTo 1) { countdown=i; delay(1000) }
        countdown=0
        phase="GIRANDO"
        val target=WheelEngine.targetAngle(angle.value,config.segments.size,selected)
        angle.animateTo(target,tween(spin*1000,easing=CubicBezierEasing(0.22f,0.05f,0.12f,1f)))
        angle.snapTo(target%360f)
        phase="RESULTADO"
        result=config.segments[selected].label
        delay(hold*1000L)
        running=false
    }
    BackHandler(!running) { exit() }
    Surface(Modifier.fillMaxSize(),color=Color(0xFF091D18)) {
        Row(Modifier.fillMaxSize().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
            WheelCanvas(config,angle.value,Modifier.weight(1.3f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                Text(config.title,style=MaterialTheme.typography.headlineSmall,color=Color(0xFFFFD47A))
                Text("DEMO GRATUITA",style=MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(12.dp))
                Text(phase,style=MaterialTheme.typography.labelLarge)
                if(countdown>0) Text(countdown.toString(),fontSize=42.sp)
                result?.let { Text(it,fontSize=28.sp,color=Color(0xFFFFD47A)) }
                Spacer(Modifier.height(12.dp))
                if(!running) {
                    Button(onClick={running=true;round++}) { Text("Iniciar ronda") }
                    TextButton(onClick=exit) { Text("Administrador") }
                }
            }
        }
    }
}

@Composable
private fun WheelCanvas(config: WheelConfig, angle: Float, modifier: Modifier) {
    Canvas(modifier) {
        val center=Offset(size.width/2,size.height/2)
        val r=min(size.width,size.height)*0.43f
        drawCircle(Brush.radialGradient(listOf(Color(0xFF467D56),Color(0xFF091D18)),center,r*1.45f),r*1.45f,center)
        drawCircle(Color(0xFFB78635),r*1.075f,center)
        drawCircle(Color(0xFFFFE3A0),r*1.04f,center,style=Stroke(r*0.025f))
        val step=360f/config.segments.size
        rotate(angle,center) {
            config.segments.forEachIndexed { i,s ->
                val start=-90f+i*step
                drawArc(Color(s.color),start,step,true,Offset(center.x-r,center.y-r),androidx.compose.ui.geometry.Size(r*2,r*2))
                val rad=start*PI/180
                drawLine(Color(0xFFFFE3A0),center,Offset(center.x+r*cos(rad).toFloat(),center.y+r*sin(rad).toFloat()),strokeWidth=1.5f)
                val mid=start+step/2
                drawIntoCanvas { canvas ->
                    val native=canvas.nativeCanvas
                    native.save()
                    native.rotate(mid,center.x,center.y)
                    val p=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color=android.graphics.Color.WHITE
                        textSize=min(r*0.12f,r*0.52f*step*PI.toFloat()/180f)
                        textAlign=android.graphics.Paint.Align.RIGHT
                        isFakeBoldText=true
                    }
                    val label=s.label
                    if(p.measureText(label)>r*0.59f) p.textSize*=r*0.59f/p.measureText(label)
                    native.drawText(label,center.x+r*0.92f,center.y-p.ascent()/3,p)
                    native.restore()
                }
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFF42735B),Color(0xFF12362B)),center,r*0.26f),r*0.26f,center)
        drawCircle(Color(0xFFFFD47A),r*0.27f,center,style=Stroke(r*0.025f))
        val pointer=Path().apply {
            moveTo(center.x-r*0.09f,center.y-r*1.12f)
            lineTo(center.x+r*0.09f,center.y-r*1.12f)
            lineTo(center.x,center.y-r*0.88f)
            close()
        }
        drawPath(pointer,Color(0xFFFFD47A))
    }
}
