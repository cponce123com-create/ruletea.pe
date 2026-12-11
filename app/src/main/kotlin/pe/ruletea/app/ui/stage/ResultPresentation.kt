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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
internal fun ResultPresentation(settings: ShowSettings, result: String, imageId: String?, compact: Boolean, progress: ()->Float,resultReference: String?=null,prizeNote: String?=null) {
    val accent=Color(settings.theme.accent)
    Surface(color=Color(settings.theme.dark).copy(alpha=0.95f),shape=RoundedCornerShape(16.dp),
        border=BorderStroke(1.dp,accent.copy(alpha=.65f)),modifier=Modifier.fillMaxWidth().padding(top=4.dp).graphicsLayer {
            val p=if(settings.reducedMotion || !settings.effects) 1f else progress().coerceIn(0f,1f)
            alpha=1f;scaleX=.96f+.04f*p;scaleY=scaleX
        }) {
        Column(Modifier.padding(if(compact) 6.dp else 12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("RESULTADO CONFIRMADO",color=accent,style=MaterialTheme.typography.labelMedium,modifier=Modifier.testTag("stage-confirmed"))
            if(resultReference!=null) Text(resultReference,color=Color(0xFFF4F5F7),style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center,modifier=Modifier.testTag("stage-result-reference"))
            Text(result,style=(if(compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall).copy(fontWeight=FontWeight.Bold),color=accent,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().semantics { liveRegion=LiveRegionMode.Polite;heading() }.testTag("stage-result-text"))
            if(prizeNote!=null) Text("Premio: "+prizeNote,color=Color(0xFFF4F5F7),style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center)
            if(imageId!=null) AssetThumbnail(imageId,Modifier.fillMaxWidth().height(if(compact) 52.dp else 88.dp),description="Fotografía del premio")
            else if(!compact && settings.revealStyle!=RevealStyle.CLASSIC) {
                Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                    val p=if(settings.reducedMotion || !settings.effects) 1f else progress().coerceIn(0f,1f)
                    val c=Offset(size.width/2,size.height/2)
                    val r=min(size.width,size.height)*0.45f
                    when(settings.revealStyle) {
                        RevealStyle.GIFT -> {
                            val top=Offset(c.x-r,c.y-r*0.1f)
                            drawRoundRect(Color(settings.theme.colors[1]),top,Size(r*2,r*0.95f),CornerRadius(r*0.09f))
                            drawRect(accent,Offset(c.x-r*0.14f,top.y),Size(r*0.28f,r*0.95f))
                            val y=c.y-r*0.42f-p*r*0.48f
                            drawRoundRect(accent,Offset(c.x-r*1.08f,y),Size(r*2.16f,r*0.28f),CornerRadius(r*0.08f))
                            drawCircle(accent,r*0.16f,Offset(c.x-r*0.2f,y-r*0.05f),style=Stroke(2f))
                            drawCircle(accent,r*0.16f,Offset(c.x+r*0.2f,y-r*0.05f),style=Stroke(2f))
                        }
                        RevealStyle.SPOTLIGHT -> {
                            drawCircle(accent.copy(alpha=0.10f),r*(0.8f+p*0.18f),c)
                            drawCircle(accent,r*0.75f,c,style=Stroke(2f))
                            val star=Path().apply {
                                for(i in 0..9) {
                                    val a=i*PI/5-PI/2
                                    val rr=if(i%2==0) r*0.53f else r*0.23f
                                    val x=c.x+rr*cos(a).toFloat()
                                    val y=c.y+rr*sin(a).toFloat()
                                    if(i==0) moveTo(x,y) else lineTo(x,y)
                                }
                                close()
                            }
                            drawPath(star,accent)
                        }
                        RevealStyle.CLASSIC -> Unit
                    }
                }
            }
        }
    }
}
