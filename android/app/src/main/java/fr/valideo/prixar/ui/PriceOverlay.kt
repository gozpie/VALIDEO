package fr.valideo.prixar.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.valideo.prixar.core.BoundingBox
import fr.valideo.prixar.core.DetectedObject
import kotlin.math.max
import kotlin.math.roundToInt

private val Accent = Color(0xFFFFC107)

/**
 * Surcouche AR : un cadre autour de chaque objet et une étiquette avec son nom et son prix.
 *
 * Les rectangles sont exprimés dans l'image analysée ([frameWidth] x [frameHeight]) ;
 * ils sont replacés sur la vue comme le fait l'aperçu en mode FILL_CENTER
 * (image agrandie pour remplir la vue, centrée, bords rognés).
 */
@Composable
fun PriceOverlay(
    objects: List<DetectedObject>,
    frameWidth: Int,
    frameHeight: Int,
    modifier: Modifier = Modifier,
) {
    if (objects.isEmpty() || frameWidth <= 0 || frameHeight <= 0) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewWidth = with(density) { maxWidth.toPx() }
        val viewHeight = with(density) { maxHeight.toPx() }
        val mapping = FillCenterMapping(frameWidth, frameHeight, viewWidth, viewHeight)
        val mapped = objects.map { it to mapping.map(it.box) }

        Canvas(modifier = Modifier.fillMaxSize()) {
            mapped.forEach { (_, box) ->
                drawRoundRect(
                    color = Accent,
                    topLeft = Offset(box.left, box.top),
                    size = Size(box.width, box.height),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        mapped.forEach { (obj, box) ->
            // Étiquette ancrée en haut à gauche du cadre, gardée à l'écran.
            val x = box.left.coerceIn(0f, max(0f, viewWidth - with(density) { 160.dp.toPx() }))
            val y = box.top.coerceAtLeast(0f)
            PriceTag(
                obj = obj,
                modifier = Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) },
            )
        }
    }
}

@Composable
private fun PriceTag(obj: DetectedObject, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(4.dp)
            .widthIn(max = 160.dp)
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column {
            Text(
                text = obj.priceLabel(),
                color = Accent,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            Text(
                text = obj.name,
                color = Color.White,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Passage du repère de l'image analysée au repère de la vue, en mode FILL_CENTER. */
internal class FillCenterMapping(
    frameWidth: Int,
    frameHeight: Int,
    viewWidth: Float,
    viewHeight: Float,
) {
    private val scale = max(viewWidth / frameWidth, viewHeight / frameHeight)
    private val offsetX = (viewWidth - frameWidth * scale) / 2f
    private val offsetY = (viewHeight - frameHeight * scale) / 2f

    fun map(box: BoundingBox): BoundingBox = BoundingBox(
        left = box.left * scale + offsetX,
        top = box.top * scale + offsetY,
        right = box.right * scale + offsetX,
        bottom = box.bottom * scale + offsetY,
    )
}
