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

    /** Un `BorradorMision` (misión personal del profesor para un alumno). */
    MISION,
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

    private fun objeto(campos: Map<String, Schema>, opcionales: Set<String> = emptySet()) =
        Schema.builder().type(Type.Known.OBJECT).properties(campos)
            .required(campos.keys.filter { it !in opcionales }).build()

    private fun booleano(descripcion: String) = Schema.builder().type(Type.Known.BOOLEAN).description(descripcion).build()

    private fun entero(descripcion: String) = Schema.builder().type(Type.Known.INTEGER).description(descripcion).build()

    /** `BorradorMision` (ver cocina.server.misiones): la IA nunca escribe condiciones ni JSON de nivel. */
    private fun esquemaMision(): Schema {
        val objetivo = listOf(
            "patatasCortadas", "huevosBatidos", "neveraCerrada", "fuegoEncendido", "aceiteEnSarten", "patatasDoradas",
            "tortillaVolteada", "tortillaLista", "sinCharcos", "manosVacias", "salEnTortilla",
        ).associateWith { booleano("Pon solo los campos que pide la misión.") } +
            ("racionesServidas" to entero("Raciones en la mesa al terminar. Solo si la misión lo pide."))
        val paso = objeto(
            mapOf(
                "nombre" to texto("Nombre de la acción, p. ej. ir_a, coger, cortar."),
                "lugar" to texto("Para ir_a y dejar: nevera, despensa, encimera, fogon, armario o mesa."),
                "objeto" to texto("Para coger y echar: patatas, huevos, aceite, cuenco, plato, cuchillo o sal."),
                "segundos" to entero("Para esperar: de 1 a 15."),
            ),
            opcionales = setOf("lugar", "objeto", "segundos"),
        )
        val subobjetivo = objeto(
            mapOf(
                "texto" to texto("Paso de la comanda, corto (p. ej. «Coger el cuchillo»)."),
                "ayuda" to texto("Pista corta bajo el paso actual. Puede ir vacía."),
                "consejo" to texto("Lo que dice la rata si el alumno se atasca en este paso."),
                "oculto" to booleano("true si el paso no sale en la comanda."),
                "trasPaso" to entero("Número (desde 1) del paso de la solución tras el que queda hecho."),
            ),
        )
        return objeto(
            mapOf(
                "titulo" to texto("Título corto de la misión."),
                "explicacion" to texto("Lo que dice el chef al empezar."),
                "analogia" to texto("Analogía corta (p. ej. «Receta = programa · Paso = instrucción»)."),
                "fin" to texto("Lo que dice el chef al terminar."),
                "inicio" to Schema.builder().type(Type.Known.STRING).description("Cómo empieza la cocina.")
                    .enum_("vacia", "patatas_cortadas", "huevos_batidos", "lista_para_cocinar").build(),
                "objetivo" to objeto(objetivo, opcionales = objetivo.keys),
                "acciones" to lista("Acciones que se pueden usar."),
                "solucion" to Schema.builder().type(Type.Known.ARRAY).description("La secuencia correcta más corta.")
                    .items(paso).build(),
                "subobjetivos" to Schema.builder().type(Type.Known.ARRAY).description("Pasos de la comanda.")
                    .items(subobjetivo).build(),
            ),
        )
    }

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
        FormatoRespuesta.MISION to esquemaMision(),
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
