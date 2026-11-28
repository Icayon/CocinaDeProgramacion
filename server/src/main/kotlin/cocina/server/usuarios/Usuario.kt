package cocina.server.usuarios

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class Rol(val valor: String) {
    @SerialName("alumno")
    ALUMNO("alumno"),

    @SerialName("profesor")
    PROFESOR("profesor"),
    ;

    companion object {
        /** Convierte el texto de la base de datos o del token en un rol. Null si no es válido. */
        fun desde(valor: String?): Rol? = entries.firstOrNull { it.valor == valor }
    }
}

/** Un usuario tal como está en la tabla `usuarios`. */
data class Usuario(
    val id: UUID,
    val nombreUsuario: String,
    val nombreVisible: String,
    val rol: Rol,
    /** Hash bcrypt; null si el usuario solo entra con Auth0. */
    val hashContrasena: String?,
    /** `sub` de Auth0; null mientras no se use Auth0. */
    val auth0Sub: String?,
) {
    // Evita que el hash salga en un log por accidente.
    override fun toString() = "Usuario(id=$id, nombreUsuario=$nombreUsuario, rol=$rol)"
}

/** Datos para crear un usuario. */
data class NuevoUsuario(
    val nombreUsuario: String,
    val nombreVisible: String,
    val rol: Rol,
    val hashContrasena: String?,
    val auth0Sub: String? = null,
) {
    override fun toString() = "NuevoUsuario(nombreUsuario=$nombreUsuario, rol=$rol)"
}
