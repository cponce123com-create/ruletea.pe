package pe.ruletea.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import pe.ruletea.engine.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.*

internal val StudioBackground=Color(0xFF10141D)
internal val StudioPanel=Color(0xFF1A2230)
internal val StudioRaised=Color(0xFF232E3D)
internal val StudioGold=Color(0xFFF0C777)
internal val StudioText=Color(0xFFEFF3F8)
internal val StudioMuted=Color(0xFFABB8C8)
internal val StudioLine=Color(0xFF46566A)
internal val StudioControlOutline=Color(0xFF78899D)
internal val StudioTeal=Color(0xFF86D4BB)

internal val StudioColors=darkColorScheme(
    primary=StudioGold,onPrimary=Color(0xFF342408),primaryContainer=Color(0xFF4B3921),onPrimaryContainer=Color(0xFFFFE1A6),
    secondary=StudioTeal,onSecondary=Color(0xFF0A3025),secondaryContainer=Color(0xFF24473D),onSecondaryContainer=StudioTeal,
    background=StudioBackground,onBackground=StudioText,surface=StudioPanel,onSurface=StudioText,
    surfaceVariant=StudioRaised,onSurfaceVariant=StudioMuted,outline=StudioControlOutline,outlineVariant=StudioLine,
    surfaceContainer=StudioPanel,surfaceContainerLow=StudioPanel,surfaceContainerHigh=StudioRaised,
    surfaceContainerHighest=StudioRaised,surfaceContainerLowest=StudioBackground,
    error=Color(0xFFFFB5AE),onError=Color(0xFF601411)
)

/** Shared tokens, independent from the public event theme. */
internal object StudioTokens {
    val smallShape=RoundedCornerShape(9.dp)
    val mediumShape=RoundedCornerShape(14.dp)
    val largeShape=RoundedCornerShape(22.dp)
    val cardPadding=16.dp
    val pagePadding=16.dp
    val touchTarget=48.dp
    val itemGap=12.dp
    val typography=Typography(
        headlineMedium=TextStyle(fontSize=28.sp,lineHeight=34.sp,fontWeight=FontWeight.Bold),
        headlineSmall=TextStyle(fontSize=24.sp,lineHeight=30.sp,fontWeight=FontWeight.Bold),
        titleLarge=TextStyle(fontSize=20.sp,lineHeight=26.sp,fontWeight=FontWeight.SemiBold),
        titleMedium=TextStyle(fontSize=16.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold),
        titleSmall=TextStyle(fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium),
        bodyLarge=TextStyle(fontSize=16.sp,lineHeight=23.sp),
        bodyMedium=TextStyle(fontSize=14.sp,lineHeight=21.sp),
        bodySmall=TextStyle(fontSize=12.sp,lineHeight=17.sp),
        labelLarge=TextStyle(fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium),
        labelMedium=TextStyle(fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium),
        labelSmall=TextStyle(fontSize=11.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium)
    )
    val shapes=Shapes(extraSmall=smallShape,small=smallShape,medium=mediumShape,large=largeShape,extraLarge=largeShape)
}

@Composable
internal fun StudioTheme(content: @Composable ()->Unit) {
    MaterialTheme(colorScheme=StudioColors,typography=StudioTokens.typography,shapes=StudioTokens.shapes,content=content)
}

internal enum class StudioPage(val label: String,val title: String,val subtitle: String) {
    HOME("Inicio","Tu estudio","Organiza y abre tu evento"),
    WHEEL("Ruleta","Editor de ruleta","Personaliza cada casilla"),
    SETTINGS("Ajustes","Producción","Configura el escenario"),
    HISTORY("Historial","Resultados","Consulta y exporta las rondas")
}

