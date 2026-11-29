package cocina.server

import cocina.server.auth.LimiteDeIntentos
import cocina.server.plugins.jsonApi
import cocina.server.profesor.ResumenClase
import cocina.server.routes.ConfigRegistro
import cocina.server.routes.DatosUsuario
import cocina.server.routes.DependenciasAuth
import cocina.server.routes.DetalleAlumno
import cocina.server.routes.RespuestaErrorCampo
import cocina.server.routes.RespuestaLogin
import cocina.server.routes.ResumenAlumno
import cocina.server.usuarios.Rol
import cocina.shared.jsonCocina
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RegistroRoutesTest {
    private class Entorno(val registro: ConfigRegistro = ConfigRegistro(limitePorIp = 0), reloj: Clock = Clock.systemUTC()) {
        val usuarios = repositorioConUsuariosDePrueba()
        val intentos = RepositorioIntentosEnMemoria()
        val tutorRepo = RepositorioTutorEnMemoria()
        val geminiEstudio = GeminiFalso()
        val profesor = profesorDePrueba(usuarios, intentos, tutorRepo, geminiEstudio)
        val auth: DependenciasAuth = authDePrueba(
            usuarios,
            registro = registro,
            limiteRegistro = LimiteDeIntentos(registro.limitePorIp, Duration.ofMinutes(15), reloj),
        )
    }

    /** Reloj que solo avanza cuando el test lo pide. */
    private class RelojManual(var ahora: Instant = Instant.parse("2026-11-28T10:00:00Z")) : Clock() {
        override fun instant() = ahora
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
    }

    private fun conServidor(entorno: Entorno = Entorno(), prueba: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                moduloDePrueba(
                    auth = entorno.auth,
                    intentos = entorno.intentos,
                    tutor = tutorDePrueba(repositorio = entorno.tutorRepo),
                    profesor = entorno.profesor,
                )
            }
            prueba()
        }

    private suspend fun HttpClient.registro(cuerpo: String): HttpResponse =
        post("/api/auth/registro") {
            contentType(ContentType.Application.Json)
            setBody(cuerpo)
        }

    private suspend fun HttpClient.registrar(
        usuario: String,
        rol: String = "alumno",
        nombre: String = "Persona Nueva",
        contrasena: String = "una-contrasena-larga",
    ) = registro("""{"usuario":"$usuario","nombre":"$nombre","contrasena":"$contrasena","rol":"$rol"}""")

    private suspend fun HttpClient.login(usuario: String, contrasena: String) =
        post("/api/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"usuario":"$usuario","contrasena":"$contrasena"}""")
        }

    private suspend fun HttpClient.conToken(token: String, ruta: String) =
        get(ruta) { header(HttpHeaders.Authorization, "Bearer $token") }

    private suspend fun HttpClient.postConToken(token: String, ruta: String, cuerpo: String = "{}") =
        post(ruta) {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(cuerpo)
        }

    private suspend fun HttpResponse.comoLogin() = jsonApi.decodeFromString<RespuestaLogin>(bodyAsText())

    private suspend fun HttpResponse.comoErrorCampo() = jsonApi.decodeFromString<RespuestaErrorCampo>(bodyAsText())

    private suspend fun HttpClient.tokenDe(usuario: String, contrasena: String) = login(usuario, contrasena).comoLogin().token

    // ── Registro correcto ────────────────────────────────────────────────

    @Test
    fun registraUnAlumnoYDevuelveLoMismoQueElLogin() {
        val entorno = Entorno()
        conServidor(entorno) {
            val respuesta = client.registrar("Nuevo_Alumno1", nombre = "  Nuria  ")
            assertEquals(HttpStatusCode.Created, respuesta.status)
            val cuerpo = respuesta.comoLogin()
            assertTrue(cuerpo.token.count { it == '.' } == 2, "debe ser un JWT")
            assertNotNull(Instant.parse(cuerpo.caducaEn))
            assertEquals("nuevo_alumno1", cuerpo.usuario.usuario, "se guarda en minúsculas")
            assertEquals("Nuria", cuerpo.usuario.nombre)
            assertEquals(Rol.ALUMNO, cuerpo.usuario.rol)

            // En el repositorio, solo el hash bcrypt; y con la contraseña puede volver a entrar.
            val guardado = entorno.usuarios.buscarPorNombreUsuario("nuevo_alumno1")!!
            assertTrue(guardado.hashContrasena!!.startsWith("$2"), "hash bcrypt")
            assertTrue("una-contrasena-larga" !in guardado.hashContrasena!!)
            assertEquals(null, guardado.auth0Sub)
            assertEquals(HttpStatusCode.OK, client.login("NUEVO_ALUMNO1", "una-contrasena-larga").status)
        }
    }

    @Test
    fun registraUnProfesorQueEntraEnLasRutasDeProfesor() = conServidor {
        val respuesta = client.registrar("profe_nueva", rol = "profesor")
        assertEquals(HttpStatusCode.Created, respuesta.status)
        val cuerpo = respuesta.comoLogin()
        assertEquals(Rol.PROFESOR, cuerpo.usuario.rol)
        assertEquals(HttpStatusCode.OK, client.conToken(cuerpo.token, "/api/profesor/alumnos").status)
    }

    @Test
    fun elTokenDelNuevoUsuarioSirveEnYo() = conServidor {
        val token = client.registrar("marco").comoLogin().token
        val respuesta = client.conToken(token, "/api/auth/yo")
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val datos = jsonApi.decodeFromString<DatosUsuario>(respuesta.bodyAsText())
        assertEquals("marco", datos.usuario)
        assertEquals(Rol.ALUMNO, datos.rol)
    }

    @Test
    fun unAlumnoRecienRegistradoNoEntraEnRutasDeProfesor() = conServidor {
        val token = client.registrar("curioso").comoLogin().token
        for (ruta in listOf("/api/profesor/alumnos", "/api/profesor/clase")) {
            assertEquals(HttpStatusCode.Forbidden, client.conToken(token, ruta).status, ruta)
        }
    }

    // ── Errores ──────────────────────────────────────────────────────────

    @Test
    fun usuarioDuplicadoDevuelve409AunqueCambienLasMayusculas() = conServidor {
        assertEquals(HttpStatusCode.Created, client.registrar("repetido").status)
        assertEquals(HttpStatusCode.Conflict, client.registrar("repetido").status)
        val otrasMayusculas = client.registrar("RePeTiDo", rol = "profesor")
        assertEquals(HttpStatusCode.Conflict, otrasMayusculas.status)
        assertEquals("""{"error":"Ese nombre de usuario ya existe"}""", otrasMayusculas.bodyAsText())
        // Tampoco se puede quitar el nombre a un usuario de prueba.
        assertEquals(HttpStatusCode.Conflict, client.registrar("Profe", rol = "profesor").status)
    }

    @Test
    fun contrasenaCortaOLargaDevuelve400ConElCampo() = conServidor {
        val corta = client.registrar("pepa", contrasena = "1234567")
        assertEquals(HttpStatusCode.BadRequest, corta.status)
        assertEquals("contrasena", corta.comoErrorCampo().campo)
        // 37 «ñ» son 74 bytes en UTF-8: más que el límite de bcrypt, aunque sean 37 letras.
        val larga = client.registrar("pepa", contrasena = "ñ".repeat(37))
        assertEquals(HttpStatusCode.BadRequest, larga.status)
        assertEquals("contrasena", larga.comoErrorCampo().campo)
        // 8 bytes justos sí vale.
        assertEquals(HttpStatusCode.Created, client.registrar("pepa", contrasena = "12345678").status)
    }

    @Test
    fun rolInvalidoDevuelve400() = conServidor {
        for (rol in listOf("admin", "", "alumnos")) {
            val respuesta = client.registrar("rolraro", rol = rol)
            assertEquals(HttpStatusCode.BadRequest, respuesta.status, rol)
            assertEquals("rol", respuesta.comoErrorCampo().campo)
        }
    }

    @Test
    fun nombreDeUsuarioConCaracteresRarosDevuelve400() = conServidor {
        for (usuario in listOf("ana maría", "pepe-1", "ñandú", "a.b", "ab", "x".repeat(31), "<script>")) {
            val respuesta = client.registrar(usuario)
            assertEquals(HttpStatusCode.BadRequest, respuesta.status, usuario)
            assertEquals("usuario", respuesta.comoErrorCampo().campo, usuario)
        }
        assertEquals(HttpStatusCode.Created, client.registrar("x".repeat(30)).status)
    }

    @Test
    fun nombreVisibleVacioOLargoDevuelve400() = conServidor {
        for (nombre in listOf("", "   ", "n".repeat(41))) {
            val respuesta = client.registrar("nombre_mal", nombre = nombre)
            assertEquals(HttpStatusCode.BadRequest, respuesta.status)
            assertEquals("nombre", respuesta.comoErrorCampo().campo)
        }
    }

    @Test
    fun jsonMalFormadoDevuelve400SinCampo() = conServidor {
        val respuesta = client.registro("esto no es JSON")
        assertEquals(HttpStatusCode.BadRequest, respuesta.status)
        assertEquals(null, respuesta.comoErrorCampo().campo)
    }

    @Test
    fun conRegistroActivoFalseLaRutaNoExiste() = conServidor(Entorno(ConfigRegistro(activo = false))) {
        assertEquals(HttpStatusCode.NotFound, client.registrar("nadie").status)
        // El login de prueba sigue funcionando.
        assertEquals(HttpStatusCode.OK, client.login("ana", "Cocina-Alumno-2026").status)
    }

    @Test
    fun conRegistroDeProfesorCerradoSoloSeRegistranAlumnos() {
        val entorno = Entorno(ConfigRegistro(profesorActivo = false, limitePorIp = 0))
        conServidor(entorno) {
            val profesor = client.registrar("quiero_ser_profe", rol = "profesor")
            assertEquals(HttpStatusCode.Forbidden, profesor.status)
            assertEquals(null, entorno.usuarios.buscarPorNombreUsuario("quiero_ser_profe"), "no se crea")
            assertEquals(HttpStatusCode.Created, client.registrar("alumna_ok").status)
        }
    }

    @Test
    fun limiteDeRegistrosPorIp() {
        val reloj = RelojManual()
        val entorno = Entorno(ConfigRegistro(limitePorIp = 3), reloj)
        conServidor(entorno) {
            assertEquals(HttpStatusCode.Created, client.registrar("uno").status)
            // Las peticiones que fallan también cuentan.
            assertEquals(HttpStatusCode.BadRequest, client.registrar("??").status)
            assertEquals(HttpStatusCode.Conflict, client.registrar("uno").status)

            val cuarta = client.registrar("cuatro")
            assertEquals(HttpStatusCode.TooManyRequests, cuarta.status)
            assertEquals((15 * 60).toString(), cuarta.headers[HttpHeaders.RetryAfter])
            assertEquals(null, entorno.usuarios.buscarPorNombreUsuario("cuatro"), "no se crea")

            reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(10))
            val espera = client.registrar("cuatro")
            assertEquals(HttpStatusCode.TooManyRequests, espera.status)
            assertEquals((5 * 60).toString(), espera.headers[HttpHeaders.RetryAfter])

            // Pasados 15 minutos desde la primera, vuelve a haber hueco.
            reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(5))
            assertEquals(HttpStatusCode.Created, client.registrar("cuatro").status)
        }
    }

    @Test
    fun detrasDelProxyElLimiteVaPorLaIpDeXRealIp() {
        val entorno = Entorno(ConfigRegistro(limitePorIp = 1, confiarEnProxy = true))
        conServidor(entorno) {
            suspend fun desde(ip: String, usuario: String) = client.post("/api/auth/registro") {
                header("X-Real-IP", ip)
                contentType(ContentType.Application.Json)
                setBody("""{"usuario":"$usuario","nombre":"Persona","contrasena":"una-contrasena-larga","rol":"alumno"}""")
            }
            assertEquals(HttpStatusCode.Created, desde("203.0.113.1", "primera").status)
            // Otra persona (otra IP real) no se queda sin hueco aunque todo llegue desde nginx.
            assertEquals(HttpStatusCode.Created, desde("203.0.113.2", "segunda").status)
            assertEquals(HttpStatusCode.TooManyRequests, desde("203.0.113.1", "tercera").status)
        }
    }

    @Test
    fun sinConfiarEnElProxyLaCabeceraXRealIpNoCuenta() {
        val entorno = Entorno(ConfigRegistro(limitePorIp = 1))
        conServidor(entorno) {
            suspend fun desde(ip: String, usuario: String) = client.post("/api/auth/registro") {
                header("X-Real-IP", ip)
                contentType(ContentType.Application.Json)
                setBody("""{"usuario":"$usuario","nombre":"Persona","contrasena":"una-contrasena-larga","rol":"alumno"}""")
            }
            assertEquals(HttpStatusCode.Created, desde("203.0.113.1", "primera").status)
            // Cambiar la cabecera no sirve para saltarse el límite.
            assertEquals(HttpStatusCode.TooManyRequests, desde("203.0.113.2", "segunda").status)
        }
    }

    @Test
    fun siLaBaseDeDatosFallaDevuelve503() {
        val rota = object : cocina.server.usuarios.RepositorioUsuarios by RepositorioUsuariosEnMemoria() {
            override fun buscarPorNombreUsuario(nombreUsuario: String) = error("sin conexión")
        }
        testApplication {
            application { moduloDePrueba(auth = authDePrueba(usuarios = rota)) }
            assertEquals(HttpStatusCode.ServiceUnavailable, client.registrar("nueva").status)
        }
    }

    // ── El resto del sistema con un alumno sin actividad ─────────────────

    @Test
    fun elPanelDelProfesorFuncionaConUnAlumnoNuevoSinActividad() {
        val entorno = Entorno()
        conServidor(entorno) {
            // Actividad previa de ana (como los datos de demo).
            val ana = client.tokenDe("ana", "Cocina-Alumno-2026")
            val programa = PROGRAMA_CORTA_EN_LA_MANO
            client.postConToken(ana, "/api/intentos", """{"recetaId":"$PATATA","programa":$programa}""")
            val intentosAntes = entorno.intentos.intentos.toList()

            val nuevo = client.registrar("sin_actividad", nombre = "Sin Actividad").comoLogin().usuario
            val profe = client.tokenDe("profe", "Cocina-Profe-2026")

            val alumnos = client.conToken(profe, "/api/profesor/alumnos")
            assertEquals(HttpStatusCode.OK, alumnos.status)
            val fila = jsonApi.decodeFromString<List<ResumenAlumno>>(alumnos.bodyAsText()).single { it.id == nuevo.id }
            assertEquals(0, fila.intentos)
            assertEquals(0, fila.fallos)
            assertEquals(0, fila.recetasResueltas)
            assertEquals(null, fila.ultimoIntento)

            val detalle = client.conToken(profe, "/api/profesor/alumnos/${nuevo.id}")
            assertEquals(HttpStatusCode.OK, detalle.status)
            val datos = jsonApi.decodeFromString<DetalleAlumno>(detalle.bodyAsText())
            assertEquals("sin_actividad", datos.alumno.usuario)
            assertTrue(datos.intentos.isEmpty() && datos.fallos.isEmpty() && datos.pistas.isEmpty())

            val estudio = client.postConToken(profe, "/api/profesor/alumnos/${nuevo.id}/estudio")
            assertEquals(HttpStatusCode.Conflict, estudio.status)
            assertTrue(entorno.geminiEstudio.prompts.isEmpty(), "no se llama a Gemini sin datos")

            val clase = client.conToken(profe, "/api/profesor/clase")
            assertEquals(HttpStatusCode.OK, clase.status)
            // ana, luis, sara y el nuevo; los intentos de la clase siguen siendo los de ana.
            val resumen = jsonApi.decodeFromString<ResumenClase>(clase.bodyAsText())
            assertEquals(4, resumen.alumnos)
            assertEquals(1, resumen.recetas.single { it.recetaId == PATATA }.alumnosQueLaIntentan)

            // El registro no toca la actividad que ya había.
            assertEquals(intentosAntes, entorno.intentos.intentos.toList())
        }
    }
}
