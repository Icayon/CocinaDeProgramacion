import { quienSoy } from '../api/auth';
import { cerrarSesion, HttpError, obtenerToken, registrarManejador401 } from '../api/cliente';
import { listarRecetas } from '../api/recetas';
import type { RecetaResumen, Usuario } from '../tipos/api';
import { escaparHtml } from '../utils/html';

const $ = <T extends HTMLElement>(s: string) => document.querySelector<T>(s)!;

type Idioma = 'es' | 'ca' | 'en';
interface Ajustes {
  tema: 'oscuro' | 'claro' | 'sistema';
  idioma: Idioma;
  texto: 'normal' | 'grande';
  movimiento: 'normal' | 'reducido';
  pistas: boolean;
  color: string;
}

function leerAjustes(): Ajustes {
  try {
    const raw = sessionStorage.getItem('cocina.ajustes');
    if (raw) {
      return Object.assign(
        { tema: 'oscuro', idioma: 'es', texto: 'normal', movimiento: 'normal', pistas: true, color: '#ff318c' },
        JSON.parse(raw),
      );
    }
  } catch {
    // ignorar
  }
  return { tema: 'oscuro', idioma: 'es', texto: 'normal', movimiento: 'normal', pistas: true, color: '#ff318c' };
}

function guardarAjustes(a: Ajustes): void {
  try {
    sessionStorage.setItem('cocina.ajustes', JSON.stringify(a));
  } catch {
    // ignorar
  }
}

