import { login, quienSoy, registro } from '../api/auth';
import { cerrarSesion, HttpError, obtenerToken } from '../api/cliente';
import type { Rol, Usuario } from '../tipos/api';

const USUARIOS_DEMO: { usuario: string; etiqueta: string; contrasena: string }[] = [
  { usuario: 'ana', etiqueta: 'Entrar como ana', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'luis', etiqueta: 'Entrar como luis', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'sara', etiqueta: 'Entrar como sara', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'profe', etiqueta: 'Entrar como profe', contrasena: 'Cocina-Profe-2026' },
];

// ---- Idioma: el mismo «cocina.ajustes» que usa la zona de alumnos; si no hay, el del navegador ----
type Idioma = 'es' | 'ca' | 'en';
const TXT: Record<Idioma, Record<string, string>> = {
  es: {
    pagina: 'Entrar a Cooking Code', titulo: '¿Cómo quieres entrar?', intro: 'Elige tu papel para entrar o registrarte.',
    estudiante: 'Entrar como estudiante', sEstudiante: 'Aprende a programar cocinando',
    profesor: 'Entrar como profesor', sProfesor: 'Sigue el progreso de la clase',
    volver: '← Cambiar papel', tabEntrar: 'Entrar', tabRegistro: 'Registrarse',
    usuario: 'Usuario', contrasena: 'Contraseña', entrar: 'Entrar',
    regUsuario: 'Usuario (3–30: letras, números o _)', regNombre: 'Nombre visible',
    regContrasena: 'Contraseña (mínimo 8 caracteres)', rol: 'Rol', rolAlumno: 'Alumno', rolProfesor: 'Profesor',
    crear: 'Crear cuenta y entrar', demo: 'Acceso rápido de prueba', entrarComo: 'Entrar como',
    faltan: 'Introduce usuario y contraseña.', noLogin: 'No se pudo iniciar sesión.', noRegistro: 'No se pudo completar el registro.',
    registroCerrado: 'El registro abierto está desactivado en este servidor.',
    pie: 'Tus datos están seguros. Protegemos tu información y no la compartimos con terceros.',
  },
  ca: {
    pagina: 'Entrar a Cooking Code', titulo: 'Com vols entrar?', intro: 'Tria el teu paper per entrar o registrar-te.',
    estudiante: 'Entrar com a estudiant', sEstudiante: 'Aprèn a programar cuinant',
    profesor: 'Entrar com a professor', sProfesor: 'Segueix el progrés de la classe',
    volver: '← Canviar de paper', tabEntrar: 'Entrar', tabRegistro: 'Registrar-se',
    usuario: 'Usuari', contrasena: 'Contrasenya', entrar: 'Entrar',
    regUsuario: 'Usuari (3–30: lletres, números o _)', regNombre: 'Nom visible',
    regContrasena: 'Contrasenya (mínim 8 caràcters)', rol: 'Rol', rolAlumno: 'Alumne', rolProfesor: 'Professor',
    crear: 'Crear el compte i entrar', demo: 'Accés ràpid de prova', entrarComo: 'Entrar com a',
    faltan: 'Escriu l’usuari i la contrasenya.', noLogin: 'No s’ha pogut iniciar la sessió.', noRegistro: 'No s’ha pogut completar el registre.',
    registroCerrado: 'El registre obert està desactivat en aquest servidor.',
    pie: 'Les teves dades estan segures. Protegim la teva informació i no la compartim amb tercers.',
  },
  en: {
    pagina: 'Sign in to Cooking Code', titulo: 'How do you want to sign in?', intro: 'Pick your role to sign in or sign up.',
    estudiante: 'Sign in as a student', sEstudiante: 'Learn to code by cooking',
    profesor: 'Sign in as a teacher', sProfesor: 'Follow the class progress',
    volver: '← Change role', tabEntrar: 'Sign in', tabRegistro: 'Sign up',
    usuario: 'Username', contrasena: 'Password', entrar: 'Sign in',
    regUsuario: 'Username (3–30: letters, numbers or _)', regNombre: 'Display name',
    regContrasena: 'Password (at least 8 characters)', rol: 'Role', rolAlumno: 'Student', rolProfesor: 'Teacher',
    crear: 'Create account and sign in', demo: 'Quick test access', entrarComo: 'Sign in as',
    faltan: 'Enter your username and password.', noLogin: 'Could not sign in.', noRegistro: 'Could not complete the sign-up.',
    registroCerrado: 'Open sign-up is turned off on this server.',
    pie: 'Your data is safe. We protect your information and never share it with third parties.',
  },
};

