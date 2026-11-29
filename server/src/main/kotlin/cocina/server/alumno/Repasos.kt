package cocina.server.alumno

import cocina.server.plugins.jsonApi
import cocina.server.profesor.AgregadosAlumno
import cocina.server.profesor.ContenidoEstudio
import cocina.server.profesor.CuentaPaso
import cocina.server.tutor.ClienteGemini
import cocina.server.tutor.FormatoRespuesta
import cocina.server.tutor.generarConTiempoMaximo
import cocina.server.tutor.instruccionesNombradas
import cocina.shared.MUNDO_TORTILLA
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * El repaso que pide el ALUMNO de todas sus misiones («¿qué hago bien y qué me cuesta?»). Es para él: le habla de
 * tú, con palabras de su edad, y NUNCA le da la solución (como las pistas del tutor). No se guarda.
 */
@Serializable
data class Repaso(
    /** gemini: lo ha escrito Gemini; datos: calculado sin IA porque Gemini falló o respondió mal. */
    val origen: String,
    /** Una o dos frases para empezar: cómo va en general. */
    val resumen: String,
    val loQueHacesBien: List<String>,
    val loQueTeCuesta: List<String>,
    /** Un consejo para mejorar en lo que más le cuesta, sin la solución. */
    val consejo: String,
    val creadoEn: String,
)

const val MAX_PUNTOS_REPASO = 3
const val MAX_LONGITUD_PUNTO_REPASO = 220
const val MAX_LONGITUD_RESUMEN_REPASO = 300

/** Un texto del repaso que nombra más instrucciones que esto ya está contando la solución. */
const val MAX_INSTRUCCIONES_EN_REPASO = 2

private val jsonBonito = Json { prettyPrint = true; encodeDefaults = true; explicitNulls = false }

/**
 * Gemini recibe los mismos datos AGREGADOS que el estudio del profesor (sin nombre, sin trazas, sin las notas del
 * profesor) y responde con el esquema del estudio: `resumen`, `fortalezas` (lo que hace bien), `dificultades` (lo
 * que le cuesta) y `recomendaciones` (el consejo). Si falla, tarda o se pasa (texto largo o que cuenta la
 * solución), el repaso se calcula solo con los datos ([repasoDeDatos]). Nunca lanza excepciones por Gemini.
 * [gemini] null: siempre sin IA (tests y servidores sin clave).
 */
