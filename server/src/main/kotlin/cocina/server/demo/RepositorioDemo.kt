package cocina.server.demo

import cocina.server.intentos.valorJson
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.json.jsonb
import java.time.ZoneOffset
import java.util.UUID

/**
 * Tablas con la actividad de la clase que borra la limpieza, en orden. **Nunca** incluye `usuarios`:
 * los usuarios de prueba (y sus contraseñas) se quedan siempre.
 */
val TABLAS_DE_ACTIVIDAD = listOf("pistas", "fallos", "intentos", "estudios", "instrucciones_profesor")

/**
 * Lo que necesitan la carga y la limpieza de la demo. Es una interfaz para que los tests usen una versión
 * en memoria sin Tiger. Las funciones bloquean.
 */
interface RepositorioDemo {
    fun existeIntento(id: UUID): Boolean

    /** Guarda todo el paquete en una sola transacción (todo o nada). */
    fun guardar(paquete: PaqueteDemo)

    /**
     * Borra todas las filas de [TABLAS_DE_ACTIVIDAD] (las de la demo y las de cualquier prueba anterior),
     * en una transacción. No toca `usuarios`. Devuelve cuántas filas se han borrado de cada tabla.
     */
    fun borrarActividad(): Map<String, Int>
}

// Las tablas de intentos/fallos/pistas de los otros paquetes dejan que creado_en lo ponga la base de datos
// (now()). La demo necesita fechas del pasado, así que aquí se declaran con creado_en escribible.

private object IntentosDemo : Table("intentos") {
    val id = javaUUID("id")
    val alumnoId = javaUUID("alumno_id")
    val recetaId = text("receta_id")
    val programa = jsonb<String>("programa", { it }, { it })
    val traza = jsonb<String>("traza", { it }, { it })
    val exito = bool("exito")
    val creadoEn = timestampWithTimeZone("creado_en")
}

private object FallosDemo : Table("fallos") {
    val intentoId = javaUUID("intento_id")
    val alumnoId = javaUUID("alumno_id")
    val recetaId = text("receta_id")
    val tipoError = text("tipo_error")
    val paso = integer("paso").nullable()
    val mensaje = text("mensaje")
    val concepto = text("concepto").nullable()
    val bloque = text("bloque").nullable() // V6
    val creadoEn = timestampWithTimeZone("creado_en")
}

private object PistasDemo : Table("pistas") {
    val id = javaUUID("id")
    val alumnoId = javaUUID("alumno_id")
    val recetaId = text("receta_id")
    val intentoId = javaUUID("intento_id")
    val nivel = short("nivel")
    val texto = text("texto")
    val concepto = text("concepto").nullable()
    val origen = text("origen")
    val creadoEn = timestampWithTimeZone("creado_en")
}

class RepositorioDemoExposed(private val database: Database) : RepositorioDemo {
    override fun existeIntento(id: UUID): Boolean = transaction(database) {
        IntentosDemo.selectAll().where { IntentosDemo.id eq id }.limit(1).any()
    }

    override fun guardar(paquete: PaqueteDemo) {
        transaction(database) {
            IntentosDemo.batchInsert(paquete.intentos) { (intento, creadoEn) ->
                this[IntentosDemo.id] = intento.id
                this[IntentosDemo.alumnoId] = intento.alumnoId
                this[IntentosDemo.recetaId] = intento.recetaId
                this[IntentosDemo.programa] = intento.programaJson
                this[IntentosDemo.traza] = intento.trazaJson
                this[IntentosDemo.exito] = intento.exito
                this[IntentosDemo.creadoEn] = creadoEn.atOffset(ZoneOffset.UTC)
            }
            // El fallo, con el mismo creado_en que su intento (como en RepositorioIntentosExposed).
            FallosDemo.batchInsert(paquete.intentos.filter { it.intento.fallo != null }) { (intento, creadoEn) ->
                val fallo = intento.fallo!!
                this[FallosDemo.intentoId] = intento.id
                this[FallosDemo.alumnoId] = intento.alumnoId
                this[FallosDemo.recetaId] = intento.recetaId
                this[FallosDemo.tipoError] = fallo.tipo.valorJson
                this[FallosDemo.paso] = fallo.paso
                this[FallosDemo.mensaje] = fallo.mensaje
                this[FallosDemo.concepto] = fallo.concepto
                this[FallosDemo.bloque] = fallo.bloque
                this[FallosDemo.creadoEn] = creadoEn.atOffset(ZoneOffset.UTC)
            }
            PistasDemo.batchInsert(paquete.pistas) { (pista, creadoEn) ->
                this[PistasDemo.id] = pista.id
                this[PistasDemo.alumnoId] = pista.alumnoId
                this[PistasDemo.recetaId] = pista.recetaId
                this[PistasDemo.intentoId] = pista.intentoId
                this[PistasDemo.nivel] = pista.nivel.toShort()
                this[PistasDemo.texto] = pista.texto
                this[PistasDemo.concepto] = pista.concepto
                this[PistasDemo.origen] = pista.origen.valor
                this[PistasDemo.creadoEn] = creadoEn.atOffset(ZoneOffset.UTC)
            }
        }
    }

    override fun borrarActividad(): Map<String, Int> = transaction(database) {
        // Nombres fijos de TABLAS_DE_ACTIVIDAD (nunca vienen de fuera): no hay riesgo de inyección.
        TABLAS_DE_ACTIVIDAD.associateWith { tabla ->
            val filas = exec("SELECT count(*) FROM $tabla") { rs -> if (rs.next()) rs.getInt(1) else 0 } ?: 0
            exec("DELETE FROM $tabla")
            filas
        }
    }
}

