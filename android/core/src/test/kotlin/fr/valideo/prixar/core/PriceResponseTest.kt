package fr.valideo.prixar.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PriceResponseTest {

    @Test
    fun `conversion et nettoyage de la reponse`() {
        val response = PriceResponse(
            listOf(
                PricedItem("Lampe", 40.0, 25.0, 10.0, 10.0, 60.0, 80.0),
                PricedItem("  ", 5.0, 6.0, 0.0, 0.0, 10.0, 10.0),
                PricedItem("Hors image", 5.0, 6.0, 500.0, 500.0, 600.0, 600.0),
                PricedItem("Prix négatif", -3.0, 4.0, 0.0, 0.0, 10.0, 10.0),
            ),
        )

        val objects = response.toDetectedObjects(imageWidth = 100, imageHeight = 100)

        assertEquals(listOf("Lampe", "Prix négatif"), objects.map { it.name })
        assertEquals(25.0, objects[0].priceLowEur, 0.0)
        assertEquals(40.0, objects[0].priceHighEur, 0.0)
        assertEquals(0.0, objects[1].priceLowEur, 0.0)
    }
}

class PriceResponseJsonTest {

    @Test
    fun `une reponse JSON de Claude se lit avec le lecteur du SDK`() {
        val json = """
            {"objects":[{"name":"Lampe","price_low_eur":25,"price_high_eur":40,
            "x_min":10,"y_min":20,"x_max":60,"y_max":80}]}
        """.trimIndent()

        val response = com.anthropic.core.jsonMapper().readValue(json, PriceResponse::class.java)

        assertEquals(1, response.objects.size)
        assertEquals("Lampe", response.objects[0].name)
        assertEquals(40.0, response.objects[0].priceHighEur, 0.0)
        assertEquals(80.0, response.objects[0].yMax, 0.0)
    }
}
