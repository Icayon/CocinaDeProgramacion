import { quienSoy } from '../api/auth';
import { cerrarSesion, HttpError, obtenerToken, registrarManejador401 } from '../api/cliente';
import {
  guardarInstruccion,
  listarAlumnos,
  obtenerClase,
  obtenerDetalleAlumno,
  pedirEstudioAlumno,
} from '../api/profesor';
import type { AlumnoResumen, ClaseResumen, DetalleAlumno, Usuario } from '../tipos/api';
import { escaparHtml } from '../utils/html';

const $ = <T extends HTMLElement>(s: string) => document.querySelector<T>(s)!;

const CLASES_EJEMPLO = [
  { id: '1eso-b', nombre: '1.º ESO B', alumnos: 6, nivelMedio: 6.4 },
  { id: '2eso-a', nombre: '2.º ESO A', alumnos: 7, nivelMedio: 5.9 },
  { id: '3eso-c', nombre: '3.º ESO C', alumnos: 5, nivelMedio: 7.1 },
];

function nivelDe(a: AlumnoResumen): number {
  const acierto = a.intentos > 0 ? (a.intentos - a.fallos) / a.intentos : 0;
  return Math.max(1, Math.min(10, Math.round(1 + Math.min(6, a.recetasResueltas) + acierto * 3)));
}

function aciertoDe(intentos: number, fallos: number): number {
  return intentos > 0 ? Math.round(((intentos - fallos) / intentos) * 100) : 0;
}

/** Nivel 1–10 con una barra fina, como en el prototipo. */
function nivelHtml(n: number): string {
  return `<span class="nivel"><b>${n}</b>/10</span><span class="mini" aria-hidden="true"><i style="--p:${n * 10}%"></i></span>`;
}

function fmtFecha(iso?: string): string {
  if (!iso) return 'Sin actividad';
  try {
    return new Date(iso).toLocaleString('es-ES', { dateStyle: 'short', timeStyle: 'short' });
  } catch {
    return iso;
  }
}

