import { quienSoy } from '../api/auth';
import { cerrarSesion, HttpError, obtenerToken, registrarManejador401 } from '../api/cliente';
import {
  borrarMision,
  crearMision,
  crearMisionDesdeEstudio,
  guardarInstruccion,
  listarAlumnos,
  listarMisiones,
  obtenerClase,
  obtenerDetalleAlumno,
  pedirEstudioAlumno,
  publicarMision,
  retocarMision,
} from '../api/profesor';
import { listarRecetas, obtenerReceta } from '../api/recetas';
import type { AlumnoResumen, Bloque, ClaseResumen, DetalleAlumno, MisionPersonal, Usuario } from '../tipos/api';
import { guardarEstudioEnPdf } from '../utils/estudioPdf';
import { escaparHtml } from '../utils/html';

/** Un bloque de la solución en palabras: «ir a: despensa», «repetir 3 veces: …». */
function describirBloque(b: Bloque): string {
  const partes: string[] = [];
  if (b.objeto) partes.push(b.objeto);
  if (b.lugar) partes.push(b.lugar);
  if (b.destino) partes.push(b.destino);
  if (b.receta) partes.push(`«${b.receta}»`);
  if (typeof b.segundos === 'number') partes.push(`${b.segundos} s`);
  if (typeof b.veces === 'number') partes.push(`${b.veces} veces`);
  if (b.condicion) partes.push(`${b.negada ? 'no ' : ''}${b.condicion.replace(/_/g, ' ')}`);
  const nombre = b.nombre.replace(/_/g, ' ');
  const cabeza = partes.length ? `${nombre}: ${partes.join(' · ')}` : nombre;
  const cuerpo = b.cuerpo?.length ? `<ol>${b.cuerpo.map((c) => `<li>${describirBloque(c)}</li>`).join('')}</ol>` : '';
  return `${escaparHtml(cabeza)}${cuerpo}`;
}

const ORIGEN_MISION: Record<MisionPersonal['origen'], string> = {
  estudio: 'IA · sobre lo que falla',
  plantilla: 'Plantilla (sin IA)',
  profesor: 'IA · descrita por ti',
};

