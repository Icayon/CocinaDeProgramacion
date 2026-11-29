package cocina.server

import cocina.server.routes.DependenciasAlumno
import cocina.server.auth.Contrasenas
import cocina.server.auth.LimiteDeIntentos
import cocina.server.auth.TokensLocales
import cocina.server.intentos.IntentoFallido
import cocina.server.intentos.NuevoIntento
import cocina.server.intentos.RepositorioIntentos
import cocina.server.recetas.CatalogoRecetas
import cocina.server.routes.ConfigRegistro
import cocina.server.routes.DependenciasAuth
import cocina.server.profesor.Estudio
import cocina.server.profesor.FilaFallo
import cocina.server.profesor.FilaIntento
import cocina.server.profesor.FilaPista
import cocina.server.profesor.GeneradorEstudios
import cocina.server.profesor.InstruccionProfesor
import cocina.server.profesor.IntentoCompleto
import cocina.server.profesor.RepositorioProfesor
import cocina.server.routes.DependenciasMisiones
import cocina.server.routes.DependenciasProfesor
import cocina.server.misiones.EstadoMision
import cocina.server.misiones.GeneradorMisiones
import cocina.server.misiones.MisionGuardada
import cocina.server.misiones.RepositorioMisiones
import cocina.server.routes.DependenciasTutor
import cocina.server.tutor.ClienteGemini
import cocina.server.tutor.FormatoRespuesta
import cocina.server.tutor.NuevaPista
import cocina.server.tutor.RepositorioTutor
import cocina.server.tutor.Tutor
import cocina.server.usuarios.NuevoUsuario
import cocina.server.usuarios.RepositorioUsuarios
import cocina.server.usuarios.Rol
import cocina.server.usuarios.Usuario
import cocina.server.usuarios.UsuariosDePrueba
import io.ktor.server.application.Application
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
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

    override fun listarAlumnos() = porId.values.filter { it.rol == Rol.ALUMNO }.sortedBy { it.nombreVisible.lowercase() }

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

/** El límite por IP va desactivado salvo en el test que lo prueba (los tests registran muchos usuarios). */
fun authDePrueba(
    usuarios: RepositorioUsuarios = repositorioConUsuariosDePrueba(),
    loginPruebaActivo: Boolean = true,
    registro: ConfigRegistro = ConfigRegistro(limitePorIp = 0),
    limiteRegistro: LimiteDeIntentos = LimiteDeIntentos(registro.limitePorIp),
) = DependenciasAuth(
    usuarios, contrasenasDePrueba, TokensLocales(SECRETO_DE_PRUEBA), loginPruebaActivo, registro, limiteRegistro,
)

/** Repositorio de intentos en memoria para no necesitar Tiger en los tests. */
class RepositorioIntentosEnMemoria : RepositorioIntentos {
    val intentos = CopyOnWriteArrayList<NuevoIntento>()

    /** Cuándo se guardó cada intento (en Tiger lo pone la base de datos). */
    val fechas = ConcurrentHashMap<UUID, Instant>()

    override fun guardar(intento: NuevoIntento) {
        fechas[intento.id] = ahoraDePrueba()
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
    profesor: DependenciasProfesor = profesorDePrueba(auth.usuarios, intentos, tutor.repositorio),
    misiones: DependenciasMisiones = misionesDePrueba(recetas = recetas),
    comprobarBaseDeDatos: () -> Unit = {},
    /** Repaso del alumno; null: el de por defecto, sin IA. */
    alumno: DependenciasAlumno? = null,
) = if (alumno == null) {
    modulo("http://localhost:5173", auth, recetas, intentos, tutor, profesor, misiones, comprobarBaseDeDatos)
} else {
    modulo("http://localhost:5173", auth, recetas, intentos, tutor, profesor, misiones, comprobarBaseDeDatos, alumno)
}

/** Gemini de mentira: devuelve lo que se le diga y guarda los prompts que recibe. */
class GeminiFalso(
    var respuesta: () -> String = { """{"pista":"¿Dónde está la mano cuando cae el agua?","concepto":"secuencia"}""" },
) : ClienteGemini {
    val sistemas = CopyOnWriteArrayList<String>()
    val prompts = CopyOnWriteArrayList<String>()
    val formatos = CopyOnWriteArrayList<FormatoRespuesta>()

    override fun generar(instruccionSistema: String, prompt: String, formato: FormatoRespuesta): String {
        formatos += formato
        sistemas += instruccionSistema
        prompts += prompt
        return respuesta()
    }
}

/** Instrucciones del profesor y pistas en memoria. */
class RepositorioTutorEnMemoria : RepositorioTutor {
    val instrucciones = ConcurrentHashMap<UUID, String>()
    val pistas = CopyOnWriteArrayList<NuevaPista>()
    val fechasPistas = ConcurrentHashMap<UUID, Instant>()