@Composable
internal fun StudioMark(modifier: Modifier=Modifier.size(42.dp)) {
    Canvas(modifier) {
        val c=center
        val r=size.minDimension*0.42f
        drawCircle(StudioRaised,r,c)
        drawCircle(StudioGold,r*0.94f,c,style=Stroke(r*0.075f))
        repeat(8) { i ->
            val a=-90f+i*45f
            drawArc(if(i%2==0) StudioGold else StudioTeal,a+2f,41f,true,
                Offset(c.x-r*0.79f,c.y-r*0.79f),Size(r*1.58f,r*1.58f))
        }
        drawCircle(StudioBackground,r*0.27f,c)
        drawCircle(StudioGold,r*0.15f,c)
        val pointer=Path().apply {
            moveTo(c.x-r*0.16f,c.y-r*1.13f)
            lineTo(c.x+r*0.16f,c.y-r*1.13f)
            lineTo(c.x,c.y-r*0.73f)
            close()
        }
        drawPath(pointer,StudioGold)
    }
}

@Composable
internal fun StudioGlyph(page: StudioPage,color: Color,modifier: Modifier=Modifier.size(23.dp)) {
    Canvas(modifier) {
        fun p(x: Float,y: Float)=Offset(size.width*x,size.height*y)
        val stroke=size.minDimension*0.075f
        fun line(x:Float,y:Float,xx:Float,yy:Float) { drawLine(color,p(x,y),p(xx,yy),strokeWidth=stroke,cap=StrokeCap.Round) }
        when(page) {
            StudioPage.HOME -> {
                line(.10f,.45f,.50f,.10f);line(.50f,.10f,.90f,.45f)
                line(.22f,.43f,.22f,.88f);line(.22f,.88f,.78f,.88f);line(.78f,.88f,.78f,.43f)
                line(.43f,.88f,.43f,.60f);line(.43f,.60f,.57f,.60f);line(.57f,.60f,.57f,.88f)
            }
            StudioPage.WHEEL -> {
                drawCircle(color,size.minDimension*.36f,center,style=Stroke(stroke))
                repeat(6) { i ->
                    val a=i*PI/3
                    line(.5f,.5f,.5f+.32f*cos(a).toFloat(),.5f+.32f*sin(a).toFloat())
                }
                drawCircle(color,size.minDimension*.08f,center)
                line(.46f,.04f,.54f,.04f)
            }
            StudioPage.SETTINGS -> {
                for(i in 0..2) {
                    val y=.23f+i*.27f
                    val x=listOf(.33f,.69f,.45f)[i]
                    line(.12f,y,.88f,y)
                    drawCircle(StudioPanel,size.minDimension*.10f,p(x,y))
                    drawCircle(color,size.minDimension*.10f,p(x,y),style=Stroke(stroke))
                }
            }
            StudioPage.HISTORY -> {
                drawCircle(color,size.minDimension*.38f,center,style=Stroke(stroke))
                line(.50f,.25f,.50f,.51f);line(.50f,.51f,.70f,.62f)
            }
        }
    }
}

@Composable
internal fun StudioCard(title: String?=null,subtitle: String?=null,modifier: Modifier=Modifier,content: @Composable ColumnScope.()->Unit) {
    Surface(modifier.fillMaxWidth(),shape=StudioTokens.largeShape,color=StudioPanel,border=BorderStroke(1.dp,StudioLine)) {
        Column(Modifier.padding(StudioTokens.cardPadding),verticalArrangement=Arrangement.spacedBy(StudioTokens.itemGap)) {
            if(title!=null) Text(title,style=MaterialTheme.typography.titleMedium,modifier=Modifier.semantics { heading() })
            if(subtitle!=null) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            content()
        }
    }
}

@Composable
internal fun StudioStatus(text: String,warning: Boolean=false,modifier: Modifier=Modifier) {
    val background by animateColorAsState(if(warning) Color(0xFF4B3921) else Color(0xFF24473D),tween(160),label="status")
    Surface(modifier,shape=StudioTokens.smallShape,color=background) {
        Text(text,Modifier.padding(horizontal=10.dp,vertical=6.dp),
            style=MaterialTheme.typography.labelMedium,color=if(warning) Color(0xFFFFE1A6) else StudioTeal)
    }
}

@Composable
internal fun StudioMetric(value: String,label: String,modifier: Modifier=Modifier,detail: String?=null) {
    Surface(modifier,shape=StudioTokens.mediumShape,color=StudioBackground,border=BorderStroke(1.dp,StudioLine)) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(label,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            Text(value,style=MaterialTheme.typography.headlineSmall,color=StudioGold)
            if(detail!=null) Text(detail,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
        }
    }
}

