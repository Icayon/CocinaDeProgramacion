package cocina.server.usuarios

import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.UUID

/**
 * Acceso a los usuarios. Es una interfaz para que los tests usen una versión en memoria
 * sin necesitar Tiger. Las funciones bloquean: llámalas desde Dispatchers.IO.
 */
interface RepositorioUsuarios {
    /** Busca por nombre de usuario (se guarda siempre en minúsculas). */
    fun buscarPorNombreUsuario(nombreUsuario: String): Usuario?

    fun buscarPorId(id: UUID): Usuario?

    /** Lo necesitará el proveedor "auth0": de su `sub` al usuario de la aplicación. */
    fun buscarPorAuth0Sub(auth0Sub: String): Usuario?

    /** Todos los alumnos, por nombre visible. */
    fun listarAlumnos(): List<Usuario>

    /** Crea el usuario. Devuelve false (sin cambiar nada) si el nombre de usuario ya existe. */
    fun crearSiNoExiste(nuevo: NuevoUsuario): Boolean
}

/** Tabla `usuarios` (V2__usuarios.sql). `creado_en` lo rellena la base de datos. */
object TablaUsuarios : Table("usuarios") {
    val id = javaUUID("id")
    val nombreUsuario = text("nombre_usuario")
    val nombreVisible = text("nombre_visible")
    val rol = text("rol")
    val hashContrasena = text("hash_contrasena").nullable()
    val auth0Sub = text("auth0_sub").nullable()

    override val primaryKey = PrimaryKey(id)
}

class RepositorioUsuariosExposed(private val database: Database) : RepositorioUsuarios {
    override fun buscarPorNombreUsuario(nombreUsuario: String): Usuario? = transaction(database) {
        TablaUsuarios.selectAll()
            .where { TablaUsuarios.nombreUsuario eq nombreUsuario.lowercase() }
            .singleOrNull()?.aUsuario()
    }

    override fun buscarPorId(id: UUID): Usuario? = transaction(database) {
        TablaUsuarios.selectAll().where { TablaUsuarios.id eq id }.singleOrNull()?.aUsuario()
    }

    override fun buscarPorAuth0Sub(auth0Sub: String): Usuario? = transaction(database) {
        TablaUsuarios.selectAll().where { TablaUsuarios.auth0Sub eq auth0Sub }.singleOrNull()?.aUsuario()
    }

    override fun listarAlumnos(): List<Usuario> = transaction(database) {
        TablaUsuarios.selectAll().where { TablaUsuarios.rol eq Rol.ALUMNO.valor }
            .map { it.aUsuario() }.sortedBy { it.nombreVisible.lowercase() }
    }

    override fun crearSiNoExiste(nuevo: NuevoUsuario): Boolean = transaction(database) {
        // INSERT ... ON CONFLICT DO NOTHING: si el nombre ya existe no se toca nada.
        TablaUsuarios.insertIgnore {
            it[id] = UUID.randomUUID()
            it[nombreUsuario] = nuevo.nombreUsuario.lowercase()
            it[nombreVisible] = nuevo.nombreVisible
            it[rol] = nuevo.rol.valor
            it[hashContrasena] = nuevo.hashContrasena
            it[auth0Sub] = nuevo.auth0Sub
        }.insertedCount > 0
    }

    private fun ResultRow.aUsuario() = Usuario(
        id = this[TablaUsuarios.id],
        nombreUsuario = this[TablaUsuarios.nombreUsuario],
        nombreVisible = this[TablaUsuarios.nombreVisible],
        rol = Rol.desde(this[TablaUsuarios.rol]) ?: error("Rol desconocido en la base de datos"),
        hashContrasena = this[TablaUsuarios.hashContrasena],
        auth0Sub = this[TablaUsuarios.auth0Sub],
    )
}
