package cocina.server

import cocina.server.plugins.configurarCors
import cocina.server.plugins.configurarSerializacion
import cocina.server.routes.rutasDeSalud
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
import java.net.BindException
import kotlin.system.exitProcess

private val log = LoggerFactory.getLogger("cocina.server")

fun main() {
    val config = try {
        Config.cargar()
    } catch (e: ConfigException) {
        System.err.println("\n✖ No se puede arrancar el servidor.\n${e.message}\n")
        exitProcess(1)
    }
    log.info("Configuración cargada: {}", config)

    val baseDeDatos = BaseDeDatos(config.baseDeDatos)
    if (!baseDeDatos.migrar()) {
        log.warn("El servidor arranca SIN las migraciones aplicadas (ver el aviso anterior). " +
            "Comprueba /api/health/db y reinicia el servidor cuando Tiger responda.")
    }

    val servidor = embeddedServer(Netty, port = config.puerto, host = "0.0.0.0") {
        modulo(config.clientUrl, comprobarBaseDeDatos = baseDeDatos::comprobar)
    }
    Runtime.getRuntime().addShutdownHook(Thread { baseDeDatos.close() })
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

@Serializable
data class RespuestaError(val error: String)

/** Módulo de Ktor. Recibe las dependencias para poder probarlo sin base de datos real. */
fun Application.modulo(clientUrl: String, comprobarBaseDeDatos: () -> Unit) {
    configurarSerializacion()
    configurarCors(clientUrl)
    install(CallLogging)
    install(StatusPages) {
        exception<Throwable> { call, causa ->
            log.error("Error no controlado", causa)
            call.respond(HttpStatusCode.InternalServerError, RespuestaError("Error interno del servidor"))
        }
    }
    routing {
        rutasDeSalud(comprobarBaseDeDatos)
    }
}
