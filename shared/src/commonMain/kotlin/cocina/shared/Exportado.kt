@file:OptIn(ExperimentalJsExport::class)

package cocina.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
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
 * y devuelve la traza como JSON en texto. El mundo lo decide el campo `mundo` de la receta
 * (`"tortilla"`; sin él, el del vaso). Nunca lanza excepciones: si el JSON no se entiende,
 * devuelve una traza vacía con el error.
 * (SerializationException hereda de IllegalArgumentException.)
 */
@JsExport
fun ejecutarJson(recetaJson: String, programaJson: String): String {
    val receta = try {
        jsonCocina.parseToJsonElement(recetaJson).jsonObject
    } catch (e: IllegalArgumentException) {
        return trazaDeError("", Mundo(), "No se ha podido leer la receta.")
    }
    val programa = try {
        jsonCocina.decodeFromString<Programa>(programaJson)
    } catch (e: IllegalArgumentException) {
        null
    }
    return jsonCocina.encodeToString(JsonElement.serializer(), simular(receta, programa).traza)
}

/**
 * Lo que necesita el servidor de una ejecución, sea del mundo que sea.
 * [traza] es la traza en JSON (`TrazaDe<Mundo>` o `TrazaDe<Cocina>`).
 */
class Simulacion(
    val recetaId: String,
    val traza: JsonElement,
    val objetivoCumplido: Boolean,
    val error: ErrorSimulacion?,
)

/** El mundo de la receta: `"tortilla"` o `"vaso"` (si falta el campo `mundo`). Null si no es ninguno. */
fun mundoDe(receta: JsonObject): String? = when (val m = receta["mundo"]) {
    null -> MUNDO_VASO
    is JsonPrimitive -> m.content.takeIf { m.isString && (it == MUNDO_VASO || it == MUNDO_TORTILLA) }
    else -> null
}

/**
 * Ejecuta [programa] en el mundo de [receta]. Con un programa null (no se ha podido leer) o una receta
 * que no se entiende, devuelve una traza vacía con `instruccion_desconocida`. No lanza excepciones.
 */
fun simular(receta: JsonObject, programa: Programa?): Simulacion {
    val id = (receta["id"] as? JsonPrimitive)?.content.orEmpty()
    return when (mundoDe(receta)) {
        MUNDO_TORTILLA -> {
            val r = try {
                jsonCocina.decodeFromJsonElement<RecetaTortilla>(receta)
            } catch (e: IllegalArgumentException) {
                return deError(id, Cocina(), "No se ha podido leer la receta.")
            }
            if (programa == null) return deError(r.id, r.mundoInicial, PROGRAMA_ILEGIBLE)
            ejecutarTortilla(r, programa).comoSimulacion()
        }
        MUNDO_VASO -> {
            val r = try {
                jsonCocina.decodeFromJsonElement<Receta>(receta)
            } catch (e: IllegalArgumentException) {
                return deError(id, Mundo(), "No se ha podido leer la receta.")
            }
            if (programa == null) return deError(r.id, r.mundoInicial, PROGRAMA_ILEGIBLE)
            ejecutar(r, programa).comoSimulacion()
        }
        else -> deError(id, Mundo(), "No se ha podido leer la receta.")
    }
}

private const val PROGRAMA_ILEGIBLE = "El robot no entiende el programa."

private inline fun <reified M> TrazaDe<M>.comoSimulacion() =
    Simulacion(recetaId, jsonCocina.encodeToJsonElement(this), objetivoCumplido, error)

private inline fun <reified M> deError(recetaId: String, mundo: M, mensaje: String) =
    TrazaDe(
        recetaId = recetaId,
        pasos = emptyList(),
        mundoFinal = mundo,
        objetivoCumplido = false,
        error = ErrorSimulacion(TipoError.INSTRUCCION_DESCONOCIDA, mensaje),
    ).comoSimulacion()

private fun trazaDeError(recetaId: String, mundo: Mundo, mensaje: String): String =
    jsonCocina.encodeToString(JsonElement.serializer(), deError(recetaId, mundo, mensaje).traza)
