package cocina.server.tutor

import com.google.genai.Client
import com.google.genai.errors.ApiException
import com.google.genai.types.Content
import com.google.genai.types.GenerateContentConfig
import com.google.genai.types.HttpOptions
import com.google.genai.types.Part
import com.google.genai.types.Schema
import com.google.genai.types.Type

/**
 * Lo único que el tutor necesita de Gemini: texto de entrada → texto JSON `{pista, concepto}`.
 * Es una interfaz para poder probar el tutor sin llamar a Gemini. La función bloquea.
 */
fun interface ClienteGemini {
    fun generar(instruccionSistema: String, prompt: String): String
}

/** Gemini respondió con un error (modelo que no existe, clave no válida, cuota...). */
class ErrorDeGemini(mensaje: String, causa: Throwable? = null) : RuntimeException(mensaje, causa)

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

    /** Gemini responde siempre con este JSON: así no hay que adivinar dónde está la pista. */
    private val esquema = Schema.builder()
        .type(Type.Known.OBJECT)
        .properties(
            mapOf(
                "pista" to Schema.builder().type(Type.Known.STRING)
                    .description("La pista para el alumno, en español.").build(),
                "concepto" to Schema.builder().type(Type.Known.STRING)
                    .description("El concepto de programación con el que tiene que ver el error.").build(),
            ),
        )
        .required("pista", "concepto")
        .build()

    override fun generar(instruccionSistema: String, prompt: String): String {
        val config = GenerateContentConfig.builder()
            .systemInstruction(Content.fromParts(Part.fromText(instruccionSistema)))
            .responseMimeType("application/json")
            .responseSchema(esquema)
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
