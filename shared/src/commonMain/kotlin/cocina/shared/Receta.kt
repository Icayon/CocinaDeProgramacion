package cocina.shared

import kotlinx.serialization.Serializable

/** Lo que tiene que cumplirse al terminar. Los campos que falten no se comprueban. */
@Serializable
data class Objetivo(
    val cazuelaMl: Int? = null,
    val vasoPosicion: PosicionVaso? = null,
    val manoPosicion: Lugar? = null,
)

@Serializable
data class Receta(
    val id: String,
    val titulo: String,
    val mundoInicial: Mundo = Mundo(),
    val objetivo: Objetivo = Objetivo(),
    /** Instrucciones que el alumno puede usar en esta receta. Por defecto, todas las básicas. */
    val instruccionesDisponibles: List<String> = Instrucciones.TODAS,
)
