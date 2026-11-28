package cocina.server.intentos

import cocina.shared.ErrorSimulacion
import cocina.shared.Estructuras
import cocina.shared.TipoError

/** Nombre del tipo de error tal como sale en el JSON y en la base de datos (p. ej. `vaso_roto`). */
val TipoError.valorJson: String
    get() = TipoError.serializer().descriptor.getElementName(ordinal)

/**
 * Conceptos con los que puede tener que ver cada tipo de error, del más al menos probable. Se elige el
 * primero que trabaje la receta (sus `conceptos`):
 * - precondiciones: hacer algo sin que se cumpla lo que necesita (soltar el vaso levantado...);
 * - secuencia / programa: el orden de las instrucciones, un paso que falta o el sitio donde se hace
 *   (el cocinero es literal: echar el aceite sin ir al fogón);
 * - bucle: cuánto se repite algo (las patatas se queman o no se doran) o un bucle que no termina;
 * - condicion: hacer algo sin comprobar antes si toca (dar la vuelta a la tortilla aún líquida);
 * - funcion: una receta guardada que se usa a sí misma;
 * - medir: en una receta de medir, acabar sin el objetivo es casi siempre esperar de más o de menos.
 */
private val CONCEPTOS_POR_ERROR: Map<TipoError, List<String>> = mapOf(
    TipoError.PRECONDICION_NO_CUMPLIDA to listOf("precondiciones", "secuencia", "programa"),
    TipoError.VASO_ROTO to listOf("precondiciones"),
    TipoError.VASO_DERRAMADO to listOf("secuencia"),
    TipoError.OBJETIVO_NO_CUMPLIDO to listOf("medir", "condicion", "bucle", "funcion", "secuencia", "programa"),
    TipoError.INSTRUCCION_DESCONOCIDA to listOf("secuencia", "programa"),
    TipoError.LUGAR_EQUIVOCADO to listOf("programa", "secuencia"),
    TipoError.MANOS_OCUPADAS to listOf("secuencia", "programa"),
    TipoError.OBJETO_NO_DISPONIBLE to listOf("secuencia", "programa"),
    TipoError.COMIDA_QUEMADA to listOf("bucle", "condicion"),
    TipoError.TORTILLA_ROTA to listOf("condicion", "bucle"),
    TipoError.BUCLE_SIN_FIN to listOf("bucle", "funcion"),
)

/** Concepto de cada estructura obligatoria (cuando el programa sale bien pero no la usa). */
val CONCEPTO_DE_ESTRUCTURA: Map<String, String> = mapOf(
    Estructuras.REPETIR to "bucle",
    Estructuras.REPETIR_HASTA to "bucle",
    Estructuras.SI to "condicion",
    Estructuras.APRENDER to "funcion",
    Estructuras.USAR_RECETA to "funcion",
)

/**
 * El concepto del error, solo si la receta trabaja ese concepto; si no, null.
 * Si faltan estructuras obligatorias ([estructurasQueFaltan]), el concepto es el de la primera que falta.
 */
fun conceptoDe(tipo: TipoError, conceptosDeLaReceta: List<String>, estructurasQueFaltan: List<String>? = null): String? {
    val deLaEstructura = estructurasQueFaltan.orEmpty().mapNotNull { CONCEPTO_DE_ESTRUCTURA[it] }
    return (deLaEstructura + CONCEPTOS_POR_ERROR[tipo].orEmpty()).firstOrNull { it in conceptosDeLaReceta }
}

fun conceptoDe(error: ErrorSimulacion, conceptosDeLaReceta: List<String>): String? =
    conceptoDe(error.tipo, conceptosDeLaReceta, error.estructurasQueFaltan)

/** De `vaso_roto` (base de datos) a [TipoError.VASO_ROTO]. */
fun tipoErrorDesde(valor: String): TipoError =
    TipoError.entries.firstOrNull { it.valorJson == valor } ?: error("Tipo de error desconocido: $valor")
