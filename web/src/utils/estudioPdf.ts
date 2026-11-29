/*
 * Guardar el estudio de un alumno en PDF, sin librerías: se imprime una hoja A4 solo con el estudio y el título
 * del documento hace de nombre de archivo («Estudio_Ana_2026-11-29»). En el diálogo de impresión, el profesor
 * elige «Guardar como PDF». Chrome y Edge usan ese nombre; Firefox puede proponer otro.
 *
 * Está lista para enganchar a un botón de la sala del profesorado (no hay botón todavía):
 *
 *   import { guardarEstudioEnPdf } from '../utils/estudioPdf';
 *   boton.addEventListener('click', () =>
 *     guardarEstudioEnPdf(det.estudios[0], det.alumno, { intentos, fallos, acierto, pistas: det.pistas.length }));
 */
import type { EstudioAlumno } from '../tipos/api';
import { escaparHtml } from './html';

export interface AlumnoDelEstudio {
  nombre: string;
  usuario: string;
}

/** Cifras opcionales para la cabecera de la hoja. */
export interface CifrasAlumno {
  intentos: number;
  fallos: number;
  /** Porcentaje de acierto, de 0 a 100. */
  acierto: number;
  pistas: number;
}

const ID_HOJA = 'estudio-pdf-hoja';
const ID_ESTILO = 'estudio-pdf-estilo';

const ESTILO = `
#${ID_HOJA}{display:none}
@media print{
  @page{size:A4;margin:18mm 16mm}
  body.estudio-pdf > *:not(#${ID_HOJA}){display:none!important}
  body.estudio-pdf{background:#fff!important;color:#111!important;padding:0!important}
  body.estudio-pdf #${ID_HOJA}{display:block;font:11pt/1.55 system-ui,-apple-system,"Segoe UI",Roboto,Arial,sans-serif;color:#111}
  #${ID_HOJA} header{display:flex;justify-content:space-between;font-size:9pt;color:#555;border-bottom:1px solid #ccc;padding-bottom:6px;margin-bottom:18px}
  #${ID_HOJA} header b{font-family:"JetBrains Mono",Consolas,monospace;color:#111}
  #${ID_HOJA} h1{font-size:18pt;margin:0 0 2px}
  #${ID_HOJA} h1 span{font-size:10pt;font-weight:400;color:#666}
  #${ID_HOJA} .cifras{color:#444;font-size:10pt;margin:0 0 16px}
  #${ID_HOJA} h2{font-size:12pt;margin:16px 0 6px;padding-bottom:3px;border-bottom:1px solid #ddd;break-after:avoid}
  #${ID_HOJA} p{margin:0 0 6px}
  #${ID_HOJA} ul{margin:0 0 6px;padding-left:18px}
  #${ID_HOJA} footer{margin-top:24px;padding-top:6px;border-top:1px solid #ccc;font-size:8.5pt;color:#666}
}`;

const dos = (n: number) => String(n).padStart(2, '0');

/** «Estudio_Ana_Lopez_2026-11-29»: nombre del alumno (sin símbolos) y fecha del estudio. */
export function nombreArchivoEstudio(estudio: EstudioAlumno, alumno: AlumnoDelEstudio): string {
  const f = new Date(estudio.creadoEn);
  const fecha = `${f.getFullYear()}-${dos(f.getMonth() + 1)}-${dos(f.getDate())}`;
  const nombre = alumno.nombre.trim().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/\s+/g, '_').replace(/[^\w-]/g, '');
  return `Estudio_${nombre || alumno.usuario}_${fecha}`;
}

/** El HTML de la hoja (también sirve para una vista previa). */
export function htmlEstudio(estudio: EstudioAlumno, alumno: AlumnoDelEstudio, cifras?: CifrasAlumno): string {
  const fecha = new Date(estudio.creadoEn);
  const parrafos = (xs: string[]) => xs.map((x) => `<p>${escaparHtml(x)}</p>`).join('');
  const lista = (xs: string[], vacio: string) =>
    xs.length ? `<ul>${xs.map((x) => `<li>${escaparHtml(x)}</li>`).join('')}</ul>` : `<p>${escaparHtml(vacio)}</p>`;
  const hora = fecha.toLocaleString('es-ES', { day: '2-digit', month: '2-digit', year: '2-digit', hour: '2-digit', minute: '2-digit' });
  return `
    <header>
      <div><b>Cooking Code</b> · Estudio del alumno</div>
      <div>${escaparHtml(fecha.toLocaleDateString('es-ES', { day: 'numeric', month: 'long', year: 'numeric' }))}</div>
    </header>
    <h1>${escaparHtml(alumno.nombre)} <span>@${escaparHtml(alumno.usuario)}</span></h1>
    ${cifras ? `<p class="cifras">${cifras.intentos} intentos · ${cifras.fallos} fallos · ${cifras.acierto}% de acierto · ${cifras.pistas} pistas</p>` : ''}
    <h2>Lo que falla</h2>
    ${parrafos([estudio.resumen, ...estudio.dificultades])}
    <h2>Lo que hace bien</h2>
    ${lista(estudio.fortalezas, 'Todavía no hay nada que destacar.')}
    <h2>Recomendación</h2>
    ${parrafos(estudio.recomendaciones)}
    <footer>Generado ${estudio.origen === 'gemini' ? 'con Gemini a partir de datos agregados' : 'a partir de los datos, sin IA'} · ${escaparHtml(hora)}</footer>`;
}

/**
 * Abre el diálogo de impresión con solo el estudio y el nombre de archivo puesto. Al cerrar el diálogo,
 * la página queda como estaba (título, clases y hoja quitados).
 */
export function guardarEstudioEnPdf(estudio: EstudioAlumno, alumno: AlumnoDelEstudio, cifras?: CifrasAlumno): void {
  if (!document.getElementById(ID_ESTILO)) {
    const st = document.createElement('style');
    st.id = ID_ESTILO;
    st.textContent = ESTILO;
    document.head.appendChild(st);
  }
  let hoja = document.getElementById(ID_HOJA);
  if (!hoja) {
    hoja = document.createElement('article');
    hoja.id = ID_HOJA;
    hoja.setAttribute('aria-hidden', 'true');
    document.body.appendChild(hoja);
  }
  hoja.innerHTML = htmlEstudio(estudio, alumno, cifras);

  const tituloAntes = document.title;
  document.title = nombreArchivoEstudio(estudio, alumno); // nombre del PDF en Chrome y Edge
  document.body.classList.add('estudio-pdf');
  window.addEventListener(
    'afterprint',
    () => {
      document.title = tituloAntes;
      document.body.classList.remove('estudio-pdf');
      hoja?.remove();
    },
    { once: true },
  );
  window.print();
}
