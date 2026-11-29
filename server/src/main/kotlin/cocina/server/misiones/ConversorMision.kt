package cocina.server.misiones

import cocina.server.recetas.CatalogoRecetas
import cocina.server.recetas.ErrorDeReceta
import cocina.server.recetas.Nivel
import cocina.shared.AccionesTortilla
import cocina.shared.Cocina
import cocina.shared.Estructuras
import cocina.shared.Instruccion
import cocina.shared.MUNDO_TORTILLA
import cocina.shared.Programa
import cocina.shared.TipoError
import cocina.shared.ejecutarTortilla
import cocina.shared.jsonCocina
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.security.SecureRandom

/** Prefijo de los ids de las misiones personales (`personal_` + 8 hexadecimales). */
const val PREFIJO_PERSONAL = "personal_"
const val RANGO_PERSONAL = "personal"

fun esIdPersonal(id: String) = id.startsWith(PREFIJO_PERSONAL)

private val aleatorio = SecureRandom()

fun nuevoIdPersonal(): String = PREFIJO_PERSONAL + (1..8).joinToString("") { "0123456789abcdef"[aleatorio.nextInt(16)].toString() }

/** El borrador no vale. El mensaje, en español, se le devuelve a la IA para que lo corrija (o al profesor). */
class BorradorNoValido(mensaje: String) : RuntimeException(mensaje)

/** Una misión ya convertida y validada: el nivel completo ({receta, programaInicial, solucion}). */
class MisionConvertida(val nivelJson: JsonObject, val nivel: Nivel) {
    val titulo: String get() = nivel.titulo
}

const val MAX_PASOS_SOLUCION = 40
const val MAX_SUBOBJETIVOS = 15
const val MAX_TITULO = 80
const val MAX_EXPLICACION = 900
const val MAX_ANALOGIA = 120
const val MAX_FIN = 500
const val MAX_TEXTO_SUBOBJETIVO = 80
const val MAX_AYUDA = 120
const val MAX_CONSEJO = 400

/**
 * Convierte un [BorradorMision] en un nivel como los de `levels/` y lo valida simulando la solución.
 * Cada `cuando` se calcula con lo que cambia en la cocina en el paso `trasPaso` de la solución.
 * Lanza [BorradorNoValido] con el motivo si algo falla.
 */
object ConversorMision {

    fun convertir(borrador: BorradorMision, id: String): MisionConvertida {
        val b = normalizar(borrador)
        validarTextos(b)
        val mundoInicial = PRESETS_INICIO[b.inicio]
            ?: throw BorradorNoValido("«inicio» tiene que ser uno de: ${PRESETS_INICIO.keys.joinToString()}.")
        validarAcciones(b)
        if (b.objetivo.vacio) throw BorradorNoValido("el objetivo está vacío: pon al menos un campo en «objetivo».")

        val instrucciones = b.solucion.map { Instruccion(it.nombre, lugar = it.lugar, objeto = it.objeto, segundos = it.segundos) }
        val programa = Programa(instrucciones)

        // Primero, la receta sin sub-objetivos para poder simular la solución.
        val base = construir(b, id, jsonCocina.parseToJsonElement(mundoInicial).jsonObject, programa, JsonArray(emptyList()))
        val nivelBase = leer(base)
        val traza = ejecutarTortilla(nivelBase.tortilla!!, programa)
        traza.error?.takeIf { it.tipo != TipoError.OBJETIVO_NO_CUMPLIDO }?.let { e ->
            // ruta[0] es la instrucción de la solución (el número de paso de la traza no coincide con esperas largas)
            val i = e.ruta?.firstOrNull() ?: e.paso
            val donde = i?.let { p -> " en el paso ${p + 1} (${describir(b.solucion.getOrNull(p))})" }.orEmpty()
            val antes = e.paso?.let { traza.pasos.getOrNull(it)?.antes }
            val estado = antes?.let { " Justo antes de ese paso: ${resumirCocina(it)}." }.orEmpty()
            throw BorradorNoValido("la solución no funciona$donde: ${e.mensaje}$estado")
        }
        if (!traza.objetivoCumplido) {
            throw BorradorNoValido(
                "la solución no cumple el objetivo: ${traza.error?.mensaje.orEmpty()} Al acabar: ${resumirCocina(traza.mundoFinal)}.",
            )
        }
        if (traza.pasos.size != instrucciones.size) {
            throw BorradorNoValido("la solución solo puede tener acciones sueltas, una por paso.")
        }
        if (ejecutarTortilla(nivelBase.tortilla!!, Programa(emptyList())).objetivoCumplido) {
            throw BorradorNoValido("el objetivo ya se cumple sin hacer nada: pide algo que haya que conseguir.")
        }

        val subobjetivos = subobjetivosConCuando(b, traza.pasos.map { it.antes to it.despues })
        val nivelJson = construir(b, id, jsonCocina.parseToJsonElement(mundoInicial).jsonObject, programa, subobjetivos)
        return MisionConvertida(nivelJson, leer(nivelJson))
    }

