package cocina.server.routes

import cocina.server.RespuestaError
import cocina.server.auth.Contrasenas
import cocina.server.auth.LimiteDeIntentos
import cocina.server.auth.MENSAJE_TOKEN_NO_VALIDO
import cocina.server.auth.TokensLocales
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.conUsuario
import cocina.server.usuarios.NuevoUsuario
import cocina.server.usuarios.ReglasRegistro
import cocina.server.usuarios.RepositorioUsuarios
import cocina.server.usuarios.ResultadoValidacion
import cocina.server.usuarios.Rol
import cocina.server.usuarios.Usuario
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.origin
import io.ktor.server.request.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
data class PeticionLogin(val usuario: String = "", val contrasena: String = "") {
    override fun toString() = "PeticionLogin(usuario=$usuario)"
}

@Serializable
data class DatosUsuario(val id: String, val usuario: String, val nombre: String, val rol: Rol)

@Serializable
data class RespuestaLogin(val token: String, val caducaEn: String, val usuario: DatosUsuario)

@Serializable
data class PeticionRegistro(
    val usuario: String = "",
    val nombre: String = "",
    val contrasena: String = "",
    val rol: String = "",
) {
    override fun toString() = "PeticionRegistro(usuario=$usuario, rol=$rol)"
}

/** Error 400 del registro: [campo] dice qué dato hay que corregir (null si el JSON no se entiende). */
@Serializable
data class RespuestaErrorCampo(val error: String, val campo: String? = null)

/**
 * Registro abierto de la demo (D15), temporal hasta Auth0.
 * @param activo si es false, POST /api/auth/registro no existe (404).
 * @param profesorActivo si es false, solo se pueden registrar alumnos (403 al pedir el rol profesor).
 * @param limitePorIp registros permitidos por dirección IP cada 15 minutos; 0 lo desactiva.
 * @param confiarEnProxy si es true, la IP se lee de la cabecera `X-Real-IP`. Solo cuando el servidor está
 *   detrás de un proxy propio que la sobrescribe siempre (el nginx de Docker) y no se puede llegar a él directamente.
 */
data class ConfigRegistro(
    val activo: Boolean = true,
    val profesorActivo: Boolean = true,
    val limitePorIp: Int = 10,
    val confiarEnProxy: Boolean = false,
)

/** Todo lo que necesitan las rutas de autenticación. */
class DependenciasAuth(
    val usuarios: RepositorioUsuarios,
    val contrasenas: Contrasenas,
    val tokens: TokensLocales,
    val loginPruebaActivo: Boolean,
    val registro: ConfigRegistro = ConfigRegistro(),
    val limiteRegistro: LimiteDeIntentos = LimiteDeIntentos(registro.limitePorIp),
) {
    /**
     * El login con contraseña existe si hay usuarios de prueba o si la gente puede registrarse:
     * si no, quien se registra no podría volver a entrar cuando caduque su token.
     */
    val loginLocalActivo: Boolean get() = loginPruebaActivo || registro.activo
}

const val MENSAJE_CREDENCIALES_INCORRECTAS = "Usuario o contraseña incorrectos"
const val MENSAJE_USUARIO_EXISTE = "Ese nombre de usuario ya existe"
const val MENSAJE_PROFESOR_CERRADO = "El registro de profesores está cerrado: solo se pueden registrar alumnos"
const val MENSAJE_DEMASIADOS_REGISTROS = "Demasiados registros desde esta dirección. Espera unos minutos."

/**
 * POST /api/auth/login    → token del login local (si LOGIN_PRUEBA_ACTIVO o REGISTRO_ACTIVO; si no, 404).
 * POST /api/auth/registro → crea un alumno o un profesor y devuelve su token (si REGISTRO_ACTIVO; si no, 404).
 * GET  /api/auth/yo       → datos del usuario del token (sirve para cualquier proveedor).
 */
