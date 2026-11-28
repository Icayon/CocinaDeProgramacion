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

function banda(n: number): string {
  return n <= 3 ? 'bajo' : n <= 6 ? 'medio' : 'alto';
}

function colorAvatar(nombre: string): string {
  let h = 7;
  for (const c of nombre) h = (h * 31 + c.charCodeAt(0)) % 360;
  return `hsl(${h} 55% 48%)`;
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
    const aciertoGlobal = totalIntentos > 0 ? Math.round(((totalIntentos - totalFallos) / totalIntentos) * 100) : 0;

    $('#general').innerHTML = `
      <section class="tarjeta">
        <h2>Seguimiento general <span class="chip bien">Servidor</span></h2>
        <div class="baldosas">
          <div class="dato"><b>${claseData?.alumnos ?? alumnosData.length}</b><span>Alumnos</span></div>
          <div class="dato"><b>${totalIntentos}</b><span>Intentos</span></div>
          <div class="dato"><b>${totalFallos}</b><span>Fallos</span></div>
          <div class="dato"><b>${aciertoGlobal}%</b><span>Acierto</span></div>
        </div>
      </section>

      <section class="tarjeta">
        <h2>Clases <span class="chip aviso">Datos de ejemplo</span></h2>
        <div class="clases" style="grid-template-columns:1fr;">
          ${CLASES_EJEMPLO.map(
            (c) => `
            <div class="clase" style="cursor:default;">
              <div class="fila"><h3>${escaparHtml(c.nombre)}</h3><span class="nivel ${banda(Math.round(c.nivelMedio))}"><b>${c.nivelMedio.toFixed(1)}</b><small>/10</small></span></div>
              <div class="fila"><small>${c.alumnos} alumnos (ejemplo)</small></div>
            </div>
          `,
          ).join('')}
        </div>
        <p class="pie-nota">La agrupación por clases llegará cuando el servidor añada /api/profesor/clases.</p>
      </section>
    `;
  };

  const pintarVistaPrincipal = async () => {
    $('#vista').innerHTML = `<section class="tarjeta"><p class="pie-nota">Cargando datos de la clase...</p></section>`;
    try {
      await cargarResumenes();
    } catch (e) {
      $('#vista').innerHTML = `<div class="alerta error">${escaparHtml(e instanceof HttpError ? e.message : 'Error al cargar el panel.')}</div>`;
      return;
    }

    const recetasHtml = (claseData?.recetas || [])
      .map((r) => {
        const fallosHtml = r.fallosMasRepetidos.length
          ? `<ul class="lista-simple">${r.fallosMasRepetidos
              .map(
                (f) => `
              <li class="item-caja">
                <div class="item-cab">
                  <strong>${escaparHtml(f.tipo)} ${f.bloque ? `· bloque ${escaparHtml(f.bloque)}` : `· paso ${f.paso + 1}`}</strong>
                  <span class="chip mal">${f.alumnos} alumno(s) · ${f.veces} veces</span>
                </div>
                <span class="pie-nota">${escaparHtml(f.mensaje)}</span>
              </li>`,
              )
              .join('')}</ul>`
          : '<p class="vacio">Sin fallos repetidos en esta misión.</p>';

        return `
          <div class="item-caja">
            <div class="item-cab">
              <strong>${escaparHtml(r.titulo)} <small class="pie-nota">(${escaparHtml(r.recetaId)})</small></strong>
              <span class="chip ${r.alumnosQueLaResuelven > 0 ? 'bien' : 'aviso'}">${r.alumnosQueLaResuelven}/${r.alumnosQueLaIntentan} resuelven</span>
            </div>
            ${fallosHtml}
          </div>
        `;
      })
      .join('');

    const alumnosHtml = alumnosData
      .map((a) => {
        const nv = nivelDe(a);
        const acierto = a.intentos > 0 ? Math.round(((a.intentos - a.fallos) / a.intentos) * 100) : 0;
        return `
          <li>
            <button type="button" class="alumno" data-ir="#/alumno/${escaparHtml(a.id)}">
              <span class="avatar" style="--av:${colorAvatar(a.nombre)}">${escaparHtml((a.nombre[0] || '?').toUpperCase())}</span>
              <span class="nom">
                <b>${escaparHtml(a.nombre)} <small>(@${escaparHtml(a.usuario)})</small></b>
                <small>${a.intentos} intentos · ${a.fallos} fallos · ${a.recetasResueltas} resueltas · acierto ${acierto}%</small>
                ${a.instruccion ? `<small style="color:var(--naranja);">IA: ${escaparHtml(a.instruccion.texto)}</small>` : ''}
              </span>
              <span class="nv">
                <span class="nivel ${banda(nv)}"><b>${nv}</b><small>/10</small></span>
                <div class="barra ${nv <= 3 ? 'rojo' : nv > 6 ? 'mint' : ''}"><i style="--p:${nv * 10}%"></i></div>
              </span>
            </button>
          </li>
        `;
      })
      .join('');

    $('#vista').innerHTML = `
      <div class="tablon">
        <div>
          <h1>Panel de la clase</h1>
          <p>${alumnosData.length} alumnos registrados · resumen en tiempo real (sin IA)</p>
        </div>
        <button type="button" class="boton peq" id="btn-refrescar">Actualizar</button>
      </div>

      <div class="dos">
        <section class="tarjeta">
          <h2>Alumnos <span class="chip bien">Servidor</span></h2>
          <ul class="alumnos">${alumnosHtml || '<li class="vacio">No hay alumnos todavía.</li>'}</ul>
        </section>

        <section class="tarjeta">
          <h2>Dónde tropieza la clase <span class="chip bien">Servidor</span></h2>
          <div class="pila">${recetasHtml || '<p class="vacio">Sin intentos registrados.</p>'}</div>
        </section>
      </div>
    `;

    $('#btn-refrescar').addEventListener('click', () => void pintarVistaPrincipal());
    pintarSidebar();
  };

  const pintarVistaAlumno = async (id: string) => {
    $('#vista').innerHTML = `
      <nav class="migas"><a data-ir="#/">Panel de clase</a> › <b>Cargando...</b></nav>
      <section class="tarjeta"><p class="pie-nota">Cargando detalle del alumno...</p></section>
    `;

    let det: DetalleAlumno;
    try {
      det = await obtenerDetalleAlumno(id);
    } catch (e) {
      $('#vista').innerHTML = `
        <nav class="migas"><a data-ir="#/">Panel de clase</a> › <b>Error</b></nav>
        <div class="alerta error">${escaparHtml(e instanceof HttpError ? e.message : 'No se pudo cargar el alumno.')}</div>
      `;
      return;
    }

    const a = det.alumno;
    const totalIntentos = det.intentos.length;
    const totalFallos = det.fallos.length;
    const acierto = totalIntentos > 0 ? Math.round(((totalIntentos - totalFallos) / totalIntentos) * 100) : 0;
    const ultimoEstudio = det.estudios[0];

    $('#vista').innerHTML = `
      <nav class="migas" aria-label="Ruta"><a data-ir="#/">Panel de clase</a> › <b>${escaparHtml(a.nombre)}</b></nav>

      <div class="tablon">
        <div style="display:flex;align-items:center;gap:14px">
          <span class="avatar grande" style="--av:${colorAvatar(a.nombre)}">${escaparHtml((a.nombre[0] || '?').toUpperCase())}</span>
          <div>
            <h1>${escaparHtml(a.nombre)}</h1>
            <p>@${escaparHtml(a.usuario)}</p>
          </div>
        </div>
      </div>

      <div class="dos">
        <section class="tarjeta">
          <h2>Rendimiento <span class="chip bien">Servidor</span></h2>
          <div class="baldosas">
            <div class="dato"><b>${totalIntentos}</b><span>Intentos</span></div>
            <div class="dato"><b>${totalFallos}</b><span>Fallos</span></div>
            <div class="dato"><b>${acierto}%</b><span>Acierto</span></div>
            <div class="dato"><b>${det.pistas.length}</b><span>Pistas</span></div>
          </div>

          <h3>Instrucción para Gemini (tutor del alumno)</h3>
          <form class="formulario" id="form-instr">
            <div class="campo">
              <textarea id="txt-instr" maxlength="1000" placeholder="Ej.: Le ayudan las cuentas: pregúntale cuántos ml caen cada segundo.">${escaparHtml(det.instruccion?.texto || '')}</textarea>
            </div>
            <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
              <button type="submit" class="boton principal" id="btn-instr">Guardar instrucción</button>
              ${det.instruccion ? `<span class="pie-nota">Última: ${escaparHtml(fmtFecha(det.instruccion.creadoEn))}</span>` : ''}
            </div>
          </form>

          <h3>Estudio con IA <span class="chip gemini">Gemini</span></h3>
          <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
            <button type="button" class="boton degradado" id="btn-estudio">Pedir estudio</button>
            <span class="pie-nota">Puede tardar hasta 25 s; envía solo datos agregados.</span>
          </div>
          <div id="zona-estudio">
            ${
              ultimoEstudio
                ? `
              <div class="estudio-bloque">
                <div class="item-cab">
                  <strong>Resumen</strong>
                  <span class="chip gemini">${escaparHtml(ultimoEstudio.origen)} · ${escaparHtml(fmtFecha(ultimoEstudio.creadoEn))}</span>
                </div>
                <p>${escaparHtml(ultimoEstudio.resumen)}</p>
                <strong>Dificultades</strong>
                <ul>${ultimoEstudio.dificultades.map((d) => `<li>${escaparHtml(d)}</li>`).join('')}</ul>
                <strong>Fortalezas</strong>
                <ul>${ultimoEstudio.fortalezas.map((f) => `<li>${escaparHtml(f)}</li>`).join('')}</ul>
                <strong>Opciones recomendadas para ti</strong>
                <ul>${ultimoEstudio.recomendaciones.map((r) => `<li>${escaparHtml(r)}</li>`).join('')}</ul>
              </div>
            `
                : '<p class="vacio">Aún no se ha generado ningún estudio para este alumno.</p>'
            }
          </div>
        </section>

        <section class="tarjeta">
          <h2>Últimos intentos y fallos <span class="chip bien">Servidor</span></h2>
          <h3>Intentos (${det.intentos.length})</h3>
          <ul class="lista-simple" style="max-height:260px;overflow:auto;">
            ${
              det.intentos.length
                ? det.intentos
                    .map(
                      (it, idx) => `
                  <li class="item-caja">
                    <div class="item-cab">
                      <strong>${escaparHtml(it.recetaId)}</strong>
                      <span class="chip ${it.exito ? 'bien' : 'mal'}">${it.exito ? 'Éxito' : 'Fallo'}</span>
                    </div>
                    <div class="item-cab">
                      <span class="pie-nota">${escaparHtml(fmtFecha(it.creadoEn))}</span>
                      <button type="button" class="boton peq" data-replay="${idx}">▶ Repetir animación 3D</button>
                    </div>
                  </li>
                `,
                    )
                    .join('')
                : '<li class="vacio">Sin intentos todavía.</li>'
            }
          </ul>

          <h3>Pistas recibidas (${det.pistas.length})</h3>
          <ul class="lista-simple" style="max-height:180px;overflow:auto;">
            ${
              det.pistas.length
                ? det.pistas
                    .map(
                      (p) => `
                  <li class="item-caja">
                    <div class="item-cab">
                      <strong>Nivel ${p.nivel} (${escaparHtml(p.recetaId)})</strong>
                      <span class="chip">${escaparHtml(p.origen)}</span>
                    </div>
                    <span>${escaparHtml(p.pista)}</span>
                  </li>
                `,
                    )
                    .join('')
                : '<li class="vacio">Sin pistas todavía.</li>'
            }
          </ul>

          <h3>Niveles adaptados <span class="chip aviso">Datos de ejemplo</span></h3>
          <p class="pie-nota">El creador de niveles adaptados es una maqueta visual hasta que exista el endpoint en el servidor.</p>
          <ul class="comandas">
            <li>
              <div class="cab"><span>Di siempre dónde (ejemplo)</span><span>5/10</span></div>
              <div class="meta"><span>Secuencia</span><span>Ejemplo</span></div>
              <p>Prepara la sartén echando el aceite y las patatas indicando siempre el lugar.</p>
            </li>
          </ul>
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
