import type { Bloque, Mundo, Programa } from '../tipos/api';

const LUGARES_TORTILLA = ['nevera', 'despensa', 'encimera', 'fogon', 'armario', 'mesa'];
const OBJETOS_TORTILLA = ['patatas', 'huevos', 'cuenco', 'aceite', 'plato', 'plato2'];
const CONDICIONES_TORTILLA = [
  'manos_vacias',
  'patatas_doradas',
  'tortilla_cuajada',
  'tortilla_lista',
  'fuego_encendido',
  'fuego_apagado',
  'tengo_objeto',
];
const DESTINOS_VASO = ['reposo', 'vaso', 'cazuela', 'mesa'];

const ESTRUCTURAS = new Set(['repetir', 'repetir_hasta', 'si', 'aprender']);

const ETIQUETAS_BLOQUE: Record<string, string> = {
  // Tortilla
  ir_a: 'ir_a (ir al mueble)',
  coger: 'coger (objeto)',
  dejar: 'dejar (en mueble)',
  cortar: 'cortar',
  batir: 'batir',
  encender_fuego: 'encender_fuego',
  apagar_fuego: 'apagar_fuego',
  echar: 'echar (en sartén)',
  remover: 'remover',
  esperar: 'esperar (segundos)',
  dar_la_vuelta: 'dar_la_vuelta',
  emplatar: 'emplatar',
  servir: 'servir',
  abrir: 'abrir (nevera)',
  cerrar: 'cerrar (nevera)',
  limpiar: 'limpiar',
  repetir: 'repetir N veces',
  repetir_hasta: 'repetir_hasta (condición)',
  si: 'si (condición)',
  aprender: 'aprender (nueva receta)',
  usar_receta: 'usar_receta (llamar)',
  // Vaso
  moverMano: 'moverMano (destino)',
  abrirMano: 'abrirMano',
  cerrarMano: 'cerrarMano',
  levantarMano: 'levantarMano',
  bajarMano: 'bajarMano',
  inclinarMano: 'inclinarMano',
  enderezarMano: 'enderezarMano',
};

const POR_DEFECTO_TORTILLA = [
  'ir_a',
  'coger',
  'dejar',
  'cortar',
  'batir',
  'encender_fuego',
  'apagar_fuego',
  'echar',
  'remover',
  'esperar',
  'dar_la_vuelta',
  'emplatar',
  'servir',
  'abrir',
  'cerrar',
  'limpiar',
  'repetir',
  'repetir_hasta',
  'si',
  'aprender',
  'usar_receta',
];

const POR_DEFECTO_VASO = [
  'moverMano',
  'abrirMano',
  'cerrarMano',
  'levantarMano',
  'bajarMano',
  'inclinarMano',
  'enderezarMano',
  'esperar',
];

export function clonarPrograma(programa: Programa): Programa {
  return JSON.parse(JSON.stringify(programa)) as Programa;
}

export function contarBloques(instrucciones: Bloque[]): number {
  let total = 0;
  for (const b of instrucciones) {
    total += 1;
    if (b.cuerpo && b.cuerpo.length > 0) {
      total += contarBloques(b.cuerpo);
    }
  }
  return total;
}

function crearBloquePorDefecto(nombre: string, mundo: Mundo): Bloque {
  switch (nombre) {
    case 'ir_a':
      return { nombre, lugar: 'fogon' };
    case 'dejar':
      return { nombre, lugar: 'mesa' };
    case 'coger':
    case 'echar':
      return { nombre, objeto: 'patatas' };
    case 'esperar':
      return { nombre, segundos: mundo === 'vaso' ? 4 : 3 };
    case 'moverMano':
      return { nombre, destino: 'vaso' };
    case 'repetir':
      return { nombre, veces: 3, cuerpo: [] };
    case 'repetir_hasta':
    case 'si':
      return { nombre, condicion: 'patatas_doradas', negada: false, cuerpo: [] };
    case 'aprender':
      return { nombre, receta: 'mi_receta', cuerpo: [] };
    case 'usar_receta':
      return { nombre, receta: 'mi_receta' };
    default:
      return { nombre };
  }
}

export interface EditorBloquesApi {
  obtenerPrograma(): Programa;
  establecerPrograma(programa: Programa): void;
  resaltarRuta(ruta: number[] | null, esError?: boolean): void;
}