const $ = <T extends HTMLElement>(s: string) => document.querySelector<T>(s)!;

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
            ${ultimoEstudio ? '<button type="button" class="boton" id="btn-pdf">Guardar en PDF</button>' : ''}
            <span class="nota-pie">Puede tardar hasta 25 s; envía solo datos agregados.</span>
          </div>
          <div id="zona-estudio">
            ${
              ultimoEstudio
                ? `
              <div class="estudio">
                <p class="etiqueta">${escaparHtml(ultimoEstudio.origen)} · ${escaparHtml(fmtFecha(ultimoEstudio.creadoEn))}</p>
                <h3>Lo que falla</h3>
                <p>${escaparHtml(ultimoEstudio.resumen)}</p>
                ${ultimoEstudio.dificultades.length ? `<ul>${ultimoEstudio.dificultades.map((d) => `<li>${escaparHtml(d)}</li>`).join('')}</ul>` : ''}
                <h3>Lo que hace bien</h3>
                <ul>${ultimoEstudio.fortalezas.map((f) => `<li>${escaparHtml(f)}</li>`).join('')}</ul>
                <h3>Recomendación</h3>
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

      <section class="tarjeta" aria-labelledby="t-mis">
        <h2 id="t-mis">Misiones personalizadas <span class="etiqueta">IA</span></h2>
        <p class="nota-pie">Solo para ${escaparHtml(a.nombre)}. Salen como borrador: el alumno las ve en «Misiones para ti» cuando las publicas.</p>
        <div class="fila-botones">
          <button type="button" class="boton" id="btn-mis-estudio" data-mis-ia>Crear ejercicio sobre lo que falla</button>
        </div>
        <form class="formulario" id="form-mis">
          <div class="campo">
            <label for="sel-base">Basada en el nivel (opcional)</label>
            <select id="sel-base"><option value="">Ninguno: misión nueva</option></select>
          </div>
          <div class="campo">
            <label for="txt-mis" id="lbl-mis">Crear misión hablando con la IA</label>
            <textarea id="txt-mis" minlength="10" maxlength="2000" placeholder="Qué verá el alumno, las indicaciones y qué tiene que hacer. Ej.: Que corte la patata: primero dejarla en la tabla y luego coger el cuchillo. Sin decirle los pasos."></textarea>
          </div>
          <div class="fila-botones">
            <button type="submit" class="boton principal" id="btn-mis-crear" data-mis-ia>Crear misión</button>
          </div>
        </form>
        <p class="ia-trabajando" id="mis-estado" role="status" hidden></p>
        <div id="mis-lista"><p class="vacio">Cargando misiones...</p></div>
      </section>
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

    // ---- Estudio en PDF ----
    if (ultimoEstudio) {
      $('#btn-pdf').addEventListener('click', () =>
        guardarEstudioEnPdf(ultimoEstudio, a, { intentos: totalIntentos, fallos: totalFallos, acierto, pistas: det.pistas.length }),
      );
    }

    // ---- Misiones personalizadas (solo para este alumno, con la IA) ----
    let misiones: MisionPersonal[] = [];
    let iaOcupada = false;
    const estadoIa = $('#mis-estado');
    const lista = $('#mis-lista');

    const pintarMisiones = () => {
      if (!misiones.length) {
        lista.innerHTML = '<p class="vacio">Todavía no hay misiones para este alumno.</p>';
        return;
      }
      lista.innerHTML = `<ul class="creados">${misiones
        .map((m) => {
          const borrador = m.estado === 'borrador';
          const pasos = m.receta.subobjetivos || [];
          return `
          <li data-mision="${escaparHtml(m.id)}">
            <div class="cab">
              <span>${escaparHtml(m.titulo)}</span>
              <span class="${borrador ? 'suave' : 'txt-ok'}">${borrador ? 'Borrador' : `Publicada · ${escaparHtml(fmtFecha(m.publicadaEn))}`}</span>
            </div>
            <div class="meta">${escaparHtml(ORIGEN_MISION[m.origen])} · ${escaparHtml(m.receta.concepto || '')} · ${escaparHtml(fmtFecha(m.creadaEn))}</div>
            ${m.receta.chef?.explicacion ? `<p>${escaparHtml(m.receta.chef.explicacion)}</p>` : ''}
            ${
              pasos.length
                ? `<h4>Pasos de la comanda</h4><ol class="pasos-mision">${pasos
                    .map((p) => `<li>${escaparHtml(p.texto)}${p.oculto ? ' <span class="etiqueta">oculto</span>' : ''}${p.ayuda ? `<small>«${escaparHtml(p.ayuda)}»</small>` : ''}</li>`)
                    .join('')}</ol>`
                : ''
            }
            <details class="solucion">
              <summary>Ver la solución (${m.solucion.instrucciones.length} bloques)</summary>
              <ol>${m.solucion.instrucciones.map((b) => `<li>${describirBloque(b)}</li>`).join('')}</ol>
            </details>
            <div class="fila-botones">
              ${borrador ? '<button type="button" class="boton peq" data-accion="cambios" data-mis-ia>Pedir cambios</button>' : ''}
              <a class="boton peq" href="index.html?receta=${encodeURIComponent(m.id)}">Probar</a>
              ${borrador ? '<button type="button" class="boton peq principal" data-accion="publicar" data-mis-ia>Publicar</button>' : ''}
              <button type="button" class="boton peq peligro" data-accion="descartar" data-mis-ia>Descartar</button>
            </div>
            <form class="formulario retoque" hidden>
              <div class="campo">
                <label>¿Qué quieres cambiar?</label>
                <textarea minlength="3" maxlength="1000" placeholder="Ej.: Que no salga el paso de coger el cuchillo en la comanda"></textarea>
              </div>
              <div class="fila-botones">
                <button type="submit" class="boton peq principal" data-mis-ia>Enviar a la IA</button>
                <button type="button" class="boton peq" data-accion="cancelar">Cancelar</button>
              </div>
            </form>
          </li>`;
        })
        .join('')}</ul>`;
    };

    const cargarMisiones = async () => {
      try {
        misiones = await listarMisiones(a.id);
        pintarMisiones();
      } catch (err) {
        lista.innerHTML = `<p class="error-carga">${escaparHtml(err instanceof HttpError ? err.message : 'No se pudieron cargar las misiones.')}</p>`;
      }
    };

    // Mientras la IA trabaja (tarda unos segundos) se avisa y se bloquean los botones que la llaman.
    const conIa = async (mensaje: string, tarea: () => Promise<void>) => {
      if (iaOcupada) return;
      iaOcupada = true;
      estadoIa.textContent = mensaje;
      estadoIa.hidden = false;
      document.querySelectorAll<HTMLButtonElement>('[data-mis-ia]').forEach((b) => (b.disabled = true));
      try {
        await tarea();
      } catch (err) {
        toast(err instanceof HttpError ? err.message : 'No se pudo completar la acción.');
      } finally {
        iaOcupada = false;
        estadoIa.hidden = true;
        document.querySelectorAll<HTMLButtonElement>('[data-mis-ia]').forEach((b) => (b.disabled = false));
      }
    };

    $('#btn-mis-estudio').addEventListener('click', () =>
      void conIa('La IA está creando la misión…', async () => {
        const m = await crearMisionDesdeEstudio(a.id);
        misiones = [m, ...misiones];
        pintarMisiones();
        toast(m.origen === 'plantilla' ? 'La IA no respondió: misión creada con una plantilla.' : 'Misión creada en borrador.');
      }),
    );

    // Replicar un nivel: el profesor elige uno del catálogo y dice qué tiene que hacer distinto este alumno.
    // La web junta el nivel (objetivo, acciones y pasos) con lo que escribe el profesor en la descripción para Gemini.
    const selBase = $<HTMLSelectElement>('#sel-base');
    const PH_NUEVA = $<HTMLTextAreaElement>('#txt-mis').placeholder;
    void listarRecetas()
      .then((rs) => {
        for (const r of rs.filter((x) => !x.personal)) {
          const o = document.createElement('option');
          o.value = r.id;
          o.textContent = r.titulo;
          selBase.appendChild(o);
        }
      })
      .catch(() => {
        // sin catálogo, solo se pueden crear misiones nuevas
      });
    selBase.addEventListener('change', () => {
      const base = selBase.value;
      $('#lbl-mis').textContent = base ? '¿Qué tiene que hacer distinto?' : 'Crear misión hablando con la IA';
      $<HTMLTextAreaElement>('#txt-mis').placeholder = base
        ? 'Ej.: Lo mismo pero sin decirle los pasos en la comanda, y que al final deje el cuchillo en la encimera.'
        : PH_NUEVA;
    });

    const descripcionReplica = async (baseId: string, cambios: string): Promise<string> => {
      const { receta } = await obtenerReceta(baseId);
      const r = receta as typeof receta & { subobjetivos?: { texto: string }[] };
      const pasos = (r.subobjetivos || []).map((p, i) => `${i + 1}. ${p.texto}`).join('; ');
      const pie = ` Lo que el profesor quiere que haga distinto este alumno: ${cambios}`;
      const base =
        `Replica el nivel «${r.titulo}»${r.concepto ? ` (${r.concepto})` : ''}. ` +
        `Objetivo: ${JSON.stringify(r.objetivo || {})}. ` +
        `Acciones disponibles: ${(r.instruccionesDisponibles || []).join(', ')}. ` +
        (pasos ? `Pasos de la comanda: ${pasos}.` : '');
      return base.slice(0, Math.max(0, 2000 - pie.length)) + pie; // el servidor admite como mucho 2000 caracteres
    };

    $('#form-mis').addEventListener('submit', (e) => {
      e.preventDefault();
      const txt = $<HTMLTextAreaElement>('#txt-mis');
      const texto = txt.value.trim();
      const baseId = selBase.value;
      if (baseId ? texto.length < 3 : texto.length < 10) {
        toast(baseId ? 'Escribe qué tiene que hacer distinto.' : 'Describe la misión con al menos 10 caracteres.');
        return;
      }
      void conIa('La IA está creando la misión…', async () => {
        const descripcion = baseId ? await descripcionReplica(baseId, texto) : texto;
        const m = await crearMision(a.id, descripcion);
        misiones = [m, ...misiones];
        txt.value = '';
        pintarMisiones();
        toast('Misión creada en borrador.');
      });
    });

    lista.addEventListener('click', (e) => {
      const btn = (e.target as HTMLElement).closest<HTMLButtonElement>('button[data-accion]');
      const li = btn?.closest<HTMLElement>('[data-mision]');
      if (!btn || !li) return;
      const misionId = li.dataset.mision!;
      const form = li.querySelector<HTMLFormElement>('.retoque')!;
      switch (btn.dataset.accion) {
        case 'cambios':
          form.hidden = false;
          form.querySelector('textarea')!.focus();
          break;
        case 'cancelar':
          form.hidden = true;
          break;
        case 'publicar':
          void conIa('Publicando la misión…', async () => {
            const m = await publicarMision(misionId);
            misiones = misiones.map((x) => (x.id === m.id ? m : x));
            pintarMisiones();
            toast(`Publicada: ${a.nombre} ya la ve en «Misiones para ti».`);
          });
          break;
        case 'descartar':
          if (!window.confirm('¿Descartar esta misión? Si estaba publicada, el alumno dejará de verla.')) return;
          void conIa('Descartando la misión…', async () => {
            await borrarMision(misionId);
            misiones = misiones.filter((x) => x.id !== misionId);
            pintarMisiones();
            toast('Misión descartada.');
          });
          break;
      }
    });

    lista.addEventListener('submit', (e) => {
      const form = (e.target as HTMLElement).closest<HTMLFormElement>('.retoque');
      const li = form?.closest<HTMLElement>('[data-mision]');
      if (!form || !li) return;
      e.preventDefault();
      const peticionCambio = form.querySelector('textarea')!.value.trim();
      if (peticionCambio.length < 3) {
        toast('Escribe qué quieres cambiar.');
        return;
      }
      void conIa('La IA está cambiando la misión…', async () => {
        const m = await retocarMision(li.dataset.mision!, peticionCambio);
        misiones = misiones.map((x) => (x.id === m.id ? m : x));
        pintarMisiones();
        toast('Misión actualizada.');
      });
    });

    void cargarMisiones();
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
