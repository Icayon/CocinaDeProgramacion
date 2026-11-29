package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.soloProfesor
import cocina.server.profesor.AgregadosAlumno
import cocina.server.profesor.Estudio
import cocina.server.profesor.GeneradorEstudios
import cocina.server.profesor.InstruccionProfesor
import cocina.server.profesor.OrigenEstudio
import cocina.server.profesor.RepositorioProfesor
import cocina.server.profesor.ResumenClase
import cocina.server.profesor.agregarAlumno
import cocina.server.profesor.conNombre
import cocina.server.profesor.ejemplosDeFallo
import cocina.server.profesor.resumirClase
import cocina.server.recetas.BuscadorRecetas
import cocina.server.tutor.OrigenPista
import cocina.server.usuarios.RepositorioUsuarios
import cocina.server.usuarios.Rol
import cocina.server.usuarios.Usuario
import cocina.shared.TipoError
import cocina.shared.jsonCocina
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.time.Instant
import java.util.UUID

// ── Lo que devuelve la API ───────────────────────────────────────────────────────────────────

@Serializable
data class DatosInstruccion(val texto: String, val creadoEn: String)

@Serializable
data class ResumenAlumno(
    val id: String,
    val usuario: String,
    val nombre: String,
    val intentos: Int,
    val fallos: Int,
    val recetasResueltas: Int,
    val ultimoIntento: String? = null,
    val instruccion: DatosInstruccion? = null,
)

@Serializable
data class DatosIntento(
    val id: String,
    val recetaId: String,
    val exito: Boolean,
    val creadoEn: String,
    val programa: JsonElement,
    val traza: JsonElement,
)

@Serializable
data class DatosFallo(
    val intentoId: String,
    val recetaId: String,
    val tipo: TipoError,
    val paso: Int? = null,
    val mensaje: String,
    val concepto: String? = null,
    val creadoEn: String,
)

@Serializable
data class DatosPista(
    val recetaId: String,
    val intentoId: String,
    val nivel: Int,
    val pista: String,
    val concepto: String? = null,
    val origen: OrigenPista,
    val creadoEn: String,
)

@Serializable
data class DatosEstudio(
    val id: String,
    val origen: OrigenEstudio,
    val resumen: String,
    val dificultades: List<String>,
    val fortalezas: List<String>,
    val recomendaciones: List<String>,
    val creadoEn: String,
)

@Serializable
data class DetalleAlumno(
    val alumno: DatosUsuario,
    val instruccion: DatosInstruccion? = null,
    /** Los más recientes primero (como mucho [MAX_INTENTOS_DETALLE]). */
    val intentos: List<DatosIntento>,
    val fallos: List<DatosFallo>,
    val pistas: List<DatosPista>,
    val estudios: List<DatosEstudio>,
    /** Los mismos datos agregados que recibe Gemini para el estudio. */
    val resumen: AgregadosAlumno,
)

@Serializable
data class PeticionInstruccion(val texto: String = "")

/** Con programa y traza, cada intento ocupa unos KB: el detalle trae solo los últimos. */
const val MAX_INTENTOS_DETALLE = 50
const val MAX_LONGITUD_INSTRUCCION = 1000
const val MENSAJE_ALUMNO_NO_EXISTE = "Ese alumno no existe"
const val MENSAJE_SIN_INTENTOS = "Este alumno aún no tiene intentos: no hay datos para hacer un estudio."

/** Todo lo que necesitan las rutas del profesor. */
class DependenciasProfesor(
    val usuarios: RepositorioUsuarios,
    val repositorio: RepositorioProfesor,
    val estudios: GeneradorEstudios,
)

/**
 * Panel del profesor (solo rol profesor). La IA ayuda al profesor a decidir, no decide por él.
 * De momento cualquier profesor ve a todos los alumnos: la relación profesor–alumno llegará más adelante.
 */
