package cocina.server.auth

import at.favre.lib.crypto.bcrypt.BCrypt

/**
 * Hash y comprobación de contraseñas con bcrypt. En la base de datos solo se guarda el hash.
 * @param coste factor de trabajo de bcrypt (12 ≈ 0,25 s por comprobación). Los tests usan 4 para ir rápido.
 */
class Contrasenas(private val coste: Int = 12) {
    /** bcrypt solo usa los primeros 72 bytes; las contraseñas más largas se rechazan. */
    fun esValida(contrasena: String) = contrasena.toByteArray(Charsets.UTF_8).size in 1..MAX_BYTES

    fun hashear(contrasena: String): String {
        require(esValida(contrasena)) { "La contraseña debe tener entre 1 y $MAX_BYTES bytes" }
        return BCrypt.withDefaults().hashToString(coste, contrasena.toCharArray())
    }

    /** True si la contraseña corresponde al hash. Un hash mal formado cuenta como contraseña incorrecta. */
    fun verificar(contrasena: String, hash: String): Boolean {
        if (!esValida(contrasena)) return false
        return runCatching { BCrypt.verifyer().verify(contrasena.toCharArray(), hash).verified }.getOrDefault(false)
    }

    /**
     * Hace el mismo trabajo que [verificar] aunque el usuario no exista, para que el tiempo de
     * respuesta del login no revele qué nombres de usuario existen.
     */
    fun gastarTiempoComoSiVerificara(contrasena: String) {
        verificar(contrasena.take(MAX_BYTES / 4).ifEmpty { "x" }, hashFicticio)
    }

    private val hashFicticio by lazy { hashear("contraseña-ficticia-para-igualar-tiempos") }

    companion object {
        const val MAX_BYTES = 72
    }
}
