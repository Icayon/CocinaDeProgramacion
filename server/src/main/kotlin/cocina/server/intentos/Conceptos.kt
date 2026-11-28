package cocina.server.intentos

import cocina.shared.TipoError

/** Nombre del tipo de error tal como sale en el JSON y en la base de datos (p. ej. `vaso_roto`). */
val TipoError.valorJson: String
    get() = TipoError.serializer().descriptor.getElementName(ordinal)

/**
 * Concepto con el que tiene que ver cada tipo de error:
 * - precondiciones: hacer algo sin que se cumpla lo que necesita (soltar el vaso levantado,
 *   inclinar sin sujetarlo, arrastrarlo...);
 * - secuencia: el orden de las instrucciones o lo que falta al final (inclinar antes de llegar a la
 *   cazuela, no acabar como pide el objetivo, una instrucción que no toca).
 */
private val CONCEPTO_POR_ERROR = mapOf(
    TipoError.PRECONDICION_NO_CUMPLIDA to "precondiciones",
    TipoError.VASO_ROTO to "precondiciones",
    TipoError.VASO_DERRAMADO to "secuencia",
    TipoError.OBJETIVO_NO_CUMPLIDO to "secuencia",
    TipoError.INSTRUCCION_DESCONOCIDA to "secuencia",
)

/** El concepto del error, solo si la receta trabaja ese concepto; si no, null. */
fun conceptoDe(tipo: TipoError, conceptosDeLaReceta: List<String>): String? =
    CONCEPTO_POR_ERROR[tipo]?.takeIf { it in conceptosDeLaReceta }

/** De `vaso_roto` (base de datos) a [TipoError.VASO_ROTO]. */
fun tipoErrorDesde(valor: String): TipoError =
    TipoError.entries.firstOrNull { it.valorJson == valor } ?: error("Tipo de error desconocido: $valor")
