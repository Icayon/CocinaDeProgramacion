package cocina.server.profesor

import cocina.server.intentos.TablaFallos
import cocina.server.intentos.TablaIntentos
import cocina.server.intentos.tipoErrorDesde
import cocina.server.tutor.OrigenPista
import cocina.server.tutor.TablaInstruccionesProfesor
import cocina.server.tutor.TablaPistas
import cocina.shared.TipoError
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.json.jsonb
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

/** Un intento sin programa ni traza: para contar y agregar. */
data class FilaIntento(val id: UUID, val alumnoId: UUID, val recetaId: String, val exito: Boolean, val creadoEn: Instant)

data class FilaFallo(
    val intentoId: UUID,
    val alumnoId: UUID,
    val recetaId: String,
    val tipo: TipoError,
    val paso: Int?,
    val mensaje: String,
    val concepto: String?,
    val creadoEn: Instant,
    /** Bloque donde falla ("6.1"), desde V6. */
    val bloque: String? = null,
)

/** Un intento con su programa y su traza (JSON en texto), para que la web repita la animación. */
data class IntentoCompleto(
    val id: UUID,
    val recetaId: String,
    val exito: Boolean,
    val creadoEn: Instant,
    val programaJson: String,
    val trazaJson: String,
)

data class FilaPista(
    val recetaId: String,
    val intentoId: UUID,
    val nivel: Int,
    val texto: String,
    val concepto: String?,
    val origen: OrigenPista,
    val creadoEn: Instant,
)

data class InstruccionProfesor(val alumnoId: UUID, val profesorId: UUID, val texto: String, val creadoEn: Instant)

@Serializable
enum class OrigenEstudio(val valor: String) {
    @SerialName("gemini") GEMINI("gemini"),
    @SerialName("datos") DATOS("datos"),
}

data class Estudio(
    val id: UUID,
    val alumnoId: UUID,
    val profesorId: UUID,
    val origen: OrigenEstudio,
    val resumen: String,
    val dificultades: List<String>,
    val fortalezas: List<String>,
    val recomendaciones: List<String>,
    val creadoEn: Instant,
)

/**
 * Lo que necesita el panel del profesor. Las lecturas son "finas" (sin programa ni traza, salvo
 * [intentosCompletos]) y los agregados se calculan en Kotlin ([Agregados]): para una demo basta;
 * con muchos alumnos habría que agregar en SQL. Es una interfaz para que los tests usen una versión en
 * memoria sin Tiger. Las funciones bloquean: llámalas desde Dispatchers.IO.
 */
interface RepositorioProfesor {
    /** Intentos de un alumno, o de todos si [alumnoId] es null. */
    fun intentos(alumnoId: UUID? = null): List<FilaIntento>

    /** Fallos de un alumno, o de todos si [alumnoId] es null. */
    fun fallos(alumnoId: UUID? = null): List<FilaFallo>

    /** Los [limite] intentos más recientes del alumno, del más nuevo al más antiguo. */
    fun intentosCompletos(alumnoId: UUID, limite: Int): List<IntentoCompleto>

    /** Pistas que ha recibido el alumno, de la más nueva a la más antigua. */
    fun pistas(alumnoId: UUID): List<FilaPista>

    /** La instrucción más reciente de cada alumno que tiene alguna. */
    fun instruccionesActuales(): Map<UUID, InstruccionProfesor>

    /** Guarda una instrucción nueva: desde ese momento es la que vale para el alumno. */
    fun guardarInstruccion(instruccion: InstruccionProfesor)

    /** Estudios del alumno, del más nuevo al más antiguo. */
    fun estudios(alumnoId: UUID): List<Estudio>

    /** Guarda el estudio junto con los datos agregados con los que se hizo (JSON en texto). */
    fun guardarEstudio(estudio: Estudio, datosJson: String)
}

/** Tabla `estudios` (V5). */
object TablaEstudios : Table("estudios") {
    val id = javaUUID("id")
    val alumnoId = javaUUID("alumno_id")
    val profesorId = javaUUID("profesor_id")
    val origen = text("origen")
    val resumen = text("resumen")
    val dificultades = jsonb<String>("dificultades", { it }, { it })
    val fortalezas = jsonb<String>("fortalezas", { it }, { it })
    val recomendaciones = jsonb<String>("recomendaciones", { it }, { it })
    val datos = jsonb<String>("datos", { it }, { it })
    val creadoEn = timestampWithTimeZone("creado_en")
}

class RepositorioProfesorExposed(private val database: Database) : RepositorioProfesor {
    override fun intentos(alumnoId: UUID?): List<FilaIntento> = transaction(database) {
        TablaIntentos
            .select(TablaIntentos.id, TablaIntentos.alumnoId, TablaIntentos.recetaId, TablaIntentos.exito, TablaIntentos.creadoEn)
            .filtrarPor(alumnoId) { TablaIntentos.alumnoId eq it }
            .orderBy(TablaIntentos.creadoEn)
            .map {
                FilaIntento(
                    it[TablaIntentos.id], it[TablaIntentos.alumnoId], it[TablaIntentos.recetaId],
                    it[TablaIntentos.exito], it[TablaIntentos.creadoEn].toInstant(),
                )
            }
    }