const TXT: Record<Idioma, Record<string, string>> = {
  es: {
    zona: 'Zona de alumnos', ajustes: 'Ajustes', bienvenida: '¡Bienvenido a la cocina!',
    bienvenidaTexto: 'Aquí aprenderás a programar dando órdenes a un cocinero muy literal. Empieza como Pinche; los otros rangos se desbloquean al terminar el anterior o con la prueba de nivel.',
    tuCamino: 'Tu camino', hacerPrueba: 'Hacer prueba de nivel',
    pruebaTexto: 'Comprueba qué tal programas y desbloquea los rangos que ya dominas.',
    continuar: 'Continuar', empezar: 'Empezar a cocinar',
    ejerciciosTortilla: 'Ejercicios · Cocina de la tortilla', ejerciciosVaso: 'Ejercicios · Laboratorio del vaso',
    notas: 'Notas del profesor', ejemplo: 'Datos de ejemplo',
    notasPie: 'Las notas reales llegarán cuando exista el endpoint de notas del profesor en el servidor.',
    mejorar: 'Cosas a mejorar', geminiSin: 'Datos de ejemplo',
    mejorasPie: 'Esta sección es de ejemplo hasta que el servidor exponga /api/alumno/mejoras.',
    miCuenta: 'Mi cuenta', infoPersonal: 'Información personal', configuracion: 'Configuración',
    nombre: 'Nombre', usuario: 'Usuario', clase: 'Clase', profesor: 'Profesor/a',
    colorAvatar: 'Color del avatar', progreso: 'Progreso',
    infoPie: 'Nombre y usuario vienen del servidor; clase y profesor son de ejemplo.',
    apariencia: 'Apariencia', tema: 'Tema', oscuro: 'Oscuro', claroT: 'Claro', sistema: 'Sistema',
    idioma: 'Idioma', tamTexto: 'Tamaño del texto', normal: 'Normal', grandeT: 'Grande',
    enCocina: 'En la cocina', pistasAuto: 'Pistas automáticas', pistasAutoTxt: 'Little JetMouse te ayuda si te quedas parado.',
    reducir: 'Reducir animaciones', reducirTxt: 'Menos movimiento en la web.',
    sesionDatos: 'Sesión y datos', cerrarSesion: 'Cerrar sesión',
    borrarTxt: 'Restablece tus ajustes visuales de esta sesión.', borrar: 'Restablecer ajustes',
    hola: 'Hola, {n}', subTablero: 'Rango actual: {r}. Elige una misión para corregir sus bloques.',
    disponible: 'Disponible', bloqueado: 'Bloqueado',
    proximamente: 'Las recetas de {r} están en preparación. ¡Pronto!',
    bloqueadoMsg: 'Bloqueado: termina el rango anterior o haz la prueba de nivel.',
    abrir: 'Abrir', pregunta: 'Pregunta {i} de {t}', siguiente: 'Siguiente', verResultado: 'Ver resultado',
    cerrar: 'Cerrar', aciertos: 'aciertos',
    res2: '¡Increíble! Desbloqueas Cocinero y Chef.', res1: '¡Muy bien! Desbloqueges Cocinero.',
    res0: 'De momento, a por Pinche. Puedes repetir la prueba cuando quieras.',
  },
  ca: {
    zona: 'Zona d’alumnes', ajustes: 'Ajustos', bienvenida: 'Benvingut a la cuina!',
    bienvenidaTexto: 'Aquí aprendràs a programar donant ordres a un cuiner molt literal. Comença com a Marmitó; els altres rangs es desbloquegen en acabar l’anterior o amb la prova de nivell.',
    tuCamino: 'El teu camí', hacerPrueba: 'Fer la prova de nivell',
    pruebaTexto: 'Comprova com programes i desbloqueja els rangs que ja domines.',
    continuar: 'Continuar', empezar: 'Començar a cuinar',
    ejerciciosTortilla: 'Exercicis · Cuina de la truita', ejerciciosVaso: 'Exercicis · Laboratori del got',
    notas: 'Notes del professor', ejemplo: 'Dades d’exemple',
    notasPie: 'Les notes reals arribaran quan existeixi l’endpoint de notes del professor al servidor.',
    mejorar: 'Coses a millorar', geminiSin: 'Dades d’exemple',
    mejorasPie: 'Aquesta secció és d’exemple fins que el servidor exposi /api/alumno/mejoras.',
    miCuenta: 'El meu compte', infoPersonal: 'Informació personal', configuracion: 'Configuració',
    nombre: 'Nom', usuario: 'Usuari', clase: 'Classe', profesor: 'Professor/a',
    colorAvatar: 'Color de l’avatar', progreso: 'Progrés',
    infoPie: 'Nom i usuari venen del servidor; classe i professor són d’exemple.',
    apariencia: 'Aparença', tema: 'Tema', oscuro: 'Fosc', claroT: 'Clar', sistema: 'Sistema',
    idioma: 'Idioma', tamTexto: 'Mida del text', normal: 'Normal', grandeT: 'Gran',
    enCocina: 'A la cuina', pistasAuto: 'Pistes automàtiques', pistasAutoTxt: 'Little JetMouse t’ajuda si et quedes aturat.',
    reducir: 'Reduir animacions', reducirTxt: 'Menys moviment a la web.',
    sesionDatos: 'Sessió i dades', cerrarSesion: 'Tancar la sessió',
    borrarTxt: 'Restableix els ajustos visuals d’aquesta sessió.', borrar: 'Restablir ajustos',
    hola: 'Hola, {n}', subTablero: 'Rang actual: {r}. Tria una missió per corregir-ne els blocs.',
    disponible: 'Disponible', bloqueado: 'Bloquejat',
    proximamente: 'Les receptes de {r} s’estan preparant. Aviat!',
    bloqueadoMsg: 'Bloquejat: acaba el rang anterior o fes la prova de nivell.',
    abrir: 'Obrir', pregunta: 'Pregunta {i} de {t}', siguiente: 'Següent', verResultado: 'Veure el resultat',
    cerrar: 'Tancar', aciertos: 'encerts',
    res2: 'Increïble! Desbloqueges Cuiner i Xef.', res1: 'Molt bé! Desbloqueges Cuiner.',
    res0: 'De moment, a per Marmitó. Pots repetir la prova quan vulguis.',
  },
  en: {
    zona: 'Student zone', ajustes: 'Settings', bienvenida: 'Welcome to the kitchen!',
    bienvenidaTexto: 'Here you’ll learn to code by giving orders to a very literal cook. Start as Kitchen hand; the other ranks unlock when you finish the previous one or pass the level test.',
    tuCamino: 'Your path', hacerPrueba: 'Take the level test',
    pruebaTexto: 'Check how well you code and unlock the ranks you already master.',
    continuar: 'Continue', empezar: 'Start cooking',
    ejerciciosTortilla: 'Exercises · Omelette kitchen', ejerciciosVaso: 'Exercises · Glass lab',
    notas: 'Teacher’s notes', ejemplo: 'Sample data',
    notasPie: 'Real notes will arrive once the server exposes the teacher notes endpoint.',
    mejorar: 'Things to improve', geminiSin: 'Sample data',
    mejorasPie: 'This section shows sample data until /api/alumno/mejoras is implemented.',
    miCuenta: 'My account', infoPersonal: 'Personal info', configuracion: 'Settings',
    nombre: 'Name', usuario: 'Username', clase: 'Class', profesor: 'Teacher',
    colorAvatar: 'Avatar colour', progreso: 'Progress',
    infoPie: 'Name and username come from the server; class and teacher are sample data.',
    apariencia: 'Appearance', tema: 'Theme', oscuro: 'Dark', claroT: 'Light', sistema: 'System',
    idioma: 'Language', tamTexto: 'Text size', normal: 'Normal', grandeT: 'Large',
    enCocina: 'In the kitchen', pistasAuto: 'Automatic hints', pistasAutoTxt: 'Little JetMouse helps you if you get stuck.',
    reducir: 'Reduce animations', reducirTxt: 'Less motion on the site.',
    sesionDatos: 'Session and data', cerrarSesion: 'Log out',
    borrarTxt: 'Resets your visual settings for this session.', borrar: 'Reset settings',
    hola: 'Hi, {n}', subTablero: 'Current rank: {r}. Pick a mission to fix its blocks.',
    disponible: 'Available', bloqueado: 'Locked',
    proximamente: '{r} recipes are being prepared. Coming soon!',
    bloqueadoMsg: 'Locked: finish the previous rank or take the level test.',
    abrir: 'Open', pregunta: 'Question {i} of {t}', siguiente: 'Next', verResultado: 'See result',
    cerrar: 'Close', aciertos: 'correct',
    res2: 'Amazing! You unlock Cook and Chef.', res1: 'Well done! You unlock Cook.',
    res0: 'For now, go for Kitchen hand. You can retake the test any time.',
  },
};

