package cocina.server.profesor

import cocina.server.plugins.jsonApi
import cocina.server.tutor.ClienteGemini
import cocina.server.tutor.FormatoRespuesta
import cocina.server.tutor.generarConTiempoMaximo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Lo que dice un estudio, venga de Gemini o de los datos. */
@Serializable
data class ContenidoEstudio(
    val resumen: String = "",
    val dificultades: List<String> = emptyList(),
    val fortalezas: List<String> = emptyList(),
    val recomendaciones: List<String> = emptyList(),
)

data class EstudioGenerado(val contenido: ContenidoEstudio, val origen: OrigenEstudio)

const val MAX_ELEMENTOS_ESTUDIO = 6
const val MAX_LONGITUD_ELEMENTO = 300
const val MAX_LONGITUD_RESUMEN = 600

private val jsonBonito = Json { prettyPrint = true; encodeDefaults = true; explicitNulls = false }

/**
 * Estudio de un alumno para su profesor. Gemini recibe solo los datos AGREGADOS ([AgregadosAlumno]) y
 * devuelve `{resumen, dificultades, fortalezas, recomendaciones}`. La IA ayuda al profesor a decidir:
 * las recomendaciones son opciones, no órdenes. Si Gemini falla, tarda o responde mal, el estudio se
 * calcula solo con los datos ([estudioDeDatos]). Nunca lanza excepciones por culpa de Gemini.
 */
class GeneradorEstudios(
    private val gemini: ClienteGemini,
    private val tiempoMaximo: Duration = 10.seconds,
) {
    private val log = LoggerFactory.getLogger(GeneradorEstudios::class.java)

    suspend fun estudiar(datos: AgregadosAlumno): EstudioGenerado {
        val texto = gemini.generarConTiempoMaximo(
            INSTRUCCION_DE_SISTEMA, construirPrompt(datos), FormatoRespuesta.ESTUDIO, tiempoMaximo, log,
        )
        if (texto != null) {
            val contenido = leer(texto)?.let(::limpiar)
            val motivo = if (contenido == null) "la respuesta no es el JSON esperado" else motivoParaDescartar(contenido)
            if (contenido != null && motivo == null) return EstudioGenerado(contenido, OrigenEstudio.GEMINI)
            log.warn("Estudio de Gemini descartado ({}): se calcula con los datos.", motivo)
        }
        return EstudioGenerado(estudioDeDatos(datos), OrigenEstudio.DATOS)
    }

    private fun leer(texto: String): ContenidoEstudio? = try {
        jsonApi.decodeFromString<ContenidoEstudio>(texto)
    } catch (e: IllegalArgumentException) { // incluye SerializationException
        null
    }

    private fun limpiar(c: ContenidoEstudio) = ContenidoEstudio(
        resumen = c.resumen.trim(),
        dificultades = c.dificultades.map { it.trim() }.filter { it.isNotEmpty() },
        fortalezas = c.fortalezas.map { it.trim() }.filter { it.isNotEmpty() },
        recomendaciones = c.recomendaciones.map { it.trim() }.filter { it.isNotEmpty() },
    )

    companion object {
        val INSTRUCCION_DE_SISTEMA = """
            Ayudas a un profesor de "Cocina de Programación", donde alumnos que empiezan a programar dan
            instrucciones a un robot cocinero. Recibes datos AGREGADOS de un alumno: sus intentos, sus fallos
            por tipo de error, paso, concepto y receta, y las pistas que ha recibido.

            REGLAS:
            - Básate SOLO en los datos. No inventes nada que no esté en ellos.
            - El profesor es quien decide. Las recomendaciones son OPCIONES que puede considerar
              ("Podrías...", "Una opción es..."), nunca órdenes.
            - No pongas etiquetas al alumno ni juzgues su capacidad: habla de lo que hace, no de cómo es.
            - Los pasos se cuentan desde 1 ("numeroDePaso").
            - Tipos de error: vaso_derramado (inclinó el vaso fuera de la cazuela), vaso_roto (soltó el vaso
              levantado), precondicion_no_cumplida (hizo algo sin lo que necesitaba antes),
              objetivo_no_cumplido (terminó sin cumplir el objetivo, o sin usar la estructura que pide la misión),
              instruccion_desconocida. En la cocina de la tortilla: lugar_equivocado (hizo algo lejos de su
              sitio), manos_ocupadas, objeto_no_disponible, comida_quemada (se pasó de tiempo), tortilla_rota (le
              dio la vuelta antes de cuajar) y bucle_sin_fin. "bloque" ("6.1") dice qué bloque falla.

            ESTILO: en español, claro y breve. "resumen": dos o tres frases. "dificultades", "fortalezas" y
            "recomendaciones": de 1 a 4 elementos cada una, una frase por elemento.
            Responde solo con JSON: {"resumen": "...", "dificultades": [...], "fortalezas": [...], "recomendaciones": [...]}.
        """.trimIndent()

        fun construirPrompt(datos: AgregadosAlumno): String =
            "DATOS AGREGADOS DEL ALUMNO:\n" + jsonBonito.encodeToString(datos)

        /** Por qué el estudio de Gemini no vale, o null si vale. */
        fun motivoParaDescartar(c: ContenidoEstudio): String? {
            val listas = listOf(c.dificultades, c.fortalezas, c.recomendaciones)
            val elementos = listas.flatten()
            return when {
                c.resumen.isBlank() -> "el resumen está vacío"
                c.resumen.length > MAX_LONGITUD_RESUMEN -> "el resumen es demasiado largo"
                c.recomendaciones.none { it.isNotBlank() } -> "no hay recomendaciones"
                listas.any { it.size > MAX_ELEMENTOS_ESTUDIO } -> "alguna lista tiene más de $MAX_ELEMENTOS_ESTUDIO elementos"
                elementos.any { it.length > MAX_LONGITUD_ELEMENTO } -> "algún elemento es demasiado largo"
                else -> null
            }
        }
    }
}

