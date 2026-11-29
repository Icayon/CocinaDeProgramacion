package cocina.server.recetas

import cocina.server.auth.UsuarioAutenticado
import cocina.server.misiones.EstadoMision
import cocina.server.misiones.MisionGuardada
import cocina.server.misiones.RepositorioMisiones
import cocina.server.misiones.esIdPersonal
import cocina.server.usuarios.Rol
import org.slf4j.LoggerFactory
import java.util.UUID

/**
 * Las recetas que puede usar cada usuario: las del catálogo (`levels/`) y las misiones personales.
 * Una misión personal la ve su alumno si está publicada, y cualquier profesor siempre. Las funciones
 * consultan la base de datos (bloquean): llámalas dentro de `consultar`.
 */
class BuscadorRecetas(val catalogo: CatalogoRecetas, private val misiones: RepositorioMisiones) {
    private val log = LoggerFactory.getLogger(BuscadorRecetas::class.java)

    /** La receta [id] si [usuario] puede verla; null si no existe o no es suya. */
    fun paraUsuario(id: String, usuario: UsuarioAutenticado): Nivel? {
        if (!esIdPersonal(id)) return catalogo.buscar(id)
        val mision = misiones.buscar(id) ?: return null
        val puede = usuario.rol == Rol.PROFESOR ||
            (mision.alumnoId == usuario.id && mision.estado == EstadoMision.PUBLICADA)
        return if (puede) nivelDe(mision) else null
    }

    /** Las misiones personales publicadas del alumno, de la más nueva a la más antigua. */
    fun publicadasDe(alumnoId: UUID): List<Nivel> =
        misiones.deAlumno(alumnoId, soloPublicadas = true).mapNotNull(::nivelDe)

    /** Título de cada receta: las del catálogo y todas las misiones personales del alumno. */
    fun titulosPara(alumnoId: UUID): (String) -> String? {
        val personales = misiones.deAlumno(alumnoId).associate { it.id to it.titulo }
        return { id -> catalogo.buscar(id)?.titulo ?: personales[id] }
    }

    private fun nivelDe(m: MisionGuardada): Nivel? = try {
        CatalogoRecetas.desdeTexto(m.nivelJson)
    } catch (e: ErrorDeReceta) {
        log.warn("La misión personal {} no se puede leer: {}", m.id, e.message)
        null
    }
}
