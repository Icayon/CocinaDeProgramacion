package cocina.server.demo

import cocina.server.BaseDeDatos
import cocina.server.Config
import cocina.server.ConfigException
import cocina.server.auth.Contrasenas
import cocina.server.recetas.CatalogoRecetas
import cocina.server.recetas.ErrorDeReceta
import cocina.server.usuarios.RepositorioUsuariosExposed
import cocina.server.usuarios.UsuariosDePrueba
import java.io.File
import kotlin.system.exitProcess

/**
 * `./gradlew :server:recargarDemo`: deja la base de datos lista para presentar (ver docs/DEMO.md).
 * Borra intentos, fallos, pistas, estudios e instrucciones del profesor (también los de pruebas anteriores)
 * y vuelve a cargar los datos de demo con fechas de los últimos días. **Nunca borra usuarios.**
 *
 * Solo funciona con LOGIN_PRUEBA_ACTIVO=true y DATOS_DEMO=true, para no vaciar por error una base de datos
 * que no es de demo. Se puede lanzar con el servidor encendido.
 */
fun main() {
    val config = try {
        Config.cargar()
    } catch (e: ConfigException) {
        fallar(e.message ?: "Configuración no válida")
    }
    if (!config.loginPruebaActivo || !config.datosDemo) {
        fallar(
            "Para recargar la demo hacen falta LOGIN_PRUEBA_ACTIVO=true y DATOS_DEMO=true " +
                "(ahora: ${config.loginPruebaActivo} y ${config.datosDemo}).\n" +
                "Así no se vacía por error una base de datos que no es de demo.",
        )
    }
    val recetas = try {
        CatalogoRecetas.cargar(File(config.nivelesDir))
    } catch (e: ErrorDeReceta) {
        fallar(e.message ?: "No se pueden cargar las recetas")
    }

    BaseDeDatos(config.baseDeDatos).use { baseDeDatos ->
        if (!baseDeDatos.migrar()) fallar("No se pudieron aplicar las migraciones: ¿responde Tiger? (ver el aviso anterior)")

        val usuarios = RepositorioUsuariosExposed(baseDeDatos.database)
        UsuariosDePrueba.crear(usuarios, Contrasenas()) // solo crea los que falten; nunca borra
        val (borradas, resultado) = CargadorDemo(RepositorioDemoExposed(baseDeDatos.database), usuarios, recetas).recargar()

        println("\nBorrado (los usuarios no se tocan):")
        borradas.forEach { (tabla, filas) -> println("  - $tabla: $filas filas") }
        when (resultado) {
            is ResultadoCarga.Cargada ->
                println("Demo cargada: ${resultado.intentos} intentos, ${resultado.fallos} fallos y ${resultado.pistas} pistas.\n")
            is ResultadoCarga.FaltanUsuarios -> fallar("Faltan los usuarios de prueba: ${resultado.usuarios.joinToString()}")
            ResultadoCarga.YaEstaba -> fallar("La demo seguía cargada después de borrar: revisa la base de datos.")
        }
    }
}

private fun fallar(mensaje: String): Nothing {
    System.err.println("\n✖ No se ha recargado la demo.\n$mensaje\n")
    exitProcess(1)
}
