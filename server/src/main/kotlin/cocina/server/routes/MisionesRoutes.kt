package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.UsuarioAutenticado
import cocina.server.misiones.BorradorMision
import cocina.server.misiones.EstadoMision
import cocina.server.misiones.GeneradorMisiones
import cocina.server.misiones.MENSAJE_SIN_IA
import cocina.server.misiones.MisionGuardada
import cocina.server.misiones.OrigenMision
import cocina.server.misiones.RepositorioMisiones
import cocina.server.misiones.ResultadoMision
import cocina.server.misiones.mensajeNoValida
import cocina.server.misiones.nuevoIdPersonal
import cocina.server.plugins.jsonApi
import cocina.server.profesor.agregarAlumno
import cocina.server.recetas.BuscadorRecetas
import cocina.shared.jsonCocina
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.util.UUID

/** Una misión personal tal como la ve el profesor (con la solución: solo para él). */
@Serializable
data class MisionPersonal(
    val id: String,
    val alumnoId: String,
    val origen: OrigenMision,
    val estado: EstadoMision,
    val titulo: String,
    val creadaEn: String,
    val publicadaEn: String? = null,
    /** La receta como en los archivos de `levels/` (con `subobjetivos` y `chef`). */
    val receta: JsonObject,
    /** `{"instrucciones": [...]}`. */
    val solucion: JsonObject,
)

@Serializable
data class PeticionMisionDescrita(val descripcion: String = "")

@Serializable
data class PeticionRetoque(val peticion: String = "")

const val MIN_DESCRIPCION = 10
const val MAX_DESCRIPCION = 2000
const val MIN_PETICION = 3
const val MAX_PETICION = 1000
const val MENSAJE_MISION_NO_EXISTE = "Esa misión no existe"
const val MENSAJE_MISION_PUBLICADA = "Esta misión ya está publicada: no se puede retocar."

/** Lo que necesitan las rutas de misiones personales. */
class DependenciasMisiones(
    val repositorio: RepositorioMisiones,
    val generador: GeneradorMisiones,
)

/**
 * Misiones personales (dentro de `/api/profesor`, solo profesores). Cada profesor ve y cambia solo las suyas.
 * Se crean como borrador; el alumno solo las ve cuando se publican.
 */
internal fun Route.rutasDeMisionesPersonales(recetas: BuscadorRecetas, d: DependenciasProfesor, m: DependenciasMisiones) {
    get("/alumnos/{id}/misiones") {
        val alumno = alumnoDeLaRuta(d) ?: return@get
        val profesor = call.principal<UsuarioAutenticado>()!!
        val lista = consultar { m.repositorio.deAlumno(alumno.id) }.filter { it.profesorId == profesor.id }
        call.respond(lista.map { it.aMision() })
    }

    post("/alumnos/{id}/misiones/desde-estudio") {
        val alumno = alumnoDeLaRuta(d) ?: return@post
        val datos = consultar {
            agregarAlumno(
                d.repositorio.intentos(alumno.id),
                d.repositorio.fallos(alumno.id),
                d.repositorio.pistas(alumno.id),
                d.repositorio.instruccionesActuales()[alumno.id]?.texto,
                recetas.titulosPara(alumno.id),
            )
        }
        val id = nuevoIdPersonal()
        val resultado = m.generador.desdeEstudio(datos, id)
        crear(m, alumno.id, id, resultado) { conIa -> if (conIa) OrigenMision.ESTUDIO else OrigenMision.PLANTILLA }
    }

    post("/alumnos/{id}/misiones") {
        val alumno = alumnoDeLaRuta(d) ?: return@post
        val descripcion = recibir<PeticionMisionDescrita>()?.descripcion?.trim()
        if (descripcion == null || descripcion.length !in MIN_DESCRIPCION..MAX_DESCRIPCION) {
            call.respond(
                HttpStatusCode.BadRequest,
                RespuestaError("Envía un JSON con \"descripcion\" (entre $MIN_DESCRIPCION y $MAX_DESCRIPCION caracteres)"),
            )
            return@post
        }
        val id = nuevoIdPersonal()
        val resultado = m.generador.desdeDescripcion(descripcion, id)
        crear(m, alumno.id, id, resultado) { OrigenMision.PROFESOR }
    }

    post("/misiones/{misionId}/retocar") {
        val mision = misionDeLaRuta(m) ?: return@post
        val peticion = recibir<PeticionRetoque>()?.peticion?.trim()
        if (peticion == null || peticion.length !in MIN_PETICION..MAX_PETICION) {
            call.respond(
                HttpStatusCode.BadRequest,
                RespuestaError("Envía un JSON con \"peticion\" (entre $MIN_PETICION y $MAX_PETICION caracteres)"),
            )
            return@post
        }
        if (mision.estado == EstadoMision.PUBLICADA) {
            call.respond(HttpStatusCode.Conflict, RespuestaError(MENSAJE_MISION_PUBLICADA))
            return@post
        }
        val actual = jsonApi.decodeFromString(BorradorMision.serializer(), mision.borradorJson)
        when (val r = m.generador.retocar(actual, peticion, mision.id)) {
            is ResultadoMision.Hecha -> {
                val nueva = mision.copy(
                    titulo = r.mision.titulo,
                    nivelJson = r.mision.nivelJson.toString(),
                    borradorJson = jsonApi.encodeToString(BorradorMision.serializer(), r.borrador),
                )
                consultar { m.repositorio.actualizar(nueva) }
                call.respond(nueva.aMision())
            }
            ResultadoMision.SinIa -> call.respond(HttpStatusCode.ServiceUnavailable, RespuestaError(MENSAJE_SIN_IA))
            is ResultadoMision.NoValida ->
                call.respond(HttpStatusCode.UnprocessableEntity, RespuestaError(mensajeNoValida(r.motivo)))
        }
    }

    post("/misiones/{misionId}/publicar") {
        val mision = misionDeLaRuta(m) ?: return@post
        val publicada = if (mision.estado == EstadoMision.PUBLICADA) {
            mision
        } else {
            mision.copy(estado = EstadoMision.PUBLICADA, publicadaEn = Instant.now()).also {
                consultar { m.repositorio.actualizar(it) }
            }
        }
        call.respond(publicada.aMision())
    }

    delete("/misiones/{misionId}") {
        val mision = misionDeLaRuta(m) ?: return@delete
        consultar { m.repositorio.borrar(mision.id) }
        call.respond(HttpStatusCode.NoContent)
    }
}

