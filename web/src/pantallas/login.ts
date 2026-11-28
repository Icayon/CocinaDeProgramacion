import { login, registro } from '../api/auth';
import { HttpError } from '../api/cliente';
import type { Rol, Usuario } from '../tipos/api';

const USUARIOS_DEMO: { usuario: string; etiqueta: string; contrasena: string }[] = [
  { usuario: 'ana', etiqueta: 'Entrar como ana', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'luis', etiqueta: 'Entrar como luis', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'sara', etiqueta: 'Entrar como sara', contrasena: 'Cocina-Alumno-2026' },
  { usuario: 'profe', etiqueta: 'Entrar como profe', contrasena: 'Cocina-Profe-2026' },
];

export function mostrarLogin(
  contenedor: HTMLElement,
  alEntrar: (usuario: Usuario) => void,
): void {
  let modo: 'entrar' | 'registro' = 'entrar';
  let registroDisponible = true;
  let soloAlumno = false;

  contenedor.innerHTML = `
    <div class="login-wrap">
      <section class="tarjeta login-card" aria-label="Acceso a Cooking Code">
        <div class="marca">
          <b>Cooking Code</b>
          <span>Aprende lógica con un cocinero literal</span>
        </div>

        <div class="segmentado" role="tablist" id="login-tabs">
          <button type="button" role="tab" id="tab-entrar" aria-pressed="true">Entrar</button>
          <button type="button" role="tab" id="tab-registro" aria-pressed="false">Registrarse</button>
        </div>

        <div id="login-alerta" class="alerta error" hidden></div>

        <form id="form-entrar" novalidate>
          <div style="display:flex;flex-direction:column;gap:12px;">
            <div class="campo">
              <label for="in-usuario">Usuario</label>
              <input id="in-usuario" name="usuario" type="text" autocomplete="username" placeholder="sara, ana, luis o profe" required />
            </div>
            <div class="campo">
              <label for="in-pass">Contraseña</label>
              <input id="in-pass" name="contrasena" type="password" autocomplete="current-password" required />
            </div>
            <button type="submit" class="boton degradado" id="btn-entrar">Entrar</button>
          </div>
        </form>

        <form id="form-registro" novalidate hidden>
          <div style="display:flex;flex-direction:column;gap:12px;">
            <div class="campo">
              <label for="reg-usuario">Usuario (3–30: letras, números o _)</label>
              <input id="reg-usuario" name="usuario" type="text" autocomplete="username" placeholder="nuria_g" required />
              <span class="campo-error" data-error-campo="usuario" hidden></span>
            </div>
            <div class="campo">
              <label for="reg-nombre">Nombre visible</label>
              <input id="reg-nombre" name="nombre" type="text" autocomplete="name" placeholder="Nuria" required />
              <span class="campo-error" data-error-campo="nombre" hidden></span>
            </div>
            <div class="campo">
              <label for="reg-pass">Contraseña (mínimo 8 caracteres)</label>
              <input id="reg-pass" name="contrasena" type="password" autocomplete="new-password" required />
              <span class="campo-error" data-error-campo="contrasena" hidden></span>
            </div>
            <div class="campo">
              <label for="reg-rol">Rol</label>
              <select id="reg-rol" name="rol">
                <option value="alumno">Alumno</option>
                <option value="profesor">Profesor</option>
              </select>
              <span class="campo-error" data-error-campo="rol" hidden></span>
            </div>
            <button type="submit" class="boton degradado" id="btn-registro">Crear cuenta y entrar</button>
          </div>
        </form>

        <div style="border-top:1px solid var(--linea);padding-top:14px;display:flex;flex-direction:column;gap:10px;">
          <span class="nota-pie">Acceso rápido para pruebas:</span>
          <div class="demo-grid" id="botones-demo"></div>
        </div>
      </section>
    </div>
  `;

  const tabEntrar = contenedor.querySelector<HTMLButtonElement>('#tab-entrar')!;
  const tabRegistro = contenedor.querySelector<HTMLButtonElement>('#tab-registro')!;
  const formEntrar = contenedor.querySelector<HTMLFormElement>('#form-entrar')!;
  const formRegistro = contenedor.querySelector<HTMLFormElement>('#form-registro')!;
  const alerta = contenedor.querySelector<HTMLElement>('#login-alerta')!;
  const btnEntrar = contenedor.querySelector<HTMLButtonElement>('#btn-entrar')!;
  const btnRegistro = contenedor.querySelector<HTMLButtonElement>('#btn-registro')!;
  const selectRol = contenedor.querySelector<HTMLSelectElement>('#reg-rol')!;
  const demoGrid = contenedor.querySelector<HTMLElement>('#botones-demo')!;

  const limpiarErrores = () => {
    alerta.hidden = true;
    alerta.textContent = '';
    alerta.className = 'alerta error';
    contenedor.querySelectorAll<HTMLElement>('[data-error-campo]').forEach((el) => {
      el.hidden = true;
      el.textContent = '';
    });
    contenedor.querySelectorAll('.invalido').forEach((el) => el.classList.remove('invalido'));
  };

  const mostrarAlerta = (msg: string, tipo: 'error' | 'info' = 'error') => {
    alerta.className = `alerta ${tipo}`;
    alerta.textContent = msg;
    alerta.hidden = false;
  };

  const marcarCampo = (campo: string, msg: string) => {
    const errSpan = contenedor.querySelector<HTMLElement>(`[data-error-campo="${campo}"]`);
    const input = formRegistro.querySelector<HTMLElement>(`[name="${campo}"]`);
    if (input) input.classList.add('invalido');
    if (errSpan) {
      errSpan.textContent = msg;
      errSpan.hidden = false;
    } else {
      mostrarAlerta(msg);
    }
  };

  const cambiarModo = (nuevo: 'entrar' | 'registro') => {
    if (nuevo === 'registro' && !registroDisponible) return;
    modo = nuevo;
    limpiarErrores();
    tabEntrar.setAttribute('aria-pressed', String(modo === 'entrar'));
    tabRegistro.setAttribute('aria-pressed', String(modo === 'registro'));
    formEntrar.hidden = modo !== 'entrar';
    formRegistro.hidden = modo !== 'registro';
  };

  tabEntrar.addEventListener('click', () => cambiarModo('entrar'));
  tabRegistro.addEventListener('click', () => cambiarModo('registro'));

  const ejecutarLogin = async (usuario: string, contrasena: string) => {
    limpiarErrores();
    btnEntrar.disabled = true;
    try {
      const resp = await login(usuario.trim(), contrasena);
      alEntrar(resp.usuario);
    } catch (e) {
      const msg = e instanceof HttpError ? e.message : 'No se pudo iniciar sesión.';
      mostrarAlerta(msg);
    } finally {
      btnEntrar.disabled = false;
    }
  };

  formEntrar.addEventListener('submit', async (e) => {
    e.preventDefault();
    const usuario = (contenedor.querySelector<HTMLInputElement>('#in-usuario')!.value || '').trim();
    const contrasena = contenedor.querySelector<HTMLInputElement>('#in-pass')!.value || '';
    if (!usuario || !contrasena) {
      mostrarAlerta('Introduce usuario y contraseña.');
      return;
    }
    await ejecutarLogin(usuario, contrasena);
  });

  formRegistro.addEventListener('submit', async (e) => {
    e.preventDefault();
    limpiarErrores();
    const usuario = (contenedor.querySelector<HTMLInputElement>('#reg-usuario')!.value || '').trim();
    const nombre = (contenedor.querySelector<HTMLInputElement>('#reg-nombre')!.value || '').trim();
    const contrasena = contenedor.querySelector<HTMLInputElement>('#reg-pass')!.value || '';
    const rol = (soloAlumno ? 'alumno' : selectRol.value) as Rol;

    btnRegistro.disabled = true;
    try {
      const resp = await registro(usuario, nombre, contrasena, rol);
      alEntrar(resp.usuario);
    } catch (err) {
      if (err instanceof HttpError) {
        if (err.status === 404) {
          registroDisponible = false;
          tabRegistro.hidden = true;
          cambiarModo('entrar');
          mostrarAlerta('El registro abierto no está activo en este servidor.', 'info');
        } else if (err.status === 403) {
          soloAlumno = true;
          selectRol.value = 'alumno';
          const optProfe = selectRol.querySelector<HTMLOptionElement>('option[value="profesor"]');
          if (optProfe) optProfe.disabled = true;
          mostrarAlerta(err.message);
        } else if (err.status === 400 && err.campo) {
          marcarCampo(err.campo, err.message);
        } else {
          mostrarAlerta(err.message);
        }
      } else {
        mostrarAlerta('No se pudo completar el registro.');
      }
    } finally {
      btnRegistro.disabled = false;
    }
  });

  USUARIOS_DEMO.forEach((u) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'boton peq';
    btn.textContent = u.etiqueta;
    btn.addEventListener('click', () => {
      void ejecutarLogin(u.usuario, u.contrasena);
    });
    demoGrid.appendChild(btn);
  });
}
