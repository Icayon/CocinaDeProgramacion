package cocina.server.tutor

import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.UUID

/** Una pista lista para guardar en la tabla `pistas`. */
data class NuevaPista(
    val id: UUID,
    val alumnoId: UUID,
    val recetaId: String,
    val intentoId: UUID,
    val nivel: Int,
    val texto: String,
    val concepto: String?,
    val origen: OrigenPista,
)

/**
 * Lo que guarda y lee el tutor. Es una interfaz para que los tests usen una versión en memoria
 * sin necesitar Tiger. Las funciones bloquean: llámalas desde Dispatchers.IO.
 */
interface RepositorioTutor {
    /** Las instrucciones más recientes del profesor para este alumno, o null si no hay. */
    fun instruccionesDe(alumnoId: UUID): String?

    fun guardarPista(pista: NuevaPista)
}

/** Tabla `instrucciones_profesor` (V4). */
object TablaInstruccionesProfesor : Table("instrucciones_profesor") {
    val id = javaUUID("id")
    val alumnoId = javaUUID("alumno_id")
    val profesorId = javaUUID("profesor_id")
    val texto = text("texto")
    val creadoEn = timestampWithTimeZone("creado_en")
}

/** Tabla `pistas` (V4). `creado_en` lo rellena la base de datos. */
object TablaPistas : Table("pistas") {
    val id = javaUUID("id")
    val alumnoId = javaUUID("alumno_id")
    val recetaId = text("receta_id")
    val intentoId = javaUUID("intento_id")
    val nivel = short("nivel")
    val texto = text("texto")
    val concepto = text("concepto").nullable()
    val origen = text("origen")
    val creadoEn = timestampWithTimeZone("creado_en").databaseGenerated()
}

class RepositorioTutorExposed(private val database: Database) : RepositorioTutor {
    override fun instruccionesDe(alumnoId: UUID): String? = transaction(database) {
        TablaInstruccionesProfesor.select(TablaInstruccionesProfesor.texto)
            .where { TablaInstruccionesProfesor.alumnoId eq alumnoId }
            .orderBy(TablaInstruccionesProfesor.creadoEn, SortOrder.DESC)
            .limit(1)
            .singleOrNull()
            ?.get(TablaInstruccionesProfesor.texto)
    }

    override fun guardarPista(pista: NuevaPista) {
        transaction(database) {
            TablaPistas.insert {
                it[id] = pista.id
                it[alumnoId] = pista.alumnoId
                it[recetaId] = pista.recetaId
                it[intentoId] = pista.intentoId
                it[nivel] = pista.nivel.toShort()
                it[texto] = pista.texto
                it[concepto] = pista.concepto
                it[origen] = pista.origen.valor
            }
        }
    }
}
