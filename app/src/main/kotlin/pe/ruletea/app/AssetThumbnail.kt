package pe.ruletea.app

import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun AssetThumbnail(id: String?, modifier: Modifier, small: Boolean=false) {
    val context=LocalContext.current
    val assets=remember(context) { ImageAssets(context) }
    val bitmap=remember(id,small,assets) { assets.load(id,small)?.asImageBitmap() }
    if(bitmap!=null) Image(bitmap,contentDescription="Imagen de la casilla",modifier=modifier,contentScale=ContentScale.Fit)
}
