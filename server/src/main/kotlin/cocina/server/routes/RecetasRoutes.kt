package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.conUsuario
import cocina.server.recetas.BuscadorRecetas
import cocina.server.recetas.Nivel
import cocina.server.usuarios.Rol
import cocina.shared.Programa
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** [personal]: true en las misiones personales del alumno; no se envía en las del catálogo. */
@Serializable
data class ResumenReceta(
    val id: String,
    val titulo: String,
    val conceptos: List<String>,
    val mundo: String,
    val personal: Boolean? = null,
)

/** Lo que la web necesita para una receta. La solución no está aquí a propósito. */
@Serializable
data class DetalleReceta(val receta: JsonObject, val programaInicial: Programa)

const val MENSAJE_RECETA_NO_EXISTE = "Esa receta no existe"

private fun Nivel.resumen(personal: Boolean? = null) = ResumenReceta(id, titulo, conceptos, mundo, personal)

/**
 * GET /api/recetas      → lista de recetas (id, título y conceptos); a un alumno, también sus misiones
 *                         personales publicadas, después del catálogo y con `"personal": true`.
 * GET /api/recetas/{id} → la receta y el programa inicial, sin la solución. Una misión personal solo la ven
 *                         su alumno (publicada) y los profesores.
 */
fun Route.rutasDeRecetas(recetas: BuscadorRecetas) {
    conUsuario {
        route("/api/recetas") {
            get {
                val usuario = call.principal<UsuarioAutenticado>()!!
                val personales = if (usuario.rol == Rol.ALUMNO) {
                    consultar { recetas.publicadasDe(usuario.id) }.reversed().map { it.resumen(personal = true) }
                } else {
                    emptyList()
                }
                call.respond(recetas.catalogo.todos.map { it.resumen() } + personales)
            }
            get("/{id}") {
                val usuario = call.principal<UsuarioAutenticado>()!!
                val id = call.parameters["id"].orEmpty()
                val nivel = consultar { recetas.paraUsuario(id, usuario) }
                if (nivel == null) {
                    call.respond(HttpStatusCode.NotFound, RespuestaError(MENSAJE_RECETA_NO_EXISTE))
                    return@get
                }
                call.respond(DetalleReceta(nivel.recetaJson, nivel.programaInicial))
            }
        }
    }
}
