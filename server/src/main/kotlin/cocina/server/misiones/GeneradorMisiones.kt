package cocina.server.misiones

import cocina.server.plugins.jsonApi
import cocina.server.profesor.AgregadosAlumno
import cocina.server.recetas.CatalogoRecetas
import cocina.server.tutor.ClienteGemini
import cocina.server.tutor.FormatoRespuesta
import cocina.server.tutor.generarConTiempoMaximo
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Cómo ha ido pedir una misión. */
sealed interface ResultadoMision {
    /** [conIa]: la ha hecho Gemini (false: plantilla sin IA). */
    data class Hecha(val borrador: BorradorMision, val mision: MisionConvertida, val conIa: Boolean) : ResultadoMision

    /** Gemini no responde (o tarda demasiado) y no hay plantilla para este caso. */
    data object SinIa : ResultadoMision

    /** Gemini ha respondido, pero ni corrigiéndolo sale una misión válida. */
    data class NoValida(val motivo: String) : ResultadoMision
}

const val MENSAJE_SIN_IA = "La IA no está disponible ahora mismo: inténtalo de nuevo en unos minutos."

fun mensajeNoValida(motivo: String) =
    "No se ha podido hacer una misión que funcione ($motivo). Prueba a describirla de otra forma."

private val jsonBonito = Json { prettyPrint = true; encodeDefaults = true; explicitNulls = false }

/**
 * Misiones personales con Gemini. La IA devuelve un [BorradorMision]; el servidor lo convierte y lo valida
 * ([ConversorMision]). Si no vale, se le pide a Gemini que lo corrija con el error exacto (hasta
 * [reintentos] veces). Para «a partir del estudio», si Gemini no responde o no lo consigue, se usa una
 * plantilla ([Plantillas]).
 */
