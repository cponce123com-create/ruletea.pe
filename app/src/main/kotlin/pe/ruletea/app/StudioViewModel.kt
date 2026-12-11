package pe.ruletea.app

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import pe.ruletea.engine.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class StudioState(
    val library: EventLibrary?=null,
    val startupFailed: Boolean=false,
    val sessionOccupied: Boolean=false,
    val storageFailed: Boolean=false,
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
    val backupStatus: String="",
    val backupReview: RestoreHistoryReview?=null,
    val operations: EventOperations?=null,
    val operationsBusy: Boolean=false,
    val operationsStatus: String="",
    val operationRevision: Long=0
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
    // In-memory only: survive Activity recreation, never process death or normal background lock.
    var adminUnlocked by mutableStateOf(false)
    val pickerGate=PickerReturnGate()
    var stageOpen by mutableStateOf(false)
        private set
    val stageSession=StageRoundSession(viewModelScope,::beginRoundFor,::finishRound)

    fun openStage(): Boolean {
        val current=mutable.value
        val settings=current.library?.active ?: return false
        val plan=current.operations?.drawPlan(settings.wheel) ?: return false
        if(!adminUnlocked || stageOpen || current.storageFailed || current.journalStatus.isNotEmpty() ||
            current.saveBusy || current.imageBusy || current.backupBusy || current.operationsBusy || current.draft!=null) return false
        stageSession.open(plan);stageOpen=true
        return true
    }
    fun closeStage() {
        if(stageSession.runningState.value) return
        adminUnlocked=false;stageOpen=false;recoverJournal()
    }
    private var imageTarget: ImageTarget?=null
    private val draftMutex=Mutex()
    private var draftRevision=0L
    private var backupTarget: EventLibrary?=null
    private var restoring=false
    private data class SecureTarget(val library: EventLibrary,val restore: Boolean,val password: CharArray,val archive: Boolean=false)
    private var secureTarget: SecureTarget?=null
    private data class PendingRestore(val target: SecureTarget,val uri: Uri,val review: RestoreHistoryReview)
    private var pendingRestore: PendingRestore?=null
    private var photoTarget: Pair<String,String?>?=null
    private var reportTarget: String?=null
    private var pendingExport: List<ResultEntry> = emptyList()

    init {
        repository.storageFailure?.let { failures ->
            viewModelScope.launch {
                failures.collect { failed ->
                    if(failed) {
                        adminUnlocked=false;pickerGate.cancel();stageOpen=false
                        cancelRestoreReview()
                        mutable.update { it.copy(storageFailed=true,openRequested=false,journalStatus=RECOVERY_ERROR) }
                    }
                }
            }
        }
        viewModelScope.launch {
            val boot=repository.initialize()
            mutable.update { previous ->
                boot.fold({ value -> previous.copy(library=value.library,history=value.history,
                    journalStatus=if(value.recovered) "" else RECOVERY_ERROR,
                    draft=value.draft,operations=value.operations,draftStatus=if(value.draftWarning) "No se pudo leer el borrador anterior." else if(value.draft!=null) "Borrador recuperado" else "") },
                    { error -> previous.copy(startupFailed=true,sessionOccupied=error is StudioSessionOccupied) })
            }
        }
    }

    fun navigate(page: StudioPage) { mutable.update { it.copy(page=page) } }
    fun consumeOpenRequest() { mutable.update { it.copy(openRequested=false) } }

    fun save(value: EventLibrary,openAfter: Boolean=false) {
        val current=mutable.value
        if(!adminUnlocked || stageOpen || current.storageFailed || current.library==null || current.saveBusy || current.imageBusy || current.backupBusy || current.backupReview!=null || current.operationsBusy || (openAfter && current.journalStatus.isNotEmpty())) return
        if(openAfter && current.operations?.closed==true) {
            mutable.update { it.copy(saveStatus="El evento está cerrado; no se pueden iniciar rondas.") };return
        }
        draftRevision++
        mutable.update { it.copy(saveBusy=true,saveStatus="",openRequested=false) }
        viewModelScope.launch {
            val ops=repository.operations(value.activeId).getOrNull()
            val ok=ops!=null && (!openAfter || !ops.closed) && draftMutex.withLock { repository.save(value) }
            mutable.update {
                if(ok) it.copy(library=value,operations=ops,saveBusy=false,saveStatus="Configuración guardada",openRequested=openAfter,draft=null,draftStatus="")
                else it.copy(saveBusy=false,saveStatus="No se pudo guardar. Revisa el almacenamiento y vuelve a intentar.")
            }
        }
    }

    suspend fun beginRound(entry: ResultEntry): Boolean = beginRoundFor(entry,null)
    suspend fun beginRoundFor(entry: ResultEntry,person: FreeParticipant?): Boolean {
        val current=mutable.value
        val plan=stageSession.planState.value ?: return false
        if(!adminUnlocked || !stageOpen || current.storageFailed || current.library?.activeId!=entry.eventId ||
            current.operationsBusy || current.saveBusy || current.backupBusy || current.imageBusy || current.draft!=null) return false
        val ok=repository.beginPlanned(entry,person,plan)
        if(!ok) mutable.update { it.copy(journalStatus="No se pudo guardar el inicio de la ronda.") }
        return ok
    }
    suspend fun finishRound(id: String): Boolean {
        val result=repository.finish(id)
        mutable.update { previous -> previous.copy(
            history=if(result.ok) result.history else previous.history,
            operations=result.operations ?: previous.operations,
            journalStatus=if(result.ok) "" else "El cierre del registro no pudo confirmarse."
        ) }
        return result.ok
    }
    fun recoverJournal() {
        if(stageOpen || stageSession.runningState.value || mutable.value.storageFailed) return
        mutable.update { it.copy(journalStatus="Comprobando el registro local…",openRequested=false) }
        viewModelScope.launch {
            val result=repository.recover()
            mutable.update { previous -> previous.copy(
                history=if(result.ok) result.history else previous.history,
                operations=result.operations ?: previous.operations,
                journalStatus=if(result.ok) "" else RECOVERY_ERROR
            ) }
        }
    }

    fun prepareImage(index: Int): Boolean {
        val current=mutable.value
        val event=current.library?.active ?: return false
        val slot=event.wheel.segments.getOrNull(index) ?: return false
        if(!adminUnlocked || stageOpen || current.storageFailed || current.imageBusy || current.saveBusy || current.backupBusy || current.operationsBusy || current.draft!=null || current.operations?.closed!=false) return false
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
        if(!adminUnlocked || uri==null || target==null || library==null) { cancelImage();return }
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
        if(!adminUnlocked || stageOpen || current.storageFailed || current.imageBusy || current.saveBusy || current.backupBusy || current.operationsBusy || current.draft!=null) return
        mutable.update { it.copy(imageBusy=true,imageStatus="") }
        viewModelScope.launch {
            val result=repository.cleanup(library)
            mutable.update { previous -> previous.copy(imageBusy=false,imageStatus=result.fold(
                { "Imágenes eliminadas: "+it.deleted+" · "+it.bytes/1024+" KB liberados"+(if(it.failed>0) " · "+it.failed+" sin eliminar" else "") },
                { "No se pudo liberar espacio" }
            )) }
        }
    }

    fun prepareExport(data: List<ResultEntry>): Boolean {
        if(!adminUnlocked || stageOpen || mutable.value.storageFailed) return false
        pendingExport=data.toList()
        mutable.update { it.copy(exportStatus="") }
        return true
    }
    fun receiveExport(uri: Uri?) {
        val data=pendingExport
        pendingExport=emptyList()
        if(!adminUnlocked || uri==null || data.isEmpty()) {
            mutable.update { it.copy(exportStatus="Exportación cancelada") }
            return
        }
        viewModelScope.launch {
            val ok=repository.export(uri,data)
            mutable.update { it.copy(exportStatus=if(ok) "Historial exportado" else "No se pudo exportar. Elige un documento nuevo y comprueba el espacio disponible.") }
        }
    }

    /** Keep the most recent edit in memory immediately; serialize disk writes and explicit saves. */
    fun updateDraft(baseline: ShowSettings,draft: EditorDraft?) {
        val current=mutable.value
        if(!adminUnlocked || stageOpen || current.storageFailed || current.saveBusy || current.backupBusy || current.imageBusy || current.operationsBusy || current.library?.active!=baseline || current.draft==draft || (draft!=null && current.operations?.closed==true)) return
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
        if(!adminUnlocked || stageOpen || current.storageFailed || current.backupBusy || current.imageBusy || current.saveBusy || current.operationsBusy || current.draft!=null) return false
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
        if(!adminUnlocked || uri==null || library==null) { cancelBackup();return }
        viewModelScope.launch {
            if(restore) {
                val result=draftMutex.withLock { repository.importConfiguration(uri,library) }
                mutable.update { previous -> result.fold(
                    { previous.copy(library=it,backupBusy=false,backupStatus="Eventos importados: "+(it.events.size-library.events.size),draft=null,draftStatus="") },
                    { previous.copy(backupBusy=false,backupStatus="No se pudo importar. Comprueba el formato y el límite de 20 eventos.") }
                ) }
            } else {
                val ok=repository.exportConfiguration(uri,library)
                mutable.update { it.copy(backupBusy=false,backupStatus=if(ok) "Respaldo de configuración exportado" else "No se pudo exportar el respaldo. Elige un archivo nuevo y comprueba el espacio disponible.") }
            }
        }
    }

    private fun operationsReady(current: StudioState): Boolean =
        adminUnlocked && !current.storageFailed && !stageSession.runningState.value &&
            current.library!=null && current.operations?.eventId==current.library.activeId &&
            !current.operationsBusy && !current.saveBusy && !current.imageBusy && !current.backupBusy && current.backupReview==null && current.draft==null

    fun eventCommand(command: EventCommand) {
        val current=mutable.value
        if(!operationsReady(current) || current.operations?.closed!=false || (stageOpen && command !is EventCommand.AssignWinner)) {
            if(command is EventCommand.RegisterBatch && !current.operationsBusy) mutable.update { it.copy(operationsStatus="No se inició el registro. Revisa el evento y los cambios pendientes.",operationRevision=it.operationRevision+1) }
            return
        }
        val id=checkNotNull(current.operations).eventId
        mutable.update { it.copy(operationsBusy=true,operationsStatus="") }
        viewModelScope.launch {
            val result=draftMutex.withLock { repository.eventCommand(id,command) }
            if(command is EventCommand.Close && result.getOrNull() is OperationResult.Saved) {
                val journal=repository.recover()
                mutable.update { it.copy(history=if(journal.ok) journal.history else it.history,journalStatus=if(journal.ok) "" else RECOVERY_ERROR) }
            }
            finishOperation(result)
        }
    }
    private fun finishOperation(result: Result<OperationResult>) {
        mutable.update { state ->
            when(val value=result.getOrNull()) {
                is OperationResult.Saved -> state.copy(operations=value.value,operationsBusy=false,operationsStatus="Cambios guardados",operationRevision=state.operationRevision+1)
                is OperationResult.Rejected -> state.copy(operationsBusy=false,operationRevision=state.operationRevision+1,operationsStatus=when(value.error) {
                    OperationError.CLOSED -> "El evento está cerrado. Consulta sus registros o crea otro evento."
                    OperationError.LIMIT -> "Se alcanzó el límite de registros. Revisa la capacidad antes de agregar más."
                    OperationError.DUPLICATE -> "El registro o la etiqueta ya existe. Revisa los datos antes de guardar."
                    OperationError.MISSING -> "El registro ya no está disponible. Vuelve a la lista y selecciona uno válido."
                    OperationError.INVALID -> "No se aceptaron los datos. Revisa nombres, cantidades y el premio activo."
                    OperationError.STOCK -> "No hay unidades suficientes o el nuevo total es inferior a los compromisos. Ajusta la cantidad del obsequio."
                    OperationError.ROUND -> "La ronda no está confirmada o no corresponde al obsequio. Revisa el resultado antes de continuar."
                })
                null -> state.copy(operationsBusy=false,operationRevision=state.operationRevision+1,operationsStatus="No se pudo confirmar la operación. Revisa el almacenamiento y los registros antes de volver a intentar.")
            }
        }
    }
    fun prepareEventPhoto(giftId: String?): Boolean {
        val current=mutable.value
        if(stageOpen || !operationsReady(current) || current.operations?.closed!=false) return false
        photoTarget=checkNotNull(current.operations).eventId to giftId
        mutable.update { it.copy(operationsBusy=true,operationsStatus="") }
        return true
    }
    fun receiveEventPhoto(uri: Uri?) {
        val target=photoTarget;photoTarget=null
        if(!adminUnlocked || uri==null || target==null) {
            mutable.update { it.copy(operationsBusy=false,operationsStatus="Selección cancelada") };return
        }
        viewModelScope.launch { finishOperation(draftMutex.withLock { repository.eventPhoto(target.first,target.second,uri) }) }
    }
    fun prepareEventReport(): Boolean {
        val current=mutable.value
        if(stageOpen || !operationsReady(current)) return false
        reportTarget=checkNotNull(current.operations).eventId
        mutable.update { it.copy(operationsBusy=true,operationsStatus="") }
        return true
    }
    fun receiveEventReport(uri: Uri?) {
        val target=reportTarget;reportTarget=null
        if(!adminUnlocked || uri==null || target==null) {
            mutable.update { it.copy(operationsBusy=false,operationsStatus="Exportación cancelada") };return
        }
        viewModelScope.launch {
            val ok=repository.eventReport(uri,target)
            mutable.update { it.copy(operationsBusy=false,operationsStatus=if(ok) "Reporte exportado" else "No se pudo exportar") }
        }
    }

    fun prepareSecureBackup(restore: Boolean,password: CharArray): Boolean {
        val current=mutable.value
        val library=current.library
        if(library==null || stageOpen || !operationsReady(current) || current.journalStatus.isNotEmpty() ||
            !BackupEnvelope.validPassword(password)) {
            password.fill(0.toChar());return false
        }
        secureTarget?.password?.fill(0.toChar())
        secureTarget=SecureTarget(library,restore,password)
        mutable.update { it.copy(backupBusy=true,backupStatus="") }
        return true
    }
    fun prepareArchive(password: CharArray): Boolean {
        if(mutable.value.operations?.closed!=true || !prepareSecureBackup(false,password)) { password.fill(0.toChar());return false }
        secureTarget=checkNotNull(secureTarget).copy(archive=true)
        return true
    }
    fun receiveSecureBackup(uri: Uri?) {
        val target=secureTarget ?: return
        secureTarget=null
        if(!adminUnlocked || uri==null) {
            target.password.fill(0.toChar())
            mutable.update { it.copy(backupBusy=false,backupStatus="Operación cancelada") }
            return
        }
        executeSecureBackup(target,uri,null)
    }

    fun cancelRestoreReview() {
        val pending=pendingRestore ?: return
        pendingRestore=null
        pending.target.password.fill(0.toChar())
        mutable.update { it.copy(backupBusy=false,backupReview=null,backupStatus="Restauración cancelada. No se modificó el historial.") }
    }

    fun confirmRestoreReview() {
        if(!adminUnlocked || mutable.value.storageFailed) { cancelRestoreReview();return }
        val pending=pendingRestore ?: return
        pendingRestore=null
        mutable.update { it.copy(backupBusy=true,backupReview=null,backupStatus="") }
        executeSecureBackup(pending.target,pending.uri,pending.review)
    }

    private fun executeSecureBackup(target: SecureTarget,uri: Uri,approval: RestoreHistoryReview?) {
        val job=viewModelScope.launch {
            var retained=false
            try {
                if(target.archive) {
                    val result=draftMutex.withLock { repository.archiveSecureEvent(uri,target.library,target.password) }
                    mutable.update { previous -> result.fold({ archived -> previous.copy(library=archived.library,history=archived.history,operations=archived.operations,
                        backupBusy=false,backupStatus="Evento archivado: "+archived.archivedTitle+". Respaldo cifrado verificado. Conserva el archivo y su contraseña.",page=StudioPage.HOME,draft=null,draftStatus="") },{ error -> previous.copy(backupBusy=false,
                        backupStatus=if(error is BackupWriteUnconfirmed || error is StorageUnconfirmed) "No se confirmó el retiro local. Conserva el respaldo y reinicia la aplicación; no borres datos." else "No se pudo verificar y archivar. El evento local no se retiró. Comprueba el archivo y el espacio.") }) }
                } else if(target.restore) {
                    val result=draftMutex.withLock { repository.restoreSecureEvent(uri,target.library,target.password,approval) }
                    val review=(result.exceptionOrNull() as? BackupReviewRequired)?.review
                    if(review!=null) {
                        if(!adminUnlocked || mutable.value.storageFailed) {
                            mutable.update { it.copy(backupBusy=false,backupReview=null,backupStatus="Restauración cancelada al bloquear el acceso. Vuelve a seleccionar el respaldo.") }
                            return@launch
                        }
                        pendingRestore=PendingRestore(target,uri,review)
                        retained=true
                        mutable.update { it.copy(backupBusy=false,backupReview=review,backupStatus="Revisa las rondas antes de restaurar.") }
                        return@launch
                    }
                    mutable.update { previous ->
                        result.fold({ restored -> previous.copy(library=restored.library,history=restored.history,
                            operations=restored.operations,backupBusy=false,backupReview=null,
                            backupStatus=if(restored.discardedCount==0) "Evento restaurado con sus registros y fotos"
                                else "Evento restaurado. Se conservaron las 100 rondas más recientes; "+restored.discardedCount+" salieron del historial general.",
                            draft=null,draftStatus="",page=StudioPage.HOME) }, { error ->
                            previous.copy(library=if(error is BackupWriteUnconfirmed) null else previous.library,
                                startupFailed=error is BackupWriteUnconfirmed,backupBusy=false,backupReview=null,backupStatus=when(error) {
                                is BackupConflict -> "No se importó: evento duplicado, límite de eventos o respaldo cambiado. Revisa el archivo."
                                is BackupWriteUnconfirmed -> "No se confirmó la escritura. Reinicia la aplicación antes de continuar."
                                else -> "No se pudo restaurar. Revisa la contraseña, archivo y espacio disponible."
                            },journalStatus=if(error is BackupWriteUnconfirmed) RECOVERY_ERROR else previous.journalStatus)
                        })
                    }
                } else {
                    val ok=draftMutex.withLock { repository.exportSecureEvent(uri,target.library,target.password) }
                    mutable.update { it.copy(backupBusy=false,backupStatus=if(ok) "Respaldo cifrado exportado" else "No se pudo exportar. Elige un archivo nuevo y comprueba las fotos y el espacio disponible.") }
                }
            } finally { if(!retained) target.password.fill(0.toChar()) }
        }
        job.invokeOnCompletion { cause -> if(cause!=null) target.password.fill(0.toChar()) }
    }
    override fun onCleared() {
        secureTarget?.password?.fill(0.toChar())
        pendingRestore?.target?.password?.fill(0.toChar())
        secureTarget=null;pendingRestore=null
        adminUnlocked=false;pickerGate.cancel()
        repository.releaseSession()
        super.onCleared()
    }

    private companion object {
        const val RECOVERY_ERROR="No se pudo recuperar el registro. Revisa el almacenamiento y reinicia la aplicación."
    }
}
