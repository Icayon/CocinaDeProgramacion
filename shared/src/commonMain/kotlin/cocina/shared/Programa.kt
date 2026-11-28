package cocina.shared

import kotlinx.serialization.Serializable

/**
 * Un bloque del programa del alumno: una instrucción o, en el mundo "tortilla", un bloque con estructura.
 * El nombre y los argumentos van como texto para poder responder "no entiendo esa instrucción"
 * en vez de fallar al leer el JSON. Cada bloque usa solo los campos que necesita.
 */
@Serializable
data class Instruccion(
    val nombre: String,
    /** Solo para `moverMano` (mundo vaso): reposo, vaso, cazuela o mesa. */
    val destino: String? = null,
    /** Solo para `esperar`. */
    val segundos: Int? = null,
    /** `ir_a` y `dejar` (tortilla): nevera, despensa, encimera, fogon, armario o mesa. */
    val lugar: String? = null,
    /** `coger`, `echar` y la condición `tengo_objeto` (tortilla). */
    val objeto: String? = null,
    /** Solo para `repetir`: de 1 a 10. */
    val veces: Int? = null,
    /** `repetir_hasta` y `si`: una de [Condiciones.TODAS]. */
    val condicion: String? = null,
    /** `repetir_hasta` y `si`: true para darle la vuelta a la condición («si no …»). */
    val negada: Boolean? = null,
    /** `repetir`, `repetir_hasta`, `si` y `aprender`: los bloques de dentro. */
    val cuerpo: List<Instruccion>? = null,
    /** `aprender` y `usar_receta`: nombre de la receta guardada (la función). */
    val receta: String? = null,
)

@Serializable
data class Programa(
    val instrucciones: List<Instruccion>,
)

/** Nombres de las instrucciones básicas que entiende el robot (mundo vaso). */
object Instrucciones {
    const val MOVER_MANO = "moverMano"
    const val ABRIR_MANO = "abrirMano"
    const val CERRAR_MANO = "cerrarMano"
    const val LEVANTAR_MANO = "levantarMano"
    const val BAJAR_MANO = "bajarMano"
    const val INCLINAR_MANO = "inclinarMano"
    const val ENDEREZAR_MANO = "enderezarMano"
    const val ESPERAR = "esperar"

    val TODAS = listOf(
        MOVER_MANO, ABRIR_MANO, CERRAR_MANO, LEVANTAR_MANO,
        BAJAR_MANO, INCLINAR_MANO, ENDEREZAR_MANO, ESPERAR,
    )
}
