package pe.ruletea.engine

import kotlin.math.*

data class ProjectedPoint(val x: Float,val y: Float)

/** Perspective camera over a cylindrical wheel: x/y are face coordinates, z is depth.
 * The face is z=0 and the rear of the wheel is z=-depth. Rotation is around local z.
 */
class WheelProjection(val tiltDegrees: Float,val distance: Float=5f) {
    init {
        require(tiltDegrees.isFinite() && tiltDegrees in 0f..30f)
        require(distance.isFinite() && distance>=4f)
    }
    private val radians=tiltDegrees*PI/180.0
    private val sine=sin(radians).toFloat()
    private val cosine=cos(radians).toFloat()

    fun project(x: Float,y: Float,z: Float=0f): ProjectedPoint {
        require(x.isFinite() && y.isFinite() && z.isFinite())
        val cameraY=y*cosine-z*sine
        val cameraZ=y*sine+z*cosine
        val denominator=distance-cameraZ
        require(denominator>0.01f)
        val scale=distance/denominator
        return ProjectedPoint(x*scale,cameraY*scale)
    }
    fun rim(angleDegrees: Float,radius: Float=0.97f,z: Float=0f): ProjectedPoint {
        require(radius>0f && radius<=1.3f && angleDegrees.isFinite())
        val theta=angleDegrees*PI/180.0
        return project(radius*cos(theta).toFloat(),radius*sin(theta).toFloat(),z)
    }
    fun sideVisible(midAngleDegrees: Float,radius: Float=0.97f): Boolean {
        val theta=midAngleDegrees*PI/180.0
        return distance*sine*sin(theta).toFloat()>radius
    }
}
