package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.soloAlumno
import cocina.server.intentos.NuevoFallo
import cocina.server.intentos.NuevoIntento
import cocina.server.intentos.RepositorioIntentos
import cocina.server.intentos.conceptoDe
import cocina.server.recetas.CatalogoRecetas
import cocina.shared.Programa
import cocina.shared.Traza
import cocina.shared.ejecutar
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
    val traza: Traza,
    val exito: Boolean,
    /** Fallos del alumno en esta receta, contando este intento si ha fallado. */
    val fallosEnEstaReceta: Int,
)

/** Límite para no guardar trazas enormes. El programa correcto de verter_200ml tiene 11. */
const val MAX_INSTRUCCIONES = 200

/**
 * POST /api/intentos (solo alumnos) → el servidor vuelve a ejecutar el programa con el simulador
 * (la web no decide si está bien), guarda el intento y, si falla, el fallo.
 */
fun Route.rutasDeIntentos(recetas: CatalogoRecetas, intentos: RepositorioIntentos) {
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
            val nivel = recetas.buscar(peticion.recetaId)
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
            if (programa.instrucciones.size > MAX_INSTRUCCIONES) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    RespuestaError("El programa tiene demasiadas instrucciones (máximo $MAX_INSTRUCCIONES)"),
                )
                return@post
            }

            val alumno = call.principal<UsuarioAutenticado>()!!
            val traza = ejecutar(nivel.receta, programa)
            val error = traza.error
            val intento = NuevoIntento(
                id = UUID.randomUUID(),
                alumnoId = alumno.id,
                recetaId = nivel.id,
                programaJson = jsonCocina.encodeToString(programa),
                trazaJson = jsonCocina.encodeToString(traza),
                exito = traza.objetivoCumplido,
                fallo = error?.let { NuevoFallo(it.tipo, it.paso, it.mensaje, conceptoDe(it.tipo, nivel.conceptos)) },
            )
            val fallos = consultar {
                intentos.guardar(intento)
                intentos.contarFallos(alumno.id, nivel.id)
            }
            call.respond(RespuestaIntento(intento.id.toString(), traza, traza.objetivoCumplido, fallos))
        }
    }
}
