package br.com.readingmax.ui

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.readingmax.domain.*
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object ShelfImages {
    private val cache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    @Synchronized
    fun load(assets: AssetManager, file: String, sample: Int): Bitmap? {
        val key = "$file-$sample"
        cache[key]?.let { return it }
        return try {
            assets.open("shelf/$file.webp").use { stream ->
                BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?.also { cache.put(key, it) }
            }
        } catch (_: IOException) {
            null
        }
    }
}

@Composable
private fun shelfImage(file: String, original: Int, width: Dp): ImageBitmap? {
    val assets = LocalContext.current.assets
    val pixels = with(LocalDensity.current) { width.toPx() }
    var sample = 1
    while (sample < 8 && original / (sample * 2) >= pixels) sample *= 2
    return key(file, sample) {
        val image by produceState<ImageBitmap?>(null) {
            value = withContext(Dispatchers.IO) { ShelfImages.load(assets, file, sample)?.asImageBitmap() }
        }
        image
    }
}

@Composable
internal fun ShelfObjectImage(model: ShelfObject, angle: Int, width: Dp, modifier: Modifier = Modifier) {
    val file = "${model.name.lowercase()}-${angle.coerceIn(0, 2)}"
    val image = shelfImage(file, 400, width)
    val shape = modifier.size(width, width * 1.2f)
    if (image == null) {
        Spacer(shape)
        return
    }
    Image(image, null, shape.drawBehind {
        val center = Offset(size.width * .51f, size.height * .985f)
        scale(1f, .102f, center) {
            drawCircle(Brush.radialGradient(listOf(Color(0xAB241007), Color.Transparent), center, size.width * .5f),
                radius = size.width * .5f, center = center)
        }
    }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium)
}

@Composable
internal fun WallSurface(wall: ShelfWall, modifier: Modifier = Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    val dark = when (wall) {
        ShelfWall.NIGHT, ShelfWall.STUDY, ShelfWall.WOOD -> true
        ShelfWall.PLASTER, ShelfWall.LINEN -> false
        else -> MaterialTheme.colorScheme.background.luminance() < .5f
    }
    ReadingTheme(dark) {
        val scheme = MaterialTheme.colorScheme
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
            BoxWithConstraints(modifier.background(scheme.background)) {
                val legacy = ShelfTheme.entries.firstOrNull { it.name == wall.name }
                Box(Modifier.matchParentSize()) {
                    when {
                        legacy != null -> Backdrop(legacy, dark)
                        wall != ShelfWall.PLAIN -> TexturedWall(wall, this@BoxWithConstraints.maxWidth)
                    }
                }
                content()
            }
        }
    }
}

@Composable
private fun TexturedWall(wall: ShelfWall, width: Dp) {
    val material = when (wall) {
        ShelfWall.WOOD -> "wood"
        ShelfWall.LINEN -> "linen"
        else -> "plaster"
    }
    val texture = shelfImage(material, 1024, width.coerceIn(96.dp, 460.dp))
    val shader = remember(texture) {
        texture?.let { ShaderBrush(ImageShader(it, TileMode.Repeated, TileMode.Repeated)) }
    }
    val (lit, shade, alpha) = when (wall) {
        ShelfWall.WOOD -> Triple(Color(0xFF311F18), Color(0xFF0D0909), .34f)
        ShelfWall.LINEN -> Triple(Color(0xFFFFF9DE), Color(0xFFE3D1AE), .13f)
        ShelfWall.STUDY -> Triple(Color(0xFF17382E), Color(0xFF05150F), .058f)
        else -> Triple(Color(0xFFFFF4D9), Color(0xFFEFD8B5), .5f)
    }
    Canvas(Modifier.fillMaxSize().then(if (texture == null) Modifier else Modifier.testTag("wall-$wall"))) {
        val w = size.width
        val h = size.height
        drawRect(Brush.radialGradient(listOf(lit, shade), Offset(.25f * w, .28f * h), maxOf(w, h)))
        if (shader != null && texture != null) {
            val zoom = width.coerceIn(96.dp, 460.dp).toPx() / texture.width
            scale(zoom, zoom, Offset.Zero) { drawRect(shader, size = Size(w / zoom, h / zoom), alpha = alpha) }
        }
        if (wall == ShelfWall.PLASTER || wall == ShelfWall.STUDY) {
            val beam = if (wall == ShelfWall.PLASTER) Color(0x28FFFDE8) else Color(0x0DE1E49F)
            drawRect(Brush.linearGradient(0f to Color.Transparent, .3f to beam,
                .39f to Color.Transparent, .44f to Color.Transparent, .52f to beam, .8f to Color.Transparent,
                start = Offset.Zero, end = Offset(w * .92f, h * .45f)))
        }
    }
}
