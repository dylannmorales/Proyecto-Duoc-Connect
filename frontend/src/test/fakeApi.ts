import axios, { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios';

/**
 * Backend simulado: reemplaza solo la capa de red de axios. Los interceptores, los servicios y
 * React Query que usan las pruebas son los reales.
 *
 *   api.on('GET /grupos/:id', ({ params }) => grupo({ id: params.id }));
 *   api.on('POST /grupos', () => apiError(409, 'El nombre ya existe'));
 */
export interface Peticion {
  method: string;
  url: string;
  params: Record<string, string>;
  query: Record<string, unknown>;
  /** Cuerpo JSON ya interpretado, o el FormData tal como se envió. */
  body: unknown;
  authorization: string | null;
}

type Handler = (peticion: Peticion) => unknown;

class ApiError {
  constructor(
    readonly status: number,
    readonly message: string,
    readonly details: Array<{ field: string; message: string }>,
  ) {}
}

export function apiError(status: number, message: string, details: Array<{ field: string; message: string }> = []) {
  return new ApiError(status, message, details);
}

let rutas: Array<{ method: string; partes: string[]; handler: Handler }> = [];
let peticiones: Peticion[] = [];
let sinManejar: string[] = [];

function coincide(partes: string[], url: string) {
  const reales = url.split('/').filter(Boolean);
  if (reales.length !== partes.length) return null;
  const params: Record<string, string> = {};
  for (let i = 0; i < partes.length; i++) {
    if (partes[i].startsWith(':')) params[partes[i].slice(1)] = reales[i];
    else if (partes[i] !== reales[i]) return null;
  }
  return params;
}

export const api = {
  /** La última definición de una ruta gana, así cada prueba puede cambiar las de por defecto. */
  on(ruta: string, handler: Handler) {
    const [method, path] = ruta.split(' ');
    rutas.unshift({ method, partes: path.split('/').filter(Boolean), handler });
  },
  llamadas(ruta: string) {
    const [method, path] = ruta.split(' ');
    const partes = path.split('/').filter(Boolean);
    return peticiones.filter((p) => p.method === method && coincide(partes, p.url));
  },
  ultima(ruta: string) {
    const llamadas = api.llamadas(ruta);
    if (llamadas.length === 0) throw new Error(`No se llamó a ${ruta}`);
    return llamadas[llamadas.length - 1];
  },
  sinManejar: () => sinManejar,
  reset() {
    rutas = [];
    peticiones = [];
    sinManejar = [];
  },
};

axios.defaults.adapter = async (config: InternalAxiosRequestConfig) => {
  const method = (config.method ?? 'get').toUpperCase();
  const url = config.url ?? '';
  const peticion: Peticion = {
    method,
    url,
    params: {},
    query: (config.params as Record<string, unknown>) ?? {},
    body: typeof config.data === 'string' ? JSON.parse(config.data) : config.data,
    authorization: (config.headers.Authorization as string) ?? null,
  };
  peticiones.push(peticion);

  let resultado: unknown;
  let encontrada = false;
  for (const ruta of rutas) {
    const params = ruta.method === method ? coincide(ruta.partes, url) : null;
    if (params) {
      peticion.params = params;
      resultado = await ruta.handler(peticion);
      encontrada = true;
      break;
    }
  }
  if (!encontrada) {
    sinManejar.push(`${method} ${url}`);
    resultado = apiError(404, `Ruta sin simular: ${method} ${url}`);
  }

  const timestamp = '2026-05-04T12:00:00Z';
  if (resultado instanceof ApiError) {
    const { status, message, details } = resultado;
    const response = {
      status,
      statusText: '',
      headers: new AxiosHeaders(),
      config,
      data: { success: false, error: { code: 'ERROR', message, details }, timestamp },
    };
    throw new AxiosError(`Request failed with status code ${status}`, 'ERR_BAD_REQUEST', config, null, response);
  }
  return {
    status: 200,
    statusText: 'OK',
    headers: new AxiosHeaders(),
    config,
    data: resultado instanceof Blob ? resultado : { success: true, message: 'OK', timestamp, ...envolver(resultado) },
  };
};

/** Permite que un handler fije también el mensaje de la respuesta: conMensaje(datos, 'Saliste del grupo'). */
class ConMensaje {
  constructor(
    readonly data: unknown,
    readonly message: string,
  ) {}
}

export function conMensaje(data: unknown, message: string) {
  return new ConMensaje(data, message);
}

function envolver(resultado: unknown) {
  return resultado instanceof ConMensaje ? { data: resultado.data, message: resultado.message } : { data: resultado ?? null };
}
