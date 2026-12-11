package pe.ruletea.app

import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import pe.ruletea.engine.*
import java.util.UUID

/** Retained by StudioViewModel. No Activity, frame clock, renderer, sound or remote transport is retained. */
internal class StageRoundSession(
    private val scope: CoroutineScope,
    private val begin: suspend (ResultEntry,FreeParticipant?)->Boolean,
    private val finish: suspend (String)->Boolean,
    private val elapsed: ()->Long={SystemClock.elapsedRealtime()},
    private val wall: ()->Long={System.currentTimeMillis()},
    private val prepare: PrepareRound=PrepareRound(),
    private val newId: ()->String={UUID.randomUUID().toString()}
) {
    val planState=mutableStateOf<DrawPlan?>(null)
    val idState=mutableStateOf<String?>(null)
    val angleState=mutableFloatStateOf(0f)
    val progressState=mutableFloatStateOf(0f)
    val runningState=mutableStateOf(false)
    val confirmingState=mutableStateOf(false)
    val countdownState=mutableIntStateOf(0)
    val phaseState=mutableStateOf(ShowPhase.COMPLETE)
    val selectedState=mutableStateOf<Int?>(null)
    val errorState=mutableStateOf<String?>(null)
    private data class Active(val id: String,val selected: Int,val initial: Float,val target: Float,
        val timeline: PresentationTimeline,val reducedMotion: Boolean,var start: Long?=null,
        var finishRequested: Boolean=false,var revealed: Boolean=false)
    private var active: Active?=null
    private val cues=mutableSetOf<ShowPhase>()

    fun open(plan: DrawPlan) {
        check(!runningState.value)
        active=null;planState.value=plan;idState.value=null
        selectedState.value=null;angleState.floatValue=0f;progressState.floatValue=0f
        countdownState.intValue=0;phaseState.value=ShowPhase.COMPLETE
        confirmingState.value=false;errorState.value=null;cues.clear()
    }

    fun start(eventId: String,latest: DrawPlan?,person: FreeParticipant?,reducedMotion: Boolean): Boolean {
        val plan=planState.value ?: return false
        if(runningState.value || errorState.value!=null || plan!=latest) return false
        val id=newId()
        val prepared=prepare.execute(plan.wheel,eventId,id,wall().coerceAtLeast(0))
        val selected=prepared.selectedIndex
        val record=prepared.record.copy(label=plan.options[selected].recordLabel)
        val initial=angleState.floatValue
        val round=Active(id,selected,initial,WheelEngine.targetAngle(initial,plan.wheel.segments.size,selected),
            PresentationTimeline(ShowTiming.of(plan.wheel.durationSeconds)),reducedMotion)
        active=round
        idState.value=id;selectedState.value=null;countdownState.intValue=0;progressState.floatValue=0f
        phaseState.value=ShowPhase.INTRO;confirmingState.value=true;runningState.value=true;cues.clear()
        scope.launch {
            val saved=try { begin(record,if(plan.automatic) null else person) }
                catch(e: CancellationException) { throw e } catch(_: Exception) { false }
            if(active!==round) return@launch
            confirmingState.value=false
            if(!saved) fail("No se pudo guardar la ronda. Vuelve al administrador.")
            else round.start=elapsed()
        }
        return true
    }

    /** Reattaching a UI only advances the existing round. It never calls selection again. */
    fun advance() {
        val round=active ?: return
        if(!runningState.value) return
        val start=round.start ?: return
        val frame=round.timeline.frame((elapsed()-start).coerceAtLeast(0))
        val inSpin=frame.phase in ShowPhase.LAUNCH..ShowPhase.BRAKE
        if(round.revealed || frame.phase.ordinal<ShowPhase.REVEAL.ordinal) {
            phaseState.value=frame.phase;countdownState.intValue=frame.introSecondsLeft
            progressState.floatValue=frame.phaseProgress
        }
        if(inSpin && !round.reducedMotion) {
            val timing=round.timeline.timing
            val fraction=CinematicMotion.distance(frame.spinProgress,timing.launch.toFloat()/timing.spin,timing.cruise.toFloat()/timing.spin)
            angleState.floatValue=round.initial+(round.target-round.initial)*fraction
        }
        if(frame.phase.ordinal>=ShowPhase.REVEAL.ordinal && !round.revealed) {
            if(round.finishRequested) return
            round.finishRequested=true;confirmingState.value=true
            scope.launch {
                val saved=try { finish(round.id) } catch(e: CancellationException) { throw e } catch(_: Exception) { false }
                if(active!==round) return@launch
                confirmingState.value=false
                if(!saved) {
                    angleState.floatValue=round.initial%360f
                    fail("No se pudo confirmar el cierre de la ronda. Vuelve al administrador.")
                } else {
                    // Reveal only after durable commit and preserve the complete result interval.
                    angleState.floatValue=round.target%360f;selectedState.value=round.selected;round.revealed=true
                    round.start=elapsed()-round.timeline.timing.intro-round.timeline.timing.spin
                    phaseState.value=ShowPhase.REVEAL;countdownState.intValue=0;progressState.floatValue=0f
                }
            }
            return
        }
        if(frame.phase==ShowPhase.COMPLETE) {
            active=null;runningState.value=false
        }
    }

    fun takeCue(phase: ShowPhase): Boolean =
        runningState.value && !confirmingState.value && active?.start!=null && cues.add(phase)

    private fun fail(message: String) {
        active=null;errorState.value=message;selectedState.value=null;phaseState.value=ShowPhase.COMPLETE
        confirmingState.value=false;countdownState.intValue=0;runningState.value=false
    }
}
