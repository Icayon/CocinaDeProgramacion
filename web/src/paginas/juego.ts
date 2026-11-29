import * as THREE from 'three';
import cocinaSharedPkg from 'cocina-shared';
import { quienSoy } from '../api/auth';
import { cerrarSesion, HttpError, obtenerToken, registrarManejador401 } from '../api/cliente';
import { enviarIntento, listarRecetas, obtenerReceta, pedirPista } from '../api/recetas';
import { clonarPrograma, contarBloques, crearEditorBloques, type EditorBloquesApi } from '../editor/bloques';
import type { Bloque, PasoTraza, Programa, RecetaDetalle, RecetaResumen, Traza, Usuario } from '../tipos/api';

const $ = <T extends HTMLElement>(s: string) => document.querySelector<T>(s)!;

interface CocinaEstado {
  cocinero?: { lugar?: string; manos?: string };
  patatas?: { posicion?: string; cortadas?: boolean };
  huevos?: { posicion?: string };
  cuenco?: { posicion?: string; batido?: boolean };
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
    cuajado?: number;
    volteada?: boolean;
    coccionVuelta?: number;
    racionesSacadas?: number;
    rota?: boolean;
    quemada?: boolean;
  };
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
  const recetaId = qs.get('receta') || 'tortilla_1_secuencia';

  let detalle: RecetaDetalle;
  let todasRecetas: RecetaResumen[] = [];
  try {
    [detalle, todasRecetas] = await Promise.all([obtenerReceta(recetaId), listarRecetas()]);
  } catch (e) {
    const msg = e instanceof HttpError ? e.message : 'No se pudo cargar la misión.';
    $('#fail-text').textContent = msg;
    $('#fail').hidden = false;
    return;
  }

  const { receta, programaInicial } = detalle;
  const mundo = receta.mundo ?? 'vaso';
  const esProfesor = usuario.rol === 'profesor';

  // ---- Cabecera de comandos, ticket y chef ----
  $('#badge-mundo').textContent = mundo;
  $('#chat-titulo').textContent = receta.titulo;
  $('#ticket-level').textContent = receta.nivel ? `MISIÓN ${receta.nivel}/5` : mundo.toUpperCase();
  $('#ticket-concept').textContent = (receta.concepto || receta.conceptos?.[0] || mundo).toUpperCase();
  $('#ticket-dish').textContent = mundo === 'tortilla' ? '1x TORTILLA DE PATATAS' : 'LABORATORIO DEL VASO';
  $('#chef-level').textContent = `${receta.nivel ? `NIVEL ${receta.nivel} · ` : ''}${(receta.concepto || mundo).toUpperCase()}`;
  $('#chef-analogy').textContent = receta.chef?.analogia || '';
  if (esProfesor) {
    $('#link-volver').setAttribute('href', 'profesor.html');
  }

  // ---- Pasos en el ticket ----
  const stepsEl = $('#steps');
  const pintarTicket = (hecho: boolean) => {
    stepsEl.innerHTML = '';
    const li = document.createElement('li');
    li.className = hecho ? 'done' : 'current';
    li.innerHTML = `<span class="box">${hecho ? '[X]' : '[>]'}</span><span class="t"></span><span class="h"></span>`;
    li.querySelector('.t')!.textContent = receta.titulo;
    li.querySelector('.h')!.textContent = '› Corrige los bloques y pulsa Ejecutar';
    stepsEl.appendChild(li);
    const stamp = $('#stamp');
    stamp.textContent = hecho ? '** SERVIDO **' : '** MARCHANDO **';
    stamp.classList.toggle('served', hecho);
  };
  pintarTicket(false);

  // ---- Avisos de la misión y Little JetMouse ----
  // Los avisos (explicación, errores, felicitaciones) van al panel «Avisos de la misión» del chat.
  // La rata no habla sola: solo habla en su bocadillo cuando ofrece o da una pista.
  const chefLog = $('#chef-log');
  const chefSay = (text: string, kind: 'intro' | 'hint' | 'ok' | 'err' = 'intro') => {
    chefLog.querySelectorAll('.msg.now').forEach((m) => m.classList.remove('now'));
    const d = document.createElement('div');
    d.className = `msg now ${kind}`;
    d.textContent = text;
    chefLog.appendChild(d);
    while (chefLog.children.length > 30) chefLog.firstChild?.remove();
    chefLog.scrollTop = chefLog.scrollHeight;
  };
  const rat = $('#rat');
  const ratBocadillo = $('#raton-bocadillo');
  const ratTexto = $('#raton-texto');
  const ratBotones = $('#raton-botones');
  const FALLOS_PARA_AYUDA = 2; // intentos fallidos en la receta antes de que la rata ofrezca ayuda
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

  if (receta.chef?.explicacion) {
    chefSay(receta.chef.explicacion, 'intro');
  } else {
    chefSay(`Misión «${receta.titulo}». Corrige los bloques y pulsa Ejecutar.`, 'intro');
  }

  // ---- Logros de madera ----
  const signsEl = $('#signs');
  const gotAch = new Set<string>();
  const award = (id: string, title: string, desc: string) => {
    if (gotAch.has(id)) return;
    gotAch.add(id);
    const el = document.createElement('div');
    el.className = 'sign';
    el.innerHTML = `<div class="chains"><i class="chain"></i><i class="chain"></i></div><div class="board"><small>LOGRO</small><strong></strong><span></span></div>`;
    el.querySelector('strong')!.textContent = title;
    el.querySelector('span')!.textContent = desc;
    signsEl.appendChild(el);
    el.addEventListener('animationend', () => el.remove());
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
  const camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.1, 100);
  camera.position.set(0, 4.6, 20);
  camera.lookAt(0, 2.1, 0);

  const VIEW = { w: 14.6, camX: 0 };
  const resize = () => {
    const w = window.innerWidth;
    const h = window.innerHeight;
    renderer.setSize(w, h);
    let upp = Math.min(14.6 / w, 8.4 / h);
    upp = Math.max(upp, 5.6 / h);
    VIEW.w = w * upp;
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
  floorTex.repeat.set(30, 11);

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
  const floor = new THREE.Mesh(new THREE.PlaneGeometry(60, 22), std({ map: floorTex }));
  floor.rotation.x = -Math.PI / 2;
  floor.position.set(0, 0, 8.9);
  floor.receiveShadow = true;
  scene.add(floor);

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

  // Charcos
  const puddlesGroup = new THREE.Group();
  scene.add(puddlesGroup);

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

  // Estado visual animado
  const P = { x: -4.6, z: 0.2, fx: 1, fz: 0, angle: Math.PI / 2, walking: false, walkPhase: 0, carrying: false };
  let fridgeOpen = false;
  let fridgeAng = 0;
  let fireOn = false;
  let actionSwing = 0;

  const bubble = $('#bubble');
  let bubbleTimer = 0;
  const sayBubble = (txt: string) => {
    bubble.textContent = txt;
    bubble.hidden = false;
    bubbleTimer = 1.6 + txt.length * 0.03;
  };

  const placeItem = (item: Item3D, pos: string | undefined, idxMesa = 0) => {
    if (pos === 'manos') {
      hand.add(item.mesh);
      item.mesh.position.set(0, -0.06, 0);
      item.mesh.rotation.set(0, 0, 0);
      item.mesh.visible = true;
      return;
    }
    scene.add(item.mesh);
    if (!pos || pos === 'usado' || pos === 'sarten') {
      item.mesh.visible = false;
      return;
    }
    if (pos === 'suelo') {
      item.mesh.position.set(P.x, 0.02, 0.25);
      item.mesh.visible = true;
      return;
    }
    const S = STATIONS[pos];
    if (!S) {
      item.mesh.visible = false;
      return;
    }
    const dx = pos === 'mesa' ? (idxMesa === 0 ? -0.28 : 0.3) : pos === 'armario' ? 0 : item.dx;
    const dy = pos === 'armario' && item.id === 'plato2' ? 0.035 : 0;
    item.mesh.position.set(S.sx + dx, S.sy + dy, S.sz);
    item.mesh.rotation.set(0, 0, 0);
    item.mesh.visible = pos === 'nevera' ? fridgeOpen : true;
  };

  const aplicarEstadoTortilla = (c: CocinaEstado) => {
    fridgeOpen = Boolean(c.neveraAbierta);
    fireOn = Boolean(c.fuegoEncendido);
    flames.visible = flamesInner.visible = fireOn;
    P.carrying = Boolean(c.cocinero?.manos && c.cocinero.manos !== 'nada');

    whole.visible = !c.patatas?.cortadas;
    cut.visible = Boolean(c.patatas?.cortadas);
    beaten.visible = Boolean(c.cuenco?.batido);

    if (I.plato.tort) I.plato.tort.visible = Boolean(c.plato?.racion);
    if (I.plato2.tort) I.plato2.tort.visible = Boolean(c.plato2?.racion);

    let mesaCount = 0;
    (['patatas', 'huevos', 'cuenco', 'aceite', 'plato', 'plato2'] as const).forEach((id) => {
      const pos = c[id]?.posicion;
      const idxMesa = pos === 'mesa' ? mesaCount++ : 0;
      placeItem(I[id], pos, idxMesa);
    });

    const s = c.sarten || {};
    oilDisc.visible = Boolean(s.aceite && !s.huevo);
    fryBits.visible = Boolean(s.patatas && !s.huevo);
    tortilla.visible = Boolean(s.huevo && (s.racionesSacadas ?? 0) < 2);
    tortilla.scale.x = (s.racionesSacadas ?? 0) >= 1 ? 0.55 : 1;

    if (s.quemada) {
      potatoMat.color.set('#1f1916');
      eggMat.color.set('#2a2018');
      tortillaTopMat.color.set('#1d1510');
    } else if (s.rota) {
      tortillaTopMat.color.set('#d98c3a');
      tortilla.rotation.z = 0.22;
    } else {
      tortilla.rotation.z = 0;
      const cp = s.coccionPatatas ?? 0;
      potatoMat.color.set(cp >= 6 ? '#d9a441' : '#f2dc8a');
      const cuaj = s.cuajado ?? 0;
      eggMat.color.set(cuaj >= 4 ? '#f2bd48' : '#ffe680');
      tortillaTopMat.color.set(s.volteada ? '#e8a838' : '#ffe680');
    }

    puddlesGroup.clear();
    (c.charcos || []).forEach((ch) => {
      const st = STATIONS[ch.lugar];
      const px = st ? st.x : P.x;
      const m = new THREE.Mesh(
        new THREE.CircleGeometry(0.42, 16),
        new THREE.MeshBasicMaterial({ color: ch.tipo === 'aceite' ? '#d4b22a' : '#ffcf40', transparent: true, opacity: 0.85 }),
      );
      m.rotation.x = -Math.PI / 2;
      m.position.set(px, 0.015, -0.3);
      puddlesGroup.add(m);
    });
  };

  const aplicarEstadoVaso = (v: VasoEstado) => {
    (['patatas', 'huevos', 'cuenco', 'aceite', 'plato', 'plato2'] as const).forEach((id) => {
      I[id].mesh.visible = false;
    });
    const manoPos = v.mano?.posicion || 'reposo';
    const xMap: Record<string, number> = { reposo: -2.2, mesa: -0.8, vaso: -0.8, cazuela: 1.4 };
    P.x = xMap[manoPos] ?? -1.5;
    P.z = STAND_Z;
    P.fx = 0;
    P.fz = -1;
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

  const aplicarEstadoInicial = () => {
    if (mundo === 'tortilla') {
      const init = (receta.mundoInicial || {}) as CocinaEstado;
      const lugar = init.cocinero?.lugar;
      if (lugar && STATIONS[lugar]) {
        P.x = STATIONS[lugar].x;
        P.z = STAND_Z;
        P.fx = 0;
        P.fz = -1;
      } else {
        P.x = -4.6;
        P.z = 0.2;
        P.fx = 1;
        P.fz = 0;
      }
      aplicarEstadoTortilla(init);
    } else {
      aplicarEstadoVaso((receta.mundoInicial || {}) as VasoEstado);
    }
  };
  aplicarEstadoInicial();

  // Bucle de render 3D
  const clock = new THREE.Clock();
  const tmp = new THREE.Vector3();
  let idleT = 0;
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

  const frame = () => {
    const dt = Math.min(clock.getDelta(), 0.05);
    idleT += dt;
    P.angle += shortest(P.angle, Math.atan2(P.fx, P.fz)) * Math.min(1, dt * 12);

    const ease = Math.min(1, dt * 10);
    const carryX = P.carrying ? -1.0 : 0;
    if (P.walking) {
      const s = Math.sin(P.walkPhase);
      legL.rotation.x = s * 0.7;
      legR.rotation.x = -s * 0.7;
      armL.rotation.x = P.carrying ? carryX : -s * 0.6;
      armR.rotation.x = P.carrying ? carryX : s * 0.6;
    } else if (actionSwing > 0) {
      actionSwing = Math.max(0, actionSwing - dt);
      armR.rotation.x = -1.2 + Math.sin(idleT * 18) * 0.45;
      armL.rotation.x = P.carrying ? carryX : -0.4;
    } else {
      legL.rotation.x += (0 - legL.rotation.x) * ease;
      legR.rotation.x += (0 - legR.rotation.x) * ease;
      armL.rotation.x += (carryX - armL.rotation.x) * ease;
      armR.rotation.x += (carryX - armR.rotation.x) * ease;
    }

    hero.position.set(P.x, P.walking ? Math.abs(Math.sin(P.walkPhase)) * 0.06 : 0, P.z);
    hero.rotation.set(0, P.angle, 0);
    torso.scale.y = reduceMotion ? 1 : 1 + Math.sin(idleT * 2.2) * 0.012;

    fridgeAng += ((fridgeOpen ? 1 : 0) - fridgeAng) * Math.min(1, dt * 6);
    fridgeDoor.rotation.y = -1.4 * fridgeAng;
    fridgeLight.intensity = 1.2 * fridgeAng;

    if (fireOn) {
      const f = reduceMotion ? 1 : 0.85 + Math.sin(idleT * 23) * 0.08;
      flames.scale.set(1, 1, f);
      fireLight.intensity = 0.9 * f;
    } else {
      fireLight.intensity = 0;
    }

    if (!bubble.hidden) {
      bubbleTimer -= dt;
      if (bubbleTimer <= 0) bubble.hidden = true;
      const [bx, by] = project(new THREE.Vector3(P.x, hero.position.y + 2.45, P.z));
      bubble.style.left = `${bx}px`;
      bubble.style.top = `${by}px`;
    }

    const half = VIEW.w / 2;
    const target = VIEW.w >= 14.4 ? 0 : Math.max(-7.2 + half, Math.min(7.2 - half, P.x));
    VIEW.camX += (target - VIEW.camX) * Math.min(1, dt * 4);
    camera.position.x = VIEW.camX;
    camera.lookAt(VIEW.camX, 2.1, 0);

    renderer.render(scene, camera);
    requestAnimationFrame(frame);
  };
  resize();
  window.addEventListener('resize', resize);
  requestAnimationFrame(frame);

  // ---- Editor de bloques + ejecución con ejecutarJson + intentos + pistas ----
  let editor: EditorBloquesApi;
  const countEl = $('#count');
  const clockEl = $('#clock');
  const btnEjecutar = $<HTMLButtonElement>('#btn-ejecutar');
  const btnRestaurar = $<HTMLButtonElement>('#btn-restaurar');
  const btnPista = $<HTMLButtonElement>('#btn-pista');

  const actualizarContador = (_p: Programa, total: number) => {
    countEl.textContent = String(total);
  };

  editor = crearEditorBloques(
    $('#editor-bloques'),
    mundo,
    receta.instruccionesDisponibles,
    programaInicial,
    actualizarContador,
  );
  actualizarContador(programaInicial, contarBloques(programaInicial.instrucciones));

  const caminarHasta = (tx: number, tz: number): Promise<void> =>
    new Promise((resolve) => {
      const paso = () => {
        const dx = tx - P.x;
        const dz = tz - P.z;
        const d = Math.hypot(dx, dz);
        if (d < 0.06) {
          P.x = tx;
          P.z = tz;
          P.walking = false;
          P.fx = 0;
          P.fz = -1;
          resolve();
          return;
        }
        const v = reduceMotion ? d : Math.min(d, 0.14);
        P.x += (dx / d) * v;
        P.z += (dz / d) * v;
        P.fx = dx / d;
        P.fz = dz / d;
        P.walking = true;
        P.walkPhase += 0.25;
        requestAnimationFrame(paso);
      };
      requestAnimationFrame(paso);
    });

  const esperarMs = (ms: number) => new Promise<void>((r) => window.setTimeout(r, reduceMotion ? 40 : ms));

  const animarPaso = async (paso: PasoTraza): Promise<void> => {
    editor.resaltarRuta(paso.ruta ?? null, Boolean(paso.error));
    const instr: Bloque = paso.instruccion;

    if (mundo === 'tortilla') {
      if (instr.nombre === 'ir_a' && instr.lugar && STATIONS[instr.lugar]) {
        const st = STATIONS[instr.lugar];
        await caminarHasta(st.x, STAND_Z);
      } else if (['cortar', 'batir', 'remover', 'dar_la_vuelta'].includes(instr.nombre)) {
        actionSwing = 0.45;
        await esperarMs(420);
      } else {
        await esperarMs(instr.nombre === 'esperar' ? 500 : 280);
      }
      aplicarEstadoTortilla(paso.despues as unknown as CocinaEstado);
    } else {
      aplicarEstadoVaso(paso.despues as unknown as VasoEstado);
      await esperarMs(340);
    }

    if (paso.error) {
      sayBubble(paso.error.mensaje);
    } else {
      sayBubble(instr.nombre);
    }
  };

  let ejecutando = false;
  let inicioMs = performance.now();
  window.setInterval(() => {
    if (!ejecutando) return;
    const s = Math.floor((performance.now() - inicioMs) / 1000);
    clockEl.textContent = `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  }, 500);

  const ejecutar = async () => {
    if (ejecutando) return;
    const programa = editor.obtenerPrograma();
    if (contarBloques(programa.instrucciones) > 200) {
      chefSay('El programa supera el límite de 200 bloques. Quita alguno antes de ejecutar.', 'err');
      return;
    }

    ejecutando = true;
    inicioMs = performance.now();
    btnEjecutar.disabled = true;
    btnRestaurar.disabled = true;
    $('#win').hidden = true;
    $('#fail').hidden = true;
    aplicarEstadoInicial();

    const ejec = (cocinaSharedPkg as unknown as { cocina: { shared: { ejecutarJson: (r: string, p: string) => string } } }).cocina.shared.ejecutarJson;
    const traza = JSON.parse(ejec(JSON.stringify(receta), JSON.stringify(programa))) as Traza;

    for (const paso of traza.pasos) {
      await animarPaso(paso);
    }

    if (!traza.objetivoCumplido && traza.error?.ruta) {
      editor.resaltarRuta(traza.error.ruta, true);
    } else if (traza.objetivoCumplido) {
      editor.resaltarRuta(null);
    }

    // Validación oficial en servidor (solo alumnos)
    let exitoFinal = traza.objetivoCumplido;
    let mensajeError = traza.error?.mensaje;

    if (!esProfesor) {
      try {
        const resp = await enviarIntento(receta.id, programa);
        exitoFinal = resp.exito;
        mensajeError = resp.traza.error?.mensaje;
        if (!resp.exito && resp.fallosEnEstaReceta > 0) {
          btnPista.hidden = false;
        }
        if (!resp.exito && resp.fallosEnEstaReceta >= FALLOS_PARA_AYUDA) ofrecerAyuda();
        if (resp.exito) cerrarBocadillo();
      } catch (e) {
        chefSay(e instanceof HttpError ? e.message : 'No se pudo guardar el intento.', 'err');
      }
    }

    pintarTicket(exitoFinal);
    if (exitoFinal) {
      award('mision', '¡Misión cumplida!', receta.titulo);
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
      } else {
        btnNext.hidden = true;
      }
      $('#win').hidden = false;
    } else {
      const msg = mensajeError || 'La receta aún no cumple el objetivo.';
      chefSay(msg, 'err');
      $('#fail-text').textContent = msg;
      $('#fail-pista').hidden = esProfesor;
      $('#fail').hidden = false;
    }

    ejecutando = false;
    btnEjecutar.disabled = false;
    btnRestaurar.disabled = false;
  };

  const solicitarPista = async () => {
    if (esProfesor) {
      mostrarBocadillo('Las pistas son para los alumnos.', [['Vale', cerrarBocadillo]]);
      return;
    }
    btnPista.disabled = true;
    try {
      const resp = await pedirPista(receta.id);
      mostrarBocadillo(resp.pista, [['Vale', cerrarBocadillo]]);
    } catch (e) {
      mostrarBocadillo(e instanceof HttpError ? e.message : 'No se pudo obtener una pista.', [['Vale', cerrarBocadillo]]);
    } finally {
      btnPista.disabled = false;
    }
  };
  const ofrecerAyuda = () => {
    mostrarBocadillo('Parece que te has atascado. ¿Quieres una pista?', [
      ['Sí, dame una pista', () => void solicitarPista()],
      ['No, gracias', cerrarBocadillo],
    ]);
  };
  $('#raton-circulo').addEventListener('click', () => void solicitarPista());

  btnEjecutar.addEventListener('click', () => void ejecutar());
  btnRestaurar.addEventListener('click', () => {
    editor.establecerPrograma(clonarPrograma(programaInicial));
    aplicarEstadoInicial();
    pintarTicket(false);
    chefSay('Programa restaurado al estado inicial de la misión.', 'intro');
  });
  btnPista.addEventListener('click', () => void solicitarPista());
  $('#fail-pista').addEventListener('click', () => {
    $('#fail').hidden = true;
    void solicitarPista();
  });
  $('#fail-cerrar').addEventListener('click', () => {
    $('#fail').hidden = true;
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
    if (e.button !== 0 || (e.target as HTMLElement).closest('#chat-min, #link-volver')) return;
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

  if (qs.get('replay') === '1') {
    const rawReplay = sessionStorage.getItem('cocina.replay');
    if (rawReplay) {
      try {
        const rep = JSON.parse(rawReplay) as { recetaId?: string; programa?: Programa; traza?: Traza; alumno?: string };
        if (rep.recetaId === receta.id && rep.programa && rep.traza) {
          editor.establecerPrograma(rep.programa);
          chefSay(`Repitiendo intento guardado de ${rep.alumno || 'alumno'}.`, 'intro');
          void (async () => {
            ejecutando = true;
            btnEjecutar.disabled = true;
            btnRestaurar.disabled = true;
            aplicarEstadoInicial();
            for (const paso of rep.traza!.pasos) {
              await animarPaso(paso);
            }
            if (!rep.traza!.objetivoCumplido && rep.traza!.error) {
              if (rep.traza!.error.ruta) editor.resaltarRuta(rep.traza!.error.ruta, true);
              chefSay(rep.traza!.error.mensaje, 'err');
            } else if (rep.traza!.objetivoCumplido) {
              pintarTicket(true);
              chefSay('El intento guardado completó la misión.', 'ok');
            }
            ejecutando = false;
            btnEjecutar.disabled = false;
            btnRestaurar.disabled = false;
          })();
        }
      } catch {
        // ignorar replay inválido
      }
    }
  }
}

void iniciar();
