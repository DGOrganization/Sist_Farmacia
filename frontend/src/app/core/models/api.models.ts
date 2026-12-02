/** Error estándar del backend (RFC 9457 ProblemDetail + código de negocio). */
export interface ApiProblema {
  status: number;
  title?: string;
  detail?: string;
  codigo?: string;
  campos?: Record<string, string>;
}

export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  total: number;
}

/** Estado de carga genérico para vistas: loading | empty | error | ok. */
export type EstadoCarga = 'cargando' | 'vacio' | 'error' | 'listo';

export function mensajeError(err: unknown, porDefecto = 'Ocurrió un error inesperado.'): string {
  const e = err as { status?: number; error?: ApiProblema };
  if (e?.status === 0) return 'No hay conexión con el servidor. Verifique la red.';
  return e?.error?.detail ?? porDefecto;
}