async function iniciar(): Promise<void> {
  registrarManejador401(() => {
    window.location.href = 'login.html';
  });

  if (!obtenerToken()) {
    window.location.href = 'login.html';
    return;
  }

  let usuario: Usuario;
  try {
    usuario = await quienSoy();
  } catch {
    cerrarSesion();
    window.location.href = 'login.html';
    return;
  }

  if (usuario.rol !== 'profesor') {
    window.location.href = 'alumno.html';
    return;
  }

  $('#avatar').innerHTML = escaparHtml((usuario.nombre || usuario.usuario || 'P').trim()[0].toUpperCase());
  $('#nombre-profe').textContent = usuario.nombre || usuario.usuario;

  let tema: 'oscuro' | 'claro' = 'oscuro';
  const aplicarTema = () => {
    document.documentElement.dataset.tema = tema;
    $('#tema').textContent = tema === 'claro' ? 'Tema: claro' : 'Tema: oscuro';
  };
  $('#tema').addEventListener('click', () => {
    tema = tema === 'claro' ? 'oscuro' : 'claro';
    aplicarTema();
  });
  aplicarTema();

  $('#salir').addEventListener('click', () => {
    cerrarSesion();
    window.location.href = 'login.html';
  });

  let toastTimer = 0;
  const toast = (msg: string) => {
    const el = $('#toast');
    el.textContent = msg;
    el.hidden = false;
    window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(() => {
      el.hidden = true;
    }, 2800);
  };

  let claseData: ClaseResumen | null = null;
  let alumnosData: AlumnoResumen[] = [];

  const cargarResumenes = async () => {
    [claseData, alumnosData] = await Promise.all([obtenerClase(), listarAlumnos()]);
  };

  const pintarSidebar = () => {
    const totalIntentos = alumnosData.reduce((s, a) => s + a.intentos, 0);
    const totalFallos = alumnosData.reduce((s, a) => s + a.fallos, 0);
    const aciertoGlobal = aciertoDe(totalIntentos, totalFallos);

    $('#general').innerHTML = `
      <section class="tarjeta" aria-labelledby="t-gen">
        <h2 id="t-gen">Seguimiento general</h2>
        <dl class="lista-dl">
          <dt>Alumnos</dt><dd>${claseData?.alumnos ?? alumnosData.length}</dd>
          <dt>Intentos</dt><dd>${totalIntentos}</dd>
          <dt>Fallos</dt><dd>${totalFallos}</dd>
          <dt>Acierto</dt><dd>${aciertoGlobal}%</dd>
        </dl>
      </section>

      <section class="tarjeta" aria-labelledby="t-clases">
        <h2 id="t-clases">Clases <span class="etiqueta">Datos de ejemplo</span></h2>
        <ul class="filas">
          ${CLASES_EJEMPLO.map(
            (c) => `<li><span>${escaparHtml(c.nombre)}<small>${c.alumnos} alumnos</small></span><span class="nivel"><b>${c.nivelMedio.toFixed(1)}</b>/10</span></li>`,
          ).join('')}
        </ul>
        <p class="nota-pie">La agrupación por clases llegará cuando el servidor añada /api/profesor/clases.</p>
      </section>
    `;
  };

  const pintarVistaPrincipal = async () => {
    $('#vista').innerHTML = `<section class="tarjeta"><p class="vacio">Cargando datos de la clase...</p></section>`;
    try {
      await cargarResumenes();
    } catch (e) {
      $('#vista').innerHTML = `<section class="tarjeta"><p class="error-carga">${escaparHtml(e instanceof HttpError ? e.message : 'Error al cargar el panel.')}</p></section>`;
      return;
    }

    const recetasHtml = (claseData?.recetas || [])
      .map((r) => {
        const fallosHtml = r.fallosMasRepetidos.length
          ? `<ul class="filas">${r.fallosMasRepetidos
              .map(
                (f) => `
              <li>
                <span>${escaparHtml(f.tipo)} ${f.bloque ? `· bloque ${escaparHtml(f.bloque)}` : typeof f.paso === 'number' ? `· paso ${f.paso + 1}` : ''}<small>${escaparHtml(f.mensaje)}</small></span>
                <span class="der suave">${f.alumnos} alumno(s) · ${f.veces} veces</span>
              </li>`,
              )
              .join('')}</ul>`
          : '<p class="vacio">Sin fallos repetidos en esta misión.</p>';

        return `
          <div class="mision">
            <div class="cab">
              <h3>${escaparHtml(r.titulo)} <span class="etiqueta">${escaparHtml(r.recetaId)}</span></h3>
              <span class="${r.alumnosQueLaResuelven > 0 ? 'txt-ok' : 'suave'}">${r.alumnosQueLaResuelven}/${r.alumnosQueLaIntentan} resuelven</span>
            </div>
            ${fallosHtml}
          </div>
        `;
      })
      .join('');

    const filasAlumnos = alumnosData
      .map((a) => {
        const nv = nivelDe(a);
        return `
          <tr>
            <td>
              <button type="button" class="enlace" data-ir="#/alumno/${escaparHtml(a.id)}">${escaparHtml(a.nombre)}</button>
              <small class="suave" style="display:block">@${escaparHtml(a.usuario)}</small>
              ${a.instruccion ? `<small class="suave" style="display:block">Instrucción IA: ${escaparHtml(a.instruccion.texto)}</small>` : ''}
            </td>
            <td style="white-space:nowrap">${nivelHtml(nv)}</td>
            <td class="num">${a.intentos}</td>
            <td class="num">${a.fallos}</td>
            <td class="num">${a.recetasResueltas}</td>
            <td class="num">${aciertoDe(a.intentos, a.fallos)}%</td>
            <td class="num suave">${escaparHtml(fmtFecha(a.ultimoIntento))}</td>
          </tr>
        `;
      })
      .join('');

    $('#vista').innerHTML = `
      <div class="titulo">
        <h1>Panel de la clase</h1>
        <span class="der"><span class="suave">${alumnosData.length} alumnos · resumen en tiempo real (sin IA)</span>
        <button type="button" class="boton peq" id="btn-refrescar">Actualizar</button></span>
      </div>

      <section class="tarjeta" aria-labelledby="t-al">
        <h2 id="t-al">Alumnos</h2>
        ${
          filasAlumnos
            ? `<div class="tabla-caja"><table>
          <thead><tr><th>Nombre</th><th>Nivel</th><th class="num">Intentos</th><th class="num">Fallos</th><th class="num">Resueltas</th><th class="num">Acierto</th><th class="num">Última vez</th></tr></thead>
          <tbody>${filasAlumnos}</tbody>
        </table></div>`
            : '<p class="vacio">No hay alumnos todavía.</p>'
        }
        <p class="nota-pie">Nivel de 1 a 10: misiones resueltas y acierto.</p>
      </section>

      <section class="tarjeta" aria-labelledby="t-trop">
        <h2 id="t-trop">Dónde tropieza la clase</h2>
        ${recetasHtml || '<p class="vacio">Sin intentos registrados.</p>'}
      </section>
    `;

    $('#btn-refrescar').addEventListener('click', () => void pintarVistaPrincipal());
    pintarSidebar();
  };

  const pintarVistaAlumno = async (id: string) => {
    $('#vista').innerHTML = `
      <nav class="migas" aria-label="Ruta"><a data-ir="#/">Panel de clase</a> / Cargando...</nav>
      <section class="tarjeta"><p class="vacio">Cargando detalle del alumno...</p></section>
    `;

    let det: DetalleAlumno;
    try {
      det = await obtenerDetalleAlumno(id);
    } catch (e) {
      $('#vista').innerHTML = `
        <nav class="migas" aria-label="Ruta"><a data-ir="#/">Panel de clase</a> / Error</nav>
        <section class="tarjeta"><p class="error-carga">${escaparHtml(e instanceof HttpError ? e.message : 'No se pudo cargar el alumno.')}</p></section>
      `;
      return;
    }

    const a = det.alumno;
    const totalIntentos = det.intentos.length;
    const totalFallos = det.fallos.length;
    const acierto = aciertoDe(totalIntentos, totalFallos);
    const ultimoEstudio = det.estudios[0];

    $('#vista').innerHTML = `
      <nav class="migas" aria-label="Ruta"><a data-ir="#/">Panel de clase</a> / ${escaparHtml(a.nombre)}</nav>
      <div class="titulo"><h1>${escaparHtml(a.nombre)}</h1><span class="suave">@${escaparHtml(a.usuario)}</span></div>

      <div class="dos">
        <section class="tarjeta" aria-labelledby="t-rend">
          <h2 id="t-rend">Rendimiento</h2>
          <dl class="lista-dl">
            <dt>Intentos</dt><dd>${totalIntentos}</dd>
            <dt>Fallos</dt><dd>${totalFallos}</dd>
            <dt>Acierto</dt><dd>${acierto}%</dd>
            <dt>Pistas</dt><dd>${det.pistas.length}</dd>
          </dl>

          <h3>Instrucción para Gemini (tutor del alumno)</h3>
          <form class="formulario" id="form-instr">
            <div class="campo">
              <textarea id="txt-instr" maxlength="1000" aria-label="Instrucción para Gemini" placeholder="Ej.: Le ayudan las cuentas: pregúntale cuántos ml caen cada segundo.">${escaparHtml(det.instruccion?.texto || '')}</textarea>
            </div>
            <div class="fila-botones">
              <button type="submit" class="boton principal" id="btn-instr">Guardar instrucción</button>
              ${det.instruccion ? `<span class="nota-pie">Última: ${escaparHtml(fmtFecha(det.instruccion.creadoEn))}</span>` : ''}
            </div>
          </form>

          <h3>Estudio con IA <span class="etiqueta">Gemini</span></h3>
          <div class="fila-botones">
            <button type="button" class="boton" id="btn-estudio">Pedir estudio</button>
            <span class="nota-pie">Puede tardar hasta 25 s; envía solo datos agregados.</span>
          </div>
          <div id="zona-estudio">
            ${
              ultimoEstudio
                ? `
              <div class="estudio">
                <p class="etiqueta">${escaparHtml(ultimoEstudio.origen)} · ${escaparHtml(fmtFecha(ultimoEstudio.creadoEn))}</p>
                <h3>Resumen</h3>
                <p>${escaparHtml(ultimoEstudio.resumen)}</p>
                <h3>Dificultades</h3>
                <ul>${ultimoEstudio.dificultades.map((d) => `<li>${escaparHtml(d)}</li>`).join('')}</ul>
                <h3>Fortalezas</h3>
                <ul>${ultimoEstudio.fortalezas.map((f) => `<li>${escaparHtml(f)}</li>`).join('')}</ul>
                <h3>Opciones recomendadas para ti</h3>
                <ul>${ultimoEstudio.recomendaciones.map((r) => `<li>${escaparHtml(r)}</li>`).join('')}</ul>
              </div>
            `
                : '<p class="vacio">Aún no se ha generado ningún estudio para este alumno.</p>'
            }
          </div>
        </section>

        <section class="tarjeta" aria-labelledby="t-int">
          <h2 id="t-int">Últimos intentos y fallos</h2>
          <h3>Intentos (${det.intentos.length})</h3>
          ${
            det.intentos.length
              ? `<div class="tabla-caja desplazable"><table>
            <thead><tr><th>Misión</th><th>Resultado</th><th></th></tr></thead>
            <tbody>${det.intentos
              .map(
                (it, idx) => `
              <tr>
                <td>${escaparHtml(it.recetaId)}<small class="suave" style="display:block">${escaparHtml(fmtFecha(it.creadoEn))}</small></td>
                <td class="${it.exito ? 'txt-ok' : 'txt-mal'}">${it.exito ? 'Éxito' : 'Fallo'}</td>
                <td class="num"><button type="button" class="boton peq" data-replay="${idx}">Repetir en 3D</button></td>
              </tr>`,
              )
              .join('')}</tbody>
          </table></div>`
              : '<p class="vacio">Sin intentos todavía.</p>'
          }

          <h3>Pistas recibidas (${det.pistas.length})</h3>
          ${
            det.pistas.length
              ? `<ul class="filas desplazable">${det.pistas
                  .map(
                    (p) => `
              <li><span>Nivel ${p.nivel} · ${escaparHtml(p.recetaId)}<small>${escaparHtml(p.pista)}</small></span><span class="der etiqueta">${escaparHtml(p.origen)}</span></li>`,
                  )
                  .join('')}</ul>`
              : '<p class="vacio">Sin pistas todavía.</p>'
          }

          <h3>Niveles adaptados <span class="etiqueta">Datos de ejemplo</span></h3>
          <ul class="creados">
            <li>
              <div class="cab"><span>Di siempre dónde</span><span>5/10</span></div>
              <div class="meta">Secuencia</div>
              <p>Prepara la sartén echando el aceite y las patatas indicando siempre el lugar.</p>
            </li>
          </ul>
          <p class="nota-pie">El creador de niveles adaptados es una maqueta hasta que exista el endpoint en el servidor.</p>
        </section>
      </div>
    `;

    $('#form-instr').addEventListener('submit', async (e) => {
      e.preventDefault();
      const texto = $<HTMLTextAreaElement>('#txt-instr').value.trim();
      if (!texto) {
        toast('Escribe una instrucción antes de guardar.');
        return;
      }
      const btn = $<HTMLButtonElement>('#btn-instr');
      btn.disabled = true;
      try {
        await guardarInstruccion(a.id, texto);
        toast('Instrucción guardada para Gemini.');
        void pintarVistaAlumno(id);
      } catch (err) {
        toast(err instanceof HttpError ? err.message : 'No se pudo guardar la instrucción.');
      } finally {
        btn.disabled = false;
      }
    });

    $('#btn-estudio').addEventListener('click', async () => {
      const btn = $<HTMLButtonElement>('#btn-estudio');
      btn.disabled = true;
      btn.textContent = 'Analizando con Gemini...';
      try {
        await pedirEstudioAlumno(a.id);
        toast('Estudio generado.');
        void pintarVistaAlumno(id);
      } catch (err) {
        toast(err instanceof HttpError ? err.message : 'No se pudo generar el estudio.');
        btn.disabled = false;
        btn.textContent = 'Pedir estudio';
      }
    });

    document.querySelectorAll<HTMLButtonElement>('[data-replay]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const idx = Number(btn.dataset.replay);
        const it = det.intentos[idx];
        if (!it) return;
        sessionStorage.setItem(
          'cocina.replay',
          JSON.stringify({ recetaId: it.recetaId, programa: it.programa, traza: it.traza, alumno: a.nombre }),
        );
        window.location.href = `index.html?receta=${encodeURIComponent(it.recetaId)}&replay=1`;
      });
    });

    pintarSidebar();
  };

  const enrutar = () => {
    const [tipo, id] = window.location.hash.replace(/^#\/?/, '').split('/');
    if (tipo === 'alumno' && id) {
      void pintarVistaAlumno(id);
    } else {
      void pintarVistaPrincipal();
    }
  };

  document.addEventListener('click', (e) => {
    const target = (e.target as HTMLElement).closest<HTMLElement>('[data-ir]');
    if (target?.dataset.ir) {
      window.location.hash = target.dataset.ir;
    }
  });
  window.addEventListener('hashchange', enrutar);
  enrutar();
}

void iniciar();
