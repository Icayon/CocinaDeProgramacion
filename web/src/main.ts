import './estilos/base.css';
import { quienSoy } from './api/auth';
import { cerrarSesion, obtenerToken, registrarManejador401 } from './api/cliente';
import { mostrarZonaAlumno } from './pantallas/alumno';
import { mostrarIntro } from './pantallas/intro';
import { mostrarLogin } from './pantallas/login';
import type { Usuario } from './tipos/api';

const app = document.querySelector<HTMLElement>('#app')!;
const CLAVE_INTRO_VISTA = 'cocina.introVista';

function mostrarZonaProfesorPlaceholder(usuario: Usuario): void {
  app.innerHTML = `
    <div class="contenedor">
      <header class="cabecera">
        <div class="marca">
          <b>Cooking Code</b>
          <span>Sala del profesorado</span>
        </div>
        <div class="acciones">
          <div class="cuenta">
            <span class="avatar">${(usuario.nombre.trim()[0] || '?').toUpperCase()}</span>
            <span>${usuario.nombre}</span>
          </div>
          <button type="button" class="boton peq" id="btn-salir-profe">Cerrar sesión</button>
        </div>
      </header>
      <section class="tarjeta">
        <h2>Sala del profesorado <span class="chip aviso">PR C</span></h2>
        <p class="nota-pie">
          Has entrado correctamente como profesor (${usuario.usuario}). El panel completo del profesorado llegará en el PR C.
        </p>
      </section>
    </div>
  `;
  app.querySelector('#btn-salir-profe')?.addEventListener('click', irALogin);
}

function entrarSegunRol(usuario: Usuario): void {
  if (usuario.rol === 'profesor') {
    mostrarZonaProfesorPlaceholder(usuario);
  } else {
    mostrarZonaAlumno(app, usuario, irALogin);
  }
}

function irALogin(): void {
  cerrarSesion();
  mostrarLogin(app, entrarSegunRol);
}

registrarManejador401(() => {
  mostrarLogin(app, entrarSegunRol);
});

async function iniciar(): Promise<void> {
  const token = obtenerToken();
  if (token) {
    try {
      const usuario = await quienSoy();
      entrarSegunRol(usuario);
      return;
    } catch {
      cerrarSesion();
    }
  }

  if (sessionStorage.getItem(CLAVE_INTRO_VISTA) === '1') {
    mostrarLogin(app, entrarSegunRol);
    return;
  }

  mostrarIntro(app, () => {
    sessionStorage.setItem(CLAVE_INTRO_VISTA, '1');
    mostrarLogin(app, entrarSegunRol);
  });
}

void iniciar();
