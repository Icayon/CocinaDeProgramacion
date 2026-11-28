package cocina.server

import cocina.server.auth.Contrasenas
import cocina.server.auth.TokensLocales
import cocina.server.routes.DependenciasAuth
import cocina.server.usuarios.NuevoUsuario
import cocina.server.usuarios.RepositorioUsuarios
import cocina.server.usuarios.Usuario
import cocina.server.usuarios.UsuariosDePrueba
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// Valores de mentira: nunca claves reales en los tests.
const val SECRETO_DE_PRUEBA = "secreto-de-prueba-de-al-menos-32-caracteres"

/** Coste mínimo de bcrypt: los tests van rápidos y el código es el mismo. */
val contrasenasDePrueba = Contrasenas(coste = 4)

/** Repositorio en memoria para no necesitar Tiger en los tests. */
class RepositorioUsuariosEnMemoria : RepositorioUsuarios {
    private val porId = ConcurrentHashMap<UUID, Usuario>()

    override fun buscarPorNombreUsuario(nombreUsuario: String) =
        porId.values.firstOrNull { it.nombreUsuario == nombreUsuario.lowercase() }

    override fun buscarPorId(id: UUID) = porId[id]

    override fun buscarPorAuth0Sub(auth0Sub: String) = porId.values.firstOrNull { it.auth0Sub == auth0Sub }

    @Synchronized
    override fun crearSiNoExiste(nuevo: NuevoUsuario): Boolean {
        if (buscarPorNombreUsuario(nuevo.nombreUsuario) != null) return false
        val id = UUID.randomUUID()
        porId[id] = Usuario(
            id, nuevo.nombreUsuario.lowercase(), nuevo.nombreVisible, nuevo.rol, nuevo.hashContrasena, nuevo.auth0Sub,
        )
        return true
    }

    fun borrar(nombreUsuario: String) {
        buscarPorNombreUsuario(nombreUsuario)?.let { porId.remove(it.id) }
    }
}

/** Repositorio con los usuarios de prueba ya creados. */
fun repositorioConUsuariosDePrueba() = RepositorioUsuariosEnMemoria().also {
    UsuariosDePrueba.crear(it, contrasenasDePrueba)
}

fun authDePrueba(
    usuarios: RepositorioUsuarios = repositorioConUsuariosDePrueba(),
    loginPruebaActivo: Boolean = true,
) = DependenciasAuth(usuarios, contrasenasDePrueba, TokensLocales(SECRETO_DE_PRUEBA), loginPruebaActivo)
