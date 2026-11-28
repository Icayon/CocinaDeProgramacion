package cocina.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TipoError {
    @SerialName("instruccion_desconocida") INSTRUCCION_DESCONOCIDA,
    @SerialName("precondicion_no_cumplida") PRECONDICION_NO_CUMPLIDA,
    @SerialName("vaso_derramado") VASO_DERRAMADO,
    @SerialName("vaso_roto") VASO_ROTO,
    @SerialName("objetivo_no_cumplido") OBJETIVO_NO_CUMPLIDO,
    // Mundo "tortilla"
    @SerialName("lugar_equivocado") LUGAR_EQUIVOCADO,
    @SerialName("manos_ocupadas") MANOS_OCUPADAS,
    @SerialName("objeto_no_disponible") OBJETO_NO_DISPONIBLE,
    @SerialName("comida_quemada") COMIDA_QUEMADA,
    @SerialName("tortilla_rota") TORTILLA_ROTA,
    @SerialName("bucle_sin_fin") BUCLE_SIN_FIN,
}

/**
 * Un fallo con un mensaje corto para el alumno. `paso` es el índice del paso y `ruta` la del bloque
 * en el programa (los dos null si es del final, como `objetivo_no_cumplido`).
 */
@Serializable
data class ErrorSimulacion(
    val tipo: TipoError,
    val mensaje: String,
    val paso: Int? = null,
    val ruta: List<Int>? = null,
    /**
     * Solo en `objetivo_no_cumplido` cuando la receta sale bien pero no se han usado las estructuras que
     * pide la misión (`estructurasObligatorias`): las que faltan, p. ej. `["repetir_hasta"]`.
     */
    val estructurasQueFaltan: List<String>? = null,
)

/**
 * Un paso de la ejecución.
 * - `ruta`: dónde está el bloque en el programa. `[2, 0]` es el primer bloque dentro del tercero.
 *   Dentro de una receta guardada, la ruta es la del bloque dentro de su `aprender`.
 * - `vuelta`: dentro de un bucle, la vuelta del bucle más interior (desde 1).
 * - `llamada`: si el paso viene de una receta guardada, la ruta del `usar_receta` que la ha llamado.
 * - `resultado`: en los pasos que comprueban la condición de un `si` o un `repetir_hasta`.
 * - `instruccion`: el bloque, sin su `cuerpo`.
 */
@Serializable
data class PasoDe<M>(
    val indice: Int,
    val instruccion: Instruccion,
    val antes: M,
    val despues: M,
    val error: ErrorSimulacion? = null,
    val ruta: List<Int> = emptyList(),
    val vuelta: Int? = null,
    val llamada: List<Int>? = null,
    val resultado: Boolean? = null,
)

/** Resultado de ejecutar un programa: lo que necesita la web para animar y el servidor para validar. */
@Serializable
data class TrazaDe<M>(
    val recetaId: String,
    val pasos: List<PasoDe<M>>,
    val mundoFinal: M,
    val objetivoCumplido: Boolean,
    /** El error que paró la ejecución, o `objetivo_no_cumplido`. Null si todo ha ido bien. */
    val error: ErrorSimulacion? = null,
)

/** Mundo del vaso. */
typealias Paso = PasoDe<Mundo>
typealias Traza = TrazaDe<Mundo>

/** Mundo de la tortilla. */
typealias PasoTortilla = PasoDe<Cocina>
typealias TrazaTortilla = TrazaDe<Cocina>
