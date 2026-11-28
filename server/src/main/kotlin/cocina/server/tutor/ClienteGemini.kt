package cocina.server.tutor

import com.google.genai.Client
import com.google.genai.errors.ApiException
import com.google.genai.types.Content
import com.google.genai.types.GenerateContentConfig
import com.google.genai.types.HttpOptions
import com.google.genai.types.Part
import com.google.genai.types.Schema
import com.google.genai.types.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.Logger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration

/** Qué JSON tiene que devolver Gemini. Cada formato tiene su esquema en [ClienteGeminiGoogle]. */
enum class FormatoRespuesta {
    /** `{pista, concepto}` (tutor del alumno). */
    PISTA,

    /** `{resumen, dificultades, fortalezas, recomendaciones}` (estudio para el profesor). */
    ESTUDIO,
}

/**
 * Lo único que el servidor necesita de Gemini: texto de entrada → texto JSON con el [FormatoRespuesta] pedido.
 * Es una interfaz para poder probar sin llamar a Gemini. La función bloquea.
 */
fun interface ClienteGemini {
    fun generar(instruccionSistema: String, prompt: String, formato: FormatoRespuesta): String
}

/** Gemini respondió con un error (modelo que no existe, clave no válida, cuota...). */
class ErrorDeGemini(mensaje: String, causa: Throwable? = null) : RuntimeException(mensaje, causa)

/**
 * Llama a Gemini sin quedarse colgado: devuelve el texto, o null si ha fallado o ha tardado más de
 * [tiempoMaximo] (y lo avisa en [log]). Quien llama usa entonces su respuesta de respaldo.
 */
suspend fun ClienteGemini.generarConTiempoMaximo(
    instruccionSistema: String,
    prompt: String,
    formato: FormatoRespuesta,
    tiempoMaximo: Duration,
    log: Logger,
): String? = try {
    // runInterruptible: si se acaba el tiempo, se interrumpe la llamada en vez de esperarla.
    withTimeoutOrNull(tiempoMaximo) {
        runInterruptible(Dispatchers.IO) { generar(instruccionSistema, prompt, formato) }
    }.also { if (it == null) log.warn("Gemini ha tardado más de {}: se usa la respuesta de respaldo.", tiempoMaximo) }
} catch (e: CancellationException) {
    throw e // la petición se ha cancelado: no es culpa de Gemini
} catch (e: Exception) {
    log.warn("Gemini ha fallado ({}): se usa la respuesta de respaldo.", e.message ?: e::class.simpleName)
    null
}

/** Cliente real con el SDK oficial de Google (`com.google.genai:google-genai`). */
class ClienteGeminiGoogle(
    apiKey: String,
    private val modelo: String,
    tiempoMaximoMs: Int = 10_000,
) : ClienteGemini, AutoCloseable {

    private val cliente = Client.builder()
        .apiKey(apiKey)
        .httpOptions(HttpOptions.builder().timeout(tiempoMaximoMs).build())
        .build()

    private fun texto(descripcion: String) = Schema.builder().type(Type.Known.STRING).description(descripcion).build()

    private fun lista(descripcion: String) =
        Schema.builder().type(Type.Known.ARRAY).description(descripcion).items(Schema.builder().type(Type.Known.STRING)).build()

    private fun objeto(campos: Map<String, Schema>) =
        Schema.builder().type(Type.Known.OBJECT).properties(campos).required(campos.keys.toList()).build()

    /** Gemini responde siempre con estos JSON: así no hay que adivinar dónde está cada cosa. */
    private val esquemas = mapOf(
        FormatoRespuesta.PISTA to objeto(
            mapOf(
                "pista" to texto("La pista para el alumno, en español."),
                "concepto" to texto("El concepto de programación con el que tiene que ver el error."),
            ),
        ),
        FormatoRespuesta.ESTUDIO to objeto(
            mapOf(
                "resumen" to texto("Resumen de dos o tres frases para el profesor, en español."),
                "dificultades" to lista("Dificultades que muestran los datos, una por elemento."),
                "fortalezas" to lista("Fortalezas que muestran los datos, una por elemento."),
                "recomendaciones" to lista("Opciones que el profesor puede considerar, no órdenes."),
            ),
        ),
    )

    override fun generar(instruccionSistema: String, prompt: String, formato: FormatoRespuesta): String {
        val config = GenerateContentConfig.builder()
            .systemInstruction(Content.fromParts(Part.fromText(instruccionSistema)))
            .responseMimeType("application/json")
            .responseSchema(esquemas.getValue(formato))
            .temperature(0.4f)
            .build()
        val respuesta = try {
            cliente.models.generateContent(modelo, prompt, config)
        } catch (e: ApiException) {
            // Solo el código y el estado: el mensaje de Google nunca lleva la clave, pero así es más corto.
            throw ErrorDeGemini("Gemini respondió ${e.code()} ${e.status()} (modelo \"$modelo\"): ${e.message()}", e)
        }
        return respuesta.text() ?: throw ErrorDeGemini("Gemini no ha devuelto texto")
    }

    override fun close() = cliente.close()

    override fun toString() = "ClienteGeminiGoogle(modelo=$modelo)"
}
