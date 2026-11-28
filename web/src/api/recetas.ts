import type {
  IntentoRespuesta,
  PistaRespuesta,
  Programa,
  RecetaDetalle,
  RecetaResumen,
} from '../tipos/api';
import { peticion } from './cliente';

export async function listarRecetas(): Promise<RecetaResumen[]> {
  return peticion<RecetaResumen[]>('/api/recetas');
}

export async function obtenerReceta(id: string): Promise<RecetaDetalle> {
  return peticion<RecetaDetalle>(`/api/recetas/${encodeURIComponent(id)}`);
}

export async function enviarIntento(
  recetaId: string,
  programa: Programa,
): Promise<IntentoRespuesta> {
  return peticion<IntentoRespuesta>('/api/intentos', {
    method: 'POST',
    body: JSON.stringify({ recetaId, programa }),
  });
}

export async function pedirPista(recetaId: string): Promise<PistaRespuesta> {
  return peticion<PistaRespuesta>('/api/pistas', {
    method: 'POST',
    body: JSON.stringify({ recetaId }),
  });
}