const RANGOS = [
  { id: 'pinche', n: { es: 'Pinche', ca: 'Marmitó', en: 'Kitchen hand' }, s: { es: 'Básico', ca: 'Bàsic', en: 'Basic' } },
  { id: 'cocinero', n: { es: 'Cocinero', ca: 'Cuiner', en: 'Cook' }, s: { es: 'Aprendiz', ca: 'Aprenent', en: 'Apprentice' } },
  { id: 'chef', n: { es: 'Chef', ca: 'Xef', en: 'Chef' }, s: { es: 'Moderado', ca: 'Moderat', en: 'Intermediate' } },
];

const PRUEBA = [
  {
    q: { es: 'Quieres que el cocinero eche aceite en la sartén. ¿Qué orden es correcta?', ca: 'Vols que el cuiner tiri oli a la paella. Quina ordre és correcta?', en: 'You want the cook to pour oil into the pan. Which order is right?' },
    o: [{ es: '«echa aceite»', ca: '«tira oli»', en: '“pour oil”' }, { es: '«echa el aceite en la sartén»', ca: '«tira l’oli a la paella»', en: '“pour the oil into the pan”' }, { es: '«aceite, sartén»', ca: '«oli, paella»', en: '“oil, pan”' }],
    ok: 1,
    e: { es: 'Sin decir dónde, el cocinero lo echa ahí mismo: al suelo.', ca: 'Sense dir on, el cuiner ho tira allà mateix: a terra.', en: 'Without saying where, the cook pours it right there: on the floor.' },
  },
  {
    q: { es: 'El cocinero está junto a la nevera y le dices «cortar». ¿Qué pasa?', ca: 'El cuiner és al costat de la nevera i li dius «tallar». Què passa?', en: 'The cook is by the fridge and you say “cut”. What happens?' },
    o: [{ es: 'Va solo a la encimera y las corta', ca: 'Va sol al taulell i les talla', en: 'He walks to the counter and cuts them' }, { es: 'Falla porque no está en la encimera', ca: 'Falla perquè no és al taulell', en: 'Fails because he is not at the counter' }, { es: 'Las corta en la nevera', ca: 'Les talla a la nevera', en: 'He cuts them in the fridge' }],
    ok: 1,
    e: { es: 'Un programa no hace nada que no le digas: primero «ir_a encimera».', ca: 'Un programa no fa res que no li diguis: primer «ir_a encimera».', en: 'A program does nothing you don’t tell it: first go to the counter.' },
  },
  {
    q: { es: '«repetir 3 veces { remover }» es lo mismo que…', ca: '«repetir 3 vegades { remenar }» és el mateix que…', en: '“repeat 3 times { stir }” is the same as…' },
    o: [{ es: 'Remover una vez', ca: 'Remenar una vegada', en: 'Stirring once' }, { es: 'Poner tres bloques «remover» seguidos', ca: 'Posar tres blocs «remenar» seguits', en: 'Putting three “stir” blocks in a row' }, { es: 'Remover hasta que estén doradas', ca: 'Remenar fins que estiguin daurades', en: 'Stirring until golden' }],
    ok: 1,
    e: { es: 'Un bucle repite la misma instrucción sin escribirla otra vez.', ca: 'Un bucle repeteix la misma instrucció sense escriure-la un altre cop.', en: 'A loop repeats the same instruction without writing it again.' },
  },
  {
    q: { es: 'Pones «si tortilla_cuajada { dar_la_vuelta }», pero aún está líquida. ¿Qué hace?', ca: 'Poses «si tortilla_cuajada { dar_la_vuelta }», però encara és líquida. Què fa?', en: 'You put “if omelette_set { flip }”, but it is still runny. What happens?' },
    o: [{ es: 'La voltea igual', ca: 'La gira igualment', en: 'Flips it anyway' }, { es: 'Se salta el bloque y sigue', ca: 'Se salta el bloc i continua', en: 'Skips the block and moves on' }, { es: 'Espera hasta que cuaje', ca: 'Espera fins que qualli', en: 'Waits until it sets' }],
    ok: 1,
    e: { es: 'Un «si» solo actúa cuando la condición es verdadera.', ca: 'Un «si» només actua quan la condició és certa.', en: 'An “if” only acts when the condition is true.' },
  },
];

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

  if (usuario.rol === 'profesor') {
    window.location.href = 'profesor.html';
    return;
  }

  let ajustes = leerAjustes();
  let desbloqueado = 1;
  let recetas: RecetaResumen[] = [];
  let toastTimer = 0;

  const t = (k: string, v?: Record<string, string | number>) =>
    (TXT[ajustes.idioma][k] || TXT.es[k] || k).replace(/\{(\w+)\}/g, (_, x) =>
      v && v[x] !== undefined ? String(v[x]) : '',
    );

  const toast = (msg: string) => {
    const el = $('#toast');
    el.textContent = msg;
    el.hidden = false;
    window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(() => {
      el.hidden = true;
    }, 2600);
  };

  const aplicarAjustes = () => {
    const r = document.documentElement;
    r.dataset.tema = ajustes.tema;
    r.dataset.texto = ajustes.texto;
    r.dataset.movimiento = ajustes.movimiento;
    r.lang = ajustes.idioma;
    document.querySelectorAll<HTMLElement>('[data-t]').forEach((el) => {
      const clave = el.dataset.t;
      if (clave) el.textContent = t(clave);
    });
    document.querySelectorAll<HTMLElement>('.segmentado').forEach((g) => {
      const k = g.id === 'ctl-tema' ? 'tema' : 'texto';
      g.querySelectorAll<HTMLButtonElement>('button').forEach((b) =>
        b.setAttribute('aria-pressed', String(b.dataset.v === ajustes[k])),
      );
    });
    $<HTMLSelectElement>('#ctl-idioma').value = ajustes.idioma;
    $('#ctl-pistas').setAttribute('aria-checked', String(ajustes.pistas !== false));
    $('#ctl-mov').setAttribute('aria-checked', String(ajustes.movimiento === 'reducido'));
  };

  const pintarCubos = () => {
    const box = $('#cubos');
    box.innerHTML = '';
    const LOCK =
      '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><rect x="5" y="11" width="14" height="10" rx="2" fill="currentColor" stroke="none"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg>';
    RANGOS.forEach((r, i) => {
      const libre = i < desbloqueado;
      const b = document.createElement('button');
      b.type = 'button';
      b.className = `rango ${r.id}${libre ? '' : ' bloqueado'}`;
      b.innerHTML = `<div class="caja" aria-hidden="true">${libre ? `<b>${i + 1}</b>` : LOCK}</div><div><strong></strong><span class="sub"></span><span class="estado"></span></div>`;
      b.querySelector('strong')!.textContent = r.n[ajustes.idioma];
      b.querySelector('.sub')!.textContent = r.s[ajustes.idioma];
      const est = b.querySelector('.estado')!;
      est.textContent = libre ? t('disponible') : t('bloqueado');
      est.classList.add(libre ? 'libre' : 'x');
      b.addEventListener('click', () => {
        if (i >= desbloqueado) toast(t('bloqueadoMsg'));
        else if (i > 0) toast(t('proximamente', { r: r.n[ajustes.idioma] }));
        else window.location.href = `index.html?receta=${encodeURIComponent(recetas[0]?.id || 'tortilla_1_secuencia')}`;
      });
      box.appendChild(b);
    });
  };

  const pintarLista = (el: HTMLElement, lista: RecetaResumen[]) => {
    el.innerHTML = '';
    lista.forEach((r, idx) => {
      const li = document.createElement('li');
      li.className = idx === 0 ? 'actual' : '';
      li.innerHTML = `<span class="num">${idx + 1}</span><span class="tit"><b></b><small></small></span>`;
      li.querySelector('b')!.textContent = r.titulo;
      li.querySelector('small')!.textContent = r.conceptos.join(' · ');
      const a = document.createElement('a');
      a.className = 'boton peq';
      a.textContent = t('abrir');
      a.href = `index.html?receta=${encodeURIComponent(r.id)}`;
      li.appendChild(a);
      el.appendChild(li);
    });
  };

  const pintarNotasYMejorasEjemplo = () => {
    const notas = [
      { f: '28/11', txt: 'Muy bien las secuencias. Fíjate en decir siempre dónde echas el aceite.' },
      { f: '27/11', txt: 'Prueba a usar «repetir_hasta» en lugar de «repetir N» para no quemar las patatas.' },
    ];
    const ulN = $('#notas');
    ulN.innerHTML = '';
    notas.forEach((n) => {
      const li = document.createElement('li');
      li.innerHTML = '<span></span><small></small>';
      li.querySelector('span')!.textContent = n.txt;
      li.querySelector('small')!.textContent = `Profe Marta (ejemplo) · ${n.f}`;
      ulN.appendChild(li);
    });

    const mejoras = [
      { tit: 'Comprueba dónde estás', txt: 'Usa siempre «ir_a» antes de cortar, batir o echar ingredientes.' },
      { tit: 'Evita bucles fijos', txt: 'Si no sabes cuántas vueltas hacen falta, usa «repetir_hasta».' },
    ];
    const ulM = $('#mejoras');
    ulM.innerHTML = '';
    mejoras.forEach((m, i) => {
      const li = document.createElement('li');
      li.innerHTML = `<span class="ico">${i + 1}</span><span><b></b><span></span></span>`;
      li.querySelector('b')!.textContent = m.tit;
      li.querySelector('span span')!.textContent = m.txt;
      ulM.appendChild(li);
    });
  };

  const pintar = () => {
    aplicarAjustes();
    const ini = escaparHtml((usuario.nombre || usuario.usuario || 'A').trim()[0].toUpperCase());
    $('#avatar').innerHTML = ini;
    $('#avatar').style.setProperty('--av', ajustes.color);
    $('#nombre-cab').textContent = usuario.nombre || usuario.usuario;
    $('#saludo').textContent = t('hola', { n: usuario.nombre || usuario.usuario });
    $('#saludo-sub').textContent = t('subTablero', { r: RANGOS[0].n[ajustes.idioma] });
    pintarCubos();
    const tortilla = recetas.filter((r) => r.mundo === 'tortilla');
    const vaso = recetas.filter((r) => r.mundo === 'vaso');
    pintarLista($('#lecciones-tortilla'), tortilla);
    pintarLista($('#lecciones-vaso'), vaso);
    if (recetas.length > 0) {
      const primera = tortilla[0] || recetas[0];
      $('#cont-titulo').textContent = primera.titulo;
      $('#cont-sub').textContent = `${recetas.length} misiones disponibles`;
      $('#cont-barra').style.setProperty('--p', '20%');
      $<HTMLAnchorElement>('#cont-boton').href = `index.html?receta=${encodeURIComponent(primera.id)}`;
    }
    pintarNotasYMejorasEjemplo();
    $('#f-progreso').textContent = `${recetas.length} misiones activas · Rangos desbloqueados: ${desbloqueado} de 3`;
  };

  // Cuenta
  const cerrarCuenta = () => {
    $('#cuenta').hidden = true;
  };
  const cambiarPestana = (p: 'info' | 'config') => {
    $('#tab-info').setAttribute('aria-selected', String(p === 'info'));
    $('#tab-config').setAttribute('aria-selected', String(p === 'config'));
    $('#panel-info').hidden = p !== 'info';
    $('#panel-config').hidden = p !== 'config';
  };
  const abrirCuenta = (pestana: 'info' | 'config') => {
    $<HTMLInputElement>('#f-nombre').value = usuario.nombre;
    $<HTMLInputElement>('#f-usuario').value = usuario.usuario;
    $<HTMLInputElement>('#f-clase').value = '1.º ESO B (ejemplo)';
    $<HTMLInputElement>('#f-profe').value = 'Profe Marta (ejemplo)';
    const cols = $('#colores');
    cols.innerHTML = '';
    ['#ff318c', '#ff8a1f', '#8b3dff', '#3fbf7f', '#3d8bff'].forEach((c) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.style.setProperty('--c', c);
      b.setAttribute('aria-label', c);
      b.setAttribute('aria-pressed', String(c === ajustes.color));
      b.addEventListener('click', () => {
        ajustes.color = c;
        guardarAjustes(ajustes);
        pintar();
        cols.querySelectorAll('button').forEach((x) => x.setAttribute('aria-pressed', String(x === b)));
      });
      cols.appendChild(b);
    });
    cambiarPestana(pestana);
    $('#cuenta').hidden = false;
  };
  $('#abrir-cuenta').addEventListener('click', () => abrirCuenta('info'));
  $('#ajustes-rapidos').addEventListener('click', () => abrirCuenta('config'));
  $('#cerrar-cuenta').addEventListener('click', cerrarCuenta);
  $('#cuenta').addEventListener('click', (e) => {
    if ((e.target as HTMLElement).id === 'cuenta') cerrarCuenta();
  });
  $('#tab-info').addEventListener('click', () => cambiarPestana('info'));
  $('#tab-config').addEventListener('click', () => cambiarPestana('config'));

  const ajustar = <K extends keyof Ajustes>(k: K, v: Ajustes[K]) => {
    ajustes[k] = v;
    guardarAjustes(ajustes);
    pintar();
  };
  document.querySelectorAll<HTMLButtonElement>('#ctl-tema button').forEach((b) =>
    b.addEventListener('click', () => ajustar('tema', b.dataset.v as Ajustes['tema'])),
  );
  document.querySelectorAll<HTMLButtonElement>('#ctl-texto button').forEach((b) =>
    b.addEventListener('click', () => ajustar('texto', b.dataset.v as Ajustes['texto'])),
  );
  $('#ctl-idioma').addEventListener('change', (e) =>
    ajustar('idioma', (e.target as HTMLSelectElement).value as Idioma),
  );
  $('#ctl-pistas').addEventListener('click', () => ajustar('pistas', !ajustes.pistas));
  $('#ctl-mov').addEventListener('click', () =>
    ajustar('movimiento', ajustes.movimiento === 'reducido' ? 'normal' : 'reducido'),
  );
  $('#cerrar-sesion').addEventListener('click', () => {
    cerrarSesion();
    window.location.href = 'login.html';
  });
  $('#borrar').addEventListener('click', () => {
    ajustes = { tema: 'oscuro', idioma: 'es', texto: 'normal', movimiento: 'normal', pistas: true, color: '#ff318c' };
    guardarAjustes(ajustes);
    pintar();
    toast('Ajustes restablecidos');
  });

  // Prueba de nivel
  let pIdx = 0;
  let pAciertos = 0;
  const cerrarPrueba = () => {
    $('#prueba').hidden = true;
    pintar();
  };
  const pintarPregunta = () => {
    const v = $('#p-ventana');
    const p = PRUEBA[pIdx];
    v.innerHTML = `<div class="prog"><span></span><span>${'●'.repeat(pIdx)}${'○'.repeat(PRUEBA.length - pIdx)}</span></div><h3 id="p-pregunta"></h3><div class="opciones"></div><p class="explica" hidden></p><div class="pie"><button type="button" class="boton" data-x="cerrar"></button><button type="button" class="boton principal" data-x="sig" disabled></button></div>`;
    v.querySelector('.prog span')!.textContent = t('pregunta', { i: pIdx + 1, t: PRUEBA.length });
    v.querySelector('h3')!.textContent = p.q[ajustes.idioma];
    const ops = v.querySelector('.opciones')!;
    p.o.forEach((o, i) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'opcion';
      b.textContent = o[ajustes.idioma];
      b.addEventListener('click', () => {
        ops.querySelectorAll<HTMLButtonElement>('.opcion').forEach((x, j) => {
          x.disabled = true;
          if (j === p.ok) x.classList.add('bien');
        });
        if (i === p.ok) pAciertos++;
        else b.classList.add('mal');
        const ex = v.querySelector<HTMLElement>('.explica')!;
        ex.textContent = p.e[ajustes.idioma];
        ex.hidden = false;
        v.querySelector<HTMLButtonElement>('[data-x="sig"]')!.disabled = false;
      });
      ops.appendChild(b);
    });
    v.querySelector('[data-x="cerrar"]')!.textContent = t('cerrar');
    v.querySelector('[data-x="sig"]')!.textContent =
      pIdx === PRUEBA.length - 1 ? t('verResultado') : t('siguiente');
    v.querySelector('[data-x="cerrar"]')!.addEventListener('click', cerrarPrueba);
    v.querySelector('[data-x="sig"]')!.addEventListener('click', () => {
      pIdx++;
      if (pIdx < PRUEBA.length) pintarPregunta();
      else {
        const nuevo = pAciertos === PRUEBA.length ? 3 : pAciertos >= 3 ? 2 : 1;
        desbloqueado = Math.max(desbloqueado, nuevo);
        v.innerHTML = `<div class="resultado"><b>${pAciertos}/${PRUEBA.length}</b><span class="nota-pie"></span><h3></h3></div><div class="pie"><button type="button" class="boton principal"></button></div>`;
        v.querySelector('.nota-pie')!.textContent = t('aciertos');
        v.querySelector('h3')!.textContent = nuevo === 3 ? t('res2') : nuevo === 2 ? t('res1') : t('res0');
        const btn = v.querySelector<HTMLButtonElement>('.boton')!;
        btn.textContent = t('cerrar');
        btn.addEventListener('click', cerrarPrueba);
      }
    });
  };
  $('#abrir-prueba').addEventListener('click', () => {
    pIdx = 0;
    pAciertos = 0;
    $('#prueba').hidden = false;
    pintarPregunta();
  });

  try {
    recetas = await listarRecetas();
  } catch (e) {
    toast(e instanceof HttpError ? e.message : 'No se pudieron cargar las misiones.');
  }
  pintar();
}

void iniciar();
