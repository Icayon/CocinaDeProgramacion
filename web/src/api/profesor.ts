import type {
  AlumnoResumen,
  ClaseResumen,
  DetalleAlumno,
  EstudioAlumno,
  InstruccionProfesor,
} from '../tipos/api';
import { peticion } from './cliente';

export async function obtenerClase(): Promise<ClaseResumen> {
  return peticion<ClaseResumen>('/api/profesor/clase');
}

export async function listarAlumnos(): Promise<AlumnoResumen[]> {
  return peticion<AlumnoResumen[]>('/api/profesor/alumnos');
}

export async function obtenerDetalleAlumno(id: string): Promise<DetalleAlumno> {
  return peticion<DetalleAlumno>(`/api/profesor/alumnos/${encodeURIComponent(id)}`);
}

export async function guardarInstruccion(id: string, texto: string): Promise<InstruccionProfesor> {
  return peticion<InstruccionProfesor>(
    `/api/profesor/alumnos/${encodeURIComponent(id)}/instrucciones`,
    {
      method: 'PUT',
      body: JSON.stringify({ texto }),
    },
  );
}

export async function pedirEstudioAlumno(id: string): Promise<EstudioAlumno> {
  return peticion<EstudioAlumno>(`/api/profesor/alumnos/${encodeURIComponent(id)}/estudio`, {
    method: 'POST',
  });
}
