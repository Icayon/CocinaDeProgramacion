package cocina.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigTest {
    // Valores de mentira: nunca claves reales en los tests.
    private val minimas = mapOf(
        "GEMINI_API_KEY" to "clave-de-prueba",
        "DATABASE_URL" to "postgres://usuario:secreto@localhost:5432/tsdb?sslmode=require",
        "JWT_SECRET" to SECRETO_DE_PRUEBA,
    )

    @Test
    fun usaValoresPorDefectoParaLasOpcionales() {
        val config = Config.desde(minimas::get)
        assertEquals(8081, config.puerto)
        assertEquals("gemini-3.1-flash-lite", config.geminiModel)
        assertEquals("http://localhost:5173", config.clientUrl)
        assertTrue(config.loginPruebaActivo)
        assertEquals("levels", config.nivelesDir)
        assertEquals("otra/carpeta", Config.desde((minimas + ("NIVELES_DIR" to "otra/carpeta"))::get).nivelesDir)
    }

    @Test
    fun avisaDeTodasLasObligatoriasQueFaltan() {
        val error = assertFailsWith<ConfigException> { Config.desde { null } }
        assertTrue("GEMINI_API_KEY" in error.message!!)
        assertTrue("DATABASE_URL" in error.message!!)
        assertTrue("JWT_SECRET" in error.message!!)
    }

    @Test
    fun unaVariableVaciaCuentaComoQueFalta() {
        val error = assertFailsWith<ConfigException> {
            Config.desde((minimas + ("GEMINI_API_KEY" to "  "))::get)
        }
        assertTrue("GEMINI_API_KEY" in error.message!!)
    }

    @Test
    fun rechazaUnPuertoNoValido() {
        assertFailsWith<ConfigException> { Config.desde((minimas + ("PORT" to "abc"))::get) }
    }

    @Test
    fun convierteLaUrlDeTigerAJdbc() {
        val datos = Config.convertirDatabaseUrl("postgres://tsdbadmin:secreto@host.tsdb.cloud:34567/tsdb?sslmode=require")
        assertEquals("jdbc:postgresql://host.tsdb.cloud:34567/tsdb?sslmode=require", datos.jdbcUrl)
        assertEquals("tsdbadmin", datos.usuario)
        assertEquals("secreto", datos.contrasena)
        assertEquals("host.tsdb.cloud:34567", datos.destino)
    }

    @Test
    fun decodificaUsuarioYContrasenaConCaracteresEspeciales() {
        val datos = Config.convertirDatabaseUrl("postgresql://us%40er:p%40ss%3Aw%2Fo+rd%25@localhost:5432/db")
        assertEquals("us@er", datos.usuario)
        assertEquals("p@ss:w/o+rd%", datos.contrasena)
    }

    @Test
    fun aceptaUnaArrobaSinCodificarEnLaContrasena() {
        val datos = Config.convertirDatabaseUrl("postgres://yo:a@b@localhost:5432/db")
        assertEquals("a@b", datos.contrasena)
        assertEquals("jdbc:postgresql://localhost:5432/db", datos.jdbcUrl)
    }

    @Test
    fun dejaTalCualUnaUrlJdbc() {
        val datos = Config.convertirDatabaseUrl("jdbc:postgresql://localhost:5432/db")
        assertEquals("jdbc:postgresql://localhost:5432/db", datos.jdbcUrl)
        assertNull(datos.usuario)
    }

    @Test
    fun rechazaOtrosEsquemas() {
        assertFailsWith<ConfigException> { Config.convertirDatabaseUrl("mysql://a:b@localhost/db") }
    }

    @Test
    fun noMuestraLaContrasenaAlConvertirseEnTexto() {
        val config = Config.desde(minimas::get)
        assertFalse("secreto" in config.toString())
        assertFalse("clave-de-prueba" in config.toString())
        assertFalse(SECRETO_DE_PRUEBA in config.toString())
        assertFalse("secreto" in config.baseDeDatos.toString())
    }

    @Test
    fun rechazaUnJwtSecretDemasiadoCortoSinMostrarlo() {
        val error = assertFailsWith<ConfigException> {
            Config.desde((minimas + ("JWT_SECRET" to "corta-pero-secreta"))::get)
        }
        assertTrue("JWT_SECRET" in error.message!!)
        assertFalse("corta-pero-secreta" in error.message!!)
    }

    @Test
    fun leeLoginPruebaActivo() {
        assertFalse(Config.desde((minimas + ("LOGIN_PRUEBA_ACTIVO" to "false"))::get).loginPruebaActivo)
        assertTrue(Config.desde((minimas + ("LOGIN_PRUEBA_ACTIVO" to "TRUE"))::get).loginPruebaActivo)
        assertFailsWith<ConfigException> { Config.desde((minimas + ("LOGIN_PRUEBA_ACTIVO" to "si"))::get) }
    }

    @Test
    fun datosDemoEstaDesactivadoPorDefecto() {
        assertFalse(Config.desde(minimas::get).datosDemo)
        assertTrue(Config.desde((minimas + ("DATOS_DEMO" to "true"))::get).datosDemo)
        val error = assertFailsWith<ConfigException> { Config.desde((minimas + ("DATOS_DEMO" to "1"))::get) }
        assertTrue("DATOS_DEMO" in error.message!!)
    }

    @Test
    fun elRegistroEstaAbiertoPorDefectoYSePuedeCerrar() {
        val porDefecto = Config.desde(minimas::get).registro
        assertTrue(porDefecto.activo)
        assertTrue(porDefecto.profesorActivo)
        assertEquals(10, porDefecto.limitePorIp)

        val cerrado = Config.desde(
            (minimas + mapOf(
                "REGISTRO_ACTIVO" to "false",
                "REGISTRO_PROFESOR_ACTIVO" to "false",
                "REGISTRO_LIMITE_POR_IP" to "0",
            ))::get,
        ).registro
        assertFalse(cerrado.activo)
        assertFalse(cerrado.profesorActivo)
        assertEquals(0, cerrado.limitePorIp)

        for (malo in listOf("-1", "diez")) {
            val error = assertFailsWith<ConfigException> {
                Config.desde((minimas + ("REGISTRO_LIMITE_POR_IP" to malo))::get)
            }
            assertTrue("REGISTRO_LIMITE_POR_IP" in error.message!!)
        }
        assertFailsWith<ConfigException> { Config.desde((minimas + ("REGISTRO_ACTIVO" to "no"))::get) }
    }
}
