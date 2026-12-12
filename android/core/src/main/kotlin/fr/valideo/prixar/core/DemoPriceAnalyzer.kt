package fr.valideo.prixar.core

/**
 * Analyseur factice, sans réseau ni clé API : renvoie des objets inventés placés
 * dans l'image. Sert à tester l'affichage en réalité augmentée gratuitement.
 */
class DemoPriceAnalyzer(
    private val delayMillis: Long = 600,
) : PriceAnalyzer {

    private val samples = listOf(
        Triple("Tasse en céramique", 6.0, 12.0),
        Triple("Smartphone", 250.0, 600.0),
        Triple("Lampe de bureau", 25.0, 45.0),
    )

    override fun analyze(frame: Frame): List<DetectedObject> {
        if (delayMillis > 0) Thread.sleep(delayMillis)
        val w = frame.width.toFloat()
        val h = frame.height.toFloat()
        // Trois zones fixes réparties dans l'image, proportionnelles à sa taille.
        val zones = listOf(
            BoundingBox(0.10f * w, 0.15f * h, 0.40f * w, 0.40f * h),
            BoundingBox(0.55f * w, 0.30f * h, 0.85f * w, 0.60f * h),
            BoundingBox(0.20f * w, 0.65f * h, 0.60f * w, 0.90f * h),
        )
        return samples.zip(zones) { (name, low, high), box -> DetectedObject(name, low, high, box) }
    }
}