    override fun instruccionesDe(alumnoId: UUID) = instrucciones[alumnoId]

    override fun guardarPista(pista: NuevaPista) {
        fechasPistas[pista.id] = ahoraDePrueba()
        pistas += pista
    }
}

fun tutorDePrueba(
    gemini: ClienteGemini = GeminiFalso(),
    repositorio: RepositorioTutor = RepositorioTutorEnMemoria(),
    tiempoMaximo: Duration = 10.seconds,
) = DependenciasTutor(Tutor(gemini, tiempoMaximo), repositorio)

private val relojDePrueba = AtomicLong(Instant.parse("2026-11-28T10:00:00Z").toEpochMilli())

/** Un instante distinto y posterior en cada llamada: así el orden por fecha de los tests no depende del reloj. */
fun ahoraDePrueba(): Instant = Instant.ofEpochMilli(relojDePrueba.addAndGet(1_000))

/**
 * El panel del profesor sobre los mismos datos en memoria que escriben las rutas de intentos y pistas.
 * Una instrucción guardada aquí también la ve el tutor (como en Tiger, donde es la misma tabla).
 */
class RepositorioProfesorEnMemoria(
    private val intentos: RepositorioIntentosEnMemoria,
    private val tutor: RepositorioTutorEnMemoria,
) : RepositorioProfesor {
    val historialInstrucciones = CopyOnWriteArrayList<InstruccionProfesor>()
    val estudiosGuardados = CopyOnWriteArrayList<Pair<Estudio, String>>()

    override fun intentos(alumnoId: UUID?) = intentos.intentos
        .filter { alumnoId == null || it.alumnoId == alumnoId }
        .map { FilaIntento(it.id, it.alumnoId, it.recetaId, it.exito, intentos.fechas.getValue(it.id)) }

    override fun fallos(alumnoId: UUID?) = intentos.intentos
        .filter { (alumnoId == null || it.alumnoId == alumnoId) && it.fallo != null }
        .map {
            val f = it.fallo!!
            FilaFallo(it.id, it.alumnoId, it.recetaId, f.tipo, f.paso, f.mensaje, f.concepto, intentos.fechas.getValue(it.id), f.bloque)
        }

    override fun intentosCompletos(alumnoId: UUID, limite: Int) = intentos.intentos
        .filter { it.alumnoId == alumnoId }
        .map { IntentoCompleto(it.id, it.recetaId, it.exito, intentos.fechas.getValue(it.id), it.programaJson, it.trazaJson) }
        .sortedByDescending { it.creadoEn }
        .take(limite)

    override fun pistas(alumnoId: UUID) = tutor.pistas
        .filter { it.alumnoId == alumnoId }
        .map { FilaPista(it.recetaId, it.intentoId, it.nivel, it.texto, it.concepto, it.origen, tutor.fechasPistas.getValue(it.id)) }
        .sortedByDescending { it.creadoEn }

    override fun instruccionesActuales() =
        // reversed: si dos tienen el mismo instante, gana la última guardada.
        historialInstrucciones.reversed().sortedByDescending { it.creadoEn }.distinctBy { it.alumnoId }.associateBy { it.alumnoId }

    override fun guardarInstruccion(instruccion: InstruccionProfesor) {
        historialInstrucciones += instruccion
        tutor.instrucciones[instruccion.alumnoId] = instruccion.texto
    }

    override fun estudios(alumnoId: UUID) =
        estudiosGuardados.map { it.first }.filter { it.alumnoId == alumnoId }.sortedByDescending { it.creadoEn }

    override fun guardarEstudio(estudio: Estudio, datosJson: String) {
        estudiosGuardados += estudio to datosJson
    }
}

fun profesorDePrueba(
    usuarios: RepositorioUsuarios,
    intentos: RepositorioIntentos,
    tutor: RepositorioTutor,
    gemini: ClienteGemini = GeminiFalso(),
) = DependenciasProfesor(
    usuarios,
    RepositorioProfesorEnMemoria(
        intentos as? RepositorioIntentosEnMemoria ?: RepositorioIntentosEnMemoria(),
        tutor as? RepositorioTutorEnMemoria ?: RepositorioTutorEnMemoria(),
    ),
    GeneradorEstudios(gemini),
)

// ── Programas de las misiones de pinche que usan varios tests ────────────────────────────────

const val PATATA = "pinche_1_patata"

/**
 * pinche_1_patata cortando con la patata aún en la mano: `precondicion_no_cumplida` en el bloque 4
 * (paso 3). Es el fallo más típico de la primera misión.
 */
const val PROGRAMA_CORTA_EN_LA_MANO = """{"instrucciones":[{"nombre":"ir_a","lugar":"despensa"},""" +
    """{"nombre":"coger","objeto":"patatas"},{"nombre":"ir_a","lugar":"encimera"},{"nombre":"cortar"}]}"""

/** pinche_1_patata dejando la patata pero sin coger el cuchillo: `objeto_no_disponible` en el paso 4. */
const val PROGRAMA_CORTA_SIN_CUCHILLO = """{"instrucciones":[{"nombre":"ir_a","lugar":"despensa"},""" +
    """{"nombre":"coger","objeto":"patatas"},{"nombre":"ir_a","lugar":"encimera"},""" +
    """{"nombre":"dejar","lugar":"encimera"},{"nombre":"cortar"}]}"""

/**
 * Una receta del vaso escrita aquí: en levels/ ya no hay ninguna, pero el servidor sigue sabiendo
 * ejecutar ese mundo. El programa inicial inclina el vaso antes de llegar a la cazuela.
 */
val RECETA_VASO_JSON = """
    { "receta": {
        "id": "vaso_de_prueba", "titulo": "Echa 200 ml de agua en la cazuela",
        "mundoInicial": {
          "mano": { "posicion": "reposo", "abierta": true, "sujeta": "nada", "levantada": false, "inclinada": false },
          "vaso": { "posicion": "mesa", "ml": 250 }, "cazuela": { "ml": 0 } },
        "objetivo": { "cazuelaMl": 200, "vasoPosicion": "mesa", "manoPosicion": "reposo" },
        "instruccionesDisponibles": ["moverMano", "abrirMano", "cerrarMano", "levantarMano",
                                     "bajarMano", "inclinarMano", "enderezarMano", "esperar"],
        "conceptos": ["secuencia", "precondiciones"] },
      "programaInicial": { "instrucciones": [
        { "nombre": "moverMano", "destino": "vaso" }, { "nombre": "cerrarMano" }, { "nombre": "levantarMano" },
        { "nombre": "inclinarMano" }, { "nombre": "moverMano", "destino": "cazuela" }, { "nombre": "esperar", "segundos": 4 },
        { "nombre": "enderezarMano" }, { "nombre": "moverMano", "destino": "mesa" }, { "nombre": "bajarMano" },
        { "nombre": "abrirMano" }, { "nombre": "moverMano", "destino": "reposo" } ] },
      "solucion": { "instrucciones": [
        { "nombre": "moverMano", "destino": "vaso" }, { "nombre": "cerrarMano" }, { "nombre": "levantarMano" },
        { "nombre": "moverMano", "destino": "cazuela" }, { "nombre": "inclinarMano" }, { "nombre": "esperar", "segundos": 4 },
        { "nombre": "enderezarMano" }, { "nombre": "moverMano", "destino": "mesa" }, { "nombre": "bajarMano" },
        { "nombre": "abrirMano" }, { "nombre": "moverMano", "destino": "reposo" } ] } }
""".trimIndent()

fun nivelVasoDePrueba() = CatalogoRecetas.desdeTexto(RECETA_VASO_JSON)

/**
 * Una misión de bucles de la tortilla escrita aquí (la antigua `tortilla_3_bucles`): en levels/ ahora solo
 * hay misiones de secuencia, pero el simulador y el tutor siguen sabiendo de bloques anidados y de
 * estructuras obligatorias. El programa inicial quema las patatas en el bloque 6.1.
 */
val RECETA_BUCLES_JSON = """
    { "receta": {
        "id": "bucles_de_prueba", "titulo": "Repetir sin repetirse", "mundo": "tortilla",
        "conceptos": ["bucle", "secuencia"],
        "mundoInicial": {
          "cocinero": { "lugar": "fogon", "manos": "aceite" },
          "patatas": { "posicion": "encimera", "cortadas": true },
          "huevos": { "posicion": "usado" },
          "cuenco": { "posicion": "encimera", "batido": true },
          "aceite": { "posicion": "manos" },
          "fuegoEncendido": true,
          "sarten": { "aceite": true } },
        "objetivo": { "patatasDoradas": true, "estructurasObligatorias": ["repetir_hasta"] },
        "instruccionesDisponibles": ["ir_a", "coger", "dejar", "echar", "remover", "esperar",
                                     "encender_fuego", "apagar_fuego", "repetir", "repetir_hasta"] },
      "programaInicial": { "instrucciones": [
        { "nombre": "dejar" }, { "nombre": "ir_a", "lugar": "encimera" }, { "nombre": "coger", "objeto": "patatas" },
        { "nombre": "ir_a", "lugar": "fogon" }, { "nombre": "echar", "objeto": "patatas" },
        { "nombre": "repetir", "veces": 6, "cuerpo": [ { "nombre": "remover" } ] } ] },
      "solucion": { "instrucciones": [
        { "nombre": "dejar" }, { "nombre": "ir_a", "lugar": "encimera" }, { "nombre": "coger", "objeto": "patatas" },
        { "nombre": "ir_a", "lugar": "fogon" }, { "nombre": "echar", "objeto": "patatas" },
        { "nombre": "repetir_hasta", "condicion": "patatas_doradas", "cuerpo": [ { "nombre": "remover" } ] } ] } }
""".trimIndent()

fun nivelBuclesDePrueba() = CatalogoRecetas.desdeTexto(RECETA_BUCLES_JSON)

/** Misiones personales en memoria. */
class RepositorioMisionesEnMemoria : RepositorioMisiones {
    val misiones = ConcurrentHashMap<String, MisionGuardada>()

    override fun guardar(mision: MisionGuardada) {
        // En Tiger la fecha la pone el servidor; aquí, un reloj que siempre avanza (para ordenar).
        misiones[mision.id] = mision.copy(creadaEn = ahoraDePrueba())
    }

    override fun actualizar(mision: MisionGuardada) {
        misiones.computeIfPresent(mision.id) { _, vieja -> mision.copy(creadaEn = vieja.creadaEn) }
    }

    override fun buscar(id: String) = misiones[id]

    override fun deAlumno(alumnoId: UUID, soloPublicadas: Boolean) = misiones.values
        .filter { it.alumnoId == alumnoId && (!soloPublicadas || it.estado == EstadoMision.PUBLICADA) }
        .sortedByDescending { it.creadaEn }

    override fun borrar(id: String) = misiones.remove(id) != null
}

fun misionesDePrueba(
    gemini: ClienteGemini = GeminiFalso(),
    repositorio: RepositorioMisiones = RepositorioMisionesEnMemoria(),
    recetas: CatalogoRecetas = catalogoDePrueba(),
) = DependenciasMisiones(repositorio, GeneradorMisiones(gemini, recetas))
