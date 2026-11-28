package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.conUsuario
import cocina.server.recetas.CatalogoRecetas
import cocina.shared.Programa
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ResumenReceta(val id: String, val titulo: String, val conceptos: List<String>, val mundo: String)

/** Lo que la web necesita para una receta. La solución no está aquí a propósito. */
@Serializable
data class DetalleReceta(val receta: JsonObject, val programaInicial: Programa)

const val MENSAJE_RECETA_NO_EXISTE = "Esa receta no existe"

/**
 * GET /api/recetas      → lista de recetas (id, título y conceptos).
 * GET /api/recetas/{id} → la receta y el programa inicial, sin la solución.
 */
fun Route.rutasDeRecetas(recetas: CatalogoRecetas) {
    conUsuario {
        route("/api/recetas") {
            get {
                call.respond(recetas.todos.map { ResumenReceta(it.id, it.titulo, it.conceptos, it.mundo) })
            }
            get("/{id}") {
                val nivel = recetas.buscar(call.parameters["id"].orEmpty())
                if (nivel == null) {
                    call.respond(HttpStatusCode.NotFound, RespuestaError(MENSAJE_RECETA_NO_EXISTE))
                    return@get
                }
                call.respond(DetalleReceta(nivel.recetaJson, nivel.programaInicial))
            }
        }
    }
}
