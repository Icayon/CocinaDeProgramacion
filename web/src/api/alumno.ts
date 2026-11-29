import type { ErrorApi, RepasoAlumno } from '../tipos/api';
import { API_URL, HttpError, obtenerToken, peticion } from './cliente';

/** «Revisar mis tareas»: Gemini revisa todas las misiones del alumno. Tarda unos segundos.
 *  Errores (con su mensaje en español): 409 si aún no ha jugado, 429 si lo pide otra vez antes de 30 s. */
export async function pedirRepaso(): Promise<RepasoAlumno> {
  return peticion<RepasoAlumno>('/api/alumno/repaso', { method: 'POST' });
}

/** Descarga el último repaso en PDF (Repaso_<Nombre>_<fecha>.pdf). 404 si aún no lo ha pedido.
 *  Lleva el token, así que se baja con fetch y un enlace temporal (como en docs/API.md). */
export async function descargarRepasoPdf(): Promise<void> {
  let r: Response;
  try {
    r = await fetch(`${API_URL}/api/alumno/repaso/pdf`, { headers: { Authorization: `Bearer ${obtenerToken() ?? ''}` } });
  } catch {
    throw new HttpError(0, 'No se puede conectar con el servidor. Comprueba que está encendido.');
  }
  if (!r.ok) {
    let mensaje = r.status === 404 ? 'Primero pide el repaso con «Revisar mis tareas».' : `Error del servidor (${r.status}).`;
    try {
      const cuerpo = (await r.json()) as ErrorApi;
      if (cuerpo?.error) mensaje = cuerpo.error;
    } catch {
      // sin cuerpo JSON: se queda el mensaje de arriba
    }
    throw new HttpError(r.status, mensaje);
  }
  const nombre = /filename="?([^";]+)"?/.exec(r.headers.get('Content-Disposition') ?? '')?.[1] ?? 'Repaso.pdf';
  const a = Object.assign(document.createElement('a'), { href: URL.createObjectURL(await r.blob()), download: nombre });
  a.click();
  URL.revokeObjectURL(a.href);
}