@Composable
internal fun StudioBrand(modifier: Modifier=Modifier,large: Boolean=false) {
    val compact=LocalDensity.current.fontScale>=1.4f && !large
    Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        StudioMark(Modifier.size(if(large) 56.dp else if(compact) 28.dp else 40.dp))
        Column(Modifier.weight(1f,fill=false)) {
            Text("RULETEA.PE",style=if(large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                fontWeight=FontWeight.Bold,color=StudioText)
            if(!compact) Text("ESTUDIO DE EVENTOS",style=MaterialTheme.typography.labelSmall,color=StudioGold,letterSpacing=0.8.sp)
        }
    }
}


/** The same authoritative draw plan powers readiness in both administration screens. */
internal fun studioDrawBlock(ops: EventOperations?,wheel: WheelConfig): String? {
    if(ops==null || ops.drawPlan(wheel)!=null) return null
    return when {
        ops.closed -> "Evento cerrado. Consulta los registros."
        ops.winners.any { it.round.status==RoundStatus.PENDING } -> "Hay una ronda pendiente de recuperar."
        ops.winners.size>=EventOperations.WINNER_LIMIT -> "Límite de resultados alcanzado."
        ops.drawRules.fixedPrize!=null && ops.fixedPrizeFor(wheel)==null ->
            "El premio establecido está agotado, retirado o no existe. Repón unidades, elige otro premio o reactiva el obsequio."
        (ops.drawRules.mode==DrawMode.PRIZES || ops.drawRules.mode==DrawMode.MIXED) && ops.prizeSegments(wheel).size<2 ->
            "Se necesitan al menos dos casillas elegibles. Repón unidades, reactiva o agrega obsequios."
        ops.drawRules.mode!=DrawMode.PRIZES && ops.awaitingMixedPrize()==null && ops.eligibleParticipants().isEmpty() ->
            "No quedan participantes elegibles. Registra o reactiva personas, o cambia la regla de exclusión."
        ops.drawRules.mode!=DrawMode.PRIZES && ops.awaitingMixedPrize()==null && ops.eligibleParticipants().size==1 ->
            "Solo queda un participante elegible. Registra o reactiva otro; no se puede girar con una sola casilla."
        ops.drawRules.mode!=DrawMode.PRIZES && ops.awaitingMixedPrize()==null && ops.eligibleParticipants().size>FREE_WHEEL_LIMIT ->
            "Hay más de 60 participantes elegibles. Retira temporalmente personas hasta tener como máximo 60."
        else -> "No hay una ronda disponible con la configuración actual."
    }
}

@Composable
internal fun StudioFlowAction(number: String,title: String,subtitle: String,tag: String,
    enabled: Boolean=true,onClick: ()->Unit) {
    Surface(Modifier.fillMaxWidth().testTag(tag).clickable(enabled=enabled,role=Role.Button,onClick=onClick),
        shape=StudioTokens.mediumShape,color=StudioBackground,border=BorderStroke(1.dp,StudioLine)) {
        Row(Modifier.fillMaxWidth().heightIn(min=64.dp).padding(horizontal=12.dp,vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(32.dp).background(StudioRaised,StudioTokens.smallShape),contentAlignment=Alignment.Center) {
                Text(number,color=if(enabled) StudioGold else StudioMuted,style=MaterialTheme.typography.titleSmall)
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(title,style=MaterialTheme.typography.titleSmall,color=if(enabled) StudioText else StudioMuted)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            }
            Text("›",color=if(enabled) StudioGold else StudioMuted,fontSize=22.sp)
        }
    }
}

@Composable
internal fun StudioExpandButton(title: String,expanded: Boolean,onToggle: ()->Unit,tag: String) {
    OutlinedButton(onClick=onToggle,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics { stateDescription=if(expanded) "Expandido" else "Contraído" }.testTag(tag),
        contentPadding=PaddingValues(horizontal=12.dp,vertical=8.dp)) {
        Text(title,Modifier.weight(1f))
        Text(if(expanded) "−" else "+",color=StudioGold,fontSize=20.sp)
    }
}
