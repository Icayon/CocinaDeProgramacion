package cocina.server.profesor

import cocina.server.intentos.valorJson
import cocina.server.recetas.CatalogoRecetas
import cocina.shared.TipoError
import kotlinx.serialization.Serializable
import java.util.UUID

// ── Datos de un alumno (lo que se envía a Gemini para el estudio) ─────────────────────────────

@Serializable
data class Cuenta(val clave: String, val veces: Int)

/**
 * Un fallo repetido en un paso concreto. `numeroDePaso` empieza en 1, como lo ve el alumno. En el mundo
 * tortilla se agrupa por `bloque` ("6.1"), porque con bucles el número de paso cambia de un intento a otro;
 * `numeroDePaso` es entonces el más frecuente.
 */
@Serializable
data class CuentaPaso(
    val recetaId: String,
    val numeroDePaso: Int?,
    val tipoError: String,
    val veces: Int,
    val bloque: String? = null,
    /** Título de la misión, para que el estudio la nombre como la ve el alumno. */
    val titulo: String? = null,
    /** Lo que dijo el simulador en ese fallo (el mensaje más repetido): dice exactamente qué hizo mal. */
    val mensaje: String? = null,
)

/** Clave para agrupar fallos iguales: el bloque si lo hay; si no, el paso. */
private fun FilaFallo.dondeFalla(): Any? = bloque ?: paso

/** El valor más repetido (el primero si empatan). */
private fun <T> List<T>.masFrecuente(): T = groupingBy { it }.eachCount().maxBy { it.value }.key

@Serializable
data class DatosRecetaAlumno(
    val recetaId: String,
    val titulo: String,
    val intentos: Int,
    val fallos: Int,
    val resuelta: Boolean,
    /** Intentos que necesitó hasta el primer acierto (incluido). Null si no la ha resuelto. */
    val intentosHastaResolver: Int?,
)

/**
 * Lo que se sabe de un alumno, AGREGADO: cuántas veces falla en cada tipo de error, paso, concepto
 * y receta. Es lo único que recibe Gemini para el estudio (nunca trazas ni el nombre del alumno)
 * y se guarda con el estudio en `estudios.datos`.
 */
@Serializable
data class AgregadosAlumno(
    val intentos: Int,
    val fallos: Int,
    val recetasIntentadas: Int,
    val recetasResueltas: Int,
    val porReceta: List<DatosRecetaAlumno>,
    val porTipoDeError: List<Cuenta>,
    val porPaso: List<CuentaPaso>,
    val porConcepto: List<Cuenta>,
    val pistasRecibidas: Int,
    val pistasPorNivel: List<Cuenta>,
    val instruccionDelProfesor: String?,
    /** Las órdenes del alumno hasta cada fallo repetido ([ejemplosDeFallo]): de ahí sale el patrón. */
    val ejemplosDeFallo: List<EjemploFallo> = emptyList(),
)

/** Cuenta por clave, de más a menos veces (y por clave si empatan, para que el orden no cambie). */
private fun <T> List<T>.contarPor(clave: (T) -> String?): List<Cuenta> =
    mapNotNull(clave).groupingBy { it }.eachCount()
        .map { (c, n) -> Cuenta(c, n) }
        .sortedWith(compareByDescending<Cuenta> { it.veces }.thenBy { it.clave })

fun agregarAlumno(
    intentos: List<FilaIntento>,
    fallos: List<FilaFallo>,
    pistas: List<FilaPista>,
    instruccion: String?,
    titulo: (String) -> String?,
): AgregadosAlumno {
    val porReceta = intentos.groupBy { it.recetaId }.map { (recetaId, suyos) ->
        val ordenados = suyos.sortedBy { it.creadoEn }
        val primerAcierto = ordenados.indexOfFirst { it.exito }
        DatosRecetaAlumno(
            recetaId = recetaId,
            titulo = titulo(recetaId) ?: recetaId,
            intentos = suyos.size,
            fallos = suyos.count { !it.exito },
            resuelta = primerAcierto >= 0,
            intentosHastaResolver = if (primerAcierto >= 0) primerAcierto + 1 else null,
        )
    }.sortedBy { it.recetaId }

    val porPaso = fallos.groupBy { Triple(it.recetaId, it.dondeFalla(), it.tipo) }
        .map { (clave, lista) ->
            CuentaPaso(
                recetaId = clave.first,
                numeroDePaso = lista.map { it.paso }.masFrecuente()?.plus(1),
                tipoError = clave.third.valorJson,
                veces = lista.size,
                bloque = lista.first().bloque,
                titulo = titulo(clave.first) ?: clave.first,
                mensaje = lista.map { it.mensaje }.masFrecuente(),
            )
        }
        .sortedWith(compareByDescending<CuentaPaso> { it.veces }.thenBy { it.recetaId }.thenBy { it.numeroDePaso ?: Int.MAX_VALUE })

    return AgregadosAlumno(
        intentos = intentos.size,
        fallos = fallos.size,
        recetasIntentadas = porReceta.size,
        recetasResueltas = porReceta.count { it.resuelta },
        porReceta = porReceta,
        porTipoDeError = fallos.contarPor { it.tipo.valorJson },
        porPaso = porPaso,
        porConcepto = fallos.contarPor { it.concepto },
        pistasRecibidas = pistas.size,
        pistasPorNivel = pistas.contarPor { "nivel ${it.nivel}" },
        instruccionDelProfesor = instruccion,
    )
}

