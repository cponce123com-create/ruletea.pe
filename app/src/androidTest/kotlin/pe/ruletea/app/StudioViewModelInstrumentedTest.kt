package pe.ruletea.app

import android.app.Application
import android.net.Uri
import pe.ruletea.engine.*
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudioViewModelInstrumentedTest {
    private val application=ApplicationProvider.getApplicationContext<Application>()
    private class FakeData(application: Application): StudioDataSource {
        val event=ShowStore.newEvent("Inicial")
        val library=EventLibrary(listOf(event),event.id)
        override val pins=PinStore(application,"vm-test","pe.ruletea.test.vm")
        var nextSave=CompletableDeferred<Boolean>()
        override val storageFailure=kotlinx.coroutines.flow.MutableStateFlow(false)
        override suspend fun initialize()=Result.success(StudioBoot(library,emptyList(),true))
        override suspend fun save(library: EventLibrary)=nextSave.await()
        override suspend fun begin(record: ResultEntry)=true
        override suspend fun finish(id: String)=JournalUpdate(false,emptyList())
        override suspend fun recover()=JournalUpdate(true,emptyList())
        override suspend fun importImage(uri: Uri,target: ImageTarget,library: EventLibrary): Result<EventLibrary> = error("unused")
        override suspend fun cleanup(library: EventLibrary): Result<ImageAssets.Cleanup> = error("unused")
        override suspend fun export(uri: Uri,data: List<ResultEntry>)=false
        override suspend fun writeDraft(baseline: ShowSettings,draft: EditorDraft?)=true
        override suspend fun exportConfiguration(uri: Uri,library: EventLibrary)=false
        override suspend fun importConfiguration(uri: Uri,library: EventLibrary): Result<EventLibrary> = error("unused")
        override suspend fun operations(eventId: String)=Result.success(EventOperations(eventId))
        override suspend fun eventCommand(eventId: String,command: EventCommand): Result<OperationResult> = error("unused")
        override suspend fun eventPhoto(eventId: String,giftId: String?,uri: Uri): Result<OperationResult> = error("unused")
        override suspend fun eventReport(uri: Uri,eventId: String)=false
        override suspend fun exportSecureEvent(uri: Uri,library: EventLibrary,password: CharArray)=false
        override suspend fun restoreSecureEvent(uri: Uri,library: EventLibrary,password: CharArray,approval: RestoreHistoryReview?): Result<RestoredEvent> = error("unused")
    }
    private fun main(action: ()->Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(action)
    @Test fun stageOpensOnlyAfterDurableSaveAndFailedSaveKeepsPreviousLibrary() = runBlocking {
        val data=FakeData(application)
        lateinit var vm: StudioViewModel
        main { vm=StudioViewModel(application,data);vm.adminUnlocked=true }
        withTimeout(5000) { vm.state.first { it.library!=null } }
        val changed=data.event.copy(wheel=data.event.wheel.copy(title="Editado"))
        val next=EventLibrary(listOf(changed),changed.id)
        main { vm.save(next,openAfter=true) }
        val saving=withTimeout(5000) { vm.state.first { it.saveBusy } }
        assertFalse(saving.openRequested)
        assertEquals(data.library,saving.library)
        data.nextSave.complete(false)
        val failed=withTimeout(5000) { vm.state.first { !it.saveBusy && it.saveStatus.startsWith("No se pudo") } }
        assertFalse(failed.openRequested)
        assertEquals(data.library,failed.library)
        main { data.nextSave=CompletableDeferred();vm.save(next,openAfter=true) }
        data.nextSave.complete(true)
        val ready=withTimeout(5000) { vm.state.first { it.openRequested } }
        assertEquals(next,ready.library)
        assertFalse(ready.saveBusy)
        main { vm.consumeOpenRequest() }
        assertFalse(vm.state.value.openRequested)
    }
    @Test fun lockRejectsNewSaveAndSharedFailureRevokesAuthorization() = runBlocking {
        val data=FakeData(application)
        lateinit var vm: StudioViewModel
        main { vm=StudioViewModel(application,data) }
        withTimeout(5000) { vm.state.first { it.library!=null } }
        main {
            vm.save(data.library,openAfter=true)
            assertFalse(vm.state.value.saveBusy)
            assertFalse(vm.openStage())
            vm.adminUnlocked=true
            assertTrue(vm.openStage())
        }
        data.storageFailure.value=true
        withTimeout(5000) { vm.state.first { it.storageFailed } }
        main {
            assertFalse(vm.adminUnlocked)
            assertFalse(vm.stageOpen)
            assertFalse(vm.openStage())
            vm.save(data.library)
            assertFalse(vm.state.value.saveBusy)
        }
    }
}
