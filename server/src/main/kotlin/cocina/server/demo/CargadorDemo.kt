package cocina.server.demo

import cocina.server.recetas.CatalogoRecetas
import cocina.server.usuarios.RepositorioUsuarios
import java.time.Instant

/** Qué ha pasado al intentar cargar la demo. */
sealed interface ResultadoCarga {
    data class Cargada(val intentos: Int, val fallos: Int, val pistas: Int) : ResultadoCarga
    data object YaEstaba : ResultadoCarga
    data class FaltanUsuarios(val usuarios: List<String>) : ResultadoCarga
}

/**
 * Carga y recarga los datos de demo ([DatosDemo]).
 * - [cargarSiFalta]: lo que hace el servidor al arrancar con DATOS_DEMO=true. Si la demo ya está, no hace nada.
 * - [recargar]: lo que hace `./gradlew :server:recargarDemo` antes de presentar: borra la actividad
 *   (también filas de pruebas anteriores, nunca los usuarios) y vuelve a cargar la demo con fechas de hoy.
 */
class CargadorDemo(
    private val repositorio: RepositorioDemo,
    private val usuarios: RepositorioUsuarios,
    private val recetas: CatalogoRecetas,
) {
    fun cargarSiFalta(ahora: Instant = Instant.now()): ResultadoCarga {
        if (repositorio.existeIntento(DatosDemo.ID_MARCA)) return ResultadoCarga.YaEstaba

        val porNombre = DatosDemo.ALUMNOS.associateWith { usuarios.buscarPorNombreUsuario(it)?.id }
        val faltan = porNombre.filterValues { it == null }.keys.toList()
        if (faltan.isNotEmpty()) return ResultadoCarga.FaltanUsuarios(faltan)

        val paquete = DatosDemo.generar(porNombre.mapValues { it.value!! }, recetas, ahora)
        repositorio.guardar(paquete)
        return ResultadoCarga.Cargada(
            intentos = paquete.intentos.size,
            fallos = paquete.intentos.count { it.intento.fallo != null },
            pistas = paquete.pistas.size,
        )
    }

    /** Borra la actividad y carga la demo de nuevo. Devuelve las filas borradas por tabla y el resultado. */
    fun recargar(ahora: Instant = Instant.now()): Pair<Map<String, Int>, ResultadoCarga> {
        val borradas = repositorio.borrarActividad()
        return borradas to cargarSiFalta(ahora)
    }
}
