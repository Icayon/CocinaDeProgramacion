package cocina.server.auth

import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Límite de peticiones por clave (la dirección IP) en una ventana deslizante, en memoria:
 * se pierde al reiniciar el servidor y no se comparte entre varias instancias (basta para la demo).
 * @param maximo peticiones permitidas en cada [ventana]; 0 o menos lo desactiva.
 */
class LimiteDeIntentos(
    private val maximo: Int,
    private val ventana: Duration = Duration.ofMinutes(15),
    private val reloj: Clock = Clock.systemUTC(),
) {
    private val marcas = HashMap<String, ArrayDeque<Instant>>()

    val activo: Boolean get() = maximo > 0

    /**
     * Apunta una petición de [clave]. Devuelve null si está permitida, o cuánto falta para que vuelva
     * a estarlo (para la cabecera Retry-After). Las que superan el límite no cuentan.
     */
    @Synchronized
    fun intentar(clave: String): Duration? {
        if (!activo) return null
        val ahora = reloj.instant()
        val desde = ahora.minus(ventana)
        if (marcas.size > MAX_CLAVES) marcas.values.removeAll { cola -> cola.last() <= desde }

        val cola = marcas.getOrPut(clave) { ArrayDeque() }
        while (cola.isNotEmpty() && cola.first() <= desde) cola.removeFirst()
        if (cola.size >= maximo) return Duration.between(desde, cola.first()).coerceAtLeast(Duration.ofSeconds(1))
        cola.addLast(ahora)
        return null
    }

    private companion object {
        /** Por encima de este número de IP se borran las que ya no tienen peticiones en la ventana. */
        const val MAX_CLAVES = 10_000
    }
}
