package cocina.server

import cocina.server.auth.Contrasenas
import cocina.server.auth.TokensLocales
import cocina.server.auth.configurarAutenticacion
import cocina.server.demo.CargadorDemo
import cocina.server.demo.RepositorioDemoExposed
import cocina.server.demo.ResultadoCarga
import cocina.server.intentos.RepositorioIntentos
import cocina.server.intentos.RepositorioIntentosExposed
import cocina.server.plugins.configurarCors
import cocina.server.plugins.configurarSerializacion
import cocina.server.misiones.GeneradorMisiones
import cocina.server.misiones.RepositorioMisionesExposed
import cocina.server.recetas.BuscadorRecetas
import cocina.server.recetas.CatalogoRecetas
import cocina.server.recetas.ErrorDeReceta
import cocina.server.profesor.GeneradorEstudios
import cocina.server.profesor.RepositorioProfesorExposed
import cocina.server.routes.ConfigRegistro
import cocina.server.routes.DependenciasAuth
import cocina.server.routes.DependenciasMisiones
import cocina.server.routes.DependenciasProfesor
import cocina.server.routes.DependenciasTutor
import cocina.server.alumno.GeneradorRepasos
import cocina.server.routes.DependenciasAlumno
import cocina.server.routes.rutasDeAlumno
import cocina.server.routes.rutasDeAuth
import cocina.server.routes.rutasDeIntentos
import cocina.server.routes.rutasDePistas
import cocina.server.routes.rutasDeProfesor
import cocina.server.routes.rutasDeRecetas
import cocina.server.routes.rutasDeSalud
import cocina.server.tutor.ClienteGeminiGoogle
import cocina.server.tutor.RepositorioTutorExposed
import cocina.server.tutor.Tutor
import cocina.server.usuarios.RepositorioUsuariosExposed
import cocina.server.usuarios.UsuariosDePrueba
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import java.io.File
import java.net.BindException
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.seconds

private val log = LoggerFactory.getLogger("cocina.server")

fun main() {
    val config = try {
        Config.cargar()
    } catch (e: ConfigException) {
        System.err.println("\n✖ No se puede arrancar el servidor.\n${e.message}\n")
        exitProcess(1)
    }
    log.info("Configuración cargada: {}", config)

    val recetas = try {
        CatalogoRecetas.cargar(File(config.nivelesDir))
    } catch (e: ErrorDeReceta) {
        System.err.println("\n✖ No se pueden cargar las recetas.\n${e.message}\n")
        exitProcess(1)
    }
    log.info("Recetas cargadas de {}: {}", config.nivelesDir, recetas.todos.joinToString { it.id })

    val baseDeDatos = BaseDeDatos(config.baseDeDatos)
    val migrado = baseDeDatos.migrar()
    if (!migrado) {
        log.warn("El servidor arranca SIN las migraciones aplicadas (ver el aviso anterior). " +
            "Comprueba /api/health/db y reinicia el servidor cuando Tiger responda.")
    }

    val auth = DependenciasAuth(
        usuarios = RepositorioUsuariosExposed(baseDeDatos.database),
        contrasenas = Contrasenas(),
        tokens = TokensLocales(config.jwtSecret),
        loginPruebaActivo = config.loginPruebaActivo,
        registro = config.registro,
    )
    avisarDelRegistro(config.registro, config.loginPruebaActivo)
    if (config.loginPruebaActivo) {
        log.warn("Login de prueba ACTIVO (LOGIN_PRUEBA_ACTIVO=true): sus contraseñas son públicas. " +
            "Desactívalo en una demo abierta.")
        crearUsuariosDePrueba(auth, migrado)
        if (config.datosDemo) cargarDatosDemo(auth, recetas, baseDeDatos, migrado)
    } else if (config.datosDemo) {
        log.warn("DATOS_DEMO=true no hace nada sin LOGIN_PRUEBA_ACTIVO=true: la demo es de los usuarios de prueba.")
    }

    // El tutor: pistas con Gemini (GEMINI_API_KEY y GEMINI_MODEL); si no responde en 10 s, predefinidas.
    // El cliente admite hasta 25 s porque el estudio del profesor es más largo (en la prueba real tardó
    // 8,3 s); cada uso pone su propio límite: 10 s las pistas (el alumno espera) y 25 s los estudios.
    val gemini = ClienteGeminiGoogle(config.geminiApiKey, config.geminiModel, tiempoMaximoMs = 25_000)
    val tutor = DependenciasTutor(Tutor(gemini), RepositorioTutorExposed(baseDeDatos.database))
    // Panel del profesor: estudios con Gemini (si falla o tarda más de 25 s, calculados solo con los datos).
    val profesor = DependenciasProfesor(
        auth.usuarios,
        RepositorioProfesorExposed(baseDeDatos.database),
        GeneradorEstudios(gemini, tiempoMaximo = 25.seconds),
    )
    // Misiones personales: Gemini escribe un borrador que el servidor valida simulando la solución.
    val misiones = DependenciasMisiones(
        RepositorioMisionesExposed(baseDeDatos.database),
        GeneradorMisiones(gemini, recetas, tiempoMaximo = 25.seconds),
    )

    val servidor = embeddedServer(Netty, port = config.puerto, host = "0.0.0.0") {
        modulo(
            config.clientUrl,
            auth,
            recetas,
            RepositorioIntentosExposed(baseDeDatos.database),
            tutor,
            profesor,
            misiones,
            comprobarBaseDeDatos = baseDeDatos::comprobar,
            // Repaso del alumno («revisa mis tareas»): Gemini con 15 s como mucho; si no, calculado con los datos.
            alumno = DependenciasAlumno(profesor.repositorio, profesor.usuarios, GeneradorRepasos(gemini, tiempoMaximo = 15.seconds)),
        )
    }
    Runtime.getRuntime().addShutdownHook(
        Thread {
            gemini.close()
            baseDeDatos.close()
        },
    )
    try {
        servidor.start(wait = false)
    } catch (e: BindException) {
        System.err.println("\n✖ El puerto ${config.puerto} ya está ocupado por otro programa.\n" +
            "Cierra ese programa o cambia PORT en el .env (y la dirección en server/http-client.env.json).\n")
        baseDeDatos.close()
        exitProcess(1)
    }
    log.info("Servidor en http://localhost:{}", config.puerto)
    Thread.currentThread().join()
}

