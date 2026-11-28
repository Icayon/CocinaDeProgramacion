package cocina.server

import cocina.server.auth.Contrasenas
import cocina.server.auth.TokensLocales
import cocina.server.intentos.IntentoFallido
import cocina.server.intentos.NuevoIntento
import cocina.server.intentos.RepositorioIntentos
import cocina.server.recetas.CatalogoRecetas
import cocina.server.routes.DependenciasAuth
import cocina.server.routes.DependenciasTutor
import cocina.server.tutor.ClienteGemini
import cocina.server.tutor.NuevaPista
import cocina.server.tutor.RepositorioTutor
import cocina.server.tutor.Tutor
import cocina.server.usuarios.NuevoUsuario
import cocina.server.usuarios.RepositorioUsuarios
import cocina.server.usuarios.Usuario
import cocina.server.usuarios.UsuariosDePrueba
import io.ktor.server.application.Application
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// Valores de mentira: nunca claves reales en los tests.
const val SECRETO_DE_PRUEBA = "secreto-de-prueba-de-al-menos-32-caracteres"

/** Coste mínimo de bcrypt: los tests van rápidos y el código es el mismo. */
val contrasenasDePrueba = Contrasenas(coste = 4)

/** Repositorio en memoria para no necesitar Tiger en los tests. */
class RepositorioUsuariosEnMemoria : RepositorioUsuarios {
    private val porId = ConcurrentHashMap<UUID, Usuario>()

    override fun buscarPorNombreUsuario(nombreUsuario: String) =
        porId.values.firstOrNull { it.nombreUsuario == nombreUsuario.lowercase() }

    override fun buscarPorId(id: UUID) = porId[id]

    override fun buscarPorAuth0Sub(auth0Sub: String) = porId.values.firstOrNull { it.auth0Sub == auth0Sub }

    @Synchronized
    override fun crearSiNoExiste(nuevo: NuevoUsuario): Boolean {
        if (buscarPorNombreUsuario(nuevo.nombreUsuario) != null) return false
        val id = UUID.randomUUID()
        porId[id] = Usuario(
            id, nuevo.nombreUsuario.lowercase(), nuevo.nombreVisible, nuevo.rol, nuevo.hashContrasena, nuevo.auth0Sub,
        )
        return true
    }

    fun borrar(nombreUsuario: String) {
        buscarPorNombreUsuario(nombreUsuario)?.let { porId.remove(it.id) }
    }
}

/** Repositorio con los usuarios de prueba ya creados. */
fun repositorioConUsuariosDePrueba() = RepositorioUsuariosEnMemoria().also {
    UsuariosDePrueba.crear(it, contrasenasDePrueba)
}

fun authDePrueba(
    usuarios: RepositorioUsuarios = repositorioConUsuariosDePrueba(),
    loginPruebaActivo: Boolean = true,
) = DependenciasAuth(usuarios, contrasenasDePrueba, TokensLocales(SECRETO_DE_PRUEBA), loginPruebaActivo)

/** Repositorio de intentos en memoria para no necesitar Tiger en los tests. */
class RepositorioIntentosEnMemoria : RepositorioIntentos {
    val intentos = CopyOnWriteArrayList<NuevoIntento>()

    override fun guardar(intento: NuevoIntento) {
        intentos += intento
    }

    override fun contarFallos(alumnoId: UUID, recetaId: String) =
        intentos.count { it.alumnoId == alumnoId && it.recetaId == recetaId && it.fallo != null }

    override fun ultimoFallido(alumnoId: UUID, recetaId: String) =
        intentos.lastOrNull { it.alumnoId == alumnoId && it.recetaId == recetaId && it.fallo != null }
            ?.let { IntentoFallido(it.id, it.programaJson, it.fallo!!.tipo, it.fallo.paso, it.fallo.mensaje) }
}

/** Carpeta levels/ del repositorio (la pasa Gradle en server/build.gradle.kts). */
val carpetaNiveles = File(System.getProperty("cocina.nivelesDir") ?: "../levels")

/** Las recetas reales de levels/. */
fun catalogoDePrueba() = CatalogoRecetas.cargar(carpetaNiveles)

/** El módulo con dependencias de prueba: usuarios e intentos en memoria y las recetas de levels/. */
fun Application.moduloDePrueba(
    auth: DependenciasAuth = authDePrueba(),
    recetas: CatalogoRecetas = catalogoDePrueba(),
    intentos: RepositorioIntentos = RepositorioIntentosEnMemoria(),
    tutor: DependenciasTutor = tutorDePrueba(),
    comprobarBaseDeDatos: () -> Unit = {},
) = modulo("http://localhost:5173", auth, recetas, intentos, tutor, comprobarBaseDeDatos)

/** Gemini de mentira: devuelve lo que se le diga y guarda los prompts que recibe. */
class GeminiFalso(
    var respuesta: () -> String = { """{"pista":"¿Dónde está la mano cuando cae el agua?","concepto":"secuencia"}""" },
) : ClienteGemini {
    val sistemas = CopyOnWriteArrayList<String>()
    val prompts = CopyOnWriteArrayList<String>()

    override fun generar(instruccionSistema: String, prompt: String): String {
        sistemas += instruccionSistema
        prompts += prompt
        return respuesta()
    }
}

/** Instrucciones del profesor y pistas en memoria. */
class RepositorioTutorEnMemoria : RepositorioTutor {
    val instrucciones = ConcurrentHashMap<UUID, String>()
    val pistas = CopyOnWriteArrayList<NuevaPista>()

    override fun instruccionesDe(alumnoId: UUID) = instrucciones[alumnoId]

    override fun guardarPista(pista: NuevaPista) {
        pistas += pista
    }
}

fun tutorDePrueba(
    gemini: ClienteGemini = GeminiFalso(),
    repositorio: RepositorioTutor = RepositorioTutorEnMemoria(),
    tiempoMaximo: Duration = 10.seconds,
) = DependenciasTutor(Tutor(gemini, tiempoMaximo), repositorio)
