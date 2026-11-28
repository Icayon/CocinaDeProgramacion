import { HttpError } from '../api/cliente';
import { listarRecetas, obtenerReceta } from '../api/recetas';
import { clonarPrograma, contarBloques, crearEditorBloques } from '../editor/bloques';
import type { RecetaDetalle, RecetaResumen, Usuario } from '../tipos/api';

function inicialDe(nombre: string): string {
  return (nombre.trim()[0] || '?').toUpperCase();
}

export function mostrarZonaAlumno(
  contenedor: HTMLElement,
  usuario: Usuario,
  alCerrarSesion: () => void,
): void {
  let recetas: RecetaResumen[] = [];
  let detalleActual: RecetaDetalle | null = null;

  const pintarCabecera = (extraHtml = ''): string => `
    <header class="cabecera">
      <div class="marca">
        <b>Cooking Code</b>
        <span>Zona de alumnos</span>
      </div>
      <div class="acciones">
        ${extraHtml}
        <div class="cuenta">
          <span class="avatar">${inicialDe(usuario.nombre)}</span>
          <span>${escaparHtml(usuario.nombre)}</span>
        </div>
        <button type="button" class="boton peq" id="btn-salir">Cerrar sesión</button>
      </div>
    </header>
  `;

  const conectarSalir = () => {
    contenedor.querySelector('#btn-salir')?.addEventListener('click', alCerrarSesion);
  };

  const pintarListaMisiones = async () => {
    detalleActual = null;
    contenedor.innerHTML = `
      <div class="contenedor">
        ${pintarCabecera()}
        <section class="tarjeta">
          <h2>Misiones disponibles</h2>
          <p class="nota-pie">Cargando misiones desde el servidor...</p>
        </section>
      </div>
    `;
    conectarSalir();

    try {
      recetas = await listarRecetas();
    } catch (e) {
      const msg = e instanceof HttpError ? e.message : 'Error al cargar las misiones.';
      contenedor.innerHTML = `
        <div class="contenedor">
          ${pintarCabecera()}
          <div class="alerta error">${escaparHtml(msg)}</div>
        </div>
      `;
      conectarSalir();
      return;
    }

    const tortilla = recetas.filter((r) => r.mundo === 'tortilla');
    const vaso = recetas.filter((r) => r.mundo === 'vaso');

    const renderGrupo = (titulo: string, lista: RecetaResumen[]) => {
      if (lista.length === 0) return '';
      return `
        <h3 class="seccion-titulo">${escaparHtml(titulo)}</h3>
        <div class="misiones-grid">
          ${lista
            .map(
              (r) => `
            <article class="tarjeta mision-card">
              <div style="display:flex;flex-direction:column;gap:8px;">
                <div class="chips-fila">
                  <span class="chip acento">${escaparHtml(r.mundo)}</span>
                  ${r.conceptos.map((c) => `<span class="chip">${escaparHtml(c)}</span>`).join('')}
                </div>
                <h2>${escaparHtml(r.titulo)}</h2>
                <p class="nota-pie">${escaparHtml(r.id)}</p>
              </div>
              <button type="button" class="boton principal" data-abrir-receta="${escaparHtml(r.id)}">
                Abrir misión
              </button>
            </article>
          `,
            )
            .join('')}
        </div>
      `;
    };

    contenedor.innerHTML = `
      <div class="contenedor">
        ${pintarCabecera()}
        <section class="tarjeta">
          <h2>Hola, ${escaparHtml(usuario.nombre)}</h2>
          <p class="nota-pie">
            Cada misión empieza con un programa que tiene un error. Ábrela y corrige los bloques sin escribir código desde cero.
          </p>
        </section>
        ${renderGrupo('Cocina de la tortilla (5 misiones)', tortilla)}
        ${renderGrupo('Laboratorio del vaso (2 misiones)', vaso)}
      </div>
    `;
    conectarSalir();

    contenedor.querySelectorAll<HTMLButtonElement>('[data-abrir-receta]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const id = btn.dataset.abrirReceta;
        if (id) void abrirMision(id);
      });
    });
  };

  const abrirMision = async (id: string) => {
    contenedor.innerHTML = `
      <div class="contenedor">
        ${pintarCabecera('<button type="button" class="boton peq" id="btn-volver">← Misiones</button>')}
        <section class="tarjeta"><p class="nota-pie">Cargando misión ${escaparHtml(id)}...</p></section>
      </div>
    `;
    conectarSalir();
    contenedor.querySelector('#btn-volver')?.addEventListener('click', () => {
      void pintarListaMisiones();
    });

    try {
      detalleActual = await obtenerReceta(id);
    } catch (e) {
      const msg = e instanceof HttpError ? e.message : 'No se pudo cargar la misión.';
      contenedor.innerHTML = `
        <div class="contenedor">
          ${pintarCabecera('<button type="button" class="boton peq" id="btn-volver">← Misiones</button>')}
          <div class="alerta error">${escaparHtml(msg)}</div>
        </div>
      `;
      conectarSalir();
      contenedor.querySelector('#btn-volver')?.addEventListener('click', () => {
        void pintarListaMisiones();
      });
      return;
    }

    const { receta, programaInicial } = detalleActual;
    const mundo = receta.mundo ?? 'vaso';
    const totalInicial = contarBloques(programaInicial.instrucciones);

    contenedor.innerHTML = `
      <div class="contenedor">
        ${pintarCabecera('<button type="button" class="boton peq" id="btn-volver">← Misiones</button>')}

        <div class="juego-layout">
          <section class="tarjeta">
            <div class="chips-fila">
              <span class="chip acento">${escaparHtml(mundo)}</span>
              ${receta.nivel ? `<span class="chip">Nivel ${receta.nivel}</span>` : ''}
              ${receta.concepto ? `<span class="chip">${escaparHtml(receta.concepto)}</span>` : ''}
              ${(receta.conceptos ?? []).map((c) => `<span class="chip">${escaparHtml(c)}</span>`).join('')}
            </div>
            <h2>${escaparHtml(receta.titulo)}</h2>

            ${
              receta.chef?.explicacion || receta.chef?.analogia
                ? `
              <div class="chef-caja">
                <strong>Little JetMouse</strong>
                ${receta.chef.explicacion ? `<p>${escaparHtml(receta.chef.explicacion)}</p>` : ''}
                ${receta.chef.analogia ? `<p class="nota-pie">${escaparHtml(receta.chef.analogia)}</p>` : ''}
              </div>
            `
                : ''
            }

            <div class="editor-barra">
              <strong>Programa (arrastra para reordenar)</strong>
              <div style="display:flex;align-items:center;gap:8px;">
                <span class="chip" id="contador-bloques">${totalInicial} / 200 bloques</span>
                <button type="button" class="boton peq" id="btn-restaurar">Restaurar inicial</button>
              </div>
            </div>

            <div id="editor-bloques"></div>
          </section>

          <aside class="tarjeta">
            <h2>Escena 3D y ejecución</h2>
            <div class="escena-placeholder">
              <span class="chip aviso">PR B</span>
              <p>Aquí irá la escena 3D de Three.js, la ejecución con <code>ejecutarJson</code>, el envío de intentos y las pistas de Gemini.</p>
            </div>
            <details>
              <summary class="nota-pie" style="cursor:pointer;">Ver JSON del programa actual</summary>
              <pre class="json-preview" id="json-programa"></pre>
            </details>
          </aside>
        </div>
      </div>
    `;

    conectarSalir();
    contenedor.querySelector('#btn-volver')?.addEventListener('click', () => {
      void pintarListaMisiones();
    });

    const editorEl = contenedor.querySelector<HTMLElement>('#editor-bloques')!;
    const contadorEl = contenedor.querySelector<HTMLElement>('#contador-bloques')!;
    const jsonEl = contenedor.querySelector<HTMLElement>('#json-programa')!;

    const actualizarResumen = (prog = programaInicial, total = totalInicial) => {
      contadorEl.textContent = `${total} / 200 bloques`;
      contadorEl.className = total > 200 ? 'chip mal' : 'chip';
      jsonEl.textContent = JSON.stringify(prog, null, 2);
    };

    const editor = crearEditorBloques(
      editorEl,
      mundo,
      receta.instruccionesDisponibles,
      programaInicial,
      (prog, total) => actualizarResumen(prog, total),
    );
    actualizarResumen(programaInicial, totalInicial);

    contenedor.querySelector('#btn-restaurar')?.addEventListener('click', () => {
      editor.establecerPrograma(clonarPrograma(programaInicial));
    });
  };

  void pintarListaMisiones();
}

function escaparHtml(texto: string): string {
  return texto
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}
