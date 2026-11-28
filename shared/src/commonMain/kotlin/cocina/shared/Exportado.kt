@file:OptIn(ExperimentalJsExport::class)

package cocina.shared

import kotlinx.serialization.json.Json
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Configuración JSON común a la web, el servidor y los tests. */
val jsonCocina = Json {
    ignoreUnknownKeys = true // la receta puede traer campos extra (p. ej. "conceptos")
    encodeDefaults = true // la traza lleva siempre el estado completo
    explicitNulls = false // los campos sin valor no se escriben
}

/**
 * Punto de entrada para la web: recibe la receta y el programa como JSON en texto
 * y devuelve la traza como JSON en texto. Nunca lanza excepciones: si el JSON
 * no se entiende, devuelve una traza vacía con el error.
 * (SerializationException hereda de IllegalArgumentException.)
 */
@JsExport
fun ejecutarJson(recetaJson: String, programaJson: String): String {
    val receta = try {
        jsonCocina.decodeFromString<Receta>(recetaJson)
    } catch (e: IllegalArgumentException) {
        return trazaDeError("", Mundo(), "No se ha podido leer la receta.")
    }
    val programa = try {
        jsonCocina.decodeFromString<Programa>(programaJson)
    } catch (e: IllegalArgumentException) {
        return trazaDeError(receta.id, receta.mundoInicial, "El robot no entiende el programa.")
    }
    return jsonCocina.encodeToString(ejecutar(receta, programa))
}

private fun trazaDeError(recetaId: String, mundo: Mundo, mensaje: String): String =
    jsonCocina.encodeToString(
        Traza(
            recetaId = recetaId,
            pasos = emptyList(),
            mundoFinal = mundo,
            objetivoCumplido = false,
            error = ErrorSimulacion(TipoError.INSTRUCCION_DESCONOCIDA, mensaje),
        ),
    )
