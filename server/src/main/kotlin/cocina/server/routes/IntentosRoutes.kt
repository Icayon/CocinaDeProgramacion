package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.soloAlumno
import cocina.server.intentos.RepositorioIntentos
import cocina.server.intentos.validarIntento
import cocina.server.recetas.BuscadorRecetas
import cocina.shared.Programa
import cocina.shared.contarBloques
import cocina.shared.jsonCocina
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import java.util.UUID

@Serializable
data class PeticionIntento(val recetaId: String = "", val programa: JsonElement? = null)

@Serializable
data class RespuestaIntento(
    val intentoId: String,
    /** La traza del mundo de la receta (vaso o tortilla), como la de `ejecutarJson`. */
    val traza: JsonElement,
    val exito: Boolean,
    /** Fallos del alumno en esta receta, contando este intento si ha fallado. */
    val fallosEnEstaReceta: Int,
)

/**
 * Límite de bloques (contando los de dentro de bucles, condiciones y recetas) para no guardar programas
 * enormes. El programa correcto más largo (pinche_3_cocinar) tiene 27. El simulador además para a los 500 pasos.
 */
const val MAX_INSTRUCCIONES = 200

/**
 * POST /api/intentos (solo alumnos) → el servidor vuelve a ejecutar el programa con el simulador
 * (la web no decide si está bien), guarda el intento y, si falla, el fallo.
 */
fun Route.rutasDeIntentos(recetas: BuscadorRecetas, intentos: RepositorioIntentos) {
    soloAlumno {
        post("/api/intentos") {
            val peticion = try {
                call.receive<PeticionIntento>()
            } catch (e: BadRequestException) {
                null
            } catch (e: ContentTransformationException) {
                null
            }
            if (peticion == null || peticion.recetaId.isBlank() || peticion.programa == null) {
                call.respond(HttpStatusCode.BadRequest, RespuestaError("Envía un JSON con \"recetaId\" y \"programa\""))
                return@post
            }
            val alumno = call.principal<UsuarioAutenticado>()!!
            val nivel = consultar { recetas.paraUsuario(peticion.recetaId, alumno) }
            if (nivel == null) {
                call.respond(HttpStatusCode.NotFound, RespuestaError(MENSAJE_RECETA_NO_EXISTE))
                return@post
            }
            val programa = try {
                jsonCocina.decodeFromJsonElement<Programa>(peticion.programa)
            } catch (e: IllegalArgumentException) { // incluye SerializationException
                null
            }
            if (programa == null) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    RespuestaError("El programa debe ser {\"instrucciones\": [{\"nombre\": …}, …]}"),
                )
                return@post
            }
            if (programa.contarBloques() > MAX_INSTRUCCIONES) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    RespuestaError("El programa tiene demasiadas instrucciones (máximo $MAX_INSTRUCCIONES)"),
                )
                return@post
            }

            val (intento, simulacion) = validarIntento(UUID.randomUUID(), alumno.id, nivel, programa)
            val fallos = consultar {
                intentos.guardar(intento)
                intentos.contarFallos(alumno.id, nivel.id)
            }
            call.respond(RespuestaIntento(intento.id.toString(), simulacion.traza, simulacion.objetivoCumplido, fallos))
        }
    }
}
