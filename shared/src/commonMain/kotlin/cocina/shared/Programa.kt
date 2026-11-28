package cocina.shared

import kotlinx.serialization.Serializable

/**
 * Una instrucción del programa del alumno.
 * El nombre y el destino van como texto para poder responder "no entiendo esa instrucción"
 * en vez de fallar al leer el JSON.
 */
@Serializable
data class Instruccion(
    val nombre: String,
    /** Solo para `moverMano`: reposo, vaso, cazuela o mesa. */
    val destino: String? = null,
    /** Solo para `esperar`. */
    val segundos: Int? = null,
)

@Serializable
data class Programa(
    val instrucciones: List<Instruccion>,
)

/** Nombres de las instrucciones básicas que entiende el robot. */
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