    /** Quita espacios y los argumentos que no usa cada acción (la IA a veces manda "" o 0). */
    private fun normalizar(b: BorradorMision) = b.copy(
        titulo = b.titulo.trim(),
        explicacion = b.explicacion.trim(),
        analogia = b.analogia.trim(),
        fin = b.fin.trim(),
        inicio = b.inicio.trim(),
        acciones = b.acciones.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        solucion = b.solucion.map { p ->
            val nombre = p.nombre.trim()
            PasoBorrador(
                nombre = nombre,
                lugar = p.lugar?.trim()?.takeIf { it.isNotEmpty() && nombre in USAN_LUGAR },
                objeto = p.objeto?.trim()?.takeIf { it.isNotEmpty() && nombre in USAN_OBJETO },
                segundos = p.segundos?.takeIf { it > 0 && nombre == AccionesTortilla.ESPERAR },
            )
        },
        subobjetivos = b.subobjetivos.map {
            it.copy(texto = it.texto.trim(), ayuda = it.ayuda.trim(), consejo = it.consejo.trim())
        },
    )

    private val USAN_LUGAR = setOf(AccionesTortilla.IR_A, AccionesTortilla.DEJAR)
    private val USAN_OBJETO = setOf(AccionesTortilla.COGER, AccionesTortilla.ECHAR)

    private fun validarTextos(b: BorradorMision) {
        fun texto(valor: String, campo: String, max: Int, obligatorio: Boolean = true) {
            if (obligatorio && valor.isEmpty()) throw BorradorNoValido("«$campo» está vacío.")
            if (valor.length > max) throw BorradorNoValido("«$campo» es demasiado largo (máximo $max caracteres).")
        }
        texto(b.titulo, "titulo", MAX_TITULO)
        texto(b.explicacion, "explicacion", MAX_EXPLICACION)
        texto(b.analogia, "analogia", MAX_ANALOGIA, obligatorio = false)
        texto(b.fin, "fin", MAX_FIN)
        if (b.subobjetivos.isEmpty()) throw BorradorNoValido("faltan los «subobjetivos».")
        if (b.subobjetivos.size > MAX_SUBOBJETIVOS) {
            throw BorradorNoValido("hay demasiados subobjetivos (máximo $MAX_SUBOBJETIVOS).")
        }
        b.subobjetivos.forEachIndexed { i, s ->
            texto(s.texto, "subobjetivos[$i].texto", MAX_TEXTO_SUBOBJETIVO)
            texto(s.ayuda, "subobjetivos[$i].ayuda", MAX_AYUDA, obligatorio = false)
            texto(s.consejo, "subobjetivos[$i].consejo", MAX_CONSEJO, obligatorio = false)
        }
        if (b.subobjetivos.all { it.oculto }) throw BorradorNoValido("todos los subobjetivos están ocultos: deja alguno visible.")
    }

    private fun validarAcciones(b: BorradorMision) {
        if (b.acciones.isEmpty()) throw BorradorNoValido("«acciones» está vacío.")
        b.acciones.firstOrNull { it in Estructuras.TODAS }?.let {
            throw BorradorNoValido("«$it» es una estructura: en las misiones personales solo hay acciones (${AccionesTortilla.TODAS.joinToString()}).")
        }
        b.acciones.firstOrNull { it !in AccionesTortilla.TODAS }?.let {
            throw BorradorNoValido("«$it» no es una acción. Las acciones son: ${AccionesTortilla.TODAS.joinToString()}.")
        }
        if (b.solucion.isEmpty()) throw BorradorNoValido("la «solucion» está vacía.")
        if (b.solucion.size > MAX_PASOS_SOLUCION) {
            throw BorradorNoValido("la solución tiene ${b.solucion.size} pasos (máximo $MAX_PASOS_SOLUCION).")
        }
        b.solucion.forEachIndexed { i, p ->
            if (p.nombre !in b.acciones) {
                throw BorradorNoValido("el paso ${i + 1} de la solución usa «${p.nombre}», que no está en «acciones».")
            }
        }
        b.subobjetivos.forEachIndexed { i, s ->
            if (s.trasPaso !in 1..b.solucion.size) {
                throw BorradorNoValido("subobjetivos[$i].trasPaso tiene que estar entre 1 y ${b.solucion.size}.")
            }
        }
    }

    private fun describir(p: PasoBorrador?): String =
        p?.let { listOfNotNull(it.nombre, it.lugar, it.objeto, it.segundos?.toString()).joinToString(" ") } ?: "?"

    /** Ordena por `trasPaso`, calcula cada `cuando` y se asegura de que el último visible es el objetivo. */
    private fun subobjetivosConCuando(b: BorradorMision, estados: List<Pair<Cocina, Cocina>>): JsonArray {
        val ultimo = b.solucion.size
        val ordenados = b.subobjetivos.sortedBy { it.trasPaso }.toMutableList()
        if (ordenados.none { !it.oculto && it.trasPaso == ultimo }) {
            ordenados += SubobjetivoBorrador(texto = b.titulo.take(MAX_TEXTO_SUBOBJETIVO), oculto = false, trasPaso = ultimo)
        }
        return buildJsonArray {
            ordenados.forEachIndexed { i, s ->
                add(
                    buildJsonObject {
                        put("id", "paso_${i + 1}")
                        put("texto", s.texto)
                        if (s.ayuda.isNotEmpty()) put("ayuda", s.ayuda)
                        if (s.consejo.isNotEmpty()) put("consejo", s.consejo)
                        if (s.oculto) put("oculto", true)
                        val (antes, despues) = estados[s.trasPaso - 1]
                        put("cuando", if (!s.oculto && s.trasPaso == ultimo) JsonPrimitive("objetivo") else cuando(antes, despues))
                    },
                )
            }
        }
    }

