package fr.valideo.prixar.core

import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonPropertyDescription

/**
 * Format JSON imposé à la réponse de Claude (sortie structurée).
 * Le SDK en déduit le schéma JSON et désérialise la réponse dans ces classes.
 */
data class PriceResponse(
    @field:JsonProperty("objects", required = true)
    @field:JsonPropertyDescription("Objets visibles ayant un prix d'achat, du plus visible au moins visible.")
    val objects: List<PricedItem> = emptyList(),
)

data class PricedItem(
    @field:JsonProperty("name", required = true)
    @field:JsonPropertyDescription("Nom court de l'objet, en français, avec la marque ou le modèle si on la reconnaît.")
    val name: String = "",

    @field:JsonProperty("price_low_eur", required = true)
    @field:JsonPropertyDescription("Bas de la fourchette du prix neuf habituel en France, en euros.")
    val priceLowEur: Double = 0.0,

    @field:JsonProperty("price_high_eur", required = true)
    @field:JsonPropertyDescription("Haut de la fourchette du prix neuf habituel en France, en euros.")
    val priceHighEur: Double = 0.0,

    @field:JsonProperty("x_min", required = true)
    @field:JsonPropertyDescription("Bord gauche de l'objet, en pixels.")
    val xMin: Double = 0.0,

    @field:JsonProperty("y_min", required = true)
    @field:JsonPropertyDescription("Bord haut de l'objet, en pixels.")
    val yMin: Double = 0.0,

    @field:JsonProperty("x_max", required = true)
    @field:JsonPropertyDescription("Bord droit de l'objet, en pixels.")
    val xMax: Double = 0.0,

    @field:JsonProperty("y_max", required = true)
    @field:JsonPropertyDescription("Bord bas de l'objet, en pixels.")
    val yMax: Double = 0.0,
)

/**
 * Convertit la réponse en objets affichables : rectangles ramenés dans l'image,
 * prix négatifs ou inversés corrigés, entrées vides ou dégénérées écartées.
 */
fun PriceResponse.toDetectedObjects(imageWidth: Int, imageHeight: Int): List<DetectedObject> =
    objects.mapNotNull { item ->
        val name = item.name.trim()
        if (name.isEmpty()) return@mapNotNull null
        val box = BoundingBox(
            item.xMin.toFloat(), item.yMin.toFloat(), item.xMax.toFloat(), item.yMax.toFloat(),
        ).clampTo(imageWidth, imageHeight)
        if (box.width < 1f || box.height < 1f) return@mapNotNull null
        val low = maxOf(0.0, minOf(item.priceLowEur, item.priceHighEur))
        val high = maxOf(0.0, maxOf(item.priceLowEur, item.priceHighEur))
        DetectedObject(name, low, high, box)
    }