fun Route.rutasDeAuth(auth: DependenciasAuth) {
    route("/api/auth") {
        if (auth.registro.activo) rutaDeRegistro(auth)

        if (auth.loginLocalActivo) {
            post("/login") {
                val peticion = try {
                    call.receive<PeticionLogin>()
                } catch (e: BadRequestException) {
                    null
                } catch (e: ContentTransformationException) {
                    null
                }
                if (peticion == null || peticion.usuario.isBlank() || peticion.contrasena.isEmpty()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        RespuestaError("Envía un JSON con \"usuario\" y \"contrasena\""),
                    )
                    return@post
                }

                val usuario = consultar { auth.usuarios.buscarPorNombreUsuario(peticion.usuario.trim()) }
                val correcta = withContext(Dispatchers.Default) {
                    val hash = usuario?.hashContrasena
                    if (hash == null) {
                        // Usuario inexistente o solo de Auth0: mismo trabajo y misma respuesta.
                        auth.contrasenas.gastarTiempoComoSiVerificara(peticion.contrasena)
                        false
                    } else {
                        auth.contrasenas.verificar(peticion.contrasena, hash)
                    }
                }
                if (usuario == null || !correcta) {
                    call.respond(HttpStatusCode.Unauthorized, RespuestaError(MENSAJE_CREDENCIALES_INCORRECTAS))
                    return@post
                }

                val emitido = auth.tokens.emitir(usuario)
                call.respond(RespuestaLogin(emitido.token, emitido.caducaEn.toString(), usuario.aDatos()))
            }
        }

        conUsuario {
            get("/yo") {
                val principal = call.principal<UsuarioAutenticado>()!!
                // Se lee de la base de datos: un usuario borrado deja de entrar aunque su token no haya caducado.
                val usuario = consultar { auth.usuarios.buscarPorId(principal.id) }
                if (usuario == null) {
                    call.respond(HttpStatusCode.Unauthorized, RespuestaError(MENSAJE_TOKEN_NO_VALIDO))
                    return@get
                }
                call.respond(usuario.aDatos())
            }
        }
    }
}

/**
 * Registro abierto (solo para la demo, D15). Orden: límite por IP (429), JSON y campos (400),
 * rol profesor cerrado (403), usuario repetido (409). Cuentan para el límite todas las peticiones,
 * también las que fallan, para que no se puedan probar nombres sin freno.
 */
private fun Route.rutaDeRegistro(auth: DependenciasAuth) {
    post("/registro") {
        // La IP de la conexión, sin mirar X-Forwarded-For (lo podría falsear cualquiera). Detrás del nginx
        // de Docker la conexión siempre viene de nginx, que pone la IP real en X-Real-IP (y pisa la del cliente).
        val ipConexion = call.request.origin.remoteHost
        val ip = if (auth.registro.confiarEnProxy) call.request.headers["X-Real-IP"]?.trim()?.takeIf { it.isNotEmpty() } ?: ipConexion else ipConexion
        val espera = auth.limiteRegistro.intentar(ip)
        if (espera != null) {
            call.response.header(HttpHeaders.RetryAfter, espera.toSeconds().coerceAtLeast(1).toString())
            call.respond(HttpStatusCode.TooManyRequests, RespuestaError(MENSAJE_DEMASIADOS_REGISTROS))
            return@post
        }

        val peticion = try {
            call.receive<PeticionRegistro>()
        } catch (e: BadRequestException) {
            null
        } catch (e: ContentTransformationException) {
            null
        }
        if (peticion == null) {
            call.respond(
                HttpStatusCode.BadRequest,
                RespuestaErrorCampo("Envía un JSON con \"usuario\", \"nombre\", \"contrasena\" y \"rol\""),
            )
            return@post
        }

        val validacion = ReglasRegistro.validar(peticion.usuario, peticion.nombre, peticion.contrasena, peticion.rol)
        val datos = when (validacion) {
            is ResultadoValidacion.NoValido -> {
                call.respond(HttpStatusCode.BadRequest, RespuestaErrorCampo(validacion.mensaje, validacion.campo))
                return@post
            }
            is ResultadoValidacion.Valido -> validacion.datos
        }
        if (datos.rol == Rol.PROFESOR && !auth.registro.profesorActivo) {
            call.respond(HttpStatusCode.Forbidden, RespuestaError(MENSAJE_PROFESOR_CERRADO))
            return@post
        }
        // Comprobación rápida para no gastar bcrypt en vano; la que manda es la de crearSiNoExiste.
        if (consultar { auth.usuarios.buscarPorNombreUsuario(datos.usuario) } != null) {
            call.respond(HttpStatusCode.Conflict, RespuestaError(MENSAJE_USUARIO_EXISTE))
            return@post
        }

        val hash = withContext(Dispatchers.Default) { auth.contrasenas.hashear(datos.contrasena) }
        val creado = consultar {
            auth.usuarios.crearSiNoExiste(NuevoUsuario(datos.usuario, datos.nombre, datos.rol, hash))
        }
        val usuario = if (creado) consultar { auth.usuarios.buscarPorNombreUsuario(datos.usuario) } else null
        if (usuario == null) {
            // Otro registro con el mismo nombre ha llegado justo antes (la columna es UNIQUE).
            call.respond(HttpStatusCode.Conflict, RespuestaError(MENSAJE_USUARIO_EXISTE))
            return@post
        }

        val emitido = auth.tokens.emitir(usuario)
        call.respond(HttpStatusCode.Created, RespuestaLogin(emitido.token, emitido.caducaEn.toString(), usuario.aDatos()))
    }
}

private fun Usuario.aDatos() = DatosUsuario(id.toString(), nombreUsuario, nombreVisible, rol)