fun Route.rutasDeProfesor(recetas: BuscadorRecetas, d: DependenciasProfesor, m: DependenciasMisiones) {
    soloProfesor {
        route("/api/profesor") {
            rutasDeMisionesPersonales(recetas, d, m)

            get("/alumnos") {
                val (alumnos, intentos, fallos, instrucciones) = consultar {
                    Cuatro(d.usuarios.listarAlumnos(), d.repositorio.intentos(), d.repositorio.fallos(),
                        d.repositorio.instruccionesActuales())
                }
                val intentosPorAlumno = intentos.groupBy { it.alumnoId }
                val fallosPorAlumno = fallos.groupBy { it.alumnoId }
                call.respond(
                    alumnos.map { alumno ->
                        val suyos = intentosPorAlumno[alumno.id].orEmpty()
                        ResumenAlumno(
                            id = alumno.id.toString(),
                            usuario = alumno.nombreUsuario,
                            nombre = alumno.nombreVisible,
                            intentos = suyos.size,
                            fallos = fallosPorAlumno[alumno.id].orEmpty().size,
                            recetasResueltas = suyos.filter { it.exito }.map { it.recetaId }.distinct().size,
                            ultimoIntento = suyos.maxOfOrNull { it.creadoEn }?.toString(),
                            instruccion = instrucciones[alumno.id]?.aDatos(),
                        )
                    },
                )
            }

            get("/alumnos/{id}") {
                val alumno = alumnoDeLaRuta(d) ?: return@get
                val detalle = consultar {
                    val intentos = d.repositorio.intentos(alumno.id)
                    val fallos = d.repositorio.fallos(alumno.id)
                    val pistas = d.repositorio.pistas(alumno.id)
                    val instruccion = d.repositorio.instruccionesActuales()[alumno.id]
                    DetalleAlumno(
                        alumno = DatosUsuario(alumno.id.toString(), alumno.nombreUsuario, alumno.nombreVisible, alumno.rol),
                        instruccion = instruccion?.aDatos(),
                        intentos = d.repositorio.intentosCompletos(alumno.id, MAX_INTENTOS_DETALLE).map {
                            DatosIntento(
                                it.id.toString(), it.recetaId, it.exito, it.creadoEn.toString(),
                                jsonCocina.parseToJsonElement(it.programaJson), jsonCocina.parseToJsonElement(it.trazaJson),
                            )
                        },
                        fallos = fallos.sortedByDescending { it.creadoEn }.map {
                            DatosFallo(
                                it.intentoId.toString(), it.recetaId, it.tipo, it.paso, it.mensaje, it.concepto,
                                it.creadoEn.toString(),
                            )
                        },
                        pistas = pistas.map {
                            DatosPista(
                                it.recetaId, it.intentoId.toString(), it.nivel, it.texto, it.concepto, it.origen,
                                it.creadoEn.toString(),
                            )
                        },
                        estudios = d.repositorio.estudios(alumno.id).map { it.aDatos() },
                        resumen = agregarAlumno(intentos, fallos, pistas, instruccion?.texto, recetas.titulosPara(alumno.id)),
                    )
                }
                call.respond(detalle)
            }

            put("/alumnos/{id}/instrucciones") {
                val alumno = alumnoDeLaRuta(d) ?: return@put
                val texto = try {
                    call.receive<PeticionInstruccion>().texto.trim()
                } catch (e: BadRequestException) {
                    null
                } catch (e: ContentTransformationException) {
                    null
                }
                if (texto.isNullOrEmpty() || texto.length > MAX_LONGITUD_INSTRUCCION) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        RespuestaError("Envía un JSON con \"texto\" (entre 1 y $MAX_LONGITUD_INSTRUCCION caracteres)"),
                    )
                    return@put
                }
                val profesor = call.principal<UsuarioAutenticado>()!!
                val instruccion = InstruccionProfesor(alumno.id, profesor.id, texto, Instant.now())
                consultar { d.repositorio.guardarInstruccion(instruccion) }
                call.respond(instruccion.aDatos())
            }

            post("/alumnos/{id}/estudio") {
                val alumno = alumnoDeLaRuta(d) ?: return@post
                val datos = consultar {
                    val agregados = agregarAlumno(
                        d.repositorio.intentos(alumno.id),
                        d.repositorio.fallos(alumno.id),
                        d.repositorio.pistas(alumno.id),
                        d.repositorio.instruccionesActuales()[alumno.id]?.texto,
                        recetas.titulosPara(alumno.id),
                    )
                    // las órdenes que dio hasta cada fallo repetido: de ahí sale el patrón («siempre coge el cuchillo antes…»)
                    agregados.copy(ejemplosDeFallo = ejemplosDeFallo(agregados.porPaso, d.repositorio.intentosCompletos(alumno.id, 60)))
                }
                if (datos.intentos == 0) {
                    call.respond(HttpStatusCode.Conflict, RespuestaError(MENSAJE_SIN_INTENTOS))
                    return@post
                }
                val generado = d.estudios.estudiar(datos).let { it.copy(contenido = it.contenido.conNombre(alumno.nombreVisible)) }
                val profesor = call.principal<UsuarioAutenticado>()!!
                val estudio = Estudio(
                    id = UUID.randomUUID(),
                    alumnoId = alumno.id,
                    profesorId = profesor.id,
                    origen = generado.origen,
                    resumen = generado.contenido.resumen,
                    dificultades = generado.contenido.dificultades,
                    fortalezas = generado.contenido.fortalezas,
                    recomendaciones = generado.contenido.recomendaciones,
                    creadoEn = Instant.now(),
                )
                consultar { d.repositorio.guardarEstudio(estudio, jsonCocina.encodeToString(datos)) }
                call.respond(estudio.aDatos())
            }

            get("/clase") {
                val resumen: ResumenClase = consultar {
                    resumirClase(
                        d.usuarios.listarAlumnos().map { it.id }.toSet(),
                        d.repositorio.intentos(),
                        d.repositorio.fallos(),
                        recetas.catalogo,
                    )
                }
                call.respond(resumen)
            }
        }
    }
}

/** El alumno del `{id}` de la ruta; si no es un UUID o no es un alumno, responde 404 y devuelve null. */
internal suspend fun RoutingContext.alumnoDeLaRuta(d: DependenciasProfesor): Usuario? {
    val id = call.parameters["id"]?.let { runCatching { UUID.fromString(it) }.getOrNull() }
    val alumno = id?.let { consultar { d.usuarios.buscarPorId(it) } }?.takeIf { it.rol == Rol.ALUMNO }
    if (alumno == null) call.respond(HttpStatusCode.NotFound, RespuestaError(MENSAJE_ALUMNO_NO_EXISTE))
    return alumno
}

private data class Cuatro<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

private fun InstruccionProfesor.aDatos() = DatosInstruccion(texto, creadoEn.toString())

private fun Estudio.aDatos() = DatosEstudio(
    id.toString(), origen, resumen, dificultades, fortalezas, recomendaciones, creadoEn.toString(),
)
