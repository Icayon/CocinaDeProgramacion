/*
 * Intérprete local: texto en español → bloques de `shared/` (`{nombre, lugar, objeto, cuerpo…}`).
 * Es el del prototipo `cocina-palabras` (`interpretarLocal`, `parseClause`, `matchAction`…; retirado del repo, sigue en el historial de git)
 * con el vocabulario de `web/public/acciones.json`, pero en vez de nodos propios del prototipo devuelve
 * los bloques que entiende el simulador (`ejecutarJson`) y el servidor (`POST /api/intentos`).
 * Cuando exista `POST /api/ordenes` con Gemini, `interpretar()` será el sitio donde enchufarlo.
 */
import type { Bloque } from '../tipos/api';

/* ---------- Tipos de acciones.json (solo lo que se usa) ---------- */
interface Patron {
  todas?: string[][];
  necesita?: string[];
  sin?: string[];
  lugar?: string;
  sin_objeto?: string | string[];
}
interface AccionJson {
  nombre: string;
  inmediata?: boolean;
  ejemplos?: string[];
  parametros?: { properties?: Record<string, unknown> };
  local_patrones?: Patron[];
}
export interface AccionesJson {
  vocabulario: {
    objetos: Record<string, string[]>;
    lugares: Record<string, string[]>;
    direcciones: Record<string, string[]>;
    numeros: Record<string, number>;
    separadores: string[];
  };
  estructuras: { nombre: string; local_palabras?: string[] | null; ejemplos?: string[] }[];
  condiciones: { nombre: string; parametro?: string; local_palabras: string[] }[];
  trucos?: { id: string; palabras: string[] }[];
  acciones: AccionJson[];
}

/** Lo que sale de interpretar una orden. */
export type Resultado =
  | { tipo: 'bloque'; bloque: Bloque }
  /** Órdenes que no van al programa: ayuda, pista, deshacer, reiniciar, comanda… */
  | { tipo: 'inmediata'; nombre: string }
  /** Un truco o un baile: no cambia la cocina ni va al programa, solo da espectáculo («hazme reír», «baila»…). */
  | { tipo: 'adorno'; animacion: string; veces?: number }
  /** Algo que el cocinero entiende pero no forma parte de la receta (mirar, girarse…) o necesita aclararse. */
  | { tipo: 'aviso'; mensaje: string; pista?: string }
  /** Guardar una receta con nombre: «aprende servir racion: …». */
  | { tipo: 'aprender'; nombre: string; cuerpo: Resultado[] }
  | { tipo: 'desconocido'; texto: string };

/** Lo que el intérprete necesita saber del juego. */
export interface Contexto {
  mundo: 'tortilla' | 'vaso';
  /** Nombres de las recetas guardadas (funciones) que ya existen. */
  recetas: string[];
  /** true si los huevos ya se cascaron: entonces «los huevos» son el cuenco. */
  huevosUsados: boolean;
  /** Último sitio al que fue el cocinero, para «vuelve». */
  lugarAnterior: string | null;
}

const esc = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const stemRe = (list: string[], palabraEntera = false) =>
  new RegExp(
    '(?:' +
      list
        .map((s) => (s.endsWith('$') ? `\\b${esc(s.slice(0, -1))}\\b` : `\\b${esc(s)}${palabraEntera ? '\\w*' : ''}`))
        .join('|') +
      ')',
  );