// ── Estudio de respaldo, sin IA ───────────────────────────────────────────────────────────────

private val NOMBRE_DEL_ERROR = mapOf(
    "vaso_derramado" to "derrama el agua",
    "vaso_roto" to "rompe el vaso",
    "precondicion_no_cumplida" to "hace una instrucción sin lo que necesita antes",
    "objetivo_no_cumplido" to "termina sin cumplir el objetivo",
    "instruccion_desconocida" to "usa una instrucción que el robot no entiende",
    "lugar_equivocado" to "hace una acción lejos de su sitio",
    "manos_ocupadas" to "intenta coger algo con las manos ocupadas",
    "objeto_no_disponible" to "usa algo que no tiene a mano",
    "comida_quemada" to "deja que se queme la comida",
    "tortilla_rota" to "da la vuelta a la tortilla antes de que cuaje",
    "bucle_sin_fin" to "hace un bucle que no termina",
)

private val OPCION_POR_CONCEPTO = mapOf(
    "secuencia" to "Podrías pedirle que diga en voz alta el orden de los pasos antes de ejecutar el programa.",
    "precondiciones" to "Podrías preguntarle qué tiene que estar preparado antes de cada instrucción " +
        "(por ejemplo, antes de soltar o inclinar el vaso).",
    "programa" to "Podrías pedirle que diga dónde está el cocinero antes de cada acción: hace las cosas justo donde está.",
    "bucle" to "Podrías preguntarle cuándo tiene que parar de repetirse algo y qué condición lo dice.",
    "condicion" to "Podrías pedirle que explique qué comprueba el cocinero antes de hacer algo y qué pasa si no se cumple.",
    "funcion" to "Podrías pedirle que busque los trozos del programa que se repiten y les ponga un nombre.",
)

private fun veces(n: Int) = if (n == 1) "1 vez" else "$n veces"

/** Estudio calculado solo con los datos: lo que se usa si Gemini no responde o responde mal. */
fun estudioDeDatos(datos: AgregadosAlumno): ContenidoEstudio {
    val titulos = datos.porReceta.associate { it.recetaId to it.titulo }
    val resumen = buildString {
        append("Ha hecho ${datos.intentos} intentos en ${datos.recetasIntentadas} receta(s) ")
        append("y ha resuelto ${datos.recetasResueltas}. Tiene ${datos.fallos} fallos")
        append(if (datos.pistasRecibidas > 0) " y ha recibido ${datos.pistasRecibidas} pistas." else ".")
    }
    val dificultades = datos.porPaso.take(3).map { p ->
        val que = NOMBRE_DEL_ERROR[p.tipoError] ?: p.tipoError
        val donde = p.bloque?.let { "en el bloque $it" } ?: p.numeroDePaso?.let { "en el paso $it" } ?: "al final"
        "${que.replaceFirstChar { it.uppercase() }} ${veces(p.veces)} $donde de «${titulos[p.recetaId] ?: p.recetaId}»."
    }
    val fortalezas = datos.porReceta.filter { it.resuelta }.map {
        "Ha resuelto «${it.titulo}» en ${it.intentosHastaResolver} intento(s)."
    }.ifEmpty {
        datos.porReceta.maxByOrNull { it.intentos }
            ?.let { listOf("Ha practicado: lleva ${it.intentos} intento(s) en «${it.titulo}».") }
            .orEmpty()
    }
    val recomendaciones = buildList {
        datos.porConcepto.take(2).forEach { c -> OPCION_POR_CONCEPTO[c.clave]?.let(::add) }
        if (datos.fallos > 0) add("Podrías repetir juntos la animación de su último intento fallido, paso a paso.")
        if (datos.pistasRecibidas >= 3 && datos.recetasResueltas < datos.recetasIntentadas) {
            add("Una opción es darle una instrucción para el tutor que se adapte a cómo aprende.")
        }
    }.ifEmpty { listOf("Podrías proponerle la siguiente receta.") }
    return ContenidoEstudio(resumen, dificultades, fortalezas, recomendaciones)
}
