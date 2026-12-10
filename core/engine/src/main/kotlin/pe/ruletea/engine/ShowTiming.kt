package pe.ruletea.engine

/** All six phases add up to exactly the configured duration. */
data class ShowTiming(val intro: Long, val launch: Long, val cruise: Long, val brake: Long, val reveal: Long, val celebration: Long) {
    val spin: Long get() = launch + cruise + brake
    val total: Long get() = intro + spin + reveal + celebration
    companion object {
        fun of(seconds: Int): ShowTiming {
            require(seconds in 10..90)
            val total = seconds * 1000L
            val boundaries = listOf(0,15,18,26,36,40,45).map { total * it / 45 }
            val phases = boundaries.zipWithNext { a,b -> b-a }
            return ShowTiming(phases[0],phases[1],phases[2],phases[3],phases[4],phases[5])
        }
    }
}

/** Integrated trapezoidal velocity profile. Continuous velocity, zero at both ends. */
object SpinMotion {
    fun distance(progress: Float, launch: Float, cruise: Float): Float {
        require(launch > 0f && cruise > 0f && launch + cruise < 1f)
        val t = progress.coerceIn(0f,1f)
        val brake = 1f-launch-cruise
        val area = launch/2f + cruise + brake/2f
        val d = when {
            t < launch -> t*t/(2f*launch)
            t < launch+cruise -> launch/2f+t-launch
            else -> {
                val remaining = 1f-t
                area-remaining*remaining/(2f*brake)
            }
        }
        return (d/area).coerceIn(0f,1f)
    }
}
