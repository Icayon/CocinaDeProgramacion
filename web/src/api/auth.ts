import type { AuthRespuesta, Rol, Usuario } from '../tipos/api';
import { guardarSesion, peticion } from './cliente';

export async function login(usuario: string, contrasena: string): Promise<AuthRespuesta> {
  const resp = await peticion<AuthRespuesta>(
    '/api/auth/login',
    {
      method: 'POST',
      body: JSON.stringify({ usuario, contrasena }),
    },
    false,
  );
  guardarSesion(resp.token, resp.usuario);
  return resp;
}

export async function registro(
  usuario: string,
  nombre: string,
  contrasena: string,
  rol: Rol,
): Promise<AuthRespuesta> {
  const resp = await peticion<AuthRespuesta>(
    '/api/auth/registro',
    {
      method: 'POST',
      body: JSON.stringify({ usuario, nombre, contrasena, rol }),
    },
    false,
  );
  guardarSesion(resp.token, resp.usuario);
  return resp;
}

export async function quienSoy(): Promise<Usuario> {
  return peticion<Usuario>('/api/auth/yo');
}
