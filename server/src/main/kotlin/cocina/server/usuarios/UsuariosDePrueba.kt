package cocina.server.usuarios

import cocina.server.auth.Contrasenas
import org.slf4j.LoggerFactory

/**
 * Usuarios para probar el login sin Auth0. Documentados en docs/USUARIOS_PRUEBA.md.
 * Las contraseñas son públicas a propósito: en una demo abierta hay que poner LOGIN_PRUEBA_ACTIVO=false.
 */
object UsuariosDePrueba {
    private val log = LoggerFactory.getLogger(UsuariosDePrueba::class.java)

    data class Datos(val usuario: String, val nombre: String, val rol: Rol, val contrasena: String) {
        override fun toString() = "Datos(usuario=$usuario, rol=$rol)"
    }

    val lista = listOf(
        Datos("profe", "Profe Marta", Rol.PROFESOR, "Cocina-Profe-2026"),
        Datos("ana", "Ana", Rol.ALUMNO, "Cocina-Alumno-2026"),
        Datos("luis", "Luis", Rol.ALUMNO, "Cocina-Alumno-2026"),
        Datos("sara", "Sara", Rol.ALUMNO, "Cocina-Alumno-2026"),
    )

    /**
     * Crea los usuarios de prueba que falten, con la contraseña en bcrypt.
     * Los que ya existen no se tocan. Devuelve cuántos se han creado.
     */
    fun crear(usuarios: RepositorioUsuarios, contrasenas: Contrasenas): Int {
        var creados = 0
        for (datos in lista) {
            if (usuarios.buscarPorNombreUsuario(datos.usuario) != null) continue
            val nuevo = NuevoUsuario(datos.usuario, datos.nombre, datos.rol, contrasenas.hashear(datos.contrasena))
            if (usuarios.crearSiNoExiste(nuevo)) {
                creados++
                log.info("Usuario de prueba creado: {} ({})", datos.usuario, datos.rol.valor)
            }
        }
        return creados
    }
}
