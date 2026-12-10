package pe.ruletea.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.After
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StageAvTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="stage-av-"+UUID.randomUUID()
    @After fun clean(){context.deleteSharedPreferences(name)}
    @Test fun mixAndBackdropSurviveSaveDraftAndPortableConfiguration() {
        val store=ShowStore(context.getSharedPreferences(name,Context.MODE_PRIVATE))
        val library=store.library()
        val original=library.active
        assertEquals(StageMix(),original.mix)
        assertEquals(StageBackground.THEMED,original.backdrop)
        val changed=original.copy(backdrop=StageBackground.CLEAN,mix=StageMix(true,12,true,87))
        val draft=EditorDraft(original,original.wheel.title,changed)
        assertTrue(store.writeDraft(original,draft))
        assertEquals(changed,store.readDraft(library)?.value)
        val saved=EventLibrary(listOf(changed),changed.id)
        assertTrue(store.confirmEditorSave(saved))
        assertEquals(saved,store.library())
        val imported=store.importConfiguration(store.exportConfiguration(saved),saved).events.last()
        assertEquals(changed.mix,imported.mix)
        assertEquals(changed.backdrop,imported.backdrop)
    }
    @Test fun allBackdropModesDrawOpaqueBackgrounds() {
        val image=Bitmap.createBitmap(320,180,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(image)
        try {
            for(theme in StageTheme.entries) for(backdrop in StageBackground.entries) {
                image.eraseColor(android.graphics.Color.TRANSPARENT)
                StageBackdropRenderer(ShowStore.newEvent().copy(theme=theme,backdrop=backdrop),320f,180f).draw(canvas)
                assertEquals(255,android.graphics.Color.alpha(image.getPixel(0,0)))
                assertEquals(255,android.graphics.Color.alpha(image.getPixel(160,90)))
                assertEquals(1,canvas.saveCount)
            }
        } finally { image.recycle() }
    }
}