export function crearEditorBloques(
  contenedor: HTMLElement,
  mundo: Mundo,
  instruccionesDisponibles: string[] | undefined,
  programaInicial: Programa,
  alCambiar?: (programa: Programa, totalBloques: number) => void,
): EditorBloquesApi {
  let programa = clonarPrograma(programaInicial);
  let rutaResaltada: number[] | null = null;
  let rutaEsError = false;
  let rutaArrastrada: number[] | null = null;

  const disponibles =
    instruccionesDisponibles && instruccionesDisponibles.length > 0
      ? instruccionesDisponibles
      : mundo === 'tortilla'
        ? POR_DEFECTO_TORTILLA
        : POR_DEFECTO_VASO;

  const obtenerListaPorRuta = (rutaPadre: number[]): Bloque[] => {
    let lista = programa.instrucciones;
    for (const idx of rutaPadre) {
      const bloque = lista[idx];
      if (!bloque) return lista;
      if (!bloque.cuerpo) bloque.cuerpo = [];
      lista = bloque.cuerpo;
    }
    return lista;
  };

  const notificar = () => {
    if (alCambiar) {
      alCambiar(clonarPrograma(programa), contarBloques(programa.instrucciones));
    }
  };

  const rutasIguales = (a: number[] | null, b: number[]): boolean => {
    if (!a || a.length !== b.length) return false;
    return a.every((v, i) => v === b[i]);
  };

  const esPrefijo = (prefijo: number[], ruta: number[]): boolean => {
    if (prefijo.length > ruta.length) return false;
    return prefijo.every((v, i) => v === ruta[i]);
  };

  const moverBloque = (origen: number[], destinoPadre: number[], destinoIdx: number) => {
    if (esPrefijo(origen, destinoPadre)) return;

    const origenPadre = origen.slice(0, -1);
    const origenIdx = origen[origen.length - 1];
    const listaOrigen = obtenerListaPorRuta(origenPadre);
    const [extraido] = listaOrigen.splice(origenIdx, 1);
    if (!extraido) return;

    let idxFinal = destinoIdx;
    if (rutasIguales(origenPadre, destinoPadre) && origenIdx < destinoIdx) {
      idxFinal = Math.max(0, destinoIdx - 1);
    }

    const listaDestino = obtenerListaPorRuta(destinoPadre);
    listaDestino.splice(idxFinal, 0, extraido);
    pintar();
    notificar();
  };

  const crearSelect = (
    opciones: { valor: string; texto: string }[],
    valorActual: string,
    alElegir: (v: string) => void,
  ): HTMLSelectElement => {
    const sel = document.createElement('select');
    sel.className = 'bloque-param';
    for (const op of opciones) {
      const o = document.createElement('option');
      o.value = op.valor;
      o.textContent = op.texto;
      if (op.valor === valorActual) o.selected = true;
      sel.appendChild(o);
    }
    sel.addEventListener('change', () => {
      alElegir(sel.value);
      notificar();
    });
    return sel;
  };

  const crearSelectorAnadir = (rutaPadre: number[]): HTMLElement => {
    const fila = document.createElement('div');
    fila.className = 'anadir-fila';

    const sel = document.createElement('select');
    sel.setAttribute('aria-label', 'Elegir bloque para añadir');
    for (const nombre of disponibles) {
      const opt = document.createElement('option');
      opt.value = nombre;
      opt.textContent = ETIQUETAS_BLOQUE[nombre] ?? nombre;
      sel.appendChild(opt);
    }

    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'boton peq';
    btn.textContent = '+ Añadir';
    btn.addEventListener('click', () => {
      const lista = obtenerListaPorRuta(rutaPadre);
      lista.push(crearBloquePorDefecto(sel.value, mundo));
      pintar();
      notificar();
    });

    fila.appendChild(sel);
    fila.appendChild(btn);
    return fila;
  };

  const pintarLista = (
    lista: Bloque[],
    rutaPadre: number[],
    destinoDom: HTMLElement,
  ): void => {
    lista.forEach((bloque, idx) => {
      const rutaActual = [...rutaPadre, idx];
      const item = document.createElement('div');
      item.className = 'bloque-item';
      if (ESTRUCTURAS.has(bloque.nombre)) item.classList.add('estructura');
      if (rutasIguales(rutaResaltada, rutaActual)) {
        item.classList.add(rutaEsError ? 'bloque-error' : 'bloque-activo');
      }
      item.draggable = true;

      item.addEventListener('dragstart', (e) => {
        e.stopPropagation();
        rutaArrastrada = rutaActual;
        item.classList.add('arrastrando');
        if (e.dataTransfer) {
          e.dataTransfer.effectAllowed = 'move';
          e.dataTransfer.setData('text/plain', rutaActual.join('.'));
        }
      });

      item.addEventListener('dragend', (e) => {
        e.stopPropagation();
        rutaArrastrada = null;
        item.classList.remove('arrastrando');
        contenedor.querySelectorAll('.drop-sobre').forEach((el) => el.classList.remove('drop-sobre'));
      });

      item.addEventListener('dragover', (e) => {
        if (!rutaArrastrada || rutasIguales(rutaArrastrada, rutaActual)) return;
        e.preventDefault();
        e.stopPropagation();
        item.classList.add('drop-sobre');
      });

      item.addEventListener('dragleave', (e) => {
        e.stopPropagation();
        item.classList.remove('drop-sobre');
      });

      item.addEventListener('drop', (e) => {
        e.preventDefault();
        e.stopPropagation();
        item.classList.remove('drop-sobre');
        if (!rutaArrastrada || rutasIguales(rutaArrastrada, rutaActual)) return;
        moverBloque(rutaArrastrada, rutaPadre, idx);
      });

      const cab = document.createElement('div');
      cab.className = 'bloque-cabecera';

      const agarre = document.createElement('span');
      agarre.className = 'bloque-agarre';
      agarre.textContent = '⋮⋮';
      agarre.title = 'Arrastra para reordenar';
      cab.appendChild(agarre);

      const num = document.createElement('span');
      num.className = 'bloque-indice';
      num.textContent = rutaActual.map((n) => n + 1).join('.');
      cab.appendChild(num);

      const nom = document.createElement('span');
      nom.className = 'bloque-nombre';
      nom.textContent = bloque.nombre;
      cab.appendChild(nom);

      // Parámetros editables según el tipo de bloque (sin texto libre de código)
      if (bloque.nombre === 'ir_a' || bloque.nombre === 'dejar') {
        const opciones =
          bloque.nombre === 'dejar'
            ? [{ valor: '', texto: '(delante)' }, ...LUGARES_TORTILLA.map((l) => ({ valor: l, texto: l }))]
            : LUGARES_TORTILLA.map((l) => ({ valor: l, texto: l }));
        cab.appendChild(
          crearSelect(opciones, bloque.lugar ?? (bloque.nombre === 'ir_a' ? 'fogon' : ''), (v) => {
            if (v) bloque.lugar = v;
            else delete bloque.lugar;
          }),
        );
      } else if (bloque.nombre === 'coger' || bloque.nombre === 'echar') {
        const opciones = [
          { valor: '', texto: '(automático)' },
          ...OBJETOS_TORTILLA.map((o) => ({ valor: o, texto: o })),
        ];
        cab.appendChild(
          crearSelect(opciones, bloque.objeto ?? '', (v) => {
            if (v) bloque.objeto = v;
            else delete bloque.objeto;
          }),
        );
      } else if (bloque.nombre === 'moverMano') {
        cab.appendChild(
          crearSelect(
            DESTINOS_VASO.map((d) => ({ valor: d, texto: d })),
            bloque.destino ?? 'vaso',
            (v) => {
              bloque.destino = v;
            },
          ),
        );
      } else if (bloque.nombre === 'esperar') {
        const inp = document.createElement('input');
        inp.type = 'number';
        inp.min = '1';
        inp.max = '15';
        inp.className = 'bloque-param bloque-param-num';
        inp.value = String(bloque.segundos ?? (mundo === 'vaso' ? 4 : 3));
        inp.addEventListener('change', () => {
          const n = Math.max(1, Math.min(15, Number(inp.value) || 1));
          bloque.segundos = n;
          inp.value = String(n);
          notificar();
        });
        cab.appendChild(inp);
        const u = document.createElement('span');
        u.className = 'nota-pie';
        u.textContent = 's';
        cab.appendChild(u);
      } else if (bloque.nombre === 'repetir') {
        const inp = document.createElement('input');
        inp.type = 'number';
        inp.min = '1';
        inp.max = '10';
        inp.className = 'bloque-param bloque-param-num';
        inp.value = String(bloque.veces ?? 3);
        inp.addEventListener('change', () => {
          const n = Math.max(1, Math.min(10, Number(inp.value) || 1));
          bloque.veces = n;
          inp.value = String(n);
          notificar();
        });
        cab.appendChild(inp);
        const u = document.createElement('span');
        u.className = 'nota-pie';
        u.textContent = 'veces';
        cab.appendChild(u);
      } else if (bloque.nombre === 'repetir_hasta' || bloque.nombre === 'si') {
        cab.appendChild(
          crearSelect(
            [
              { valor: 'false', texto: 'si se cumple' },
              { valor: 'true', texto: 'si NO se cumple' },
            ],
            String(Boolean(bloque.negada)),
            (v) => {
              if (v === 'true') bloque.negada = true;
              else delete bloque.negada;
            },
          ),
        );
        cab.appendChild(
          crearSelect(
            CONDICIONES_TORTILLA.map((c) => ({ valor: c, texto: c })),
            bloque.condicion ?? 'patatas_doradas',
            (v) => {
              bloque.condicion = v;
              pintar();
            },
          ),
        );
        if (bloque.condicion === 'tengo_objeto') {
          cab.appendChild(
            crearSelect(
              OBJETOS_TORTILLA.map((o) => ({ valor: o, texto: o })),
              bloque.objeto ?? 'plato',
              (v) => {
                bloque.objeto = v;
              },
            ),
          );
        }
      } else if (bloque.nombre === 'aprender' || bloque.nombre === 'usar_receta') {
        const inp = document.createElement('input');
        inp.type = 'text';
        inp.className = 'bloque-param';
        inp.placeholder = 'nombre de receta';
        inp.value = bloque.receta ?? 'mi_receta';
        inp.addEventListener('change', () => {
          bloque.receta = inp.value.trim() || 'mi_receta';
          inp.value = bloque.receta;
          notificar();
        });
        cab.appendChild(inp);
      }

      const controles = document.createElement('div');
      controles.className = 'bloque-controles';

      const btnSubir = document.createElement('button');
      btnSubir.type = 'button';
      btnSubir.className = 'btn-icono';
      btnSubir.textContent = '↑';
      btnSubir.title = 'Subir';
      btnSubir.disabled = idx === 0;
      btnSubir.addEventListener('click', () => {
        moverBloque(rutaActual, rutaPadre, idx - 1);
      });

      const btnBajar = document.createElement('button');
      btnBajar.type = 'button';
      btnBajar.className = 'btn-icono';
      btnBajar.textContent = '↓';
      btnBajar.title = 'Bajar';
      btnBajar.disabled = idx === lista.length - 1;
      btnBajar.addEventListener('click', () => {
        moverBloque(rutaActual, rutaPadre, idx + 2);
      });

      const btnBorrar = document.createElement('button');
      btnBorrar.type = 'button';
      btnBorrar.className = 'btn-icono borrar';
      btnBorrar.textContent = '×';
      btnBorrar.title = 'Quitar bloque';
      btnBorrar.addEventListener('click', () => {
        lista.splice(idx, 1);
        pintar();
        notificar();
      });

      controles.appendChild(btnSubir);
      controles.appendChild(btnBajar);
      controles.appendChild(btnBorrar);
      cab.appendChild(controles);
      item.appendChild(cab);

      if (ESTRUCTURAS.has(bloque.nombre)) {
        const cuerpoWrap = document.createElement('div');
        cuerpoWrap.className = 'bloque-cuerpo';

        const subLista = document.createElement('div');
        subLista.className = 'lista-bloques';
        subLista.addEventListener('dragover', (e) => {
          if (!rutaArrastrada) return;
          e.preventDefault();
          e.stopPropagation();
        });
        subLista.addEventListener('drop', (e) => {
          e.preventDefault();
          e.stopPropagation();
          if (!rutaArrastrada) return;
          const hijos = bloque.cuerpo ?? [];
          moverBloque(rutaArrastrada, rutaActual, hijos.length);
        });

        if (!bloque.cuerpo) bloque.cuerpo = [];
        pintarLista(bloque.cuerpo, rutaActual, subLista);
        cuerpoWrap.appendChild(subLista);
        cuerpoWrap.appendChild(crearSelectorAnadir(rutaActual));
        item.appendChild(cuerpoWrap);
      }

      destinoDom.appendChild(item);
    });
  };

  const pintar = () => {
    contenedor.innerHTML = '';

    const listaRaiz = document.createElement('div');
    listaRaiz.className = 'lista-bloques';
    listaRaiz.addEventListener('dragover', (e) => {
      if (!rutaArrastrada) return;
      e.preventDefault();
    });
    listaRaiz.addEventListener('drop', (e) => {
      e.preventDefault();
      if (!rutaArrastrada) return;
      moverBloque(rutaArrastrada, [], programa.instrucciones.length);
    });

    pintarLista(programa.instrucciones, [], listaRaiz);
    contenedor.appendChild(listaRaiz);

    const barraAnadir = document.createElement('div');
    barraAnadir.style.marginTop = '12px';
    barraAnadir.appendChild(crearSelectorAnadir([]));
    contenedor.appendChild(barraAnadir);
  };

  pintar();

  return {
    obtenerPrograma: () => clonarPrograma(programa),
    establecerPrograma: (nuevo: Programa) => {
      programa = clonarPrograma(nuevo);
      rutaResaltada = null;
      pintar();
      notificar();
    },
    resaltarRuta: (ruta: number[] | null, esError = false) => {
      rutaResaltada = ruta;
      rutaEsError = esError;
      pintar();
    },
  };
}
