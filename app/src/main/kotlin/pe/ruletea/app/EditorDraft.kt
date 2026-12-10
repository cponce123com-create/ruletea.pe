package pe.ruletea.app

/** An editable title may be blank; the underlying settings always satisfy domain invariants.
 * The baseline guards against applying a stale draft to a changed/deleted event.
 */
internal data class EditorDraft(val baseline: ShowSettings,val title: String,val value: ShowSettings) {
    init {
        require(title.length<=80 && baseline.id==value.id)
    }
    fun isFor(settings: ShowSettings)=baseline==settings
    val dirty get()=title!=baseline.wheel.title || value!=baseline
}
