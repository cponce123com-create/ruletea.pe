package pe.ruletea.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class StudioState(
    val library: EventLibrary?=null,
    val startupFailed: Boolean=false,
    val history: List<ResultEntry> = emptyList(),
    val journalStatus: String="",
    val saveBusy: Boolean=false,
    val saveStatus: String="",
    val openRequested: Boolean=false,
    val page: StudioPage=StudioPage.HOME,
    val imageBusy: Boolean=false,
    val imageStatus: String="",
    val exportStatus: String=""
)

/** Owns saved Studio state and serializes UI-originated storage operations.
 * Unlock and public-stage lifecycle remain owned by the Activity, never persisted here.
 */
internal class StudioViewModel(
    application: Application,
    private val repository: StudioDataSource
): AndroidViewModel(application) {
    constructor(application: Application): this(application,StudioRepository(application))
    private val mutable=MutableStateFlow(StudioState())
    val state=mutable.asStateFlow()
    val pins get()=repository.pins
    private var imageTarget: ImageTarget?=null
    private var pendingExport: List<ResultEntry> = emptyList()

    init {
        viewModelScope.launch {
            val boot=repository.initialize()
            mutable.update { previous ->
                boot.fold({ value -> previous.copy(library=value.library,history=value.history,
                    journalStatus=if(value.recovered) "" else RECOVERY_ERROR) },
                    { previous.copy(startupFailed=true) })
            }
        }
    }

    fun navigate(page: StudioPage) { mutable.update { it.copy(page=page) } }
    fun consumeOpenRequest() { mutable.update { it.copy(openRequested=false) } }

    fun save(value: EventLibrary,openAfter: Boolean=false) {
        val current=mutable.value
        if(current.library==null || current.saveBusy || current.imageBusy || (openAfter && current.journalStatus.isNotEmpty())) return
        mutable.update { it.copy(saveBusy=true,saveStatus="",openRequested=false) }
        viewModelScope.launch {
            val ok=repository.save(value)
            mutable.update {
                if(ok) it.copy(library=value,saveBusy=false,saveStatus="Configuración guardada",openRequested=openAfter)
                else it.copy(saveBusy=false,saveStatus="No se pudo guardar. Revisa el almacenamiento y vuelve a intentar.")
            }
        }
    }

    suspend fun beginRound(entry: ResultEntry): Boolean {
        val ok=repository.begin(entry)
        if(!ok) mutable.update { it.copy(journalStatus="No se pudo guardar el inicio de la ronda.") }
        return ok
    }
    suspend fun finishRound(id: String): Boolean {
        val result=repository.finish(id)
        mutable.update { previous -> previous.copy(
            history=if(result.ok) result.history else previous.history,
            journalStatus=if(result.ok) "" else "El cierre del registro no pudo confirmarse."
        ) }
        return result.ok
    }
    fun recoverJournal() {
        mutable.update { it.copy(journalStatus="Comprobando el registro local…",openRequested=false) }
        viewModelScope.launch {
            val result=repository.recover()
            mutable.update { previous -> previous.copy(
                history=if(result.ok) result.history else previous.history,
                journalStatus=if(result.ok) "" else RECOVERY_ERROR
            ) }
        }
    }

    fun prepareImage(index: Int): Boolean {
        val current=mutable.value
        val event=current.library?.active ?: return false
        val slot=event.wheel.segments.getOrNull(index) ?: return false
        if(current.imageBusy || current.saveBusy) return false
        imageTarget=ImageTarget(event.id,index,slot)
        mutable.update { it.copy(imageBusy=true,imageStatus="") }
        return true
    }
    fun cancelImage(message: String="Importación cancelada") {
        imageTarget=null
        mutable.update { it.copy(imageBusy=false,imageStatus=message) }
    }
    fun receiveImage(uri: Uri?) {
        val target=imageTarget
        imageTarget=null
        val library=mutable.value.library
        if(uri==null || target==null || library==null) { cancelImage();return }
        viewModelScope.launch {
            val imported=repository.importImage(uri,target,library)
            mutable.update { previous -> imported.fold(
                { previous.copy(library=it,imageBusy=false,imageStatus="Imagen guardada") },
                { previous.copy(imageBusy=false,imageStatus="No se pudo importar o guardar la imagen. Comprueba el formato, tamaño y espacio libre.") }
            ) }
        }
    }
    fun cleanupImages() {
        val current=mutable.value
        val library=current.library ?: return
        if(current.imageBusy || current.saveBusy) return
        mutable.update { it.copy(imageBusy=true,imageStatus="") }
        viewModelScope.launch {
            val result=repository.cleanup(library)
            mutable.update { previous -> previous.copy(imageBusy=false,imageStatus=result.fold(
                { "Imágenes eliminadas: "+it.deleted+" · "+it.bytes/1024+" KB liberados"+(if(it.failed>0) " · "+it.failed+" sin eliminar" else "") },
                { "No se pudo liberar espacio" }
            )) }
        }
    }

    fun prepareExport(data: List<ResultEntry>) {
        pendingExport=data.toList()
        mutable.update { it.copy(exportStatus="") }
    }
    fun receiveExport(uri: Uri?) {
        val data=pendingExport
        pendingExport=emptyList()
        if(uri==null || data.isEmpty()) {
            mutable.update { it.copy(exportStatus="Exportación cancelada") }
            return
        }
        viewModelScope.launch {
            val ok=repository.export(uri,data)
            mutable.update { it.copy(exportStatus=if(ok) "Historial exportado" else "No se pudo exportar") }
        }
    }

    private companion object {
        const val RECOVERY_ERROR="No se pudo recuperar el registro. Revisa el almacenamiento y reinicia la aplicación."
    }
}
