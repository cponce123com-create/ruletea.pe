package pe.ruletea.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Original synthetic sounds, generated offline. */
object PresentationAudio {
    const val SAMPLE_RATE=22050
    fun click(): ByteArray=wave(42) { t ->
        exp(-t*118.0)*(sin(2*PI*980*t)*0.28+sin(2*PI*1870*t)*0.18+sin(2*PI*3170*t)*0.10)+exp(-t*180.0)*sin(2*PI*290*t)*0.24
    }
    fun chime(): ByteArray=wave(410) { t ->
        val first=sin(2*PI*523.25*t)*exp(-t*8.0)
        val second=if(t>=0.09) sin(2*PI*659.25*(t-0.09))*exp(-(t-0.09)*9.0) else 0.0
        val third=if(t>=0.18) sin(2*PI*783.99*(t-0.18))*exp(-(t-0.18)*10.0) else 0.0
        (first+second+third)*0.24
    }
    /** Original, soft four-second ambient loop; frequencies use complete periods at loop boundary. */
    fun ambient(): ByteArray=wave(4000) { t ->
        val envelope=0.70+0.30*cos(2*PI*t/4)
        envelope*(sin(2*PI*130.75*t)*0.055+sin(2*PI*196*t)*0.040+sin(2*PI*261.5*t)*0.030+sin(2*PI*329.75*t)*0.018)
    }
    private fun wave(ms: Int, sample: (Double)->Double): ByteArray {
        val count=SAMPLE_RATE*ms/1000
        val buffer=ByteBuffer.allocate(44+count*2).order(ByteOrder.LITTLE_ENDIAN)
        fun ascii(s: String) { buffer.put(s.toByteArray(Charsets.US_ASCII)) }
        ascii("RIFF");buffer.putInt(36+count*2);ascii("WAVE");ascii("fmt ")
        buffer.putInt(16);buffer.putShort(1.toShort());buffer.putShort(1.toShort())
        buffer.putInt(SAMPLE_RATE);buffer.putInt(SAMPLE_RATE*2);buffer.putShort(2.toShort());buffer.putShort(16.toShort())
        ascii("data");buffer.putInt(count*2)
        for(i in 0 until count) {
            val t=i.toDouble()/SAMPLE_RATE
            val fade=min(1.0,min(i.toDouble()/40.0,(count-1-i).toDouble()/100.0))
            buffer.putShort((sample(t).coerceIn(-1.0,1.0)*fade*32767).toInt().toShort())
        }
        return buffer.array()
    }
}
