package pe.ruletea.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class StorageUnconfirmed: IllegalStateException("STORAGE_UNCONFIRMED")
internal class StudioSessionOccupied: IllegalStateException("STUDIO_SESSION_OCCUPIED")

/** A failed disk commit can already have changed the SharedPreferences memory snapshot.
 * Never read, export, clean up or mutate that snapshot again in this process.
 * Validation errors before commit do not poison otherwise healthy storage.
 */
internal class StorageWriteGate(
    private val commitAction: (SharedPreferences.Editor)->Boolean={ it.commit() }
) {
    private val blocked=MutableStateFlow(false)
    val failure=blocked.asStateFlow()
    val unconfirmed get()=blocked.value
    fun checkHealthy() { if(unconfirmed) throw StorageUnconfirmed() }
    fun block() { blocked.value=true }
    @Synchronized fun commit(editor: SharedPreferences.Editor): Boolean {
        checkHealthy()
        return try {
            commitAction(editor).also { if(!it) block() }
        } catch(e: Exception) {
            block()
            throw e
        }
    }
}
