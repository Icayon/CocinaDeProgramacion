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

/** Puntos como mucho en «lo que hace bien»; «otros fallos» van aparte del fallo principal (el resumen). */
const val MAX_ELEMENTOS_ESTUDIO = 3
const val MAX_OTROS_FALLOS = 2
/** Una sola recomendación, concreta, para ese alumno. */
const val MAX_RECOMENDACIONES = 1
const val MAX_LONGITUD_ELEMENTO = 240
const val MAX_LONGITUD_RESUMEN = 450

/** Lo que escribe Gemini en lugar del nombre del alumno (nunca se le envía): el servidor lo cambia por el nombre. */
const val MARCA_ALUMNO = "{alumno}"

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

            Escribes un informe SERIO y CORTO para el profesor, en lenguaje natural, como lo diría un profesor que
            ha mirado los intentos: qué hace mal el alumno y CÓMO lo hace (el patrón), qué hace bien y UNA
            recomendación. Nada de relleno, elogios genéricos, ánimos, exclamaciones ni emojis.

            Ejemplo del estilo que se busca (los datos serán otros):
              resumen: "{alumno} falla al cortar la patata: nunca deja la patata en la tabla antes de coger el
                        cuchillo; siempre intenta coger el cuchillo con la patata todavía en la mano."
              fortalezas: ["Va a la despensa y coge la patata sin problemas.", "Resolvió «Batir los huevos» a la primera."]
              recomendaciones: ["Podrías pedirle que, antes de coger una herramienta, diga en voz alta qué lleva en la mano."]

            CÓMO LEER LOS DATOS:
            - "ejemplosDeFallo": por cada fallo repetido, las órdenes que dio el alumno en sus intentos, en orden,
              hasta la que falla (marcada con ✗), y el "mensaje" del simulador. Compara los ejemplos entre sí para
              ver el PATRÓN: qué hace siempre antes de fallar, qué se salta, en qué orden lo hace. Usa "siempre" o
              "nunca" solo si TODOS los ejemplos lo muestran; si no, "a veces" o "en 2 de 3 intentos".
            - Las órdenes anteriores a la ✗ las hace bien: sirven para «fortalezas» si se repiten.
            - "porReceta": misiones resueltas (y en cuántos intentos) → «fortalezas».
            - "porPaso": cuántas veces falla en cada sitio.

            REGLAS:
            - Básate SOLO en los datos. No inventes nada: ni fallos, ni misiones, ni causas, ni intenciones.
              Si algo no está en los datos, no lo digas. No juzgues su capacidad ni le pongas etiquetas.
            - Describe HECHOS, no valoraciones: nada de «persistencia», «eficiente», «buen dominio», «se esfuerza»,
              ni «frecuentemente» sin decir cuántas veces. Cada frase de «lo que hace bien» dice qué misión resolvió
              (y en cuántos intentos) o qué órdenes da bien antes de fallar.
            - Escribe {alumno} donde iría el nombre del alumno (no lo sabes; el servidor lo pondrá).
            - Nombra las misiones por su "titulo", nunca por el identificador.
            - Si hay menos de 3 intentos, dilo («Pocos datos todavía») y no busques patrones.
            - El profesor es quien decide: las recomendaciones son OPCIONES que puede considerar, no órdenes.
              Da UNA, concreta para ese fallo ("Podrías...", "Una opción es..."), nunca algo genérico como
              «practicar más».
            - Tipos de error: vaso_derramado (inclinó el vaso fuera de la cazuela), vaso_roto (soltó el vaso
              levantado), precondicion_no_cumplida (hizo algo sin lo que necesitaba antes),
              objetivo_no_cumplido (terminó sin cumplir el objetivo, o sin usar la estructura que pide la misión),
              instruccion_desconocida. En la cocina de la tortilla: lugar_equivocado (hizo algo lejos de su
              sitio), manos_ocupadas, objeto_no_disponible, comida_quemada (se pasó de tiempo), tortilla_rota (le
              dio la vuelta antes de cuajar) y bucle_sin_fin. "bloque" ("6.1") dice qué bloque falla.

            FORMATO (en español):
            - "resumen": LO QUE FALLA, el fallo principal y su patrón, empezando por "{alumno} falla…". Una o dos
              frases, como mucho 450 caracteres. Si no tiene fallos repetidos, dilo así.
            - "dificultades": OTROS fallos repetidos, con el mismo estilo; de 0 a 2 frases.
            - "fortalezas": LO QUE HACE BIEN; de 0 a 3 frases cortas.
            - "recomendaciones": exactamente 1 frase.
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
                c.dificultades.size > MAX_OTROS_FALLOS -> "hay más de $MAX_OTROS_FALLOS fallos aparte del principal"
                c.fortalezas.size > MAX_ELEMENTOS_ESTUDIO -> "lo que hace bien tiene más de $MAX_ELEMENTOS_ESTUDIO puntos"
                c.recomendaciones.size > MAX_RECOMENDACIONES -> "hay más de $MAX_RECOMENDACIONES recomendación"
                elementos.any { it.length > MAX_LONGITUD_ELEMENTO } -> "algún elemento es demasiado largo"
                (elementos + c.resumen).any { '!' in it || '¡' in it } -> "no es un tono serio (exclamaciones)"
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
    fun fallo(p: CuentaPaso): String {
        val titulo = p.titulo ?: titulos[p.recetaId] ?: p.recetaId
        val donde = p.bloque?.let { ", bloque $it" } ?: p.numeroDePaso?.let { ", paso $it" } ?: ", al final"
        val que = p.mensaje?.trim()?.removeSuffix(".")?.let { "«$it»" } ?: (NOMBRE_DEL_ERROR[p.tipoError] ?: p.tipoError)
        val ejemplo = datos.ejemplosDeFallo.firstOrNull { it.recetaId == p.recetaId && it.bloque == p.bloque }?.ordenes?.firstOrNull()
        val como = ejemplo?.let { " Por ejemplo: ${it.joinToString(" → ")}." }.orEmpty()
        return "en «$titulo»$donde: $que (${veces(p.veces)}).$como"
    }
    val principal = datos.porPaso.firstOrNull()
    val resumen = when {
        principal == null -> "$MARCA_ALUMNO no tiene fallos repetidos: ${datos.recetasResueltas} de ${datos.recetasIntentadas} misión(es) resueltas."
        else -> "$MARCA_ALUMNO falla ${fallo(principal)}"
    } + if (datos.intentos < 3) " Pocos datos todavía." else ""
    val dificultades = datos.porPaso.drop(1).take(MAX_OTROS_FALLOS).map { "También falla ${fallo(it)}" }
    val fortalezas = datos.porReceta.filter { it.resuelta }.take(MAX_ELEMENTOS_ESTUDIO).map {
        val enCuantos = if (it.intentosHastaResolver == 1) "a la primera" else "en ${it.intentosHastaResolver} intentos"
        "Resuelve «${it.titulo}» $enCuantos."
    }
    val recomendaciones = buildList {
        principal?.let { p ->
            val titulo = p.titulo ?: titulos[p.recetaId] ?: p.recetaId
            val donde = p.bloque?.let { " hasta el bloque $it" }.orEmpty()
            add("Podrías ver con $MARCA_ALUMNO la repetición de su último intento en «$titulo»$donde y preguntarle qué tiene que estar listo antes de esa orden.")
        }
        datos.porConcepto.take(2).forEach { c -> OPCION_POR_CONCEPTO[c.clave]?.let(::add) }
        if (datos.fallos > 0) add("Podrías repetir juntos la animación de su último intento fallido, paso a paso.")
        if (datos.pistasRecibidas >= 3 && datos.recetasResueltas < datos.recetasIntentadas) {
            add("Una opción es darle una instrucción para el tutor que se adapte a cómo aprende.")
        }
    }.take(MAX_RECOMENDACIONES).ifEmpty { listOf("Podrías proponerle la siguiente misión.") }
    return ContenidoEstudio(resumen, dificultades, fortalezas, recomendaciones)
}

/**
 * Pone el nombre del alumno donde Gemini (o el estudio sin IA) ha escrito [MARCA_ALUMNO]. También cambia un
 * «El alumno» inicial, por si Gemini no ha usado la marca. El nombre nunca se envía a Gemini.
 */
fun ContenidoEstudio.conNombre(nombre: String): ContenidoEstudio {
    val n = nombre.trim().split(" ").firstOrNull()?.takeIf { it.isNotEmpty() } ?: "El alumno"
    fun f(t: String) = t.replace(MARCA_ALUMNO, n)
        .replace(Regex("^(El alumno|La alumna|el alumno|la alumna)\\b"), n)
    return ContenidoEstudio(f(resumen), dificultades.map(::f), fortalezas.map(::f), recomendaciones.map(::f))
}
