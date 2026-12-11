package pe.ruletea.app

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import pe.ruletea.engine.WheelFace
import pe.ruletea.engine.WheelViewport
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.View
import android.view.WindowManager
import kotlin.math.min
import pe.ruletea.engine.StageLayout
import pe.ruletea.engine.CinematicCue
import pe.ruletea.engine.EventBranding
import kotlinx.coroutines.*

/** Read-only snapshot. The presentation cannot start or select a round. */
internal data class ExternalFrame(val angle: Float=0f,val phase: String="ESCENARIO LISTO",val countdown: Int=0,val selected: Int?=null,val moving: Boolean=false,val phaseIndex: Int=-1,val modeLabel: String="RULETA DE PREMIOS",val fixedPrize: String?=null,val cue: CinematicCue=CinematicCue(),val resultPhotoId: String?=null)

internal class ExternalStageController(
    private val context: Context,
    private val settings: ShowSettings,
    private val branding: EventBranding=EventBranding(),
    private val connection: (Boolean)->Unit
): DisplayManager.DisplayListener {
    private val manager=context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private var presentation: PublicPresentation?=null
    private var latest=ExternalFrame()
    private var closed=false

    init {
        manager.registerDisplayListener(this,Handler(Looper.getMainLooper()))
        sync()
    }
    fun update(frame: ExternalFrame) {
        latest=frame
        try { presentation?.update(frame) } catch(_: RuntimeException) {
            val stale=presentation;presentation=null
            runCatching { stale?.dismiss() };connection(false)
        }
    }
    private fun sync() {
        if(closed) return
        val display=manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.isValid && it.displayId!=Display.DEFAULT_DISPLAY }
        val current=presentation
        if(current!=null && current.isShowing && current.display.displayId==display?.displayId) return
        presentation=null
        runCatching { current?.dismiss() }
        if(display!=null) {
            try {
                val next=PublicPresentation(context,display,settings,branding)
                next.show()
                next.update(latest)
                presentation=next
                next.setOnDismissListener {
                    if(presentation===next) {
                        presentation=null
                        connection(false)
                    }
                }
            } catch(_: RuntimeException) { presentation=null }
        }
        connection(presentation?.isShowing==true)
    }
    override fun onDisplayAdded(displayId: Int)=sync()
    override fun onDisplayRemoved(displayId: Int)=sync()
    override fun onDisplayChanged(displayId: Int)=sync()
    fun close() {
        if(closed) return
        closed=true
        manager.unregisterDisplayListener(this)
        val current=presentation
        presentation=null
        runCatching { current?.dismiss() }
        connection(false)
    }
}

private class PublicPresentation(context: Context,display: Display,private val settings: ShowSettings,private val branding: EventBranding): Presentation(context,display) {
    private var stage: PublicStageView?=null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        stage=PublicStageView(context,settings,branding)
        setContentView(stage!!)
    }
    fun update(frame: ExternalFrame) { stage?.update(frame) }
}

