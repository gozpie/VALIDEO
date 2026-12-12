package fr.valideo.prixar.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudePriceAnalyzerTest {

    private val frame = Frame(byteArrayOf(1, 2, 3), width = 1024, height = 768)

    @Test
    fun `requete opus avec image, schema JSON et repli serveur`() {
        val params = ClaudePriceAnalyzer("cle-de-test", ClaudeModel.OPUS).buildParams(frame).rawParams
        val body = params._body().toString()

        assertEquals("claude-opus-5-5", params.model().asString())
        assertTrue(body, body.contains("price_low_eur"))
        assertTrue(body, body.contains("1024 x 768"))
        assertTrue(body, body.contains("fallbacks=BetaFallbacksParam"))
        assertTrue(params.betas().orElse(emptyList()).any { it.asString().startsWith("server-side-fallback") })
    }

    @Test
    fun `requete haiku sans repli serveur`() {
        val params = ClaudePriceAnalyzer("cle-de-test", ClaudeModel.HAIKU).buildParams(frame).rawParams

        assertEquals("claude-haiku-5-5", params.model().asString())
        assertTrue(params.betas().orElse(emptyList()).none { it.asString().startsWith("server-side-fallback") })
        assertTrue(!params._body().toString().contains("fallbacks=BetaFallbacksParam"))
    }

    @Test
    fun `le mode demo renvoie des objets dans l image`() {
        val objects = DemoPriceAnalyzer(delayMillis = 0).analyze(frame)
        assertEquals(3, objects.size)
        objects.forEach { assertTrue(it.box.right <= frame.width && it.box.bottom <= frame.height) }
    }
}