export const normalizar = (s: string) =>
  s
    .toLowerCase()
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[¡!¿?.«»"]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();

/** Nombre limpio para una receta guardada. */
export const nombreReceta = (s: string) =>
  normalizar(s)
    .replace(/[^a-z0-9ñ ]/g, ' ')
    .replace(/\b(y|luego|despues|entonces)\b/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 30);

interface Vocabulario {
  objetos: [string, RegExp][];
  lugares: [string, RegExp][];
  direcciones: [string, RegExp][];
  numeros: Record<string, number>;
  split: RegExp;
  aprender: RegExp;
  acciones: { a: AccionJson; pats: (Patron & { res: RegExp[] })[] }[];
  condiciones: { nombre: string; parametro?: string; re: RegExp }[];
  trucos: [string, RegExp][];
}

export function crearInterprete(acciones: AccionesJson) {
  const v = acciones.vocabulario;
  const seps = v.separadores.map((s) => (/^\w/.test(s) ? `\\b${esc(s)}\\b` : esc(s)));
  const palabrasAprender = acciones.estructuras.find((e) => e.nombre === 'aprender')?.local_palabras || ['aprende'];
  const VOC: Vocabulario = {
    objetos: Object.entries(v.objetos).map(([k, l]) => [k, stemRe(l, true)]),
    lugares: Object.entries(v.lugares).map(([k, l]) => [k, stemRe(l)]),
    direcciones: Object.entries(v.direcciones).map(([k, l]) => [k, stemRe(l)]),
    numeros: v.numeros,
    split: new RegExp(`\\s*(?:${seps.join('|')})\\s*`),
    aprender: new RegExp(
      `^(?:${palabrasAprender.map(esc).join('|')})\\s+(?:a\\s+)?(?:la receta\\s+)?([a-z0-9ñ ]+?)\\s*:\\s*(.+)$`,
    ),
    acciones: acciones.acciones.map((a) => ({
      a,
      pats: (a.local_patrones || []).map((p) => ({ ...p, res: (p.todas || []).map((l) => stemRe(l)) })),
    })),
    condiciones: acciones.condiciones.map((c) => ({ nombre: c.nombre, parametro: c.parametro, re: stemRe(c.local_palabras, true) })),
    trucos: (acciones.trucos || []).map((t) => [t.id, stemRe(t.palabras)] as [string, RegExp]),
  };
  const INMEDIATAS = new Set(acciones.acciones.filter((a) => a.inmediata).map((a) => a.nombre));
  // Acciones del prototipo que no existen en el simulador: se entienden pero no van al programa.
  const DE_ADORNO: Record<string, string> = {
    girarse: 'No hace falta girarme: dime adónde ir, por ejemplo «ve a la encimera».',
    mirar: 'No hace falta mirar: dime adónde ir, por ejemplo «ve a la nevera».',
    mover: 'No me muevo a pasos: dime el sitio, por ejemplo «ve al fogón».',
    retroceder: 'No me muevo a pasos: dime el sitio, por ejemplo «ve a la despensa».',
  };

  const leerNumero = (c: string): number | null => {
    for (const w of c.split(' ')) {
      if (/^\d+$/.test(w)) return parseInt(w, 10);
      if (VOC.numeros[w] !== undefined) return VOC.numeros[w];
    }
    return null;
  };
  const leerObjeto = (c: string, ctx: Contexto): string | null => {
    // El objeto es el que se nombra primero: en «echa la sal en el bol», la sal (el bol es el sitio).
    let mejor: string | null = null;
    let pos = Infinity;
    for (const [k, re] of VOC.objetos) {
      const m = re.exec(c);
      if (m && m.index < pos) {
        pos = m.index;
        mejor = k;
      }
    }
    return mejor === 'huevos' && ctx.huevosUsados ? 'cuenco' : mejor;
  };
  const leerLugar = (c: string): string | null => {
    const m = c.match(/.*\b(?:en|a|al|hacia|hasta|junto)\b(.*)$/);
    if (!m) return null; // «deja el plato» no es un sitio; «deja el plato en la mesa», sí
    for (const [k, re] of VOC.lugares) if (re.test(m[1])) return k;
    return null;
  };
  const leerDireccion = (c: string): string | null => {
    for (const [k, re] of VOC.direcciones) if (re.test(c)) return k;
    return null;
  };

  /** Acción suelta → bloque (o aviso / inmediata). */
  const accion = (c: string, ctx: Contexto): Resultado | null => {
    const datos: Record<string, unknown> = {
      objeto: leerObjeto(c, ctx),
      lugar: leerLugar(c),
      direccion: leerDireccion(c),
      numero: leerNumero(c),
    };
    for (const { a, pats } of VOC.acciones) {
      for (const p of pats) {
        if (!p.res.length && !(p.necesita && p.necesita.length)) continue;
        if (p.res.some((re) => !re.test(c))) continue;
        if (p.necesita && p.necesita.some((k) => !datos[k])) continue;
        if (p.sin && p.sin.some((k) => datos[k])) continue;
        if (p.lugar && datos.lugar !== p.lugar) continue;
        if (p.sin_objeto && ([] as string[]).concat(p.sin_objeto).includes(datos.objeto as string)) continue;
        return aBloque(a.nombre, datos, c, ctx);
      }
    }
    return null;
  };

  const aBloque = (nombre: string, d: Record<string, unknown>, c: string, ctx: Contexto): Resultado => {
    if (INMEDIATAS.has(nombre)) return { tipo: 'inmediata', nombre };
    if (nombre === 'truco') return { tipo: 'adorno', animacion: '' };
    if (nombre === 'bailar' || nombre === 'saludar') return { tipo: 'adorno', animacion: nombre };
    if (nombre === 'saltar') return { tipo: 'adorno', animacion: 'saltar', veces: Math.min(4, Math.max(1, (d.numero as number) || 1)) };
    if (DE_ADORNO[nombre]) return { tipo: 'aviso', mensaje: DE_ADORNO[nombre] };
    const objeto = (d.objeto as string | null) || undefined;
    const lugar = (d.lugar as string | null) || undefined;
    switch (nombre) {
      case 'ir_a':
        return { tipo: 'bloque', bloque: { nombre: 'ir_a', lugar } };
      case 'volver':
        if (!ctx.lugarAnterior) return { tipo: 'aviso', mensaje: 'No sé adónde volver: todavía no he ido a ningún sitio.' };
        return { tipo: 'bloque', bloque: { nombre: 'ir_a', lugar: ctx.lugarAnterior } };
      case 'coger':
        if (objeto === 'tortilla') return { tipo: 'aviso', mensaje: 'Para sacar la tortilla di «emplata».' };
        return { tipo: 'bloque', bloque: objeto ? { nombre: 'coger', objeto } : { nombre: 'coger' } };
      case 'dejar':
        return { tipo: 'bloque', bloque: lugar ? { nombre: 'dejar', lugar } : { nombre: 'dejar' } };
      case 'echar':
        return {
          tipo: 'bloque',
          bloque: objeto && objeto !== 'tortilla' ? { nombre: 'echar', objeto } : { nombre: 'echar' },
        };
      case 'esperar': {
        const n = d.numero as number | null;
        return { tipo: 'bloque', bloque: n ? { nombre: 'esperar', segundos: Math.min(15, Math.max(1, n)) } : { nombre: 'esperar' } };
      }
      case 'abrir':
        if (lugar && lugar !== 'nevera') return { tipo: 'aviso', mensaje: lugar === 'fogon' ? 'El fuego no se abre: se enciende.' : 'Eso no se abre.' };
        return { tipo: 'bloque', bloque: { nombre: 'abrir' } };
      case 'cerrar':
        if (lugar && lugar !== 'nevera') return { tipo: 'aviso', mensaje: 'Eso no se cierra.' };
        return { tipo: 'bloque', bloque: { nombre: 'cerrar' } };
      default:
        void c;
        return { tipo: 'bloque', bloque: { nombre } };
    }
  };

  const condicion = (t: string) => {
    for (const { nombre, parametro, re } of VOC.condiciones) {
      const m = re.exec(t);
      if (!m) continue;
      let fin = m.index + m[0].length;
      let objeto: string | undefined;
      if (parametro === 'objeto') {
        const despues = t.slice(fin);
        for (const [k, ore] of VOC.objetos) {
          const om = ore.exec(despues);
          if (om) {
            objeto = k;
            fin += om.index + om[0].length;
            break;
          }
        }
        if (!objeto) continue;
      }
      const negada = nombre !== 'manos_vacias' && /^no\b/.test(t);
      const resto = t.slice(fin).replace(/^\s*(?:,|entonces)?\s*/, '').trim();
      return { condicion: nombre, negada, objeto, resto };
    }
    return null;
  };

  const bloquesDe = (rs: Resultado[]): Bloque[] | null =>
    rs.every((r) => r.tipo === 'bloque') ? rs.map((r) => (r as { bloque: Bloque }).bloque) : null;
  const estructura = (b: Bloque, cond: { negada: boolean; objeto?: string }): Bloque => {
    if (cond.negada) b.negada = true;
    if (cond.objeto) b.objeto = cond.objeto;
    return b;
  };

  /** Una cláusula. Puede tomar prestada la siguiente («si …, haz esto»). */
  const clausula = (c: string, sig: string | undefined, ctx: Contexto): { rs: Resultado[]; usaSig?: boolean } => {
    if (!c) return { rs: [] };
    let m: RegExpMatchArray | null;
    // variables: el simulador no las tiene (ninguna misión de web/ las pide)
    if (/^(?:crea (?:la |una )?variable |apunta |anota )?[a-z][a-z0-9_]* ?(?:=|vale) ?\w+$/.test(c) || /^crea (?:la |una )?variable /.test(c))
      return { rs: [{ tipo: 'aviso', mensaje: 'Todavía no sé apuntar datos con nombre.', pista: 'En estas misiones no hacen falta variables: dale las órdenes directamente.' }] };
    // receta guardada: «servir racion» o «haz servir racion»
    const llamada = c.replace(/^(?:haz|prepara|usa|ejecuta)\s+(?:la receta\s+)?/, '');
    if (ctx.recetas.includes(llamada)) return { rs: [{ tipo: 'bloque', bloque: { nombre: 'usar_receta', receta: llamada } }] };
    // «… hasta que <condición>»
    if ((m = c.match(/^(?:repite\s+)?(.*?)\s*\bhasta que\b\s*(.+)$/))) {
      const cond = condicion(m[2]);
      if (cond) {
        const cuerpo = m[1] && !/^espera/.test(m[1]) ? bloquesDe(clausula(m[1], undefined, ctx).rs) : [];
        if (cuerpo) return { rs: [{ tipo: 'bloque', bloque: estructura({ nombre: 'repetir_hasta', condicion: cond.condicion, cuerpo }, cond) }] };
      }
    }
    // «mientras <condición> <acción>» = repetir hasta que no se cumpla
    if ((m = c.match(/^mientras\s+(.+)$/))) {
      const cond = condicion(m[1]);
      if (cond) {
        let usaSig = false;
        let txt = cond.resto;
        if (!txt && sig) {
          txt = sig;
          usaSig = true;
        }
        const cuerpo = txt && !/^espera/.test(txt) ? bloquesDe(clausula(txt, undefined, ctx).rs) : [];
        if (cuerpo)
          return { rs: [{ tipo: 'bloque', bloque: estructura({ nombre: 'repetir_hasta', condicion: cond.condicion, cuerpo }, { ...cond, negada: !cond.negada }) }], usaSig };
      }
    }
    // «si <condición> <acción>»
    if ((m = c.match(/^si\s+(.+)$/))) {
      const cond = condicion(m[1]);
      if (cond) {
        let usaSig = false;
        let txt = cond.resto;
        if (!txt && sig) {
          txt = sig;
          usaSig = true;
        }
        const cuerpo = txt ? bloquesDe(clausula(txt, undefined, ctx).rs) : null;
        if (cuerpo && cuerpo.length) return { rs: [{ tipo: 'bloque', bloque: estructura({ nombre: 'si', condicion: cond.condicion, cuerpo }, cond) }], usaSig };
      }
      return { rs: [{ tipo: 'desconocido', texto: c }] };
    }
    // «remueve 3 veces» / «repite 3 veces remueve»
    const nums = Object.keys(VOC.numeros).join('|');
    if ((m = c.match(new RegExp(`\\b(\\d+|${nums})\\s+veces\\b`)))) {
      const veces = /^\d+$/.test(m[1]) ? parseInt(m[1], 10) : VOC.numeros[m[1]];
      let resto = (c.slice(0, m.index) + ' ' + c.slice((m.index ?? 0) + m[0].length))
        .replace(/\brepite\b/, '')
        .replace(/:/g, ' ')
        .replace(/\s+/g, ' ')
        .trim();
      let usaSig = false;
      if (!resto && sig) {
        resto = sig;
        usaSig = true;
      }
      const cuerpo = resto ? bloquesDe(clausula(resto, undefined, ctx).rs) : null;
      if (cuerpo && cuerpo.length)
        return { rs: [{ tipo: 'bloque', bloque: { nombre: 'repetir', veces: Math.min(10, Math.max(1, veces)), cuerpo } }], usaSig };
    }
    // El cocinero es literal: no sabe dónde es «ahí» ni «llevar» cosas de golpe.
    if (/\b(ahi|alli|alla)\b/.test(c) && !leerLugar(c))
      return { rs: [{ tipo: 'aviso', mensaje: '¿Dónde es «ahí»? No sé leer la mente.', pista: 'El cocinero es literal: dile el sitio, por ejemplo «ve a la nevera» o «ve al fogón».' }] };
    if (/\bllev(a|alo|ala|alos|alas|ar)\b/.test(c))
      return { rs: [{ tipo: 'aviso', mensaje: 'No sé «llevar» cosas de golpe.', pista: 'Dímelo paso a paso: «ve a la mesa» y después «déjalo».' }] };
    for (const [id, re] of VOC.trucos) if (re.test(c)) return { rs: [{ tipo: 'adorno', animacion: id }] };
    const a = accion(c, ctx);
    return { rs: [a || { tipo: 'desconocido', texto: c }] };
  };

  const tortilla = (texto: string, ctx: Contexto): Resultado[] => {
    // «la tabla de cortar» es un sitio (la encimera), no la orden «cortar»
    const n = normalizar(texto).replace(/\btabla(s)? de (cortar|picar)\b/g, 'tabla$1');
    const fm = n.match(VOC.aprender);
    if (fm) return [{ tipo: 'aprender', nombre: nombreReceta(fm[1]), cuerpo: tortilla(fm[2], ctx) }];
    const partes = n.split(VOC.split).map((s) => s.trim()).filter(Boolean);
    const out: Resultado[] = [];
    for (let i = 0; i < partes.length; i++) {
      const r = clausula(partes[i], partes[i + 1], ctx);
      if (r.usaSig) i++;
      out.push(...r.rs);
    }
    return out;
  };

  /** Mundo del vaso: una mano robótica que coge un vaso y lo vierte en la cazuela. */
  const vaso = (texto: string): Resultado[] => {
    const n = normalizar(texto);
    return n
      .split(VOC.split)
      .map((s) => s.trim())
      .filter(Boolean)
      .map((c): Resultado => {
        for (const { a, pats } of VOC.acciones) {
          if (!a.inmediata) continue;
          if (pats.some((p) => p.res.length && p.res.every((re) => re.test(c)))) return { tipo: 'inmediata', nombre: a.nombre };
        }
        const destino = /\bvaso\b/.test(c) ? 'vaso' : /\bcazuela|olla\b/.test(c) ? 'cazuela' : /\bmesa\b/.test(c) ? 'mesa' : /\b(reposo|inicio|principio|casa)\b/.test(c) ? 'reposo' : null;
        if (/\b(muev|lleva|ve$|ve |vete|acerca|pon la mano|desplaza)/.test(c) && destino) return { tipo: 'bloque', bloque: { nombre: 'moverMano', destino } };
        if (/\babr/.test(c) || /\bsuelt/.test(c)) return { tipo: 'bloque', bloque: { nombre: 'abrirMano' } };
        if (/\b(cierr|cerr|agarr|cog|coj|sujet)/.test(c)) return { tipo: 'bloque', bloque: { nombre: 'cerrarMano' } };
        if (/\b(levant|sub)/.test(c)) return { tipo: 'bloque', bloque: { nombre: 'levantarMano' } };
        if (/\b(baj)/.test(c)) return { tipo: 'bloque', bloque: { nombre: 'bajarMano' } };
        if (/\b(endere|recto|vertical)/.test(c)) return { tipo: 'bloque', bloque: { nombre: 'enderezarMano' } };
        if (/\b(inclin|vierte|verter|ech|tumba)/.test(c)) return { tipo: 'bloque', bloque: { nombre: 'inclinarMano' } };
        if (/\bespera/.test(c)) {
          const s = leerNumero(c);
          return { tipo: 'bloque', bloque: s ? { nombre: 'esperar', segundos: Math.min(15, Math.max(1, s)) } : { nombre: 'esperar' } };
        }
        if (destino) return { tipo: 'bloque', bloque: { nombre: 'moverMano', destino } };
        return { tipo: 'desconocido', texto: c };
      });
  };

  return {
    interpretar: (texto: string, ctx: Contexto): Resultado[] => (ctx.mundo === 'vaso' ? vaso(texto) : tortilla(texto, ctx)),
    ejemplos: () => acciones.acciones.filter((a) => !a.inmediata && !DE_ADORNO[a.nombre] && !['truco', 'bailar', 'saludar', 'saltar'].includes(a.nombre)).flatMap((a) => (a.ejemplos || []).slice(0, 1)),
    trucos: () => (acciones.trucos || []).map((t) => t.palabras[0]),
    ejemplosEstructuras: () => acciones.estructuras.filter((e) => e.nombre !== 'variable').flatMap((e) => (e.ejemplos || []).slice(0, 1)),
  };
}

/* ---------- Bloques → texto, para enseñar un programa en la conversación (repeticiones) ---------- */
const LUGAR_TXT: Record<string, string> = {
  nevera: 'la nevera', despensa: 'la despensa', encimera: 'la encimera', fogon: 'el fogón', armario: 'el armario', mesa: 'la mesa',
};
const OBJ_TXT: Record<string, string> = {
  patatas: 'las patatas', huevos: 'los huevos', cuenco: 'el cuenco', aceite: 'el aceite', plato: 'el plato', plato2: 'el otro plato',
  cuchillo: 'el cuchillo', sal: 'la sal',
};
const COND_TXT: Record<string, string> = {
  manos_vacias: 'tengo las manos vacías', patatas_doradas: 'las patatas están doradas', tortilla_cuajada: 'la tortilla está cuajada',
  tortilla_lista: 'la tortilla está lista', fuego_encendido: 'el fuego está encendido', fuego_apagado: 'el fuego está apagado', tengo_objeto: 'tengo',
};
const SIMPLE: Record<string, string> = {
  cortar: 'corta las patatas', batir: 'bate los huevos', encender_fuego: 'enciende el fuego', apagar_fuego: 'apaga el fuego',
  remover: 'remueve', dar_la_vuelta: 'dale la vuelta a la tortilla', emplatar: 'emplata', servir: 'sirve', abrir: 'abre la nevera',
  cerrar: 'cierra la nevera', limpiar: 'limpia', abrirMano: 'abre la mano', cerrarMano: 'cierra la mano', levantarMano: 'levanta la mano',
  bajarMano: 'baja la mano', inclinarMano: 'inclina la mano', enderezarMano: 'endereza la mano',
};

export function describir(b: Bloque): string {
  const cond = () => `${b.negada ? 'no ' : ''}${COND_TXT[b.condicion || ''] || b.condicion}${b.objeto ? ' ' + (OBJ_TXT[b.objeto] || b.objeto) : ''}`;
  const cuerpo = () => (b.cuerpo || []).map(describir).join(', ');
  switch (b.nombre) {
    case 'ir_a': return `ve a ${LUGAR_TXT[b.lugar || ''] || b.lugar}`;
    case 'coger': return b.objeto ? `coge ${OBJ_TXT[b.objeto] || b.objeto}` : 'coge';
    case 'dejar': return b.lugar ? `déjalo en ${LUGAR_TXT[b.lugar] || b.lugar}` : 'déjalo';
    case 'echar': return b.objeto ? `echa ${OBJ_TXT[b.objeto] || b.objeto} en la sartén` : 'echa';
    case 'esperar': return b.segundos ? `espera ${b.segundos}` : 'espera';
    case 'moverMano': return `mueve la mano a ${b.destino === 'reposo' ? 'reposo' : 'la ' + b.destino}`.replace('la vaso', 'el vaso');
    case 'repetir': return `repite ${b.veces} veces: ${cuerpo()}`;
    case 'repetir_hasta': return b.cuerpo?.length ? `${cuerpo()} hasta que ${cond()}` : `espera hasta que ${cond()}`;
    case 'si': return `si ${cond()}, ${cuerpo()}`;
    case 'aprender': return `aprende ${b.receta}: ${cuerpo()}`;
    case 'usar_receta': return `${b.receta}`;
    default: return SIMPLE[b.nombre] || b.nombre;
  }
}
