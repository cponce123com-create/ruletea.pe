package pe.ruletea.engine

/** Screen-relative bounds; independent of Compose, density and the selected segment. */
data class StageLayout(
    val wide: Boolean,val centerX: Float,val centerY: Float,val diameter: Float,
    val panelX: Float,val panelY: Float,val panelWidth: Float,val panelHeight: Float
) {
    companion object {
        fun of(width: Float,height: Float): StageLayout {
            require(width.isFinite() && height.isFinite() && width>0f && height>0f)
            val wide=width/height>=1.15f
            return if(wide) StageLayout(true,width*0.30f,height*0.52f,minOf(width*0.53f,height*0.76f),
                width*0.78f,height*0.5f,width*0.39f,height*0.90f)
            else StageLayout(false,width*0.5f,height*0.27f,minOf(width*0.80f,height*0.42f),
                width*0.5f,height*0.76f,width*0.90f,height*0.40f)
        }
    }
}
