package cocina.server.intentos

import cocina.shared.TipoError
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.json.jsonb
import java.util.UUID

/** Un intento ya validado por el simulador, listo para guardar. */
data class NuevoIntento(
    val id: UUID,
    val alumnoId: UUID,
    val recetaId: String,
    /** Programa y traza como JSON en texto (se guardan como jsonb). */
    val programaJson: String,
    val trazaJson: String,
    val exito: Boolean,
    /** Null si el intento ha cumplido el objetivo. */
    val fallo: NuevoFallo?,
)

data class NuevoFallo(
    val tipo: TipoError,
    val paso: Int?,
    val mensaje: String,
    val concepto: String?,
)

/**
 * Acceso a los intentos y fallos. Es una interfaz para que los tests usen una versión en memoria
 * sin necesitar Tiger. Las funciones bloquean: llámalas desde Dispatchers.IO.
 */
interface RepositorioIntentos {
    /** Guarda el intento y, si lo tiene, su fallo (los dos o ninguno). */
    fun guardar(intento: NuevoIntento)

    /** Cuántos fallos tiene el alumno en la receta. */
    fun contarFallos(alumnoId: UUID, recetaId: String): Int
}

/** Tabla `intentos` (V3). `creado_en` lo rellena la base de datos. */
object TablaIntentos : Table("intentos") {
    val id = javaUUID("id")
    val alumnoId = javaUUID("alumno_id")
    val recetaId = text("receta_id")
    val programa = jsonb<String>("programa", { it }, { it })
    val traza = jsonb<String>("traza", { it }, { it })
    val exito = bool("exito")
}

/** Tabla `fallos` (V3). `creado_en` lo rellena la base de datos. */
object TablaFallos : Table("fallos") {
    val intentoId = javaUUID("intento_id")
    val alumnoId = javaUUID("alumno_id")
    val recetaId = text("receta_id")
    val tipoError = text("tipo_error")
    val paso = integer("paso").nullable()
    val mensaje = text("mensaje")
    val concepto = text("concepto").nullable()
}

class RepositorioIntentosExposed(private val database: Database) : RepositorioIntentos {
    override fun guardar(intento: NuevoIntento) {
        // Una sola transacción: now() vale lo mismo en las dos filas, así comparten creado_en.
        transaction(database) {
            TablaIntentos.insert {
                it[id] = intento.id
                it[alumnoId] = intento.alumnoId
                it[recetaId] = intento.recetaId
                it[programa] = intento.programaJson
                it[traza] = intento.trazaJson
                it[exito] = intento.exito
            }
            intento.fallo?.let { fallo ->
                TablaFallos.insert {
                    it[intentoId] = intento.id
                    it[alumnoId] = intento.alumnoId
                    it[recetaId] = intento.recetaId
                    it[tipoError] = fallo.tipo.valorJson
                    it[paso] = fallo.paso
                    it[mensaje] = fallo.mensaje
                    it[concepto] = fallo.concepto
                }
            }
        }
    }

    override fun contarFallos(alumnoId: UUID, recetaId: String): Int = transaction(database) {
        TablaFallos.selectAll()
            .where { (TablaFallos.alumnoId eq alumnoId) and (TablaFallos.recetaId eq recetaId) }
            .count().toInt()
    }
}
