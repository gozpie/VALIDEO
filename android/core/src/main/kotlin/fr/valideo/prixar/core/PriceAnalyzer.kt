package fr.valideo.prixar.core

/** Reconnaît les objets d'une image et estime leur prix. */
fun interface PriceAnalyzer {
    /**
     * Analyse [frame] et renvoie les objets trouvés. Appel bloquant (réseau) :
     * à exécuter hors du thread principal.
     *
     * @throws AnalysisException si l'analyse échoue.
     */
    fun analyze(frame: Frame): List<DetectedObject>
}

/** Échec d'analyse, avec une catégorie qui permet d'afficher un message adapté. */
class AnalysisException(
    val kind: Kind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Kind {
        /** Clé API absente ou refusée. */
        AUTHENTICATION,

        /** Trop de requêtes ou crédit épuisé : il faut ralentir. */
        RATE_LIMITED,

        /** Pas de réseau ou serveur injoignable. */
        NETWORK,

        /** Claude a refusé de traiter l'image. */
        REFUSED,

        /** Toute autre erreur. */
        OTHER,
    }
}
