package pe.ruletea.app

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.View
import android.view.WindowManager
import kotlin.math.min
import kotlinx.coroutines.*

/** Read-only snapshot. The presentation cannot start or select a round. */
internal data class ExternalFrame(val angle: Float=0f,val phase: String="ESCENARIO LISTO",val countdown: Int=0,val selected: Int?=null,val moving: Boolean=false)

internal class ExternalStageController(
    private val context: Context,
    private val settings: ShowSettings,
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
        presentation?.update(frame)
    }
    private fun sync() {
        if(closed) return
        val display=manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.isValid && it.displayId!=Display.DEFAULT_DISPLAY }
        val current=presentation
        if(current!=null && current.isShowing && current.display.displayId==display?.displayId) return
        presentation=null
        current?.dismiss()
        if(display!=null) {
            try {
                val next=PublicPresentation(context,display,settings)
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
        current?.dismiss()
        connection(false)
    }
}

private class PublicPresentation(context: Context,display: Display,private val settings: ShowSettings): Presentation(context,display) {
    private var stage: PublicStageView?=null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        stage=PublicStageView(context,settings)
        setContentView(stage!!)
    }
    fun update(frame: ExternalFrame) { stage?.update(frame) }
}

private class PublicStageView(context: Context,private val settings: ShowSettings): View(context) {
    private val assets=ImageAssets(context)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bold=Typeface.create("sans-serif",Typeface.BOLD)
    private var work: CoroutineScope?=null
    private var textureJob: Job?=null
    private var photoJob: Job?=null
    private var frame=ExternalFrame()
    private var renderer: WheelRenderer?=null
    private var photo: Bitmap?=null
    private var photoId: String?=null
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
        if(width>0 && height>0) prepareWheel()
        loadPhoto(photoId)
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        val wide=w>=h
        diameter=if(wide) min(w*0.58f,h*0.81f) else min(w*0.84f,h*0.50f)
        if(diameter<=0f) return
        centerX=if(wide) w*0.32f else w*0.5f
        centerY=if(wide) h*0.52f else h*0.31f
        panelX=if(wide) w*0.79f else w*0.5f
        panelY=if(wide) h*0.5f else h*0.78f
        panelWidth=if(wide) w*0.35f else w*0.9f
        panelHeight=if(wide) h*0.94f else h*0.36f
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
        frame=value
        val next=value.selected?.let { settings.wheel.segments.getOrNull(it)?.imageId }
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
        if(length>panelWidth && panelWidth>0) paint.textSize*=panelWidth/length
        canvas.drawText(value,x,y-(paint.ascent()+paint.descent())/2,paint)
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(settings.theme.dark.toInt())
        val accent=settings.theme.accent.toInt()
        renderer?.draw(canvas,frame.angle,frame.selected,frame.moving)
        val titleSize=panelHeight*0.073f
        label(canvas,"RULETEA.PE",panelX,panelY-panelHeight*0.37f,titleSize,accent)
        label(canvas,settings.wheel.title,panelX,panelY-panelHeight*0.23f,titleSize*0.95f,android.graphics.Color.WHITE)
        label(canvas,"DEMOSTRACIÓN GRATUITA",panelX,panelY-panelHeight*0.12f,titleSize*0.52f,android.graphics.Color.WHITE)
        label(canvas,frame.phase,panelX,panelY,titleSize*0.82f,accent)
        if(frame.countdown>0) label(canvas,frame.countdown.toString(),panelX,panelY+panelHeight*0.20f,titleSize*1.75f,accent)
        val result=frame.selected?.let { settings.wheel.segments.getOrNull(it)?.label }
        if(result!=null) {
            photo?.let {
                val edge=panelHeight*0.19f
                val scale=edge/maxOf(it.width,it.height)
                val ww=it.width*scale; val hh=it.height*scale
                val y=panelY+panelHeight*0.14f
                paint.color=android.graphics.Color.WHITE
                canvas.drawBitmap(it,null,RectF(panelX-ww/2,y-hh/2,panelX+ww/2,y+hh/2),paint)
            }
            label(canvas,result,panelX,panelY+panelHeight*(if(photo==null) 0.20f else 0.30f),titleSize*1.24f,accent)
        }
    }
    override fun onDetachedFromWindow() {
        work?.cancel();work=null
        renderer=null
        photo=null
        super.onDetachedFromWindow()
    }
}
