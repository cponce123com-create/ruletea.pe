package pe.ruletea.engine

object AssetRules {
    const val MAX_INPUT_BYTES=8*1024*1024
    const val MAX_PIXELS=32_000_000L
    const val MAX_EDGE=384
    private val idPattern=Regex("[a-f0-9]{64}")
    fun validId(id: String): Boolean=idPattern.matches(id)
    fun validDimensions(width: Int,height: Int): Boolean=width>0 && height>0 && width.toLong()*height<=MAX_PIXELS
    fun sampleSize(width: Int,height: Int): Int {
        require(validDimensions(width,height))
        var sample=1
        while(maxOf(width,height).toLong()>MAX_EDGE.toLong()*2*sample) sample*=2
        return sample
    }
}
