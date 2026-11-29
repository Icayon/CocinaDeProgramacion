package cocina.server

import cocina.server.routes.ConfigRegistro
import io.github.cdimascio.dotenv.dotenv
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Datos de conexión a Postgres ya separados para JDBC. */
data class DatosBaseDeDatos(
    val jdbcUrl: String,
    val usuario: String?,
    val contrasena: String?,
) {
    /** Host y puerto, para los logs. Nunca incluye usuario ni contraseña. */
    val destino: String
        get() = jdbcUrl.removePrefix("jdbc:postgresql://").substringBefore('/').substringBefore('?')

    // Evita que la contraseña salga en un log por accidente.
    override fun toString() = "DatosBaseDeDatos(destino=$destino)"
}

class ConfigException(mensaje: String) : RuntimeException(mensaje)

/** Configuración del servidor. Las claves solo viven aquí; nunca se escriben en los logs. */
class Config(
    val geminiApiKey: String,
    val baseDeDatos: DatosBaseDeDatos,
    val geminiModel: String,
    val puerto: Int,
    val clientUrl: String,
    /** Clave con la que el servidor firma los tokens JWT del login local. Nunca sale en los logs. */
    val jwtSecret: String,
    /** Si es false, POST /api/auth/login no existe y no se crean los usuarios de prueba. */
    val loginPruebaActivo: Boolean,
    /** Carpeta con las recetas (`*.json`). Relativa a la carpeta desde la que arranca el servidor. */
    val nivelesDir: String,
    /**
     * Si es true (y también [loginPruebaActivo]), al arrancar se cargan los datos de demo de ana, luis y sara
     * si aún no están (`demo/DatosDemo.kt`). Por defecto false.
     */
    val datosDemo: Boolean = false,
    /** Registro abierto de la demo (D15): REGISTRO_ACTIVO, REGISTRO_PROFESOR_ACTIVO y REGISTRO_LIMITE_POR_IP. */
    val registro: ConfigRegistro = ConfigRegistro(),
) {
    override fun toString() =
        "Config(baseDeDatos=${baseDeDatos.destino}, geminiModel=$geminiModel, puerto=$puerto, clientUrl=$clientUrl, " +
            "loginPruebaActivo=$loginPruebaActivo, nivelesDir=$nivelesDir, datosDemo=$datosDemo, registro=$registro)"

    companion object {
        private val OBLIGATORIAS = listOf("GEMINI_API_KEY", "DATABASE_URL", "JWT_SECRET")

        /** HS256 necesita una clave de al menos 256 bits: 32 caracteres. */
        const val LONGITUD_MINIMA_JWT_SECRET = 32

        /**
         * Lee las variables del sistema y, si no están, del `.env` de la raíz del repositorio.
         * Las variables del sistema tienen prioridad (así funciona igual en Docker).
         */
        fun cargar(): Config {
            val directorio = listOf(File("."), File(".."))
                .firstOrNull { File(it, ".env").isFile }
                ?.path ?: "."
            val env = dotenv {
                this.directory = directorio
                ignoreIfMissing = true
            }
            return desde { nombre -> env[nombre] }
        }

        /** Construye la configuración a partir de una función que busca variables (útil en tests). */
        fun desde(leer: (String) -> String?): Config {
            fun valor(nombre: String) = leer(nombre)?.trim()?.takeIf { it.isNotEmpty() }

            val faltan = OBLIGATORIAS.filter { valor(it) == null }
            if (faltan.isNotEmpty()) {
                throw ConfigException(
                    "Faltan variables obligatorias: ${faltan.joinToString(", ")}.\n" +
                        "Copia la plantilla (Copy-Item .env.example .env) en la raíz del repositorio " +
                        "y rellena esos valores. Ver docs/PARA_COMPANEROS.md.",
                )
            }

            val puertoTexto = valor("PORT") ?: "8081"
            val puerto = puertoTexto.toIntOrNull()?.takeIf { it in 1..65535 }
                ?: throw ConfigException("PORT debe ser un número entre 1 y 65535 (ahora vale \"$puertoTexto\").")

            val jwtSecret = valor("JWT_SECRET")!!
            if (jwtSecret.length < LONGITUD_MINIMA_JWT_SECRET) {
                // No se muestra el valor, solo su longitud.
                throw ConfigException(
                    "JWT_SECRET es demasiado corta (${jwtSecret.length} caracteres; mínimo $LONGITUD_MINIMA_JWT_SECRET).\n" +
                        "Genera una segura y pégala en el .env (ver docs/PARA_COMPANEROS.md).",
                )
            }

            fun booleano(nombre: String, porDefecto: Boolean): Boolean {
                val texto = valor(nombre) ?: return porDefecto
                return when (texto.lowercase()) {
                    "true" -> true
                    "false" -> false
                    else -> throw ConfigException("$nombre debe ser true o false (ahora vale \"$texto\").")
                }
            }
            val loginPruebaActivo = booleano("LOGIN_PRUEBA_ACTIVO", porDefecto = true)

            val limiteTexto = valor("REGISTRO_LIMITE_POR_IP") ?: "10"
            val limitePorIp = limiteTexto.toIntOrNull()?.takeIf { it >= 0 }
                ?: throw ConfigException(
                    "REGISTRO_LIMITE_POR_IP debe ser un número entero, 0 para desactivarlo (ahora vale \"$limiteTexto\").",
                )
            val registro = ConfigRegistro(
                activo = booleano("REGISTRO_ACTIVO", porDefecto = true),
                profesorActivo = booleano("REGISTRO_PROFESOR_ACTIVO", porDefecto = true),
                limitePorIp = limitePorIp,
                confiarEnProxy = booleano("CONFIAR_EN_PROXY", porDefecto = false),
            )

            return Config(
                geminiApiKey = valor("GEMINI_API_KEY")!!,
                baseDeDatos = convertirDatabaseUrl(valor("DATABASE_URL")!!),
                geminiModel = valor("GEMINI_MODEL") ?: "gemini-3.1-flash-lite",
                puerto = puerto,
                clientUrl = (valor("CLIENT_URL") ?: "http://localhost:5173").trimEnd('/'),
                jwtSecret = jwtSecret,
                loginPruebaActivo = loginPruebaActivo,
                nivelesDir = valor("NIVELES_DIR") ?: "levels",
                datosDemo = booleano("DATOS_DEMO", porDefecto = false),
                registro = registro,
            )
        }

        /**
         * Convierte `postgres://usuario:contraseña@host:puerto/db?sslmode=require` (formato de Tiger)
         * a una URL JDBC, con el usuario y la contraseña aparte y decodificados.
         * Una URL que ya empiece por `jdbc:postgresql://` se deja tal cual.
         */
        fun convertirDatabaseUrl(url: String): DatosBaseDeDatos {
            if (url.startsWith("jdbc:postgresql://")) return DatosBaseDeDatos(url, null, null)

            val esquema = listOf("postgres://", "postgresql://").firstOrNull { url.startsWith(it) }
                ?: throw ConfigException(
                    "DATABASE_URL debe empezar por postgres://, postgresql:// o jdbc:postgresql://.",
                )
            val resto = url.removePrefix(esquema)

            // La última '@' separa las credenciales del host (la contraseña podría contener '@').
            val arroba = resto.lastIndexOf('@')
            val credenciales = if (arroba >= 0) resto.substring(0, arroba) else null
            val destino = if (arroba >= 0) resto.substring(arroba + 1) else resto
            if (destino.isBlank() || destino.startsWith("/")) {
                throw ConfigException("DATABASE_URL no tiene host.")
            }
            // Comprueba que host, puerto y ruta tienen un formato válido (sin mostrar la URL).
            runCatching { URI("postgresql://$destino").host ?: error("sin host") }
                .getOrElse { throw ConfigException("DATABASE_URL tiene un host o puerto con formato no válido.") }

            val usuario = credenciales?.substringBefore(':')?.let(::decodificar)?.takeIf { it.isNotEmpty() }
            val contrasena = credenciales?.takeIf { ':' in it }?.substringAfter(':')?.let(::decodificar)

            return DatosBaseDeDatos("jdbc:postgresql://$destino", usuario, contrasena)
        }

        /** URL-decode de una parte de la URL. El '+' se respeta: en una URI no significa espacio. */
        private fun decodificar(texto: String): String =
            URLDecoder.decode(texto.replace("+", "%2B"), StandardCharsets.UTF_8)
    }
}
