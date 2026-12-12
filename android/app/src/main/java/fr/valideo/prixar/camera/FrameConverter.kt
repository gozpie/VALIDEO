package fr.valideo.prixar.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import fr.valideo.prixar.core.ClaudePriceAnalyzer
import fr.valideo.prixar.core.Frame
import fr.valideo.prixar.core.ImageSizing
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Transforme une image de la caméra en [Frame] prête pour l'analyse :
 * remise à l'endroit, réduction de taille et compression JPEG.
 */
object FrameConverter {

    private const val JPEG_QUALITY = 80

    fun convert(image: ImageProxy, targetLongEdge: Int = ClaudePriceAnalyzer.TARGET_LONG_EDGE): Frame {
        val source = image.toBitmap()
        val rotation = image.imageInfo.rotationDegrees

        // Taille cible : grand côté limité, puis vérification des limites de Claude
        // pour que les coordonnées renvoyées correspondent pixel pour pixel.
        val rotatedWidth = if (rotation % 180 == 0) source.width else source.height
        val rotatedHeight = if (rotation % 180 == 0) source.height else source.width
        val ratio = minOf(1f, targetLongEdge.toFloat() / maxOf(rotatedWidth, rotatedHeight))
        val (width, height) = ImageSizing.resizedSize(
            (rotatedWidth * ratio).roundToInt().coerceAtLeast(1),
            (rotatedHeight * ratio).roundToInt().coerceAtLeast(1),
        )

        val matrix = Matrix().apply {
            postRotate(rotation.toFloat())
            postScale(width.toFloat() / rotatedWidth, height.toFloat() / rotatedHeight)
        }
        val upright = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        // Dimensions réelles du bitmap produit (l'arrondi peut différer d'un pixel).
        val frameWidth = upright.width
        val frameHeight = upright.height
        val jpeg = ByteArrayOutputStream().use { out ->
            upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
        if (upright !== source) upright.recycle()
        source.recycle()
        return Frame(jpeg, frameWidth, frameHeight)
    }
}
