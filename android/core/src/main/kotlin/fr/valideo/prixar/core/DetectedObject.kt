package fr.valideo.prixar.core

import kotlin.math.roundToInt

/** Rectangle en pixels, dans le repère de l'image envoyée à l'analyse (origine en haut à gauche). */
data class BoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** Ramène le rectangle dans les limites d'une image de [imageWidth] x [imageHeight]. */
    fun clampTo(imageWidth: Int, imageHeight: Int): BoundingBox {
        val w = imageWidth.toFloat()
        val h = imageHeight.toFloat()
        val l = minOf(left, right).coerceIn(0f, w)
        val r = maxOf(left, right).coerceIn(0f, w)
        val t = minOf(top, bottom).coerceIn(0f, h)
        val b = maxOf(top, bottom).coerceIn(0f, h)
        return BoundingBox(l, t, r, b)
    }
}

/** Un objet reconnu dans l'image, avec une fourchette de prix estimée en euros. */
data class DetectedObject(
    val name: String,
    val priceLowEur: Double,
    val priceHighEur: Double,
    val box: BoundingBox,
) {
    /** Texte court affiché sur l'étiquette, par exemple « ≈ 12 € » ou « 10 – 15 € ». */
    fun priceLabel(): String {
        val low = priceLowEur.roundToInt()
        val high = priceHighEur.roundToInt()
        return if (low == high) "≈ ${formatEuros(low)} €" else "${formatEuros(low)} – ${formatEuros(high)} €"
    }

    private fun formatEuros(value: Int): String =
        // Espace insécable fine comme séparateur de milliers, à la française.
        "%,d".format(java.util.Locale.ROOT, value).replace(',', ' ')
}

/** Image à analyser : un JPEG et ses dimensions en pixels. */
class Frame(
    val jpeg: ByteArray,
    val width: Int,
    val height: Int,
)
