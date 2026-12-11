package pe.ruletea.app

import android.content.Context
import java.util.concurrent.atomic.AtomicReference

/** One set of adapters, transaction lock and failure latch per preference namespace.
 * Production has one namespace and one owner; named stores allow isolated instrumentation.
 */
internal class StudioStorage(context: Context,preferenceName: String,
    val pinPreferenceName: String,val pinAlias: String,val gate: StorageWriteGate) {
    private val app=context.applicationContext
    private val preferences by lazy { app.getSharedPreferences(preferenceName,Context.MODE_PRIVATE) }
    val store by lazy { ShowStore(preferences,gate) }
    val operations by lazy { EventOperationsStore(preferences,EventOperationsVault(pinAlias+".ops"),gate) }
    val pins by lazy { PinStore(app,pinPreferenceName,pinAlias) }
    val assets by lazy { ImageAssets(app) }
    val backup by lazy { EventBackup(store,operations,assets) }
    val documents by lazy { NewDocumentExport(app) }
    val lock=Any()
    val owner=AtomicReference<Any?>(null)
}

internal object StudioStorageRegistry {
    private val stores=mutableMapOf<Pair<String,String>,StudioStorage>()
    @Synchronized fun get(context: Context,preferenceName: String,pinPreferenceName: String,pinAlias: String,
        gate: StorageWriteGate?=null): StudioStorage {
        val key=context.packageName to preferenceName
        val shared=stores.getOrPut(key) {
            StudioStorage(context,preferenceName,pinPreferenceName,pinAlias,gate ?: StorageWriteGate())
        }
        require(shared.pinPreferenceName==pinPreferenceName && shared.pinAlias==pinAlias)
        require(gate==null || shared.gate===gate)
        return shared
    }
}