    override fun fallos(alumnoId: UUID?): List<FilaFallo> = transaction(database) {
        TablaFallos.selectAll()
            .filtrarPor(alumnoId) { TablaFallos.alumnoId eq it }
            .orderBy(TablaFallos.creadoEn)
            .map {
                FilaFallo(
                    it[TablaFallos.intentoId], it[TablaFallos.alumnoId], it[TablaFallos.recetaId],
                    tipoErrorDesde(it[TablaFallos.tipoError]), it[TablaFallos.paso], it[TablaFallos.mensaje],
                    it[TablaFallos.concepto], it[TablaFallos.creadoEn].toInstant(), it[TablaFallos.bloque],
                )
            }
    }

    override fun intentosCompletos(alumnoId: UUID, limite: Int): List<IntentoCompleto> = transaction(database) {
        TablaIntentos.selectAll()
            .where { TablaIntentos.alumnoId eq alumnoId }
            .orderBy(TablaIntentos.creadoEn, SortOrder.DESC)
            .limit(limite)
            .map {
                IntentoCompleto(
                    it[TablaIntentos.id], it[TablaIntentos.recetaId], it[TablaIntentos.exito],
                    it[TablaIntentos.creadoEn].toInstant(), it[TablaIntentos.programa], it[TablaIntentos.traza],
                )
            }
    }

    override fun pistas(alumnoId: UUID): List<FilaPista> = transaction(database) {
        TablaPistas.selectAll()
            .where { TablaPistas.alumnoId eq alumnoId }
            .orderBy(TablaPistas.creadoEn, SortOrder.DESC)
            .map {
                FilaPista(
                    it[TablaPistas.recetaId], it[TablaPistas.intentoId], it[TablaPistas.nivel].toInt(),
                    it[TablaPistas.texto], it[TablaPistas.concepto],
                    OrigenPista.entries.first { o -> o.valor == it[TablaPistas.origen] },
                    it[TablaPistas.creadoEn].toInstant(),
                )
            }
    }

    override fun instruccionesActuales(): Map<UUID, InstruccionProfesor> = transaction(database) {
        // Pocas filas: se leen todas y se queda la más reciente de cada alumno.
        TablaInstruccionesProfesor.selectAll()
            .orderBy(TablaInstruccionesProfesor.creadoEn, SortOrder.DESC)
            .map {
                InstruccionProfesor(
                    it[TablaInstruccionesProfesor.alumnoId], it[TablaInstruccionesProfesor.profesorId],
                    it[TablaInstruccionesProfesor.texto], it[TablaInstruccionesProfesor.creadoEn].toInstant(),
                )
            }
            .distinctBy { it.alumnoId }
            .associateBy { it.alumnoId }
    }

    override fun guardarInstruccion(instruccion: InstruccionProfesor) {
        transaction(database) {
            TablaInstruccionesProfesor.insert {
                it[id] = UUID.randomUUID()
                it[alumnoId] = instruccion.alumnoId
                it[profesorId] = instruccion.profesorId
                it[texto] = instruccion.texto
                it[creadoEn] = instruccion.creadoEn.atOffset(ZoneOffset.UTC)
            }
        }
    }

    override fun estudios(alumnoId: UUID): List<Estudio> = transaction(database) {
        TablaEstudios.selectAll()
            .where { TablaEstudios.alumnoId eq alumnoId }
            .orderBy(TablaEstudios.creadoEn, SortOrder.DESC)
            .map {
                Estudio(
                    id = it[TablaEstudios.id],
                    alumnoId = it[TablaEstudios.alumnoId],
                    profesorId = it[TablaEstudios.profesorId],
                    origen = OrigenEstudio.entries.first { o -> o.valor == it[TablaEstudios.origen] },
                    resumen = it[TablaEstudios.resumen],
                    dificultades = textos(it[TablaEstudios.dificultades]),
                    fortalezas = textos(it[TablaEstudios.fortalezas]),
                    recomendaciones = textos(it[TablaEstudios.recomendaciones]),
                    creadoEn = it[TablaEstudios.creadoEn].toInstant(),
                )
            }
    }

    override fun guardarEstudio(estudio: Estudio, datosJson: String) {
        transaction(database) {
            TablaEstudios.insert {
                it[id] = estudio.id
                it[alumnoId] = estudio.alumnoId
                it[profesorId] = estudio.profesorId
                it[origen] = estudio.origen.valor
                it[resumen] = estudio.resumen
                it[dificultades] = json(estudio.dificultades)
                it[fortalezas] = json(estudio.fortalezas)
                it[recomendaciones] = json(estudio.recomendaciones)
                it[datos] = datosJson
                it[creadoEn] = estudio.creadoEn.atOffset(ZoneOffset.UTC)
            }
        }
    }

    private fun Query.filtrarPor(alumnoId: UUID?, condicion: (UUID) -> Op<Boolean>) =
        if (alumnoId == null) this else where { condicion(alumnoId) }

    private fun json(textos: List<String>) = Json.encodeToString(textos)

    private fun textos(json: String): List<String> = Json.decodeFromString(json)
}
