package fr.valideo.prixar.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSizingTest {

    @Test
    fun `une image qui tient dans les limites garde sa taille`() {
        assertEquals(1024 to 768, ImageSizing.resizedSize(1024, 768))
    }

    @Test
    fun `cas documentes du tier standard`() {
        assertEquals(1456 to 819, ImageSizing.resizedSize(1920, 1080, maxEdge = 1568, maxTokens = 1568))
        assertEquals(924 to 1307, ImageSizing.resizedSize(1075, 1520, maxEdge = 1568, maxTokens = 1568))
    }

    @Test
    fun `une grande photo est reduite sous la limite de jetons`() {
        val (w, h) = ImageSizing.resizedSize(4000, 3000)
        assertTrue(ImageSizing.visualTokens(w, h) <= ImageSizing.MAX_VISUAL_TOKENS)
        assertTrue(maxOf(w, h) <= ImageSizing.MAX_EDGE)
        assertEquals(4.0 / 3.0, w.toDouble() / h, 0.01)
    }
}
