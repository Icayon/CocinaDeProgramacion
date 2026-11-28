package cocina.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.slf4j.LoggerFactory

/** Conexión a Tiger Data: pool Hikari + migraciones Flyway + Exposed. */
class BaseDeDatos(datos: DatosBaseDeDatos) : AutoCloseable {
    private val log = LoggerFactory.getLogger(BaseDeDatos::class.java)

    private val dataSource = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = datos.jdbcUrl
            datos.usuario?.let { username = it }
            datos.contrasena?.let { password = it }
            driverClassName = "org.postgresql.Driver"
            poolName = "tiger"
            maximumPoolSize = 5 // plan gratuito de Tiger: pocas conexiones
            minimumIdle = 1
            connectionTimeout = 5_000 // que /api/health/db no se quede colgado si Tiger no responde
            validationTimeout = 3_000 // debe ser menor que connectionTimeout
            // -1: no falla al crear el pool si la base de datos no responde; el servidor arranca igual.
            initializationFailTimeout = -1
        },
    )

    val database: Database = Database.connect(dataSource)

    /** Aplica las migraciones de `db/migration`. Devuelve false (y avisa) si no se pudo. */
    fun migrar(): Boolean = try {
        val resultado = Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            // Tiger instala de serie extensiones (timescaledb, pg_stat_statements...) en "public",
            // así que Flyway lo ve "no vacío". Con baseline 0 crea su historial y aplica igual V1.
            .baselineOnMigrate(true)
            .baselineVersion("0")
            .load()
            .migrate()
        log.info("Flyway: {} migraciones aplicadas; esquema en la versión {}.",
            resultado.migrationsExecuted, resultado.targetSchemaVersion ?: "actual")
        true
    } catch (e: Exception) {
        log.warn("No se pudieron aplicar las migraciones: {}", e.message)
        false
    }

    /** Ejecuta `SELECT 1`. Lanza una excepción si la base de datos no responde. */
    fun comprobar() {
        val valor = transaction(database) {
            exec("SELECT 1") { rs -> if (rs.next()) rs.getInt(1) else null }
        }
        check(valor == 1) { "SELECT 1 devolvió $valor" }
    }

    override fun close() = dataSource.close()
}
