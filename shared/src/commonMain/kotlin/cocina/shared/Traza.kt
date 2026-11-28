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
}

/** Un fallo con un mensaje corto para el alumno. `paso` es el índice del paso (null si es del final). */
@Serializable
data class ErrorSimulacion(
    val tipo: TipoError,
    val mensaje: String,
    val paso: Int? = null,
)

@Serializable
data class Paso(
    val indice: Int,
    val instruccion: Instruccion,
    val antes: Mundo,
    val despues: Mundo,
    val error: ErrorSimulacion? = null,
)

/** Resultado de ejecutar un programa: lo que necesita la web para animar y el servidor para validar. */
@Serializable
data class Traza(
    val recetaId: String,
    val pasos: List<Paso>,
    val mundoFinal: Mundo,
    val objetivoCumplido: Boolean,
    /** El error que paró la ejecución, o `objetivo_no_cumplido`. Null si todo ha ido bien. */
    val error: ErrorSimulacion? = null,
)
