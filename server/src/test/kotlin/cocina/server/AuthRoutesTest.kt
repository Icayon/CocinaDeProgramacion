package cocina.server

import cocina.server.auth.TokensLocales
import cocina.server.auth.soloProfesor
import cocina.server.plugins.jsonApi
import cocina.server.routes.ConfigRegistro
import cocina.server.routes.DatosUsuario
import cocina.server.routes.DependenciasAuth
import cocina.server.routes.RespuestaLogin
import cocina.server.usuarios.RepositorioUsuarios
import cocina.server.usuarios.Rol
import cocina.server.usuarios.UsuariosDePrueba
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AuthRoutesTest {
    private val web = "http://localhost:5173"
    private val rutaProfesor = "/api/prueba/solo-profesor"

    /** Arranca el módulo con usuarios en memoria y una ruta de profesor que solo existe en el test. */
    private fun conServidor(
        auth: DependenciasAuth = authDePrueba(),
        prueba: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            moduloDePrueba(auth)
            routing {
                soloProfesor { get(rutaProfesor) { call.respondText("hola, profe") } }
            }
        }
        prueba()
    }

    private suspend fun HttpClient.login(usuario: String, contrasena: String): HttpResponse =
        post("/api/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"usuario":"$usuario","contrasena":"$contrasena"}""")
        }

    private suspend fun HttpClient.tokenDe(usuario: String, contrasena: String): String =
        jsonApi.decodeFromString<RespuestaLogin>(login(usuario, contrasena).bodyAsText()).token

    private suspend fun HttpClient.getConToken(ruta: String, token: String) =
        get(ruta) { header(HttpHeaders.Authorization, "Bearer $token") }

    // ── Login ────────────────────────────────────────────────────────────

    @Test
    fun loginCorrectoDevuelveTokenYDatos() = conServidor {
        val antes = Instant.now()
        val respuesta = client.login("profe", "Cocina-Profe-2026")
        assertEquals(HttpStatusCode.OK, respuesta.status)

        val cuerpo = jsonApi.decodeFromString<RespuestaLogin>(respuesta.bodyAsText())
        assertTrue(cuerpo.token.count { it == '.' } == 2, "debe ser un JWT")
        assertEquals("profe", cuerpo.usuario.usuario)
        assertEquals("Profe Marta", cuerpo.usuario.nombre)
        assertEquals(Rol.PROFESOR, cuerpo.usuario.rol)
        // Caduca a las 8 horas (con margen por el tiempo del test).
        val caduca = Duration.between(antes, Instant.parse(cuerpo.caducaEn))
        assertTrue(caduca > Duration.ofHours(8).minusMinutes(1) && caduca <= Duration.ofHours(8))
        // El rol va en minúsculas en el JSON.
        assertTrue(""""rol":"profesor"""" in respuesta.bodyAsText())
    }

    @Test
    fun elNombreDeUsuarioNoDistingueMayusculas() = conServidor {
        assertEquals(HttpStatusCode.OK, client.login(" Ana ", "Cocina-Alumno-2026").status)
    }

    @Test
    fun contrasenaIncorrectaDevuelve401Generico() = conServidor {
        val respuesta = client.login("ana", "no-es-esta")
        assertEquals(HttpStatusCode.Unauthorized, respuesta.status)
        assertEquals("""{"error":"Usuario o contraseña incorrectos"}""", respuesta.bodyAsText())
    }

    @Test
    fun usuarioInexistenteDevuelveElMismo401() = conServidor {
        val respuesta = client.login("nadie", "Cocina-Alumno-2026")
        assertEquals(HttpStatusCode.Unauthorized, respuesta.status)
        assertEquals("""{"error":"Usuario o contraseña incorrectos"}""", respuesta.bodyAsText())
    }

    @Test
    fun peticionSinDatosDevuelve400() = conServidor {
        val vacia = client.post("/api/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"usuario":"ana"}""")
        }
        assertEquals(HttpStatusCode.BadRequest, vacia.status)
        val malFormada = client.post("/api/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("esto no es JSON")
        }
        assertEquals(HttpStatusCode.BadRequest, malFormada.status)
    }

    @Test
    fun sinLoginDePruebaNiRegistroLaRutaNoExiste() = conServidor(
        authDePrueba(loginPruebaActivo = false, registro = ConfigRegistro(activo = false)),
    ) {
        assertEquals(HttpStatusCode.NotFound, client.login("profe", "Cocina-Profe-2026").status)
    }

    @Test
    fun conElRegistroActivoElLoginSigueExistiendoSinLosUsuariosDePrueba() = conServidor(
        authDePrueba(usuarios = RepositorioUsuariosEnMemoria(), loginPruebaActivo = false),
    ) {
        // Sin usuarios de prueba, profe no existe: 401 (no 404), para que los registrados puedan volver a entrar.
        assertEquals(HttpStatusCode.Unauthorized, client.login("profe", "Cocina-Profe-2026").status)
    }

    @Test
    fun siLaBaseDeDatosFallaDevuelve503() {
        val rota = object : RepositorioUsuarios by RepositorioUsuariosEnMemoria() {
            override fun buscarPorNombreUsuario(nombreUsuario: String) = error("sin conexión")
        }
        conServidor(authDePrueba(usuarios = rota)) {
            assertEquals(HttpStatusCode.ServiceUnavailable, client.login("profe", "Cocina-Profe-2026").status)
        }
    }

    // ── /api/auth/yo y tokens ────────────────────────────────────────────

    @Test
    fun yoDevuelveLosDatosDelToken() = conServidor {
        val token = client.tokenDe("luis", "Cocina-Alumno-2026")
        val respuesta = client.getConToken("/api/auth/yo", token)
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val datos = jsonApi.decodeFromString<DatosUsuario>(respuesta.bodyAsText())
        assertEquals("luis", datos.usuario)
        assertEquals(Rol.ALUMNO, datos.rol)
    }

    @Test
    fun sinTokenDevuelve401() = conServidor {
        val respuesta = client.get("/api/auth/yo")
        assertEquals(HttpStatusCode.Unauthorized, respuesta.status)
        assertEquals("""{"error":"Token no válido o caducado"}""", respuesta.bodyAsText())
    }

    @Test
    fun tokenInvalidoDevuelve401() = conServidor {
        assertEquals(HttpStatusCode.Unauthorized, client.getConToken("/api/auth/yo", "esto.no.vale").status)
    }

    @Test
    fun tokenFirmadoConOtraClaveDevuelve401() = conServidor {
        val usuario = repositorioConUsuariosDePrueba().buscarPorNombreUsuario("profe")!!
        val falso = TokensLocales("otra-clave-distinta-de-al-menos-32-caracteres").emitir(usuario).token
        assertEquals(HttpStatusCode.Unauthorized, client.getConToken("/api/auth/yo", falso).status)
    }

    @Test
    fun tokenCaducadoDevuelve401() {
        val auth = authDePrueba()
        val usuario = auth.usuarios.buscarPorNombreUsuario("ana")!!
        // Emitido hace 9 horas: caducó hace 1.
        val haceNueveHoras = Clock.fixed(Instant.now().minus(Duration.ofHours(9)), ZoneOffset.UTC)
        val caducado = TokensLocales(SECRETO_DE_PRUEBA, reloj = haceNueveHoras).emitir(usuario).token
        conServidor(auth) {
            assertEquals(HttpStatusCode.Unauthorized, client.getConToken("/api/auth/yo", caducado).status)
        }
    }

    @Test
    fun unUsuarioBorradoDejaDeEntrarAunqueSuTokenSigaVigente() {
        val usuarios = repositorioConUsuariosDePrueba()
        conServidor(authDePrueba(usuarios = usuarios)) {
            val token = client.tokenDe("sara", "Cocina-Alumno-2026")
            usuarios.borrar("sara")
            assertEquals(HttpStatusCode.Unauthorized, client.getConToken("/api/auth/yo", token).status)
        }
    }

    // ── Rutas de profesor ────────────────────────────────────────────────

    @Test
    fun rutaDeProfesorConTokenDeAlumnoDevuelve403() = conServidor {
        val token = client.tokenDe("ana", "Cocina-Alumno-2026")
        val respuesta = client.getConToken(rutaProfesor, token)
        assertEquals(HttpStatusCode.Forbidden, respuesta.status)
        assertEquals("""{"error":"Solo para el rol profesor"}""", respuesta.bodyAsText())
    }

    @Test
    fun rutaDeProfesorConTokenDeProfesorFunciona() = conServidor {
        val token = client.tokenDe("profe", "Cocina-Profe-2026")
        val respuesta = client.getConToken(rutaProfesor, token)
        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals("hola, profe", respuesta.bodyAsText())
    }

    @Test
    fun rutaDeProfesorSinTokenDevuelve401() = conServidor {
        assertEquals(HttpStatusCode.Unauthorized, client.get(rutaProfesor).status)
    }

    // ── CORS y usuarios de prueba ────────────────────────────────────────

    @Test
    fun corsPermiteLaCabeceraAuthorization() = conServidor {
        val respuesta = client.post("/api/auth/login") {
            header(HttpHeaders.Origin, web)
        }
        // Preflight del navegador antes de mandar el token.
        val preflight = client.request("/api/auth/yo") {
            method = HttpMethod.Options
            header(HttpHeaders.Origin, web)
            header(HttpHeaders.AccessControlRequestMethod, "GET")
            header(HttpHeaders.AccessControlRequestHeaders, "authorization")
        }
        assertEquals(HttpStatusCode.OK, preflight.status)
        assertTrue("authorization" in preflight.headers[HttpHeaders.AccessControlAllowHeaders].orEmpty().lowercase())
        assertEquals(web, respuesta.headers[HttpHeaders.AccessControlAllowOrigin])
    }

    @Test
    fun losUsuariosDePruebaSeGuardanConBcryptYNoSeDuplican() {
        val usuarios = repositorioConUsuariosDePrueba()
        val profe = usuarios.buscarPorNombreUsuario("profe")!!
        assertTrue(profe.hashContrasena!!.startsWith("\$2a\$"), "hash bcrypt")
        assertTrue("Cocina-Profe-2026" !in profe.hashContrasena!!)
        // Una segunda llamada (otro arranque del servidor) no crea nada ni cambia el hash.
        assertEquals(0, UsuariosDePrueba.crear(usuarios, contrasenasDePrueba))
        assertEquals(profe.hashContrasena, usuarios.buscarPorNombreUsuario("profe")!!.hashContrasena)
    }
}
