package pe.ruletea.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    val exportStatus: String="",
    val draft: EditorDraft?=null,
    val draftStatus: String="",
    val backupBusy: Boolean=false,
    val backupStatus: String=""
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
    private val draftMutex=Mutex()
    private var draftRevision=0L
    private var backupTarget: EventLibrary?=null
    private var restoring=false
    private var pendingExport: List<ResultEntry> = emptyList()

    init {
        viewModelScope.launch {
            val boot=repository.initialize()
            mutable.update { previous ->
                boot.fold({ value -> previous.copy(library=value.library,history=value.history,
                    journalStatus=if(value.recovered) "" else RECOVERY_ERROR,
                    draft=value.draft,draftStatus=if(value.draftWarning) "No se pudo leer el borrador anterior." else if(value.draft!=null) "Borrador recuperado" else "") },
                    { previous.copy(startupFailed=true) })
            }
        }
    }

    fun navigate(page: StudioPage) { mutable.update { it.copy(page=page) } }
    fun consumeOpenRequest() { mutable.update { it.copy(openRequested=false) } }

    fun save(value: EventLibrary,openAfter: Boolean=false) {
        val current=mutable.value
        if(current.library==null || current.saveBusy || current.imageBusy || current.backupBusy || (openAfter && current.journalStatus.isNotEmpty())) return
        draftRevision++
        mutable.update { it.copy(saveBusy=true,saveStatus="",openRequested=false) }
        viewModelScope.launch {
            val ok=draftMutex.withLock { repository.save(value) }
            mutable.update {
                if(ok) it.copy(library=value,saveBusy=false,saveStatus="Configuración guardada",openRequested=openAfter,draft=null,draftStatus="")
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
        if(current.imageBusy || current.saveBusy || current.backupBusy || current.draft!=null) return false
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
        if(current.imageBusy || current.saveBusy || current.backupBusy || current.draft!=null) return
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

    /** Keep the most recent edit in memory immediately; serialize disk writes and explicit saves. */
    fun updateDraft(baseline: ShowSettings,draft: EditorDraft?) {
        val current=mutable.value
        if(current.saveBusy || current.backupBusy || current.library?.active!=baseline || current.draft==draft) return
        val revision=++draftRevision
        mutable.update { it.copy(draft=draft,draftStatus="Guardando borrador…") }
        viewModelScope.launch {
            draftMutex.withLock {
                if(revision!=draftRevision) return@withLock
                val ok=repository.writeDraft(baseline,draft)
                if(revision==draftRevision) mutable.update { previous ->
                    previous.copy(draftStatus=if(!ok) "No se pudo guardar el borrador." else if(draft!=null) "Borrador guardado" else "")
                }
            }
        }
    }

    fun prepareBackup(restore: Boolean): Boolean {
        val current=mutable.value
        val library=current.library ?: return false
        if(current.backupBusy || current.imageBusy || current.saveBusy || current.draft!=null) return false
        restoring=restore;backupTarget=library
        mutable.update { it.copy(backupBusy=true,backupStatus="") }
        return true
    }
    fun cancelBackup() {
        backupTarget=null
        mutable.update { it.copy(backupBusy=false,backupStatus="Operación cancelada") }
    }
    fun receiveBackup(uri: Uri?) {
        val library=backupTarget
        val restore=restoring
        backupTarget=null
        if(uri==null || library==null) { cancelBackup();return }
        viewModelScope.launch {
            if(restore) {
                val result=draftMutex.withLock { repository.importConfiguration(uri,library) }
                mutable.update { previous -> result.fold(
                    { previous.copy(library=it,backupBusy=false,backupStatus="Eventos importados: "+(it.events.size-library.events.size),draft=null,draftStatus="") },
                    { previous.copy(backupBusy=false,backupStatus="No se pudo importar. Comprueba el formato y el límite de 20 eventos.") }
                ) }
            } else {
                val ok=repository.exportConfiguration(uri,library)
                mutable.update { it.copy(backupBusy=false,backupStatus=if(ok) "Respaldo de configuración exportado" else "No se pudo exportar el respaldo") }
            }
        }
    }

    private companion object {
        const val RECOVERY_ERROR="No se pudo recuperar el registro. Revisa el almacenamiento y reinicia la aplicación."
    }
}
