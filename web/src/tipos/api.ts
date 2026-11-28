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
