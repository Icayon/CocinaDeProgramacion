package cocina.server.plugins

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import kotlinx.serialization.json.Json

/** JSON compartido por toda la API. */
val jsonApi = Json {
    ignoreUnknownKeys = true // el cliente puede mandar campos de más sin romper nada
    explicitNulls = false // los campos null no se envían
    encodeDefaults = true
}

fun Application.configurarSerializacion() {
    install(ContentNegotiation) {
        json(jsonApi)
    }
}