function leerAjustes(): Record<string, unknown> {
  try {
    return JSON.parse(sessionStorage.getItem('cocina.ajustes') || '{}') as Record<string, unknown>;
  } catch {
    return {};
  }
}
let idioma: Idioma = (() => {
  const guardado = leerAjustes().idioma;
  const nav = (navigator.language || 'es').slice(0, 2);
  const v = typeof guardado === 'string' ? guardado : nav;
  return v === 'ca' || v === 'en' ? v : 'es';
})();
const t = (k: string): string => TXT[idioma][k] ?? TXT.es[k] ?? k;

let rolElegido: Rol = 'alumno';
function pintarTextos(): void {
  document.documentElement.lang = idioma;
  document.title = `${t('pagina')} · Auth0`;
  document.querySelectorAll<HTMLElement>('[data-t]').forEach((el) => {
    el.textContent = t(el.dataset.t!);
  });
  const titulo = document.getElementById('titulo-form');
  if (titulo) titulo.textContent = rolElegido === 'profesor' ? t('profesor') : t('estudiante');
  document.querySelectorAll<HTMLButtonElement>('[data-idioma]').forEach((b) => {
    b.setAttribute('aria-pressed', String(b.dataset.idioma === idioma));
  });
}
function cambiarIdioma(nuevo: Idioma): void {
  idioma = nuevo;
  try {
    sessionStorage.setItem('cocina.ajustes', JSON.stringify({ ...leerAjustes(), idioma }));
  } catch {
    // sin almacenamiento: solo cambia en esta página
  }
  pintarTextos();
}

// Salida con fundido (respeta «reducir movimiento»)
let saliendo = false;
function irASala(usuario: Usuario): void {
  if (saliendo) return;
  saliendo = true;
  const destino = usuario.rol === 'profesor' ? 'profesor.html' : 'alumno.html';
  document.body.classList.add('sale');
  const ms = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 300;
  window.setTimeout(() => {
    window.location.href = destino;
  }, ms);
}
// al volver con «atrás» la página puede venir congelada: se muestra de nuevo
window.addEventListener('pageshow', (e) => {
  if (e.persisted) {
    saliendo = false;
    document.body.classList.remove('sale');
    document.body.classList.add('listo');
  }
});

