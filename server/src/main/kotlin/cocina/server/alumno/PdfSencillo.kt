package cocina.server.alumno

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Un PDF de texto, sin librerías: páginas A4 con títulos y párrafos en Helvetica. Basta para el repaso del alumno
 * y evita añadir una dependencia. Codificación WinAnsi (cp1252): admite tildes, ñ, ü, «», ¿, ¡ y la mayoría de
 * signos del español; lo que no cabe (emojis, flechas) se cambia por «?».
 */
class PdfSencillo(private val titulo: String) {
    private sealed interface Bloque
    private class Texto(val texto: String, val tamano: Float, val negrita: Boolean, val gris: Boolean, val antes: Float) : Bloque
    private class Linea(val antes: Float) : Bloque

    private val bloques = mutableListOf<Bloque>()

    fun titulo(t: String) = apply { bloques += Texto(t, 20f, negrita = true, gris = false, antes = 0f) }
    fun subtitulo(t: String) = apply { bloques += Texto(t, 10f, negrita = false, gris = true, antes = 4f) }
    fun apartado(t: String) = apply { bloques += Texto(t, 13f, negrita = true, gris = false, antes = 16f) }
    fun parrafo(t: String) = apply { bloques += Texto(t, 11f, negrita = false, gris = false, antes = 5f) }
    fun punto(t: String) = apply { bloques += Texto("•  $t", 11f, negrita = false, gris = false, antes = 4f) }
    fun nota(t: String) = apply { bloques += Texto(t, 8.5f, negrita = false, gris = true, antes = 18f) }
    fun separador() = apply { bloques += Linea(8f) }

    fun bytes(): ByteArray {
        val paginas = maquetar()
        val objetos = mutableListOf<ByteArray>()
        fun obj(s: String) = objetos.add(s.toByteArray(WIN_ANSI)).let { objetos.size }

        // 1 catálogo, 2 páginas, 3 y 4 fuentes; después, por cada página, su contenido y la página.
        obj("<< /Type /Catalog /Pages 2 0 R >>")
        obj("") // las páginas se rellenan al final, cuando se sabe qué objetos son
        obj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        obj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
        val idsPagina = paginas.map { contenido ->
            val datos = contenido.toByteArray(WIN_ANSI)
            objetos.add("<< /Length ${datos.size} >>\nstream\n".toByteArray(WIN_ANSI) + datos + "\nendstream".toByteArray(WIN_ANSI))
            val idContenido = objetos.size
            obj("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $ANCHO $ALTO] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $idContenido 0 R >>")
        }
        objetos[1] = "<< /Type /Pages /Kids [${idsPagina.joinToString(" ") { "$it 0 R" }}] /Count ${idsPagina.size} >>".toByteArray(WIN_ANSI)

        val salida = ByteArrayOutputStream()
        salida.write("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n".toByteArray(Charsets.ISO_8859_1))
        val posiciones = objetos.mapIndexed { i, o ->
            val pos = salida.size()
            salida.write("${i + 1} 0 obj\n".toByteArray(WIN_ANSI))
            salida.write(o)
            salida.write("\nendobj\n".toByteArray(WIN_ANSI))
            pos
        }
        val xref = salida.size()
        val tabla = buildString {
            append("xref\n0 ${objetos.size + 1}\n0000000000 65535 f \n")
            posiciones.forEach { append(String.format("%010d 00000 n \n", it)) }
            append("trailer\n<< /Size ${objetos.size + 1} /Root 1 0 R /Info << /Title (${escapar(titulo)}) /Producer (Cooking Code) >> >>\n")
            append("startxref\n$xref\n%%EOF\n")
        }
        salida.write(tabla.toByteArray(WIN_ANSI))
        return salida.toByteArray()
    }

    /** Reparte los bloques en páginas y devuelve, por página, sus órdenes de dibujo. */
    private fun maquetar(): List<String> {
        val paginas = mutableListOf<StringBuilder>()
        var pagina = StringBuilder().also { paginas += it }
        var y = ALTO - MARGEN
        fun nuevaPagina() {
            pagina = StringBuilder().also { paginas += it }
            y = ALTO - MARGEN
        }
        for (b in bloques) {
            when (b) {
                is Linea -> {
                    y -= b.antes
                    pagina.append("0.8 G 0.6 w $MARGEN ${fmt(y)} m ${ANCHO - MARGEN} ${fmt(y)} l S 0 G\n")
                    y -= 6f
                }
                is Texto -> {
                    val interlinea = b.tamano * 1.35f
                    val sangria = if (b.texto.startsWith("•")) 14f else 0f
                    val lineas = partir(b.texto, b.tamano, b.negrita, ANCHO - 2 * MARGEN - sangria)
                    y -= b.antes
                    lineas.forEachIndexed { i, linea ->
                        if (y - interlinea < MARGEN) nuevaPagina()
                        y -= interlinea
                        val x = MARGEN + if (i > 0) sangria else 0f
                        val fuente = if (b.negrita) "F2" else "F1"
                        val color = if (b.gris) "0.4 g" else "0 g"
                        pagina.append("BT $color /$fuente ${fmt(b.tamano)} Tf ${fmt(x)} ${fmt(y)} Td (${escapar(linea)}) Tj ET\n")
                    }
                }
            }
        }
        return paginas.map { it.toString() }
    }

    /** Corta el texto en líneas que caben en [ancho] puntos (anchos medios de Helvetica, suficiente para texto). */
    private fun partir(texto: String, tamano: Float, negrita: Boolean, ancho: Float): List<String> {
        val maxCaracteres = (ancho / (tamano * if (negrita) 0.56f else 0.52f)).toInt().coerceAtLeast(10)
        val lineas = mutableListOf<String>()
        var actual = StringBuilder()
        for (palabra in texto.split(' ')) {
            if (actual.isNotEmpty() && actual.length + 1 + palabra.length > maxCaracteres) {
                lineas += actual.toString()
                actual = StringBuilder()
            }
            if (actual.isNotEmpty()) actual.append(' ')
            actual.append(palabra)
        }
        if (actual.isNotEmpty()) lineas += actual.toString()
        return lineas.ifEmpty { listOf("") }
    }

    private fun escapar(s: String): String {
        val codificable = s.map { if (WIN_ANSI.newEncoder().canEncode(it)) it else '?' }.joinToString("")
        return codificable.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)").replace("\r", "").replace("\n", " ")
    }

    private fun fmt(n: Float) = String.format(java.util.Locale.ROOT, "%.2f", n)

    private companion object {
        val WIN_ANSI: Charset = Charset.forName("windows-1252")
        const val ANCHO = 595f // A4 en puntos
        const val ALTO = 842f
        const val MARGEN = 56f
    }
}
