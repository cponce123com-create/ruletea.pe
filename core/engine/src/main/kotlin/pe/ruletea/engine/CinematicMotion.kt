package pe.ruletea.engine

/** Presentation only: no randomness, winner selection or persistence. */
data class CinematicCue(val zoom: Float=1f,val light: Float=0f,val sweep: Float=0f,val reveal: Float=1f,val celebration: Float=-1f)

object CinematicMotion {
    private fun smooth(p: Float): Float { val x=p.coerceIn(0f,1f);return x*x*(3f-2f*x) }
    // Integral of smoothstep velocity; acceleration also reaches zero at phase boundaries.
    private fun ramp(x: Float)=x*x*x*(1f-.5f*x)

    fun distance(progress: Float,launch: Float,cruise: Float): Float {
        require(launch>0f && cruise>0f && launch+cruise<1f)
        val t=progress.coerceIn(0f,1f)
        val brake=1f-launch-cruise
        val area=launch*.5f+cruise+brake*.5f
        val distance=when {
            t<launch -> launch*ramp(t/launch)
            t<launch+cruise -> launch*.5f+t-launch
            else -> area-brake*ramp((1f-t)/brake)
        }
        return (distance/area).coerceIn(0f,1f)
    }

    /** Reduce background music during the reveal without changing the user's master volume. */
    fun musicGain(phase: ShowPhase): Float=when(phase) {
        ShowPhase.INTRO -> .65f
        ShowPhase.LAUNCH,ShowPhase.CRUISE -> 1f
        ShowPhase.BRAKE -> .75f
        ShowPhase.REVEAL -> .30f
        ShowPhase.CELEBRATION -> .65f
        ShowPhase.COMPLETE -> 0f
    }

    fun tickPitch(phase: ShowPhase,progress: Float): Float {
        val p=smooth(progress)
        return when(phase) {
            ShowPhase.LAUNCH -> .85f+.25f*p
            ShowPhase.CRUISE -> 1.10f
            ShowPhase.BRAKE -> 1.10f-.30f*p
            else -> 1f
        }
    }

    /** Continuous camera and light cues; no flashing or motion in accessibility mode. */
    fun cue(phase: ShowPhase,progress: Float,enabled: Boolean,reducedMotion: Boolean,cinematicCamera: Boolean): CinematicCue {
        if(!enabled || reducedMotion) return CinematicCue()
        val p=smooth(progress)
        val zoom=when(phase) {
            ShowPhase.INTRO -> 1f+.035f*p
            ShowPhase.LAUNCH -> 1.035f+.025f*p
            ShowPhase.CRUISE -> 1.06f-.025f*p
            ShowPhase.BRAKE -> 1.035f+.045f*p
            ShowPhase.REVEAL -> 1.08f-.025f*p
            ShowPhase.CELEBRATION -> 1.055f-.055f*p
            ShowPhase.COMPLETE -> 1f
        }
        val light=when(phase) {
            ShowPhase.INTRO -> .30f*p
            ShowPhase.LAUNCH -> .30f+.18f*p
            ShowPhase.CRUISE -> .48f-.10f*p
            ShowPhase.BRAKE -> .38f+.32f*p
            ShowPhase.REVEAL -> .70f+.20f*p
            ShowPhase.CELEBRATION -> .90f*(1f-p)
            ShowPhase.COMPLETE -> 0f
        }
        val index=phase.ordinal.coerceAtMost(ShowPhase.CELEBRATION.ordinal)
        val sweep=if(phase==ShowPhase.COMPLETE) 1f else (index+p)/6f
        return CinematicCue(if(cinematicCamera) zoom.coerceIn(1f,1.08f) else 1f,light.coerceIn(0f,1f),sweep.coerceIn(0f,1f),
            if(phase==ShowPhase.REVEAL) p else 1f,if(phase==ShowPhase.CELEBRATION) progress.coerceIn(0f,1f) else -1f)
    }
}
