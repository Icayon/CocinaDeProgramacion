package cocina.server.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("cocina.server.salud")

@Serializable
data class EstadoSalud(
    val status: String,
    val db: String? = null,
    val error: String? = null,
)

/**
 * GET /api/health    → el servidor está vivo.
 * GET /api/health/db → además, la base de datos responde a SELECT 1.
 */
fun Route.rutasDeSalud(comprobarBaseDeDatos: () -> Unit) {
    route("/api/health") {
        get {
            call.respond(EstadoSalud(status = "ok"))
        }
        get("/db") {
            try {
                withContext(Dispatchers.IO) { comprobarBaseDeDatos() }
                call.respond(EstadoSalud(status = "ok", db = "up"))
            } catch (e: Exception) {
                log.warn("La base de datos no responde: {}", e.message)
                call.respond(
                    HttpStatusCode.ServiceUnavailable,
                    EstadoSalud(status = "error", db = "down", error = e.message ?: e::class.simpleName),
                )
            }
        }
    }
}
