package fr.valideo.prixar.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DetectedObjectTest {

    private val box = BoundingBox(0f, 0f, 10f, 10f)

    @Test
    fun `prix unique ou fourchette`() {
        assertEquals("≈ 12 €", DetectedObject("Tasse", 12.0, 12.2, box).priceLabel())
        assertEquals("10 – 15 €", DetectedObject("Tasse", 10.0, 15.0, box).priceLabel())
    }

    @Test
    fun `separateur de milliers`() {
        assertEquals("1 200 – 1 500 €", DetectedObject("Canapé", 1200.0, 1500.0, box).priceLabel())
    }

    @Test
    fun `rectangle ramene dans l image et coins remis dans l ordre`() {
        val clamped = BoundingBox(120f, -5f, 30f, 50f).clampTo(100, 40)
        assertEquals(BoundingBox(30f, 0f, 100f, 40f), clamped)
    }
}