class GeneradorMisiones(
    private val gemini: ClienteGemini,
    private val catalogo: CatalogoRecetas,
    private val tiempoMaximo: Duration = 25.seconds,
    private val reintentos: Int = 3,
) {
    private val log = LoggerFactory.getLogger(GeneradorMisiones::class.java)

    /** Misión sobre lo que más falla el alumno. Nunca devuelve [ResultadoMision.SinIa]: hay plantillas. */
    suspend fun desdeEstudio(datos: AgregadosAlumno, id: String): ResultadoMision {
        val prompt = buildString {
            appendLine("MODO: misión a partir de los datos del alumno.")
            appendLine("Haz una misión CORTA (como mucho 15 pasos) que practique justo el tipo de paso en el que más falla.")
            appendLine("No cocines la tortilla entera: elige el «inicio» más cercano a ese paso y pide un objetivo pequeño")
            appendLine("(p. ej. solo patatasDoradas, o solo aceiteEnSarten y fuegoEncendido, o solo tortillaVolteada).")
            appendLine("Antes de devolverla, repasa la solución paso a paso: dónde está el cocinero, qué lleva en las manos")
            appendLine("(solo una cosa: suéltala antes de coger otra) y qué hay en la sartén.")
            appendLine("Si apenas hay fallos, una misión de repaso de secuencia.")
            appendLine()
            appendLine("MISIONES QUE YA HA JUGADO (numeroDePaso de los datos cuenta desde 1 en estas soluciones):")
            append(describirCatalogo())
            appendLine()
            appendLine("DATOS AGREGADOS DEL ALUMNO:")
            append(jsonBonito.encodeToString(AgregadosAlumno.serializer(), datos))
        }
        val conIa = pedir(prompt, id)
        if (conIa is ResultadoMision.Hecha) return conIa
        log.warn("Misión desde el estudio sin IA ({}): se usa una plantilla.", (conIa as? ResultadoMision.NoValida)?.motivo ?: "Gemini no responde")
        val plantilla = Plantillas.para(datos)
        return ResultadoMision.Hecha(plantilla, ConversorMision.convertir(plantilla, id), conIa = false)
    }

    /** Misión que describe el profesor con sus palabras. Necesita Gemini. */
    suspend fun desdeDescripcion(descripcion: String, id: String): ResultadoMision = pedir(
        buildString {
            appendLine("MODO: misión descrita por el profesor.")
            appendLine("Sigue lo que pide el profesor (lo que verá el alumno, las instrucciones y lo que tiene que hacer).")
            appendLine()
            appendLine("DESCRIPCIÓN DEL PROFESOR:")
            append(descripcion)
        },
        id,
    )

    /** El mismo borrador con los cambios que pide el profesor. Necesita Gemini. */
    suspend fun retocar(actual: BorradorMision, peticion: String, id: String): ResultadoMision = pedir(
        buildString {
            appendLine("MODO: retocar un borrador. Devuelve el borrador COMPLETO con los cambios que pide el profesor")
            appendLine("y deja igual todo lo demás.")
            appendLine()
            appendLine("BORRADOR ACTUAL:")
            appendLine(jsonBonito.encodeToString(BorradorMision.serializer(), actual))
            appendLine()
            appendLine("CAMBIOS QUE PIDE EL PROFESOR:")
            append(peticion)
        },
        id,
    )

    private suspend fun pedir(promptBase: String, id: String): ResultadoMision {
        var prompt = promptBase
        var ultimoMotivo: String? = null
        repeat(1 + reintentos) { intento ->
            val texto = gemini.generarConTiempoMaximo(INSTRUCCION_DE_SISTEMA, prompt, FormatoRespuesta.MISION, tiempoMaximo, log)
                ?: return if (ultimoMotivo == null) ResultadoMision.SinIa else ResultadoMision.NoValida(ultimoMotivo!!)
            val borrador = leer(texto)
            val motivo = if (borrador == null) {
                "la respuesta no es el JSON del borrador"
            } else {
                try {
                    return ResultadoMision.Hecha(borrador, ConversorMision.convertir(borrador, id), conIa = true)
                } catch (e: BorradorNoValido) {
                    e.message ?: "no es válido"
                }
            }
            log.warn("Borrador de misión de Gemini no válido (intento {}): {}", intento + 1, motivo)
            ultimoMotivo = motivo
            prompt = buildString {
                appendLine(promptBase)
                appendLine()
                appendLine("TU BORRADOR ANTERIOR:")
                appendLine(texto.trim())
                appendLine()
                append("Tu borrador falla: $motivo. Corrígelo y devuelve el borrador completo.")
            }
        }
        return ResultadoMision.NoValida(ultimoMotivo ?: "no es válido")
    }

    private fun leer(texto: String): BorradorMision? = try {
        val limpio = texto.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        jsonApi.decodeFromString(BorradorMision.serializer(), limpio)
    } catch (e: IllegalArgumentException) { // incluye SerializationException
        null
    }

    /** Las misiones de la tortilla del catálogo con su solución numerada, para entender los datos. */
    private fun describirCatalogo(): String = buildString {
        catalogo.todos.filter { it.tortilla != null }.forEach { n ->
            appendLine("- ${n.id} («${n.titulo}»):")
            n.solucion.instrucciones.forEachIndexed { i, b ->
                appendLine("    ${i + 1}. " + listOfNotNull(b.nombre, b.lugar, b.objeto, b.segundos?.toString()).joinToString(" "))
            }
        }
    }

    companion object {
        /** pinche_1_patata escrita como borrador: el ejemplo completo que recibe la IA. */
        val EJEMPLO = BorradorMision(
            titulo = "Cortar una patata",
            explicacion = "Un programa es una lista de instrucciones que se siguen una detrás de otra, en orden. El " +
                "cocinero es muy literal: no va solo a ningún sitio, no suelta nada si no se lo dices y solo puede " +
                "llevar una cosa en las manos.",
            analogia = "Receta = programa · Paso = instrucción",
            fin = "¡Patata cortada! Has dado las instrucciones una a una y en orden. Eso es una secuencia.",
            inicio = INICIO_VACIA,
            objetivo = ObjetivoBorrador(patatasCortadas = true, manosVacias = true),
            acciones = listOf("ir_a", "coger", "dejar", "cortar"),
            solucion = listOf(
                PasoBorrador("ir_a", lugar = "despensa"), PasoBorrador("coger", objeto = "patatas"),
                PasoBorrador("ir_a", lugar = "encimera"), PasoBorrador("dejar", lugar = "encimera"),
                PasoBorrador("coger", objeto = "cuchillo"), PasoBorrador("cortar"), PasoBorrador("dejar", lugar = "encimera"),
            ),
            subobjetivos = listOf(
                SubobjetivoBorrador("Ir a la despensa", "ve a la despensa", "Las patatas están en la despensa. El cocinero no va solo.", false, 1),
                SubobjetivoBorrador("Coger la patata", "coge las patatas", "Estando en la despensa, coge las patatas.", false, 2),
                SubobjetivoBorrador("Ir a la tabla de cortar", "", "La tabla de cortar está en la encimera.", true, 3),
                SubobjetivoBorrador("Dejar la patata", "", "Con la patata en la mano no se puede cortar: primero déjala en la encimera.", true, 4),
                SubobjetivoBorrador("Coger el cuchillo", "coge el cuchillo", "Para cortar hace falta el cuchillo, que está en la encimera.", false, 5),
                SubobjetivoBorrador("Cortar la patata", "corta las patatas", "Con la patata en la tabla y el cuchillo en la mano, corta.", false, 6),
                SubobjetivoBorrador("Dejar el cuchillo", "deja el cuchillo", "Un buen pinche no se queda con el cuchillo en la mano.", false, 7),
            ),
        )

        val INSTRUCCION_DE_SISTEMA: String = """
            Ayudas a un profesor de "Cocina de Programación" a crear misiones PERSONALES para un alumno de unos 12
            años que empieza a programar. El alumno da órdenes, una a una, a un cocinero robot MUY literal en una
            cocina. Tú no escribes niveles: devuelves un BORRADOR sencillo y el servidor lo comprueba simulando tu
            solución. Si tu solución no funciona en el simulador, la misión se rechaza.

            LA COCINA
            - Sitios (lugar): nevera, despensa, encimera, fogon, armario, mesa. El cocinero empieza en medio de la
              cocina, sin estar en ningún sitio, y SOLO actúa donde está: hay que mandarlo con ir_a.
            - Objetos (objeto): patatas (en la despensa), huevos (en la nevera, que está cerrada), aceite y sal (en
              la despensa), cuchillo (en la encimera, junto a la tabla de cortar), cuenco = el bol (en la encimera),
              plato (en el armario). La sartén está en el fogón.
            - Solo puede llevar UNA cosa en las manos.
            - Cada acción dura 1 segundo; con el fuego encendido, lo que hay en la sartén se va cocinando.

            ACCIONES Y LO QUE NECESITAN
            - ir_a {lugar}: va a ese sitio.
            - coger {objeto}: el objeto tiene que estar donde está el cocinero y las manos vacías. Los huevos, con la
              nevera abierta. El cuenco no se puede coger hasta que los huevos estén batidos.
            - dejar {lugar}: deja lo que lleva en el sitio donde está (lugar = ese mismo sitio). En la nevera, abierta.
            - abrir / cerrar: la nevera, estando en la nevera.
            - cortar: en la encimera, con las patatas DEJADAS en la encimera (no en la mano) y el cuchillo EN LA MANO.
            - batir: en la encimera, con los huevos DEJADOS en la encimera junto al bol (no en la mano) y el bol en la
              encimera. Los huevos pasan al bol.
            - echar {objeto}: aceite → en el fogón, con la botella en la mano: va a la sartén (la botella sigue en la
              mano). sal → en la encimera, con el salero en la mano y el huevo ya batido en el bol: va al bol.
              patatas → en el fogón, cortadas, en la mano y con aceite en la sartén. huevos → en el fogón con el bol
              en la mano y las patatas ya doradas. Echar fuera de su sitio lo tira al suelo (error).
            - encender_fuego / apagar_fuego: en el fogón.
            - esperar {segundos}: de 1 a 15. Las patatas se doran con 6 segundos al fuego desde que se echan (la propia
              acción de echar cuenta 1: "esperar 5" justo después basta) y se queman a los 12.
            - remover: en el fogón con patatas en la sartén: las fríe un segundo más.
            - dar_la_vuelta: en el fogón, con un plato en la mano y el huevo cuajado (4 segundos al fuego).
            - emplatar / servir / limpiar: casi nunca hacen falta en una misión personal.

            CÓMO EMPIEZA LA COCINA (inicio)
            - "vacia": todo en su sitio (patatas sin cortar en la despensa, huevos en la nevera…).
            - "patatas_cortadas": las patatas ya cortadas en la encimera.
            - "huevos_batidos": patatas cortadas en la encimera y huevos batidos en el bol de la encimera.
            - "lista_para_cocinar": como "huevos_batidos" y con la sal ya echada en el bol.

            OBJETIVO: lo que tiene que cumplirse al terminar. Pon SOLO los campos que pide la misión (los demás, no los
            escribas): patatasCortadas, huevosBatidos, neveraCerrada, fuegoEncendido (false = acabar apagado),
            aceiteEnSarten, patatasDoradas, tortillaVolteada, tortillaLista, racionesServidas (número), sinCharcos,
            manosVacias, salEnTortilla. No puede cumplirse ya al empezar.

            EL BORRADOR
            - acciones: las acciones que puede usar el alumno (solo nombres de la lista de arriba; nada de bucles ni
              condiciones). Incluye todas las que usa la solución.
            - solucion: la secuencia correcta MÁS CORTA, como mucho 40 pasos, solo acciones sueltas.
            - subobjetivos: los pasos de la comanda, en orden. "trasPaso" es el número (desde 1) del paso de la
              solución tras el que queda hecho. El servidor calcula cuándo está hecho con lo que cambia en la cocina en
              ese paso. El último visible tiene que ser el último paso de la solución. "oculto": true para los pasos
              que el alumno tiene que descubrir solo; su "consejo" explica qué hacer cuando se atasca.
            - Si la misión sale de los datos del alumno, céntrate en el tipo de paso en el que más falla (por ejemplo,
              cortar con la patata en la mano, coger con las manos ocupadas o hacer algo lejos de su sitio) y haz que
              ese paso sea visible y tenga un buen consejo.

            ESTILO: todo en español, para niños de 12 años, frases cortas. La "explicacion" cuenta la idea y el reto,
            pero NO da la solución paso a paso (salvo que el profesor lo pida). "consejo": una o dos frases que
            ayudan sin hacer todo el trabajo. Título de pocas palabras.

            EJEMPLO COMPLETO (la misión "Cortar una patata"):
        """.trimIndent() + "\n" + jsonBonito.encodeToString(BorradorMision.serializer(), EJEMPLO)
    }
}
