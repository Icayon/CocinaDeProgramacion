package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.alumno.GeneradorRepasos
import cocina.server.alumno.PdfSencillo
import cocina.server.alumno.Repaso
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.soloAlumno
import cocina.server.profesor.RepositorioProfesor
import cocina.server.profesor.agregarAlumno
import cocina.server.profesor.ejemplosDeFallo
import cocina.server.recetas.BuscadorRecetas
import cocina.server.usuarios.RepositorioUsuarios
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

const val MENSAJE_SIN_MISIONES_JUGADAS = "Todavía no has jugado ninguna misión: juega una y vuelve a pedir el repaso."
const val MENSAJE_REPASO_MUY_SEGUIDO = "Espera unos segundos antes de pedir otro repaso."
const val MENSAJE_SIN_REPASO = "Todavía no has pedido ningún repaso: pide uno primero."

/**
 * Lo que necesitan las rutas del alumno. [esperaEntreRepasos]: cada repaso llama a Gemini, así que un alumno no
 * puede pedir otro hasta que pase este tiempo (pulsar el botón muchas veces no gasta).
 */
class DependenciasAlumno(
    val repositorio: RepositorioProfesor,
    val usuarios: RepositorioUsuarios,
    val repasos: GeneradorRepasos,
    val esperaEntreRepasos: Duration = Duration.ofSeconds(30),
    val zona: ZoneId = ZoneId.of("Europe/Madrid"),
)

/**
 * POST /api/alumno/repaso → el alumno pide que Gemini revise todas sus misiones: lo que hace bien, lo que le cuesta
 *   y un consejo (sin la solución). 409 si no ha jugado ninguna, 429 si pide otro antes de [DependenciasAlumno.esperaEntreRepasos].
 * GET /api/alumno/repaso/pdf → su último repaso en PDF (`Repaso_<Nombre>_<AAAA-MM-DD>.pdf`); 404 si aún no ha pedido ninguno.
 * El último repaso se guarda en memoria (no en la base de datos): al reiniciar el servidor hay que pedirlo otra vez.
 */
fun Route.rutasDeAlumno(buscador: BuscadorRecetas, d: DependenciasAlumno) {
    val ultimos = ConcurrentHashMap<UUID, Pair<Instant, Repaso>>()
    route("/api/alumno") {
        soloAlumno {
            post("/repaso") {
                val yo = call.principal<UsuarioAutenticado>()!!
                val ahora = Instant.now()
                val previo = ultimos[yo.id]
                if (previo != null && Duration.between(previo.first, ahora) < d.esperaEntreRepasos) {
                    call.respond(HttpStatusCode.TooManyRequests, RespuestaError(MENSAJE_REPASO_MUY_SEGUIDO))
                    return@post
                }
                val datos = consultar {
                    // Sus datos agregados, como el estudio del profesor, pero SIN las notas del profesor para el tutor
                    val agregados = agregarAlumno(
                        d.repositorio.intentos(yo.id),
                        d.repositorio.fallos(yo.id),
                        d.repositorio.pistas(yo.id),
                        null,
                        buscador.titulosPara(yo.id),
                    )
                    agregados.copy(ejemplosDeFallo = ejemplosDeFallo(agregados.porPaso, d.repositorio.intentosCompletos(yo.id, 60)))
                }
                if (datos.intentos == 0) {
                    call.respond(HttpStatusCode.Conflict, RespuestaError(MENSAJE_SIN_MISIONES_JUGADAS))
                    return@post
                }
                val repaso = d.repasos.repasar(datos, ahora.toString())
                ultimos[yo.id] = ahora to repaso
                call.respond(repaso)
            }

            get("/repaso/pdf") {
                val yo = call.principal<UsuarioAutenticado>()!!
                val (cuando, repaso) = ultimos[yo.id] ?: run {
                    call.respond(HttpStatusCode.NotFound, RespuestaError(MENSAJE_SIN_REPASO))
                    return@get
                }
                val nombre = consultar { d.usuarios.buscarPorId(yo.id) }?.nombreVisible?.takeIf { it.isNotBlank() } ?: "alumno"
                val fecha = cuando.atZone(d.zona).toLocalDate()
                call.response.header(
                    HttpHeaders.ContentDisposition,
                    ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, nombreArchivoRepaso(nombre, fecha.toString())).toString(),
                )
                call.respondBytes(pdfDeRepaso(repaso, nombre, cuando, d.zona), ContentType.Application.Pdf)
            }
        }
    }
}

/** «Repaso_Ana_Lopez_2026-11-29.pdf»: sin tildes ni símbolos, para que valga en cualquier sistema. */
fun nombreArchivoRepaso(nombre: String, fecha: String): String {
    val limpio = java.text.Normalizer.normalize(nombre.trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace(Regex("\\s+"), "_").replace(Regex("[^A-Za-z0-9_-]"), "")
    return "Repaso_${limpio.ifEmpty { "alumno" }}_$fecha.pdf"
}

/** El repaso en una hoja A4: título con el nombre y la fecha, cómo vas, lo que haces bien, lo que te cuesta y el consejo. */
fun pdfDeRepaso(r: Repaso, nombre: String, cuando: Instant, zona: ZoneId): ByteArray {
    val fecha = cuando.atZone(zona).format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-ES")))
    return PdfSencillo("Repaso de $nombre")
        .titulo("Repaso de tus misiones")
        .subtitulo("$nombre · $fecha · Cooking Code")
        .separador()
        .apartado("Cómo vas")
        .parrafo(r.resumen)
        .apartado("Lo que haces bien")
        .apply { if (r.loQueHacesBien.isEmpty()) parrafo("Sigue jugando y aquí aparecerá lo que haces bien.") else r.loQueHacesBien.forEach { punto(it) } }
        .apartado("Lo que te cuesta")
        .apply { if (r.loQueTeCuesta.isEmpty()) parrafo("No hay nada que se te atasque: ¡buen trabajo!") else r.loQueTeCuesta.forEach { punto(it) } }
        .apartado("Un consejo")
        .parrafo(r.consejo)
        .nota(if (r.origen == "gemini") "Repaso hecho con Gemini a partir de tus misiones." else "Repaso calculado a partir de tus misiones.")
        .bytes()
}
