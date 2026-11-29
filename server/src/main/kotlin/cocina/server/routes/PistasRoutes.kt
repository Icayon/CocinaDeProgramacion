package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.soloAlumno
import cocina.server.intentos.RepositorioIntentos
import cocina.server.recetas.BuscadorRecetas
import cocina.server.tutor.NuevaPista
import cocina.server.tutor.OrigenPista
import cocina.server.tutor.RepositorioTutor
import cocina.server.tutor.Tutor
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class PeticionPista(val recetaId: String = "")

@Serializable
data class RespuestaPista(val pista: String, val nivel: Int, val concepto: String?, val origen: OrigenPista)

const val MENSAJE_SIN_FALLOS = "Aún no tienes ningún intento fallido en esta receta: prueba tu programa y, " +
    "si el robot se equivoca, pide una pista."

/** Todo lo que necesita POST /api/pistas. */
class DependenciasTutor(
    val tutor: Tutor,
    val repositorio: RepositorioTutor,
)

/**
 * POST /api/pistas (solo alumnos) → pista sobre el último intento fallido del alumno en la receta.
 * El nivel sube con los fallos; si Gemini no responde a tiempo, la pista es predefinida.
 */
fun Route.rutasDePistas(recetas: BuscadorRecetas, intentos: RepositorioIntentos, dependencias: DependenciasTutor) {
    soloAlumno {
        post("/api/pistas") {
            val peticion = try {
                call.receive<PeticionPista>()
            } catch (e: BadRequestException) {
                null
            } catch (e: ContentTransformationException) {
                null
            }
            if (peticion == null || peticion.recetaId.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, RespuestaError("Envía un JSON con \"recetaId\""))
                return@post
            }
            val alumno = call.principal<UsuarioAutenticado>()!!
            val nivel = consultar { recetas.paraUsuario(peticion.recetaId, alumno) }
            if (nivel == null) {
                call.respond(HttpStatusCode.NotFound, RespuestaError(MENSAJE_RECETA_NO_EXISTE))
                return@post
            }

            val (ultimo, fallos, instrucciones) = consultar {
                Triple(
                    intentos.ultimoFallido(alumno.id, nivel.id),
                    intentos.contarFallos(alumno.id, nivel.id),
                    dependencias.repositorio.instruccionesDe(alumno.id),
                )
            }
            if (ultimo == null) {
                call.respond(HttpStatusCode.Conflict, RespuestaError(MENSAJE_SIN_FALLOS))
                return@post
            }

            val pista = dependencias.tutor.pista(nivel, ultimo, fallos, instrucciones)
            consultar {
                dependencias.repositorio.guardarPista(
                    NuevaPista(
                        id = UUID.randomUUID(),
                        alumnoId = alumno.id,
                        recetaId = nivel.id,
                        intentoId = ultimo.intentoId,
                        nivel = pista.nivel,
                        texto = pista.texto,
                        concepto = pista.concepto,
                        origen = pista.origen,
                    ),
                )
            }
            call.respond(RespuestaPista(pista.texto, pista.nivel, pista.concepto, pista.origen))
        }
    }
}
