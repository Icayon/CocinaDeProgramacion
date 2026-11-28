import type { ErrorApi, Usuario } from '../tipos/api';

export const API_URL: string = import.meta.env.VITE_API_URL || 'http://localhost:8081';

const CLAVE_TOKEN = 'cocina.token';
const CLAVE_USUARIO = 'cocina.usuario';

let alCaducarSesion: (() => void) | null = null;

export function registrarManejador401(fn: () => void): void {
  alCaducarSesion = fn;
}

export function obtenerToken(): string | null {
  return sessionStorage.getItem(CLAVE_TOKEN);
}

export function obtenerUsuarioGuardado(): Usuario | null {
  const raw = sessionStorage.getItem(CLAVE_USUARIO);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as Usuario;
  } catch {
    return null;
  }
}

export function guardarSesion(token: string, usuario: Usuario): void {
  sessionStorage.setItem(CLAVE_TOKEN, token);
  sessionStorage.setItem(CLAVE_USUARIO, JSON.stringify(usuario));
}

export function cerrarSesion(): void {
  sessionStorage.removeItem(CLAVE_TOKEN);
  sessionStorage.removeItem(CLAVE_USUARIO);
}

export class HttpError extends Error {
  readonly status: number;
  readonly campo?: string;

  constructor(status: number, mensaje: string, campo?: string) {
    super(mensaje);
    this.status = status;
    this.campo = campo;
  }
}

export async function peticion<T>(
  ruta: string,
  opciones: RequestInit = {},
  requiereAuth = true,
): Promise<T> {
  const headers = new Headers(opciones.headers);
  if (opciones.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (requiereAuth) {
    const token = obtenerToken();
    if (token) {
      headers.set('Authorization', `Bearer ${token}`);
    }
  }

  let resp: Response;
  try {
    resp = await fetch(`${API_URL}${ruta}`, { ...opciones, headers });
  } catch {
    throw new HttpError(0, 'No se puede conectar con el servidor. Comprueba que está encendido.');
  }

  if (resp.status === 401 && requiereAuth) {
    cerrarSesion();
    if (alCaducarSesion) alCaducarSesion();
    throw new HttpError(401, 'Tu sesión ha caducado. Vuelve a entrar.');
  }

  const texto = await resp.text();
  let cuerpo: ErrorApi | T | null = null;
  if (texto) {
    try {
      cuerpo = JSON.parse(texto) as ErrorApi | T;
    } catch {
      cuerpo = null;
    }
  }

  if (!resp.ok) {
    const apiErr = cuerpo as ErrorApi | null;
    let mensaje = apiErr?.error;
    if (!mensaje) {
      if (resp.status === 409) mensaje = 'Conflicto con los datos existentes.';
      else if (resp.status === 503) mensaje = 'La base de datos no responde ahora mismo. Reinténtalo en unos segundos.';
      else if (resp.status === 429) mensaje = 'Demasiadas peticiones. Espera un momento e inténtalo de nuevo.';
      else if (resp.status === 403) mensaje = 'No tienes permiso para realizar esta acción.';
      else if (resp.status === 404) mensaje = 'Recurso no encontrado.';
      else mensaje = `Error del servidor (${resp.status}).`;
    }
    throw new HttpError(resp.status, mensaje, apiErr?.campo);
  }

  return cuerpo as T;
}