async function iniciar(): Promise<void> {
  if (obtenerToken()) {
    try {
      const yo = await quienSoy();
      irASala(yo);
      return;
    } catch {
      cerrarSesion();
    }
  }

  const pasoPapel = document.getElementById('paso-papel') as HTMLElement;
  const pasoForm = document.getElementById('paso-form') as HTMLElement;
  const tituloForm = document.getElementById('titulo-form') as HTMLElement;
  const tabEntrar = document.getElementById('tab-entrar') as HTMLButtonElement;
  const tabRegistro = document.getElementById('tab-registro') as HTMLButtonElement;
  const formEntrar = document.getElementById('form-entrar') as HTMLFormElement;
  const formRegistro = document.getElementById('form-registro') as HTMLFormElement;
  const aviso = document.getElementById('aviso') as HTMLElement;
  const btnEntrar = document.getElementById('btn-entrar') as HTMLButtonElement;
  const btnRegistro = document.getElementById('btn-registro') as HTMLButtonElement;
  const selectRol = document.getElementById('reg-rol') as HTMLSelectElement;
  const demoZona = document.getElementById('demo-zona') as HTMLElement;
  const demoBotones = document.getElementById('demo-botones') as HTMLElement;

  let registroDisponible = true;
  let soloAlumno = false;

  const limpiar = () => {
    aviso.hidden = true;
    aviso.textContent = '';
    aviso.className = 'aviso';
    document.querySelectorAll<HTMLElement>('[data-err]').forEach((el) => {
      el.hidden = true;
      el.textContent = '';
    });
    document.querySelectorAll('.invalido').forEach((el) => el.classList.remove('invalido'));
  };

  const mostrarAviso = (msg: string, esError = true) => {
    aviso.className = esError ? 'aviso err' : 'aviso';
    aviso.textContent = msg;
    aviso.hidden = false;
  };

  const abrirFormulario = (rol: Rol) => {
    limpiar();
    rolElegido = rol;
    pasoPapel.hidden = true;
    pasoForm.hidden = false;
    tituloForm.textContent = rol === 'profesor' ? t('profesor') : t('estudiante');
    selectRol.value = soloAlumno ? 'alumno' : rol;
    (document.getElementById('in-usuario') as HTMLInputElement).focus();
  };

  document.getElementById('estudiante')!.addEventListener('click', () => abrirFormulario('alumno'));
  document.getElementById('profesor')!.addEventListener('click', () => abrirFormulario('profesor'));
  document.getElementById('volver-papel')!.addEventListener('click', () => {
    pasoForm.hidden = true;
    pasoPapel.hidden = false;
    (document.getElementById(rolElegido === 'profesor' ? 'profesor' : 'estudiante') as HTMLElement).focus();
  });
  document.querySelectorAll<HTMLButtonElement>('[data-idioma]').forEach((b) => {
    b.addEventListener('click', () => cambiarIdioma(b.dataset.idioma as Idioma));
  });

  const cambiarTab = (modo: 'entrar' | 'registro') => {
    if (modo === 'registro' && !registroDisponible) return;
    limpiar();
    tabEntrar.setAttribute('aria-pressed', String(modo === 'entrar'));
    tabRegistro.setAttribute('aria-pressed', String(modo === 'registro'));
    formEntrar.hidden = modo !== 'entrar';
    formRegistro.hidden = modo !== 'registro';
  };

  tabEntrar.addEventListener('click', () => cambiarTab('entrar'));
  tabRegistro.addEventListener('click', () => cambiarTab('registro'));

  const hacerLogin = async (usuario: string, contrasena: string) => {
    limpiar();
    btnEntrar.disabled = true;
    try {
      const resp = await login(usuario.trim(), contrasena);
      irASala(resp.usuario);
    } catch (e) {
      mostrarAviso(e instanceof HttpError ? e.message : t('noLogin'));
    } finally {
      btnEntrar.disabled = false;
    }
  };

  formEntrar.addEventListener('submit', (e) => {
    e.preventDefault();
    const usuario = (document.getElementById('in-usuario') as HTMLInputElement).value.trim();
    const contrasena = (document.getElementById('in-pass') as HTMLInputElement).value;
    if (!usuario || !contrasena) {
      mostrarAviso(t('faltan'));
      return;
    }
    void hacerLogin(usuario, contrasena);
  });

  formRegistro.addEventListener('submit', async (e) => {
    e.preventDefault();
    limpiar();
    const usuario = (document.getElementById('reg-usuario') as HTMLInputElement).value.trim();
    const nombre = (document.getElementById('reg-nombre') as HTMLInputElement).value.trim();
    const contrasena = (document.getElementById('reg-pass') as HTMLInputElement).value;
    const rol = (soloAlumno ? 'alumno' : selectRol.value) as Rol;

    btnRegistro.disabled = true;
    try {
      const resp = await registro(usuario, nombre, contrasena, rol);
      irASala(resp.usuario);
    } catch (err) {
      if (err instanceof HttpError) {
        if (err.status === 404) {
          registroDisponible = false;
          tabRegistro.hidden = true;
          cambiarTab('entrar');
          mostrarAviso(t('registroCerrado'), false);
        } else if (err.status === 403) {
          soloAlumno = true;
          selectRol.value = 'alumno';
          const optProfe = selectRol.querySelector<HTMLOptionElement>('option[value="profesor"]');
          if (optProfe) optProfe.disabled = true;
          mostrarAviso(err.message);
        } else if (err.status === 400 && err.campo) {
          const inp = formRegistro.querySelector<HTMLElement>(`[name="${err.campo}"]`);
          const span = formRegistro.querySelector<HTMLElement>(`[data-err="${err.campo}"]`);
          if (inp) inp.classList.add('invalido');
          if (span) {
            span.textContent = err.message;
            span.hidden = false;
          } else {
            mostrarAviso(err.message);
          }
        } else {
          mostrarAviso(err.message);
        }
      } else {
        mostrarAviso(t('noRegistro'));
      }
    } finally {
      btnRegistro.disabled = false;
    }
  });

  if (import.meta.env.VITE_MOSTRAR_USUARIOS_DEMO === 'true') {
    demoZona.hidden = false;
    for (const u of USUARIOS_DEMO) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'boton peq';
      btn.textContent = `${t('entrarComo')} ${u.usuario}`;
      btn.addEventListener('click', () => {
        void hacerLogin(u.usuario, u.contrasena);
      });
      demoBotones.appendChild(btn);
    }
  }

  // Entrada con fundido; el botón de estudiante queda enfocado (basta Intro)
  window.requestAnimationFrame(() => {
    document.body.classList.add('listo');
    (document.getElementById('estudiante') as HTMLElement).focus({ preventScroll: true });
  });
}

pintarTextos();

void iniciar();
