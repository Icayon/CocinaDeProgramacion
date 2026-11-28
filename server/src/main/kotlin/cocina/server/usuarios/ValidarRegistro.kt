package cocina.server.usuarios

import cocina.server.auth.Contrasenas

/** Datos de un registro ya comprobados: el usuario en minúsculas y los textos sin espacios a los lados. */
data class DatosRegistro(val usuario: String, val nombre: String, val contrasena: String, val rol: Rol) {
    override fun toString() = "DatosRegistro(usuario=$usuario, rol=$rol)"
}

sealed interface ResultadoValidacion {
    data class Valido(val datos: DatosRegistro) : ResultadoValidacion

    /** [campo] es el nombre del campo del JSON que no vale: "usuario", "nombre", "contrasena" o "rol". */
    data class NoValido(val campo: String, val mensaje: String) : ResultadoValidacion
}

/** Reglas del registro (POST /api/auth/registro). */
object ReglasRegistro {
    val LONGITUD_USUARIO = 3..30
    val LONGITUD_NOMBRE = 1..40
    const val MIN_BYTES_CONTRASENA = 8
    private val USUARIO_VALIDO = Regex("^[a-z0-9_]+$")

    /** Comprueba los campos en orden y devuelve el primero que no vale. */
    fun validar(usuario: String, nombre: String, contrasena: String, rol: String): ResultadoValidacion {
        val u = usuario.trim().lowercase()
        if (u.length !in LONGITUD_USUARIO || !USUARIO_VALIDO.matches(u)) {
            return ResultadoValidacion.NoValido(
                "usuario",
                "El usuario debe tener de ${LONGITUD_USUARIO.first} a ${LONGITUD_USUARIO.last} caracteres: " +
                    "solo letras sin acentos, números y guion bajo",
            )
        }
        val n = nombre.trim()
        if (n.length !in LONGITUD_NOMBRE) {
            return ResultadoValidacion.NoValido(
                "nombre",
                "El nombre debe tener de ${LONGITUD_NOMBRE.first} a ${LONGITUD_NOMBRE.last} caracteres",
            )
        }
        // La contraseña no se recorta: los espacios forman parte de ella.
        val bytes = contrasena.toByteArray(Charsets.UTF_8).size
        if (bytes !in MIN_BYTES_CONTRASENA..Contrasenas.MAX_BYTES) {
            return ResultadoValidacion.NoValido(
                "contrasena",
                "La contraseña debe tener de $MIN_BYTES_CONTRASENA a ${Contrasenas.MAX_BYTES} bytes " +
                    "(las letras con acento o la ñ ocupan 2)",
            )
        }
        val r = Rol.desde(rol.trim().lowercase())
            ?: return ResultadoValidacion.NoValido("rol", "El rol debe ser \"alumno\" o \"profesor\"")
        return ResultadoValidacion.Valido(DatosRegistro(u, n, contrasena, r))
    }
}
