package cocina.server.routes

import cocina.server.BaseDeDatosNoDisponible
import cocina.server.RespuestaError
import cocina.server.auth.Contrasenas
import cocina.server.auth.MENSAJE_TOKEN_NO_VALIDO
import cocina.server.auth.TokensLocales
import cocina.server.auth.UsuarioAutenticado
import cocina.server.auth.conUsuario
import cocina.server.usuarios.RepositorioUsuarios
import cocina.server.usuarios.Rol
import cocina.server.usuarios.Usuario
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.ContentTransformationException
import io.ktor.server.request.receive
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

/** Todo lo que necesitan las rutas de autenticación. */
class DependenciasAuth(
    val usuarios: RepositorioUsuarios,
    val contrasenas: Contrasenas,
    val tokens: TokensLocales,
    val loginPruebaActivo: Boolean,
)

const val MENSAJE_CREDENCIALES_INCORRECTAS = "Usuario o contraseña incorrectos"

/**
 * POST /api/auth/login → token del login local (solo si LOGIN_PRUEBA_ACTIVO=true; si no, 404).
 * GET  /api/auth/yo    → datos del usuario del token (sirve para cualquier proveedor).
 */
fun Route.rutasDeAuth(auth: DependenciasAuth) {
    route("/api/auth") {
        if (auth.loginPruebaActivo) {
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

private fun Usuario.aDatos() = DatosUsuario(id.toString(), nombreUsuario, nombreVisible, rol)

/** Ejecuta una consulta en Dispatchers.IO; si la base de datos falla, la convierte en un 503. */
private suspend fun <T> consultar(bloque: () -> T): T = withContext(Dispatchers.IO) {
    try {
        bloque()
    } catch (e: Exception) {
        throw BaseDeDatosNoDisponible(e)
    }
}
