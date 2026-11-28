import { login, quienSoy, registro } from '../api/auth';
import { cerrarSesion, HttpError, obtenerToken } from '../api/cliente';
import type { Rol, Usuario } from '../tipos/api';

const USUARIOS_DEMO: { usuario: string; etiqueta: string; contrasena: string }[] = [
  { usuario: 'ana', etiqueta: 'Entrar como ana', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'luis', etiqueta: 'Entrar como luis', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'sara', etiqueta: 'Entrar como sara', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'profe', etiqueta: 'Entrar como profe', contrasena: 'Cocina-Profe-2026' },
];

function irASala(usuario: Usuario): void {
  const destino = usuario.rol === 'profesor' ? 'profesor.html' : 'alumno.html';
  document.body.style.transition = 'opacity .35s';
  document.body.style.opacity = '0';
  window.setTimeout(() => {
    window.location.href = destino;
  }, 350);
}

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
    pasoPapel.hidden = true;
    pasoForm.hidden = false;
    tituloForm.textContent = rol === 'profesor' ? 'Entrar como profesor' : 'Entrar como estudiante';
    selectRol.value = soloAlumno ? 'alumno' : rol;
  };

  document.getElementById('estudiante')!.addEventListener('click', () => abrirFormulario('alumno'));
  document.getElementById('profesor')!.addEventListener('click', () => abrirFormulario('profesor'));
  document.getElementById('volver-papel')!.addEventListener('click', () => {
    pasoForm.hidden = true;
    pasoPapel.hidden = false;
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
      mostrarAviso(e instanceof HttpError ? e.message : 'No se pudo iniciar sesión.');
    } finally {
      btnEntrar.disabled = false;
    }
  };

  formEntrar.addEventListener('submit', (e) => {
    e.preventDefault();
    const usuario = (document.getElementById('in-usuario') as HTMLInputElement).value.trim();
    const contrasena = (document.getElementById('in-pass') as HTMLInputElement).value;
    if (!usuario || !contrasena) {
      mostrarAviso('Introduce usuario y contraseña.');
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
          mostrarAviso('El registro abierto está desactivado en este servidor.', false);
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
        mostrarAviso('No se pudo completar el registro.');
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
      btn.textContent = u.etiqueta;
      btn.addEventListener('click', () => {
        void hacerLogin(u.usuario, u.contrasena);
      });
      demoBotones.appendChild(btn);
    }
  }
}

void iniciar();