class GeneradorRepasos(
    private val gemini: ClienteGemini?,
    private val tiempoMaximo: Duration = 15.seconds,
) {
    private val log = LoggerFactory.getLogger(GeneradorRepasos::class.java)

    suspend fun repasar(datos: AgregadosAlumno, creadoEn: String): Repaso {
        val texto = gemini?.generarConTiempoMaximo(
            INSTRUCCION_DE_SISTEMA, "TUS DATOS:\n" + jsonBonito.encodeToString(datos), FormatoRespuesta.ESTUDIO, tiempoMaximo, log,
        )
        if (texto != null) {
            val c = leer(texto)
            val motivo = if (c == null) "la respuesta no es el JSON esperado" else motivoParaDescartar(c)
            if (c != null && motivo == null) {
                return Repaso("gemini", c.resumen.trim(), c.fortalezas.map(String::trim), c.dificultades.map(String::trim), c.recomendaciones.first().trim(), creadoEn)
            }
            log.warn("Repaso de Gemini descartado ({}): se calcula con los datos.", motivo)
        }
        return repasoDeDatos(datos, creadoEn)
    }

    private fun leer(texto: String): ContenidoEstudio? = try {
        jsonApi.decodeFromString<ContenidoEstudio>(texto)
    } catch (e: IllegalArgumentException) { // incluye SerializationException
        null
    }

    companion object {
        val INSTRUCCION_DE_SISTEMA = """
            Eres el ayudante de "Cocina de Programación", donde chicos y chicas de unos 12 años aprenden a programar
            dando órdenes a un robot cocinero. El ALUMNO ha pulsado «Revisar mis tareas»: quiere saber qué hace bien
            y qué le cuesta. Le hablas a él, de TÚ, con frases cortas y palabras sencillas. Amable pero sincero.

            Recibes sus datos AGREGADOS: misiones intentadas y resueltas ("porReceta", con "titulo"), sus fallos más
            repetidos ("porPaso", con el "mensaje" del robot) y, para cada uno, las órdenes que dio hasta fallar
            ("ejemplosDeFallo": la que falla lleva ✗). Compara los ejemplos para ver qué hace siempre antes de fallar.

            REGLAS:
            - Básate SOLO en los datos. No inventes misiones, fallos ni cosas que haya hecho.
            - NUNCA le des la solución: ni la lista de órdenes correcta, ni qué orden poner, quitar o cambiar de sitio,
              ni más de dos nombres de órdenes en una misma frase. Que tenga que pensar.
            - «lo que te cuesta»: describe lo que le pasa (qué intenta hacer y qué le dice el robot), no cómo
              arreglarlo. Ejemplo: «En «Cortar una patata» intentas cortar con la patata todavía en la mano.»
            - «lo que haces bien»: cosas concretas de los datos (misiones resueltas, órdenes que da bien antes de
              fallar). Nada de elogios vacíos como «eres muy listo».
            - El consejo es UNA idea para pensar, mejor como pregunta («¿Qué tiene que tener el cocinero en la mano
              para poder cortar?»), sin la respuesta.
            - Nombra las misiones por su "titulo". Sin emojis.
            - Si tiene menos de 3 intentos, díselo («Todavía has jugado poco…») y no busques patrones.

            FORMATO (JSON, en español):
            - "resumen": una o dos frases sobre cómo va, como mucho 300 caracteres.
            - "fortalezas": LO QUE HACES BIEN, de 0 a 3 frases.
            - "dificultades": LO QUE TE CUESTA, de 0 a 3 frases.
            - "recomendaciones": exactamente 1 frase, el consejo.
        """.trimIndent()

        /** Por qué el repaso de Gemini no vale, o null si vale. */
        fun motivoParaDescartar(c: ContenidoEstudio): String? {
            val textos = listOf(c.resumen) + c.fortalezas + c.dificultades + c.recomendaciones
            return when {
                c.resumen.isBlank() -> "el resumen está vacío"
                c.resumen.length > MAX_LONGITUD_RESUMEN_REPASO -> "el resumen es demasiado largo"
                c.recomendaciones.size != 1 || c.recomendaciones.single().isBlank() -> "tiene que haber exactamente un consejo"
                c.fortalezas.size > MAX_PUNTOS_REPASO || c.dificultades.size > MAX_PUNTOS_REPASO -> "más de $MAX_PUNTOS_REPASO puntos"
                textos.drop(1).any { it.length > MAX_LONGITUD_PUNTO_REPASO } -> "algún punto es demasiado largo"
                textos.any { '→' in it || '✗' in it } -> "copia los ejemplos de órdenes (eso es casi la solución)"
                textos.any { instruccionesNombradas(it, MUNDO_TORTILLA).size > MAX_INSTRUCCIONES_EN_REPASO } ->
                    "nombra demasiadas órdenes en una frase (sería dar la solución)"
                else -> null
            }
        }
    }
}

private fun veces(n: Int) = if (n == 1) "1 vez" else "$n veces"

/** Lo que le pasa en un fallo repetido, en segunda persona y con lo que dijo el robot. */
private fun teCuesta(p: CuentaPaso): String {
    val titulo = p.titulo ?: p.recetaId
    val dijo = p.mensaje?.trim()?.removeSuffix(".")?.let { " El robot te dice: «$it»" }.orEmpty()
    return "En «$titulo» te has atascado en el mismo sitio ${veces(p.veces)}.$dijo."
}

/** Repaso calculado solo con los datos: lo que se usa si Gemini no responde o responde mal. */
fun repasoDeDatos(datos: AgregadosAlumno, creadoEn: String): Repaso {
    val resumen = buildString {
        append("Has jugado ${datos.recetasIntentadas} misión(es) y has resuelto ${datos.recetasResueltas}.")
        if (datos.intentos < 3) append(" Todavía has jugado poco: sigue y tendrás un repaso más completo.")
    }
    val bien = datos.porReceta.filter { it.resuelta }.take(MAX_PUNTOS_REPASO).map {
        if (it.intentosHastaResolver == 1) "Resolviste «${it.titulo}» a la primera."
        else "Resolviste «${it.titulo}» en ${it.intentosHastaResolver} intentos: no te rendiste."
    }
    val cuesta = datos.porPaso.take(MAX_PUNTOS_REPASO).map(::teCuesta)
    val consejo = if (datos.porPaso.isEmpty()) {
        "Prueba la siguiente misión: ¿puedes resolverla a la primera?"
    } else {
        "Antes de cada orden, pregúntate: ¿dónde está el cocinero y qué lleva en las manos?"
    }
    return Repaso("datos", resumen, bien, cuesta, consejo, creadoEn)
}