private class PublicStageView(context: Context,private val settings: ShowSettings,private val branding: EventBranding): View(context) {
    private val assets=ImageAssets(context)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bold=Typeface.create("sans-serif",Typeface.BOLD)
    private var work: CoroutineScope?=null
    private var textureJob: Job?=null
    private var photoJob: Job?=null
    private var frame=ExternalFrame()
    private var receivedFrame=false
    private val faceLabels=WheelFace(settings.wheel.segments)
    private data class ResultKey(val value: String,val width: Int,val height: Int,val color: Int)
    private var resultKey: ResultKey?=null
    private var resultLayout: StaticLayout?=null
    private var renderer: WheelRenderer?=null
    private var photo: Bitmap?=null
    private var logo: Bitmap?=null
    private val logoRect=RectF()
    private val brandLine=listOf(branding.organizer,branding.sponsor.takeIf { it.isNotBlank() }?.let { "Patrocina: "+it }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
    private var photoId: String?=null
    private var backdrop: StageBackdropRenderer?=null
    private val celebration=StageCelebrationRenderer(settings)
    private val panelRect=RectF()
    private var diameter=0f
    private var centerX=0f
    private var centerY=0f
    private var panelX=0f
    private var panelY=0f
    private var panelWidth=0f
    private var panelHeight=0f
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        work=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
        if(width>0 && height>0) {
            backdrop=StageBackdropRenderer(settings,width.toFloat(),height.toFloat())
            prepareWheel()
        }
        loadPhoto(photoId)
        if(branding.logoId!=null) work?.launch {
            logo=withContext(Dispatchers.IO) { StageAssets.photo(assets,branding.logoId,true) }
            invalidate()
        }
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        if(w<=0 || h<=0) return
        val layout=StageLayout.of(w.toFloat(),h.toFloat())
        val zoom=if(settings.effects && !settings.reducedMotion && settings.graphics!=GraphicsProfile.ECO && settings.cameraView==CameraView.CINEMA) 1.08f else 1f
        val availableWidth=if(layout.wide) 2f*minOf(layout.centerX,layout.panelX-layout.panelWidth/2-layout.centerX) else w.toFloat()
        val availableHeight=if(layout.wide) 2f*minOf(layout.centerY,h-layout.centerY) else 2f*minOf(layout.centerY,layout.panelY-layout.panelHeight/2-layout.centerY)
        diameter=2f*WheelViewport.radius(availableWidth.coerceAtLeast(1f),availableHeight.coerceAtLeast(1f),settings.cameraView.tilt,zoom)
        resultKey=null;resultLayout=null
        centerX=layout.centerX;centerY=layout.centerY
        panelX=layout.panelX;panelY=layout.panelY;panelWidth=layout.panelWidth;panelHeight=layout.panelHeight
        panelRect.set(panelX-panelWidth/2,panelY-panelHeight/2,panelX+panelWidth/2,panelY+panelHeight/2)
        backdrop=StageBackdropRenderer(settings,w.toFloat(),h.toFloat())
        prepareWheel()
    }
    private fun prepareWheel() {
        textureJob?.cancel()
        renderer=null
        if(diameter<=0f) return
        val key=StageAssets.wheelKey(settings,diameter.toInt())
        val x=centerX; val y=centerY; val radius=diameter/2f
        textureJob=work?.launch {
            val bitmap=withContext(Dispatchers.IO) {
                try { StageAssets.wheel(context.applicationContext,settings,key) }
                catch(e: CancellationException) { throw e }
                catch(_: Exception) { null }
            }
            if(bitmap!=null) renderer=WheelRenderer(settings,bitmap,x,y,radius)
            invalidate()
        }
    }
    private fun loadPhoto(id: String?) {
        photoJob?.cancel()
        photo=null
        if(id==null) return
        photoJob=work?.launch {
            val loaded=withContext(Dispatchers.IO) { StageAssets.photo(assets,id) }
            if(photoId==id) { photo=loaded;invalidate() }
        }
    }
    fun update(value: ExternalFrame) {
        val previous=frame
        if(receivedFrame && previous==value) return
        if(!receivedFrame || previous.selected!=value.selected || previous.phase!=value.phase || previous.fixedPrize!=value.fixedPrize) {
            val announced=value.selected?.let { index -> settings.wheel.segments.getOrNull(index)?.label?.let { label ->
                listOfNotNull("Resultado confirmado",faceLabels.reference(index),label,value.fixedPrize).joinToString(". ")
            } } ?: value.phase
            if(contentDescription!=announced) contentDescription=announced
        }
        frame=value;receivedFrame=true
        val next=value.selected?.let { value.resultPhotoId ?: settings.wheel.segments.getOrNull(it)?.imageId }
        if(next!=photoId) {
            photoId=next
            loadPhoto(next)
        }
        postInvalidateOnAnimation()
    }
    private fun label(canvas: Canvas,value: String,x: Float,y: Float,nominal: Float,color: Int) {
        paint.style=Paint.Style.FILL
        paint.color=color
        paint.typeface=bold
        paint.textAlign=Paint.Align.CENTER
        paint.textSize=nominal.coerceAtLeast(8f)
        val length=paint.measureText(value)
        val usable=panelWidth*.88f
        if(length>usable && usable>0f) paint.textSize*=usable/length
        canvas.drawText(value,x,y-(paint.ascent()+paint.descent())/2,paint)
    }
    /** Cache wrapped full result text by content and viewport, not by animation frame. */
    private fun drawResult(canvas: Canvas,value: String,top: Float,bottom: Float,color: Int) {
        val availableWidth=(panelWidth*.88f).toInt().coerceAtLeast(1)
        val availableHeight=(bottom-top).toInt().coerceAtLeast(1)
        val key=ResultKey(value,availableWidth,availableHeight,color)
        if(resultKey!=key) {
            val textPaint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.color=color;typeface=bold }
            var size=minOf(panelWidth*.105f,panelHeight*.115f).coerceAtLeast(1f)
            var built: StaticLayout
            do {
                textPaint.textSize=size
                built=StaticLayout.Builder.obtain(value,0,value.length,textPaint,availableWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
                if(built.height<=availableHeight || size<=1f) break
                size=(size*.9f).coerceAtLeast(1f)
            } while(true)
            resultLayout=built;resultKey=key
        }
        val block=resultLayout ?: return
        canvas.save()
        canvas.clipRect(panelX-availableWidth/2f,top,panelX+availableWidth/2f,bottom)
        canvas.translate(panelX-availableWidth/2f,top+(availableHeight-block.height).coerceAtLeast(0)/2f)
        block.draw(canvas);canvas.restore()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        backdrop?.draw(canvas,frame.cue) ?: canvas.drawColor(settings.theme.dark.toInt())
        val accent=settings.theme.accent.toInt()
        renderer?.draw(canvas,frame.angle,frame.selected,frame.moving,frame.cue)
        paint.shader=null;paint.style=Paint.Style.FILL;paint.color=0xD90C1119.toInt()
        canvas.drawRoundRect(panelRect,panelHeight*.045f,panelHeight*.045f,paint)
        paint.style=Paint.Style.STROKE;paint.strokeWidth=(panelHeight*.003f).coerceAtLeast(1f)
        paint.color=(accent and 0x00FFFFFF) or 0x50000000
        canvas.drawRoundRect(panelRect,panelHeight*.045f,panelHeight*.045f,paint)
        paint.style=Paint.Style.FILL
        val titleSize=panelHeight*0.070f
        val gap=panelWidth*.012f
        val barWidth=(panelWidth*.86f-gap*5)/6
        repeat(6) { index ->
            val left=panelX-panelWidth*.43f+index*(barWidth+gap)
            val y=panelY-panelHeight*.055f
            paint.color=if(frame.phaseIndex>=index) accent else (accent and 0x00FFFFFF) or 0x30000000
            canvas.drawRoundRect(left,y,left+barWidth,y+panelHeight*.008f,3f,3f,paint)
        }
        logo?.let { bitmap ->
            val edge=minOf(panelWidth*.12f,panelHeight*.09f)
            val x=panelX-panelWidth*.36f;val y=panelY-panelHeight*.40f
            val factor=edge/maxOf(bitmap.width,bitmap.height).toFloat()
            val halfW=bitmap.width*factor/2;val halfH=bitmap.height*factor/2
            logoRect.set(x-halfW,y-halfH,x+halfW,y+halfH)
            paint.color=android.graphics.Color.WHITE;canvas.drawBitmap(bitmap,null,logoRect,paint)
        }
        label(canvas,"RULETEA.PE / EN VIVO",panelX,panelY-panelHeight*0.37f,titleSize*.75f,accent)
        if(brandLine.isNotEmpty()) label(canvas,brandLine,panelX,panelY-panelHeight*.30f,titleSize*.55f,android.graphics.Color.WHITE)
        if(frame.phaseIndex<0 && branding.welcome.isNotBlank()) label(canvas,branding.welcome,panelX,panelY+panelHeight*.22f,titleSize*.70f,android.graphics.Color.WHITE)
        label(canvas,settings.wheel.title,panelX,panelY-panelHeight*0.23f,titleSize*0.95f,android.graphics.Color.WHITE)
        label(canvas,frame.modeLabel,panelX,panelY-panelHeight*0.12f,titleSize*0.52f,android.graphics.Color.WHITE)
        label(canvas,frame.phase,panelX,panelY+panelHeight*.035f,titleSize*0.82f,accent)
        if(frame.countdown>0) label(canvas,frame.countdown.toString(),panelX,panelY+panelHeight*0.20f,titleSize*1.75f,accent)
        val result=frame.selected?.let { settings.wheel.segments.getOrNull(it)?.label }
        if(result!=null) {
            val reference=frame.selected?.let { faceLabels.reference(it) }
            label(canvas,if(reference==null) "RESULTADO CONFIRMADO" else "RESULTADO · "+reference,panelX,panelY+panelHeight*.105f,titleSize*.56f,accent)
            photo?.let {
                val edge=minOf(panelHeight*.14f,panelWidth*.24f)
                val scale=edge/maxOf(it.width,it.height)
                val ww=it.width*scale; val hh=it.height*scale
                val y=panelY+panelHeight*.205f
                paint.color=android.graphics.Color.WHITE
                canvas.drawBitmap(it,null,RectF(panelX-ww/2,y-hh/2,panelX+ww/2,y+hh/2),paint)
            }
            drawResult(canvas,if(frame.fixedPrize!=null) result+"\nPremio: "+frame.fixedPrize else result,
                panelY+panelHeight*(if(photo==null) .15f else .285f),panelY+panelHeight*.47f,accent)
            celebration.draw(canvas,width.toFloat(),height.toFloat(),frame.cue.celebration)
        }
    }
    override fun onDetachedFromWindow() {
        work?.cancel();work=null
        renderer=null
        photo=null
        logo=null
        backdrop=null
        super.onDetachedFromWindow()
    }
}
