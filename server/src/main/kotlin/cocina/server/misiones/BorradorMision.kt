package cocina.server.misiones

import kotlinx.serialization.Serializable

/**
 * Lo que escribe la IA (o una plantilla) para una misión personal: algo sencillo, sin condiciones `cuando`
 * ni JSON de nivel. El servidor lo convierte en un nivel como los de `levels/` ([ConversorMision]) y calcula
 * cada `cuando` simulando la solución. Se guarda tal cual para poder retocarlo.
 */
@Serializable
data class BorradorMision(
    val titulo: String = "",
    /** Lo que dice el chef al empezar (`chef.explicacion`). */
    val explicacion: String = "",
    /** `chef.analogia`, p. ej. "Receta = programa · Paso = instrucción". Puede ir vacía. */
    val analogia: String = "",
    /** Lo que dice el chef al terminar (`chef.fin`). */
    val fin: String = "",
    /** Cómo empieza la cocina: una de [PRESETS_INICIO]. */
    val inicio: String = INICIO_VACIA,
    val objetivo: ObjetivoBorrador = ObjetivoBorrador(),
    /** Acciones que se pueden usar (`instruccionesDisponibles`). Solo acciones, sin estructuras. */
    val acciones: List<String> = emptyList(),
    /** La secuencia correcta más corta, solo con acciones (sin bucles ni condiciones). */
    val solucion: List<PasoBorrador> = emptyList(),
    val subobjetivos: List<SubobjetivoBorrador> = emptyList(),
)

/** Los campos de `ObjetivoTortilla` que puede pedir una misión personal. Los que faltan no se comprueban. */
@Serializable
data class ObjetivoBorrador(
    val patatasCortadas: Boolean? = null,
    val huevosBatidos: Boolean? = null,
    val neveraCerrada: Boolean? = null,
    val fuegoEncendido: Boolean? = null,
    val aceiteEnSarten: Boolean? = null,
    val patatasDoradas: Boolean? = null,
    val tortillaVolteada: Boolean? = null,
    val tortillaLista: Boolean? = null,
    val racionesServidas: Int? = null,
    val sinCharcos: Boolean? = null,
    val manosVacias: Boolean? = null,
    val salEnTortilla: Boolean? = null,
) {
    val vacio: Boolean
        get() = listOf(
            patatasCortadas, huevosBatidos, neveraCerrada, fuegoEncendido, aceiteEnSarten, patatasDoradas,
            tortillaVolteada, tortillaLista, racionesServidas, sinCharcos, manosVacias, salEnTortilla,
        ).all { it == null }
}

/** Un paso de la solución: una acción con sus argumentos (`lugar`, `objeto` o `segundos`). */
@Serializable
data class PasoBorrador(
    val nombre: String = "",
    val lugar: String? = null,
    val objeto: String? = null,
    val segundos: Int? = null,
)

/**
 * Un paso de la comanda. [trasPaso] (desde 1) es el paso de la solución tras el que queda hecho: el servidor
 * calcula su `cuando` con lo que cambia en la cocina en ese paso.
 */
@Serializable
data class SubobjetivoBorrador(
    val texto: String = "",
    /** Lo que se ve bajo el paso actual en la comanda. Puede ir vacía. */
    val ayuda: String = "",
    /** Lo que dice la rata si el alumno falla en este paso. */
    val consejo: String = "",
    /** Escondido en la comanda (la rata sí lo usa para aconsejar). */
    val oculto: Boolean = false,
    val trasPaso: Int = 0,
)

const val INICIO_VACIA = "vacia"
const val INICIO_PATATAS_CORTADAS = "patatas_cortadas"
const val INICIO_HUEVOS_BATIDOS = "huevos_batidos"
const val INICIO_LISTA_PARA_COCINAR = "lista_para_cocinar"

/**
 * Cómo puede empezar la cocina (`mundoInicial`), en JSON:
 * - vacia: como pinche_1 (todo en su sitio: patatas en la despensa, huevos en la nevera…).
 * - patatas_cortadas: como pinche_2 (las patatas ya cortadas en la encimera).
 * - huevos_batidos: como pinche_3 (patatas cortadas y huevos batidos en el bol de la encimera).
 * - lista_para_cocinar: como pinche_3 y con la sal ya echada en el bol.
 */
val PRESETS_INICIO: Map<String, String> = linkedMapOf(
    INICIO_VACIA to "{}",
    INICIO_PATATAS_CORTADAS to """{"patatas":{"posicion":"encimera","cortadas":true}}""",
    INICIO_HUEVOS_BATIDOS to """{"patatas":{"posicion":"encimera","cortadas":true},"huevos":{"posicion":"usado"},""" +
        """"cuenco":{"posicion":"encimera","batido":true}}""",
    INICIO_LISTA_PARA_COCINAR to """{"patatas":{"posicion":"encimera","cortadas":true},"huevos":{"posicion":"usado"},""" +
        """"cuenco":{"posicion":"encimera","batido":true,"sal":true}}""",
)
