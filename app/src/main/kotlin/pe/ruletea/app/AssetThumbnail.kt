package pe.ruletea.app

import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun AssetThumbnail(id: String?, modifier: Modifier, small: Boolean=false,description: String?="Imagen de la casilla") {
    val context=LocalContext.current
    val assets=remember(context) { ImageAssets(context) }
    val bitmap by key(id,small,assets) {
        produceState<ImageBitmap?>(initialValue=null) {
            value=withContext(Dispatchers.IO) { StageAssets.photo(assets,id,small)?.asImageBitmap() }
        }
    }
    bitmap?.let { Image(it,contentDescription=description,modifier=modifier,contentScale=ContentScale.Fit) }
}
