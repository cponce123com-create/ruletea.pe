package pe.ruletea.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
internal val StudioLine=Color(0xFF354354)
internal val StudioTeal=Color(0xFF86D4BB)

internal val StudioColors=darkColorScheme(
    primary=StudioGold,onPrimary=Color(0xFF342408),primaryContainer=Color(0xFF4B3921),onPrimaryContainer=Color(0xFFFFE1A6),
    secondary=StudioTeal,onSecondary=Color(0xFF0A3025),secondaryContainer=Color(0xFF24473D),onSecondaryContainer=StudioTeal,
    background=StudioBackground,onBackground=StudioText,surface=StudioPanel,onSurface=StudioText,
    surfaceVariant=StudioRaised,onSurfaceVariant=StudioMuted,outline=StudioLine,outlineVariant=StudioLine,
    surfaceContainer=StudioPanel,surfaceContainerLow=StudioPanel,surfaceContainerHigh=StudioRaised,
    surfaceContainerHighest=StudioRaised,surfaceContainerLowest=StudioBackground,
    error=Color(0xFFFFB5AE),onError=Color(0xFF601411)
)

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
        val r=size.minDimension*0.43f
        drawCircle(StudioRaised,r,c)
        repeat(8) { i ->
            drawArc(if(i%2==0) StudioGold else StudioTeal,-90f+i*45f,42f,true,Offset(c.x-r*0.80f,c.y-r*0.80f),Size(r*1.6f,r*1.6f))
        }
        drawCircle(StudioPanel,r*0.26f,c)
        drawCircle(StudioGold,r*0.95f,c,style=Stroke(r*0.10f))
        val pointer=Path().apply {
            moveTo(c.x-r*0.14f,c.y-r*1.08f)
            lineTo(c.x+r*0.14f,c.y-r*1.08f)
            lineTo(c.x,c.y-r*0.70f)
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
    Surface(modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),color=StudioPanel,border=BorderStroke(1.dp,StudioLine)) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(title!=null) Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            if(subtitle!=null) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            content()
        }
    }
}
