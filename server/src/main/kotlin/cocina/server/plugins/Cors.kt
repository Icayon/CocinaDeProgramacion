package cocina.server.plugins

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.cors.routing.CORS
import java.net.URI

/** Solo la web (CLIENT_URL, p. ej. http://localhost:5173) puede llamar a la API desde el navegador. */
fun Application.configurarCors(clientUrl: String) {
    val uri = URI(clientUrl)
    val host = if (uri.port == -1) uri.host else "${uri.host}:${uri.port}"
    install(CORS) {
        allowHost(host, schemes = listOf(uri.scheme ?: "http"))
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization) // la web manda el token: "Authorization: Bearer …"
        // para que la web lea el nombre del archivo al descargar un PDF (p. ej. el repaso del alumno)
        exposeHeader(HttpHeaders.ContentDisposition)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Options)
    }
}