private suspend fun RoutingContext.crear(
    m: DependenciasMisiones,
    alumnoId: UUID,
    id: String,
    resultado: ResultadoMision,
    origen: (conIa: Boolean) -> OrigenMision,
) {
    when (resultado) {
        is ResultadoMision.Hecha -> {
            val mision = MisionGuardada(
                id = id,
                alumnoId = alumnoId,
                profesorId = call.principal<UsuarioAutenticado>()!!.id,
                origen = origen(resultado.conIa),
                estado = EstadoMision.BORRADOR,
                titulo = resultado.mision.titulo,
                nivelJson = resultado.mision.nivelJson.toString(),
                borradorJson = jsonApi.encodeToString(BorradorMision.serializer(), resultado.borrador),
                creadaEn = Instant.now(),
            )
            consultar { m.repositorio.guardar(mision) }
            call.respond(HttpStatusCode.Created, mision.aMision())
        }
        ResultadoMision.SinIa -> call.respond(HttpStatusCode.ServiceUnavailable, RespuestaError(MENSAJE_SIN_IA))
        is ResultadoMision.NoValida ->
            call.respond(HttpStatusCode.UnprocessableEntity, RespuestaError(mensajeNoValida(resultado.motivo)))
    }
}

/** La misión del `{misionId}` si es de este profesor; si no, responde 404 y devuelve null. */
private suspend fun RoutingContext.misionDeLaRuta(m: DependenciasMisiones): MisionGuardada? {
    val profesor = call.principal<UsuarioAutenticado>()!!
    val id = call.parameters["misionId"].orEmpty()
    val mision = consultar { m.repositorio.buscar(id) }?.takeIf { it.profesorId == profesor.id }
    if (mision == null) call.respond(HttpStatusCode.NotFound, RespuestaError(MENSAJE_MISION_NO_EXISTE))
    return mision
}

private suspend inline fun <reified T : Any> RoutingContext.recibir(): T? = try {
    call.receive<T>()
} catch (e: BadRequestException) {
    null
} catch (e: ContentTransformationException) {
    null
}

private fun MisionGuardada.aMision(): MisionPersonal {
    val nivel = jsonCocina.parseToJsonElement(nivelJson).jsonObject
    return MisionPersonal(
        id = id,
        alumnoId = alumnoId.toString(),
        origen = origen,
        estado = estado,
        titulo = titulo,
        creadaEn = creadaEn.toString(),
        publicadaEn = publicadaEn?.toString(),
        receta = nivel.getValue("receta").jsonObject,
        solucion = nivel.getValue("solucion").jsonObject,
    )
}