// ── Resumen de la clase (sin IA) ──────────────────────────────────────────────────────────────

/**
 * Un fallo que se repite en la clase. `paso` es el índice del paso, como en la traza (0, 1, 2...).
 * Si hay `bloque` ("6.1", contando desde 1), se agrupa por él y `paso` es el más frecuente.
 */
@Serializable
data class FalloRepetido(
    val tipo: TipoError,
    val paso: Int? = null,
    val bloque: String? = null,
    /** El mensaje más frecuente de ese fallo. */
    val mensaje: String,
    /** Alumnos distintos que lo tienen. */
    val alumnos: Int,
    /** Veces en total. */
    val veces: Int,
)

@Serializable
data class ResumenRecetaClase(
    val recetaId: String,
    val titulo: String,
    val alumnosQueLaIntentan: Int,
    val alumnosQueLaResuelven: Int,
    val fallosMasRepetidos: List<FalloRepetido>,
)

@Serializable
data class ResumenClase(val alumnos: Int, val recetas: List<ResumenRecetaClase>)

const val MAX_FALLOS_REPETIDOS = 5

/** Por cada receta del catálogo: quién la intenta, quién la resuelve y qué fallos se repiten más. */
fun resumirClase(
    alumnos: Set<UUID>,
    intentos: List<FilaIntento>,
    fallos: List<FilaFallo>,
    recetas: CatalogoRecetas,
): ResumenClase {
    // Solo cuentan los alumnos (no un profesor que haya probado algo).
    val suyos = intentos.filter { it.alumnoId in alumnos }
    val susFallos = fallos.filter { it.alumnoId in alumnos }
    val porReceta = recetas.todos.map { nivel ->
        val intentosReceta = suyos.filter { it.recetaId == nivel.id }
        val repetidos = susFallos.filter { it.recetaId == nivel.id }
            .groupBy { it.tipo to it.dondeFalla() }
            .map { (clave, lista) ->
                FalloRepetido(
                    tipo = clave.first,
                    paso = lista.map { it.paso }.masFrecuente(),
                    bloque = lista.first().bloque,
                    mensaje = lista.map { it.mensaje }.masFrecuente(),
                    alumnos = lista.map { it.alumnoId }.distinct().size,
                    veces = lista.size,
                )
            }
            .sortedWith(compareByDescending<FalloRepetido> { it.alumnos }.thenByDescending { it.veces })
            .take(MAX_FALLOS_REPETIDOS)
        ResumenRecetaClase(
            recetaId = nivel.id,
            titulo = nivel.titulo,
            alumnosQueLaIntentan = intentosReceta.map { it.alumnoId }.distinct().size,
            alumnosQueLaResuelven = intentosReceta.filter { it.exito }.map { it.alumnoId }.distinct().size,
            fallosMasRepetidos = repetidos,
        )
    }
    return ResumenClase(alumnos.size, porReceta)
}

/** Como [agregarAlumno], con los títulos del catálogo (sin misiones personales). */
fun agregarAlumno(
    intentos: List<FilaIntento>,
    fallos: List<FilaFallo>,
    pistas: List<FilaPista>,
    instruccion: String?,
    recetas: CatalogoRecetas,
): AgregadosAlumno = agregarAlumno(intentos, fallos, pistas, instruccion) { recetas.buscar(it)?.titulo }