    /**
     * Las hojas que cambian de [antes] a [despues], con rutas con puntos ("patatas.posicion"). Números como
     * `{"min": n}`; lo que desaparece (p. ej. las manos al soltar) como `{"no": valorAnterior}`. Sin cambios,
     * el sitio del cocinero. No cuenta `tic` ni las listas (charcos).
     */
    fun cuando(antes: Cocina, despues: Cocina): JsonObject {
        val a = hojas(jsonCocina.encodeToJsonElement(antes).jsonObject)
        val d = hojas(jsonCocina.encodeToJsonElement(despues).jsonObject)
        val cambios = linkedMapOf<String, JsonElement>()
        for (ruta in (d.keys + a.keys).distinct()) {
            if (ruta == "tic") continue
            val va = a[ruta]
            val vd = d[ruta]
            if (va == vd) continue
            cambios[ruta] = when {
                vd == null -> buildJsonObject { put("no", va!!) }
                vd.isString || vd.booleanOrNull != null -> vd
                else -> buildJsonObject { put("min", vd) }
            }
        }
        if (cambios.isNotEmpty()) return JsonObject(cambios)
        val lugar = despues.cocinero.lugar
        return if (lugar != null) {
            buildJsonObject { put("cocinero.lugar", jsonCocina.encodeToJsonElement(lugar)) }
        } else {
            buildJsonObject { putJsonObject("tic") { put("min", despues.tic) } }
        }
    }

    private fun hojas(objeto: JsonObject, prefijo: String = ""): Map<String, JsonPrimitive> = buildMap {
        for ((clave, valor) in objeto) {
            val ruta = if (prefijo.isEmpty()) clave else "$prefijo.$clave"
            when (valor) {
                is JsonObject -> putAll(hojas(valor, ruta))
                is JsonNull -> Unit
                is JsonPrimitive -> put(ruta, valor)
                is JsonArray -> Unit
            }
        }
    }

    private fun construir(
        b: BorradorMision,
        id: String,
        mundoInicial: JsonObject,
        solucion: Programa,
        subobjetivos: JsonArray,
    ): JsonObject = buildJsonObject {
        putJsonObject("receta") {
            put("id", id)
            put("titulo", b.titulo)
            put("mundo", MUNDO_TORTILLA)
            put("rango", RANGO_PERSONAL)
            put("nivel", 1)
            put("concepto", "Secuencia")
            putJsonArray("conceptos") { add(JsonPrimitive("secuencia")) }
            putJsonObject("chef") {
                put("explicacion", b.explicacion)
                put("analogia", b.analogia)
                put("fin", b.fin)
            }
            put("subobjetivos", subobjetivos)
            put("mundoInicial", mundoInicial)
            put("objetivo", jsonCocina.encodeToJsonElement(b.objetivo))
            put("instruccionesDisponibles", JsonArray(b.acciones.map(::JsonPrimitive)))
        }
        putJsonObject("programaInicial") { putJsonArray("instrucciones") {} }
        put("solucion", jsonCocina.encodeToJsonElement(solucion))
    }

    private fun leer(nivelJson: JsonObject): Nivel = try {
        CatalogoRecetas.desdeTexto(nivelJson.toString())
    } catch (e: ErrorDeReceta) {
        throw BorradorNoValido("el nivel no se puede leer: ${e.message}")
    }
}

/** La cocina en una frase, para que Gemini entienda por qué falla su solución (dónde está, qué lleva, la sartén…). */
internal fun resumirCocina(c: Cocina): String {
    val s = c.sarten
    val sarten = buildList {
        if (s.aceite) add("aceite")
        if (s.patatas) add("patatas (${s.coccionPatatas} s al fuego, doradas desde 6)")
        if (s.huevo) add(if (s.volteada) "tortilla volteada (${s.coccionVuelta} s por el otro lado, lista desde 3)" else "huevo (${s.cuajado} s, cuajado desde 4)")
    }.ifEmpty { listOf("vacía") }.joinToString(", ")
    val lugar = c.cocinero.lugar?.name?.lowercase() ?: "en medio de la cocina"
    val manos = c.cocinero.manos?.name?.lowercase() ?: "nada"
    return "el cocinero está en $lugar y lleva en las manos: $manos; fuego ${if (c.fuegoEncendido) "encendido" else "apagado"}; " +
        "nevera ${if (c.neveraAbierta) "abierta" else "cerrada"}; sartén: $sarten; bol: ${if (c.cuenco.batido) "huevo batido" else "vacío"}" +
        (if (c.cuenco.sal || s.sal) " con sal" else "")
}
