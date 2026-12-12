package fr.valideo.prixar.core

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import com.anthropic.models.beta.messages.StructuredMessageCreateParams
import java.time.Duration
import java.util.Base64

/** Modèles Claude proposés dans l'application. */
enum class ClaudeModel(val id: String, val label: String, val supportsServerFallback: Boolean) {
    /** Le plus précis (modèle par défaut). */
    OPUS("claude-opus-5-5", "Claude Opus 5.5 (précis)", true),

    /** Beaucoup plus rapide et moins cher, un peu moins précis. */
    HAIKU("claude-haiku-5-5", "Claude Haiku 5.5 (rapide)", false),
}

/**
 * Analyse une image avec l'API Claude : Claude liste les objets visibles, estime
 * leur prix et renvoie leur position, au format JSON imposé par [PriceResponse].
 */
class ClaudePriceAnalyzer(
    private val client: AnthropicClient,
    private val model: ClaudeModel = ClaudeModel.OPUS,
) : PriceAnalyzer, AutoCloseable {

    constructor(apiKey: String, model: ClaudeModel = ClaudeModel.OPUS) : this(
        AnthropicOkHttpClient.builder()
            .apiKey(apiKey)
            // Une analyse ancienne n'a plus d'intérêt en temps réel : on abandonne vite.
            .timeout(Duration.ofSeconds(30))
            .maxRetries(1)
            .build(),
        model,
    )

    override fun analyze(frame: Frame): List<DetectedObject> {
        val response = try {
            client.beta().messages().create(buildParams(frame))
        } catch (e: UnauthorizedException) {
            throw AnalysisException(AnalysisException.Kind.AUTHENTICATION, "Clé API refusée.", e)
        } catch (e: PermissionDeniedException) {
            throw AnalysisException(AnalysisException.Kind.AUTHENTICATION, "Accès refusé pour cette clé API.", e)
        } catch (e: RateLimitException) {
            throw AnalysisException(AnalysisException.Kind.RATE_LIMITED, "Trop de requêtes, l'analyse ralentit.", e)
        } catch (e: AnthropicServiceException) {
            throw AnalysisException(AnalysisException.Kind.OTHER, "Erreur du service Claude (${e.statusCode()}).", e)
        } catch (e: AnthropicIoException) {
            throw AnalysisException(AnalysisException.Kind.NETWORK, "Pas de connexion au service Claude.", e)
        } catch (e: AnthropicException) {
            // Par exemple une réponse illisible.
            throw AnalysisException(AnalysisException.Kind.OTHER, "Réponse de Claude inattendue.", e)
        }

        val stopReason = response.stopReason().orElse(null)
        if (stopReason == BetaStopReason.REFUSAL) {
            throw AnalysisException(AnalysisException.Kind.REFUSED, "Claude a refusé d'analyser cette image.")
        }
        if (stopReason == BetaStopReason.MAX_TOKENS) {
            throw AnalysisException(AnalysisException.Kind.OTHER, "Réponse de Claude incomplète.")
        }

        val parsed = response.content().firstNotNullOfOrNull { block -> block.text().orElse(null)?.text() }
            ?: return emptyList()
        return parsed.toDetectedObjects(frame.width, frame.height)
    }

    /** Libère les connexions réseau du client. */
    override fun close() = client.close()

    /** Construit la requête. Séparé de [analyze] pour pouvoir être testé sans réseau. */
    fun buildParams(frame: Frame): StructuredMessageCreateParams<PriceResponse> {
        val image = BetaImageBlockParam.builder()
            .source(
                BetaBase64ImageSource.builder()
                    .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                    .data(Base64.getEncoder().encodeToString(frame.jpeg))
                    .build(),
            )
            .build()
        val instruction = "Cette image fait ${frame.width} x ${frame.height} pixels. " +
            "Liste les objets visibles et estime leur prix."

        val builder = MessageCreateParams.builder()
            .model(model.id)
            .maxTokens(MAX_TOKENS)
            .system(SYSTEM_PROMPT)
            .addUserMessageOfContentBlockParams(
                listOf(BetaContentBlockParam.ofImage(image), BetaContentBlockParam.ofText(instruction)),
            )
        if (model.supportsServerFallback) {
            // Si Claude refuse la requête, l'API la relance d'elle-même sur un autre modèle.
            builder.fallbacksDefault().addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
        }
        // Effort bas : la latence compte plus que la profondeur d'analyse en temps réel.
        return builder.outputConfig(PriceResponse::class.java, BetaOutputConfig.Effort.LOW).build()
    }

    companion object {
        private const val MAX_TOKENS = 8_000L

        /** Taille maximale du grand côté de l'image envoyée : compromis précision / vitesse / coût. */
        const val TARGET_LONG_EDGE = 1024

        internal val SYSTEM_PROMPT = """
            Tu es l'assistant d'une application de réalité augmentée qui affiche le prix
            des objets filmés par la caméra d'un téléphone.

            Pour chaque objet visible qui s'achète (meuble, appareil, vêtement, vaisselle,
            livre, plante, véhicule…), donne :
            - un nom court en français, avec la marque ou le modèle seulement si tu les
              reconnais avec certitude ;
            - une fourchette du prix neuf habituel en France, en euros ; resserre la
              fourchette quand le modèle est identifiable, élargis-la sinon ;
            - le rectangle qui entoure l'objet, en pixels absolus dans l'image fournie,
              origine en haut à gauche.

            Ignore les personnes, les animaux, les éléments du bâtiment (murs, sol,
            fenêtres, portes) et les objets trop petits ou trop flous pour être reconnus.
            Liste au plus 8 objets, les plus visibles d'abord. S'il n'y a aucun objet,
            renvoie une liste vide.
        """.trimIndent()
    }
}
