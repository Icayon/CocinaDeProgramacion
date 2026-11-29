import * as THREE from 'three';
import cocinaSharedPkg from 'cocina-shared';
import { quienSoy } from '../api/auth';
import { cerrarSesion, HttpError, obtenerToken, registrarManejador401 } from '../api/cliente';
import { enviarIntento, listarRecetas, obtenerReceta, pedirPista } from '../api/recetas';
import { crearInterprete, describir, nombreReceta, type AccionesJson, type Resultado } from '../interprete/local';
import type { Bloque, PasoTraza, Programa, RecetaDetalle, RecetaResumen, Traza, Usuario } from '../tipos/api';

const $ = <T extends HTMLElement>(s: string) => document.querySelector<T>(s)!;

interface CocinaEstado {
  cocinero?: { lugar?: string; manos?: string };
  patatas?: { posicion?: string; cortadas?: boolean };
  huevos?: { posicion?: string };
  cuenco?: { posicion?: string; batido?: boolean; sal?: boolean };
  cuchillo?: { posicion?: string };
  sal?: { posicion?: string };
  aceite?: { posicion?: string };
  plato?: { posicion?: string; racion?: boolean };
  plato2?: { posicion?: string; racion?: boolean };
  neveraAbierta?: boolean;
  fuegoEncendido?: boolean;
  racionesServidas?: number;
  charcos?: { tipo: string; lugar: string }[];
  sarten?: {
    aceite?: boolean;
    patatas?: boolean;
    coccionPatatas?: number;
    huevo?: boolean;
    sal?: boolean;
    cuajado?: number;
    volteada?: boolean;
    coccionVuelta?: number;
    racionesSacadas?: number;
    rota?: boolean;
    quemada?: boolean;
  };
}

/** Un sub-objetivo de la misión (levels/*.json → receta.subobjetivos). */
type Condicion = Record<string, unknown> | Record<string, unknown>[] | 'objetivo';
interface Subobjetivo {
  id: string;
  texto: string;
  /** Lo que se ve bajo el paso actual en la comanda (vacío: solo el objetivo). */
  ayuda?: string;
  /** Lo que dice la rata si fallas mientras este es el primer paso sin hacer. */
  consejo?: string;
  /** Paso escondido: no sale en la comanda, pero la rata aconseja sobre él. */
  oculto?: boolean;
  cuando: Condicion;
}

interface VasoEstado {
  mano?: { posicion?: string; abierta?: boolean; sujeta?: string; levantada?: boolean; inclinada?: boolean };
  vaso?: { posicion?: string; ml?: number };
  cazuela?: { ml?: number };
}

