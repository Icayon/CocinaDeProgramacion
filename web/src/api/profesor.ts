import type {
  AlumnoResumen,
  ClaseResumen,
  DetalleAlumno,
  EstudioAlumno,
  InstruccionProfesor,
  MisionPersonal,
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

// ---- Misiones personalizadas (creadas con la IA para un alumno) ----

const misionesDe = (alumnoId: string) => `/api/profesor/alumnos/${encodeURIComponent(alumnoId)}/misiones`;
const mision = (id: string) => `/api/profesor/misiones/${encodeURIComponent(id)}`;

export async function listarMisiones(alumnoId: string): Promise<MisionPersonal[]> {
  return peticion<MisionPersonal[]>(misionesDe(alumnoId));
}

/** Ejercicio personalizado sobre lo que falla el alumno (si la IA no responde, se hace con una plantilla). */
export async function crearMisionDesdeEstudio(alumnoId: string): Promise<MisionPersonal> {
  return peticion<MisionPersonal>(`${misionesDe(alumnoId)}/desde-estudio`, { method: 'POST', body: '{}' });
}

/** Misión descrita por el profesor: lo que verá el alumno, las indicaciones y lo que tiene que hacer. */
export async function crearMision(alumnoId: string, descripcion: string): Promise<MisionPersonal> {
  return peticion<MisionPersonal>(misionesDe(alumnoId), { method: 'POST', body: JSON.stringify({ descripcion }) });
}

export async function retocarMision(id: string, peticionCambio: string): Promise<MisionPersonal> {
  return peticion<MisionPersonal>(`${mision(id)}/retocar`, { method: 'POST', body: JSON.stringify({ peticion: peticionCambio }) });
}

export async function publicarMision(id: string): Promise<MisionPersonal> {
  return peticion<MisionPersonal>(`${mision(id)}/publicar`, { method: 'POST' });
}

export async function borrarMision(id: string): Promise<void> {
  await peticion<unknown>(mision(id), { method: 'DELETE' });
}
