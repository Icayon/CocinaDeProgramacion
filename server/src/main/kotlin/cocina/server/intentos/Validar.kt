package cocina.server.intentos

import cocina.server.recetas.Nivel
import cocina.shared.ErrorSimulacion
import cocina.shared.MUNDO_TORTILLA
import cocina.shared.Programa
import cocina.shared.Simulacion
import cocina.shared.jsonCocina
import cocina.shared.rutaComoTexto
import kotlinx.serialization.json.JsonElement
import java.util.UUID

/**
 * El fallo que se guarda para un error del simulador: tipo, paso, concepto de la receta y, en la tortilla,
 * el bloque (en el vaso no hay bloques anidados: el bloque sería el paso).
 */
fun falloDe(error: ErrorSimulacion, nivel: Nivel): NuevoFallo = NuevoFallo(
    tipo = error.tipo,
    paso = error.paso,
    mensaje = error.mensaje,
    concepto = conceptoDe(error, nivel.conceptos),
    bloque = error.ruta?.takeIf { nivel.mundo == MUNDO_TORTILLA }?.let(::rutaComoTexto),
)

/**
 * Ejecuta el programa con el simulador del mundo de la receta (el servidor nunca se fía de la web)
 * y prepara el intento para guardarlo, con su fallo si no cumple el objetivo.
 */
fun validarIntento(id: UUID, alumnoId: UUID, nivel: Nivel, programa: Programa): Pair<NuevoIntento, Simulacion> {
    val simulacion = nivel.simular(programa)
    val intento = NuevoIntento(
        id = id,
        alumnoId = alumnoId,
        recetaId = nivel.id,
        programaJson = jsonCocina.encodeToString(programa),
        trazaJson = jsonCocina.encodeToString(JsonElement.serializer(), simulacion.traza),
        exito = simulacion.objetivoCumplido,
        fallo = simulacion.error?.let { falloDe(it, nivel) },
    )
    return intento to simulacion
}