async function iniciar(): Promise<void> {
  registrarManejador401(() => {
    window.location.href = 'login.html';
  });

  if (!obtenerToken()) {
    window.location.href = window.location.search ? 'login.html' : 'intro.html';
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

  const qs = new URLSearchParams(window.location.search);
  const recetaId = qs.get('receta') || 'pinche_1_patata';

  let detalle: RecetaDetalle;
  let todasRecetas: RecetaResumen[] = [];
  let acciones: AccionesJson;
  try {
    [detalle, todasRecetas, acciones] = await Promise.all([
      obtenerReceta(recetaId),
      listarRecetas(),
      fetch('/acciones.json').then((r) => {
        if (!r.ok) throw new Error('acciones.json');
        return r.json() as Promise<AccionesJson>;
      }),
    ]);
  } catch (e) {
    const msg = e instanceof HttpError ? e.message : 'No se pudo cargar la misión.';
    $('#fail-text').textContent = msg;
    $('#fail').hidden = false;
    return;
  }

  const { receta } = detalle;
  const mundo = receta.mundo ?? 'vaso';
  const esProfesor = usuario.rol === 'profesor';
  // La cocina al empezar, completa: la receta solo trae lo que cambia («mundoInicial»: {} en la misión 1) y el
  // simulador rellena el resto (el cuchillo en la tabla, las patatas en la despensa…). Sin esto, la web no
  // pintaría esos objetos hasta la primera orden.
  const mundoInicial: Record<string, unknown> = (() => {
    try {
      const ej = (cocinaSharedPkg as unknown as { cocina: { shared: { ejecutarJson: (r: string, p: string) => string } } }).cocina.shared.ejecutarJson;
      return (JSON.parse(ej(JSON.stringify(receta), JSON.stringify({ instrucciones: [] }))) as Traza).mundoFinal || receta.mundoInicial || {};
    } catch {
      return receta.mundoInicial || {};
    }
  })();

  // ---- Cabecera de comandos, ticket y chef ----
  $('#chat-titulo').textContent = receta.titulo;
  // misión personal (la que el profesor ha creado para este alumno): sin número de misión
  const esPersonal = receta.id.startsWith('personal_') || Boolean(todasRecetas.find((r) => r.id === receta.id)?.personal);
  const totalCatalogo = todasRecetas.filter((r) => !r.personal).length;
  $('#ticket-level').textContent = esPersonal ? 'MISIÓN PERSONAL' : receta.nivel ? `MISIÓN ${receta.nivel}/${Math.max(totalCatalogo, receta.nivel)}` : mundo.toUpperCase();
  $('#ticket-concept').textContent = (receta.concepto || receta.conceptos?.[0] || mundo).toUpperCase();
  $('#ticket-dish').textContent = mundo === 'tortilla' ? '1x TORTILLA DE PATATAS' : 'LABORATORIO DEL VASO';
  // Franja encima del campo: la misión y su analogía (como la franja de partes del prototipo)
  $('#guia-parte').textContent = `${esPersonal ? 'MISIÓN PERSONAL' : receta.nivel ? `MISIÓN ${receta.nivel}` : mundo.toUpperCase()} · ${(receta.concepto || mundo).toUpperCase()}`;
  $('#guia-texto').textContent = receta.chef?.analogia || receta.titulo;
  $('#guia').hidden = false;
  if (esProfesor) {
    $('#link-volver').setAttribute('href', 'profesor.html');
    $('#win-zona').setAttribute('href', 'profesor.html');
  }

  // ---- Sub-objetivos de la misión y pasos en el ticket ----
  // Cada sub-objetivo tiene una condición sobre el estado de la cocina; queda hecho en cuanto la cocina la
  // cumple en algún momento (aunque luego cambie). Los ocultos no salen en la comanda, pero la rata los usa.
  const subobjetivos: Subobjetivo[] = (receta as unknown as { subobjetivos?: Subobjetivo[] }).subobjetivos ?? [];
  const subHechos = new Set<string>();
  const valorEn = (e: Record<string, unknown>, ruta: string): unknown =>
    ruta.split('.').reduce<unknown>((o, k) => (o && typeof o === 'object' ? (o as Record<string, unknown>)[k] : undefined), e);
  const cumple = (cond: Condicion, e: Record<string, unknown>, objetivoOk: boolean): boolean => {
    if (cond === 'objetivo') return objetivoOk;
    if (Array.isArray(cond)) return cond.some((c) => cumple(c, e, objetivoOk));
    return Object.entries(cond).every(([ruta, esperado]) => {
      const v = valorEn(e, ruta);
      if (esperado && typeof esperado === 'object') {
        const x = esperado as { no?: unknown; min?: number };
        if ('no' in x) return v !== x.no;
        if (x.min !== undefined) return typeof v === 'number' && v >= x.min;
      }
      if (typeof esperado === 'boolean') return (v ?? false) === esperado;
      return v === esperado;
    });
  };
  const subVisibles = () => subobjetivos.filter((s) => !s.oculto);
  const stepsEl = $('#steps');
  const pintarTicket = (hecho: boolean) => {
    stepsEl.innerHTML = '';
    const visibles = subVisibles();
    if (visibles.length) {
      const actual = hecho ? null : visibles.find((s) => !subHechos.has(s.id));
      visibles.forEach((s) => {
        const ok = hecho || subHechos.has(s.id);
        const li = document.createElement('li');
        li.className = ok ? 'done' : s === actual ? 'current' : '';
        li.innerHTML = `<span class="box">${ok ? '[X]' : s === actual ? '[>]' : '[ ]'}</span><span class="t"></span><span class="h"></span>`;
        li.querySelector('.t')!.textContent = s.texto;
        li.querySelector('.h')!.textContent = s === actual && s.ayuda ? `› ${s.ayuda}` : '';
        stepsEl.appendChild(li);
      });
    } else {
      const li = document.createElement('li');
      li.className = hecho ? 'done' : 'current';
      li.innerHTML = `<span class="box">${hecho ? '[X]' : '[>]'}</span><span class="t"></span><span class="h"></span>`;
      li.querySelector('.t')!.textContent = receta.titulo;
      li.querySelector('.h')!.textContent = '› Escribe las órdenes en el chat';
      stepsEl.appendChild(li);
    }
    const stamp = $('#stamp');
    stamp.textContent = hecho ? '** SERVIDO **' : '** MARCHANDO **';
    stamp.classList.toggle('served', hecho);
  };
  pintarTicket(false);

  // ---- Conversación y Little JetMouse ----
  // Todo (explicación, respuestas del cocinero, errores, felicitaciones) va a la conversación del chat.
  // La rata no habla sola: solo habla en su bocadillo cuando ofrece o da una pista.
  const logEl = $('#log');
  type ClaseLog = 'you' | 'bot' | 'warn' | 'ok';
  const log = (text: string, cls: ClaseLog = 'bot') => {
    const d = document.createElement('div');
    d.className = cls;
    if (cls === 'you') {
      const s = document.createElement('span');
      s.className = 'txt';
      s.textContent = text;
      d.appendChild(s);
    } else d.textContent = text;
    logEl.appendChild(d);
    while (logEl.children.length > 120) logEl.firstChild?.remove();
    logEl.scrollTop = logEl.scrollHeight;
    return d;
  };
  const chefSay = (text: string, kind: 'intro' | 'hint' | 'ok' | 'err' = 'intro') =>
    log(text, kind === 'err' || kind === 'hint' ? 'warn' : kind === 'ok' ? 'ok' : 'bot');
  const rat = $('#rat');
  const ratBocadillo = $('#raton-bocadillo');
  const ratTexto = $('#raton-texto');
  const ratBotones = $('#raton-botones');
  let talkTimer = 0;
  const cerrarBocadillo = () => {
    ratBocadillo.hidden = true;
  };
  const mostrarBocadillo = (texto: string, botones: Array<[string, () => void]>) => {
    ratTexto.textContent = texto;
    ratBotones.innerHTML = '';
    for (const [etiqueta, accion] of botones) {
      const b = document.createElement('button');
      b.type = 'button';
      b.textContent = etiqueta;
      b.addEventListener('click', accion);
      ratBotones.appendChild(b);
    }
    ratBocadillo.hidden = false;
    rat.classList.add('talking');
    window.clearTimeout(talkTimer);
    talkTimer = window.setTimeout(() => rat.classList.remove('talking'), Math.min(4000, 700 + texto.length * 25));
  };

  log(`— Misión «${receta.titulo}» —`, 'warn');
  if (receta.chef?.explicacion) chefSay(receta.chef.explicacion, 'intro');
  log('Todo se hace escribiendo. Escribe «pista» si te atascas o «ayuda» para ver ejemplos.', 'bot');

  // ---- Logros: carteles de madera (los del prototipo; salen de uno en uno) ----
  const ACH: Record<string, [string, string]> = {
    primera: ['¡Manos a la obra!', 'Tu primera orden'],
    corta: ['Corte fino', 'Patatas en rodajas'],
    bate: ['Batidora humana', 'Huevos batidos'],
    fuego: ['¡Que arda!', 'Fuego encendido'],
    aceite: ['Oro líquido', 'Aceite de oliva a la sartén'],
    frie: ['Doradas perfectas', 'Patatas fritas en su punto'],
    huevos: ['Cuajada', 'El huevo ha cuajado'],
    vuelta: ['Vuelta y vuelta', 'Volteo sin desastres'],
    sirve: ['¡Que aproveche!', 'Tortilla servida'],
    remueve: ['Cuchara de palo', 'Removiste la sartén'],
    espera: ['Paciencia de chef', 'Supiste esperar'],
    baila: ['Chef bailongo', 'Un baile entre fogones'],
    saluda: ['Buenos modales', 'Saludaste al público'],
    frase: ['Pico de oro', 'Tres órdenes en una frase'],
    quemado: ['Huele a quemado', 'Casi se quema...'],
    expres: ['Chef exprés', 'Misión superada en menos de 3 minutos'],
    bucle: ['Primer bucle', 'Repetiste sin repetirte'],
    condicion: ['Primera condición', 'El cocinero decide'],
    funcion: ['Primera función', 'Una receta con nombre'],
    apaga: ['Sin quemar nada', 'Fuego apagado a tiempo'],
    racion1: ['Ración para Ana', 'Primer plato en la mesa'],
    racion2: ['Ración para Luis', 'Mesa servida'],
    deshacer: ['Máquina del tiempo', 'Deshiciste una orden'],
    nevera: ['Nevera cerrada', 'No se escapa el frío'],
    limpio: ['Fregona de oro', 'Limpiaste el suelo'],
    desastre: ['Aprendiendo a golpes', 'Tu primer desastre'],
    payaso: ['Payaso de cocina', '5 trucos distintos'],
    circo: ['El circo del chef', '12 trucos distintos'],
    estrella: ['Estrella del espectáculo', 'Todos los trucos'],
    vaso: ['Pulso firme', 'El vaso llega a la cazuela'],
    mision: ['¡Misión cumplida!', receta.titulo],
  };
  const signsEl = $('#signs');
  const gotAch = new Set<string>();
  const achQueue: string[] = [];
  let achBusy = false;
  const nextSign = () => {
    const id = achQueue.shift();
    if (!id) {
      achBusy = false;
      return;
    }
    achBusy = true;
    const el = document.createElement('div');
    el.className = 'sign';
    el.innerHTML = `<div class="chains"><i class="chain"></i><i class="chain"></i></div><div class="board"><small>LOGRO</small><strong></strong><span></span></div>`;
    el.querySelector('strong')!.textContent = ACH[id][0];
    el.querySelector('span')!.textContent = ACH[id][1];
    signsEl.appendChild(el);
    el.addEventListener('animationend', () => {
      el.remove();
      nextSign();
    });
  };
  const award = (id: string) => {
    if (gotAch.has(id) || !ACH[id]) return;
    gotAch.add(id);
    achQueue.push(id);
    log(`Logro: ${ACH[id][0]}`, 'warn');
    if (!achBusy) nextSign();
  };

  // ================= Three.js (escena del prototipo) =================
  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const stage = $('#stage');
  const renderer = new THREE.WebGLRenderer({ antialias: true });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = THREE.PCFSoftShadowMap;
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  stage.appendChild(renderer.domElement);

  const scene = new THREE.Scene();
  scene.background = new THREE.Color('#1d2333');
  const camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.1, 120);
  // Cámara alejada: se ve más alto (hasta ALTO_VISTA) sin mover el borde de arriba (BORDE_SUP), así que lo que se gana
  // es suelo por abajo, donde va el chat. La inclinación es la de siempre (5,5 hacia arriba por 44 hacia atrás = 2,5/20).
  const ANCHO_VISTA = 17.6, ALTO_VISTA = 10.4, BORDE_SUP = 6.3;
  const VIEW = { w: 14.6, camX: 0, cy: 2.1 };
  const colocarCamara = () => {
    camera.position.set(VIEW.camX, VIEW.cy + 5.5, 44);
    camera.lookAt(VIEW.camX, VIEW.cy, 0);
  };
  const resize = () => {
    const w = window.innerWidth;
    const h = window.innerHeight;
    renderer.setSize(w, h);
    let upp = Math.min(ANCHO_VISTA / w, ALTO_VISTA / h);
    upp = Math.max(upp, 7.6 / h);
    VIEW.w = w * upp;
    VIEW.cy = BORDE_SUP - (h * upp) / 2; // el borde de arriba se queda donde estaba; lo que sobra es suelo
    colocarCamara();
    camera.left = (-w / 2) * upp;
    camera.right = (w / 2) * upp;
    camera.top = (h / 2) * upp;
    camera.bottom = (-h / 2) * upp;
    camera.updateProjectionMatrix();
  };

  const canvasTex = (w: number, h: number, draw: (g: CanvasRenderingContext2D, w: number, h: number) => void) => {
    const c = document.createElement('canvas');
    c.width = w;
    c.height = h;
    draw(c.getContext('2d')!, w, h);
    const t = new THREE.CanvasTexture(c);
    t.colorSpace = THREE.SRGBColorSpace;
    t.anisotropy = 4;
    return t;
  };
  const rnd = (seed: number) => {
    let s = seed;
    return () => (s = (s * 16807) % 2147483647) / 2147483647;
  };

  const floorTex = canvasTex(256, 256, (g, w, _h) => {
    const s = w / 4;
    for (let y = 0; y < 4; y++) {
      for (let x = 0; x < 4; x++) {
        g.fillStyle = (x + y) % 2 ? '#e9e2cf' : '#41507a';
        g.fillRect(x * s, y * s, s, s);
      }
    }
  });
  floorTex.wrapS = floorTex.wrapT = THREE.RepeatWrapping;
  floorTex.repeat.set(30, 21); // mismo tamaño de baldosa en un suelo el doble de largo

  const wallTex = canvasTex(1400, 500, (g, w, h) => {
    g.fillStyle = '#f3ead6';
    g.fillRect(0, 0, w, h);
    const ty = h * 0.38;
    g.fillStyle = '#d9e6ee';
    g.fillRect(0, ty, w, h - ty);
    const s = 25;
    for (let y = ty; y < h; y += s) {
      for (let x = 0; x < w; x += s) {
        g.fillStyle = (x / s + (y - ty) / s) % 7 === 0 ? '#7fa6c9' : '#e4eef4';
        g.fillRect(x + 1, y + 1, s - 2, s - 2);
      }
    }
    g.fillStyle = '#5c7fa8';
    g.fillRect(0, ty - 5, w, 6);
  });

  const windowTex = canvasTex(256, 200, (g, w, h) => {
    g.fillStyle = '#ffffff';
    g.fillRect(0, 0, w, h);
    const sky = g.createLinearGradient(0, 12, 0, h - 12);
    sky.addColorStop(0, '#7cc4f2');
    sky.addColorStop(1, '#d8f0ff');
    g.fillStyle = sky;
    g.fillRect(12, 12, w - 24, h - 24);
    g.fillStyle = '#fff4b0';
    g.beginPath();
    g.arc(70, 60, 22, 0, Math.PI * 2);
    g.fill();
    g.fillStyle = '#fff';
    [
      [160, 50],
      [185, 58],
      [140, 60],
    ].forEach(([x, y]) => {
      g.beginPath();
      g.arc(x, y, 16, 0, Math.PI * 2);
      g.fill();
    });
    g.fillStyle = '#5aa36a';
    g.beginPath();
    g.ellipse(200, h - 30, 60, 36, 0, 0, Math.PI * 2);
    g.fill();
    g.fillStyle = '#ffffff';
    g.fillRect(w / 2 - 4, 12, 8, h - 24);
    g.fillRect(12, h / 2 - 4, w - 24, 8);
    g.fillStyle = '#e45b5b';
    g.fillRect(0, 0, 30, h);
    g.fillRect(w - 30, 0, 30, h);
  });

  const jarsTex = canvasTex(320, 120, (g, _w, _h) => {
    const h = _h;
    const jar = (x: number, ww: number, hh: number, col: string, label: string) => {
      g.fillStyle = 'rgba(255,255,255,.75)';
      g.fillRect(x, h - hh, ww, hh);
      g.fillStyle = col;
      g.fillRect(x + 4, h - hh * 0.7, ww - 8, hh * 0.7 - 4);
      g.fillStyle = '#8a5a35';
      g.fillRect(x - 2, h - hh - 8, ww + 4, 10);
      g.fillStyle = '#fffcf3';
      g.fillRect(x + 6, h - hh * 0.55, ww - 12, 18);
      g.fillStyle = '#273049';
      g.font = 'bold 11px monospace';
      g.textAlign = 'center';
      g.fillText(label, x + ww / 2, h - hh * 0.55 + 13);
    };
    jar(10, 60, 80, '#f4f1ea', 'SAL');
    jar(85, 70, 100, '#c9472f', 'PIMENTÓN');
    jar(170, 56, 70, '#e8c870', 'ARROZ');
    jar(240, 66, 90, '#6b4b2b', 'CAFÉ');
  });

  const cabinetTex = canvasTex(1880, 180, (g, w, h) => {
    g.fillStyle = '#5f9e8c';
    g.fillRect(0, 0, w, h);
    const dw = w / 15.6;
    for (let x = 0; x < w; x += dw) {
      g.strokeStyle = '#3f7466';
      g.lineWidth = 5;
      g.strokeRect(x + 6, 10, dw - 12, h - 20);
      g.fillStyle = '#e8d9a8';
      g.fillRect(x + dw / 2 - 14, 24, 28, 6);
    }
  });

  const ovenTex = canvasTex(240, 180, (g, w, h) => {
    g.fillStyle = '#d8dbe3';
    g.fillRect(0, 0, w, h);
    g.fillStyle = '#2a2f40';
    g.fillRect(20, 40, w - 40, h - 56);
    g.fillStyle = 'rgba(255,170,60,.18)';
    g.fillRect(30, 50, w - 60, h - 76);
    g.fillStyle = '#9aa0b0';
    g.fillRect(30, 26, w - 60, 6);
    g.fillStyle = '#444b60';
    for (let i = 0; i < 4; i++) {
      g.beginPath();
      g.arc(40 + i * 53, 14, 7, 0, Math.PI * 2);
      g.fill();
    }
  });

  const clothTex = canvasTex(128, 128, (g, w, h) => {
    g.fillStyle = '#fff';
    g.fillRect(0, 0, w, h);
    g.fillStyle = 'rgba(214,72,72,.75)';
    for (let i = 0; i < 8; i++) {
      g.fillRect(i * 16, 0, 8, h);
      g.fillRect(0, i * 16, w, 8);
    }
  });

  const std = (o: THREE.MeshStandardMaterialParameters) =>
    new THREE.MeshStandardMaterial(Object.assign({ roughness: 0.8, metalness: 0 }, o));
  const box = (w: number, h: number, d: number, mat: THREE.Material) => {
    const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), mat);
    m.castShadow = true;
    m.receiveShadow = true;
    return m;
  };
  const cyl = (rt: number, rb: number, h: number, mat: THREE.Material | THREE.Material[], seg = 24) => {
    const m = new THREE.Mesh(new THREE.CylinderGeometry(rt, rb, h, seg), mat);
    m.castShadow = true;
    m.receiveShadow = true;
    return m;
  };
  const flat = (tex: THREE.Texture, w: number, h: number, x: number, y: number, z: number, alpha = false) => {
    const m = new THREE.Mesh(
      new THREE.PlaneGeometry(w, h),
      std({ map: tex, transparent: alpha, alphaTest: alpha ? 0.5 : 0 }),
    );
    m.position.set(x, y, z);
    scene.add(m);
    return m;
  };
  const at = <T extends THREE.Object3D>(m: T, x: number, y: number, z: number): T => {
    m.position.set(x, y, z);
    scene.add(m);
    return m;
  };

  const COUNTER_Y = 0.96;
  // El suelo llega hasta casi la cámara (z ≈ 40) para cubrir la franja de abajo que se ve ahora.
  const floor = new THREE.Mesh(new THREE.PlaneGeometry(60, 42), std({ map: floorTex }));
  floor.rotation.x = -Math.PI / 2;
  floor.position.set(0, 0, 18.9);
  floor.receiveShadow = true;
  scene.add(floor);

  // ---- Decoración de la franja de suelo de abajo ----
  // Solo adorno: en la parte baja de la pantalla (z entre 19 y 25, lejos de donde camina el cocinero), a la izquierda
  // (a la derecha va el chat), pequeña, con colores apagados y sin sombras, para que no se confunda con nada del juego.
  // En pantallas muy anchas y bajas queda fuera de la vista, y no pasa nada.
  const decor = new THREE.Group();
  scene.add(decor);
  const apagado = (color: string) => std({ color, roughness: 0.95 });
  const sinSombra = <T extends THREE.Object3D>(o: T): T => {
    o.traverse((m) => {
      if ((m as THREE.Mesh).isMesh) {
        (m as THREE.Mesh).castShadow = false;
        (m as THREE.Mesh).receiveShadow = true;
      }
    });
    return o;
  };
  const ponDecor = <T extends THREE.Object3D>(o: T, x: number, y: number, z: number): T => {
    o.position.set(x, y, z);
    decor.add(sinSombra(o));
    return o;
  };
  // Planta en maceta
  const planta = new THREE.Group();
  planta.add(at(cyl(0.34, 0.25, 0.55, apagado('#b0664a')), 0, 0.275, 0));
  [[0, 0.85, 0, 0.38], [-0.22, 0.72, 0.08, 0.28], [0.24, 0.75, -0.05, 0.3], [0.05, 1.08, 0.04, 0.24]].forEach(([x, y, z, r]) => {
    const hoja = new THREE.Mesh(new THREE.SphereGeometry(r, 12, 10), apagado('#5f7f57'));
    hoja.position.set(x, y, z);
    planta.add(hoja);
  });
  planta.scale.setScalar(0.8);
  ponDecor(planta, -7.6, 0, 20);
  // Caja de madera con cebollas
  const caja = new THREE.Group();
  caja.add(at(box(0.95, 0.42, 0.62, apagado('#9a7350')), 0, 0.21, 0));
  [[-0.24, 0.05], [0.05, -0.1], [0.28, 0.1], [-0.02, 0.15]].forEach(([x, z]) => {
    const cebolla = new THREE.Mesh(new THREE.SphereGeometry(0.13, 10, 8), apagado('#c9a26b'));
    cebolla.position.set(x, 0.47, z);
    caja.add(cebolla);
  });
  ponDecor(caja, -3.4, 0, 22);
  // Saco de patatas
  const saco = new THREE.Group();
  saco.add(at(cyl(0.3, 0.38, 0.75, apagado('#a8916b'), 16), 0, 0.375, 0));
  saco.add(at(cyl(0.16, 0.3, 0.14, apagado('#97805c'), 16), 0, 0.82, 0));
  saco.scale.setScalar(0.85);
  ponDecor(saco, -6.2, 0, 23.5);
  // Taburete
  const taburete = new THREE.Group();
  taburete.add(at(cyl(0.3, 0.3, 0.07, apagado('#8a6a4a')), 0, 0.62, 0));
  [[-0.18, -0.18], [0.18, -0.18], [-0.18, 0.18], [0.18, 0.18]].forEach(([x, z]) => taburete.add(at(box(0.05, 0.6, 0.05, apagado('#6f533a')), x, 0.3, z)));
  ponDecor(taburete, -4.9, 0, 19.5);

  wallTex.wrapS = THREE.RepeatWrapping;
  wallTex.repeat.set(60 / 14, 1);
  const wall = flat(wallTex, 60, 5, 0, 2.5, -2);
  wall.receiveShadow = true;
  const upperWall = new THREE.Mesh(new THREE.PlaneGeometry(60, 16), std({ color: '#f3ead6' }));
  upperWall.position.set(0, 13, -2);
  scene.add(upperWall);
  at(box(60, 0.14, 0.12, std({ color: '#d8c9a6' })), 0, 5.0, -1.95);

  // Muebles
  at(box(9.4, 0.9, 0.8, std({ map: cabinetTex })), 0, 0.45, -1.6);
  at(box(9.5, 0.06, 0.86, std({ color: '#efe9dc', roughness: 0.4 })), 0, 0.93, -1.6);
  at(box(1.2, 0.9, 0.82, std({ map: ovenTex })), 1.4, 0.45, -1.59);
  at(box(1.2, 0.02, 0.8, std({ color: '#20242f', roughness: 0.3 })), 1.4, 0.965, -1.6);
  at(box(0.9, 0.02, 0.55, std({ color: '#9aa3b5', metalness: 0.6, roughness: 0.3 })), 3.0, 0.965, -1.6);
  const tap = at(cyl(0.035, 0.035, 0.5, std({ color: '#b9c0cf', metalness: 0.7, roughness: 0.3 }), 10), 3.0, 1.2, -1.9);
  at(box(0.06, 0.06, 0.3, tap.material as THREE.Material), 3.0, 1.43, -1.78);
  const plateMat = std({ color: '#ffffff', roughness: 0.35 });
  at(box(2.1, 0.95, 0.5, std({ color: '#5f9e8c' })), 3.65, 3.45, -1.75);
  const hood = at(cyl(0.25, 0.75, 0.6, std({ color: '#c4cad6', metalness: 0.5, roughness: 0.35 }), 4), 1.4, 3.1, -1.65);
  hood.rotation.y = Math.PI / 4;
  hood.scale.z = 0.6;
  at(box(0.4, 1.4, 0.3, hood.material as THREE.Material), 1.4, 4.1, -1.8);
  at(box(2.0, 0.06, 0.32, std({ color: '#8a5a35' })), -1.4, 2.25, -1.84);
  flat(jarsTex, 1.9, 0.72, -1.4, 2.64, -1.8, true);
  flat(windowTex, 1.9, 1.5, -3.7, 2.6, -1.98);

  // Nevera
  const fridgeMat = std({ color: '#f2f0ea', roughness: 0.4 });
  at(box(1.1, 2.3, 0.82, fridgeMat), -5.8, 1.15, -1.58);
  const fridgeDoor = new THREE.Group();
  fridgeDoor.position.set(-6.35, 0, -1.15);
  scene.add(fridgeDoor);
  const fd = box(1.1, 1.45, 0.06, fridgeMat);
  fd.position.set(0.55, 1.5, 0);
  fridgeDoor.add(fd);
  const fd2 = box(1.1, 0.78, 0.06, fridgeMat);
  fd2.position.set(-5.8, 0.4, -1.15);
  scene.add(fd2);
  const fridgeLight = new THREE.PointLight('#e8f4ff', 0, 2.5);
  fridgeLight.position.set(-5.8, 1.5, -1.0);
  scene.add(fridgeLight);

  // Cesta, tabla, mesa
  at(cyl(0.32, 0.26, 0.2, std({ color: '#b07a45', roughness: 0.95 }), 16), -3.95, COUNTER_Y + 0.1, -1.55);
  at(box(0.7, 0.04, 0.45, std({ color: '#c89a62' })), -1.7, COUNTER_Y + 0.02, -1.55);
  const wood = std({ color: '#8a5a35' });
  at(box(1.25, 0.06, 1.1, std({ map: clothTex })), 6.15, 0.78, 0.5);
  [
    [-0.5, -0.42],
    [0.5, -0.42],
    [-0.5, 0.42],
    [0.5, 0.42],
  ].forEach(([dx, dz]) => at(box(0.07, 0.76, 0.07, wood), 6.15 + dx, 0.38, 0.5 + dz));

  // Sartén, llamas y contenidos
  const pan = new THREE.Group();
  pan.position.set(1.4, COUNTER_Y + 0.02, -1.5);
  scene.add(pan);
  const panBody = cyl(0.4, 0.34, 0.1, std({ color: '#2b2f3a', metalness: 0.5, roughness: 0.4 }));
  panBody.position.y = 0.05;
  pan.add(panBody);
  const panHandle = box(0.55, 0.05, 0.08, std({ color: '#1a1d24' }));
  panHandle.position.set(0.66, 0.08, 0);
  pan.add(panHandle);
  const flames = new THREE.Mesh(new THREE.TorusGeometry(0.3, 0.035, 6, 24), new THREE.MeshBasicMaterial({ color: '#ff9a2e' }));
  flames.rotation.x = Math.PI / 2;
  flames.position.set(1.4, COUNTER_Y + 0.02, -1.5);
  scene.add(flames);
  const flamesInner = new THREE.Mesh(
    new THREE.TorusGeometry(0.2, 0.025, 6, 20),
    new THREE.MeshBasicMaterial({ color: '#5aa8ff' }),
  );
  flamesInner.rotation.x = Math.PI / 2;
  flamesInner.position.copy(flames.position);
  scene.add(flamesInner);
  const fireLight = new THREE.PointLight('#ff9a3c', 0, 4, 2);
  fireLight.position.set(1.4, 1.3, -1.0);
  scene.add(fireLight);

  const oilDisc = cyl(
    0.33,
    0.33,
    0.012,
    new THREE.MeshStandardMaterial({ color: '#e2b32c', transparent: true, opacity: 0.75, roughness: 0.1 }),
  );
  oilDisc.position.y = 0.105;
  pan.add(oilDisc);
  const potatoMat = std({ color: '#f2dc8a' });
  const fryBits = new THREE.Group();
  pan.add(fryBits);
  {
    const r = rnd(5);
    for (let i = 0; i < 12; i++) {
      const c = box(0.08, 0.06, 0.08, potatoMat);
      const a = r() * Math.PI * 2;
      const d = r() * 0.26;
      c.position.set(Math.cos(a) * d, 0.13, Math.sin(a) * d);
      c.rotation.y = r() * 3;
      fryBits.add(c);
    }
  }
  const tortilla = new THREE.Group();
  pan.add(tortilla);
  const eggMat = std({ color: '#ffe680', roughness: 0.7 });
  const tortillaTopMat = std({ color: '#ffe680', roughness: 0.7 });
  const eggDisc = cyl(0.33, 0.33, 0.08, [eggMat, tortillaTopMat, eggMat]);
  tortilla.add(eggDisc);
  tortilla.position.y = 0.14;

  // Luces
  scene.add(new THREE.HemisphereLight('#dfeaff', '#6a5038', 0.8));
  const sun = new THREE.DirectionalLight('#fff1d2', 0.85);
  sun.position.set(-6, 9, 7);
  sun.castShadow = true;
  sun.shadow.mapSize.set(2048, 1024);
  Object.assign(sun.shadow.camera, { left: -8, right: 8, top: 6, bottom: -2 });
  scene.add(sun);

  // Estaciones
  const STATIONS: Record<string, { x: number; sx: number; sy: number; sz: number }> = {
    nevera: { x: -5.6, sx: -5.8, sy: 1.12, sz: -1.02 },
    despensa: { x: -3.7, sx: -3.7, sy: COUNTER_Y, sz: -1.55 },
    encimera: { x: -1.4, sx: -1.45, sy: COUNTER_Y, sz: -1.55 },
    fogon: { x: 1.2, sx: 0.3, sy: COUNTER_Y, sz: -1.55 },
    armario: { x: 3.6, sx: 3.9, sy: COUNTER_Y + 0.11, sz: -1.55 },
    mesa: { x: 5.0, sx: 6.15, sy: 0.81, sz: 0.5 },
  };
  const STAND_Z = -0.72;

  // Ingredientes
  interface Item3D {
    id: string;
    mesh: THREE.Group;
    dx: number;
    /** Altura y fondo extra sobre su mueble (p. ej. el cuchillo encima de la tabla de cortar). */
    dy?: number;
    dz?: number;
    tort?: THREE.Mesh;
  }
  const I: Record<string, Item3D> = {};

  const patataMesh = new THREE.Group();
  const whole = new THREE.Group();
  const cut = new THREE.Group();
  [
    [0, 0.1, 0],
    [0.12, 0.1, 0.06],
    [-0.1, 0.1, 0.07],
    [0.03, 0.2, 0.02],
  ].forEach(([x, y, z]) => {
    const p = new THREE.Mesh(new THREE.SphereGeometry(0.1, 10, 8), std({ color: '#a8743f' }));
    p.scale.set(1.2, 0.85, 1);
    p.position.set(x, y, z);
    whole.add(p);
  });
  {
    const r = rnd(9);
    for (let i = 0; i < 14; i++) {
      const c = new THREE.Mesh(new THREE.BoxGeometry(0.07, 0.05, 0.07), potatoMat);
      c.position.set((r() - 0.5) * 0.4, 0.03, (r() - 0.5) * 0.25);
      c.rotation.y = r() * 3;
      cut.add(c);
    }
  }
  patataMesh.add(whole, cut);
  I.patatas = { id: 'patatas', mesh: patataMesh, dx: -0.25 };

  const huevoMesh = new THREE.Group();
  const carton = box(0.42, 0.1, 0.24, std({ color: '#b8ad98' }));
  carton.position.y = 0.05;
  huevoMesh.add(carton);
  [
    [-0.13, -0.05],
    [0, -0.05],
    [0.13, -0.05],
    [-0.13, 0.06],
    [0, 0.06],
  ].forEach(([x, z]) => {
    const e = new THREE.Mesh(new THREE.SphereGeometry(0.055, 10, 8), std({ color: '#fbf3e4' }));
    e.scale.y = 1.3;
    e.position.set(x, 0.12, z);
    huevoMesh.add(e);
  });
  I.huevos = { id: 'huevos', mesh: huevoMesh, dx: 0.1 };

  const cuencoMesh = new THREE.Group();
  const bowl = cyl(0.22, 0.14, 0.16, std({ color: '#ffffff', roughness: 0.35 }));
  bowl.position.y = 0.08;
  cuencoMesh.add(bowl);
  const bowlIn = cyl(0.19, 0.19, 0.01, std({ color: '#d9dde8' }));
  bowlIn.position.y = 0.161;
  cuencoMesh.add(bowlIn);
  const beaten = cyl(0.19, 0.19, 0.012, std({ color: '#ffd23f', roughness: 0.4 }));
  beaten.position.y = 0.165;
  cuencoMesh.add(beaten);
  I.cuenco = { id: 'cuenco', mesh: cuencoMesh, dx: 0.38 };

  const aceiteMesh = new THREE.Group();
  const bottle = cyl(
    0.08,
    0.09,
    0.36,
    new THREE.MeshStandardMaterial({ color: '#9fb23a', transparent: true, opacity: 0.85, roughness: 0.15 }),
  );
  bottle.position.y = 0.18;
  aceiteMesh.add(bottle);
  const neck = cyl(0.035, 0.05, 0.12, bottle.material);
  neck.position.y = 0.42;
  aceiteMesh.add(neck);
  const cap = cyl(0.04, 0.04, 0.05, std({ color: '#2f5d3a' }));
  cap.position.y = 0.5;
  aceiteMesh.add(cap);
  I.aceite = { id: 'aceite', mesh: aceiteMesh, dx: 0.3 };

  const mangoMat = std({ color: '#3a2a1e', roughness: 0.7 });
  const cuchilloMesh = new THREE.Group();
  {
    // De canto (la hoja vertical): con la cámara casi de frente se ve como un cuchillo y no como una raya.
    const hoja = box(0.3, 0.07, 0.012, std({ color: '#c9ced8', metalness: 0.6, roughness: 0.3 }));
    hoja.position.set(0.1, 0.045, 0);
    const filo = box(0.3, 0.012, 0.014, std({ color: '#eef1f6', metalness: 0.8, roughness: 0.2 }));
    filo.position.set(0.1, 0.012, 0);
    const mango = box(0.15, 0.05, 0.04, mangoMat);
    mango.position.set(-0.125, 0.045, 0);
    cuchilloMesh.add(hoja, filo, mango);
    cuchilloMesh.scale.setScalar(1.3);
  }
  // Empieza encima de la tabla de cortar (encimera), por delante de donde se dejan las patatas.
  I.cuchillo = { id: 'cuchillo', mesh: cuchilloMesh, dx: -0.08, dy: 0.04, dz: 0.13 };
  const saleroMesh = new THREE.Group();
  {
    const cuerpo = cyl(0.06, 0.07, 0.2, std({ color: '#f4f4f0', roughness: 0.4 }));
    cuerpo.position.y = 0.1;
    const tapa = cyl(0.055, 0.06, 0.06, std({ color: '#d6302a', metalness: 0.3, roughness: 0.4 }));
    tapa.position.y = 0.23;
    saleroMesh.add(cuerpo, tapa);
  }
  I.sal = { id: 'sal', mesh: saleroMesh, dx: 0.05 };

  (['plato', 'plato2'] as const).forEach((id) => {
    const g = new THREE.Group();
    const pl = cyl(0.3, 0.26, 0.03, plateMat);
    pl.position.y = 0.015;
    g.add(pl);
    const tort = cyl(0.27, 0.27, 0.08, std({ color: '#e8b04a', roughness: 0.7 }));
    tort.position.y = 0.07;
    tort.scale.x = 0.55;
    g.add(tort);
    I[id] = { id, mesh: g, dx: 0, tort };
  });

  // Props del mundo vaso (visibles solo si mundo === 'vaso')
  const vasoGroup = new THREE.Group();
  const vasoGlass = cyl(
    0.22,
    0.18,
    0.55,
    new THREE.MeshStandardMaterial({ color: '#d8f0ff', transparent: true, opacity: 0.55, roughness: 0.1 }),
  );
  vasoGlass.position.y = 0.275;
  vasoGroup.add(vasoGlass);
  const vasoAgua = cyl(0.19, 0.16, 0.5, new THREE.MeshStandardMaterial({ color: '#4ea8de', transparent: true, opacity: 0.8 }));
  vasoAgua.position.y = 0.25;
  vasoGroup.add(vasoAgua);
  scene.add(vasoGroup);

  const cazuelaGroup = new THREE.Group();
  cazuelaGroup.position.set(1.4, COUNTER_Y, -1.5);
  const cazBody = cyl(0.45, 0.4, 0.38, std({ color: '#6b7280', metalness: 0.5, roughness: 0.35 }));
  cazBody.position.y = 0.19;
  cazuelaGroup.add(cazBody);
  const cazAgua = cyl(0.41, 0.38, 0.34, new THREE.MeshStandardMaterial({ color: '#4ea8de', transparent: true, opacity: 0.82 }));
  cazAgua.position.y = 0.17;
  cazuelaGroup.add(cazAgua);
  scene.add(cazuelaGroup);

  vasoGroup.visible = mundo === 'vaso';
  cazuelaGroup.visible = mundo === 'vaso';
  pan.visible = mundo === 'tortilla';
  flames.visible = false;
  flamesInner.visible = false;

  // Personaje (cocinero)
  const hero = new THREE.Group();
  hero.rotation.order = 'YXZ';
  scene.add(hero);
  const skin = std({ color: '#f0c39c' });
  const shirt = std({ color: '#74e6c9' });
  const pants = std({ color: '#33407a' });
  const dark = std({ color: '#141a2e' });
  const apronMat = std({ color: '#fffcf3' });
  const limb = (w: number, h: number, d: number, mat: THREE.Material, px: number, py: number) => {
    const pivot = new THREE.Group();
    pivot.position.set(px, py, 0);
    const m = box(w, h, d, mat);
    m.position.y = -h / 2;
    pivot.add(m);
    hero.add(pivot);
    return pivot;
  };
  const legL = limb(0.22, 0.7, 0.24, pants, -0.15, 0.7);
  const legR = limb(0.22, 0.7, 0.24, pants, 0.15, 0.7);
  const torso = box(0.62, 0.72, 0.4, shirt);
  torso.position.y = 1.06;
  hero.add(torso);
  const apron = box(0.5, 0.75, 0.02, apronMat);
  apron.position.set(0, 0.92, 0.21);
  hero.add(apron);
  const armL = limb(0.18, 0.62, 0.2, shirt, -0.41, 1.38);
  const armR = limb(0.18, 0.62, 0.2, shirt, 0.41, 1.38);
  const head = new THREE.Group();
  head.position.y = 1.7;
  hero.add(head);
  head.add(box(0.52, 0.5, 0.48, skin));
  [-0.12, 0.12].forEach((x) => {
    const e = box(0.07, 0.1, 0.02, dark);
    e.position.set(x, 0.02, 0.245);
    e.castShadow = false;
    head.add(e);
  });
  const hat = new THREE.Group();
  head.add(hat);
  const hatBand = cyl(0.27, 0.27, 0.12, apronMat, 16);
  hatBand.position.y = 0.3;
  hat.add(hatBand);
  const hatTop = new THREE.Mesh(new THREE.SphereGeometry(0.33, 16, 10), apronMat);
  hatTop.scale.y = 0.7;
  hatTop.position.y = 0.48;
  hatTop.castShadow = true;
  hat.add(hatTop);
  const hand = new THREE.Group();
  hand.position.set(0, 1.0, 0.42);
  hero.add(hand);

  // ================= Estado visual y animaciones (como el prototipo) =================
  // El simulador dice cómo queda la cocina después de cada paso; aquí se anima el camino: andar a la
  // velocidad del prototipo, gestos de cada acción, la sartén cocinándose en tiempo real, vapor y medidor.
  const P = {
    x: -4.6, y: 0, z: 0.2, fx: 1, fz: 0, angle: Math.PI / 2, walking: false, posing: false, spinning: false,
    airborne: false, walkPhase: 0, carrying: false, rotX: 0, rotZ: 0, lift: 0, sx: 1, sy: 1, pivot: 0, bob: 0,
  };
  const LIMITS = { x0: -6.3, x1: 5.15 };
  const VELOCIDAD_ANDAR = 2.4; // unidades por segundo, como el prototipo
  const SEGUNDOS_POR_TIC = 1; // «espera 3» dura 3 segundos de verdad, como en el prototipo
  const DUR = reduceMotion ? 0.25 : 1; // factor de duración de los gestos
  let fridgeOpen = false;
  let fridgeT = 0; // nevera entreabierta por un truco
  let fridgeAng = 0;
  let fireOn = false;
  const setFacing = (dx: number, dz: number) => {
    const l = Math.hypot(dx, dz) || 1;
    P.fx = dx / l;
    P.fz = dz / l;
  };

  const bubble = $('#bubble');
  let bubbleTimer = 0;
  const sayBubble = (txt: string) => {
    bubble.textContent = txt;
    bubble.hidden = false;
    bubbleTimer = 2.4 + txt.length * 0.035;
  };

  // Vapor (y nubecillas de los trucos)
  const steam: THREE.Mesh[] = [];
  const steamMat = new THREE.MeshBasicMaterial({ color: '#ffffff', transparent: true, opacity: 0.5, depthWrite: false });
  for (let i = 0; i < 14; i++) {
    const s = new THREE.Mesh(new THREE.SphereGeometry(0.07, 8, 8), steamMat.clone());
    s.visible = false;
    s.userData.life = 0;
    scene.add(s);
    steam.push(s);
  }
  let steamT = 0;
  const puff = (x: number, y: number, z: number, n: number) => {
    for (let i = 0; i < n; i++) {
      const s = steam.find((m) => !m.visible);
      if (!s) return;
      s.visible = true;
      s.userData.life = 0.2 * Math.random();
      s.position.set(x + (Math.random() - 0.5) * 0.3, y + (Math.random() - 0.5) * 0.2, z + (Math.random() - 0.5) * 0.3);
    }
  };

  const sueloX: Record<string, number> = {}; // dónde cayó cada cosa al suelo
  const placeItem = (item: Item3D, pos: string | undefined, idxMesa = 0) => {
    if (pos === 'manos') {
      hand.add(item.mesh);
      item.mesh.position.set(0, -0.06, 0);
      item.mesh.rotation.set(0, 0, 0);
      item.mesh.visible = true;
      delete sueloX[item.id];
      return;
    }
    scene.add(item.mesh);
    if (!pos || pos === 'usado' || pos === 'sarten') {
      item.mesh.visible = false;
      return;
    }
    if (pos === 'suelo') {
      if (sueloX[item.id] === undefined) sueloX[item.id] = P.x + P.fx * 0.3;
      item.mesh.position.set(sueloX[item.id], 0.02, 0.25);
      item.mesh.visible = true;
      return;
    }
    delete sueloX[item.id];
    const S = STATIONS[pos];
    if (!S) {
      item.mesh.visible = false;
      return;
    }
    const dx = pos === 'mesa' ? (idxMesa === 0 ? -0.28 : 0.3) : pos === 'armario' ? 0 : item.dx;
    const dy = (pos === 'armario' && item.id === 'plato2' ? 0.035 : 0) + (pos === 'encimera' ? item.dy ?? 0 : 0);
    const dz = pos === 'encimera' ? item.dz ?? 0 : 0;
    item.mesh.position.set(S.sx + dx, S.sy + dy, S.sz + dz);
    item.mesh.rotation.set(0, 0, 0);
    item.mesh.visible = pos === 'nevera' ? fridgeOpen : true;
  };

  // La sartén: lo que se ve se calcula con números que avanzan poco a poco (tics del simulador → segundos)
  interface Vista {
    cp: number;
    cuaj: number;
    cv: number;
    volteada: boolean;
    quemada: boolean;
    rota: boolean;
    patatas: boolean;
    huevo: boolean;
  }
  const vistaDe = (c: CocinaEstado): Vista => {
    const s = c.sarten || {};
    return {
      cp: s.coccionPatatas ?? 0, cuaj: s.cuajado ?? 0, cv: s.coccionVuelta ?? 0, volteada: Boolean(s.volteada),
      quemada: Boolean(s.quemada), rota: Boolean(s.rota), patatas: Boolean(s.patatas), huevo: Boolean(s.huevo),
    };
  };
  let vista: Vista = vistaDe({});
  let trans: { de: Vista; a: Vista; t: number; dur: number } | null = null;
  const C = (h: string) => new THREE.Color(h);
  const pintarSarten = (v: Vista) => {
    if (v.quemada) {
      potatoMat.color.set('#1f1916');
      eggMat.color.set('#2a2018');
      tortillaTopMat.color.set('#1d1510');
      return;
    }
    const fr = Math.min(1, v.cp / 6);
    potatoMat.color.lerpColors(C('#f2dc8a'), C('#e3a640'), fr);
    if (v.cp > 6) potatoMat.color.lerp(C('#6b3d1a'), Math.min(1, (v.cp - 6) / 6));
    if (!v.volteada) {
      eggMat.color.lerpColors(C('#ffe680'), C('#e8b04a'), Math.min(1, v.cuaj / 4));
      tortillaTopMat.color.lerpColors(C('#fff09a'), C('#ffe27a'), Math.min(1, v.cuaj / 4));
      if (v.cuaj > 4) eggMat.color.lerp(C('#6b3d1a'), Math.min(1, (v.cuaj - 4) / 8));
    } else {
      // la cara de abajo (dorada) pasa a estar arriba
      tortillaTopMat.color.set(v.rota ? '#d98c3a' : '#e8b04a');
      eggMat.color.lerpColors(C('#ffe680'), C('#e8b04a'), Math.min(1, v.cv / 3));
      if (v.cv > 3) tortillaTopMat.color.lerp(C('#6b3d1a'), Math.min(1, (v.cv - 3) / 8));
    }
  };
  const meter = $('#meter');
  const meterInfo = (): [string, number] | null => {
    if (vista.quemada || !vista.patatas) return null;
    if (!vista.huevo && vista.cp < 6) return ['Friendo patatas', vista.cp / 6];
    if (vista.huevo && !vista.volteada && vista.cuaj < 4) return ['Cuajando por abajo', vista.cuaj / 4];
    if (vista.volteada && vista.cv < 3) return ['Cuajando por arriba', vista.cv / 3];
    return null;
  };

  // Charcos: grandes en profundidad para que se vean con la cámara casi de canto (como el prototipo)
  const puddlesGroup = new THREE.Group();
  scene.add(puddlesGroup);
  const pintarCharcos = (charcos: { tipo: string; lugar: string }[]) => {
    puddlesGroup.clear();
    charcos.forEach((ch, i) => {
      const st = STATIONS[ch.lugar];
      const m = new THREE.Mesh(
        new THREE.CircleGeometry(0.42, 28),
        new THREE.MeshStandardMaterial({
          color: ({ aceite: '#c98f00', huevo: '#ffd23a', huevos: '#ffd23a', sal: '#f6f6f2' } as Record<string, string>)[ch.tipo] || '#ffd23a',
          transparent: true, opacity: ch.tipo === 'aceite' ? 0.88 : 0.97, roughness: 0.08, metalness: 0.15,
        }),
      );
      m.rotation.x = -Math.PI / 2;
      m.scale.set(1.7, 2.6, 1);
      m.position.set(st ? st.x : P.x, 0.015 + i * 0.002, 0.15);
      m.receiveShadow = true;
      if (ch.tipo === 'huevo' || ch.tipo === 'huevos') {
        const y = new THREE.Mesh(new THREE.CircleGeometry(0.12, 18), std({ color: '#ffae1a', roughness: 0.3 }));
        y.position.set(0.08, 0.05, 0.004);
        m.add(y);
      }
      puddlesGroup.add(m);
    });
  };

  /** Pone la cocina como dice el estado. `suave`: la sartén se cocina poco a poco en `dur` segundos. */
  const aplicarEstadoTortilla = (c: CocinaEstado, suave = 0) => {
    fridgeOpen = Boolean(c.neveraAbierta);
    fireOn = Boolean(c.fuegoEncendido);
    flames.visible = flamesInner.visible = fireOn;
    P.carrying = Boolean(c.cocinero?.manos && c.cocinero.manos !== 'nada');

    whole.visible = !c.patatas?.cortadas;
    cut.visible = Boolean(c.patatas?.cortadas);
    beaten.visible = Boolean(c.cuenco?.batido);

    if (I.plato.tort) I.plato.tort.visible = Boolean(c.plato?.racion);
    if (I.plato2.tort) I.plato2.tort.visible = Boolean(c.plato2?.racion);
    [I.plato, I.plato2].forEach((p) => p.tort && (p.tort.material as THREE.MeshStandardMaterial).color.copy(tortillaTopMat.color));

    let mesaCount = 0;
    (['patatas', 'huevos', 'cuenco', 'aceite', 'plato', 'plato2', 'cuchillo', 'sal'] as const).forEach((id) => {
      const pos = c[id]?.posicion;
      const idxMesa = pos === 'mesa' ? mesaCount++ : 0;
      placeItem(I[id], pos, idxMesa);
    });

    const s = c.sarten || {};
    oilDisc.visible = Boolean(s.aceite && !s.huevo);
    fryBits.visible = Boolean(s.patatas && !s.huevo);
    tortilla.visible = Boolean(s.huevo && (s.racionesSacadas ?? 0) < 2);
    tortilla.scale.x = (s.racionesSacadas ?? 0) >= 1 ? 0.55 : 1;
    tortilla.rotation.set(0, 0, s.rota ? 0.22 : 0);
    tortilla.position.y = 0.14;

    const nueva = vistaDe(c);
    if (suave > 0 && !reduceMotion) trans = { de: { ...vista }, a: nueva, t: 0, dur: suave };
    else {
      trans = null;
      vista = nueva;
      pintarSarten(vista);
    }
    pintarCharcos(c.charcos || []);
  };

  const aplicarEstadoVaso = (v: VasoEstado) => {
    (['patatas', 'huevos', 'cuenco', 'aceite', 'plato', 'plato2', 'cuchillo', 'sal'] as const).forEach((id) => {
      I[id].mesh.visible = false;
    });
    P.carrying = v.mano?.sujeta === 'vaso';

    const vasoMl = v.vaso?.ml ?? 0;
    const cazMl = v.cazuela?.ml ?? 0;
    vasoAgua.visible = vasoMl > 0;
    vasoAgua.scale.y = Math.max(0.05, Math.min(1, vasoMl / 300));
    vasoAgua.position.y = 0.02 + 0.24 * vasoAgua.scale.y;

    cazAgua.visible = cazMl > 0;
    cazAgua.scale.y = Math.max(0.05, Math.min(1, cazMl / 300));
    cazAgua.position.y = 0.02 + 0.16 * cazAgua.scale.y;

    if (v.vaso?.posicion === 'mano') {
      vasoGroup.position.set(P.x, v.mano?.levantada ? 1.55 : 1.05, -1.25);
      vasoGroup.rotation.z = v.mano?.inclinada ? -0.95 : 0;
    } else if (v.vaso?.posicion === 'suelo') {
      vasoGroup.position.set(P.x, 0.05, -0.3);
      vasoGroup.rotation.z = 1.45;
    } else {
      vasoGroup.position.set(-0.8, COUNTER_Y, -1.5);
      vasoGroup.rotation.z = 0;
    }
  };
  const X_VASO: Record<string, number> = { reposo: -2.2, mesa: -0.8, vaso: -0.8, cazuela: 1.4 };
  const colocarVaso = (v: VasoEstado) => {
    P.x = X_VASO[v.mano?.posicion || 'reposo'] ?? -1.5;
    P.z = STAND_Z;
    setFacing(0, -1);
  };

  // ---- Animaciones: una a la vez; cada una devuelve true cuando acaba ----
  type Anim = (dt: number) => boolean;
  let anim: Anim | null = null;
  let animFin: (() => void) | null = null;
  const reproducir = (a: Anim) =>
    new Promise<void>((resolve) => {
      if (animFin) animFin();
      anim = a;
      animFin = resolve;
    });
  const timed = (dur: number, onFrame?: (t: number, dt: number) => void, onEnd?: () => void): Anim => {
    let t = 0;
    const d = dur * DUR;
    return (dt) => {
      t += dt;
      onFrame?.((t / d) * dur, dt);
      if (t >= d) {
        onEnd?.();
        return true;
      }
      return false;
    };
  };
  const resetPose = () => {
    Object.assign(P, { rotX: 0, rotZ: 0, lift: 0, sx: 1, sy: 1, pivot: 0, bob: 0, y: 0, airborne: false });
    head.rotation.set(0, 0, 0);
    hat.position.set(0, 0, 0);
    hat.rotation.set(0, 0, 0);
    hand.rotation.z = 0;
    legL.rotation.z = legR.rotation.z = 0;
  };
  const walkTo = (tx: number, tz: number): Anim => (dt) => {
    const dx = tx - P.x;
    const dz = tz - P.z;
    const d = Math.hypot(dx, dz);
    if (d < 0.02) {
      P.x = tx;
      P.z = tz;
      setFacing(0, -1);
      return true;
    }
    const step = Math.min(reduceMotion ? d : VELOCIDAD_ANDAR * dt, d);
    setFacing(dx, dz);
    P.x += (dx / d) * step;
    P.z += (dz / d) * step;
    P.walking = true;
    P.walkPhase += dt * VELOCIDAD_ANDAR * 4.2;
    return false;
  };
  // gestos del prototipo
  const reach = (cb: () => void, dur = 0.5): Anim => {
    let fired = false;
    return timed(dur, (t) => {
      P.posing = true;
      const k = Math.sin(Math.min(1, t / dur) * Math.PI);
      armL.rotation.x = armR.rotation.x = -0.9 - 0.6 * k;
      if (!fired && t > dur * 0.5) {
        fired = true;
        cb();
      }
    }, () => {
      if (!fired) cb();
    });
  };
  const chop = (dur: number, cb: () => void): Anim =>
    timed(dur, (t) => {
      P.posing = true;
      armL.rotation.x = -1.1;
      armR.rotation.x = -1.6 + Math.abs(Math.sin(t * 14)) * 0.7;
    }, cb);
  const whisk = (dur: number, cb: () => void): Anim =>
    timed(dur, (t) => {
      P.posing = true;
      armL.rotation.x = -1.1;
      armR.rotation.x = -1.2 + Math.sin(t * 16) * 0.25;
      armR.rotation.z = Math.cos(t * 16) * 0.3;
    }, cb);
  const pourAnim = (dur: number, cb: () => void): Anim => {
    let fired = false;
    return timed(dur, (t) => {
      P.posing = true;
      armL.rotation.x = armR.rotation.x = -1.4;
      hand.rotation.z = -Math.sin(Math.min(1, t / dur) * Math.PI) * 1.2;
      if (!fired && t > dur * 0.45) {
        fired = true;
        cb();
      }
    }, () => {
      hand.rotation.z = 0;
      if (!fired) cb();
    });
  };
  const flip = (cb: () => void): Anim =>
    timed(1.3, (t) => {
      P.posing = true;
      armL.rotation.x = armR.rotation.x = -1.5;
      const k = Math.min(1, t / 1.1);
      tortilla.position.y = 0.14 + Math.sin(k * Math.PI) * 0.9;
      tortilla.rotation.x = k * Math.PI;
    }, () => {
      tortilla.rotation.x = 0;
      tortilla.position.y = 0.14;
      cb();
    });
  const jump = (): Anim => {
    let t = 0;
    return (dt) => {
      P.airborne = true;
      t = Math.min(1, t + dt / 0.6);
      P.y = Math.sin(Math.PI * t) * 0.9;
      if (t >= 1) {
        P.airborne = false;
        P.y = 0;
        return true;
      }
      return false;
    };
  };
  const dance = (): Anim =>
    timed(2.4, (t) => {
      P.posing = true;
      P.spinning = true;
      P.angle += 0.12;
      armL.rotation.z = 2.4 + Math.sin(t * 10) * 0.4;
      armR.rotation.z = -2.4 - Math.sin(t * 10) * 0.4;
      armL.rotation.x = armR.rotation.x = 0;
      legL.rotation.x = Math.sin(t * 12) * 0.4;
      legR.rotation.x = -Math.sin(t * 12) * 0.4;
      P.bob = Math.abs(Math.sin(t * 8)) * 0.15;
    }, () => {
      P.bob = 0;
      setFacing(0, 1);
    });
  const wave = (): Anim => {
    setFacing(0, 1);
    return timed(1.6, (t) => {
      P.posing = true;
      armR.rotation.z = -2.7 + Math.sin(t * 14) * 0.35;
      armR.rotation.x = 0;
    });
  };
  const enSerie = (...as: Anim[]): Anim => {
    let i = 0;
    return (dt) => {
      while (i < as.length && as[i](dt)) i++;
      return i >= as.length;
    };
  };

  // ---- Trucos del cocinero (del prototipo): no cambian la cocina, solo dan espectáculo ----
  const ramp = (k: number, a: number, b: number) => Math.max(0, Math.min(1, (k - a) / (b - a)));
  const smooth = (x: number) => x * x * (3 - 2 * x);
  const bell = (k: number, a: number, b: number) => Math.sin(Math.PI * ramp(k, a, b));
  const lado = () => Math.sign(P.fx) || 1;
  const moverX = (dx: number) => {
    P.x = Math.max(LIMITS.x0, Math.min(LIMITS.x1, P.x + dx));
  };
  interface Ctx {
    k: number;
    flags: Record<string, boolean>;
    say: (at: number, text: string) => void;
  }
  type Truco = { dur: number; cara: 'frente' | 'lado'; start?: () => void; f: (t: number, k: number, dt: number, c: Ctx) => void };
  const TRUCOS_ANIM: Record<string, Truco> = {
    voltereta: { dur: 1.7, cara: 'lado', f(_t, k, _dt, c) {
      const j = ramp(k, 0.2, 0.8);
      P.pivot = 1.0; P.rotX = -2 * Math.PI * smooth(j); P.lift = 1.6 * Math.sin(Math.PI * j);
      P.sy = 1 - 0.18 * bell(k, 0, 0.22) - 0.16 * bell(k, 0.8, 1);
      legL.rotation.x = legR.rotation.x = -0.5 * bell(k, 0, 0.22) - 1.3 * bell(k, 0.2, 0.8);
      armL.rotation.x = armR.rotation.x = -2.8 * bell(k, 0.12, 0.88);
      c.say(0.02, '¡Mirad esto!'); c.say(0.85, '¡Tachán!');
    } },
    moonwalk: { dur: 2.8, cara: 'lado', f(t, k, dt, c) {
      if (k < 0.85) moverX(-lado() * dt * 0.55);
      const ph = t * 7;
      legL.rotation.x = Math.max(0, Math.sin(ph)) * 0.4; legR.rotation.x = Math.max(0, -Math.sin(ph)) * 0.4;
      P.bob = Math.abs(Math.sin(ph)) * 0.04; P.rotX = -0.08;
      armR.rotation.x = -2.9 * bell(k, 0.82, 1); armL.rotation.x = 0.3;
      c.say(0.05, '¡Hii-hii!'); c.say(0.85, '¡Auuu!');
    } },
    pollo: { dur: 2.4, cara: 'frente', f(t, _k, _dt, c) {
      const flap = Math.abs(Math.sin(t * 16));
      armL.rotation.z = -(0.35 + 0.75 * flap); armR.rotation.z = 0.35 + 0.75 * flap; armL.rotation.x = armR.rotation.x = -0.25;
      head.rotation.x = Math.max(0, Math.sin(t * 9)) * 0.55;
      P.bob = Math.abs(Math.sin(t * 8)) * 0.12;
      legL.rotation.x = Math.sin(t * 8) * 0.4; legR.rotation.x = -Math.sin(t * 8) * 0.4;
      c.say(0.03, '¡Cocorocóoo!'); c.say(0.6, '¡Clo, clo, clo!');
    } },
    robot: { dur: 2.6, cara: 'frente', f(t, _k, _dt, c) {
      const s = Math.floor(t / 0.33) % 4;
      armL.rotation.x = [-1.57, 0, -1.57, 0][s]; armR.rotation.x = [0, -1.57, -1.57, 0][s];
      head.rotation.y = [0.6, -0.6, 0, 0.6][s];
      legL.rotation.x = s === 1 ? -0.5 : 0; legR.rotation.x = s === 3 ? -0.5 : 0;
      P.bob = t % 0.33 < 0.05 ? 0.03 : 0;
      c.say(0.03, 'BIP. BUP. SOY UN ROBOT COCINERO.'); c.say(0.62, 'ERROR 404: TORTILLA NO ENCONTRADA.');
    } },
    desmayo: { dur: 3.4, cara: 'lado', f(t, k, _dt, c) {
      const w = bell(k, 0, 0.3), fall = smooth(ramp(k, 0.28, 0.42)), up = smooth(ramp(k, 0.82, 1)), lay = fall * (1 - up);
      P.rotZ = Math.sin(t * 12) * 0.12 * w; head.rotation.z = Math.sin(t * 9) * 0.25 * w;
      P.rotX = (-Math.PI / 2) * lay; P.lift = 0.22 * lay;
      armL.rotation.z = -1.3 * lay; armR.rotation.z = 1.3 * lay;
      if (k > 0.45 && k < 0.8) legR.rotation.x = Math.max(0, Math.sin(t * 22)) * 0.35;
      c.say(0.02, 'Uy... qué calor hace en esta cocina...'); c.say(0.5, 'X_X'); c.say(0.86, '¡Estoy bien! ¡Estoy bien!');
    } },
    peonza: { dur: 2.6, cara: 'frente', f(t, k, dt, c) {
      if (k < 0.62) { P.spinning = true; P.angle += dt * (5 + 24 * ramp(k, 0, 0.45)); }
      const sp = 1 - ramp(k, 0.6, 0.66), d = bell(k, 0.64, 1);
      armL.rotation.z = -1.5 * sp; armR.rotation.z = 1.5 * sp; legL.rotation.x = -0.5 * sp;
      P.rotZ = Math.sin(t * 5) * 0.2 * d; head.rotation.z = Math.sin(t * 7) * 0.3 * d;
      c.say(0.03, '¡Uooooooh!'); c.say(0.68, 'Todo... da... vueltas...');
    } },
    flexiones: { dur: 3.4, cara: 'lado', f(t, k, _dt, c) {
      const lay = smooth(ramp(k, 0, 0.16)) * (1 - smooth(ramp(k, 0.86, 1)));
      const push = k > 0.16 && k < 0.78 ? Math.abs(Math.sin((t - 0.55) * 4.6)) * (1 - ramp(k, 0.6, 0.78)) : 0;
      P.rotX = (1.32 + 0.22 * ramp(k, 0.76, 0.82) - 0.2 * push) * lay;
      P.lift = 0.12 * lay;
      armL.rotation.x = armR.rotation.x = -P.rotX * (1 - 0.6 * ramp(k, 0.76, 0.82));
      c.say(0.2, '¡Una!'); c.say(0.36, '¡Dos!'); c.say(0.52, '¡Tres...!'); c.say(0.76, '...vale, ya está bien por hoy.');
    } },
    estornudo: { dur: 2.4, cara: 'frente', f(_t, k, _dt, c) {
      const b = k < 0.56 ? smooth(ramp(k, 0, 0.55)) : 0, s = bell(k, 0.55, 0.8);
      P.rotX = -0.3 * b + 0.5 * s; head.rotation.x = -0.45 * b + 0.4 * s;
      armR.rotation.x = -2.3 * b; armR.rotation.z = 0.5 * b;
      hat.position.y = 1.5 * bell(k, 0.56, 0.95); hat.rotation.z = 7 * ramp(k, 0.56, 0.95);
      if (k > 0.56 && !c.flags.puff) { c.flags.puff = true; puff(hero.position.x, hero.position.y + 1.7, hero.position.z + 0.45, 8); }
      c.say(0.02, 'Aaa...'); c.say(0.28, 'Aaaaaaa...'); c.say(0.56, '¡¡ACHÍÍÍS!!'); c.say(0.84, 'Perdón. Ahora me lavo las manos.');
    } },
    helicoptero: { dur: 2.8, cara: 'frente', f(t, k, dt, c) {
      const on = 1 - ramp(k, 0.78, 0.9);
      if (k < 0.9) { P.spinning = true; P.angle += dt * 20 * ramp(k, 0, 0.2) * on; }
      armL.rotation.z = -1.55 * on; armR.rotation.z = 1.55 * on;
      P.lift = 0.9 * smooth(ramp(k, 0.15, 0.45)) * (1 - smooth(ramp(k, 0.6, 0.86)));
      legL.rotation.x = Math.sin(t * 6) * 0.3; legR.rotation.x = -Math.sin(t * 6) * 0.3;
      c.say(0.03, '¡Ffft-ffft-ffft!'); c.say(0.42, '¡Mirad, sin hélice!');
    } },
    gusano: { dur: 3.0, cara: 'lado', f(t, k, dt, c) {
      const lay = smooth(ramp(k, 0, 0.15)) * (1 - smooth(ramp(k, 0.85, 1))), w = Math.sin(t * 6);
      P.rotX = (Math.PI / 2 - 0.04 + 0.12 * w) * lay; P.lift = (0.2 + Math.max(0, w) * 0.2) * lay;
      legL.rotation.x = legR.rotation.x = 0.6 * Math.max(0, -w) * lay;
      armL.rotation.x = armR.rotation.x = -0.4 * lay;
      if (k > 0.15 && k < 0.85) moverX(lado() * dt * 0.5 * Math.max(0, w));
      c.say(0.04, 'Modo gusano: ¡activado!'); c.say(0.6, 'Así llego antes a la nevera.');
    } },
    ninja: { dur: 2.4, cara: 'lado', f(_t, k, _dt, c) {
      const g = bell(k, 0.6, 1);
      armL.rotation.x = -1.1 * (1 - g); armR.rotation.x = (-1.7 * bell(k, 0, 0.22) - 0.6) * (1 - g);
      legR.rotation.x = -1.7 * bell(k, 0.28, 0.58); P.rotX = -0.25 * bell(k, 0.28, 0.58);
      legL.rotation.x = -1.1 * g; armL.rotation.z = -2.4 * g; armR.rotation.z = 2.4 * g;
      c.say(0.02, '¡Hi!'); c.say(0.3, '¡HIYAAAA!'); c.say(0.64, 'La grulla. Respeto.');
    } },
    guitarra: { dur: 2.8, cara: 'frente', f(t, k, _dt, c) {
      armL.rotation.x = -1.2; armL.rotation.z = -0.45;
      armR.rotation.x = -0.5 + Math.sin(t * 22) * 0.35; armR.rotation.z = 0.3;
      head.rotation.x = Math.max(0, Math.sin(t * 10)) * 0.45;
      P.bob = Math.abs(Math.sin(t * 5)) * 0.06;
      const sl = ramp(k, 0.74, 0.84) * (1 - ramp(k, 0.94, 1));
      P.rotX = -0.4 * sl; legL.rotation.x = legR.rotation.x = 0.9 * sl; P.lift = -0.25 * sl;
      c.say(0.03, '¡Rock and roll de patatas!'); c.say(0.62, '¡Gracias, Lleida!');
    } },
    beso: { dur: 2.0, cara: 'frente', f(_t, k, _dt, c) {
      const m = smooth(ramp(k, 0, 0.3)) * (1 - ramp(k, 0.45, 0.6)), fl = bell(k, 0.45, 0.95);
      armR.rotation.x = -2.5 * m - 1.2 * fl; armR.rotation.z = 0.55 * m - 1.5 * fl;
      head.rotation.z = 0.25 * bell(k, 0.4, 1); hat.position.y = 0.3 * bell(k, 0.5, 0.72); P.bob = 0.1 * bell(k, 0.5, 0.72);
      c.say(0.34, '¡Mua!'); c.say(0.55, '¡Perfetto! ¡Tortilla de cinco estrellas!');
    } },
    sombrero: { dur: 2.6, cara: 'frente', f(t, k, dt, c) {
      const h = Math.sin(Math.PI * ramp(k, 0.05, 0.85));
      hat.position.y = 3.2 * h; hat.rotation.y = 12 * ramp(k, 0.05, 0.85); hat.rotation.z = 0.5 * Math.sin(t * 7) * h;
      head.rotation.x = -0.6 * h;
      armL.rotation.x = armR.rotation.x = -2.9 * bell(k, 0.55, 1);
      moverX(Math.sin(t * 5) * dt * 0.4);
      c.say(0.06, '¡Mi gorro!'); c.say(0.58, 'Ven... ven... ¡ya!');
    } },
    pinguino: { dur: 2.8, cara: 'frente', f(t, k, dt, c) {
      armL.rotation.z = -0.35; armR.rotation.z = 0.35;
      P.rotZ = Math.sin(t * 9) * 0.2; head.rotation.z = -Math.sin(t * 9) * 0.1;
      legL.rotation.x = -Math.max(0, Math.sin(t * 9)) * 0.2; legR.rotation.x = -Math.max(0, -Math.sin(t * 9)) * 0.2;
      moverX((k < 0.5 ? 1 : -1) * dt * 0.4);
      c.say(0.04, 'Cuá, cuá.'); c.say(0.55, '...eso era un pato, ¿no?');
    } },
    exorcista: { dur: 2.4, cara: 'frente', f(t, k, _dt, c) {
      head.rotation.y = 4 * Math.PI * smooth(ramp(k, 0.1, 0.85));
      P.rotZ = Math.sin(t * 30) * 0.015;
      c.say(0.04, 'Tranquilos...'); c.say(0.45, '...esto es normal en los chefs.'); c.say(0.88, '¿Qué? ¿Qué miráis?');
    } },
    tiembla: { dur: 2.2, cara: 'frente', start() { fridgeT = 1.4; }, f(t, _k, _dt, c) {
      P.rotZ = Math.sin(t * 55) * 0.05; P.bob = Math.abs(Math.sin(t * 40)) * 0.02;
      armL.rotation.x = armR.rotation.x = -1.2; armL.rotation.z = 1.0; armR.rotation.z = -1.0;
      head.rotation.y = Math.sin(t * 50) * 0.08; legL.rotation.z = 0.12; legR.rotation.z = -0.12;
      c.say(0.04, 'Brrrr... ¡qué frío!'); c.say(0.5, '¿Quién ha dejado la nevera abierta?');
    } },
    tijera: { dur: 2.6, cara: 'frente', f(t, _k, _dt, c) {
      const ph = Math.abs(Math.sin(t * 7));
      armL.rotation.z = -(0.2 + 2.7 * ph); armR.rotation.z = 0.2 + 2.7 * ph;
      legL.rotation.z = -0.35 * ph; legR.rotation.z = 0.35 * ph; P.lift = 0.2 * ph;
      c.say(0.03, '¡Y uno!'); c.say(0.36, '¡Y dos!'); c.say(0.7, '¡Y tres! ...uf, me ahogo.');
    } },
    reverencia: { dur: 2.6, cara: 'lado', f(_t, k, _dt, c) {
      const b = smooth(ramp(k, 0.1, 0.35)) * (1 - smooth(ramp(k, 0.8, 0.95)));
      P.rotX = 1.1 * b; armR.rotation.x = -1.4 * Math.sin(Math.PI * ramp(k, 0, 0.45)); armL.rotation.x = 0.7 * b; legR.rotation.x = 0.4 * b;
      c.say(0.3, 'Gracias, gracias, querido público.'); c.say(0.74, 'Firmo autógrafos en las servilletas.');
    } },
    tropiezo: { dur: 2.8, cara: 'lado', f(t, k, dt, c) {
      if (k < 0.18) { moverX(lado() * dt * 1.4); P.walking = true; P.walkPhase += dt * 10; }
      const s = smooth(ramp(k, 0.15, 0.3)), up = smooth(ramp(k, 0.75, 0.95));
      P.lift = 0.9 * Math.sin(Math.PI * ramp(k, 0.15, 0.35)) + 0.22 * s * (1 - up);
      P.rotX = (-Math.PI / 2) * s * (1 - up);
      legL.rotation.x = legR.rotation.x = -1.2 * bell(k, 0.12, 0.35);
      const fl = bell(k, 0.15, 0.4) * Math.abs(Math.sin(t * 20));
      armL.rotation.z = -2 * fl; armR.rotation.z = 2 * fl;
      hat.position.y = 0.8 * bell(k, 0.18, 0.45);
      c.say(0.16, '¡Uoooop!'); c.say(0.5, 'Auch.'); c.say(0.84, 'Nadie ha visto eso, ¿vale?');
    } },
    siesta: { dur: 3.6, cara: 'lado', f(t, k, _dt, c) {
      const lay = smooth(ramp(k, 0.05, 0.25)) * (1 - smooth(ramp(k, 0.88, 0.97)));
      P.rotX = (-Math.PI / 2) * lay; P.lift = 0.22 * lay + 0.5 * bell(k, 0.9, 1);
      armL.rotation.x = armR.rotation.x = -2.8 * lay;
      P.sx = 1 + 0.06 * Math.max(0, Math.sin(t * 3)) * lay;
      c.say(0.12, 'Solo cinco minutitos...'); c.say(0.35, 'Zzz...'); c.say(0.6, 'Zzz... tortillaaa... zzz...'); c.say(0.9, '¡¿Qué?! ¡Estaba despierto!');
    } },
    culturista: { dur: 2.4, cara: 'frente', f(t, k, _dt, c) {
      const a = smooth(ramp(k, 0, 0.18)) * (1 - ramp(k, 0.48, 0.55)), b = ramp(k, 0.5, 0.6) * (1 - ramp(k, 0.9, 1));
      armL.rotation.z = -1.6 * a + 0.6 * b; armR.rotation.z = 1.6 * a - 0.6 * b; armL.rotation.x = armR.rotation.x = -0.5 * b;
      P.sx = 1 + 0.15 * bell(k, 0.05, 0.95); P.rotZ = Math.sin(t * 40) * 0.02 * (a + b);
      c.say(0.04, '¡Músculos de batir huevos!'); c.say(0.55, 'Esto es de levantar sartenes.');
    } },
    cohete: { dur: 3.2, cara: 'frente', f(t, k, _dt, c) {
      const cr = k < 0.25 ? smooth(ramp(k, 0, 0.2)) : 0;
      P.sy = 1 - 0.25 * cr - 0.3 * bell(k, 0.85, 0.95); P.rotZ = Math.sin(t * 60) * 0.03 * cr;
      const up = ramp(k, 0.25, 0.5), down = ramp(k, 0.62, 0.85);
      P.lift = k < 0.62 ? 10 * up * up : 10 * (1 - down * down);
      const fly = k > 0.25 && k < 0.85 ? 1 : 0; armL.rotation.x = armR.rotation.x = -3.0 * fly;
      if (k > 0.25 && k < 0.42 && Math.random() < 0.5) puff(hero.position.x, hero.position.y - 0.1, hero.position.z, 1);
      c.say(0.02, 'Tres... dos... uno...'); c.say(0.26, '¡DESPEGUE!'); c.say(0.86, 'Houston, he vuelto a la cocina.');
    } },
    berrinche: { dur: 2.4, cara: 'frente', f(t, _k, _dt, c) {
      legL.rotation.x = -0.8 * Math.max(0, Math.sin(t * 14)); legR.rotation.x = -0.8 * Math.max(0, -Math.sin(t * 14));
      P.bob = 0.05 * Math.abs(Math.sin(t * 14));
      armL.rotation.z = -(0.5 + 0.8 * Math.abs(Math.sin(t * 11))); armR.rotation.z = 0.5 + 0.8 * Math.abs(Math.cos(t * 11));
      armL.rotation.x = -1.0 + Math.sin(t * 13) * 0.6; head.rotation.y = Math.sin(t * 16) * 0.5;
      c.say(0.04, '¡Nooo! ¡Yo quería macarrones!'); c.say(0.6, '¡Hmpf!');
    } },
  };
  const trucosHechos = new Set<string>(
    (() => {
      try {
        return JSON.parse(localStorage.getItem('cocina.trucos') || '[]') as string[];
      } catch {
        return [];
      }
    })(),
  );
  const trucoAnim = (pedido: string): Anim => {
    let id = pedido;
    if (!TRUCOS_ANIM[id]) {
      // al azar, mejor uno que aún no haya hecho
      const todos = Object.keys(TRUCOS_ANIM);
      const nuevos = todos.filter((x) => !trucosHechos.has(x));
      const lista = nuevos.length ? nuevos : todos;
      id = lista[Math.floor(Math.random() * lista.length)];
    }
    const A = TRUCOS_ANIM[id];
    const dichos = new Set<number>();
    const c: Ctx = {
      k: 0,
      flags: {},
      say(at, text) {
        if (this.k >= at && !dichos.has(at)) {
          dichos.add(at);
          sayBubble(text);
        }
      },
    };
    if (A.cara === 'frente') setFacing(0, 1);
    else setFacing(lado(), 0);
    trucosHechos.add(id);
    try {
      localStorage.setItem('cocina.trucos', JSON.stringify([...trucosHechos]));
    } catch {
      // sin almacenamiento
    }
    const n = trucosHechos.size;
    if (n >= 5) award('payaso');
    if (n >= 12) award('circo');
    if (n >= Object.keys(TRUCOS_ANIM).length) award('estrella');
    A.start?.();
    let t = 0;
    return (dt) => {
      t += dt;
      c.k = Math.min(1, t / A.dur);
      P.posing = true;
      [armL, armR, legL, legR].forEach((l) => {
        l.rotation.x *= 0.8;
        l.rotation.z *= 0.8;
      });
      head.rotation.x *= 0.8;
      head.rotation.y *= 0.8;
      head.rotation.z *= 0.8;
      A.f(t, c.k, dt, c);
      if (t >= A.dur) {
        resetPose();
        setFacing(0, -1);
        return true;
      }
      return false;
    };
  };

  const aplicarEstadoInicial = () => {
    anim = null;
    if (animFin) {
      animFin();
      animFin = null;
    }
    resetPose();
    Object.keys(sueloX).forEach((k) => delete sueloX[k]);
    if (mundo === 'tortilla') {
      const init = mundoInicial as CocinaEstado;
      const lugar = init.cocinero?.lugar;
      if (lugar && STATIONS[lugar]) {
        P.x = STATIONS[lugar].x;
        P.z = STAND_Z;
        setFacing(0, -1);
      } else {
        P.x = -4.6;
        P.z = 0.2;
        setFacing(1, 0);
      }
      aplicarEstadoTortilla(init);
    } else {
      const init = mundoInicial as VasoEstado;
      colocarVaso(init);
      aplicarEstadoVaso(init);
    }
  };
  aplicarEstadoInicial();

  // Bucle de render 3D
  const clock = new THREE.Clock();
  const tmp = new THREE.Vector3();
  let idleT = 0;
  let neveraAbiertaT = 0;
  let neveraAvisada = false;
  const shortest = (a: number, b: number) => {
    let d = (b - a) % (Math.PI * 2);
    if (d > Math.PI) d -= Math.PI * 2;
    if (d < -Math.PI) d += Math.PI * 2;
    return d;
  };
  const project = (v: THREE.Vector3): [number, number] => {
    tmp.copy(v).project(camera);
    return [((tmp.x + 1) / 2) * window.innerWidth, ((1 - tmp.y) / 2) * window.innerHeight];
  };
  const lerpVista = (a: Vista, b: Vista, k: number): Vista => ({
    ...b,
    cp: a.cp + (b.cp - a.cp) * k,
    cuaj: a.cuaj + (b.cuaj - a.cuaj) * k,
    cv: a.cv + (b.cv - a.cv) * k,
  });

  const frame = () => {
    const dt = Math.min(clock.getDelta(), 0.05);
    idleT += dt;
    P.walking = false;
    P.posing = false;
    P.spinning = false;
    if (anim && anim(dt)) {
      anim = null;
      const fin = animFin;
      animFin = null;
      fin?.();
    }

    // la sartén se cocina poco a poco
    if (trans) {
      trans.t += dt;
      const k = Math.min(1, trans.t / trans.dur);
      vista = lerpVista(trans.de, trans.a, k);
      pintarSarten(vista);
      if (k >= 1) trans = null;
    }

    if (!P.spinning) P.angle += shortest(P.angle, Math.atan2(P.fx, P.fz)) * Math.min(1, dt * 12);

    const ease = Math.min(1, dt * 10);
    const carryX = P.carrying ? -1.0 : 0;
    if (P.airborne) {
      legL.rotation.x += (-0.9 - legL.rotation.x) * ease;
      legR.rotation.x += (0.3 - legR.rotation.x) * ease;
      if (!P.carrying) {
        armL.rotation.x += (-2.4 - armL.rotation.x) * ease;
        armR.rotation.x += (-2.4 - armR.rotation.x) * ease;
      }
    } else if (P.walking) {
      const s = Math.sin(P.walkPhase);
      legL.rotation.x = s * 0.7;
      legR.rotation.x = -s * 0.7;
      armL.rotation.x = P.carrying ? carryX : -s * 0.6;
      armR.rotation.x = P.carrying ? carryX : s * 0.6;
    } else if (!P.posing) {
      legL.rotation.x += (0 - legL.rotation.x) * ease;
      legR.rotation.x += (0 - legR.rotation.x) * ease;
      armL.rotation.x += (carryX - armL.rotation.x) * ease;
      armR.rotation.x += (carryX - armR.rotation.x) * ease;
    }
    if (!P.posing) {
      armL.rotation.z += (0 - armL.rotation.z) * ease;
      armR.rotation.z += (0 - armR.rotation.z) * ease;
      legL.rotation.z += (0 - legL.rotation.z) * ease;
      legR.rotation.z += (0 - legR.rotation.z) * ease;
    }
    let hx = P.x;
    let hz = P.z;
    let hy = P.y + P.bob + P.lift + (P.walking ? Math.abs(Math.sin(P.walkPhase)) * 0.06 : 0);
    if (P.pivot) {
      // girar alrededor del centro del cuerpo (volteretas) en vez de los pies
      const th = P.rotX;
      const fw = P.pivot * Math.sin(th);
      hy += P.pivot * (1 - Math.cos(th));
      hx -= fw * Math.sin(P.angle);
      hz -= fw * Math.cos(P.angle);
    }
    hero.position.set(hx, hy, hz);
    hero.rotation.set(P.rotX, P.angle, P.rotZ);
    hero.scale.set(P.sx, P.sy, P.sx);
    torso.scale.y = reduceMotion ? 1 : 1 + Math.sin(idleT * 2.2) * 0.012;

    // nevera (y aviso si se queda abierta)
    fridgeT = Math.max(0, fridgeT - dt);
    fridgeAng += ((fridgeOpen || fridgeT > 0 ? 1 : 0) - fridgeAng) * Math.min(1, dt * 6);
    fridgeDoor.rotation.y = -1.4 * fridgeAng;
    fridgeLight.intensity = 1.2 * fridgeAng;
    if (fridgeOpen) {
      neveraAbiertaT += dt;
      if (neveraAbiertaT > 15 && !neveraAvisada) {
        neveraAvisada = true;
        avisoNevera();
      }
    } else {
      neveraAbiertaT = 0;
      neveraAvisada = false;
    }

    // fuego y vapor
    if (fireOn) {
      const f = reduceMotion ? 1 : 0.85 + Math.sin(idleT * 23) * 0.08 + Math.sin(idleT * 7) * 0.07;
      flames.scale.set(1, 1, f);
      fireLight.intensity = 0.9 * f;
    } else {
      fireLight.intensity = 0;
    }
    const steaming = mundo === 'tortilla' && fireOn && (vista.patatas || vista.huevo) && !vista.quemada;
    steamT -= dt;
    if (steaming && steamT <= 0 && !reduceMotion) {
      steamT = 0.18;
      const s = steam.find((m) => !m.visible);
      if (s) {
        s.visible = true;
        s.userData.life = 0;
        s.position.set(1.4 + (Math.random() - 0.5) * 0.4, COUNTER_Y + 0.25, -1.5 + (Math.random() - 0.5) * 0.3);
      }
    }
    steam.forEach((s) => {
      if (!s.visible) return;
      s.userData.life += dt;
      s.position.y += dt * 0.7;
      s.position.x += Math.sin(s.userData.life * 3) * dt * 0.1;
      const k = s.userData.life / 1.6;
      s.scale.setScalar(1 + k * 2);
      (s.material as THREE.MeshBasicMaterial).opacity = 0.45 * (1 - k);
      if (k >= 1) s.visible = false;
    });

    // overlays 2D
    if (!bubble.hidden) {
      bubbleTimer -= dt;
      if (bubbleTimer <= 0) bubble.hidden = true;
      const [bx, by] = project(new THREE.Vector3(P.x, hero.position.y + 2.45, P.z));
      bubble.style.left = `${bx}px`;
      bubble.style.top = `${by}px`;
    }
    const mi = mundo === 'tortilla' ? meterInfo() : null;
    if (mi) {
      meter.hidden = false;
      const p = Math.round(Math.min(1, mi[1]) * 100);
      $('#meter-label').textContent = `${mi[0]}${fireOn ? '' : ' (fuego apagado)'} · ${p}%`;
      $('#meter-bar').style.setProperty('--p', `${p}%`);
      const [mx, my] = project(tmp.set(0.6, COUNTER_Y + 0.9, -1.5));
      meter.style.left = `${mx}px`;
      meter.style.top = `${my}px`;
    } else meter.hidden = true;

    const half = VIEW.w / 2;
    const target = VIEW.w >= 14.4 ? 0 : Math.max(-7.2 + half, Math.min(7.2 - half, P.x));
    VIEW.camX += (target - VIEW.camX) * Math.min(1, dt * 4);
    colocarCamara();

    renderer.render(scene, camera);
    requestAnimationFrame(frame);
  };
  resize();
  window.addEventListener('resize', resize);
  requestAnimationFrame(frame);
  // se define más abajo, con la conversación
  let avisoNevera = () => {};

  // ---- Chat de órdenes: texto → bloques (intérprete local) → ejecutarJson → animación ----
  // Como en el prototipo, cada orden se ejecuta al decirla y el programa se va acumulando. Por debajo,
  // el programa son bloques de `shared/`: el simulador valida y el servidor guarda los intentos.
  const countEl = $('#count');
  const clockEl = $('#clock');
  const form = $<HTMLFormElement>('#cmd');
  const input = $<HTMLInputElement>('#cmd-input');
  const btnDecir = $<HTMLButtonElement>('#cmd-decir');
  const btnUndo = $<HTMLButtonElement>('#undo');
  const recipesEl = $('#recipes');
  if (mundo === 'vaso') input.placeholder = 'p. ej. «mueve la mano al vaso y cierra la mano»';

  const interprete = crearInterprete(acciones);
  const disponibles = new Set(receta.instruccionesDisponibles ?? []);
  const ejec = (cocinaSharedPkg as unknown as { cocina: { shared: { ejecutarJson: (r: string, p: string) => string } } })
    .cocina.shared.ejecutarJson;
  const simular = (instrucciones: Bloque[]): Traza =>
    JSON.parse(ejec(JSON.stringify(receta), JSON.stringify({ instrucciones }))) as Traza;

  interface Orden {
    texto: string;
    entrada: HTMLElement;
    bloques: Bloque[];
  }
  const ordenes: Orden[] = [];
  const programaActual = () => ordenes.flatMap((o) => o.bloques);
  let estado: Record<string, unknown> = mundoInicial;
  const recetasGuardadas = new Map<string, Bloque[]>();
  let numOrdenes = 0;
  let terminado = false;
  let ocupado = false;

  const NOMBRE_BLOQUE: Record<string, string> = {
    repetir: 'repetir varias veces', repetir_hasta: 'repetir «hasta que…»', si: 'el «si…»',
    aprender: 'guardar recetas', usar_receta: 'usar recetas guardadas', esperar: 'esperar', remover: 'remover',
    dar_la_vuelta: 'dar la vuelta a la tortilla', emplatar: 'emplatar', servir: 'servir', echar: 'echar',
    cortar: 'cortar', batir: 'batir', encender_fuego: 'encender el fuego', apagar_fuego: 'apagar el fuego',
    abrir: 'abrir la nevera', cerrar: 'cerrar la nevera', limpiar: 'limpiar', coger: 'coger', dejar: 'dejar', ir_a: 'ir a un sitio',
  };
  const ESTRUCTURA_TXT: Record<string, string> = {
    repetir: 'un bucle («remueve 3 veces»)', repetir_hasta: 'un bucle «… hasta que …»', si: 'una condición («si …, …»)',
    aprender: 'guardar una receta', usar_receta: 'usar una receta guardada',
  };
  const nombresDe = (bs: Bloque[]): string[] => bs.flatMap((b) => [b.nombre, ...nombresDe(b.cuerpo || [])]);

  const colocarCocinero = (e: Record<string, unknown>) => {
    if (mundo !== 'tortilla') return;
    const lugar = (e as CocinaEstado).cocinero?.lugar;
    if (lugar && STATIONS[lugar]) {
      P.x = STATIONS[lugar].x;
      P.z = STAND_Z;
      P.fx = 0;
      P.fz = -1;
    }
  };
  const aplicarEstado = (e: Record<string, unknown>) => {
    if (mundo === 'tortilla') {
      colocarCocinero(e);
      aplicarEstadoTortilla(e as CocinaEstado);
    } else {
      colocarVaso(e as VasoEstado);
      aplicarEstadoVaso(e as VasoEstado);
    }
  };

  const esperarMs = (ms: number) => new Promise<void>((r) => window.setTimeout(r, reduceMotion ? 40 : ms));

  // ---- Cada paso del simulador, animado como en el prototipo ----
  const NOMBRE_OBJ: Record<string, string> = {
    patatas: 'las patatas', huevos: 'los huevos', cuenco: 'el cuenco', aceite: 'el aceite', plato: 'un plato', plato2: 'un plato',
    cuchillo: 'el cuchillo', sal: 'el salero',
  };
  const NOMBRE_LUGAR: Record<string, string> = {
    nevera: 'la nevera', despensa: 'la despensa', encimera: 'la encimera', fogon: 'el fogón', armario: 'el fregadero', mesa: 'la mesa',
  };
  const enManos = (c: CocinaEstado) => c.cocinero?.manos && c.cocinero.manos !== 'nada' ? c.cocinero.manos : null;

  /** Lo que dice el cocinero al hacer cada paso bien (las frases del prototipo). */
  const frase = (b: Bloque, a: CocinaEstado, d: CocinaEstado): string | null => {
    const sa = a.sarten || {};
    const sd = d.sarten || {};
    switch (b.nombre) {
      case 'coger': {
        const o = enManos(d);
        return o ? `Cojo ${NOMBRE_OBJ[o] || o}.` : null;
      }
      case 'dejar': {
        const o = enManos(a);
        const que = o ? NOMBRE_OBJ[o] || o : 'lo que llevo';
        if (!b.lugar && d[o as keyof CocinaEstado] && (d[o as 'patatas'] as { posicion?: string })?.posicion === 'suelo')
          return `No me has dicho dónde: dejo ${que} en el suelo.`;
        const lugar = b.lugar || d.cocinero?.lugar;
        return lugar ? `Dejo ${que} en ${NOMBRE_LUGAR[lugar] || lugar}.` : `Dejo ${que}.`;
      }
      case 'abrir': return 'Abro la nevera.';
      case 'cerrar': return 'Cierro la nevera.';
      case 'cortar': return 'Pelo y corto en rodajas finas con el cuchillo. ¡Listas!';
      case 'batir': return d.cuenco?.batido ? 'Casco los huevos en el bol y bato, bato, bato. ¡Listo!' : null;
      case 'encender_fuego': return 'Fuego medio. ¡Que se caliente la sartén!';
      case 'apagar_fuego': return sd.volteada || (d.racionesServidas ?? 0) > 0 ? 'Fuego apagado. La tortilla ya está lista para servir.' : 'Fuego apagado.';
      case 'echar':
        if (d.cuenco?.sal && !a.cuenco?.sal) return 'Una pizca de sal en el bol. ¡Ni sosa ni salada!';
        if (sd.aceite && !sa.aceite) return 'Un buen chorro de aceite de oliva.';
        if (sd.patatas && !sa.patatas) return d.fuegoEncendido ? '¡Chssss! A freír.' : 'Las patatas están en la sartén, pero el fuego está apagado.';
        if (sd.huevo && !sa.huevo) return 'Vierto el huevo sobre las patatas.';
        return (d.charcos?.length ?? 0) > (a.charcos?.length ?? 0) ? '¡Ups! No era en la sartén… ha caído al suelo.' : null;
      case 'remover': return sa.patatas ? 'Remuevo para que no se peguen.' : 'Remuevo… ¿el qué? Remuevo el aire.';
      case 'dar_la_vuelta': return '¡Hop! Vuelta y vuelta.';
      case 'emplatar': return (sd.racionesSacadas ?? 0) >= 2 ? 'La última ración al plato. ¡Sartén vacía!' : 'Una ración al plato. Queda otra en la sartén.';
      case 'servir': return (d.racionesServidas ?? 0) >= 2 ? 'Y ración para Luis. ¡Mesa servida!' : 'Ración para Ana. ¡Que aproveche!';
      case 'limpiar': return 'Suelo limpio. ¡Como los chorros del oro!';
      case 'esperar': return b.segundos === 1 ? null : `Espero ${b.segundos ?? 3} segundos...`;
      case 'moverMano': return null;
      case 'abrirMano': return 'Abro la mano.';
      case 'cerrarMano': return 'Cierro la mano.';
      case 'levantarMano': return 'Levanto la mano.';
      case 'bajarMano': return 'Bajo la mano.';
      case 'inclinarMano': return 'Inclino la mano…';
      case 'enderezarMano': return 'Enderezo la mano.';
      default: return null;
    }
  };

  /** Lo que pasa en la sartén por el tiempo (patatas doradas, huevo cuajado…) y logros por el camino. */
  const sucesos = (b: Bloque, a: CocinaEstado, d: CocinaEstado, conLogros: boolean) => {
    const va = vistaDe(a);
    const vd = vistaDe(d);
    const dime = (t: string, cls: 'bot' | 'warn' = 'bot') => {
      sayBubble(t);
      log(t, cls);
    };
    if (vd.patatas && !vd.huevo && va.cp < 6 && vd.cp >= 6) {
      dime('Las patatas ya están doradas. ¡Echa los huevos!');
      if (conLogros) award('frie');
    }
    if (vd.huevo && !vd.volteada && va.cuaj < 4 && vd.cuaj >= 4) {
      dime('Ya ha cuajado por abajo. Toca darle la vuelta.');
      if (conLogros) award('huevos');
    }
    if (vd.volteada && va.cv < 3 && vd.cv >= 3) dime('¡Tortilla lista! Emplátala y apaga el fuego.');
    if ((va.cp < 9 && vd.cp >= 9 && !vd.huevo) || (va.cuaj < 8 && vd.cuaj >= 8 && !vd.volteada) || (va.cv < 7 && vd.cv >= 7)) {
      dime('¡Huele a quemado! Date prisa.', 'warn');
      if (conLogros) award('quemado');
    }
    if (!conLogros) return;
    if (d.patatas?.cortadas && !a.patatas?.cortadas) award('corta');
    if (d.cuenco?.batido && !a.cuenco?.batido) award('bate');
    if (d.fuegoEncendido && !a.fuegoEncendido) award('fuego');
    if (d.sarten?.aceite && !a.sarten?.aceite) award('aceite');
    if (d.sarten?.volteada && !a.sarten?.volteada && !d.sarten?.rota) award('vuelta');
    if (b.nombre === 'remover' && va.patatas) award('remueve');
    if (b.nombre === 'esperar') award('espera');
    if (b.nombre === 'apagar_fuego' && (vd.volteada || (d.racionesServidas ?? 0) > 0)) award('apaga');
    if ((d.racionesServidas ?? 0) >= 1 && (a.racionesServidas ?? 0) < 1) award('racion1');
    if ((d.racionesServidas ?? 0) >= 2 && (a.racionesServidas ?? 0) < 2) {
      award('racion2');
      award('sirve');
    }
    if (b.nombre === 'cerrar' && d.huevos?.posicion !== 'nevera') award('nevera');
    if (b.nombre === 'limpiar' && (d.charcos?.length ?? 0) < (a.charcos?.length ?? 0)) award('limpio');
    const va2 = a as unknown as VasoEstado;
    const vd2 = d as unknown as VasoEstado;
    if (mundo === 'vaso' && vd2.mano?.posicion === 'cazuela' && va2.mano?.posicion !== 'cazuela' && vd2.vaso?.posicion === 'mano') award('vaso');
  };

  /** Anima un paso: andar, el gesto de la acción (el estado cambia a mitad del gesto) y lo que dice. */
  const animarPaso = async (paso: PasoTraza, conLogros = true): Promise<void> => {
    const b: Bloque = paso.instruccion;
    const antes = paso.antes as unknown as CocinaEstado;
    const despues = paso.despues as unknown as CocinaEstado;
    const cambia = JSON.stringify(paso.antes) !== JSON.stringify(paso.despues);

    if (mundo === 'vaso') {
      const v = despues as unknown as VasoEstado;
      if (b.nombre === 'moverMano' && !paso.error) {
        await reproducir(walkTo(X_VASO[v.mano?.posicion || 'reposo'] ?? -1.5, STAND_Z));
        aplicarEstadoVaso(v);
      } else if (b.nombre === 'esperar') {
        aplicarEstadoVaso(v);
        await reproducir(timed((b.segundos ?? 3) * SEGUNDOS_POR_TIC));
      } else {
        await reproducir(reach(() => aplicarEstadoVaso(v), 0.45));
      }
    } else if (paso.error && !cambia) {
      // no hace nada: el cocinero lo dice y se queda quieto
      await esperarMs(450);
    } else {
      const aplicar = (dur = 0.6) => aplicarEstadoTortilla(despues, dur);
      switch (b.nombre) {
        case 'ir_a': {
          const st = b.lugar ? STATIONS[b.lugar] : null;
          if (st) await reproducir(walkTo(st.x, b.lugar === 'mesa' ? 0.3 : STAND_Z));
          aplicar();
          break;
        }
        case 'cortar':
          await reproducir(chop(1.5, () => aplicar()));
          break;
        case 'batir':
          await reproducir(whisk(1.6, () => aplicar()));
          break;
        case 'remover':
          await reproducir(whisk(1.0, () => aplicar(1.0)));
          break;
        case 'limpiar':
          await reproducir(whisk(1.2, () => aplicar()));
          break;
        case 'echar':
          await reproducir(pourAnim(0.9, () => aplicar()));
          break;
        case 'dar_la_vuelta':
          await reproducir(flip(() => aplicar()));
          break;
        case 'esperar': {
          const seg = (b.segundos ?? 3) * SEGUNDOS_POR_TIC;
          aplicar(seg); // la sartén se cocina mientras espera
          await reproducir(timed(seg));
          break;
        }
        case 'abrir':
        case 'cerrar':
          await reproducir(reach(() => aplicar(), 0.45));
          break;
        case 'encender_fuego':
        case 'apagar_fuego':
          await reproducir(reach(() => aplicar(), 0.4));
          break;
        case 'emplatar':
        case 'servir':
          await reproducir(reach(() => aplicar(), 0.7));
          break;
        case 'coger':
        case 'dejar':
          await reproducir(reach(() => aplicar(), 0.5));
          break;
        case 'si':
        case 'repetir_hasta':
          aplicar();
          await esperarMs(220);
          break;
        default:
          aplicar();
          await esperarMs(200);
      }
    }

    if (paso.error) {
      sayBubble(paso.error.mensaje);
      return;
    }
    if (typeof paso.resultado === 'boolean' && b.nombre === 'si') {
      const t = paso.resultado ? 'La condición es verdadera: lo hago.' : 'La condición es falsa: no hago nada.';
      sayBubble(t);
      log(t, paso.resultado ? 'bot' : 'warn');
    } else {
      const t = frase(b, antes, despues);
      if (t) {
        sayBubble(t);
        log(t, t.startsWith('¡Ups') || t.startsWith('No me has dicho') ? 'warn' : 'bot');
      }
    }
    sucesos(b, antes, despues, conLogros);
  };

  let ejecutando = false;
  let inicioMs = performance.now();
  window.setInterval(() => {
    if (!ejecutando) return;
    const s = Math.floor((performance.now() - inicioMs) / 1000);
    clockEl.textContent = `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  }, 500);

  const actualizarUndo = () => {
    btnUndo.disabled = ocupado || ordenes.length === 0;
    btnUndo.title = ordenes.length ? `Deshacer «${ordenes[ordenes.length - 1].texto}»` : 'No hay nada que deshacer';
  };
  // Mientras el cocinero trabaja se puede seguir escribiendo: las órdenes esperan su turno (como el prototipo).
  const bloquearChat = (b: boolean) => {
    ocupado = b;
    actualizarUndo();
  };

  // Recetas guardadas (funciones): botones para llamarlas con un clic
  const pintarRecetas = () => {
    recipesEl.querySelectorAll('.recipe').forEach((r) => r.remove());
    recipesEl.hidden = recetasGuardadas.size === 0;
    for (const nombre of recetasGuardadas.keys()) {
      const d = document.createElement('span');
      d.className = 'recipe';
      const b = document.createElement('button');
      b.type = 'button';
      b.textContent = nombre;
      b.title = `Usar la receta «${nombre}»`;
      b.addEventListener('click', () => void encolar(nombre));
      d.appendChild(b);
      recipesEl.appendChild(d);
    }
  };
  const recalcularRecetas = () => {
    recetasGuardadas.clear();
    const buscar = (bs: Bloque[]) =>
      bs.forEach((b) => {
        if (b.nombre === 'aprender' && b.receta) recetasGuardadas.set(b.receta, b.cuerpo || []);
        if (b.cuerpo) buscar(b.cuerpo);
      });
    buscar(programaActual());
    pintarRecetas();
  };

  const CANDADO =
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" aria-hidden="true"><rect x="5" y="11" width="14" height="10" rx="2" fill="currentColor" stroke="none"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg>';
  // «Guardar» junto a una orden que ha salido bien: la convierte en una receta con nombre (aprender + usar_receta)
  const ofrecerGuardar = (orden: Orden) => {
    if (mundo !== 'tortilla' || orden.bloques.some((b) => b.nombre === 'aprender' || b.nombre === 'usar_receta')) return;
    const b = document.createElement('button');
    b.type = 'button';
    b.className = 'save-btn';
    if (!disponibles.has('aprender')) {
      b.classList.add('locked');
      b.innerHTML = `${CANDADO} Guardar`;
      b.title = 'Guardar recetas llega en la misión de funciones';
      b.addEventListener('click', () => {
        chefSay('Guardar órdenes con un nombre es crear una función, y eso llega en la misión de funciones.', 'hint');
      });
    } else {
      b.textContent = 'Guardar';
      b.title = 'Guardar esta orden como receta';
      b.addEventListener('click', () => abrirGuardar(orden, b));
    }
    orden.entrada.appendChild(b);
  };
  const abrirGuardar = (orden: Orden, btn: HTMLButtonElement) => {
    const f = document.createElement('form');
    f.className = 'save-form';
    f.innerHTML =
      '<input type="text" maxlength="30" placeholder="nombre de la receta" aria-label="Nombre de la receta"><button type="submit">OK</button><button type="button" class="x">×</button>';
    btn.replaceWith(f);
    const inp = f.querySelector('input')!;
    inp.focus();
    f.querySelector('.x')!.addEventListener('click', () => f.replaceWith(btn));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      const nombre = nombreReceta(inp.value);
      if (!nombre) return;
      if (!ordenes.includes(orden)) {
        f.remove();
        return;
      }
      const antes = orden.bloques;
      orden.bloques = [
        { nombre: 'aprender', receta: nombre, cuerpo: antes },
        { nombre: 'usar_receta', receta: nombre },
      ];
      const traza = simular(programaActual());
      if (traza.error && traza.error.paso !== undefined && traza.error.paso !== null) {
        orden.bloques = antes; // no debería pasar: aprender + usar_receta hacen lo mismo
        f.replaceWith(btn);
        chefSay('No he podido guardar esa receta.', 'err');
        return;
      }
      estado = traza.mundoFinal;
      const tag = document.createElement('span');
      tag.className = 'saved-tag';
      tag.textContent = `guardada como «${nombre}»`;
      f.replaceWith(tag);
      recalcularRecetas();
      log(`Receta «${nombre}» guardada. Escribe «${nombre}» o pulsa su botón para repetirla.`, 'bot');
      award('funcion');
      if (traza.objetivoCumplido) void ganar();
    });
  };

  // Intentos en el servidor: los alumnos guardan cada orden con fallo y la receta terminada
  const enviarAlServidor = async (instrucciones: Bloque[]) => {
    if (esProfesor) return null;
    try {
      return await enviarIntento(receta.id, { instrucciones });
    } catch (e) {
      chefSay(e instanceof HttpError ? e.message : 'No se pudo guardar el intento.', 'err');
      return null;
    }
  };
  /** Recalcula los sub-objetivos hechos con todos los estados por los que ha pasado la cocina. */
  const actualizarSubobjetivos = (anunciar = true) => {
    if (!subobjetivos.length) return;
    const antes = new Set(subHechos);
    subHechos.clear();
    const prog = programaActual();
    const traza = prog.length ? simular(prog) : null;
    const estados = [mundoInicial, ...(traza?.pasos ?? []).map((p) => p.despues)];
    const objetivoOk = Boolean(traza?.objetivoCumplido);
    for (const s of subobjetivos) if (estados.some((e) => cumple(s.cuando, e, objetivoOk))) subHechos.add(s.id);
    if (anunciar) {
      for (const s of subVisibles()) if (subHechos.has(s.id) && !antes.has(s.id)) log(`✔ ${s.texto}`, 'ok');
    }
    pintarTicket(objetivoOk);
  };
  /** El primer paso (visible u oculto) que falta, para que la rata sepa qué aconsejar. */
  const consejoActual = () => subobjetivos.find((s) => !subHechos.has(s.id) && s.consejo)?.consejo ?? null;
  // ---- Little JetMouse: solo ayuda cuando fallas y tú la pulsas ----
  // Al fallar no habla: sale una «!» en su círculo y la pista queda esperando. Al pulsarla (o escribir «pista»)
  // dice qué ha pasado y qué falta, sobre todo de los pasos ocultos. Sin un fallo pendiente no da pistas.
  const ratonAviso = $('#raton-aviso');
  let pistaPendiente: string | null = null;
  const marcarAviso = (texto: string | null) => {
    pistaPendiente = texto;
    ratonAviso.hidden = !texto;
    $('#raton-circulo').classList.toggle('alerta', Boolean(texto));
    $('#raton-circulo').setAttribute('aria-label', texto ? 'Little JetMouse tiene una pista para ti' : 'Little JetMouse');
  };
  const contarFallo = (motivo = '') => {
    const consejo = consejoActual();
    const texto = `${motivo} ${consejo ?? (esProfesor ? '' : 'Si quieres, te busco una pista más concreta.')}`.trim();
    cerrarBocadillo();
    marcarAviso(texto || 'Algo no ha salido bien.');
  };
  const abrirPista = () => {
    if (!pistaPendiente) {
      mostrarBocadillo('¡Vas bien! Si te equivocas, te avisaré con una «!» y te echaré una mano.', [['Vale', cerrarBocadillo]]);
      return;
    }
    const texto = pistaPendiente;
    marcarAviso(null);
    mostrarBocadillo(texto, [
      ['Vale', cerrarBocadillo],
      ...(esProfesor ? [] : ([['Otra pista', () => void solicitarPista()]] as Array<[string, () => void]>)),
    ]);
  };

  const ganar = async () => {
    if (terminado) return;
    terminado = true;
    ejecutando = false;
    bloquearChat(true);
    let exito = true;
    const resp = await enviarAlServidor(programaActual());
    if (resp) {
      exito = resp.exito;
      if (!exito) chefSay(resp.traza.error?.mensaje || 'El servidor no ha validado la receta.', 'err');
    }
    if (!exito) {
      terminado = false;
      ejecutando = true;
      bloquearChat(false);
      return;
    }
    cerrarBocadillo();
    pintarTicket(true);
    award('mision');
    if (performance.now() - inicioMs < 180000) award('expres');
    chefSay(receta.chef?.fin || '¡Perfecto! Has superado la misión.', 'ok');
    $('#win-text').textContent = receta.chef?.fin || 'El simulador ha validado tu programa.';
    const idxActual = todasRecetas.findIndex((r) => r.id === receta.id);
    const siguiente = idxActual >= 0 && idxActual + 1 < todasRecetas.length ? todasRecetas[idxActual + 1] : null;
    const btnNext = $<HTMLButtonElement>('#win-next');
    if (siguiente) {
      btnNext.hidden = false;
      btnNext.onclick = () => {
        window.location.href = `index.html?receta=${encodeURIComponent(siguiente.id)}`;
      };
    } else btnNext.hidden = true;
    $('#win').hidden = false;
    // El campo sigue activo para poder escribir «reinicia»
    input.disabled = false;
    btnDecir.disabled = false;
    ocupado = false;
  };

  const tacharOrden = (o: Orden) => {
    o.entrada.classList.add('undone');
    o.entrada.querySelectorAll('.save-btn,.save-form').forEach((x) => x.remove());
  };

  const deshacer = () => {
    if (terminado) {
      log('La misión ya está terminada. Escribe «reinicia» para cocinar otra vez.', 'warn');
      return;
    }
    const o = ordenes.pop();
    if (!o) {
      log('No hay nada que deshacer.', 'warn');
      return;
    }
    tacharOrden(o);
    const prog = programaActual();
    estado = prog.length ? simular(prog).mundoFinal : mundoInicial;
    if (prog.length) aplicarEstado(estado);
    else aplicarEstadoInicial();
    recalcularRecetas();
    actualizarSubobjetivos(false);
    log(`Deshecho: «${o.texto}».`, 'bot');
    award('deshacer');
    actualizarUndo();
  };

  const reiniciar = () => {
    ordenes.splice(0).forEach(tacharOrden);
    estado = mundoInicial;
    aplicarEstadoInicial();
    recalcularRecetas();
    terminado = false;
    marcarAviso(null);
    $('#win').hidden = true;
    $('#fail').hidden = true;
    subHechos.clear();
    pintarTicket(false);
    log('— Misión reiniciada —', 'warn');
    bloquearChat(false);
  };

  const ayuda = () => {
    log('Órdenes que entiendo: ' + interprete.ejemplos().map((e) => `«${e}»`).join(' · '), 'bot');
    log('Para programar: ' + interprete.ejemplosEstructuras().map((e) => `«${e}»`).join(' · '), 'bot');
    log('Trucos: ' + interprete.trucos().map((t) => `«${t}»`).join(' · ') + '. O «hazme reír» para uno al azar.', 'bot');
    log('Sé muy concreto: di qué y dónde («echa el aceite en la sartén», «deja el plato en la mesa»). «Deshacer» vuelve atrás.', 'bot');
  };

  const inmediata = (nombre: string) => {
    switch (nombre) {
      case 'deshacer':
        deshacer();
        break;
      case 'reiniciar':
        reiniciar();
        break;
      case 'pedir_pista':
        abrirPista();
        break;
      case 'ayuda':
        ayuda();
        break;
      case 'romper_comanda':
        setTicketOpen(false);
        break;
      case 'imprimir_comanda':
        setTicketOpen(true);
        break;
    }
  };

  const DESASTRES = new Set(['comida_quemada', 'tortilla_rota', 'vaso_roto', 'vaso_derramado', 'bucle_sin_fin']);

  const decir = async (texto: string) => {
    const t = texto.trim();
    if (!t || ocupado) return;
    const entrada = log(t, 'you');
    if (!ejecutando && !terminado) {
      ejecutando = true;
      inicioMs = performance.now();
    }

    const lugares = programaActual()
      .filter((b) => b.nombre === 'ir_a' && b.lugar)
      .map((b) => b.lugar as string);
    const resultados = interprete.interpretar(t, {
      mundo,
      recetas: [...recetasGuardadas.keys()],
      huevosUsados: (estado as CocinaEstado).huevos?.posicion === 'usado',
      lugarAnterior: lugares.length >= 2 ? lugares[lugares.length - 2] : null,
    });

    const nuevos: Bloque[] = [];
    const adornos: { animacion: string; veces?: number }[] = [];
    let conFallo = false;
    const recoger = (rs: Resultado[]): Bloque[] => {
      const out: Bloque[] = [];
      for (const r of rs) {
        if (r.tipo === 'bloque') out.push(r.bloque);
        else if (r.tipo === 'desconocido') {
          log(`No entiendo «${r.texto}».`, 'warn');
          conFallo = true;
        } else if (r.tipo === 'aviso') {
          log(r.mensaje, 'warn');
          if (r.pista) chefSay(r.pista, 'hint');
        } else if (r.tipo === 'inmediata') inmediata(r.nombre);
        else if (r.tipo === 'adorno') adornos.push(r);
      }
      return out;
    };
    for (const r of resultados) {
      if (r.tipo === 'aprender') {
        const cuerpo = recoger(r.cuerpo);
        if (!cuerpo.length || !r.nombre) {
          log('Para guardar una receta di «aprende <nombre>: <órdenes>».', 'warn');
          conFallo = true;
        } else nuevos.push({ nombre: 'aprender', receta: r.nombre, cuerpo }, { nombre: 'usar_receta', receta: r.nombre });
      } else nuevos.push(...recoger([r]));
    }
    if (adornos.length) {
      // trucos y bailes: solo espectáculo, la cocina no cambia
      bloquearChat(true);
      for (const a of adornos) {
        if (a.animacion === 'bailar') {
          award('baila');
          await reproducir(dance());
        } else if (a.animacion === 'saludar') {
          sayBubble('¡Hola!');
          award('saluda');
          await reproducir(wave());
        } else if (a.animacion === 'saltar') {
          await reproducir(enSerie(...Array.from({ length: a.veces || 1 }, () => jump())));
        } else await reproducir(trucoAnim(a.animacion));
      }
      resetPose();
      setFacing(0, -1);
      bloquearChat(false);
    }
    if (!nuevos.length) {
      if (conFallo) {
        chefSay('Empieza por un verbo que conozca («ve», «coge», «corta», «echa»…). Escribe «ayuda» para ver ejemplos.', 'hint');
        contarFallo('No te he entendido.');
      }
      return;
    }
    if (terminado) {
      log('La misión ya está terminada. Escribe «reinicia» para cocinar otra vez.', 'warn');
      return;
    }
    numOrdenes++;
    countEl.textContent = String(numOrdenes);

    // ¿Usa algo que todavía no toca en esta misión?
    if (disponibles.size) {
      const fuera = [...new Set(nombresDe(nuevos))].filter((n) => !disponibles.has(n));
      if (fuera.length) {
        log(`Todavía no sé ${fuera.map((n) => NOMBRE_BLOQUE[n] || n).join(', ')} en esta misión.`, 'warn');
        chefSay('Eso llega en una misión posterior. Usa solo lo que pide la comanda.', 'hint');
        entrada.classList.add('undone');
        return;
      }
    }

    bloquearChat(true);
    const base = programaActual();
    const candidato = [...base, ...nuevos];
    const traza = simular(candidato);
    for (const paso of traza.pasos) {
      const ruta = paso.llamada && paso.llamada.length ? paso.llamada : paso.ruta ?? [0];
      if ((ruta[0] ?? 0) < base.length) continue; // ya se hizo en órdenes anteriores
      await animarPaso(paso);
      if (paso.error) break;
    }

    const err = traza.error;
    if (err && err.paso !== undefined && err.paso !== null) {
      // La orden falla: se avisa, se guarda el intento y la cocina vuelve a como estaba antes de la orden.
      log(err.mensaje, 'warn');
      entrada.classList.add('undone');
      void enviarAlServidor(candidato);
      await esperarMs(900);
      if (base.length) aplicarEstado(estado);
      else aplicarEstadoInicial();
      if (DESASTRES.has(err.tipo)) {
        award('desastre');
        if (err.tipo === 'comida_quemada') award('quemado');
        $('#fail-text').textContent = `${err.mensaje} He vuelto a como estaba antes de esa orden.`;
        $('#fail-pista').hidden = esProfesor;
        $('#fail').hidden = false;
      } else log('He vuelto a como estaba antes de esa orden. Corrígela y prueba otra vez.', 'bot');
      contarFallo(err.mensaje);
      bloquearChat(false);
      return;
    }

    const orden: Orden = { texto: t, entrada, bloques: nuevos };
    ordenes.push(orden);
    estado = traza.mundoFinal;
    recalcularRecetas();
    actualizarSubobjetivos();
    marcarAviso(null);
    award('primera');
    const nombres = nombresDe(nuevos);
    if (nuevos.length >= 3) award('frase');
    if (nombres.includes('repetir') || nombres.includes('repetir_hasta')) award('bucle');
    if (nombres.includes('si')) award('condicion');
    if (conFallo) contarFallo();
    else ofrecerGuardar(orden);
    bloquearChat(false);

    if (traza.objetivoCumplido) {
      await ganar();
    } else if (subobjetivos.length && subVisibles().every((s) => subHechos.has(s.id) || s.cuando === 'objetivo') && err?.tipo === 'objetivo_no_cumplido' && !consejoActual()) {
      marcarAviso(err.mensaje);
    } else if (err?.estructurasQueFaltan?.length) {
      // La receta ha salido, pero la misión pide usar una estructura concreta.
      const faltan = (err.estructurasQueFaltan as unknown[]).flat().map((e) => ESTRUCTURA_TXT[String(e)] || String(e));
      log(`¡La receta ha salido! Pero esta misión pide usar ${faltan.join(' o ')}.`, 'warn');
      chefSay('Escribe «reinicia» y vuelve a hacerlo usando esa estructura.', 'hint');
      void enviarAlServidor(candidato);
      contarFallo();
    }
  };

  avisoNevera = () => {
    if (!ocupado && !terminado) chefSay('¡Te has dejado la nevera abierta! Se escapa el frío. Ve a la nevera y escribe «cierra la nevera».', 'hint');
  };

  const pendientes: string[] = [];
  let procesando = false;
  const encolar = async (texto: string) => {
    if (!texto.trim()) return;
    pendientes.push(texto);
    if (procesando) return;
    procesando = true;
    while (pendientes.length) {
      while (ocupado) await esperarMs(120);
      await decir(pendientes.shift()!);
    }
    procesando = false;
  };
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const v = input.value;
    input.value = '';
    void encolar(v);
  });
  btnUndo.addEventListener('click', () => {
    if (!ocupado) deshacer();
  });

  const solicitarPista = async () => {
    if (esProfesor) {
      mostrarBocadillo('Las pistas son para los alumnos.', [['Vale', cerrarBocadillo]]);
      return;
    }
    try {
      const resp = await pedirPista(receta.id);
      mostrarBocadillo(resp.pista, [['Vale', cerrarBocadillo]]);
    } catch (e) {
      mostrarBocadillo(e instanceof HttpError ? e.message : 'No se pudo obtener una pista.', [['Vale', cerrarBocadillo]]);
    }
  };
  $('#raton-circulo').addEventListener('click', abrirPista);
  $('#fail-pista').addEventListener('click', () => {
    $('#fail').hidden = true;
    abrirPista();
  });
  $('#fail-cerrar').addEventListener('click', () => {
    $('#fail').hidden = true;
    input.focus();
  });

  // ---- Ticket imprimir / romper ----
  const ticket = $('#ticket');
  const stub = $('#stub');
  let ticketOpen = true;
  let ticketBusy = false;
  const setTicketOpen = (open: boolean) => {
    if (open === ticketOpen || ticketBusy) return;
    ticketOpen = open;
    ticketBusy = true;
    if (open) {
      stub.hidden = true;
      ticket.hidden = false;
      ticket.classList.add('printing');
      ticket.addEventListener(
        'animationend',
        () => {
          ticket.classList.remove('printing');
          ticketBusy = false;
        },
        { once: true },
      );
    } else {
      stub.hidden = false;
      ticket.classList.add('tearing');
      ticket.addEventListener(
        'animationend',
        () => {
          ticket.classList.remove('tearing');
          ticket.hidden = true;
          ticketBusy = false;
        },
        { once: true },
      );
    }
  };
  $('#ticket-imprimir').addEventListener('click', () => setTicketOpen(true));
  ticket.addEventListener('click', () => setTicketOpen(false));

  // ---- Chat flotante: mover y minimizar ----
  const chat = $('#chat');
  const chatBar = $('#chat-bar');
  const clamp = (v: number, a: number, b: number) => Math.max(a, Math.min(b, v));
  const moveChat = (x: number, y: number) => {
    const r = chat.getBoundingClientRect();
    chat.style.right = 'auto';
    chat.style.bottom = 'auto';
    chat.style.left = `${clamp(x, 8, Math.max(8, window.innerWidth - r.width - 8))}px`;
    chat.style.top = `${clamp(y, 8, Math.max(8, window.innerHeight - r.height - 8))}px`;
  };
  let dragStart: { x: number; y: number; l: number; t: number } | null = null;
  chatBar.addEventListener('pointerdown', (e) => {
    if (e.button !== 0 || (e.target as HTMLElement).closest('#chat-min')) return;
    const r = chat.getBoundingClientRect();
    dragStart = { x: e.clientX, y: e.clientY, l: r.left, t: r.top };
    chatBar.setPointerCapture(e.pointerId);
  });
  chatBar.addEventListener('pointermove', (e) => {
    if (!dragStart) return;
    chat.classList.add('dragging');
    moveChat(dragStart.l + (e.clientX - dragStart.x), dragStart.t + (e.clientY - dragStart.y));
  });
  const endDrag = () => {
    dragStart = null;
    chat.classList.remove('dragging');
  };
  chatBar.addEventListener('pointerup', endDrag);
  chatBar.addEventListener('pointercancel', endDrag);

  $('#chat-min').addEventListener('click', () => {
    const min = !chat.classList.contains('min');
    chat.classList.toggle('min', min);
    $('#chat-min').textContent = min ? '+' : '–';
    $('#chat-min').setAttribute('aria-expanded', String(!min));
  });

  // ---- Repetición de un intento guardado (sala del profesorado) ----
  if (qs.get('replay') === '1') {
    const rawReplay = sessionStorage.getItem('cocina.replay');
    if (rawReplay) {
      try {
        const rep = JSON.parse(rawReplay) as { recetaId?: string; programa?: Programa; traza?: Traza; alumno?: string };
        if (rep.recetaId === receta.id && rep.programa && rep.traza) {
          const traza = rep.traza;
          log(`— Repitiendo un intento de ${rep.alumno || 'un alumno'} —`, 'warn');
          rep.programa.instrucciones.forEach((bl) => log(describir(bl), 'you'));
          void (async () => {
            bloquearChat(true);
            input.disabled = btnDecir.disabled = true;
            aplicarEstadoInicial();
            for (const paso of traza.pasos) await animarPaso(paso, false);
            if (!traza.objetivoCumplido && traza.error) chefSay(traza.error.mensaje, 'err');
            else if (traza.objetivoCumplido) {
              pintarTicket(true);
              chefSay('El intento guardado completó la misión.', 'ok');
            }
            log('Fin de la repetición. Puedes escribir órdenes para probar tú.', 'bot');
            await esperarMs(1200);
            aplicarEstadoInicial();
            pintarTicket(false);
            input.disabled = btnDecir.disabled = false;
            bloquearChat(false);
          })();
        }
      } catch {
        // ignorar repetición inválida
      }
    }
  }
  input.focus();
}

void iniciar();