/** Registro abierto de la demo (D15): deja claro en el log qué está abierto. */
private fun avisarDelRegistro(registro: ConfigRegistro, loginPruebaActivo: Boolean) {
    if (!registro.activo) {
        log.info("Registro de usuarios cerrado (REGISTRO_ACTIVO=false).")
        return
    }
    val limite = if (registro.limitePorIp > 0) "${registro.limitePorIp} por IP cada 15 minutos" else "sin límite por IP"
    if (registro.profesorActivo) {
        log.warn("Registro de PROFESORES ABIERTO (REGISTRO_PROFESOR_ACTIVO=true): cualquiera puede crearse una cuenta " +
            "de profesor y ver todos los alumnos. Ciérralo en una demo abierta ({}).", limite)
    } else {
        log.info("Registro abierto solo para alumnos ({}).", limite)
    }
    if (!loginPruebaActivo) {
        log.warn("POST /api/auth/login sigue activo para los usuarios registrados (REGISTRO_ACTIVO=true). Si la base " +
            "de datos aún tiene los usuarios de prueba, sus contraseñas públicas siguen valiendo: bórralos.")
    }
}

private fun crearUsuariosDePrueba(auth: DependenciasAuth, migrado: Boolean) {
    if (!migrado) {
        log.warn("No se crean los usuarios de prueba porque las migraciones no se aplicaron.")
        return
    }
    try {
        val creados = UsuariosDePrueba.crear(auth.usuarios, auth.contrasenas)
        log.info("Usuarios de prueba: {} creados, {} ya existían.", creados, UsuariosDePrueba.lista.size - creados)
    } catch (e: Exception) {
        log.warn("No se pudieron crear los usuarios de prueba: {}", e.message)
    }
}

/** DATOS_DEMO=true: carga los intentos y pistas de ana, luis y sara si aún no están (docs/DEMO.md). */
private fun cargarDatosDemo(auth: DependenciasAuth, recetas: CatalogoRecetas, baseDeDatos: BaseDeDatos, migrado: Boolean) {
    if (!migrado) {
        log.warn("No se cargan los datos de demo porque las migraciones no se aplicaron.")
        return
    }
    try {
        when (val r = CargadorDemo(RepositorioDemoExposed(baseDeDatos.database), auth.usuarios, recetas).cargarSiFalta()) {
            is ResultadoCarga.Cargada ->
                log.info("Datos de demo cargados: {} intentos, {} fallos y {} pistas.", r.intentos, r.fallos, r.pistas)
            ResultadoCarga.YaEstaba -> log.info("Datos de demo: ya estaban cargados, no se toca nada.")
            is ResultadoCarga.FaltanUsuarios ->
                log.warn("No se cargan los datos de demo: faltan los usuarios {}.", r.usuarios.joinToString())
        }
    } catch (e: Exception) {
        log.warn("No se pudieron cargar los datos de demo: {}", e.message)
    }
}

@Serializable
data class RespuestaError(val error: String)

/** La base de datos falló en mitad de una petición: se responde 503 en lugar de 500. */
class BaseDeDatosNoDisponible(causa: Throwable) : RuntimeException(causa.message, causa)

/** Módulo de Ktor. Recibe las dependencias para poder probarlo sin base de datos real. */
fun Application.modulo(
    clientUrl: String,
    auth: DependenciasAuth,
    recetas: CatalogoRecetas,
    intentos: RepositorioIntentos,
    tutor: DependenciasTutor,
    profesor: DependenciasProfesor,
    misiones: DependenciasMisiones,
    comprobarBaseDeDatos: () -> Unit,
    // Repaso que pide el alumno; por defecto, sin IA (los tests que no lo usan no tienen que pasarlo).
    alumno: DependenciasAlumno = DependenciasAlumno(profesor.repositorio, profesor.usuarios, GeneradorRepasos(null)),
) {
    configurarSerializacion()
    configurarCors(clientUrl)
    install(CallLogging)
    install(StatusPages) {
        exception<BaseDeDatosNoDisponible> { call, causa ->
            log.warn("La base de datos no responde: {}", causa.message)
            call.respond(
                HttpStatusCode.ServiceUnavailable,
                RespuestaError("La base de datos no responde. Inténtalo de nuevo en unos segundos."),
            )
        }
        exception<Throwable> { call, causa ->
            log.error("Error no controlado", causa)
            call.respond(HttpStatusCode.InternalServerError, RespuestaError("Error interno del servidor"))
        }
    }
    configurarAutenticacion(auth.tokens)
    val buscador = BuscadorRecetas(recetas, misiones.repositorio)
    routing {
        rutasDeSalud(comprobarBaseDeDatos)
        rutasDeAuth(auth)
        rutasDeRecetas(buscador)
        rutasDeIntentos(buscador, intentos)
        rutasDePistas(buscador, intentos, tutor)
        rutasDeProfesor(buscador, profesor, misiones)
        rutasDeAlumno(buscador, alumno)
    }
}
