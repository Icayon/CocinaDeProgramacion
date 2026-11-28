package cocina.server.auth

import cocina.server.RespuestaError
import cocina.server.usuarios.Rol
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext
import java.util.UUID

/** Nombres de los proveedores de autenticación de Ktor. */
object Proveedores {
    const val LOCAL = "local"
    // const val AUTH0 = "auth0"   ← cuando llegue Auth0
}

/**
 * Proveedores que aceptan las rutas protegidas, en orden: vale el primero que reconozca el token.
 * Para añadir Auth0: registrar `jwt(Proveedores.AUTH0) { … }` en [configurarAutenticacion]
 * y añadirlo aquí. Las rutas no cambian.
 */
private val PROVEEDORES = arrayOf(Proveedores.LOCAL)

/**
 * Quién hace la petición. Es igual venga del login local o de Auth0:
 * cada proveedor traduce su token a este objeto, y las rutas solo ven esto.
 */
data class UsuarioAutenticado(val id: UUID, val rol: Rol)

const val MENSAJE_TOKEN_NO_VALIDO = "Token no válido o caducado"

fun Application.configurarAutenticacion(tokens: TokensLocales) {
    install(Authentication) {
        jwt(Proveedores.LOCAL) {
            verifier(tokens.verificador)
            validate { credencial ->
                val id = credencial.payload.subject?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                val rol = Rol.desde(credencial.payload.getClaim(TokensLocales.CLAIM_ROL).asString())
                if (id != null && rol != null) UsuarioAutenticado(id, rol) else null
            }
            challenge { _, _ ->
                call.respond(HttpStatusCode.Unauthorized, RespuestaError(MENSAJE_TOKEN_NO_VALIDO))
            }
        }
    }
}

/** Rutas que exigen un token válido de cualquier proveedor. Dentro: `call.principal<UsuarioAutenticado>()`. */
fun Route.conUsuario(build: Route.() -> Unit): Route = authenticate(*PROVEEDORES, build = build)

/** Rutas solo para profesores: exige token válido (401) y rol profesor (403). */
fun Route.soloProfesor(build: Route.() -> Unit): Route = conUsuario { conRol(Rol.PROFESOR, build) }

/** Rutas solo para alumnos: exige token válido (401) y rol alumno (403). */
fun Route.soloAlumno(build: Route.() -> Unit): Route = conUsuario { conRol(Rol.ALUMNO, build) }

private val ComprobarRol = createRouteScopedPlugin("ComprobarRol", ::ConfigRol) {
    val rolExigido = pluginConfig.rol
    on(AuthenticationChecked) { call ->
        val usuario = call.principal<UsuarioAutenticado>()
        when {
            usuario == null ->
                call.respond(HttpStatusCode.Unauthorized, RespuestaError(MENSAJE_TOKEN_NO_VALIDO))
            usuario.rol != rolExigido ->
                call.respond(HttpStatusCode.Forbidden, RespuestaError("Solo para el rol ${rolExigido.valor}"))
        }
    }
}

private class ConfigRol {
    var rol: Rol = Rol.PROFESOR
}

private fun Route.conRol(rol: Rol, build: Route.() -> Unit): Route {
    val ruta = createChild(SelectorDeRol(rol))
    ruta.install(ComprobarRol) { this.rol = rol }
    ruta.build()
    return ruta
}

/** Selector "transparente": no consume nada de la URL, solo sirve para colgar el plugin. */
private class SelectorDeRol(private val rol: Rol) : RouteSelector() {
    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int) =
        RouteSelectorEvaluation.Transparent

    override fun toString() = "(rol ${rol.valor})"
}
