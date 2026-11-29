package cocina.server.misiones

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.json.jsonb
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@Serializable
enum class OrigenMision(val valor: String) {
    /** Gemini, a partir de los datos del alumno. */
    @SerialName("estudio") ESTUDIO("estudio"),

    /** Sin IA (Gemini falló): una plantilla elegida por el fallo más frecuente del alumno. */
    @SerialName("plantilla") PLANTILLA("plantilla"),

    /** Gemini, a partir de lo que ha descrito el profesor. */
    @SerialName("profesor") PROFESOR("profesor"),
}

@Serializable
enum class EstadoMision(val valor: String) {
    @SerialName("borrador") BORRADOR("borrador"),
    @SerialName("publicada") PUBLICADA("publicada"),
}

/** Una misión personal guardada. [nivelJson] es el nivel completo; [borradorJson], el [BorradorMision]. */
data class MisionGuardada(
    val id: String,
    val alumnoId: UUID,
    val profesorId: UUID,
    val origen: OrigenMision,
    val estado: EstadoMision,
    val titulo: String,
    val nivelJson: String,
    val borradorJson: String,
    val creadaEn: Instant,
    val publicadaEn: Instant? = null,
)

/** Misiones personales. Es una interfaz para que los tests usen una versión en memoria. Las funciones bloquean. */
interface RepositorioMisiones {
    fun guardar(mision: MisionGuardada)

    /** Cambia todo menos el id, el alumno, el profesor y la fecha de creación. */
    fun actualizar(mision: MisionGuardada)

    fun buscar(id: String): MisionGuardada?

    /** Misiones del alumno, de la más nueva a la más antigua; solo las publicadas si [soloPublicadas]. */
    fun deAlumno(alumnoId: UUID, soloPublicadas: Boolean = false): List<MisionGuardada>

    /** true si existía. */
    fun borrar(id: String): Boolean
}

/** Tabla `misiones_personales` (V7). */
object TablaMisionesPersonales : Table("misiones_personales") {
    val id = text("id")
    val alumnoId = javaUUID("alumno_id")
    val profesorId = javaUUID("profesor_id")
    val origen = text("origen")
    val estado = text("estado")
    val titulo = text("titulo")
    val nivel = jsonb<String>("nivel", { it }, { it })
    val borrador = jsonb<String>("borrador", { it }, { it })
    val creadaEn = timestampWithTimeZone("creada_en")
    val publicadaEn = timestampWithTimeZone("publicada_en").nullable()
}

class RepositorioMisionesExposed(private val database: Database) : RepositorioMisiones {
    private val t = TablaMisionesPersonales

    override fun guardar(mision: MisionGuardada) {
        transaction(database) {
            t.insert {
                it[id] = mision.id
                it[alumnoId] = mision.alumnoId
                it[profesorId] = mision.profesorId
                it[origen] = mision.origen.valor
                it[estado] = mision.estado.valor
                it[titulo] = mision.titulo
                it[nivel] = mision.nivelJson
                it[borrador] = mision.borradorJson
                it[creadaEn] = mision.creadaEn.atOffset(ZoneOffset.UTC)
                it[publicadaEn] = mision.publicadaEn?.atOffset(ZoneOffset.UTC)
            }
        }
    }

    override fun actualizar(mision: MisionGuardada) {
        transaction(database) {
            t.update({ t.id eq mision.id }) {
                it[origen] = mision.origen.valor
                it[estado] = mision.estado.valor
                it[titulo] = mision.titulo
                it[nivel] = mision.nivelJson
                it[borrador] = mision.borradorJson
                it[publicadaEn] = mision.publicadaEn?.atOffset(ZoneOffset.UTC)
            }
        }
    }

    override fun buscar(id: String): MisionGuardada? = transaction(database) {
        t.selectAll().where { t.id eq id }.firstOrNull()?.let(::fila)
    }

    override fun deAlumno(alumnoId: UUID, soloPublicadas: Boolean): List<MisionGuardada> = transaction(database) {
        t.selectAll()
            .where {
                if (soloPublicadas) (t.alumnoId eq alumnoId) and (t.estado eq EstadoMision.PUBLICADA.valor)
                else t.alumnoId eq alumnoId
            }
            .orderBy(t.creadaEn, SortOrder.DESC)
            .map(::fila)
    }

    override fun borrar(id: String): Boolean = transaction(database) {
        t.deleteWhere { t.id eq id } > 0
    }

    private fun fila(r: ResultRow) = MisionGuardada(
        id = r[t.id],
        alumnoId = r[t.alumnoId],
        profesorId = r[t.profesorId],
        origen = OrigenMision.entries.first { it.valor == r[t.origen] },
        estado = EstadoMision.entries.first { it.valor == r[t.estado] },
        titulo = r[t.titulo],
        nivelJson = r[t.nivel],
        borradorJson = r[t.borrador],
        creadaEn = r[t.creadaEn].toInstant(),
        publicadaEn = r[t.publicadaEn]?.toInstant(),
    )
}
