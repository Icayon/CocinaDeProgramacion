package cocina.server.routes

import cocina.server.BaseDeDatosNoDisponible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ejecuta una consulta en Dispatchers.IO; si la base de datos falla, la convierte en un 503. */
internal suspend fun <T> consultar(bloque: () -> T): T = withContext(Dispatchers.IO) {
    try {
        bloque()
    } catch (e: Exception) {
        throw BaseDeDatosNoDisponible(e)
    }
}
