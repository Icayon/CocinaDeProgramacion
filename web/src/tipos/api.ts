export type Rol = 'alumno' | 'profesor';

export interface Usuario {
  id: string;
  usuario: string;
  nombre: string;
  rol: Rol;
}

export interface AuthRespuesta {
  token: string;
  caducaEn: string;
  usuario: Usuario;
}

export type Mundo = 'vaso' | 'tortilla';

export interface RecetaResumen {
  id: string;
  titulo: string;
  conceptos: string[];
  mundo: Mundo;
  /** Misión personalizada que el profesor ha creado solo para este alumno. */
  personal?: boolean;
}

export interface Bloque {
  nombre: string;
  lugar?: string;
  objeto?: string;
  destino?: string;
  segundos?: number;
  veces?: number;
  condicion?: string;
  negada?: boolean;
  receta?: string;
  cuerpo?: Bloque[];
}

export interface Programa {
  instrucciones: Bloque[];
}

export interface ChefTextos {
  explicacion?: string;
  analogia?: string;
  fin?: string;
}

export interface Receta {
  id: string;
  titulo: string;
  mundo?: Mundo;
  nivel?: number;
  concepto?: string;
  conceptos?: string[];
  instruccionesDisponibles?: string[];
  chef?: ChefTextos;
  mundoInicial?: Record<string, unknown>;
  objetivo?: Record<string, unknown>;
}

export interface RecetaDetalle {
  receta: Receta;
  programaInicial: Programa;
}

export interface ErrorSimulacion {
  tipo: string;
  mensaje: string;
  paso?: number;
  ruta?: number[];
  estructurasQueFaltan?: string[];
}

export interface PasoTraza {
  indice: number;
  ruta?: number[];
  vuelta?: number;
  llamada?: number[];
  resultado?: boolean;
  instruccion: Bloque;
  antes: Record<string, unknown>;
  despues: Record<string, unknown>;
  error?: ErrorSimulacion;
}

export interface Traza {
  recetaId: string;
  pasos: PasoTraza[];
  mundoFinal: Record<string, unknown>;
  objetivoCumplido: boolean;
  error?: ErrorSimulacion;
}

export interface IntentoRespuesta {
  intentoId: string;
  traza: Traza;
  exito: boolean;
  fallosEnEstaReceta: number;
}

export interface PistaRespuesta {
  pista: string;
  nivel: 1 | 2 | 3;
  concepto?: string;
  origen: 'gemini' | 'predefinida';
}

export interface ErrorApi {
  error: string;
  campo?: string;
}

export interface InstruccionProfesor {
  texto: string;
  creadoEn: string;
}

export interface AlumnoResumen {
  id: string;
  usuario: string;
  nombre: string;
  intentos: number;
  fallos: number;
  recetasResueltas: number;
  ultimoIntento?: string;
  instruccion?: InstruccionProfesor;
}

export interface IntentoAlumno {
  id: string;
  recetaId: string;
  exito: boolean;
  creadoEn: string;
  programa: Programa;
  traza: Traza;
}

export interface FalloAlumno {
  intentoId: string;
  recetaId: string;
  tipo: string;
  paso?: number;
  bloque?: string;
  mensaje: string;
  concepto?: string;
  creadoEn: string;
}

export interface PistaAlumno {
  recetaId: string;
  intentoId: string;
  nivel: number;
  pista: string;
  concepto?: string;
  origen: string;
  creadoEn: string;
}

export interface EstudioAlumno {
  id: string;
  origen: 'gemini' | 'datos';
  resumen: string;
  dificultades: string[];
  fortalezas: string[];
  recomendaciones: string[];
  creadoEn: string;
}

export interface DetalleAlumno {
  alumno: Usuario;
  instruccion?: InstruccionProfesor;
  intentos: IntentoAlumno[];
  fallos: FalloAlumno[];
  pistas: PistaAlumno[];
  estudios: EstudioAlumno[];
  resumen: Record<string, unknown>;
}

export interface FalloRepetido {
  tipo: string;
  paso: number;
  bloque?: string;
  mensaje: string;
  alumnos: number;
  veces: number;
}

export interface RecetaClase {
  recetaId: string;
  titulo: string;
  alumnosQueLaIntentan: number;
  alumnosQueLaResuelven: number;
  fallosMasRepetidos: FalloRepetido[];
}

export interface ClaseResumen {
  alumnos: number;
  recetas: RecetaClase[];
}


/** Sub-objetivo de una misión (levels/*.json → receta.subobjetivos). */
export interface SubobjetivoMision {
  id: string;
  texto: string;
  ayuda?: string;
  consejo?: string;
  oculto?: boolean;
  cuando: unknown;
}

/** Misión personalizada creada por el profesor con la IA para un alumno. */
export interface MisionPersonal {
  id: string;
  alumnoId: string;
  /** estudio: la hizo la IA a partir de los fallos; plantilla: sin IA; profesor: la describió el profesor. */
  origen: 'estudio' | 'plantilla' | 'profesor';
  estado: 'borrador' | 'publicada';
  titulo: string;
  creadaEn: string;
  publicadaEn?: string;
  receta: Receta & { subobjetivos?: SubobjetivoMision[] };
  solucion: Programa;
}

/** Repaso del alumno («Revisar mis tareas»): Gemini revisa todas sus misiones. No se guarda. */
export interface RepasoAlumno {
  /** gemini, o datos si se calculó sin IA. */
  origen: 'gemini' | 'datos';
  resumen: string;
  loQueHacesBien: string[];
  loQueTeCuesta: string[];
  consejo: string;
  creadoEn: string;
}
