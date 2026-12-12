package fr.valideo.prixar.core

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.round

/**
 * Calcul de la taille à laquelle Claude traite une image.
 *
 * Une image plus grande que les limites du modèle est réduite côté serveur, ce qui
 * décalerait les coordonnées renvoyées. En envoyant directement une image à une taille
 * acceptée, les coordonnées correspondent pixel pour pixel à l'image envoyée.
 */
object ImageSizing {
    /** Limites des modèles Claude 4.7 et suivants (tier « haute résolution »). */
    const val MAX_EDGE = 2576
    const val MAX_VISUAL_TOKENS = 4784

    private const val PATCH = 28

    /** Nombre de jetons visuels facturés pour une image de cette taille. */
    fun visualTokens(width: Int, height: Int): Int =
        ceilDiv(width) * ceilDiv(height)

    /**
     * Plus grande taille, de même proportion, qui tient dans [maxEdge] et [maxTokens].
     * Renvoie la taille d'origine si elle tient déjà.
     */
    fun resizedSize(
        width: Int,
        height: Int,
        maxEdge: Int = MAX_EDGE,
        maxTokens: Int = MAX_VISUAL_TOKENS,
    ): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Dimensions invalides : $width x $height" }
        fun fits(w: Int, h: Int): Boolean =
            ceilDiv(w) * PATCH <= maxEdge && ceilDiv(h) * PATCH <= maxEdge &&
                ceilDiv(w) * ceilDiv(h) <= maxTokens

        if (fits(width, height)) return width to height
        if (height > width) {
            val (h, w) = resizedSize(height, width, maxEdge, maxTokens)
            return w to h
        }
        val aspect = width.toDouble() / height
        // Recherche dichotomique : lo tient toujours, hi ne tient jamais.
        var lo = 1
        var hi = width
        while (lo + 1 < hi) {
            val mid = (lo + hi) / 2
            if (fits(mid, max(roundHalfEven(mid / aspect), 1))) lo = mid else hi = mid
        }
        return lo to max(roundHalfEven(lo / aspect), 1)
    }

    /** Arrondi au plus proche, égalités vers le pair, comme le fait l'API. */
    private fun roundHalfEven(value: Double): Int = round(value).toInt()

    private fun ceilDiv(value: Int): Int = ceil(value / PATCH.toDouble()).toInt()
}
